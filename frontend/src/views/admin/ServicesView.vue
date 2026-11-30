<script setup lang="ts">
import { computed, h, onMounted, onUnmounted, reactive, ref } from 'vue'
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
import {
  ArrowDown,
  ArrowUp,
  Cat,
  Dog,
  FolderKanban,
  Layers,
  Pencil,
  Plus,
  RefreshCw,
  RotateCcw,
  Search,
  Sparkles,
  Star,
  Trash2,
  Wand2
} from 'lucide-vue-next'
import ImageUploader from '@/components/ImageUploader.vue'
import {
  createAdminCategoryApi,
  createAdminServiceApi,
  deleteAdminCategoryApi,
  deleteAdminServiceApi,
  listAdminCategoriesApi,
  listAdminServicePricingsApi,
  listAdminServicesApi,
  saveAdminServicePricingsApi,
  updateAdminCategoryApi,
  updateAdminServiceApi
} from '@/api/admin'
import {
  APPLICABLE_SPECIES_LABELS,
  COAT_TYPE_LABELS,
  PET_SIZE_SHORT_LABELS,
  PET_SPECIES_LABELS,
  SERVICE_ITEM_TYPE_LABELS,
  SERVICE_ITEM_TYPE_TAG_TYPES,
  getEnumLabel,
  getEnumTagType,
  type ApplicableSpecies,
  type CoatType,
  type PetSizeLevel,
  type PetSpecies,
  type ServiceItemType
} from '@/types/enums'
import type { ServiceCategory, ServicePricing } from '@/types/models'
import type {
  AdminServiceItem,
  CategoryPayload,
  PricingEntryPayload,
  ServiceItemPayload
} from '@/types/workspace'

const message = useMessage()
const dialog = useDialog()

// ==================== Tabs & Core State ====================

const activeTab = ref<'services' | 'categories'>('services')
const categoriesLoading = ref<boolean>(false)
const servicesLoading = ref<boolean>(false)
const categories = ref<ServiceCategory[]>([])
const services = ref<AdminServiceItem[]>([])
const statusTogglingIds = ref<Set<number>>(new Set())

const serviceFilters = reactive<{
  categoryId: number | null
  itemType: ServiceItemType | null
  status: number | null
  keyword: string
}>({
  categoryId: null,
  itemType: null,
  status: null,
  keyword: ''
})

const categoryMap = computed<Record<number, ServiceCategory>>(() => {
  const map: Record<number, ServiceCategory> = {}
  for (const cat of categories.value) {
    map[cat.id] = cat
  }
  return map
})

const categoryOptions = computed<SelectOption[]>(() =>
  categories.value.map((cat) => ({
    label: cat.status === 1 ? cat.name : `${cat.name}（已停用）`,
    value: cat.id
  }))
)

const itemTypeOptions: SelectOption[] = [
  { label: SERVICE_ITEM_TYPE_LABELS.PACKAGE, value: 'PACKAGE' },
  { label: SERVICE_ITEM_TYPE_LABELS.ADDON, value: 'ADDON' }
]

const speciesOptions: SelectOption[] = [
  { label: APPLICABLE_SPECIES_LABELS.ALL, value: 'ALL' },
  { label: APPLICABLE_SPECIES_LABELS.DOG, value: 'DOG' },
  { label: APPLICABLE_SPECIES_LABELS.CAT, value: 'CAT' }
]

const serviceStatusOptions: SelectOption[] = [
  { label: '已上架', value: 1 },
  { label: '已下架', value: 0 }
]

const serviceStats = computed(() => {
  const total = services.value.length
  const online = services.value.filter((item) => item.status === 1).length
  const packages = services.value.filter((item) => item.itemType === 'PACKAGE').length
  const featured = services.value.filter((item) => item.isFeatured === 1).length
  return { total, online, packages, featured }
})

// ==================== Data Fetching ====================

async function fetchCategories(): Promise<void> {
  categoriesLoading.value = true
  try {
    categories.value = await listAdminCategoriesApi()
  } catch {
    // Handled by Axios interceptor
  } finally {
    categoriesLoading.value = false
  }
}

async function fetchServices(): Promise<void> {
  servicesLoading.value = true
  try {
    services.value = await listAdminServicesApi({
      categoryId: serviceFilters.categoryId ?? undefined,
      itemType: serviceFilters.itemType ?? undefined,
      status: serviceFilters.status ?? undefined,
      keyword: serviceFilters.keyword.trim() || undefined
    })
  } catch {
    // Handled by Axios interceptor
  } finally {
    servicesLoading.value = false
  }
}

function handleSearchServices(): void {
  fetchServices()
}

function handleResetServiceFilters(): void {
  serviceFilters.categoryId = null
  serviceFilters.itemType = null
  serviceFilters.status = null
  serviceFilters.keyword = ''
  fetchServices()
}

// ==================== Quick Status Toggle ====================

async function handleToggleServiceStatus(row: AdminServiceItem, nextVal: boolean): Promise<void> {
  if (statusTogglingIds.value.has(row.id)) return
  const nextSet = new Set(statusTogglingIds.value)
  nextSet.add(row.id)
  statusTogglingIds.value = nextSet

  const nextStatus = nextVal ? 1 : 0
  const payload: ServiceItemPayload = {
    categoryId: row.categoryId,
    name: row.name,
    itemType: row.itemType,
    applicableSpecies: row.applicableSpecies,
    coverUrl: row.coverUrl,
    summary: row.summary,
    serviceSteps: row.serviceSteps ?? [],
    isFeatured: row.isFeatured,
    sortOrder: row.sortOrder,
    status: nextStatus
  }

  try {
    const updated = await updateAdminServiceApi(row.id, payload)
    message.success(`「${row.name}」已${nextStatus === 1 ? '上架' : '下架'}`)
    if (serviceFilters.status !== null) {
      await fetchServices()
    } else {
      const idx = services.value.findIndex((item) => item.id === row.id)
      if (idx !== -1) {
        services.value.splice(idx, 1, updated)
      }
    }
  } catch {
    // Interceptor shows error; state stays synced with server
  } finally {
    const cleaned = new Set(statusTogglingIds.value)
    cleaned.delete(row.id)
    statusTogglingIds.value = cleaned
  }
}

// ==================== Service Create / Edit Modal ====================

const serviceModalOpen = ref<boolean>(false)
const serviceSubmitting = ref<boolean>(false)
const editingServiceId = ref<number | null>(null)
const serviceFormRef = ref<FormInst | null>(null)
const serviceCoverUrls = ref<string[]>([])
const newStepText = ref<string>('')

