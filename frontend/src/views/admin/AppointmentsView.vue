<script setup lang="ts">
import { computed, h, onMounted, onUnmounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  NButton,
  NTag,
  NTooltip,
  useMessage,
  type DataTableColumns,
  type SelectOption
} from 'naive-ui'
import {
  AlertCircle,
  AlertTriangle,
  ArrowLeftRight,
  CalendarCheck,
  Cat,
  CheckCircle2,
  Clock,
  Dog,
  ExternalLink,
  Eye,
  FileCheck2,
  MessageSquareHeart,
  Phone,
  RefreshCw,
  RotateCcw,
  Scissors,
  Search,
  Stethoscope,
  User,
  XCircle
} from 'lucide-vue-next'
import AppointmentStepper from '@/components/AppointmentStepper.vue'
import PetAlertBadges from '@/components/PetAlertBadges.vue'
import {
  auditCancelRequestApi,
  forceCancelAdminAppointmentApi,
  getAdminAppointmentDetailApi,
  listAdminGroomersApi,
  pageAdminAppointmentsApi,
  reassignAppointmentApi
} from '@/api/admin'
import {
  APPLICABLE_SPECIES_LABELS,
  APPOINTMENT_STATUS_LABELS,
  APPOINTMENT_STATUS_TAG_TYPES,
  CANCEL_REQUEST_STATUS_LABELS,
  CANCEL_REQUEST_STATUS_TAG_TYPES,
  CHECKUP_COAT_LABELS,
  CHECKUP_COAT_TAG_TYPES,
  CHECKUP_EAR_LABELS,
  CHECKUP_EAR_TAG_TYPES,
  CHECKUP_MOOD_LABELS,
  CHECKUP_MOOD_TAG_TYPES,
  CHECKUP_SKIN_LABELS,
  CHECKUP_SKIN_TAG_TYPES,
  COAT_TYPE_LABELS,
  FOLLOW_UP_STATUS_LABELS,
  FOLLOW_UP_STATUS_TAG_TYPES,
  PAY_STATUS_LABELS,
  PAY_STATUS_TAG_TYPES,
  PET_SIZE_SHORT_LABELS,
  PET_SPECIES_LABELS,
  SERVICE_ITEM_TYPE_LABELS,
  SERVICE_ITEM_TYPE_TAG_TYPES,
  SERVICE_STAGE_LABELS,
  SERVICE_STAGE_TAG_TYPES,
  getEnumLabel,
  getEnumTagType,
  type AppointmentStatus,
  type CancelRequestStatus,
  type PayStatus
} from '@/types/enums'
import type { AppointmentDetail, AppointmentListItem } from '@/types/models'
import type { AdminGroomer } from '@/types/workspace'

const route = useRoute()
const router = useRouter()
const message = useMessage()

// ==================== Filters & Pagination State ====================

const loading = ref<boolean>(false)
const groomers = ref<AdminGroomer[]>([])
const appointments = ref<AppointmentListItem[]>([])
const page = ref<number>(1)
const pageSize = ref<number>(10)
const total = ref<number>(0)
const pendingAuditCount = ref<number>(0)

const filters = reactive<{
  orderNo: string
  keyword: string
  groomerId: number | null
  status: AppointmentStatus | null
  payStatus: PayStatus | null
  cancelRequestStatus: CancelRequestStatus | null
  dateRange: [string, string] | null
}>({
  orderNo: '',
  keyword: '',
  groomerId: null,
  status: null,
  payStatus: null,
  cancelRequestStatus: null,
  dateRange: null
})

const isPendingAuditChipActive = computed<boolean>(
  () => filters.cancelRequestStatus === 'PENDING'
)

const groomerOptions = computed<SelectOption[]>(() =>
  groomers.value.map((g) => ({
    label: `${g.nickname}（${g.employeeNo}${g.workStatus === 0 ? ' · 已停用' : ''}）`,
    value: g.id
  }))
)

const statusOptions: SelectOption[] = [
  { label: APPOINTMENT_STATUS_LABELS.PENDING_PAY, value: 'PENDING_PAY' },
  { label: APPOINTMENT_STATUS_LABELS.CONFIRMED, value: 'CONFIRMED' },
  { label: APPOINTMENT_STATUS_LABELS.IN_SERVICE, value: 'IN_SERVICE' },
  { label: APPOINTMENT_STATUS_LABELS.COMPLETED, value: 'COMPLETED' },
  { label: APPOINTMENT_STATUS_LABELS.CANCELLED, value: 'CANCELLED' },
  { label: APPOINTMENT_STATUS_LABELS.NO_SHOW, value: 'NO_SHOW' }
]

const payStatusOptions: SelectOption[] = [
  { label: PAY_STATUS_LABELS.UNPAID, value: 'UNPAID' },
  { label: PAY_STATUS_LABELS.PAID, value: 'PAID' },
  { label: PAY_STATUS_LABELS.REFUNDING, value: 'REFUNDING' },
  { label: PAY_STATUS_LABELS.REFUNDED, value: 'REFUNDED' }
]

const cancelRequestOptions: SelectOption[] = [
  { label: CANCEL_REQUEST_STATUS_LABELS.PENDING, value: 'PENDING' },
  { label: CANCEL_REQUEST_STATUS_LABELS.APPROVED, value: 'APPROVED' },
  { label: CANCEL_REQUEST_STATUS_LABELS.REJECTED, value: 'REJECTED' },
  { label: CANCEL_REQUEST_STATUS_LABELS.NONE, value: 'NONE' }
]

// ==================== Formatters ====================

function formatAmount(val: number | null | undefined): string {
  if (val === null || val === undefined || Number.isNaN(Number(val))) return '0.00'
  return Number(val).toFixed(2)
}

function formatTimeRange(startTime: string | null | undefined, endTime: string | null | undefined): string {
  const s = startTime ? startTime.slice(0, 5) : '--:--'
  const e = endTime ? endTime.slice(0, 5) : '--:--'
  return `${s}–${e}`
}

function handleDateRangeUpdate(val: string | [string, string] | null): void {
  if (Array.isArray(val) && val.length === 2) {
    filters.dateRange = [val[0], val[1]]
  } else {
    filters.dateRange = null
  }
}

// ==================== Data Fetching ====================

async function fetchPendingAuditCount(): Promise<void> {
  try {
    const res = await pageAdminAppointmentsApi({
      cancelRequestStatus: 'PENDING',
      page: 1,
      size: 1
    })
    pendingAuditCount.value = res.total
  } catch {
    // Non-critical badge refresh
  }
}

async function fetchAppointments(): Promise<void> {
  loading.value = true
  try {
    const orderNo = filters.orderNo.trim() || undefined
    const keyword = filters.keyword.trim() || undefined
    const [startDate, endDate] = filters.dateRange ?? [undefined, undefined]

    const res = await pageAdminAppointmentsApi({
      orderNo,
      keyword,
      status: filters.status ?? undefined,
      payStatus: filters.payStatus ?? undefined,
      cancelRequestStatus: filters.cancelRequestStatus ?? undefined,
      groomerId: filters.groomerId ?? undefined,
      startDate,
      endDate,
      page: page.value,
      size: pageSize.value
    })
    appointments.value = res.records ?? []
    total.value = res.total ?? 0
  } catch {
    // Handled by interceptor
  } finally {
    loading.value = false
  }
}

async function fetchGroomers(): Promise<void> {
  try {
    groomers.value = await listAdminGroomersApi()
  } catch {
    // Handled by interceptor
  }
}

function handleSearch(): void {
  page.value = 1
  fetchAppointments()
}

function handleReset(): void {
  filters.orderNo = ''
  filters.keyword = ''
  filters.groomerId = null
  filters.status = null
  filters.payStatus = null
  filters.cancelRequestStatus = null
  filters.dateRange = null
  page.value = 1
  fetchAppointments()
}

function togglePendingAuditChip(): void {
  filters.cancelRequestStatus = isPendingAuditChipActive.value ? null : 'PENDING'
  page.value = 1
  fetchAppointments()
}

function handlePageChange(nextPage: number): void {
  page.value = nextPage
  fetchAppointments()
}

function handlePageSizeChange(nextSize: number): void {
  pageSize.value = nextSize
  page.value = 1
  fetchAppointments()
}

