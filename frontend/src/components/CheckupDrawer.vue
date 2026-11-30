<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useDialog, useMessage } from 'naive-ui'
import {
  AlertCircle,
  AlertTriangle,
  Camera,
  CheckCircle2,
  ClipboardCheck,
  Info,
  Scale,
  ShieldAlert,
  ShieldCheck,
  Stethoscope
} from 'lucide-vue-next'
import ImageUploader from '@/components/ImageUploader.vue'
import { submitCheckupApi } from '@/api/groomer'
import {
  ALERT_SEVERITY_LABELS,
  ALERT_SEVERITY_PRIORITY,
  COAT_TYPE_LABELS,
  PET_SIZE_SHORT_LABELS,
  PET_SPECIES_LABELS,
  getEnumLabel,
  type AlertSeverity,
  type CheckupCoatStatus,
  type CheckupEarStatus,
  type CheckupMoodStatus,
  type CheckupSkinStatus
} from '@/types/enums'
import type { PetAlertTag } from '@/types/models'
import type { CheckupSubmitResult, GroomerQueueItem, GroomingCheckupEntity } from '@/types/workspace'

const props = defineProps<{
  show: boolean
  appointment: GroomerQueueItem | null
  initialCheckup?: GroomingCheckupEntity | null
}>()

const emit = defineEmits<{
  'update:show': [val: boolean]
  submitted: [result: CheckupSubmitResult]
}>()

const message = useMessage()
const dialog = useDialog()

const viewportWidth = ref<number>(typeof window !== 'undefined' ? window.innerWidth : 1280)

function handleResize(): void {
  viewportWidth.value = window.innerWidth
}

const drawerWidth = computed<number>(() =>
  Math.min(620, Math.max(320, Math.round(viewportWidth.value * 0.95)))
)

type ChipLevel = 'normal' | 'warn' | 'danger'

interface ChipOption<T extends string> {
  value: T
  label: string
  level: ChipLevel
}

const SKIN_OPTIONS: ChipOption<CheckupSkinStatus>[] = [
  { value: 'NORMAL', label: '正常', level: 'normal' },
  { value: 'REDNESS', label: '泛红敏感', level: 'warn' },
  { value: 'DANDRUFF', label: '皮屑增多', level: 'warn' },
  { value: 'PARASITE', label: '疑似体外寄生虫', level: 'danger' },
  { value: 'WOUND', label: '外伤破损', level: 'danger' }
]

const EAR_OPTIONS: ChipOption<CheckupEarStatus>[] = [
  { value: 'NORMAL', label: '正常', level: 'normal' },
  { value: 'DIRTY', label: '耳垢偏多', level: 'warn' },
  { value: 'INFLAMED', label: '耳道红肿发炎', level: 'danger' }
]

const COAT_OPTIONS: ChipOption<CheckupCoatStatus>[] = [
  { value: 'NORMAL', label: '毛发顺滑', level: 'normal' },
  { value: 'SLIGHT_MAT', label: '轻微打结', level: 'warn' },
  { value: 'SEVERE_MAT', label: '严重结团', level: 'danger' }
]

const MOOD_OPTIONS: ChipOption<CheckupMoodStatus>[] = [
  { value: 'CALM', label: '温顺配合', level: 'normal' },
  { value: 'NERVOUS', label: '轻度紧张', level: 'warn' },
  { value: 'STRESSED', label: '高度应激', level: 'danger' }
]

interface CheckupFormState {
  alertConfirmed: boolean
  skinStatus: CheckupSkinStatus
  earStatus: CheckupEarStatus
  coatStatus: CheckupCoatStatus
  moodStatus: CheckupMoodStatus
  weightKg: number | null
  findings: string
  photoUrls: string[]
}

const form = reactive<CheckupFormState>({
  alertConfirmed: false,
  skinStatus: 'NORMAL',
  earStatus: 'NORMAL',
  coatStatus: 'NORMAL',
  moodStatus: 'CALM',
  weightKg: null,
  findings: '',
  photoUrls: []
})

const submitting = ref<boolean>(false)
const submitMode = ref<'continue' | 'abort' | null>(null)
const findingsError = ref<string>('')
const isReviseMode = computed<boolean>(() => Boolean(props.initialCheckup))

