<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import dayjs from 'dayjs'
import { useDialog, useMessage, type FormInst, type FormRules } from 'naive-ui'
import {
  AlertTriangle,
  ArrowLeft,
  BellRing,
  Building2,
  Calendar,
  CalendarClock,
  Cat,
  CheckCircle2,
  ClipboardList,
  Dog,
  Pencil,
  Pill,
  Plus,
  Scale,
  ShieldAlert,
  ShieldCheck,
  Sparkles,
  Stethoscope,
  Trash2
} from 'lucide-vue-next'
import {
  addPetAlertTagApi,
  deletePetAlertTagApi,
  getPetDetailApi,
  updatePetApi
} from '@/api/pet'
import {
  createHealthRecordApi,
  deleteHealthRecordApi,
  getHealthTimelineApi,
  getWeightTrendApi,
  listActiveReminderRulesApi,
  listMyRemindersApi,
  updateHealthRecordApi,
  updateReminderStatusApi
} from '@/api/health'
import { useAuthStore } from '@/stores/auth'
import { useBookingStore } from '@/stores/booking'
import { useNotificationStore } from '@/stores/notification'
import {
  ALERT_SEVERITY_LABELS,
  COAT_TYPE_LABELS,
  HEALTH_RECORD_TYPE_LABELS,
  HEALTH_RECORD_TYPE_TAG_TYPES,
  PET_GENDER_LABELS,
  PET_SIZE_LABELS,
  PET_SIZE_SHORT_LABELS,
  PET_SPECIES_LABELS,
  REMINDER_STATUS_LABELS,
  REMINDER_STATUS_TAG_TYPES,
  USER_ROLE_LABELS,
  getEnumLabel,
  getEnumTagType,
  type AlertSeverity,
  type CoatType,
  type HealthRecordType,
  type PetGender,
  type PetSizeLevel,
  type PetSpecies
} from '@/types/enums'
import type {
  HealthRecord,
  HealthRecordPayload,
  HealthReminder,
  Pet,
  PetSavePayload,
  ReminderRule,
  WeightTrend
} from '@/types/models'
import PetAlertBadges, { type AlertBadgeItem } from '@/components/PetAlertBadges.vue'
import WeightTrendChart from '@/components/WeightTrendChart.vue'
import ImageUploader from '@/components/ImageUploader.vue'

interface PresetAlertTag {
  name: string
  defaultSeverity: AlertSeverity
  hint: string
}

const PRESET_ALERT_TAGS: PresetAlertTag[] = [
  { name: '皮肤敏感', defaultSeverity: 'MEDIUM', hint: '请使用温和低敏浴液，水温不宜过高' },
  { name: '耳道易发炎', defaultSeverity: 'MEDIUM', hint: '洗浴时注意耳道防水并轻柔擦干' },
  { name: '吹风应激', defaultSeverity: 'MEDIUM', hint: '建议低档柔风逐步适应，避免直吹面部' },
  { name: '禁剪指甲', defaultSeverity: 'LOW', hint: '抗拒剪甲或血线较长，请勿修剪指甲' },
  { name: '有攻击倾向', defaultSeverity: 'HIGH', hint: '操作前请做好防护措施并由经验洗护师接待' },
  { name: '心脏病史', defaultSeverity: 'HIGH', hint: '严禁剧烈应激与高温烘干，异常立即中止' },
  { name: '沐浴露过敏', defaultSeverity: 'HIGH', hint: '对常规香波易过敏，需使用自带或专用药浴' }
]

const TIMELINE_FILTERS: Array<{ value: 'ALL' | HealthRecordType; label: string }> = [
  { value: 'ALL', label: '全部记录' },
  { value: 'VACCINE', label: '疫苗接种' },
  { value: 'DEWORM_INTERNAL', label: '体内驱虫' },
  { value: 'DEWORM_EXTERNAL', label: '体外驱虫' },
  { value: 'CHECKUP', label: '体检就诊' },
  { value: 'WEIGHT', label: '体重记录' },
  { value: 'GROOMING_CHECK', label: '洗护初检' }
]

const MANUAL_RECORD_TYPE_OPTIONS: Array<{ value: Exclude<HealthRecordType, 'GROOMING_CHECK'>; label: string }> = [
  { value: 'VACCINE', label: '疫苗接种' },
  { value: 'DEWORM_INTERNAL', label: '体内驱虫' },
  { value: 'DEWORM_EXTERNAL', label: '体外驱虫' },
  { value: 'CHECKUP', label: '体检就诊' },
  { value: 'WEIGHT', label: '体重记录' }
]

const REMINDER_ELIGIBLE_TYPES = new Set<HealthRecordType>([
  'VACCINE',
  'DEWORM_INTERNAL',
  'DEWORM_EXTERNAL',
  'CHECKUP'
])

const route = useRoute()
const router = useRouter()
const message = useMessage()
const dialog = useDialog()
const authStore = useAuthStore()
const bookingStore = useBookingStore()
const notificationStore = useNotificationStore()

const petId = computed<number>(() => Number(route.params.id))
const isOwner = computed<boolean>(() => authStore.role === 'OWNER')
const canManagePet = computed<boolean>(() => authStore.hasRole('OWNER', 'ADMIN'))

const loadingPet = ref<boolean>(true)
const pet = ref<Pet | null>(null)
const weightTrend = ref<WeightTrend | null>(null)
const reminderRules = ref<ReminderRule[]>([])
const reminders = ref<HealthReminder[]>([])
const loadingReminders = ref<boolean>(false)

const activeTab = ref<string>('overview')

// Health Timeline state
const timelineLoading = ref<boolean>(false)
const timelineType = ref<'ALL' | HealthRecordType>('ALL')
const timelinePage = ref<number>(1)
const timelineSize = ref<number>(10)
const timelineTotal = ref<number>(0)
const allRecordsCount = ref<number>(0)
const timelineRecords = ref<HealthRecord[]>([])

// Alert Tag Modal state
const alertModalOpen = ref<boolean>(false)
const alertSaving = ref<boolean>(false)
const alertFormRef = ref<FormInst | null>(null)
const alertForm = reactive<{
  tagName: string
  severity: AlertSeverity
  description: string
}>({
  tagName: '',
  severity: 'MEDIUM',
  description: ''
})

const alertFormRules: FormRules = {
  tagName: [
    { required: true, message: '请输入或选择禁忌标签名称', trigger: ['blur', 'input'] },
    { max: 50, message: '标签名称不能超过 50 字', trigger: ['blur', 'input'] }
  ],
  severity: [{ required: true, message: '请选择风险等级', trigger: 'change' }]
}

// Edit Pet Modal state
const petModalOpen = ref<boolean>(false)
const petSaving = ref<boolean>(false)
const suppressAutoSize = ref<boolean>(false)
const petFormRef = ref<FormInst | null>(null)
const petAvatarFiles = ref<string[]>([])
const petForm = reactive<{
  name: string
  species: PetSpecies
  breed: string
  gender: PetGender
  birthday: string | null
  weightKg: number | null
  sizeLevel: PetSizeLevel
  coatType: CoatType
  neutered: boolean
  microchipNo: string
  remark: string
}>({
  name: '',
  species: 'DOG',
  breed: '',
  gender: 'UNKNOWN',
  birthday: null,
  weightKg: 5,
  sizeLevel: 'SMALL',
  coatType: 'SHORT',
  neutered: false,
  microchipNo: '',
  remark: ''
})

const petFormRules: FormRules = {
  name: [{ required: true, message: '请填写宠物昵称', trigger: ['blur', 'input'] }],
  species: [{ required: true, message: '请选择物种', trigger: 'change' }],
  breed: [{ required: true, message: '请填写品种', trigger: ['blur', 'input'] }],
  weightKg: [
    {
      required: true,
      type: 'number',
      min: 0.1,
      max: 120,
      message: '请填写有效体重（0.1 ~ 120 kg）',
      trigger: ['blur', 'change']
    }
  ],
  sizeLevel: [{ required: true, message: '请选择体型等级', trigger: 'change' }],
  coatType: [{ required: true, message: '请选择毛发长度', trigger: 'change' }]
}

watch(
  () => petForm.weightKg,
  (val) => {
    if (suppressAutoSize.value) return
    if (typeof val === 'number' && !Number.isNaN(val) && val > 0) {
      petForm.sizeLevel = val <= 10 ? 'SMALL' : val <= 25 ? 'MEDIUM' : 'LARGE'
    }
  }
)

