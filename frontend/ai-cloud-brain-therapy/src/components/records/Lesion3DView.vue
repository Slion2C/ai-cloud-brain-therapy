<template>
  <section class="lesion3d-card" aria-label="病灶位置示意">
    <div class="lesion3d-heading">
      <div>
        <h3>病灶位置示意</h3>
        <p>先看人体上的红色标记，再从下方列表查看医生确认的检查所见。</p>
      </div>
      <span class="source-pill">医生确认</span>
    </div>

    <div v-if="model.status === 'UNSUPPORTED'" class="lesion3d-state">
      <strong>当前检查暂不支持三维病灶视图</strong>
      <p>{{ model.message || '本视图目前仅支持胸部 CT。' }}</p>
    </div>
    <div v-else-if="model.status === 'UNAVAILABLE'" class="lesion3d-state warning">
      <strong>病灶定位资料暂不可用</strong>
      <p>{{ model.message || '请以医生正式报告为准。' }}</p>
      <div v-if="model.lesions.length" class="fallback-lesion-list" aria-label="已确认病灶文字列表">
        <strong>已确认病灶</strong>
        <div
          v-for="lesion in model.lesions"
          :key="lesion.lesionId"
          class="fallback-lesion-row"
        >
          <span class="marker-dot" aria-hidden="true" />
          <span>
            <b>{{ lesion.positionLabel }}</b>
            <small>{{ lesion.description || '医生确认异常所见' }}</small>
            <small v-if="lesion.measurementText">{{ lesion.measurementText }}</small>
          </span>
        </div>
      </div>
    </div>
    <div v-else class="lesion3d-layout">
      <div ref="viewerRef" class="lesion3d-viewer">
        <div class="viewer-controls" aria-label="人体模型控制">
          <span class="control-title">人体模型</span>
          <button type="button" :class="{ active: viewSide === 'front' }" @click="setViewSide('front')">前侧</button>
          <button type="button" :class="{ active: viewSide === 'back' }" @click="setViewSide('back')">后侧</button>
          <button type="button" class="reset-button" @click="resetView">复位视角</button>
          <label class="opacity-control">体表透明度
            <input v-model.number="bodyOpacity" type="range" min="0.12" max="0.62" step="0.02" aria-label="体表透明度" @input="updateModelOpacity" />
          </label>
        </div>
        <canvas ref="canvasRef" aria-label="可旋转的人体病灶模型" />
        <div class="orientation-hint">{{ viewSide === 'front' ? '前侧 · 患者左侧在画面右侧' : '后侧 · 患者左侧在画面左侧' }}</div>
        <div class="viewer-toolbar">
          <span>可拖动旋转 · 滚轮或双指缩放</span>
        </div>
        <div v-if="webglError || modelLoadError || invalidCoordinateCount" class="viewer-fallback" role="status">
          <strong v-if="webglError">三维模型暂时不可用</strong>
          <strong v-else-if="modelLoadError">已切换为简化人体示意</strong>
          <strong v-else>部分病灶暂不能定位到模型</strong>
          <span v-if="webglError">病灶文字信息仍可查看，请以医生正式报告为准。</span>
          <span v-else-if="modelLoadError">复杂模型暂时不可用，病灶文字信息仍可查看。</span>
          <span v-else>{{ invalidCoordinateCount }} 处病灶缺少可靠坐标，已保留文字信息。</span>
        </div>
        <article v-if="selected && !webglError && selectedHasCoordinates" class="annotation-card" :style="annotationStyle">
          <button class="annotation-close" type="button" aria-label="关闭病灶信息" @click="selectedId = null">×</button>
          <strong>{{ selected.positionLabel }}</strong>
          <span>{{ selected.description || '医生已确认该处存在异常所见。' }}</span>
          <span v-if="selected.measurementText">测量：{{ selected.measurementText }}</span>
          <span v-if="selected.doctorNote">医生说明：{{ selected.doctorNote }}</span>
          <small>来源：医生确认</small>
        </article>
      </div>

      <aside class="lesion3d-list" aria-label="已确认病灶列表">
        <div class="viewer-options">
          <button type="button" class="secondary-button" @click="setViewSide(viewSide === 'front' ? 'back' : 'front')">
            查看{{ viewSide === 'front' ? '后' : '前' }}侧
          </button>
          <label class="organ-toggle"><input v-model="showOrgans" type="checkbox" @change="toggleOrgans" /> 显示主要器官</label>
        </div>
        <p class="patient-direction">左右方向按患者自身为准，红色标记表示医生已确认的病灶位置。</p>
        <div class="list-heading">
          <strong>选择标准部位 / 病灶</strong>
          <span>{{ model.lesions.length }} 处</span>
        </div>
        <p v-if="model.status === 'EMPTY'" class="empty-copy">
          {{ model.message || '本次检查暂无已确认病灶。' }}
        </p>
        <template v-else>
          <button
            v-for="lesion in model.lesions"
            :key="lesion.lesionId"
            class="lesion-row"
            :class="{ active: selectedId === lesion.lesionId }"
            type="button"
            @click="selectLesion(lesion.lesionId)"
          >
            <span class="marker-dot" aria-hidden="true" />
            <span class="lesion-row-content">
              <strong>{{ lesion.positionLabel }}</strong>
              <small>{{ lesion.description || '医生确认异常所见' }}</small>
              <small v-if="lesion.measurementText">{{ lesion.measurementText }}</small>
            </span>
          </button>
        </template>
      </aside>
    </div>

    <div v-if="model.status === 'READY' && model.lesions.length" class="legend" aria-label="病灶图例">
      <span><i class="legend-dot confirmed" />医生确认病灶</span>
      <span><i class="legend-dot symptom" />患者症状（仅作辅助记录）</span>
      <span><i class="legend-dot draft" />待确认 / 草稿</span>
    </div>
    <p class="medical-note">该视图用于帮助理解检查所见，不代表独立诊断或恶性判断，请以医生正式报告和面诊意见为准。<a :href="attributionHref" target="_blank" rel="noopener noreferrer">模型署名与许可</a></p>
  </section>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as THREE from 'three'