const serviceForm = reactive<{
  categoryId: number | null
  name: string
  itemType: ServiceItemType
  applicableSpecies: ApplicableSpecies
  summary: string
  serviceSteps: string[]
  isFeatured: number
  sortOrder: number | null
  status: number
}>({
  categoryId: null,
  name: '',
  itemType: 'PACKAGE',
  applicableSpecies: 'ALL',
  summary: '',
  serviceSteps: [],
  isFeatured: 0,
  sortOrder: 0,
  status: 1
})

const serviceFormRules: FormRules = {
  categoryId: [
    {
      required: true,
      type: 'number',
      message: '请选择所属服务分类',
      trigger: ['change', 'blur']
    }
  ],
  name: [
    { required: true, message: '请输入服务项目名称', trigger: ['blur', 'input'] },
    { max: 80, message: '服务名称不能超过 80 个字符', trigger: ['blur', 'input'] }
  ],
  itemType: [{ required: true, message: '请选择服务类型', trigger: ['change'] }],
  applicableSpecies: [{ required: true, message: '请选择适用物种', trigger: ['change'] }],
  summary: [{ max: 255, message: '服务简介不能超过 255 个字符', trigger: ['blur', 'input'] }]
}

function openCreateServiceModal(): void {
  editingServiceId.value = null
  serviceForm.categoryId = categories.value[0]?.id ?? null
  serviceForm.name = ''
  serviceForm.itemType = 'PACKAGE'
  serviceForm.applicableSpecies = 'ALL'
  serviceForm.summary = ''
  serviceForm.serviceSteps = ['健康初检与情绪安抚', '恒温SPA沐浴清洁', '精细吹干与梳毛造型']
  serviceForm.isFeatured = 0
  serviceForm.sortOrder = 0
  serviceForm.status = 1
  serviceCoverUrls.value = []
  newStepText.value = ''
  serviceModalOpen.value = true
}

function openEditServiceModal(row: AdminServiceItem): void {
  editingServiceId.value = row.id
  serviceForm.categoryId = row.categoryId
  serviceForm.name = row.name
  serviceForm.itemType = row.itemType
  serviceForm.applicableSpecies = row.applicableSpecies
  serviceForm.summary = row.summary ?? ''
  serviceForm.serviceSteps = [...(row.serviceSteps ?? [])]
  serviceForm.isFeatured = row.isFeatured ?? 0
  serviceForm.sortOrder = row.sortOrder ?? 0
  serviceForm.status = row.status ?? 1
  serviceCoverUrls.value = row.coverUrl ? [row.coverUrl] : []
  newStepText.value = ''
  serviceModalOpen.value = true
}

function addServiceStep(): void {
  const trimmed = newStepText.value.trim()
  if (!trimmed) {
    serviceForm.serviceSteps.push('')
    return
  }
  serviceForm.serviceSteps.push(trimmed)
  newStepText.value = ''
}

function removeServiceStep(index: number): void {
  serviceForm.serviceSteps.splice(index, 1)
}

function moveServiceStep(index: number, delta: -1 | 1): void {
  const target = index + delta
  if (target < 0 || target >= serviceForm.serviceSteps.length) return
  const list = [...serviceForm.serviceSteps]
  const current = list[index]
  list[index] = list[target]
  list[target] = current
  serviceForm.serviceSteps = list
}

async function handleSubmitService(): Promise<void> {
  try {
    await serviceFormRef.value?.validate()
  } catch {
    return
  }

  if (serviceForm.categoryId === null) {
    message.warning('请先创建或选择所属服务分类')
    return
  }

  const cleanedSteps = serviceForm.serviceSteps.map((s) => s.trim()).filter(Boolean)
  const payload: ServiceItemPayload = {
    categoryId: serviceForm.categoryId,
    name: serviceForm.name.trim(),
    itemType: serviceForm.itemType,
    applicableSpecies: serviceForm.applicableSpecies,
    coverUrl: serviceCoverUrls.value[0] ?? null,
    summary: serviceForm.summary.trim() || null,
    serviceSteps: cleanedSteps,
    isFeatured: serviceForm.isFeatured,
    sortOrder: serviceForm.sortOrder ?? 0,
    status: serviceForm.status
  }

  serviceSubmitting.value = true
  try {
    if (editingServiceId.value !== null) {
      await updateAdminServiceApi(editingServiceId.value, payload)
      message.success('服务项目已更新')
    } else {
      await createAdminServiceApi(payload)
      message.success('服务项目已创建，请继续配置阶梯定价矩阵')
    }
    serviceModalOpen.value = false
    await fetchServices()
  } catch {
    // Handled by interceptor
  } finally {
    serviceSubmitting.value = false
  }
}

function confirmDeleteService(row: AdminServiceItem): void {
  dialog.warning({
    title: '确认删除服务项目',
    content: `确定要删除服务「${row.name}」吗？删除后前台商城将不再展示该项目。`,
    positiveText: '确认删除',
    negativeText: '取消',
    onPositiveClick: async () => {
      try {
        await deleteAdminServiceApi(row.id)
        message.success(`服务「${row.name}」已删除`)
        await fetchServices()
      } catch {
        // Handled by interceptor
      }
    }
  })
}

// ==================== Tiered Pricing Matrix Drawer ====================

interface PricingMatrixRow {
  key: string
  species: PetSpecies
  sizeLevel: PetSizeLevel
  coatType: CoatType
  enabled: boolean
  price: number | null
  durationMinutes: number | null
}

const DOG_SIZES: PetSizeLevel[] = ['SMALL', 'MEDIUM', 'LARGE']
const CAT_SIZES: PetSizeLevel[] = ['SMALL', 'MEDIUM', 'LARGE']
const COAT_TYPES: CoatType[] = ['SHORT', 'LONG']

const pricingDrawerOpen = ref<boolean>(false)
const pricingLoading = ref<boolean>(false)
const pricingSaving = ref<boolean>(false)
const pricingService = ref<AdminServiceItem | null>(null)
const pricingRows = ref<PricingMatrixRow[]>([])

const quickFillForm = reactive<{
  basePrice: number | null
  baseDuration: number | null
}>({
  basePrice: 88,
  baseDuration: 60
})

const viewportWidth = ref<number>(typeof window !== 'undefined' ? window.innerWidth : 1280)

function handleViewportResize(): void {
  viewportWidth.value = window.innerWidth
}

