<script setup lang="ts">
import { computed, h, onMounted, reactive, ref, watch } from 'vue'
import dayjs from 'dayjs'
import {
  NButton,
  NImage,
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
  ExternalLink,
  Image as ImageIcon,
  Megaphone,
  Pencil,
  Pin,
  Plus,
  RefreshCw,
  Trash2
} from 'lucide-vue-next'
import {
  createAdminBannerNoticeApi,
  deleteAdminBannerNoticeApi,
  listAdminBannersNoticesApi,
  updateAdminBannerNoticeApi
} from '@/api/admin'
import type { BannerNotice } from '@/types/models'
import type { BannerNoticePayload } from '@/types/workspace'
import ImageUploader from '@/components/ImageUploader.vue'

type ContentTab = 'BANNER' | 'NOTICE'

const STATUS_FILTER_OPTIONS: SelectOption[] = [
  { label: '全部发布状态', value: -1 },
  { label: '启用展示中', value: 1 },
  { label: '已停用下线', value: 0 }
]

const message = useMessage()
const dialog = useDialog()

const activeTab = ref<ContentTab>('BANNER')
const statusFilter = ref<number>(-1)
const loading = ref<boolean>(false)
const items = ref<BannerNotice[]>([])
const togglingIds = ref<Set<number>>(new Set())

// Create / Edit Modal
const modalOpen = ref<boolean>(false)
const saving = ref<boolean>(false)
const editingId = ref<number | null>(null)
const formRef = ref<FormInst | null>(null)
const bannerImages = ref<string[]>([])

const formModel = reactive<{
  contentType: ContentTab
  title: string
  content: string
  linkUrl: string
  sortOrder: number | null
  isPinned: boolean
  status: boolean
}>({
  contentType: 'BANNER',
  title: '',
  content: '',
  linkUrl: '',
  sortOrder: 0,
  isPinned: false,
  status: true
})

const formRules: FormRules = {
  title: [
    { required: true, message: '请填写标题', trigger: ['blur', 'input'] },
    { max: 100, message: '标题不能超过 100 字', trigger: ['blur', 'input'] }
  ],
  content: [
    {
      validator: (_rule, value: string) => {
        if (formModel.contentType === 'NOTICE' && (!value || !value.trim())) {
          return new Error('门店公告正文不能为空')
        }
        return true
      },
      trigger: ['blur', 'input']
    }
  ],
  linkUrl: [{ max: 255, message: '跳转链接不能超过 255 字符', trigger: ['blur', 'input'] }]
}

function formatDateTime(val: string | null | undefined): string {
  if (!val) return '-'
  const d = dayjs(val)
  return d.isValid() ? d.format('YYYY-MM-DD HH:mm') : val
}

async function fetchContents(): Promise<void> {
  loading.value = true
  try {
    items.value = await listAdminBannersNoticesApi({
      contentType: activeTab.value,
      status: statusFilter.value === -1 ? undefined : statusFilter.value
    })
  } catch {
    // Handled globally by Axios interceptor
  } finally {
    loading.value = false
  }
}

watch(activeTab, () => {
  fetchContents()
})

function handleStatusFilterChange(val: string | number | null): void {
  statusFilter.value = typeof val === 'number' ? val : -1
  fetchContents()
}

function openCreateModal(): void {
  editingId.value = null
  formModel.contentType = activeTab.value
  formModel.title = ''
  formModel.content = ''
  formModel.linkUrl = ''
  formModel.sortOrder = items.value.length > 0 ? items.value.length + 1 : 1
  formModel.isPinned = false
  formModel.status = true
  bannerImages.value = []
  modalOpen.value = true
}

function openEditModal(row: BannerNotice): void {
  editingId.value = row.id
  formModel.contentType = row.contentType === 'NOTICE' ? 'NOTICE' : 'BANNER'
  formModel.title = row.title
  formModel.content = row.content || ''
  formModel.linkUrl = row.linkUrl || ''
  formModel.sortOrder = row.sortOrder ?? 0
  formModel.isPinned = row.isPinned === 1
  formModel.status = row.status === 1
  bannerImages.value = row.imageUrl ? [row.imageUrl] : []
  modalOpen.value = true
}

