<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue'
import {
  NButton,
  NSwitch,
  NTag,
  useDialog,
  useMessage,
  type DataTableColumns,
  type FormInst,
  type FormRules,
  type SelectOption
} from 'naive-ui'
import { BellRing, Pencil, Plus, RefreshCw, Trash2 } from 'lucide-vue-next'
import {
  createAdminReminderRuleApi,
  deleteAdminReminderRuleApi,
  listAdminReminderRulesApi,
  updateAdminReminderRuleApi
} from '@/api/admin'
import {
  APPLICABLE_SPECIES_LABELS,
  HEALTH_RECORD_TYPE_LABELS,
  HEALTH_RECORD_TYPE_TAG_TYPES,
  getEnumLabel,
  getEnumTagType,
  type ApplicableSpecies,
  type HealthRecordType
} from '@/types/enums'
import type { ReminderRule } from '@/types/models'
import type { ReminderRulePayload } from '@/types/workspace'

const SPECIES_FILTER_OPTIONS: SelectOption[] = [
  { label: '全部物种', value: 'ALL_FILTER' },
  { label: '犬类专享 (DOG)', value: 'DOG' },
  { label: '猫咪专享 (CAT)', value: 'CAT' },
  { label: '犬猫通用 (ALL)', value: 'ALL' }
]

const RECORD_TYPE_FILTER_OPTIONS: SelectOption[] = [
  { label: '全部项目类型', value: 'ALL' },
  { label: '疫苗接种', value: 'VACCINE' },
  { label: '体内驱虫', value: 'DEWORM_INTERNAL' },
  { label: '体外驱虫', value: 'DEWORM_EXTERNAL' },
  { label: '体检就诊', value: 'CHECKUP' }
]

const FORM_SPECIES_OPTIONS: Array<{ label: string; value: ApplicableSpecies }> = [
  { label: '犬猫通用 (ALL)', value: 'ALL' },
  { label: '犬类专享 (DOG)', value: 'DOG' },
  { label: '猫咪专享 (CAT)', value: 'CAT' }
]

const FORM_RECORD_TYPE_OPTIONS: Array<{ label: string; value: HealthRecordType }> = [
  { label: '疫苗接种 (VACCINE)', value: 'VACCINE' },
  { label: '体内驱虫 (DEWORM_INTERNAL)', value: 'DEWORM_INTERNAL' },
  { label: '体外驱虫 (DEWORM_EXTERNAL)', value: 'DEWORM_EXTERNAL' },
  { label: '体检就诊 (CHECKUP)', value: 'CHECKUP' }
]

const INTERVAL_PRESETS: Array<{ label: string; days: number }> = [
  { label: '每月 (30天)', days: 30 },
  { label: '每季 (90天)', days: 90 },
  { label: '半年 (180天)', days: 180 },
  { label: '每年 (365天)', days: 365 }
]

const message = useMessage()
const dialog = useDialog()

const loading = ref<boolean>(false)
const rules = ref<ReminderRule[]>([])
const togglingIds = ref<Set<number>>(new Set())

const speciesFilter = ref<string>('ALL_FILTER')
const recordTypeFilter = ref<string>('ALL')

const filteredRules = computed<ReminderRule[]>(() =>
  rules.value.filter((item) => {
    if (speciesFilter.value !== 'ALL_FILTER' && item.species !== speciesFilter.value) {
      return false
    }
    if (recordTypeFilter.value !== 'ALL' && item.recordType !== recordTypeFilter.value) {
      return false
    }
    return true
  })
)

const enabledCount = computed<number>(
  () => rules.value.filter((item) => item.enabled === 1).length
)

// Create / Edit Modal
const modalOpen = ref<boolean>(false)
const saving = ref<boolean>(false)
const editingId = ref<number | null>(null)
const formRef = ref<FormInst | null>(null)

const formModel = reactive<{
  itemName: string
  species: ApplicableSpecies
  recordType: HealthRecordType
  intervalDays: number | null
  advanceDays: number | null
  description: string
  enabled: boolean
}>({
  itemName: '',
  species: 'ALL',
  recordType: 'VACCINE',
  intervalDays: 365,
  advanceDays: 14,
  description: '',
  enabled: true
})

