export interface ApiResult<T = unknown> {
  code: number
  message: string
  data: T
  timestamp: string
}

export interface PageResult<T> {
  records: T[]
  total: number
  page: number
  size: number
  pages: number
}

export const ERROR_CODES = {
  SUCCESS: 0,
  VALIDATION_ERROR: 10001,
  RESOURCE_NOT_FOUND: 10002,
  UNAUTHORIZED: 20001,
  REFRESH_TOKEN_INVALID: 20002,
  FORBIDDEN: 20003,
  INVALID_CREDENTIALS: 20004,
  ACCOUNT_LOCKED: 20005,
  ACCOUNT_DISABLED: 20006,
  USER_ALREADY_EXISTS: 20007,
  PET_LIMIT_EXCEEDED: 30001,
  PET_HAS_ACTIVE_APPOINTMENT: 30002,
  SERVICE_UNAVAILABLE: 40001,
  INVALID_APPOINTMENT_DATE: 40002,
  APPT_SLOT_CONFLICT: 40901,
  PET_TIME_CONFLICT: 40902,
  APPT_INVALID_TRANSITION: 40903,
  APPT_SELF_MODIFY_FORBIDDEN: 40904,
  VERIFY_CODE_MISMATCH: 40905,
  SCHEDULE_HAS_ACTIVE_ORDERS: 40906,
  CHECKUP_ALERT_UNCONFIRMED: 50001,
  CHECKUP_UNSUITABLE_FOR_WASH: 50002,
  HEALTH_RECORD_READONLY: 50003,
  REVIEW_ALREADY_SUBMITTED: 50004,
  FILE_TYPE_NOT_ALLOWED: 60001,
  FILE_SIZE_EXCEEDED: 60002,
  INTERNAL_ERROR: 99999
} as const

export class ApiError extends Error {
  public readonly code: number
  public readonly httpStatus: number

  constructor(code: number, message: string, httpStatus = 200) {
    super(message)
    this.name = 'ApiError'
    this.code = code
    this.httpStatus = httpStatus
    Object.setPrototypeOf(this, ApiError.prototype)
  }
}