// ==================== Appointment Detail Drawer ====================

const detailDrawerOpen = ref<boolean>(false)
const detailLoading = ref<boolean>(false)
const detailData = ref<AppointmentDetail | null>(null)

const viewportWidth = ref<number>(typeof window !== 'undefined' ? window.innerWidth : 1280)

function handleViewportResize(): void {
  viewportWidth.value = window.innerWidth
}

const detailDrawerWidth = computed<number>(() =>
  Math.min(780, Math.max(360, viewportWidth.value - 24))
)

async function openDetailDrawer(appointmentId: number): Promise<void> {
  detailDrawerOpen.value = true
  detailLoading.value = true
  detailData.value = null
  try {
    detailData.value = await getAdminAppointmentDetailApi(appointmentId)
  } catch {
    detailDrawerOpen.value = false
  } finally {
    detailLoading.value = false
  }
}

function goPetDetail(petId: number): void {
  detailDrawerOpen.value = false
  router.push(`/pets/${petId}`)
}

// ==================== Reassign Groomer Modal ====================

interface ReassignTargetContext {
  id: number
  orderNo: string
  appointmentDate: string
  startTime: string
  endTime: string
  petName: string
  petSpecies: string
  currentGroomerId: number
  currentGroomerNickname: string
}

const reassignModalOpen = ref<boolean>(false)
const reassignSubmitting = ref<boolean>(false)
const reassignContext = ref<ReassignTargetContext | null>(null)
const reassignForm = reactive<{
  targetGroomerId: number | null
  note: string
}>({
  targetGroomerId: null,
  note: ''
})

const reassignGroomerOptions = computed<SelectOption[]>(() => {
  const ctx = reassignContext.value
  return groomers.value
    .filter((g) => g.workStatus === 1 && (!ctx || g.id !== ctx.currentGroomerId))
    .map((g) => {
      const compatible =
        !ctx ||
        !ctx.petSpecies ||
        g.specialtySpecies === 'ALL' ||
        g.specialtySpecies === ctx.petSpecies
      const speciesLabel = getEnumLabel(APPLICABLE_SPECIES_LABELS, g.specialtySpecies)
      return {
        label: compatible
          ? `${g.nickname}（${g.employeeNo} · ${g.title || '资深洗护师'} · ${speciesLabel}）`
          : `${g.nickname}（${g.employeeNo} · ${speciesLabel}，不适配该宠物物种）`,
        value: g.id,
        disabled: !compatible
      }
    })
})

function openReassignModalFromRow(row: AppointmentListItem): void {
  if (row.cancelRequestStatus === 'PENDING') {
    message.warning('存在待审退单，请先审批后再操作改派')
    return
  }
  reassignContext.value = {
    id: row.id,
    orderNo: row.orderNo,
    appointmentDate: row.appointmentDate,
    startTime: row.startTime,
    endTime: row.endTime,
    petName: row.petName || '已删除宠物',
    petSpecies: row.petSpecies || '',
    currentGroomerId: row.groomerId,
    currentGroomerNickname: row.groomerNickname
  }
  reassignForm.targetGroomerId = null
  reassignForm.note = ''
  reassignModalOpen.value = true
}

function openReassignModalFromDetail(detail: AppointmentDetail): void {
  if (detail.cancelRequestStatus === 'PENDING') {
    message.warning('存在待审退单，请先审批后再操作改派')
    return
  }
  reassignContext.value = {
    id: detail.id,
    orderNo: detail.orderNo,
    appointmentDate: detail.appointmentDate,
    startTime: detail.startTime,
    endTime: detail.endTime,
    petName: detail.petInfo?.name || '已删除宠物',
    petSpecies: detail.petInfo?.species || '',
    currentGroomerId: detail.groomerId,
    currentGroomerNickname: detail.groomerInfo?.nickname || `#${detail.groomerId}`
  }
  reassignForm.targetGroomerId = null
  reassignForm.note = ''
  reassignModalOpen.value = true
}

async function handleSubmitReassign(): Promise<void> {
  if (!reassignContext.value) return
  if (reassignForm.targetGroomerId === null) {
    message.warning('请选择要改派的目标洗护师')
    return
  }

  reassignSubmitting.value = true
  try {
    const updated = await reassignAppointmentApi(reassignContext.value.id, {
      targetGroomerId: reassignForm.targetGroomerId,
      note: reassignForm.note.trim() || null
    })
    message.success('洗护师改派成功，已向宠物主及两位洗护师发送通知')
    reassignModalOpen.value = false
    if (detailDrawerOpen.value && detailData.value?.id === updated.id) {
      detailData.value = updated
    }
    await fetchAppointments()
  } catch {
    // Handled by interceptor (e.g. 40901 slot conflict / no schedule)
  } finally {
    reassignSubmitting.value = false
  }
}

// ==================== Cancel / Abort Audit Modal ====================

const auditModalOpen = ref<boolean>(false)
const auditLoadingDetail = ref<boolean>(false)
const auditSubmittingAction = ref<'approve' | 'reject' | null>(null)
const auditTargetId = ref<number | null>(null)
const auditDetail = ref<AppointmentDetail | null>(null)
const auditFallbackSummary = ref<{
  orderNo: string
  petName: string
  status: AppointmentStatus
  cancelReason: string | null
  totalAmount: number
  payStatus: PayStatus
} | null>(null)
const auditNote = ref<string>('')

const isAuditInService = computed<boolean>(
  () => (auditDetail.value?.status ?? auditFallbackSummary.value?.status) === 'IN_SERVICE'
)

async function openAuditModalFromRow(row: AppointmentListItem): Promise<void> {
  auditTargetId.value = row.id
  auditNote.value = ''
  auditDetail.value = null
  auditFallbackSummary.value = {
    orderNo: row.orderNo,
    petName: row.petName || '已删除宠物',
    status: row.status,
    cancelReason: row.cancelReason,
    totalAmount: row.totalAmount,
    payStatus: row.payStatus
  }
  auditModalOpen.value = true
  auditLoadingDetail.value = true
  try {
    auditDetail.value = await getAdminAppointmentDetailApi(row.id)
  } catch {
    // Keep fallback summary visible if detail fails
  } finally {
    auditLoadingDetail.value = false
  }
}

function openAuditModalFromDetail(detail: AppointmentDetail): void {
  auditTargetId.value = detail.id
  auditNote.value = ''
  auditDetail.value = detail
  auditFallbackSummary.value = {
    orderNo: detail.orderNo,
    petName: detail.petInfo?.name || '已删除宠物',
    status: detail.status,
    cancelReason: detail.cancelReason,
    totalAmount: detail.totalAmount,
    payStatus: detail.payStatus
  }
  auditLoadingDetail.value = false
  auditModalOpen.value = true
}

async function handleAuditDecision(approved: boolean): Promise<void> {
  if (auditTargetId.value === null) return
  const wasInService = isAuditInService.value
  auditSubmittingAction.value = approved ? 'approve' : 'reject'
  try {
    const updated = await auditCancelRequestApi(auditTargetId.value, {
      approved,
      note: auditNote.value.trim() || null
    })
    message.success(
      approved
        ? '已批准退单/中止申请并触发全额退款'
        : wasInService
          ? '已驳回初检中止申请，将退回洗护师重新核验并修订健康初检单'
          : '已驳回该退单/中止申请'
    )
    auditModalOpen.value = false
    if (detailDrawerOpen.value && detailData.value?.id === updated.id) {
      detailData.value = updated
    }
    await Promise.all([fetchAppointments(), fetchPendingAuditCount()])
  } catch {
    // Handled by interceptor
  } finally {
    auditSubmittingAction.value = null
  }
}

// ==================== Admin Force Cancel Modal ====================

interface ForceCancelContext {
  id: number
  orderNo: string
  petName: string
  status: AppointmentStatus
  payStatus: PayStatus
  totalAmount: number
}

const FORCE_CANCEL_QUICK_REASONS: string[] = [
  '宠物临时突发身体不适，经与宠物主协商一致强制取消并全额退款',
  '门店排班或设备临时异常无法履约，管理员兜底强制取消并退款',
  '客户致电确认取消预约，核实后由管理员代办强制取消'
]

