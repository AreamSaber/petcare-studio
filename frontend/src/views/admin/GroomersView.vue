<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue'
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
  Award,
  Pencil,
  Phone,
  Plus,
  RefreshCw,
  RotateCcw,
  Scissors,
  Search,
  Star,
  UserCheck
} from 'lucide-vue-next'
import ImageUploader from '@/components/ImageUploader.vue'
import {
  createAdminGroomerApi,
  listAdminGroomersApi,
  updateAdminGroomerApi
} from '@/api/admin'
import {
  APPLICABLE_SPECIES_LABELS,
  getEnumLabel,
  type ApplicableSpecies
} from '@/types/enums'
import type {
  AdminGroomer,
  GroomerCreatePayload,
  GroomerUpdatePayload
} from '@/types/workspace'

const message = useMessage()

const loading = ref<boolean>(false)
const groomers = ref<AdminGroomer[]>([])

const filters = reactive<{
  keyword: string
  specialtySpecies: ApplicableSpecies | null
  workStatus: number | null
}>({
  keyword: '',
  specialtySpecies: null,
  workStatus: null
})

const specialtyOptions: SelectOption[] = [
  { label: APPLICABLE_SPECIES_LABELS.ALL, value: 'ALL' },
  { label: APPLICABLE_SPECIES_LABELS.DOG, value: 'DOG' },
  { label: APPLICABLE_SPECIES_LABELS.CAT, value: 'CAT' }
]

const workStatusOptions: SelectOption[] = [
  { label: '在职可接单', value: 1 },
  { label: '已停用', value: 0 }
]

const stats = computed(() => {
  const total = groomers.value.length
  const active = groomers.value.filter((g) => g.workStatus === 1).length
  const totalOrders = groomers.value.reduce((sum, g) => sum + (g.completedOrders || 0), 0)
  const avgScore =
    total > 0
      ? (
          groomers.value.reduce((sum, g) => sum + Number(g.avgRating || 0), 0) / total
        ).toFixed(2)
      : '0.00'
  return { total, active, totalOrders, avgScore }
})

