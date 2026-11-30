<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import dayjs from 'dayjs'
import { useMessage, type FormInst, type FormRules } from 'naive-ui'
import {
  AlertTriangle,
  BookHeart,
  Calendar,
  CheckCircle2,
  ClipboardCheck,
  Copy,
  MessageSquareText,
  Phone,
  RefreshCw,
  Scissors,
  ShieldAlert,
  Sparkles,
  UserRound
} from 'lucide-vue-next'
import { pageAbnormalCheckupsApi, recordCheckupFollowUpApi } from '@/api/admin'
import {
  CHECKUP_COAT_LABELS,
  CHECKUP_COAT_TAG_TYPES,
  CHECKUP_EAR_LABELS,
  CHECKUP_EAR_TAG_TYPES,
  CHECKUP_MOOD_LABELS,
  CHECKUP_MOOD_TAG_TYPES,
  CHECKUP_SKIN_LABELS,
  CHECKUP_SKIN_TAG_TYPES,
  FOLLOW_UP_STATUS_LABELS,
  FOLLOW_UP_STATUS_TAG_TYPES,
  PET_SPECIES_LABELS,
  getEnumLabel,
  getEnumTagType
} from '@/types/enums'
import type { AbnormalCheckupItem } from '@/types/workspace'

type StatusFilter = 'ALL' | 'PENDING' | 'FOLLOWED'

const STATUS_PILLS: Array<{ value: StatusFilter; label: string }> = [
  { value: 'ALL', label: '全部异常' },
  { value: 'PENDING', label: '待门店跟进' },
  { value: 'FOLLOWED', label: '已完成跟进' }
]

const QUICK_FOLLOWUP_TEMPLATES: string[] = [
  '已电话联系宠物主告知初检异常情况，宠物主已知悉并表示回家继续观察。',
  '已致电宠物主同步初检照片与护理建议，建议近期前往宠物医院复查。',
  '已回访确认爱宠皮肤/耳道恢复稳定，已为档案补充洗护注意事项。',
  '因初检评估暂不适宜洗护，已电话致歉安抚并协调退单/改期处理。'
]

const router = useRouter()
const message = useMessage()

const loading = ref<boolean>(false)
const items = ref<AbnormalCheckupItem[]>([])
const total = ref<number>(0)
const page = ref<number>(1)
const size = ref<number>(10)
const statusFilter = ref<StatusFilter>('ALL')

// Follow-up modal state
const followUpModalOpen = ref<boolean>(false)
const followUpSaving = ref<boolean>(false)
const activeCheckup = ref<AbnormalCheckupItem | null>(null)
const followUpFormRef = ref<FormInst | null>(null)
const followUpForm = reactive<{ followUpNote: string }>({
  followUpNote: ''
})

const followUpRules: FormRules = {
  followUpNote: [
    { required: true, message: '请填写回访跟进结果备注', trigger: ['blur', 'input'] },
    { max: 500, message: '跟进备注不能超过 500 字', trigger: ['blur', 'input'] }
  ]
}

function formatDateTime(val: string | null | undefined): string {
  if (!val) return '-'
  const d = dayjs(val)
  return d.isValid() ? d.format('YYYY-MM-DD HH:mm') : val
}

async function fetchCheckups(): Promise<void> {
  loading.value = true
  try {
    const res = await pageAbnormalCheckupsApi({
      followUpStatus: statusFilter.value === 'ALL' ? undefined : statusFilter.value,
      page: page.value,
      size: size.value
    })
    const records = res.records ?? []
    const nextTotal = res.total ?? 0
    if (records.length === 0 && page.value > 1 && nextTotal > 0) {
      page.value = Math.max(1, Math.ceil(nextTotal / size.value))
      await fetchCheckups()
      return
    }
    items.value = records
    total.value = nextTotal
  } catch {
    // Handled globally by Axios interceptor
  } finally {
    loading.value = false
  }
}

