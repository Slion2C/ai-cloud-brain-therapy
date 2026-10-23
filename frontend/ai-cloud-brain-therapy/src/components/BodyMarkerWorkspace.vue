<template>
  <section class="body-workspace" aria-label="人体标记工作区">
    <header class="workspace-head"><div><h2>人体标记</h2><p>{{ patientName || '本次就诊' }} · 就诊编号 {{ registrationId }}</p></div><button type="button" :disabled="loading || busy" @click="load">刷新标记</button></header>
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-if="notice" class="notice" role="status">{{ notice }}</p>
    <p v-if="loading" role="status">正在加载本次就诊的人体标记…</p>
    <div v-if="ready" class="workspace-grid">
      <div class="model-column">
        <label v-if="!doctor" class="symptom-toggle"><input type="checkbox" v-model="showSymptoms" /> 在模型中显示我的症状位置</label>
        <BodyAnatomyViewer :markers="visibleMarkers" :catalog="catalog" @select-part="startForm" />
      </div>
      <div class="workspace-side">
        <button class="primary" type="button" :disabled="busy" @click="startForm(catalog[0]?.id)">{{ doctor ? '新增病灶草稿' : '报告症状位置' }}</button>
        <form v-if="formOpen" class="marker-form" @submit.prevent="save">
          <h3>{{ editingId ? '编辑草稿' : doctor ? '病灶草稿' : '报告症状位置' }}</h3>
          <label>标记类型 <select v-model="form.markerType" disabled><option value="LESION">医生病灶</option><option value="SYMPTOM">患者自报症状</option></select></label>
          <label>器官 / 身体部位 <select v-model="form.anatomyId" @change="choosePart(form.anatomyId)"><option v-for="part in catalog" :key="part.id" :value="part.id">{{ part.label }}</option></select></label>
          <div class="form-pair"><label>左右侧<select v-model="form.side" required><option v-for="side in part?.allowedSides" :key="side" :value="side">{{ labels[side] }}</option></select></label><label>前后侧<select v-model="form.surface" required><option v-for="surface in part?.allowedSurfaces" :key="surface" :value="surface">{{ labels[surface] }}</option></select></label></div>
          <label>层级<select v-model="form.layer" required><option v-for="layer in part?.allowedLayers" :key="layer" :value="layer">{{ labels[layer] }}</option></select></label>
          <label v-if="!doctor">症状名称<input v-model="symptomName" required maxlength="80" placeholder="例如：头痛、麻木" /></label>
          <label>{{ doctor ? '病灶描述（确认后患者可见）' : '症状描述' }}<textarea v-model="form.description" required :maxlength="doctor ? 2000 : 1800" rows="3" /></label>
          <label>严重程度<select v-model="form.severity"><option value="">未填写</option><option value="MILD">轻度</option><option value="MODERATE">中度</option><option value="SEVERE">重度</option></select></label>
          <label>开始时间或持续时间<input v-model="form.onset" :required="!doctor" maxlength="120" placeholder="例如：昨日开始，持续 2 小时" /></label>
          <label v-if="!doctor">是否影响活动<select v-model="activity"><option value="不影响">不影响</option><option value="有影响">有影响</option><option value="无法正常活动">无法正常活动</option></select></label>
          <label v-if="doctor">与诊断或检查的关联说明（医生内部）<textarea v-model="form.doctorNote" maxlength="2000" rows="2" placeholder="可手动记录 DICOM 检查、ROI 或诊断关联" /></label>
          <div class="actions"><button type="submit" class="primary" :disabled="busy">{{ busy ? '保存中…' : doctor ? '保存草稿' : '提交给医生' }}</button><button type="button" :disabled="busy" @click="formOpen=false">取消</button></div>
        </form>
        <section v-for="group in groups" :key="group.key" class="marker-group"><h3>{{ group.label }} <small>{{ group.items.length }}</small></h3><p v-if="!group.items.length" class="muted">暂无标记</p>
          <article v-for="marker in group.items" :key="marker.id" class="marker-card">
            <div class="marker-card-head"><i :style="{background:markerColor(marker)}"></i><strong>{{ marker.anatomyLabel }}</strong><span>{{ labels[marker.side] }} · {{ labels[marker.layer] }}</span></div>
            <p class="description">{{ marker.description }}</p><p class="muted">{{ marker.onset }} <span v-if="marker.severity"> · {{ labels[marker.severity] }}</span></p>
            <span class="status">{{ marker.status === 'CONFIRMED' && marker.markerType === 'LESION' ? '已发布给患者' : labels[marker.status] }}</span>
            <p v-if="marker.returnReason" class="return-reason">退回原因：{{ marker.returnReason }}</p><p v-if="doctor && marker.doctorNote" class="muted">内部关联：{{ marker.doctorNote }}</p>
            <div v-if="doctor" class="actions">
              <button v-if="marker.status==='DOCTOR_DRAFT'" type="button" :disabled="busy" @click="edit(marker)">编辑</button>
              <button v-if="marker.status==='DOCTOR_DRAFT'" type="button" :disabled="busy" @click="deleteId=marker.id">删除草稿</button>
              <button v-if="marker.status==='DOCTOR_DRAFT' || marker.status==='PATIENT_PENDING'" type="button" class="primary" :disabled="busy" @click="review(marker,'CONFIRM')">{{ marker.source==='DOCTOR' ? '确认发布' : '确认症状' }}</button>
              <button v-if="marker.status==='PATIENT_PENDING'" type="button" :disabled="busy" @click="returnId=marker.id;returnReason=''">退回补充</button>
              <button type="button" :disabled="busy" @click="history(marker)">变更记录</button>
            </div>
            <button v-else-if="marker.status==='RETURNED'" type="button" :disabled="busy" @click="resubmit(marker)">补充并重新提交</button>
            <form v-if="returnId===marker.id" class="review-form" @submit.prevent="review(marker,'RETURN')"><label>退回原因<textarea v-model="returnReason" required maxlength="1000" /></label><button type="submit" :disabled="busy">确认退回</button><button type="button" @click="returnId=null">取消</button></form>
            <div v-if="deleteId===marker.id" class="review-form"><p>删除该草稿？操作记录将保留。</p><button type="button" :disabled="busy" @click="remove(marker)">确认删除</button><button type="button" @click="deleteId=null">取消</button></div>
          </article>
        </section>
        <section v-if="auditOpen" class="audit-list"><h3>变更记录</h3><button type="button" @click="auditOpen=false">关闭</button><p v-if="!audits.length">暂无变更记录</p><article v-for="entry in audits" :key="entry.id"><strong>{{ actionLabels[entry.action] || entry.action }}</strong><small> {{ entry.createdAt.replace('T',' ').slice(0,19) }} · {{ entry.actorType==='DOCTOR' ? '医生' : '患者' }} {{ entry.actorId }}</small><p>{{ snapshotText(entry.snapshotJson) }}</p></article></section>
      </div>
    </div>
  </section>
