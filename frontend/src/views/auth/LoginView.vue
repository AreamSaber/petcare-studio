<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useMessage, type FormInst, type FormRules } from 'naive-ui'
import {
  ArrowRight,
  CalendarClock,
  HeartPulse,
  Home,
  Lock,
  PawPrint,
  ShieldCheck,
  Sparkles,
  User
} from 'lucide-vue-next'
import { useAuthStore } from '@/stores/auth'

const route = useRoute()
const router = useRouter()
const message = useMessage()
const authStore = useAuthStore()

const formRef = ref<FormInst | null>(null)
const submitting = ref(false)

const formModel = reactive({
  account: '',
  password: ''
})

const rules: FormRules = {
  account: [
    {
      required: true,
      message: '请输入用户名或手机号',
      trigger: ['blur', 'input']
    }
  ],
  password: [
    {
      required: true,
      message: '请输入登录密码',
      trigger: ['blur', 'input']
    },
    {
      min: 6,
      max: 32,
      message: '密码长度需在 6~32 位之间',
      trigger: ['blur']
    }
  ]
}

interface DemoAccount {
  label: string
  roleText: string
  account: string
  password: string
  accentClass: string
}

const demoAccounts: DemoAccount[] = [
  {
    label: '宠物主',
    roleText: 'owner_su',
    account: 'owner_su',
    password: 'PetCare@2026',
    accentClass: 'bg-brand-surface text-brand border-brand/25 hover:border-brand'
  },
  {
    label: '洗护师',
    roleText: 'groomer_lin',
    account: 'groomer_lin',
    password: 'PetCare@2026',
    accentClass: 'bg-[#EFF6FF] text-[#2563EB] border-[#BFDBFE] hover:border-[#3B82F6]'
  },
  {
    label: '管理员',
    roleText: 'admin',
    account: 'admin',
    password: 'PetCare@2026',
    accentClass: 'bg-apricot-surface text-[#C26525] border-[#F6D3B3] hover:border-apricot'
  }
]

const highlights = [
  {
    icon: CalendarClock,
    title: '在线阶梯精准预约',
    desc: '按物种 × 体型 × 毛长自动核算费用与时长，30 分钟时间槽防冲突锁定'
  },
  {
    icon: ShieldCheck,
    title: '洗护前安全初检联动',
    desc: '高危禁忌强制逐项核对，皮肤、耳道、毛发与应激状态留档预警'
  },
  {
    icon: HeartPulse,
    title: '全生命周期健康档案',
    desc: '疫苗驱虫智能到期提醒、体重成长曲线与门店初检记录一站沉淀'
  }
]

function fillDemoAccount(demo: DemoAccount): void {
  formModel.account = demo.account
  formModel.password = demo.password
  formRef.value?.restoreValidation()
  message.info(`已填充${demo.label}演示账号：${demo.account}`)
}

function resolvePostLoginTarget(): string {
  const rawRedirect = route.query.redirect
  if (typeof rawRedirect === 'string' && rawRedirect.startsWith('/') && !rawRedirect.startsWith('//')) {
    const resolved = router.resolve(rawRedirect)
    const isBlockedTarget =
      resolved.path === '/login' ||
      resolved.path === '/register' ||
      resolved.path === '/403' ||
      resolved.path === '/404'
    if (resolved.matched.length > 0 && !isBlockedTarget) {
      const roleAllowed = resolved.matched.every((record) => {
        const roles = record.meta?.roles
        if (!roles || roles.length === 0) return true
        return authStore.role !== null && roles.includes(authStore.role)
      })
      if (roleAllowed) {
        return rawRedirect
      }
    }
  }
  return authStore.homeRoute
}