async function fetchGroomers(): Promise<void> {
  loading.value = true
  try {
    groomers.value = await listAdminGroomersApi({
      keyword: filters.keyword.trim() || undefined,
      specialtySpecies: filters.specialtySpecies ?? undefined,
      workStatus: filters.workStatus ?? undefined
    })
  } catch {
    // Handled by Axios interceptor
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  fetchGroomers()
}

function handleReset(): void {
  filters.keyword = ''
  filters.specialtySpecies = null
  filters.workStatus = null
  fetchGroomers()
}

function getInitial(name: string | null | undefined): string {
  const clean = (name || '洗').trim()
  return clean.slice(0, 1).toUpperCase()
}

function formatRating(val: number | null | undefined): string {
  if (val === null || val === undefined || Number.isNaN(Number(val))) return '5.00'
  return Number(val).toFixed(2)
}

// ==================== Create Groomer Modal ====================

const createModalOpen = ref<boolean>(false)
const createSubmitting = ref<boolean>(false)
const createFormRef = ref<FormInst | null>(null)
const createAvatarUrls = ref<string[]>([])

const createForm = reactive<{
  username: string
  phone: string
  password: string
  nickname: string
  employeeNo: string
  title: string
  specialtySpecies: ApplicableSpecies
  experienceYears: number | null
  bio: string
}>({
  username: '',
  phone: '',
  password: '',
  nickname: '',
  employeeNo: '',
  title: '资深洗护师',
  specialtySpecies: 'ALL',
  experienceYears: 2,
  bio: ''
})

const createFormRules: FormRules = {
  username: [
    { required: true, message: '请输入登录用户名', trigger: ['blur', 'input'] },
    {
      pattern: /^[a-zA-Z0-9_]{4,20}$/,
      message: '用户名需为 4~20 位字母、数字或下划线',
      trigger: ['blur', 'input']
    }
  ],
  phone: [
    { required: true, message: '请输入 11 位手机号', trigger: ['blur', 'input'] },
    {
      pattern: /^1[3-9]\d{9}$/,
      message: '请输入有效的 11 位大陆手机号',
      trigger: ['blur', 'input']
    }
  ],
  password: [
    { required: true, message: '请输入初始登录密码', trigger: ['blur', 'input'] },
    {
      pattern: /^(?=.*[A-Za-z])(?=.*\d).{8,20}$/,
      message: '密码需为 8~20 位且同时包含字母与数字',
      trigger: ['blur', 'input']
    }
  ],
  nickname: [
    { required: true, message: '请输入洗护师昵称', trigger: ['blur', 'input'] },
    { max: 50, message: '昵称长度不能超过 50 个字符', trigger: ['blur', 'input'] }
  ],
  employeeNo: [
    { required: true, message: '请输入员工工号', trigger: ['blur', 'input'] },
    { max: 32, message: '员工工号长度不能超过 32 个字符', trigger: ['blur', 'input'] }
  ],
  title: [{ max: 50, message: '头衔长度不能超过 50 个字符', trigger: ['blur', 'input'] }],
  specialtySpecies: [{ required: true, message: '请选择擅长物种', trigger: ['change'] }],
  bio: [{ max: 500, message: '个人简介长度不能超过 500 个字符', trigger: ['blur', 'input'] }]
}

function openCreateModal(): void {
  createForm.username = ''
  createForm.phone = ''
  createForm.password = ''
  createForm.nickname = ''
  createForm.employeeNo = ''
  createForm.title = '资深洗护师'
  createForm.specialtySpecies = 'ALL'
  createForm.experienceYears = 2
  createForm.bio = ''
  createAvatarUrls.value = []
  createModalOpen.value = true
}

async function handleSubmitCreate(): Promise<void> {
  try {
    await createFormRef.value?.validate()
  } catch {
    return
  }

  const payload: GroomerCreatePayload = {
    username: createForm.username.trim(),
    phone: createForm.phone.trim(),
    password: createForm.password,
    nickname: createForm.nickname.trim(),
    avatarUrl: createAvatarUrls.value[0] ?? null,
    employeeNo: createForm.employeeNo.trim(),
    title: createForm.title.trim() || null,
    specialtySpecies: createForm.specialtySpecies,
    experienceYears: createForm.experienceYears ?? 0,
    bio: createForm.bio.trim() || null
  }

  createSubmitting.value = true
  try {
    await createAdminGroomerApi(payload)
    message.success(`洗护师「${payload.nickname}」已创建成功`)
    createModalOpen.value = false
    await fetchGroomers()
  } catch {
    // Handled by interceptor
  } finally {
    createSubmitting.value = false
  }
}

// ==================== Edit Groomer Modal ====================

const editModalOpen = ref<boolean>(false)
const editSubmitting = ref<boolean>(false)
const editFormRef = ref<FormInst | null>(null)
const editingGroomer = ref<AdminGroomer | null>(null)
const editAvatarUrls = ref<string[]>([])

const editForm = reactive<{
  nickname: string
  title: string
  specialtySpecies: ApplicableSpecies
  experienceYears: number | null
  bio: string
  workStatus: number
}>({
  nickname: '',
  title: '',
  specialtySpecies: 'ALL',
  experienceYears: 1,
  bio: '',
  workStatus: 1
})

const editFormRules: FormRules = {
  nickname: [
    { required: true, message: '请输入洗护师昵称', trigger: ['blur', 'input'] },
    { max: 50, message: '昵称长度不能超过 50 个字符', trigger: ['blur', 'input'] }
  ],
  title: [{ max: 50, message: '头衔长度不能超过 50 个字符', trigger: ['blur', 'input'] }],
  specialtySpecies: [{ required: true, message: '请选择擅长物种', trigger: ['change'] }],
  bio: [{ max: 500, message: '个人简介长度不能超过 500 个字符', trigger: ['blur', 'input'] }]
}

function openEditModal(row: AdminGroomer): void {
  editingGroomer.value = row
  editForm.nickname = row.nickname
  editForm.title = row.title ?? ''
  editForm.specialtySpecies = row.specialtySpecies
  editForm.experienceYears = row.experienceYears ?? 0
  editForm.bio = row.bio ?? ''
  editForm.workStatus = row.workStatus
  editAvatarUrls.value = row.avatarUrl ? [row.avatarUrl] : []
  editModalOpen.value = true
}

async function handleSubmitEdit(): Promise<void> {
  if (!editingGroomer.value) return
  try {
    await editFormRef.value?.validate()
  } catch {
    return
  }

  const payload: GroomerUpdatePayload = {
    nickname: editForm.nickname.trim(),
    avatarUrl: editAvatarUrls.value[0] ?? null,
    title: editForm.title.trim() || null,
    specialtySpecies: editForm.specialtySpecies,
    experienceYears: editForm.experienceYears ?? 0,
    bio: editForm.bio.trim() || null,
    workStatus: editForm.workStatus
  }

  editSubmitting.value = true
  try {
    await updateAdminGroomerApi(editingGroomer.value.id, payload)
    message.success(`洗护师「${payload.nickname}」档案已更新`)
    editModalOpen.value = false
    await fetchGroomers()
  } catch {
    // Handled by interceptor
  } finally {
    editSubmitting.value = false
  }
}

// ==================== Table Columns ====================

const columns = computed<DataTableColumns<AdminGroomer>>(() => [
  {
    title: '洗护师信息',
    key: 'nickname',
    minWidth: 205,
    render(row) {
      return h('div', { class: 'flex items-center gap-3 py-1' }, [
        h(
          NAvatar,
          {
            round: true,
            size: 40,
            src: row.avatarUrl || undefined,
            class: 'bg-brand-surface text-brand font-bold text-sm shrink-0 border border-brand/20'
          },
          { default: () => getInitial(row.nickname || row.username) }
        ),
        h('div', { class: 'min-w-0' }, [
          h('div', { class: 'flex items-center gap-1.5 flex-wrap' }, [
            h('span', { class: 'font-semibold text-[#1F2937] text-sm' }, row.nickname),
            h(
              'span',
              { class: 'text-xs text-[#9CA3AF]' },
              `@${row.username}`
            ),
            row.userStatus === 0
              ? h(
                  NTag,
                  { size: 'tiny', type: 'error', bordered: false, round: true },
                  { default: () => '账号禁用' }
                )
              : null
          ]),
          h('div', { class: 'flex items-center gap-1 text-xs text-[#6B7280] mt-0.5 tabular-nums' }, [
            h(Phone, { class: 'w-3 h-3 text-[#9CA3AF]' }),
            h('span', row.phone || '-')
          ])
        ])
      ])
    }
  },
  {
    title: '工号',
    key: 'employeeNo',
    width: 82,
    render(row) {
      return h(
        'span',
        {
          class:
            'inline-flex items-center px-2 py-0.5 rounded-md bg-[#FAF9F6] border border-borderWarm text-xs font-semibold text-[#374151] tabular-nums'
        },
        row.employeeNo
      )
    }
  },
  {
    title: '头衔 / 简介',
    key: 'title',
    minWidth: 180,
    render(row) {
      return h('div', { class: 'min-w-0' }, [
        h('div', { class: 'flex items-center gap-1 text-sm font-medium text-[#1F2937]' }, [
          h(Award, { class: 'w-3.5 h-3.5 text-apricot shrink-0' }),
          h('span', { class: 'truncate' }, row.title || '资深洗护师')
        ]),
        h(
          'div',
          { class: 'text-xs text-[#9CA3AF] truncate max-w-[180px] mt-0.5', title: row.bio || '' },
          row.bio || '暂无个人简介'
        )
      ])
    }
  },
  {
    title: '擅长物种',
    key: 'specialtySpecies',
    width: 98,
    render(row) {
      const tagType =
        row.specialtySpecies === 'DOG'
          ? 'info'
          : row.specialtySpecies === 'CAT'
            ? 'warning'
            : 'success'
      return h(
        NTag,
        { size: 'small', round: true, bordered: false, type: tagType },
        { default: () => getEnumLabel(APPLICABLE_SPECIES_LABELS, row.specialtySpecies) }
      )
    }
  },
  {
    title: '年限',
    key: 'experienceYears',
    width: 72,
    align: 'center',
    render(row) {
      return h(
        'span',
        { class: 'text-sm font-medium text-[#374151] tabular-nums' },
        `${row.experienceYears ?? 0} 年`
      )
    }
  },
  {
    title: '评分',
    key: 'avgRating',
    width: 84,
    render(row) {
      return h('div', { class: 'inline-flex items-center gap-1 text-sm font-semibold text-[#D97706] tabular-nums' }, [
        h(Star, { class: 'w-3.5 h-3.5 fill-current' }),
        h('span', formatRating(row.avgRating))
      ])
    }
  },
  {
    title: '完单',
    key: 'completedOrders',
    width: 82,
    align: 'center',
    render(row) {
      return h(
        'span',
        { class: 'text-sm font-semibold text-[#1F2937] tabular-nums' },
        `${row.completedOrders ?? 0} 单`
      )
    }
  },
  {
    title: '接单状态',
    key: 'workStatus',
    width: 104,
    render(row) {
      return h(
        NTag,
        {
          size: 'small',
          round: true,
          bordered: false,
          type: row.workStatus === 1 ? 'success' : 'default'
        },
        { default: () => (row.workStatus === 1 ? '在职可接单' : '已停用') }
      )
    }
  },
  {
    title: '操作',
    key: 'actions',
    width: 84,
    fixed: 'right',
    render(row) {
      return h(
        NButton,
        {
          size: 'tiny',
          type: 'primary',
          secondary: true,
          onClick: () => openEditModal(row)
        },
        {
          icon: () => h(Pencil, { class: 'w-3.5 h-3.5' }),
          default: () => '编辑'
        }
      )
    }
  }
])

onMounted(() => {
  fetchGroomers()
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
          <Scissors class="w-3.5 h-3.5" />
          <span>门店专业洗护团队档案</span>
        </div>
        <h1 class="text-xl sm:text-2xl font-bold text-[#1F2937] m-0">洗护师管理</h1>
        <p class="text-sm text-[#6B7280] mt-1.5 mb-0">
          维护洗护师工作台账号、擅长物种资质与接单状态，实时跟踪评分表现与服务单量。
        </p>
      </div>

      <div class="grid grid-cols-2 sm:grid-cols-4 gap-2.5 shrink-0">
        <div class="px-3.5 py-2.5 rounded-xl bg-[#FAF9F6] border border-borderWarm">
          <div class="text-[11px] text-[#6B7280]">团队总数</div>
          <div class="text-lg font-bold text-[#1F2937] tabular-nums mt-0.5">
            {{ stats.total }}
          </div>
        </div>
        <div class="px-3.5 py-2.5 rounded-xl bg-brand-surface/50 border border-brand/20">
          <div class="text-[11px] text-brand font-medium">在职可接单</div>
          <div class="text-lg font-bold text-brand tabular-nums mt-0.5">
            {{ stats.active }}
          </div>
        </div>
        <div class="px-3.5 py-2.5 rounded-xl bg-apricot-surface/70 border border-apricot/30">
          <div class="text-[11px] text-[#C86E22] font-medium">团队均分</div>
          <div class="text-lg font-bold text-[#C86E22] tabular-nums mt-0.5">
            {{ stats.avgScore }}
          </div>
        </div>
        <div class="px-3.5 py-2.5 rounded-xl bg-[#FAF9F6] border border-borderWarm">
          <div class="text-[11px] text-[#6B7280]">累计完单</div>
          <div class="text-lg font-bold text-[#1F2937] tabular-nums mt-0.5">
            {{ stats.totalOrders }}
          </div>
        </div>
      </div>
    </section>

    <!-- Filters & Table Card -->
    <section class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 space-y-4">
      <div class="flex flex-wrap items-center justify-between gap-3">
        <div class="flex flex-wrap items-center gap-2">
          <n-input
            v-model:value="filters.keyword"
            placeholder="搜索昵称 / 用户名 / 手机号 / 工号 / 头衔"
            clearable
            :style="{ width: '270px' }"
            @keyup.enter="handleSearch"
            @clear="handleSearch"
          >
            <template #prefix>
              <Search class="w-4 h-4 text-[#9CA3AF]" />
            </template>
          </n-input>

          <n-select
            v-model:value="filters.specialtySpecies"
            :options="specialtyOptions"
            placeholder="擅长物种"
            clearable
            :style="{ width: '124px' }"
            @update:value="handleSearch"
          />

          <n-select
            v-model:value="filters.workStatus"
            :options="workStatusOptions"
            placeholder="接单状态"
            clearable
            :style="{ width: '124px' }"
            @update:value="handleSearch"
          />

          <n-button type="primary" secondary @click="handleSearch">查询</n-button>
          <n-button quaternary @click="handleReset">
            <template #icon>
              <RotateCcw class="w-3.5 h-3.5" />
            </template>
            重置
          </n-button>
        </div>

        <div class="flex items-center gap-2 shrink-0">
          <n-button secondary :loading="loading" @click="fetchGroomers">
            <template #icon>
              <RefreshCw class="w-4 h-4" />
            </template>
            刷新
          </n-button>
          <n-button type="primary" @click="openCreateModal">
            <template #icon>
              <Plus class="w-4 h-4" />
            </template>
            新增洗护师
          </n-button>
        </div>
      </div>

      <n-data-table
        :columns="columns"
        :data="groomers"
        :loading="loading"
        :row-key="(row: AdminGroomer) => row.id"
        :bordered="false"
        :scroll-x="980"
        striped
      />
    </section>

    <!-- Create Groomer Modal -->
    <n-modal
      v-model:show="createModalOpen"
      preset="card"
      title="新增洗护师账号与档案"
      class="max-w-[94vw] sm:max-w-[660px]"
      :bordered="false"
      :mask-closable="false"
    >
      <n-form
        ref="createFormRef"
        :model="createForm"
        :rules="createFormRules"
        label-placement="top"
      >
        <div class="mb-3 px-3.5 py-2.5 rounded-xl bg-brand-surface/45 border border-brand/20 text-xs text-[#374151] flex items-center gap-2">
          <UserCheck class="w-4 h-4 text-brand shrink-0" />
          <span>创建后将自动开通洗护师工作台登录权限（角色：GROOMER），默认状态为「在职可接单」。</span>
        </div>

        <div class="grid grid-cols-1 sm:grid-cols-2 gap-x-4">
          <n-form-item label="登录用户名" path="username">
            <n-input
              v-model:value="createForm.username"
              placeholder="4~20位字母、数字或下划线"
              maxlength="20"
            />
          </n-form-item>

          <n-form-item label="联系手机号" path="phone">
            <n-input
              v-model:value="createForm.phone"
              placeholder="11位大陆手机号"
              maxlength="11"
            />
          </n-form-item>

          <n-form-item label="初始密码" path="password">
            <n-input
              v-model:value="createForm.password"
              type="password"
              show-password-on="click"
              placeholder="8~20位，需同时包含字母与数字"
              maxlength="20"
            />
          </n-form-item>

          <n-form-item label="洗护师昵称" path="nickname">
            <n-input
              v-model:value="createForm.nickname"
              placeholder="例如：林小安"
              maxlength="50"
            />
          </n-form-item>

          <n-form-item label="员工工号" path="employeeNo">
            <n-input
              v-model:value="createForm.employeeNo"
              placeholder="例如：GR005"
              maxlength="32"
            />
          </n-form-item>

          <n-form-item label="专业头衔" path="title">
            <n-input
              v-model:value="createForm.title"
              placeholder="例如：首席猫洗护师 / 资深造型师"
              maxlength="50"
            />
          </n-form-item>

          <n-form-item label="擅长物种" path="specialtySpecies">
            <n-select
              v-model:value="createForm.specialtySpecies"
              :options="specialtyOptions"
              placeholder="请选择擅长物种"
            />
          </n-form-item>

          <n-form-item label="从业年限（年）" path="experienceYears">
            <n-input-number
              v-model:value="createForm.experienceYears"
              :min="0"
              :max="50"
              class="w-full"
            />
          </n-form-item>
        </div>

        <n-form-item label="洗护师头像">
          <ImageUploader
            v-model="createAvatarUrls"
            biz-type="avatar"
            :max-count="1"
            hint="推荐上传清晰的个人形象照（JPG/PNG/WEBP，≤5MB）"
          />
        </n-form-item>

        <n-form-item label="个人简介" path="bio">
          <n-input
            v-model:value="createForm.bio"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-count
            placeholder="介绍洗护师擅长的犬猫洗护风格、温柔安抚经验或专业认证资质"
          />
        </n-form-item>
      </n-form>

      <template #footer>
        <div class="flex justify-end gap-2.5">
          <n-button @click="createModalOpen = false">取消</n-button>
          <n-button type="primary" :loading="createSubmitting" @click="handleSubmitCreate">
            确认创建
          </n-button>
        </div>
      </template>
    </n-modal>

    <!-- Edit Groomer Modal -->
    <n-modal
      v-model:show="editModalOpen"
      preset="card"
      title="编辑洗护师档案"
      class="max-w-[94vw] sm:max-w-[620px]"
      :bordered="false"
      :mask-closable="false"
    >
      <div
        v-if="editingGroomer"
        class="mb-4 p-3.5 rounded-xl bg-[#FAF9F6] border border-borderWarm flex flex-wrap items-center justify-between gap-2 text-xs text-[#4B5563]"
      >
        <div class="flex flex-wrap items-center gap-2">
          <span class="font-semibold text-[#1F2937] tabular-nums">
            工号：{{ editingGroomer.employeeNo }}
          </span>
          <span class="text-[#D1D5DB]">|</span>
          <span>账号：{{ editingGroomer.username }}</span>
          <span class="text-[#D1D5DB]">|</span>
          <span class="tabular-nums">手机：{{ editingGroomer.phone }}</span>
        </div>
        <div class="flex items-center gap-2 tabular-nums">
          <span class="text-[#D97706] font-semibold">★ {{ formatRating(editingGroomer.avgRating) }}</span>
          <span>完单 {{ editingGroomer.completedOrders }}</span>
        </div>
      </div>

      <n-form
        ref="editFormRef"
        :model="editForm"
        :rules="editFormRules"
        label-placement="top"
      >
        <div class="grid grid-cols-1 sm:grid-cols-2 gap-x-4">
          <n-form-item label="洗护师昵称" path="nickname">
            <n-input
              v-model:value="editForm.nickname"
              placeholder="请输入昵称"
              maxlength="50"
            />
          </n-form-item>

          <n-form-item label="专业头衔" path="title">
            <n-input
              v-model:value="editForm.title"
              placeholder="例如：资深洗护师"
              maxlength="50"
            />
          </n-form-item>

          <n-form-item label="擅长物种" path="specialtySpecies">
            <n-select
              v-model:value="editForm.specialtySpecies"
              :options="specialtyOptions"
              placeholder="请选择擅长物种"
            />
          </n-form-item>

          <n-form-item label="从业年限（年）" path="experienceYears">
            <n-input-number
              v-model:value="editForm.experienceYears"
              :min="0"
              :max="50"
              class="w-full"
            />
          </n-form-item>
        </div>

        <n-form-item label="接单状态">
          <n-radio-group v-model:value="editForm.workStatus">
            <n-radio-button :value="1">在职可接单</n-radio-button>
            <n-radio-button :value="0">停用（暂停前台接单）</n-radio-button>
          </n-radio-group>
        </n-form-item>

        <n-form-item label="洗护师头像">
          <ImageUploader
            v-model="editAvatarUrls"
            biz-type="avatar"
            :max-count="1"
            hint="更新洗护师头像（JPG/PNG/WEBP，≤5MB）"
          />
        </n-form-item>

        <n-form-item label="个人简介" path="bio">
          <n-input
            v-model:value="editForm.bio"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-count
            placeholder="介绍洗护师擅长的犬猫洗护风格与经验"
          />
        </n-form-item>
      </n-form>

      <template #footer>
        <div class="flex justify-end gap-2.5">
          <n-button @click="editModalOpen = false">取消</n-button>
          <n-button type="primary" :loading="editSubmitting" @click="handleSubmitEdit">
            保存修改
          </n-button>
        </div>
      </template>
    </n-modal>
  </div>
</template>
