import {
  createExamOrder, createLabOrder,
  fetchExamItems, fetchLabItems,
  fetchDoctorExamOrders, fetchDoctorExamResults,
  fetchDoctorLabOrders, fetchDoctorLabResults,
  fetchExamDoctorOrders, fetchExamDoctorOrderDetail,
  fetchLabDoctorOrders, fetchLabDoctorOrderDetail,
  startExamOrder, startLabOrder,
  completeExamOrder, completeLabOrder,
  interpretExamResult, interpretLabResult,
} from '@/api/client'

export function useDoctorOrder() {
  return {
    createExamOrder, createLabOrder,
    fetchExamItems, fetchLabItems,
    fetchDoctorExamOrders, fetchDoctorExamResults,
    fetchDoctorLabOrders, fetchDoctorLabResults,
    fetchExamDoctorOrders, fetchExamDoctorOrderDetail,
    fetchLabDoctorOrders, fetchLabDoctorOrderDetail,
    startExamOrder, startLabOrder,
    completeExamOrder, completeLabOrder,
    interpretExamResult, interpretLabResult,
  }
}