const pricingDrawerWidth = computed<number>(() =>
  Math.min(820, Math.max(360, viewportWidth.value - 32))
)

const enabledPricingCount = computed<number>(
  () => pricingRows.value.filter((row) => row.enabled).length
)

function buildMatrixSkeleton(applicableSpecies: ApplicableSpecies): PricingMatrixRow[] {
  const rows: PricingMatrixRow[] = []
  const speciesList: PetSpecies[] =
    applicableSpecies === 'DOG'
      ? ['DOG']
      : applicableSpecies === 'CAT'
        ? ['CAT']
        : ['DOG', 'CAT']

  for (const species of speciesList) {
    const sizes = species === 'DOG' ? DOG_SIZES : CAT_SIZES
    for (const sizeLevel of sizes) {
      for (const coatType of COAT_TYPES) {
        rows.push({
          key: `${species}:${sizeLevel}:${coatType}`,
          species,
          sizeLevel,
          coatType,
          enabled: false,
          price: null,
          durationMinutes: null
        })
      }
    }
  }
  return rows
}

async function openPricingDrawer(row: AdminServiceItem): Promise<void> {
  pricingService.value = row
  pricingDrawerOpen.value = true
  pricingLoading.value = true

  quickFillForm.basePrice = row.itemType === 'PACKAGE' ? 88 : 38
  quickFillForm.baseDuration = row.itemType === 'PACKAGE' ? 60 : 20

  const skeleton = buildMatrixSkeleton(row.applicableSpecies)
  pricingRows.value = skeleton

  try {
    const existingList: ServicePricing[] = await listAdminServicePricingsApi(row.id)
    const existingMap = new Map<string, ServicePricing>()
    for (const item of existingList) {
      existingMap.set(`${item.species}:${item.sizeLevel}:${item.coatType}`, item)
    }

    pricingRows.value = skeleton.map((tpl) => {
      const matched = existingMap.get(tpl.key)
      if (!matched) return tpl
      return {
        ...tpl,
        enabled: matched.enabled === 1,
        price: Number(matched.price),
        durationMinutes: matched.durationMinutes
      }
    })
  } catch {
    // Handled by interceptor
  } finally {
    pricingLoading.value = false
  }
}

function roundToStep5(minutes: number): number {
  const rounded = Math.round(minutes / 5) * 5
  return Math.min(480, Math.max(5, rounded))
}

function handleQuickFillPricing(): void {
  const basePrice = quickFillForm.basePrice
  const baseDuration = quickFillForm.baseDuration

  if (basePrice === null || basePrice < 0.01) {
    message.warning('请输入大于等于 0.01 元的基准售价')
    return
  }
  if (baseDuration === null || baseDuration < 5 || baseDuration > 480) {
    message.warning('请输入 5~480 分钟范围内的基准耗时')
    return
  }

  const sizePriceFactor: Record<PetSizeLevel, number> = {
    SMALL: 1,
    MEDIUM: 1.3,
    LARGE: 1.65
  }
  const coatPriceFactor: Record<CoatType, number> = {
    SHORT: 1,
    LONG: 1.2
  }
  const durationUnit = baseDuration <= 25 ? 5 : 15
  const sizeDurationSteps: Record<PetSizeLevel, number> = {
    SMALL: 0,
    MEDIUM: 1,
    LARGE: 2
  }
  const coatDurationSteps: Record<CoatType, number> = {
    SHORT: 0,
    LONG: 1
  }

  pricingRows.value = pricingRows.value.map((row) => {
    const rawPrice = basePrice * sizePriceFactor[row.sizeLevel] * coatPriceFactor[row.coatType]
    const computedPrice =
      basePrice >= 20 ? Math.max(0.01, Math.round(rawPrice)) : Number(Math.max(0.01, rawPrice).toFixed(2))
    const computedDuration = roundToStep5(
      baseDuration + (sizeDurationSteps[row.sizeLevel] + coatDurationSteps[row.coatType]) * durationUnit
    )

    return {
      ...row,
      enabled: true,
      price: computedPrice,
      durationMinutes: computedDuration
    }
  })

  message.success(`已按基准价 ¥${basePrice} / ${baseDuration}分钟 自动填充全部 ${pricingRows.value.length} 项规格`)
}

function setAllPricingEnabled(enabled: boolean): void {
  pricingRows.value = pricingRows.value.map((row) => ({ ...row, enabled }))
}

function formatMatrixRowLabel(row: PricingMatrixRow): string {
  return `${PET_SPECIES_LABELS[row.species]} · ${PET_SIZE_SHORT_LABELS[row.sizeLevel]} · ${COAT_TYPE_LABELS[row.coatType]}`
}

async function handleSavePricingMatrix(): Promise<void> {
  if (!pricingService.value) return

  const validEntries: PricingEntryPayload[] = []

  for (const row of pricingRows.value) {
    const hasValidPrice = row.price !== null && !Number.isNaN(row.price) && row.price >= 0.01
    const hasValidDuration =
      row.durationMinutes !== null &&
      !Number.isNaN(row.durationMinutes) &&
      row.durationMinutes >= 5 &&
      row.durationMinutes <= 480

    if (row.enabled) {
      if (!hasValidPrice || !hasValidDuration) {
        message.warning(
          `请完善已启用规格「${formatMatrixRowLabel(row)}」的售价（≥0.01元）与耗时（5~480分钟）`
        )
        return
      }
      validEntries.push({
        species: row.species,
        sizeLevel: row.sizeLevel,
        coatType: row.coatType,
        price: Number(row.price!.toFixed(2)),
        durationMinutes: Math.round(row.durationMinutes!),
        enabled: 1
      })
    } else if (hasValidPrice && hasValidDuration) {
      validEntries.push({
        species: row.species,
        sizeLevel: row.sizeLevel,
        coatType: row.coatType,
        price: Number(row.price!.toFixed(2)),
        durationMinutes: Math.round(row.durationMinutes!),
        enabled: 0
      })
    }
  }

  if (validEntries.length === 0) {
    message.warning('请至少启用并填写一条有效的阶梯定价规则后再保存')
    return
  }

  pricingSaving.value = true
  try {
    await saveAdminServicePricingsApi(pricingService.value.id, { pricings: validEntries })
    message.success(`「${pricingService.value.name}」阶梯定价矩阵已保存`)
    pricingDrawerOpen.value = false
  } catch {
    // Handled by interceptor
  } finally {
    pricingSaving.value = false
  }
}

// ==================== Service Table Columns ====================