import { GLTFLoader } from 'three/examples/jsm/loaders/GLTFLoader.js'
import { MeshoptDecoder } from 'three/examples/jsm/libs/meshopt_decoder.module.js'
import { OrbitControls } from 'three/examples/jsm/controls/OrbitControls.js'
import type { LesionMarker, LesionVisualization } from '@/types'

const props = defineProps<{ model: LesionVisualization }>()
const attributionHref = `${import.meta.env.BASE_URL}models/ATTRIBUTION.md`

const canvasRef = ref<HTMLCanvasElement | null>(null)
const viewerRef = ref<HTMLElement | null>(null)
const selectedId = ref<string | null>(null)
const webglError = ref(false)
const modelLoadError = ref(false)
const screenPosition = ref({ x: 0, y: 0 })
const viewSide = ref<'front' | 'back'>('front')
const bodyOpacity = ref(0.28)
const showOrgans = ref(true)

let scene: THREE.Scene | null = null
let camera: THREE.PerspectiveCamera | null = null
let renderer: THREE.WebGLRenderer | null = null
let controls: OrbitControls | null = null
let animationFrame = 0
let resizeObserver: ResizeObserver | null = null
let root: THREE.Group | null = null
let markerGroup: THREE.Group | null = null
let anatomyModel: THREE.Object3D | null = null
let bodyShell: THREE.Group | null = null
let markerMeshes = new Map<string, THREE.Mesh>()
let markerRings = new Map<string, THREE.Mesh>()
let pointerDown: { x: number; y: number } | null = null

const selected = computed<LesionMarker | null>(() =>
  props.model.lesions.find((lesion) => lesion.lesionId === selectedId.value) || null,
)
const invalidCoordinateCount = computed(() => props.model.lesions.filter((lesion) =>
  !lesion.coordinates
  || !validCoordinate(lesion.coordinates.x)
  || !validCoordinate(lesion.coordinates.y)
  || !validCoordinate(lesion.coordinates.z),
).length)
const selectedHasCoordinates = computed(() => Boolean(
  selected.value?.coordinates
  && validCoordinate(selected.value.coordinates.x)
  && validCoordinate(selected.value.coordinates.y)
  && validCoordinate(selected.value.coordinates.z),
))

const annotationStyle = computed(() => ({
  left: `${screenPosition.value.x}px`,
  top: `${screenPosition.value.y}px`,
}))