function resetForm(): void {
  form.alertConfirmed = false
  form.skinStatus = 'NORMAL'
  form.earStatus = 'NORMAL'
  form.coatStatus = 'NORMAL'
  form.moodStatus = 'CALM'
  form.weightKg = null
  form.findings = ''
  form.photoUrls = []
  findingsError.value = ''
  submitting.value = false
  submitMode.value = null
}

function populateForm(initial?: GroomingCheckupEntity | null): void {
  resetForm()
  if (!initial) return
  form.alertConfirmed = initial.alertConfirmed === 1
  form.skinStatus = initial.skinStatus || 'NORMAL'
  form.earStatus = initial.earStatus || 'NORMAL'
  form.coatStatus = initial.coatStatus || 'NORMAL'
  form.moodStatus = initial.moodStatus || 'CALM'
  form.weightKg =
    initial.weightKg !== null && initial.weightKg !== undefined
      ? Number(initial.weightKg)
      : null
  form.findings = initial.findings ?? ''
  form.photoUrls = Array.isArray(initial.photoUrls) ? [...initial.photoUrls] : []
}

watch(
  [() => props.show, () => props.appointment?.id, () => props.initialCheckup],
  ([isOpen]) => {
    if (isOpen) {
      populateForm(props.initialCheckup)
    }
  },
  { immediate: true }
)

watch(
  () => form.findings,
  (val) => {
    if (val.trim()) {
      findingsError.value = ''
    }
  }
)

function normalizeSeverity(severity: string | undefined): AlertSeverity {
  const upper = (severity || 'LOW').toUpperCase()
  if (upper === 'HIGH' || upper === 'MEDIUM' || upper === 'LOW') {
    return upper
  }
  return 'LOW'
}

const sortedAlertTags = computed<PetAlertTag[]>(() => {
  const tags = props.appointment?.alertTags ?? []
  return [...tags].sort((a, b) => {
    const pa = ALERT_SEVERITY_PRIORITY[normalizeSeverity(a.severity)] ?? 99
    const pb = ALERT_SEVERITY_PRIORITY[normalizeSeverity(b.severity)] ?? 99
    return pa - pb
  })
})

const hasHighAlert = computed<boolean>(() =>
  sortedAlertTags.value.some((tag) => normalizeSeverity(tag.severity) === 'HIGH')
)

const hasAbnormality = computed<boolean>(
  () =>
    form.skinStatus !== 'NORMAL' ||
    form.earStatus !== 'NORMAL' ||
    form.coatStatus !== 'NORMAL' ||
    form.moodStatus !== 'CALM'
)

const canSubmit = computed<boolean>(
  () => form.alertConfirmed && Boolean(props.appointment) && !submitting.value
)

function alertCardClass(severity: string): string {
  const level = normalizeSeverity(severity)
  if (level === 'HIGH') {
    return 'bg-[#FEF1EE] border-[#F5B7A8] text-[#9F2E16]'
  }
  if (level === 'MEDIUM') {
    return 'bg-[#FFFBEB] border-[#FCD34D] text-[#92400E]'
  }
  return 'bg-[#EFF6FF] border-[#93C5FD] text-[#1E40AF]'
}

function chipButtonClass(selected: boolean, level: ChipLevel): string {
  if (!selected) {
    return 'bg-white border-borderWarm text-[#4B5563] hover:border-brand/50 hover:text-[#1F2937] hover:bg-[#FAF9F6]'
  }
  if (level === 'danger') {
    return 'bg-[#FEF1EE] border-[#E76F51] text-[#C94B2F] font-semibold shadow-sm ring-1 ring-[#E76F51]/25'
  }
  if (level === 'warn') {
    return 'bg-[#FFFBEB] border-[#F59E0B] text-[#B45309] font-semibold shadow-sm ring-1 ring-[#F59E0B]/25'
  }
  return 'bg-brand border-brand text-white font-semibold shadow-sm'
}

function handleClose(val: boolean): void {
  if (submitting.value && !val) return
  emit('update:show', val)
}

