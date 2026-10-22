"""Fixed-step DINO training using only frozen, same-slice cross-FOV pairs."""
from __future__ import annotations

import argparse
import copy
import datetime as dt
import os
from pathlib import Path
import random
import time

import numpy as np

import aic_p1_crossfov as cf
import aic_p1_selfsup as ss
import train_ct_dino as dino


def _resume_state(root, run, torch):
    resume = run.get("resumption")
    if not isinstance(resume, dict):
        raise ValueError("RESUME_BINDING_REQUIRED")
    checkpoint_path = root / "candidate" / "training-state.pt"
    report_path = root / "candidate" / "training-report.json"
    if (ss.file_sha(checkpoint_path) != resume["sourceCheckpointSha256"]
            or ss.file_sha(report_path) != resume["sourceTrainingReportSha256"]):
        raise ValueError("RESUME_SOURCE_CHECKPOINT_CHANGED")
    report = ss.read(report_path)
    state = torch.load(checkpoint_path, map_location="cpu", weights_only=False)
    embedded = state.get("report") or {}
    expected = {"bindingSha256": resume["sourceBindingSha256"],
                "pairsSha256": run["frozenFiles"]["pairs-private.json"],
                "steps": resume["sourceStep"], "plannedSteps": resume["targetStep"],
                "trainingComplete": False, "trainingStatus": "BUDGET_EXHAUSTED",
                "initializationSha256": run["initWeightSha256"]}
    if (any(report.get(key) != value for key, value in expected.items())
            or any(embedded.get(key) != value for key, value in expected.items())
            or report.get("studentBackboneSHA256") != ss.file_sha(root / "candidate" / "backbone" / "model.safetensors")
            or not all(key in state for key in ("head", "teacherHead", "optimizer", "center", "rng"))
            or not (root / "candidate" / "teacher-backbone" / "model.safetensors").is_file()):
        raise ValueError("RESUME_CHECKPOINT_STATE_INVALID")
    return report, state