const formRules: FormRules = {
  itemName: [
    { required: true, message: '请填写标准提醒项目名称', trigger: ['blur', 'input'] },
    { max: 80, message: '项目名称不能超过 80 字', trigger: ['blur', 'input'] }
  ],
  species: [{ required: true, message: '请选择适用物种', trigger: 'change' }],
  recordType: [{ required: true, message: '请选择关联健康记录类型', trigger: 'change' }],
  intervalDays: [
    {
      required: true,
      type: 'number',
      min: 1,
      max: 3650,
      message: '推荐间隔天数需在 1 ~ 3650 天之间',
      trigger: ['blur', 'change']
    }
  ],
  advanceDays: [
    {
      required: true,
      type: 'number',
      min: 0,
      max: 90,
      message: '提前提醒天数需在 0 ~ 90 天之间',
      trigger: ['blur', 'change']
    }
  ],
  description: [{ max: 255, message: '科普与提醒说明不能超过 255 字', trigger: ['blur', 'input'] }]
}

async function fetchRules(): Promise<void> {
  loading.value = true
  try {
    rules.value = await listAdminReminderRulesApi()
  } catch {
    // Handled globally by Axios interceptor
  } finally {
    loading.value = false
  }
}

function openCreateModal(): void {
  editingId.value = null
  formModel.itemName = ''
  formModel.species = 'ALL'
  formModel.recordType = 'VACCINE'
  formModel.intervalDays = 365
  formModel.advanceDays = 14
  formModel.description = ''
  formModel.enabled = true
  modalOpen.value = true
}

function openEditModal(row: ReminderRule): void {
  editingId.value = row.id
  formModel.itemName = row.itemName
  formModel.species = row.species
  formModel.recordType = row.recordType
  formModel.intervalDays = row.intervalDays
  formModel.advanceDays = row.advanceDays
  formModel.description = row.description || ''
  formModel.enabled = row.enabled === 1
  modalOpen.value = true
}

async function handleSave(): Promise<void> {
  if (!formRef.value) return
  try {
    await formRef.value.validate()
  } catch {
    return
  }

  saving.value = true
  try {
    const payload: ReminderRulePayload = {
      species: formModel.species,
      recordType: formModel.recordType,
      itemName: formModel.itemName.trim(),
      intervalDays: formModel.intervalDays ?? 30,
      advanceDays: formModel.advanceDays ?? 7,
      description: formModel.description.trim() || null,
      enabled: formModel.enabled ? 1 : 0
    }

    if (editingId.value !== null) {
      await updateAdminReminderRuleApi(editingId.value, payload)
      message.success('提醒周期模板已更新')
    } else {
      await createAdminReminderRuleApi(payload)
      message.success('提醒周期模板已创建')
    }
    modalOpen.value = false
    await fetchRules()
  } catch {
    // Handled globally by Axios interceptor
  } finally {
    saving.value = false
  }
}

async function handleToggleEnabled(row: ReminderRule, nextVal: boolean): Promise<void> {
  if (togglingIds.value.has(row.id)) return
  const nextSet = new Set(togglingIds.value)
  nextSet.add(row.id)
  togglingIds.value = nextSet

  try {
    const updated = await updateAdminReminderRuleApi(row.id, {
      species: row.species,
      recordType: row.recordType,
      itemName: row.itemName,
      intervalDays: row.intervalDays,
      advanceDays: row.advanceDays,
      description: row.description,
      enabled: nextVal ? 1 : 0
    })
    const idx = rules.value.findIndex((item) => item.id === row.id)
    if (idx >= 0) {
      rules.value[idx] = updated
    }
    message.success(`模板「${row.itemName}」已${nextVal ? '启用' : '停用'}`)
  } catch {
    // Handled globally by Axios interceptor
  } finally {
    const doneSet = new Set(togglingIds.value)
    doneSet.delete(row.id)
    togglingIds.value = doneSet
  }
}

function confirmDelete(row: ReminderRule): void {
  dialog.warning({
    title: '确认删除提醒模板',
    content: `确定要删除模板「${row.itemName}」吗？删除后不会影响已生成的历史提醒，但新增健康记录时将不再提供该参考模板。`,
    positiveText: '确认删除',
    negativeText: '取消',
    onPositiveClick: async () => {
      try {
        await deleteAdminReminderRuleApi(row.id)
        message.success(`已删除模板「${row.itemName}」`)
        await fetchRules()
      } catch {
        // Handled globally by Axios interceptor
      }
    }
  })
}

