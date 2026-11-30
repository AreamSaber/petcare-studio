<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useMessage, type FormInst, type FormItemRule, type FormRules } from 'naive-ui'
import {
  ArrowLeft,
  BellRing,
  CheckCircle2,
  Home,
  Lock,
  PawPrint,
  Phone,
  ShieldCheck,
  Smile,
  Sparkles,
  User
} from 'lucide-vue-next'
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const message = useMessage()
const authStore = useAuthStore()

const formRef = ref<FormInst | null>(null)
const submitting = ref(false)

const USERNAME_REGEX = /^[a-zA-Z0-9_]{4,20}$/
const PHONE_REGEX = /^1[3-9]\d{9}$/
const PASSWORD_REGEX = /^(?=.*[A-Za-z])(?=.*\d).{8,20}$/

const formModel = reactive({
  username: '',
  phone: '',
  nickname: '',
  password: '',
  confirmPassword: ''
})

function validateConfirmPassword(_rule: FormItemRule, value: string): boolean | Error {
  if (!value) {
    return new Error('请再次输入登录密码')
  }
  if (value !== formModel.password) {
    return new Error('两次输入的密码不一致')
  }
  return true
}

const rules: FormRules = {
  username: [
    {
      required: true,
      message: '请输入登录用户名',
      trigger: ['blur', 'input']
    },
    {
      pattern: USERNAME_REGEX,
      message: '用户名需为 4~20 位字母、数字或下划线',
      trigger: ['blur', 'input']
    }
  ],
  phone: [
    {
      required: true,
      message: '请输入 11 位手机号码',
      trigger: ['blur', 'input']
    },
    {
      pattern: PHONE_REGEX,
      message: '请输入正确的 11 位中国大陆手机号',
      trigger: ['blur', 'input']
    }
  ],
  nickname: [
    {
      required: true,
      message: '请输入您的昵称',
      trigger: ['blur', 'input']
    },
    {
      min: 1,
      max: 30,
      message: '昵称长度需在 1~30 个字符之间',
      trigger: ['blur', 'input']
    }
  ],
  password: [
    {
      required: true,
      message: '请设置登录密码',
      trigger: ['blur', 'input']
    },
    {
      pattern: PASSWORD_REGEX,
      message: '密码需为 8~20 位，且同时包含字母和数字',
      trigger: ['blur', 'input']
    }
  ],
  confirmPassword: [
    {
      key: 'confirmPassword',
      required: true,
      validator: validateConfirmPassword,
      trigger: ['blur', 'input']
    }
  ]
}

const ownerPerks = [
  {
    icon: Sparkles,
    title: '透明阶梯价预约',
    desc: '建档后按爱宠体型与毛长实时报价，可选心仪洗护师与精确时段'
  },
  {
    icon: ShieldCheck,
    title: '专属洗护禁忌守护',
    desc: '高危过敏、吹风应激、皮肤敏感等标签前置同步洗护师强制核对'
  },
  {
    icon: BellRing,
    title: '疫苗与驱虫到期提醒',
    desc: '结合标准周期模板自动推算下次日期，不错过每一次健康防护'
  }
]