const serviceColumns = computed<DataTableColumns<AdminServiceItem>>(() => [
  {
    title: '服务项目',
    key: 'name',
    minWidth: 260,
    render(row) {
      return h('div', { class: 'flex items-center gap-3 py-1' }, [
        row.coverUrl
          ? h('img', {
              src: row.coverUrl,
              alt: row.name,
              class: 'w-12 h-12 rounded-xl object-cover border border-borderWarm shrink-0 bg-[#FAF9F6]'
            })
          : h(
              'div',
              {
                class:
                  'w-12 h-12 rounded-xl bg-brand-surface text-brand flex items-center justify-center shrink-0 border border-brand/15'
              },
              [h(Sparkles, { class: 'w-5 h-5' })]
            ),
        h('div', { class: 'min-w-0 flex-1' }, [
          h('div', { class: 'flex items-center gap-1.5 flex-wrap' }, [
            h('span', { class: 'font-semibold text-[#1F2937] text-sm truncate' }, row.name),
            row.isFeatured === 1
              ? h(
                  'span',
                  {
                    class:
                      'inline-flex items-center gap-0.5 px-2 py-0.5 rounded-full text-[11px] font-semibold bg-apricot-surface text-[#C86E22]'
                  },
                  [h(Star, { class: 'w-3 h-3 fill-current' }), '首页推荐']
                )
              : null
          ]),
          h(
            'div',
            { class: 'text-xs text-[#6B7280] mt-0.5 truncate max-w-[260px]' },
            row.summary || '暂无简介描述'
          )
        ])
      ])
    }
  },
  {
    title: '所属分类',
    key: 'categoryId',
    width: 130,
    render(row) {
      const cat = categoryMap.value[row.categoryId]
      return h(
        'span',
        { class: 'text-sm text-[#374151] font-medium' },
        cat ? cat.name : `分类 #${row.categoryId}`
      )
    }
  },
  {
    title: '类型',
    key: 'itemType',
    width: 110,
    render(row) {
      return h(
        NTag,
        {
          size: 'small',
          round: true,
          bordered: false,
          type: getEnumTagType(SERVICE_ITEM_TYPE_TAG_TYPES, row.itemType)
        },
        { default: () => getEnumLabel(SERVICE_ITEM_TYPE_LABELS, row.itemType) }
      )
    }
  },
  {
    title: '适用物种',
    key: 'applicableSpecies',
    width: 115,
    render(row) {
      const tagType =
        row.applicableSpecies === 'DOG'
          ? 'info'
          : row.applicableSpecies === 'CAT'
            ? 'warning'
            : 'default'
      return h(
        NTag,
        { size: 'small', round: true, bordered: false, type: tagType },
        { default: () => getEnumLabel(APPLICABLE_SPECIES_LABELS, row.applicableSpecies) }
      )
    }
  },
  {
    title: '排序',
    key: 'sortOrder',
    width: 78,
    align: 'center',
    render(row) {
      return h('span', { class: 'text-xs font-medium text-[#6B7280] tabular-nums' }, row.sortOrder)
    }
  },
  {
    title: '上架状态',
    key: 'status',
    width: 110,
    render(row) {
      return h('div', { class: 'flex items-center gap-2' }, [
        h(NSwitch, {
          size: 'small',
          value: row.status === 1,
          loading: statusTogglingIds.value.has(row.id),
          onUpdateValue: (val: boolean) => handleToggleServiceStatus(row, val)
        }),
        h(
          'span',
          {
            class:
              row.status === 1
                ? 'text-xs font-medium text-[#059669]'
                : 'text-xs font-medium text-[#9CA3AF]'
          },
          row.status === 1 ? '上架' : '下架'
        )
      ])
    }
  },
  {
    title: '操作',
    key: 'actions',
    width: 220,
    fixed: 'right',
    render(row) {
      return h('div', { class: 'flex items-center gap-1.5 flex-wrap' }, [
        h(
          NButton,
          {
            size: 'tiny',
            type: 'primary',
            secondary: true,
            onClick: () => openPricingDrawer(row)
          },
          { default: () => '阶梯定价' }
        ),
        h(
          NButton,
          {
            size: 'tiny',
            quaternary: true,
            type: 'primary',
            onClick: () => openEditServiceModal(row)
          },
          { default: () => '编辑' }
        ),
        h(
          NButton,
          {
            size: 'tiny',
            quaternary: true,
            type: 'error',
            onClick: () => confirmDeleteService(row)
          },
          { default: () => '删除' }
        )
      ])
    }
  }
])

// ==================== Category Create / Edit Modal & Table ====================

const categoryModalOpen = ref<boolean>(false)
const categorySubmitting = ref<boolean>(false)
const editingCategoryId = ref<number | null>(null)
const categoryFormRef = ref<FormInst | null>(null)

const categoryForm = reactive<{
  name: string
  icon: string
  sortOrder: number | null
  status: number
}>({
  name: '',
  icon: '',
  sortOrder: 0,
  status: 1
})

const categoryFormRules: FormRules = {
  name: [
    { required: true, message: '请输入服务分类名称', trigger: ['blur', 'input'] },
    { max: 50, message: '分类名称不能超过 50 个字符', trigger: ['blur', 'input'] }
  ],
  icon: [{ max: 50, message: '图标标识不能超过 50 个字符', trigger: ['blur', 'input'] }]
}

function openCreateCategoryModal(): void {
  editingCategoryId.value = null
  categoryForm.name = ''
  categoryForm.icon = ''
  categoryForm.sortOrder = (categories.value.length + 1) * 10
  categoryForm.status = 1
  categoryModalOpen.value = true
}

function openEditCategoryModal(row: ServiceCategory): void {
  editingCategoryId.value = row.id
  categoryForm.name = row.name
  categoryForm.icon = row.icon ?? ''
  categoryForm.sortOrder = row.sortOrder ?? 0
  categoryForm.status = row.status ?? 1
  categoryModalOpen.value = true
}

async function handleSubmitCategory(): Promise<void> {
  try {
    await categoryFormRef.value?.validate()
  } catch {
    return
  }

  const payload: CategoryPayload = {
    name: categoryForm.name.trim(),
    icon: categoryForm.icon.trim() || null,
    sortOrder: categoryForm.sortOrder ?? 0,
    status: categoryForm.status
  }

  categorySubmitting.value = true
  try {
    if (editingCategoryId.value !== null) {
      await updateAdminCategoryApi(editingCategoryId.value, payload)
      message.success('服务分类已更新')
    } else {
      await createAdminCategoryApi(payload)
      message.success('服务分类已创建')
    }
    categoryModalOpen.value = false
    await fetchCategories()
  } catch {
    // Handled by interceptor
  } finally {
    categorySubmitting.value = false
  }
}

