<script setup lang="ts">
import { computed, h, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import dayjs from 'dayjs'
import {
  NAvatar,
  NButton,
  NTag,
  useMessage,
  type DataTableColumns,
  type FormInst,
  type FormRules,
  type SelectOption
} from 'naive-ui'
import {
  BookHeart,
  FilePlus2,
  PawPrint,
  RefreshCw,
  RotateCcw,
  Search,
  ShieldAlert
} from 'lucide-vue-next'
import { pageAdminPetsApi } from '@/api/admin'
import { createHealthRecordApi, listActiveReminderRulesApi } from '@/api/health'
import { addPetAlertTagApi } from '@/api/pet'
import {
  ALERT_SEVERITY_LABELS,
  COAT_TYPE_LABELS,
  PET_GENDER_LABELS,
  PET_SIZE_SHORT_LABELS,
  PET_SPECIES_LABELS,
  getEnumLabel,
  type AlertSeverity,
  type HealthRecordType,
  type PetSpecies
} from '@/types/enums'
import type {
  HealthRecordPayload,
  Pet,
  PetAlertTagPayload,
  ReminderRule
} from '@/types/models'
import PetAlertBadges from '@/components/PetAlertBadges.vue'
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

const SPECIES_FILTER_OPTIONS: SelectOption[] = [
  { label: '全部物种', value: 'ALL' },
  { label: '狗狗 (DOG)', value: 'DOG' },
  { label: '猫咪 (CAT)', value: 'CAT' }
]

const MANUAL_RECORD_TYPE_OPTIONS: Array<{
  label: string
  value: Exclude<HealthRecordType, 'GROOMING_CHECK'>
}> = [
  { label: '疫苗接种', value: 'VACCINE' },
  { label: '体内驱虫', value: 'DEWORM_INTERNAL' },
  { label: '体外驱虫', value: 'DEWORM_EXTERNAL' },
  { label: '体检就诊', value: 'CHECKUP' },
  { label: '体重记录', value: 'WEIGHT' }
]

const REMINDER_ELIGIBLE_TYPES = new Set<HealthRecordType>([
  'VACCINE',
  'DEWORM_INTERNAL',
  'DEWORM_EXTERNAL',
  'CHECKUP'
])

const router = useRouter()
const message = useMessage()

const loading = ref<boolean>(false)
const pets = ref<Pet[]>([])
const total = ref<number>(0)
const page = ref<number>(1)
const size = ref<number>(10)

const filters = reactive<{
  keyword: string
  species: 'ALL' | PetSpecies
}>({
  keyword: '',
  species: 'ALL'
})

// Quick modal: Supplement Health Record
const recordModalOpen = ref<boolean>(false)
const recordSaving = ref<boolean>(false)
const recordTargetPet = ref<Pet | null>(null)
const recordFormRef = ref<FormInst | null>(null)
const activeRules = ref<ReminderRule[]>([])
const manualDueDateTouched = ref<boolean>(false)
const lastAutoTitle = ref<string>('')

const recordForm = reactive<{
  recordType: Exclude<HealthRecordType, 'GROOMING_CHECK'>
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
  institution: '宠悦家 PetCare Studio',
  productOrDrug: '',
  weightKg: null,
  isAbnormal: false,
  details: '',
  attachmentUrls: []
})

const isReminderEligibleType = computed<boolean>(() =>
  REMINDER_ELIGIBLE_TYPES.has(recordForm.recordType)
)

const filteredRuleOptions = computed<SelectOption[]>(() =>
  activeRules.value
    .filter((rule) => rule.recordType === recordForm.recordType)
    .map((rule) => ({
      label: `${rule.itemName}（每 ${rule.intervalDays} 天 / 提前 ${rule.advanceDays} 天提醒）`,
      value: rule.id
    }))
)

const selectedRuleObj = computed<ReminderRule | null>(() => {
  if (!recordForm.ruleId) return null
  return activeRules.value.find((r) => r.id === recordForm.ruleId) ?? null
})

const recordFormRules: FormRules = {
  recordType: [{ required: true, message: '请选择记录类型', trigger: 'change' }],
  title: [
    { required: true, message: '请填写记录标题', trigger: ['blur', 'input'] },
    { max: 100, message: '记录标题不能超过 100 字', trigger: ['blur', 'input'] }
  ],
  recordDate: [{ required: true, message: '请选择执行或检查日期', trigger: ['blur', 'change'] }],
  weightKg: [
    {
      validator: (_rule, value: number | null) => {
        if (recordForm.recordType === 'WEIGHT' && (value === null || value === undefined)) {
          return new Error('录入体重记录时必须填写体重数值')
        }
        if (value !== null && value !== undefined && (value < 0.1 || value > 120)) {
          return new Error('体重需在 0.10 ~ 120.00 kg 之间')
        }
        return true
      },
      trigger: ['blur', 'change']
    }
  ]
}