const columns = computed<DataTableColumns<ReminderRule>>(() => [
  {
    title: '标准项目名称',
    key: 'itemName',
    width: 168,
    render(row) {
      return h('div', { class: 'font-semibold text-sm text-[#1F2937]' }, row.itemName)
    }
  },
  {
    title: '适用物种',
    key: 'species',
    width: 96,
    render(row) {
      const tagType =
        row.species === 'DOG' ? 'info' : row.species === 'CAT' ? 'warning' : 'success'
      return h(
        NTag,
        { size: 'small', round: true, bordered: false, type: tagType },
        { default: () => getEnumLabel(APPLICABLE_SPECIES_LABELS, row.species) }
      )
    }
  },
  {
    title: '记录类型',
    key: 'recordType',
    width: 96,
    render(row) {
      return h(
        NTag,
        {
          size: 'small',
          round: true,
          bordered: false,
          type: getEnumTagType(HEALTH_RECORD_TYPE_TAG_TYPES, row.recordType)
        },
        { default: () => getEnumLabel(HEALTH_RECORD_TYPE_LABELS, row.recordType) }
      )
    }
  },
  {
    title: '间隔周期',
    key: 'intervalDays',
    width: 96,
    render(row) {
      return h(
        'span',
        { class: 'text-sm font-semibold text-brand tabular-nums whitespace-nowrap' },
        `每 ${row.intervalDays} 天`
      )
    }
  },
  {
    title: '提前提醒',
    key: 'advanceDays',
    width: 94,
    render(row) {
      return h(
        'span',
        { class: 'text-sm text-[#4B5563] tabular-nums whitespace-nowrap' },
        `提前 ${row.advanceDays} 天`
      )
    }
  },
  {
    title: '科普与提醒说明',
    key: 'description',
    minWidth: 215,
    ellipsis: { tooltip: true },
    render(row) {
      return h(
        'span',
        { class: row.description ? 'text-xs text-[#4B5563]' : 'text-xs text-[#9CA3AF]' },
        row.description || '暂无科普说明'
      )
    }
  },
  {
    title: '启用状态',
    key: 'enabled',
    width: 88,
    align: 'center',
    render(row) {
      return h(NSwitch, {
        size: 'small',
        value: row.enabled === 1,
        loading: togglingIds.value.has(row.id),
        onUpdateValue: (val: boolean) => handleToggleEnabled(row, val)
      })
    }
  },
  {
    title: '操作',
    key: 'actions',
    width: 132,
    fixed: 'right',
    render(row) {
      return h('div', { class: 'flex items-center gap-1 whitespace-nowrap' }, [
        h(
          NButton,
          {
            size: 'tiny',
            quaternary: true,
            type: 'primary',
            onClick: () => openEditModal(row)
          },
          {
            icon: () => h(Pencil, { class: 'w-3 h-3' }),
            default: () => '编辑'
          }
        ),
        h(
          NButton,
          {
            size: 'tiny',
            quaternary: true,
            type: 'error',
            onClick: () => confirmDelete(row)
          },
          {
            icon: () => h(Trash2, { class: 'w-3 h-3' }),
            default: () => '删除'
          }
        )
      ])
    }
  }
])

