<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import dayjs from 'dayjs'
import { useDialog, useMessage, type FormInst, type FormRules } from 'naive-ui'
import {
  BellRing,
  CalendarClock,
  Cat,
  Dog,
  HeartPulse,
  PawPrint,
  Pencil,
  Plus,
  Scale,
  ShieldCheck,
  Sparkles,
  Trash2
} from 'lucide-vue-next'
import { createPetApi, deletePetApi, listMyPetsApi, updatePetApi } from '@/api/pet'
import { useBookingStore } from '@/stores/booking'
import { ApiError, ERROR_CODES } from '@/types/api'
import {
  COAT_TYPE_LABELS,
  PET_GENDER_LABELS,
  PET_SIZE_LABELS,
  PET_SIZE_SHORT_LABELS,
  PET_SPECIES_LABELS,
  getEnumLabel,
  type CoatType,
  type PetGender,
  type PetSizeLevel,
  type PetSpecies
} from '@/types/enums'
import type { Pet, PetSavePayload } from '@/types/models'
import PetAlertBadges from '@/components/PetAlertBadges.vue'
import ImageUploader from '@/components/ImageUploader.vue'

const MAX_PET_COUNT = 20

const router = useRouter()
const message = useMessage()
const dialog = useDialog()
const bookingStore = useBookingStore()

const loading = ref<boolean>(true)
const pets = ref<Pet[]>([])
const speciesFilter = ref<'ALL' | PetSpecies>('ALL')

const modalOpen = ref<boolean>(false)
const saving = ref<boolean>(false)
const editingPetId = ref<number | null>(null)
const suppressAutoSize = ref<boolean>(false)
const autoSizeHint = ref<boolean>(false)
const formRef = ref<FormInst | null>(null)
const avatarFiles = ref<string[]>([])

interface PetFormState {
  name: string
  species: PetSpecies
  breed: string
  gender: PetGender
  birthday: string | null
  weightKg: number | null
  sizeLevel: PetSizeLevel
  coatType: CoatType
  neutered: boolean
  microchipNo: string
  remark: string
}

const formModel = reactive<PetFormState>({
  name: '',
  species: 'DOG',
  breed: '',
  gender: 'UNKNOWN',
  birthday: null,
  weightKg: 5,
  sizeLevel: 'SMALL',
  coatType: 'SHORT',
  neutered: false,
  microchipNo: '',
  remark: ''
})

const formRules: FormRules = {
  name: [
    { required: true, message: '请填写宠物昵称', trigger: ['blur', 'input'] },
    { max: 50, message: '宠物昵称不能超过 50 字', trigger: ['blur', 'input'] }
  ],
  species: [{ required: true, message: '请选择宠物物种', trigger: 'change' }],
  breed: [
    { required: true, message: '请填写宠物品种', trigger: ['blur', 'input'] },
    { max: 64, message: '宠物品种不能超过 64 字', trigger: ['blur', 'input'] }
  ],
  weightKg: [
    {
      required: true,
      type: 'number',
      min: 0.1,
      max: 120,
      message: '请填写有效体重（0.1 ~ 120 kg）',
      trigger: ['blur', 'change']
    }
  ],
  sizeLevel: [{ required: true, message: '请选择体型等级', trigger: 'change' }],
  coatType: [{ required: true, message: '请选择毛发长度', trigger: 'change' }]
}

const filteredPets = computed<Pet[]>(() => {
  if (speciesFilter.value === 'ALL') {
    return pets.value
  }
  return pets.value.filter((pet) => pet.species === speciesFilter.value)
})

const totalPendingReminders = computed<number>(() =>
  pets.value.reduce((sum, pet) => sum + (pet.pendingReminderCount || 0), 0)
)

function recommendSizeLevel(weight: number): PetSizeLevel {
  if (weight <= 10) return 'SMALL'
  if (weight <= 25) return 'MEDIUM'
  return 'LARGE'
}

watch(
  () => formModel.weightKg,
  (val) => {
    if (suppressAutoSize.value) return
    if (typeof val === 'number' && !Number.isNaN(val) && val > 0) {
      formModel.sizeLevel = recommendSizeLevel(val)
      autoSizeHint.value = true
    }
  }
)