def train(root, resume=False, max_training_seconds=None):
    os.umask(0o077)
    root, run, pairs = cf.load(root)
    dispatch = ss.read(root / "dispatch.json")
    if dispatch.get("bindingSha256") != run["bindingSha256"]:
        raise ValueError("TRAIN_DISPATCH_BINDING_INVALID")
    candidate = root / "candidate"
    if bool(run.get("resumption")) != bool(resume):
        raise ValueError("RESUME_MODE_DOES_NOT_MATCH_RUN_BINDING")
    if candidate.exists() and not resume:
        raise ValueError("CANDIDATE_EXISTS_NO_IMPLICIT_RESUME")
    previous_report = None
    resume_state = None
    if resume:
        previous_report, resume_state = _resume_state(root, run, __import__("torch"))
    training_limit = int(max_training_seconds or (run.get("resumption") or {}).get(
        "maxTrainingSeconds", cf.PROTOCOL["trainingLoopLimitSeconds"]))
    if (training_limit < 1 or training_limit > cf.PROTOCOL["trainingLoopLimitSeconds"]
            or training_limit > dispatch.get("trainingWallLimitSeconds", -1)):
        raise ValueError("TRAINING_TIME_LIMIT_OUTSIDE_FROZEN_BUDGET")
    import torch
    from torch.utils.data import DataLoader
    from transformers import AutoModel

    if not torch.cuda.is_available():
        raise ValueError("CUDA_REQUIRED")
    torch.set_num_threads(2)
    start = time.monotonic()
    step_start = int(previous_report["steps"]) if previous_report else 0
    steps, losses = step_start, []
    head_dim = cf.PROTOCOL["headOutputDimension"]
    report = {"schema": "aic-p1-crossfov-training-v1", "bindingSha256": run["bindingSha256"],
              "pairsSha256": run["frozenFiles"]["pairs-private.json"], "seed": 42,
              "steps": 0, "plannedSteps": cf.PROTOCOL["optimizerSteps"],
              "pairCount": len(pairs), "globalSize": 224, "localSize": 98,
              "embeddingDimension": 768, "outDim": head_dim, "trainingComplete": False,
              "trainingStatus": "INITIALIZING", "initializationSha256": run["initWeightSha256"],
              "technicalOnly": True, "clinicalStatus": "UNSCORABLE", "clinicalUsePermitted": False,
              "patientSelection": "QUARANTINED_TRAINING_ONLY", "holdoutImagesUsedForTraining": False,
              "newModelCalls": None, "trainingWallLimitSeconds": training_limit,
              "fixedStepSelection": True, "mixedObjectiveAndDataChange": True}
    if resume:
        report.update(resumedFromRunId=run["resumption"]["sourceRunId"],
                      resumedFromBindingSha256=run["resumption"]["sourceBindingSha256"],
                      resumeCheckpointSha256=run["resumption"]["sourceCheckpointSha256"],
                      resumeStepStart=step_start,
                      dataOrderContinuity=run["resumption"]["dataOrderContinuity"],
                      previousTrainingElapsedSeconds=previous_report.get("trainingElapsedSeconds", 0))
    student = teacher = optimizer = center = None
    try:
        dino.seed_everything(42)
        student_path = candidate / "backbone" if resume else Path(run["initModelDirectory"])
        teacher_path = candidate / "teacher-backbone" if resume else None
        backbone = AutoModel.from_pretrained(student_path, local_files_only=True)
        student = dino.DinoNetwork(backbone, dino.DINOHead.build(768, cf.PROTOCOL["headHiddenDimension"], cf.PROTOCOL["headBottleneckDimension"], head_dim))
        teacher_backbone = (AutoModel.from_pretrained(teacher_path, local_files_only=True)
                            if resume else copy.deepcopy(backbone))
        teacher = dino.DinoNetwork(teacher_backbone, dino.DINOHead.build(768, cf.PROTOCOL["headHiddenDimension"], cf.PROTOCOL["headBottleneckDimension"], head_dim))
        if resume:
            student.module.head.load_state_dict(resume_state["head"])
            teacher.module.head.load_state_dict(resume_state["teacherHead"])
        else:
            teacher.module.load_state_dict(student.module.state_dict())
        student.module.cuda().train()
        teacher.module.cuda().eval()
        for param in teacher.parameters:
            param.requires_grad_(False)
        optimizer = torch.optim.AdamW(student.parameters, lr=cf.PROTOCOL["learningRate"], weight_decay=cf.PROTOCOL["weightDecay"])
        center = torch.zeros(1, head_dim, device="cuda")
        dataset = cf.PairedDataset(pairs)
        generator = torch.Generator().manual_seed(42)
        loader = DataLoader(dataset, batch_size=4, shuffle=True, drop_last=True, num_workers=0,
                            pin_memory=True, generator=generator, collate_fn=dino.collate_views)
        if not len(loader):
            raise ValueError("TRAINING_PAIRS_INSUFFICIENT_FOR_BATCH")
        if resume:
            optimizer.load_state_dict(resume_state["optimizer"])
            center.copy_(resume_state["center"].to("cuda"))
            rng = resume_state["rng"]
            random.setstate(rng["python"])
            np.random.set_state(rng["numpy"])
            torch.set_rng_state(rng["torch"])
            if rng.get("torchCuda"):
                torch.cuda.set_rng_state_all(rng["torchCuda"])
        while steps < cf.PROTOCOL["optimizerSteps"]:
            dataset.epoch = steps // len(loader)
            for batch_index, batch in enumerate(loader):
                if resume and steps == step_start and batch_index < step_start % len(loader):
                    continue
                # Keep time for checkpoint persistence within the 30-minute child budget.
                if time.monotonic() - start >= training_limit or steps >= cf.PROTOCOL["optimizerSteps"]:
                    break
                views = [v.cuda(non_blocking=True) for v in batch]
                with torch.autocast("cuda", dtype=torch.bfloat16):
                    student_outputs = [student.forward(v) for v in views]
                    with torch.no_grad():
                        teacher_outputs = [teacher.forward(v) for v in views[:2]]
                    loss = dino.dino_loss(student_outputs, teacher_outputs, center, cf.PROTOCOL["studentTemperature"], cf.PROTOCOL["teacherTemperature"])
                if not torch.isfinite(loss):
                    raise ValueError("NONFINITE_CROSSFOV_DINO_LOSS")
                optimizer.zero_grad(set_to_none=True)
                loss.backward()
                grad_norm = torch.nn.utils.clip_grad_norm_(student.parameters, cf.PROTOCOL["gradientClip"])
                if not torch.isfinite(grad_norm):
                    raise ValueError("NONFINITE_CROSSFOV_GRADIENT")
                optimizer.step()
                steps += 1
                dino.update_teacher(teacher, student, dino.cosine_momentum(cf.PROTOCOL["teacherMomentumStart"], steps, cf.PROTOCOL["optimizerSteps"]))
                with torch.no_grad():
                    center.mul_(cf.PROTOCOL["centerMomentum"]).add_(torch.cat(teacher_outputs).float().mean(0, keepdim=True), alpha=1 - cf.PROTOCOL["centerMomentum"])
                losses.append(float(loss.detach().cpu()))
                if steps % 10 == 0:
                    import json
                    print(json.dumps({"step": steps, "plannedSteps": cf.PROTOCOL["optimizerSteps"],
                                      "loss": losses[-1], "elapsedSeconds": round(time.monotonic() - start, 2)}), flush=True)
                if steps % 500 == 0:
                    report.update(steps=steps, trainingStatus="CHECKPOINTED", trainingElapsedSeconds=time.monotonic() - start)
                    dino.save_checkpoint(candidate, student, teacher, optimizer, center, report)
            if time.monotonic() - start >= training_limit:
                break
        complete = steps == cf.PROTOCOL["optimizerSteps"]
        report.update(steps=steps, trainingComplete=complete,
                      trainingStatus="COMPLETE" if complete else "BUDGET_EXHAUSTED",
                      trainingElapsedThisDispatchSeconds=round(time.monotonic() - start, 2),
                      trainingElapsedSeconds=round((previous_report.get("trainingElapsedSeconds", 0) if previous_report else 0)
                                                   + time.monotonic() - start, 2),
                      lossFirst=(previous_report.get("lossFirst") if previous_report else (losses[0] if losses else None)),
                      lossLast=losses[-1] if losses else (previous_report.get("lossLast") if previous_report else None),
                      globalImageEncodings=steps * 4 * 4, localImageEncodings=steps * 4 * 2,
                      modelForwardBatches=steps * 6, newModelCalls=(steps - step_start) * 6)
        # Encodings above count two student + two teacher globals and two student locals per pair.
        dino.save_checkpoint(candidate, student, teacher, optimizer, center, report)
        elapsed = round(time.monotonic() - start, 2)
        ss.write(root / "execution.json", {"status": "TRAINED_PENDING_EVALUATION" if complete else "INCOMPLETE",
                 "trainingStatus": report["trainingStatus"], "bindingSha256": run["bindingSha256"],
                 "gpuWallSeconds": elapsed, "cumulativeGpuSeconds": round(run["priorGpuSeconds"] + elapsed, 2),
                 "steps": steps, "newModelCalls": (steps - step_start) * 6,
                 "totalTrainingForwardBatches": steps * 6, "modelCallUnit": "TRAINING_FORWARD_BATCH",
                 "trainingReportSha256": ss.file_sha(candidate / "training-report.json"),
                 "checkpointSha256": ss.file_sha(candidate / "training-state.pt"),
                 "resumedFromRunId": run.get("resumption", {}).get("sourceRunId"),
                 "resumeStepStart": step_start if resume else None,
                 "updatedAt": dt.datetime.now(dt.timezone.utc).isoformat(), "clinicalStatus": "UNSCORABLE"})
        return {"status": report["trainingStatus"], "steps": steps, "clinicalStatus": "UNSCORABLE"}
    except BaseException as error:
        elapsed = round(time.monotonic() - start, 2)
        ss.write(root / "failure.json", {"status": "FAILED", "errorClass": type(error).__name__, "stepsCompleted": steps,
                 "gpuWallSeconds": elapsed, "actualModelCalls": None, "clinicalStatus": "UNSCORABLE"}, immutable=True)
        ss.write(root / "execution.json", {"status": "INCOMPLETE", "trainingStatus": "FAILED",
                 "bindingSha256": run["bindingSha256"], "gpuWallSeconds": elapsed,
                 "cumulativeGpuSeconds": round(run["priorGpuSeconds"] + elapsed, 2), "newModelCalls": None,
                 "resumedFromRunId": run.get("resumption", {}).get("sourceRunId"),
                 "resumeStepStart": step_start if resume else None})
        raise


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", required=True)
    parser.add_argument("--resume", action="store_true")
    parser.add_argument("--max-training-seconds", type=int)
    import json
    args = parser.parse_args()
    print(json.dumps(train(args.root, args.resume, args.max_training_seconds)))