function selectLesion(id: string) {
  selectedId.value = selectedId.value === id ? null : id
  updateAnnotationPosition()
}

function validCoordinate(value: number) {
  return Number.isFinite(value) && value >= -1 && value <= 1
}

function modelPosition(lesion: LesionMarker) {
  // The licensed Z-Anatomy model uses +X=anatomical left, +Y=head, +Z=front.
  // Keep the API's normalized anatomical axes explicit so the patient's left/right
  // side does not get mirrored by a future model or camera change.
  return new THREE.Vector3(
    lesion.coordinates.x * 0.82,
    lesion.coordinates.y * 2.05 + 0.08,
    lesion.coordinates.z * 0.52,
  )
}

function createMaterial(color: number, opacity: number, emissive = 0x000000) {
  return new THREE.MeshStandardMaterial({
    color,
    emissive,
    emissiveIntensity: emissive ? 1.8 : 0,
    transparent: opacity < 1,
    opacity,
    depthWrite: opacity >= 1,
    roughness: 0.7,
    metalness: 0.05,
  })
}

function setMaterialOpacity(material: THREE.Material, opacity: number) {
  material.transparent = opacity < 1
  material.opacity = opacity
  material.depthWrite = opacity >= 1
  material.needsUpdate = true
}

function disposeMaterial(material: THREE.Material) {
  for (const value of Object.values(material)) {
    if (value instanceof THREE.Texture) value.dispose()
  }
  material.dispose()
}

function createProceduralModel() {
  const group = new THREE.Group()
  const body = createMaterial(0x91bdb6, 0.22)
  const torso = new THREE.Mesh(new THREE.SphereGeometry(0.78, 20, 16), body)
  torso.scale.set(1, 1.65, 0.58)
  torso.position.y = 0.25
  group.add(torso)

  const head = new THREE.Mesh(new THREE.SphereGeometry(0.34, 16, 12), body)
  head.position.y = 2.18
  group.add(head)

  const neck = new THREE.Mesh(new THREE.CylinderGeometry(0.18, 0.22, 0.34, 12), body)
  neck.position.y = 1.82
  group.add(neck)

  const limb = (x: number, y: number, length: number, radius: number, rotation = 0) => {
    const mesh = new THREE.Mesh(new THREE.CylinderGeometry(radius, radius * 1.1, length, 12), body)
    mesh.position.set(x, y, 0)
    mesh.rotation.z = rotation
    group.add(mesh)
  }
  limb(-0.9, 0.52, 1.7, 0.16, -0.08)
  limb(0.9, 0.52, 1.7, 0.16, 0.08)
  limb(-0.42, -1.1, 1.8, 0.2)
  limb(0.42, -1.1, 1.8, 0.2)

  return group
}

function applyModelMaterials(model: THREE.Object3D) {
  model.traverse((object) => {
    if (!(object instanceof THREE.Mesh)) return
    const isSurface = isSurfaceMesh(object)
    const materials = Array.isArray(object.material) ? object.material : [object.material]
    object.material = materials.map((material) => {
      const copy = material.clone()
      copy.transparent = isSurface
      copy.opacity = isSurface ? bodyOpacity.value : 0.86
      copy.depthWrite = !isSurface
      return copy
    })
  })
}

function isSurfaceMesh(object: THREE.Object3D) {
  const name = object.name.toLowerCase()
  return name.includes('integumentary') || name.includes('skin') || name.includes('body surface')
}

function fitAnatomyModel(model: THREE.Object3D) {
  // The downloaded anatomy asset uses a larger world coordinate system than
  // the patient-facing silhouette. Fit it to the same height and center it so
  // the red markers and the recognizable body outline stay aligned.
  const sourceBox = new THREE.Box3().setFromObject(model)
  const sourceSize = sourceBox.getSize(new THREE.Vector3())
  if (!sourceSize.y || !Number.isFinite(sourceSize.y)) return
  model.scale.multiplyScalar(4.35 / sourceSize.y)
  const fittedBox = new THREE.Box3().setFromObject(model)
  const center = fittedBox.getCenter(new THREE.Vector3())
  model.position.x -= center.x
  model.position.y += 0.25 - center.y
  model.position.z -= center.z
}