async function doSubmit(suitableForGrooming: boolean): Promise<void> {
  if (!props.appointment) return
  submitting.value = true
  submitMode.value = suitableForGrooming ? 'continue' : 'abort'

  try {
    const result = await submitCheckupApi(props.appointment.id, {
      alertConfirmed: form.alertConfirmed,
      skinStatus: form.skinStatus,
      earStatus: form.earStatus,
      coatStatus: form.coatStatus,
      moodStatus: form.moodStatus,
      weightKg: form.weightKg ?? null,
      suitableForGrooming,
      findings: form.findings.trim() || null,
      photoUrls: form.photoUrls
    })

    if (suitableForGrooming) {
      message.success(
        isReviseMode.value
          ? '健康初检单已修订归档，订单已进入洗浴清洁阶段'
          : result.hasAbnormality
            ? '初检已归档并发送健康预警，订单已进入洗浴清洁阶段'
            : '健康初检已完成并归档，订单已进入洗浴清洁阶段'
      )
    } else {
      message.warning(
        isReviseMode.value
          ? '已重新提交不适宜洗护评估并通知管理员再次审核退款'
          : '已提交不适宜洗护评估并通知宠物主与管理员审核退款'
      )
    }

    emit('submitted', result)
    emit('update:show', false)
  } catch {
    // Error message already handled by Axios interceptor
  } finally {
    submitting.value = false
    submitMode.value = null
  }
}

function handleContinueSubmit(): void {
  if (!form.alertConfirmed) {
    message.warning('请先勾选确认已逐项核对宠物健康禁忌及主人口头交代事项')
    return
  }
  if (hasAbnormality.value && !form.findings.trim()) {
    findingsError.value = '初检发现异常项时，必须填写具体检查描述以便同步宠物健康档案'
    message.warning('初检发现异常时请填写具体检查描述')
    return
  }
  findingsError.value = ''
  doSubmit(true)
}

function handleAbortClick(): void {
  if (!form.alertConfirmed) {
    message.warning('请先勾选确认已逐项核对宠物健康禁忌及主人口头交代事项')
    return
  }
  if (!form.findings.trim()) {
    findingsError.value = '判定不适宜洗护时，必须详细填写中止原因与体况说明'
    message.warning('请先填写不适宜洗护的具体原因说明')
    return
  }
  findingsError.value = ''

  dialog.warning({
    title: '确认判定不适宜洗护并申请中止？',
    content:
      '提交后本单将锁定洗浴推进、自动同步健康档案记录，并向宠物主发送健康预警通知，同时流转至管理员处进行中止退款审批。',
    positiveText: '确认提交中止申请',
    negativeText: '返回再检查',
    onPositiveClick: () => doSubmit(false)
  })
}

onMounted(() => {
  window.addEventListener('resize', handleResize)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
})
</script>

