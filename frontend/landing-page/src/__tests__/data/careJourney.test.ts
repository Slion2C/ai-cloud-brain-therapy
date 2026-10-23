import { describe, expect, it } from 'vitest'
import {
  careJourney,
  careJourneyPhases,
  getCareStage,
  getCareStagesForPhase,
  trainingStages,
} from '@/data/careJourney'

describe('careJourney data model', () => {
  it('keeps the seven clinical stages in patient-to-result order', () => {
    expect(careJourney.map((stage) => stage.id)).toEqual([
      'patient-consult',
      'ai-triage',
      'registration',
      'doctor-consult',
      'exam-lab',
      'record-prescription',
      'patient-records',
    ])
    expect(careJourney.every((stage) => stage.route.startsWith('/'))).toBe(true)
  })

  it('describes evidence, safety gates, and roles for every stage', () => {
    expect(careJourney).toHaveLength(7)
    for (const stage of careJourney) {
      expect(stage.label).toBeTruthy()
      expect(stage.summary).toBeTruthy()
      expect(stage.evidence.length).toBeGreaterThan(0)
      expect(['READY_FOR_REVIEW', 'REVIEW_REQUIRED', 'BLOCKED']).toContain(stage.gate)
      expect(['PATIENT', 'AI', 'DOCTOR', 'EXAM', 'LAB']).toContain(stage.role)
    }

    expect(getCareStage('exam-lab')).toMatchObject({
      route: '/orders/exam/create',
      relatedRoutes: ['/orders/lab/create'],
      evidence: expect.arrayContaining(['VISION', 'LAB']),
    })
    expect(getCareStage('doctor-consult')?.role).toBe('DOCTOR')
  })

  it('groups the clinical flow into four display phases', () => {
    expect(careJourneyPhases).toHaveLength(4)
    const groupedIds = careJourneyPhases.flatMap((phase) => phase.stageIds)
    expect(new Set(groupedIds).size).toBe(7)
    for (const phase of careJourneyPhases) {
      expect(getCareStagesForPhase(phase).length).toBe(phase.stageIds.length)
    }
  })

  it('keeps teaching flow separate and free of patient identifiers', () => {
    expect(trainingStages).toHaveLength(5)
    expect(trainingStages.map((step) => step.id)).toEqual([
      'deidentify',
      'consent',
      'publish',
      'dialogue',
      'review',
    ])
    const serialized = JSON.stringify(trainingStages)
    expect(serialized).not.toMatch(/patient.?id|挂号号|姓名|电话/i)
    expect(serialized).toContain('/training')
  })
})
