import type { AxiosRequestConfig } from 'axios'
import { httpDelete, httpGet, httpPost, httpPut } from './http'
import type { PageResult } from '@/types/api'
import type {
  ApplicableSpecies,
  AppointmentStatus,
  CancelRequestStatus,
  FollowUpStatus,
  PayStatus,
  PetSpecies,
  ServiceItemType,
  UserRole
} from '@/types/enums'
import type {
  AppointmentDetail,
  AppointmentListItem,
  BannerNotice,
  Pet,
  ReminderRule,
  ServiceCategory,
  ServicePricing
} from '@/types/models'
import type {
  AbnormalCheckupItem,
  AdminGroomer,
  AdminReviewItem,
  AdminServiceItem,
  AdminUserItem,
  BannerNoticePayload,
  CancelAuditPayload,
  CategoryPayload,
  DashboardOverview,
  FollowUpPayload,
  ForceCancelPayload,
  GroomerCreatePayload,
  GroomerUpdatePayload,
  OperationLogItem,
  PricingMatrixPayload,
  ReassignPayload,
  ReminderRulePayload,
  ResetPasswordPayload,
  ReviewReplyPayload,
  ReviewVisibilityPayload,
  ScheduleBatchPayload,
  ScheduleBatchResult,
  ScheduleItem,
  ScheduleSavePayload,
  ScheduleUpdatePayload,
  ServiceItemPayload,
  UserStatusPayload
} from '@/types/workspace'

// ==================== Query Interfaces ====================

export interface AdminServicesQuery {
  categoryId?: number
  itemType?: ServiceItemType | string
  status?: number
  keyword?: string
}

export interface AdminGroomersQuery {
  keyword?: string
  specialtySpecies?: ApplicableSpecies | string
  workStatus?: number
}

export interface AdminSchedulesQuery {
  startDate?: string
  endDate?: string
  groomerId?: number
}

export interface AdminAppointmentsQuery {
  orderNo?: string
  keyword?: string
  status?: AppointmentStatus | string
  payStatus?: PayStatus | string
  cancelRequestStatus?: CancelRequestStatus | string
  groomerId?: number
  startDate?: string
  endDate?: string
  page?: number
  size?: number
}

export interface AdminPetsQuery {
  keyword?: string
  species?: PetSpecies | string
  page?: number
  size?: number
}

export interface AbnormalCheckupsQuery {
  followUpStatus?: FollowUpStatus | string
  page?: number
  size?: number
}

export interface AdminReviewsQuery {
  groomerId?: number
  visible?: number
  minRating?: number
  replied?: boolean
  keyword?: string
  page?: number
  size?: number
}

export interface AdminContentQuery {
  contentType?: 'BANNER' | 'NOTICE' | string
  status?: number
}

export interface AdminUsersQuery {
  role?: UserRole | string
  status?: number
  keyword?: string
  page?: number
  size?: number
}

export interface AdminLogsQuery {
  module?: string
  operatorName?: string
  startDate?: string
  endDate?: string
  page?: number
  size?: number
}

// ==================== Dashboard ====================

export function getAdminDashboardOverviewApi(): Promise<DashboardOverview> {
  return httpGet<DashboardOverview>('/admin/dashboard/overview')
}

// ==================== Service Categories, Items & Pricing Matrix ====================

export function listAdminCategoriesApi(): Promise<ServiceCategory[]> {
  return httpGet<ServiceCategory[]>('/admin/service-categories')
}

export function createAdminCategoryApi(payload: CategoryPayload): Promise<ServiceCategory> {
  return httpPost<ServiceCategory>('/admin/service-categories', payload)
}

export function updateAdminCategoryApi(
  id: number,
  payload: CategoryPayload
): Promise<ServiceCategory> {
  return httpPut<ServiceCategory>(`/admin/service-categories/${id}`, payload)
}

export function deleteAdminCategoryApi(id: number): Promise<void> {
  return httpDelete<void>(`/admin/service-categories/${id}`)
}

