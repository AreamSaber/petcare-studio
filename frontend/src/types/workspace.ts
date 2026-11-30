import type {
  ApplicableSpecies,
  AppointmentStatus,
  CancelRequestStatus,
  CheckupCoatStatus,
  CheckupEarStatus,
  CheckupMoodStatus,
  CheckupSkinStatus,
  CoatType,
  FollowUpStatus,
  HealthRecordType,
  NaiveTagType,
  PetSizeLevel,
  PetSpecies,
  ScheduleStatus,
  ServiceItemType,
  ServiceStage,
  UserRole
} from './enums'
import type { PetAlertTag } from './models'

// ==================== Schedule Enum Labels ====================

export const SCHEDULE_STATUS_LABELS: Record<ScheduleStatus, string> = {
  WORKING: '正常接单',
  REST: '休息日',
  LEAVE: '请假'
}

export const SCHEDULE_STATUS_TAG_TYPES: Record<ScheduleStatus, NaiveTagType> = {
  WORKING: 'success',
  REST: 'default',
  LEAVE: 'warning'
}

// ==================== Groomer Workbench & Checkup ====================

/** Maps backend com.petcare.entity.GroomingCheckup */
export interface GroomingCheckupEntity {
  id: number
  appointmentId: number
  petId: number
  groomerId: number
  alertConfirmed: number
  alertConfirmedAt: string | null
  skinStatus: CheckupSkinStatus
  earStatus: CheckupEarStatus
  coatStatus: CheckupCoatStatus
  moodStatus: CheckupMoodStatus
  weightKg: number | null
  hasAbnormality: number
  suitableForGrooming: number
  findings: string | null
  photoUrls: string[] | null
  careAdvice: string | null
  followUpStatus: FollowUpStatus
  followUpNote: string | null
  followedBy: number | null
  followedAt: string | null
  createdAt: string | null
  updatedAt?: string | null
}

/** Maps backend GroomerWorkbenchDtos.GroomerQueueItemVO */
export interface GroomerQueueItem {
  id: number
  orderNo: string
  appointmentDate: string
  startTime: string
  endTime: string
  totalDurationMinutes: number
  status: AppointmentStatus
  serviceStage: ServiceStage
  cancelRequestStatus: CancelRequestStatus
  ownerNickname: string | null
  ownerPhoneMasked: string | null
  petId: number
  petName: string | null
  petSpecies: PetSpecies | null
  petBreed: string | null
  petSizeLevel: PetSizeLevel | null
  petCoatType: CoatType | null
  petAvatarUrl: string | null
  petDeleted?: boolean
  alertTags: PetAlertTag[]
  itemNames: string[]
  ownerRemark: string | null
  checkup: GroomingCheckupEntity | null
}

/** Maps backend GroomerWorkbenchDtos.GroomerDashboardVO */
export interface GroomerDashboard {
  todayPendingCount: number
  todayInServiceCount: number
  todayCompletedCount: number
  avgRating: number
  totalCompletedOrders: number
  todayQueue: GroomerQueueItem[]
}

/** Maps backend GroomerWorkbenchDtos.CheckInRequest */
export interface CheckInPayload {
  verifyCode: string
}

/** Maps backend GroomerWorkbenchDtos.CheckupSubmitRequest */
export interface CheckupSubmitPayload {
  alertConfirmed: boolean
  skinStatus: CheckupSkinStatus
  earStatus: CheckupEarStatus
  coatStatus: CheckupCoatStatus
  moodStatus: CheckupMoodStatus
  weightKg?: number | null
  suitableForGrooming: boolean
  findings?: string | null
  photoUrls?: string[]
}

/** Maps backend GroomerWorkbenchDtos.CheckupSubmitVO */
export interface CheckupSubmitResult {
  checkupId: number
  appointmentId: number
  hasAbnormality: boolean
  syncedHealthRecordId: number | null
  syncedWeightRecordId: number | null
  nextServiceStage: ServiceStage
  alertDispatched: boolean
}

/** Maps backend GroomerWorkbenchDtos.StageAdvanceRequest */
export interface StageAdvancePayload {
  targetStage: ServiceStage
  careAdvice?: string | null
  note?: string | null
}

/** Maps backend GroomerWorkbenchDtos.AbnormalCheckupVO */
export interface AbnormalCheckupItem {
  id: number
  appointmentId: number
  orderNo: string | null
  appointmentDate: string | null
  petId: number
  petName: string | null
  petSpecies: PetSpecies | null
  petBreed: string | null
  ownerNickname: string | null
  ownerPhone: string | null
  groomerId: number
  groomerNickname: string | null
  alertConfirmed: number
  alertConfirmedAt: string | null
  skinStatus: CheckupSkinStatus
  earStatus: CheckupEarStatus
  coatStatus: CheckupCoatStatus
  moodStatus: CheckupMoodStatus
  weightKg: number | null
  hasAbnormality: number
  suitableForGrooming: number
  findings: string | null
  photoUrls: string[]
  careAdvice: string | null
  followUpStatus: FollowUpStatus
  followUpNote: string | null
  followedBy: number | null
  followedAt: string | null
  createdAt: string
}

