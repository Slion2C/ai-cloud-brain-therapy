<template>
  <details class="metadata-editor" :open="!model.confirmed"><summary>{{ label }} · {{ model.confirmed ? '已核对条件与所见' : '补充对比所需信息' }} <span v-if="dirty">（尚未保存）</span></summary>
    <form @submit.prevent="save" @input="changed" @change="changed">
      <div class="fields"><label>真实采集时间<input v-model="model.acquiredAt" type="datetime-local" required /></label><label>时间来源<input v-model="model.dateSource" maxlength="200" placeholder="如图像时间标记、设备记录" required /></label>
      <label>本次对比的共同部位 / 器官<input v-model="model.region" maxlength="200" placeholder="如头颅、右肺上叶、肝脏" required /></label><label>侧别<select v-model="model.side"><option value="UNKNOWN">待核对</option><option value="LEFT">左侧</option><option value="RIGHT">右侧</option><option value="BOTH">双侧</option><option value="NA">不适用</option></select></label>
      <label v-if="profile!=='ABDOMINAL_US'">{{ profile==='ECG_12LEAD'?'导联范围':'窗位' }}<input v-model="model.view" maxlength="200" :placeholder="profile==='ECG_12LEAD'?'常规十二导联':'如脑窗 / 肺窗'" /></label>
      <label v-if="profile==='CHEST_CT'">增强条件<select v-model="model.contrast"><option value="UNKNOWN">待核对</option><option value="NO">平扫</option><option value="YES">增强</option></select></label>
      <template v-if="profile==='ECG_12LEAD'"><label>走纸速度（mm/s）<input v-model="model.speed" placeholder="如25" maxlength="200" /></label><label>增益（mm/mV）<input v-model="model.gain" placeholder="如10" maxlength="200" /></label></template>
      <template v-if="profile==='ABDOMINAL_US'"><label>切面 / 测量目标<input v-model="model.plane" placeholder="如肝右叶纵切面" maxlength="200" /></label><label>有多普勒图像<select v-model="model.doppler"><option value="UNKNOWN">未知</option><option value="NO">未提供</option><option value="YES">已提供</option></select></label></template></div>
      <label>资料覆盖范围<textarea v-model="model.coverage" maxlength="2000" rows="2" placeholder="实际提供的切片、器官、导联；记录未覆盖部分" required /></label>
      <label>医生核对所见<textarea v-model="model.confirmedFindings" maxlength="8000" rows="3" placeholder="只填写本次资料及已核对的事实，不把既有报告冒充独立识别" required /></label>
      <label class="check"><input v-model="model.confirmed" type="checkbox" />我已核对采集时间、检查条件及所见</label>
      <p v-if="error" role="alert">{{ error }}</p><button type="submit" class="btn btn-outline" :disabled="saving">{{ saving?'正在保存…':'保存核对资料' }}</button><small>单独保存对比条件，不改写历史最终报告；变更后旧对比失效。</small>
    </form>
  </details>
</template>
<script setup lang="ts">
import { ref, watch } from 'vue'
import { archiveApi } from '@/api/examArchive'
import type { ExamMetadata } from '@/types/examArchive'
const props=defineProps<{orderId:number;profile:string;value:ExamMetadata;label:string}>()
const emit=defineEmits<{saved:[value:ExamMetadata];dirty:[value:boolean]}>()
const model=ref<ExamMetadata>({...props.value}),dirty=ref(false),saving=ref(false),error=ref('')
watch(()=>props.value,value=>{model.value={...value};dirty.value=false;emit('dirty',false)},{deep:true})
function changed(){dirty.value=true;emit('dirty',true)}
async function save(){saving.value=true;error.value='';try{const data=await archiveApi.metadata(props.orderId,model.value);model.value=data;dirty.value=false;emit('dirty',false);emit('saved',data)}catch(e){error.value=e instanceof Error?e.message:'保存失败'}finally{saving.value=false}}
</script>
<style scoped>
.metadata-editor{border:1px solid #dce7df;border-radius:9px;background:white;padding:14px;min-width:0}.metadata-editor summary{cursor:pointer;color:#375e49;font-size:13px}.fields{display:grid;grid-template-columns:1fr 1fr;gap:10px}form{margin-top:14px}label{display:flex;flex-direction:column;gap:6px;font-size:12px;margin-bottom:10px}input,textarea,select{font:inherit;border:1px solid #dce7df;padding:8px;border-radius:5px;min-width:0;background:white;color:inherit}textarea{resize:vertical;width:100%}.check{flex-direction:row;align-items:center}.check input{accent-color:#078760}small{display:block;color:#718076;font-size:11px;margin-top:8px}p,summary span{color:#ac6a2c;font-size:12px}@media(max-width:700px){.fields{grid-template-columns:1fr}}
</style>
