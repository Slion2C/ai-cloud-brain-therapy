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
  'services/lesion-imaging/scripts',
  'services/lesion-imaging/lesion',
  'backend/common-service-lib/src/main/java/com/cloudbrain/common/ai',
  'backend/ai-service/src/main/java/com/cloudbrain/ai/security',
  'backend/ai-service/src/main/java/com/cloudbrain/ai/consult/service',
  'backend/ai-service/src/main/java/com/cloudbrain/clinicalai',
  'backend/ai-service/src/main/java/com/cloudbrain/examai',
  'backend/ai-service/src/main/java/com/cloudbrain/ai/internal/service',
  'frontend/doctor-workstation/src/components/EvidenceGateBadge.vue',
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
