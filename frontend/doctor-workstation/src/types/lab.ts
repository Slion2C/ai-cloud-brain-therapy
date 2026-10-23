import type { LabDoctorOrderDetail } from './index'
import type { Citation,Selection,ExamPreview } from './examAi'
import type { AiEvidenceClaim, AiEvidenceSummary } from './index'
export type LabProfile='CBC'|'URINALYSIS'|'LIVER_FUNCTION'|'RENAL_FUNCTION'|'GLUCOSE'
export const labProfiles:Record<LabProfile,string>={CBC:'血常规',URINALYSIS:'尿常规',LIVER_FUNCTION:'肝功能',RENAL_FUNCTION:'肾功能',GLUCOSE:'血糖'}
export interface Indicator {code:string;name:string;valueType:string;aliases:string[]}
export interface Sampling {collectedAt:string|null;dateSource:string;sampleType:string;timing:string;method:string;patientVerified:boolean}
export interface Metric {id:string;code:string;name:string;valueType:string;rawValue:string;unit:string;referenceText:string;lower:string;upper:string;reportedFlag:string;origin:string;refs:string[];reviewed:boolean;unreadableReason:string}
export interface LabData {sampling:Sampling;metrics:Metric[];verificationNote:string;summary:string;interpretation:string}
export interface Workspace {version:number;confirmed:boolean;data:LabData}
export interface Attachment {id:number;originalName:string;mimeType:string;sizeBytes:number}
export interface LabResult {labId:number;resultSummary:string;doctorInterpretation:string;aiInterpretation:string;createdAt:string}
export interface LabDetail {order:LabDoctorOrderDetail;profile:LabProfile|null;workspace:Workspace;attachments:Attachment[];result:LabResult|null;acceptedDraftId:number|null;acceptedComparisonId:number|null}
export interface Page<T>{items:T[];total:number;page:number;size:number}
export interface Analysis {metrics:Metric[];warnings:string[];sampleTimeText:string;sampleTypeText:string;patientLabel:string}
export interface LabReport {summary:string;interpretation:string;recommendations:string;limitations:string;citationIds:number[];citations:Citation[];retrievalStatus:string;evidenceSummary?:AiEvidenceSummary|null;claims?:AiEvidenceClaim[]|null}
export interface Change {code:string;summary:string;limitation:string;previousRef:string;currentRef:string}
export interface LabStart {kind:string;version:number;selections?:Selection[];previousOrderId?:number;codes?:string[];correspondenceConfirmed?:boolean}
export interface LabTask {id:number;orderId:number;previousOrderId:number|null;kind:string;status:string;phase:string;version:number;result:Analysis|LabReport|{changes:Change[]}|null;error:string|null;createdAt:string;input:LabStart;elapsedSeconds?:number}
export interface Applied {taskId:number;version:number;text:string;report:LabReport|null}
export interface ArchiveRow {orderId:number|null;resultId:number;orderNo:string;itemId:number|null;profile:LabProfile|null;itemName:string;recordDate:string;data:LabData|null;summary:string;interpretation:string;structured:boolean;comparisonMode:'STANDARD'|'MANUAL'|'NONE'}
export interface LabPatient{id:number;name:string;age:number|null;gender:string;phone:string;count:number}
export interface Difference{code:string;name:string;previous:Metric;current:Metric;delta:string|null;status:string;limitation:string;previousRef:string;currentRef:string}
export interface TrendPoint{orderId:number;orderNo:string;collectedAt:string;metric:Metric;flag:string;group:string;limitation:string;plottable:boolean}
export interface Adopted {taskId:number;version:number;text:string}
export interface ImportIssue {row:number;field:string;severity:'ERROR'|'WARNING';message:string}
export interface ImportRow {row:number;values:Record<string,string>;suggestedCode:string;issues:ImportIssue[]}
export interface LabImport {id:number;orderId:number;filename:string;status:string;parsed:{metadata:Record<string,string>;rows:ImportRow[];issues:ImportIssue[]};fileHash:string;audit:unknown[]}
export interface ImportApplied {importId:number;duplicate:boolean;workspace:Workspace}
export type {Selection,ExamPreview}
export function newMetric(indicator?:Indicator):Metric{return {id:crypto.randomUUID(),code:indicator?.code||'',name:indicator?.name||'',valueType:indicator?.valueType||'NUMERIC',rawValue:'',unit:'',referenceText:'',lower:'',upper:'',reportedFlag:'',origin:'DOCTOR',refs:[],reviewed:false,unreadableReason:''}}
export function flag(m:Metric):string{
  if(!m.reviewed||m.valueType!=='NUMERIC'||!m.unit||!m.referenceText||!/^[-+]?(?:\d+(?:\.\d+)?|\.\d+)$/.test(m.rawValue))return '待判定'
  const value=Number(m.rawValue),low=m.lower===''||m.lower==null?null:Number(m.lower),high=m.upper===''||m.upper==null?null:Number(m.upper)
  if(low===null||high===null||!Number.isFinite(low)||!Number.isFinite(high)||low>high||/[<>≤≥]/.test(m.referenceText))return '待判定'
  if(low!==null&&value<low)return '↓ 偏低';if(high!==null&&value>high)return '↑ 偏高';return low===null&&high===null?'未提供范围':'范围内'
}
export function date(value:string|null|undefined){return value?.replace('T',' ').slice(0,16)||'未记录'}
