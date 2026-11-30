<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useMessage } from 'naive-ui'
import {
  ArrowLeft,
  ArrowRight,
  CalendarClock,
  CheckCircle2,
  Clock,
  Layers,
  MessageSquareHeart,
  PawPrint,
  Scissors,
  ShieldCheck,
  Sparkles,
  Store
} from 'lucide-vue-next'
import { getPublicServiceDetailApi } from '@/api/public'
import { useAuthStore } from '@/stores/auth'
import { useBookingStore } from '@/stores/booking'
import {
  APPLICABLE_SPECIES_LABELS,
  COAT_TYPE_LABELS,
  PET_SIZE_LABELS,
  PET_SPECIES_LABELS,
  SERVICE_ITEM_TYPE_LABELS,
  SERVICE_ITEM_TYPE_TAG_TYPES,
  type CoatType,
  type PetSizeLevel,
  type PetSpecies,
  getEnumLabel,
  getEnumTagType
} from '@/types/enums'
import type { PublicReview, PublicService, ServicePricing } from '@/types/models'

const route = useRoute()
const router = useRouter()
const message = useMessage()
const authStore = useAuthStore()
const bookingStore = useBookingStore()

const loading = ref(true)
const notFound = ref(false)
const coverError = ref(false)
const service = ref<PublicService | null>(null)
const reviews = ref<PublicReview[]>([])
const pricingSpeciesFilter = ref<'ALL' | PetSpecies>('ALL')

const SIZE_ORDER: Record<PetSizeLevel, number> = {
  SMALL: 1,
  MEDIUM: 2,
  LARGE: 3
}

const COAT_ORDER: Record<CoatType, number> = {
  SHORT: 1,
  LONG: 2
}

const SPECIES_ORDER: Record<PetSpecies, number> = {
  DOG: 1,
  CAT: 2
}

const sortedPricings = computed<ServicePricing[]>(() => {
  const list = [...(service.value?.pricings ?? [])]
  return list.sort((a, b) => {
    const spDiff = (SPECIES_ORDER[a.species] ?? 9) - (SPECIES_ORDER[b.species] ?? 9)
    if (spDiff !== 0) return spDiff
    const sizeDiff = (SIZE_ORDER[a.sizeLevel] ?? 9) - (SIZE_ORDER[b.sizeLevel] ?? 9)
    if (sizeDiff !== 0) return sizeDiff
    return (COAT_ORDER[a.coatType] ?? 9) - (COAT_ORDER[b.coatType] ?? 9)
  })
})

const dogPricingCount = computed<number>(
  () => sortedPricings.value.filter((p) => p.species === 'DOG').length
)

const catPricingCount = computed<number>(
  () => sortedPricings.value.filter((p) => p.species === 'CAT').length
)

const filteredPricings = computed<ServicePricing[]>(() => {
  if (pricingSpeciesFilter.value === 'ALL') return sortedPricings.value
  return sortedPricings.value.filter((p) => p.species === pricingSpeciesFilter.value)
})

function formatPrice(val: number | null | undefined): string {
  if (val === null || val === undefined) return '-'
  const num = Number(val)
  if (Number.isNaN(num)) return '-'
  return Number.isInteger(num) ? String(num) : num.toFixed(2)
}

function formatDurationRange(minDur: number | null, maxDur: number | null): string {
  if (minDur === null && maxDur === null) return '视宠物体型而定'
  if (minDur !== null && maxDur !== null && minDur !== maxDur) {
    return `${minDur} – ${maxDur} 分钟`
  }
  return `${minDur ?? maxDur} 分钟`
}

function handleBookNow(): void {
  if (!service.value) return
  if (authStore.isLoggedIn && !authStore.isOwner) {
    message.info('当前为洗护师/管理员账号，如需体验预约请切换宠物主账号')
    return
  }
  if (service.value.itemType === 'PACKAGE') {
    bookingStore.setInitialSelection({ packageServiceId: service.value.id })
  } else {
    if (!bookingStore.addonServiceIds.includes(service.value.id)) {
      bookingStore.addonServiceIds = [...bookingStore.addonServiceIds, service.value.id]
    }
    message.info('已为您预选该加项护理，请在预约页搭配 1 个基础主套餐下单')
  }
  router.push('/booking')
}