function handleSelectStatus(next: StatusFilter): void {
  if (statusFilter.value === next) return
  statusFilter.value = next
  page.value = 1
  fetchCheckups()
}

function handlePageChange(nextPage: number): void {
  page.value = nextPage
  fetchCheckups()
}

function handlePageSizeChange(nextSize: number): void {
  size.value = nextSize
  page.value = 1
  fetchCheckups()
}

async function copyPhone(phone: string | null): Promise<void> {
  if (!phone) return
  try {
    await navigator.clipboard.writeText(phone)
    message.success(`已复制手机号：${phone}`)
  } catch {
    message.info(`宠物主联系电话：${phone}`)
  }
}

function openFollowUpModal(item: AbnormalCheckupItem): void {
  activeCheckup.value = item
  followUpForm.followUpNote = item.followUpNote || ''
  followUpModalOpen.value = true
}

function applyTemplate(tpl: string): void {
  followUpForm.followUpNote = tpl
}

async function handleSubmitFollowUp(): Promise<void> {
  if (!activeCheckup.value || !followUpFormRef.value) return
  try {
    await followUpFormRef.value.validate()
  } catch {
    return
  }

  followUpSaving.value = true
  try {
    const updated = await recordCheckupFollowUpApi(activeCheckup.value.id, {
      followUpNote: followUpForm.followUpNote.trim()
    })
    message.success('已登记门店回访跟进记录')
    followUpModalOpen.value = false
    if (statusFilter.value === 'PENDING') {
      await fetchCheckups()
    } else {
      const idx = items.value.findIndex((x) => x.id === updated.id)
      if (idx >= 0) {
        items.value[idx] = updated
      } else {
        await fetchCheckups()
      }
    }
  } catch {
    // Handled globally by Axios interceptor
  } finally {
    followUpSaving.value = false
  }
}