function handlePasswordInput(): void {
  if (formModel.confirmPassword) {
    formRef.value?.validate(undefined, (rule) => rule.key === 'confirmPassword').catch(() => {
      // Inline validation message handles feedback
    })
  }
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
    await authStore.register({
      username: formModel.username.trim(),
      phone: formModel.phone.trim(),
      nickname: formModel.nickname.trim(),
      password: formModel.password
    })
    message.success('注册成功，欢迎加入宠悦家！')
    await router.replace('/home')
  } catch {
    // Error toast is already presented by Axios interceptor
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="min-h-screen bg-canvas flex flex-col justify-center px-4 py-8 sm:px-6 lg:px-8">
    <div class="w-full max-w-[980px] mx-auto">
      <!-- Top Bar -->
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
        <!-- Left Brand Panel -->
        <div
          class="lg:col-span-5 relative overflow-hidden p-6 sm:p-8 lg:p-9 text-white flex flex-col justify-between bg-gradient-to-br from-[#2A9D8F] via-[#228579] to-[#1A6B61]"
        >
          <div
            class="pointer-events-none absolute -top-10 -right-10 w-40 h-40 rounded-full bg-[#F4A261]/25"
          />
          <div
            class="pointer-events-none absolute -bottom-14 -left-14 w-48 h-48 rounded-full bg-white/10"
          />

          <div class="relative z-10">
            <div
              class="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-white/15 backdrop-blur-sm text-xs font-medium text-white/95 mb-5"
            >
              <PawPrint class="w-3.5 h-3.5 text-[#FDE4C8]" />
              <span>免费创建宠物主档案</span>
            </div>

            <h1 class="text-2xl sm:text-[26px] font-bold leading-snug tracking-tight m-0 mb-3">
              为毛孩子开启温柔专业的护理旅程
            </h1>
            <p class="text-sm text-white/85 leading-relaxed m-0 mb-6">
              注册后即可维护多只爱宠护照，畅享在线选时段预约与全周期健康档案服务。
            </p>

            <div class="space-y-4">
              <div
                v-for="perk in ownerPerks"
                :key="perk.title"
                class="flex items-start gap-3 p-3 rounded-xl bg-white/10 border border-white/15"
              >
                <div
                  class="w-9 h-9 rounded-xl bg-white/15 flex items-center justify-center shrink-0 mt-0.5"
                >
                  <component :is="perk.icon" class="w-4 h-4 text-[#FDE4C8]" />
                </div>
                <div class="min-w-0">
                  <div class="text-sm font-semibold text-white">{{ perk.title }}</div>
                  <p class="text-xs text-white/80 leading-relaxed m-0 mt-1">{{ perk.desc }}</p>
                </div>
              </div>
            </div>
          </div>

          <div class="relative z-10 mt-7 pt-5 border-t border-white/15 text-xs text-white/80">
            注：洗护师与门店管理员账号由门店后台统一分配，宠物主可直接自助注册。
          </div>
        </div>

        <!-- Right Register Form -->
        <div class="lg:col-span-7 p-6 sm:p-8 lg:p-10 flex flex-col justify-center">
          <div class="mb-5">
            <h2 class="text-2xl font-bold text-[#1F2937] m-0">注册宠物主账号</h2>
            <p class="text-sm text-[#6B7280] m-0 mt-1.5">
              填写基础信息，注册完成后将自动登录并跳转门店首页
            </p>
          </div>

          <n-form
            ref="formRef"
            :model="formModel"
            :rules="rules"
            label-placement="top"
            size="medium"
            @submit.prevent="handleSubmit"
          >
            <div class="grid grid-cols-1 sm:grid-cols-2 gap-x-4">
              <n-form-item label="用户名" path="username">
                <n-input
                  v-model:value="formModel.username"
                  placeholder="4~20位字母/数字/下划线"
                  clearable
                  :input-props="{ autocomplete: 'username' }"
                >
                  <template #prefix>
                    <User class="w-4 h-4 text-[#9CA3AF]" />
                  </template>
                </n-input>
              </n-form-item>

              <n-form-item label="手机号" path="phone">
                <n-input
                  v-model:value="formModel.phone"
                  placeholder="11位中国大陆手机号"
                  :maxlength="11"
                  clearable
                  :input-props="{ autocomplete: 'tel' }"
                >
                  <template #prefix>
                    <Phone class="w-4 h-4 text-[#9CA3AF]" />
                  </template>
                </n-input>
              </n-form-item>
            </div>

            <n-form-item label="个人昵称" path="nickname">
              <n-input
                v-model:value="formModel.nickname"
                placeholder="例如：苏小萌、可乐麻麻"
                :maxlength="30"
                clearable
              >
                <template #prefix>
                  <Smile class="w-4 h-4 text-[#9CA3AF]" />
                </template>
              </n-input>
            </n-form-item>

            <div class="grid grid-cols-1 sm:grid-cols-2 gap-x-4">
              <n-form-item label="登录密码" path="password">
                <n-input
                  v-model:value="formModel.password"
                  type="password"
                  show-password-on="click"
                  placeholder="8~20位，须含字母和数字"
                  :input-props="{ autocomplete: 'new-password' }"
                  @input="handlePasswordInput"
                >
                  <template #prefix>
                    <Lock class="w-4 h-4 text-[#9CA3AF]" />
                  </template>
                </n-input>
              </n-form-item>

              <n-form-item label="确认密码" path="confirmPassword">
                <n-input
                  v-model:value="formModel.confirmPassword"
                  type="password"
                  show-password-on="click"
                  placeholder="请再次输入密码"
                  :input-props="{ autocomplete: 'new-password' }"
                >
                  <template #prefix>
                    <CheckCircle2 class="w-4 h-4 text-[#9CA3AF]" />
                  </template>
                </n-input>
              </n-form-item>
            </div>

            <div class="mt-3">
              <n-button
                type="primary"
                size="large"
                block
                :loading="submitting"
                attr-type="submit"
              >
                完成注册并进入宠悦家
              </n-button>
            </div>
          </n-form>

          <div class="mt-6 pt-5 border-t border-borderWarm flex flex-wrap items-center justify-between gap-2 text-sm">
            <span class="text-[#6B7280]">已有宠悦家账号？</span>
            <router-link
              to="/login"
              class="font-semibold text-brand hover:text-brand-hover transition-colors inline-flex items-center gap-1"
            >
              <ArrowLeft class="w-3.5 h-3.5" />
              <span>返回账号登录</span>
            </router-link>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>
