<template>
  <div ref="host" class="clinical-scene neural-scene" aria-hidden="true">
    <div ref="canvasHost" class="clinical-canvas" aria-hidden="true"></div>

    <div class="journey-fallback" aria-hidden="true">
      <span class="fallback-path path-main"></span>
      <span class="fallback-path path-branch"></span>
      <span v-for="stage in positionedStages" :key="`fallback-${stage.id}`" class="fallback-node" :class="{ active: stage.id === activeStage }" :style="stage.style"><i></i></span>
    </div>

    <div class="scene-labels">
      <div v-for="stage in positionedStages" :key="stage.id" class="scene-label" :class="[{ active: stage.id === activeStage }, `role-${String(stage.role).toLowerCase()}`]" :style="stage.style">
        <strong>{{ stage.label }}</strong>
        <small>{{ roleLabel(stage.role) }} · {{ gateLabel(stage.gate) }}</small>
        <span class="evidence-pills"><em v-for="evidence in stage.evidence" :key="evidence">{{ evidence }}</em></span>
      </div>
    </div>

    <div class="scene-center-copy"><strong>AI 辅助判断</strong><small>证据汇聚 · 医生确认</small></div>
    <div class="scene-training-note"><strong>教学实训</strong><small>脱敏病例 · 独立教学流程</small></div>

    <!-- Compatibility vocabulary for existing consumers and screen-reader summaries. -->
    <span class="legacy-semantic-labels">症状 医学影像 检验结果 医生确认 AI + EVIDENCE 分诊建议 处方审核</span>

    <div class="scene-legend" aria-label="流程图例">
      <span><i class="legend-dot evidence"></i>证据流</span>
      <span><i class="legend-dot review"></i>人工复核</span>
      <span><i class="legend-dot output"></i>安全输出</span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import type * as Three from 'three'
import { careJourney, type CareStage, type CareStageId } from '@/data/careJourney'

const props = withDefaults(defineProps<{ activeStage?: CareStageId; stages?: readonly CareStage[] }>(), {
  activeStage: 'patient-consult',
  stages: () => careJourney,
})
const host = ref<HTMLDivElement | null>(null)
const canvasHost = ref<HTMLDivElement | null>(null)

type ScenePosition = { x: number; y: number; z: number; left: string; top: string }
type PositionStage = CareStage & { position: ScenePosition; style: { left: string; top: string } }

const positions: Record<CareStageId, ScenePosition> = {
  'patient-consult': { x: -5.2, y: 1.25, z: 0, left: '7%', top: '30%' },
  'ai-triage': { x: -3.45, y: 1.3, z: 0, left: '22%', top: '28%' },
  registration: { x: -1.75, y: 0.35, z: 0, left: '37%', top: '43%' },
  'doctor-consult': { x: 0.05, y: 0.95, z: 0, left: '52%', top: '31%' },
  'exam-lab': { x: 1.8, y: -0.75, z: 0, left: '66%', top: '62%' },
  'record-prescription': { x: 3.35, y: 0.65, z: 0, left: '79%', top: '38%' },
  'patient-records': { x: 5.05, y: -0.85, z: 0, left: '93%', top: '67%' },
}

const positionedStages = computed<PositionStage[]>(() => props.stages.map((stage) => ({ ...stage, position: positions[stage.id], style: { left: positions[stage.id].left, top: positions[stage.id].top } })))
const roleNames: Record<string, string> = { PATIENT: '患者', AI: 'AI 辅助', DOCTOR: '医生', EXAM: '影像/检验', LAB: '检验' }
function roleLabel(role: string) { return roleNames[role] ?? role }
function gateLabel(gate: string) { if (gate === 'READY_FOR_REVIEW') return '待医生确认'; if (gate === 'REVIEW_REQUIRED') return '需要复核'; if (gate === 'BLOCKED') return '已阻断'; return gate }

const palette = { patient: 0x65e4d1, ai: 0x9a86ef, doctor: 0xffb36c, evidence: 0x78a8ff, output: 0x7ee2d4, blocked: 0xff7676 }
function stageColor(stage: CareStage) { if (stage.gate === 'BLOCKED') return palette.blocked; if (stage.role === 'PATIENT') return palette.patient; if (stage.role === 'AI') return palette.ai; if (stage.role === 'DOCTOR') return palette.doctor; if (stage.role === 'EXAM' || stage.role === 'LAB') return palette.evidence; return palette.output }

