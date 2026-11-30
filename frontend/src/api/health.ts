import { httpDelete, httpGet, httpPost, httpPut } from './http'
import type { PageResult } from '@/types/api'
import type { ApplicableSpecies, HealthRecordType, ReminderStatus } from '@/types/enums'
import type {
  HealthRecord,
  HealthRecordPayload,
  HealthReminder,
  ReminderRule,
  WeightTrend
} from '@/types/models'

export interface HealthTimelineQuery {
  recordType?: HealthRecordType | string
  page?: number
  size?: number
}

export interface MyRemindersQuery {
  petId?: number
  status?: ReminderStatus | string
}

export function getHealthTimelineApi(
  petId: number,
  params?: HealthTimelineQuery
): Promise<PageResult<HealthRecord>> {
  return httpGet<PageResult<HealthRecord>>(`/pets/${petId}/health-timeline`, { params })
}

export function getWeightTrendApi(petId: number): Promise<WeightTrend> {
  return httpGet<WeightTrend>(`/pets/${petId}/weight-trend`)
}

export function createHealthRecordApi(
  petId: number,
  payload: HealthRecordPayload
): Promise<HealthRecord> {
  return httpPost<HealthRecord>(`/pets/${petId}/health-records`, payload)
}

export function updateHealthRecordApi(
  petId: number,
  recordId: number,
  payload: HealthRecordPayload
): Promise<HealthRecord> {
  return httpPut<HealthRecord>(`/pets/${petId}/health-records/${recordId}`, payload)
}

export function deleteHealthRecordApi(petId: number, recordId: number): Promise<void> {
  return httpDelete<void>(`/pets/${petId}/health-records/${recordId}`)
}

export function listActiveReminderRulesApi(
  species?: ApplicableSpecies | string
): Promise<ReminderRule[]> {
  return httpGet<ReminderRule[]>('/reminder-rules/active', {
    params: species ? { species } : undefined
  })
}

export function listMyRemindersApi(params?: MyRemindersQuery): Promise<HealthReminder[]> {
  return httpGet<HealthReminder[]>('/reminders', { params })
}

export function updateReminderStatusApi(
  id: number,
  status: Extract<ReminderStatus, 'DONE' | 'IGNORED'> | ReminderStatus
): Promise<HealthReminder> {
  return httpPut<HealthReminder>(`/reminders/${id}/status`, { status })
}
