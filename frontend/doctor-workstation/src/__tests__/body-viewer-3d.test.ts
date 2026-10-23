import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import * as THREE from 'three'
import Viewer from '@/components/BodyAnatomyViewer.vue'
const state=vi.hoisted(()=>({parse:vi.fn(),render:vi.fn(),dispose:vi.fn(),contextLoss:vi.fn(),reset:vi.fn(),controlsDispose:vi.fn(),disconnect:vi.fn()}))
vi.mock('three',async importOriginal=>({...(await importOriginal<typeof import('three')>()),WebGLRenderer:class{setPixelRatio(){}setSize(){}render=state.render;dispose=state.dispose;forceContextLoss=state.contextLoss}}))
vi.mock('three/examples/jsm/loaders/GLTFLoader.js',()=>({GLTFLoader:class{parseAsync=state.parse}}))
vi.mock('three/examples/jsm/controls/OrbitControls.js',()=>({OrbitControls:class{saveState(){}update(){}reset=state.reset;dispose=state.controlsDispose}}))
const parts=[{id:'head',label:'头部',node:'Head',organ:false,markerX:50,markerY:10,allowedSides:['MIDLINE','LEFT','RIGHT'],allowedSurfaces:['FRONT','BACK'],allowedLayers:['SUPERFICIAL','DEEP']},{id:'brain',label:'脑部',node:'Brain',organ:true,markerX:50,markerY:10,allowedSides:['MIDLINE'],allowedSurfaces:['INTERNAL'],allowedLayers:['DEEP']}]
const marker={id:1,registrationId:1,source:'DOCTOR',markerType:'LESION',status:'CONFIRMED',anatomyId:'head',anatomyLabel:'头部',side:'LEFT',surface:'FRONT',layer:'SUPERFICIAL',description:'测试',modelVersion:'v1',createdAt:'',updatedAt:''} as const
let head:THREE.Mesh,brain:THREE.Mesh,model:THREE.Group
const wrappers:ReturnType<typeof mount>[]=[]
const render=()=>{const w=mount(Viewer,{props:{catalog:parts,markers:[marker]}});wrappers.push(w);return w}
beforeEach(()=>{
 vi.resetAllMocks();vi.stubEnv('VITE_BODY_MODEL_URL','https://model.example/body.glb');vi.stubEnv('VITE_BODY_MODEL_VERSION','v1')
 vi.stubGlobal('ResizeObserver',class{observe(){}disconnect=state.disconnect})
 vi.stubGlobal('requestAnimationFrame',vi.fn(()=>1));vi.stubGlobal('cancelAnimationFrame',vi.fn())
 vi.stubGlobal('fetch',vi.fn().mockResolvedValue({ok:true,arrayBuffer:async()=>new ArrayBuffer(8)}))
 head=new THREE.Mesh(new THREE.BoxGeometry(1,2,.5),new THREE.MeshStandardMaterial());head.name='Head'
 brain=new THREE.Mesh(new THREE.BoxGeometry(.5,.5,.3),new THREE.MeshStandardMaterial());brain.name='Brain'
 model=new THREE.Group();model.add(head,brain);state.parse.mockResolvedValue({scene:model})
})
afterEach(()=>{wrappers.splice(0).forEach(w=>w.unmount());vi.unstubAllEnvs();vi.unstubAllGlobals()})
describe('人体 GLB 生命周期',()=>{
 it('loads compatible GLB and anchors markers in model space',async()=>{
  const w=render();await flushPromises();expect(w.find('svg').exists()).toBe(false);expect(state.parse).toHaveBeenCalled()
  const scene=state.render.mock.calls[0][0] as THREE.Scene
  const dots=scene.children.find(o=>o!==model&&o instanceof THREE.Group) as THREE.Group
  expect(dots.children).toHaveLength(1);expect(dots.children[0].position.x).toBeGreaterThan(0);expect(dots.children[0].position.z).toBeGreaterThan(0)
  expect(((dots.children[0] as THREE.Mesh).material as THREE.MeshBasicMaterial).color.getHexString()).toBe('d93025')
  await w.findAll('button').find(b=>b.text()==='复位视角')!.trigger('click');expect(state.reset).toHaveBeenCalled()
  await w.find('input[type=range]').setValue(.2);expect((head.material as THREE.MeshStandardMaterial).opacity).toBe(.2);expect((brain.material as THREE.MeshStandardMaterial).opacity).toBe(1)
  await w.find('input[type=checkbox]').setValue(false);expect(brain.visible).toBe(false)
 })
 it('falls back after CORS/network failure and remains selectable',async()=>{
  vi.mocked(fetch).mockRejectedValue(new TypeError('Failed to fetch'));const w=render();await flushPromises();expect(w.find('svg').exists()).toBe(true);expect(w.text()).toContain('模型暂不可用');await w.find('g[role=button]').trigger('click');expect(w.emitted('select-part')).toEqual([['head']])
 })
 it('rejects incompatible models instead of misplacing historical markers',async()=>{
  model.remove(brain);const disposed=vi.spyOn(head.geometry,'dispose');const w=render();await flushPromises();expect(w.find('svg').exists()).toBe(true);expect(disposed).toHaveBeenCalled()
 })
 it('disposes geometry, material, textures, controls and resize observers on unmount',async()=>{
  const texture=new THREE.Texture();(head.material as THREE.MeshStandardMaterial).map=texture
  const geometryDispose=vi.spyOn(head.geometry,'dispose'),materialDispose=vi.spyOn(head.material as THREE.Material,'dispose'),textureDispose=vi.spyOn(texture,'dispose')
  const w=render();await flushPromises();w.unmount();wrappers.pop();expect(geometryDispose).toHaveBeenCalled();expect(materialDispose).toHaveBeenCalled();expect(textureDispose).toHaveBeenCalled();expect(state.controlsDispose).toHaveBeenCalled();expect(state.dispose).toHaveBeenCalled();expect(state.contextLoss).toHaveBeenCalled();expect(state.disconnect).toHaveBeenCalled();expect(cancelAnimationFrame).toHaveBeenCalled()
 })
 it('disposes a late parsed model after unmount instead of starting a renderer',async()=>{
  let resolve:(v:unknown)=>void=()=>{};state.parse.mockImplementation(()=>new Promise(r=>{resolve=r}));const dispose=vi.spyOn(head.geometry,'dispose');const w=render();await flushPromises();w.unmount();wrappers.pop();resolve({scene:model});await flushPromises();expect(dispose).toHaveBeenCalled();expect(state.render).not.toHaveBeenCalled()
 })
})
