<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue'
import dayjs from 'dayjs'
import {
  NAvatar,
  NButton,
  NImage,
  NImageGroup,
  NRate,
  NSwitch,
  NTag,
  useMessage,
  type DataTableColumns,
  type FormInst,
  type FormRules,
  type SelectOption
} from 'naive-ui'
import {
  MessageSquareHeart,
  MessageSquareReply,
  RefreshCw,
  RotateCcw,
  Search
} from 'lucide-vue-next'
import {
  listAdminGroomersApi,
  pageAdminReviewsApi,
  replyAdminReviewApi,
  toggleAdminReviewVisibilityApi
} from '@/api/admin'
import type { AdminGroomer, AdminReviewItem } from '@/types/workspace'

const VISIBLE_FILTER_OPTIONS: SelectOption[] = [
  { label: '全部可见状态', value: -1 },
  { label: '前台公开显示', value: 1 },
  { label: '已隐藏（不计均分）', value: 0 }
]

const MIN_RATING_OPTIONS: SelectOption[] = [
  { label: '全部评分', value: 0 },
  { label: '仅 5 星好评', value: 5 },
  { label: '4 星及以上', value: 4 },
  { label: '3 星及以上', value: 3 },
  { label: '2 星及以上', value: 2 },
  { label: '1 星及以上', value: 1 }
]

const REPLIED_FILTER_OPTIONS: SelectOption[] = [
  { label: '全部回复状态', value: 'ALL' },
  { label: '待官方回复', value: 'UNREPLIED' },
  { label: '已官方回复', value: 'REPLIED' }
]

const QUICK_REPLY_TEMPLATES: string[] = [
  '非常感谢您对宠悦家的认可与信赖！很高兴小宝贝喜欢这次的洗护体验，期待下次再见~',
  '感谢您的宝贵反馈！我们已经将您的建议同步给洗护团队持续优化，祝爱宠健康快乐成长！',
  '非常抱歉本次服务未能让您完全满意，店长已安排专员联系您跟进改善，感谢您的监督与包容。'
]

const message = useMessage()

const loading = ref<boolean>(false)
const reviews = ref<AdminReviewItem[]>([])
const groomers = ref<AdminGroomer[]>([])
const total = ref<number>(0)
const page = ref<number>(1)
const size = ref<number>(10)
const togglingIds = ref<Set<number>>(new Set())

const filters = reactive<{
  groomerId: number | null
  visible: number
  minRating: number
  replied: 'ALL' | 'REPLIED' | 'UNREPLIED'
  keyword: string
}>({
  groomerId: null,
  visible: -1,
  minRating: 0,
  replied: 'ALL',
  keyword: ''
})

const groomerOptions = computed<SelectOption[]>(() =>
  groomers.value.map((g) => ({
    label: `${g.nickname}（${g.employeeNo}）`,
    value: g.id
  }))
)

// Reply Modal
const replyModalOpen = ref<boolean>(false)
const replySaving = ref<boolean>(false)
const activeReview = ref<AdminReviewItem | null>(null)
const replyFormRef = ref<FormInst | null>(null)
const replyForm = reactive<{ merchantReply: string }>({
  merchantReply: ''
})

const replyRules: FormRules = {
  merchantReply: [
    { required: true, message: '请填写官方回复内容', trigger: ['blur', 'input'] },
    { max: 500, message: '回复内容不能超过 500 字', trigger: ['blur', 'input'] }
  ]
}

function formatDateTime(val: string | null | undefined): string {
  if (!val) return '-'
  const d = dayjs(val)
  return d.isValid() ? d.format('YYYY-MM-DD HH:mm') : val
}

async function fetchGroomers(): Promise<void> {
  try {
    groomers.value = await listAdminGroomersApi()
  } catch {
    groomers.value = []
  }
}

