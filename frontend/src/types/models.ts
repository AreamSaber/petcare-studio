import type {
  AlertSeverity,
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
  NotificationCategory,
  PayStatus,
  PetGender,
  PetSizeLevel,
  PetSpecies,
  ReminderStatus,
  ServiceItemType,
  ServiceStage,
  UserRole
} from './enums'
import type { PageResult } from './api'

// ==================== Auth & User ====================

export interface GroomerSummary {
  groomerId: number
  employeeNo: string
  title: string
  specialtySpecies: ApplicableSpecies
  experienceYears: number
  avgRating: number
  completedOrders: number
  workStatus: number
}

export interface UserProfile {
  id: number
  username: string
  phone: string
  nickname: string
  avatarUrl: string | null
  role: UserRole
  status: number
  lastLoginAt: string | null
  groomerProfile: GroomerSummary | null
}

export interface AuthToken {
  accessToken: string
  refreshToken: string
  expiresIn: number
  user: UserProfile
}

export interface LoginPayload {
  account: string
  password: string
}

export interface RegisterPayload {
  username: string
  phone: string
  password: string
  nickname: string
}

export interface UpdateProfilePayload {
  nickname: string
  avatarUrl?: string | null
}

export interface ChangePasswordPayload {
  oldPassword: string
  newPassword: string
}

// ==================== Public & Catalog ====================

export interface BannerNotice {
  id: number
  contentType: 'BANNER' | 'NOTICE' | string
  title: string
  imageUrl: string | null
  content: string | null
  linkUrl: string | null
  isPinned: number
  sortOrder: number
  status: number
  createdAt: string
  updatedAt?: string | null
}

export interface ServiceCategory {
  id: number
  name: string
  icon: string | null
  sortOrder: number
  status: number
  createdAt?: string | null
  updatedAt?: string | null
}

export interface ServicePricing {
  id: number
  serviceId: number
  species: PetSpecies
  sizeLevel: PetSizeLevel
  coatType: CoatType
  price: number
  durationMinutes: number
  enabled: number
  createdAt?: string | null
  updatedAt?: string | null
}

export interface PublicService {
  id: number
  categoryId: number
  categoryName: string
  name: string
  itemType: ServiceItemType
  applicableSpecies: ApplicableSpecies
  coverUrl: string | null
  summary: string | null
  serviceSteps: string[]
  isFeatured: number
  sortOrder: number
  minPrice: number | null
  maxPrice: number | null
  minDuration: number | null
  maxDuration: number | null
  pricings?: ServicePricing[]
}

export interface PublicGroomer {
  groomerId: number
  userId: number
  employeeNo: string
  nickname: string
  avatarUrl: string | null
  title: string
  specialtySpecies: ApplicableSpecies
  experienceYears: number
  bio: string | null
  avgRating: number
  completedOrders: number
}

export interface PublicReview {
  id: number
  appointmentId: number
  ownerNickname: string | null
  ownerAvatarUrl: string | null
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
  createdAt: string
}

export interface HomeData {
  banners: BannerNotice[]
  notices: BannerNotice[]
  featuredServices: PublicService[]
  groomers: PublicGroomer[]
}

export interface PublicServicesData {
  categories: ServiceCategory[]
  services: PublicService[]
}

export interface PublicServiceDetailData {
  service: PublicService
  reviews: PublicReview[]
}

export interface UploadedFileResult {
  url: string
  filename: string
  size: number
  bizType: string
}

// ==================== Pet & Alert Tags ====================

export interface AlertTagSnapshot {
  tagName: string
  severity: AlertSeverity | string
  description: string | null
}

export interface PetAlertTag {
  id: number
  petId: number
  tagName: string
  severity: AlertSeverity
  description: string | null
  createdBy: number | null
  createdAt: string
  updatedAt?: string | null
}

export interface PetAlertTagPayload {
  tagName: string
  severity: AlertSeverity
  description?: string | null
}

export interface Pet {
  id: number
  ownerId: number
  ownerNickname?: string | null
  ownerPhone?: string | null
  name: string
  species: PetSpecies
  breed: string
  gender: PetGender | string
  birthday: string | null
  weightKg: number
  sizeLevel: PetSizeLevel
  coatType: CoatType
  neutered: number
  microchipNo: string | null
  avatarUrl: string | null
  remark: string | null
  createdAt: string
  alertTags: PetAlertTag[]
  pendingReminderCount: number
  lastCheckupAt: string | null
}

