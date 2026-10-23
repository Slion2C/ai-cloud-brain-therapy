<template>
  <section class="history-entry">
    <div><strong>⇄ 历史影像对比</strong><p v-if="loading">正在查找同类历史检查…</p><p v-else-if="error" role="alert">{{ error }}</p><p v-else>{{ candidates.length?`近${days || '全部'}${days?'天':''}有 ${candidates.length} 次同类检查，可选择前次资料`:'所选时间范围内暂无同类历史检查' }}</p><small>相同患者、相同检查类型，核对部位及成像条件后手动启动 AI。</small></div>
    <div class="entry-actions"><select v-model.number="days" aria-label="查找历史范围" @change="load"><option v-for="d in [30,90,180,365,0]" :key="d" :value="d">{{ d?`近${d}天`:'全部时间' }}</option></select><button @click="load" :disabled="loading">刷新</button><button :disabled="!candidates.length" @click="open=true">选择历史检查 →</button></div>
    <el-dialog v-model="open" title="选择前次基线检查" width="min(800px,94vw)"><article v-for="c in candidates" :key="c.exam.id"><div><h3>{{ c.exam.itemName }} · {{ displayDate(c.exam.metadata.acquiredAt||c.exam.recordDate) }}</h3><p>{{ c.exam.summary }}</p><small>{{ c.reasons.join('；') }}</small><p>{{ compatibilityNames[c.compatibility.status] }} · {{ c.compatibility.missing.join('、')||c.compatibility.reasons.join('；') }}</p></div><button @click="open=false;emit('open',c.exam.id)">选择并核对</button></article></el-dialog>
  </section>
</template>
<script setup lang="ts">
import { ref,onMounted,onBeforeUnmount } from 'vue'
import { archiveApi } from '@/api/examArchive'
import type { ArchiveCandidate } from '@/types/examArchive'
import { displayDate,compatibilityNames } from '@/types/examArchive'
const props=defineProps<{orderId:number}>(),emit=defineEmits<{open:[previousId:number]}>()
const candidates=ref<ArchiveCandidate[]>([]),days=ref(90),open=ref(false),loading=ref(false),error=ref('');let serial=0
async function load(){const version=++serial;loading.value=true;error.value='';try{const data=await archiveApi.related(props.orderId,days.value);if(version===serial)candidates.value=data}catch(e){if(version===serial)error.value=(e as Error).message}finally{if(version===serial)loading.value=false}}
onMounted(load);onBeforeUnmount(()=>serial++)
</script>
<style scoped>
.history-entry{display:flex;align-items:center;justify-content:space-between;gap:14px;border:1px solid #c6e1d1;background:#edf7f0;padding:15px 20px;border-radius:10px;margin:10px 0 18px;font-size:12px}.history-entry p{margin:6px 0;line-height:1.6}small{font-size:11px;color:#647d6c}.entry-actions{display:flex;gap:8px;flex-wrap:wrap}button,select{font:inherit;padding:8px 10px;background:white;border:1px solid #cadfd1;border-radius:6px;color:#1c5940}button{cursor:pointer}button:disabled{opacity:.5}article{border-bottom:1px solid #dce6df;padding:16px 0;display:flex;gap:15px;align-items:center;justify-content:space-between}article h3{font-size:14px}article button{flex-shrink:0}@media(max-width:800px){.history-entry{flex-direction:column;align-items:stretch}}
</style>
