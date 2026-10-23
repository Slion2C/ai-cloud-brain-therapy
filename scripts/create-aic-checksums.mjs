// Create a reproducibility manifest for AIC materials without reading patient data.
// Usage: node scripts/create-aic-checksums.mjs [output.json]
import { createHash } from 'node:crypto'
import { readFileSync, readdirSync, statSync, writeFileSync, mkdirSync } from 'node:fs'
import { dirname, relative, resolve } from 'node:path'

const root = resolve(process.cwd())
const output = resolve(process.argv[2] || 'artifacts/aic-evaluation/checksums.json')
const roots = [
  'docs/evaluation/aic',
  'artifacts/aic-evaluation/public-evidence-freeze-report.json',
  'artifacts/aic-evaluation/training-overlap-report.json',
  'artifacts/aic-evaluation/ai-simulated-review-report.json',
  'artifacts/aic-evaluation/dataset-staging/vindr-mietic-deployment.json',
  'artifacts/aic-evaluation/imported-dataset-audit-report.json',
  'artifacts/aic-evaluation/platform-report.json',
  'artifacts/aic-evaluation/gate-ablation-technical-report.json',
  'artifacts/aic-evaluation/gate-ablation-run.json',
  'scripts/evaluate-aic-platform.mjs',
  'scripts/lib',
  'scripts/create-aic-checksums.mjs',
  'scripts/verify-aic-p0.mjs',
  'scripts/verify-aic-clinical-release.mjs',
  'scripts/validate-aic-schemas.mjs',
  'scripts/prepare_aic_evidence.py',
  'scripts/audit_aic_training_overlap.py',
  'scripts/audit_imported_aic_datasets.py',
  'scripts/run_aic_simulated_review.py',
  'scripts/run_gate_ablation.py',
  'scripts/tests',
  'scripts/ci',
  '.github/workflows/aic-p0.yml',
  'deploy/.env.aic-evaluation.example',
  'deploy/docker-compose.lesion.yml',
  'deploy/docker-compose.lesion-vm.yml',
  'deploy/lesion.env.example',
  'services/lesion-imaging/scripts',
  'services/lesion-imaging/lesion',
  'backend/common-service-lib/src/main/java/com/cloudbrain/common/ai',
  'backend/ai-service/src/main/java/com/cloudbrain/ai/security',
  'backend/ai-service/src/main/java/com/cloudbrain/ai/consult/service',
  'backend/ai-service/src/main/java/com/cloudbrain/clinicalai',
  'backend/ai-service/src/main/java/com/cloudbrain/examai',
  'backend/ai-service/src/main/java/com/cloudbrain/ai/lab',
  'backend/ai-service/src/main/java/com/cloudbrain/triage/dto',
  'backend/ai-service/src/main/java/com/cloudbrain/ai/internal/service',
  'backend/business-service/src/main/java/com/cloudbrain/triage/dto',
  'backend/business-service/src/main/java/com/cloudbrain/medicalrecord/service',
  'backend/inspection-service/src/main/java/com/cloudbrain/training',
  'backend/inspection-service/src/main/java/com/cloudbrain/examlesion/LesionGatewayClient.java',
  'backend/inspection-service/src/main/java/com/cloudbrain/examlesion/ExamLesionWorkflow.java',
  'backend/admin-service/src/main/resources/db/migration/V73__training_capture_worker_lease.sql',
  'frontend/doctor-workstation/src/components/EvidenceGateBadge.vue',
  'frontend/doctor-workstation/src/components/exam/ExamAiWorkspace.vue',
  'frontend/doctor-workstation/src/components/lab/LabTaskPanel.vue',
  'frontend/doctor-workstation/src/types/index.ts',
  'frontend/doctor-workstation/src/types/examAi.ts',
  'frontend/doctor-workstation/src/types/lab.ts',
  'frontend/doctor-workstation/src/views/AiRecordsView.vue',
  'frontend/doctor-workstation/src/views/PatientDetailView.vue',
  'frontend/doctor-workstation/src/views/PrescriptionReviewView.vue',
  'frontend/doctor-workstation/src/views/PrescriptionView.vue',
  'frontend/doctor-workstation/src/components/training',
  'frontend/doctor-workstation/src/components/exam/ExamLesionWorkspace.vue',
  'frontend/doctor-workstation/src/types/examLesion.ts',
  'frontend/doctor-workstation/src/views/TrainingManageView.vue',
]

function filesUnder(relativePath) {
  const absolute = resolve(root, relativePath)
  const stat = statSync(absolute)
  if (stat.isFile()) return [absolute]
  const files = []
  for (const entry of readdirSync(absolute, { withFileTypes: true })) {
    if (entry.name.startsWith('.') || entry.name === '__pycache__' || entry.name === 'node_modules' || entry.name === 'target') continue
    const child = resolve(absolute, entry.name)
    if (entry.isDirectory()) files.push(...filesUnder(relative(root, child)))
    else if (entry.isFile() && !entry.name.endsWith('.pyc')) files.push(child)
  }
  return files
}

// Git stores these text files with LF; canonicalize CRLF on checkout so the
// manifest matches the exact git index blob on every platform.
const TEXT_EXTENSIONS = new Set([
  '.java', '.vue', '.ts', '.js', '.mjs', '.py', '.md', '.json', '.yml', '.yaml',
  '.sh', '.sql', '.txt', '.properties', '.xml', '.toml', '.cfg', '.ini', '.csv',
  '.example',
])

function isTextFile(path) {
  const lower = path.toLowerCase()
  return TEXT_EXTENSIONS.has(lower.slice(lower.lastIndexOf('.')))
}

function sha256(path) {
  const buffer = readFileSync(path)
  const data = isTextFile(path) ? buffer.toString('utf8').replace(/\r\n/g, '\n') : buffer
  return createHash('sha256').update(data).digest('hex')
}

const files = roots.flatMap(filesUnder).sort()
const manifest = {
  schema: 'aic-checksums-v1',
  generatedAt: new Date().toISOString(),
  textLineEndings: 'LF',
  files: Object.fromEntries(files.map(path => [relative(root, path).replaceAll('\\', '/'), sha256(path)])),
}
mkdirSync(dirname(output), { recursive: true })
writeFileSync(output, JSON.stringify(manifest, null, 2) + '\n', 'utf8')
console.log(JSON.stringify({ output, fileCount: files.length }))