const forceCancelModalOpen = ref<boolean>(false)
const forceCancelSubmitting = ref<boolean>(false)
const forceCancelContext = ref<ForceCancelContext | null>(null)
const forceCancelReason = ref<string>('')

function canForceCancel(status: AppointmentStatus | string | null | undefined): boolean {
  return status === 'PENDING_PAY' || status === 'CONFIRMED' || status === 'IN_SERVICE'
}

function openForceCancelModalFromRow(row: AppointmentListItem): void {
  forceCancelContext.value = {
    id: row.id,
    orderNo: row.orderNo,
    petName: row.petName || '已删除宠物',
    status: row.status,
    payStatus: row.payStatus,
    totalAmount: row.totalAmount
  }
  forceCancelReason.value = ''
  forceCancelModalOpen.value = true
}

function openForceCancelModalFromDetail(detail: AppointmentDetail): void {
  forceCancelContext.value = {
    id: detail.id,
    orderNo: detail.orderNo,
    petName: detail.petInfo?.name || '已删除宠物',
    status: detail.status,
    payStatus: detail.payStatus,
    totalAmount: detail.totalAmount
  }
  forceCancelReason.value = ''
  forceCancelModalOpen.value = true
}

async function handleSubmitForceCancel(): Promise<void> {
  if (!forceCancelContext.value) return
  const reason = forceCancelReason.value.trim()
  if (!reason) {
    message.warning('请填写强制取消原因（将留痕审计并同步通知相关方）')
    return
  }

  forceCancelSubmitting.value = true
  try {
    const updated = await forceCancelAdminAppointmentApi(forceCancelContext.value.id, {
      reason
    })
    message.success(
      updated.payStatus === 'REFUNDED'
        ? '已强制取消预约并完成全额原路退款'
        : '已强制取消该预约订单并释放对应时段'
    )
    forceCancelModalOpen.value = false
    if (detailDrawerOpen.value && detailData.value?.id === updated.id) {
      detailData.value = updated
    }
    await Promise.all([fetchAppointments(), fetchPendingAuditCount()])
  } catch {
    // Handled by interceptor
  } finally {
    forceCancelSubmitting.value = false
  }
}

// ==================== Table Columns ====================

const columns = computed<DataTableColumns<AppointmentListItem>>(() => [
  {
    title: '订单号 / 下单时间',
    key: 'orderNo',
    width: 156,
    render(row) {
      return h('div', { class: 'space-y-0.5 py-0.5' }, [
        h('div', { class: 'font-semibold text-[#1F2937] text-xs tabular-nums' }, row.orderNo),
        h('div', { class: 'text-[11px] text-[#9CA3AF] tabular-nums' }, row.createdAt || '-')
      ])
    }
  },
  {
    title: '预约时段',
    key: 'appointmentDate',
    width: 146,
    render(row) {
      return h('div', { class: 'space-y-0.5' }, [
        h(
          'div',
          { class: 'text-xs font-semibold text-[#1F2937] tabular-nums' },
          row.appointmentDate
        ),
        h('div', { class: 'flex items-center gap-1 text-xs text-brand font-medium tabular-nums whitespace-nowrap' }, [
          h(Clock, { class: 'w-3 h-3 shrink-0' }),
          h('span', formatTimeRange(row.startTime, row.endTime)),
          h('span', { class: 'text-[11px] text-[#9CA3AF]' }, `(${row.totalDurationMinutes}分)`)
        ])
      ])
    }
  },
  {
    title: '宠物与宠物主',
    key: 'petName',
    minWidth: 154,
    render(row) {
      return h('div', { class: 'space-y-1' }, [
        h('div', { class: 'flex items-center gap-1.5' }, [
          h(
            'span',
            {
              class:
                row.petSpecies === 'DOG'
                  ? 'w-5 h-5 rounded-md bg-brand-surface text-brand inline-flex items-center justify-center shrink-0'
                  : 'w-5 h-5 rounded-md bg-apricot-surface text-[#C86E22] inline-flex items-center justify-center shrink-0'
            },
            [h(row.petSpecies === 'DOG' ? Dog : Cat, { class: 'w-3.5 h-3.5' })]
          ),
          h('span', { class: 'text-sm font-semibold text-[#1F2937]' }, row.petName || '已删除宠物'),
          h('span', { class: 'text-xs text-[#6B7280] truncate max-w-[72px]' }, row.petBreed || '')
        ]),
        h('div', { class: 'flex items-center gap-1.5 text-xs text-[#6B7280]' }, [
          h(User, { class: 'w-3 h-3 text-[#9CA3AF] shrink-0' }),
          h('span', { class: 'truncate max-w-[60px]' }, row.ownerNickname || '宠物主'),
          row.ownerPhone
            ? h('span', { class: 'tabular-nums text-[#9CA3AF]' }, row.ownerPhone)
            : null
        ])
      ])
    }
  },
  {
    title: '洗护师',
    key: 'groomerNickname',
    width: 112,
    render(row) {
      return h('div', { class: 'space-y-0.5' }, [
        h('div', { class: 'text-sm font-medium text-[#1F2937]' }, row.groomerNickname || '-'),
        h('div', { class: 'text-[11px] text-[#9CA3AF] truncate' }, row.groomerTitle || '洗护师')
      ])
    }
  },
  {
    title: '洗护服务项目',
    key: 'itemsSummary',
    minWidth: 148,
    render(row) {
      const summary =
        row.itemsSummary ||
        (row.items && row.items.length > 0
          ? row.items.map((item) => item.serviceName).join(' + ')
          : '-')
      return h(
        'div',
        {
          class: 'text-xs text-[#374151] leading-relaxed line-clamp-2 max-w-[168px]',
          title: summary
        },
        summary
      )
    }
  },
  {
    title: '金额',
    key: 'totalAmount',
    width: 86,
    align: 'right',
    render(row) {
      return h(
        'span',
        { class: 'text-sm font-bold text-[#1F2937] tabular-nums' },
        `¥${formatAmount(row.totalAmount)}`
      )
    }
  },
  {
    title: '状态',
    key: 'status',
    width: 128,
    render(row) {
      return h('div', { class: 'flex flex-wrap items-center gap-1' }, [
        h(
          NTag,
          {
            size: 'tiny',
            round: true,
            bordered: false,
            type: getEnumTagType(APPOINTMENT_STATUS_TAG_TYPES, row.status)
          },
          { default: () => getEnumLabel(APPOINTMENT_STATUS_LABELS, row.status) }
        ),
        row.serviceStage && row.serviceStage !== 'NONE' && row.status === 'IN_SERVICE'
          ? h(
              NTag,
              {
                size: 'tiny',
                round: true,
                bordered: false,
                type: getEnumTagType(SERVICE_STAGE_TAG_TYPES, row.serviceStage)
              },
              { default: () => getEnumLabel(SERVICE_STAGE_LABELS, row.serviceStage) }
            )
          : null,
        h(
          NTag,
          {
            size: 'tiny',
            round: true,
            bordered: false,
            type: getEnumTagType(PAY_STATUS_TAG_TYPES, row.payStatus)
          },
          { default: () => getEnumLabel(PAY_STATUS_LABELS, row.payStatus) }
        ),
        row.cancelRequestStatus && row.cancelRequestStatus !== 'NONE'
          ? h(
              NTag,
              {
                size: 'tiny',
                round: true,
                bordered: false,
                type: getEnumTagType(CANCEL_REQUEST_STATUS_TAG_TYPES, row.cancelRequestStatus)
              },
              {
                default: () =>
                  getEnumLabel(CANCEL_REQUEST_STATUS_LABELS, row.cancelRequestStatus)
              }
            )
          : null
      ])
    }
  },
  {
    title: '调度操作',
    key: 'actions',
    width: 150,
    fixed: 'right',
    render(row) {
      const hasPendingCancel = row.cancelRequestStatus === 'PENDING'
      const reassignBtn =
        row.status === 'CONFIRMED'
          ? h(
              NButton,
              {
                size: 'tiny',
                secondary: true,
                type: 'primary',
                disabled: hasPendingCancel,
                onClick: () => openReassignModalFromRow(row)
              },
              { default: () => '改派' }
            )
          : null

      return h('div', { class: 'flex items-center gap-1 flex-wrap' }, [
        h(
          NButton,
          {
            size: 'tiny',
            quaternary: true,
            type: 'primary',
            onClick: () => openDetailDrawer(row.id)
          },
          {
            icon: () => h(Eye, { class: 'w-3.5 h-3.5' }),
            default: () => '详情'
          }
        ),
        reassignBtn
          ? hasPendingCancel
            ? h(
                NTooltip,
                { trigger: 'hover', placement: 'top' },
                {
                  trigger: () => h('span', { class: 'inline-flex' }, [reassignBtn]),
                  default: () => '存在待审退单，请先审批'
                }
              )
            : reassignBtn
          : null,
        hasPendingCancel
          ? h(
              NButton,
              {
                size: 'tiny',
                type: 'warning',
                onClick: () => openAuditModalFromRow(row)
              },
              { default: () => '退单审核' }
            )
          : null,
        canForceCancel(row.status)
          ? h(
              NButton,
              {
                size: 'tiny',
                quaternary: true,
                type: 'error',
                onClick: () => openForceCancelModalFromRow(row)
              },
              { default: () => '强制取消' }
            )
          : null
      ])
    }
  }
])