function updateModelOpacity() {
  const shellOpacity = bodyOpacity.value
  bodyShell?.traverse((object) => {
    if (!(object instanceof THREE.Mesh)) return
    const materials = Array.isArray(object.material) ? object.material : [object.material]
    materials.forEach((material) => setMaterialOpacity(material, shellOpacity))
  })
  anatomyModel?.traverse((object) => {
    if (!(object instanceof THREE.Mesh)) return
    const materials = Array.isArray(object.material) ? object.material : [object.material]
    materials.forEach((material) => {
      if (isSurfaceMesh(object)) setMaterialOpacity(material, shellOpacity)
    })
  })
}

function toggleOrgans() {
  anatomyModel?.traverse((object) => {
    if (!(object instanceof THREE.Mesh)) return
    object.visible = isSurfaceMesh(object) || showOrgans.value
  })
  if (anatomyModel) anatomyModel.visible = true
}

function createMarkers() {
  if (!scene || !root) return
  markerGroup?.traverse((object) => {
    if (object instanceof THREE.Mesh) {
      object.geometry.dispose()
      const materials = Array.isArray(object.material) ? object.material : [object.material]
      materials.forEach(disposeMaterial)
    }
  })
  if (markerGroup) root.remove(markerGroup)
  markerGroup = new THREE.Group()
  markerMeshes = new Map()
  markerRings = new Map()

  for (const lesion of props.model.lesions) {
    if (!lesion.coordinates || !validCoordinate(lesion.coordinates.x) || !validCoordinate(lesion.coordinates.y) || !validCoordinate(lesion.coordinates.z)) continue
    const marker = new THREE.Mesh(
      new THREE.SphereGeometry(0.085, 18, 14),
      new THREE.MeshBasicMaterial({ color: 0xef4444, transparent: true, opacity: 0.96, depthTest: false }),
    )
    marker.position.copy(modelPosition(lesion))
    marker.renderOrder = 20
    marker.userData.lesionId = lesion.lesionId
    markerGroup.add(marker)
    markerMeshes.set(lesion.lesionId, marker)

    const ring = new THREE.Mesh(
      new THREE.RingGeometry(0.12, 0.15, 28),
      new THREE.MeshBasicMaterial({ color: 0xfca5a5, transparent: true, opacity: 0.85, side: THREE.DoubleSide, depthTest: false }),
    )
    ring.position.copy(marker.position)
    ring.userData.lesionId = lesion.lesionId
    ring.visible = selectedId.value === lesion.lesionId
    ring.renderOrder = 21
    markerGroup.add(ring)
    markerRings.set(lesion.lesionId, ring)
  }
  root.add(markerGroup)
}

function normalizeOrgan(model: THREE.Object3D, name: string, scaleFactor: number, position: THREE.Vector3) {
  model.name = name
  const box = new THREE.Box3().setFromObject(model)
  const size = box.getSize(new THREE.Vector3())
  const center = box.getCenter(new THREE.Vector3())
  const fitScale = 3.8 / Math.max(size.x, size.y, size.z, 0.001)
  model.scale.setScalar(fitScale * scaleFactor)
  model.position.copy(center).multiplyScalar(-fitScale * scaleFactor).add(position)
  model.traverse((object) => {
    if (object instanceof THREE.Mesh) object.frustumCulled = false
  })
  return model
}

async function loadModel() {
  if (!scene || !root) return
  modelLoadError.value = false
  bodyShell = createProceduralModel()
  root.add(bodyShell)
  const loader = new GLTFLoader().setMeshoptDecoder(MeshoptDecoder)
  try {
    const [lungs, heart] = await Promise.all([
      loader.loadAsync(`${import.meta.env.BASE_URL}models/anatomy-lungs.glb`),
      loader.loadAsync(`${import.meta.env.BASE_URL}models/anatomy-heart.glb`),
    ])
    if (!lungs.scene?.children.length || !heart.scene?.children.length) throw new Error('Anatomy assets are empty')
    anatomyModel = new THREE.Group()
    anatomyModel.name = 'thebuggeddev-anatomy-organs'
    normalizeOrgan(lungs.scene, 'lungs', 0.5, new THREE.Vector3(0, 0.78, 0.18))
    normalizeOrgan(heart.scene, 'heart', 0.28, new THREE.Vector3(0.08, 0.26, 0.42))
    anatomyModel.add(lungs.scene, heart.scene)
    applyModelMaterials(anatomyModel)
    root.add(anatomyModel)
    updateModelOpacity()
    toggleOrgans()
    createMarkers()
  } catch {
    modelLoadError.value = true
    if (bodyShell) bodyShell.visible = true
    createMarkers()
  }
}

