<script setup lang="ts">
import { computed, onMounted, ref, watch, type Component } from 'vue'
import { useRouter } from 'vue-router'
import { useMessage } from 'naive-ui'
import {
  AlertTriangle,
  ArrowRight,
  Award,
  BellRing,
  CalendarClock,
  ChevronRight,
  Clock,
  Heart,
  Megaphone,
  MessageSquareHeart,
  PawPrint,
  RefreshCw,
  Scissors,
  ShieldCheck,
  Sparkles,
  Star
} from 'lucide-vue-next'
import { getHomeApi } from '@/api/public'
import { listMyRemindersApi } from '@/api/health'
import { useAuthStore } from '@/stores/auth'
import { useBookingStore } from '@/stores/booking'
import {
  APPLICABLE_SPECIES_LABELS,
  SERVICE_ITEM_TYPE_LABELS,
  SERVICE_ITEM_TYPE_TAG_TYPES,
  getEnumLabel,
  getEnumTagType
} from '@/types/enums'
import type {
  BannerNotice,
  HealthReminder,
  HomeData,
  PublicGroomer,
  PublicService
} from '@/types/models'

const router = useRouter()
const message = useMessage()
const authStore = useAuthStore()
const bookingStore = useBookingStore()

const loading = ref(true)
const loadError = ref(false)
const homeData = ref<HomeData>({
  banners: [],
  notices: [],
  featuredServices: [],
  groomers: []
})
const urgentReminders = ref<HealthReminder[]>([])
const activeNotice = ref<BannerNotice | null>(null)
const failedImages = ref<Record<string, boolean>>({})

const overdueCount = computed<number>(
  () => urgentReminders.value.filter((item) => item.status === 'OVERDUE').length
)
const dueSoonCount = computed<number>(
  () => urgentReminders.value.filter((item) => item.status === 'DUE_SOON').length
)
const previewReminders = computed<HealthReminder[]>(() => urgentReminders.value.slice(0, 2))

const bannerGradients = [
  'from-[#2A9D8F] via-[#23887C] to-[#196960]',
  'from-[#E78B48] via-[#E17B3F] to-[#C86333]',
  'from-[#287D8C] via-[#2A9D8F] to-[#1F756B]'
]

const servicePlaceholderGradients = [
  'from-[#EBF7F5] via-[#D9F0EC] to-[#F4FBF9]',
  'from-[#FEF4EC] via-[#FDE5D2] to-[#FFF9F4]',
  'from-[#EEF6FB] via-[#DCEEF8] to-[#F6FAFD]'
]

interface QuickAction {
  title: string
  desc: string
  path: string
  icon: Component
  iconWrapClass: string
  badgeCount?: number
}

const quickActions = computed<QuickAction[]>(() => [
  {
    title: '立即在线预约',
    desc: '阶梯透明计价 · 精准时段锁位',
    path: '/booking',
    icon: CalendarClock,
    iconWrapClass: 'bg-brand-surface text-brand'
  },
  {
    title: '我的爱宠与健康档案',
    desc: '禁忌警示标签 · 体重成长曲线',
    path: '/pets',
    icon: Heart,
    iconWrapClass: 'bg-apricot-surface text-[#D97736]'
  },
  {
    title: '疫苗驱虫提醒',
    desc: '智能周期推算 · 临期及时推送',
    path: '/reminders',
    icon: BellRing,
    iconWrapClass: 'bg-[#FFF1EC] text-[#E76F51]',
    badgeCount: urgentReminders.value.length
  },
  {
    title: '门店真实口碑',
    desc: '已完成单晒图 · 双向真实评分',
    path: '/reviews',
    icon: MessageSquareHeart,
    iconWrapClass: 'bg-[#EFF6FF] text-[#3B82F6]'
  }
])

function formatPrice(val: number | null | undefined): string {
  if (val === null || val === undefined) return '-'
  const num = Number(val)
  if (Number.isNaN(num)) return '-'
  return Number.isInteger(num) ? String(num) : num.toFixed(2)
}

