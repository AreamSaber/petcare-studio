<script setup lang="ts">
import { computed, h, onBeforeUnmount, onMounted, ref, watch, type Component } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import type { DropdownOption, MenuOption } from 'naive-ui'
import {
  Bell,
  BellRing,
  CalendarCheck,
  CalendarClock,
  CalendarDays,
  CheckCheck,
  ChevronDown,
  ChevronRight,
  ClipboardList,
  FileText,
  History,
  Image as ImageIcon,
  LayoutDashboard,
  LogOut,
  Menu,
  MessageSquareHeart,
  PanelLeftClose,
  PanelLeftOpen,
  PawPrint,
  Scissors,
  ShieldAlert,
  Sparkles,
  Store,
  User as UserIcon,
  Users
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
const mobileSidebarOpen = ref<boolean>(false)

function handleResize(): void {
  viewportWidth.value = window.innerWidth
  if (viewportWidth.value >= 768) {
    mobileSidebarOpen.value = false
  }
}

const isMobile = computed<boolean>(() => viewportWidth.value < 768)

const notificationDrawerWidth = computed<number>(() =>
  Math.min(420, Math.max(300, viewportWidth.value))
)

const isAdminSpace = computed<boolean>(() => {
  if (route.path.startsWith('/admin')) return true
  if (route.path.startsWith('/groomer')) return false
  return authStore.role === 'ADMIN'
})

const workspaceBrandTitle = computed<string>(() =>
  isAdminSpace.value ? '管理后台' : '工作台'
)

const workspaceSectionName = computed<string>(() =>
  isAdminSpace.value ? '门店管理后台' : '洗护师工作台'
)

const currentPageTitle = computed<string>(
  () => (route.meta.title as string) || workspaceSectionName.value
)

function renderMenuIcon(iconComp: Component) {
  return () => h(iconComp, { class: 'w-[18px] h-[18px]' })
}

function renderDropdownIcon(iconComp: Component) {
  return () => h(iconComp, { class: 'w-4 h-4' })
}

const groomerMenuOptions: MenuOption[] = [
  {
    label: '今日工作台',
    key: '/groomer/workbench',
    icon: renderMenuIcon(ClipboardList)
  },
  {
    label: '我的排班',
    key: '/groomer/schedules',
    icon: renderMenuIcon(CalendarDays)
  },
  {
    label: '历史服务记录',
    key: '/groomer/history',
    icon: renderMenuIcon(History)
  }
]

const adminMenuOptions: MenuOption[] = [
  {
    label: '经营健康看板',
    key: '/admin/dashboard',
    icon: renderMenuIcon(LayoutDashboard)
  },
  {
    label: '服务与定价',
    key: '/admin/services',
    icon: renderMenuIcon(Sparkles)
  },
  {
    label: '洗护师管理',
    key: '/admin/groomers',
    icon: renderMenuIcon(Scissors)
  },
  {
    label: '排班库存',
    key: '/admin/schedules',
    icon: renderMenuIcon(CalendarClock)
  },
  {
    label: '预约调度',
    key: '/admin/appointments',
    icon: renderMenuIcon(CalendarCheck)
  },
  {
    label: '宠物档案',
    key: '/admin/pets',
    icon: renderMenuIcon(PawPrint)
  },
  {
    label: '初检异常台账',
    key: '/admin/checkups',
    icon: renderMenuIcon(ShieldAlert)
  },
  {
    label: '提醒周期模板',
    key: '/admin/reminder-rules',
    icon: renderMenuIcon(BellRing)
  },
  {
    label: '评价管理',
    key: '/admin/reviews',
    icon: renderMenuIcon(MessageSquareHeart)
  },
  {
    label: '轮播与公告',
    key: '/admin/content',
    icon: renderMenuIcon(ImageIcon)
  },
  {
    label: '用户管理',
    key: '/admin/users',
    icon: renderMenuIcon(Users)
  },
  {
    label: '操作日志',
    key: '/admin/logs',
    icon: renderMenuIcon(FileText)
  }
]

const menuOptions = computed<MenuOption[]>(() =>
  isAdminSpace.value ? adminMenuOptions : groomerMenuOptions
)

const activeMenuKey = computed<string>(() => route.path)

const menuThemeOverrides = {
  borderRadius: '10px',
  itemHeight: '42px',
  itemColorActive: '#EBF7F5',
  itemColorActiveHover: '#E0F3F0',
  itemColorActiveCollapsed: '#EBF7F5',
  itemTextColorActive: '#2A9D8F',
  itemTextColorActiveHover: '#21867A',
  itemIconColorActive: '#2A9D8F',
  itemIconColorActiveHover: '#21867A',
  itemIconColorActiveCollapsed: '#2A9D8F',
  itemTextColor: '#4B5563',
  itemIconColor: '#6B7280',
  itemColorHover: '#F5F3EE',
  itemTextColorHover: '#1F2937',
  itemIconColorHover: '#2A9D8F'
}

function handleMenuSelect(key: string): void {
  mobileSidebarOpen.value = false
  if (key && key !== route.path) {
    router.push(key)
  }
}

function handleToggleSidebar(): void {
  if (isMobile.value) {
    mobileSidebarOpen.value = !mobileSidebarOpen.value
  } else {
    appStore.toggleSidebar()
  }
}

const userDropdownOptions = computed<DropdownOption[]>(() => [
  {
    label: '个人资料设置',
    key: 'profile',
    icon: renderDropdownIcon(UserIcon)
  },
  {
    label: '返回前台商城',
    key: 'storefront',
    icon: renderDropdownIcon(Store)
  },
  {
    type: 'divider',
    key: 'd1'
  },
  {
    label: '退出登录',
    key: 'logout',
    icon: renderDropdownIcon(LogOut)
  }
])

async function handleUserDropdownSelect(key: string): Promise<void> {
  switch (key) {
    case 'profile':
      router.push('/profile')
      break
    case 'storefront':
      router.push('/home')
      break
    case 'logout':
      await authStore.logout()
      router.push('/login')
      break
  }
}

const userInitial = computed<string>(() => {
  const name = authStore.user?.nickname || authStore.user?.username || '宠'
  return name.slice(0, 1).toUpperCase()
})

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
      // Ignore error and continue navigating
    }
  }

  notificationStore.drawerOpen = false
  const bizType = (item.bizType || '').toUpperCase()

  if (bizType === 'CHECKUP') {
    router.push(authStore.role === 'ADMIN' ? '/admin/checkups' : '/groomer/workbench')
    return
  }
  if (bizType === 'APPOINTMENT') {
    if (authStore.role === 'ADMIN') {
      router.push('/admin/appointments')
    } else if (authStore.role === 'GROOMER') {
      router.push('/groomer/workbench')
    } else if (item.bizId) {
      router.push(`/appointments/${item.bizId}`)
    }
    return
  }
  if ((bizType === 'PET_HEALTH' || bizType === 'PET') && item.bizId) {
    router.push(`/pets/${item.bizId}`)
  }
}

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
    mobileSidebarOpen.value = false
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
  <div class="min-h-screen flex bg-canvas text-[#1F2937]">
    <!-- Desktop Collapsible Warm-White Sidebar (232px / 68px) -->
    <aside
      class="hidden md:flex flex-col shrink-0 h-screen sticky top-0 bg-white border-r border-borderWarm transition-[width] duration-200 ease-out z-30"
      :style="{ width: appStore.sidebarCollapsed ? '68px' : '232px' }"
    >
      <!-- Brand Header (56px) -->
      <div
        class="h-14 px-3.5 border-b border-borderWarm flex items-center shrink-0 overflow-hidden"
        :class="appStore.sidebarCollapsed ? 'justify-center' : 'gap-2.5'"
      >
        <router-link
          :to="isAdminSpace ? '/admin/dashboard' : '/groomer/workbench'"
          class="flex items-center gap-2.5 min-w-0 group"
        >
          <div
            class="w-9 h-9 rounded-xl bg-brand text-white flex items-center justify-center shadow-sm group-hover:bg-brand-hover transition-colors shrink-0"
          >
            <PawPrint class="w-5 h-5" />
          </div>
          <div v-show="!appStore.sidebarCollapsed" class="min-w-0 leading-tight">
            <div class="text-[15px] font-bold tracking-tight text-[#1F2937] truncate">
              宠悦家 {{ workspaceBrandTitle }}
            </div>
            <div class="text-[11px] text-[#6B7280] font-medium truncate">
              PetCare Studio
            </div>
          </div>
        </router-link>
      </div>

      <!-- Menu List -->
      <div class="flex-1 overflow-y-auto py-3 px-1.5">
        <n-menu
          :value="activeMenuKey"
          :options="menuOptions"
          :collapsed="appStore.sidebarCollapsed"
          :collapsed-width="56"
          :collapsed-icon-size="18"
          :indent="18"
          :root-indent="14"
          :theme-overrides="menuThemeOverrides"
          @update:value="handleMenuSelect"
        />
      </div>

      <!-- Bottom Role Hint / Quick Return -->
      <div
        v-show="!appStore.sidebarCollapsed"
        class="p-3 border-t border-borderWarm shrink-0 bg-[#FAF9F6]/60"
      >
        <div class="flex items-center justify-between gap-2 px-2 py-1.5 rounded-xl bg-white border border-borderWarm">
          <div class="min-w-0">
            <div class="text-xs font-semibold text-[#1F2937] truncate">
              {{ authStore.user?.nickname || '工作台账号' }}
            </div>
            <div class="text-[11px] text-[#6B7280]">
              {{ getEnumLabel(USER_ROLE_LABELS, authStore.user?.role) }}
            </div>
          </div>
          <n-tag
            size="tiny"
            round
            :bordered="false"
            :type="isAdminSpace ? 'warning' : 'info'"
          >
            {{ isAdminSpace ? 'ADMIN' : 'GROOMER' }}
          </n-tag>
        </div>
      </div>
    </aside>

    <!-- Right Column: 56px Sticky Top Bar + Scrollable Canvas -->
    <div class="flex-1 min-w-0 flex flex-col min-h-screen">
      <!-- Sticky Top Bar (56px) -->
      <header
        class="h-14 sticky top-0 z-20 bg-white/90 backdrop-blur-md border-b border-borderWarm px-4 sm:px-6 flex items-center justify-between gap-3 shrink-0"
      >
        <!-- Left: Collapse Toggle + Breadcrumb -->
        <div class="flex items-center gap-3 min-w-0">
          <button
            type="button"
            class="w-8 h-8 rounded-lg border border-borderWarm bg-white text-[#4B5563] hover:text-brand hover:border-brand/50 hover:bg-brand-surface/40 flex items-center justify-center transition-colors cursor-pointer shrink-0"
            :aria-label="appStore.sidebarCollapsed ? '展开侧边栏' : '折叠侧边栏'"
            @click="handleToggleSidebar"
          >
            <Menu v-if="isMobile" class="w-4 h-4" />
            <PanelLeftOpen v-else-if="appStore.sidebarCollapsed" class="w-4 h-4" />
            <PanelLeftClose v-else class="w-4 h-4" />
          </button>

          <nav class="flex items-center gap-1.5 text-sm min-w-0" aria-label="当前位置">
            <span class="hidden sm:inline text-[#9CA3AF] shrink-0">
              {{ workspaceSectionName }}
            </span>
            <ChevronRight class="hidden sm:inline w-3.5 h-3.5 text-[#D1D5DB] shrink-0" />
            <span class="font-semibold text-[#1F2937] truncate">
              {{ currentPageTitle }}
            </span>
          </nav>
        </div>

        <!-- Right: Storefront Quick Link + Notification Bell + User Avatar Dropdown -->
        <div class="flex items-center gap-2 sm:gap-3 shrink-0">
          <router-link
            to="/home"
            class="inline-flex items-center gap-1.5 px-2.5 sm:px-3 py-1.5 rounded-lg border border-borderWarm bg-white text-xs sm:text-[13px] font-medium text-[#4B5563] hover:text-brand hover:border-brand/40 hover:bg-brand-surface/40 transition-colors"
          >
            <Store class="w-3.5 h-3.5 shrink-0" />
            <span class="hidden sm:inline">返回前台</span>
          </router-link>

          <!-- Notification Bell -->
          <n-badge
            :value="notificationStore.unreadCount"
            :max="99"
            :show="notificationStore.unreadCount > 0"
            :offset="[-3, 3]"
          >
            <button
              type="button"
              class="w-8 h-8 rounded-lg border border-borderWarm bg-white hover:bg-brand-surface/60 hover:border-brand/40 text-[#4B5563] hover:text-brand flex items-center justify-center transition-colors cursor-pointer"
              aria-label="打开站内消息"
              @click="openNotifications"
            >
              <Bell class="w-[17px] h-[17px]" />
            </button>
          </n-badge>

          <!-- User Profile Dropdown -->
          <n-dropdown
            v-if="authStore.user"
            trigger="click"
            :options="userDropdownOptions"
            placement="bottom-end"
            @select="handleUserDropdownSelect"
          >
            <button
              type="button"
              class="inline-flex items-center gap-2 pl-1 pr-2.5 py-1 rounded-full border border-borderWarm bg-white hover:border-brand/50 hover:bg-brand-surface/30 transition-all cursor-pointer"
            >
              <n-avatar
                round
                :size="28"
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
        </div>
      </header>

      <!-- Scrollable Main Workspace Area -->
      <main class="flex-1 bg-canvas p-4 sm:p-6 min-w-0">
        <router-view />
      </main>
    </div>

    <!-- Mobile Navigation Sidebar Drawer (< 768px) -->
    <n-drawer
      v-model:show="mobileSidebarOpen"
      placement="left"
      :width="248"
    >
      <n-drawer-content :native-scrollbar="false" :body-content-style="{ padding: '12px 8px' }">
        <template #header>
          <div class="flex items-center gap-2.5">
            <div class="w-8 h-8 rounded-xl bg-brand text-white flex items-center justify-center">
              <PawPrint class="w-4 h-4" />
            </div>
            <div class="leading-tight">
              <div class="text-sm font-bold text-[#1F2937]">
                宠悦家 {{ workspaceBrandTitle }}
              </div>
              <div class="text-[11px] text-[#6B7280]">PetCare Studio</div>
            </div>
          </div>
        </template>

        <n-menu
          :value="activeMenuKey"
          :options="menuOptions"
          :indent="18"
          :root-indent="14"
          :theme-overrides="menuThemeOverrides"
          @update:value="handleMenuSelect"
        />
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
          <span class="text-xs text-[#6B7280]">点击消息可自动标为已读并跳转处理</span>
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