async function fetchDetail(rawId: unknown): Promise<void> {
  const id = Number(rawId)
  if (!Number.isInteger(id) || id <= 0) {
    loading.value = false
    notFound.value = true
    service.value = null
    reviews.value = []
    return
  }

  loading.value = true
  notFound.value = false
  coverError.value = false
  try {
    const res = await getPublicServiceDetailApi(id)
    service.value = res.service
    reviews.value = res.reviews || []

    const hasDog = (res.service.pricings ?? []).some((p) => p.species === 'DOG')
    const hasCat = (res.service.pricings ?? []).some((p) => p.species === 'CAT')
    if (hasDog && !hasCat) {
      pricingSpeciesFilter.value = 'DOG'
    } else if (hasCat && !hasDog) {
      pricingSpeciesFilter.value = 'CAT'
    } else {
      pricingSpeciesFilter.value = 'ALL'
    }
  } catch {
    notFound.value = true
    service.value = null
    reviews.value = []
  } finally {
    loading.value = false
  }
}

watch(
  () => route.params.id,
  (nextId) => {
    fetchDetail(nextId)
  },
  { immediate: true }
)
</script>

<template>
  <div class="space-y-6">
    <!-- Breadcrumb -->
    <div class="flex flex-wrap items-center justify-between gap-2">
      <n-breadcrumb>
        <n-breadcrumb-item @click="router.push('/home')">首页</n-breadcrumb-item>
        <n-breadcrumb-item @click="router.push('/services')">洗护服务</n-breadcrumb-item>
        <n-breadcrumb-item>{{ service?.name || '服务详情' }}</n-breadcrumb-item>
      </n-breadcrumb>

      <n-button quaternary size="small" @click="router.push('/services')">
        <template #icon>
          <ArrowLeft class="w-4 h-4" />
        </template>
        返回服务列表
      </n-button>
    </div>

    <!-- Loading Skeleton -->
    <template v-if="loading">
      <n-skeleton height="320px" :sharp="false" class="rounded-2xl" />
      <n-skeleton height="180px" :sharp="false" class="rounded-2xl" />
      <n-skeleton height="260px" :sharp="false" class="rounded-2xl" />
    </template>

    <!-- Not Found / Error -->
    <div
      v-else-if="notFound || !service"
      class="bg-white rounded-2xl border border-borderWarm shadow-soft py-14 px-4 text-center"
    >
      <n-empty description="该洗护服务不存在或已下架">
        <template #extra>
          <n-button type="primary" @click="router.push('/services')">
            返回洗护服务目录
          </n-button>
        </template>
      </n-empty>
    </div>

    <!-- Service Detail Content -->
    <template v-else>
      <!-- Top Hero Split Card -->
      <section class="bg-white rounded-2xl border border-borderWarm shadow-soft overflow-hidden p-5 sm:p-7">
        <div class="grid grid-cols-1 lg:grid-cols-12 gap-6 lg:gap-8 items-center">
          <!-- Left Cover Visual -->
          <div class="lg:col-span-5">
            <div
              class="relative aspect-[4/3] w-full rounded-2xl overflow-hidden border border-borderWarm bg-gradient-to-br from-[#EBF7F5] via-[#D8F0EC] to-[#FEF4EC]"
            >
              <img
                v-if="service.coverUrl && !coverError"
                :src="service.coverUrl"
                :alt="service.name"
                class="w-full h-full object-cover"
                @error="coverError = true"
              />
              <div
                v-else
                class="w-full h-full flex flex-col items-center justify-center gap-3 p-6 text-center"
              >
                <div class="w-20 h-20 rounded-3xl bg-white/90 shadow-sm flex items-center justify-center">
                  <Sparkles v-if="service.itemType === 'PACKAGE'" class="w-10 h-10 text-brand" />
                  <Scissors v-else class="w-10 h-10 text-[#E08543]" />
                </div>
                <div>
                  <div class="text-sm font-bold text-[#1F2937]">{{ service.categoryName }}</div>
                  <div class="text-xs text-[#6B7280] mt-0.5">
                    {{ getEnumLabel(APPLICABLE_SPECIES_LABELS, service.applicableSpecies) }}
                  </div>
                </div>
              </div>

              <div v-if="service.isFeatured === 1" class="absolute top-3.5 left-3.5">
                <span class="px-3 py-1 rounded-full text-xs font-semibold bg-[#F4A261] text-white shadow-sm">
                  门店人气精选
                </span>
              </div>
            </div>
          </div>

          <!-- Right Meta & CTA -->
          <div class="lg:col-span-7 flex flex-col justify-between gap-5">
            <div>
              <div class="flex flex-wrap items-center gap-2 mb-3">
                <n-tag
                  :type="getEnumTagType(SERVICE_ITEM_TYPE_TAG_TYPES, service.itemType)"
                  size="small"
                  round
                  :bordered="false"
                >
                  {{ getEnumLabel(SERVICE_ITEM_TYPE_LABELS, service.itemType) }}
                </n-tag>
                <n-tag type="info" size="small" round :bordered="false">
                  {{ service.categoryName }}
                </n-tag>
                <n-tag type="success" size="small" round :bordered="false">
                  {{ getEnumLabel(APPLICABLE_SPECIES_LABELS, service.applicableSpecies) }}
                </n-tag>
              </div>

              <h1 class="text-2xl sm:text-3xl font-bold text-[#1F2937] m-0 mb-3 leading-snug">
                {{ service.name }}
              </h1>

              <p class="text-sm sm:text-[15px] text-[#4B5563] leading-relaxed m-0">
                {{ service.summary || '温和低敏洗护配方，全程专业洗护师一对一细致护理。' }}
              </p>
            </div>

            <!-- Price & Duration Summary Box -->
            <div class="p-4 sm:p-5 rounded-2xl bg-[#FAF9F6] border border-borderWarm space-y-3">
              <div class="flex flex-wrap items-baseline justify-between gap-3">
                <div>
                  <div class="text-xs text-[#6B7280] mb-1">透明阶梯参考价</div>
                  <div class="flex items-baseline gap-1 text-[#E76F51] tabular-nums">
                    <span class="text-sm font-bold">¥</span>
                    <span class="text-2xl sm:text-3xl font-extrabold">{{ formatPrice(service.minPrice) }}</span>
                    <template v-if="service.maxPrice !== null && service.minPrice !== service.maxPrice">
                      <span class="text-base text-[#9CA3AF] font-medium mx-0.5">–</span>
                      <span class="text-xl sm:text-2xl font-bold">¥{{ formatPrice(service.maxPrice) }}</span>
                    </template>
                    <span v-else class="text-xs text-[#9CA3AF] font-normal ml-1">起</span>
                  </div>
                </div>

                <div class="text-left sm:text-right">
                  <div class="text-xs text-[#6B7280] mb-1">预计服务耗时</div>
                  <div class="inline-flex items-center gap-1.5 text-sm font-semibold text-[#1F2937] tabular-nums">
                    <Clock class="w-4 h-4 text-brand" />
                    <span>{{ formatDurationRange(service.minDuration, service.maxDuration) }}</span>
                  </div>
                </div>
              </div>

              <div class="pt-2.5 border-t border-borderWarm flex items-center gap-2 text-xs text-[#4B5563]">
                <ShieldCheck class="w-4 h-4 text-brand shrink-0" />
                <span>预约下单时将根据所选爱宠的物种、体型与毛发长度自动精准计价，无隐形加价。</span>
              </div>
            </div>

            <!-- Action Buttons -->
            <div class="flex flex-wrap items-center gap-3">
              <n-button type="primary" size="large" @click="handleBookNow">
                <template #icon>
                  <CalendarClock class="w-4 h-4" />
                </template>
                {{ service.itemType === 'PACKAGE' ? '立即预约此服务' : '选为加项并去预约' }}
              </n-button>
              <n-button secondary size="large" @click="router.push('/services')">
                继续逛逛其他项目
              </n-button>
            </div>
          </div>
        </div>
      </section>

      <!-- Service Steps Timeline -->
      <section
        v-if="service.serviceSteps && service.serviceSteps.length > 0"
        class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 sm:p-6"
      >
        <div class="flex items-center gap-2.5 mb-5">
          <div class="w-9 h-9 rounded-xl bg-brand-surface text-brand flex items-center justify-center shrink-0">
            <CheckCircle2 class="w-5 h-5" />
          </div>
          <div>
            <h2 class="text-lg font-bold text-[#1F2937] m-0">标准服务流程</h2>
            <p class="text-xs text-[#6B7280] m-0 mt-0.5">
              共 {{ service.serviceSteps.length }} 个标准化护理环节，温柔规范执行
            </p>
          </div>
        </div>

        <ol class="list-none p-0 m-0 grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3.5">
          <li
            v-for="(step, idx) in service.serviceSteps"
            :key="`step-${idx}`"
            class="relative flex items-start gap-3 p-3.5 rounded-xl bg-[#FAF9F6] border border-borderWarm"
          >
            <div
              class="w-7 h-7 rounded-full bg-brand text-white text-xs font-bold tabular-nums flex items-center justify-center shrink-0 mt-0.5"
            >
              {{ String(idx + 1).padStart(2, '0') }}
            </div>
            <div class="min-w-0">
              <div class="text-[11px] font-semibold text-brand uppercase tracking-wide">
                STEP {{ String(idx + 1).padStart(2, '0') }}
              </div>
              <div class="text-sm font-medium text-[#1F2937] mt-0.5 leading-snug break-words">
                {{ step }}
              </div>
            </div>
          </li>
        </ol>
      </section>

      <!-- Interactive Tiered Pricing Matrix -->
      <section class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 sm:p-6">
        <div class="flex flex-col sm:flex-row sm:items-center justify-between gap-3 mb-5">
          <div class="flex items-center gap-2.5">
            <div class="w-9 h-9 rounded-xl bg-apricot-surface text-[#D97736] flex items-center justify-center shrink-0">
              <Layers class="w-5 h-5" />
            </div>
            <div>
              <h2 class="text-lg font-bold text-[#1F2937] m-0">阶梯价格与耗时明细表</h2>
              <p class="text-xs text-[#6B7280] m-0 mt-0.5">
                按「物种 × 体型 × 毛发长度」三维透明定价，每 30 分钟占用 1 个预约时段槽
              </p>
            </div>
          </div>

          <!-- Species Filter Toggle -->
          <div class="flex flex-wrap items-center gap-1.5">
            <button
              type="button"
              class="px-3 py-1.5 rounded-full text-xs font-medium border transition-all cursor-pointer tabular-nums"
              :class="
                pricingSpeciesFilter === 'ALL'
                  ? 'bg-brand text-white border-brand'
                  : 'bg-[#FAF9F6] text-[#4B5563] border-borderWarm hover:border-brand/40'
              "
              @click="pricingSpeciesFilter = 'ALL'"
            >
              全部 ({{ sortedPricings.length }})
            </button>
            <button
              type="button"
              class="px-3 py-1.5 rounded-full text-xs font-medium border transition-all cursor-pointer tabular-nums"
              :class="
                pricingSpeciesFilter === 'DOG'
                  ? 'bg-brand text-white border-brand'
                  : 'bg-[#FAF9F6] text-[#4B5563] border-borderWarm hover:border-brand/40'
              "
              @click="pricingSpeciesFilter = 'DOG'"
            >
              狗狗 ({{ dogPricingCount }})
            </button>
            <button
              type="button"
              class="px-3 py-1.5 rounded-full text-xs font-medium border transition-all cursor-pointer tabular-nums"
              :class="
                pricingSpeciesFilter === 'CAT'
                  ? 'bg-brand text-white border-brand'
                  : 'bg-[#FAF9F6] text-[#4B5563] border-borderWarm hover:border-brand/40'
              "
              @click="pricingSpeciesFilter = 'CAT'"
            >
              猫咪 ({{ catPricingCount }})
            </button>
          </div>
        </div>

        <n-empty
          v-if="filteredPricings.length === 0"
          description="当前物种暂无启用的阶梯价格配置"
          class="py-8"
        />

        <template v-else>
          <!-- Desktop / Tablet Matrix Table -->
          <div class="hidden sm:block overflow-x-auto rounded-xl border border-borderWarm">
            <table class="w-full border-collapse text-sm">
              <thead>
                <tr class="bg-[#FAF9F6] text-[#4B5563] text-xs font-semibold">
                  <th class="text-left py-3 px-4 border-b border-borderWarm">物种</th>
                  <th class="text-left py-3 px-4 border-b border-borderWarm">体型等级</th>
                  <th class="text-left py-3 px-4 border-b border-borderWarm">毛发长度</th>
                  <th class="text-right py-3 px-4 border-b border-borderWarm">服务价格</th>
                  <th class="text-right py-3 px-4 border-b border-borderWarm">预计耗时</th>
                </tr>
              </thead>
              <tbody>
                <tr
                  v-for="row in filteredPricings"
                  :key="row.id"
                  class="hover:bg-brand-surface/25 transition-colors border-b border-borderWarm last:border-b-0"
                >
                  <td class="py-3 px-4">
                    <n-tag
                      :type="row.species === 'DOG' ? 'success' : 'warning'"
                      size="small"
                      round
                      :bordered="false"
                    >
                      {{ getEnumLabel(PET_SPECIES_LABELS, row.species) }}
                    </n-tag>
                  </td>
                  <td class="py-3 px-4 font-medium text-[#1F2937]">
                    {{ getEnumLabel(PET_SIZE_LABELS, row.sizeLevel) }}
                  </td>
                  <td class="py-3 px-4 text-[#4B5563]">
                    {{ getEnumLabel(COAT_TYPE_LABELS, row.coatType) }}
                  </td>
                  <td class="py-3 px-4 text-right font-bold text-[#E76F51] tabular-nums">
                    ¥{{ formatPrice(row.price) }}
                  </td>
                  <td class="py-3 px-4 text-right text-[#4B5563] tabular-nums">
                    {{ row.durationMinutes }} 分钟
                  </td>
                </tr>
              </tbody>
            </table>
          </div>

          <!-- Mobile Compact Stacked Cards (prevents horizontal overflow at 390px) -->
          <div class="sm:hidden space-y-2.5">
            <div
              v-for="row in filteredPricings"
              :key="`mob-${row.id}`"
              class="p-3.5 rounded-xl bg-[#FAF9F6] border border-borderWarm flex items-center justify-between gap-3"
            >
              <div class="space-y-1 min-w-0">
                <div class="flex flex-wrap items-center gap-1.5">
                  <n-tag
                    :type="row.species === 'DOG' ? 'success' : 'warning'"
                    size="tiny"
                    round
                    :bordered="false"
                  >
                    {{ getEnumLabel(PET_SPECIES_LABELS, row.species) }}
                  </n-tag>
                  <span class="text-sm font-semibold text-[#1F2937]">
                    {{ getEnumLabel(PET_SIZE_LABELS, row.sizeLevel) }}
                  </span>
                </div>
                <div class="text-xs text-[#6B7280]">
                  毛发：{{ getEnumLabel(COAT_TYPE_LABELS, row.coatType) }} · 预计 {{ row.durationMinutes }} 分钟
                </div>
              </div>
              <div class="text-right shrink-0">
                <div class="text-base font-extrabold text-[#E76F51] tabular-nums">
                  ¥{{ formatPrice(row.price) }}
                </div>
              </div>
            </div>
          </div>
        </template>
      </section>

      <!-- Recent Verified Reviews -->
      <section class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 sm:p-6">
        <div class="flex flex-wrap items-center justify-between gap-3 mb-5">
          <div class="flex items-center gap-2.5">
            <div class="w-9 h-9 rounded-xl bg-[#EFF6FF] text-[#3B82F6] flex items-center justify-center shrink-0">
              <MessageSquareHeart class="w-5 h-5" />
            </div>
            <div>
              <div class="flex items-center gap-2">
                <h2 class="text-lg font-bold text-[#1F2937] m-0">近期真实评价</h2>
                <n-tag size="small" round :bordered="false" type="default" class="tabular-nums">
                  {{ reviews.length }} 条
                </n-tag>
              </div>
              <p class="text-xs text-[#6B7280] m-0 mt-0.5">
                均来自已完成洗护订单的实名宠主反馈
              </p>
            </div>
          </div>

          <router-link
            to="/reviews"
            class="inline-flex items-center gap-1 text-xs sm:text-sm font-semibold text-brand hover:text-brand-hover transition-colors"
          >
            <span>去评价广场看更多</span>
            <ArrowRight class="w-4 h-4" />
          </router-link>
        </div>

        <n-empty
          v-if="reviews.length === 0"
          description="暂无该项目的公开评价，预约体验后即可发表第一条口碑"
          class="py-10"
        />

        <div v-else class="space-y-4">
          <article
            v-for="rev in reviews"
            :key="rev.id"
            class="p-4 sm:p-5 rounded-2xl border border-borderWarm bg-[#FAF9F6]/55 space-y-3"
          >
            <!-- Review Header -->
            <div class="flex flex-col sm:flex-row sm:items-center justify-between gap-2.5">
              <div class="flex items-center gap-3 min-w-0">
                <n-avatar
                  round
                  :size="38"
                  :src="rev.ownerAvatarUrl || undefined"
                  class="bg-brand-surface text-brand font-semibold shrink-0"
                >
                  {{ (rev.ownerNickname || '宠').slice(0, 1) }}
                </n-avatar>
                <div class="min-w-0">
                  <div class="text-sm font-semibold text-[#1F2937] truncate">
                    {{ rev.ownerNickname || '宠悦家会员' }}
                  </div>
                  <div class="text-[11px] text-[#9CA3AF] tabular-nums">
                    {{ rev.createdAt }}
                  </div>
                </div>
              </div>

              <div class="flex flex-wrap items-center gap-1.5">
                <n-tag v-if="rev.petName" size="small" round :bordered="false" type="success">
                  <template #icon>
                    <PawPrint class="w-3 h-3" />
                  </template>
                  {{ rev.petName }}<template v-if="rev.petBreed"> · {{ rev.petBreed }}</template>
                </n-tag>
                <n-tag v-if="rev.groomerNickname" size="small" round :bordered="false" type="info">
                  洗护师：{{ rev.groomerNickname }}
                </n-tag>
              </div>
            </div>

            <!-- Dual Star Ratings -->
            <div class="flex flex-wrap items-center gap-x-5 gap-y-1.5 text-xs text-[#4B5563]">
              <div class="inline-flex items-center gap-1.5">
                <span>服务体验</span>
                <n-rate readonly size="small" :value="rev.serviceRating" />
                <span class="font-semibold text-[#D97736] tabular-nums">{{ rev.serviceRating }}.0</span>
              </div>
              <div class="inline-flex items-center gap-1.5">
                <span>洗护师专业度</span>
                <n-rate readonly size="small" :value="rev.groomerRating" />
                <span class="font-semibold text-[#D97736] tabular-nums">{{ rev.groomerRating }}.0</span>
              </div>
            </div>

            <!-- Quick Tags -->
            <div v-if="rev.tags && rev.tags.length > 0" class="flex flex-wrap gap-1.5">
              <n-tag
                v-for="tag in rev.tags"
                :key="`${rev.id}-tag-${tag}`"
                size="small"
                round
                :bordered="false"
                type="warning"
              >
                {{ tag }}
              </n-tag>
            </div>

            <!-- Content -->
            <p v-if="rev.content" class="text-sm text-[#374151] leading-relaxed m-0 break-words">
              {{ rev.content }}
            </p>

            <!-- Photos -->
            <div v-if="rev.imageUrls && rev.imageUrls.length > 0" class="pt-1">
              <n-image-group>
                <div class="flex flex-wrap gap-2.5">
                  <n-image
                    v-for="(imgUrl, imgIdx) in rev.imageUrls"
                    :key="`${rev.id}-img-${imgIdx}`"
                    :src="imgUrl"
                    object-fit="cover"
                    :img-props="{ class: 'w-20 h-20 sm:w-24 sm:h-24 object-cover block' }"
                    class="rounded-xl overflow-hidden border border-borderWarm cursor-pointer"
                  />
                </div>
              </n-image-group>
            </div>

            <!-- Merchant Reply -->
            <div
              v-if="rev.merchantReply"
              class="p-3.5 rounded-xl bg-apricot-surface/70 border border-[#F6DFC9] space-y-1"
            >
              <div class="flex items-center justify-between gap-2 text-xs">
                <span class="inline-flex items-center gap-1.5 font-semibold text-[#C26525]">
                  <Store class="w-3.5 h-3.5" />
                  <span>门店官方回复</span>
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
      </section>
    </template>
  </div>
</template>