export interface PetSavePayload {
  name: string
  species: PetSpecies
  breed: string
  gender?: PetGender | string
  birthday?: string | null
  weightKg: number
  sizeLevel?: PetSizeLevel
  coatType: CoatType
  neutered?: number
  microchipNo?: string | null
  avatarUrl?: string | null
  remark?: string | null
}

// ==================== Booking & Appointments ====================

export interface QuotePayload {
  petId: number
  packageServiceId: number
  addonServiceIds?: number[]
}

export interface QuoteItem {
  serviceId: number
  serviceName: string
  itemType: ServiceItemType
  unitPrice: number
  durationMinutes: number
}

export interface QuoteData {
  petId: number
  petName: string
  species: PetSpecies
  sizeLevel: PetSizeLevel
  coatType: CoatType
  items: QuoteItem[]
  totalAmount: number
  totalDurationMinutes: number
  requiredSlots: number
  occupiedMinutes: number
}

export interface TimeSlot {
  startTime: string
  endTime: string
  available: boolean
  reason: string | null
}

export interface GroomerSlots {
  groomerId: number
  scheduleId: number
  nickname: string
  title: string
  avatarUrl: string | null
  avgRating: number
  remainingOrders: number
  slots: TimeSlot[]
}

export interface AvailableSlotsData {
  date: string
  requiredSlots: number
  groomers: GroomerSlots[]
}

export interface CreateAppointmentPayload {
  petId: number
  groomerId: number
  appointmentDate: string
  startTime: string
  packageServiceId: number
  addonServiceIds?: number[]
  ownerRemark?: string | null
}

export interface ReschedulePayload {
  groomerId: number
  appointmentDate: string
  startTime: string
}

export interface CancelAppointmentPayload {
  reason?: string
}

export interface AppointmentItem {
  id: number
  serviceId: number
  serviceName: string
  itemType: ServiceItemType
  unitPrice: number
  durationMinutes: number
}

export interface AppointmentStageLog {
  id: number
  fromStatus: AppointmentStatus | string | null
  toStatus: AppointmentStatus | string | null
  fromStage: ServiceStage | string | null
  toStage: ServiceStage | string | null
  operatorId: number | null
  operatorRole: UserRole | string | null
  note: string | null
  createdAt: string
}

export interface AppointmentPetInfo {
  id: number
  name: string
  species: PetSpecies
  breed: string
  gender: PetGender | string
  weightKg: number
  sizeLevel: PetSizeLevel
  coatType: CoatType
  avatarUrl: string | null
  remark: string | null
  deleted?: boolean
}

export interface AppointmentGroomerInfo {
  groomerId: number
  userId: number
  employeeNo: string
  nickname: string
  title: string
  avatarUrl: string | null
  specialtySpecies: ApplicableSpecies
  avgRating: number
}

export interface AppointmentCheckup {
  id: number
  alertConfirmed: boolean
  alertConfirmedAt: string | null
  skinStatus: CheckupSkinStatus
  earStatus: CheckupEarStatus
  coatStatus: CheckupCoatStatus
  moodStatus: CheckupMoodStatus
  weightKg: number | null
  hasAbnormality: boolean
  suitableForGrooming: boolean
  findings: string | null
  photoUrls: string[]
  careAdvice: string | null
  followUpStatus: FollowUpStatus
  followUpNote: string | null
  followedAt: string | null
  createdAt: string
}

export interface AppointmentReview {
  id: number
  serviceRating: number
  groomerRating: number
  tags: string[]
  content: string | null
  imageUrls: string[]
  merchantReply: string | null
  repliedAt: string | null
  visible: boolean
  createdAt: string
}