async function handleSubmit(): Promise<void> {
  if (!formRef.value || submitting.value) return
  submitting.value = true
  try {
    await formRef.value.validate()
  } catch {
    submitting.value = false
    return
  }

  try {
    const res = await authStore.login({
      account: formModel.account.trim(),
      password: formModel.password
    })
    message.success(`欢迎回来，${res.user.nickname}`)
    await router.replace(resolvePostLoginTarget())
  } catch {
    // Error toast is already presented by the Axios response interceptor
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="min-h-screen bg-canvas flex flex-col justify-center px-4 py-8 sm:px-6 lg:px-8">
    <div class="w-full max-w-[980px] mx-auto">
      <!-- Top quick return bar -->
      <div class="flex items-center justify-between mb-5">
        <router-link to="/home" class="inline-flex items-center gap-2.5 group">
          <div
            class="w-9 h-9 rounded-xl bg-brand text-white flex items-center justify-center shadow-sm group-hover:bg-brand-hover transition-colors"
          >
            <PawPrint class="w-5 h-5" />
          </div>
          <div class="leading-tight">
            <div class="text-base font-bold text-[#1F2937]">宠悦家</div>
            <div class="text-[11px] text-[#6B7280] font-medium">PetCare Studio</div>
          </div>
        </router-link>

        <router-link
          to="/home"
          class="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full text-xs font-medium text-[#4B5563] bg-white border border-borderWarm hover:text-brand hover:border-brand/40 transition-colors"
        >
          <Home class="w-3.5 h-3.5" />
          <span>返回门店首页</span>
        </router-link>
      </div>

      <!-- 2-Column Split Card -->
      <div
        class="bg-white rounded-2xl border border-borderWarm shadow-soft overflow-hidden grid grid-cols-1 lg:grid-cols-12"
      >
        <!-- Left Brand Highlights Panel -->
        <div
          class="lg:col-span-5 relative overflow-hidden p-6 sm:p-8 lg:p-9 text-white flex flex-col justify-between bg-gradient-to-br from-[#2A9D8F] via-[#23897D] to-[#1A6D63]"
        >
          <!-- Subtle decorative ambient circles -->
          <div
            class="pointer-events-none absolute -top-12 -right-12 w-44 h-44 rounded-full bg-white/10"
          />
          <div
            class="pointer-events-none absolute -bottom-16 -left-10 w-52 h-52 rounded-full bg-[#F4A261]/20"
          />

          <div class="relative z-10">
            <div
              class="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-white/15 backdrop-blur-sm text-xs font-medium text-white/95 mb-5"
            >
              <Sparkles class="w-3.5 h-3.5 text-[#FDE4C8]" />
              <span>温暖疗愈 · 专业宠物洗护与健康守护</span>
            </div>

            <h1 class="text-2xl sm:text-[26px] font-bold leading-snug tracking-tight m-0 mb-3">
              让每一次洗护，都成为安心的健康体检
            </h1>
            <p class="text-sm text-white/85 leading-relaxed m-0 mb-6">
              统一入口登录：宠物主、洗护师与门店管理员将自动跳转至专属工作空间。
            </p>

            <div class="space-y-4">
              <div
                v-for="item in highlights"
                :key="item.title"
                class="flex items-start gap-3 p-3 rounded-xl bg-white/10 border border-white/15 backdrop-blur-[2px]"
              >
                <div
                  class="w-9 h-9 rounded-xl bg-white/15 flex items-center justify-center shrink-0 mt-0.5"
                >
                  <component :is="item.icon" class="w-4 h-4 text-[#FDE4C8]" />
                </div>
                <div class="min-w-0">
                  <div class="text-sm font-semibold text-white leading-snug">
                    {{ item.title }}
                  </div>
                  <p class="text-xs text-white/80 leading-relaxed m-0 mt-1">
                    {{ item.desc }}
                  </p>
                </div>
              </div>
            </div>
          </div>

          <div class="relative z-10 mt-7 pt-5 border-t border-white/15 flex items-center justify-between text-xs text-white/80">
            <span>营业时间 09:00 – 20:00</span>
            <span class="font-medium text-[#FDE4C8]">单店精细化履约</span>
          </div>
        </div>

        <!-- Right Login Form Panel -->
        <div class="lg:col-span-7 p-6 sm:p-8 lg:p-10 flex flex-col justify-center">
          <div class="mb-6">
            <h2 class="text-2xl font-bold text-[#1F2937] m-0">账号登录</h2>
            <p class="text-sm text-[#6B7280] m-0 mt-1.5">
              支持用户名或 11 位手机号登录，系统将根据您的角色自动引导进入对应端
            </p>
          </div>

          <n-form
            ref="formRef"
            :model="formModel"
            :rules="rules"
            label-placement="top"
            size="large"
            @submit.prevent="handleSubmit"
          >
            <n-form-item label="用户名 / 手机号" path="account">
              <n-input
                v-model:value="formModel.account"
                placeholder="请输入用户名或手机号（如 owner_su）"
                clearable
                :input-props="{ autocomplete: 'username' }"
              >
                <template #prefix>
                  <User class="w-4 h-4 text-[#9CA3AF]" />
                </template>
              </n-input>
            </n-form-item>

            <n-form-item label="登录密码" path="password">
              <n-input
                v-model:value="formModel.password"
                type="password"
                show-password-on="click"
                placeholder="请输入 8~20 位登录密码"
                :input-props="{ autocomplete: 'current-password' }"
              >
                <template #prefix>
                  <Lock class="w-4 h-4 text-[#9CA3AF]" />
                </template>
              </n-input>
            </n-form-item>

            <div class="mt-2">
              <n-button
                type="primary"
                size="large"
                block
                icon-placement="right"
                :loading="submitting"
                attr-type="submit"
              >
                <span>立即登录</span>
                <template #icon>
                  <ArrowRight class="w-4 h-4" />
                </template>
              </n-button>
            </div>
          </n-form>

          <!-- Demo Quick-Fill Pills -->
          <div class="mt-6 p-4 rounded-xl bg-[#FAF9F6] border border-borderWarm">
            <div class="flex flex-wrap items-center justify-between gap-2 mb-2.5">
              <span class="text-xs font-semibold text-[#374151]">
                演示账号一键填充
              </span>
              <span class="text-[11px] text-[#6B7280] tabular-nums">
                默认密码：<code class="px-1.5 py-0.5 rounded bg-white border border-borderWarm text-[#374151]">PetCare@2026</code>
              </span>
            </div>
            <div class="grid grid-cols-1 sm:grid-cols-3 gap-2">
              <button
                v-for="demo in demoAccounts"
                :key="demo.account"
                type="button"
                class="w-full px-3 py-2 rounded-xl text-xs font-medium border transition-all cursor-pointer inline-flex items-center justify-center gap-1.5"
                :class="demo.accentClass"
                @click="fillDemoAccount(demo)"
              >
                <span>{{ demo.label }}</span>
                <span class="opacity-80 font-mono text-[11px]">{{ demo.roleText }}</span>
              </button>
            </div>
          </div>

          <div class="mt-6 pt-5 border-t border-borderWarm flex flex-wrap items-center justify-between gap-2 text-sm">
            <span class="text-[#6B7280]">还没有宠悦家宠物主账号？</span>
            <router-link
              to="/register"
              class="font-semibold text-brand hover:text-brand-hover transition-colors inline-flex items-center gap-1"
            >
              <span>免费注册新账号</span>
              <ArrowRight class="w-3.5 h-3.5" />
            </router-link>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>