function applyInitialRouteQuery(): void {
  const qGroomerId = route.query.groomerId
  if (typeof qGroomerId === 'string' && /^\d+$/.test(qGroomerId)) {
    filters.groomerId = Number(qGroomerId)
  }

  const qDate = route.query.date
  if (typeof qDate === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(qDate)) {
    filters.dateRange = [qDate, qDate]
  }

  const qStatus = route.query.status
  if (
    typeof qStatus === 'string' &&
    ['PENDING_PAY', 'CONFIRMED', 'IN_SERVICE', 'COMPLETED', 'CANCELLED', 'NO_SHOW'].includes(qStatus)
  ) {
    filters.status = qStatus as AppointmentStatus
  }

  const qCancel = route.query.cancelRequestStatus
  if (
    typeof qCancel === 'string' &&
    ['NONE', 'PENDING', 'APPROVED', 'REJECTED'].includes(qCancel)
  ) {
    filters.cancelRequestStatus = qCancel as CancelRequestStatus
  }
}

onMounted(async () => {
  window.addEventListener('resize', handleViewportResize)
  applyInitialRouteQuery()
  await Promise.all([fetchGroomers(), fetchAppointments(), fetchPendingAuditCount()])
})

onUnmounted(() => {
  window.removeEventListener('resize', handleViewportResize)
})
</script>