async function fetchReviews(): Promise<void> {
  loading.value = true
  try {
    const repliedParam =
      filters.replied === 'REPLIED'
        ? true
        : filters.replied === 'UNREPLIED'
          ? false
          : undefined

    const res = await pageAdminReviewsApi({
      groomerId: filters.groomerId ?? undefined,
      visible: filters.visible === -1 ? undefined : filters.visible,
      minRating: filters.minRating > 0 ? filters.minRating : undefined,
      replied: repliedParam,
      keyword: filters.keyword.trim() || undefined,
      page: page.value,
      size: size.value
    })
    reviews.value = res.records ?? []
    total.value = res.total ?? 0
    if (reviews.value.length === 0 && page.value > 1) {
      page.value = total.value > 0 ? Math.max(1, Math.ceil(total.value / size.value)) : 1
      if (total.value > 0) {
        const retryRes = await pageAdminReviewsApi({
          groomerId: filters.groomerId ?? undefined,
          visible: filters.visible === -1 ? undefined : filters.visible,
          minRating: filters.minRating > 0 ? filters.minRating : undefined,
          replied: repliedParam,
          keyword: filters.keyword.trim() || undefined,
          page: page.value,
          size: size.value
        })
        reviews.value = retryRes.records ?? []
        total.value = retryRes.total ?? 0
      }
    }
  } catch {
    // Handled globally by Axios interceptor
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  page.value = 1
  fetchReviews()
}

function handleGroomerFilterChange(val: string | number | null): void {
  filters.groomerId = val === null || val === '' ? null : Number(val)
  handleSearch()
}

function handleVisibleFilterChange(val: string | number | null): void {
  filters.visible = typeof val === 'number' ? val : -1
  handleSearch()
}

function handleMinRatingChange(val: string | number | null): void {
  filters.minRating = typeof val === 'number' ? val : 0
  handleSearch()
}

function handleRepliedFilterChange(val: string | number | null): void {
  filters.replied = val === 'REPLIED' || val === 'UNREPLIED' ? val : 'ALL'
  handleSearch()
}

function handleReset(): void {
  filters.groomerId = null
  filters.visible = -1
  filters.minRating = 0
  filters.replied = 'ALL'
  filters.keyword = ''
  page.value = 1
  fetchReviews()
}

function handlePageChange(nextPage: number): void {
  page.value = nextPage
  fetchReviews()
}

function handlePageSizeChange(nextSize: number): void {
  size.value = nextSize
  page.value = 1
  fetchReviews()
}

async function handleToggleVisibility(row: AdminReviewItem, nextVisible: boolean): Promise<void> {
  if (togglingIds.value.has(row.id)) return
  const nextSet = new Set(togglingIds.value)
  nextSet.add(row.id)
  togglingIds.value = nextSet

  try {
    const updated = await toggleAdminReviewVisibilityApi(row.id, {
      visible: nextVisible ? 1 : 0
    })
    message.success(
      nextVisible
        ? '评价已恢复前台公开展示，洗护师均分已重算'
        : '评价已设为隐藏，洗护师均分已重算'
    )
    if (filters.visible !== -1) {
      await fetchReviews()
    } else {
      const idx = reviews.value.findIndex((item) => item.id === row.id)
      if (idx >= 0) {
        reviews.value[idx] = updated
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

function openReplyModal(row: AdminReviewItem): void {
  activeReview.value = row
  replyForm.merchantReply = row.merchantReply || ''
  replyModalOpen.value = true
}

function applyReplyTemplate(tpl: string): void {
  replyForm.merchantReply = tpl
}

async function handleSubmitReply(): Promise<void> {
  if (!activeReview.value || !replyFormRef.value) return
  try {
    await replyFormRef.value.validate()
  } catch {
    return
  }

  replySaving.value = true
  try {
    const updated = await replyAdminReviewApi(activeReview.value.id, {
      merchantReply: replyForm.merchantReply.trim()
    })
    message.success('门店官方回复已发布')
    replyModalOpen.value = false
    if (filters.replied === 'UNREPLIED') {
      if (reviews.value.length <= 1 && page.value > 1) {
        page.value -= 1
      }
      await fetchReviews()
    } else {
      const idx = reviews.value.findIndex((item) => item.id === updated.id)
      if (idx >= 0) {
        reviews.value[idx] = updated
      }
    }
  } catch {
    // Handled globally by Axios interceptor
  } finally {
    replySaving.value = false
  }
}

const columns = computed<DataTableColumns<AdminReviewItem>>(() => [
  {
    title: '订单与客户',
    key: 'orderAndOwner',
    width: 176,
    render(row) {
      const initial = (row.ownerNickname || '主').slice(0, 1)
      return h('div', { class: 'space-y-1.5 min-w-0' }, [
        h(
          'div',
          { class: 'text-xs font-semibold text-[#1F2937] tabular-nums' },
          row.orderNo || `订单 #${row.appointmentId}`
        ),
        h('div', { class: 'flex items-center gap-2 min-w-0' }, [
          h(
            NAvatar,
            {
              round: true,
              size: 26,
              src: row.ownerAvatarUrl || undefined,
              class: 'bg-brand-surface text-brand text-[11px] font-semibold shrink-0'
            },
            { default: () => initial }
          ),
          h('div', { class: 'min-w-0' }, [
            h(
              'div',
              { class: 'text-xs font-medium text-[#374151] truncate' },
              row.ownerNickname || `用户 #${row.ownerId}`
            ),
            h(
              'div',
              { class: 'text-[11px] text-[#6B7280] truncate' },
              `${row.petName || '爱宠'}${row.petBreed ? ` · ${row.petBreed}` : ''}`
            )
          ])
        ]),
        h(
          'div',
          { class: 'text-[11px] text-[#9CA3AF] tabular-nums' },
          formatDateTime(row.createdAt)
        )
      ])
    }
  },
  {
    title: '洗护师与评分',
    key: 'ratings',
    width: 186,
    render(row) {
      return h('div', { class: 'space-y-1.5' }, [
        h(
          'div',
          { class: 'text-xs font-semibold text-[#1F2937]' },
          `洗护师：${row.groomerNickname || `#${row.groomerId}`}`
        ),
        h('div', { class: 'flex items-center gap-1.5 text-xs text-[#6B7280]' }, [
          h('span', { class: 'shrink-0' }, '服务'),
          h(NRate, {
            readonly: true,
            size: 'small',
            value: row.serviceRating
          }),
          h('span', { class: 'text-[#B45309] font-semibold tabular-nums' }, `${row.serviceRating}.0`)
        ]),
        h('div', { class: 'flex items-center gap-1.5 text-xs text-[#6B7280]' }, [
          h('span', { class: 'shrink-0' }, '手艺'),
          h(NRate, {
            readonly: true,
            size: 'small',
            value: row.groomerRating
          }),
          h('span', { class: 'text-[#B45309] font-semibold tabular-nums' }, `${row.groomerRating}.0`)
        ])
      ])
    }
  },
  {
    title: '评价内容与晒图',
    key: 'content',
    minWidth: 255,
    render(row) {
      const children = []

      if (row.tags && row.tags.length > 0) {
        children.push(
          h(
            'div',
            { class: 'flex flex-wrap gap-1 mb-1.5' },
            row.tags.map((tag, idx) =>
              h(
                NTag,
                {
                  key: `${row.id}-tag-${idx}`,
                  size: 'tiny',
                  round: true,
                  bordered: false,
                  type: 'success'
                },
                { default: () => tag }
              )
            )
          )
        )
      }

      children.push(
        h(
          'p',
          {
            class: row.content
              ? 'text-xs sm:text-sm text-[#374151] leading-relaxed m-0 break-words whitespace-pre-wrap'
              : 'text-xs text-[#9CA3AF] italic m-0'
          },
          row.content || '客户未填写文字评价内容'
        )
      )

      if (row.imageUrls && row.imageUrls.length > 0) {
        children.push(
          h('div', { class: 'mt-2' }, [
            h(
              NImageGroup,
              {},
              {
                default: () =>
                  h(
                    'div',
                    { class: 'flex flex-wrap gap-1.5' },
                    row.imageUrls.map((url, idx) =>
                      h(NImage, {
                        key: `${row.id}-img-${idx}`,
                        src: url,
                        width: 52,
                        height: 52,
                        objectFit: 'cover',
                        class: 'rounded-lg overflow-hidden border border-borderWarm cursor-pointer'
                      })
                    )
                  )
              }
            )
          ])
        )
      }

      return h('div', { class: 'py-1' }, children)
    }
  },
  {
    title: '门店官方回复',
    key: 'merchantReply',
    minWidth: 205,
    render(row) {
      if (!row.merchantReply) {
        return h(
          NTag,
          { size: 'small', round: true, bordered: false, type: 'warning' },
          { default: () => '待官方回复' }
        )
      }
      return h('div', { class: 'p-2.5 rounded-xl bg-brand-surface/50 border border-brand/20 space-y-1' }, [
        h(
          'p',
          { class: 'text-xs text-[#1F2937] leading-relaxed m-0 break-words whitespace-pre-wrap' },
          row.merchantReply
        ),
        row.repliedAt
          ? h(
              'div',
              { class: 'text-[11px] text-[#6B7280] tabular-nums' },
              `回复于 ${formatDateTime(row.repliedAt)}`
            )
          : null
      ])
    }
  },
  {
    title: '前台可见',
    key: 'visible',
    width: 86,
    align: 'center',
    render(row) {
      return h('div', { class: 'flex flex-col items-center gap-1' }, [
        h(NSwitch, {
          size: 'small',
          value: row.visible === 1,
          loading: togglingIds.value.has(row.id),
          onUpdateValue: (val: boolean) => handleToggleVisibility(row, val)
        }),
        h(
          'span',
          { class: row.visible === 1 ? 'text-[11px] text-brand' : 'text-[11px] text-[#9CA3AF]' },
          row.visible === 1 ? '公开' : '隐藏'
        )
      ])
    }
  },
  {
    title: '操作',
    key: 'actions',
    width: 108,
    fixed: 'right',
    render(row) {
      return h(
        NButton,
        {
          size: 'tiny',
          type: row.merchantReply ? 'default' : 'primary',
          secondary: true,
          onClick: () => openReplyModal(row)
        },
        {
          icon: () => h(MessageSquareReply, { class: 'w-3.5 h-3.5' }),
          default: () => (row.merchantReply ? '修改回复' : '官方回复')
        }
      )
    }
  }
])

onMounted(() => {
  fetchGroomers()
  fetchReviews()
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
          class="inline-flex items-center gap-1.5 text-xs font-semibold text-[#C86E22] bg-apricot-surface px-3 py-1 rounded-full mb-2"
        >
          <MessageSquareHeart class="w-3.5 h-3.5" />
          <span>门店口碑运营与评价审核</span>
        </div>
        <h1 class="text-xl sm:text-2xl font-bold text-[#1F2937] m-0">客户口碑与评价管理</h1>
        <p class="text-sm text-[#6B7280] mt-1.5 mb-0">
          审核评价内容、发布门店官方温暖回复，并实时管控前台评价广场的可见状态与洗护师均分。
        </p>
      </div>

      <div class="flex flex-wrap items-center gap-2.5 shrink-0">
        <n-tag round :bordered="false" type="warning" class="tabular-nums">
          共 {{ total }} 条服务评价
        </n-tag>
        <n-button secondary :loading="loading" @click="fetchReviews">
          <template #icon>
            <RefreshCw class="w-4 h-4" />
          </template>
          刷新
        </n-button>
      </div>
    </section>

    <!-- Filters -->
    <section class="bg-white rounded-2xl border border-borderWarm shadow-soft p-4 sm:p-5">
      <div class="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-[1fr_1fr_0.9fr_1fr_1.35fr_132px] gap-3">
        <n-select
          :value="filters.groomerId"
          :options="groomerOptions"
          clearable
          filterable
          placeholder="按洗护师筛选"
          @update:value="handleGroomerFilterChange"
        />

        <n-select
          :value="filters.visible"
          :options="VISIBLE_FILTER_OPTIONS"
          @update:value="handleVisibleFilterChange"
        />

        <n-select
          :value="filters.minRating"
          :options="MIN_RATING_OPTIONS"
          @update:value="handleMinRatingChange"
        />

        <n-select
          :value="filters.replied"
          :options="REPLIED_FILTER_OPTIONS"
          @update:value="handleRepliedFilterChange"
        />

        <n-input
          v-model:value="filters.keyword"
          clearable
          placeholder="搜索订单号/客户/评价"
          @keyup.enter="handleSearch"
          @clear="handleSearch"
        >
          <template #prefix>
            <Search class="w-4 h-4 text-[#9CA3AF]" />
          </template>
        </n-input>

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
        :data="reviews"
        :loading="loading"
        :row-key="(row: AdminReviewItem) => row.id"
        :bordered="false"
        :single-line="false"
        :scroll-x="1040"
      />

      <div class="mt-4 pt-4 border-t border-borderWarm flex flex-col sm:flex-row items-center justify-between gap-3">
        <span class="text-xs text-[#6B7280] tabular-nums">
          共 {{ total }} 条评价，当前第 {{ page }} 页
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

    <!-- Official Reply Modal -->
    <n-modal
      v-model:show="replyModalOpen"
      preset="card"
      :title="activeReview?.merchantReply ? '修改门店官方回复' : '发布门店官方回复'"
      :bordered="false"
      class="w-[94vw] max-w-[560px]"
      :mask-closable="false"
    >
      <div
        v-if="activeReview"
        class="mb-4 p-3.5 rounded-xl bg-[#FAF9F6] border border-borderWarm space-y-2 text-xs"
      >
        <div class="flex flex-wrap items-center justify-between gap-2">
          <span class="font-semibold text-[#1F2937]">
            {{ activeReview.ownerNickname || '匿名客户' }} · {{ activeReview.petName || '爱宠' }}
          </span>
          <span class="text-[#6B7280] tabular-nums">
            服务 {{ activeReview.serviceRating }} 星 / 洗护师 {{ activeReview.groomerRating }} 星
          </span>
        </div>
        <p class="text-sm text-[#374151] leading-relaxed m-0">
          {{ activeReview.content || '客户未填写文字评价' }}
        </p>
      </div>

      <div class="mb-3">
        <div class="text-xs font-medium text-[#6B7280] mb-2">温暖快捷回复模板（点击填入）：</div>
        <div class="flex flex-wrap gap-1.5">
          <button
            v-for="(tpl, idx) in QUICK_REPLY_TEMPLATES"
            :key="idx"
            type="button"
            class="text-left text-xs px-2.5 py-1.5 rounded-lg bg-[#FAF9F6] hover:bg-brand-surface/60 text-[#4B5563] hover:text-brand border border-borderWarm transition-colors cursor-pointer"
            @click="applyReplyTemplate(tpl)"
          >
            {{ tpl.slice(0, 20) }}...
          </button>
        </div>
      </div>

      <n-form
        ref="replyFormRef"
        :model="replyForm"
        :rules="replyRules"
        label-placement="top"
      >
        <n-form-item label="门店官方回复内容" path="merchantReply">
          <n-input
            v-model:value="replyForm.merchantReply"
            type="textarea"
            :autosize="{ minRows: 3, maxRows: 6 }"
            placeholder="请输入真诚、温暖的门店回复内容，提交后将展示在评价广场对应评价下方..."
            maxlength="500"
            show-count
          />
        </n-form-item>
      </n-form>

      <template #footer>
        <div class="flex justify-end gap-2.5">
          <n-button @click="replyModalOpen = false">取消</n-button>
          <n-button type="primary" :loading="replySaving" @click="handleSubmitReply">
            发布回复
          </n-button>
        </div>
      </template>
    </n-modal>
  </div>
</template>