function formatPetAge(birthday: string | null): string {
  if (!birthday) return '未填写生日'
  const birth = dayjs(birthday)
  if (!birth.isValid() || birth.isAfter(dayjs())) return '未填写生日'
  const totalMonths = dayjs().diff(birth, 'month')
  if (totalMonths < 1) {
    const days = Math.max(1, dayjs().diff(birth, 'day'))
    return `${days} 天`
  }
  const years = Math.floor(totalMonths / 12)
  const months = totalMonths % 12
  if (years === 0) return `${months} 个月`
  if (months === 0) return `${years} 岁`
  return `${years} 岁 ${months} 个月`
}

function formatWeight(weight: number | null | undefined): string {
  if (weight === null || weight === undefined || Number.isNaN(Number(weight))) {
    return '--'
  }
  return Number(weight).toFixed(1)
}

function disableFutureDates(ts: number): boolean {
  return ts > Date.now()
}

async function fetchPets(): Promise<void> {
  loading.value = true
  try {
    pets.value = await listMyPetsApi()
  } catch {
    // Error toast handled by interceptor
  } finally {
    loading.value = false
  }
}

function resetFormToCreate(): void {
  suppressAutoSize.value = true
  editingPetId.value = null
  avatarFiles.value = []
  formModel.name = ''
  formModel.species = 'DOG'
  formModel.breed = ''
  formModel.gender = 'UNKNOWN'
  formModel.birthday = null
  formModel.weightKg = 5
  formModel.sizeLevel = 'SMALL'
  formModel.coatType = 'SHORT'
  formModel.neutered = false
  formModel.microchipNo = ''
  formModel.remark = ''
  autoSizeHint.value = false
  setTimeout(() => {
    suppressAutoSize.value = false
  }, 0)
}

function openCreateModal(): void {
  if (pets.value.length >= MAX_PET_COUNT) {
    message.warning(`每位宠物主最多维护 ${MAX_PET_COUNT} 份宠物档案`)
    return
  }
  resetFormToCreate()
  modalOpen.value = true
}

function openEditModal(pet: Pet): void {
  suppressAutoSize.value = true
  editingPetId.value = pet.id
  avatarFiles.value = pet.avatarUrl ? [pet.avatarUrl] : []
  formModel.name = pet.name
  formModel.species = pet.species
  formModel.breed = pet.breed
  formModel.gender =
    pet.gender === 'MALE' || pet.gender === 'FEMALE' || pet.gender === 'UNKNOWN'
      ? pet.gender
      : 'UNKNOWN'
  formModel.birthday = pet.birthday || null
  formModel.weightKg = Number(pet.weightKg)
  formModel.sizeLevel = pet.sizeLevel
  formModel.coatType = pet.coatType
  formModel.neutered = pet.neutered === 1
  formModel.microchipNo = pet.microchipNo || ''
  formModel.remark = pet.remark || ''
  autoSizeHint.value = false
  modalOpen.value = true
  setTimeout(() => {
    suppressAutoSize.value = false
  }, 0)
}

async function handleSavePet(): Promise<void> {
  try {
    await formRef.value?.validate()
  } catch {
    return
  }

  if (formModel.weightKg === null || formModel.weightKg < 0.1) {
    message.warning('请填写有效的宠物体重')
    return
  }

  const payload: PetSavePayload = {
    name: formModel.name.trim(),
    species: formModel.species,
    breed: formModel.breed.trim(),
    gender: formModel.gender,
    birthday: formModel.birthday || null,
    weightKg: Number(formModel.weightKg.toFixed(2)),
    sizeLevel: formModel.sizeLevel,
    coatType: formModel.coatType,
    neutered: formModel.neutered ? 1 : 0,
    microchipNo: formModel.microchipNo.trim() || null,
    avatarUrl: avatarFiles.value[0] || null,
    remark: formModel.remark.trim() || null
  }

  saving.value = true
  try {
    if (editingPetId.value !== null) {
      await updatePetApi(editingPetId.value, payload)
      message.success('宠物档案已更新')
    } else {
      await createPetApi(payload)
      message.success('宠物健康护照已创建，并同步记录初始体重')
    }
    modalOpen.value = false
    await fetchPets()
  } catch {
    // Error toast handled by interceptor
  } finally {
    saving.value = false
  }
}