<template>
  <div class="space-y-5">
    <!-- Top Overview Card -->
    <section
      class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 sm:p-6 flex flex-col lg:flex-row lg:items-center justify-between gap-4"
    >
      <div>
        <div
          class="inline-flex items-center gap-1.5 text-xs font-semibold text-brand bg-brand-surface px-3 py-1 rounded-full mb-2"
        >
          <CalendarCheck class="w-3.5 h-3.5" />
          <span>全店预约调度与人工审批中心</span>
        </div>
        <h1 class="text-xl sm:text-2xl font-bold text-[#1F2937] m-0">预约调度中心</h1>
        <p class="text-sm text-[#6B7280] mt-1.5 mb-0">
          支持按订单号、客户/宠物、洗护师与状态多维检索，处理并发防冲突改派及临期退单/初检中止审批。
        </p>
      </div>

      <div class="flex flex-wrap items-center gap-2.5 shrink-0">
        <!-- Quick Pending Cancel Audit Chip -->
        <button
          type="button"
          class="inline-flex items-center gap-2 px-3.5 py-2 rounded-xl border text-xs font-semibold transition-all cursor-pointer"
          :class="
            isPendingAuditChipActive
              ? 'bg-[#FEF3C7] border-[#F59E0B] text-[#B45309] shadow-sm'
              : 'bg-apricot-surface/60 border-apricot/40 text-[#C86E22] hover:bg-apricot-surface'
          "
          @click="togglePendingAuditChip"
        >
          <AlertCircle class="w-4 h-4 shrink-0" />
          <span>仅看待审核退单/中止</span>
          <span
            class="px-1.5 py-0.5 rounded-full text-[11px] tabular-nums leading-none"
            :class="
              pendingAuditCount > 0
                ? 'bg-[#E76F51] text-white'
                : 'bg-white/80 text-[#6B7280]'
            "
          >
            {{ pendingAuditCount }}
          </span>
        </button>

        <n-button secondary :loading="loading" @click="fetchAppointments">
          <template #icon>
            <RefreshCw class="w-4 h-4" />
          </template>
          刷新列表
        </n-button>
      </div>
    </section>

    <!-- Multi-Filter Toolbar & Data Table -->
    <section class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 space-y-4">
      <div class="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3">
        <n-input
          v-model:value="filters.orderNo"
          placeholder="精确或模糊搜索订单号"
          clearable
          @keyup.enter="handleSearch"
          @clear="handleSearch"
        >
          <template #prefix>
            <Search class="w-4 h-4 text-[#9CA3AF]" />
          </template>
        </n-input>

        <n-input
          v-model:value="filters.keyword"
          placeholder="手机号 / 客户昵称 / 宠物名"
          clearable
          @keyup.enter="handleSearch"
          @clear="handleSearch"
        >
          <template #prefix>
            <User class="w-4 h-4 text-[#9CA3AF]" />
          </template>
        </n-input>

        <n-select
          v-model:value="filters.groomerId"
          :options="groomerOptions"
          placeholder="全部洗护师"
          clearable
          @update:value="handleSearch"
        />

        <n-date-picker
          :formatted-value="filters.dateRange"
          type="daterange"
          format="yyyy-MM-dd"
          value-format="yyyy-MM-dd"
          clearable
          start-placeholder="预约开始日期"
          end-placeholder="预约结束日期"
          class="w-full"
          @update:formatted-value="(v: string | [string, string] | null) => { handleDateRangeUpdate(v); handleSearch() }"
        />

        <n-select
          v-model:value="filters.status"
          :options="statusOptions"
          placeholder="订单履约状态"
          clearable
          @update:value="handleSearch"
        />

        <n-select
          v-model:value="filters.payStatus"
          :options="payStatusOptions"
          placeholder="支付退款状态"
          clearable
          @update:value="handleSearch"
        />

        <n-select
          v-model:value="filters.cancelRequestStatus"
          :options="cancelRequestOptions"
          placeholder="退单/中止审核状态"
          clearable
          @update:value="handleSearch"
        />

        <div class="flex items-center gap-2">
          <n-button type="primary" class="flex-1" @click="handleSearch">查询</n-button>
          <n-button secondary @click="handleReset">
            <template #icon>
              <RotateCcw class="w-3.5 h-3.5" />
            </template>
            重置
          </n-button>
        </div>
      </div>

      <!-- Paginated Appointments Table -->
      <n-data-table
        :columns="columns"
        :data="appointments"
        :loading="loading"
        :row-key="(row: AppointmentListItem) => row.id"
        :bordered="false"
        :scroll-x="1080"
        striped
      />

      <!-- Pagination Footer -->
      <div class="flex flex-wrap items-center justify-between gap-3 pt-2 border-t border-borderWarm">
        <span class="text-xs text-[#6B7280] tabular-nums">
          共检索到 <strong class="text-[#1F2937]">{{ total }}</strong> 笔预约订单
        </span>
        <n-pagination
          :page="page"
          :page-size="pageSize"
          :item-count="total"
          :page-sizes="[10, 20, 50]"
          show-size-picker
          @update:page="handlePageChange"
          @update:page-size="handlePageSizeChange"
        />
      </div>
    </section>

    <!-- Appointment Detail Drawer -->
    <n-drawer
      v-model:show="detailDrawerOpen"
      placement="right"
      :width="detailDrawerWidth"
    >
      <n-drawer-content :native-scrollbar="false">
        <template #header>
          <div class="flex flex-wrap items-center gap-2">
            <span class="font-bold text-[#1F2937]">预约订单详情</span>
            <span
              v-if="detailData"
              class="text-xs font-medium text-[#6B7280] tabular-nums"
            >
              {{ detailData.orderNo }}
            </span>
          </div>
        </template>

        <!-- Loading Skeleton -->
        <div v-if="detailLoading" class="space-y-4">
          <n-skeleton height="88px" :sharp="false" class="rounded-2xl" />
          <n-skeleton height="120px" :sharp="false" class="rounded-2xl" />
          <n-skeleton height="140px" :sharp="false" class="rounded-2xl" />
        </div>

        <div v-else-if="detailData" class="space-y-5">
          <!-- Status Badges & Quick Dispatch Actions -->
          <div
            class="p-4 rounded-2xl bg-[#FAF9F6] border border-borderWarm flex flex-wrap items-center justify-between gap-3"
          >
            <div class="flex flex-wrap items-center gap-1.5">
              <n-tag
                size="small"
                round
                :bordered="false"
                :type="getEnumTagType(APPOINTMENT_STATUS_TAG_TYPES, detailData.status)"
              >
                {{ getEnumLabel(APPOINTMENT_STATUS_LABELS, detailData.status) }}
              </n-tag>
              <n-tag
                v-if="detailData.serviceStage !== 'NONE'"
                size="small"
                round
                :bordered="false"
                :type="getEnumTagType(SERVICE_STAGE_TAG_TYPES, detailData.serviceStage)"
              >
                {{ getEnumLabel(SERVICE_STAGE_LABELS, detailData.serviceStage) }}
              </n-tag>
              <n-tag
                size="small"
                round
                :bordered="false"
                :type="getEnumTagType(PAY_STATUS_TAG_TYPES, detailData.payStatus)"
              >
                {{ getEnumLabel(PAY_STATUS_LABELS, detailData.payStatus) }}
              </n-tag>
              <n-tag
                v-if="detailData.cancelRequestStatus !== 'NONE'"
                size="small"
                round
                :bordered="false"
                :type="getEnumTagType(CANCEL_REQUEST_STATUS_TAG_TYPES, detailData.cancelRequestStatus)"
              >
                {{ getEnumLabel(CANCEL_REQUEST_STATUS_LABELS, detailData.cancelRequestStatus) }}
              </n-tag>
            </div>

            <div class="flex flex-wrap items-center gap-2">
              <n-tooltip
                v-if="detailData.status === 'CONFIRMED'"
                :disabled="detailData.cancelRequestStatus !== 'PENDING'"
                trigger="hover"
              >
                <template #trigger>
                  <span class="inline-flex">
                    <n-button
                      size="small"
                      type="primary"
                      secondary
                      :disabled="detailData.cancelRequestStatus === 'PENDING'"
                      @click="openReassignModalFromDetail(detailData)"
                    >
                      <template #icon>
                        <ArrowLeftRight class="w-3.5 h-3.5" />
                      </template>
                      改派洗护师
                    </n-button>
                  </span>
                </template>
                存在待审退单，请先审批
              </n-tooltip>
              <n-button
                v-if="detailData.cancelRequestStatus === 'PENDING'"
                size="small"
                type="warning"
                @click="openAuditModalFromDetail(detailData)"
              >
                <template #icon>
                  <FileCheck2 class="w-3.5 h-3.5" />
                </template>
                退单审核
              </n-button>
              <n-button
                v-if="canForceCancel(detailData.status)"
                size="small"
                type="error"
                secondary
                @click="openForceCancelModalFromDetail(detailData)"
              >
                <template #icon>
                  <XCircle class="w-3.5 h-3.5" />
                </template>
                强制取消并退款
              </n-button>
            </div>
          </div>

          <!-- Cancel Reason Callout -->
          <n-alert
            v-if="detailData.cancelReason"
            :type="detailData.cancelRequestStatus === 'PENDING' ? 'warning' : 'info'"
            title="退单 / 中止原因说明"
            class="rounded-xl"
          >
            {{ detailData.cancelReason }}
          </n-alert>

          <!-- 1. Service Fulfillment Stepper -->
          <div class="p-4 rounded-2xl bg-white border border-borderWarm">
            <div class="text-sm font-bold text-[#1F2937] mb-4">履约服务进度</div>
            <AppointmentStepper
              :status="detailData.status"
              :service-stage="detailData.serviceStage"
              :stage-logs="detailData.stageLogs"
            />
          </div>

          <!-- 2. Pet Alert Tags Snapshot -->
          <div class="p-4 rounded-2xl bg-white border border-borderWarm space-y-3">
            <div class="flex items-center justify-between gap-2">
              <div class="text-sm font-bold text-[#1F2937]">下单时宠物禁忌标签快照</div>
              <n-button
                v-if="detailData.petId && detailData.petInfo && !detailData.petInfo.deleted"
                text
                size="tiny"
                type="primary"
                @click="goPetDetail(detailData.petId)"
              >
                查看完整健康档案
                <template #icon>
                  <ExternalLink class="w-3 h-3" />
                </template>
              </n-button>
              <n-tag
                v-else-if="!detailData.petInfo || detailData.petInfo.deleted"
                size="tiny"
                round
                :bordered="false"
                type="default"
              >
                档案已删除
              </n-tag>
            </div>
            <PetAlertBadges
              v-if="detailData.alertTagsSnapshot && detailData.alertTagsSnapshot.length > 0"
              :tags="detailData.alertTagsSnapshot"
            />
            <div v-else class="text-xs text-[#9CA3AF]">
              该宠物下单时无特殊禁忌标签记录。
            </div>
          </div>

          <!-- 3. Pet, Owner & Groomer Summary Grid -->
          <div class="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div class="p-4 rounded-2xl bg-white border border-borderWarm space-y-2 text-xs">
              <div class="text-sm font-bold text-[#1F2937] mb-2">宠物与主人信息</div>
              <div class="flex justify-between gap-2">
                <span class="text-[#6B7280] shrink-0">宠物档案</span>
                <span class="font-semibold text-[#1F2937] text-right inline-flex flex-wrap items-center justify-end gap-1">
                  <span>{{ detailData.petInfo?.name || '已删除宠物' }}</span>
                  <span v-if="detailData.petInfo" class="font-normal text-[#6B7280]">
                    ({{ getEnumLabel(PET_SPECIES_LABELS, detailData.petInfo.species) }} · {{ detailData.petInfo.breed }})
                  </span>
                  <n-tag
                    v-if="!detailData.petInfo || detailData.petInfo.deleted"
                    size="tiny"
                    round
                    :bordered="false"
                    type="default"
                  >
                    档案已删除
                  </n-tag>
                </span>
              </div>
              <div v-if="detailData.petInfo" class="flex justify-between gap-2">
                <span class="text-[#6B7280]">体型 / 毛长 / 体重</span>
                <span class="text-[#374151] tabular-nums">
                  {{ getEnumLabel(PET_SIZE_SHORT_LABELS, detailData.petInfo.sizeLevel) }} ·
                  {{ getEnumLabel(COAT_TYPE_LABELS, detailData.petInfo.coatType) }} ·
                  {{ detailData.petInfo.weightKg }}kg
                </span>
              </div>
              <div class="flex justify-between gap-2">
                <span class="text-[#6B7280]">宠物主</span>
                <span class="text-[#374151]">{{ detailData.ownerNickname || '-' }}</span>
              </div>
              <div class="flex justify-between gap-2">
                <span class="text-[#6B7280]">联系电话</span>
                <span class="inline-flex items-center gap-1 text-[#374151] tabular-nums">
                  <Phone class="w-3 h-3 text-[#9CA3AF]" />
                  {{ detailData.ownerPhone || '-' }}
                </span>
              </div>
              <div v-if="detailData.ownerRemark" class="pt-1.5 border-t border-borderWarm">
                <div class="text-[#6B7280] mb-0.5">客户备注</div>
                <div class="text-[#374151] leading-relaxed">{{ detailData.ownerRemark }}</div>
              </div>
            </div>

            <div class="p-4 rounded-2xl bg-white border border-borderWarm space-y-2 text-xs">
              <div class="text-sm font-bold text-[#1F2937] mb-2">排班与洗护师信息</div>
              <div class="flex justify-between gap-2">
                <span class="text-[#6B7280]">预约时间</span>
                <span class="font-semibold text-brand tabular-nums">
                  {{ detailData.appointmentDate }} {{ formatTimeRange(detailData.startTime, detailData.endTime) }}
                </span>
              </div>
              <div class="flex justify-between gap-2">
                <span class="text-[#6B7280]">预计时长</span>
                <span class="text-[#374151] tabular-nums">{{ detailData.totalDurationMinutes }} 分钟</span>
              </div>
              <div class="flex justify-between gap-2">
                <span class="text-[#6B7280]">服务洗护师</span>
                <span class="font-semibold text-[#1F2937]">
                  {{ detailData.groomerInfo?.nickname || '-' }}
                  <span v-if="detailData.groomerInfo?.employeeNo" class="text-[#9CA3AF] font-normal tabular-nums">
                    ({{ detailData.groomerInfo.employeeNo }})
                  </span>
                </span>
              </div>
              <div class="flex justify-between gap-2">
                <span class="text-[#6B7280]">到店核销码</span>
                <span class="font-bold text-[#1F2937] tracking-wider tabular-nums">
                  {{ detailData.verifyCode || '未生成' }}
                </span>
              </div>
              <div class="flex justify-between gap-2">
                <span class="text-[#6B7280]">支付时间</span>
                <span class="text-[#374151] tabular-nums">{{ detailData.payTime || '未支付' }}</span>
              </div>
              <div class="flex justify-between gap-2">
                <span class="text-[#6B7280]">改期次数</span>
                <span class="text-[#374151] tabular-nums">{{ detailData.rescheduleCount }} 次</span>
              </div>
            </div>
          </div>

          <!-- 4. Itemized Service Snapshot -->
          <div class="p-4 rounded-2xl bg-white border border-borderWarm space-y-3">
            <div class="text-sm font-bold text-[#1F2937]">服务项目明细快照</div>
            <div class="divide-y divide-borderWarm border border-borderWarm rounded-xl overflow-hidden">
              <div
                v-for="item in detailData.items"
                :key="item.id"
                class="px-3.5 py-2.5 bg-white flex items-center justify-between gap-3 text-xs"
              >
                <div class="flex items-center gap-2 min-w-0">
                  <n-tag
                    size="tiny"
                    round
                    :bordered="false"
                    :type="getEnumTagType(SERVICE_ITEM_TYPE_TAG_TYPES, item.itemType)"
                  >
                    {{ getEnumLabel(SERVICE_ITEM_TYPE_LABELS, item.itemType) }}
                  </n-tag>
                  <span class="font-medium text-[#1F2937] truncate">{{ item.serviceName }}</span>
                </div>
                <div class="flex items-center gap-4 shrink-0 tabular-nums">
                  <span class="text-[#6B7280]">{{ item.durationMinutes }} 分钟</span>
                  <span class="font-semibold text-[#1F2937]">¥{{ formatAmount(item.unitPrice) }}</span>
                </div>
              </div>
            </div>
            <div class="flex items-center justify-between pt-1 text-sm">
              <span class="text-[#6B7280]">订单实付总额</span>
              <span class="text-lg font-bold text-brand tabular-nums">
                ¥{{ formatAmount(detailData.totalAmount) }}
              </span>
            </div>
          </div>

          <!-- 5. Pre-Grooming Health Checkup Section -->
          <div
            v-if="detailData.checkup"
            class="p-4 rounded-2xl bg-white border border-borderWarm space-y-3"
          >
            <div class="flex flex-wrap items-center justify-between gap-2">
              <div class="flex items-center gap-1.5 text-sm font-bold text-[#1F2937]">
                <Stethoscope class="w-4 h-4 text-brand" />
                <span>到店健康初检报告</span>
              </div>
              <div class="flex items-center gap-1.5">
                <n-tag
                  size="small"
                  round
                  :bordered="false"
                  :type="detailData.checkup.suitableForGrooming ? 'success' : 'error'"
                >
                  {{ detailData.checkup.suitableForGrooming ? '适合继续洗护' : '不建议洗护（已触发中止）' }}
                </n-tag>
                <n-tag
                  v-if="detailData.checkup.followUpStatus && detailData.checkup.followUpStatus !== 'NONE'"
                  size="small"
                  round
                  :bordered="false"
                  :type="getEnumTagType(FOLLOW_UP_STATUS_TAG_TYPES, detailData.checkup.followUpStatus)"
                >
                  {{ getEnumLabel(FOLLOW_UP_STATUS_LABELS, detailData.checkup.followUpStatus) }}
                </n-tag>
              </div>
            </div>

            <div class="grid grid-cols-2 sm:grid-cols-4 gap-2 text-xs">
              <div class="p-2.5 rounded-xl bg-[#FAF9F6] border border-borderWarm">
                <div class="text-[#6B7280] mb-1">皮肤状况</div>
                <n-tag
                  size="tiny"
                  round
                  :bordered="false"
                  :type="getEnumTagType(CHECKUP_SKIN_TAG_TYPES, detailData.checkup.skinStatus)"
                >
                  {{ getEnumLabel(CHECKUP_SKIN_LABELS, detailData.checkup.skinStatus) }}
                </n-tag>
              </div>
              <div class="p-2.5 rounded-xl bg-[#FAF9F6] border border-borderWarm">
                <div class="text-[#6B7280] mb-1">耳道状况</div>
                <n-tag
                  size="tiny"
                  round
                  :bordered="false"
                  :type="getEnumTagType(CHECKUP_EAR_TAG_TYPES, detailData.checkup.earStatus)"
                >
                  {{ getEnumLabel(CHECKUP_EAR_LABELS, detailData.checkup.earStatus) }}
                </n-tag>
              </div>
              <div class="p-2.5 rounded-xl bg-[#FAF9F6] border border-borderWarm">
                <div class="text-[#6B7280] mb-1">毛发打结</div>
                <n-tag
                  size="tiny"
                  round
                  :bordered="false"
                  :type="getEnumTagType(CHECKUP_COAT_TAG_TYPES, detailData.checkup.coatStatus)"
                >
                  {{ getEnumLabel(CHECKUP_COAT_LABELS, detailData.checkup.coatStatus) }}
                </n-tag>
              </div>
              <div class="p-2.5 rounded-xl bg-[#FAF9F6] border border-borderWarm">
                <div class="text-[#6B7280] mb-1">情绪状态</div>
                <n-tag
                  size="tiny"
                  round
                  :bordered="false"
                  :type="getEnumTagType(CHECKUP_MOOD_TAG_TYPES, detailData.checkup.moodStatus)"
                >
                  {{ getEnumLabel(CHECKUP_MOOD_LABELS, detailData.checkup.moodStatus) }}
                </n-tag>
              </div>
            </div>

            <div class="space-y-1.5 text-xs text-[#374151]">
              <div v-if="detailData.checkup.weightKg !== null" class="tabular-nums">
                <span class="text-[#6B7280]">实测体重：</span>
                <strong>{{ detailData.checkup.weightKg }} kg</strong>
              </div>
              <div v-if="detailData.checkup.findings">
                <span class="text-[#6B7280]">初检异常描述：</span>
                <span>{{ detailData.checkup.findings }}</span>
              </div>
              <div v-if="detailData.checkup.careAdvice">
                <span class="text-[#6B7280]">洗护后护理建议：</span>
                <span>{{ detailData.checkup.careAdvice }}</span>
              </div>
              <div v-if="detailData.checkup.followUpStatus === 'FOLLOWED' && detailData.checkup.followUpNote">
                <span class="text-[#6B7280]">门店跟进记录：</span>
                <span>{{ detailData.checkup.followUpNote }}</span>
                <span v-if="detailData.checkup.followedAt" class="text-[#9CA3AF] ml-1 tabular-nums">
                  ({{ detailData.checkup.followedAt }})
                </span>
              </div>
            </div>

            <div
              v-if="detailData.checkup.photoUrls && detailData.checkup.photoUrls.length > 0"
              class="pt-1"
            >
              <div class="text-xs text-[#6B7280] mb-2">初检实拍照片</div>
              <n-image-group>
                <div class="flex flex-wrap gap-2">
                  <n-image
                    v-for="(url, idx) in detailData.checkup.photoUrls"
                    :key="`${url}-${idx}`"
                    :src="url"
                    width="76"
                    height="76"
                    object-fit="cover"
                    class="rounded-xl overflow-hidden border border-borderWarm"
                  />
                </div>
              </n-image-group>
            </div>
          </div>

          <!-- 6. Customer Review Section -->
          <div
            v-if="detailData.review"
            class="p-4 rounded-2xl bg-white border border-borderWarm space-y-3"
          >
            <div class="flex items-center justify-between gap-2">
              <div class="flex items-center gap-1.5 text-sm font-bold text-[#1F2937]">
                <MessageSquareHeart class="w-4 h-4 text-apricot" />
                <span>客户服务评价</span>
              </div>
              <n-tag
                size="tiny"
                round
                :bordered="false"
                :type="detailData.review.visible ? 'success' : 'default'"
              >
                {{ detailData.review.visible ? '前台可见' : '已隐藏' }}
              </n-tag>
            </div>

            <div class="flex flex-wrap items-center gap-4 text-xs">
              <div class="flex items-center gap-1.5">
                <span class="text-[#6B7280]">服务体验</span>
                <n-rate :value="detailData.review.serviceRating" readonly size="small" />
              </div>
              <div class="flex items-center gap-1.5">
                <span class="text-[#6B7280]">洗护师评分</span>
                <n-rate :value="detailData.review.groomerRating" readonly size="small" />
              </div>
            </div>

            <div
              v-if="detailData.review.tags && detailData.review.tags.length > 0"
              class="flex flex-wrap gap-1.5"
            >
              <n-tag
                v-for="tag in detailData.review.tags"
                :key="tag"
                size="tiny"
                round
                :bordered="false"
                type="success"
              >
                {{ tag }}
              </n-tag>
            </div>

            <p v-if="detailData.review.content" class="text-xs text-[#374151] leading-relaxed m-0">
              {{ detailData.review.content }}
            </p>

            <n-image-group
              v-if="detailData.review.imageUrls && detailData.review.imageUrls.length > 0"
            >
              <div class="flex flex-wrap gap-2">
                <n-image
                  v-for="(url, idx) in detailData.review.imageUrls"
                  :key="`${url}-${idx}`"
                  :src="url"
                  width="72"
                  height="72"
                  object-fit="cover"
                  class="rounded-xl overflow-hidden border border-borderWarm"
                />
              </div>
            </n-image-group>

            <div
              v-if="detailData.review.merchantReply"
              class="p-3 rounded-xl bg-[#FAF9F6] border border-borderWarm text-xs"
            >
              <div class="font-semibold text-brand mb-1">门店回复</div>
              <div class="text-[#4B5563] leading-relaxed">{{ detailData.review.merchantReply }}</div>
            </div>
          </div>
        </div>
      </n-drawer-content>
    </n-drawer>

    <!-- Reassign Groomer Modal -->
    <n-modal
      v-model:show="reassignModalOpen"
      preset="card"
      title="改派洗护师"
      class="max-w-[94vw] sm:max-w-[520px]"
      :bordered="false"
      :mask-closable="false"
    >
      <div v-if="reassignContext" class="space-y-4">
        <div class="p-3.5 rounded-xl bg-[#FAF9F6] border border-borderWarm space-y-1.5 text-xs">
          <div class="flex justify-between gap-2">
            <span class="text-[#6B7280]">预约单号</span>
            <span class="font-semibold text-[#1F2937] tabular-nums">{{ reassignContext.orderNo }}</span>
          </div>
          <div class="flex justify-between gap-2">
            <span class="text-[#6B7280]">服务时段</span>
            <span class="font-semibold text-brand tabular-nums">
              {{ reassignContext.appointmentDate }}
              {{ formatTimeRange(reassignContext.startTime, reassignContext.endTime) }}
            </span>
          </div>
          <div class="flex justify-between gap-2">
            <span class="text-[#6B7280]">宠物 / 原洗护师</span>
            <span class="text-[#374151]">
              {{ reassignContext.petName }} · 当前由
              <strong class="text-[#1F2937]">{{ reassignContext.currentGroomerNickname }}</strong> 负责
            </span>
          </div>
        </div>

        <n-form label-placement="top">
          <n-form-item label="选择目标洗护师（仅展示在职人员）" required>
            <n-select
              v-model:value="reassignForm.targetGroomerId"
              :options="reassignGroomerOptions"
              placeholder="请选择接手该订单的洗护师"
              filterable
            />
          </n-form-item>

          <n-form-item label="改派原因 / 交接备注（可选）">
            <n-input
              v-model:value="reassignForm.note"
              type="textarea"
              :rows="3"
              maxlength="255"
              show-count
              placeholder="例如：原洗护师临时请假，已沟通协调同资质洗护师按原时段接待"
            />
          </n-form-item>
        </n-form>

        <div class="flex items-start gap-2 text-xs text-[#6B7280] bg-brand-surface/40 border border-brand/20 rounded-xl p-3">
          <Scissors class="w-4 h-4 text-brand shrink-0 mt-0.5" />
          <span>
            提交时系统将自动校验目标洗护师当日排班、午休时段与防并发重叠；改派成功后将同步向宠物主及两位洗护师推送站内通知。
          </span>
        </div>
      </div>

      <template #footer>
        <div class="flex justify-end gap-2.5">
          <n-button :disabled="reassignSubmitting" @click="reassignModalOpen = false">取消</n-button>
          <n-button type="primary" :loading="reassignSubmitting" @click="handleSubmitReassign">
            确认改派
          </n-button>
        </div>
      </template>
    </n-modal>

    <!-- Cancel / Abort Request Audit Modal -->
    <n-modal
      v-model:show="auditModalOpen"
      preset="card"
      title="退单 / 初检中止审批"
      class="max-w-[94vw] sm:max-w-[580px]"
      :bordered="false"
      :mask-closable="false"
    >
      <div class="space-y-4">
        <!-- Order Context Summary -->
        <div
          v-if="auditDetail || auditFallbackSummary"
          class="p-3.5 rounded-xl bg-[#FAF9F6] border border-borderWarm grid grid-cols-2 gap-y-1.5 gap-x-4 text-xs"
        >
          <div>
            <span class="text-[#6B7280]">订单号：</span>
            <span class="font-semibold text-[#1F2937] tabular-nums">
              {{ auditDetail?.orderNo || auditFallbackSummary?.orderNo }}
            </span>
          </div>
          <div>
            <span class="text-[#6B7280]">宠物：</span>
            <span class="font-semibold text-[#1F2937]">
              {{ auditDetail?.petInfo?.name || auditFallbackSummary?.petName || '已删除宠物' }}
            </span>
          </div>
          <div>
            <span class="text-[#6B7280]">支付状态：</span>
            <n-tag
              size="tiny"
              round
              :bordered="false"
              :type="
                getEnumTagType(
                  PAY_STATUS_TAG_TYPES,
                  auditDetail?.payStatus || auditFallbackSummary?.payStatus
                )
              "
            >
              {{
                getEnumLabel(
                  PAY_STATUS_LABELS,
                  auditDetail?.payStatus || auditFallbackSummary?.payStatus
                )
              }}
            </n-tag>
          </div>
          <div>
            <span class="text-[#6B7280]">实付金额：</span>
            <span class="font-bold text-brand tabular-nums">
              ¥{{ formatAmount(auditDetail?.totalAmount ?? auditFallbackSummary?.totalAmount) }}
            </span>
          </div>
        </div>

        <!-- Applicant Cancel / Abort Reason -->
        <div class="p-3.5 rounded-xl bg-[#FFFBEB] border border-[#FDE68A] space-y-1">
          <div class="flex items-center gap-1.5 text-xs font-semibold text-[#B45309]">
            <AlertTriangle class="w-4 h-4 shrink-0" />
            <span>退单 / 中止申请原因</span>
          </div>
          <p class="text-sm text-[#78350F] m-0 leading-relaxed">
            {{ auditDetail?.cancelReason || auditFallbackSummary?.cancelReason || '申请人未填写具体原因' }}
          </p>
        </div>

        <!-- Checkup Findings (if pre-checkup exists) -->
        <div v-if="auditLoadingDetail" class="space-y-2">
          <n-skeleton height="68px" :sharp="false" class="rounded-xl" />
        </div>

        <div
          v-else-if="auditDetail?.checkup"
          class="p-3.5 rounded-xl bg-[#FEF1EE]/65 border border-[#F8C8BC] space-y-2.5"
        >
          <div class="flex items-center justify-between gap-2">
            <div class="flex items-center gap-1.5 text-xs font-semibold text-[#C94B2F]">
              <Stethoscope class="w-4 h-4 shrink-0" />
              <span>关联到店健康初检发现</span>
            </div>
            <n-tag
              size="tiny"
              round
              :bordered="false"
              :type="auditDetail.checkup.suitableForGrooming ? 'success' : 'error'"
            >
              {{ auditDetail.checkup.suitableForGrooming ? '适合洗护' : '初检判定不宜洗护' }}
            </n-tag>
          </div>

          <div class="flex flex-wrap gap-1.5">
            <n-tag
              size="tiny"
              round
              :bordered="false"
              :type="getEnumTagType(CHECKUP_SKIN_TAG_TYPES, auditDetail.checkup.skinStatus)"
            >
              皮肤：{{ getEnumLabel(CHECKUP_SKIN_LABELS, auditDetail.checkup.skinStatus) }}
            </n-tag>
            <n-tag
              size="tiny"
              round
              :bordered="false"
              :type="getEnumTagType(CHECKUP_EAR_TAG_TYPES, auditDetail.checkup.earStatus)"
            >
              耳道：{{ getEnumLabel(CHECKUP_EAR_LABELS, auditDetail.checkup.earStatus) }}
            </n-tag>
            <n-tag
              size="tiny"
              round
              :bordered="false"
              :type="getEnumTagType(CHECKUP_COAT_TAG_TYPES, auditDetail.checkup.coatStatus)"
            >
              毛发：{{ getEnumLabel(CHECKUP_COAT_LABELS, auditDetail.checkup.coatStatus) }}
            </n-tag>
            <n-tag
              size="tiny"
              round
              :bordered="false"
              :type="getEnumTagType(CHECKUP_MOOD_TAG_TYPES, auditDetail.checkup.moodStatus)"
            >
              情绪：{{ getEnumLabel(CHECKUP_MOOD_LABELS, auditDetail.checkup.moodStatus) }}
            </n-tag>
          </div>

          <p
            v-if="auditDetail.checkup.findings"
            class="text-xs text-[#7F1D1D] m-0 leading-relaxed"
          >
            {{ auditDetail.checkup.findings }}
          </p>

          <n-image-group
            v-if="auditDetail.checkup.photoUrls && auditDetail.checkup.photoUrls.length > 0"
          >
            <div class="flex flex-wrap gap-2 pt-1">
              <n-image
                v-for="(url, idx) in auditDetail.checkup.photoUrls"
                :key="`${url}-${idx}`"
                :src="url"
                width="64"
                height="64"
                object-fit="cover"
                class="rounded-lg overflow-hidden border border-[#F8C8BC]"
              />
            </div>
          </n-image-group>
        </div>

        <!-- In-Service Pre-Check Abort Rejection Notice -->
        <div
          v-if="isAuditInService"
          class="rounded-xl bg-[#FFFBEB] border border-[#F59E0B]/60 px-3.5 py-2.5 flex items-start gap-2 text-xs text-[#92400E] leading-relaxed"
        >
          <AlertCircle class="w-4 h-4 text-[#F59E0B] shrink-0 mt-0.5" />
          <span>
            当前订单处于服务中（初检中止申请）：批准后将取消订单并全额退款；<strong>驳回申请后将退回洗护师重新核验并修订健康初检单</strong>。
          </span>
        </div>

        <!-- Admin Decision Note -->
        <n-form label-placement="top">
          <n-form-item label="门店审批备注（将同步通知宠物主）">
            <n-input
              v-model:value="auditNote"
              type="textarea"
              :rows="3"
              maxlength="255"
              show-count
              placeholder="填写退款处理说明或驳回理由（可选，最多 255 字）"
            />
          </n-form-item>
        </n-form>
      </div>

      <template #footer>
        <div class="flex flex-wrap items-center justify-end gap-2.5">
          <n-button
            :disabled="auditSubmittingAction !== null"
            @click="auditModalOpen = false"
          >
            暂不处理
          </n-button>
          <n-button
            secondary
            type="error"
            :loading="auditSubmittingAction === 'reject'"
            :disabled="auditSubmittingAction === 'approve'"
            @click="handleAuditDecision(false)"
          >
            <template #icon>
              <XCircle class="w-4 h-4" />
            </template>
            驳回申请
          </n-button>
          <n-button
            type="primary"
            :loading="auditSubmittingAction === 'approve'"
            :disabled="auditSubmittingAction === 'reject'"
            @click="handleAuditDecision(true)"
          >
            <template #icon>
              <CheckCircle2 class="w-4 h-4" />
            </template>
            批准取消并全额退款
          </n-button>
        </div>
      </template>
    </n-modal>

    <!-- Admin Force Cancel & Refund Modal -->
    <n-modal
      v-model:show="forceCancelModalOpen"
      preset="card"
      title="管理员强制取消并退款"
      class="max-w-[94vw] sm:max-w-[540px]"
      :bordered="false"
      :mask-closable="false"
    >
      <div v-if="forceCancelContext" class="space-y-4">
        <div class="p-3.5 rounded-xl bg-[#FAF9F6] border border-borderWarm grid grid-cols-2 gap-y-1.5 gap-x-4 text-xs">
          <div>
            <span class="text-[#6B7280]">订单号：</span>
            <span class="font-semibold text-[#1F2937] tabular-nums">{{ forceCancelContext.orderNo }}</span>
          </div>
          <div>
            <span class="text-[#6B7280]">宠物：</span>
            <span class="font-semibold text-[#1F2937]">{{ forceCancelContext.petName }}</span>
          </div>
          <div class="flex items-center gap-1.5">
            <span class="text-[#6B7280]">当前状态：</span>
            <n-tag
              size="tiny"
              round
              :bordered="false"
              :type="getEnumTagType(APPOINTMENT_STATUS_TAG_TYPES, forceCancelContext.status)"
            >
              {{ getEnumLabel(APPOINTMENT_STATUS_LABELS, forceCancelContext.status) }}
            </n-tag>
          </div>
          <div>
            <span class="text-[#6B7280]">订单金额：</span>
            <span class="font-bold text-brand tabular-nums">
              ¥{{ formatAmount(forceCancelContext.totalAmount) }}
            </span>
          </div>
        </div>

        <n-alert type="error" title="高危兜底操作确认" class="rounded-xl">
          <div class="text-xs leading-relaxed">
            强制取消后本单将立即变更为「已取消」并释放对应排班库存；
            <template v-if="forceCancelContext.payStatus === 'PAID'">
              订单已支付，将同步触发全额原路模拟退款并发送站内通知给宠物主与洗护师。
            </template>
            <template v-else>
              未支付订单将直接关闭并通知相关方。
            </template>
          </div>
        </n-alert>

        <div>
          <div class="text-xs font-medium text-[#6B7280] mb-2">快捷原因模板（点击填入）：</div>
          <div class="flex flex-wrap gap-1.5">
            <button
              v-for="(tpl, idx) in FORCE_CANCEL_QUICK_REASONS"
              :key="idx"
              type="button"
              class="text-left text-xs px-2.5 py-1 rounded-lg bg-[#FAF9F6] hover:bg-brand-surface/60 text-[#4B5563] hover:text-brand border border-borderWarm transition-colors cursor-pointer"
              @click="forceCancelReason = tpl"
            >
              + {{ tpl.slice(0, 18) }}...
            </button>
          </div>
        </div>

        <n-form label-placement="top">
          <n-form-item label="强制取消原因（必填，将同步留痕并通知相关方）" required>
            <n-input
              v-model:value="forceCancelReason"
              type="textarea"
              :rows="3"
              maxlength="255"
              show-count
              placeholder="请详细说明管理员兜底强制取消的原因..."
            />
          </n-form-item>
        </n-form>
      </div>

      <template #footer>
        <div class="flex justify-end gap-2.5">
          <n-button :disabled="forceCancelSubmitting" @click="forceCancelModalOpen = false">
            取消
          </n-button>
          <n-button
            type="error"
            :disabled="!forceCancelReason.trim()"
            :loading="forceCancelSubmitting"
            @click="handleSubmitForceCancel"
          >
            <template #icon>
              <XCircle class="w-4 h-4" />
            </template>
            确认强制取消并退款
          </n-button>
        </div>
      </template>
    </n-modal>
  </div>
</template>