function formatDurationRange(minDur: number | null, maxDur: number | null): string {
  if (minDur === null && maxDur === null) return '视体型而定'
  if (minDur !== null && maxDur !== null && minDur !== maxDur) {
    return `${minDur}–${maxDur} 分钟`
  }
  return `${minDur ?? maxDur} 分钟`
}

function formatDateShort(dateStr: string | null | undefined): string {
  if (!dateStr) return ''
  return dateStr.slice(0, 10)
}

function markImageFailed(key: string): void {
  failedImages.value = { ...failedImages.value, [key]: true }
}

function hasValidImage(key: string, url: string | null | undefined): boolean {
  return Boolean(url && !failedImages.value[key])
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

function handleQuickAction(path: string): void {
  if (path === '/booking') {
    handleGoBooking()
    return
  }
  if ((path === '/pets' || path === '/reminders') && authStore.isLoggedIn && !authStore.isOwner) {
    message.info('当前为洗护师/管理员账号，如需体验预约或宠物主功能请切换宠物主账号')
    return
  }
  router.push(path)
}

function handleBannerAction(banner: BannerNotice): void {
  const target = banner.linkUrl?.trim() || '/booking'
  if (/^https?:\/\//i.test(target)) {
    window.open(target, '_blank', 'noopener,noreferrer')
    return
  }
  const normalized = target.startsWith('/') ? target : `/${target}`
  if (normalized === '/booking' || normalized.startsWith('/booking?')) {
    if (!guardOwnerBookingEntry()) return
  } else if (
    (normalized === '/pets' || normalized === '/reminders' || normalized === '/appointments') &&
    authStore.isLoggedIn &&
    !authStore.isOwner
  ) {
    message.info('当前为洗护师/管理员账号，如需体验预约或宠物主功能请切换宠物主账号')
    return
  }
  router.push(normalized)
}

function handleQuickBookService(service: PublicService): void {
  if (service.itemType === 'PACKAGE') {
    if (!guardOwnerBookingEntry()) return
    bookingStore.setInitialSelection({ packageServiceId: service.id })
    router.push('/booking')
    return
  }
  router.push(`/services/${service.id}`)
}

function handleQuickBookGroomer(groomer: PublicGroomer): void {
  if (!guardOwnerBookingEntry()) return
  bookingStore.setInitialSelection({ groomerId: groomer.groomerId })
  router.push('/booking')
}

async function fetchHomeData(): Promise<void> {
  loading.value = true
  loadError.value = false
  try {
    homeData.value = await getHomeApi()
  } catch {
    loadError.value = true
  } finally {
    loading.value = false
  }
}

async function fetchUrgentReminders(): Promise<void> {
  if (!authStore.isLoggedIn || authStore.role !== 'OWNER') {
    urgentReminders.value = []
    return
  }
  try {
    const list = await listMyRemindersApi()
    urgentReminders.value = (list || [])
      .filter((item) => item.status === 'OVERDUE' || item.status === 'DUE_SOON')
      .sort((a, b) => {
        if (a.status !== b.status) {
          return a.status === 'OVERDUE' ? -1 : 1
        }
        return a.daysUntilDue - b.daysUntilDue
      })
  } catch {
    urgentReminders.value = []
  }
}

watch(
  () => [authStore.isLoggedIn, authStore.role] as const,
  ([loggedIn, role]) => {
    if (loggedIn && role === 'OWNER') {
      fetchUrgentReminders()
    } else {
      urgentReminders.value = []
    }
  }
)

onMounted(() => {
  fetchHomeData()
  if (authStore.isLoggedIn && authStore.role === 'OWNER') {
    fetchUrgentReminders()
  }
})
</script>

<template>
  <div class="space-y-7">
    <!-- Urgent Health Reminder Strip (Logged-in OWNER with OVERDUE / DUE_SOON) -->
    <div
      v-if="urgentReminders.length > 0"
      class="rounded-2xl border p-4 sm:px-5 shadow-soft flex flex-col md:flex-row md:items-center justify-between gap-3.5"
      :class="
        overdueCount > 0
          ? 'bg-gradient-to-r from-[#FFF4F1] via-[#FEF7F0] to-white border-[#F6C8BA]'
          : 'bg-gradient-to-r from-[#FFF9ED] via-[#FEF6EA] to-white border-[#F6D7A8]'
      "
    >
      <div class="flex items-start gap-3 min-w-0">
        <div
          class="w-10 h-10 rounded-xl flex items-center justify-center shrink-0 mt-0.5"
          :class="overdueCount > 0 ? 'bg-[#FDE4DC] text-[#E76F51]' : 'bg-[#FDECC8] text-[#D97706]'"
        >
          <AlertTriangle class="w-5 h-5" />
        </div>
        <div class="min-w-0">
          <div class="flex flex-wrap items-center gap-2">
            <span class="text-sm font-bold text-[#1F2937]">爱宠健康到期提醒</span>
            <n-tag
              v-if="overdueCount > 0"
              type="error"
              size="tiny"
              round
              :bordered="false"
              class="tabular-nums"
            >
              {{ overdueCount }} 项已逾期
            </n-tag>
            <n-tag
              v-if="dueSoonCount > 0"
              type="warning"
              size="tiny"
              round
              :bordered="false"
              class="tabular-nums"
            >
              {{ dueSoonCount }} 项即将到期
            </n-tag>
          </div>

          <div class="mt-1.5 flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-[#4B5563]">
            <span
              v-for="rem in previewReminders"
              :key="rem.id"
              class="inline-flex items-center gap-1.5"
            >
              <span
                class="w-1.5 h-1.5 rounded-full shrink-0"
                :class="rem.status === 'OVERDUE' ? 'bg-[#E76F51]' : 'bg-[#F59E0B]'"
              />
              <span
                v-if="rem.petName && !rem.title.startsWith(rem.petName)"
                class="font-medium text-[#1F2937]"
              >
                {{ rem.petName }}
              </span>
              <span>{{ rem.title }}</span>
              <span
                class="tabular-nums font-medium"
                :class="rem.status === 'OVERDUE' ? 'text-[#E76F51]' : 'text-[#D97706]'"
              >
                ({{
                  rem.daysUntilDue < 0
                    ? `逾期 ${Math.abs(rem.daysUntilDue)} 天`
                    : rem.daysUntilDue === 0
                      ? '今日到期'
                      : `${rem.daysUntilDue} 天后到期`
                }})
              </span>
            </span>
            <span v-if="urgentReminders.length > 2" class="text-[#9CA3AF]">
              等共 {{ urgentReminders.length }} 项
            </span>
          </div>
        </div>
      </div>

      <div class="shrink-0 flex items-center">
        <n-button
          :type="overdueCount > 0 ? 'error' : 'warning'"
          secondary
          size="small"
          icon-placement="right"
          @click="router.push('/reminders')"
        >
          <span>立即处理提醒</span>
          <template #icon>
            <ChevronRight class="w-4 h-4" />
          </template>
        </n-button>
      </div>
    </div>

    <!-- Loading Skeleton -->
    <template v-if="loading">
      <n-skeleton height="300px" :sharp="false" class="rounded-2xl" />
      <div class="grid grid-cols-2 lg:grid-cols-4 gap-4">
        <n-skeleton v-for="i in 4" :key="`qa-sk-${i}`" height="92px" :sharp="false" class="rounded-2xl" />
      </div>
      <div class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-5">
        <n-skeleton v-for="i in 3" :key="`sv-sk-${i}`" height="290px" :sharp="false" class="rounded-2xl" />
      </div>
    </template>

    <!-- Error State -->
    <div
      v-else-if="loadError"
      class="bg-white rounded-2xl border border-borderWarm shadow-soft p-10 text-center"
    >
      <n-empty description="首页数据加载失败，请检查网络或后端服务状态">
        <template #extra>
          <n-button type="primary" @click="fetchHomeData">
            <template #icon>
              <RefreshCw class="w-4 h-4" />
            </template>
            重新加载
          </n-button>
        </template>
      </n-empty>
    </div>

    <template v-else>
      <!-- Hero Carousel -->
      <section>
        <div
          v-if="homeData.banners.length > 0"
          class="rounded-2xl overflow-hidden shadow-soft border border-borderWarm"
        >
          <n-carousel
            show-arrow
            autoplay
            :interval="5500"
            draggable
            dot-type="line"
          >
            <div
              v-for="(banner, index) in homeData.banners"
              :key="banner.id"
              class="relative min-h-[260px] sm:min-h-[320px] flex items-center overflow-hidden bg-gradient-to-br"
              :class="bannerGradients[index % bannerGradients.length]"
            >
              <!-- Optional real cover image with soft readable scrim -->
              <template v-if="hasValidImage(`banner-${banner.id}`, banner.imageUrl)">
                <img
                  :src="banner.imageUrl || undefined"
                  :alt="banner.title"
                  class="absolute inset-0 w-full h-full object-cover"
                  @error="markImageFailed(`banner-${banner.id}`)"
                />
                <div
                  class="absolute inset-0 bg-gradient-to-r from-[#143B37]/85 via-[#1C4D48]/65 to-[#1C4D48]/20"
                />
              </template>

              <!-- Ambient decorative shapes for gradient banners -->
              <template v-else>
                <div
                  class="pointer-events-none absolute -top-16 -right-12 w-64 h-64 rounded-full bg-white/10"
                />
                <div
                  class="pointer-events-none absolute -bottom-20 right-16 w-52 h-52 rounded-full bg-[#F4A261]/25"
                />
                <div
                  class="pointer-events-none hidden md:flex absolute right-12 top-1/2 -translate-y-1/2 w-36 h-36 rounded-3xl bg-white/10 border border-white/15 backdrop-blur-sm items-center justify-center rotate-6"
                >
                  <PawPrint class="w-16 h-16 text-white/35" />
                </div>
              </template>

              <div class="relative z-10 w-full px-6 py-8 sm:px-10 sm:py-10 md:px-12 max-w-3xl text-white">
                <div
                  class="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-white/15 backdrop-blur-sm text-xs font-medium text-white/95 mb-3.5"
                >
                  <Sparkles class="w-3.5 h-3.5 text-[#FDE4C8]" />
                  <span>宠悦家 PetCare Studio</span>
                </div>

                <h1 class="text-2xl sm:text-3xl md:text-[34px] font-bold leading-tight tracking-tight m-0 mb-3">
                  {{ banner.title }}
                </h1>

                <p
                  v-if="banner.content"
                  class="text-sm sm:text-base text-white/90 leading-relaxed m-0 mb-6 line-clamp-3 max-w-xl"
                >
                  {{ banner.content }}
                </p>

                <div class="flex flex-wrap items-center gap-3">
                  <button
                    type="button"
                    class="px-5 py-2.5 rounded-xl bg-white text-[#1A6E64] hover:bg-[#FAF9F6] font-semibold text-sm border-0 cursor-pointer inline-flex items-center gap-2 shadow-sm transition-all"
                    @click="handleBannerAction(banner)"
                  >
                    <span>{{ banner.linkUrl ? '立即查看' : '立即在线预约' }}</span>
                    <ArrowRight class="w-4 h-4" />
                  </button>
                  <button
                    type="button"
                    class="px-4 py-2.5 rounded-xl bg-white/15 hover:bg-white/25 text-white font-medium text-sm border border-white/25 cursor-pointer transition-colors"
                    @click="router.push('/services')"
                  >
                    浏览全部洗护服务
                  </button>
                </div>
              </div>
            </div>
          </n-carousel>
        </div>

        <!-- Fallback hero if no active banners are published -->
        <div
          v-else
          class="relative rounded-2xl overflow-hidden shadow-soft border border-borderWarm bg-gradient-to-br from-[#2A9D8F] via-[#228579] to-[#1A6B61] px-6 py-9 sm:px-10 sm:py-11 text-white"
        >
          <div class="pointer-events-none absolute -top-12 -right-12 w-56 h-56 rounded-full bg-white/10" />
          <div class="relative z-10 max-w-2xl">
            <div class="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-white/15 text-xs font-medium mb-3">
              <ShieldCheck class="w-3.5 h-3.5 text-[#FDE4C8]" />
              <span>温和洗护 · 安全初检 · 全周期健康档案</span>
            </div>
            <h1 class="text-2xl sm:text-3xl font-bold m-0 mb-3">
              欢迎来到宠悦家 PetCare Studio
            </h1>
            <p class="text-sm sm:text-base text-white/85 leading-relaxed m-0 mb-6">
              按爱宠物种、体型与毛长透明阶梯计价，每次洗护前专业初检留档，悉心守护毛孩子的健康日常。
            </p>
            <div class="flex flex-wrap gap-3">
              <button
                type="button"
                class="px-5 py-2.5 rounded-xl bg-white text-[#1A6E64] font-semibold text-sm border-0 cursor-pointer inline-flex items-center gap-2"
                @click="handleGoBooking"
              >
                <span>立即在线预约</span>
                <ArrowRight class="w-4 h-4" />
              </button>
              <button
                type="button"
                class="px-4 py-2.5 rounded-xl bg-white/15 text-white font-medium text-sm border border-white/25 cursor-pointer"
                @click="router.push('/services')"
              >
                浏览服务项目
              </button>
            </div>
          </div>
        </div>
      </section>

      <!-- Pinned Store Notices Strip -->
      <section
        v-if="homeData.notices.length > 0"
        class="bg-white rounded-2xl border border-borderWarm shadow-soft p-4 sm:p-5"
      >
        <div class="flex items-center justify-between gap-2 mb-3">
          <div class="flex items-center gap-2">
            <div class="w-8 h-8 rounded-xl bg-apricot-surface text-[#D97736] flex items-center justify-center shrink-0">
              <Megaphone class="w-4 h-4" />
            </div>
            <div>
              <h2 class="text-sm sm:text-base font-bold text-[#1F2937] m-0">门店最新公告</h2>
            </div>
          </div>
          <span class="text-xs text-[#9CA3AF]">点击查看公告详情</span>
        </div>

        <div class="grid grid-cols-1 md:grid-cols-2 gap-2.5">
          <button
            v-for="notice in homeData.notices"
            :key="notice.id"
            type="button"
            class="w-full text-left p-3 rounded-xl border border-borderWarm bg-[#FAF9F6]/70 hover:bg-brand-surface/40 hover:border-brand/35 transition-all cursor-pointer flex items-center justify-between gap-3"
            @click="activeNotice = notice"
          >
            <div class="flex items-center gap-2 min-w-0">
              <n-tag
                v-if="notice.isPinned === 1"
                type="warning"
                size="tiny"
                round
                :bordered="false"
                class="shrink-0"
              >
                置顶
              </n-tag>
              <span class="text-sm font-medium text-[#1F2937] truncate">
                {{ notice.title }}
              </span>
            </div>
            <div class="flex items-center gap-1.5 shrink-0 text-xs text-[#9CA3AF] tabular-nums">
              <span class="hidden sm:inline">{{ formatDateShort(notice.createdAt) }}</span>
              <ChevronRight class="w-4 h-4 text-[#9CA3AF]" />
            </div>
          </button>
        </div>
      </section>

      <!-- Quick Action Cards Row -->
      <section>
        <div class="grid grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-4">
          <button
            v-for="action in quickActions"
            :key="action.path"
            type="button"
            class="group text-left bg-white rounded-2xl border border-borderWarm shadow-soft p-4 sm:p-5 hover:border-brand/45 hover:-translate-y-0.5 transition-all cursor-pointer flex flex-col justify-between gap-3"
            @click="handleQuickAction(action.path)"
          >
            <div class="flex items-start justify-between gap-2">
              <div
                class="w-11 h-11 rounded-xl flex items-center justify-center shrink-0 transition-transform group-hover:scale-105"
                :class="action.iconWrapClass"
              >
                <component :is="action.icon" class="w-5 h-5" />
              </div>
              <n-tag
                v-if="action.badgeCount && action.badgeCount > 0"
                type="error"
                size="tiny"
                round
                :bordered="false"
                class="tabular-nums"
              >
                {{ action.badgeCount }} 待办
              </n-tag>
              <ChevronRight
                v-else
                class="w-4 h-4 text-[#D1D5DB] group-hover:text-brand transition-colors mt-1 shrink-0"
              />
            </div>
            <div>
              <div class="text-sm sm:text-[15px] font-bold text-[#1F2937] group-hover:text-brand transition-colors">
                {{ action.title }}
              </div>
              <div class="text-xs text-[#6B7280] mt-1 leading-snug">
                {{ action.desc }}
              </div>
            </div>
          </button>
        </div>
      </section>

      <!-- Featured Wash Packages Grid -->
      <section>
        <div class="flex items-center justify-between gap-3 mb-4">
          <div>
            <div class="flex items-center gap-2">
              <h2 class="text-xl font-bold text-[#1F2937] m-0">精选热门洗护</h2>
              <n-tag type="warning" size="small" round :bordered="false">
                人气推荐
              </n-tag>
            </div>
            <p class="text-xs sm:text-sm text-[#6B7280] m-0 mt-1">
              每一项洗护套餐均包含前置健康初检，阶梯定价清晰透明
            </p>
          </div>
          <router-link
            to="/services"
            class="shrink-0 inline-flex items-center gap-1 text-sm font-semibold text-brand hover:text-brand-hover transition-colors"
          >
            <span>全部服务</span>
            <ArrowRight class="w-4 h-4" />
          </router-link>
        </div>

        <n-empty
          v-if="homeData.featuredServices.length === 0"
          description="暂无精选推荐服务，欢迎浏览全部上架项目"
          class="bg-white rounded-2xl border border-borderWarm py-12"
        >
          <template #extra>
            <n-button type="primary" secondary @click="router.push('/services')">
              浏览全部服务
            </n-button>
          </template>
        </n-empty>

        <div
          v-else
          class="grid gap-4 sm:gap-5"
          :class="
            homeData.featuredServices.length === 4
              ? 'grid-cols-1 sm:grid-cols-2 lg:grid-cols-4'
              : homeData.featuredServices.length === 2
                ? 'grid-cols-1 md:grid-cols-2'
                : 'grid-cols-1 md:grid-cols-2 lg:grid-cols-3'
          "
        >
          <article
            v-for="(service, idx) in homeData.featuredServices"
            :key="service.id"
            class="group bg-white rounded-2xl border border-borderWarm shadow-soft overflow-hidden flex flex-col hover:border-brand/45 transition-all"
          >
            <!-- Cover or Warm Gradient Placeholder -->
            <div
              class="relative aspect-[16/10] w-full overflow-hidden cursor-pointer bg-gradient-to-br"
              :class="servicePlaceholderGradients[idx % servicePlaceholderGradients.length]"
              @click="router.push(`/services/${service.id}`)"
            >
              <img
                v-if="hasValidImage(`svc-${service.id}`, service.coverUrl)"
                :src="service.coverUrl || undefined"
                :alt="service.name"
                class="w-full h-full object-cover group-hover:scale-[1.03] transition-transform duration-300"
                @error="markImageFailed(`svc-${service.id}`)"
              />
              <div
                v-else
                class="w-full h-full flex flex-col items-center justify-center gap-2 text-brand/80 px-4"
              >
                <div class="w-14 h-14 rounded-2xl bg-white/85 shadow-sm flex items-center justify-center text-brand">
                  <Sparkles v-if="service.itemType === 'PACKAGE'" class="w-7 h-7" />
                  <Scissors v-else class="w-7 h-7 text-[#E08543]" />
                </div>
                <span class="text-xs font-medium text-[#4B5563]">{{ service.categoryName }}</span>
              </div>

              <!-- Top badges -->
              <div class="absolute top-3 left-3 flex flex-wrap items-center gap-1.5">
                <n-tag
                  :type="getEnumTagType(SERVICE_ITEM_TYPE_TAG_TYPES, service.itemType)"
                  size="small"
                  round
                  :bordered="false"
                >
                  {{ getEnumLabel(SERVICE_ITEM_TYPE_LABELS, service.itemType) }}
                </n-tag>
                <span
                  class="px-2.5 py-0.5 rounded-full text-[11px] font-medium bg-white/90 text-[#374151] backdrop-blur-sm shadow-sm"
                >
                  {{ getEnumLabel(APPLICABLE_SPECIES_LABELS, service.applicableSpecies) }}
                </span>
              </div>
            </div>

            <!-- Card Body -->
            <div class="p-5 flex-1 flex flex-col justify-between gap-4">
              <div>
                <div class="text-xs font-medium text-brand mb-1">
                  {{ service.categoryName }}
                </div>
                <h3
                  class="text-base font-bold text-[#1F2937] m-0 mb-2 cursor-pointer group-hover:text-brand transition-colors line-clamp-1"
                  @click="router.push(`/services/${service.id}`)"
                >
                  {{ service.name }}
                </h3>
                <p class="text-xs sm:text-sm text-[#6B7280] leading-relaxed m-0 line-clamp-2 min-h-[2.6em]">
                  {{ service.summary || '专业温和洗护流程，呵护宠物皮肤与被毛健康。' }}
                </p>
              </div>

              <div class="pt-3 border-t border-borderWarm">
                <div class="flex items-baseline justify-between gap-2 mb-3.5">
                  <div class="flex items-baseline gap-1 text-[#E76F51] tabular-nums">
                    <span class="text-xs font-semibold">¥</span>
                    <span class="text-xl font-extrabold">{{ formatPrice(service.minPrice) }}</span>
                    <span class="text-xs text-[#9CA3AF] font-normal">起</span>
                  </div>
                  <div class="inline-flex items-center gap-1 text-xs text-[#6B7280] tabular-nums">
                    <Clock class="w-3.5 h-3.5 text-[#9CA3AF]" />
                    <span>{{ formatDurationRange(service.minDuration, service.maxDuration) }}</span>
                  </div>
                </div>

                <div class="grid grid-cols-2 gap-2.5">
                  <n-button
                    secondary
                    size="small"
                    block
                    @click="router.push(`/services/${service.id}`)"
                  >
                    查看详情
                  </n-button>
                  <n-button
                    type="primary"
                    size="small"
                    block
                    @click="handleQuickBookService(service)"
                  >
                    {{ service.itemType === 'PACKAGE' ? '快速预约' : '查看加项' }}
                  </n-button>
                </div>
              </div>
            </div>
          </article>
        </div>
      </section>

      <!-- Star Groomers Showcase -->
      <section>
        <div class="flex items-center justify-between gap-3 mb-4">
          <div>
            <div class="flex items-center gap-2">
              <h2 class="text-xl font-bold text-[#1F2937] m-0">明星洗护师团队</h2>
              <n-tag type="success" size="small" round :bordered="false">
                持证上岗
              </n-tag>
            </div>
            <p class="text-xs sm:text-sm text-[#6B7280] m-0 mt-1">
              温柔耐心、熟悉犬猫应激安抚与皮肤初检，可指定心仪洗护师预约
            </p>
          </div>
          <router-link
            to="/reviews"
            class="shrink-0 inline-flex items-center gap-1 text-sm font-semibold text-brand hover:text-brand-hover transition-colors"
          >
            <span>查看口碑</span>
            <ArrowRight class="w-4 h-4" />
          </router-link>
        </div>

        <n-empty
          v-if="homeData.groomers.length === 0"
          description="暂无在职洗护师信息"
          class="bg-white rounded-2xl border border-borderWarm py-12"
        />

        <div
          v-else
          class="grid gap-5"
          :class="
            homeData.groomers.length <= 2
              ? 'grid-cols-1 md:grid-cols-2'
              : 'grid-cols-1 md:grid-cols-2 lg:grid-cols-3'
          "
        >
          <div
            v-for="groomer in homeData.groomers"
            :key="groomer.groomerId"
            class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 flex flex-col justify-between gap-4 hover:border-brand/45 transition-all"
          >
            <div>
              <div class="flex items-start gap-3.5">
                <n-avatar
                  round
                  :size="56"
                  :src="groomer.avatarUrl || undefined"
                  class="bg-brand-surface text-brand font-bold text-lg shrink-0 border border-brand/20"
                >
                  {{ groomer.nickname.slice(0, 1) }}
                </n-avatar>
                <div class="min-w-0 flex-1">
                  <div class="flex flex-wrap items-center gap-2">
                    <h3 class="text-base font-bold text-[#1F2937] m-0 truncate">
                      {{ groomer.nickname }}
                    </h3>
                    <n-tag type="info" size="tiny" round :bordered="false">
                      {{ groomer.title }}
                    </n-tag>
                  </div>

                  <div class="mt-1.5 flex flex-wrap items-center gap-2 text-xs text-[#6B7280]">
                    <span class="inline-flex items-center gap-1 tabular-nums">
                      <Award class="w-3.5 h-3.5 text-brand" />
                      从业 {{ groomer.experienceYears }} 年
                    </span>
                    <span class="text-[#D1D5DB]">·</span>
                    <n-tag size="tiny" round :bordered="false" type="success">
                      {{ getEnumLabel(APPLICABLE_SPECIES_LABELS, groomer.specialtySpecies) }}
                    </n-tag>
                  </div>
                </div>
              </div>

              <!-- Rating & Orders Bar -->
              <div
                class="mt-4 px-3.5 py-2.5 rounded-xl bg-[#FAF9F6] border border-borderWarm flex items-center justify-between gap-2"
              >
                <div class="flex items-center gap-1.5">
                  <n-rate
                    readonly
                    allow-half
                    size="small"
                    :value="Number(groomer.avgRating || 0)"
                  />
                  <span class="text-sm font-bold text-[#D97736] tabular-nums">
                    {{ Number(groomer.avgRating || 0).toFixed(1) }}
                  </span>
                </div>
                <div class="inline-flex items-center gap-1 text-xs text-[#6B7280] tabular-nums">
                  <Star class="w-3.5 h-3.5 text-apricot" />
                  <span>累计服务 {{ groomer.completedOrders }} 单</span>
                </div>
              </div>

              <p class="text-xs sm:text-sm text-[#6B7280] leading-relaxed m-0 mt-3.5 line-clamp-2 min-h-[2.6em]">
                {{ groomer.bio || '擅长温和洗护与毛发打理，注重宠物情绪安抚与洗护前细节初检。' }}
              </p>
            </div>

            <div class="pt-3 border-t border-borderWarm flex items-center justify-between gap-2">
              <span class="text-[11px] text-[#9CA3AF] font-mono tabular-nums">
                工号 {{ groomer.employeeNo }}
              </span>
              <n-button
                type="primary"
                secondary
                size="small"
                @click="handleQuickBookGroomer(groomer)"
              >
                预约 TA 服务
              </n-button>
            </div>
          </div>
        </div>
      </section>
    </template>

    <!-- Notice Detail Modal -->
    <n-modal
      :show="Boolean(activeNotice)"
      preset="card"
      :bordered="false"
      class="max-w-[92vw] sm:max-w-[560px]"
      @update:show="(val: boolean) => { if (!val) activeNotice = null }"
    >
      <template #header>
        <div class="flex items-center gap-2 pr-4">
          <n-tag
            v-if="activeNotice?.isPinned === 1"
            type="warning"
            size="small"
            round
            :bordered="false"
          >
            置顶公告
          </n-tag>
          <span class="font-bold text-[#1F2937] text-base leading-snug">
            {{ activeNotice?.title }}
          </span>
        </div>
      </template>

      <div v-if="activeNotice" class="space-y-4">
        <div class="text-xs text-[#9CA3AF] tabular-nums">
          发布时间：{{ activeNotice.createdAt }}
        </div>
        <div
          class="p-4 rounded-xl bg-[#FAF9F6] border border-borderWarm text-sm text-[#374151] leading-relaxed whitespace-pre-line break-words"
        >
          {{ activeNotice.content || '暂无详细公告正文。' }}
        </div>
        <div class="flex justify-end gap-2 pt-1">
          <n-button
            v-if="activeNotice.linkUrl"
            type="primary"
            size="small"
            @click="() => { const n = activeNotice; activeNotice = null; if (n) handleBannerAction(n) }"
          >
            查看相关页面
          </n-button>
          <n-button size="small" @click="activeNotice = null">
            我知道了
          </n-button>
        </div>
      </div>
    </n-modal>
  </div>
</template>