export function listAdminServicesApi(params?: AdminServicesQuery): Promise<AdminServiceItem[]> {
  return httpGet<AdminServiceItem[]>('/admin/services', { params })
}

export function createAdminServiceApi(payload: ServiceItemPayload): Promise<AdminServiceItem> {
  return httpPost<AdminServiceItem>('/admin/services', payload)
}

export function updateAdminServiceApi(
  id: number,
  payload: ServiceItemPayload
): Promise<AdminServiceItem> {
  return httpPut<AdminServiceItem>(`/admin/services/${id}`, payload)
}

export function deleteAdminServiceApi(id: number): Promise<void> {
  return httpDelete<void>(`/admin/services/${id}`)
}

export function listAdminServicePricingsApi(serviceId: number): Promise<ServicePricing[]> {
  return httpGet<ServicePricing[]>(`/admin/services/${serviceId}/pricings`)
}

export function saveAdminServicePricingsApi(
  serviceId: number,
  payload: PricingMatrixPayload
): Promise<ServicePricing[]> {
  return httpPut<ServicePricing[]>(`/admin/services/${serviceId}/pricings`, payload)
}

// ==================== Groomers ====================

export function listAdminGroomersApi(params?: AdminGroomersQuery): Promise<AdminGroomer[]> {
  return httpGet<AdminGroomer[]>('/admin/groomers', { params })
}

export function createAdminGroomerApi(payload: GroomerCreatePayload): Promise<AdminGroomer> {
  return httpPost<AdminGroomer>('/admin/groomers', payload)
}

export function updateAdminGroomerApi(
  id: number,
  payload: GroomerUpdatePayload
): Promise<AdminGroomer> {
  return httpPut<AdminGroomer>(`/admin/groomers/${id}`, payload)
}

// ==================== Schedules ====================

export function listAdminSchedulesApi(params?: AdminSchedulesQuery): Promise<ScheduleItem[]> {
  return httpGet<ScheduleItem[]>('/admin/schedules', { params })
}

export function saveAdminScheduleApi(
  payload: ScheduleSavePayload,
  config?: AxiosRequestConfig
): Promise<ScheduleItem> {
  return httpPost<ScheduleItem>('/admin/schedules', payload, config)
}

export function updateAdminScheduleApi(
  id: number,
  payload: ScheduleUpdatePayload,
  config?: AxiosRequestConfig
): Promise<ScheduleItem> {
  return httpPut<ScheduleItem>(`/admin/schedules/${id}`, payload, config)
}

export function batchGenerateSchedulesApi(
  payload: ScheduleBatchPayload,
  config?: AxiosRequestConfig
): Promise<ScheduleBatchResult> {
  return httpPost<ScheduleBatchResult>('/admin/schedules/batch', payload, config)
}

// ==================== Appointments Dispatch & Cancel Audit ====================

export function pageAdminAppointmentsApi(
  params?: AdminAppointmentsQuery
): Promise<PageResult<AppointmentListItem>> {
  return httpGet<PageResult<AppointmentListItem>>('/admin/appointments', { params })
}

export function getAdminAppointmentDetailApi(id: number): Promise<AppointmentDetail> {
  return httpGet<AppointmentDetail>(`/admin/appointments/${id}`)
}

export function reassignAppointmentApi(
  id: number,
  payload: ReassignPayload,
  config?: AxiosRequestConfig
): Promise<AppointmentDetail> {
  return httpPut<AppointmentDetail>(`/admin/appointments/${id}/reassign`, payload, config)
}

export function auditCancelRequestApi(
  id: number,
  payload: CancelAuditPayload,
  config?: AxiosRequestConfig
): Promise<AppointmentDetail> {
  return httpPost<AppointmentDetail>(`/admin/appointments/${id}/cancel-audit`, payload, config)
}

export function forceCancelAdminAppointmentApi(
  id: number,
  payload: ForceCancelPayload,
  config?: AxiosRequestConfig
): Promise<AppointmentDetail> {
  return httpPost<AppointmentDetail>(`/admin/appointments/${id}/force-cancel`, payload, config)
}