// Add / Edit Health Record Modal state
const recordModalOpen = ref<boolean>(false)
const recordSaving = ref<boolean>(false)
const editingRecordId = ref<number | null>(null)
const manualDueDateTouched = ref<boolean>(false)
const lastAutoRuleTitle = ref<string>('')
const recordFormRef = ref<FormInst | null>(null)
const recordForm = reactive<{
  recordType: HealthRecordType
  ruleId: number | null
  title: string
  recordDate: string | null
  nextDueDate: string | null
  institution: string
  productOrDrug: string
  weightKg: number | null
  isAbnormal: boolean
  details: string
  attachmentUrls: string[]
}>({
  recordType: 'VACCINE',
  ruleId: null,
  title: '',
  recordDate: dayjs().format('YYYY-MM-DD'),
  nextDueDate: null,
  institution: '',
  productOrDrug: '',
  weightKg: null,
  isAbnormal: false,
  details: '',
  attachmentUrls: []
})

const recordFormRules: FormRules = {
  recordType: [{ required: true, message: '请选择记录类型', trigger: 'change' }],
  title: [
    { required: true, message: '请填写记录标题', trigger: ['blur', 'input'] },
    { max: 100, message: '记录标题不能超过 100 字', trigger: ['blur', 'input'] }
  ],
  recordDate: [{ required: true, message: '请选择执行或检查日期', trigger: ['blur', 'change'] }]
}

const isReminderEligibleType = computed<boolean>(() =>
  REMINDER_ELIGIBLE_TYPES.has(recordForm.recordType)
)

const matchedReminderRules = computed<ReminderRule[]>(() =>
  reminderRules.value.filter((r) => r.recordType === recordForm.recordType && r.enabled === 1)
)

const ruleSelectOptions = computed(() =>
  matchedReminderRules.value.map((r) => ({
    label: `${r.itemName}（建议每 ${r.intervalDays} 天，提前 ${r.advanceDays} 天提醒）`,
    value: r.id
  }))
)

const selectedRuleObj = computed<ReminderRule | null>(() => {
  if (!recordForm.ruleId) return null
  return reminderRules.value.find((r) => r.id === recordForm.ruleId) ?? null
})

const suppressAutoRuleRecalc = ref<boolean>(false)

watch(
  () => recordForm.recordType,
  (nextType) => {
    if (suppressAutoRuleRecalc.value) return
    if (!REMINDER_ELIGIBLE_TYPES.has(nextType)) {
      recordForm.ruleId = null
      recordForm.nextDueDate = null
    } else if (recordForm.ruleId) {
      const currentRule = reminderRules.value.find((r) => r.id === recordForm.ruleId)
      if (!currentRule || currentRule.recordType !== nextType) {
        recordForm.ruleId = null
      }
    }
  }
)

watch(
  () => recordForm.ruleId,
  (nextRuleId) => {
    if (suppressAutoRuleRecalc.value || !nextRuleId) return
    const rule = reminderRules.value.find((r) => r.id === nextRuleId)
    if (!rule) return
    if (!recordForm.title.trim() || recordForm.title.trim() === lastAutoRuleTitle.value) {
      recordForm.title = rule.itemName
      lastAutoRuleTitle.value = rule.itemName
    }
    if (recordForm.recordDate && rule.intervalDays > 0) {
      recordForm.nextDueDate = dayjs(recordForm.recordDate)
        .add(rule.intervalDays, 'day')
        .format('YYYY-MM-DD')
      manualDueDateTouched.value = false
    }
  }
)

watch(
  () => recordForm.recordDate,
  (nextDate) => {
    if (suppressAutoRuleRecalc.value || !nextDate || !recordForm.ruleId || manualDueDateTouched.value) return
    const rule = reminderRules.value.find((r) => r.id === recordForm.ruleId)
    if (rule && rule.intervalDays > 0) {
      recordForm.nextDueDate = dayjs(nextDate)
        .add(rule.intervalDays, 'day')
        .format('YYYY-MM-DD')
    }
  }
)

const urgentReminders = computed<HealthReminder[]>(() =>
  reminders.value.filter((r) => r.status === 'OVERDUE' || r.status === 'DUE_SOON')
)

const sortedReminders = computed<HealthReminder[]>(() => {
  const rank: Record<string, number> = {
    OVERDUE: 1,
    DUE_SOON: 2,
    UPCOMING: 3,
    DONE: 4,
    IGNORED: 5
  }
  return [...reminders.value].sort((a, b) => {
    const diff = (rank[a.status] ?? 9) - (rank[b.status] ?? 9)
    if (diff !== 0) return diff
    return a.dueDate.localeCompare(b.dueDate)
  })
})

const currentDisplayWeight = computed<string>(() => {
  const w = weightTrend.value?.latestWeightKg ?? pet.value?.weightKg
  if (w === null || w === undefined || Number.isNaN(Number(w))) return '--'
  return Number(w).toFixed(1)
})

const pendingReminderMetricCount = computed<number>(() => {
  if (isOwner.value) {
    return urgentReminders.value.length
  }
  return pet.value?.pendingReminderCount ?? 0
})

function formatPetAge(birthday: string | null): string {
  if (!birthday) return '未填写生日'
  const birth = dayjs(birthday)
  if (!birth.isValid() || birth.isAfter(dayjs())) return '未填写生日'
  const totalMonths = dayjs().diff(birth, 'month')
  if (totalMonths < 1) {
    const days = Math.max(1, dayjs().diff(birth, 'day'))
    return `${days} 天`
  }
  const years = Math.floor(totalMonths / 12)
  const months = totalMonths % 12
  if (years === 0) return `${months} 个月`
  if (months === 0) return `${years} 岁`
  return `${years} 岁 ${months} 个月`
}

function formatDueCountdown(reminder: HealthReminder): string {
  if (reminder.status === 'DONE') return '已完成登记'
  if (reminder.status === 'IGNORED') return '已标记忽略'
  if (reminder.daysUntilDue < 0) {
    return `已逾期 ${Math.abs(reminder.daysUntilDue)} 天`
  }
  if (reminder.daysUntilDue === 0) {
    return '今日到期'
  }
  return `还有 ${reminder.daysUntilDue} 天到期`
}

function canEditOrDeleteRecord(record: HealthRecord): boolean {
  if (!canManagePet.value) return false
  if (authStore.role === 'OWNER' && record.readonlyForOwner) {
    return false
  }
  return true
}

function handleBack(): void {
  if (isOwner.value) {
    router.push('/pets')
  } else {
    router.back()
  }
}

function handleQuickBook(): void {
  if (!pet.value) return
  bookingStore.reset()
  bookingStore.setInitialSelection({ petId: pet.value.id })
  router.push('/booking')
}

async function fetchTimeline(): Promise<void> {
  if (!petId.value || Number.isNaN(petId.value)) return
  timelineLoading.value = true
  try {
    const res = await getHealthTimelineApi(petId.value, {
      recordType: timelineType.value === 'ALL' ? undefined : timelineType.value,
      page: timelinePage.value,
      size: timelineSize.value
    })
    timelineRecords.value = res.records
    timelineTotal.value = res.total
    if (timelineType.value === 'ALL') {
      allRecordsCount.value = res.total
    }
  } catch {
    // Handled by interceptor
  } finally {
    timelineLoading.value = false
  }
}

async function fetchReminders(): Promise<void> {
  if (!isOwner.value || !petId.value || Number.isNaN(petId.value)) {
    reminders.value = []
    return
  }
  loadingReminders.value = true
  try {
    reminders.value = await listMyRemindersApi({ petId: petId.value })
  } catch {
    reminders.value = []
  } finally {
    loadingReminders.value = false
  }
}

async function fetchWeightTrend(): Promise<void> {
  if (!petId.value || Number.isNaN(petId.value)) return
  try {
    weightTrend.value = await getWeightTrendApi(petId.value)
  } catch {
    weightTrend.value = null
  }
}

async function loadAllData(): Promise<void> {
  if (!petId.value || Number.isNaN(petId.value)) return
  loadingPet.value = true
  try {
    const [petData, trendData, timelineData] = await Promise.all([
      getPetDetailApi(petId.value),
      getWeightTrendApi(petId.value).catch(() => null),
      getHealthTimelineApi(petId.value, {
        recordType: timelineType.value === 'ALL' ? undefined : timelineType.value,
        page: timelinePage.value,
        size: timelineSize.value
      })
    ])
    pet.value = petData
    weightTrend.value = trendData
    timelineRecords.value = timelineData.records
    timelineTotal.value = timelineData.total
    if (timelineType.value === 'ALL') {
      allRecordsCount.value = timelineData.total
    } else {
      getHealthTimelineApi(petId.value, { page: 1, size: 1 })
        .then((res) => {
          allRecordsCount.value = res.total
        })
        .catch(() => {})
    }

    const rulesPromise = listActiveReminderRulesApi(petData.species)
      .then((list) => {
        reminderRules.value = list
      })
      .catch(() => {
        reminderRules.value = []
      })

    const remindersPromise = isOwner.value ? fetchReminders() : Promise.resolve()
    await Promise.all([rulesPromise, remindersPromise])
  } catch {
    pet.value = null
  } finally {
    loadingPet.value = false
  }
}

