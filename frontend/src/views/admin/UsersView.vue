<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue'
import dayjs from 'dayjs'
import {
  NAvatar,
  NButton,
  NSwitch,
  NTag,
  NTooltip,
  useMessage,
  type DataTableColumns,
  type FormInst,
  type FormRules,
  type SelectOption
} from 'naive-ui'
import {
  KeyRound,
  Lock,
  LockOpen,
  RefreshCw,
  RotateCcw,
  Search,
  Sparkles,
  Users
} from 'lucide-vue-next'
import {
  pageAdminUsersApi,
  resetAdminUserPasswordApi,
  updateAdminUserStatusApi
} from '@/api/admin'
import { useAuthStore } from '@/stores/auth'
import {
  USER_ROLE_LABELS,
  USER_ROLE_TAG_TYPES,
  getEnumLabel,
  getEnumTagType,
  type UserRole
} from '@/types/enums'
import type { AdminUserItem } from '@/types/workspace'

const PASSWORD_COMPLEXITY_REGEX = /^(?=.*[A-Za-z])(?=.*\d).{8,20}$/

const ROLE_FILTER_OPTIONS: SelectOption[] = [
  { label: '全部角色', value: 'ALL' },
  { label: '宠物主 (OWNER)', value: 'OWNER' },
  { label: '洗护师 (GROOMER)', value: 'GROOMER' },
  { label: '门店管理员 (ADMIN)', value: 'ADMIN' }
]

const STATUS_FILTER_OPTIONS: SelectOption[] = [
  { label: '全部状态', value: -1 },
  { label: '正常启用', value: 1 },
  { label: '已停用', value: 0 }
]

const authStore = useAuthStore()
const message = useMessage()

const loading = ref<boolean>(false)
const users = ref<AdminUserItem[]>([])
const total = ref<number>(0)
const page = ref<number>(1)
const size = ref<number>(10)
const togglingIds = ref<Set<number>>(new Set())
const unlockingIds = ref<Set<number>>(new Set())

const filters = reactive<{
  role: 'ALL' | UserRole
  status: number
  keyword: string
}>({
  role: 'ALL',
  status: -1,
  keyword: ''
})

// Reset Password Modal
const pwdModalOpen = ref<boolean>(false)
const pwdSaving = ref<boolean>(false)
const pwdTargetUser = ref<AdminUserItem | null>(null)
const pwdFormRef = ref<FormInst | null>(null)
const pwdForm = reactive<{
  newPassword: string
  confirmPassword: string
}>({
  newPassword: '',
  confirmPassword: ''
})

const pwdFormRules: FormRules = {
  newPassword: [
    { required: true, message: '请输入新密码', trigger: ['blur', 'input'] },
    {
      validator: (_rule, value: string) => {
        if (!value) return true
        if (!PASSWORD_COMPLEXITY_REGEX.test(value)) {
          return new Error('密码需为 8~20 位，且同时包含字母与数字')
        }
        return true
      },
      trigger: ['blur', 'input']
    }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码确认', trigger: ['blur', 'input'] },
    {
      validator: (_rule, value: string) => {
        if (value && value !== pwdForm.newPassword) {
          return new Error('两次输入的密码不一致')
        }
        return true
      },
      trigger: ['blur', 'input']
    }
  ]
}

function formatDateTime(val: string | null | undefined, emptyText = '-'): string {
  if (!val) return emptyText
  const d = dayjs(val)
  return d.isValid() ? d.format('YYYY-MM-DD HH:mm') : val
}

function isAccountLocked(row: AdminUserItem): boolean {
  if (!row.lockUntil) return false
  return dayjs(row.lockUntil).isAfter(dayjs())
}

