<template>
  <section class="archive-viewer">
    <header><div><small>{{ label }}</small><h3>{{ detail.exam.itemName }}</h3><p>{{ displayDate(detail.exam.metadata.acquiredAt || detail.exam.recordDate) }} · {{ detail.exam.metadata.acquiredAt ? '采集时间（医生核对）' : '记录时间 · 采集时间待核对' }}</p></div><span>{{ detail.exam.orderNo }}</span></header>
    <div class="viewer-tools">
      <select v-model.number="attachmentId" :aria-label="`${label}附件`" @change="page=1; load()"><option v-for="a in detail.attachments" :key="a.id" :value="a.id">{{ a.originalName }}</option></select>
      <label>页 <input v-model.number="page" type="number" min="1" :max="preview?.pageCount || 1" :aria-label="`${label}页码`" @change="load()" /></label>
      <button type="button" @click="zoom=Math.max(.5,zoom-.25)" aria-label="缩小">−</button><button type="button" @click="zoom=Math.min(4,zoom+.25)" aria-label="放大">＋</button><button type="button" @click="reset">复位</button>
      <button type="button" :disabled="!attachmentId" @click="load">刷新预览</button>
    </div>
    <div class="archive-canvas" @pointerdown="startPan" @pointermove="movePan" @pointerup="dragging=false" @pointercancel="dragging=false">
      <p v-if="loading" role="status">正在读取影像…</p><p v-else-if="error" role="alert">{{ error }}</p><img v-else-if="preview" :src="preview.dataUrl" :alt="`${label} ${attachment?.originalName} 第${page}页`" :style="{ transform:`translate(${pan.x}px,${pan.y}px) scale(${zoom})` }" draggable="false" /><p v-else>此检查暂无可用影像</p>
    </div>
    <footer><span>{{ page }} / {{ preview?.pageCount || 0 }} 页 · {{ Math.round(zoom*100) }}% · 独立缩放，可拖动</span><label>用途 <select v-model="purpose" @change="emitSelection"><option value="ORIGINAL_IMAGE">原始检查图像</option><option value="EXISTING_REPORT">已有报告</option></select></label></footer>
    <details v-if="preview?.extractedText"><summary>PDF 页内原文（报告引用，不是独立识别）</summary><pre>{{ preview.extractedText }}</pre></details>
  </section>
</template>
<script setup lang="ts">
import { computed, ref, reactive, watch, onBeforeUnmount } from 'vue'
import { examAiRequest } from '@/api/client'
import type { ArchiveDetail } from '@/types/examArchive'
import { displayDate } from '@/types/examArchive'
import type { ExamPreview, Selection } from '@/types/examAi'
const props=defineProps<{detail:ArchiveDetail;label:string}>()
const emit=defineEmits<{selection:[value:Selection|null]}>()
const attachmentId=ref<number>(),page=ref(1),preview=ref<ExamPreview>(),loading=ref(false),error=ref(''),zoom=ref(1),purpose=ref('ORIGINAL_IMAGE')
const pan=reactive({x:0,y:0}),dragging=ref(false);let start={x:0,y:0},serial=0
const attachment=computed(()=>props.detail.attachments.find(a=>a.id===attachmentId.value))
function reset(){zoom.value=1;pan.x=0;pan.y=0}
function emitSelection(){emit('selection',preview.value&&attachmentId.value&&!error.value?{attachmentId:attachmentId.value,pages:[page.value],purpose:purpose.value,view:props.detail.exam.metadata.view,organ:props.detail.exam.metadata.region}:null)}
async function load(){const version=++serial;loading.value=true;error.value='';preview.value=undefined;emit('selection',null);reset();if(!attachmentId.value){loading.value=false;return}
  try{const value=await examAiRequest<ExamPreview>(props.detail.exam.id,`attachments/${attachmentId.value}/preview?page=${page.value}`);if(version!==serial)return;preview.value=value;page.value=value.page;emitSelection()}
  catch(e){if(version===serial)error.value=e instanceof Error?e.message:'影像读取失败，可刷新预览重试'}finally{if(version===serial)loading.value=false}
}
function startPan(e:PointerEvent){dragging.value=true;start={x:e.clientX-pan.x,y:e.clientY-pan.y};(e.currentTarget as HTMLElement).setPointerCapture(e.pointerId)}
function movePan(e:PointerEvent){if(dragging.value){pan.x=e.clientX-start.x;pan.y=e.clientY-start.y}}
async function locate(source:string){const [id,p]=source.split(':').map(Number);if(!props.detail.attachments.some(a=>a.id===id))return;attachmentId.value=id;page.value=p||1;await load()}
defineExpose({locate})
watch(()=>props.detail.exam.id,()=>{attachmentId.value=props.detail.attachments[0]?.id;page.value=1;void load()},{immediate:true})
onBeforeUnmount(()=>serial++)
</script>
<style scoped>
.archive-viewer{background:white;border:1px solid var(--border,#dbe7df);border-radius:12px;overflow:hidden;min-width:0}.archive-viewer header{display:flex;justify-content:space-between;gap:10px;padding:16px;flex-wrap:wrap}h3{margin:5px 0;font-size:15px}header p,header span,small{font-size:11px;color:var(--muted,#738379)}.viewer-tools{display:flex;align-items:center;flex-wrap:wrap;gap:7px;padding:10px 12px;background:#f5f8f6}button,select,input{font:inherit;font-size:12px;padding:6px 8px;background:white;border:1px solid #dce6df;border-radius:6px;color:inherit}select{max-width:200px}input{width:55px}.archive-canvas{height:clamp(280px,36vh,420px);overflow:hidden;background:#101c19;display:flex;align-items:center;justify-content:center;touch-action:none;cursor:grab}.archive-canvas img{width:100%;height:100%;object-fit:contain;pointer-events:none}.archive-canvas p{color:#c3d5cb;padding:25px;font-size:13px}footer{padding:10px 12px;display:flex;gap:8px;justify-content:space-between;flex-wrap:wrap;align-items:center;font-size:11px;color:var(--muted,#738379)}details{padding:12px;font-size:12px}pre{white-space:pre-wrap;max-height:160px;overflow:auto}button{cursor:pointer}
</style>