async function reloadAfterHealthMutation(): Promise<void> {
  if (!petId.value || Number.isNaN(petId.value)) return
  await Promise.all([
    getPetDetailApi(petId.value)
      .then((p) => {
        pet.value = p
      })
      .catch(() => {}),
    fetchWeightTrend(),
    fetchTimeline(),
    isOwner.value ? fetchReminders() : Promise.resolve(),
    notificationStore.refreshUnread()
  ])
  if (timelineType.value !== 'ALL') {
    getHealthTimelineApi(petId.value, { page: 1, size: 1 })
      .then((res) => {
        allRecordsCount.value = res.total
      })
      .catch(() => {})
  }
}

function handleTimelineFilterChange(type: 'ALL' | HealthRecordType): void {
  timelineType.value = type
  timelinePage.value = 1
  fetchTimeline()
}

function handleTimelinePageChange(page: number): void {
  timelinePage.value = page
  fetchTimeline()
}

// Alert Tag Actions
function openAddAlertModal(): void {
  alertForm.tagName = ''
  alertForm.severity = 'MEDIUM'
  alertForm.description = ''
  alertModalOpen.value = true
}

function applyPresetTag(preset: PresetAlertTag): void {
  alertForm.tagName = preset.name
  alertForm.severity = preset.defaultSeverity
  if (!alertForm.description.trim()) {
    alertForm.description = preset.hint
  }
}

async function handleSaveAlertTag(): Promise<void> {
  if (!pet.value) return
  try {
    await alertFormRef.value?.validate()
  } catch {
    return
  }

  alertSaving.value = true
  try {
    await addPetAlertTagApi(pet.value.id, {
      tagName: alertForm.tagName.trim(),
      severity: alertForm.severity,
      description: alertForm.description.trim() || null
    })
    message.success('洗护禁忌标签已添加，将在预约与门店初检置顶提醒')
    alertModalOpen.value = false
    pet.value = await getPetDetailApi(pet.value.id)
  } catch {
    // Handled by interceptor
  } finally {
    alertSaving.value = false
  }
}

function handleRemoveAlertTag(tag: AlertBadgeItem): void {
  if (!pet.value || !tag.id) return
  const targetTagId = tag.id
  const currentPetId = pet.value.id
  dialog.warning({
    title: '移除禁忌标签',
    content: `确定要移除「${tag.tagName}」标签吗？移除后新预约将不再提示该项禁忌。`,
    positiveText: '确认移除',
    negativeText: '取消',
    positiveButtonProps: { type: 'error' },
    onPositiveClick: async () => {
      try {
        await deletePetAlertTagApi(currentPetId, targetTagId)
        message.success('已移除禁忌标签')
        pet.value = await getPetDetailApi(currentPetId)
      } catch {
        // Handled by interceptor
      }
    }
  })
}

// Edit Pet Modal Actions
function openEditPetModal(): void {
  if (!pet.value) return
  suppressAutoSize.value = true
  petAvatarFiles.value = pet.value.avatarUrl ? [pet.value.avatarUrl] : []
  petForm.name = pet.value.name
  petForm.species = pet.value.species
  petForm.breed = pet.value.breed
  petForm.gender =
    pet.value.gender === 'MALE' || pet.value.gender === 'FEMALE' || pet.value.gender === 'UNKNOWN'
      ? pet.value.gender
      : 'UNKNOWN'
  petForm.birthday = pet.value.birthday || null
  petForm.weightKg = Number(pet.value.weightKg)
  petForm.sizeLevel = pet.value.sizeLevel
  petForm.coatType = pet.value.coatType
  petForm.neutered = pet.value.neutered === 1
  petForm.microchipNo = pet.value.microchipNo || ''
  petForm.remark = pet.value.remark || ''
  petModalOpen.value = true
  setTimeout(() => {
    suppressAutoSize.value = false
  }, 0)
}

async function handleSavePetInfo(): Promise<void> {
  if (!pet.value) return
  try {
    await petFormRef.value?.validate()
  } catch {
    return
  }
  if (petForm.weightKg === null || petForm.weightKg < 0.1) return

  const payload: PetSavePayload = {
    name: petForm.name.trim(),
    species: petForm.species,
    breed: petForm.breed.trim(),
    gender: petForm.gender,
    birthday: petForm.birthday || null,
    weightKg: Number(petForm.weightKg.toFixed(2)),
    sizeLevel: petForm.sizeLevel,
    coatType: petForm.coatType,
    neutered: petForm.neutered ? 1 : 0,
    microchipNo: petForm.microchipNo.trim() || null,
    avatarUrl: petAvatarFiles.value[0] || null,
    remark: petForm.remark.trim() || null
  }

  petSaving.value = true
  try {
    const updated = await updatePetApi(pet.value.id, payload)
    pet.value = updated
    message.success('宠物基础信息已更新')
    petModalOpen.value = false
    await Promise.all([
      fetchWeightTrend(),
      fetchTimeline(),
      listActiveReminderRulesApi(updated.species)
        .then((list) => {
          reminderRules.value = list
        })
        .catch(() => {})
    ])
    if (timelineType.value !== 'ALL') {
      getHealthTimelineApi(updated.id, { page: 1, size: 1 })
        .then((res) => {
          allRecordsCount.value = res.total
        })
        .catch(() => {})
    }
  } catch {
    // Handled by interceptor
  } finally {
    petSaving.value = false
  }
}

// Health Record Modal Actions
function openCreateRecordModal(preset?: {
  recordType?: HealthRecordType
  ruleId?: number | null
  title?: string
}): void {
  editingRecordId.value = null
  manualDueDateTouched.value = false
  lastAutoRuleTitle.value = ''

  const targetType: HealthRecordType =
    preset?.recordType && preset.recordType !== 'GROOMING_CHECK'
      ? preset.recordType
      : 'VACCINE'
  const today = dayjs().format('YYYY-MM-DD')

  recordForm.recordType = targetType
  recordForm.ruleId = null
  recordForm.title = preset?.title || (targetType === 'WEIGHT' ? '日常称重记录' : '')
  recordForm.recordDate = today
  recordForm.nextDueDate = null
  recordForm.institution = ''
  recordForm.productOrDrug = ''
  recordForm.weightKg = targetType === 'WEIGHT' && pet.value ? Number(pet.value.weightKg) : null
  recordForm.isAbnormal = false
  recordForm.details = ''
  recordForm.attachmentUrls = []

  if (preset?.ruleId && REMINDER_ELIGIBLE_TYPES.has(targetType)) {
    const matchedRule = reminderRules.value.find((r) => r.id === preset.ruleId)
    if (matchedRule) {
      recordForm.ruleId = matchedRule.id
      if (!recordForm.title.trim()) {
        recordForm.title = matchedRule.itemName
      }
      lastAutoRuleTitle.value = matchedRule.itemName
      recordForm.nextDueDate = dayjs(today)
        .add(matchedRule.intervalDays, 'day')
        .format('YYYY-MM-DD')
    }
  }

  recordModalOpen.value = true
}

function openEditRecordModal(record: HealthRecord): void {
  editingRecordId.value = record.id
  manualDueDateTouched.value = true
  suppressAutoRuleRecalc.value = true
  const matchedRule = record.ruleId
    ? reminderRules.value.find((r) => r.id === record.ruleId)
    : null
  lastAutoRuleTitle.value = matchedRule?.itemName ?? ''

  recordForm.recordType = record.recordType
  recordForm.ruleId = record.ruleId ?? null
  recordForm.title = record.title
  recordForm.recordDate = record.recordDate
  recordForm.nextDueDate = record.nextDueDate || null
  recordForm.institution = record.institution || ''
  recordForm.productOrDrug = record.productOrDrug || ''
  recordForm.weightKg = record.weightKg !== null ? Number(record.weightKg) : null
  recordForm.isAbnormal = record.isAbnormal === 1
  recordForm.details = record.details || ''
  recordForm.attachmentUrls = [...(record.attachmentUrls ?? [])]
  recordModalOpen.value = true
  nextTick(() => {
    suppressAutoRuleRecalc.value = false
  })
}

function handleNextDueDateManualChange(val: string | null): void {
  const nextVal = val || null
  recordForm.nextDueDate = nextVal
  manualDueDateTouched.value = true
  if (!nextVal) {
    recordForm.ruleId = null
  }
}

