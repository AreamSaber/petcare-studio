export type NaiveTagType = 'success' | 'warning' | 'error' | 'info' | 'default'

export type UserRole = 'OWNER' | 'GROOMER' | 'ADMIN'

export type PetSpecies = 'DOG' | 'CAT'
export type ApplicableSpecies = 'DOG' | 'CAT' | 'ALL'
export type PetGender = 'MALE' | 'FEMALE' | 'UNKNOWN'
export type PetSizeLevel = 'SMALL' | 'MEDIUM' | 'LARGE'
export type CoatType = 'SHORT' | 'LONG'

export type AlertSeverity = 'HIGH' | 'MEDIUM' | 'LOW'

export type ServiceItemType = 'PACKAGE' | 'ADDON'

export type AppointmentStatus =
  | 'PENDING_PAY'
  | 'CONFIRMED'
  | 'IN_SERVICE'
  | 'COMPLETED'
  | 'CANCELLED'
  | 'NO_SHOW'

export type ServiceStage =
  | 'NONE'
  | 'CHECKED_IN'
  | 'PRE_CHECK'
  | 'WASHING'
  | 'GROOMING'
  | 'READY_PICKUP'
  | 'FINISHED'

export type PayStatus = 'UNPAID' | 'PAID' | 'REFUNDING' | 'REFUNDED'

export type CancelRequestStatus = 'NONE' | 'PENDING' | 'APPROVED' | 'REJECTED'

export type HealthRecordType =
  | 'VACCINE'
  | 'DEWORM_INTERNAL'
  | 'DEWORM_EXTERNAL'
  | 'CHECKUP'
  | 'WEIGHT'
  | 'GROOMING_CHECK'

export type ReminderStatus = 'UPCOMING' | 'DUE_SOON' | 'OVERDUE' | 'DONE' | 'IGNORED'

export type NotificationCategory = 'APPOINTMENT' | 'HEALTH_REMINDER' | 'HEALTH_ALERT' | 'SYSTEM'

export type ScheduleStatus = 'WORKING' | 'REST' | 'LEAVE'

export type CheckupSkinStatus = 'NORMAL' | 'REDNESS' | 'DANDRUFF' | 'PARASITE' | 'WOUND'
export type CheckupEarStatus = 'NORMAL' | 'DIRTY' | 'INFLAMED'
export type CheckupCoatStatus = 'NORMAL' | 'SLIGHT_MAT' | 'SEVERE_MAT'
export type CheckupMoodStatus = 'CALM' | 'NERVOUS' | 'STRESSED'
export type FollowUpStatus = 'NONE' | 'PENDING' | 'FOLLOWED'

export type UploadBizType = 'avatar' | 'pet' | 'service' | 'checkup' | 'health' | 'review' | 'banner'

export const USER_ROLE_LABELS: Record<UserRole, string> = {
  OWNER: '宠物主',
  GROOMER: '洗护师',
  ADMIN: '门店管理员'
}

export const USER_ROLE_TAG_TYPES: Record<UserRole, NaiveTagType> = {
  OWNER: 'success',
  GROOMER: 'info',
  ADMIN: 'warning'
}

export const PET_SPECIES_LABELS: Record<PetSpecies, string> = {
  DOG: '狗狗',
  CAT: '猫咪'
}

export const APPLICABLE_SPECIES_LABELS: Record<ApplicableSpecies, string> = {
  DOG: '犬类专享',
  CAT: '猫咪专享',
  ALL: '犬猫通用'
}

export const PET_GENDER_LABELS: Record<PetGender, string> = {
  MALE: '弟弟',
  FEMALE: '妹妹',
  UNKNOWN: '未知'
}

export const PET_SIZE_LABELS: Record<PetSizeLevel, string> = {
  SMALL: '小型（≤10kg）',
  MEDIUM: '中型（10-25kg）',
  LARGE: '大型（>25kg）'
}

export const PET_SIZE_SHORT_LABELS: Record<PetSizeLevel, string> = {
  SMALL: '小型',
  MEDIUM: '中型',
  LARGE: '大型'
}

