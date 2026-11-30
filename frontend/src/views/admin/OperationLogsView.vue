<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue'
import dayjs from 'dayjs'
import {
  NButton,
  NPopover,
  NTag,
  useMessage,
  type DataTableColumns,
  type SelectOption
} from 'naive-ui'
import {
  Code2,
  Copy,
  FileText,
  RefreshCw,
  RotateCcw,
  Search
} from 'lucide-vue-next'
import { pageAdminOperationLogsApi } from '@/api/admin'
import {
  USER_ROLE_LABELS,
  USER_ROLE_TAG_TYPES,
  getEnumLabel,
  getEnumTagType,
  type NaiveTagType
} from '@/types/enums'
import type { OperationLogItem } from '@/types/workspace'

const MODULE_LABELS: Record<string, string> = {
  SERVICE: '服务管理',
  GROOMER: '洗护师管理',
  SCHEDULE: '排班库存',
  APPOINTMENT: '预约调度',
  HEALTH: '宠物健康',
  REMINDER_RULE: '提醒周期模板',
  REVIEW: '评价管理',
  CONTENT: '内容管理',
  USER: '用户管理',
  SYSTEM: '系统管理'
}

const MODULE_OPTIONS: SelectOption[] = [
  { label: '全部业务模块', value: 'ALL' },
  { label: '服务管理 (SERVICE)', value: 'SERVICE' },
  { label: '洗护师管理 (GROOMER)', value: 'GROOMER' },
  { label: '排班库存 (SCHEDULE)', value: 'SCHEDULE' },
  { label: '预约调度 (APPOINTMENT)', value: 'APPOINTMENT' },
  { label: '宠物健康 (HEALTH)', value: 'HEALTH' },
  { label: '提醒周期模板 (REMINDER_RULE)', value: 'REMINDER_RULE' },
  { label: '评价管理 (REVIEW)', value: 'REVIEW' },
  { label: '内容管理 (CONTENT)', value: 'CONTENT' },
  { label: '用户管理 (USER)', value: 'USER' },
  { label: '系统管理 (SYSTEM)', value: 'SYSTEM' }
]

const METHOD_TAG_TYPES: Record<string, NaiveTagType> = {
  GET: 'info',
  POST: 'success',
  PUT: 'warning',
  PATCH: 'warning',
  DELETE: 'error'
}

const message = useMessage()

const loading = ref<boolean>(false)
const logs = ref<OperationLogItem[]>([])
const total = ref<number>(0)
const page = ref<number>(1)
const size = ref<number>(20)

const filters = reactive<{
  module: string
  operatorName: string
  dateRange: [string, string] | null
}>({
  module: 'ALL',
  operatorName: '',
  dateRange: null
})

function formatDateTime(val: string | null | undefined): string {
  if (!val) return '-'
  const d = dayjs(val)
  return d.isValid() ? d.format('YYYY-MM-DD HH:mm:ss') : val
}

function formatJsonSummary(raw: string | null | undefined): string {
  if (!raw || !raw.trim()) {
    return '{}'
  }
  try {
    const parsed: unknown = JSON.parse(raw)
    return JSON.stringify(parsed, null, 2)
  } catch {
    return raw
  }
}

async function copyJson(raw: string | null | undefined): Promise<void> {
  const formatted = formatJsonSummary(raw)
  try {
    await navigator.clipboard.writeText(formatted)
    message.success('已复制请求参数 JSON')
  } catch {
    message.warning('复制失败，请手动选中复制')
  }
}

