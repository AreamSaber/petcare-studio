<script setup lang="ts">
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { ArrowLeft, Compass, Home, LogIn, ShieldAlert } from 'lucide-vue-next'
import { useAuthStore } from '@/stores/auth'
import { USER_ROLE_LABELS, USER_ROLE_TAG_TYPES, getEnumLabel, getEnumTagType } from '@/types/enums'

const router = useRouter()
const authStore = useAuthStore()

const primaryTargetLabel = computed<string>(() => {
  if (authStore.role === 'GROOMER') return '返回洗护师工作台'
  if (authStore.role === 'ADMIN') return '返回门店管理后台'
  return '返回门店首页'
})

const showSeparateHomeButton = computed<boolean>(() => authStore.homeRoute !== '/home')
</script>

<template>
  <div class="min-h-screen bg-canvas flex items-center justify-center px-4 py-10 sm:px-6">
    <div class="w-full max-w-lg">
      <div class="bg-white rounded-2xl border border-borderWarm shadow-soft p-7 sm:p-10 text-center">
        <div
          class="w-16 h-16 rounded-2xl bg-apricot-surface text-[#E76F51] flex items-center justify-center mx-auto mb-5"
        >
          <ShieldAlert class="w-8 h-8" />
        </div>

        <div class="text-5xl font-extrabold tracking-tight text-[#E76F51] tabular-nums leading-none mb-3">
          403
        </div>

        <h1 class="text-xl sm:text-2xl font-bold text-[#1F2937] m-0 mb-2">
          当前账号暂无访问权限
        </h1>

        <p class="text-sm text-[#6B7280] leading-relaxed m-0 max-w-md mx-auto">
          您尝试访问的页面属于受保护的角色专属空间。为保障宠物隐私与门店运营安全，系统已自动拦截该访问请求。
        </p>

        <div
          v-if="authStore.isLoggedIn && authStore.user"
          class="mt-5 inline-flex flex-wrap items-center justify-center gap-2 px-3.5 py-2 rounded-xl bg-[#FAF9F6] border border-borderWarm text-xs text-[#4B5563]"
        >
          <span>当前登录：{{ authStore.user.nickname }}</span>
          <n-tag
            :type="getEnumTagType(USER_ROLE_TAG_TYPES, authStore.role)"
            size="small"
            round
            :bordered="false"
          >
            {{ getEnumLabel(USER_ROLE_LABELS, authStore.role) }}
          </n-tag>
        </div>

        <div class="mt-7 flex flex-wrap items-center justify-center gap-3">
          <n-button type="primary" size="medium" @click="router.push(authStore.homeRoute)">
            <template #icon>
              <Compass class="w-4 h-4" />
            </template>
            {{ primaryTargetLabel }}
          </n-button>

          <n-button
            v-if="showSeparateHomeButton"
            secondary
            size="medium"
            @click="router.push('/home')"
          >
            <template #icon>
              <Home class="w-4 h-4" />
            </template>
            返回 C 端首页
          </n-button>

          <n-button
            v-if="!authStore.isLoggedIn"
            secondary
            size="medium"
            @click="router.push('/login')"
          >
            <template #icon>
              <LogIn class="w-4 h-4" />
            </template>
            去登录
          </n-button>

          <n-button quaternary size="medium" @click="router.back()">
            <template #icon>
              <ArrowLeft class="w-4 h-4" />
            </template>
            返回上一页
          </n-button>
        </div>
      </div>
    </div>
  </div>
</template>