onMounted(() => {
  fetchCheckups()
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
          class="inline-flex items-center gap-1.5 text-xs font-semibold text-[#C94B2F] bg-[#FEF1EE] px-3 py-1 rounded-full mb-2"
        >
          <ShieldAlert class="w-3.5 h-3.5" />
          <span>健康安全预警与回访闭环</span>
        </div>
        <h1 class="text-xl sm:text-2xl font-bold text-[#1F2937] m-0">洗护初检健康异常台账</h1>
        <p class="text-sm text-[#6B7280] mt-1.5 mb-0">
          追踪洗护师初检发现的皮肤、耳道、毛发、情绪异常及不宜洗护案例，及时电话回访闭环跟进。
        </p>
      </div>

      <div class="flex flex-wrap items-center gap-2.5 shrink-0">
        <n-tag round :bordered="false" type="warning" class="tabular-nums">
          当前筛选 {{ total }} 条异常记录
        </n-tag>
        <n-button secondary :loading="loading" @click="fetchCheckups">
          <template #icon>
            <RefreshCw class="w-4 h-4" />
          </template>
          刷新
        </n-button>
      </div>
    </section>

    <!-- Status Filter Pills -->
    <section class="bg-white rounded-2xl border border-borderWarm shadow-soft p-4">
      <div class="flex flex-wrap items-center justify-between gap-3">
        <div class="flex flex-wrap items-center gap-2">
          <button
            v-for="pill in STATUS_PILLS"
            :key="pill.value"
            type="button"
            class="px-4 py-1.5 rounded-full text-sm font-medium border transition-all cursor-pointer"
            :class="
              statusFilter === pill.value
                ? 'bg-brand text-white border-brand shadow-sm'
                : 'bg-[#FAF9F6] text-[#4B5563] border-borderWarm hover:border-brand/50 hover:text-brand'
            "
            @click="handleSelectStatus(pill.value)"
          >
            {{ pill.label }}
          </button>
        </div>

        <span class="text-xs text-[#9CA3AF]">
          点击宠物主电话可直接复制号码进行回访联系
        </span>
      </div>
    </section>

    <!-- Loading Skeleton -->
    <div v-if="loading && items.length === 0" class="space-y-4">
      <div
        v-for="i in 3"
        :key="i"
        class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 space-y-3"
      >
        <n-skeleton text :repeat="2" />
        <n-skeleton height="72px" :sharp="false" class="rounded-xl" />
      </div>
    </div>

    <!-- Empty State -->
    <section
      v-else-if="items.length === 0"
      class="bg-white rounded-2xl border border-borderWarm shadow-soft py-16"
    >
      <n-empty
        :description="
          statusFilter === 'PENDING'
            ? '太棒了！当前没有待跟进的初检异常记录'
            : '暂无符合条件的初检异常记录'
        "
      />
    </section>

    <!-- Abnormal Checkup Ledger Cards -->
    <div v-else class="space-y-4">
      <article
        v-for="item in items"
        :key="item.id"
        class="bg-white rounded-2xl border shadow-soft overflow-hidden transition-all"
        :class="
          item.followUpStatus === 'PENDING'
            ? 'border-[#F8C8BC]'
            : 'border-borderWarm'
        "
      >
        <!-- Card Top Bar -->
        <div
          class="px-5 py-3.5 border-b border-borderWarm flex flex-wrap items-center justify-between gap-3"
          :class="item.followUpStatus === 'PENDING' ? 'bg-[#FFF8F6]' : 'bg-[#FAF9F6]/70'"
        >
          <div class="flex flex-wrap items-center gap-2.5 text-xs sm:text-sm">
            <span class="font-semibold text-[#1F2937] tabular-nums">
              订单号：{{ item.orderNo || `#${item.appointmentId}` }}
            </span>
            <span class="text-[#D1D5DB]">|</span>
            <span class="inline-flex items-center gap-1 text-[#6B7280] tabular-nums">
              <Calendar class="w-3.5 h-3.5" />
              预约日 {{ item.appointmentDate || '-' }}
            </span>
            <span class="text-[#D1D5DB]">|</span>
            <span class="text-xs text-[#9CA3AF] tabular-nums">
              初检登记：{{ formatDateTime(item.createdAt) }}
            </span>
          </div>

          <div class="flex flex-wrap items-center gap-2">
            <n-tag
              size="small"
              round
              :bordered="false"
              :type="item.suitableForGrooming === 1 ? 'success' : 'error'"
            >
              <template #icon>
                <CheckCircle2 v-if="item.suitableForGrooming === 1" class="w-3.5 h-3.5" />
                <AlertTriangle v-else class="w-3.5 h-3.5" />
              </template>
              {{ item.suitableForGrooming === 1 ? '适宜洗护（正常推进）' : '暂不适宜洗护（建议中止）' }}
            </n-tag>

            <n-tag
              size="small"
              round
              :bordered="false"
              :type="getEnumTagType(FOLLOW_UP_STATUS_TAG_TYPES, item.followUpStatus)"
            >
              {{ getEnumLabel(FOLLOW_UP_STATUS_LABELS, item.followUpStatus) }}
            </n-tag>
          </div>
        </div>

        <!-- Card Body -->
        <div class="p-5 space-y-4">
          <!-- Meta Info Strip: Pet + Owner + Groomer -->
          <div class="grid grid-cols-1 md:grid-cols-3 gap-3">
            <!-- Pet Box -->
            <div class="p-3.5 rounded-xl bg-[#FAF9F6] border border-borderWarm flex items-center justify-between gap-2">
              <div class="min-w-0">
                <div class="text-[11px] text-[#9CA3AF] mb-1">异常爱宠档案</div>
                <div class="flex items-center gap-1.5 flex-wrap">
                  <span class="text-sm font-bold text-[#1F2937]">
                    {{ item.petName || `宠物 #${item.petId}` }}
                  </span>
                  <n-tag
                    v-if="item.petSpecies"
                    size="tiny"
                    round
                    :bordered="false"
                    :type="item.petSpecies === 'DOG' ? 'info' : 'warning'"
                  >
                    {{ getEnumLabel(PET_SPECIES_LABELS, item.petSpecies) }}
                  </n-tag>
                  <span class="text-xs text-[#6B7280]">{{ item.petBreed || '' }}</span>
                </div>
                <div v-if="item.weightKg !== null && item.weightKg !== undefined" class="text-xs text-[#6B7280] mt-1 tabular-nums">
                  初检体重：{{ Number(item.weightKg).toFixed(1) }} kg
                </div>
              </div>
              <n-button
                size="tiny"
                quaternary
                type="primary"
                @click="router.push(`/pets/${item.petId}`)"
              >
                <template #icon>
                  <BookHeart class="w-3.5 h-3.5" />
                </template>
                健康护照
              </n-button>
            </div>

            <!-- Owner Callback Box -->
            <div class="p-3.5 rounded-xl bg-apricot-surface/60 border border-[#F6D6B8] flex items-center justify-between gap-2">
              <div class="min-w-0">
                <div class="text-[11px] text-[#9A5B25] mb-1 flex items-center gap-1">
                  <UserRound class="w-3 h-3" />
                  宠物主回访联系方式
                </div>
                <div class="text-sm font-semibold text-[#1F2937] truncate">
                  {{ item.ownerNickname || '未填写昵称' }}
                </div>
                <div class="flex items-center gap-1.5 mt-0.5 text-sm font-bold text-[#B45309] tabular-nums">
                  <Phone class="w-3.5 h-3.5 shrink-0" />
                  <span>{{ item.ownerPhone || '未登记电话' }}</span>
                </div>
              </div>
              <n-button
                v-if="item.ownerPhone"
                size="tiny"
                secondary
                type="warning"
                @click="copyPhone(item.ownerPhone)"
              >
                <template #icon>
                  <Copy class="w-3.5 h-3.5" />
                </template>
                复制
              </n-button>
            </div>

            <!-- Groomer Box -->
            <div class="p-3.5 rounded-xl bg-[#FAF9F6] border border-borderWarm flex flex-col justify-center">
              <div class="text-[11px] text-[#9CA3AF] mb-1 flex items-center gap-1">
                <Scissors class="w-3 h-3" />
                执检洗护师
              </div>
              <div class="text-sm font-semibold text-[#1F2937]">
                {{ item.groomerNickname || `洗护师 #${item.groomerId}` }}
              </div>
              <div class="text-xs text-[#6B7280] mt-0.5">
                禁忌确认：{{ item.alertConfirmed === 1 ? '已核对确认' : '未确认' }}
              </div>
            </div>
          </div>

          <!-- 4-Dimension Checkup Badges -->
          <div class="grid grid-cols-2 lg:grid-cols-4 gap-2.5">
            <div class="px-3 py-2 rounded-xl border border-borderWarm bg-white flex items-center justify-between gap-2">
              <span class="text-xs text-[#6B7280]">皮肤状态</span>
              <n-tag
                size="small"
                round
                :bordered="false"
                :type="getEnumTagType(CHECKUP_SKIN_TAG_TYPES, item.skinStatus)"
              >
                {{ getEnumLabel(CHECKUP_SKIN_LABELS, item.skinStatus) }}
              </n-tag>
            </div>

            <div class="px-3 py-2 rounded-xl border border-borderWarm bg-white flex items-center justify-between gap-2">
              <span class="text-xs text-[#6B7280]">耳道状态</span>
              <n-tag
                size="small"
                round
                :bordered="false"
                :type="getEnumTagType(CHECKUP_EAR_TAG_TYPES, item.earStatus)"
              >
                {{ getEnumLabel(CHECKUP_EAR_LABELS, item.earStatus) }}
              </n-tag>
            </div>

            <div class="px-3 py-2 rounded-xl border border-borderWarm bg-white flex items-center justify-between gap-2">
              <span class="text-xs text-[#6B7280]">毛发状态</span>
              <n-tag
                size="small"
                round
                :bordered="false"
                :type="getEnumTagType(CHECKUP_COAT_TAG_TYPES, item.coatStatus)"
              >
                {{ getEnumLabel(CHECKUP_COAT_LABELS, item.coatStatus) }}
              </n-tag>
            </div>

            <div class="px-3 py-2 rounded-xl border border-borderWarm bg-white flex items-center justify-between gap-2">
              <span class="text-xs text-[#6B7280]">情绪配合</span>
              <n-tag
                size="small"
                round
                :bordered="false"
                :type="getEnumTagType(CHECKUP_MOOD_TAG_TYPES, item.moodStatus)"
              >
                {{ getEnumLabel(CHECKUP_MOOD_LABELS, item.moodStatus) }}
              </n-tag>
            </div>
          </div>

          <!-- Findings & Care Advice & Photo Lightbox -->
          <div class="grid grid-cols-1 lg:grid-cols-2 gap-3.5">
            <div class="p-3.5 rounded-xl bg-[#FEF8F6] border border-[#FADBD2]">
              <div class="text-xs font-semibold text-[#C94B2F] mb-1.5 flex items-center gap-1.5">
                <AlertTriangle class="w-3.5 h-3.5" />
                初检异常发现描述
              </div>
              <p class="text-sm text-[#374151] leading-relaxed m-0 whitespace-pre-wrap break-words">
                {{ item.findings || '洗护师未填写额外文字描述，请结合上方四维状态与现场照片判断。' }}
              </p>
            </div>

            <div class="p-3.5 rounded-xl bg-brand-surface/50 border border-brand/20">
              <div class="text-xs font-semibold text-brand mb-1.5 flex items-center gap-1.5">
                <Sparkles class="w-3.5 h-3.5" />
                洗护师居家护理建议
              </div>
              <p class="text-sm text-[#374151] leading-relaxed m-0 whitespace-pre-wrap break-words">
                {{ item.careAdvice || '暂无补充居家护理建议' }}
              </p>
            </div>
          </div>

          <!-- Evidence Photos Lightbox -->
          <div v-if="item.photoUrls && item.photoUrls.length > 0" class="space-y-2">
            <div class="text-xs font-medium text-[#6B7280]">
              初检现场留证照片（点击查看大图，共 {{ item.photoUrls.length }} 张）：
            </div>
            <n-image-group>
              <div class="flex flex-wrap gap-2.5">
                <n-image
                  v-for="(url, idx) in item.photoUrls"
                  :key="`${item.id}-photo-${idx}`"
                  :src="url"
                  width="84"
                  height="84"
                  object-fit="cover"
                  class="rounded-xl overflow-hidden border border-borderWarm cursor-pointer"
                />
              </div>
            </n-image-group>
          </div>

          <!-- Follow-up Footer Bar -->
          <div
            class="pt-3.5 border-t border-borderWarm flex flex-col sm:flex-row sm:items-center justify-between gap-3"
          >
            <div class="flex-1 min-w-0">
              <div
                v-if="item.followUpStatus === 'FOLLOWED'"
                class="p-3 rounded-xl bg-[#F0FDF9] border border-[#BDECE0] space-y-1"
              >
                <div class="flex flex-wrap items-center gap-2 text-xs">
                  <span class="font-semibold text-brand inline-flex items-center gap-1">
                    <ClipboardCheck class="w-3.5 h-3.5" />
                    门店回访跟进记录
                  </span>
                  <span class="text-[#6B7280] tabular-nums">
                    跟进时间：{{ formatDateTime(item.followedAt) }}
                  </span>
                </div>
                <p class="text-sm text-[#1F2937] m-0 leading-relaxed break-words">
                  {{ item.followUpNote || '已完成回访跟进' }}
                </p>
              </div>
              <div v-else class="text-xs text-[#B45309] flex items-center gap-1.5">
                <MessageSquareText class="w-4 h-4 shrink-0" />
                <span>尚未登记门店回访备注，建议尽快联系宠物主确认爱宠情况并归档。</span>
              </div>
            </div>

            <div class="shrink-0">
              <n-button
                :type="item.followUpStatus === 'PENDING' ? 'primary' : 'default'"
                :secondary="item.followUpStatus === 'FOLLOWED'"
                @click="openFollowUpModal(item)"
              >
                <template #icon>
                  <ClipboardCheck class="w-4 h-4" />
                </template>
                {{ item.followUpStatus === 'FOLLOWED' ? '更新跟进备注' : '登记回访跟进' }}
              </n-button>
            </div>
          </div>
        </div>
      </article>

      <!-- Pagination Bar -->
      <section class="bg-white rounded-2xl border border-borderWarm shadow-soft p-4 flex flex-col sm:flex-row items-center justify-between gap-3">
        <span class="text-xs text-[#6B7280] tabular-nums">
          共 {{ total }} 条异常初检记录，第 {{ page }} 页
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
      </section>
    </div>

    <!-- Follow-Up Modal -->
    <n-modal
      v-model:show="followUpModalOpen"
      preset="card"
      :title="activeCheckup?.followUpStatus === 'FOLLOWED' ? '更新门店回访跟进备注' : '登记门店回访跟进'"
      :bordered="false"
      class="w-[94vw] max-w-[560px]"
      :mask-closable="false"
    >
      <div
        v-if="activeCheckup"
        class="mb-4 p-3.5 rounded-xl bg-[#FAF9F6] border border-borderWarm space-y-1.5 text-xs"
      >
        <div class="flex flex-wrap items-center justify-between gap-2">
          <span class="font-semibold text-[#1F2937] text-sm">
            {{ activeCheckup.petName || `宠物 #${activeCheckup.petId}` }}
            <span class="font-normal text-[#6B7280] ml-1">
              ({{ activeCheckup.orderNo || `#${activeCheckup.appointmentId}` }})
            </span>
          </span>
          <span class="font-semibold text-[#B45309] tabular-nums">
            {{ activeCheckup.ownerNickname || '宠物主' }} · {{ activeCheckup.ownerPhone || '无手机号' }}
          </span>
        </div>
        <div class="text-[#4B5563] leading-relaxed">
          异常记录：{{ activeCheckup.findings || '四维初检发现异常' }}
        </div>
      </div>

      <div class="mb-3">
        <div class="text-xs font-medium text-[#6B7280] mb-2">常用回访话术（点击填入）：</div>
        <div class="flex flex-wrap gap-1.5">
          <button
            v-for="(tpl, idx) in QUICK_FOLLOWUP_TEMPLATES"
            :key="idx"
            type="button"
            class="text-left text-xs px-2.5 py-1.5 rounded-lg bg-[#FAF9F6] hover:bg-brand-surface/60 text-[#4B5563] hover:text-brand border border-borderWarm transition-colors cursor-pointer"
            @click="applyTemplate(tpl)"
          >
            {{ tpl.slice(0, 22) }}...
          </button>
        </div>
      </div>

      <n-form
        ref="followUpFormRef"
        :model="followUpForm"
        :rules="followUpRules"
        label-placement="top"
      >
        <n-form-item label="回访沟通与处置备注" path="followUpNote">
          <n-input
            v-model:value="followUpForm.followUpNote"
            type="textarea"
            :autosize="{ minRows: 3, maxRows: 6 }"
            placeholder="请记录联系宠物主的时间、反馈情况及后续建议（如复查提醒、洗护方案调整等）"
            maxlength="500"
            show-count
          />
        </n-form-item>
      </n-form>

      <template #footer>
        <div class="flex justify-end gap-2.5">
          <n-button @click="followUpModalOpen = false">取消</n-button>
          <n-button type="primary" :loading="followUpSaving" @click="handleSubmitFollowUp">
            保存并标记已跟进
          </n-button>
        </div>
      </template>
    </n-modal>
  </div>
</template>