async function fetchUsers(): Promise<void> {
  loading.value = true
  try {
    const res = await pageAdminUsersApi({
      role: filters.role === 'ALL' ? undefined : filters.role,
      status: filters.status === -1 ? undefined : filters.status,
      keyword: filters.keyword.trim() || undefined,
      page: page.value,
      size: size.value
    })
    users.value = res.records ?? []
    total.value = res.total ?? 0
    if (users.value.length === 0 && page.value > 1 && total.value > 0) {
      page.value = Math.max(1, Math.ceil(total.value / size.value))
      const retryRes = await pageAdminUsersApi({
        role: filters.role === 'ALL' ? undefined : filters.role,
        status: filters.status === -1 ? undefined : filters.status,
        keyword: filters.keyword.trim() || undefined,
        page: page.value,
        size: size.value
      })
      users.value = retryRes.records ?? []
      total.value = retryRes.total ?? 0
    }
  } catch {
    // Handled globally by Axios interceptor
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  page.value = 1
  fetchUsers()
}

function handleRoleFilterChange(val: string | number | null): void {
  filters.role = val === 'OWNER' || val === 'GROOMER' || val === 'ADMIN' ? val : 'ALL'
  handleSearch()
}

function handleStatusFilterChange(val: string | number | null): void {
  filters.status = typeof val === 'number' ? val : -1
  handleSearch()
}

function handleReset(): void {
  filters.role = 'ALL'
  filters.status = -1
  filters.keyword = ''
  page.value = 1
  fetchUsers()
}

function handlePageChange(nextPage: number): void {
  page.value = nextPage
  fetchUsers()
}

function handlePageSizeChange(nextSize: number): void {
  size.value = nextSize
  page.value = 1
  fetchUsers()
}

async function handleToggleStatus(row: AdminUserItem, nextEnabled: boolean): Promise<void> {
  if (row.id === authStore.user?.id) {
    message.warning('不可停用当前登录管理员自身')
    return
  }
  if (togglingIds.value.has(row.id)) return
  const nextSet = new Set(togglingIds.value)
  nextSet.add(row.id)
  togglingIds.value = nextSet

  try {
    const updated = await updateAdminUserStatusApi(row.id, {
      status: nextEnabled ? 1 : 0
    })
    message.success(
      `账号「${row.nickname || row.username}」已${nextEnabled ? '启用（同时清除锁定状态）' : '停用'}`
    )
    if (filters.status !== -1) {
      await fetchUsers()
    } else {
      const idx = users.value.findIndex((item) => item.id === row.id)
      if (idx >= 0) {
        users.value[idx] = updated
      }
    }
  } catch {
    // Handled globally by Axios interceptor
  } finally {
    const doneSet = new Set(togglingIds.value)
    doneSet.delete(row.id)
    togglingIds.value = doneSet
  }
}

async function handleUnlockUser(row: AdminUserItem): Promise<void> {
  if (unlockingIds.value.has(row.id)) return
  const nextSet = new Set(unlockingIds.value)
  nextSet.add(row.id)
  unlockingIds.value = nextSet

  try {
    await updateAdminUserStatusApi(row.id, { status: 1 })
    message.success(`账号「${row.nickname || row.username}」已一键解锁并恢复正常登录`)
    await fetchUsers()
  } catch {
    // Handled globally by Axios interceptor
  } finally {
    const doneSet = new Set(unlockingIds.value)
    doneSet.delete(row.id)
    unlockingIds.value = doneSet
  }
}

function openResetPwdModal(row: AdminUserItem): void {
  if (row.id === authStore.user?.id) {
    message.warning('请前往个人设置修改本人密码')
    return
  }
  pwdTargetUser.value = row
  pwdForm.newPassword = ''
  pwdForm.confirmPassword = ''
  pwdModalOpen.value = true
}

function generateStrongPassword(): void {
  const letters = 'ABCDEFGHJKLMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz'
  const digits = '23456789'
  const all = letters + digits
  const chars: string[] = [
    letters[Math.floor(Math.random() * letters.length)],
    letters[Math.floor(Math.random() * letters.length)].toLowerCase(),
    digits[Math.floor(Math.random() * digits.length)],
    digits[Math.floor(Math.random() * digits.length)]
  ]
  for (let i = 0; i < 6; i++) {
    chars.push(all[Math.floor(Math.random() * all.length)])
  }
  for (let i = chars.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1))
    const tmp = chars[i]
    chars[i] = chars[j]
    chars[j] = tmp
  }
  const generated = chars.join('')
  pwdForm.newPassword = generated
  pwdForm.confirmPassword = generated
}

async function handleSubmitResetPwd(): Promise<void> {
  if (!pwdTargetUser.value || !pwdFormRef.value) return
  try {
    await pwdFormRef.value.validate()
  } catch {
    return
  }

  pwdSaving.value = true
  try {
    await resetAdminUserPasswordApi(pwdTargetUser.value.id, {
      newPassword: pwdForm.newPassword
    })
    message.success(`已为「${pwdTargetUser.value.nickname || pwdTargetUser.value.username}」重置登录密码`)
    pwdModalOpen.value = false
    await fetchUsers()
  } catch {
    // Handled globally by Axios interceptor
  } finally {
    pwdSaving.value = false
  }
}