async function fetchLogs(): Promise<void> {
  loading.value = true
  try {
    const startDate = filters.dateRange?.[0] || undefined
    const endDate = filters.dateRange?.[1] || undefined

    const res = await pageAdminOperationLogsApi({
      module: filters.module === 'ALL' ? undefined : filters.module,
      operatorName: filters.operatorName.trim() || undefined,
      startDate,
      endDate,
      page: page.value,
      size: size.value
    })
    logs.value = res.records ?? []
    total.value = res.total ?? 0
  } catch {
    // Handled globally by Axios interceptor
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  page.value = 1
  fetchLogs()
}

function handleModuleChange(val: string | number | null): void {
  filters.module = typeof val === 'string' && val ? val : 'ALL'
  handleSearch()
}

function handleDateRangeChange(val: string | [string, string] | null): void {
  filters.dateRange = Array.isArray(val) ? val : null
  handleSearch()
}

function handleReset(): void {
  filters.module = 'ALL'
  filters.operatorName = ''
  filters.dateRange = null
  page.value = 1
  fetchLogs()
}

function handlePageChange(nextPage: number): void {
  page.value = nextPage
  fetchLogs()
}

function handlePageSizeChange(nextSize: number): void {
  size.value = nextSize
  page.value = 1
  fetchLogs()
}

const columns = computed<DataTableColumns<OperationLogItem>>(() => [
  {
    type: 'expand',
    renderExpand: (row) => {
      const formatted = formatJsonSummary(row.requestSummary)
      return h(
        'div',
        {
          class:
            'p-3.5 rounded-xl bg-[#FAF9F6] border border-borderWarm space-y-2'
        },
        [
          h('div', { class: 'flex items-center justify-between gap-2' }, [
            h(
              'span',
              { class: 'text-xs font-semibold text-[#4B5563]' },
              `脱敏请求参数摘要（日志 #${row.id} · ${row.requestMethod} ${row.requestPath}）`
            ),
            h(
              NButton,
              {
                size: 'tiny',
                secondary: true,
                type: 'primary',
                onClick: () => copyJson(row.requestSummary)
              },
              {
                icon: () => h(Copy, { class: 'w-3 h-3' }),
                default: () => '复制 JSON'
              }
            )
          ]),
          h(
            'pre',
            {
              class:
                'm-0 p-3 rounded-lg bg-[#1F2937] text-[#E5E7EB] text-xs font-mono leading-relaxed overflow-x-auto max-h-[260px]'
            },
            formatted
          )
        ]
      )
    }
  },
  {
    title: '操作时间',
    key: 'createdAt',
    width: 146,
    render(row) {
      return h(
        'span',
        { class: 'text-xs text-[#374151] tabular-nums whitespace-nowrap' },
        formatDateTime(row.createdAt)
      )
    }
  },
  {
    title: '操作人',
    key: 'operator',
    width: 132,
    render(row) {
      return h('div', { class: 'flex items-center gap-1 flex-wrap' }, [
        h(
          'span',
          { class: 'text-xs font-semibold text-[#1F2937]' },
          row.operatorName || '系统任务'
        ),
        row.operatorRole
          ? h(
              NTag,
              {
                size: 'tiny',
                round: true,
                bordered: false,
                type: getEnumTagType(USER_ROLE_TAG_TYPES, row.operatorRole)
              },
              { default: () => getEnumLabel(USER_ROLE_LABELS, row.operatorRole) }
            )
          : null
      ])
    }
  },
  {
    title: '模块',
    key: 'module',
    width: 108,
    render(row) {
      const label = MODULE_LABELS[row.module] || row.module
      return h(
        NTag,
        { size: 'tiny', round: true, bordered: false, type: 'info' },
        { default: () => label }
      )
    }
  },
  {
    title: '操作动作',
    key: 'action',
    width: 134,
    ellipsis: { tooltip: true },
    render(row) {
      return h('span', { class: 'text-xs font-medium text-[#1F2937]' }, row.action)
    }
  },
  {
    title: '请求接口',
    key: 'requestPath',
    minWidth: 180,
    ellipsis: { tooltip: true },
    render(row) {
      const method = (row.requestMethod || 'GET').toUpperCase()
      return h('div', { class: 'flex items-center gap-1.5 min-w-0' }, [
        h(
          NTag,
          {
            size: 'tiny',
            bordered: false,
            type: METHOD_TAG_TYPES[method] ?? 'default',
            class: 'font-mono font-semibold shrink-0'
          },
          { default: () => method }
        ),
        h(
          'span',
          { class: 'text-xs font-mono text-[#4B5563] truncate' },
          row.requestPath || '-'
        )
      ])
    }
  },
  {
    title: '客户端 IP',
    key: 'clientIp',
    width: 102,
    render(row) {
      return h(
        'span',
        { class: 'text-xs font-mono text-[#6B7280] tabular-nums' },
        row.clientIp || '-'
      )
    }
  },
  {
    title: '耗时',
    key: 'durationMs',
    width: 70,
    align: 'right',
    render(row) {
      const ms = row.durationMs ?? 0
      const colorClass =
        ms >= 1000
          ? 'text-[#C94B2F] font-semibold'
          : ms >= 300
            ? 'text-[#D97706] font-medium'
            : 'text-[#4B5563]'
      return h('span', { class: `text-xs tabular-nums whitespace-nowrap ${colorClass}` }, `${ms} ms`)
    }
  },
  {
    title: '结果',
    key: 'success',
    width: 68,
    align: 'center',
    render(row) {
      return h(
        NTag,
        {
          size: 'tiny',
          round: true,
          bordered: false,
          type: row.success === 1 ? 'success' : 'error'
        },
        { default: () => (row.success === 1 ? '成功' : '失败') }
      )
    }
  },
  {
    title: '参数摘要',
    key: 'params',
    width: 96,
    fixed: 'right',
    align: 'center',
    render(row) {
      const formatted = formatJsonSummary(row.requestSummary)
      return h(
        NPopover,
        {
          trigger: 'click',
          placement: 'left',
          style: { maxWidth: '460px' }
        },
        {
          trigger: () =>
            h(
              NButton,
              {
                size: 'tiny',
                quaternary: true,
                type: 'primary'
              },
              {
                icon: () => h(Code2, { class: 'w-3.5 h-3.5' }),
                default: () => '查看参数'
              }
            ),
          default: () =>
            h('div', { class: 'space-y-2 w-[380px] max-w-[82vw]' }, [
              h('div', { class: 'flex items-center justify-between gap-2' }, [
                h('span', { class: 'text-xs font-semibold text-[#1F2937]' }, '请求参数 JSON（已自动脱敏）'),
                h(
                  NButton,
                  {
                    size: 'tiny',
                    text: true,
                    type: 'primary',
                    onClick: () => copyJson(row.requestSummary)
                  },
                  {
                    icon: () => h(Copy, { class: 'w-3 h-3' }),
                    default: () => '复制'
                  }
                )
              ]),
              h(
                'pre',
                {
                  class:
                    'm-0 p-3 rounded-lg bg-[#1F2937] text-[#E5E7EB] text-xs font-mono leading-relaxed overflow-auto max-h-[280px]'
                },
                formatted
              )
            ])
        }
      )
    }
  }
])

onMounted(() => {
  fetchLogs()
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
          <FileText class="w-3.5 h-3.5" />
          <span>AOP 安全审计与敏感脱敏留痕</span>
        </div>
        <h1 class="text-xl sm:text-2xl font-bold text-[#1F2937] m-0">系统操作审计日志</h1>
        <p class="text-sm text-[#6B7280] mt-1.5 mb-0">
          基于 AOP 自动留痕后台关键变更、调度、安全与配置操作，密码等敏感字段已自动脱敏。
        </p>
      </div>

      <div class="flex flex-wrap items-center gap-2.5 shrink-0">
        <n-tag round :bordered="false" type="info" class="tabular-nums">
          共 {{ total }} 条审计日志
        </n-tag>
        <n-button secondary :loading="loading" @click="fetchLogs">
          <template #icon>
            <RefreshCw class="w-4 h-4" />
          </template>
          刷新
        </n-button>
      </div>
    </section>

    <!-- Filter Bar -->
    <section class="bg-white rounded-2xl border border-borderWarm shadow-soft p-4 sm:p-5">
      <div class="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-12 gap-3">
        <div class="lg:col-span-3">
          <n-select
            :value="filters.module"
            :options="MODULE_OPTIONS"
            @update:value="handleModuleChange"
          />
        </div>

        <div class="lg:col-span-3">
          <n-input
            v-model:value="filters.operatorName"
            clearable
            placeholder="按操作人账号搜索..."
            @keyup.enter="handleSearch"
            @clear="handleSearch"
          >
            <template #prefix>
              <Search class="w-4 h-4 text-[#9CA3AF]" />
            </template>
          </n-input>
        </div>

        <div class="lg:col-span-4">
          <n-date-picker
            :formatted-value="filters.dateRange"
            type="daterange"
            format="yyyy-MM-dd"
            value-format="yyyy-MM-dd"
            clearable
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            class="w-full"
            @update:formatted-value="handleDateRangeChange"
          />
        </div>

        <div class="lg:col-span-2 flex items-center gap-2">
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
        :data="logs"
        :loading="loading"
        :row-key="(row: OperationLogItem) => row.id"
        :bordered="false"
        :single-line="false"
        :scroll-x="1050"
      />

      <div class="mt-4 pt-4 border-t border-borderWarm flex flex-col sm:flex-row items-center justify-between gap-3">
        <span class="text-xs text-[#6B7280] tabular-nums">
          当前显示第 {{ logs.length > 0 ? (page - 1) * size + 1 : 0 }} -
          {{ (page - 1) * size + logs.length }} 条，共 {{ total }} 条（可展开行或点击「查看参数」查看脱敏 JSON）
        </span>
        <n-pagination
          :page="page"
          :page-size="size"
          :item-count="total"
          show-size-picker
          :page-sizes="[20, 50, 100]"
          @update:page="handlePageChange"
          @update:page-size="handlePageSizeChange"
        />
      </div>
    </section>
  </div>
</template>