/** Maps backend GroomerWorkbenchDtos.FollowUpRequest */
export interface FollowUpPayload {
  followUpNote: string
}

// ==================== Admin Groomers & Schedules ====================

/** Maps backend GroomerScheduleDtos.AdminGroomerVO */
export interface AdminGroomer {
  id: number
  userId: number
  username: string
  phone: string
  nickname: string
  avatarUrl: string | null
  userStatus: number
  employeeNo: string
  title: string | null
  specialtySpecies: ApplicableSpecies
  experienceYears: number
  bio: string | null
  avgRating: number
  completedOrders: number
  workStatus: number
}

/** Maps backend GroomerScheduleDtos.GroomerCreateRequest */
export interface GroomerCreatePayload {
  username: string
  phone: string
  password: string
  nickname: string
  avatarUrl?: string | null
  employeeNo: string
  title?: string | null
  specialtySpecies: ApplicableSpecies | string
  experienceYears?: number | null
  bio?: string | null
}

/** Maps backend GroomerScheduleDtos.GroomerUpdateRequest */
export interface GroomerUpdatePayload {
  nickname: string
  avatarUrl?: string | null
  title?: string | null
  specialtySpecies: ApplicableSpecies | string
  experienceYears?: number | null
  bio?: string | null
  workStatus: number
}

/** Maps backend GroomerScheduleDtos.ScheduleVO */
export interface ScheduleItem {
  id: number
  groomerId: number
  groomerNickname: string | null
  employeeNo: string | null
  workDate: string
  startTime: string
  endTime: string
  breakStartTime: string | null
  breakEndTime: string | null
  maxOrders: number
  activeOrderCount: number
  status: ScheduleStatus
  remark: string | null
}

/** Maps backend GroomerScheduleDtos.ScheduleSaveRequest */
export interface ScheduleSavePayload {
  groomerId: number
  workDate: string
  startTime: string
  endTime: string
  breakStartTime?: string | null
  breakEndTime?: string | null
  maxOrders: number
  status: ScheduleStatus
  remark?: string | null
}

/** Maps backend GroomerScheduleDtos.ScheduleUpdateRequest */
export interface ScheduleUpdatePayload {
  startTime: string
  endTime: string
  breakStartTime?: string | null
  breakEndTime?: string | null
  maxOrders: number
  status: ScheduleStatus
  remark?: string | null
}

/** Maps backend GroomerScheduleDtos.ScheduleBatchRequest */
export interface ScheduleBatchPayload {
  groomerIds: number[]
  startDate: string
  endDate: string
  startTime: string
  endTime: string
  breakStartTime?: string | null
  breakEndTime?: string | null
  maxOrders: number
  status: ScheduleStatus
  overwriteExisting?: boolean
  remark?: string | null
}

/** Maps backend ScheduleServiceImpl.batchGenerateSchedules Map<String, Integer> */
export interface ScheduleBatchResult {
  createdCount: number
  updatedCount: number
  skippedCount: number
}

// ==================== Admin Services & Pricing Matrix ====================

/** Maps backend ServiceAdminDtos.CategoryRequest */
export interface CategoryPayload {
  name: string
  icon?: string | null
  sortOrder?: number
  status?: number
}

/** Maps backend ServiceAdminDtos.ServiceItemRequest */
export interface ServiceItemPayload {
  categoryId: number
  name: string
  itemType: ServiceItemType
  applicableSpecies: ApplicableSpecies | string
  coverUrl?: string | null
  summary?: string | null
  serviceSteps?: string[]
  isFeatured?: number
  sortOrder?: number
  status?: number
}

/** Maps backend com.petcare.entity.ServiceItem */
export interface AdminServiceItem {
  id: number
  categoryId: number
  name: string
  itemType: ServiceItemType
  applicableSpecies: ApplicableSpecies
  coverUrl: string | null
  summary: string | null
  serviceSteps: string[] | null
  isFeatured: number
  sortOrder: number
  status: number
  createdAt?: string | null
  updatedAt?: string | null
}

/** Maps backend ServiceAdminDtos.PricingEntry */
export interface PricingEntryPayload {
  species: PetSpecies
  sizeLevel: PetSizeLevel
  coatType: CoatType
  price: number
  durationMinutes: number
  enabled?: number
}

/** Maps backend ServiceAdminDtos.PricingMatrixRequest */
export interface PricingMatrixPayload {
  pricings: PricingEntryPayload[]
}

// ==================== Admin Dashboard ====================

/** Maps backend ReviewAndAdminDtos.DailyTrendItem */
export interface DailyTrendPoint {
  date: string
  appointmentCount: number
  revenue: number
}