export const COAT_TYPE_LABELS: Record<CoatType, string> = {
  SHORT: '短毛',
  LONG: '长毛'
}

export const ALERT_SEVERITY_LABELS: Record<AlertSeverity, string> = {
  HIGH: '高危禁忌',
  MEDIUM: '中度注意',
  LOW: '温和提示'
}

export const ALERT_SEVERITY_TAG_TYPES: Record<AlertSeverity, NaiveTagType> = {
  HIGH: 'error',
  MEDIUM: 'warning',
  LOW: 'info'
}

export const ALERT_SEVERITY_PRIORITY: Record<AlertSeverity, number> = {
  HIGH: 1,
  MEDIUM: 2,
  LOW: 3
}

export const SERVICE_ITEM_TYPE_LABELS: Record<ServiceItemType, string> = {
  PACKAGE: '主套餐',
  ADDON: '加项护理'
}

export const SERVICE_ITEM_TYPE_TAG_TYPES: Record<ServiceItemType, NaiveTagType> = {
  PACKAGE: 'success',
  ADDON: 'warning'
}

export const APPOINTMENT_STATUS_LABELS: Record<AppointmentStatus, string> = {
  PENDING_PAY: '待支付',
  CONFIRMED: '待服务',
  IN_SERVICE: '服务中',
  COMPLETED: '已完成',
  CANCELLED: '已取消',
  NO_SHOW: '未到店'
}

export const APPOINTMENT_STATUS_TAG_TYPES: Record<AppointmentStatus, NaiveTagType> = {
  PENDING_PAY: 'warning',
  CONFIRMED: 'info',
  IN_SERVICE: 'success',
  COMPLETED: 'success',
  CANCELLED: 'default',
  NO_SHOW: 'error'
}

export const SERVICE_STAGE_LABELS: Record<ServiceStage, string> = {
  NONE: '待到店',
  CHECKED_IN: '已到店',
  PRE_CHECK: '健康初检',
  WASHING: '洗护清洁',
  GROOMING: '吹干造型',
  READY_PICKUP: '待接回',
  FINISHED: '已完成'
}

export const SERVICE_STAGE_TAG_TYPES: Record<ServiceStage, NaiveTagType> = {
  NONE: 'default',
  CHECKED_IN: 'info',
  PRE_CHECK: 'warning',
  WASHING: 'info',
  GROOMING: 'info',
  READY_PICKUP: 'success',
  FINISHED: 'success'
}

export const PAY_STATUS_LABELS: Record<PayStatus, string> = {
  UNPAID: '未支付',
  PAID: '已支付',
  REFUNDING: '退款中',
  REFUNDED: '已退款'
}

export const PAY_STATUS_TAG_TYPES: Record<PayStatus, NaiveTagType> = {
  UNPAID: 'warning',
  PAID: 'success',
  REFUNDING: 'info',
  REFUNDED: 'default'
}

export const CANCEL_REQUEST_STATUS_LABELS: Record<CancelRequestStatus, string> = {
  NONE: '无退单申请',
  PENDING: '退单待审批',
  APPROVED: '退单已通过',
  REJECTED: '退单已驳回'
}

export const CANCEL_REQUEST_STATUS_TAG_TYPES: Record<CancelRequestStatus, NaiveTagType> = {
  NONE: 'default',
  PENDING: 'warning',
  APPROVED: 'success',
  REJECTED: 'error'
}

export const HEALTH_RECORD_TYPE_LABELS: Record<HealthRecordType, string> = {
  VACCINE: '疫苗接种',
  DEWORM_INTERNAL: '体内驱虫',
  DEWORM_EXTERNAL: '体外驱虫',
  CHECKUP: '体检就诊',
  WEIGHT: '体重记录',
  GROOMING_CHECK: '洗护初检'
}

export const HEALTH_RECORD_TYPE_TAG_TYPES: Record<HealthRecordType, NaiveTagType> = {
  VACCINE: 'success',
  DEWORM_INTERNAL: 'info',
  DEWORM_EXTERNAL: 'info',
  CHECKUP: 'warning',
  WEIGHT: 'default',
  GROOMING_CHECK: 'success'
}

