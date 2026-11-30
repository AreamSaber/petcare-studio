<script setup lang="ts">
import { useRouter } from 'vue-router'
import { ArrowLeft, Home, PawPrint, Sparkles } from 'lucide-vue-next'

const router = useRouter()
</script>

<template>
  <div class="min-h-screen bg-canvas flex items-center justify-center px-4 py-10 sm:px-6">
    <div class="w-full max-w-lg">
      <div class="bg-white rounded-2xl border border-borderWarm shadow-soft p-7 sm:p-10 text-center">
        <div
          class="w-16 h-16 rounded-2xl bg-brand-surface text-brand flex items-center justify-center mx-auto mb-5"
        >
          <PawPrint class="w-8 h-8" />
        </div>

        <div class="text-5xl font-extrabold tracking-tight text-brand tabular-nums leading-none mb-3">
          404
        </div>

        <h1 class="text-xl sm:text-2xl font-bold text-[#1F2937] m-0 mb-2">
          哎呀，这个页面暂时走丢了
        </h1>

        <p class="text-sm text-[#6B7280] leading-relaxed m-0 max-w-md mx-auto">
          您访问的链接可能已失效、服务已下架或地址输入有误。不妨回到宠悦家首页，继续为毛孩子挑选心仪的洗护服务吧。
        </p>

        <div class="mt-7 flex flex-wrap items-center justify-center gap-3">
          <n-button type="primary" size="medium" @click="router.push('/home')">
            <template #icon>
              <Home class="w-4 h-4" />
            </template>
            返回门店首页
          </n-button>

          <n-button secondary size="medium" @click="router.push('/services')">
            <template #icon>
              <Sparkles class="w-4 h-4" />
            </template>
            浏览洗护服务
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
