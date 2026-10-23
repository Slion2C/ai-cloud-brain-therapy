import { labRequest as request,labTemplateDownload } from './client'
import type {LabImport,ImportApplied} from '@/types/lab'
import type { LabDoctorOrderDetail } from '@/types'
import type { ExamDeviceAvailability } from './client'
import type { Page,Indicator,LabDetail,LabData,Workspace,Attachment,ExamPreview,LabStart,LabTask,Change,Applied,LabPatient,ArchiveRow,Difference,TrendPoint } from '@/types/lab'
export const labApi={
  template:labTemplateDownload,
  imports:(id:number)=>request<LabImport[]>(`orders/${id}/imports`),
  importDetail:(id:number,importId:number)=>request<LabImport>(`orders/${id}/imports/${importId}`),
  previewImport:(id:number,file:File)=>{const body=new FormData();body.append('file',file);return request<LabImport>(`orders/${id}/imports/preview`,body)},
  confirmImport:(id:number,importId:number,version:number,replaceConfirmed:boolean,mappings:{row:number;code:string}[])=>request<ImportApplied>(`orders/${id}/imports/${importId}/confirm`,{version,replaceConfirmed,mappings}),
  workbench:(status='ALL',keyword='',page=0)=>request<{orders:Page<LabDoctorOrderDetail>;counts:Record<string,number>}>(`workbench?status=${status}&keyword=${encodeURIComponent(keyword)}&page=${page}&size=20`),
  catalog:(profile?:string|null)=>profile?request<Indicator[]>(`catalog/${encodeURIComponent(profile)}`):Promise.resolve([]),
  detail:(id:number)=>request<LabDetail>(`orders/${id}`),
  deviceAvailability:(id:number)=>request<ExamDeviceAvailability>(`orders/${id}/device-availability`),
  startOrder:(id:number,deviceId?:number)=>request<LabDetail>(`orders/${id}/start`,deviceId == null ? {} : {deviceId}),
  save:(id:number,version:number,data:LabData)=>request<Workspace>(`orders/${id}/draft`,{version,data}),
  confirmData:(id:number,version:number)=>request<Workspace>(`orders/${id}/confirm`,{version}),
  upload:(id:number,file:File)=>request<{attachmentId:number;uploadUrl:string}>(`orders/${id}/attachments`,{originalName:file.name,mimeType:file.type,sizeBytes:file.size}),
  confirmUpload:(id:number,aid:number)=>request<Attachment[]>(`orders/${id}/attachments/${aid}/confirm`,{}),
  deleteAttachment:(id:number,aid:number)=>request<void>(`orders/${id}/attachments/${aid}`,undefined,'DELETE'),
  preview:(id:number,aid:number,page=1)=>request<ExamPreview>(`orders/${id}/attachments/${aid}/preview?page=${page}`),
  tasks:(id:number)=>request<LabTask[]>(`orders/${id}/tasks`),
  task:(id:number)=>request<LabTask>(`tasks/${id}`),
  startTask:(id:number,input:LabStart)=>request<LabTask>(`orders/${id}/tasks`,input),
  confirmTask:(id:number,version:number,changes?:Change[])=>request<LabTask>(`tasks/${id}/confirm`,{version,changes}),
  editTask:(id:number,version:number)=>request<LabTask>(`tasks/${id}/edit`,{version}),
  cancelTask:(id:number,version:number)=>request<LabTask>(`tasks/${id}/cancel`,{version}),
  apply:(id:number,version:number)=>request<Applied>(`tasks/${id}/apply`,{version}),
  complete:(id:number,body:unknown)=>request<unknown>(`orders/${id}/complete`,body),
  patients:(keyword='',page=0)=>request<Page<LabPatient>>(`patients?keyword=${encodeURIComponent(keyword)}&page=${page}`),
  archive:(id:number,profile='',days=90,related=false,page=0)=>request<Page<ArchiveRow>>(`patients/${id}/results?profile=${profile}&days=${days}&related=${related}&page=${page}`),
  related:(id:number,days=90)=>request<{exam:ArchiveRow;reasons:string[]}[]>(`orders/${id}/related?days=${days}`),
  compare:(previous:number,current:number)=>request<{previous:LabDetail;current:LabDetail;differences:Difference[]}>(`compare?previous=${previous}&current=${current}`),
  trend:(id:number,profile:string|null|undefined,code:string,days=0)=>profile?request<TrendPoint[]>(`patients/${id}/trend?profile=${encodeURIComponent(profile)}&code=${encodeURIComponent(code)}&days=${days}`):Promise.resolve([]),
  manualTrend:(id:number,itemName:string,metricName:string,days=0)=>request<TrendPoint[]>(`patients/${id}/trend?itemName=${encodeURIComponent(itemName)}&metricName=${encodeURIComponent(metricName)}&days=${days}`),
}
