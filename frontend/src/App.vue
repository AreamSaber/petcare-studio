<script setup lang="ts">
import { onMounted, ref } from 'vue'
import axios from 'axios'
import { zhCN, dateZhCN } from 'naive-ui'
import { HeartPulse, RefreshCw, ShieldCheck, Sparkles } from 'lucide-vue-next'
import { petCareThemeOverrides } from './theme/themeOverrides'

interface HealthPayload {
  service: string
  architecture: string
  status: string
  database: string
  tableCount: number
}

interface ApiResult<T> {
  code: number
  message: string
  data: T
  timestamp: string
}

const loading = ref(false)
const health = ref<HealthPayload | null>(null)
const timestamp = ref<string>('')
const errorMsg = ref<string>('')

async function checkHealth() {
  loading.value = true
  errorMsg.value = ''
  try {
    const res = await axios.get<ApiResult<HealthPayload>>('/api/v1/health')
    if (res.data.code === 0) {
      health.value = res.data.data
      timestamp.value = res.data.timestamp
    } else {
      errorMsg.value = res.data.message || '后端探活返回异常状态'
    }
  } catch (err) {
    errorMsg.value = err instanceof Error ? err.message : '无法连接后端服务'
    health.value = null
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  checkHealth()
})
</script>

<template>
  <n-config-provider
    :locale="zhCN"
    :date-locale="dateZhCN"
    :theme-overrides="petCareThemeOverrides"
  >
    <div class="min-h-screen bg-canvas flex items-center justify-center p-6">
      <div class="w-full max-w-2xl">
        <n-card class="shadow-soft border border-borderWarm">
          <div class="flex items-start justify-between gap-4 mb-6">
            <div>
              <div class="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-brand-surface text-brand text-xs font-semibold mb-3">
                <Sparkles class="w-3.5 h-3.5" />
                <span>Phase 1 · 基础设施与原生 Docker 骨架就绪</span>
              </div>
              <h1 class="text-2xl font-bold text-[#1F2937] m-0">
                宠悦家 PetCare Studio
              </h1>
              <p class="text-sm text-[#4B5563] mt-1 mb-0">
                基于 SSM（Spring Boot 3 + MyBatis-Plus）与 Vue 3 + Naive UI 的宠物洗护预约与健康档案管理系统
              </p>
            </div>
            <n-button type="primary" :loading="loading" @click="checkHealth">
              <template #icon>
                <RefreshCw class="w-4 h-4" />
              </template>
              重新探活
            </n-button>
          </div>

          <n-alert
            v-if="errorMsg"
            type="error"
            title="后端服务暂不可达"
            class="mb-4"
          >
            {{ errorMsg }}
          </n-alert>

          <div
            v-if="health"
            class="grid grid-cols-1 sm:grid-cols-3 gap-4 mb-5"
          >
            <div class="rounded-xl bg-brand-surface/60 border border-borderWarm p-4">
              <div class="flex items-center gap-2 text-xs text-[#4B5563] mb-1">
                <ShieldCheck class="w-4 h-4 text-brand" />
                <span>服务状态</span>
              </div>
              <div class="text-lg font-bold text-brand">{{ health.status }}</div>
            </div>
            <div class="rounded-xl bg-apricot-surface/70 border border-borderWarm p-4">
              <div class="flex items-center gap-2 text-xs text-[#4B5563] mb-1">
                <HeartPulse class="w-4 h-4 text-apricot" />
                <span>MySQL 8.0 数据库</span>
              </div>
              <div class="text-lg font-bold text-[#1F2937]">{{ health.database }}</div>
            </div>
            <div class="rounded-xl bg-[#F9FAFB] border border-borderWarm p-4">
              <div class="text-xs text-[#4B5563] mb-1">核心数据表数</div>
              <div class="text-lg font-bold text-[#1F2937] tabular-nums">{{ health.tableCount }} 张</div>
            </div>
          </div>

          <div
            v-if="health"
            class="text-xs text-[#9CA3AF] flex flex-wrap items-center justify-between gap-2 pt-3 border-t border-borderWarm"
          >
            <span>架构：{{ health.architecture }}</span>
            <span class="tabular-nums">探活时间：{{ timestamp }}</span>
          </div>
        </n-card>
      </div>
    </div>
  </n-config-provider>
</template>
