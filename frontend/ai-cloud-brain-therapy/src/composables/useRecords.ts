import type {
  MedicalRecordSummary,
  MedicalRecordDetail,
  PrescriptionSummary,
  PrescriptionDetail,
  ExamResultSummary,
  ExamResultDetail,
  LabResultSummary,
  LabResultDetail,
  LesionVisualization,
} from '@/types'
import { getJson } from '@/api/client'

export function useRecords() {
  async function getMedicalRecordList(): Promise<MedicalRecordSummary[]> {
    return getJson('/api/medical-record/list')
  }

  async function getMedicalRecordDetail(id: string | number): Promise<MedicalRecordDetail> {
    return getJson(`/api/medical-record/detail/${id}`)
  }

  async function getPrescriptionList(): Promise<PrescriptionSummary[]> {
    return getJson('/api/prescription/list')
  }

  async function getPrescriptionDetail(id: string | number): Promise<PrescriptionDetail> {
    return getJson(`/api/prescription/detail/${id}`)
  }

  async function getExamResultList(): Promise<ExamResultSummary[]> {
    return getJson('/api/exam-result/list')
  }

  async function getExamResultDetail(examId: string | number): Promise<ExamResultDetail> {
    return getJson(`/api/exam-result/detail/${examId}`)
  }

  async function getExamLesionView(examId: string | number): Promise<LesionVisualization> {
    return getJson(`/api/exam-result/detail/${examId}/lesion-view`)
  }

  async function getLabResultList(): Promise<LabResultSummary[]> {
    return getJson('/api/lab-result/list')
  }

  async function getLabResultDetail(labId: string | number): Promise<LabResultDetail> {
    return getJson(`/api/lab-result/detail/${labId}`)
  }

  return {
    getMedicalRecordList, getMedicalRecordDetail,
    getPrescriptionList, getPrescriptionDetail,
    getExamResultList, getExamResultDetail, getExamLesionView,
    getLabResultList, getLabResultDetail,
  }
}
