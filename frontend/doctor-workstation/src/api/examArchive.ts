import { examArchiveRequest as request } from './client'
import type { ArchivePatient, ArchiveExam, ArchiveDetail, ArchiveCandidate, Compatibility, ExamMetadata, ComparisonTask, ComparisonStart, ComparisonChange, AppliedComparison, Page } from '@/types/examArchive'
export const archiveApi={
  patients:(keyword='',page=0)=>request<Page<ArchivePatient>>(`patients?keyword=${encodeURIComponent(keyword)}&page=${page}&size=20`),
  exams:(id:number,profile='',days=90,page=0,relatedOnly=false)=>request<Page<ArchiveExam>>(`patients/${id}/exams?profile=${encodeURIComponent(profile)}&days=${days}&page=${page}&size=10&relatedOnly=${relatedOnly}`),
  detail:(id:number)=>request<ArchiveDetail>(`exams/${id}`),
  metadata:(id:number,value:ExamMetadata)=>request<ExamMetadata>(`exams/${id}/metadata`,value),
  related:(id:number,days=90)=>request<ArchiveCandidate[]>(`exams/${id}/related?days=${days}`),
  compatibility:(previous:number,current:number)=>request<Compatibility>(`compatibility?previous=${previous}&current=${current}`),
  start:(input:ComparisonStart)=>request<ComparisonTask>('comparisons',input),
  task:(id:number)=>request<ComparisonTask>(`comparisons/${id}`),
  tasks:(id:number)=>request<ComparisonTask[]>(`exams/${id}/comparisons`),
  confirm:(id:number,version:number,changes:ComparisonChange[])=>request<ComparisonTask>(`comparisons/${id}/confirm`,{version,changes}),
  edit:(id:number,version:number)=>request<ComparisonTask>(`comparisons/${id}/edit`,{version}),
  cancel:(id:number,version:number)=>request<ComparisonTask>(`comparisons/${id}/cancel`,{version}),
  apply:(id:number,version:number)=>request<AppliedComparison>(`comparisons/${id}/apply`,{version}),
  invalidate:(id:number)=>request<void>(`exams/${id}/invalidate`,{}),
}