async function handleSaveHealthRecord(): Promise<void> {
  if (!pet.value) return
  try {
    await recordFormRef.value?.validate()
  } catch {
    return
  }

  if (!recordForm.recordDate) {
    message.warning('请选择记录执行日期')
    return
  }
  if (recordForm.recordType === 'WEIGHT' && (recordForm.weightKg === null || recordForm.weightKg < 0.1)) {
    message.warning('录入体重记录时必须填写有效体重数值（0.1 ~ 120 kg）')
    return
  }
  if (
    recordForm.nextDueDate &&
    dayjs(recordForm.nextDueDate).isBefore(dayjs(recordForm.recordDate), 'day')
  ) {
    message.warning('下次到期日期不能早于记录执行日期')
    return
  }

  const payload: HealthRecordPayload = {
    recordType: recordForm.recordType,
    title: recordForm.title.trim(),
    recordDate: recordForm.recordDate,
    nextDueDate: isReminderEligibleType.value ? recordForm.nextDueDate || null : null,
    ruleId: isReminderEligibleType.value ? recordForm.ruleId : null,
    institution: recordForm.institution.trim() || null,
    productOrDrug: recordForm.productOrDrug.trim() || null,
    weightKg:
      recordForm.weightKg !== null && !Number.isNaN(recordForm.weightKg)
        ? Number(recordForm.weightKg.toFixed(2))
        : null,
    isAbnormal: recordForm.isAbnormal ? 1 : 0,
    details: recordForm.details.trim() || null,
    attachmentUrls: recordForm.attachmentUrls
  }

  recordSaving.value = true
  try {
    if (editingRecordId.value !== null) {
      await updateHealthRecordApi(pet.value.id, editingRecordId.value, payload)
      message.success('健康记录已更新')
    } else {
      await createHealthRecordApi(pet.value.id, payload)
      message.success('健康记录已保存，相关体重与提醒已同步更新')
    }
    recordModalOpen.value = false
    await reloadAfterHealthMutation()
  } catch {
    // Handled by interceptor
  } finally {
    recordSaving.value = false
  }
}

function handleDeleteHealthRecord(record: HealthRecord): void {
  if (!pet.value) return
  const currentPetId = pet.value.id
  dialog.warning({
    title: '删除健康记录',
    content: `确定要删除「${record.title}」（${record.recordDate}）吗？此操作不可撤销。`,
    positiveText: '确认删除',
    negativeText: '取消',
    positiveButtonProps: { type: 'error' },
    onPositiveClick: async () => {
      try {
        await deleteHealthRecordApi(currentPetId, record.id)
        message.success('已删除该健康记录')
        await reloadAfterHealthMutation()
      } catch {
        // Handled by interceptor
      }
    }
  })
}

function stripPetPrefixFromReminderTitle(rawTitle: string): string {
  const trimmed = rawTitle.trim()
  const petName = pet.value?.name?.trim()
  if (!petName) return trimmed
  const prefix = `${petName} - `
  let result = trimmed
  while (result.startsWith(prefix)) {
    result = result.slice(prefix.length).trim()
  }
  return result || trimmed
}

function handleRecordFromReminder(reminder: HealthReminder): void {
  const matchedRule = reminder.ruleId
    ? reminderRules.value.find((r) => r.id === reminder.ruleId)
    : null
  openCreateRecordModal({
    recordType: reminder.recordType,
    ruleId: reminder.ruleId,
    title: matchedRule?.itemName || stripPetPrefixFromReminderTitle(reminder.title)
  })
}

async function handleIgnoreReminder(reminder: HealthReminder): Promise<void> {
  try {
    await updateReminderStatusApi(reminder.id, 'IGNORED')
    message.success('已标记忽略该提醒')
    await Promise.all([
      fetchReminders(),
      pet.value
        ? getPetDetailApi(pet.value.id).then((p) => {
            pet.value = p
          })
        : Promise.resolve(),
      notificationStore.refreshUnread()
    ])
  } catch {
    // Handled by interceptor
  }
}

function disableFutureDates(ts: number): boolean {
  return ts > Date.now()
}

function applyRouteTabQuery(): void {
  const qTab = route.query.tab
  if (typeof qTab === 'string' && ['overview', 'timeline', 'reminders'].includes(qTab)) {
    activeTab.value = qTab
  }
}

watch(
  () => route.params.id,
  () => {
    timelinePage.value = 1
    timelineType.value = 'ALL'
    applyRouteTabQuery()
    loadAllData()
  }
)

onMounted(() => {
  applyRouteTabQuery()
  loadAllData()
})
</script>

