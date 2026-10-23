<template>
  <section class="body-viewer" aria-label="人体模型与标记">
    <div class="viewer-toolbar">
      <strong>人体模型</strong>
      <button type="button" @click="resetView">复位视角</button>
      <label>体表透明度 <input v-model.number="opacity" type="range" min="0.12" max="1" step="0.04" :disabled="fallback" /></label>
    </div>
    <div class="viewer-stage" ref="stage">
      <canvas ref="canvas" v-show="!fallback" aria-label="拖动旋转，滚轮缩放人体模型" @pointerdown="pointerDown" @pointerup="pick" />
      <svg v-if="fallback" class="silhouette" viewBox="0 0 100 100" preserveAspectRatio="none" role="img" :aria-label="back ? '人体后侧轮廓' : '人体前侧轮廓'">
        <defs><linearGradient id="body-fill"><stop stop-color="#d6e9e1"/><stop offset="1" stop-color="#8ebaa7"/></linearGradient></defs>
        <g fill="url(#body-fill)" stroke="#6c9e87" stroke-width=".3">
          <ellipse cx="50" cy="10" rx="6" ry="8"/><path d="M47 17h6v6h-6z"/>
          <path d="M41 23Q50 20 59 23L62 42L59 59Q50 64 41 59L38 42Z"/>
          <path d="M40 23Q36 23 34 31L27 51Q26 55 30 55L40 36Z"/>
          <path d="M60 23Q64 23 66 31L73 51Q74 55 70 55L60 36Z"/>
          <path d="M41 57L40 88Q39 93 43 94H47L50 62L53 94H57Q61 93 60 88L59 57Z"/>
        </g>
        <g v-for="p in catalog.filter(p => !p.organ || organsVisible)" :key="p.id" tabindex="0" role="button" :aria-label="p.label" @click="emit('select-part', p.id)" @keydown.enter="emit('select-part',p.id)">
          <circle :cx="back ? 100-p.markerX : p.markerX" :cy="p.markerY" r="2.2" fill="#fff" fill-opacity=".55" stroke="#589b7b" stroke-width=".3" />
          <title>{{ p.label }}</title>
        </g>
      </svg>
      <template v-if="fallback">
        <button v-for="dot in fallbackMarkers" :key="dot.key" type="button" class="marker-dot" :style="{left:dot.x+'%',top:dot.y+'%',background:markerColor(dot.marker)}" :aria-label="dot.marker.anatomyLabel + '：' + dot.marker.description" @click="selectedId=dot.marker.id">{{ dot.marker.markerType === 'LESION' ? '病' : '症' }}</button>
      </template>
      <div class="orientation">{{ fallback ? (back ? '后侧 · 患者左侧在左' : '前侧 · 患者左侧在右') : '拖动旋转 · 滚轮 / 双指缩放' }}</div>
      <div v-if="loading" class="viewer-message" role="status">正在加载人体模型…</div>
      <div v-else-if="fallback" class="viewer-message" role="status">{{ modelMessage }}，可通过轮廓或部位列表选择。</div>
    </div>
    <div class="viewer-toolbar">
      <button v-if="fallback" type="button" @click="back=!back">{{ back ? '查看前侧' : '查看后侧' }}</button>
      <label><input type="checkbox" v-model="organsVisible" /> 显示主要器官</label>
      <small>左 / 右均以患者自身为准</small>
    </div>
    <details><summary>选择标准部位 / 器官</summary><div class="part-list"><button v-for="p in catalog" :key="p.id" type="button" @click="emit('select-part',p.id)">{{ p.label }}</button></div></details>
    <div class="viewer-legend"><span><i style="background:#d93025"></i>医生确认病灶</span><span><i style="background:#2574d9"></i>患者症状</span><span><i style="background:#e58a14"></i>待确认 / 草稿</span></div>
    <div v-if="selected" class="marker-detail"><button class="close" type="button" @click="selectedId=null" aria-label="关闭标记详情">×</button><strong>{{ selected.anatomyLabel }} · {{ labels[selected.side] }}</strong><p>{{ selected.description }}</p><small>{{ labels[selected.surface] }} · {{ labels[selected.layer] }} · {{ labels[selected.status] }}</small></div>
    <p class="viewer-disclaimer">人体标记用于帮助理解就诊信息，不能替代医生诊断。</p>
  </section>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as THREE from 'three'
