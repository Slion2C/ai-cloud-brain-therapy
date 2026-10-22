"""Research-only RAD-DINO-style self-distillation on CT lesion crops.

The public RAD-DINO checkpoint is used only as initialization. The student and
EMA teacher are then trained on CT crops from the gallery patient partition
with DINO-style multi-crop self-distillation. This script never writes the
active encoder, FAISS index, or clinical service configuration.
"""
from __future__ import annotations

import argparse
import copy
import hashlib
import json
import math
import random
import time
from pathlib import Path

import numpy as np


MEAN = (0.5307, 0.5307, 0.5307)
STD = (0.2583, 0.2583, 0.2583)
SCALES = ("tight", "context")


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        while block := stream.read(8 * 1024 * 1024):
            digest.update(block)
    return digest.hexdigest()


def seed_everything(seed: int) -> None:
    random.seed(seed)
    np.random.seed(seed)
    import torch

    torch.manual_seed(seed)
    torch.cuda.manual_seed_all(seed)


def validate_resume_binding(report: dict, manifest_sha256: str, run_binding_sha256: str,
                            source_split_sha256: str) -> None:
    if report.get("manifestSHA256") != manifest_sha256:
        raise ValueError("resume checkpoint was trained from a different manifest")
    if (report.get("runBindingSha256") != run_binding_sha256
            or report.get("sourceSplitSha256") != source_split_sha256):
        raise ValueError("resume checkpoint is bound to another run or patient split")


def load_rows(manifest: Path, partition: str, max_samples: int) -> tuple[list[dict], list[dict]]:
    rows = json.loads(manifest.read_text(encoding="utf-8"))
    if not isinstance(rows, list) or not rows:
        raise ValueError("manifest must be a non-empty list")
    if partition != "gallery":
        raise ValueError("self-supervised training is restricted to the gallery partition")
    selected = [row for row in rows if row.get("partition") == partition]
    if not selected:
        raise ValueError("the requested training partition is empty")
    patients = {row.get("subjectId") for row in selected}
    if len(patients) < 100:
        raise ValueError("too few gallery patients for a domain adaptation run")
    samples = []
    for row in selected:
        if set(row) - {"caseId", "evidenceId", "subjectId", "partition", "images"}:
            raise ValueError("training manifest contains non-image or label fields")
        if not row.get("evidenceId") or not row.get("subjectId"):
            raise ValueError("every training row needs evidenceId and subjectId")
        for image in row.get("images") or []:
            if set(image) - {"slice", "tightPath", "tightSHA256", "contextPath", "contextSHA256"}:
                raise ValueError("training image manifest contains unexpected fields")
            for scale in SCALES:
                path = Path(image.get(scale + "Path", ""))
                expected = image.get(scale + "SHA256")
                if not path.is_file() or not expected or sha256_file(path) != expected:
                    raise ValueError(f"missing or changed {scale} crop: {path}")
                samples.append({
                    "path": str(path), "caseId": row["caseId"],
                    "evidenceId": row["evidenceId"], "subjectId": row["subjectId"],
                    "scale": scale, "slice": image["slice"],
                })
    if max_samples:
        if max_samples < 2:
            raise ValueError("max-samples must be at least 2")
        samples = samples[:max_samples]
    return selected, samples