<template>
  <div class="space-y-6">
    <!-- Top Back Bar -->
    <div class="flex flex-wrap items-center justify-between gap-3">
      <button
        type="button"
        class="inline-flex items-center gap-1.5 text-sm font-medium text-[#4B5563] hover:text-brand transition-colors bg-transparent border-0 p-0 cursor-pointer"
        @click="handleBack"
      >
        <ArrowLeft class="w-4 h-4" />
        <span>{{ isOwner ? '返回我的爱宠' : '返回上一页' }}</span>
      </button>

      <div v-if="pet && isOwner" class="flex items-center gap-2">
        <n-button size="small" secondary @click="router.push('/reminders')">
          <template #icon>
            <BellRing class="w-3.5 h-3.5" />
          </template>
          全部提醒中心
        </n-button>
      </div>
    </div>

    <!-- Loading Skeleton -->
    <div v-if="loadingPet" class="bg-white rounded-2xl border border-borderWarm p-6 space-y-4">
      <div class="flex items-center gap-4">
        <n-skeleton width="80px" height="80px" :sharp="false" class="rounded-2xl" />
        <div class="flex-1 space-y-2">
          <n-skeleton text width="32%" />
          <n-skeleton text width="56%" />
          <n-skeleton text width="42%" />
        </div>
      </div>
      <n-skeleton height="52px" :sharp="false" class="rounded-xl" />
    </div>

    <!-- Not Found -->
    <div
      v-else-if="!pet"
      class="bg-white rounded-2xl border border-borderWarm p-12 text-center"
    >
      <n-empty description="未找到该宠物健康档案或无权访问">
        <template #extra>
          <n-button type="primary" @click="handleBack">返回</n-button>
        </template>
      </n-empty>
    </div>

    <template v-else>
      <!-- Pet Passport Hero Card -->
      <section class="bg-white rounded-2xl border border-borderWarm shadow-soft overflow-hidden">
        <div
          class="p-5 sm:p-6 border-b border-borderWarm"
          :class="
            pet.species === 'DOG'
              ? 'bg-gradient-to-r from-[#EBF7F5]/75 via-white to-white'
              : 'bg-gradient-to-r from-[#FEF4EC]/80 via-white to-white'
          "
        >
          <div class="flex flex-col lg:flex-row lg:items-start justify-between gap-5">
            <!-- Left Identity -->
            <div class="flex flex-col sm:flex-row sm:items-start gap-4 min-w-0 flex-1">
              <div
                v-if="pet.avatarUrl"
                class="w-20 h-20 rounded-2xl overflow-hidden border-2 border-white shadow-sm shrink-0 bg-[#FAF9F6]"
              >
                <img :src="pet.avatarUrl" :alt="pet.name" class="w-full h-full object-cover" />
              </div>
              <div
                v-else
                class="w-20 h-20 rounded-2xl border-2 border-white shadow-sm shrink-0 flex flex-col items-center justify-center"
                :class="
                  pet.species === 'DOG'
                    ? 'bg-brand-surface text-brand'
                    : 'bg-apricot-surface text-[#D97706]'
                "
              >
                <Dog v-if="pet.species === 'DOG'" class="w-7 h-7" />
                <Cat v-else class="w-7 h-7" />
                <span class="text-xs font-bold mt-1">{{ pet.name.slice(0, 1) }}</span>
              </div>

              <div class="min-w-0 flex-1">
                <div class="flex flex-wrap items-center gap-2">
                  <h1 class="text-xl sm:text-2xl font-bold text-[#1F2937] m-0">
                    {{ pet.name }}
                  </h1>
                  <n-tag
                    size="small"
                    round
                    :bordered="false"
                    :type="pet.species === 'DOG' ? 'success' : 'warning'"
                  >
                    {{ getEnumLabel(PET_SPECIES_LABELS, pet.species) }}
                  </n-tag>
                  <n-tag size="small" round :bordered="false">
                    {{ pet.breed }}
                  </n-tag>
                  <n-tag size="small" round :bordered="false" type="info">
                    {{ getEnumLabel(PET_GENDER_LABELS, pet.gender) }}
                  </n-tag>
                  <span
                    v-if="!isOwner && pet.ownerNickname"
                    class="text-xs text-[#6B7280] bg-[#FAF9F6] px-2.5 py-0.5 rounded-full border border-borderWarm"
                  >
                    宠主：{{ pet.ownerNickname }}
                  </span>
                </div>

                <!-- Attributes Strip -->
                <div class="mt-3 flex flex-wrap items-center gap-x-4 gap-y-2 text-xs sm:text-sm text-[#4B5563]">
                  <span class="tabular-nums">
                    年龄：<strong class="text-[#1F2937]">{{ formatPetAge(pet.birthday) }}</strong>
                    <span v-if="pet.birthday" class="text-[#9CA3AF] ml-1">({{ pet.birthday }})</span>
                  </span>
                  <span class="tabular-nums">
                    体重：<strong class="text-[#1F2937]">{{ currentDisplayWeight }} kg</strong>
                  </span>
                  <span>
                    规格：<strong class="text-[#1F2937]"
                      >{{ getEnumLabel(PET_SIZE_SHORT_LABELS, pet.sizeLevel) }} ·
                      {{ getEnumLabel(COAT_TYPE_LABELS, pet.coatType) }}</strong
                    >
                  </span>
                  <span>
                    绝育：<strong class="text-[#1F2937]">{{ pet.neutered === 1 ? '已绝育' : '未绝育' }}</strong>
                  </span>
                  <span v-if="pet.microchipNo" class="tabular-nums">
                    芯片号：<strong class="text-[#1F2937]">{{ pet.microchipNo }}</strong>
                  </span>
                </div>

                <p
                  v-if="pet.remark"
                  class="mt-3 mb-0 text-xs sm:text-sm text-[#4B5563] bg-white/80 border border-borderWarm/80 rounded-xl px-3.5 py-2 leading-relaxed"
                >
                  <span class="font-medium text-[#374151]">日常备注：</span>{{ pet.remark }}
                </p>
              </div>
            </div>

            <!-- Right Actions -->
            <div class="flex flex-wrap items-center gap-2 shrink-0">
              <n-button v-if="canManagePet" secondary @click="openEditPetModal">
                <template #icon>
                  <Pencil class="w-4 h-4" />
                </template>
                编辑资料
              </n-button>
              <n-button v-if="isOwner" type="primary" @click="handleQuickBook">
                <template #icon>
                  <CalendarClock class="w-4 h-4" />
                </template>
                立即预约洗护
              </n-button>
            </div>
          </div>
        </div>

        <!-- Inline Safety Alert Tags Section -->
        <div class="p-5 sm:px-6 bg-[#FAF9F6]/60 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div class="space-y-2 min-w-0 flex-1">
            <div class="flex items-center gap-2">
              <ShieldAlert class="w-4 h-4 text-[#E76F51] shrink-0" />
              <span class="text-sm font-semibold text-[#1F2937]">洗护禁忌与健康警示标签</span>
              <span class="text-xs text-[#9CA3AF]">
                （预约下单时自动快照并由洗护师初检强制核对）
              </span>
            </div>

            <PetAlertBadges
              v-if="pet.alertTags && pet.alertTags.length > 0"
              :tags="pet.alertTags"
              :closable="canManagePet"
              @remove="handleRemoveAlertTag"
            />
            <div v-else class="inline-flex items-center gap-1.5 text-xs text-[#6B7280]">
              <ShieldCheck class="w-3.5 h-3.5 text-brand" />
              <span>当前暂无特殊洗护禁忌标签，如有皮肤敏感、怕吹风或疾病史请及时添加。</span>
            </div>
          </div>

          <n-button
            v-if="canManagePet"
            size="small"
            secondary
            type="warning"
            class="shrink-0 self-start sm:self-center"
            @click="openAddAlertModal"
          >
            <template #icon>
              <Plus class="w-3.5 h-3.5" />
            </template>
            添加洗护禁忌
          </n-button>
        </div>
      </section>

      <!-- Urgent Reminder Alert Banner (Owner Only) -->
      <section
        v-if="isOwner && urgentReminders.length > 0"
        class="rounded-2xl border p-4 sm:px-5 flex flex-col sm:flex-row sm:items-center justify-between gap-3"
        :class="
          urgentReminders.some((r) => r.status === 'OVERDUE')
            ? 'bg-[#FEF1EE] border-[#F8C8BC]'
            : 'bg-[#FFFBEB] border-[#FDE68A]'
        "
      >
        <div class="flex items-start gap-3 min-w-0">
          <div
            class="w-9 h-9 rounded-xl flex items-center justify-center shrink-0 mt-0.5"
            :class="
              urgentReminders.some((r) => r.status === 'OVERDUE')
                ? 'bg-[#E76F51] text-white'
                : 'bg-[#F59E0B] text-white'
            "
          >
            <AlertTriangle class="w-4 h-4" />
          </div>
          <div class="min-w-0">
            <div class="text-sm font-bold text-[#1F2937]">
              「{{ pet.name }}」有
              <span class="tabular-nums">{{ urgentReminders.length }}</span>
              项健康计划{{ urgentReminders.some((r) => r.status === 'OVERDUE') ? '已逾期或即将到期' : '即将到期' }}
            </div>
            <div class="text-xs text-[#4B5563] mt-0.5">
              最近待办：<strong>{{ urgentReminders[0].title }}</strong>（到期日
              <span class="tabular-nums">{{ urgentReminders[0].dueDate }}</span>，{{
                formatDueCountdown(urgentReminders[0])
              }}）
            </div>
          </div>
        </div>

        <div class="flex items-center gap-2 shrink-0">
          <n-button
            size="small"
            type="primary"
            @click="handleRecordFromReminder(urgentReminders[0])"
          >
            去登记本次记录
          </n-button>
          <n-button size="small" secondary @click="activeTab = 'reminders'">
            查看全部待办
          </n-button>
        </div>
      </section>

      <!-- 3 Main Tabs (animated=false & display-directive="if" for ECharts DOM safety) -->
      <section class="bg-white rounded-2xl border border-borderWarm shadow-soft p-4 sm:p-6">
        <n-tabs
          v-model:value="activeTab"
          type="line"
          :animated="false"
          display-directive="if"
        >
          <!-- Tab 1: Overview & Weight Trend -->
          <n-tab-pane name="overview" tab="健康总览与体重曲线">
            <div class="pt-4 space-y-6">
              <!-- 4 Quick Metric Cards -->
              <div class="grid grid-cols-2 lg:grid-cols-4 gap-3.5">
                <div class="rounded-2xl bg-[#FAF9F6] border border-borderWarm p-4">
                  <div class="flex items-center justify-between text-xs text-[#6B7280]">
                    <span>当前最新体重</span>
                    <Scale class="w-4 h-4 text-brand" />
                  </div>
                  <div class="h-8 flex items-baseline gap-1 text-2xl font-bold text-[#1F2937] mt-2 tabular-nums leading-none">
                    <span>{{ currentDisplayWeight }}</span>
                    <span class="text-xs font-medium text-[#6B7280]">kg</span>
                  </div>
                  <div class="text-[11px] text-[#9CA3AF] mt-1.5">
                    共 {{ weightTrend?.points.length ?? 0 }} 次称重数据点
                  </div>
                </div>

                <div class="rounded-2xl bg-[#FAF9F6] border border-borderWarm p-4">
                  <div class="flex items-center justify-between text-xs text-[#6B7280]">
                    <span>健康档案记录</span>
                    <ClipboardList class="w-4 h-4 text-brand" />
                  </div>
                  <div class="h-8 flex items-baseline gap-1 text-2xl font-bold text-[#1F2937] mt-2 tabular-nums leading-none">
                    <span>{{ allRecordsCount }}</span>
                    <span class="text-xs font-medium text-[#6B7280]">条</span>
                  </div>
                  <div class="text-[11px] text-[#9CA3AF] mt-1.5">含疫苗、驱虫、体重与初检</div>
                </div>

                <div class="rounded-2xl bg-[#FAF9F6] border border-borderWarm p-4">
                  <div class="flex items-center justify-between text-xs text-[#6B7280]">
                    <span>即将到期 / 逾期</span>
                    <BellRing
                      class="w-4 h-4"
                      :class="pendingReminderMetricCount > 0 ? 'text-[#E76F51]' : 'text-brand'"
                    />
                  </div>
                  <div
                    class="h-8 flex items-baseline gap-1 text-2xl font-bold mt-2 tabular-nums leading-none"
                    :class="pendingReminderMetricCount > 0 ? 'text-[#E76F51]' : 'text-[#1F2937]'"
                  >
                    <span>{{ pendingReminderMetricCount }}</span>
                    <span class="text-xs font-medium text-[#6B7280]">项</span>
                  </div>
                  <div class="text-[11px] text-[#9CA3AF] mt-1.5">
                    {{ pendingReminderMetricCount > 0 ? '建议尽快完成登记' : '周期计划状态良好' }}
                  </div>
                </div>

                <div class="rounded-2xl bg-[#FAF9F6] border border-borderWarm p-4">
                  <div class="flex items-center justify-between text-xs text-[#6B7280]">
                    <span>最近门店初检</span>
                    <Stethoscope class="w-4 h-4 text-[#F4A261]" />
                  </div>
                  <div class="h-8 flex items-baseline text-lg sm:text-xl font-bold text-[#1F2937] mt-2 tabular-nums leading-none truncate">
                    {{ pet.lastCheckupAt ? dayjs(pet.lastCheckupAt).format('YYYY-MM-DD') : '暂无初检' }}
                  </div>
                  <div class="text-[11px] text-[#9CA3AF] mt-1.5">每次到店洗护自动沉淀</div>
                </div>
              </div>

              <!-- Weight Trend Chart Card -->
              <div class="rounded-2xl border border-borderWarm bg-white p-4 sm:p-5">
                <div class="flex flex-wrap items-center justify-between gap-2 mb-4">
                  <div>
                    <h3 class="text-base font-bold text-[#1F2937] m-0">成长体重变化曲线</h3>
                    <p class="text-xs text-[#6B7280] mt-0.5 mb-0">
                      自动汇聚主人手录体重与门店洗护初检称重数据，悬停节点可查看增减变化。
                    </p>
                  </div>
                  <n-button
                    v-if="canManagePet"
                    size="small"
                    secondary
                    type="primary"
                    @click="openCreateRecordModal({ recordType: 'WEIGHT', title: '日常称重记录' })"
                  >
                    <template #icon>
                      <Plus class="w-3.5 h-3.5" />
                    </template>
                    记录体重
                  </n-button>
                </div>

                <WeightTrendChart
                  :points="weightTrend?.points ?? []"
                  :pet-name="pet.name"
                  :height="300"
                />
              </div>
            </div>
          </n-tab-pane>

          <!-- Tab 2: Health Record Timeline -->
          <n-tab-pane name="timeline" tab="健康记录时间轴">
            <div class="pt-4 space-y-5">
              <!-- Filter & Add Bar -->
              <div class="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                <div class="flex flex-wrap items-center gap-2">
                  <button
                    v-for="item in TIMELINE_FILTERS"
                    :key="item.value"
                    type="button"
                    class="px-3 py-1.5 rounded-full text-xs font-medium transition-all cursor-pointer border"
                    :class="
                      timelineType === item.value
                        ? 'bg-brand text-white border-brand'
                        : 'bg-[#FAF9F6] text-[#4B5563] border-borderWarm hover:border-brand/50 hover:text-brand'
                    "
                    @click="handleTimelineFilterChange(item.value)"
                  >
                    {{ item.label }}
                  </button>
                </div>

                <n-button
                  v-if="canManagePet"
                  type="primary"
                  size="small"
                  class="self-start sm:self-auto shrink-0"
                  @click="openCreateRecordModal()"
                >
                  <template #icon>
                    <Plus class="w-4 h-4" />
                  </template>
                  新增健康记录
                </n-button>
              </div>

              <!-- Loading -->
              <div v-if="timelineLoading" class="space-y-3">
                <n-skeleton v-for="i in 3" :key="i" height="110px" :sharp="false" class="rounded-2xl" />
              </div>

              <!-- Empty -->
              <n-empty
                v-else-if="timelineRecords.length === 0"
                description="暂无对应类型的健康记录"
                class="py-10"
              >
                <template v-if="canManagePet" #extra>
                  <n-button size="small" type="primary" @click="openCreateRecordModal()">
                    立即新增第一条记录
                  </n-button>
                </template>
              </n-empty>

              <!-- Timeline Cards -->
              <div v-else class="space-y-3.5">
                <article
                  v-for="record in timelineRecords"
                  :key="record.id"
                  class="rounded-2xl border p-4 sm:p-5 transition-colors"
                  :class="
                    record.isAbnormal === 1
                      ? 'border-[#F8C8BC] bg-[#FEF1EE]/30'
                      : 'border-borderWarm bg-white hover:border-brand/35'
                  "
                >
                  <div class="flex flex-col sm:flex-row sm:items-start justify-between gap-3">
                    <div class="space-y-1.5 min-w-0 flex-1">
                      <div class="flex flex-wrap items-center gap-2">
                        <n-tag
                          size="small"
                          round
                          :bordered="false"
                          :type="getEnumTagType(HEALTH_RECORD_TYPE_TAG_TYPES, record.recordType)"
                        >
                          {{ getEnumLabel(HEALTH_RECORD_TYPE_LABELS, record.recordType) }}
                        </n-tag>

                        <span class="inline-flex items-center gap-1 text-xs text-[#6B7280] tabular-nums">
                          <Calendar class="w-3.5 h-3.5" />
                          {{ record.recordDate }}
                        </span>

                        <n-tag
                          v-if="record.isAbnormal === 1"
                          size="small"
                          round
                          :bordered="false"
                          type="error"
                        >
                          <template #icon>
                            <AlertTriangle class="w-3 h-3" />
                          </template>
                          异常关注
                        </n-tag>

                        <span
                          v-if="record.readonlyForOwner"
                          class="inline-flex items-center gap-1 px-2.5 py-0.5 rounded-full text-[11px] font-semibold bg-apricot-surface text-[#C26525] border border-[#F8D8BE]"
                        >
                          <Stethoscope class="w-3 h-3" />
                          门店初检 · 只读
                        </span>

                        <span
                          v-else-if="record.createdRole"
                          class="text-[11px] text-[#9CA3AF]"
                        >
                          由{{ getEnumLabel(USER_ROLE_LABELS, record.createdRole, record.createdRole) }}录入
                        </span>
                      </div>

                      <h4 class="text-base font-bold text-[#1F2937] m-0 break-words">
                        {{ record.title }}
                      </h4>
                    </div>

                    <!-- Owner / Admin Edit & Delete (hidden for readonlyForOwner when role is OWNER) -->
                    <div v-if="canEditOrDeleteRecord(record)" class="flex items-center gap-1.5 shrink-0">
                      <n-button size="tiny" secondary @click="openEditRecordModal(record)">
                        <template #icon>
                          <Pencil class="w-3 h-3" />
                        </template>
                        编辑
                      </n-button>
                      <n-button
                        size="tiny"
                        quaternary
                        type="error"
                        @click="handleDeleteHealthRecord(record)"
                      >
                        <template #icon>
                          <Trash2 class="w-3 h-3" />
                        </template>
                        删除
                      </n-button>
                    </div>
                  </div>

                  <!-- Structured Meta Row -->
                  <div class="mt-3 flex flex-wrap items-center gap-x-4 gap-y-1.5 text-xs text-[#4B5563]">
                    <span v-if="record.institution" class="inline-flex items-center gap-1">
                      <Building2 class="w-3.5 h-3.5 text-[#9CA3AF]" />
                      机构：{{ record.institution }}
                    </span>
                    <span v-if="record.productOrDrug" class="inline-flex items-center gap-1">
                      <Pill class="w-3.5 h-3.5 text-[#9CA3AF]" />
                      药品/项目：{{ record.productOrDrug }}
                    </span>
                    <span
                      v-if="record.weightKg !== null && record.weightKg !== undefined"
                      class="inline-flex items-center gap-1 tabular-nums"
                    >
                      <Scale class="w-3.5 h-3.5 text-brand" />
                      称重：<strong>{{ Number(record.weightKg).toFixed(2) }} kg</strong>
                    </span>
                    <span
                      v-if="record.nextDueDate"
                      class="inline-flex items-center gap-1 text-brand font-medium tabular-nums"
                    >
                      <BellRing class="w-3.5 h-3.5" />
                      下次到期：{{ record.nextDueDate }}
                    </span>
                  </div>

                  <!-- Details -->
                  <p
                    v-if="record.details"
                    class="mt-2.5 mb-0 text-xs sm:text-sm text-[#4B5563] leading-relaxed whitespace-pre-line bg-[#FAF9F6] rounded-xl px-3.5 py-2.5"
                  >
                    {{ record.details }}
                  </p>

                  <!-- Photo Attachments Gallery -->
                  <div
                    v-if="record.attachmentUrls && record.attachmentUrls.length > 0"
                    class="mt-3"
                  >
                    <n-image-group>
                      <div class="flex flex-wrap gap-2.5">
                        <n-image
                          v-for="(url, idx) in record.attachmentUrls"
                          :key="`${record.id}-img-${idx}`"
                          :src="url"
                          width="84"
                          height="84"
                          object-fit="cover"
                          class="rounded-xl overflow-hidden border border-borderWarm cursor-pointer"
                        />
                      </div>
                    </n-image-group>
                  </div>
                </article>
              </div>

              <!-- Pagination -->
              <div v-if="timelineTotal > timelineSize" class="flex justify-center pt-2">
                <n-pagination
                  :page="timelinePage"
                  :page-size="timelineSize"
                  :item-count="timelineTotal"
                  @update:page="handleTimelinePageChange"
                />
              </div>
            </div>
          </n-tab-pane>

          <!-- Tab 3: Reminders Todo -->
          <n-tab-pane name="reminders">
            <template #tab>
              <div class="inline-flex items-center gap-1.5">
                <span>到期提醒待办</span>
                <span
                  v-if="isOwner && urgentReminders.length > 0"
                  class="px-1.5 py-0.5 text-[11px] font-bold rounded-full bg-[#E76F51] text-white tabular-nums leading-none"
                >
                  {{ urgentReminders.length }}
                </span>
              </div>
            </template>

            <div class="pt-4 space-y-4">
              <div
                v-if="!isOwner"
                class="rounded-2xl bg-[#FAF9F6] border border-borderWarm p-8 text-center text-sm text-[#6B7280]"
              >
                到期提醒待办列表仅宠物主本人可查看与处理。
              </div>

              <div v-else-if="loadingReminders" class="space-y-3">
                <n-skeleton v-for="i in 3" :key="i" height="86px" :sharp="false" class="rounded-2xl" />
              </div>

              <n-empty
                v-else-if="sortedReminders.length === 0"
                description="暂无该宠物的周期提醒事项，录入带下次到期日的疫苗/驱虫记录后将自动生成提醒"
                class="py-10"
              >
                <template #extra>
                  <n-button size="small" type="primary" @click="openCreateRecordModal({ recordType: 'VACCINE' })">
                    登记疫苗或驱虫记录
                  </n-button>
                </template>
              </n-empty>

              <div v-else class="space-y-3">
                <div
                  v-for="rem in sortedReminders"
                  :key="rem.id"
                  class="rounded-2xl border p-4 sm:p-5 flex flex-col sm:flex-row sm:items-center justify-between gap-4 transition-all"
                  :class="
                    rem.status === 'OVERDUE'
                      ? 'bg-[#FEF1EE]/60 border-[#F8C8BC]'
                      : rem.status === 'DUE_SOON'
                        ? 'bg-[#FFFBEB]/70 border-[#FDE68A]'
                        : rem.status === 'UPCOMING'
                          ? 'bg-white border-borderWarm'
                          : 'bg-[#FAF9F6] border-borderWarm/70 opacity-80'
                  "
                >
                  <div class="space-y-1.5 min-w-0">
                    <div class="flex flex-wrap items-center gap-2">
                      <n-tag
                        size="small"
                        round
                        :bordered="false"
                        :type="getEnumTagType(REMINDER_STATUS_TAG_TYPES, rem.status)"
                      >
                        {{ getEnumLabel(REMINDER_STATUS_LABELS, rem.status) }}
                      </n-tag>
                      <n-tag
                        size="small"
                        round
                        :bordered="false"
                        :type="getEnumTagType(HEALTH_RECORD_TYPE_TAG_TYPES, rem.recordType)"
                      >
                        {{ getEnumLabel(HEALTH_RECORD_TYPE_LABELS, rem.recordType) }}
                      </n-tag>
                      <span
                        class="text-xs font-semibold tabular-nums"
                        :class="
                          rem.status === 'OVERDUE'
                            ? 'text-[#C94B2F]'
                            : rem.status === 'DUE_SOON'
                              ? 'text-[#B45309]'
                              : 'text-[#6B7280]'
                        "
                      >
                        {{ formatDueCountdown(rem) }}
                      </span>
                    </div>

                    <div class="text-base font-bold text-[#1F2937] break-words">
                      {{ rem.title }}
                    </div>

                    <div class="text-xs text-[#6B7280] tabular-nums">
                      计划到期日：<strong class="text-[#374151]">{{ rem.dueDate }}</strong>
                      <span class="mx-2 text-[#D1D5DB]">|</span>
                      提前 {{ rem.advanceDays }} 天开始提醒
                    </div>
                  </div>

                  <div
                    v-if="rem.status === 'OVERDUE' || rem.status === 'DUE_SOON' || rem.status === 'UPCOMING'"
                    class="flex flex-wrap items-center gap-2 shrink-0"
                  >
                    <n-button
                      size="small"
                      type="primary"
                      @click="handleRecordFromReminder(rem)"
                    >
                      <template #icon>
                        <CheckCircle2 class="w-3.5 h-3.5" />
                      </template>
                      去登记本次记录
                    </n-button>
                    <n-button
                      size="small"
                      quaternary
                      @click="handleIgnoreReminder(rem)"
                    >
                      标记忽略
                    </n-button>
                  </div>
                </div>
              </div>
            </div>
          </n-tab-pane>
        </n-tabs>
      </section>
    </template>

    <!-- Add Alert Tag Modal -->
    <n-modal
      v-model:show="alertModalOpen"
      preset="card"
      title="添加洗护禁忌 / 健康警示标签"
      :bordered="false"
      class="w-[94vw] max-w-[540px]"
      :mask-closable="false"
    >
      <div class="mb-4">
        <div class="text-xs font-medium text-[#4B5563] mb-2">快捷预设标签（点击快速填入）：</div>
        <div class="flex flex-wrap gap-2">
          <button
            v-for="preset in PRESET_ALERT_TAGS"
            :key="preset.name"
            type="button"
            class="px-2.5 py-1 rounded-full text-xs font-medium border transition-all cursor-pointer"
            :class="
              alertForm.tagName === preset.name
                ? 'bg-brand text-white border-brand'
                : 'bg-[#FAF9F6] text-[#374151] border-borderWarm hover:border-brand/50 hover:text-brand'
            "
            @click="applyPresetTag(preset)"
          >
            {{ preset.name }}
          </button>
        </div>
      </div>

      <n-form
        ref="alertFormRef"
        :model="alertForm"
        :rules="alertFormRules"
        label-placement="top"
      >
        <n-form-item label="禁忌标签名称" path="tagName">
          <n-input
            v-model:value="alertForm.tagName"
            placeholder="可点击上方预设或输入自定义标签"
            maxlength="50"
            show-count
          />
        </n-form-item>

        <n-form-item label="风险等级" path="severity">
          <n-radio-group v-model:value="alertForm.severity" class="w-full">
            <div class="grid grid-cols-3 gap-2.5 w-full">
              <n-radio-button value="HIGH" class="text-center">
                {{ ALERT_SEVERITY_LABELS.HIGH }}
              </n-radio-button>
              <n-radio-button value="MEDIUM" class="text-center">
                {{ ALERT_SEVERITY_LABELS.MEDIUM }}
              </n-radio-button>
              <n-radio-button value="LOW" class="text-center">
                {{ ALERT_SEVERITY_LABELS.LOW }}
              </n-radio-button>
            </div>
          </n-radio-group>
        </n-form-item>

        <n-form-item label="详细说明（给洗护师的特别交代）" path="description">
          <n-input
            v-model:value="alertForm.description"
            type="textarea"
            :autosize="{ minRows: 2, maxRows: 4 }"
            placeholder="例如：洗护时避免使用含薄荷香波、吹风机需先用低档柔风"
            maxlength="255"
            show-count
          />
        </n-form-item>
      </n-form>

      <template #footer>
        <div class="flex justify-end gap-2.5">
          <n-button @click="alertModalOpen = false">取消</n-button>
          <n-button type="primary" :loading="alertSaving" @click="handleSaveAlertTag">
            保存警示标签
          </n-button>
        </div>
      </template>
    </n-modal>

    <!-- Add / Edit Health Record Modal -->
    <n-modal
      v-model:show="recordModalOpen"
      preset="card"
      :title="editingRecordId !== null ? '编辑健康记录' : '新增宠物健康记录'"
      :bordered="false"
      class="w-[94vw] max-w-[640px]"
      :mask-closable="false"
    >
      <n-form
        ref="recordFormRef"
        :model="recordForm"
        :rules="recordFormRules"
        label-placement="top"
      >
        <div class="grid grid-cols-1 sm:grid-cols-2 gap-x-4">
          <n-form-item label="记录类型" path="recordType">
            <n-select
              v-model:value="recordForm.recordType"
              :disabled="editingRecordId !== null && recordForm.recordType === 'GROOMING_CHECK'"
              :options="
                recordForm.recordType === 'GROOMING_CHECK'
                  ? [{ label: '洗护初检', value: 'GROOMING_CHECK' }]
                  : MANUAL_RECORD_TYPE_OPTIONS
              "
            />
          </n-form-item>

          <n-form-item label="执行 / 检查日期" path="recordDate">
            <n-date-picker
              v-model:formatted-value="recordForm.recordDate"
              type="date"
              format="yyyy-MM-dd"
              value-format="yyyy-MM-dd"
              placeholder="选择日期"
              class="w-full"
            />
          </n-form-item>
        </div>

        <!-- Reminder Rule Template Selector -->
        <n-form-item
          v-if="isReminderEligibleType && ruleSelectOptions.length > 0"
          label="套用参考提醒周期模板（选填，自动推算下次到期日）"
        >
          <n-select
            v-model:value="recordForm.ruleId"
            :options="ruleSelectOptions"
            clearable
            placeholder="选择标准疫苗/驱虫模板可自动计算下次到期日期"
          />
          <template v-if="selectedRuleObj?.description" #feedback>
            <span class="text-xs text-brand">
              {{ selectedRuleObj.description }}
            </span>
          </template>
        </n-form-item>

        <div class="grid grid-cols-1 sm:grid-cols-2 gap-x-4">
          <n-form-item label="记录标题" path="title">
            <n-input
              v-model:value="recordForm.title"
              placeholder="如：狂犬疫苗加强针、大宠爱体外驱虫"
              maxlength="100"
              show-count
            />
          </n-form-item>

          <n-form-item
            v-if="isReminderEligibleType"
            label="下次到期日期（选填，支持手动修改）"
          >
            <n-date-picker
              :formatted-value="recordForm.nextDueDate"
              type="date"
              format="yyyy-MM-dd"
              value-format="yyyy-MM-dd"
              clearable
              placeholder="留空则不生成到期提醒"
              class="w-full"
              @update:formatted-value="handleNextDueDateManualChange"
            />
          </n-form-item>

          <n-form-item
            v-if="recordForm.recordType === 'WEIGHT' || recordForm.recordType === 'CHECKUP'"
            :label="recordForm.recordType === 'WEIGHT' ? '本次体重 (kg) *' : '本次称重 (kg，选填)'"
          >
            <n-input-number
              v-model:value="recordForm.weightKg"
              :min="0.1"
              :max="120"
              :step="0.2"
              :precision="2"
              placeholder="输入体重数值"
              class="w-full"
            >
              <template #suffix>kg</template>
            </n-input-number>
          </n-form-item>
        </div>

        <div class="grid grid-cols-1 sm:grid-cols-2 gap-x-4">
          <n-form-item label="医院 / 机构名称（选填）">
            <n-input
              v-model:value="recordForm.institution"
              placeholder="如：瑞鹏宠物医院 / 宠悦家门店"
              maxlength="100"
            />
          </n-form-item>

          <n-form-item label="疫苗 / 药品 / 产品名称（选填）">
            <n-input
              v-model:value="recordForm.productOrDrug"
              placeholder="如：卫佳捌、海乐妙、大宠爱"
              maxlength="100"
            />
          </n-form-item>
        </div>

        <n-form-item label="是否存在异常需持续关注">
          <div class="flex items-center gap-2.5">
            <n-switch v-model:value="recordForm.isAbnormal" />
            <span class="text-xs text-[#4B5563]">
              {{ recordForm.isAbnormal ? '已标记为异常关注（时间轴红标突出）' : '体征与检查结果正常' }}
            </span>
          </div>
        </n-form-item>

        <n-form-item label="详细说明与医嘱备注（选填）">
          <n-input
            v-model:value="recordForm.details"
            type="textarea"
            :autosize="{ minRows: 2, maxRows: 4 }"
            placeholder="记录疫苗批号、医嘱注意事项、体检结果摘要等"
            maxlength="2000"
            show-count
          />
        </n-form-item>

        <n-form-item label="凭证 / 病历 / 药盒照片（最多 6 张）">
          <ImageUploader
            v-model="recordForm.attachmentUrls"
            biz-type="health"
            :max-count="6"
          />
        </n-form-item>
      </n-form>

      <template #footer>
        <div class="flex justify-end gap-2.5">
          <n-button @click="recordModalOpen = false">取消</n-button>
          <n-button type="primary" :loading="recordSaving" @click="handleSaveHealthRecord">
            {{ editingRecordId !== null ? '保存更新' : '保存健康记录' }}
          </n-button>
        </div>
      </template>
    </n-modal>

    <!-- Edit Pet Basic Info Modal -->
    <n-modal
      v-model:show="petModalOpen"
      preset="card"
      title="编辑宠物基础档案"
      :bordered="false"
      class="w-[94vw] max-w-[620px]"
      :mask-closable="false"
    >
      <n-form ref="petFormRef" :model="petForm" :rules="petFormRules" label-placement="top">
        <n-form-item label="宠物头像">
          <ImageUploader v-model="petAvatarFiles" biz-type="pet" :max-count="1" />
        </n-form-item>
        <div class="grid grid-cols-1 sm:grid-cols-2 gap-x-4">
          <n-form-item label="宠物昵称" path="name">
            <n-input v-model:value="petForm.name" maxlength="50" />
          </n-form-item>
          <n-form-item label="宠物物种" path="species">
            <n-radio-group v-model:value="petForm.species" class="w-full">
              <div class="grid grid-cols-2 gap-2.5 w-full">
                <n-radio-button value="DOG" class="text-center">狗狗</n-radio-button>
                <n-radio-button value="CAT" class="text-center">猫咪</n-radio-button>
              </div>
            </n-radio-group>
          </n-form-item>
          <n-form-item label="品种" path="breed">
            <n-input v-model:value="petForm.breed" maxlength="64" />
          </n-form-item>
          <n-form-item label="性别" path="gender">
            <n-select
              v-model:value="petForm.gender"
              :options="[
                { label: '弟弟（公）', value: 'MALE' },
                { label: '妹妹（母）', value: 'FEMALE' },
                { label: '暂不确定', value: 'UNKNOWN' }
              ]"
            />
          </n-form-item>
          <n-form-item label="出生日期">
            <n-date-picker
              v-model:formatted-value="petForm.birthday"
              type="date"
              format="yyyy-MM-dd"
              value-format="yyyy-MM-dd"
              clearable
              :is-date-disabled="disableFutureDates"
              class="w-full"
            />
          </n-form-item>
          <n-form-item label="体重 (kg)" path="weightKg">
            <n-input-number
              v-model:value="petForm.weightKg"
              :min="0.1"
              :max="120"
              :step="0.1"
              :precision="2"
              class="w-full"
            >
              <template #suffix>kg</template>
            </n-input-number>
          </n-form-item>
          <n-form-item label="体型等级" path="sizeLevel">
            <n-select
              v-model:value="petForm.sizeLevel"
              :options="[
                { label: PET_SIZE_LABELS.SMALL, value: 'SMALL' },
                { label: PET_SIZE_LABELS.MEDIUM, value: 'MEDIUM' },
                { label: PET_SIZE_LABELS.LARGE, value: 'LARGE' }
              ]"
            />
          </n-form-item>
          <n-form-item label="毛发长度" path="coatType">
            <n-radio-group v-model:value="petForm.coatType" class="w-full">
              <div class="grid grid-cols-2 gap-2.5 w-full">
                <n-radio-button value="SHORT" class="text-center">短毛</n-radio-button>
                <n-radio-button value="LONG" class="text-center">长毛</n-radio-button>
              </div>
            </n-radio-group>
          </n-form-item>
          <n-form-item label="是否绝育">
            <div class="flex items-center gap-2 h-[34px]">
              <n-switch v-model:value="petForm.neutered" />
              <span class="text-xs text-[#4B5563]">{{ petForm.neutered ? '已绝育' : '未绝育' }}</span>
            </div>
          </n-form-item>
          <n-form-item label="电子芯片号">
            <n-input v-model:value="petForm.microchipNo" maxlength="64" />
          </n-form-item>
        </div>
        <n-form-item label="性格与日常备注">
          <n-input
            v-model:value="petForm.remark"
            type="textarea"
            :autosize="{ minRows: 2, maxRows: 4 }"
            maxlength="500"
            show-count
          />
        </n-form-item>
      </n-form>

      <template #footer>
        <div class="flex justify-end gap-2.5">
          <n-button @click="petModalOpen = false">取消</n-button>
          <n-button type="primary" :loading="petSaving" @click="handleSavePetInfo">
            <template #icon>
              <Sparkles class="w-3.5 h-3.5" />
            </template>
            保存修改
          </n-button>
        </div>
      </template>
    </n-modal>
  </div>
</template>
