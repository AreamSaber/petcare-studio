<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useMessage, type SelectOption } from 'naive-ui'
import {
  CalendarClock,
  Camera,
  MessageSquareHeart,
  PawPrint,
  RotateCcw,
  Scissors,
  Star,
  Store
} from 'lucide-vue-next'
import { listPublicGroomersApi, listPublicReviewsApi } from '@/api/public'
import { useAuthStore } from '@/stores/auth'
import { useBookingStore } from '@/stores/booking'
import type { PublicGroomer, PublicReview } from '@/types/models'

const router = useRouter()
const message = useMessage()
const authStore = useAuthStore()
const bookingStore = useBookingStore()

const loading = ref(true)
const groomersLoading = ref(false)
const groomers = ref<PublicGroomer[]>([])
const reviews = ref<PublicReview[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(10)

const selectedGroomerId = ref<number | null>(null)
const selectedMinRating = ref<number | null>(null)
const hasImagesOnly = ref(false)

const ratingFilterOptions: { label: string; value: number | null }[] = [
  { label: '全部评分', value: null },
  { label: '5 星好评', value: 5 },
  { label: '4 星及以上', value: 4 }
]

const groomerSelectOptions = computed<SelectOption[]>(() =>
  groomers.value.map((g) => ({
    label: `${g.nickname} · ${g.title} (${Number(g.avgRating || 0).toFixed(1)}★)`,
    value: g.groomerId
  }))
)

const hasActiveFilters = computed<boolean>(
  () =>
    selectedGroomerId.value !== null ||
    selectedMinRating.value !== null ||
    hasImagesOnly.value
)

async function fetchGroomers(): Promise<void> {
  groomersLoading.value = true
  try {
    groomers.value = await listPublicGroomersApi()
  } catch {
    groomers.value = []
  } finally {
    groomersLoading.value = false
  }
}

async function fetchReviews(targetPage = page.value): Promise<void> {
  loading.value = true
  page.value = targetPage
  try {
    const res = await listPublicReviewsApi({
      groomerId: selectedGroomerId.value ?? undefined,
      minRating: selectedMinRating.value ?? undefined,
      hasImages: hasImagesOnly.value ? true : undefined,
      page: page.value,
      size: size.value
    })
    reviews.value = res.records || []
    total.value = res.total || 0
  } catch {
    reviews.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function handleGroomerChange(val: number | string | null): void {
  selectedGroomerId.value = val === null || val === '' ? null : Number(val)
  fetchReviews(1)
}

function handleMinRatingChange(val: number | null): void {
  if (selectedMinRating.value === val) return
  selectedMinRating.value = val
  fetchReviews(1)
}

function handleHasImagesChange(val: boolean): void {
  hasImagesOnly.value = val
  fetchReviews(1)
}

function resetFilters(): void {
  selectedGroomerId.value = null
  selectedMinRating.value = null
  hasImagesOnly.value = false
  fetchReviews(1)
}

function handlePageChange(nextPage: number): void {
  fetchReviews(nextPage)
  if (typeof window !== 'undefined') {
    window.scrollTo({ top: 0, behavior: 'smooth' })
  }
}

function guardOwnerBookingEntry(): boolean {
  if (authStore.isLoggedIn && !authStore.isOwner) {
    message.info('当前为洗护师/管理员账号，如需体验预约请切换宠物主账号')
    return false
  }
  return true
}

function handleGoBooking(): void {
  if (!guardOwnerBookingEntry()) return
  router.push('/booking')
}

function handleBookGroomer(groomerId: number): void {
  if (!guardOwnerBookingEntry()) return
  bookingStore.setInitialSelection({ groomerId })
  router.push('/booking')
}

onMounted(() => {
  fetchGroomers()
  fetchReviews(1)
})
</script>

<template>
  <div class="space-y-6">
    <!-- Page Header Banner -->
    <section
      class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 sm:p-6 flex flex-col sm:flex-row sm:items-center justify-between gap-4"
    >
      <div class="flex items-start gap-3.5">
        <div
          class="w-11 h-11 rounded-2xl bg-apricot-surface text-[#D97736] flex items-center justify-center shrink-0 mt-0.5"
        >
          <MessageSquareHeart class="w-5 h-5" />
        </div>
        <div>
          <h1 class="text-2xl font-bold text-[#1F2937] m-0">门店真实评价广场</h1>
          <p class="text-sm text-[#6B7280] m-0 mt-1">
            每一条评价均来自已完成洗护订单的真实宠主反馈，公开透明、欢迎晒图监督
          </p>
        </div>
      </div>

      <div class="shrink-0">
        <n-button type="primary" @click="handleGoBooking">
          <template #icon>
            <CalendarClock class="w-4 h-4" />
          </template>
          去预约洗护服务
        </n-button>
      </div>
    </section>

    <!-- Filter Controls Card -->
    <section class="bg-white rounded-2xl border border-borderWarm shadow-soft p-4 sm:p-5">
      <div class="flex flex-col lg:flex-row lg:items-center justify-between gap-4">
        <div class="flex flex-col sm:flex-row sm:flex-wrap sm:items-center gap-3.5">
          <!-- Groomer Dropdown -->
          <div class="flex items-center gap-2 w-full sm:w-auto">
            <span class="text-xs font-semibold text-[#6B7280] whitespace-nowrap">洗护师</span>
            <n-select
              :value="selectedGroomerId"
              :options="groomerSelectOptions"
              :loading="groomersLoading"
              clearable
              placeholder="全部洗护师"
              size="small"
              :style="{ width: '200px' }"
              @update:value="handleGroomerChange"
            />
          </div>

          <!-- Min Rating Pills -->
          <div class="flex flex-wrap items-center gap-1.5">
            <span class="text-xs font-semibold text-[#6B7280] mr-0.5">评分筛选</span>
            <button
              v-for="opt in ratingFilterOptions"
              :key="opt.label"
              type="button"
              class="px-3 py-1 rounded-full text-xs font-medium border transition-all cursor-pointer inline-flex items-center gap-1"
              :class="
                selectedMinRating === opt.value
                  ? 'bg-brand text-white border-brand shadow-sm'
                  : 'bg-[#FAF9F6] text-[#4B5563] border-borderWarm hover:border-brand/40 hover:text-brand'
              "
              @click="handleMinRatingChange(opt.value)"
            >
              <Star v-if="opt.value !== null" class="w-3 h-3" />
              <span>{{ opt.label }}</span>
            </button>
          </div>

          <!-- Has Images Switch -->
          <div class="flex items-center gap-2">
            <n-switch
              size="small"
              :value="hasImagesOnly"
              @update:value="handleHasImagesChange"
            />
            <span class="text-xs font-medium text-[#4B5563] inline-flex items-center gap-1">
              <Camera class="w-3.5 h-3.5 text-brand" />
              仅看晒图
            </span>
          </div>
        </div>

        <!-- Right: Count & Reset -->
        <div class="flex items-center justify-between lg:justify-end gap-3 pt-2 lg:pt-0 border-t lg:border-t-0 border-borderWarm">
          <span class="text-xs text-[#6B7280] tabular-nums">
            共 <strong class="text-[#1F2937] font-semibold">{{ total }}</strong> 条评价
          </span>
          <n-button
            v-if="hasActiveFilters"
            quaternary
            size="small"
            @click="resetFilters"
          >
            <template #icon>
              <RotateCcw class="w-3.5 h-3.5" />
            </template>
            重置筛选
          </n-button>
        </div>
      </div>
    </section>

    <!-- Loading Skeleton -->
    <div v-if="loading" class="space-y-4">
      <n-skeleton
        v-for="i in 4"
        :key="`rev-sk-${i}`"
        height="170px"
        :sharp="false"
        class="rounded-2xl"
      />
    </div>

    <!-- Empty State -->
    <div
      v-else-if="reviews.length === 0"
      class="bg-white rounded-2xl border border-borderWarm shadow-soft py-14 px-4 text-center"
    >
      <n-empty description="当前筛选条件下暂无符合的评价记录">
        <template #extra>
          <n-button v-if="hasActiveFilters" type="primary" secondary @click="resetFilters">
            查看全部门店评价
          </n-button>
        </template>
      </n-empty>
    </div>

    <!-- Review Cards List -->
    <div v-else class="space-y-4">
      <article
        v-for="rev in reviews"
        :key="rev.id"
        class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 sm:p-6 space-y-3.5"
      >
        <!-- Top Row: Owner Info + Pet & Groomer Badges -->
        <div class="flex flex-col sm:flex-row sm:items-start justify-between gap-3">
          <div class="flex items-center gap-3 min-w-0">
            <n-avatar
              round
              :size="42"
              :src="rev.ownerAvatarUrl || undefined"
              class="bg-brand-surface text-brand font-bold shrink-0"
            >
              {{ (rev.ownerNickname || '宠').slice(0, 1) }}
            </n-avatar>
            <div class="min-w-0">
              <div class="text-sm font-bold text-[#1F2937] truncate">
                {{ rev.ownerNickname || '宠悦家会员' }}
              </div>
              <div class="text-xs text-[#9CA3AF] tabular-nums mt-0.5">
                {{ rev.createdAt }}
              </div>
            </div>
          </div>

          <div class="flex flex-wrap items-center gap-2">
            <n-tag v-if="rev.petName" type="success" size="small" round :bordered="false">
              <template #icon>
                <PawPrint class="w-3 h-3" />
              </template>
              {{ rev.petName }}<template v-if="rev.petBreed"> · {{ rev.petBreed }}</template>
            </n-tag>

            <button
              v-if="rev.groomerNickname"
              type="button"
              class="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full text-xs font-medium bg-[#EFF6FF] text-[#2563EB] hover:bg-[#DBEAFE] border-0 cursor-pointer transition-colors"
              title="点击按此洗护师筛选评价"
              @click="handleGroomerChange(rev.groomerId)"
            >
              <Scissors class="w-3 h-3" />
              <span>洗护师：{{ rev.groomerNickname }}</span>
            </button>
          </div>
        </div>

        <!-- Dual Star Ratings Bar -->
        <div
          class="px-3.5 py-2.5 rounded-xl bg-[#FAF9F6] border border-borderWarm flex flex-wrap items-center justify-between gap-3"
        >
          <div class="flex flex-wrap items-center gap-x-6 gap-y-1.5 text-xs text-[#4B5563]">
            <div class="inline-flex items-center gap-1.5">
              <span>整体服务</span>
              <n-rate readonly size="small" :value="rev.serviceRating" />
              <span class="font-bold text-[#D97736] tabular-nums">{{ rev.serviceRating }}.0</span>
            </div>
            <div class="inline-flex items-center gap-1.5">
              <span>洗护师专业度</span>
              <n-rate readonly size="small" :value="rev.groomerRating" />
              <span class="font-bold text-[#D97736] tabular-nums">{{ rev.groomerRating }}.0</span>
            </div>
          </div>

          <button
            v-if="rev.groomerId"
            type="button"
            class="text-xs font-semibold text-brand hover:text-brand-hover bg-transparent border-0 p-0 cursor-pointer"
            @click="handleBookGroomer(rev.groomerId)"
          >
            预约同款洗护师 →
          </button>
        </div>

        <!-- Review Tags -->
        <div v-if="rev.tags && rev.tags.length > 0" class="flex flex-wrap gap-1.5">
          <n-tag
            v-for="tag in rev.tags"
            :key="`${rev.id}-t-${tag}`"
            type="warning"
            size="small"
            round
            :bordered="false"
          >
            {{ tag }}
          </n-tag>
        </div>

        <!-- Review Text Content -->
        <p v-if="rev.content" class="text-sm text-[#374151] leading-relaxed m-0 break-words">
          {{ rev.content }}
        </p>

        <!-- Image Gallery -->
        <div v-if="rev.imageUrls && rev.imageUrls.length > 0" class="pt-0.5">
          <n-image-group>
            <div class="flex flex-wrap gap-2.5">
              <n-image
                v-for="(url, imgIdx) in rev.imageUrls"
                :key="`${rev.id}-img-${imgIdx}`"
                :src="url"
                object-fit="cover"
                :img-props="{ class: 'w-20 h-20 sm:w-24 sm:h-24 object-cover block' }"
                class="rounded-xl overflow-hidden border border-borderWarm cursor-pointer"
              />
            </div>
          </n-image-group>
        </div>

        <!-- Warm Merchant Reply Callout -->
        <div
          v-if="rev.merchantReply"
          class="p-3.5 sm:p-4 rounded-xl bg-apricot-surface/75 border border-[#F6DFC9] space-y-1.5"
        >
          <div class="flex flex-wrap items-center justify-between gap-2 text-xs">
            <span class="inline-flex items-center gap-1.5 font-semibold text-[#C26525]">
              <Store class="w-3.5 h-3.5" />
              <span>宠悦家门店回复</span>
            </span>
            <span v-if="rev.repliedAt" class="text-[11px] text-[#9CA3AF] tabular-nums">
              {{ rev.repliedAt }}
            </span>
          </div>
          <p class="text-xs sm:text-sm text-[#4B5563] leading-relaxed m-0 break-words">
            {{ rev.merchantReply }}
          </p>
        </div>
      </article>
    </div>

    <!-- Pagination -->
    <div v-if="!loading && total > size" class="flex justify-center pt-2">
      <n-pagination
        :page="page"
        :page-size="size"
        :item-count="total"
        @update:page="handlePageChange"
      />
    </div>
  </div>
</template>
