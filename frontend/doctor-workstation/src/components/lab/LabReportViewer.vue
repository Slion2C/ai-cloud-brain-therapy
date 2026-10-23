<template>
  <section><div class="lab-tools"><select v-model.number="aid" aria-label="报告附件" @change="page=1;load()"><option v-for="a in attachments" :key="a.id" :value="a.id">{{ a.originalName }}</option></select><label>页<input v-model.number="page" type="number" min="1" :max="preview?.pageCount||1" aria-label="报告页码" @change="load()" /></label><button @click="zoom=Math.min(4,zoom+.25)">＋</button><button @click="zoom=Math.max(.5,zoom-.25)">−</button><button @click="reset">复位</button></div>
    <div class="lab-report-canvas" @pointerdown="startPan" @pointermove="pan" @pointerup="dragging=false" @pointercancel="dragging=false"><span v-if="loading" class="lab-spinner"/><p v-else-if="error" role="alert">{{ error }}</p><img v-else-if="preview" :src="preview.dataUrl" :alt="`检验报告第${page}页`" :style="{transform:`translate(${x}px,${y}px) scale(${zoom})`}" draggable="false"/><p v-else>暂无报告附件，可直接录入指标</p></div>
    <div class="lab-tools"><small>{{ page }} / {{ preview?.pageCount||0 }} 页 · {{ Math.round(zoom*100) }}% · 可拖动</small><button v-if="selectable" :disabled="!preview||loading" @click="emit('select',{attachmentId:aid!,pages:[page],purpose:'EXISTING_REPORT',view:'',organ:''})">加入识别范围</button><button :disabled="!aid" @click="load">刷新预览</button></div><details v-if="preview?.extractedText"><summary>页面原文</summary><pre>{{ preview.extractedText }}</pre></details>
  </section>
</template>
<script setup lang="ts">
import {ref,watch,onBeforeUnmount} from 'vue'
import {labApi} from '@/api/lab'
import type {Attachment,ExamPreview,Selection} from '@/types/lab'
const props=defineProps<{orderId:number;attachments:Attachment[];selectable?:boolean}>(),emit=defineEmits<{select:[Selection]}>()
const aid=ref<number>(),page=ref(1),preview=ref<ExamPreview>(),loading=ref(false),error=ref(''),zoom=ref(1),x=ref(0),y=ref(0),dragging=ref(false)
let serial=0,startX=0,startY=0
function reset(){zoom.value=1;x.value=0;y.value=0}
async function load(){const n=++serial;loading.value=true;error.value='';preview.value=undefined;reset();if(!aid.value){loading.value=false;return}try{const r=await labApi.preview(props.orderId,aid.value,page.value);if(n!==serial)return;preview.value=r;page.value=r.page}catch(e){if(n===serial)error.value=(e as Error).message}finally{if(n===serial)loading.value=false}}
function startPan(e:PointerEvent){dragging.value=true;startX=e.clientX-x.value;startY=e.clientY-y.value;(e.currentTarget as HTMLElement).setPointerCapture(e.pointerId)}
function pan(e:PointerEvent){if(dragging.value){x.value=e.clientX-startX;y.value=e.clientY-startY}}
async function locate(ref:string){const [a,p]=ref.split(':').map(Number);if(!props.attachments.some(v=>v.id===a))return;aid.value=a;page.value=p||1;await load()}
defineExpose({locate})
watch(()=>[props.orderId,props.attachments.map(a=>a.id).join(',')],()=>{if(!props.attachments.some(a=>a.id===aid.value)){aid.value=props.attachments[0]?.id;page.value=1}void load()},{immediate:true})
onBeforeUnmount(()=>serial++)
</script>
<style scoped>
.lab-report-canvas{height:clamp(300px,46vh,470px);background:#15241e;display:flex;align-items:center;justify-content:center;overflow:hidden;touch-action:none;cursor:grab;border-radius:8px;color:#cedcd4}.lab-report-canvas img{width:100%;height:100%;object-fit:contain;pointer-events:none}.lab-report-canvas p{padding:20px}.lab-tools input{width:60px}.lab-tools select{max-width:230px}pre{max-height:160px;overflow:auto;font-size:12px}
</style>