export interface AppointmentListItem {
  id: number
  orderNo: string
  ownerId: number
  ownerNickname: string | null
  ownerPhone: string | null
  petId: number
  petName: string | null
  petSpecies: PetSpecies | null
  petBreed: string | null
  petAvatarUrl: string | null
  groomerId: number
  groomerNickname: string
  groomerTitle: string
  scheduleId: number
  appointmentDate: string
  startTime: string
  endTime: string
  totalDurationMinutes: number
  totalAmount: number
  status: AppointmentStatus
  serviceStage: ServiceStage
  payStatus: PayStatus
  cancelRequestStatus: CancelRequestStatus
  cancelReason: string | null
  verifyCode: string | null
  expireAt: string | null
  reviewed: boolean
  rescheduleCount: number
  itemsSummary: string
  items: AppointmentItem[]
  createdAt: string
}

export interface AppointmentDetail {
  id: number
  orderNo: string
  ownerId: number
  ownerNickname: string | null
  ownerPhone: string | null
  petId: number
  groomerId: number
  scheduleId: number
  appointmentDate: string
  startTime: string
  endTime: string
  totalDurationMinutes: number
  totalAmount: number
  status: AppointmentStatus
  serviceStage: ServiceStage
  payStatus: PayStatus
  payTime: string | null
  expireAt: string | null
  verifyCode: string | null
  ownerRemark: string | null
  rescheduleCount: number
  cancelRequestStatus: CancelRequestStatus
  cancelReason: string | null
  cancelledAt: string | null
  completedAt: string | null
  reviewed: boolean
  createdAt: string
  alertTagsSnapshot: AlertTagSnapshot[]
  petInfo: AppointmentPetInfo | null
  groomerInfo: AppointmentGroomerInfo | null
  items: AppointmentItem[]
  stageLogs: AppointmentStageLog[]
  checkup: AppointmentCheckup | null
  review: AppointmentReview | null
  canSelfCancel: boolean
  canSelfReschedule: boolean
}

// ==================== Health Records & Reminders ====================

export interface HealthRecord {
  id: number
  petId: number
  recordType: HealthRecordType
  title: string
  recordDate: string
  nextDueDate: string | null
  ruleId?: number | null
  institution: string | null
  productOrDrug: string | null
  weightKg: number | null
  isAbnormal: number
  details: string | null
  attachmentUrls: string[]
  sourceCheckupId: number | null
  createdBy: number | null
  createdRole: UserRole | string | null
  createdAt: string
  updatedAt: string | null
  readonlyForOwner: boolean
}

export interface HealthRecordPayload {
  recordType: HealthRecordType
  title: string
  recordDate: string
  nextDueDate?: string | null
  ruleId?: number | null
  institution?: string | null
  productOrDrug?: string | null
  weightKg?: number | null
  isAbnormal?: number
  details?: string | null
  attachmentUrls?: string[]
}

export interface WeightPoint {
  recordId: number
  date: string
  weightKg: number
  source: UserRole | string
}

export interface WeightTrend {
  petId: number
  petName: string
  latestWeightKg: number | null
  points: WeightPoint[]
}

export interface ReminderRule {
  id: number
  species: ApplicableSpecies
  recordType: HealthRecordType
  itemName: string
  intervalDays: number
  advanceDays: number
  description: string | null
  enabled: number
  createdAt?: string | null
  updatedAt?: string | null
}

export interface HealthReminder {
  id: number
  petId: number
  petName: string
  petSpecies: PetSpecies
  ownerId: number
  sourceRecordId: number | null
  ruleId: number | null
  recordType: HealthRecordType
  title: string
  dueDate: string
  advanceDays: number
  status: ReminderStatus
  daysUntilDue: number
  completedAt: string | null
  createdAt: string
  updatedAt: string | null
}

// ==================== Notifications & Reviews ====================

export interface SysNotification {
  id: number
  userId: number
  category: NotificationCategory
  title: string
  content: string
  bizType: string | null
  bizId: number | null
  isRead: number
  readAt: string | null
  dedupeKey?: string | null
  createdAt: string
}

export interface NotificationListData {
  pageData: PageResult<SysNotification>
  unreadCount: number
}

export interface CreateReviewPayload {
  serviceRating: number
  groomerRating: number
  tags?: string[]
  content?: string | null
  imageUrls?: string[]
}

export interface SubmittedReview {
  id: number
  appointmentId: number
  orderNo: string
  ownerId: number
  ownerNickname: string | null
  ownerAvatarUrl: string | null
  petId: number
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