const columns = computed<DataTableColumns<AdminUserItem>>(() => [
  {
    title: 'ID',
    key: 'id',
    width: 56,
    render(row) {
      return h('span', { class: 'text-xs font-mono text-[#6B7280] tabular-nums' }, `#${row.id}`)
    }
  },
  {
    title: '用户信息',
    key: 'userInfo',
    minWidth: 174,
    render(row) {
      const isSelf = row.id === authStore.user?.id
      const initial = (row.nickname || row.username || 'U').slice(0, 1).toUpperCase()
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
            h('span', { class: 'text-sm font-semibold text-[#1F2937] truncate' }, row.nickname || '-'),
            isSelf
              ? h(
                  NTag,
                  { size: 'tiny', round: true, bordered: false, type: 'success' },
                  { default: () => '当前登录' }
                )
              : null
          ]),
          h('div', { class: 'text-xs text-[#6B7280] truncate font-mono mt-0.5' }, `@${row.username}`)
        ])
      ])
    }
  },
  {
    title: '手机号',
    key: 'phone',
    width: 116,
    render(row) {
      return h('span', { class: 'text-sm text-[#374151] tabular-nums' }, row.phone || '-')
    }
  },
  {
    title: '系统角色',
    key: 'role',
    width: 94,
    render(row) {
      return h(
        NTag,
        {
          size: 'small',
          round: true,
          bordered: false,
          type: getEnumTagType(USER_ROLE_TAG_TYPES, row.role)
        },
        { default: () => getEnumLabel(USER_ROLE_LABELS, row.role) }
      )
    }
  },
  {
    title: '账号状态',
    key: 'status',
    width: 104,
    align: 'center',
    render(row) {
      const isSelf = row.id === authStore.user?.id
      const locked = isAccountLocked(row)

      const switchNode = h(NSwitch, {
        size: 'small',
        value: row.status === 1,
        disabled: isSelf,
        loading: togglingIds.value.has(row.id),
        onUpdateValue: (val: boolean) => handleToggleStatus(row, val)
      })

      return h('div', { class: 'flex flex-col items-center gap-1' }, [
        isSelf
          ? h(
              NTooltip,
              { trigger: 'hover', placement: 'top' },
              {
                trigger: () => h('span', { class: 'inline-flex' }, [switchNode]),
                default: () => '不可停用当前登录管理员自身'
              }
            )
          : switchNode,
        locked
          ? h(
              'span',
              { class: 'inline-flex items-center gap-0.5 text-[11px] text-[#C94B2F]' },
              [h(Lock, { class: 'w-3 h-3' }), '登录锁定中']
            )
          : h(
              'span',
              { class: row.status === 1 ? 'text-[11px] text-brand' : 'text-[11px] text-[#9CA3AF]' },
              row.status === 1 ? '正常启用' : '已停用'
            )
      ])
    }
  },
  {
    title: '最近登录',
    key: 'lastLoginAt',
    width: 128,
    render(row) {
      return h(
        'span',
        { class: row.lastLoginAt ? 'text-xs text-[#4B5563] tabular-nums whitespace-nowrap' : 'text-xs text-[#9CA3AF]' },
        formatDateTime(row.lastLoginAt, '从未登录')
      )
    }
  },
  {
    title: '注册时间',
    key: 'createdAt',
    width: 128,
    render(row) {
      return h(
        'span',
        { class: 'text-xs text-[#6B7280] tabular-nums whitespace-nowrap' },
        formatDateTime(row.createdAt)
      )
    }
  },
  {
    title: '操作',
    key: 'actions',
    width: 186,
    fixed: 'right',
    render(row) {
      const isSelf = row.id === authStore.user?.id
      const locked = isAccountLocked(row)
      const resetPwdBtn = h(
        NButton,
        {
          size: 'tiny',
          secondary: true,
          type: 'warning',
          disabled: isSelf,
          onClick: () => openResetPwdModal(row)
        },
        {
          icon: () => h(KeyRound, { class: 'w-3 h-3' }),
          default: () => '重置密码'
        }
      )

      return h('div', { class: 'flex items-center gap-1.5 flex-wrap' }, [
        locked
          ? h(
              NButton,
              {
                size: 'tiny',
                secondary: true,
                type: 'primary',
                loading: unlockingIds.value.has(row.id),
                onClick: () => handleUnlockUser(row)
              },
              {
                icon: () => h(LockOpen, { class: 'w-3 h-3' }),
                default: () => '一键解锁'
              }
            )
          : null,
        isSelf
          ? h(
              NTooltip,
              { trigger: 'hover', placement: 'top' },
              {
                trigger: () => h('span', { class: 'inline-flex' }, [resetPwdBtn]),
                default: () => '请前往个人设置修改本人密码'
              }
            )
          : resetPwdBtn
      ])
    }
  }
])

