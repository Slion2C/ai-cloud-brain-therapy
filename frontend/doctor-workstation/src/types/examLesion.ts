import type { ReportData, ExamAiTask } from './examAi'
export interface CtSeries { id:string; batch:string; shape:number[]; spacing:number[]; affineLps:number[][]; orientation:number[]; burnedInFlag:boolean; digest:string }
export interface Lesion { lesionId:string; box:number[]; confidence:number; origin:'DETECTOR'|'DOCTOR'; mask:null; anatomy:string; description:string; measurement:string; sizeMm?:number|null; lowConfidence:boolean }
export interface LesionSession { enabled:boolean; status:string; phase?:string; version:number; import?:{batchId:string; patientIdentifier:string; series:CtSeries[]}; seriesId?:string; pixelsReviewed:boolean; patientConfirmed:boolean; lesions:Lesion[]; analysisTaskId?:number; updatedAt?:string; error?:string; retrievalStatus?:string }
export interface LesionCase { evidenceId:string; caseId:string; historicalLesionId:string; evidenceType:string; source:string; version:string; excerpt:string; roiImage:string; similarity:number; rerankScore:number }
export interface PositionPrior { caseCount:number; knownLocationCount:number; locations:{anatomy:string;count:number;caseIds:string[];evidenceIds:string[]}[] }
export type { ReportData, ExamAiTask }