async function handleSave(): Promise<void> {
  if (!formRef.value) return
  try {
    await formRef.value.validate()
  } catch {
    return
  }

  if (formModel.contentType === 'NOTICE' && !formModel.content.trim()) {
    message.warning('门店公告正文不能为空')
    return
  }

  saving.value = true
  try {
    const payload: BannerNoticePayload = {
      contentType: formModel.contentType,
      title: formModel.title.trim(),
      imageUrl: formModel.contentType === 'BANNER' ? (bannerImages.value[0] ?? null) : null,
      content: formModel.content.trim() || null,
      linkUrl: formModel.linkUrl.trim() || null,
      isPinned: formModel.isPinned ? 1 : 0,
      sortOrder: formModel.sortOrder ?? 0,
      status: formModel.status ? 1 : 0
    }

    if (editingId.value !== null) {
      await updateAdminBannerNoticeApi(editingId.value, payload)
      message.success(formModel.contentType === 'BANNER' ? '轮播图已更新' : '门店公告已更新')
    } else {
      await createAdminBannerNoticeApi(payload)
      message.success(formModel.contentType === 'BANNER' ? '轮播图已创建' : '门店公告已发布')
    }
    modalOpen.value = false
    await fetchContents()
  } catch {
    // Handled globally by Axios interceptor
  } finally {
    saving.value = false
  }
}

async function handleToggleNoticePinned(row: BannerNotice, nextPinned: boolean): Promise<void> {
  if (togglingIds.value.has(row.id)) return
  const nextSet = new Set(togglingIds.value)
  nextSet.add(row.id)
  togglingIds.value = nextSet

  try {
    await updateAdminBannerNoticeApi(row.id, {
      contentType: row.contentType,
      title: row.title,
      imageUrl: row.imageUrl,
      content: row.content,
      linkUrl: row.linkUrl,
      isPinned: nextPinned ? 1 : 0,
      sortOrder: row.sortOrder,
      status: row.status
    })
    message.success(nextPinned ? '已置顶该公告' : '已取消公告置顶')
    await fetchContents()
  } catch {
    // Handled globally by Axios interceptor
  } finally {
    const doneSet = new Set(togglingIds.value)
    doneSet.delete(row.id)
    togglingIds.value = doneSet
  }
}

function confirmDelete(row: BannerNotice): void {
  const typeLabel = row.contentType === 'NOTICE' ? '门店公告' : '轮播图'
  dialog.warning({
    title: `确认删除${typeLabel}`,
    content: `确定要删除${typeLabel}「${row.title}」吗？删除后前台首页将立即移除该展示项。`,
    positiveText: '确认删除',
    negativeText: '取消',
    onPositiveClick: async () => {
      try {
        await deleteAdminBannerNoticeApi(row.id)
        message.success(`已删除${typeLabel}「${row.title}」`)
        await fetchContents()
      } catch {
        // Handled globally by Axios interceptor
      }
    }
  })
}