watch(
  () => recordForm.recordType,
  (nextType) => {
    recordForm.ruleId = null
    if (!isReminderEligibleType.value) {
      recordForm.nextDueDate = null
    }
    const petCurrentWeight = recordTargetPet.value?.weightKg ?? null
    if (nextType === 'WEIGHT') {
      if (recordForm.weightKg === null && petCurrentWeight !== null) {
        recordForm.weightKg = petCurrentWeight
      }
      if (!recordForm.title.trim()) {
        recordForm.title = '门店称重补录'
        lastAutoTitle.value = '门店称重补录'
      }
    } else if (recordForm.weightKg !== null && recordForm.weightKg === petCurrentWeight) {
      recordForm.weightKg = null
    }
  }
)

watch(
  () => recordForm.ruleId,
  (ruleId) => {
    if (!ruleId) return
    const rule = activeRules.value.find((r) => r.id === ruleId)
    if (!rule) return
    if (!recordForm.title.trim() || recordForm.title === lastAutoTitle.value) {
      recordForm.title = rule.itemName
      lastAutoTitle.value = rule.itemName
    }
    if (recordForm.recordDate) {
      recordForm.nextDueDate = dayjs(recordForm.recordDate)
        .add(rule.intervalDays, 'day')
        .format('YYYY-MM-DD')
      manualDueDateTouched.value = false
    }
  }
)

watch(
  () => recordForm.recordDate,
  (newDate) => {
    if (!newDate || !selectedRuleObj.value || manualDueDateTouched.value) return
    recordForm.nextDueDate = dayjs(newDate)
      .add(selectedRuleObj.value.intervalDays, 'day')
      .format('YYYY-MM-DD')
  }
)

// Quick modal: Add Alert Tag
const alertModalOpen = ref<boolean>(false)
const alertSaving = ref<boolean>(false)
const alertTargetPet = ref<Pet | null>(null)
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

function formatDateTime(val: string | null | undefined): string {
  if (!val) return '暂无初检'
  const d = dayjs(val)
  return d.isValid() ? d.format('YYYY-MM-DD HH:mm') : val
}