function updateAnnotationPosition() {
  if (!selectedId.value || !camera || !renderer || !viewerRef.value) return
  const marker = markerMeshes.get(selectedId.value)
  if (!marker) return
  const projected = marker.position.clone().project(camera)
  const rect = viewerRef.value.getBoundingClientRect()
  const x = (projected.x * 0.5 + 0.5) * rect.width
  const y = (-projected.y * 0.5 + 0.5) * rect.height
  screenPosition.value = {
    x: Math.min(Math.max(12, x + 16), Math.max(12, rect.width - 230)),
    y: Math.min(Math.max(12, y - 24), Math.max(12, rect.height - 140)),
  }
}

function animate() {
  if (!renderer || !scene || !camera) return
  animationFrame = requestAnimationFrame(animate)
  controls?.update()
  for (const [id, ring] of markerRings) {
    ring.visible = selectedId.value === id
    ring.lookAt(camera.position)
  }
  updateAnnotationPosition()
  renderer.render(scene, camera)
}

function resize() {
  if (!renderer || !camera || !viewerRef.value) return
  const { clientWidth: width, clientHeight: height } = viewerRef.value
  if (!width || !height) return
  renderer.setSize(width, height, false)
  camera.aspect = width / height
  camera.updateProjectionMatrix()
}

function resetView() {
  if (!camera || !controls) return
  viewSide.value = 'front'
  camera.position.set(0, 0.25, 6.8)
  controls.target.set(0, 0.35, 0)
  controls.update()
}

function setViewSide(side: 'front' | 'back') {
  if (!camera || !controls) return
  viewSide.value = side
  camera.position.set(0, 0.25, side === 'front' ? 6.8 : -6.8)
  controls.target.set(0, 0.35, 0)
  controls.update()
}

function pointerStart(event: PointerEvent) {
  pointerDown = { x: event.clientX, y: event.clientY }
}

function pointerEnd(event: PointerEvent) {
  if (!pointerDown || !renderer || !camera || !markerGroup) return
  const moved = Math.hypot(event.clientX - pointerDown.x, event.clientY - pointerDown.y)
  pointerDown = null
  if (moved > 5) return
  const rect = renderer.domElement.getBoundingClientRect()
  const pointer = new THREE.Vector2(
    ((event.clientX - rect.left) / rect.width) * 2 - 1,
    -((event.clientY - rect.top) / rect.height) * 2 + 1,
  )
  const raycaster = new THREE.Raycaster()
  raycaster.setFromCamera(pointer, camera)
  const hits = raycaster.intersectObjects(markerGroup.children, false)
  const id = hits[0]?.object.userData.lesionId
  if (typeof id === 'string') selectLesion(id)
}

function teardown() {
  cancelAnimationFrame(animationFrame)
  resizeObserver?.disconnect()
  controls?.dispose()
  renderer?.domElement.removeEventListener('pointerdown', pointerStart)
  renderer?.domElement.removeEventListener('pointerup', pointerEnd)
  root?.traverse((object) => {
    if (!(object instanceof THREE.Mesh)) return
    object.geometry.dispose()
    const materials = Array.isArray(object.material) ? object.material : [object.material]
    materials.forEach(disposeMaterial)
  })
  renderer?.dispose()
  scene = null
  camera = null
  renderer = null
  controls = null
  anatomyModel = null
  bodyShell = null
}