function confirmDeleteCategory(row: ServiceCategory): void {
  dialog.warning({
    title: '确认删除服务分类',
    content: `确定要删除分类「${row.name}」吗？若该分类下仍有服务项目，请先迁移或删除对应服务。`,
    positiveText: '确认删除',
    negativeText: '取消',
    onPositiveClick: async () => {
      try {
        await deleteAdminCategoryApi(row.id)
        message.success(`分类「${row.name}」已删除`)
        await fetchCategories()
      } catch {
        // Handled by interceptor
      }
    }
  })
}

const categoryColumns = computed<DataTableColumns<ServiceCategory>>(() => [
  {
    title: 'ID',
    key: 'id',
    width: 80,
    render(row) {
      return h('span', { class: 'text-xs text-[#6B7280] tabular-nums' }, `#${row.id}`)
    }
  },
  {
    title: '分类名称',
    key: 'name',
    minWidth: 180,
    render(row) {
      return h('div', { class: 'flex items-center gap-2' }, [
        h(
          'div',
          {
            class:
              'w-8 h-8 rounded-lg bg-brand-surface text-brand flex items-center justify-center shrink-0'
          },
          [h(FolderKanban, { class: 'w-4 h-4' })]
        ),
        h('span', { class: 'font-semibold text-[#1F2937] text-sm' }, row.name)
      ])
    }
  },
  {
    title: '图标标识',
    key: 'icon',
    width: 160,
    render(row) {
      return row.icon
        ? h(
            'code',
            { class: 'px-2 py-0.5 rounded-md bg-[#FAF9F6] border border-borderWarm text-xs text-[#4B5563]' },
            row.icon
          )
        : h('span', { class: 'text-xs text-[#9CA3AF]' }, '未设置')
    }
  },
  {
    title: '排序权重',
    key: 'sortOrder',
    width: 110,
    align: 'center',
    render(row) {
      return h('span', { class: 'text-sm font-medium text-[#374151] tabular-nums' }, row.sortOrder)
    }
  },
  {
    title: '状态',
    key: 'status',
    width: 110,
    render(row) {
      return h(
        NTag,
        {
          size: 'small',
          round: true,
          bordered: false,
          type: row.status === 1 ? 'success' : 'default'
        },
        { default: () => (row.status === 1 ? '启用中' : '已停用') }
      )
    }
  },
  {
    title: '操作',
    key: 'actions',
    width: 150,
    fixed: 'right',
    render(row) {
      return h('div', { class: 'flex items-center gap-1.5' }, [
        h(
          NButton,
          {
            size: 'tiny',
            quaternary: true,
            type: 'primary',
            onClick: () => openEditCategoryModal(row)
          },
          {
            icon: () => h(Pencil, { class: 'w-3.5 h-3.5' }),
            default: () => '编辑'
          }
        ),
        h(
          NButton,
          {
            size: 'tiny',
            quaternary: true,
            type: 'error',
            onClick: () => confirmDeleteCategory(row)
          },
          {
            icon: () => h(Trash2, { class: 'w-3.5 h-3.5' }),
            default: () => '删除'
          }
        )
      ])
    }
  }
])

onMounted(async () => {
  window.addEventListener('resize', handleViewportResize)
  await Promise.all([fetchCategories(), fetchServices()])
})

onUnmounted(() => {
  window.removeEventListener('resize', handleViewportResize)
})
</script>

