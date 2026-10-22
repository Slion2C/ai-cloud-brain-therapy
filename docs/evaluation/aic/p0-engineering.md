# AIC P0 first engineering release

This release provides a private reproducible experiment and offline review workflow. It does not authorize clinical claims. Hosted weight revisions and training membership remain `UNKNOWN`; missing human review or independence evidence keeps clinical results `UNSCORABLE`. Official competition rules have not been supplied; sample targets follow the project protocol.

## Boundaries

- No business HTTP endpoints, Flyway migrations, student submissions, scores or leaderboard changes.
- The Java entry point is outside the business component scan. Only explicitly imported generation, retrieval, rule and evidence components run. There is no web server or scheduler.
- A full database snapshot and deployment-file backup precede the clone. The evaluation database user can read only listed knowledge/configuration tables and insert metadata into the clone's `ai_call_log`. It has no privileges on the production database or cloned patient/clinical tables.
- Vector retrieval is disabled in this isolated profile because the production Chroma client can create collections. Production keyword fallback is reused and declared in the run. This is not a measurement of the full hybrid retrieval deployment.
- CPU imaging results remain `DEMO_ONLY`. No clinical labels, prompts, responses, media, identities or reviewer credentials are public artifacts.

## Reproduction

Build the dedicated classifier without changing the business JAR:

```sh
cd backend
mvn -pl ai-service -am -Paic-evaluation package
cd ..
python scripts/run_aic_p0.py build-info --output /private/build.json
```

On the VM create a new private `/data/aic-p0/<runId>` directory. Place `build.json`, the classifier as `runner.jar`, and a snapshot of the tools under `tools/`. `aic_p0_vm.py prepare --base ... --run-id ...` backs up deployment files and the database, creates a clone and least-privilege account, verifies frozen source file/license hashes, and writes private runtime configuration. `--reuse-base` can reuse a previously verified immutable backup/clone; it never promotes a production account to evaluation use. The VM helper is specific to the documented deployment/container names.

```sh
python tools/run_aic_p0.py freeze --input freeze-input.json --run-root run --run-id RUN_ID
python tools/run_aic_p0.py generate --run-root run --runner runner-argv.json --smoke-only --execute
python tools/run_aic_p0.py generate --run-root run --runner runner-argv.json --execute
python tools/run_aic_p0.py evaluate --run-root run --output aggregate-report.json
python tools/run_aic_p0.py export-compat --run-root run --statistics-runner statistics-argv.json
```

Run from the private base directory and use absolute paths in runner argv. Argv is a JSON array containing `{input}`, `{output}`, `{telemetry}`; no shell interpretation occurs. The Java runner has a `preflight=true` request mode that loads the same components without requesting a model. A successful preflight is not a model candidate.

The historical test partition is preserved. Seed 42 orders patients within each domain. Only one observation/workpackage per patient per domain is selected; the unselected rows remain in the original freeze. Targets are triage 20, lab 10 and prescription 10. Counts and shortfalls are explicit. Triage input is chief complaint only; source acuity/diagnosis/outcome is excluded. Lab uses the observed item/value/unit/reference range/source flag. Prescription uses recorded medications and available context; a recorded absence of allergy information is not interpreted as a negative allergy history. Source labels, AI simulated labels and reviewer references are separate files.

## Candidates and ablations

Every attempt reserves one possible model call before launch. The transport counter is persisted before sending the request, including failed requests. There are at most two attempts per case, two workers, and 80 total reservations. Missing telemetry is unknown, not zero. A timeout terminates the runner process group and its named isolated container. Failed attempts and fallbacks remain in the private archive and denominator.

The VM runner reuses at most two isolated JVMs through private file queues to avoid restarting Spring for each candidate. Each JVM handles one request at a time, resets its transport counter per request, and rejects paths outside the private mount. A restarted worker marks unfinished older jobs interrupted and never replays them automatically. Stop owned workers explicitly with `python tools/aic_p0_vm.py stop-workers --base PRIVATE_BASE` after generation; an idle worker also exits after five minutes. Worker startup/preflight is recorded separately and makes no model requests.

The cache binds model input, source locator/hash and all registered versions. A changed binding requires a new run; cached payload hashes are verified. A successful candidate is immutable. Resumption does not regenerate it or count replay as a model call. A production rule-only result is recorded as such with zero model calls.

| Method | Evidence checks |
| --- | --- |
| `none` | Access and patient/order scope checks remain active |
| `source_validity` | Also source identity, active state and medical review |
| `source_version` | Also version presence and conflicts |
| `claim_level` | Exact production evidence summary, including workflow limitations |

All four decisions are stored beside the same candidate and source snapshot; no method-specific candidate generation occurs. Full-strategy parity is checked before accepting a candidate. Full-strategy decisions are the production `EvidenceGateService` results, not a synthetic reimplementation. The triage aggregate envelope is shared through `TriageEvidencePolicy`; it has no claim-to-excerpt entailment and must not be presented as a claim-level validation success. Source validity/version baselines are evaluation-only classes. Gate state is an engineering outcome, not a clinical safe/unsafe label or permission to sign a prescription.

Raw critical-value and unsafe-medication predictions remain absent when the product does not emit those fields. An abnormal flag or uncovered drug is not a substitute. Generation latency, gate latency, real transport requests, failures and fallback counts are separate. No model-cost saving is inferred from replay.

The first frozen runner measured decision projection, including copying the already computed full-policy decision. That original timing is retained, not reported as isolated production policy cost. A separately hashed replay classifier recomputes the production policy on the same frozen evidence with no Spring context, database, credentials or network. It checks every method against the original decisions and writes a private sidecar plus an aggregate receipt. Its timings include cold execution and are not a microbenchmark of the production HTTP path:

```sh
python postprocess-tools/run_aic_p0.py replay-gates --run-root run --jar replay/runner.jar --runtime runtime.json
```

The updated `EvaluationGateReplay` also recomputes and checks the full production policy for future runs. The original generation JAR, tool snapshot, candidates and version binding remain immutable.

`export-compat` reuses `adapt_aic_predictions.py` and exports a private input for the existing Node statistics evaluator. Before human references exist the strict adapter correctly reports `UNSCORABLE`, with every frozen row retained. This is distinct from generation success. The four replay groups have zero physical model requests; candidate-generation calls are recorded separately. `aic_p0_statistics.py --configure --base ...` pins an official Node image and writes runner argv; execution has no network. Keep the evaluator and its `lib/` beside that helper. Once verified references are available, use the existing adapter/statistics contracts with the converted labels; no synthetic expectations are supplied to make clinical metrics run.

## Offline review handoff

```sh
python tools/aic_p0_imaging_prepare.py history --root LOCAL_HISTORY --output imaging-history.json
python tools/aic_p0_imaging_prepare.py prepare --manifest MANIFEST --history imaging-history.json --run-root run --output imaging
python tools/run_aic_p0.py inventory --input imaging/inventory.json --output imaging-audit.json
python tools/run_aic_p0.py export-review --run-root run --imaging-input imaging/review-tasks.json
python tools/run_aic_p0.py import-review --run-root run --submission returned.json --registry reviewer-registry.json
python tools/run_aic_p0.py export-repeats --run-root run --role A
python tools/run_aic_p0.py convert-labels --run-root run --domain lab --audit independence-audit.json --output clinical-labels-lab.json
```

Give each reviewer only their own `reviews/delivery/<domain>/<role>/` directory. Never distribute the whole run, keys, model candidates or the other reviewer's package. For adjudication distribute the C pack and its referenced previews. First-round packages contain observations and necessary context, not model predictions, methods, ranks or other answers. A/B task identifiers and orders are independently randomized. Imaging packets include source ROI/context previews and geometry, without source malignancy ratings as similarity labels.

Required roles: physician for triage; laboratory physician or physician for lab; pharmacist for prescriptions; radiologist for imaging. Register actual human reviewers with `id`, `human=true`, `status=VERIFIED`, `role`, `domains`, actual `verifiedAt`, and private `credentialEvidence` JSON plus its SHA-256. The empty registry example does not invent credentials. Verification must precede the annotation timestamp. Each confirmed task requires a structured answer, rationale and actual timezone-aware timestamp; null/unconfirmed fields remain pending. Import verifies the issued pack, task/context/source hashes, version and binding. It stores the original return and immutable import audit. Reimporting identical content is idempotent; changed content is a separate conflict version and cannot silently replace accepted evidence.

Different people must supply A and B. Disagreements generate C packages for a third person; unresolved disagreements cannot become clinical labels. Repeat packages get new task IDs and order. At least seven actual days must pass between the same person's original and repeat annotations; early returns fail import. Thirty imaging repeats are planned, not falsely recorded as completed or dated in advance. Source-only sampling supports label preparation, not full-library Recall.

`convert-labels` additionally requires a binding-matched independence audit with `trainingOverlap.status=VALIDATED`, `overlapCount=0`, `splitAudit.patientDisjoint=true`, and separately hashed `trainingEvidence` and `splitEvidence` files. It emits the existing v2 clinical contract and a provenance sidecar only after all domain tasks are resolved. Unknown hosted training membership currently blocks this conversion. Repeat annotations and any further clinical-release requirements still have to pass the existing validator/release gate; conversion alone does not grant release.

## Independent imaging audit

Each detector, encoder, fusion model and later training stage has its own row. The inventory retains existing source cohorts and historical experiment hashes. A new independent patient requires verified authorization, complete identity, human annotations, documented disjoint training membership and documented absence of historical testing for that model. No public training-list match is `UNKNOWN`, not `VERIFIED_DISJOINT`. Shared patient/series/ROI/file identities block a new freeze. Existing MONAI published-fold overlap and historical phase 5/6 usage remain visible. Unresolved extra local cohorts remain candidates with explicit blockers.

The current VM has no local model weights and its GPU tunnel is restarting. Reusing its old CT patients for private source-label review is allowed by the source license, but does not establish a new independent test cohort.

## Archival and recovery

`package --run-root run --output NEW_DIRECTORY` writes only aggregate reports, version/hash summaries, contribution handoffs and SHA-256 lists. The private run retains input maps, snapshots, candidates, every failed attempt, reviewer returns and audit history. Public output is constructed from an explicit aggregate projection, never by copying private JSON wholesale. Review/audit tools also record their own file hashes when deriving later artifacts.

Do not overwrite a run when code, input, model, knowledge or rules change. Keep the original backup and clone until review/reproduction is complete. Application rollback does not require a database rollback because no production schema/data was migrated. A stale `.operation.lock` requires checking its recorded process and stopping surviving evaluation containers before manually removing that specific lock; never recover by deleting attempts or candidates. Previous launch failures are retained as separate runs.

External blockers: real qualified A/B reviewers and a third adjudicator; seven-day repeat interval; training membership manifests for every relevant model; a genuinely independent authorized imaging cohort; a working GPU tunnel; official competition rules. Clinical release should continue to fail with accurate reasons while any required evidence is missing.

## Actual run receipt

See [the aggregate run handoff](../../../artifacts/aic-evaluation/p0-20261017/README.md) for the 2026-10-17 real run, reviewer counts, preserved preliminary attempts and remaining blockers. The VM-private archive contains the inputs and execution evidence; none of that private material is copied into this repository.
