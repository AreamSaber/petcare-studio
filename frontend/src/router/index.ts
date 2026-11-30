import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import OwnerLayout from '@/layouts/OwnerLayout.vue'
import PhasePlaceholderView from '@/views/PhasePlaceholderView.vue'
import { useAuthStore } from '@/stores/auth'
import type { UserRole } from '@/types/enums'

declare module 'vue-router' {
  interface RouteMeta {
    title?: string
    requiresAuth?: boolean
    roles?: UserRole[]
    guestOnly?: boolean
  }
}

const routes: RouteRecordRaw[] = [
  {
    path: '/',
    component: OwnerLayout,
    redirect: '/home',
    children: [
      {
        path: 'home',
        name: 'Home',
        component: () => import('@/views/owner/HomeView.vue'),
        meta: { title: '首页' }
      },
      {
        path: 'services',
        name: 'Services',
        component: () => import('@/views/owner/ServicesView.vue'),
        meta: { title: '洗护服务' }
      },
      {
        path: 'services/:id',
        name: 'ServiceDetail',
        component: () => import('@/views/owner/ServiceDetailView.vue'),
        meta: { title: '服务详情' }
      },
      {
        path: 'reviews',
        name: 'Reviews',
        component: () => import('@/views/owner/ReviewsView.vue'),
        meta: { title: '评价广场' }
      },
      {
        path: 'booking',
        name: 'Booking',
        component: () => import('@/views/owner/BookingView.vue'),
        meta: { title: '在线预约', requiresAuth: true, roles: ['OWNER'] }
      },
      {
        path: 'pets',
        name: 'Pets',
        component: () => import('@/views/owner/PetsView.vue'),
        meta: { title: '我的爱宠', requiresAuth: true, roles: ['OWNER'] }
      },
      {
        path: 'pets/:id',
        name: 'PetDetail',
        component: () => import('@/views/owner/PetDetailView.vue'),
        meta: { title: '宠物健康档案', requiresAuth: true, roles: ['OWNER', 'GROOMER', 'ADMIN'] }
      },
      {
        path: 'appointments',
        name: 'Appointments',
        component: () => import('@/views/owner/AppointmentsView.vue'),
        meta: { title: '预约订单', requiresAuth: true, roles: ['OWNER'] }
      },
      {
        path: 'appointments/:id',
        name: 'AppointmentDetail',
        component: () => import('@/views/owner/AppointmentDetailView.vue'),
        meta: { title: '预约详情', requiresAuth: true, roles: ['OWNER', 'GROOMER', 'ADMIN'] }
      },
      {
        path: 'reminders',
        name: 'Reminders',
        component: () => import('@/views/owner/RemindersView.vue'),
        meta: { title: '健康提醒中心', requiresAuth: true, roles: ['OWNER'] }
      },
      {
        path: 'profile',
        name: 'Profile',
        component: () => import('@/views/owner/ProfileView.vue'),
        meta: { title: '个人设置', requiresAuth: true, roles: ['OWNER', 'GROOMER', 'ADMIN'] }
      }
    ]
  },

  // Auth & Error standalone routes
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/auth/LoginView.vue'),
    meta: { title: '账号登录', guestOnly: true }
  },
  {
    path: '/register',
    name: 'Register',
    component: () => import('@/views/auth/RegisterView.vue'),
    meta: { title: '注册账号', guestOnly: true }
  },
  {
    path: '/403',
    name: 'Forbidden',
    component: () => import('@/views/auth/ForbiddenView.vue'),
    meta: { title: '无权访问' }
  },
  {
    path: '/404',
    name: 'NotFound',
    component: () => import('@/views/auth/NotFoundView.vue'),
    meta: { title: '页面不存在' }
  },

  // Phase 5 Groomer Workbench placeholder routes (RBAC active)
  {
    path: '/groomer/workbench',
    name: 'GroomerWorkbench',
    component: PhasePlaceholderView,
    meta: { title: '洗护师今日工作台', requiresAuth: true, roles: ['GROOMER'] }
  },
  {
    path: '/groomer/schedules',
    name: 'GroomerSchedules',
    component: PhasePlaceholderView,
    meta: { title: '我的排班日历', requiresAuth: true, roles: ['GROOMER'] }
  },
  {
    path: '/groomer/history',
    name: 'GroomerHistory',
    component: PhasePlaceholderView,
    meta: { title: '历史洗护服务记录', requiresAuth: true, roles: ['GROOMER'] }
  },

  // Phase 5 Admin Management placeholder routes (RBAC active)
  {
    path: '/admin/dashboard',
    name: 'AdminDashboard',
    component: PhasePlaceholderView,
    meta: { title: '门店经营看板', requiresAuth: true, roles: ['ADMIN'] }
  },
  {
    path: '/admin/services',
    name: 'AdminServices',
    component: PhasePlaceholderView,
    meta: { title: '服务与阶梯定价管理', requiresAuth: true, roles: ['ADMIN'] }
  },
  {
    path: '/admin/groomers',
    name: 'AdminGroomers',
    component: PhasePlaceholderView,
    meta: { title: '洗护师团队管理', requiresAuth: true, roles: ['ADMIN'] }
  },
  {
    path: '/admin/schedules',
    name: 'AdminSchedules',
    component: PhasePlaceholderView,
    meta: { title: '排班调度中心', requiresAuth: true, roles: ['ADMIN'] }
  },
  {
    path: '/admin/appointments',
    name: 'AdminAppointments',
    component: PhasePlaceholderView,
    meta: { title: '全店预约订单调度', requiresAuth: true, roles: ['ADMIN'] }
  },
  {
    path: '/admin/pets',
    name: 'AdminPets',
    component: PhasePlaceholderView,
    meta: { title: '全店宠物档案库', requiresAuth: true, roles: ['ADMIN'] }
  },
  {
    path: '/admin/checkups',
    name: 'AdminCheckups',
    component: PhasePlaceholderView,
    meta: { title: '初检异常健康跟进', requiresAuth: true, roles: ['ADMIN'] }
  },
  {
    path: '/admin/reminder-rules',
    name: 'AdminReminderRules',
    component: PhasePlaceholderView,
    meta: { title: '健康周期提醒规则', requiresAuth: true, roles: ['ADMIN'] }
  },
  {
    path: '/admin/reviews',
    name: 'AdminReviews',
    component: PhasePlaceholderView,
    meta: { title: '评价审核与回复', requiresAuth: true, roles: ['ADMIN'] }
  },
  {
    path: '/admin/content',
    name: 'AdminContent',
    component: PhasePlaceholderView,
    meta: { title: '轮播与公告管理', requiresAuth: true, roles: ['ADMIN'] }
  },
  {
    path: '/admin/users',
    name: 'AdminUsers',
    component: PhasePlaceholderView,
    meta: { title: '用户账号管理', requiresAuth: true, roles: ['ADMIN'] }
  },
  {
    path: '/admin/logs',
    name: 'AdminLogs',
    component: PhasePlaceholderView,
    meta: { title: '系统操作审计日志', requiresAuth: true, roles: ['ADMIN'] }
  },

  {
    path: '/:pathMatch(.*)*',
    redirect: '/404'
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior(_to, _from, savedPosition) {
    if (savedPosition) {
      return savedPosition
    }
    return { top: 0 }
  }
})

router.beforeEach(async (to) => {
  if (typeof document !== 'undefined') {
    document.title = to.meta.title
      ? `${to.meta.title} - 宠悦家 PetCare Studio`
      : '宠悦家 PetCare Studio'
  }

  const authStore = useAuthStore()

  if (authStore.accessToken && !authStore.user) {
    try {
      await authStore.fetchMe()
    } catch {
      authStore.clearSession()
    }
  }

  if ((to.path === '/login' || to.path === '/register' || to.meta.guestOnly) && authStore.isLoggedIn) {
    return authStore.homeRoute
  }

  if (to.meta.requiresAuth && !authStore.isLoggedIn) {
    return {
      path: '/login',
      query: { redirect: to.fullPath }
    }
  }

  if (to.meta.roles && to.meta.roles.length > 0) {
    if (!authStore.role || !to.meta.roles.includes(authStore.role)) {
      return '/403'
    }
  }

  return true
})

export default router