class MultiCropDataset:
    def __init__(self, samples, global_size, local_size, local_crops, seed,
                 cross_slice_global=False, slice_stack=False):
        import torch
        from torchvision import transforms

        self.samples = samples
        self.local_crops = local_crops
        self.cross_slice_global = cross_slice_global
        self.slice_stack = slice_stack
        groups = {}
        for index, sample in enumerate(samples):
            groups.setdefault((sample["caseId"], sample["scale"]), []).append(index)
        self.neighbors = [[] for _ in samples]
        self.triplets = [(index, index, index) for index in range(len(samples))]
        for group in groups.values():
            ordered = sorted(group, key=lambda index: samples[index]["slice"])
            for position, index in enumerate(ordered):
                self.triplets[index] = (
                    ordered[max(0, position - 1)], index,
                    ordered[min(len(ordered) - 1, position + 1)],
                )
            for position, index in enumerate(ordered):
                if position > 0:
                    self.neighbors[index].append(ordered[position - 1])
                if position + 1 < len(ordered):
                    self.neighbors[index].append(ordered[position + 1])
        self.generator = torch.Generator()
        self.generator.manual_seed(seed)
        normalize = transforms.Normalize(MEAN, STD)
        blur_global = transforms.GaussianBlur(kernel_size=max(3, global_size // 20 * 2 + 1), sigma=(0.1, 2.0))
        blur_local = transforms.GaussianBlur(kernel_size=max(3, local_size // 20 * 2 + 1), sigma=(0.1, 2.0))
        color = transforms.ColorJitter(brightness=0.18, contrast=0.18)
        self.global_transform = transforms.Compose([
            transforms.RandomResizedCrop(global_size, scale=(0.55, 1.0), ratio=(0.92, 1.08), antialias=True),
            transforms.RandomHorizontalFlip(),
            transforms.RandomApply([color], p=0.8),
            transforms.RandomApply([blur_global], p=0.5),
            transforms.ToTensor(), normalize,
        ])
        self.local_transform = transforms.Compose([
            transforms.RandomResizedCrop(local_size, scale=(0.18, 0.55), ratio=(0.92, 1.08), antialias=True),
            transforms.RandomHorizontalFlip(),
            transforms.RandomApply([color], p=0.8),
            transforms.RandomApply([blur_local], p=0.5),
            transforms.ToTensor(), normalize,
        ])

    def _image(self, index):
        from PIL import Image

        if not self.slice_stack:
            with Image.open(self.samples[index]["path"]) as image:
                return image.convert("RGB")
        channels = []
        for member in self.triplets[index]:
            with Image.open(self.samples[member]["path"]) as image:
                channels.append(image.convert("L"))
        return Image.merge("RGB", channels)

    def __len__(self):
        return len(self.samples)

    def __getitem__(self, index):
        image = self._image(index)
        first = self.global_transform(image)
        locals_ = [self.local_transform(image) for _ in range(self.local_crops)]
        if self.cross_slice_global and self.neighbors[index]:
            second = self.global_transform(self._image(random.choice(self.neighbors[index])))
        else:
            second = self.global_transform(self._image(index))
        views = [first, second, *locals_]
        return views


def collate_views(batch):
    import torch

    return [torch.stack([item[view] for item in batch]) for view in range(len(batch[0]))]


class DINOHead:
    @staticmethod
    def build(in_dim, hidden_dim, bottleneck_dim, out_dim):
        import torch

        layers = [torch.nn.Linear(in_dim, hidden_dim), torch.nn.GELU(),
                  torch.nn.Linear(hidden_dim, hidden_dim), torch.nn.GELU(),
                  torch.nn.Linear(hidden_dim, bottleneck_dim)]
        mlp = torch.nn.Sequential(*layers)
        last = torch.nn.utils.weight_norm(torch.nn.Linear(bottleneck_dim, out_dim, bias=False))
        last.weight_g.data.fill_(1.0)
        return torch.nn.Sequential(mlp, torch.nn.LayerNorm(bottleneck_dim), last)


class DinoNetwork:
    def __init__(self, backbone, head):
        import torch

        self.module = torch.nn.Module()
        self.module.add_module("backbone", backbone)
        self.module.add_module("head", head)

    @property
    def parameters(self):
        return self.module.parameters()

    def forward(self, pixels):
        output = self.module.backbone(pixel_values=pixels).last_hidden_state[:, 0]
        return self.module.head(output)


def cosine_momentum(base: float, step: int, total_steps: int) -> float:
    progress = min(1.0, step / max(1, total_steps))
    return 1.0 - (1.0 - base) * (math.cos(math.pi * progress) + 1.0) / 2.0


def update_teacher(teacher, student, momentum):
    with __import__("torch").no_grad():
        for teacher_param, student_param in zip(teacher.parameters, student.parameters):
            teacher_param.data.mul_(momentum).add_(student_param.data, alpha=1.0 - momentum)


def dino_loss(student_views, teacher_views, center, student_temp, teacher_temp):
    import torch

    student_log_probs = [torch.log_softmax(view.float() / student_temp, dim=-1) for view in student_views]
    teacher_probs = [torch.softmax((view.float() - center) / teacher_temp, dim=-1).detach()
                     for view in teacher_views]
    losses = []
    for teacher_index, teacher_prob in enumerate(teacher_probs):
        for student_index, student_log_prob in enumerate(student_log_probs):
            if student_index == teacher_index:
                continue
            losses.append(torch.sum(-teacher_prob * student_log_prob, dim=-1).mean())
    if not losses:
        raise ValueError("DINO needs at least two student/teacher views")
    return torch.stack(losses).mean()


def save_checkpoint(output: Path, student, teacher, optimizer, center, report):
    import torch

    output.mkdir(parents=True, exist_ok=True)
    backbone = output / "backbone"
    backbone.mkdir(exist_ok=True)
    student.module.backbone.save_pretrained(backbone, safe_serialization=True)
    teacher_backbone = output / "teacher-backbone"
    teacher_backbone.mkdir(exist_ok=True)
    teacher.module.backbone.save_pretrained(teacher_backbone, safe_serialization=True)
    (backbone / "preprocessor_config.json").write_text(json.dumps({
        "do_resize": True, "do_center_crop": True, "size": {"shortest_edge": report["globalSize"]},
        "crop_size": {"height": report["globalSize"], "width": report["globalSize"]},
        "do_rescale": True, "rescale_factor": 1 / 255, "do_normalize": True,
        "image_mean": list(MEAN), "image_std": list(STD), "do_convert_rgb": True,
    }, indent=2) + "\n", encoding="utf-8")
    state_path = output / "training-state.pt"
    temporary_state = output / ".training-state.pt.tmp"
    torch.save({"head": student.module.head.state_dict(), "teacherHead": teacher.module.head.state_dict(),
                "center": center.cpu(), "optimizer": optimizer.state_dict(), "report": report,
                "rng": {"python": random.getstate(), "numpy": np.random.get_state(),
                        "torch": torch.get_rng_state(), "torchCuda": torch.cuda.get_rng_state_all()}}, temporary_state)
    temporary_state.replace(state_path)
    report["studentBackboneSHA256"] = sha256_file(backbone / "model.safetensors")
    report_path = output / "training-report.json"
    temporary_report = output / ".training-report.json.tmp"
    temporary_report.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    temporary_report.replace(report_path)


def train(args):
    import torch
    from torch.utils.data import DataLoader
    from transformers import AutoModel

    if not torch.cuda.is_available():
        raise ValueError("CUDA is required for CT self-distillation")
    if args.global_size % 14 or args.local_size % 14:
        raise ValueError("global-size and local-size must be divisible by the ViT patch size 14")
    if args.max_training_seconds < 1 or args.checkpoint_every_steps < 1:
        raise ValueError("training time limit and checkpoint interval must be positive")
    if bool(args.run_binding_sha256) != bool(args.source_split_sha256):
        raise ValueError("run binding and source split binding must be supplied together")
    if args.output_dir.exists() and not args.resume_dir and any(args.output_dir.iterdir()):
        raise ValueError("output directory already contains a candidate; use a bound resume")
    seed_everything(args.seed)
    rows, samples = load_rows(args.manifest, "gallery", args.max_samples)
    model_config = json.loads((args.init_model_dir / "config.json").read_text(encoding="utf-8"))
    if model_config.get("model_type") != "dinov2" or model_config.get("hidden_size") != 768:
        raise ValueError("the initialization model is not the expected DINOv2 ViT-B backbone")
    student_backbone = AutoModel.from_pretrained(args.init_model_dir, local_files_only=True)
    teacher_backbone = copy.deepcopy(student_backbone)
    student = DinoNetwork(student_backbone, DINOHead.build(768, args.hidden_dim, args.bottleneck_dim, args.out_dim))
    teacher = DinoNetwork(teacher_backbone, DINOHead.build(768, args.hidden_dim, args.bottleneck_dim, args.out_dim))
    teacher.module.load_state_dict(student.module.state_dict())
    resume_state = None
    if args.resume_dir:
        resume_state_path = args.resume_dir / "training-state.pt"
        if not resume_state_path.is_file():
            raise ValueError("resume-dir is missing training-state.pt")
        if args.init_model_dir.resolve() != (args.resume_dir / "backbone").resolve():
            raise ValueError("init-model-dir must be the student backbone inside resume-dir")
        resume_state = torch.load(resume_state_path, map_location="cpu", weights_only=False)
        previous_report = resume_state.get("report") or {}
        if previous_report.get("embeddingDimension") != 768 or previous_report.get("outDim") != args.out_dim:
            raise ValueError("resume checkpoint dimensions do not match current DINO head")
        validate_resume_binding(previous_report, sha256_file(args.manifest),
                                args.run_binding_sha256, args.source_split_sha256)
        student.module.head.load_state_dict(resume_state["head"])
        teacher_backbone_path = args.resume_dir / "teacher-backbone"
        teacher_backbone_reset = False
        if not (teacher_backbone_path / "model.safetensors").is_file():
            # The first run predates teacher-backbone persistence; continue from
            # the student weights and record that the EMA state was reset.
            teacher_backbone_path = args.resume_dir / "backbone"
            teacher_backbone_reset = True
        if not (teacher_backbone_path / "model.safetensors").is_file():
            raise ValueError("resume-dir is missing a student or EMA teacher backbone")
        previous_teacher = AutoModel.from_pretrained(teacher_backbone_path, local_files_only=True)
        teacher.module.backbone.load_state_dict(previous_teacher.state_dict())
        del previous_teacher
        teacher.module.head.load_state_dict(resume_state["head"] if teacher_backbone_reset
                                            else resume_state["teacherHead"])
        rng_state = resume_state.get("rng")
        if rng_state:
            random.setstate(rng_state["python"])
            np.random.set_state(rng_state["numpy"])
            torch.set_rng_state(rng_state["torch"])
            if rng_state.get("torchCuda"):
                torch.cuda.set_rng_state_all(rng_state["torchCuda"])
    else:
        teacher_backbone_reset = False
    started = time.monotonic()
    student.module.cuda().train()
    teacher.module.cuda().eval()
    for parameter in teacher.parameters:
        parameter.requires_grad_(False)
    dataset = MultiCropDataset(samples, args.global_size, args.local_size, args.local_crops, args.seed,
                               cross_slice_global=args.cross_slice_global,
                               slice_stack=args.slice_stack)
    loader = DataLoader(dataset, batch_size=args.batch_size, shuffle=True, drop_last=True,
                        num_workers=args.workers, pin_memory=True, persistent_workers=args.workers > 0,
                        collate_fn=collate_views)
    steps_per_epoch = len(loader)
    total_steps = args.epochs * max(1, steps_per_epoch)
    optimizer = torch.optim.AdamW(student.parameters, lr=args.learning_rate, weight_decay=args.weight_decay)
    if resume_state and resume_state.get("optimizer") and not args.reset_optimizer_on_resume:
        optimizer.load_state_dict(resume_state["optimizer"])
    for group in optimizer.param_groups:
        group["lr"] = args.learning_rate
        group["weight_decay"] = args.weight_decay
    scaler = torch.amp.GradScaler("cuda", enabled=args.amp == "fp16")
    center = torch.zeros(1, args.out_dim, device="cuda")
    if resume_state and not teacher_backbone_reset and resume_state.get("center") is not None:
        center.copy_(resume_state["center"].to("cuda"))
    losses = []
    completed_steps = int((resume_state or {}).get("report", {}).get("steps", 0))
    if completed_steps < 0 or completed_steps > total_steps:
        raise ValueError("resume checkpoint step count is outside the frozen training schedule")
    budget_exhausted = False
    for epoch in range(args.epochs):
        for batch_index, batch in enumerate(loader):
            global_step = epoch * steps_per_epoch + batch_index
            if global_step < completed_steps:
                continue
            if global_step >= total_steps:
                break
            if time.monotonic() - started >= args.max_training_seconds:
                budget_exhausted = True
                break
            views = [view.cuda(non_blocking=True) for view in batch]
            with torch.autocast("cuda", dtype=torch.bfloat16 if args.amp == "bf16" else torch.float16,
                                enabled=args.amp != "off"):
                student_outputs = [student.forward(view) for view in views]
                teacher_outputs = [teacher.forward(view) for view in views[:2]]
                loss = dino_loss(student_outputs, teacher_outputs, center, args.student_temp, args.teacher_temp)
            if not torch.isfinite(loss):
                raise ValueError(f"non-finite DINO loss at step {global_step}")
            optimizer.zero_grad(set_to_none=True)
            scaler.scale(loss).backward()
            scaler.unscale_(optimizer)
            torch.nn.utils.clip_grad_norm_(student.parameters, args.grad_clip)
            scaler.step(optimizer)
            scaler.update()
            momentum = cosine_momentum(args.teacher_momentum, global_step + 1, total_steps)
            update_teacher(teacher, student, momentum)
            with torch.no_grad():
                center.mul_(args.center_momentum).add_(torch.cat(teacher_outputs).float().mean(0, keepdim=True),
                                                         alpha=1.0 - args.center_momentum)
            losses.append(float(loss.detach().cpu()))
            current_steps = global_step + 1
            elapsed = time.monotonic() - started
            if current_steps % args.log_every == 0 or current_steps == total_steps:
                print(json.dumps({"epoch": epoch + 1, "step": current_steps, "totalSteps": total_steps,
                                  "loss": round(losses[-1], 6), "meanLoss": round(float(np.mean(losses[-args.log_every:])), 6),
                                  "teacherMomentum": round(momentum, 6),
                                  "elapsedSeconds": round(elapsed, 1)}), flush=True)
            if current_steps % args.checkpoint_every_steps == 0:
                checkpoint = {
                    "schema": "lesion-ct-rad-dino-style-training-v1", "technicalOnly": True,
                    "clinicalUsePermitted": False, "manifestSHA256": sha256_file(args.manifest),
                    "runBindingSha256": args.run_binding_sha256,
                    "sourceSplitSha256": args.source_split_sha256, "steps": current_steps,
                    "totalSteps": total_steps, "stepsPerEpoch": steps_per_epoch,
                    "trainingComplete": False, "trainingStatus": "CHECKPOINTED",
                    "trainingElapsedSeconds": elapsed, "seed": args.seed,
                    "globalSize": args.global_size, "localSize": args.local_size,
                    "embeddingDimension": 768, "outDim": args.out_dim,
                }
                save_checkpoint(args.output_dir, student, teacher, optimizer, center, checkpoint)
        if budget_exhausted:
            break
    report = {
        "schema": "lesion-ct-rad-dino-style-training-v1", "technicalOnly": True,
        "clinicalUsePermitted": False, "method": "DINO-style multi-crop CT self-distillation with EMA teacher",
        "initialization": {"directory": str(args.init_model_dir),
                            "modelSHA256": args.initialization_sha256 or sha256_file(args.init_model_dir / "model.safetensors"),
                            "modality": "CT-domain self-supervised student backbone" if args.resume_dir
                            else "2D chest X-ray public checkpoint used only for initialization"},
        "resumedFrom": str(args.resume_dir) if args.resume_dir else None,
        "resumeReportSHA256": sha256_file(args.resume_dir / "training-report.json") if args.resume_dir else None,
        "teacherBackboneResetOnResume": teacher_backbone_reset,
        "teacherHeadResetOnResume": teacher_backbone_reset,
        "centerResetOnResume": teacher_backbone_reset,
        "optimizerResetOnResume": bool(args.resume_dir and args.reset_optimizer_on_resume),
        "manifestSHA256": sha256_file(args.manifest), "partition": "gallery",
        "trainPatients": len({row["subjectId"] for row in rows}), "trainLesions": len(rows),
        "trainCropSamples": len(samples), "trainLesionsUsed": len({sample["caseId"] for sample in samples}),
        "globalSize": args.global_size, "localSize": args.local_size,
        "localCrops": args.local_crops, "batchSize": args.batch_size, "epochs": args.epochs,
        "crossSliceGlobal": args.cross_slice_global,
        "sliceStack": args.slice_stack,
        "crossSliceEligibleSamples": sum(bool(neighbors) for neighbors in dataset.neighbors),
        "steps": completed_steps + len(losses), "totalSteps": total_steps, "stepsPerEpoch": steps_per_epoch,
        "embeddingDimension": 768, "outDim": args.out_dim,
        "learningRate": args.learning_rate, "teacherMomentumStart": args.teacher_momentum,
        "centerMomentum": args.center_momentum, "studentTemperature": args.student_temp,
        "teacherTemperature": args.teacher_temp, "amp": args.amp, "seed": args.seed,
        "lossFirst": (resume_state or {}).get("report", {}).get("lossFirst") or (losses[0] if losses else None),
        "lossLast": losses[-1] if losses else (resume_state or {}).get("report", {}).get("lossLast"),
        "runBindingSha256": args.run_binding_sha256, "sourceSplitSha256": args.source_split_sha256,
        "trainingComplete": completed_steps + len(losses) >= total_steps,
        "trainingStatus": "COMPLETE" if completed_steps + len(losses) >= total_steps else "BUDGET_EXHAUSTED",
        "trainingElapsedSeconds": round(time.monotonic() - started, 2),
        "checkpointIntervalSteps": args.checkpoint_every_steps,
        "resumeStepStart": completed_steps,
        "resumeBitwiseIdentical": False if args.resume_dir else None,
        "resumeCheckpointSha256": sha256_file(args.resume_dir / "training-state.pt") if args.resume_dir else None,
        "activeIndexModified": False, "productionModelModified": False,
        "limitations": ["Self-supervised training has no clinical relevance labels.",
                         "The phase-one public initialization checkpoint was trained on 2D chest X-ray, then adapted on gallery CT crops.",
                         "Three adjacent axial slices are encoded as channels when sliceStack is true; this is 2.5D, not a 3D CT encoder."
                         if args.slice_stack else "Only a central axial 2D crop is used; this is not a 3D CT encoder.",
                         "The locked technical proxy is not pathology or clinical retrieval performance."],
    }
    save_checkpoint(args.output_dir, student, teacher, optimizer, center, report)
    return report


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--manifest", type=Path, required=True)
    parser.add_argument("--init-model-dir", type=Path, required=True)
    parser.add_argument("--resume-dir", type=Path, default=None)
    parser.add_argument("--reset-optimizer-on-resume", action="store_true")
    parser.add_argument("--output-dir", type=Path, required=True)
    parser.add_argument("--epochs", type=int, default=3)
    parser.add_argument("--batch-size", type=int, default=4)
    parser.add_argument("--workers", type=int, default=4)
    parser.add_argument("--global-size", type=int, default=224)
    parser.add_argument("--local-size", type=int, default=98)
    parser.add_argument("--local-crops", type=int, default=4)
    parser.add_argument("--cross-slice-global", action="store_true")
    parser.add_argument("--slice-stack", action="store_true",
                        help="encode previous/current/next axial crops as the three input channels")
    parser.add_argument("--hidden-dim", type=int, default=2048)
    parser.add_argument("--bottleneck-dim", type=int, default=256)
    parser.add_argument("--out-dim", type=int, default=8192)
    parser.add_argument("--learning-rate", type=float, default=1e-5)
    parser.add_argument("--weight-decay", type=float, default=1e-4)
    parser.add_argument("--teacher-momentum", type=float, default=0.996)
    parser.add_argument("--center-momentum", type=float, default=0.9)
    parser.add_argument("--student-temp", type=float, default=0.1)
    parser.add_argument("--teacher-temp", type=float, default=0.04)
    parser.add_argument("--grad-clip", type=float, default=3.0)
    parser.add_argument("--amp", choices=("bf16", "fp16", "off"), default="bf16")
    parser.add_argument("--max-samples", type=int, default=0, help="smoke limit; zero means all gallery crops")
    parser.add_argument("--max-training-seconds", type=int, default=10800)
    parser.add_argument("--checkpoint-every-steps", type=int, default=500)
    parser.add_argument("--run-binding-sha256", default="")
    parser.add_argument("--source-split-sha256", default="")
    parser.add_argument("--initialization-sha256", default="")
    parser.add_argument("--log-every", type=int, default=10)
    parser.add_argument("--seed", type=int, default=20261006)
    args = parser.parse_args()
    if args.epochs < 1 or not 1 <= args.batch_size <= 32 or not 0 <= args.workers <= 16:
        parser.error("invalid epochs, batch-size, or workers")
    if args.local_crops < 1 or args.out_dim < 128:
        parser.error("invalid local-crops or out-dim")
    report = train(args)
    print(json.dumps({"outputDir": str(args.output_dir), "steps": report["steps"],
                      "lossFirst": report["lossFirst"], "lossLast": report["lossLast"]}, ensure_ascii=False))


if __name__ == "__main__":
    main()