import { OrbitControls } from 'three/examples/jsm/controls/OrbitControls.js'
import { GLTFLoader } from 'three/examples/jsm/loaders/GLTFLoader.js'
import { locationLabels as labels, markerColor } from '@/body-anatomy/catalog'
import type { AnatomyPart, BodyMarker } from '@/body-anatomy/types'
const props = defineProps<{ markers: BodyMarker[]; catalog: AnatomyPart[] }>()
const emit = defineEmits<{ 'select-part': [id: string] }>()
const canvas = ref<HTMLCanvasElement>(), stage = ref<HTMLElement>()
const fallback = ref(true), loading = ref(false), opacity = ref(.44), organsVisible = ref(true), back = ref(false)
const modelMessage = ref('当前使用标准部位视图'), selectedId = ref<number | null>(null)
const selected = computed(() => props.markers.find(m => m.id === selectedId.value))
let renderer: THREE.WebGLRenderer | undefined, scene: THREE.Scene | undefined, camera: THREE.PerspectiveCamera | undefined
let controls: OrbitControls | undefined, model: THREE.Object3D | undefined, dots: THREE.Group | undefined
let frame = 0, disposed = false, resize: ResizeObserver | undefined, timer: ReturnType<typeof setTimeout> | undefined
const abort = new AbortController(), down = new THREE.Vector2(), ray = new THREE.Raycaster()
const nodes = new Map<string, THREE.Object3D>()
const fallbackMarkers = computed(() => props.markers.flatMap(marker => {
  const p = props.catalog.find(p => p.id === marker.anatomyId)
  if (!p || (p.organ && !organsVisible.value) || (marker.surface === 'BACK' && !back.value) || (marker.surface === 'FRONT' && back.value)) return []
  const sides = marker.side === 'BILATERAL' ? ['LEFT','RIGHT'] : [marker.side]
  return sides.map(side => {
    let x = p.markerX
    if (p.allowedSides.length > 1 && (side === 'LEFT' || side === 'RIGHT')) x += side === 'LEFT' ? 3 : -3
    return { key: `${marker.id}-${side}`, marker, x: back.value ? 100-x : x, y: p.markerY }
  })
}))
function disposeObject(root: THREE.Object3D) {
  const textures = new Set<THREE.Texture>()
  root.traverse(o => {
    const mesh = o as THREE.Mesh
    mesh.geometry?.dispose()
    const materials = Array.isArray(mesh.material) ? mesh.material : [mesh.material]
    for (const material of materials) if (material) {
      Object.values(material).forEach(value => { if (value instanceof THREE.Texture) textures.add(value) })
      material.dispose()
    }
  })
  textures.forEach(texture => texture.dispose())
}
function partForObject(object: THREE.Object3D | null): AnatomyPart | undefined {
  while (object && object !== model) {
    const part = props.catalog.find(p => p.node === object!.name)
    if (part) return part
    object = object.parent
  }
}
function appearance() {
  if (!model) return
  model.traverse(o => {
    const part = props.catalog.find(p => p.node === o.name)
    if (part?.organ) o.visible = organsVisible.value
    const mesh = o as THREE.Mesh
    if (!mesh.isMesh || partForObject(o)?.organ) return
    for (const mat of Array.isArray(mesh.material) ? mesh.material : [mesh.material]) {
      mat.transparent = opacity.value < 1; mat.opacity = opacity.value; mat.depthWrite = opacity.value >= 1; mat.needsUpdate = true
    }
  })
}
function rebuildMarkers() {
  if (!scene || !model) return
  if (dots) { scene.remove(dots); disposeObject(dots) }
  dots = new THREE.Group()
  for (const marker of props.markers) {
    const part = props.catalog.find(p => p.id === marker.anatomyId), node = nodes.get(marker.anatomyId)
    if (!node || !part || (part.organ && !organsVisible.value)) continue
    const box = new THREE.Box3().setFromObject(node), center = box.getCenter(new THREE.Vector3()), size = box.getSize(new THREE.Vector3())
    for (const side of marker.side === 'BILATERAL' ? ['LEFT','RIGHT'] : [marker.side]) {
      const point = center.clone()
      if (part.allowedSides.length > 1 && (side === 'LEFT' || side === 'RIGHT')) point.x += size.x * (side === 'LEFT' ? .23 : -.23)
      if (marker.surface !== 'INTERNAL') point.z += (marker.surface === 'BACK' ? -1 : 1) * size.z * (marker.layer === 'DEEP' ? .18 : .52)
      const dot = new THREE.Mesh(new THREE.SphereGeometry(.027,16,12), new THREE.MeshBasicMaterial({color:markerColor(marker)}))
      dot.position.copy(point); dot.userData.markerId = marker.id; dots.add(dot)
    }
  }
  scene.add(dots)
}
function resetView() { controls?.reset(); back.value = false }
function pointerDown(event: PointerEvent) { down.set(event.clientX,event.clientY) }
function pick(event: PointerEvent) {
  if (!camera || !model || !canvas.value || down.distanceTo(new THREE.Vector2(event.clientX,event.clientY)) > 6) return
  const rect = canvas.value.getBoundingClientRect()
  ray.setFromCamera(new THREE.Vector2((event.clientX-rect.left)/rect.width*2-1, -(event.clientY-rect.top)/rect.height*2+1),camera)
  const mark = dots && ray.intersectObjects(dots.children,true)[0]
  if (mark) { selectedId.value = mark.object.userData.markerId; return }
  const hit = ray.intersectObject(model,true).find(hit => {
    let o: THREE.Object3D | null = hit.object
    while(o) { if (!o.visible) return false; o=o.parent }
    return true
  })
  const part = hit && partForObject(hit.object)
  if (part) emit('select-part',part.id)
}
function fit() {
  if (!stage.value || !renderer || !camera) return
  const width = Math.max(1,stage.value.clientWidth), height = Math.max(1,stage.value.clientHeight)
  renderer.setSize(width,height,false);camera.aspect=width/height;camera.updateProjectionMatrix()
}
async function load() {
  const url = import.meta.env.VITE_BODY_MODEL_URL, version = import.meta.env.VITE_BODY_MODEL_VERSION
  if (!url || !version || !canvas.value) return
  loading.value = true
  try {
    timer = setTimeout(() => abort.abort(),30000)
    const response = await fetch(url,{signal:abort.signal,mode:'cors',credentials:'omit'})
    if (!response.ok) throw new Error('模型加载失败')
    const data = await response.arrayBuffer()
    if (disposed) return
    const gltf = await new GLTFLoader().parseAsync(data,new URL('.',new URL(url,location.href)).href)
    if (disposed) { disposeObject(gltf.scene); return }
    model = gltf.scene
    for (const part of props.catalog) {
      const node = model.getObjectByName(part.node)
      if (!node) throw new Error('模型部位不兼容')
      nodes.set(part.id,node)
    }
    const box = new THREE.Box3().setFromObject(model), size = box.getSize(new THREE.Vector3())
    if (!Number.isFinite(size.y) || size.y <= 0) throw new Error('模型尺寸无效')
    const center = box.getCenter(new THREE.Vector3()), scale = 2/size.y
    model.scale.multiplyScalar(scale);model.position.sub(center.multiplyScalar(scale));model.updateMatrixWorld(true)
    scene = new THREE.Scene();scene.add(model);scene.add(new THREE.HemisphereLight(0xffffff,0x77988a,3))
    camera = new THREE.PerspectiveCamera(36,1,.01,100);camera.position.set(0,0,4.4)
    renderer = new THREE.WebGLRenderer({canvas:canvas.value,antialias:true,alpha:true})
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1,2))
    controls = new OrbitControls(camera,canvas.value);controls.enableDamping=true;controls.minDistance=1.4;controls.maxDistance=7;controls.enablePan=false;controls.saveState()
    fallback.value=false;appearance();rebuildMarkers();fit()
    resize=new ResizeObserver(fit);resize.observe(stage.value!)
    const tick=()=>{ if(disposed)return;controls?.update();renderer!.render(scene!,camera!);frame=requestAnimationFrame(tick) };tick()
  } catch {
    if (!disposed) { fallback.value=true;modelMessage.value='模型暂不可用，已切换标准部位视图' }
    if(model) { disposeObject(model);model=undefined };renderer?.dispose();controls?.dispose()
  } finally { clearTimeout(timer); if(!disposed)loading.value=false }
}
watch(() => props.markers, rebuildMarkers, {deep:true})
watch(opacity,appearance)
watch(organsVisible,()=>{appearance();rebuildMarkers()})
onMounted(load)
onBeforeUnmount(()=>{
  disposed=true;abort.abort();clearTimeout(timer);cancelAnimationFrame(frame);resize?.disconnect();controls?.dispose()
  if(model)disposeObject(model);if(dots)disposeObject(dots);renderer?.dispose();renderer?.forceContextLoss()
})
</script>

