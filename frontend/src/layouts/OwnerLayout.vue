<script setup lang="ts">
import { computed, h, onBeforeUnmount, onMounted, ref, watch, type Component } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import type { DropdownOption } from 'naive-ui'
import {
  Bell,
  BellRing,
  Briefcase,
  CalendarCheck,
  CalendarClock,
  CheckCheck,
  ChevronDown,
  Heart,
  Home,
  LayoutDashboard,
  LogOut,
  Menu,
  MessageSquareHeart,
  PawPrint,
  Sparkles,
  User as UserIcon
} from 'lucide-vue-next'
import { useAuthStore } from '@/stores/auth'
import { useNotificationStore } from '@/stores/notification'
import { useAppStore } from '@/stores/app'
import {
  NOTIFICATION_CATEGORY_LABELS,
  NOTIFICATION_CATEGORY_TAG_TYPES,
  USER_ROLE_LABELS,
  getEnumLabel,
  getEnumTagType
} from '@/types/enums'
import type { SysNotification } from '@/types/models'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()
const notificationStore = useNotificationStore()
const appStore = useAppStore()

const viewportWidth = ref<number>(typeof window !== 'undefined' ? window.innerWidth : 1280)

function handleResize(): void {
  viewportWidth.value = window.innerWidth
}

const notificationDrawerWidth = computed<number>(() =>
  Math.min(420, Math.max(300, viewportWidth.value))
)

interface NavItem {
  label: string
  path: string
  icon: Component
  matchPrefix?: string
}

const mainNavItems = computed<NavItem[]>(() => {
  const showOwnerEntries = !authStore.isLoggedIn || authStore.role === 'OWNER'
  const base: NavItem[] = [
    { label: '首页', path: '/home', icon: Home },
    { label: '洗护服务', path: '/services', icon: Sparkles, matchPrefix: '/services' }
  ]

  if (showOwnerEntries) {
    base.push({ label: '在线预约', path: '/booking', icon: CalendarClock })
  }

  base.push({ label: '评价广场', path: '/reviews', icon: MessageSquareHeart })

  if (showOwnerEntries) {
    base.push(
      { label: '我的爱宠', path: '/pets', icon: Heart, matchPrefix: '/pets' },
      { label: '预约订单', path: '/appointments', icon: CalendarCheck, matchPrefix: '/appointments' }
    )
  }

  return base
})

const workspaceQuickLink = computed<{ label: string; path: string; icon: Component } | null>(() => {
  if (authStore.role === 'GROOMER') {
    return { label: '洗护师工作台', path: '/groomer/workbench', icon: Briefcase }
  }
  if (authStore.role === 'ADMIN') {
    return { label: '管理后台', path: '/admin/dashboard', icon: LayoutDashboard }
  }
  return null
})

function isNavActive(item: NavItem): boolean {
  if (item.matchPrefix) {
    return route.path === item.path || route.path.startsWith(`${item.matchPrefix}/`)
  }
  return route.path === item.path
}

function renderIcon(iconComp: Component) {
  return () => h(iconComp, { class: 'w-4 h-4' })
}

const userDropdownOptions = computed<DropdownOption[]>(() => {
  const opts: DropdownOption[] = [
    {
      label: '个人资料设置',
      key: 'profile',
      icon: renderIcon(UserIcon)
    }
  ]

  if (authStore.role === 'OWNER') {
    opts.push(
      {
        label: '健康提醒中心',
        key: 'reminders',
        icon: renderIcon(BellRing)
      },
      {
        label: '我的爱宠档案',
        key: 'pets',
        icon: renderIcon(Heart)
      },
      {
        label: '我的预约订单',
        key: 'appointments',
        icon: renderIcon(CalendarCheck)
      }
    )
  }

  if (authStore.role === 'GROOMER') {
    opts.push({
      label: '洗护师工作台',
      key: 'groomer-workbench',
      icon: renderIcon(Briefcase)
    })
  }

  if (authStore.role === 'ADMIN') {
    opts.push({
      label: '门店管理后台',
      key: 'admin-dashboard',
      icon: renderIcon(LayoutDashboard)
    })
  }

  opts.push(
    { type: 'divider', key: 'd1' },
    {
      label: '退出登录',
      key: 'logout',
      icon: renderIcon(LogOut)
    }
  )
  return opts
})

