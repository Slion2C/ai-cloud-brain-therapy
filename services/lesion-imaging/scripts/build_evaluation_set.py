"""Build an auditable identity-labelled retrieval evaluation set.

This command only turns already reviewed case records into a manifest.  It does
not declare that different LIDC patients are clinically similar.  The exact
same case receives a technical identity label; cross-patient labels remain
explicitly pending clinical adjudication until a qualified reviewer supplies
them.
"""

import argparse
import json
from pathlib import Path


def build(rows):
    if not isinstance(rows, list) or not rows:
        raise ValueError("manifest 必须是非空数组")
    cases = {}
    for row in rows:
        if not isinstance(row, dict):
            raise ValueError("manifest 行格式无效")
        for key in ("caseId", "subjectId", "evidenceId"):
            if not row.get(key):
                raise ValueError(f"manifest 缺少 {key}")
        case_id = row["caseId"]
        if case_id in cases and cases[case_id]["subjectId"] != row["subjectId"]:
            raise ValueError(f"病例关联了多个患者: {case_id}")
        cases.setdefault(case_id, {"caseId": case_id, "subjectId": row["subjectId"], "evidenceIds": []})
        cases[case_id]["evidenceIds"].append(row["evidenceId"])
    candidate_cases = sorted(cases.values(), key=lambda item: item["caseId"])
    queries = []
    for row in rows:
        query_id = f"{row['caseId']}::{row['evidenceId']}"
        labels = []
        for case in candidate_cases:
            exact = case["caseId"] == row["caseId"]
            labels.append({
                "caseId": case["caseId"],
                "relevance": 2 if exact else 0,
                "labelSource": "SOURCE_IDENTITY",
                "labelStatus": "TECHNICAL_IDENTITY_ONLY" if exact else "PENDING_CLINICAL_ADJUDICATION",
                "labelMeaning": "同一公开病灶证据" if exact else "尚无经审核的跨患者相关性标签",
            })
        queries.append({
            "queryId": query_id,
            "queryCaseId": row["caseId"],
            "queryEvidenceId": row["evidenceId"],
            "querySubjectId": row["subjectId"],
            "split": "evaluation",
            "excludedSubjectIds": [row["subjectId"]],
            "labels": labels,
            "clinicalUse": False,
        })
    return {
        "schema": "lesion-rag-evaluation-v1",
        "purpose": "TECHNICAL_IDENTITY_AND_PATIENT_ISOLATION",
        "clinicalEvaluation": False,
        "candidateCases": candidate_cases,
        "queries": queries,
        "labelPolicy": {
            "exactIdentity": "same caseId/evidenceId is a technical positive only",
            "crossPatient": "PENDING_CLINICAL_ADJUDICATION until a qualified reviewer labels relevance",
            "patientIsolation": "querySubjectId is always excluded before ranking and metrics",
        },
    }


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--manifest", required=True, help="已审核病例 manifest JSON")
    parser.add_argument("--output", required=True)
    args = parser.parse_args()
    rows = json.loads(Path(args.manifest).read_text(encoding="utf-8"))
    dataset = build(rows)
    Path(args.output).write_text(json.dumps(dataset, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"写入 {len(dataset['queries'])} 个查询、{len(dataset['candidateCases'])} 个病例；跨患者标签仍待临床审核")


if __name__ == "__main__":
    main()

