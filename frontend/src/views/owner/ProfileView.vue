<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useMessage, type FormInst, type FormItemRule, type FormRules } from 'naive-ui'
import {
  Award,
  CheckCircle2,
  Clock,
  KeyRound,
  Lock,
  Phone,
  Save,
  ShieldCheck,
  Smile,
  Star,
  User as UserIcon
} from 'lucide-vue-next'
import { changePasswordApi, updateMeApi } from '@/api/auth'
import { useAuthStore } from '@/stores/auth'
import ImageUploader from '@/components/ImageUploader.vue'
import {
  APPLICABLE_SPECIES_LABELS,
  USER_ROLE_LABELS,
  USER_ROLE_TAG_TYPES,
  getEnumLabel,
  getEnumTagType
} from '@/types/enums'

const message = useMessage()
const authStore = useAuthStore()

const PASSWORD_REGEX = /^(?=.*[A-Za-z])(?=.*\d).{8,20}$/

const profileFormRef = ref<FormInst | null>(null)
const passwordFormRef = ref<FormInst | null>(null)
const savingProfile = ref(false)
const changingPassword = ref(false)

const profileForm = reactive({
  nickname: ''
})
const avatarList = ref<string[]>([])

const passwordForm = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
})

const userInitial = computed<string>(() => {
  const name = authStore.user?.nickname || authStore.user?.username || '宠'
  return name.slice(0, 1).toUpperCase()
})

function syncProfileFormFromStore(): void {
  const user = authStore.user
  if (!user) return
  profileForm.nickname = user.nickname || ''
  avatarList.value = user.avatarUrl ? [user.avatarUrl] : []
}

const profileRules: FormRules = {
  nickname: [
    {
      required: true,
      message: '请输入个人昵称',
      trigger: ['blur', 'input']
    },
    {
      min: 1,
      max: 30,
      message: '昵称长度需在 1~30 个字符之间',
      trigger: ['blur', 'input']
    }
  ]
}

function validateNewPassword(_rule: FormItemRule, value: string): boolean | Error {
  if (!value) {
    return new Error('请输入新密码')
  }
  if (!PASSWORD_REGEX.test(value)) {
    return new Error('新密码需为 8~20 位，且同时包含字母和数字')
  }
  if (passwordForm.oldPassword && value === passwordForm.oldPassword) {
    return new Error('新密码不能与当前密码相同')
  }
  return true
}

function validateConfirmPassword(_rule: FormItemRule, value: string): boolean | Error {
  if (!value) {
    return new Error('请再次输入新密码')
  }
  if (value !== passwordForm.newPassword) {
    return new Error('两次输入的新密码不一致')
  }
  return true
}