<template>
  <n-drawer
    :show="show"
    placement="right"
    :width="drawerWidth"
    :mask-closable="!submitting"
    :close-on-esc="!submitting"
    @update:show="handleClose"
  >
    <n-drawer-content
      :native-scrollbar="true"
      :closable="!submitting"
      :body-content-style="{
        padding: '0',
        display: 'flex',
        flexDirection: 'column',
        height: '100%',
        overflow: 'hidden'
      }"
      :footer-style="{
        padding: '14px 20px',
        borderTop: '1px solid #EFECE6',
        backgroundColor: '#FFFFFF'
      }"
    >
      <template #header>
        <div class="flex items-center gap-2.5 min-w-0">
          <div class="w-8 h-8 rounded-lg bg-brand-surface text-brand flex items-center justify-center shrink-0">
            <Stethoscope class="w-4 h-4" />
          </div>
          <div class="min-w-0">
            <div class="flex items-center gap-2">
              <div class="text-[15px] font-bold text-[#1F2937] leading-tight">
                {{ isReviseMode ? '修订健康初检单' : '洗护前健康初检安全单' }}
              </div>
              <n-tag v-if="isReviseMode" size="tiny" round :bordered="false" type="warning">
                驳回修订
              </n-tag>
            </div>
            <div v-if="appointment" class="text-xs text-[#6B7280] mt-0.5 tabular-nums truncate">
              单号 {{ appointment.orderNo }} · {{ appointment.startTime?.slice(0, 5) }} - {{ appointment.endTime?.slice(0, 5) }}
            </div>
          </div>
        </div>
      </template>

      <template v-if="appointment">
        <!-- PINNED NON-COLLAPSIBLE TOP SAFETY ALERT ZONE -->
        <section
          class="shrink-0 px-5 py-4 border-b border-borderWarm"
          :class="hasHighAlert ? 'bg-[#FFF5F2]' : 'bg-[#FAF9F6]'"
        >
          <!-- Pet Summary Strip -->
          <div class="flex items-center gap-3 mb-3">
            <n-avatar
              round
              :size="42"
              :src="appointment.petAvatarUrl || undefined"
              class="bg-brand-surface text-brand font-bold shrink-0 border border-borderWarm"
            >
              {{ (appointment.petName || '宠').slice(0, 1) }}
            </n-avatar>
            <div class="min-w-0 flex-1">
              <div class="flex flex-wrap items-center gap-1.5">
                <span class="text-sm font-bold text-[#1F2937]">
                  {{ appointment.petName || '未知爱宠' }}
                </span>
                <n-tag size="tiny" round :bordered="false" type="info">
                  {{ getEnumLabel(PET_SPECIES_LABELS, appointment.petSpecies) }}
                </n-tag>
                <span v-if="appointment.petBreed" class="text-xs text-[#4B5563]">
                  {{ appointment.petBreed }}
                </span>
                <span class="text-xs text-[#6B7280]">
                  · {{ getEnumLabel(PET_SIZE_SHORT_LABELS, appointment.petSizeLevel) }} / {{ getEnumLabel(COAT_TYPE_LABELS, appointment.petCoatType) }}
                </span>
              </div>
              <div
                v-if="appointment.ownerRemark"
                class="mt-1 text-xs text-[#6B7280] leading-snug"
              >
                <span class="font-medium text-[#374151]">主人备注：</span>{{ appointment.ownerRemark }}
              </div>
            </div>
          </div>

          <!-- Pet Alert Tags Area (Always visible, never collapsed) -->
          <div v-if="sortedAlertTags.length > 0" class="space-y-2 mb-3 max-h-[168px] overflow-y-auto pr-0.5">
            <div class="flex items-center gap-1.5 text-xs font-semibold text-[#C94B2F]">
              <ShieldAlert class="w-4 h-4 shrink-0" />
              <span>健康禁忌与洗护注意事项（共 {{ sortedAlertTags.length }} 项，请逐项核对）</span>
            </div>
            <div
              v-for="(tag, idx) in sortedAlertTags"
              :key="tag.id ?? `${tag.tagName}-${idx}`"
              class="rounded-xl border px-3 py-2 text-xs leading-relaxed"
              :class="alertCardClass(tag.severity)"
            >
              <div class="flex items-center gap-1.5 font-semibold">
                <AlertTriangle
                  v-if="normalizeSeverity(tag.severity) === 'HIGH'"
                  class="w-3.5 h-3.5 shrink-0"
                />
                <AlertCircle
                  v-else-if="normalizeSeverity(tag.severity) === 'MEDIUM'"
                  class="w-3.5 h-3.5 shrink-0"
                />
                <Info v-else class="w-3.5 h-3.5 shrink-0" />
                <span>[{{ ALERT_SEVERITY_LABELS[normalizeSeverity(tag.severity)] }}] {{ tag.tagName }}</span>
              </div>
              <div v-if="tag.description" class="mt-0.5 opacity-90 pl-5">
                {{ tag.description }}
              </div>
            </div>
          </div>

          <!-- Calm Green Banner when no known alert tags -->
          <div
            v-else
            class="mb-3 rounded-xl border border-[#A7F3D0] bg-[#ECFDF5] px-3.5 py-2.5 flex items-center gap-2 text-xs text-[#065F46]"
          >
            <ShieldCheck class="w-4 h-4 shrink-0 text-[#10B981]" />
            <span class="font-medium">无已知特殊健康禁忌</span>
            <span class="text-[#047857]/80">· 仍请结合实况与主人口头交代仔细完成初检</span>
          </div>

          <!-- Mandatory Safety Confirmation Checkbox -->
          <div
            class="rounded-xl border-2 px-3.5 py-2.5 transition-colors select-none"
            :class="
              form.alertConfirmed
                ? 'bg-brand-surface/70 border-brand text-[#134E4A]'
                : 'bg-white border-[#F59E0B] text-[#92400E]'
            "
          >
            <n-checkbox v-model:checked="form.alertConfirmed" class="w-full">
              <span
                class="text-[13px] font-semibold leading-snug"
                :class="form.alertConfirmed ? 'text-[#134E4A]' : 'text-[#92400E]'"
              >
                我已逐项核对宠物健康禁忌及主人口头交代事项
              </span>
            </n-checkbox>
            <div
              v-if="!form.alertConfirmed"
              class="text-[11px] text-[#B45309] mt-1 pl-6"
            >
              安全强制护栏：勾选确认后方可解锁底部初检提交操作
            </div>
          </div>
        </section>

        <!-- SCROLLABLE MIDDLE CHECKUP FORM -->
        <div class="flex-1 overflow-y-auto px-5 py-4 space-y-5 bg-white">
          <!-- Revision Guidance Callout -->
          <div
            v-if="isReviseMode"
            class="rounded-xl border border-[#F59E0B] bg-[#FFFBEB] px-4 py-3 flex items-start gap-2.5 text-xs text-[#92400E] leading-relaxed"
          >
            <AlertTriangle class="w-4 h-4 text-[#F59E0B] shrink-0 mt-0.5" />
            <div>
              <div class="font-semibold text-[#B45309] mb-0.5">驳回后修订初检单</div>
              <div>
                管理员已驳回原初检中止申请，以下已为您自动预填原初检记录。请重新核验爱宠体况后修订提交，若确认适宜洗护将直接进入洗浴阶段。
              </div>
            </div>
          </div>

          <!-- 4-Dimension Structured Radio Chip Groups -->
          <div class="space-y-4">
            <div class="flex items-center gap-1.5 text-sm font-bold text-[#1F2937]">
              <ClipboardCheck class="w-4 h-4 text-brand" />
              <span>四维体况结构化初检</span>
            </div>

            <!-- 1. Skin -->
            <div>
              <div class="text-xs font-semibold text-[#374151] mb-2">1. 皮肤状态</div>
              <div class="flex flex-wrap gap-2">
                <button
                  v-for="opt in SKIN_OPTIONS"
                  :key="opt.value"
                  type="button"
                  class="px-3 py-1.5 rounded-lg border text-xs transition-all cursor-pointer"
                  :class="chipButtonClass(form.skinStatus === opt.value, opt.level)"
                  @click="form.skinStatus = opt.value"
                >
                  {{ opt.label }}
                </button>
              </div>
            </div>

            <!-- 2. Ear -->
            <div>
              <div class="text-xs font-semibold text-[#374151] mb-2">2. 耳道状态</div>
              <div class="flex flex-wrap gap-2">
                <button
                  v-for="opt in EAR_OPTIONS"
                  :key="opt.value"
                  type="button"
                  class="px-3 py-1.5 rounded-lg border text-xs transition-all cursor-pointer"
                  :class="chipButtonClass(form.earStatus === opt.value, opt.level)"
                  @click="form.earStatus = opt.value"
                >
                  {{ opt.label }}
                </button>
              </div>
            </div>

            <!-- 3. Coat -->
            <div>
              <div class="text-xs font-semibold text-[#374151] mb-2">3. 毛发状态</div>
              <div class="flex flex-wrap gap-2">
                <button
                  v-for="opt in COAT_OPTIONS"
                  :key="opt.value"
                  type="button"
                  class="px-3 py-1.5 rounded-lg border text-xs transition-all cursor-pointer"
                  :class="chipButtonClass(form.coatStatus === opt.value, opt.level)"
                  @click="form.coatStatus = opt.value"
                >
                  {{ opt.label }}
                </button>
              </div>
            </div>

            <!-- 4. Mood -->
            <div>
              <div class="text-xs font-semibold text-[#374151] mb-2">4. 情绪应激</div>
              <div class="flex flex-wrap gap-2">
                <button
                  v-for="opt in MOOD_OPTIONS"
                  :key="opt.value"
                  type="button"
                  class="px-3 py-1.5 rounded-lg border text-xs transition-all cursor-pointer"
                  :class="chipButtonClass(form.moodStatus === opt.value, opt.level)"
                  @click="form.moodStatus = opt.value"
                >
                  {{ opt.label }}
                </button>
              </div>
            </div>
          </div>

          <!-- Dynamic Abnormality Callout Banner -->
          <div
            v-if="hasAbnormality"
            class="rounded-xl border border-[#F5B7A8] bg-[#FEF6EE] px-4 py-3 flex items-start gap-2.5 text-xs text-[#9A3412] leading-relaxed"
          >
            <AlertTriangle class="w-4 h-4 text-[#E76F51] shrink-0 mt-0.5" />
            <div>
              <div class="font-semibold text-[#C94B2F] mb-0.5">健康异常联动预警</div>
              <div>
                检测到健康异常项，提交后将自动同步宠物健康档案并向宠物主与管理员发送预警通知，请填写具体检查描述并建议拍照留证。
              </div>
            </div>
          </div>

          <!-- Weight Input -->
          <div class="pt-1 border-t border-borderWarm">
            <label class="flex items-center gap-1.5 text-xs font-semibold text-[#374151] mb-2">
              <Scale class="w-3.5 h-3.5 text-brand" />
              <span>当次实测体重（kg，选填）</span>
            </label>
            <n-input-number
              v-model:value="form.weightKg"
              :min="0.1"
              :max="120"
              :step="0.1"
              :precision="2"
              clearable
              placeholder="例如 8.50"
              class="w-full"
              :style="{ maxWidth: '224px' }"
            >
              <template #suffix>kg</template>
            </n-input-number>
            <div class="mt-1.5 text-xs text-[#6B7280]">
              填写后将自动同步至宠物健康体重趋势图
            </div>
          </div>

          <!-- Findings Textarea -->
          <div>
            <label class="flex items-center justify-between text-xs font-semibold text-[#374151] mb-2">
              <span>
                初检描述与处理说明
                <span v-if="hasAbnormality" class="text-[#E76F51] ml-0.5">*（异常项必填）</span>
                <span v-else class="text-[#9CA3AF] font-normal ml-1">（选填，中止洗护时必填）</span>
              </span>
            </label>
            <n-input
              v-model:value="form.findings"
              type="textarea"
              :rows="3"
              :maxlength="500"
              show-count
              :status="findingsError ? 'error' : undefined"
              :placeholder="
                hasAbnormality
                  ? '请具体描述异常部位、严重程度、与宠物主沟通情况及洗护注意事项...'
                  : '可补充本次到店皮肤/毛发观察情况或特别嘱咐（若判定不适宜洗护请务必说明原因）'
              "
            />
            <div v-if="findingsError" class="mt-1 text-xs text-[#E76F51]">
              {{ findingsError }}
            </div>
          </div>

          <!-- Checkup Evidence Photos -->
          <div>
            <label class="flex items-center gap-1.5 text-xs font-semibold text-[#374151] mb-2">
              <Camera class="w-3.5 h-3.5 text-brand" />
              <span>初检实拍留证照片（0~6 张）</span>
            </label>
            <ImageUploader
              v-model="form.photoUrls"
              biz-type="checkup"
              :max-count="6"
              :disabled="submitting"
              :hint="
                hasAbnormality
                  ? '强烈建议上传异常部位实拍图，留证并同步归档至宠物健康档案（最多 6 张）'
                  : '支持 JPG / JPEG / PNG / WEBP，单张不超过 5MB，最多 6 张'
              "
            />
          </div>
        </div>
      </template>

      <template #footer>
        <div class="w-full flex flex-col-reverse sm:flex-row items-stretch sm:items-center justify-between gap-2.5">
          <n-button
            type="error"
            secondary
            :disabled="!canSubmit"
            :loading="submitting && submitMode === 'abort'"
            @click="handleAbortClick"
          >
            不适宜洗护（申请中止退款）
          </n-button>
          <n-button
            type="primary"
            :disabled="!canSubmit"
            :loading="submitting && submitMode === 'continue'"
            @click="handleContinueSubmit"
          >
            <template #icon>
              <CheckCircle2 class="w-4 h-4" />
            </template>
            适宜继续洗护并开始洗浴
          </n-button>
        </div>
      </template>
    </n-drawer-content>
  </n-drawer>
</template>