// ==================== Pets ====================

export function pageAdminPetsApi(params?: AdminPetsQuery): Promise<PageResult<Pet>> {
  return httpGet<PageResult<Pet>>('/admin/pets', { params })
}

// ==================== Abnormal Checkups ====================

export function pageAbnormalCheckupsApi(
  params?: AbnormalCheckupsQuery
): Promise<PageResult<AbnormalCheckupItem>> {
  return httpGet<PageResult<AbnormalCheckupItem>>('/admin/checkups/abnormal', { params })
}

export function recordCheckupFollowUpApi(
  id: number,
  payload: FollowUpPayload
): Promise<AbnormalCheckupItem> {
  return httpPut<AbnormalCheckupItem>(`/admin/checkups/${id}/follow-up`, payload)
}

// ==================== Reminder Rules ====================

export function listAdminReminderRulesApi(): Promise<ReminderRule[]> {
  return httpGet<ReminderRule[]>('/admin/reminder-rules')
}

export function createAdminReminderRuleApi(payload: ReminderRulePayload): Promise<ReminderRule> {
  return httpPost<ReminderRule>('/admin/reminder-rules', payload)
}

export function updateAdminReminderRuleApi(
  id: number,
  payload: ReminderRulePayload
): Promise<ReminderRule> {
  return httpPut<ReminderRule>(`/admin/reminder-rules/${id}`, payload)
}

export function deleteAdminReminderRuleApi(id: number): Promise<void> {
  return httpDelete<void>(`/admin/reminder-rules/${id}`)
}

// ==================== Reviews ====================

export function pageAdminReviewsApi(
  params?: AdminReviewsQuery
): Promise<PageResult<AdminReviewItem>> {
  return httpGet<PageResult<AdminReviewItem>>('/admin/reviews', { params })
}

export function replyAdminReviewApi(
  id: number,
  payload: ReviewReplyPayload
): Promise<AdminReviewItem> {
  return httpPut<AdminReviewItem>(`/admin/reviews/${id}/reply`, payload)
}

export function toggleAdminReviewVisibilityApi(
  id: number,
  payload: ReviewVisibilityPayload
): Promise<AdminReviewItem> {
  return httpPut<AdminReviewItem>(`/admin/reviews/${id}/visibility`, payload)
}

// ==================== Banners & Notices ====================

export function listAdminBannersNoticesApi(params?: AdminContentQuery): Promise<BannerNotice[]> {
  return httpGet<BannerNotice[]>('/admin/banners-notices', { params })
}

export function createAdminBannerNoticeApi(payload: BannerNoticePayload): Promise<BannerNotice> {
  return httpPost<BannerNotice>('/admin/banners-notices', payload)
}

export function updateAdminBannerNoticeApi(
  id: number,
  payload: BannerNoticePayload
): Promise<BannerNotice> {
  return httpPut<BannerNotice>(`/admin/banners-notices/${id}`, payload)
}

export function deleteAdminBannerNoticeApi(id: number): Promise<void> {
  return httpDelete<void>(`/admin/banners-notices/${id}`)
}

// ==================== Users ====================

export function pageAdminUsersApi(params?: AdminUsersQuery): Promise<PageResult<AdminUserItem>> {
  return httpGet<PageResult<AdminUserItem>>('/admin/users', { params })
}

export function updateAdminUserStatusApi(
  id: number,
  payload: UserStatusPayload
): Promise<AdminUserItem> {
  return httpPut<AdminUserItem>(`/admin/users/${id}/status`, payload)
}

export function resetAdminUserPasswordApi(
  id: number,
  payload: ResetPasswordPayload
): Promise<void> {
  return httpPut<void>(`/admin/users/${id}/reset-password`, payload)
}

// ==================== Operation Logs ====================

export function pageAdminOperationLogsApi(
  params?: AdminLogsQuery
): Promise<PageResult<OperationLogItem>> {
  return httpGet<PageResult<OperationLogItem>>('/admin/operation-logs', { params })
}
