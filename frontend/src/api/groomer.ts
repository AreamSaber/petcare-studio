import type { AxiosRequestConfig } from 'axios'
import { httpGet, httpPost } from './http'
import type { PageResult } from '@/types/api'
import type { AppointmentStatus } from '@/types/enums'
import type {
  CheckInPayload,
  CheckupSubmitPayload,
  CheckupSubmitResult,
  GroomerDashboard,
  GroomerQueueItem,
  ScheduleItem,
  StageAdvancePayload
} from '@/types/workspace'

export interface GroomerAppointmentsQuery {
  status?: AppointmentStatus | string
  startDate?: string
  endDate?: string
  page?: number
  size?: number
}

export interface GroomerSchedulesQuery {
  startDate?: string
  endDate?: string
}

export function getGroomerDashboardApi(): Promise<GroomerDashboard> {
  return httpGet<GroomerDashboard>('/groomer/dashboard')
}

export function listGroomerAppointmentsApi(
  params?: GroomerAppointmentsQuery
): Promise<PageResult<GroomerQueueItem>> {
  return httpGet<PageResult<GroomerQueueItem>>('/groomer/appointments', { params })
}

export function listGroomerSchedulesApi(params?: GroomerSchedulesQuery): Promise<ScheduleItem[]> {
  return httpGet<ScheduleItem[]>('/groomer/schedules', { params })
}

export function checkInAppointmentApi(
  id: number,
  payload: CheckInPayload,
  config?: AxiosRequestConfig
): Promise<GroomerQueueItem> {
  return httpPost<GroomerQueueItem>(`/groomer/appointments/${id}/check-in`, payload, config)
}

export function startCheckupApi(
  id: number,
  config?: AxiosRequestConfig
): Promise<GroomerQueueItem> {
  return httpPost<GroomerQueueItem>(`/groomer/appointments/${id}/start-checkup`, undefined, config)
}

export function submitCheckupApi(
  id: number,
  payload: CheckupSubmitPayload,
  config?: AxiosRequestConfig
): Promise<CheckupSubmitResult> {
  return httpPost<CheckupSubmitResult>(`/groomer/appointments/${id}/checkup`, payload, config)
}

export function advanceStageApi(
  id: number,
  payload: StageAdvancePayload,
  config?: AxiosRequestConfig
): Promise<GroomerQueueItem> {
  return httpPost<GroomerQueueItem>(`/groomer/appointments/${id}/stage`, payload, config)
}

export function markNoShowApi(
  id: number,
  config?: AxiosRequestConfig
): Promise<GroomerQueueItem> {
  return httpPost<GroomerQueueItem>(`/groomer/appointments/${id}/no-show`, undefined, config)
}