export const REMINDER_STATUS_LABELS: Record<ReminderStatus, string> = {
  UPCOMING: '待到期',
  DUE_SOON: '即将到期',
  OVERDUE: '已逾期',
  DONE: '已完成',
  IGNORED: '已忽略'
}

export const REMINDER_STATUS_TAG_TYPES: Record<ReminderStatus, NaiveTagType> = {
  UPCOMING: 'info',
  DUE_SOON: 'warning',
  OVERDUE: 'error',
  DONE: 'success',
  IGNORED: 'default'
}

export const NOTIFICATION_CATEGORY_LABELS: Record<NotificationCategory, string> = {
  APPOINTMENT: '预约动态',
  HEALTH_REMINDER: '健康提醒',
  HEALTH_ALERT: '健康预警',
  SYSTEM: '系统通知'
}

export const NOTIFICATION_CATEGORY_TAG_TYPES: Record<NotificationCategory, NaiveTagType> = {
  APPOINTMENT: 'info',
  HEALTH_REMINDER: 'warning',
  HEALTH_ALERT: 'error',
  SYSTEM: 'default'
}

export const CHECKUP_SKIN_LABELS: Record<CheckupSkinStatus, string> = {
  NORMAL: '正常',
  REDNESS: '泛红敏感',
  DANDRUFF: '皮屑增多',
  PARASITE: '疑似体外寄生虫',
  WOUND: '外伤破损'
}

export const CHECKUP_SKIN_TAG_TYPES: Record<CheckupSkinStatus, NaiveTagType> = {
  NORMAL: 'success',
  REDNESS: 'warning',
  DANDRUFF: 'warning',
  PARASITE: 'error',
  WOUND: 'error'
}

export const CHECKUP_EAR_LABELS: Record<CheckupEarStatus, string> = {
  NORMAL: '正常',
  DIRTY: '耳垢偏多',
  INFLAMED: '耳道红肿发炎'
}

export const CHECKUP_EAR_TAG_TYPES: Record<CheckupEarStatus, NaiveTagType> = {
  NORMAL: 'success',
  DIRTY: 'warning',
  INFLAMED: 'error'
}

export const CHECKUP_COAT_LABELS: Record<CheckupCoatStatus, string> = {
  NORMAL: '毛发顺滑',
  SLIGHT_MAT: '轻微打结',
  SEVERE_MAT: '严重结团'
}

export const CHECKUP_COAT_TAG_TYPES: Record<CheckupCoatStatus, NaiveTagType> = {
  NORMAL: 'success',
  SLIGHT_MAT: 'warning',
  SEVERE_MAT: 'error'
}

export const CHECKUP_MOOD_LABELS: Record<CheckupMoodStatus, string> = {
  CALM: '温顺配合',
  NERVOUS: '轻度紧张',
  STRESSED: '高度应激'
}

export const CHECKUP_MOOD_TAG_TYPES: Record<CheckupMoodStatus, NaiveTagType> = {
  CALM: 'success',
  NERVOUS: 'warning',
  STRESSED: 'error'
}

export const FOLLOW_UP_STATUS_LABELS: Record<FollowUpStatus, string> = {
  NONE: '无需跟进',
  PENDING: '待门店跟进',
  FOLLOWED: '已完成跟进'
}

export const FOLLOW_UP_STATUS_TAG_TYPES: Record<FollowUpStatus, NaiveTagType> = {
  NONE: 'default',
  PENDING: 'warning',
  FOLLOWED: 'success'
}

export function getEnumLabel(
  map: Record<string, string>,
  value: string | null | undefined,
  fallback = '-'
): string {
  if (!value) return fallback
  return map[value] ?? value
}

export function getEnumTagType(
  map: Record<string, NaiveTagType>,
  value: string | null | undefined,
  fallback: NaiveTagType = 'default'
): NaiveTagType {
  if (!value) return fallback
  return map[value] ?? fallback
}