let three: typeof import('three') | null = null
let renderer: Three.WebGLRenderer | null = null
let scene: Three.Scene | null = null
let camera: Three.PerspectiveCamera | null = null
let flowGroup: Three.Group | null = null
let nodeGroups = new Map<string, Three.Group>()
let lineMaterials: Three.LineBasicMaterial[] = []
let particles: Array<{ from: Three.Vector3; to: Three.Vector3; phase: number; speed: number }> = []
let flowGeometry: Three.BufferGeometry | null = null
let frameMaterial: Three.PointsMaterial | null = null
let animationFrame = 0
let resizeObserver: ResizeObserver | null = null
let pointerHandler: ((event: PointerEvent) => void) | null = null
let reducedMotion = false
let disposed = false

const edgeIds: Array<[CareStageId, CareStageId]> = [
  ['patient-consult', 'ai-triage'], ['ai-triage', 'registration'], ['registration', 'doctor-consult'],
  ['doctor-consult', 'exam-lab'], ['doctor-consult', 'record-prescription'], ['exam-lab', 'record-prescription'], ['record-prescription', 'patient-records'],
]
function vec(id: CareStageId) { const p = positions[id]; return new three!.Vector3(p.x, p.y, p.z) }

function makeNode(stage: CareStage) {
  const color = stageColor(stage); const radius = stage.id === 'doctor-consult' || stage.id === 'record-prescription' ? 0.24 : 0.18; const group = new three!.Group()
  const core = new three!.Mesh(new three!.SphereGeometry(radius, 18, 12), new three!.MeshBasicMaterial({ color, transparent: true, opacity: 0.98 }))
  const glow = new three!.Mesh(new three!.SphereGeometry(radius * 2.8, 14, 10), new three!.MeshBasicMaterial({ color, transparent: true, opacity: 0.16, depthWrite: false, blending: three!.AdditiveBlending }))
  const ring = new three!.Mesh(new three!.TorusGeometry(radius * 1.65, 0.012, 8, 32), new three!.MeshBasicMaterial({ color, transparent: true, opacity: 0.62, depthWrite: false }))
  ring.rotation.x = Math.PI / 2; group.add(glow, core, ring); const point = positions[stage.id]; group.position.set(point.x, point.y, point.z); nodeGroups.set(stage.id, group); return group
}
function makeEdge(fromId: CareStageId, toId: CareStageId) {
  const geometry = new three!.BufferGeometry().setFromPoints([vec(fromId), vec(toId)])
  const material = new three!.LineBasicMaterial({ color: palette.output, transparent: true, opacity: 0.34, depthWrite: false, blending: three!.AdditiveBlending }); lineMaterials.push(material); return new three!.Line(geometry, material)
}
function addParticles(fromId: CareStageId, toId: CareStageId, count = 4) { const from = vec(fromId); const to = vec(toId); for (let i = 0; i < count; i += 1) particles.push({ from, to, phase: i / count, speed: 0.0028 + (i % 3) * 0.0008 }) }
function createParticlePoints() {
  const positionsArray = new Float32Array(particles.length * 3); const colorsArray = new Float32Array(particles.length * 3); const color = new three!.Color(palette.patient)
  particles.forEach((particle, index) => { colorsArray[index * 3] = color.r; colorsArray[index * 3 + 1] = color.g; colorsArray[index * 3 + 2] = color.b; particle.from.clone().lerp(particle.to, particle.phase).toArray(positionsArray, index * 3) })
  flowGeometry = new three!.BufferGeometry(); flowGeometry.setAttribute('position', new three!.BufferAttribute(positionsArray, 3)); flowGeometry.setAttribute('color', new three!.BufferAttribute(colorsArray, 3)); frameMaterial = new three!.PointsMaterial({ size: 0.085, transparent: true, opacity: 0.9, depthWrite: false, vertexColors: true, blending: three!.AdditiveBlending }); return new three!.Points(flowGeometry, frameMaterial)
}
function updateParticles() {
  if (!flowGeometry) return; const attribute = flowGeometry.getAttribute('position') as Three.BufferAttribute
  particles.forEach((particle, index) => { particle.phase = (particle.phase + particle.speed) % 1; const eased = particle.phase * particle.phase * (3 - 2 * particle.phase); particle.from.clone().lerp(particle.to, eased).toArray(attribute.array as Float32Array, index * 3) }); attribute.needsUpdate = true
}
function applyActiveState() {
  nodeGroups.forEach((node, id) => { const active = id === props.activeStage; node.scale.setScalar(active ? 1.28 : 1); node.children.forEach((child, index) => { const material = (child as Three.Mesh).material as Three.MeshBasicMaterial; if (material?.opacity !== undefined) material.opacity = active ? (index === 0 ? 0.3 : 1) : (index === 0 ? 0.13 : 0.78) }) })
  lineMaterials.forEach((material, index) => { material.opacity = edgeIds[index].includes(props.activeStage) ? 0.78 : 0.26 })
}
function resize() { if (!host.value || !renderer || !camera) return; const width = Math.max(1, host.value.clientWidth); const height = Math.max(1, host.value.clientHeight); camera.aspect = width / height; camera.updateProjectionMatrix(); renderer.setSize(width, height, false) }
function renderFrame() { if (!renderer || !scene || !camera || !flowGroup) return; if (!reducedMotion) { flowGroup.rotation.y += 0.0008; flowGroup.rotation.x += 0.00012; updateParticles() }; renderer.render(scene, camera); if (!reducedMotion) animationFrame = window.requestAnimationFrame(renderFrame) }
function disposeScene(root: Three.Object3D) { root.traverse((object) => { const resource = object as Three.Mesh & { material?: Three.Material | Three.Material[] }; resource.geometry?.dispose(); if (resource.material) { const materials = Array.isArray(resource.material) ? resource.material : [resource.material]; materials.forEach((material) => material.dispose()) } }) }