async function initialize() {
  await nextTick()
  if (!canvasRef.value || !viewerRef.value || props.model.status === 'UNSUPPORTED' || props.model.status === 'UNAVAILABLE') return
  try {
    renderer = new THREE.WebGLRenderer({ canvas: canvasRef.value, antialias: true, alpha: true })
  } catch {
    webglError.value = true
    return
  }
  scene = new THREE.Scene()
  scene.background = new THREE.Color(0xf6faf8)
  camera = new THREE.PerspectiveCamera(38, 1, 0.1, 100)
  camera.position.set(0, 0.25, 6.8)
  controls = new OrbitControls(camera, renderer.domElement)
  controls.enablePan = false
  controls.enableDamping = true
  controls.dampingFactor = 0.08
  controls.minDistance = 4.2
  controls.maxDistance = 9.5
  controls.target.set(0, 0.35, 0)

  scene.add(new THREE.HemisphereLight(0xffffff, 0x9ab4ad, 2.2))
  const keyLight = new THREE.DirectionalLight(0xffffff, 2.1)
  keyLight.position.set(3, 4, 5)
  scene.add(keyLight)
  root = new THREE.Group()
  scene.add(root)
  renderer.domElement.addEventListener('pointerdown', pointerStart)
  renderer.domElement.addEventListener('pointerup', pointerEnd)
  resizeObserver = new ResizeObserver(resize)
  resizeObserver.observe(viewerRef.value)
  resize()
  loadModel()
  animate()
}

watch(() => props.model.lesions, () => {
  if (root) createMarkers()
}, { deep: true })

watch(selectedId, () => {
  for (const [id, ring] of markerRings) ring.visible = selectedId.value === id
  updateAnnotationPosition()
})

onMounted(() => { void initialize() })
onBeforeUnmount(teardown)
</script>