onMounted(() => {
  fetchRules()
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
          <BellRing class="w-3.5 h-3.5" />
          <span>智能到期提醒规则引擎</span>
        </div>
        <h1 class="text-xl sm:text-2xl font-bold text-[#1F2937] m-0">健康提醒周期模板</h1>
        <p class="text-sm text-[#6B7280] mt-1.5 mb-0">
          配置犬猫标准疫苗、体内/体外驱虫与体检的推荐周期，用于健康记录自动推算下次到期提醒。
        </p>
      </div>

      <div class="flex flex-wrap items-center gap-2.5 shrink-0">
        <n-tag round :bordered="false" type="success" class="tabular-nums">
          启用中 {{ enabledCount }} / {{ rules.length }} 条
        </n-tag>
        <n-button secondary :loading="loading" @click="fetchRules">
          <template #icon>
            <RefreshCw class="w-4 h-4" />
          </template>
          刷新
        </n-button>
        <n-button type="primary" @click="openCreateModal">
          <template #icon>
            <Plus class="w-4 h-4" />
          </template>
          新增周期模板
        </n-button>
      </div>
    </section>

    <!-- Filter Bar -->
    <section class="bg-white rounded-2xl border border-borderWarm shadow-soft p-4">
      <div class="flex flex-wrap items-center gap-3">
        <div class="w-full sm:w-[190px]">
          <n-select v-model:value="speciesFilter" :options="SPECIES_FILTER_OPTIONS" />
        </div>
        <div class="w-full sm:w-[190px]">
          <n-select v-model:value="recordTypeFilter" :options="RECORD_TYPE_FILTER_OPTIONS" />
        </div>
        <span class="text-xs text-[#9CA3AF] sm:ml-auto tabular-nums">
          展示 {{ filteredRules.length }} 条模板
        </span>
      </div>
    </section>

    <!-- Data Table Card -->
    <section class="bg-white rounded-2xl border border-borderWarm shadow-soft p-4 sm:p-5">
      <n-data-table
        :columns="columns"
        :data="filteredRules"
        :loading="loading"
        :row-key="(row: ReminderRule) => row.id"
        :bordered="false"
        :single-line="false"
        :scroll-x="980"
      />
    </section>

    <!-- Create / Edit Rule Modal -->
    <n-modal
      v-model:show="modalOpen"
      preset="card"
      :title="editingId !== null ? '编辑健康提醒周期模板' : '新增健康提醒周期模板'"
      :bordered="false"
      class="w-[94vw] max-w-[560px]"
      :mask-closable="false"
    >
      <n-form
        ref="formRef"
        :model="formModel"
        :rules="formRules"
        label-placement="top"
      >
        <n-form-item label="标准项目名称" path="itemName">
          <n-input
            v-model:value="formModel.itemName"
            placeholder="例如：犬狂犬疫苗年度加强、猫体内常规驱虫"
            maxlength="80"
            show-count
          />
        </n-form-item>

        <div class="grid grid-cols-1 sm:grid-cols-2 gap-x-4">
          <n-form-item label="适用物种" path="species">
            <n-select v-model:value="formModel.species" :options="FORM_SPECIES_OPTIONS" />
          </n-form-item>

          <n-form-item label="关联记录类型" path="recordType">
            <n-select v-model:value="formModel.recordType" :options="FORM_RECORD_TYPE_OPTIONS" />
          </n-form-item>
        </div>

        <div class="grid grid-cols-1 sm:grid-cols-2 gap-x-4">
          <n-form-item label="推荐间隔天数" path="intervalDays">
            <div class="w-full space-y-2">
              <n-input-number
                v-model:value="formModel.intervalDays"
                :min="1"
                :max="3650"
                :step="1"
                class="w-full"
              >
                <template #suffix>天</template>
              </n-input-number>
              <div class="flex flex-wrap gap-1.5">
                <button
                  v-for="preset in INTERVAL_PRESETS"
                  :key="preset.days"
                  type="button"
                  class="px-2 py-0.5 rounded-md text-[11px] border transition-colors cursor-pointer"
                  :class="
                    formModel.intervalDays === preset.days
                      ? 'bg-brand text-white border-brand'
                      : 'bg-[#FAF9F6] text-[#4B5563] border-borderWarm hover:border-brand/50 hover:text-brand'
                  "
                  @click="formModel.intervalDays = preset.days"
                >
                  {{ preset.label }}
                </button>
              </div>
            </div>
          </n-form-item>

          <n-form-item label="提前提醒天数" path="advanceDays">
            <n-input-number
              v-model:value="formModel.advanceDays"
              :min="0"
              :max="90"
              :step="1"
              class="w-full"
            >
              <template #suffix>天</template>
            </n-input-number>
          </n-form-item>
        </div>

        <n-form-item label="科普与提醒说明（展示在录入向导下方）" path="description">
          <n-input
            v-model:value="formModel.description"
            type="textarea"
            :autosize="{ minRows: 2, maxRows: 4 }"
            placeholder="例如：建议成年犬每年接种一次狂犬疫苗，接种前后一周暂缓洗澡。"
            maxlength="255"
            show-count
          />
        </n-form-item>

        <n-form-item label="模板启用状态">
          <div class="flex items-center gap-2.5">
            <n-switch v-model:value="formModel.enabled" />
            <span class="text-xs text-[#6B7280]">
              {{ formModel.enabled ? '启用后宠物主与管理员录入健康记录时可选用' : '停用后新记录不可选用该模板' }}
            </span>
          </div>
        </n-form-item>
      </n-form>

      <template #footer>
        <div class="flex justify-end gap-2.5">
          <n-button @click="modalOpen = false">取消</n-button>
          <n-button type="primary" :loading="saving" @click="handleSave">
            {{ editingId !== null ? '保存修改' : '立即创建' }}
          </n-button>
        </div>
      </template>
    </n-modal>
  </div>
</template>
