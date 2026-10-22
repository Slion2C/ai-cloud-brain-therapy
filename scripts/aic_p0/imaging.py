"""Conservative, model-specific independence audit; absence of a match is unknown."""
from __future__ import annotations

from collections import Counter, defaultdict
from pathlib import Path

from .core import digest, now, public_base, read, write


def inventory(source, output):
    data = read(source)
    if data.get("schema") != "aic-p0-imaging-inventory-v1":
        raise ValueError("INVALID_IMAGING_INVENTORY_SCHEMA")
    patients = data["patients"]
    duplicate_fields = {field: Counter(str(p.get(field)) for p in patients if p.get(field))
                        for field in ("patientId", "seriesId", "roiId", "fileSha256")}
    owners = defaultdict(set)
    for patient in patients:
        for field in ("seriesIds", "roiIds", "fileSha256s"):
            for identity in patient.get(field, []):
                owners[(field, identity)].add(patient["patientId"])
    models = []
    for model in data["models"]:
        reasons = Counter()
        eligible = []
        for patient in patients:
            blocked = []
            if patient.get("authorization") != "VERIFIED":
                blocked.append("AUTHORIZATION_UNVERIFIED")
            if patient.get("identityComplete") is not True:
                blocked.append("PATIENT_IDENTITY_INCOMPLETE")
            if patient.get("annotationStatus") != "HUMAN_VERIFIED":
                blocked.append("HUMAN_ANNOTATION_MISSING")
            if any(duplicate_fields[f][str(patient.get(f))] > 1 for f in duplicate_fields if patient.get(f)):
                blocked.append("DUPLICATE_IDENTITY_OR_FILE")
            if any(len(owners[(f, identity)]) > 1 for f in ("seriesIds", "roiIds", "fileSha256s") for identity in patient.get(f, [])):
                blocked.append("CROSS_PATIENT_SERIES_ROI_OR_FILE")
            history = patient.get("modelHistory", {}).get(model["id"], {})
            if history.get("trainingMembership") == "OVERLAP":
                blocked.append("KNOWN_TRAINING_OVERLAP")
            elif history.get("trainingMembership") != "VERIFIED_DISJOINT" or not history.get("trainingEvidenceSha256"):
                blocked.append("TRAINING_MEMBERSHIP_UNKNOWN")
            if history.get("historicalTestUse") is not False or not history.get("historyEvidenceSha256"):
                blocked.append("HISTORICAL_TEST_USE_OR_UNKNOWN")
            if blocked:
                reasons.update(set(blocked))
            else:
                eligible.append(patient["patientId"])
        models.append({"modelId": model["id"], "modelVersion": model.get("version", "UNKNOWN"),
                       "stage": model["stage"], "patients": len(patients), "eligible": len(eligible),
                       "eligibleSetSha256": digest(sorted(eligible)), "blockingCounts": dict(reasons),
                       "status": "ELIGIBLE_FOR_NEW_FREEZE" if eligible else "BLOCKED_NO_INDEPENDENT_COHORT"})
    report = {**public_base("aic-p0-imaging-audit-v1", data.get("binding")), "createdAt": now(),
              "inventorySha256": digest(data), "models": models,
              "knownPublishedFoldOverlap": data.get("knownPublishedFoldOverlap"),
              "gpu": data.get("gpu", {"status": "UNKNOWN"}),
              "reviewPairs": {"required": 300, "repeatRequired": 30,
                              "available": data.get("reviewPairsAvailable", 0),
                              "eligibleForFullLibraryRecall": False},
              "clinicalStatus": "UNSCORABLE",
              "requiredResources": ["Documented training manifests for every model and stage",
                                    "Independent authorized patients with verified identities and annotations",
                                    "Two radiologists plus an independent adjudicator", "Verified GPU tunnel"]}
    write(output, report)
    return report