const bannerColumns = computed<DataTableColumns<BannerNotice>>(() => [
  {
    title: '轮播图预览',
    key: 'preview',
    width: 170,
    render(row) {
      if (!row.imageUrl) {
        return h(
          'div',
          {
            class:
              'w-[136px] h-[68px] rounded-xl bg-[#FAF9F6] border border-dashed border-borderWarm flex flex-col items-center justify-center text-[#9CA3AF] text-xs gap-1'
          },
          [h(ImageIcon, { class: 'w-4 h-4' }), h('span', '暂无配图')]
        )
      }
      return h(NImage, {
        src: row.imageUrl,
        width: 136,
        height: 68,
        objectFit: 'cover',
        class: 'rounded-xl overflow-hidden border border-borderWarm cursor-pointer'
      })
    }
  },
  {
    title: '轮播图标题与简介',
    key: 'title',
    minWidth: 230,
    render(row) {
      return h('div', { class: 'space-y-1 min-w-0' }, [
        h('div', { class: 'flex items-center gap-1.5 flex-wrap' }, [
          h('span', { class: 'text-sm font-semibold text-[#1F2937]' }, row.title),
          row.isPinned === 1
            ? h(
                NTag,
                { size: 'tiny', round: true, bordered: false, type: 'warning' },
                {
                  icon: () => h(Pin, { class: 'w-3 h-3' }),
                  default: () => '置顶'
                }
              )
            : null
        ]),
        row.content
          ? h('p', { class: 'text-xs text-[#6B7280] m-0 line-clamp-2' }, row.content)
          : h('span', { class: 'text-xs text-[#9CA3AF]' }, '无副标题说明')
      ])
    }
  },
  {
    title: '跳转链接',
    key: 'linkUrl',
    width: 210,
    ellipsis: { tooltip: true },
    render(row) {
      if (!row.linkUrl) {
        return h('span', { class: 'text-xs text-[#9CA3AF]' }, '无跳转链接')
      }
      return h('div', { class: 'inline-flex items-center gap-1 text-xs text-brand font-mono' }, [
        h(ExternalLink, { class: 'w-3.5 h-3.5 shrink-0' }),
        h('span', { class: 'truncate' }, row.linkUrl)
      ])
    }
  },
  {
    title: '排序值',
    key: 'sortOrder',
    width: 90,
    align: 'center',
    render(row) {
      return h('span', { class: 'text-sm font-medium text-[#374151] tabular-nums' }, String(row.sortOrder ?? 0))
    }
  },
  {
    title: '展示状态',
    key: 'status',
    width: 115,
    align: 'center',
    render(row) {
      return h(
        NTag,
        {
          size: 'small',
          round: true,
          bordered: false,
          type: row.status === 1 ? 'success' : 'default'
        },
        { default: () => (row.status === 1 ? '前台展示中' : '已下线') }
      )
    }
  },
  {
    title: '操作',
    key: 'actions',
    width: 136,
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

const noticeColumns = computed<DataTableColumns<BannerNotice>>(() => [
  {
    title: '公告标题',
    key: 'title',
    width: 230,
    render(row) {
      return h('div', { class: 'space-y-1' }, [
        h('div', { class: 'text-sm font-semibold text-[#1F2937]' }, row.title),
        h(
          'div',
          { class: 'text-[11px] text-[#9CA3AF] tabular-nums' },
          `发布于 ${formatDateTime(row.createdAt)}`
        )
      ])
    }
  },
  {
    title: '公告正文预览',
    key: 'content',
    minWidth: 300,
    ellipsis: { tooltip: true },
    render(row) {
      return h(
        'span',
        { class: 'text-xs sm:text-sm text-[#4B5563]' },
        row.content || '暂无正文内容'
      )
    }
  },
  {
    title: '置顶展示',
    key: 'isPinned',
    width: 105,
    align: 'center',
    render(row) {
      return h(NSwitch, {
        value: row.isPinned === 1,
        loading: togglingIds.value.has(row.id),
        onUpdateValue: (val: boolean) => handleToggleNoticePinned(row, val)
      })
    }
  },
  {
    title: '状态',
    key: 'status',
    width: 110,
    align: 'center',
    render(row) {
      return h(
        NTag,
        {
          size: 'small',
          round: true,
          bordered: false,
          type: row.status === 1 ? 'success' : 'default'
        },
        { default: () => (row.status === 1 ? '展示中' : '已下线') }
      )
    }
  },
  {
    title: '排序值',
    key: 'sortOrder',
    width: 88,
    align: 'center',
    render(row) {
      return h('span', { class: 'text-sm font-medium text-[#374151] tabular-nums' }, String(row.sortOrder ?? 0))
    }
  },
  {
    title: '操作',
    key: 'actions',
    width: 136,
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
  fetchContents()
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
          <ImageIcon v-if="activeTab === 'BANNER'" class="w-3.5 h-3.5" />
          <Megaphone v-else class="w-3.5 h-3.5" />
          <span>前台内容与门户运营中心</span>
        </div>
        <h1 class="text-xl sm:text-2xl font-bold text-[#1F2937] m-0">首页轮播与门店公告</h1>
        <p class="text-sm text-[#6B7280] mt-1.5 mb-0">
          管理宠物主端首页视觉轮播横幅、营业时间通知与节日护理公告。
        </p>
      </div>

      <div class="flex flex-wrap items-center gap-2.5 shrink-0">
        <n-button secondary :loading="loading" @click="fetchContents">
          <template #icon>
            <RefreshCw class="w-4 h-4" />
          </template>
          刷新
        </n-button>
        <n-button type="primary" @click="openCreateModal">
          <template #icon>
            <Plus class="w-4 h-4" />
          </template>
          {{ activeTab === 'BANNER' ? '新增轮播图' : '发布门店公告' }}
        </n-button>
      </div>
    </section>

    <!-- Main Content Card with Tabs -->
    <section class="bg-white rounded-2xl border border-borderWarm shadow-soft p-4 sm:p-5 space-y-4">
      <div class="flex flex-col sm:flex-row sm:items-center justify-between gap-3 border-b border-borderWarm pb-3">
        <n-tabs
          v-model:value="activeTab"
          type="segment"
          animated
          class="w-full sm:w-[320px]"
        >
          <n-tab name="BANNER">轮播图 BANNER</n-tab>
          <n-tab name="NOTICE">门店公告 NOTICE</n-tab>
        </n-tabs>

        <div class="flex items-center gap-3">
          <div class="w-[165px]">
            <n-select
              :value="statusFilter"
              :options="STATUS_FILTER_OPTIONS"
              size="small"
              @update:value="handleStatusFilterChange"
            />
          </div>
          <span class="text-xs text-[#9CA3AF] tabular-nums shrink-0">
            共 {{ items.length }} 条
          </span>
        </div>
      </div>

      <n-data-table
        v-if="activeTab === 'BANNER'"
        :columns="bannerColumns"
        :data="items"
        :loading="loading"
        :row-key="(row: BannerNotice) => row.id"
        :bordered="false"
        :single-line="false"
        :scroll-x="980"
      />

      <n-data-table
        v-else
        :columns="noticeColumns"
        :data="items"
        :loading="loading"
        :row-key="(row: BannerNotice) => row.id"
        :bordered="false"
        :single-line="false"
        :scroll-x="980"
      />
    </section>

    <!-- Create / Edit Modal -->
    <n-modal
      v-model:show="modalOpen"
      preset="card"
      :title="
        editingId !== null
          ? formModel.contentType === 'BANNER'
            ? '编辑首页轮播图'
            : '编辑门店公告'
          : formModel.contentType === 'BANNER'
            ? '新增首页轮播图'
            : '发布门店公告'
      "
      :bordered="false"
      class="w-[94vw] max-w-[580px]"
      :mask-closable="false"
    >
      <n-form
        ref="formRef"
        :model="formModel"
        :rules="formRules"
        label-placement="top"
      >
        <n-form-item
          :label="formModel.contentType === 'BANNER' ? '轮播图标题' : '公告标题'"
          path="title"
        >
          <n-input
            v-model:value="formModel.title"
            :placeholder="
              formModel.contentType === 'BANNER'
                ? '例如：春季换毛季深度SPA护理季'
                : '例如：五一假期门店营业时间及预约提醒'
            "
            maxlength="100"
            show-count
          />
        </n-form-item>

        <n-form-item
          v-if="formModel.contentType === 'BANNER'"
          label="轮播图封面（建议宽屏 16:7 高清横图）"
        >
          <ImageUploader
            v-model="bannerImages"
            biz-type="banner"
            :max-count="1"
            hint="支持 JPG / JPEG / PNG / WEBP，单张不超过 5MB，最多 1 张"
          />
        </n-form-item>

        <n-form-item
          :label="formModel.contentType === 'NOTICE' ? '公告正文内容（必填）' : '轮播图副标题 / 简介（选填）'"
          path="content"
        >
          <n-input
            v-model:value="formModel.content"
            type="textarea"
            :autosize="{ minRows: formModel.contentType === 'NOTICE' ? 4 : 2, maxRows: 8 }"
            :placeholder="
              formModel.contentType === 'NOTICE'
                ? '请输入完整的门店公告正文内容，将直接向宠物主展示...'
                : '可选填简短的宣传语或活动介绍'
            "
          />
        </n-form-item>

        <div class="grid grid-cols-1 sm:grid-cols-2 gap-x-4">
          <n-form-item label="点击跳转链接（选填）" path="linkUrl">
            <n-input
              v-model:value="formModel.linkUrl"
              placeholder="例如：/services 或 /booking"
              maxlength="255"
            />
          </n-form-item>

          <n-form-item label="排序权重（数值越小越靠前）" path="sortOrder">
            <n-input-number
              v-model:value="formModel.sortOrder"
              :min="0"
              :max="9999"
              class="w-full"
            />
          </n-form-item>
        </div>

        <div class="grid grid-cols-1 sm:grid-cols-2 gap-x-4">
          <n-form-item label="置顶展示">
            <div class="flex items-center gap-2.5 h-8">
              <n-switch v-model:value="formModel.isPinned" />
              <span class="text-xs text-[#6B7280]">
                {{ formModel.isPinned ? '置顶优先展示' : '按排序权重展示' }}
              </span>
            </div>
          </n-form-item>

          <n-form-item label="发布状态">
            <div class="flex items-center gap-2.5 h-8">
              <n-switch v-model:value="formModel.status" />
              <span class="text-xs text-[#6B7280]">
                {{ formModel.status ? '启用并在前台展示' : '下线隐藏（仅后台可见）' }}
              </span>
            </div>
          </n-form-item>
        </div>
      </n-form>

      <template #footer>
        <div class="flex justify-end gap-2.5">
          <n-button @click="modalOpen = false">取消</n-button>
          <n-button type="primary" :loading="saving" @click="handleSave">
            {{ editingId !== null ? '保存更新' : '立即发布' }}
          </n-button>
        </div>
      </template>
    </n-modal>
  </div>
</template>