onMounted(() => {
  fetchUsers()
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
          <Users class="w-3.5 h-3.5" />
          <span>多角色账号权限与安全管控</span>
        </div>
        <h1 class="text-xl sm:text-2xl font-bold text-[#1F2937] m-0">系统用户与账号安全</h1>
        <p class="text-sm text-[#6B7280] mt-1.5 mb-0">
          管理宠物主、洗护师与管理员账号启停状态、解锁登录锁定并支持应急重置登录密码。
        </p>
      </div>

      <div class="flex flex-wrap items-center gap-2.5 shrink-0">
        <n-tag round :bordered="false" type="info" class="tabular-nums">
          共 {{ total }} 个注册账号
        </n-tag>
        <n-button secondary :loading="loading" @click="fetchUsers">
          <template #icon>
            <RefreshCw class="w-4 h-4" />
          </template>
          刷新
        </n-button>
      </div>
    </section>

    <!-- Filter Bar -->
    <section class="bg-white rounded-2xl border border-borderWarm shadow-soft p-4 sm:p-5">
      <div class="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-3">
        <n-select
          :value="filters.role"
          :options="ROLE_FILTER_OPTIONS"
          @update:value="handleRoleFilterChange"
        />

        <n-select
          :value="filters.status"
          :options="STATUS_FILTER_OPTIONS"
          @update:value="handleStatusFilterChange"
        />

        <div class="lg:col-span-2">
          <n-input
            v-model:value="filters.keyword"
            clearable
            placeholder="搜索用户名、昵称或手机号..."
            @keyup.enter="handleSearch"
            @clear="handleSearch"
          >
            <template #prefix>
              <Search class="w-4 h-4 text-[#9CA3AF]" />
            </template>
          </n-input>
        </div>

        <div class="flex items-center gap-2">
          <n-button type="primary" class="flex-1" @click="handleSearch">查询</n-button>
          <n-button secondary @click="handleReset">
            <template #icon>
              <RotateCcw class="w-4 h-4" />
            </template>
          </n-button>
        </div>
      </div>
    </section>

    <!-- Data Table -->
    <section class="bg-white rounded-2xl border border-borderWarm shadow-soft p-4 sm:p-5">
      <n-data-table
        :columns="columns"
        :data="users"
        :loading="loading"
        :row-key="(row: AdminUserItem) => row.id"
        :bordered="false"
        :single-line="false"
        :scroll-x="990"
      />

      <div class="mt-4 pt-4 border-t border-borderWarm flex flex-col sm:flex-row items-center justify-between gap-3">
        <span class="text-xs text-[#6B7280] tabular-nums">
          当前显示第 {{ users.length > 0 ? (page - 1) * size + 1 : 0 }} -
          {{ (page - 1) * size + users.length }} 条，共 {{ total }} 条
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

    <!-- Reset Password Modal -->
    <n-modal
      v-model:show="pwdModalOpen"
      preset="card"
      title="管理员重置账号密码"
      :bordered="false"
      class="w-[94vw] max-w-[480px]"
      :mask-closable="false"
    >
      <div
        v-if="pwdTargetUser"
        class="mb-4 p-3.5 rounded-xl bg-[#FAF9F6] border border-borderWarm flex items-center justify-between gap-2 text-xs"
      >
        <div>
          <div class="text-sm font-semibold text-[#1F2937]">
            {{ pwdTargetUser.nickname }}
            <span class="font-mono font-normal text-[#6B7280] ml-1">@{{ pwdTargetUser.username }}</span>
          </div>
          <div class="text-[#6B7280] tabular-nums mt-0.5">
            手机号：{{ pwdTargetUser.phone || '-' }}
          </div>
        </div>
        <n-tag
          size="small"
          round
          :bordered="false"
          :type="getEnumTagType(USER_ROLE_TAG_TYPES, pwdTargetUser.role)"
        >
          {{ getEnumLabel(USER_ROLE_LABELS, pwdTargetUser.role) }}
        </n-tag>
      </div>

      <n-form
        ref="pwdFormRef"
        :model="pwdForm"
        :rules="pwdFormRules"
        label-placement="top"
      >
        <n-form-item label="新登录密码（8~20位，须同时包含字母与数字）" path="newPassword">
          <div class="w-full space-y-2">
            <n-input
              v-model:value="pwdForm.newPassword"
              type="password"
              show-password-on="click"
              placeholder="请输入 8~20 位字母+数字组合"
              maxlength="20"
            />
            <div class="flex items-center justify-between">
              <span class="text-[11px] text-[#9CA3AF]">重置后将自动清零登录失败次数与锁定状态</span>
              <n-button text size="tiny" type="primary" @click="generateStrongPassword">
                <template #icon>
                  <Sparkles class="w-3.5 h-3.5" />
                </template>
                生成随机密码
              </n-button>
            </div>
          </div>
        </n-form-item>

        <n-form-item label="确认新密码" path="confirmPassword">
          <n-input
            v-model:value="pwdForm.confirmPassword"
            type="password"
            show-password-on="click"
            placeholder="请再次输入新密码"
            maxlength="20"
          />
        </n-form-item>
      </n-form>

      <template #footer>
        <div class="flex justify-end gap-2.5">
          <n-button @click="pwdModalOpen = false">取消</n-button>
          <n-button type="primary" :loading="pwdSaving" @click="handleSubmitResetPwd">
            确认重置密码
          </n-button>
        </div>
      </template>
    </n-modal>
  </div>
</template>