function handleUserDropdownSelect(key: string): void {
  switch (key) {
    case 'profile':
      router.push('/profile')
      break
    case 'reminders':
      router.push('/reminders')
      break
    case 'pets':
      router.push('/pets')
      break
    case 'appointments':
      router.push('/appointments')
      break
    case 'groomer-workbench':
      router.push('/groomer/workbench')
      break
    case 'admin-dashboard':
      router.push('/admin/dashboard')
      break
    case 'logout':
      handleLogout()
      break
  }
}

async function handleLogout(): Promise<void> {
  await authStore.logout()
  appStore.setMobileMenuOpen(false)
  router.push('/home')
}

function navigateTo(path: string): void {
  appStore.setMobileMenuOpen(false)
  router.push(path)
}

function openNotifications(): void {
  notificationStore.drawerOpen = true
  notificationStore.fetchList({ page: 1 })
}

function handleToggleUnreadOnly(val: boolean): void {
  notificationStore.fetchList({ unreadOnly: val, page: 1 })
}

function handleNotificationPageChange(nextPage: number): void {
  notificationStore.fetchList({ page: nextPage })
}

async function handleNotificationClick(item: SysNotification): Promise<void> {
  if (item.isRead === 0) {
    try {
      await notificationStore.markRead(item.id)
    } catch {
      // Ignore error and still attempt navigation
    }
  }

  notificationStore.drawerOpen = false
  const bizType = (item.bizType || '').toUpperCase()

  if (bizType === 'APPOINTMENT' && item.bizId) {
    router.push(`/appointments/${item.bizId}`)
    return
  }
  if ((bizType === 'PET_HEALTH' || bizType === 'PET') && item.bizId) {
    router.push(`/pets/${item.bizId}`)
    return
  }
  if (bizType === 'CHECKUP') {
    if (authStore.role === 'ADMIN') {
      router.push('/admin/checkups')
    } else if (authStore.role === 'GROOMER') {
      router.push('/groomer/workbench')
    } else {
      router.push('/appointments')
    }
    return
  }
  if (item.category === 'HEALTH_REMINDER') {
    router.push('/reminders')
  }
}

const userInitial = computed<string>(() => {
  const name = authStore.user?.nickname || authStore.user?.username || '宠'
  return name.slice(0, 1).toUpperCase()
})

watch(
  () => authStore.isLoggedIn,
  (loggedIn) => {
    if (loggedIn) {
      notificationStore.refreshUnread()
    } else {
      notificationStore.reset()
    }
  },
  { immediate: true }
)

watch(
  () => route.fullPath,
  () => {
    appStore.setMobileMenuOpen(false)
  }
)

onMounted(() => {
  window.addEventListener('resize', handleResize)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
})
</script>