</template>
<script setup lang="ts">
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import BodyAnatomyViewer from './BodyAnatomyViewer.vue'
import { useBodyMarkers } from '@/composables/useBodyMarkers'
import { locationLabels as labels, markerColor } from '@/body-anatomy/catalog'
import type { AnatomyPart, BodyMarker, BodyMarkerInput, MarkerAudit } from '@/body-anatomy/types'
const props=withDefaults(defineProps<{registrationId:string|number;mode?:'patient'|'doctor';patientName?:string}>(),{mode:'patient'})
const doctor=computed(()=>props.mode==='doctor'), api=useBodyMarkers()
const markers=ref<BodyMarker[]>([]),catalog=ref<AnatomyPart[]>([]),loading=ref(false),ready=ref(false),busy=ref(false),error=ref(''),notice=ref('')
const formOpen=ref(false),editingId=ref<number|null>(null),showSymptoms=ref(false),symptomName=ref(''),activity=ref('不影响')
const returnId=ref<number|null>(null),returnReason=ref(''),deleteId=ref<number|null>(null),auditOpen=ref(false),audits=ref<MarkerAudit[]>([])
let epoch=0,readRequest=0
const blank=():BodyMarkerInput=>({markerType:doctor.value?'LESION':'SYMPTOM',anatomyId:'',anatomyLabel:'',side:'',surface:'',layer:'',description:'',severity:'',onset:'',doctorNote:'',modelVersion:import.meta.env.VITE_BODY_MODEL_VERSION || 'standard-anatomy-v1'})
const form=reactive<BodyMarkerInput>(blank())
const part=computed(()=>catalog.value.find(p=>p.id===form.anatomyId))
const visibleMarkers=computed(()=>markers.value.filter(m=>doctor.value || (m.status==='CONFIRMED'&&m.markerType==='LESION') || (showSymptoms.value&&m.source==='PATIENT')))
const groups=computed(()=>doctor.value ? [
  {key:'pending',label:'待审核的患者症状',items:markers.value.filter(m=>m.status==='PATIENT_PENDING')},
  {key:'draft',label:'医生草稿',items:markers.value.filter(m=>m.status==='DOCTOR_DRAFT')},
  {key:'lesion',label:'已确认病灶',items:markers.value.filter(m=>m.markerType==='LESION'&&m.status==='CONFIRMED')},
  {key:'symptom',label:'已处理的患者症状',items:markers.value.filter(m=>m.source==='PATIENT'&&m.status!=='PATIENT_PENDING')},
] : [
  {key:'lesion',label:'医生确认的病灶',items:markers.value.filter(m=>m.markerType==='LESION'&&m.status==='CONFIRMED')},
  {key:'symptom',label:'我的症状与处理状态',items:markers.value.filter(m=>m.source==='PATIENT')},
])
const actionLabels:Record<string,string>={CREATE:'创建',EDIT:'修改草稿',CONFIRM:'确认发布',RETURN:'退回',DELETE:'删除草稿'}
const snapshotText=(value:string)=>{try {const s=JSON.parse(value);return `${s.anatomyLabel} · ${labels[s.side]} · ${labels[s.status]}：${s.description}${s.returnReason?'；退回原因：'+s.returnReason:''}`}catch{return '历史快照不可读'}}
function choosePart(id:string){const p=catalog.value.find(p=>p.id===id);if(p)Object.assign(form,{anatomyId:p.id,anatomyLabel:p.label,side:p.allowedSides[0],surface:p.allowedSurfaces[0],layer:p.allowedLayers[0]})}
function startForm(id?:string){if(busy.value||!id)return;editingId.value=null;Object.assign(form,blank());choosePart(id);symptomName.value='';activity.value='不影响';formOpen.value=true}
function edit(marker:BodyMarker){startForm(marker.anatomyId);Object.assign(form,{...marker,doctorNote:marker.doctorNote||''});editingId.value=marker.id}
function resubmit(marker:BodyMarker){startForm(marker.anatomyId);Object.assign(form,{side:marker.side,surface:marker.surface,layer:marker.layer,description:marker.description,onset:marker.onset,severity:marker.severity});notice.value='请补充症状后重新提交，原退回记录会保留。'}
async function load(){const version=epoch,request=++readRequest,id=props.registrationId;loading.value=true;error.value='';try{const [parts,list]=await Promise.all([api.catalog(),api.list(id)]);if(version!==epoch||request!==readRequest)return;if(!Array.isArray(parts)||!parts.length||!Array.isArray(list))throw Error('人体标记响应无效');catalog.value=parts;markers.value=list;ready.value=true}catch(e){if(version===epoch&&request===readRequest)error.value=e instanceof Error?e.message:'加载失败'}finally{if(version===epoch&&request===readRequest)loading.value=false}}
async function mutate(operation:()=>Promise<unknown>,success:string){if(busy.value)return;const version=epoch;busy.value=true;error.value='';notice.value='';try{await operation();if(version!==epoch)return;formOpen.value=false;returnId.value=null;deleteId.value=null;notice.value=success;await load()}catch(e){if(version===epoch)error.value=e instanceof Error?e.message:'操作失败'}finally{if(version===epoch)busy.value=false}}
async function save(){const version=epoch;const description=doctor.value?form.description:`症状：${symptomName.value.trim()}
描述：${form.description.trim()}
影响活动：${activity.value}`;if(!form.description.trim()||(!doctor.value&&!symptomName.value.trim())){error.value='请填写症状名称和描述';return}const input={...form,description};const id=props.registrationId,markerId=editingId.value;await mutate(()=>markerId?api.update(markerId,input):api.create(id,input),doctor.value?'草稿已保存，确认发布后患者才能看到。':'已提交，等待医生确认。');if(version===epoch&&!doctor.value)showSymptoms.value=true}
async function review(marker:BodyMarker,action:'CONFIRM'|'RETURN'){if(action==='RETURN'&&!returnReason.value.trim()){error.value='请填写退回原因';return}await mutate(()=>api.review(marker.id,action,returnReason.value),action==='CONFIRM'?'已确认，患者可以查看。':'已退回，患者可补充后重新提交。')}
async function remove(marker:BodyMarker){await mutate(()=>api.remove(marker.id),'草稿已删除，审计记录已保留。')}
async function history(marker:BodyMarker){const version=epoch;busy.value=true;error.value='';audits.value=[];try{const result=await api.history(marker.id);if(version===epoch){audits.value=result;auditOpen.value=true}}catch(e){if(version===epoch)error.value=e instanceof Error?e.message:'历史记录加载失败'}finally{if(version===epoch)busy.value=false}}
watch(()=>props.registrationId,()=>{epoch++;markers.value=[];catalog.value=[];ready.value=false;busy.value=false;formOpen.value=false;editingId.value=null;returnId.value=null;deleteId.value=null;audits.value=[];auditOpen.value=false;showSymptoms.value=false;notice.value='';Object.assign(form,blank());if(props.registrationId)void load()},{immediate:true,flush:'sync'})
onBeforeUnmount(()=>{epoch++})
</script>
<style scoped>
.body-workspace{margin:20px 0;padding:20px;background:#fff;border:1px solid #dce7e1;border-radius:16px;color:#234238;min-width:0;max-width:100%;box-sizing:border-box}.workspace-head{display:flex;justify-content:space-between;align-items:center;gap:12px;flex-wrap:wrap;margin-bottom:16px}.workspace-head h2{margin:0;font-size:20px}.workspace-head p,.muted{color:#718178;font-size:12px;line-height:1.6}.workspace-grid{display:grid;grid-template-columns:minmax(0,1.2fr) minmax(260px,1fr);gap:20px}.workspace-side,.model-column{min-width:0}.body-workspace button{border:1px solid #cadcd1;border-radius:8px;background:#fff;color:#315c49;padding:8px 12px;cursor:pointer;font-size:12px}.body-workspace button:disabled{opacity:.5;cursor:wait}.body-workspace .primary{background:#25634b;color:#fff;border-color:#25634b}.marker-form{display:grid;gap:10px;padding:14px;margin:14px 0;background:#f4f8f5;border:1px solid #dae8df;border-radius:10px}.body-workspace label{display:grid;gap:6px;font-size:12px}.body-workspace input:not([type=checkbox]),.body-workspace select,.body-workspace textarea{width:100%;max-width:100%;min-width:0;border:1px solid #cddfd4;border-radius:6px;background:white;color:#234238;padding:8px;box-sizing:border-box;font:inherit}.form-pair{display:grid;grid-template-columns:1fr 1fr;gap:8px}.actions{display:flex;flex-wrap:wrap;gap:6px;margin-top:10px}.marker-group h3,.marker-form h3,.audit-list h3{font-size:14px;margin:16px 0 10px}.marker-group h3 small{font-weight:400;margin-left:6px;color:#6f887a}.marker-card{padding:12px;border:1px solid #e1eae5;border-radius:10px;margin-bottom:8px;overflow-wrap:anywhere}.marker-card-head{display:flex;gap:6px;align-items:center;flex-wrap:wrap;font-size:13px}.marker-card-head i{width:9px;height:9px;border-radius:50%}.marker-card-head span{color:#6c8276;font-size:11px}.description{white-space:pre-wrap;font-size:13px;line-height:1.65}.status{font-size:11px;padding:3px 7px;background:#eff5f1;border-radius:5px}.return-reason,.error{color:#ac5229;background:#fff4ed;padding:10px;border-radius:7px;font-size:13px}.notice{background:#eaf5ed;padding:10px;border-radius:7px;font-size:13px}.review-form{margin-top:10px;display:grid;gap:8px}.symptom-toggle{display:flex!important;align-items:center;margin-bottom:10px}.audit-list article{border-bottom:1px solid #dce7e1;padding:10px 0;font-size:12px;overflow-wrap:anywhere}.audit-list small{display:block;color:#718178}.audit-list p{white-space:pre-wrap}@media(max-width:960px){.workspace-grid{grid-template-columns:minmax(0,1fr)}}@media(max-width:600px){.body-workspace{padding:12px}.workspace-head h2{font-size:18px}}
</style>
