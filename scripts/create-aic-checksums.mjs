// Create a reproducibility manifest for AIC materials without reading patient data.
// Usage: node scripts/create-aic-checksums.mjs [output.json]
import { createHash } from 'node:crypto'
import { readFileSync, readdirSync, statSync, writeFileSync, mkdirSync } from 'node:fs'
import { dirname, relative, resolve } from 'node:path'

const root = resolve(process.cwd())
const output = resolve(process.argv[2] || 'artifacts/aic-evaluation/checksums.json')
const roots = [
  'docs/evaluation/aic',
  'scripts/evaluate-aic-platform.mjs',
  'scripts/create-aic-checksums.mjs',
  'scripts/verify-aic-p0.mjs',
  'scripts/verify-aic-clinical-release.mjs',
  'scripts/validate-aic-schemas.mjs',
  'scripts/tests',
  'scripts/ci',
  '.github/workflows/aic-p0.yml',
  'deploy/.env.aic-evaluation.example',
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

function sha256(path) {
  return createHash('sha256').update(readFileSync(path)).digest('hex')
}

const files = roots.flatMap(filesUnder).sort()
const manifest = {
  schema: 'aic-checksums-v1',
  generatedAt: new Date().toISOString(),
  files: Object.fromEntries(files.map(path => [relative(root, path).replaceAll('\\', '/'), sha256(path)])),
}
mkdirSync(dirname(output), { recursive: true })
writeFileSync(output, JSON.stringify(manifest, null, 2) + '\n', 'utf8')
console.log(JSON.stringify({ output, fileCount: files.length }))