const passwordRules: FormRules = {
  oldPassword: [
    {
      required: true,
      message: '请输入当前登录密码',
      trigger: ['blur', 'input']
    }
  ],
  newPassword: [
    {
      key: 'newPassword',
      required: true,
      validator: validateNewPassword,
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

function handleNewPasswordInput(): void {
  if (passwordForm.confirmPassword) {
    passwordFormRef.value
      ?.validate(undefined, (rule) => rule.key === 'confirmPassword')
      .catch(() => {
        // Inline validation handles error display
      })
  }
}

async function handleSaveProfile(): Promise<void> {
  if (!profileFormRef.value || savingProfile.value) return
  try {
    await profileFormRef.value.validate()
  } catch {
    return
  }

  savingProfile.value = true
  try {
    const updated = await updateMeApi({
      nickname: profileForm.nickname.trim(),
      avatarUrl: avatarList.value[0] ?? null
    })
    authStore.setUser(updated)
    message.success('个人资料已保存更新')
  } catch {
    // Error toast is already presented by Axios interceptor
  } finally {
    savingProfile.value = false
  }
}

async function handleChangePassword(): Promise<void> {
  if (!passwordFormRef.value || changingPassword.value) return
  try {
    await passwordFormRef.value.validate()
  } catch {
    return
  }

  changingPassword.value = true
  try {
    const newToken = await changePasswordApi({
      oldPassword: passwordForm.oldPassword,
      newPassword: passwordForm.newPassword
    })
    if (newToken?.accessToken) {
      authStore.setSession(newToken)
    }
    message.success('登录密码修改成功，当前会话已安全刷新（其他设备需重新登录）')
    passwordForm.oldPassword = ''
    passwordForm.newPassword = ''
    passwordForm.confirmPassword = ''
    passwordFormRef.value.restoreValidation()
  } catch {
    // Error toast is already presented by Axios interceptor
  } finally {
    changingPassword.value = false
  }
}

watch(
  () => authStore.user,
  () => {
    syncProfileFormFromStore()
  },
  { immediate: true }
)

onMounted(async () => {
  if (authStore.accessToken) {
    try {
      await authStore.fetchMe()
    } catch {
      // Keep existing store state if silent refresh fails
    }
  }
})
</script>

<template>
  <div class="space-y-6">
    <!-- Page Heading -->
    <div>
      <h1 class="text-2xl font-bold text-[#1F2937] m-0">个人资料与安全设置</h1>
      <p class="text-sm text-[#6B7280] m-0 mt-1">
        管理您的账号昵称、头像以及登录密码安全
      </p>
    </div>

    <!-- Account Overview Card -->
    <section
      v-if="authStore.user"
      class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 sm:p-6"
    >
      <div class="flex flex-col md:flex-row md:items-center justify-between gap-5">
        <div class="flex items-center gap-4 min-w-0">
          <n-avatar
            round
            :size="68"
            :src="authStore.user.avatarUrl || undefined"
            class="bg-brand-surface text-brand font-bold text-2xl shrink-0 border-2 border-brand/20"
          >
            {{ userInitial }}
          </n-avatar>
          <div class="min-w-0 space-y-1.5">
            <div class="flex flex-wrap items-center gap-2">
              <h2 class="text-xl font-bold text-[#1F2937] m-0 truncate">
                {{ authStore.user.nickname }}
              </h2>
              <n-tag
                :type="getEnumTagType(USER_ROLE_TAG_TYPES, authStore.user.role)"
                size="small"
                round
                :bordered="false"
              >
                <template #icon>
                  <ShieldCheck class="w-3.5 h-3.5" />
                </template>
                {{ getEnumLabel(USER_ROLE_LABELS, authStore.user.role) }}
              </n-tag>
              <n-tag
                :type="authStore.user.status === 1 ? 'success' : 'error'"
                size="small"
                round
                :bordered="false"
              >
                {{ authStore.user.status === 1 ? '账号正常' : '已停用' }}
              </n-tag>
            </div>
            <div class="text-xs text-[#6B7280]">
              用户名 <span class="font-mono text-[#374151]">@{{ authStore.user.username }}</span>
            </div>
          </div>
        </div>

        <!-- Account Metadata Pills -->
        <div class="grid grid-cols-1 sm:grid-cols-3 gap-3 w-full md:w-auto">
          <div class="px-3.5 py-2.5 rounded-xl bg-[#FAF9F6] border border-borderWarm">
            <div class="flex items-center gap-1.5 text-[11px] text-[#9CA3AF]">
              <UserIcon class="w-3.5 h-3.5 text-brand" />
              <span>登录用户名</span>
            </div>
            <div class="text-sm font-semibold text-[#1F2937] mt-0.5 font-mono truncate">
              {{ authStore.user.username }}
            </div>
          </div>

          <div class="px-3.5 py-2.5 rounded-xl bg-[#FAF9F6] border border-borderWarm">
            <div class="flex items-center gap-1.5 text-[11px] text-[#9CA3AF]">
              <Phone class="w-3.5 h-3.5 text-brand" />
              <span>绑定手机号</span>
            </div>
            <div class="text-sm font-semibold text-[#1F2937] mt-0.5 tabular-nums">
              {{ authStore.user.phone }}
            </div>
          </div>

          <div class="px-3.5 py-2.5 rounded-xl bg-[#FAF9F6] border border-borderWarm">
            <div class="flex items-center gap-1.5 text-[11px] text-[#9CA3AF]">
              <Clock class="w-3.5 h-3.5 text-brand" />
              <span>最近登录时间</span>
            </div>
            <div class="text-sm font-semibold text-[#1F2937] mt-0.5 tabular-nums">
              {{ authStore.user.lastLoginAt || '当前会话' }}
            </div>
          </div>
        </div>
      </div>

      <!-- Optional Groomer Profile Summary Strip -->
      <div
        v-if="authStore.user.groomerProfile"
        class="mt-5 pt-4 border-t border-borderWarm flex flex-wrap items-center gap-3 text-xs text-[#4B5563]"
      >
        <n-tag type="info" size="small" round :bordered="false">
          <template #icon>
            <Award class="w-3.5 h-3.5" />
          </template>
          洗护师档案 · {{ authStore.user.groomerProfile.title }}
        </n-tag>
        <span class="font-mono tabular-nums">
          工号 {{ authStore.user.groomerProfile.employeeNo }}
        </span>
        <span class="text-[#D1D5DB]">·</span>
        <span>
          擅长：{{ getEnumLabel(APPLICABLE_SPECIES_LABELS, authStore.user.groomerProfile.specialtySpecies) }}
        </span>
        <span class="text-[#D1D5DB]">·</span>
        <span class="tabular-nums">从业 {{ authStore.user.groomerProfile.experienceYears }} 年</span>
        <span class="text-[#D1D5DB]">·</span>
        <span class="inline-flex items-center gap-1 text-[#D97736] font-semibold tabular-nums">
          <Star class="w-3.5 h-3.5" />
          {{ Number(authStore.user.groomerProfile.avgRating || 0).toFixed(1) }} 分（累计 {{ authStore.user.groomerProfile.completedOrders }} 单）
        </span>
      </div>
    </section>

    <!-- Two-Column Settings Cards -->
    <div class="grid grid-cols-1 lg:grid-cols-2 gap-6 items-stretch">
      <!-- Card 1: Basic Profile & Avatar -->
      <section class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 sm:p-6 flex flex-col">
        <div class="flex items-center gap-2.5 mb-5">
          <div class="w-9 h-9 rounded-xl bg-brand-surface text-brand flex items-center justify-center shrink-0">
            <Smile class="w-5 h-5" />
          </div>
          <div>
            <h3 class="text-base font-bold text-[#1F2937] m-0">修改昵称与头像</h3>
            <p class="text-xs text-[#6B7280] m-0 mt-0.5">
              头像与昵称将展示在评价广场、个人中心及预约沟通记录中
            </p>
          </div>
        </div>

        <n-form
          ref="profileFormRef"
          :model="profileForm"
          :rules="profileRules"
          label-placement="top"
          class="flex-1 flex flex-col"
          @submit.prevent="handleSaveProfile"
        >
          <n-form-item label="个人头像">
            <ImageUploader
              v-model="avatarList"
              biz-type="avatar"
              :max-count="1"
              hint="建议上传清晰正方形头像，支持 JPG/JPEG/PNG/WEBP，不超过 5MB"
            />
          </n-form-item>

          <n-form-item label="个人昵称" path="nickname">
            <n-input
              v-model:value="profileForm.nickname"
              placeholder="请输入新的显示昵称"
              :maxlength="30"
              show-count
              clearable
            >
              <template #prefix>
                <Smile class="w-4 h-4 text-[#9CA3AF]" />
              </template>
            </n-input>
          </n-form-item>

          <div class="mt-auto pt-2 flex justify-end">
            <n-button
              type="primary"
              :loading="savingProfile"
              attr-type="submit"
            >
              <template #icon>
                <Save class="w-4 h-4" />
              </template>
              保存资料修改
            </n-button>
          </div>
        </n-form>
      </section>

      <!-- Card 2: Change Password -->
      <section class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 sm:p-6 flex flex-col">
        <div class="flex items-center gap-2.5 mb-5">
          <div class="w-9 h-9 rounded-xl bg-apricot-surface text-[#D97736] flex items-center justify-center shrink-0">
            <KeyRound class="w-5 h-5" />
          </div>
          <div>
            <h3 class="text-base font-bold text-[#1F2937] m-0">修改登录密码</h3>
            <p class="text-xs text-[#6B7280] m-0 mt-0.5">
              定期更换密码可有效保障您的账号与宠物档案隐私安全
            </p>
          </div>
        </div>

        <n-form
          ref="passwordFormRef"
          :model="passwordForm"
          :rules="passwordRules"
          label-placement="top"
          class="flex-1 flex flex-col"
          @submit.prevent="handleChangePassword"
        >
          <n-form-item label="当前密码" path="oldPassword">
            <n-input
              v-model:value="passwordForm.oldPassword"
              type="password"
              show-password-on="click"
              placeholder="请输入当前正在使用的密码"
              :input-props="{ autocomplete: 'current-password' }"
            >
              <template #prefix>
                <Lock class="w-4 h-4 text-[#9CA3AF]" />
              </template>
            </n-input>
          </n-form-item>

          <n-form-item label="新密码" path="newPassword">
            <n-input
              v-model:value="passwordForm.newPassword"
              type="password"
              show-password-on="click"
              placeholder="8~20位，须同时包含字母和数字"
              :input-props="{ autocomplete: 'new-password' }"
              @input="handleNewPasswordInput"
            >
              <template #prefix>
                <KeyRound class="w-4 h-4 text-[#9CA3AF]" />
              </template>
            </n-input>
          </n-form-item>

          <n-form-item label="确认新密码" path="confirmPassword">
            <n-input
              v-model:value="passwordForm.confirmPassword"
              type="password"
              show-password-on="click"
              placeholder="请再次输入新密码"
              :input-props="{ autocomplete: 'new-password' }"
            >
              <template #prefix>
                <CheckCircle2 class="w-4 h-4 text-[#9CA3AF]" />
              </template>
            </n-input>
          </n-form-item>

          <div class="mt-auto pt-2 flex justify-end">
            <n-button
              type="primary"
              :loading="changingPassword"
              attr-type="submit"
            >
              更新登录密码
            </n-button>
          </div>
        </n-form>
      </section>
    </div>
  </div>
</template>
