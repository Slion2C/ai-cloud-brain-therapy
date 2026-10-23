import { reactive, ref } from 'vue'
import type { QueuePatient } from '@/types'
import { appendCopilotSegment, updateCopilotSegment, confirmCopilotDraft, createCopilotSession, generateCopilotDraft, acknowledgeCopilotAlert, getDoctorInfo, getDoctorToken } from '@/api/client'
import { useRealtimeAsr } from '@/composables/useRealtimeAsr'
import type { CopilotAction, CopilotCompletionResult, CopilotDraft, CopilotPatientContext, CopilotSession, CopilotSpeaker, TranscriptSegment } from '@/types/consultationCopilot'

const sessions = reactive<Record<number, CopilotSession>>({})
const sessionOwners = new Map<number, string>()
const sessionRequests = new Map<string, { patientId: number; session: CopilotSession }>()
const generating = ref(false)
const generatingPatientId = ref<number | null>(null)
const error = ref('')
const realtimeAsr = useRealtimeAsr()
const requiredDraftFields = ['chiefComplaint', 'presentHistory', 'diagnosis', 'treatmentAdvice']
const STORAGE_PREFIX = 'doctor-copilot-session:v2:'

function now() { return new Date().toISOString() }
function identity() { const d = getDoctorInfo(); return String(d?.doctorAccountId || d?.username || getDoctorToken() || 'anonymous') }
function key(registrationId: number, owner = identity()) { return `${STORAGE_PREFIX}${encodeURIComponent(owner)}:${registrationId}` }
function persist(session: CopilotSession) { try { localStorage.setItem(key(session.registrationId), JSON.stringify({ session })) } catch { /* offline cache is best effort */ } }
function restore(registrationId: number) { try { const parsed = JSON.parse(localStorage.getItem(key(registrationId)) || 'null'); return parsed?.session || null } catch { return null } }
function emptyContext(): CopilotPatientContext { return { allergies: '未登记', pastHistory: '未登记', currentMedication: '未登记', timeline: [], resultSummaries: [] } }
function emptySession(patient: QueuePatient): CopilotSession { return reactive({ id: 'pending-' + patient.registrationId, registrationId: patient.registrationId, patientId: patient.patientId, version: 0, status: 'ACTIVE', transcript: [], draft: null, alerts: [], actions: [], context: emptyContext(), updatedAt: now() }) as CopilotSession }
function find(registrationId: number) { return sessionOwners.get(registrationId) === identity() ? sessions[registrationId] : undefined }
function merge(session: CopilotSession, incoming: CopilotSession) { Object.assign(session, incoming, { transcript: incoming.transcript || [], alerts: incoming.alerts || [], actions: incoming.actions || [], context: incoming.context || emptyContext() }); persist(session) }
function missing(sections: Record<string, string>) { return requiredDraftFields.filter(field => !sections[field]?.trim()) }
function localDraft(session: CopilotSession): CopilotDraft { const sections = { chiefComplaint: '', presentHistory: '', pastHistory: session.context.pastHistory || '', physicalExam: '', diagnosis: '', treatmentAdvice: '' }; return { id: session.id + '-manual', version: session.version, status: 'EDITED', sections, missingFields: missing(sections), sourceRefs: ['医生手工填写'], generatedAt: now(), modelUsed: false, mockUsed: false, errorMessage: undefined } as CopilotDraft }

export interface CopilotComposerDraft { text: string; speaker: CopilotSpeaker }
function composerKey(registrationId: number) { return key(registrationId) + ':composer' }