async function fetchPets(): Promise<void> {
  loading.value = true
  try {
    const res = await pageAdminPetsApi({
      keyword: filters.keyword.trim() || undefined,
      species: filters.species === 'ALL' ? undefined : filters.species,
      page: page.value,
      size: size.value
    })
    pets.value = res.records ?? []
    total.value = res.total ?? 0
  } catch {
    // Handled globally by Axios interceptor
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  page.value = 1
  fetchPets()
}

function handleSpeciesChange(val: string | number | null): void {
  filters.species = val === 'DOG' || val === 'CAT' ? val : 'ALL'
  handleSearch()
}

function handleNextDueDateChange(val: string | [string, string] | null): void {
  const nextVal = typeof val === 'string' && val ? val : null
  recordForm.nextDueDate = nextVal
  manualDueDateTouched.value = true
  if (!nextVal) {
    recordForm.ruleId = null
  }
}

function handleReset(): void {
  filters.keyword = ''
  filters.species = 'ALL'
  page.value = 1
  fetchPets()
}

function handlePageChange(nextPage: number): void {
  page.value = nextPage
  fetchPets()
}

function handlePageSizeChange(nextSize: number): void {
  size.value = nextSize
  page.value = 1
  fetchPets()
}

function navigateToPassport(pet: Pet): void {
  router.push(`/pets/${pet.id}`)
}

async function openRecordModal(pet: Pet): Promise<void> {
  recordTargetPet.value = pet
  recordForm.recordType = 'VACCINE'
  recordForm.ruleId = null
  recordForm.title = ''
  recordForm.recordDate = dayjs().format('YYYY-MM-DD')
  recordForm.nextDueDate = null
  recordForm.institution = '宠悦家 PetCare Studio'
  recordForm.productOrDrug = ''
  recordForm.weightKg = null
  recordForm.isAbnormal = false
  recordForm.details = ''
  recordForm.attachmentUrls = []
  manualDueDateTouched.value = false
  lastAutoTitle.value = ''
  activeRules.value = []
  recordModalOpen.value = true

  try {
    activeRules.value = await listActiveReminderRulesApi(pet.species)
  } catch {
    activeRules.value = []
  }
}

async function handleSaveRecord(): Promise<void> {
  if (!recordTargetPet.value || !recordFormRef.value) return
  try {
    await recordFormRef.value.validate()
  } catch {
    return
  }

  if (
    recordForm.nextDueDate &&
    recordForm.recordDate &&
    dayjs(recordForm.nextDueDate).isBefore(dayjs(recordForm.recordDate), 'day')
  ) {
    message.warning('下次到期日期不能早于记录执行日期')
    return
  }

  recordSaving.value = true
  try {
    const payload: HealthRecordPayload = {
      recordType: recordForm.recordType,
      title: recordForm.title.trim(),
      recordDate: recordForm.recordDate || dayjs().format('YYYY-MM-DD'),
      nextDueDate: isReminderEligibleType.value ? recordForm.nextDueDate : null,
      ruleId: isReminderEligibleType.value ? recordForm.ruleId : null,
      institution: recordForm.institution.trim() || null,
      productOrDrug: recordForm.productOrDrug.trim() || null,
      weightKg: recordForm.weightKg,
      isAbnormal: recordForm.isAbnormal ? 1 : 0,
      details: recordForm.details.trim() || null,
      attachmentUrls: recordForm.attachmentUrls
    }
    await createHealthRecordApi(recordTargetPet.value.id, payload)
    message.success(`已为「${recordTargetPet.value.name}」补录健康记录`)
    recordModalOpen.value = false
    await fetchPets()
  } catch {
    // Handled globally by Axios interceptor
  } finally {
    recordSaving.value = false
  }
}

function openAlertModal(pet: Pet): void {
  alertTargetPet.value = pet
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
  if (!alertTargetPet.value || !alertFormRef.value) return
  try {
    await alertFormRef.value.validate()
  } catch {
    return
  }

  alertSaving.value = true
  try {
    const payload: PetAlertTagPayload = {
      tagName: alertForm.tagName.trim(),
      severity: alertForm.severity,
      description: alertForm.description.trim() || null
    }
    await addPetAlertTagApi(alertTargetPet.value.id, payload)
    message.success(`已为「${alertTargetPet.value.name}」添加禁忌标签`)
    alertModalOpen.value = false
    await fetchPets()
  } catch {
    // Handled globally by Axios interceptor
  } finally {
    alertSaving.value = false
  }
}

const columns = computed<DataTableColumns<Pet>>(() => [
  {
    title: '宠物档案',
    key: 'petInfo',
    width: 175,
    fixed: 'left',
    render(row) {
      const initial = (row.name || '宠').slice(0, 1)
      return h('div', { class: 'flex items-center gap-2.5 min-w-0' }, [
        h(
          NAvatar,
          {
            round: true,
            size: 36,
            src: row.avatarUrl || undefined,
            class: 'bg-brand-surface text-brand font-semibold shrink-0 border border-borderWarm'
          },
          { default: () => initial }
        ),
        h('div', { class: 'min-w-0' }, [
          h('div', { class: 'flex items-center gap-1.5' }, [
            h(
              'button',
              {
                type: 'button',
                class:
                  'text-sm font-semibold text-[#1F2937] hover:text-brand transition-colors truncate bg-transparent border-0 p-0 cursor-pointer text-left',
                onClick: () => navigateToPassport(row)
              },
              row.name
            ),
            h(
              'span',
              { class: 'text-[11px] text-[#9CA3AF] shrink-0' },
              getEnumLabel(PET_GENDER_LABELS, row.gender, '')
            )
          ]),
          h(
            'div',
            { class: 'text-xs text-[#6B7280] truncate mt-0.5' },
            `${row.breed || '未填品种'}${row.neutered === 1 ? ' · 已绝育' : ''}`
          )
        ])
      ])
    }
  },
  {
    title: '物种 / 规格',
    key: 'specs',
    width: 142,
    render(row) {
      return h('div', { class: 'flex flex-wrap items-center gap-1.5' }, [
        h(
          NTag,
          {
            size: 'tiny',
            round: true,
            bordered: false,
            type: row.species === 'DOG' ? 'info' : 'warning'
          },
          { default: () => getEnumLabel(PET_SPECIES_LABELS, row.species) }
        ),
        h(
          'span',
          { class: 'text-xs text-[#4B5563]' },
          `${getEnumLabel(PET_SIZE_SHORT_LABELS, row.sizeLevel)} · ${getEnumLabel(COAT_TYPE_LABELS, row.coatType)}`
        )
      ])
    }
  },
  {
    title: '体重',
    key: 'weightKg',
    width: 78,
    render(row) {
      const weightText =
        row.weightKg !== null && row.weightKg !== undefined
          ? `${Number(row.weightKg).toFixed(1)} kg`
          : '-'
      return h('span', { class: 'text-sm font-medium text-[#1F2937] tabular-nums whitespace-nowrap' }, weightText)
    }
  },
  {
    title: '宠物主信息',
    key: 'owner',
    width: 132,
    render(row) {
      return h('div', { class: 'min-w-0' }, [
        h(
          'div',
          { class: 'text-sm font-medium text-[#1F2937] truncate' },
          row.ownerNickname || `用户 #${row.ownerId}`
        ),
        h(
          'div',
          { class: 'text-xs text-[#6B7280] tabular-nums mt-0.5' },
          row.ownerPhone || '未登记手机号'
        )
      ])
    }
  },
  {
    title: '禁忌警示',
    key: 'alertTags',
    minWidth: 162,
    render(row) {
      if (!row.alertTags || row.alertTags.length === 0) {
        return h('span', { class: 'text-xs text-[#9CA3AF]' }, '无高危禁忌')
      }
      return h(PetAlertBadges, {
        tags: row.alertTags,
        size: 'small',
        maxDisplay: 3
      })
    }
  },
  {
    title: '待办',
    key: 'pendingReminderCount',
    width: 82,
    align: 'center',
    render(row) {
      const count = row.pendingReminderCount ?? 0
      if (count <= 0) {
        return h('span', { class: 'text-xs text-[#9CA3AF] tabular-nums' }, '0 项')
      }
      return h(
        NTag,
        {
          size: 'tiny',
          round: true,
          bordered: false,
          type: 'warning',
          class: 'tabular-nums font-medium'
        },
        { default: () => `${count} 项待办` }
      )
    }
  },
  {
    title: '最近初检',
    key: 'lastCheckupAt',
    width: 122,
    render(row) {
      return h(
        'span',
        {
          class: row.lastCheckupAt
            ? 'text-xs text-[#4B5563] tabular-nums'
            : 'text-xs text-[#9CA3AF]'
        },
        formatDateTime(row.lastCheckupAt)
      )
    }
  },
  {
    title: '操作',
    key: 'actions',
    width: 182,
    fixed: 'right',
    render(row) {
      return h('div', { class: 'flex items-center gap-1 whitespace-nowrap' }, [
        h(
          NButton,
          {
            size: 'tiny',
            type: 'primary',
            secondary: true,
            onClick: () => navigateToPassport(row)
          },
          {
            icon: () => h(BookHeart, { class: 'w-3 h-3' }),
            default: () => '护照'
          }
        ),
        h(
          NButton,
          {
            size: 'tiny',
            quaternary: true,
            type: 'primary',
            onClick: () => openRecordModal(row)
          },
          {
            icon: () => h(FilePlus2, { class: 'w-3 h-3' }),
            default: () => '补录'
          }
        ),
        h(
          NButton,
          {
            size: 'tiny',
            quaternary: true,
            type: 'warning',
            onClick: () => openAlertModal(row)
          },
          {
            icon: () => h(ShieldAlert, { class: 'w-3 h-3' }),
            default: () => '禁忌'
          }
        )
      ])
    }
  }
])

onMounted(() => {
  fetchPets()
})
</script>

<template>
  <div class="space-y-5">
    <!-- Page Header -->
    <section
      class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 sm:p-6 flex flex-col lg:flex-row lg:items-center justify-between gap-4"
    >
      <div>
        <div
          class="inline-flex items-center gap-1.5 text-xs font-semibold text-brand bg-brand-surface px-3 py-1 rounded-full mb-2"
        >
          <PawPrint class="w-3.5 h-3.5" />
          <span>全店宠物健康护照库</span>
        </div>
        <h1 class="text-xl sm:text-2xl font-bold text-[#1F2937] m-0">门店宠物健康档案库</h1>
        <p class="text-sm text-[#6B7280] mt-1.5 mb-0">
          全店宠物健康护照检索、线下疫苗/体检记录补录与高危洗护禁忌标定。
        </p>
      </div>

      <div class="flex flex-wrap items-center gap-2.5 shrink-0">
        <n-tag round :bordered="false" type="info" class="tabular-nums">
          共 {{ total }} 只在档爱宠
        </n-tag>
        <n-button secondary :loading="loading" @click="fetchPets">
          <template #icon>
            <RefreshCw class="w-4 h-4" />
          </template>
          刷新
        </n-button>
      </div>
    </section>

    <!-- Filter Bar -->
    <section class="bg-white rounded-2xl border border-borderWarm shadow-soft p-4 sm:p-5">
      <div class="flex flex-col md:flex-row md:items-center gap-3">
        <div class="flex-1 min-w-0">
          <n-input
            v-model:value="filters.keyword"
            clearable
            placeholder="搜索宠物昵称、品种、宠物主昵称或手机号..."
            @keyup.enter="handleSearch"
            @clear="handleSearch"
          >
            <template #prefix>
              <Search class="w-4 h-4 text-[#9CA3AF]" />
            </template>
          </n-input>
        </div>

        <div class="w-full md:w-[180px] shrink-0">
          <n-select
            :value="filters.species"
            :options="SPECIES_FILTER_OPTIONS"
            @update:value="handleSpeciesChange"
          />
        </div>

        <div class="flex items-center gap-2 shrink-0">
          <n-button type="primary" @click="handleSearch">
            <template #icon>
              <Search class="w-4 h-4" />
            </template>
            查询
          </n-button>
          <n-button secondary @click="handleReset">
            <template #icon>
              <RotateCcw class="w-4 h-4" />
            </template>
            重置
          </n-button>
        </div>
      </div>
    </section>

    <!-- Data Table Card -->
    <section class="bg-white rounded-2xl border border-borderWarm shadow-soft p-4 sm:p-5">
      <n-data-table
        :columns="columns"
        :data="pets"
        :loading="loading"
        :row-key="(row: Pet) => row.id"
        :bordered="false"
        :single-line="false"
        :scroll-x="1060"
      />

      <div class="mt-4 pt-4 border-t border-borderWarm flex flex-col sm:flex-row items-center justify-between gap-3">
        <span class="text-xs text-[#6B7280] tabular-nums">
          当前显示第 {{ pets.length > 0 ? (page - 1) * size + 1 : 0 }} -
          {{ (page - 1) * size + pets.length }} 条，共 {{ total }} 条记录
        </span>
        <n-pagination
          :page="page"
          :page-size="size"
          :item-count="total"
          show-size-picker
          :page-sizes="[10, 20, 50]"
          @update:page="handlePageChange"
          @update:page-size="handlePageSizeChange"
        />
      </div>
    </section>

    <!-- Quick Modal: Supplement Health Record -->
    <n-modal
      v-model:show="recordModalOpen"
      preset="card"
      :title="`补录健康记录${recordTargetPet ? ` · ${recordTargetPet.name}` : ''}`"
      :bordered="false"
      class="w-[94vw] max-w-[640px]"
      :mask-closable="false"
    >
      <div
        v-if="recordTargetPet"
        class="mb-4 px-3.5 py-2.5 rounded-xl bg-[#FAF9F6] border border-borderWarm flex flex-wrap items-center justify-between gap-2 text-xs text-[#4B5563]"
      >
        <div class="flex items-center gap-2">
          <span class="font-semibold text-[#1F2937]">{{ recordTargetPet.name }}</span>
          <n-tag size="tiny" round :bordered="false" type="info">
            {{ getEnumLabel(PET_SPECIES_LABELS, recordTargetPet.species) }}
          </n-tag>
          <span>{{ recordTargetPet.breed }}</span>
        </div>
        <div class="tabular-nums text-[#6B7280]">
          主人：{{ recordTargetPet.ownerNickname || '-' }}（{{ recordTargetPet.ownerPhone || '-' }}）
        </div>
      </div>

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
              :options="MANUAL_RECORD_TYPE_OPTIONS"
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

        <n-form-item
          v-if="isReminderEligibleType && filteredRuleOptions.length > 0"
          label="套用提醒周期模板（选填，自动推算下次到期日）"
        >
          <n-select
            v-model:value="recordForm.ruleId"
            :options="filteredRuleOptions"
            clearable
            placeholder="选择标准疫苗/驱虫周期模板"
          />
          <template v-if="selectedRuleObj?.description" #feedback>
            <span class="text-xs text-brand">{{ selectedRuleObj.description }}</span>
          </template>
        </n-form-item>

        <div class="grid grid-cols-1 sm:grid-cols-2 gap-x-4">
          <n-form-item label="记录标题" path="title">
            <n-input
              v-model:value="recordForm.title"
              placeholder="例如：犬狂犬疫苗加强针、大宠爱体外驱虫"
              maxlength="100"
              show-count
            />
          </n-form-item>

          <n-form-item
            v-if="isReminderEligibleType"
            label="下次到期日期（选填，将自动生成健康提醒）"
            path="nextDueDate"
          >
            <n-date-picker
              :formatted-value="recordForm.nextDueDate"
              type="date"
              format="yyyy-MM-dd"
              value-format="yyyy-MM-dd"
              clearable
              placeholder="留空则不创建提醒"
              class="w-full"
              @update:formatted-value="handleNextDueDateChange"
            />
          </n-form-item>

          <n-form-item
            v-else
            label="本次称重体重 (kg)"
            path="weightKg"
          >
            <n-input-number
              v-model:value="recordForm.weightKg"
              :min="0.1"
              :max="120"
              :precision="2"
              :step="0.1"
              placeholder="例如：8.50"
              class="w-full"
            >
              <template #suffix>kg</template>
            </n-input-number>
          </n-form-item>
        </div>

        <div class="grid grid-cols-1 sm:grid-cols-2 gap-x-4">
          <n-form-item label="执行机构 / 医院" path="institution">
            <n-input
              v-model:value="recordForm.institution"
              placeholder="例如：宠悦家 PetCare Studio / 合作医院"
              maxlength="100"
            />
          </n-form-item>

          <n-form-item
            v-if="recordForm.recordType !== 'WEIGHT'"
            label="使用药品 / 疫苗品牌"
            path="productOrDrug"
          >
            <n-input
              v-model:value="recordForm.productOrDrug"
              placeholder="例如：硕腾卫佳捌、海乐妙"
              maxlength="100"
            />
          </n-form-item>

          <n-form-item
            v-if="isReminderEligibleType"
            label="同步记录体重 (kg，选填)"
            path="weightKg"
          >
            <n-input-number
              v-model:value="recordForm.weightKg"
              :min="0.1"
              :max="120"
              :precision="2"
              :step="0.1"
              clearable
              placeholder="选填"
              class="w-full"
            >
              <template #suffix>kg</template>
            </n-input-number>
          </n-form-item>

          <n-form-item label="检查结果存在异常">
            <div class="flex items-center gap-2.5 h-8">
              <n-switch v-model:value="recordForm.isAbnormal" />
              <span class="text-xs text-[#6B7280]">
                {{ recordForm.isAbnormal ? '标记为异常记录（健康护照高亮显示）' : '常规正常记录' }}
              </span>
            </div>
          </n-form-item>
        </div>

        <n-form-item label="详细备注说明" path="details">
          <n-input
            v-model:value="recordForm.details"
            type="textarea"
            :autosize="{ minRows: 2, maxRows: 4 }"
            placeholder="补充线下接种批次、体检结论或护理注意事项..."
            maxlength="2000"
            show-count
          />
        </n-form-item>

        <n-form-item label="检验单 / 疫苗本凭证（选填，最多 4 张）">
          <ImageUploader
            v-model="recordForm.attachmentUrls"
            biz-type="health"
            :max-count="4"
          />
        </n-form-item>
      </n-form>

      <template #footer>
        <div class="flex justify-end gap-2.5">
          <n-button @click="recordModalOpen = false">取消</n-button>
          <n-button type="primary" :loading="recordSaving" @click="handleSaveRecord">
            确认补录
          </n-button>
        </div>
      </template>
    </n-modal>

    <!-- Quick Modal: Add Alert Tag -->
    <n-modal
      v-model:show="alertModalOpen"
      preset="card"
      :title="`添加洗护禁忌标签${alertTargetPet ? ` · ${alertTargetPet.name}` : ''}`"
      :bordered="false"
      class="w-[94vw] max-w-[540px]"
      :mask-closable="false"
    >
      <div
        v-if="alertTargetPet && alertTargetPet.alertTags && alertTargetPet.alertTags.length > 0"
        class="mb-4 p-3 rounded-xl bg-[#FAF9F6] border border-borderWarm"
      >
        <div class="text-xs text-[#6B7280] mb-1.5">当前已有禁忌标签：</div>
        <PetAlertBadges :tags="alertTargetPet.alertTags" size="small" />
      </div>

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
            保存禁忌标签
          </n-button>
        </div>
      </template>
    </n-modal>
  </div>
</template>