onMounted(async () => {
  const element = host.value; if (!element) return
  reducedMotion = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ?? false; const smallScreen = window.matchMedia?.('(max-width: 700px)').matches ?? false
  if (reducedMotion || smallScreen) { element.classList.add('static'); return }
  try {
    three = await import('three'); if (disposed || !canvasHost.value) return
    renderer = new three.WebGLRenderer({ alpha: true, antialias: true, powerPreference: 'low-power' }); renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 1.5)); renderer.setClearColor(0x000000, 0); canvasHost.value.appendChild(renderer.domElement)
    scene = new three.Scene(); camera = new three.PerspectiveCamera(36, 1, 0.1, 100); camera.position.set(0, 0, 14); flowGroup = new three.Group(); flowGroup.scale.setScalar(0.9)
    const guide = new three.Mesh(new three.RingGeometry(5.9, 5.92, 96), new three.MeshBasicMaterial({ color: palette.output, transparent: true, opacity: 0.1, side: three.DoubleSide, depthWrite: false })); guide.rotation.x = 0.25; flowGroup.add(guide)
    props.stages.forEach((stage) => flowGroup!.add(makeNode(stage))); edgeIds.forEach(([from, to]) => { flowGroup!.add(makeEdge(from, to)); addParticles(from, to) }); flowGroup.add(createParticlePoints()); scene.add(flowGroup); applyActiveState()
    resize(); resizeObserver = new ResizeObserver(resize); resizeObserver.observe(element); pointerHandler = (event) => { if (!flowGroup || reducedMotion) return; flowGroup.rotation.z = (event.clientX / Math.max(window.innerWidth, 1) - 0.5) * 0.04; flowGroup.rotation.x = (event.clientY / Math.max(window.innerHeight, 1) - 0.5) * 0.025 }; window.addEventListener('pointermove', pointerHandler, { passive: true }); renderFrame()
  } catch { element.classList.add('unsupported') }
})
watch(() => props.activeStage, applyActiveState)
onUnmounted(() => { disposed = true; if (animationFrame) window.cancelAnimationFrame(animationFrame); if (pointerHandler) window.removeEventListener('pointermove', pointerHandler); resizeObserver?.disconnect(); if (flowGroup) disposeScene(flowGroup); flowGeometry = null; frameMaterial = null; particles = []; nodeGroups.clear(); lineMaterials = []; renderer?.dispose(); renderer?.domElement.remove(); renderer = null; scene = null; camera = null; flowGroup = null })
</script>

