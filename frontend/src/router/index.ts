import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import OwnerLayout from '@/layouts/OwnerLayout.vue'
import WorkspaceLayout from '@/layouts/WorkspaceLayout.vue'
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

  // Groomer Workbench routes (WorkspaceLayout)
  {
    path: '/groomer',
    component: WorkspaceLayout,
    redirect: '/groomer/workbench',
    meta: { requiresAuth: true, roles: ['GROOMER'] },
    children: [
      {
        path: 'workbench',
        name: 'GroomerWorkbench',
        component: () => import('@/views/groomer/WorkbenchView.vue'),
        meta: { title: '今日工作台', requiresAuth: true, roles: ['GROOMER'] }
      },
      {
        path: 'schedules',
        name: 'GroomerSchedules',
        component: () => import('@/views/groomer/SchedulesView.vue'),
        meta: { title: '我的排班', requiresAuth: true, roles: ['GROOMER'] }
      },
      {
        path: 'history',
        name: 'GroomerHistory',
        component: () => import('@/views/groomer/HistoryView.vue'),
        meta: { title: '历史服务记录', requiresAuth: true, roles: ['GROOMER'] }
      }
    ]
  },

  // Admin Management routes (WorkspaceLayout)
  {
    path: '/admin',
    component: WorkspaceLayout,
    redirect: '/admin/dashboard',
    meta: { requiresAuth: true, roles: ['ADMIN'] },
    children: [
      {
        path: 'dashboard',
        name: 'AdminDashboard',
        component: () => import('@/views/admin/DashboardView.vue'),
        meta: { title: '经营健康看板', requiresAuth: true, roles: ['ADMIN'] }
      },
      {
        path: 'services',
        name: 'AdminServices',
        component: () => import('@/views/admin/ServicesView.vue'),
        meta: { title: '服务与定价', requiresAuth: true, roles: ['ADMIN'] }
      },
      {
        path: 'groomers',
        name: 'AdminGroomers',
        component: () => import('@/views/admin/GroomersView.vue'),
        meta: { title: '洗护师管理', requiresAuth: true, roles: ['ADMIN'] }
      },
      {
        path: 'schedules',
        name: 'AdminSchedules',
        component: () => import('@/views/admin/SchedulesView.vue'),
        meta: { title: '排班库存', requiresAuth: true, roles: ['ADMIN'] }
      },
      {
        path: 'appointments',
        name: 'AdminAppointments',
        component: () => import('@/views/admin/AppointmentsView.vue'),
        meta: { title: '预约调度', requiresAuth: true, roles: ['ADMIN'] }
      },
      {
        path: 'pets',
        name: 'AdminPets',
        component: () => import('@/views/admin/PetsView.vue'),
        meta: { title: '宠物档案', requiresAuth: true, roles: ['ADMIN'] }
      },
      {
        path: 'checkups',
        name: 'AdminCheckups',
        component: () => import('@/views/admin/CheckupsView.vue'),
        meta: { title: '初检异常台账', requiresAuth: true, roles: ['ADMIN'] }
      },
      {
        path: 'reminder-rules',
        name: 'AdminReminderRules',
        component: () => import('@/views/admin/ReminderRulesView.vue'),
        meta: { title: '提醒周期模板', requiresAuth: true, roles: ['ADMIN'] }
      },
      {
        path: 'reviews',
        name: 'AdminReviews',
        component: () => import('@/views/admin/ReviewsView.vue'),
        meta: { title: '评价管理', requiresAuth: true, roles: ['ADMIN'] }
      },
      {
        path: 'content',
        name: 'AdminContent',
        component: () => import('@/views/admin/ContentView.vue'),
        meta: { title: '轮播与公告', requiresAuth: true, roles: ['ADMIN'] }
      },
      {
        path: 'users',
        name: 'AdminUsers',
        component: () => import('@/views/admin/UsersView.vue'),
        meta: { title: '用户管理', requiresAuth: true, roles: ['ADMIN'] }
      },
      {
        path: 'logs',
        name: 'AdminLogs',
        component: () => import('@/views/admin/OperationLogsView.vue'),
        meta: { title: '操作日志', requiresAuth: true, roles: ['ADMIN'] }
      }
    ]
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