<template>
  <div class="min-h-screen flex flex-col bg-canvas text-[#1F2937]">
    <!-- Sticky Frosted-Glass Top Navbar (64px) -->
    <header
      class="h-16 sticky top-0 z-40 bg-white/85 backdrop-blur-md border-b border-borderWarm transition-colors"
    >
      <div class="max-w-[1200px] mx-auto px-4 sm:px-6 h-full flex items-center justify-between gap-3">
        <!-- Left: Hamburger (mobile) + Brand -->
        <div class="flex items-center gap-2.5 min-w-0">
          <button
            type="button"
            class="md:hidden inline-flex items-center justify-center w-9 h-9 rounded-xl border border-borderWarm bg-white text-[#374151] hover:text-brand hover:border-brand/50 transition-colors cursor-pointer shrink-0"
            aria-label="打开导航菜单"
            @click="appStore.toggleMobileMenu()"
          >
            <Menu class="w-5 h-5" />
          </button>

          <router-link to="/home" class="flex items-center gap-2.5 group shrink-0">
            <div
              class="w-9 h-9 rounded-xl bg-brand text-white flex items-center justify-center shadow-sm group-hover:bg-brand-hover transition-colors"
            >
              <PawPrint class="w-5 h-5" />
            </div>
            <div class="leading-tight">
              <div class="text-base font-bold tracking-tight text-[#1F2937] flex items-center gap-1.5">
                <span>宠悦家</span>
              </div>
              <div class="hidden lg:block text-[11px] text-[#6B7280] font-medium -mt-0.5">
                PetCare Studio
              </div>
            </div>
          </router-link>
        </div>

        <!-- Center: Primary Navigation Tabs (Desktop & Tablet >= 768px) -->
        <nav class="hidden md:flex items-center gap-0.5 lg:gap-1" aria-label="主导航">
          <router-link
            v-for="item in mainNavItems"
            :key="item.path"
            :to="item.path"
            class="px-2.5 lg:px-3.5 py-2 rounded-xl text-[13px] lg:text-sm whitespace-nowrap transition-all flex items-center gap-1.5"
            :class="
              isNavActive(item)
                ? 'bg-brand-surface text-brand font-semibold'
                : 'text-[#4B5563] hover:text-brand hover:bg-brand-surface/50 font-medium'
            "
          >
            <span>{{ item.label }}</span>
          </router-link>

          <router-link
            v-if="workspaceQuickLink"
            :to="workspaceQuickLink.path"
            class="ml-1 px-3 py-1.5 rounded-full text-xs lg:text-[13px] font-semibold whitespace-nowrap bg-apricot-surface text-[#C26525] border border-[#F8D8BE] hover:bg-[#FDE9D7] transition-colors inline-flex items-center gap-1.5"
          >
            <component :is="workspaceQuickLink.icon" class="w-3.5 h-3.5" />
            <span>{{ workspaceQuickLink.label }}</span>
          </router-link>
        </nav>

        <!-- Right: Notification Bell & Profile / Auth Actions -->
        <div class="flex items-center gap-2 sm:gap-3 shrink-0">
          <template v-if="authStore.isLoggedIn && authStore.user">
            <!-- Notification Bell -->
            <n-badge
              :value="notificationStore.unreadCount"
              :max="99"
              :show="notificationStore.unreadCount > 0"
              :offset="[-4, 4]"
            >
              <button
                type="button"
                class="w-9 h-9 rounded-xl border border-borderWarm bg-white hover:bg-brand-surface/60 hover:border-brand/40 text-[#4B5563] hover:text-brand flex items-center justify-center transition-colors cursor-pointer"
                aria-label="打开站内消息"
                @click="openNotifications"
              >
                <Bell class="w-[18px] h-[18px]" />
              </button>
            </n-badge>

            <!-- User Profile Dropdown -->
            <n-dropdown
              trigger="click"
              :options="userDropdownOptions"
              placement="bottom-end"
              @select="handleUserDropdownSelect"
            >
              <button
                type="button"
                class="inline-flex items-center gap-2 pl-1.5 pr-2.5 py-1 rounded-full border border-borderWarm bg-white hover:border-brand/50 hover:bg-brand-surface/30 transition-all cursor-pointer"
              >
                <n-avatar
                  round
                  :size="30"
                  :src="authStore.user.avatarUrl || undefined"
                  class="bg-brand-surface text-brand font-semibold text-xs shrink-0"
                >
                  {{ userInitial }}
                </n-avatar>
                <span class="hidden sm:inline text-sm font-medium text-[#1F2937] max-w-[96px] truncate">
                  {{ authStore.user.nickname }}
                </span>
                <ChevronDown class="w-3.5 h-3.5 text-[#6B7280]" />
              </button>
            </n-dropdown>
          </template>

          <template v-else>
            <n-button quaternary size="small" @click="router.push('/login')">
              登录
            </n-button>
            <n-button type="primary" size="small" @click="router.push('/register')">
              免费注册
            </n-button>
          </template>
        </div>
      </div>
    </header>

    <!-- Main Content Container -->
    <main class="w-full max-w-[1200px] mx-auto px-4 sm:px-6 py-6 flex-1 min-h-[calc(100vh-140px)]">
      <router-view />
    </main>

    <!-- Calm Minimalist Footer -->
    <footer class="border-t border-borderWarm bg-white/70 mt-8">
      <div
        class="max-w-[1200px] mx-auto px-4 sm:px-6 py-6 flex flex-col sm:flex-row items-center justify-between gap-3 text-xs text-[#6B7280]"
      >
        <div class="flex items-center gap-2">
          <span class="w-6 h-6 rounded-lg bg-brand-surface text-brand inline-flex items-center justify-center">
            <PawPrint class="w-3.5 h-3.5" />
          </span>
          <span class="font-semibold text-[#374151]">宠悦家 PetCare Studio</span>
          <span class="hidden sm:inline text-[#9CA3AF]">· 温柔专业洗护，守护爱宠全生命周期健康档案</span>
        </div>
        <div class="flex items-center gap-4">
          <router-link to="/services" class="hover:text-brand transition-colors">洗护服务</router-link>
          <router-link to="/reviews" class="hover:text-brand transition-colors">真实评价</router-link>
          <router-link
            v-if="!authStore.isLoggedIn || authStore.role === 'OWNER'"
            to="/booking"
            class="hover:text-brand transition-colors"
          >
            在线预约
          </router-link>
          <span class="text-[#9CA3AF]">© 2026 PetCare Studio</span>
        </div>
      </div>
    </footer>

    <!-- Mobile Navigation Drawer (< 768px) -->
    <n-drawer
      v-model:show="appStore.mobileMenuOpen"
      placement="left"
      :width="276"
    >
      <n-drawer-content :native-scrollbar="false">
        <template #header>
          <div class="flex items-center gap-2.5">
            <div class="w-8 h-8 rounded-xl bg-brand text-white flex items-center justify-center">
              <PawPrint class="w-4 h-4" />
            </div>
            <div>
              <div class="text-sm font-bold text-[#1F2937]">宠悦家</div>
              <div class="text-[11px] text-[#6B7280]">PetCare Studio</div>
            </div>
          </div>
        </template>

        <div class="space-y-1.5">
          <button
            v-for="item in mainNavItems"
            :key="`mob-${item.path}`"
            type="button"
            class="w-full flex items-center gap-3 px-3.5 py-2.5 rounded-xl text-sm border-0 cursor-pointer transition-colors text-left"
            :class="
              isNavActive(item)
                ? 'bg-brand-surface text-brand font-semibold'
                : 'bg-transparent text-[#374151] hover:bg-[#F5F3EE]'
            "
            @click="navigateTo(item.path)"
          >
            <component :is="item.icon" class="w-4 h-4 shrink-0" />
            <span>{{ item.label }}</span>
          </button>

          <button
            v-if="authStore.role === 'OWNER'"
            type="button"
            class="w-full flex items-center gap-3 px-3.5 py-2.5 rounded-xl text-sm border-0 cursor-pointer transition-colors text-left"
            :class="
              route.path === '/reminders'
                ? 'bg-brand-surface text-brand font-semibold'
                : 'bg-transparent text-[#374151] hover:bg-[#F5F3EE]'
            "
            @click="navigateTo('/reminders')"
          >
            <BellRing class="w-4 h-4 shrink-0" />
            <span>健康提醒中心</span>
          </button>

          <button
            v-if="workspaceQuickLink"
            type="button"
            class="w-full flex items-center gap-3 px-3.5 py-2.5 rounded-xl text-sm font-semibold border border-[#F8D8BE] bg-apricot-surface text-[#C26525] cursor-pointer text-left mt-2"
            @click="navigateTo(workspaceQuickLink.path)"
          >
            <component :is="workspaceQuickLink.icon" class="w-4 h-4 shrink-0" />
            <span>{{ workspaceQuickLink.label }}</span>
          </button>
        </div>

        <div class="mt-6 pt-5 border-t border-borderWarm">
          <template v-if="authStore.isLoggedIn && authStore.user">
            <div class="flex items-center gap-3 mb-4 px-2">
              <n-avatar
                round
                :size="38"
                :src="authStore.user.avatarUrl || undefined"
                class="bg-brand-surface text-brand font-semibold shrink-0"
              >
                {{ userInitial }}
              </n-avatar>
              <div class="min-w-0">
                <div class="text-sm font-semibold text-[#1F2937] truncate">
                  {{ authStore.user.nickname }}
                </div>
                <div class="text-xs text-[#6B7280]">
                  {{ getEnumLabel(USER_ROLE_LABELS, authStore.user.role) }}
                </div>
              </div>
            </div>
            <div class="space-y-1.5">
              <n-button block secondary @click="navigateTo('/profile')">
                个人资料设置
              </n-button>
              <n-button block quaternary type="error" @click="handleLogout">
                退出登录
              </n-button>
            </div>
          </template>
          <template v-else>
            <div class="space-y-2">
              <n-button block type="primary" @click="navigateTo('/login')">
                登录账号
              </n-button>
              <n-button block secondary @click="navigateTo('/register')">
                免费注册宠物主
              </n-button>
            </div>
          </template>
        </div>
      </n-drawer-content>
    </n-drawer>

    <!-- Slide-over Notification Drawer -->
    <n-drawer
      v-model:show="notificationStore.drawerOpen"
      placement="right"
      :width="notificationDrawerWidth"
    >
      <n-drawer-content :native-scrollbar="false">
        <template #header>
          <div class="flex items-center justify-between gap-2 w-full pr-2">
            <div class="flex items-center gap-2">
              <span class="font-semibold text-[#1F2937]">站内消息</span>
              <n-tag
                v-if="notificationStore.unreadCount > 0"
                type="error"
                size="small"
                round
                :bordered="false"
                class="tabular-nums"
              >
                {{ notificationStore.unreadCount }} 未读
              </n-tag>
            </div>
            <n-button
              text
              size="small"
              type="primary"
              :disabled="notificationStore.unreadCount === 0"
              @click="notificationStore.markAllRead()"
            >
              <template #icon>
                <CheckCheck class="w-4 h-4" />
              </template>
              全部已读
            </n-button>
          </div>
        </template>

        <div class="flex items-center justify-between mb-4 pb-3 border-b border-borderWarm">
          <span class="text-xs text-[#6B7280]">点击消息可自动标为已读并跳转详情</span>
          <div class="flex items-center gap-2 text-xs text-[#4B5563]">
            <span>仅看未读</span>
            <n-switch
              size="small"
              :value="notificationStore.unreadOnly"
              @update:value="handleToggleUnreadOnly"
            />
          </div>
        </div>

        <div v-if="notificationStore.loading" class="space-y-3">
          <n-skeleton v-for="i in 4" :key="i" height="82px" :sharp="false" class="rounded-xl" />
        </div>

        <n-empty
          v-else-if="notificationStore.items.length === 0"
          :description="notificationStore.unreadOnly ? '暂无未读消息' : '暂无站内通知'"
          class="py-12"
        />

        <div v-else class="space-y-2.5">
          <div
            v-for="item in notificationStore.items"
            :key="item.id"
            class="p-3.5 rounded-xl border transition-all cursor-pointer"
            :class="
              item.isRead === 0
                ? 'bg-brand-surface/35 border-brand/30 hover:border-brand/60'
                : 'bg-white border-borderWarm hover:bg-[#FAF9F6]'
            "
            @click="handleNotificationClick(item)"
          >
            <div class="flex items-center justify-between gap-2 mb-1.5">
              <div class="flex items-center gap-1.5">
                <span
                  v-if="item.isRead === 0"
                  class="w-2 h-2 rounded-full bg-[#E76F51] shrink-0"
                />
                <n-tag
                  :type="getEnumTagType(NOTIFICATION_CATEGORY_TAG_TYPES, item.category)"
                  size="tiny"
                  round
                  :bordered="false"
                >
                  {{ getEnumLabel(NOTIFICATION_CATEGORY_LABELS, item.category) }}
                </n-tag>
              </div>
              <span class="text-[11px] text-[#9CA3AF] tabular-nums">
                {{ item.createdAt }}
              </span>
            </div>
            <div
              class="text-sm leading-snug mb-1"
              :class="item.isRead === 0 ? 'font-semibold text-[#1F2937]' : 'font-medium text-[#374151]'"
            >
              {{ item.title }}
            </div>
            <p class="text-xs text-[#6B7280] leading-relaxed m-0 break-words">
              {{ item.content }}
            </p>
          </div>
        </div>

        <template v-if="notificationStore.total > notificationStore.size" #footer>
          <div class="w-full flex justify-center">
            <n-pagination
              :page="notificationStore.page"
              :page-size="notificationStore.size"
              :item-count="notificationStore.total"
              size="small"
              @update:page="handleNotificationPageChange"
            />
          </div>
        </template>
      </n-drawer-content>
    </n-drawer>
  </div>
</template>