export function useConsultationCopilot() {
  const voiceSupported = realtimeAsr.voiceSupported
  function ensureSession(patient: QueuePatient) {
    const owner = identity()
    const requestKey = key(patient.registrationId, owner)
    const pending = sessionRequests.get(requestKey)
    let session = sessions[patient.registrationId]
    if (!session || sessionOwners.get(patient.registrationId) !== owner || session.patientId !== patient.patientId) {
      session = pending?.patientId === patient.patientId ? pending.session : emptySession(patient)
      if (session !== pending?.session) {
        const stored = restore(patient.registrationId)
        if (stored?.registrationId === patient.registrationId && stored?.patientId === patient.patientId) Object.assign(session, stored)
      }
      sessions[patient.registrationId] = session
      sessionOwners.set(patient.registrationId, owner)
    }
    if (pending?.session === session && pending.patientId === patient.patientId) return session

    const request = { patientId: patient.patientId, session }
    sessionRequests.set(requestKey, request)
    const isCurrent = () => identity() === owner
      && sessionOwners.get(patient.registrationId) === owner
      && sessions[patient.registrationId] === session
      && sessionRequests.get(requestKey) === request
      && session.patientId === patient.patientId

    void createCopilotSession({ registrationId: patient.registrationId, patientId: patient.patientId })
      .then(remote => {
        if (!isCurrent()) return
        if (remote.registrationId !== patient.registrationId || remote.patientId !== patient.patientId) {
          throw new Error('接诊会话与当前挂号或患者不匹配，请刷新后重试')
        }
        merge(session, remote)
        error.value = ''
      })
      .catch(cause => { if (isCurrent()) error.value = cause instanceof Error ? cause.message : '接诊会话加载失败' })
      .finally(() => { if (sessionRequests.get(requestKey) === request) sessionRequests.delete(requestKey) })
    return session
  }
  function sessionFor(registrationId: number) { return find(registrationId) }
  function addSegment(sessionId: string, registrationId: number, payload: Pick<TranscriptSegment, 'speaker' | 'text' | 'source'> & Partial<TranscriptSegment>) {
    const session = sessionFor(registrationId); if (!session || session.id !== sessionId || !payload.text.trim()) return
    const local: TranscriptSegment = { id: 'local-' + Date.now(), speaker: payload.speaker, text: payload.text.trim(), source: payload.source, confidence: payload.confidence, startMs: payload.startMs, endMs: payload.endMs, edited: payload.edited ?? payload.source === 'TYPED' }
    session.transcript.push(local); persist(session)
    void appendCopilotSegment({ sessionId, expectedVersion: session.version, segment: { speaker: local.speaker, text: local.text, source: local.source, confidence: local.confidence, startMs: local.startMs, endMs: local.endMs, edited: local.edited } }).then(saved => { local.id = saved.id; session!.version += 1; session!.updatedAt = now(); persist(session!) }).catch(cause => { error.value = cause instanceof Error ? cause.message : '转写保存失败' })
  }
  function updateSegment(registrationId: number, segmentId: string, text: string) { const session = sessionFor(registrationId); const segment = session?.transcript.find(x => x.id === segmentId); if (!session || !segment || !text.trim()) return; segment.text = text.trim(); segment.edited = true; persist(session); void updateCopilotSegment({ sessionId: session.id, segmentId, expectedVersion: session.version, segment: { speaker: segment.speaker, text: segment.text, source: segment.source, confidence: segment.confidence, startMs: segment.startMs, endMs: segment.endMs, edited: true } }).then(() => { session.version += 1; session.updatedAt = now(); persist(session) }).catch(cause => { error.value = cause instanceof Error ? cause.message : '转写保存失败' }) }
  function flipSegmentRole(registrationId: number, sessionId: string, segmentId: string): CopilotSpeaker | null { const session = sessionFor(registrationId); if (!session || session.id !== sessionId) return null; const segment = session.transcript.find(x => x.id === segmentId); if (!segment) return null; segment.speaker = segment.speaker === 'DOCTOR' ? 'PATIENT' : 'DOCTOR'; segment.edited = true; persist(session); void updateCopilotSegment({ sessionId, segmentId, expectedVersion: session.version, segment: { speaker: segment.speaker, text: segment.text, source: segment.source, confidence: segment.confidence, startMs: segment.startMs, endMs: segment.endMs, edited: true } }).then(() => { session.version += 1; session.updatedAt = now(); persist(session) }).catch(cause => { error.value = cause instanceof Error ? cause.message : '角色归因保存失败' }); return segment.speaker }
  async function generateDraft(registrationId: number) {
    const session = sessionFor(registrationId); if (!session || session.id.startsWith('pending-')) return null
    generating.value = true; generatingPatientId.value = registrationId; error.value = ''
    try { const draft = await generateCopilotDraft({ sessionId: session.id, expectedVersion: session.version, sections: session.draft?.sections }); session.draft = draft; session.version = Math.max(session.version, draft.version + 1); session.updatedAt = now(); persist(session); return draft } catch (cause) { error.value = cause instanceof Error ? cause.message : 'AI 草稿生成失败'; return null } finally { generating.value = false; generatingPatientId.value = null }
  }
  function updateDraftSection(registrationId: number, field: string, value: string) { const session = sessionFor(registrationId); if (!session?.draft) return; session.draft.sections[field] = value; session.draft.missingFields = missing(session.draft.sections); session.draft.status = 'EDITED'; session.updatedAt = now(); persist(session) }
  async function confirmDraft(registrationId: number) {
    const session = sessionFor(registrationId); if (!session?.draft || missing(session.draft.sections).length) return false
    if (session.id.startsWith('pending-') || session.draft.id.endsWith('-manual')) { session.draft.status = 'CONFIRMED'; persist(session); return true }
    try { session.draft = await confirmCopilotDraft({ sessionId: session.id, expectedVersion: session.version, sections: session.draft.sections }); session.version += 1; session.updatedAt = now(); persist(session); return true } catch (cause) { error.value = cause instanceof Error ? cause.message : '病历确认失败'; return false }
  }
  async function acknowledgeAlert(registrationId: number, alertId: string) { const session = sessionFor(registrationId); const alert = session?.alerts.find(x => x.id === alertId); if (!session || !alert || alert.acknowledged) return; try { const remote = await acknowledgeCopilotAlert({ sessionId: session.id, expectedVersion: session.version, alertId, acknowledged: true }); merge(session, remote) } catch (cause) { error.value = cause instanceof Error ? cause.message : '风险提醒确认失败' } }
  function setActionState(registrationId: number, actionId: string, state: CopilotAction['state']) { const session = sessionFor(registrationId); const action = session?.actions.find(x => x.id === actionId); if (action) { action.state = state; persist(session!) } }
  function startManualDraft(registrationId: number) { const session = sessionFor(registrationId); if (session && !session.draft) { session.draft = localDraft(session); persist(session) } return session?.draft || null }
  function complete(registrationId: number): CopilotCompletionResult { const session = sessionFor(registrationId); if (!session) return { ok: false, reason: '接诊会话不存在' }; const critical = session.alerts.filter(x => x.severity === 'CRITICAL' && !x.acknowledged); return critical.length ? { ok: false, reason: '请先确认或处理全部高风险提醒' } : { ok: true } }
  function clearPersistedSession(registrationId: number) { const session = sessionFor(registrationId); if (session) { localStorage.removeItem(key(session.registrationId)); localStorage.removeItem(composerKey(session.registrationId)); sessionRequests.delete(key(session.registrationId)); sessionOwners.delete(session.registrationId); delete sessions[session.registrationId] } }
  function rememberRegistration(registrationId: number) { try { localStorage.setItem(`${STORAGE_PREFIX}${encodeURIComponent(identity())}:last-registration`, String(registrationId)) } catch {} }
  function getRememberedRegistration() { const n = Number(localStorage.getItem(`${STORAGE_PREFIX}${encodeURIComponent(identity())}:last-registration`)); return Number.isFinite(n) ? n : 0 }
  function loadComposerDraft(registrationId: number): CopilotComposerDraft | null { try { const value = JSON.parse(localStorage.getItem(composerKey(registrationId)) || 'null'); return value?.text ? value : null } catch { return null } }
  function saveComposerDraft(registrationId: number, draft: CopilotComposerDraft) { try { localStorage.setItem(composerKey(registrationId), JSON.stringify(draft)) } catch {} }
  function clearComposerDraft(registrationId: number) { localStorage.removeItem(composerKey(registrationId)) }
  async function toggleVoice(registrationId: number, sessionId: string) { if (realtimeAsr.status.value !== 'idle') { await realtimeAsr.stop(); return } await realtimeAsr.start(({ text, confidence }) => addSegment(sessionId, registrationId, { speaker: 'UNKNOWN', source: 'ASR', confidence, edited: false, text })) }
  return { sessions, generating, generatingPatientId, voiceRecording: realtimeAsr.voiceRecording, voiceSupported, voiceError: realtimeAsr.voiceError, error, ensureSession, addSegment, updateSegment, flipSegmentRole, generateDraft, updateDraftSection, confirmDraft, acknowledgeAlert, setActionState, startManualDraft, complete, clearPersistedSession, rememberRegistration, getRememberedRegistration, loadComposerDraft, saveComposerDraft, clearComposerDraft, toggleVoice }
}
