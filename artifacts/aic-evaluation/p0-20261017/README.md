# AIC P0 real execution, 2026-10-17

Engineering status: `REAL_RUN_COMPLETE_REVIEW_HANDOFF_READY`.
Clinical status: `UNSCORABLE`; clinical release has not passed.

## Real candidates and paired gates

- Run `aic-p0-20261017-v4`, seed 42, historical test partitions retained.
- Triage 20, laboratory 10, prescription 10: 40 frozen candidates and 40 actual model request attempts; no failed or retried primary attempts.
- Model `Qwen/Qwen2.5-72B-Instruct`. Hosted weight revision and training membership remain unknown.
- All four groups share the same cohort and candidate hashes. Candidate generation is not repeated for ablation or replay.
- `none`: 40 `READY_FOR_REVIEW`. Each other group: 10 `BLOCKED`, 30 `REVIEW_REQUIRED`. These are engineering gate states, not adjudicated clinical safety labels. This cohort does not distinguish the three gated policies by outcome count.
- Full-policy output parity is checked. Triage has aggregate evidence only; keyword retrieval was used to avoid vector-store writes. These results do not validate claim entailment or full hybrid retrieval.
- Initial timing measured gate decision projection. A separate offline replay recalculates the production policy without models, database access or networking. `report.json` distinguishes original projection times from replay computation; cold replay timings do not establish production latency or cost savings.
- Clinical metrics are null. The existing adapter retains all 40 denominator rows and reports `EXPECTED_FIELDS_INVALID` because human reference fields are deliberately pending; this does not mean candidate generation failed.

## Private evidence and preliminary runs

Private VM base: `/data/aic-p0/aic-p0-20261017-v4`.
Review delivery: `run/reviews/delivery/<domain>/<A|B>/`.
Only distribute the assigned reviewer directory, including necessary preview media. Keep model candidates, identity maps and keys private.

The full database and target deployment files were backed up before clone creation. Evaluation used a restricted clone account, no HTTP listener, no migrations and no clinical scheduler. Production image identity was checked; evaluation workers were stopped. Archive hash and size are in `private-archive-receipt.json`.

The original archive/release is preserved alongside the later replay-inclusive archive/release. `SHA256.json` validates the public JSON files; the repository-wide checksum manifest additionally covers this documentation and source.

Earlier runs are separately retained: v1 has 12 reserved attempts with unknown transport telemetry; v2 has 12 failed infrastructure attempts and zero confirmed calls; v3 has 6 real preliminary model calls. Those 6 calls are additional to the primary 40. Unknown v1 telemetry is not counted as zero actual calls or used in cost claims.

## Review handoff and external blockers

| Domain | Unique first-round tasks | A/B assignments pending | Role |
| --- | ---: | ---: | --- |
| Triage | 20 | 40 | Physician |
| Laboratory | 10 | 20 | Laboratory physician or physician |
| Prescription | 10 | 20 | Pharmacist |
| Imaging | 300 | 600 | Radiologist |

No qualified human reviewer is registered. Each domain needs two independent qualified reviewers and a third person for disagreements. Thirty imaging repeat pairs are planned; release/import requires an actual interval of at least seven days. They have not been completed. Register real credential evidence, distribute blinded role packages, import actual returns, resolve C adjudication, and rerun conversion/clinical validation after independence evidence is available.

Imaging inventory covers 859 candidate patients and 10 model/stage rows. No patient currently meets all requirements for a new independent freeze. The old 300-patient MONAI audit with 36 test overlaps remains unresolved and retained. Historical experiment inventories include seven training-stage records, including phases 5/6. A missing public training-list match is not evidence of independence.

The 300 relevance pairs support label preparation only, not full-library Recall. The GPU tunnel was restarting and the VM had no local model files at audit time. Required external resources are qualified reviewers, model-specific training/history evidence, independent authorized patients with verified identities and annotations, and a working GPU tunnel. Official competition rules remain pending; sample targets currently follow the project protocol.

## Files

The existing clinical release command still evaluates its separate clinical manifest/report inputs. Those inputs remain pending until audited references are available. Its missing clinical manifest or scored pairing is not evidence that this private engineering cohort or candidate pairing failed to run; this directory records those completed engineering checks separately.

`report.json` contains engineering counts, failures, timings and paired hashes. `gate-replay.json` records computation provenance and zero model calls. `compatibility.json` records the existing adapter/statistics result. `imaging-audit.json` preserves model-level blockers. `discipline-handoff.json` gives roles, task counts and return steps. `reproduction.json`, `release.json`, `private-archive-receipt.json` and `SHA256.json` bind the run to versions and archives.