<style scoped>
.lesion3d-card { margin-top: 20px; padding: 16px; border: 1px solid var(--border); border-radius: var(--radius-lg); background: var(--surface); }
.lesion3d-heading { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; margin-bottom: 12px; }
.lesion3d-heading h3 { margin: 0; font-size: 16px; }
.lesion3d-heading p { margin: 4px 0 0; color: var(--muted); font-size: 12px; line-height: 1.5; }
.source-pill { flex: 0 0 auto; padding: 4px 9px; border-radius: 999px; background: var(--accent-bg); color: var(--accent); font-size: 12px; }
.lesion3d-layout { display: grid; grid-template-columns: minmax(0, 1.35fr) minmax(220px, .65fr); gap: 14px; }
.lesion3d-viewer { position: relative; min-height: 470px; overflow: hidden; border: 1px solid #d9e9e3; border-radius: 12px; background: radial-gradient(circle at 50% 38%, #ffffff, #eaf3f0 78%); }
.lesion3d-viewer canvas { display: block; width: 100%; height: 100%; min-height: 430px; touch-action: none; }
.viewer-controls { position: absolute; z-index: 2; top: 0; left: 0; right: 0; display: flex; align-items: center; gap: 6px; min-height: 48px; padding: 7px 10px; border-bottom: 1px solid rgba(217,233,227,.9); background: rgba(255,255,255,.92); font-size: 12px; }
.control-title { margin-right: 3px; color: var(--fg); font-weight: 700; }
.viewer-controls button, .secondary-button { padding: 6px 10px; border: 1px solid #cfe2da; border-radius: 7px; background: #fff; color: var(--fg); cursor: pointer; }
.viewer-controls button.active { border-color: var(--accent); color: var(--accent); background: var(--accent-bg); }
.viewer-controls .reset-button { margin-left: 2px; }
.opacity-control { display: inline-flex; align-items: center; gap: 6px; margin-left: auto; color: var(--muted); white-space: nowrap; }
.opacity-control input { width: 78px; accent-color: var(--accent); }
.orientation-hint { position: absolute; z-index: 1; top: 58px; left: 12px; padding: 4px 7px; border-radius: 5px; background: rgba(255,255,255,.72); color: #537469; font-size: 11px; }
.viewer-toolbar { position: absolute; left: 12px; right: 12px; bottom: 12px; display: flex; align-items: center; justify-content: center; gap: 8px; color: var(--muted); font-size: 11px; pointer-events: none; }
.viewer-fallback { position: absolute; z-index: 4; left: 12px; right: 12px; bottom: 48px; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 5px; padding: 10px; border: 1px solid #f1ddb0; border-radius: 8px; color: var(--muted); background: rgba(255,250,235,.94); font-size: 13px; text-align: center; }
.annotation-card { position: absolute; z-index: 3; display: flex; flex-direction: column; gap: 5px; width: 210px; padding: 12px; border: 1px solid #f5b4b4; border-radius: 9px; background: rgba(255,255,255,.96); box-shadow: 0 10px 28px rgba(38,69,60,.15); font-size: 12px; line-height: 1.45; pointer-events: auto; }
.annotation-card strong { color: #9f2222; font-size: 13px; }
.annotation-card small { color: var(--muted); }
.annotation-close { position: absolute; top: 4px; right: 6px; border: 0; background: transparent; color: var(--muted); font-size: 18px; cursor: pointer; }
.lesion3d-list { min-width: 0; max-height: 470px; overflow: auto; padding: 4px; }
.viewer-options { display: flex; align-items: center; gap: 10px; padding: 2px 6px 8px; }
.organ-toggle { display: inline-flex; align-items: center; gap: 5px; color: var(--fg); font-size: 12px; white-space: nowrap; }
.organ-toggle input { accent-color: var(--accent); }
.patient-direction { margin: 0 6px 12px; color: var(--muted); font-size: 11px; line-height: 1.5; }
.list-heading { display: flex; justify-content: space-between; gap: 8px; padding: 4px 6px 10px; border-bottom: 1px solid var(--border); font-size: 13px; }
.list-heading span { color: var(--muted); font-size: 12px; }
.lesion-row { display: flex; align-items: flex-start; width: 100%; gap: 9px; margin-top: 8px; padding: 10px; border: 1px solid transparent; border-radius: 8px; background: transparent; text-align: left; color: var(--fg); cursor: pointer; }
.lesion-row:hover, .lesion-row.active { border-color: #f1b0b0; background: #fff6f6; }
.marker-dot { width: 10px; height: 10px; flex: 0 0 10px; margin-top: 4px; border-radius: 50%; background: #ef4444; box-shadow: 0 0 0 4px #fee2e2; }
.lesion-row-content { display: flex; min-width: 0; flex-direction: column; gap: 3px; }
.lesion-row-content strong { font-size: 13px; }
.lesion-row-content small { overflow-wrap: anywhere; color: var(--muted); font-size: 11px; line-height: 1.45; }
.empty-copy { padding: 24px 8px; color: var(--muted); font-size: 13px; line-height: 1.6; }
.lesion3d-state { padding: 24px 12px; border-radius: 8px; background: var(--accent-bg); color: var(--fg); font-size: 13px; }
.lesion3d-state.warning { background: #fff8e8; }
.lesion3d-state p { margin: 6px 0 0; color: var(--muted); line-height: 1.6; }
.fallback-lesion-list { display: flex; flex-direction: column; gap: 6px; margin-top: 14px; padding-top: 12px; border-top: 1px solid #f1ddb0; }
.fallback-lesion-row { display: flex; align-items: flex-start; gap: 9px; padding: 8px; border: 1px solid #f1ddb0; border-radius: 7px; background: rgba(255,255,255,.65); color: var(--fg); text-align: left; }
.fallback-lesion-row span:last-child { display: flex; min-width: 0; flex-direction: column; gap: 2px; }
.fallback-lesion-row small { color: var(--muted); line-height: 1.45; }
.legend { display: flex; flex-wrap: wrap; gap: 12px; margin-top: 12px; padding: 10px 8px; border-top: 1px solid var(--border); color: var(--muted); font-size: 11px; }
.legend span { display: inline-flex; align-items: center; gap: 5px; }
.legend-dot { width: 8px; height: 8px; display: inline-block; border-radius: 50%; }
.legend-dot.confirmed { background: #e53935; }
.legend-dot.symptom { background: #2f80ed; }
.legend-dot.draft { background: #f2994a; }
.medical-note { margin: 12px 0 0; color: var(--muted); font-size: 11px; line-height: 1.6; }
.medical-note a { margin-left: 6px; color: var(--accent); }
@media (max-width: 720px) {
  .lesion3d-layout { grid-template-columns: 1fr; }
  .lesion3d-viewer, .lesion3d-viewer canvas { min-height: 380px; }
  .lesion3d-list { max-height: none; }
  .viewer-controls { flex-wrap: wrap; }
  .orientation-hint { top: 96px; }
  .opacity-control { width: 100%; margin-left: 0; }
  .opacity-control input { flex: 1; }
}
</style>
