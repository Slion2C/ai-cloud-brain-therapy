// API client 类型声明

export function getDoctorToken(): string | null
export function getDoctorInfo(): Record<string, any> | null
export function saveDoctorSession(payload: Record<string, any>): void
export function clearDoctorSession(): void
export function getCurrentPatientContext(): Record<string, any> | null
export function saveCurrentPatientContext(patient: Record<string, any>): void
export function clearCurrentPatientContext(): void

export function apiRequest(path: string, options?: Record<string, any>): Promise<any>

export function doctorLogin(username: string, password: string): Promise<any>
export function fetchDoctorWorkbench(roleId: string): Promise<any>
export function fetchDoctorPatientQueue(): Promise<any>
export function fetchDoctorPatientDetail(registrationId: string | number): Promise<any>
export function completeDoctorVisit(registrationId: string | number): Promise<any>
export function saveConsultation(payload: Record<string, any>): Promise<any>
export function generateMedicalRecord(consultationId: string | number): Promise<any>
export function saveMedicalRecord(payload: Record<string, any>): Promise<any>
export function fetchDoctorMedicalRecords(patientId: string | number): Promise<any>
export function fetchDoctorMedicalRecordDetail(recordId: string): Promise<any>

export function checkPrescription(payload: Record<string, any>): Promise<any>
export function createPrescription(payload: Record<string, any>): Promise<any>
export function fetchDoctorPrescriptionDetail(prescriptionId: string | number): Promise<any>

export function fetchExamItems(): Promise<any>
export function fetchLabItems(): Promise<any>
export function createExamOrder(payload: Record<string, any>): Promise<any>
export function createLabOrder(payload: Record<string, any>): Promise<any>
export function fetchDoctorExamOrders(patientId?: string | number): Promise<any>
export function fetchDoctorExamResults(params?: Record<string, any>): Promise<any>
export function fetchExamDoctorOrders(params?: Record<string, any>): Promise<any>
export function fetchExamDoctorOrderDetail(orderId: string): Promise<any>
export function startExamOrder(orderId: string): Promise<any>
export function completeExamOrder(payload: Record<string, any>): Promise<any>
export function interpretExamResult(payload: Record<string, any>): Promise<any>

export function fetchDoctorLabOrders(patientId?: string | number): Promise<any>
export function fetchDoctorLabResults(params?: Record<string, any>): Promise<any>
export function fetchLabDoctorOrders(params?: Record<string, any>): Promise<any>
export function fetchLabDoctorOrderDetail(orderId: string): Promise<any>
export function startLabOrder(orderId: string): Promise<any>
export function completeLabOrder(payload: Record<string, any>): Promise<any>
export function interpretLabResult(payload: Record<string, any>): Promise<any>

export function fetchPharmacyDispenseList(keyword?: string): Promise<any>
export function confirmPharmacyDispense(prescriptionId: string | number): Promise<any>
export function fetchPharmacyReturnList(keyword?: string): Promise<any>
export function confirmPharmacyReturn(prescriptionId: string | number, reason: string): Promise<any>
export function fetchPharmacyInventory(): Promise<any>
export function updatePharmacyInventory(payload: Record<string, any>): Promise<any>
export function fetchPharmacyTransactions(type?: string): Promise<any>

export function fetchNotifications(): Promise<any>
export function markNotificationRead(notificationId: string | number): Promise<any>