function handleBookForPet(pet: Pet): void {
  bookingStore.reset()
  bookingStore.setInitialSelection({ petId: pet.id })
  router.push('/booking')
}

function handleOpenPassport(pet: Pet, tab?: string): void {
  if (tab) {
    router.push({ path: `/pets/${pet.id}`, query: { tab } })
  } else {
    router.push(`/pets/${pet.id}`)
  }
}

function handleDeletePet(pet: Pet): void {
  dialog.warning({
    title: '确认删除宠物档案',
    content: `确定要删除「${pet.name}」的档案吗？删除后历史订单快照仍会保留，但无法继续用于新预约。`,
    positiveText: '确认删除',
    negativeText: '再想想',
    positiveButtonProps: { type: 'error' },
    onPositiveClick: async () => {
      try {
        await deletePetApi(pet.id)
        message.success(`已删除「${pet.name}」的档案`)
        await fetchPets()
      } catch (err) {
        if (err instanceof ApiError && err.code === ERROR_CODES.PET_HAS_ACTIVE_APPOINTMENT) {
          dialog.info({
            title: '暂时无法删除该宠物',
            content: `「${pet.name}」存在待支付、待服务或服务中的未完成洗护预约，请先完成或取消相关预约后再试。`,
            positiveText: '前往查看预约',
            negativeText: '我知道了',
            onPositiveClick: () => {
              router.push('/appointments')
            }
          })
        }
      }
    }
  })
}

onMounted(() => {
  fetchPets()
})
</script>