<style scoped>
.clinical-scene { position: absolute; inset: 0; z-index: 1; overflow: hidden; pointer-events: none; opacity: .88; mix-blend-mode: normal; }
.clinical-canvas, .clinical-canvas :deep(canvas) { position: absolute; inset: 0; width: 100%; height: 100%; display: block; }
.journey-fallback { position: absolute; inset: 0; opacity: 0; transition: opacity .3s ease; }
.journey-fallback .fallback-path { position: absolute; height: 1px; transform-origin: left center; background: linear-gradient(90deg, rgba(100, 229, 211, .64), rgba(123, 149, 255, .55)); box-shadow: 0 0 8px rgba(95, 224, 211, .5); }
.path-main { left: 7%; top: 35%; width: 75%; transform: rotate(5deg); }
.path-branch { left: 50%; top: 36%; width: 29%; transform: rotate(26deg); background: linear-gradient(90deg, rgba(255, 179, 108, .65), rgba(126, 226, 211, .5)) !important; }
.fallback-node { position: absolute; width: 14px; height: 14px; border-radius: 50%; transform: translate(-50%, -50%); background: #69e8d6; box-shadow: 0 0 0 5px rgba(105, 232, 214, .13), 0 0 24px rgba(105, 232, 214, .76); }
.fallback-node.active { transform: translate(-50%, -50%) scale(1.35); background: #ffba74; box-shadow: 0 0 0 8px rgba(255, 186, 116, .17), 0 0 30px rgba(255, 186, 116, .75); }
.scene-labels { position: absolute; inset: 0; z-index: 3; }
.scene-label { position: absolute; min-width: 104px; max-width: 145px; padding: 7px 9px; transform: translate(-50%, -50%); border: 1px solid rgba(154, 235, 222, .28); border-radius: 9px; background: rgba(6, 30, 34, .72); color: rgba(235, 255, 250, .94); box-shadow: 0 8px 26px rgba(2, 21, 24, .18); backdrop-filter: blur(10px); text-align: left; white-space: nowrap; transition: border-color .25s ease, box-shadow .25s ease, transform .25s ease; }
.scene-label strong { display: block; font-size: 11px; line-height: 1.3; font-weight: 750; }
.scene-label small { display: block; margin-top: 2px; color: rgba(197, 244, 237, .72); font-size: 8px; letter-spacing: .04em; }
.scene-label.active { transform: translate(-50%, -50%) scale(1.08); border-color: rgba(255, 186, 116, .72); box-shadow: 0 0 26px rgba(255, 179, 108, .26); }
.role-ai { border-color: rgba(165, 139, 255, .5); }.role-doctor { border-color: rgba(255, 181, 107, .48); }.role-exam, .role-lab { border-color: rgba(126, 168, 255, .45); }
.evidence-pills { display: flex; flex-wrap: wrap; gap: 3px; margin-top: 4px; }.evidence-pills em { padding: 2px 4px; border-radius: 3px; background: rgba(102, 212, 198, .13); color: rgba(186, 248, 239, .76); font-size: 7px; font-style: normal; letter-spacing: .04em; }
.scene-center-copy { position: absolute; z-index: 3; left: 52%; top: 47%; transform: translate(-50%, -50%); display: flex; flex-direction: column; align-items: center; gap: 3px; min-width: 130px; padding: 10px 12px; border: 1px solid rgba(141, 126, 231, .62); border-radius: 10px; background: rgba(33, 24, 64, .76); color: #f4efff; box-shadow: 0 0 28px rgba(150, 127, 237, .28); text-align: center; }.scene-center-copy strong { font-size: 12px; }.scene-center-copy small { color: rgba(229, 217, 255, .74); font-size: 8px; letter-spacing: .08em; }
.scene-training-note { position: absolute; z-index: 3; left: 75%; bottom: 10%; display: flex; flex-direction: column; gap: 2px; padding: 6px 9px; border: 1px solid rgba(255, 181, 107, .3); border-radius: 7px; background: rgba(37, 28, 21, .54); color: rgba(255, 228, 199, .88); }.scene-training-note strong { font-size: 9px; }.scene-training-note small { color: rgba(255, 215, 176, .68); font-size: 7px; }
.scene-legend { position: absolute; right: 4%; bottom: 7%; z-index: 3; display: flex; gap: 10px; color: rgba(211, 251, 244, .68); font-size: 9px; letter-spacing: .05em; }.scene-legend span { display: inline-flex; align-items: center; gap: 4px; }.legend-dot { width: 6px; height: 6px; border-radius: 50%; display: inline-block; box-shadow: 0 0 8px currentColor; }.legend-dot.evidence { color: #69ead9; background: #69ead9; }.legend-dot.review { color: #ffb56b; background: #ffb56b; }.legend-dot.output { color: #8c7be5; background: #8c7be5; }
.legacy-semantic-labels { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }
.clinical-scene.static .clinical-canvas, .clinical-scene.unsupported .clinical-canvas { display: none; }.clinical-scene.static .journey-fallback, .clinical-scene.unsupported .journey-fallback { opacity: .9; }.clinical-scene:not(.static):not(.unsupported) .journey-fallback { display: none; }
@media (max-width: 900px) { .clinical-scene { opacity: .65; }.scene-label { transform: translate(-50%, -50%) scale(.86); }.scene-label.active { transform: translate(-50%, -50%) scale(.94); }.scene-training-note { left: 68%; } }
@media (max-width: 700px) { .clinical-scene { opacity: .46; mix-blend-mode: normal; }.scene-label { min-width: 90px; transform: translate(-50%, -50%) scale(.73); }.scene-label.active { transform: translate(-50%, -50%) scale(.8); }.scene-center-copy { left: 50%; top: 50%; transform: translate(-50%, -50%) scale(.82); }.scene-training-note { left: 62%; bottom: 13%; transform: scale(.8); transform-origin: left bottom; }.scene-legend { display: none; } }
@media (max-width: 520px) { .clinical-scene { opacity: .26; }.scene-label, .scene-training-note { display: none; }.scene-center-copy { top: 43%; }.journey-fallback { transform: scale(.94); transform-origin: center; } }
@media (prefers-reduced-motion: reduce) { .clinical-scene { opacity: .45; } }
</style>