<style scoped>
.body-viewer{min-width:0;border:1px solid #dce7e1;border-radius:14px;background:#fff;color:#234238;overflow:hidden}.viewer-toolbar{display:flex;gap:12px;align-items:center;flex-wrap:wrap;padding:12px 16px;font-size:12px}.viewer-toolbar label{display:flex;gap:6px;align-items:center}.viewer-toolbar input[type=range]{width:90px}.body-viewer button{border:1px solid #d4e3db;background:#fff;border-radius:7px;padding:6px 10px;color:#315c49;cursor:pointer}.viewer-stage{height:460px;position:relative;background:radial-gradient(circle,#fff,#eaf4ee);touch-action:none}.viewer-stage canvas,.silhouette{display:block;width:100%;height:100%}.silhouette{position:absolute;inset:0;overflow:visible}.silhouette g[role=button]{cursor:pointer}.silhouette{preserve-aspect-ratio:none}.marker-dot{position:absolute;transform:translate(-50%,-50%);border:2px solid white!important;border-radius:50%!important;width:27px;height:27px;padding:0!important;color:white!important;font-size:11px;box-shadow:0 2px 8px #0003}.orientation{position:absolute;top:10px;left:12px;font-size:11px;color:#577061}.viewer-message{position:absolute;bottom:12px;left:12px;right:12px;padding:8px;background:#ffffffed;border-radius:7px;font-size:12px;color:#6d7557}.viewer-legend{display:flex;flex-wrap:wrap;gap:10px;padding:12px 16px;font-size:11px}.viewer-legend i{display:inline-block;width:9px;height:9px;border-radius:50%;margin-right:4px}.viewer-disclaimer{font-size:12px;color:#697970;padding:0 16px 12px;margin:0}.marker-detail{position:relative;margin:0 12px 12px;background:#f1f7f4;padding:12px;border-radius:8px;overflow-wrap:anywhere}.marker-detail p{white-space:pre-wrap}.marker-detail small{color:#687f72}.close{float:right}.body-viewer details{padding:6px 16px;font-size:13px}.part-list{display:flex;gap:6px;flex-wrap:wrap;padding-top:8px}summary{cursor:pointer}@media(max-width:600px){.viewer-stage{height:360px}.viewer-toolbar{gap:8px;padding:10px}.viewer-toolbar small{width:100%}}
</style>