<template>
  <div class="space-y-6">
    <!-- Page Header Banner -->
    <section
      class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 sm:p-6 flex flex-col sm:flex-row sm:items-center justify-between gap-4"
    >
      <div class="min-w-0">
        <div class="inline-flex items-center gap-2 text-xs font-semibold text-brand bg-brand-surface px-3 py-1 rounded-full mb-2">
          <PawPrint class="w-3.5 h-3.5" />
          <span>宠物健康护照中心</span>
        </div>
        <h1 class="text-xl sm:text-2xl font-bold text-[#1F2937] m-0 leading-tight">
          我的爱宠档案
        </h1>
        <p class="text-sm text-[#6B7280] mt-1.5 mb-0">
          已建立
          <strong class="text-[#1F2937] tabular-nums">{{ pets.length }}</strong>
          <span class="tabular-nums"> / {{ MAX_PET_COUNT }}</span>
          份宠物护照，洗护禁忌标签与健康记录将在预约与门店初检中自动联动。
        </p>
      </div>

      <div class="flex flex-wrap items-center gap-2.5 shrink-0">
        <n-button secondary @click="router.push('/reminders')">
          <template #icon>
            <BellRing class="w-4 h-4" />
          </template>
          <span>健康提醒中心</span>
          <span
            v-if="totalPendingReminders > 0"
            class="ml-1.5 px-1.5 py-0.5 text-[11px] font-bold rounded-full bg-[#E76F51] text-white tabular-nums leading-none"
          >
            {{ totalPendingReminders }}
          </span>
        </n-button>
        <n-button type="primary" :disabled="pets.length >= MAX_PET_COUNT" @click="openCreateModal">
          <template #icon>
            <Plus class="w-4 h-4" />
          </template>
          添加宠物档案
        </n-button>
      </div>
    </section>

    <!-- Species Filter Bar -->
    <div v-if="pets.length > 0" class="flex flex-wrap items-center justify-between gap-3">
      <div class="flex flex-wrap items-center gap-2">
        <button
          v-for="opt in [
            { value: 'ALL' as const, label: '全部爱宠', count: pets.length },
            { value: 'DOG' as const, label: '狗狗', count: pets.filter((p) => p.species === 'DOG').length },
            { value: 'CAT' as const, label: '猫咪', count: pets.filter((p) => p.species === 'CAT').length }
          ]"
          :key="opt.value"
          type="button"
          class="px-3.5 py-1.5 rounded-full text-xs sm:text-sm font-medium transition-all cursor-pointer border"
          :class="
            speciesFilter === opt.value
              ? 'bg-brand text-white border-brand shadow-sm'
              : 'bg-white text-[#4B5563] border-borderWarm hover:border-brand/50 hover:text-brand'
          "
          @click="speciesFilter = opt.value"
        >
          <span>{{ opt.label }}</span>
          <span
            class="ml-1.5 tabular-nums text-xs"
            :class="speciesFilter === opt.value ? 'text-white/85' : 'text-[#9CA3AF]'"
          >
            {{ opt.count }}
          </span>
        </button>
      </div>
    </div>

    <!-- Loading Skeleton Grid -->
    <div v-if="loading" class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-5">
      <div
        v-for="i in 3"
        :key="i"
        class="bg-white rounded-2xl border border-borderWarm p-5 space-y-4"
      >
        <div class="flex items-center gap-3.5">
          <n-skeleton circle width="60px" height="60px" />
          <div class="flex-1 space-y-2">
            <n-skeleton text width="45%" />
            <n-skeleton text width="70%" />
          </div>
        </div>
        <n-skeleton text :repeat="2" />
        <n-skeleton height="36px" :sharp="false" class="rounded-xl" />
      </div>
    </div>

    <!-- Empty State -->
    <div
      v-else-if="pets.length === 0"
      class="bg-white rounded-2xl border border-borderWarm shadow-soft px-6 py-14 text-center"
    >
      <div class="w-16 h-16 rounded-2xl bg-brand-surface text-brand mx-auto flex items-center justify-center mb-4">
        <PawPrint class="w-8 h-8" />
      </div>
      <h2 class="text-lg font-bold text-[#1F2937] m-0">还没有建立爱宠健康护照</h2>
      <p class="text-sm text-[#6B7280] mt-2 mb-6 max-w-md mx-auto leading-relaxed">
        先为毛孩子创建专属档案，系统将根据宠物体型与毛长自动匹配阶梯价格，并沉淀疫苗驱虫提醒与洗护初检记录。
      </p>
      <n-button type="primary" size="large" @click="openCreateModal">
        <template #icon>
          <Plus class="w-4 h-4" />
        </template>
        立即添加第一只爱宠
      </n-button>
    </div>

    <!-- Filtered Empty State -->
    <div
      v-else-if="filteredPets.length === 0"
      class="bg-white rounded-2xl border border-borderWarm p-10 text-center"
    >
      <n-empty description="当前分类下暂无宠物档案" />
    </div>

    <!-- Pet Passport Cards Grid -->
    <div
      v-else
      class="grid gap-5"
      :class="
        filteredPets.length <= 2
          ? 'grid-cols-1 md:grid-cols-2'
          : 'grid-cols-1 md:grid-cols-2 lg:grid-cols-3'
      "
    >
      <article
        v-for="pet in filteredPets"
        :key="pet.id"
        class="bg-white rounded-2xl border border-borderWarm shadow-soft hover:border-brand/50 hover:shadow-md transition-all overflow-hidden flex flex-col"
      >
        <!-- Passport Header Accent -->
        <div
          class="px-5 pt-4 pb-3.5 border-b border-borderWarm/80 relative"
          :class="pet.species === 'DOG' ? 'bg-gradient-to-r from-[#EBF7F5]/75 to-white' : 'bg-gradient-to-r from-[#FEF4EC]/80 to-white'"
        >
          <div class="flex items-start justify-between gap-3">
            <div
              class="flex items-center gap-3.5 min-w-0 cursor-pointer group"
              @click="handleOpenPassport(pet)"
            >
              <!-- Pet Avatar or Species Monogram -->
              <div
                v-if="pet.avatarUrl"
                class="w-14 h-14 rounded-2xl overflow-hidden border-2 border-white shadow-sm shrink-0 bg-[#FAF9F6]"
              >
                <img
                  :src="pet.avatarUrl"
                  :alt="pet.name"
                  class="w-full h-full object-cover group-hover:scale-105 transition-transform"
                />
              </div>
              <div
                v-else
                class="w-14 h-14 rounded-2xl border-2 border-white shadow-sm shrink-0 flex flex-col items-center justify-center"
                :class="
                  pet.species === 'DOG'
                    ? 'bg-brand-surface text-brand'
                    : 'bg-apricot-surface text-[#D97706]'
                "
              >
                <Dog v-if="pet.species === 'DOG'" class="w-5 h-5" />
                <Cat v-else class="w-5 h-5" />
                <span class="text-[11px] font-bold mt-0.5 leading-none">
                  {{ pet.name.slice(0, 1) }}
                </span>
              </div>

              <div class="min-w-0">
                <div class="flex items-center gap-2">
                  <h2 class="text-base font-bold text-[#1F2937] group-hover:text-brand transition-colors truncate m-0">
                    {{ pet.name }}
                  </h2>
                  <n-tag
                    size="tiny"
                    round
                    :bordered="false"
                    :type="pet.species === 'DOG' ? 'success' : 'warning'"
                    class="shrink-0"
                  >
                    {{ getEnumLabel(PET_SPECIES_LABELS, pet.species) }}
                  </n-tag>
                </div>
                <div class="text-xs text-[#4B5563] mt-1 truncate">
                  {{ pet.breed }} · {{ getEnumLabel(PET_GENDER_LABELS, pet.gender) }}
                </div>
                <div class="text-[11px] text-[#6B7280] mt-0.5 tabular-nums">
                  {{ formatPetAge(pet.birthday) }}
                </div>
              </div>
            </div>

            <!-- Pending Reminder Badge -->
            <button
              v-if="pet.pendingReminderCount > 0"
              type="button"
              class="shrink-0 inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-[11px] font-semibold bg-[#FEF1EE] text-[#C94B2F] border border-[#F8C8BC] hover:bg-[#FDE2DB] transition-colors cursor-pointer tabular-nums"
              title="查看即将到期或已逾期健康提醒"
              @click="handleOpenPassport(pet, 'reminders')"
            >
              <BellRing class="w-3 h-3" />
              <span>{{ pet.pendingReminderCount }} 项待办</span>
            </button>
          </div>
        </div>

        <!-- Card Body -->
        <div class="p-5 flex-1 flex flex-col gap-3.5">
          <!-- Specs Row -->
          <div class="grid grid-cols-3 gap-2">
            <div class="rounded-xl bg-[#FAF9F6] border border-borderWarm/80 px-2.5 py-2 text-center">
              <div class="text-[11px] text-[#9CA3AF] flex items-center justify-center gap-1">
                <Scale class="w-3 h-3" />
                <span>体重</span>
              </div>
              <div class="text-sm font-bold text-[#1F2937] mt-0.5 tabular-nums">
                {{ formatWeight(pet.weightKg) }}
                <span class="text-[11px] font-normal text-[#6B7280]">kg</span>
              </div>
            </div>
            <div class="rounded-xl bg-[#FAF9F6] border border-borderWarm/80 px-2.5 py-2 text-center">
              <div class="text-[11px] text-[#9CA3AF]">体型</div>
              <div class="text-sm font-semibold text-[#1F2937] mt-0.5">
                {{ getEnumLabel(PET_SIZE_SHORT_LABELS, pet.sizeLevel) }}
              </div>
            </div>
            <div class="rounded-xl bg-[#FAF9F6] border border-borderWarm/80 px-2.5 py-2 text-center">
              <div class="text-[11px] text-[#9CA3AF]">毛发</div>
              <div class="text-sm font-semibold text-[#1F2937] mt-0.5">
                {{ getEnumLabel(COAT_TYPE_LABELS, pet.coatType) }}
              </div>
            </div>
          </div>

          <!-- Extra Meta Chips -->
          <div class="flex flex-wrap items-center gap-1.5 text-[11px] text-[#6B7280]">
            <span class="px-2 py-0.5 rounded-full bg-[#F5F3EE] text-[#4B5563]">
              {{ pet.neutered === 1 ? '已绝育' : '未绝育' }}
            </span>
            <span v-if="pet.microchipNo" class="px-2 py-0.5 rounded-full bg-[#F5F3EE] text-[#4B5563] tabular-nums truncate max-w-[160px]">
              芯片 {{ pet.microchipNo }}
            </span>
            <span v-if="pet.lastCheckupAt" class="px-2 py-0.5 rounded-full bg-brand-surface/60 text-brand tabular-nums">
              最近初检 {{ dayjs(pet.lastCheckupAt).format('MM-DD') }}
            </span>
          </div>

          <!-- Safety Alert Tags -->
          <div class="min-h-[28px] flex items-center">
            <PetAlertBadges
              v-if="pet.alertTags && pet.alertTags.length > 0"
              :tags="pet.alertTags"
              size="small"
              :max-display="3"
            />
            <div
              v-else
              class="inline-flex items-center gap-1.5 text-xs text-[#6B7280] bg-[#FAF9F6] px-2.5 py-1 rounded-full border border-borderWarm/80"
            >
              <ShieldCheck class="w-3.5 h-3.5 text-brand" />
              <span>暂无洗护禁忌标签</span>
            </div>
          </div>

          <!-- Remark Preview -->
          <div
            v-if="pet.remark"
            class="text-xs text-[#6B7280] leading-relaxed bg-[#FAF9F6] border border-borderWarm/70 rounded-xl px-3 py-2.5 min-h-[56px] flex items-center"
          >
            <span class="line-clamp-2">{{ pet.remark }}</span>
          </div>

          <!-- Action Footer -->
          <div class="mt-auto pt-3 border-t border-borderWarm flex flex-wrap items-center gap-2">
            <n-button
              size="small"
              secondary
              type="primary"
              class="flex-1 min-w-[96px]"
              @click="handleOpenPassport(pet)"
            >
              <template #icon>
                <HeartPulse class="w-3.5 h-3.5" />
              </template>
              健康护照
            </n-button>
            <n-button
              size="small"
              type="primary"
              class="flex-1 min-w-[84px]"
              @click="handleBookForPet(pet)"
            >
              <template #icon>
                <CalendarClock class="w-3.5 h-3.5" />
              </template>
              去预约
            </n-button>
            <n-button
              size="small"
              quaternary
              circle
              title="编辑宠物信息"
              @click="openEditModal(pet)"
            >
              <template #icon>
                <Pencil class="w-3.5 h-3.5 text-[#4B5563]" />
              </template>
            </n-button>
            <n-button
              size="small"
              quaternary
              circle
              title="删除宠物档案"
              @click="handleDeletePet(pet)"
            >
              <template #icon>
                <Trash2 class="w-3.5 h-3.5 text-[#E76F51]" />
              </template>
            </n-button>
          </div>
        </div>
      </article>
    </div>

    <!-- Add / Edit Pet Modal -->
    <n-modal
      v-model:show="modalOpen"
      preset="card"
      :title="editingPetId !== null ? '编辑爱宠档案' : '新建宠物健康护照'"
      :bordered="false"
      class="w-[94vw] max-w-[640px]"
      :mask-closable="false"
    >
      <n-form
        ref="formRef"
        :model="formModel"
        :rules="formRules"
        label-placement="top"
        require-mark-placement="right-hanging"
      >
        <n-form-item label="宠物头像（选填）">
          <ImageUploader
            v-model="avatarFiles"
            biz-type="pet"
            :max-count="1"
            hint="上传爱宠清晰正面照，支持 JPG / PNG / WEBP，不超过 5MB"
          />
        </n-form-item>

        <div class="grid grid-cols-1 sm:grid-cols-2 gap-x-4">
          <n-form-item label="宠物昵称" path="name">
            <n-input
              v-model:value="formModel.name"
              placeholder="如：奶茶、糯米、布丁"
              maxlength="50"
              show-count
            />
          </n-form-item>

          <n-form-item label="宠物物种" path="species">
            <n-radio-group v-model:value="formModel.species" class="w-full">
              <div class="grid grid-cols-2 gap-2.5 w-full">
                <n-radio-button value="DOG" class="text-center">
                  狗狗 (DOG)
                </n-radio-button>
                <n-radio-button value="CAT" class="text-center">
                  猫咪 (CAT)
                </n-radio-button>
              </div>
            </n-radio-group>
          </n-form-item>

          <n-form-item label="品种" path="breed">
            <n-input
              v-model:value="formModel.breed"
              placeholder="如：泰迪、金毛、柯基、英短、布偶"
              maxlength="64"
            />
          </n-form-item>

          <n-form-item label="性别" path="gender">
            <n-select
              v-model:value="formModel.gender"
              :options="[
                { label: '弟弟（公）', value: 'MALE' },
                { label: '妹妹（母）', value: 'FEMALE' },
                { label: '暂不确定', value: 'UNKNOWN' }
              ]"
            />
          </n-form-item>

          <n-form-item label="出生日期（自动换算年龄）" path="birthday">
            <n-date-picker
              v-model:formatted-value="formModel.birthday"
              type="date"
              format="yyyy-MM-dd"
              value-format="yyyy-MM-dd"
              clearable
              placeholder="选择出生日期"
              :is-date-disabled="disableFutureDates"
              class="w-full"
            />
          </n-form-item>

          <n-form-item label="当前体重 (kg)" path="weightKg">
            <n-input-number
              v-model:value="formModel.weightKg"
              :min="0.1"
              :max="120"
              :step="0.1"
              :precision="2"
              placeholder="输入体重"
              class="w-full"
            >
              <template #suffix>kg</template>
            </n-input-number>
          </n-form-item>
        </div>

        <div class="grid grid-cols-1 sm:grid-cols-2 gap-x-4">
          <n-form-item path="sizeLevel">
            <template #label>
              <div class="flex items-center gap-2">
                <span>体型等级</span>
                <span
                  v-if="autoSizeHint"
                  class="inline-flex items-center gap-1 text-[11px] font-medium text-brand bg-brand-surface px-2 py-0.5 rounded-full"
                >
                  <Sparkles class="w-3 h-3" />
                  已按体重推荐，可微调
                </span>
              </div>
            </template>
            <n-select
              v-model:value="formModel.sizeLevel"
              :options="[
                { label: PET_SIZE_LABELS.SMALL, value: 'SMALL' },
                { label: PET_SIZE_LABELS.MEDIUM, value: 'MEDIUM' },
                { label: PET_SIZE_LABELS.LARGE, value: 'LARGE' }
              ]"
            />
          </n-form-item>

          <n-form-item label="毛发长度（用于阶梯定价）" path="coatType">
            <n-radio-group v-model:value="formModel.coatType" class="w-full">
              <div class="grid grid-cols-2 gap-2.5 w-full">
                <n-radio-button value="SHORT" class="text-center">
                  短毛
                </n-radio-button>
                <n-radio-button value="LONG" class="text-center">
                  长毛
                </n-radio-button>
              </div>
            </n-radio-group>
          </n-form-item>
        </div>

        <div class="grid grid-cols-1 sm:grid-cols-2 gap-x-4">
          <n-form-item label="是否已绝育">
            <div class="flex items-center gap-2.5 h-[34px]">
              <n-switch v-model:value="formModel.neutered" />
              <span class="text-xs text-[#4B5563]">
                {{ formModel.neutered ? '已绝育' : '未绝育' }}
              </span>
            </div>
          </n-form-item>

          <n-form-item label="电子芯片号（选填）" path="microchipNo">
            <n-input
              v-model:value="formModel.microchipNo"
              placeholder="如已植入芯片可填写编号"
              maxlength="64"
            />
          </n-form-item>
        </div>

        <n-form-item label="性格习惯与日常备注（选填）" path="remark">
          <n-input
            v-model:value="formModel.remark"
            type="textarea"
            :autosize="{ minRows: 2, maxRows: 4 }"
            placeholder="例如：性格温顺怕吹风筒噪音、对鸡肉零食过敏等（高危洗护禁忌建议在详情页添加警示标签）"
            maxlength="500"
            show-count
          />
        </n-form-item>
      </n-form>

      <template #footer>
        <div class="flex justify-end gap-2.5">
          <n-button @click="modalOpen = false">取消</n-button>
          <n-button type="primary" :loading="saving" @click="handleSavePet">
            {{ editingPetId !== null ? '保存修改' : '确认创建档案' }}
          </n-button>
        </div>
      </template>
    </n-modal>
  </div>
</template>
