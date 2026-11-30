import type { AxiosRequestConfig } from 'axios'
import { httpGet, httpPost, httpPut } from './http'
import type { PageResult } from '@/types/api'
import type { AppointmentStatus } from '@/types/enums'
import type {
  AppointmentDetail,
  AppointmentListItem,
  AvailableSlotsData,
  CancelAppointmentPayload,
  CreateAppointmentPayload,
  CreateReviewPayload,
  QuoteData,
  QuotePayload,
  ReschedulePayload,
  SubmittedReview
} from '@/types/models'

export interface AvailableSlotsQuery {
  date: string
  petId: number
  durationMinutes: number
  excludeAppointmentId?: number
}

export interface MyAppointmentsQuery {
  status?: AppointmentStatus | string
  page?: number
  size?: number
}

export function quoteAppointmentApi(
  payload: QuotePayload,
  config?: AxiosRequestConfig
): Promise<QuoteData> {
  return httpPost<QuoteData>('/appointments/quote', payload, config)
}

export function getAvailableSlotsApi(params: AvailableSlotsQuery): Promise<AvailableSlotsData> {
  return httpGet<AvailableSlotsData>('/appointments/available-slots', { params })
}

export function createAppointmentApi(
  payload: CreateAppointmentPayload,
  config?: AxiosRequestConfig
): Promise<AppointmentDetail> {
  return httpPost<AppointmentDetail>('/appointments', payload, config)
}

export function listMyAppointmentsApi(
  params?: MyAppointmentsQuery
): Promise<PageResult<AppointmentListItem>> {
  return httpGet<PageResult<AppointmentListItem>>('/appointments', { params })
}

export function getAppointmentDetailApi(id: number): Promise<AppointmentDetail> {
  return httpGet<AppointmentDetail>(`/appointments/${id}`)
}

export function mockPayAppointmentApi(id: number): Promise<AppointmentDetail> {
  return httpPost<AppointmentDetail>(`/appointments/${id}/mock-pay`)
}

export function rescheduleAppointmentApi(
  id: number,
  payload: ReschedulePayload,
  config?: AxiosRequestConfig
): Promise<AppointmentDetail> {
  return httpPut<AppointmentDetail>(`/appointments/${id}/reschedule`, payload, config)
}

export function cancelAppointmentApi(
  id: number,
  payload?: CancelAppointmentPayload
): Promise<AppointmentDetail> {
  return httpPost<AppointmentDetail>(`/appointments/${id}/cancel`, payload ?? {})
}

export function submitCancelRequestApi(
  id: number,
  payload?: CancelAppointmentPayload
): Promise<AppointmentDetail> {
  return httpPost<AppointmentDetail>(`/appointments/${id}/cancel-request`, payload ?? {})
}

export function submitReviewApi(
  appointmentId: number,
  payload: CreateReviewPayload
): Promise<SubmittedReview> {
  return httpPost<SubmittedReview>(`/appointments/${appointmentId}/review`, payload)
}