<template>
  <div class="space-y-5">
    <!-- Top Overview Header -->
    <section
      class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 sm:p-6 flex flex-col lg:flex-row lg:items-center justify-between gap-4"
    >
      <div>
        <div
          class="inline-flex items-center gap-1.5 text-xs font-semibold text-brand bg-brand-surface px-3 py-1 rounded-full mb-2"
        >
          <Sparkles class="w-3.5 h-3.5" />
          <span>商品目录与精细化定价中心</span>
        </div>
        <h1 class="text-xl sm:text-2xl font-bold text-[#1F2937] m-0">服务项目与阶梯定价管理</h1>
        <p class="text-sm text-[#6B7280] mt-1.5 mb-0">
          维护门店主套餐、加项护理与服务分类，按物种 × 体型 × 毛长配置精准的阶梯售价与洗护时长。
        </p>
      </div>

      <div class="grid grid-cols-2 sm:grid-cols-4 gap-2.5 shrink-0">
        <div class="px-3.5 py-2.5 rounded-xl bg-[#FAF9F6] border border-borderWarm">
          <div class="text-[11px] text-[#6B7280]">服务总数</div>
          <div class="text-lg font-bold text-[#1F2937] tabular-nums mt-0.5">
            {{ serviceStats.total }}
          </div>
        </div>
        <div class="px-3.5 py-2.5 rounded-xl bg-brand-surface/50 border border-brand/20">
          <div class="text-[11px] text-brand font-medium">已上架</div>
          <div class="text-lg font-bold text-brand tabular-nums mt-0.5">
            {{ serviceStats.online }}
          </div>
        </div>
        <div class="px-3.5 py-2.5 rounded-xl bg-[#FAF9F6] border border-borderWarm">
          <div class="text-[11px] text-[#6B7280]">主套餐</div>
          <div class="text-lg font-bold text-[#1F2937] tabular-nums mt-0.5">
            {{ serviceStats.packages }}
          </div>
        </div>
        <div class="px-3.5 py-2.5 rounded-xl bg-apricot-surface/70 border border-apricot/30">
          <div class="text-[11px] text-[#C86E22] font-medium">首页推荐</div>
          <div class="text-lg font-bold text-[#C86E22] tabular-nums mt-0.5">
            {{ serviceStats.featured }}
          </div>
        </div>
      </div>
    </section>

    <!-- Main Tabs Card -->
    <section class="bg-white rounded-2xl border border-borderWarm shadow-soft overflow-hidden">
      <div class="px-5 pt-3 border-b border-borderWarm">
        <n-tabs v-model:value="activeTab" type="line" :animated="false">
          <n-tab name="services">
            <div class="flex items-center gap-1.5">
              <Layers class="w-4 h-4" />
              <span>服务项目与阶梯定价</span>
            </div>
          </n-tab>
          <n-tab name="categories">
            <div class="flex items-center gap-1.5">
              <FolderKanban class="w-4 h-4" />
              <span>服务分类管理（{{ categories.length }}）</span>
            </div>
          </n-tab>
        </n-tabs>
      </div>

      <!-- Tab 1: Services & Tiered Pricing -->
      <div v-if="activeTab === 'services'" class="p-5 space-y-4">
        <!-- Filter Toolbar -->
        <div class="flex flex-wrap items-center justify-between gap-3">
          <div class="flex flex-wrap items-center gap-2">
            <n-select
              v-model:value="serviceFilters.categoryId"
              :options="categoryOptions"
              placeholder="全部服务分类"
              clearable
              :style="{ width: '148px' }"
              @update:value="handleSearchServices"
            />
            <n-select
              v-model:value="serviceFilters.itemType"
              :options="itemTypeOptions"
              placeholder="服务类型"
              clearable
              :style="{ width: '116px' }"
              @update:value="handleSearchServices"
            />
            <n-select
              v-model:value="serviceFilters.status"
              :options="serviceStatusOptions"
              placeholder="上架状态"
              clearable
              :style="{ width: '108px' }"
              @update:value="handleSearchServices"
            />
            <n-input
              v-model:value="serviceFilters.keyword"
              placeholder="搜索服务名称 / 简介"
              clearable
              :style="{ width: '210px' }"
              @keyup.enter="handleSearchServices"
              @clear="handleSearchServices"
            >
              <template #prefix>
                <Search class="w-4 h-4 text-[#9CA3AF]" />
              </template>
            </n-input>
            <n-button type="primary" secondary @click="handleSearchServices">查询</n-button>
            <n-button quaternary @click="handleResetServiceFilters">
              <template #icon>
                <RotateCcw class="w-3.5 h-3.5" />
              </template>
              重置
            </n-button>
          </div>

          <div class="flex items-center gap-2 shrink-0">
            <n-button secondary :loading="servicesLoading" @click="fetchServices">
              <template #icon>
                <RefreshCw class="w-4 h-4" />
              </template>
              刷新
            </n-button>
            <n-button type="primary" @click="openCreateServiceModal">
              <template #icon>
                <Plus class="w-4 h-4" />
              </template>
              新增服务项目
            </n-button>
          </div>
        </div>

        <!-- Services Data Table -->
        <n-data-table
          :columns="serviceColumns"
          :data="services"
          :loading="servicesLoading"
          :row-key="(row: AdminServiceItem) => row.id"
          :bordered="false"
          :scroll-x="960"
          striped
        />
      </div>

      <!-- Tab 2: Service Categories -->
      <div v-else class="p-5 space-y-4">
        <div class="flex flex-wrap items-center justify-between gap-3">
          <div class="text-sm text-[#6B7280]">
            分类按「排序权重」升序展示于前台服务目录，含有关联服务的分类不可直接删除。
          </div>
          <div class="flex items-center gap-2 shrink-0">
            <n-button secondary :loading="categoriesLoading" @click="fetchCategories">
              <template #icon>
                <RefreshCw class="w-4 h-4" />
              </template>
              刷新
            </n-button>
            <n-button type="primary" @click="openCreateCategoryModal">
              <template #icon>
                <Plus class="w-4 h-4" />
              </template>
              新增服务分类
            </n-button>
          </div>
        </div>

        <n-data-table
          :columns="categoryColumns"
          :data="categories"
          :loading="categoriesLoading"
          :row-key="(row: ServiceCategory) => row.id"
          :bordered="false"
          :scroll-x="760"
          striped
        />
      </div>
    </section>

    <!-- Create / Edit Service Modal -->
    <n-modal
      v-model:show="serviceModalOpen"
      preset="card"
      :title="editingServiceId !== null ? '编辑服务项目' : '新增服务项目'"
      class="max-w-[94vw] sm:max-w-[680px]"
      :bordered="false"
      :mask-closable="false"
    >
      <n-form
        ref="serviceFormRef"
        :model="serviceForm"
        :rules="serviceFormRules"
        label-placement="top"
      >
        <div class="grid grid-cols-1 sm:grid-cols-2 gap-x-4">
          <n-form-item label="所属分类" path="categoryId">
            <n-select
              v-model:value="serviceForm.categoryId"
              :options="categoryOptions"
              placeholder="请选择所属分类"
            />
          </n-form-item>

          <n-form-item label="服务名称" path="name">
            <n-input
              v-model:value="serviceForm.name"
              placeholder="例如：深层柔顺SPA精致洗护"
              maxlength="80"
              show-count
            />
          </n-form-item>

          <n-form-item label="服务类型" path="itemType">
            <n-radio-group v-model:value="serviceForm.itemType">
              <n-radio-button value="PACKAGE">主套餐</n-radio-button>
              <n-radio-button value="ADDON">加项护理</n-radio-button>
            </n-radio-group>
          </n-form-item>

          <n-form-item label="适用物种" path="applicableSpecies">
            <n-select
              v-model:value="serviceForm.applicableSpecies"
              :options="speciesOptions"
              placeholder="请选择适用物种"
            />
          </n-form-item>
        </div>

        <n-form-item label="服务封面图">
          <ImageUploader
            v-model="serviceCoverUrls"
            biz-type="service"
            :max-count="1"
            hint="建议上传 4:3 或 1:1 清晰实拍图（JPG/PNG/WEBP，≤5MB）"
          />
        </n-form-item>

        <n-form-item label="服务简介" path="summary">
          <n-input
            v-model:value="serviceForm.summary"
            type="textarea"
            :rows="2"
            maxlength="255"
            show-count
            placeholder="简明介绍服务亮点、使用洗护产品及适用场景"
          />
        </n-form-item>

        <n-form-item label="标准服务步骤">
          <div class="w-full space-y-2">
            <div
              v-if="serviceForm.serviceSteps.length > 0"
              class="space-y-2 p-3 rounded-xl bg-[#FAF9F6] border border-borderWarm"
            >
              <div
                v-for="(step, idx) in serviceForm.serviceSteps"
                :key="idx"
                class="flex items-center gap-2"
              >
                <span
                  class="w-6 h-6 rounded-full bg-brand-surface text-brand text-xs font-semibold flex items-center justify-center shrink-0 tabular-nums"
                >
                  {{ idx + 1 }}
                </span>
                <n-input
                  :value="step"
                  size="small"
                  placeholder="输入该步骤操作说明"
                  @update:value="(val: string) => { serviceForm.serviceSteps[idx] = val }"
                />
                <n-button
                  size="tiny"
                  quaternary
                  :disabled="idx === 0"
                  aria-label="上移步骤"
                  @click="moveServiceStep(idx, -1)"
                >
                  <template #icon>
                    <ArrowUp class="w-3.5 h-3.5" />
                  </template>
                </n-button>
                <n-button
                  size="tiny"
                  quaternary
                  :disabled="idx === serviceForm.serviceSteps.length - 1"
                  aria-label="下移步骤"
                  @click="moveServiceStep(idx, 1)"
                >
                  <template #icon>
                    <ArrowDown class="w-3.5 h-3.5" />
                  </template>
                </n-button>
                <n-button
                  size="tiny"
                  quaternary
                  type="error"
                  aria-label="删除步骤"
                  @click="removeServiceStep(idx)"
                >
                  <template #icon>
                    <Trash2 class="w-3.5 h-3.5" />
                  </template>
                </n-button>
              </div>
            </div>

            <div class="flex items-center gap-2">
              <n-input
                v-model:value="newStepText"
                size="small"
                placeholder="输入新步骤内容后回车或点击添加，如：耳道清洁与指甲修剪"
                @keyup.enter.prevent="addServiceStep"
              />
              <n-button size="small" secondary type="primary" @click="addServiceStep">
                <template #icon>
                  <Plus class="w-3.5 h-3.5" />
                </template>
                添加步骤
              </n-button>
            </div>
          </div>
        </n-form-item>

        <div class="grid grid-cols-1 sm:grid-cols-3 gap-4 pt-1">
          <n-form-item label="排序权重（越小越靠前）" path="sortOrder">
            <n-input-number
              v-model:value="serviceForm.sortOrder"
              :min="0"
              :max="9999"
              class="w-full"
            />
          </n-form-item>

          <n-form-item label="首页推荐展示">
            <div class="flex items-center gap-2.5 h-8">
              <n-switch
                :value="serviceForm.isFeatured === 1"
                @update:value="(v: boolean) => { serviceForm.isFeatured = v ? 1 : 0 }"
              />
              <span class="text-xs text-[#6B7280]">
                {{ serviceForm.isFeatured === 1 ? '已推荐至首页' : '常规列表展示' }}
              </span>
            </div>
          </n-form-item>

          <n-form-item label="上架状态">
            <div class="flex items-center gap-2.5 h-8">
              <n-switch
                :value="serviceForm.status === 1"
                @update:value="(v: boolean) => { serviceForm.status = v ? 1 : 0 }"
              />
              <span class="text-xs text-[#6B7280]">
                {{ serviceForm.status === 1 ? '立即上架可预约' : '暂不上架' }}
              </span>
            </div>
          </n-form-item>
        </div>
      </n-form>

      <template #footer>
        <div class="flex justify-end gap-2.5">
          <n-button @click="serviceModalOpen = false">取消</n-button>
          <n-button type="primary" :loading="serviceSubmitting" @click="handleSubmitService">
            {{ editingServiceId !== null ? '保存修改' : '确认创建' }}
          </n-button>
        </div>
      </template>
    </n-modal>

    <!-- Tiered Pricing Matrix Drawer -->
    <n-drawer
      v-model:show="pricingDrawerOpen"
      placement="right"
      :width="pricingDrawerWidth"
      :mask-closable="!pricingSaving"
    >
      <n-drawer-content :native-scrollbar="false">
        <template #header>
          <div class="flex items-center gap-2.5">
            <span class="font-bold text-[#1F2937]">阶梯定价矩阵配置</span>
            <n-tag
              v-if="pricingService"
              size="small"
              round
              :bordered="false"
              :type="getEnumTagType(SERVICE_ITEM_TYPE_TAG_TYPES, pricingService.itemType)"
            >
              {{ getEnumLabel(SERVICE_ITEM_TYPE_LABELS, pricingService.itemType) }}
            </n-tag>
          </div>
        </template>

        <div v-if="pricingService" class="space-y-4">
          <!-- Selected Service Summary -->
          <div class="p-4 rounded-2xl bg-[#FAF9F6] border border-borderWarm flex flex-wrap items-center justify-between gap-3">
            <div class="flex items-center gap-3 min-w-0">
              <img
                v-if="pricingService.coverUrl"
                :src="pricingService.coverUrl"
                :alt="pricingService.name"
                class="w-12 h-12 rounded-xl object-cover border border-borderWarm shrink-0"
              />
              <div
                v-else
                class="w-12 h-12 rounded-xl bg-brand-surface text-brand flex items-center justify-center shrink-0"
              >
                <Sparkles class="w-5 h-5" />
              </div>
              <div class="min-w-0">
                <div class="font-bold text-[#1F2937] text-base truncate">
                  {{ pricingService.name }}
                </div>
                <div class="flex items-center gap-2 mt-0.5 text-xs text-[#6B7280]">
                  <span>适用范围：{{ getEnumLabel(APPLICABLE_SPECIES_LABELS, pricingService.applicableSpecies) }}</span>
                  <span>·</span>
                  <span class="tabular-nums">
                    已启用 <strong class="text-brand">{{ enabledPricingCount }}</strong> / {{ pricingRows.length }} 档规格
                  </span>
                </div>
              </div>
            </div>

            <div class="flex items-center gap-1.5">
              <n-button size="tiny" secondary @click="setAllPricingEnabled(true)">
                全部启用
              </n-button>
              <n-button size="tiny" quaternary @click="setAllPricingEnabled(false)">
                全部停用
              </n-button>
            </div>
          </div>

          <!-- Quick Base Price Auto-Fill Helper Bar -->
          <div class="p-4 rounded-2xl bg-brand-surface/45 border border-brand/25 space-y-3">
            <div class="flex items-center gap-1.5 text-sm font-semibold text-brand">
              <Wand2 class="w-4 h-4" />
              <span>按基准价一键递增填充</span>
            </div>
            <div class="flex flex-wrap items-end gap-3">
              <div class="w-40">
                <div class="text-xs text-[#4B5563] mb-1">小型短毛基准价（元）</div>
                <n-input-number
                  v-model:value="quickFillForm.basePrice"
                  :min="0.01"
                  :precision="2"
                  :step="10"
                  size="small"
                >
                  <template #prefix>¥</template>
                </n-input-number>
              </div>
              <div class="w-40">
                <div class="text-xs text-[#4B5563] mb-1">小型短毛基准耗时（分）</div>
                <n-input-number
                  v-model:value="quickFillForm.baseDuration"
                  :min="5"
                  :max="480"
                  :step="5"
                  size="small"
                >
                  <template #suffix>分</template>
                </n-input-number>
              </div>
              <n-button type="primary" size="small" @click="handleQuickFillPricing">
                一键递增填充
              </n-button>
            </div>
            <div class="text-[11px] text-[#4B5563] leading-relaxed">
              递增规则：售价以小型短毛为 1.0x，中型 ×1.30、大型 ×1.65，长毛在此基础上 ×1.20；耗时按 5 分钟步进自动递增并启用全部规格，填充后可逐行微调。
            </div>
          </div>

          <!-- Matrix Loading Skeleton -->
          <div v-if="pricingLoading" class="space-y-2.5">
            <n-skeleton v-for="i in 6" :key="i" height="52px" :sharp="false" class="rounded-xl" />
          </div>

          <!-- Matrix Table -->
          <div v-else class="overflow-x-auto rounded-2xl border border-borderWarm">
            <table class="w-full border-collapse text-sm min-w-[560px]">
              <thead>
                <tr class="bg-[#FAF9F6] text-xs font-semibold text-[#6B7280] border-b border-borderWarm">
                  <th class="text-left py-3 px-3.5">适用规格（物种 / 体型 / 毛长）</th>
                  <th class="text-center py-3 px-2.5 w-20">启用</th>
                  <th class="text-left py-3 px-3 w-44">售价（元）</th>
                  <th class="text-left py-3 px-3 w-44">预计耗时（分钟）</th>
                </tr>
              </thead>
              <tbody>
                <tr
                  v-for="row in pricingRows"
                  :key="row.key"
                  class="border-b border-borderWarm last:border-b-0 transition-colors"
                  :class="row.enabled ? 'bg-white' : 'bg-[#FAF9F6]/70 opacity-75'"
                >
                  <td class="py-2.5 px-3.5">
                    <div class="flex items-center gap-2">
                      <span
                        class="w-7 h-7 rounded-lg flex items-center justify-center shrink-0"
                        :class="
                          row.species === 'DOG'
                            ? 'bg-brand-surface text-brand'
                            : 'bg-apricot-surface text-[#C86E22]'
                        "
                      >
                        <Dog v-if="row.species === 'DOG'" class="w-4 h-4" />
                        <Cat v-else class="w-4 h-4" />
                      </span>
                      <div class="flex items-center gap-1.5 flex-wrap">
                        <span class="font-semibold text-[#1F2937]">
                          {{ PET_SPECIES_LABELS[row.species] }}
                        </span>
                        <n-tag size="tiny" round :bordered="false" type="info">
                          {{ PET_SIZE_SHORT_LABELS[row.sizeLevel] }}
                        </n-tag>
                        <n-tag
                          size="tiny"
                          round
                          :bordered="false"
                          :type="row.coatType === 'LONG' ? 'warning' : 'default'"
                        >
                          {{ COAT_TYPE_LABELS[row.coatType] }}
                        </n-tag>
                      </div>
                    </div>
                  </td>

                  <td class="py-2.5 px-2.5 text-center">
                    <n-switch v-model:value="row.enabled" size="small" />
                  </td>

                  <td class="py-2.5 px-3">
                    <n-input-number
                      v-model:value="row.price"
                      :min="0.01"
                      :precision="2"
                      :step="10"
                      size="small"
                      placeholder="输入售价"
                      class="w-full tabular-nums"
                    >
                      <template #prefix>¥</template>
                    </n-input-number>
                  </td>

                  <td class="py-2.5 px-3">
                    <n-input-number
                      v-model:value="row.durationMinutes"
                      :min="5"
                      :max="480"
                      :step="5"
                      size="small"
                      placeholder="输入耗时"
                      class="w-full tabular-nums"
                    >
                      <template #suffix>分钟</template>
                    </n-input-number>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>

        <template #footer>
          <div class="w-full flex items-center justify-between gap-3">
            <span class="text-xs text-[#6B7280]">
              仅已启用的规格会在前台预约算价中生效。
            </span>
            <div class="flex items-center gap-2.5">
              <n-button :disabled="pricingSaving" @click="pricingDrawerOpen = false">取消</n-button>
              <n-button type="primary" :loading="pricingSaving" @click="handleSavePricingMatrix">
                保存阶梯定价
              </n-button>
            </div>
          </div>
        </template>
      </n-drawer-content>
    </n-drawer>

    <!-- Create / Edit Category Modal -->
    <n-modal
      v-model:show="categoryModalOpen"
      preset="card"
      :title="editingCategoryId !== null ? '编辑服务分类' : '新增服务分类'"
      class="max-w-[92vw] sm:max-w-[460px]"
      :bordered="false"
      :mask-closable="false"
    >
      <n-form
        ref="categoryFormRef"
        :model="categoryForm"
        :rules="categoryFormRules"
        label-placement="top"
      >
        <n-form-item label="分类名称" path="name">
          <n-input
            v-model:value="categoryForm.name"
            placeholder="例如：精致基础洗护、SPA奢享护理"
            maxlength="50"
            show-count
          />
        </n-form-item>

        <n-form-item label="图标标识（可选）" path="icon">
          <n-input
            v-model:value="categoryForm.icon"
            placeholder="例如：sparkles / bath / scissors"
            maxlength="50"
          />
        </n-form-item>

        <div class="grid grid-cols-2 gap-4">
          <n-form-item label="排序权重" path="sortOrder">
            <n-input-number
              v-model:value="categoryForm.sortOrder"
              :min="0"
              :max="9999"
              class="w-full"
            />
          </n-form-item>

          <n-form-item label="启用状态">
            <div class="flex items-center gap-2.5 h-8">
              <n-switch
                :value="categoryForm.status === 1"
                @update:value="(v: boolean) => { categoryForm.status = v ? 1 : 0 }"
              />
              <span class="text-xs text-[#6B7280]">
                {{ categoryForm.status === 1 ? '启用' : '停用' }}
              </span>
            </div>
          </n-form-item>
        </div>
      </n-form>

      <template #footer>
        <div class="flex justify-end gap-2.5">
          <n-button @click="categoryModalOpen = false">取消</n-button>
          <n-button type="primary" :loading="categorySubmitting" @click="handleSubmitCategory">
            {{ editingCategoryId !== null ? '保存修改' : '确认创建' }}
          </n-button>
        </div>
      </template>
    </n-modal>
  </div>
</template>