/** Maps backend ReviewAndAdminDtos.TopServiceItem */
export interface TopServiceStat {
  serviceId: number
  serviceName: string
  itemType: ServiceItemType | string
  bookingCount: number
  totalRevenue: number
}

/** Maps backend ReviewAndAdminDtos.GroomerWorkloadItem */
export interface GroomerWorkloadStat {
  groomerId: number
  groomerNickname: string
  employeeNo: string | null
  scheduledMinutes: number
  bookedMinutes: number
  loadRate: number
  orderCount: number
}

/** Maps backend ReviewAndAdminDtos.StatusDistributionItem */
export interface StatusDistStat {
  status: AppointmentStatus | string
  count: number
}

/** Maps backend ReviewAndAdminDtos.AbnormalCheckupBrief */
export interface AbnormalCheckupBriefItem {
  checkupId: number
  appointmentId: number
  orderNo: string | null
  petId: number
  petName: string | null
  petSpecies: PetSpecies | null
  ownerNickname: string | null
  ownerPhone: string | null
  groomerNickname: string | null
  skinStatus: CheckupSkinStatus
  earStatus: CheckupEarStatus
  coatStatus: CheckupCoatStatus
  moodStatus: CheckupMoodStatus
  suitableForGrooming: number
  findings: string | null
  followUpStatus: FollowUpStatus
  createdAt: string
}

/** Maps backend ReviewAndAdminDtos.DashboardOverviewVO */
export interface DashboardOverview {
  todayAppointmentCount: number
  todayCompletedCount: number
  todayRevenue: number
  pendingAbnormalCheckups: number
  overdueHealthPetsCount: number
  dailyTrends: DailyTrendPoint[]
  topServices: TopServiceStat[]
  groomerWorkloads: GroomerWorkloadStat[]
  statusDistribution: StatusDistStat[]
  recentAbnormalCheckups: AbnormalCheckupBriefItem[]
}

// ==================== Admin Reviews, Content, Users & Logs ====================

/** Maps backend ReviewAndAdminDtos.AdminReviewVO */
export interface AdminReviewItem {
  id: number
  appointmentId: number
  orderNo: string | null
  ownerId: number
  ownerNickname: string | null
  ownerAvatarUrl: string | null
  petId: number | null
  petName: string | null
  petBreed: string | null
  groomerId: number
  groomerNickname: string | null
  serviceRating: number
  groomerRating: number
  tags: string[]
  content: string | null
  imageUrls: string[]
  merchantReply: string | null
  repliedAt: string | null
  visible: number
  createdAt: string
}

/** Maps backend ReviewAndAdminDtos.ReviewReplyRequest */
export interface ReviewReplyPayload {
  merchantReply: string
}

/** Maps backend ReviewAndAdminDtos.ReviewVisibilityRequest */
export interface ReviewVisibilityPayload {
  visible: number
}

/** Maps backend ReviewAndAdminDtos.BannerNoticeRequest */
export interface BannerNoticePayload {
  contentType: 'BANNER' | 'NOTICE' | string
  title: string
  imageUrl?: string | null
  content?: string | null
  linkUrl?: string | null
  isPinned?: number
  sortOrder?: number
  status?: number
}

/** Maps backend ReviewAndAdminDtos.AdminUserVO */
export interface AdminUserItem {
  id: number
  username: string
  phone: string
  nickname: string
  avatarUrl: string | null
  role: UserRole
  status: number
  loginFailCount: number
  lockUntil: string | null
  lastLoginAt: string | null
  createdAt: string
}

/** Maps backend ReviewAndAdminDtos.UserStatusRequest */
export interface UserStatusPayload {
  status: number
}

/** Maps backend ReviewAndAdminDtos.ResetPasswordRequest */
export interface ResetPasswordPayload {
  newPassword: string
}

/** Maps backend com.petcare.entity.SysOperationLog */
export interface OperationLogItem {
  id: number
  operatorId: number | null
  operatorName: string | null
  operatorRole: UserRole | string | null
  module: string
  action: string
  requestMethod: string
  requestPath: string
  requestSummary: string | null
  clientIp: string | null
  success: number
  durationMs: number
  createdAt: string
}

// ==================== Admin Reminder Rules & Appointment Dispatch ====================

/** Maps backend HealthDtos.ReminderRuleRequest */
export interface ReminderRulePayload {
  species: ApplicableSpecies | string
  recordType: HealthRecordType
  itemName: string
  intervalDays: number
  advanceDays: number
  description?: string | null
  enabled?: number
}

/** Maps backend AppointmentDtos.ReassignRequest */
export interface ReassignPayload {
  targetGroomerId: number
  note?: string | null
}

/** Maps backend AppointmentDtos.CancelAuditRequest */
export interface CancelAuditPayload {
  approved: boolean
  note?: string | null
}

/** Maps backend AppointmentDtos.ForceCancelRequest */
export interface ForceCancelPayload {
  reason: string
}
