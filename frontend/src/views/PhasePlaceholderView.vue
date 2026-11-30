<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowLeft, Compass, LogOut, ShieldCheck, User as UserIcon } from 'lucide-vue-next'
import { useAuthStore } from '@/stores/auth'
import { USER_ROLE_LABELS, USER_ROLE_TAG_TYPES, getEnumLabel, getEnumTagType } from '@/types/enums'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

const pageTitle = computed<string>(() => route.meta.title || '工作台模块')
const isAdminRoute = computed<boolean>(() => route.path.startsWith('/admin'))

function handleLogout(): void {
  authStore.logout()
  router.push('/login')
}
</script>

<template>
  <div class="min-h-screen bg-canvas flex items-center justify-center p-4 sm:p-6">
    <div class="w-full max-w-xl">
      <n-card class="shadow-soft border border-borderWarm">
        <div class="flex flex-col items-center text-center py-4">
          <div
            class="w-14 h-14 rounded-2xl flex items-center justify-center mb-4"
            :class="isAdminRoute ? 'bg-apricot-surface text-[#C26525]' : 'bg-brand-surface text-brand'"
          >
            <Compass class="w-7 h-7" />
          </div>

          <div class="flex items-center gap-2 mb-2">
            <n-tag
              v-if="authStore.role"
              :type="getEnumTagType(USER_ROLE_TAG_TYPES, authStore.role)"
              size="small"
              round
              :bordered="false"
            >
              <template #icon>
                <ShieldCheck class="w-3.5 h-3.5" />
              </template>
              已通过 {{ getEnumLabel(USER_ROLE_LABELS, authStore.role) }} 角色鉴权
            </n-tag>
            <n-tag size="small" round :bordered="false" type="default">
              Phase 5 交付模块
            </n-tag>
          </div>

          <h1 class="text-xl font-bold text-[#1F2937] mt-1 mb-2">
            {{ pageTitle }}
          </h1>
          <p class="text-sm text-[#6B7280] leading-relaxed max-w-md m-0">
            当前路由 <code class="px-1.5 py-0.5 rounded bg-[#F3EFEA] text-[#374151] text-xs">{{ route.path }}</code>
            已完成 RBAC 路由守卫保护。洗护师工作台与门店管理后台界面将在 Phase 5 完整上线。
          </p>

          <div class="flex flex-wrap items-center justify-center gap-3 mt-6">
            <n-button type="primary" @click="router.push('/home')">
              <template #icon>
                <ArrowLeft class="w-4 h-4" />
              </template>
              返回 C 端首页
            </n-button>
            <n-button secondary @click="router.push('/profile')">
              <template #icon>
                <UserIcon class="w-4 h-4" />
              </template>
              个人资料设置
            </n-button>
            <n-button quaternary type="error" @click="handleLogout">
              <template #icon>
                <LogOut class="w-4 h-4" />
              </template>
              退出登录
            </n-button>
          </div>
        </div>
      </n-card>
    </div>
  </div>
</template>
