import type { ExamProfile, Selection } from './examAi'
import type { ExamAttachmentItem } from './index'
export interface Page<T> { items:T[]; total:number; page:number; size:number }
export interface ArchivePatient { id:number; name:string; age:number|null; gender:string; phone:string; examCount:number; latestDate:string|null }
export interface ExamMetadata { acquiredAt:string|null; dateSource:string; region:string; side:string; view:string; contrast:string; plane:string; speed:string; gain:string; doppler:string; coverage:string; confirmedFindings:string; confirmed:boolean; revision:number }
export interface ArchiveExam { id:number; patientId:number; patientName:string; orderNo:string; profile:ExamProfile; itemName:string; status:string; recordDate:string; metadata:ExamMetadata; summary:string; report:string; adoptedAiText:string; attachmentCount:number; acceptedComparisonId:number|null; thumbnailUrl?:string }
export interface ArchiveDetail { exam:ArchiveExam; attachments:ExamAttachmentItem[] }
export interface Compatibility { status:'COMPARABLE'|'PARTIAL'|'NEEDS_REVIEW'|'INCOMPATIBLE'; reasons:string[]; missing:string[] }
export interface ArchiveCandidate { exam:ArchiveExam; reasons:string[]; compatibility:Compatibility }
export interface ComparisonPair { previous:Selection; current:Selection }
export interface ComparisonStart { previousOrderId:number; currentOrderId:number; pairs:ComparisonPair[]; correspondenceConfirmed:boolean; commonScope:string; previousRevision:number; currentRevision:number }
export interface ComparisonChange { structure:string; category:string; previousFinding:string; currentFinding:string; summary:string; origin:string; previousRefs:string[]; currentRefs:string[]; limitation:string }
export interface ComparisonTask { id:number; previousOrderId:number; currentOrderId:number; status:string; phase:string; version:number; input:ComparisonStart; changes:ComparisonChange[]; error:string|null; createdAt:string; editableCurrent:boolean }
export interface AppliedComparison { taskId:number; version:number; text:string }
export const profileNames:Record<ExamProfile,string>={HEAD_CT:'头颅 CT',CHEST_CT:'胸部 CT',ECG_12LEAD:'十二导联心电图',ABDOMINAL_US:'腹部超声'}
export const compatibilityNames:Record<string,string>={COMPARABLE:'可比较',PARTIAL:'部分可比较',NEEDS_REVIEW:'待核对',INCOMPATIBLE:'不可比较'}
export const changeNames:Record<string,string>={SUSPECTED_NEW:'疑似新增',INCREASED:'增大',DECREASED:'缩小',NO_VISIBLE_CHANGE:'可见范围内未见明确变化',INDETERMINATE:'无法判断'}
export const originNames:Record<string,string>={IMAGE:'图像观察',REPORT:'既有报告',DEVICE:'设备打印参数',DOCTOR:'医生核对'}
export function displayDate(value:string|null|undefined){return value?value.replace('T',' ').slice(0,16):'未记录'}
