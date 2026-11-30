<script setup lang="ts">
import { computed, ref } from 'vue'
import { Eye, ImagePlus, Loader2, Trash2, X } from 'lucide-vue-next'
import { uploadImage } from '@/api/file'
import { discreteMessage } from '@/api/http'
import type { UploadBizType } from '@/types/enums'

const ALLOWED_EXT_REGEX = /\.(jpe?g|png|webp)$/i
const ALLOWED_MIME_TYPES = new Set(['image/jpeg', 'image/png', 'image/webp'])
const MAX_FILE_SIZE_BYTES = 5 * 1024 * 1024

const props = withDefaults(
  defineProps<{
    modelValue: string[]
    bizType: UploadBizType | string
    maxCount?: number
    disabled?: boolean
    hint?: string
  }>(),
  {
    maxCount: 6,
    disabled: false,
    hint: ''
  }
)

const emit = defineEmits<{
  'update:modelValue': [urls: string[]]
}>()

const fileInputRef = ref<HTMLInputElement | null>(null)
const uploadingCount = ref<number>(0)
const previewUrl = ref<string | null>(null)

const remainingSlots = computed<number>(() =>
  Math.max(0, props.maxCount - (props.modelValue?.length ?? 0))
)

const canAddMore = computed<boolean>(
  () => !props.disabled && remainingSlots.value > 0
)

function triggerSelect(): void {
  if (!canAddMore.value) return
  fileInputRef.value?.click()
}

function validateFile(file: File): string | null {
  if (!ALLOWED_EXT_REGEX.test(file.name)) {
    return `「${file.name}」格式不支持，仅支持 JPG/JPEG/PNG/WEBP 图片`
  }
  if (file.type && !ALLOWED_MIME_TYPES.has(file.type.toLowerCase())) {
    return `「${file.name}」文件类型不支持，仅支持 JPG/PNG/WEBP 图片`
  }
  if (file.size > MAX_FILE_SIZE_BYTES) {
    return `「${file.name}」超过 5MB 大小限制`
  }
  return null
}

async function handleFileChange(event: Event): Promise<void> {
  const input = event.target as HTMLInputElement
  const rawFiles = Array.from(input.files ?? [])
  input.value = ''

  if (rawFiles.length === 0) return

  const available = remainingSlots.value
  if (available <= 0) {
    discreteMessage.warning(`最多只能上传 ${props.maxCount} 张图片`)
    return
  }

  let selectedFiles = rawFiles
  if (rawFiles.length > available) {
    discreteMessage.warning(`最多还可上传 ${available} 张图片，已自动截取前 ${available} 张`)
    selectedFiles = rawFiles.slice(0, available)
  }

  const validFiles: File[] = []
  for (const file of selectedFiles) {
    const err = validateFile(file)
    if (err) {
      discreteMessage.warning(err)
    } else {
      validFiles.push(file)
    }
  }
  if (validFiles.length === 0) return

  uploadingCount.value += validFiles.length
  const nextUrls = [...(props.modelValue ?? [])]

  try {
    for (const file of validFiles) {
      try {
        const res = await uploadImage(file, props.bizType)
        if (res?.url) {
          nextUrls.push(res.url)
          emit('update:modelValue', [...nextUrls])
        }
      } catch {
        // Error toast already shown by Axios interceptor
      } finally {
        uploadingCount.value = Math.max(0, uploadingCount.value - 1)
      }
    }
  } catch {
    uploadingCount.value = 0
  }
}

function handleRemove(index: number): void {
  if (props.disabled) return
  const next = [...(props.modelValue ?? [])]
  next.splice(index, 1)
  emit('update:modelValue', next)
}
</script>

<template>
  <div class="w-full">
    <input
      ref="fileInputRef"
      type="file"
      accept=".jpg,.jpeg,.png,.webp,image/jpeg,image/png,image/webp"
      :multiple="maxCount > 1"
      class="hidden"
      @change="handleFileChange"
    />

    <div class="flex flex-wrap gap-3">
      <!-- Uploaded image thumbnails -->
      <div
        v-for="(url, idx) in modelValue"
        :key="`${url}-${idx}`"
        class="group relative w-24 h-24 rounded-xl overflow-hidden border border-borderWarm bg-[#FAF9F6] shrink-0"
      >
        <img
          :src="url"
          :alt="`已上传图片 ${idx + 1}`"
          class="w-full h-full object-cover cursor-pointer"
          @click="previewUrl = url"
        />

        <!-- Desktop hover action overlay -->
        <div
          class="absolute inset-0 bg-black/45 opacity-0 group-hover:opacity-100 transition-opacity flex items-center justify-center gap-2"
        >
          <button
            type="button"
            class="w-7 h-7 rounded-full bg-white/90 text-[#1F2937] hover:bg-white flex items-center justify-center border-0 cursor-pointer transition-transform hover:scale-105"
            aria-label="预览图片"
            @click="previewUrl = url"
          >
            <Eye class="w-3.5 h-3.5" />
          </button>
          <button
            v-if="!disabled"
            type="button"
            class="w-7 h-7 rounded-full bg-[#E76F51] text-white hover:bg-[#D65A3D] flex items-center justify-center border-0 cursor-pointer transition-transform hover:scale-105"
            aria-label="删除图片"
            @click="handleRemove(idx)"
          >
            <Trash2 class="w-3.5 h-3.5" />
          </button>
        </div>

        <!-- Mobile-accessible corner delete button -->
        <button
          v-if="!disabled"
          type="button"
          class="sm:hidden absolute top-1 right-1 w-5 h-5 rounded-full bg-black/60 text-white flex items-center justify-center border-0 cursor-pointer"
          aria-label="删除图片"
          @click.stop="handleRemove(idx)"
        >
          <X class="w-3 h-3" />
        </button>
      </div>

      <!-- Uploading placeholder tiles -->
      <div
        v-for="n in uploadingCount"
        :key="`uploading-${n}`"
        class="w-24 h-24 rounded-xl border border-dashed border-brand/50 bg-brand-surface/50 flex flex-col items-center justify-center text-brand shrink-0"
      >
        <Loader2 class="w-5 h-5 animate-spin mb-1" />
        <span class="text-[11px]">上传中...</span>
      </div>

      <!-- Upload trigger tile -->
      <button
        v-if="canAddMore && uploadingCount === 0"
        type="button"
        class="w-24 h-24 rounded-xl border border-dashed border-[#D5CFC6] hover:border-brand bg-[#FAF9F6] hover:bg-brand-surface/40 text-[#6B7280] hover:text-brand flex flex-col items-center justify-center gap-1 transition-all cursor-pointer shrink-0"
        @click="triggerSelect"
      >
        <ImagePlus class="w-5 h-5" />
        <span class="text-xs font-medium">上传图片</span>
        <span class="text-[10px] text-[#9CA3AF] tabular-nums">
          {{ modelValue.length }}/{{ maxCount }}
        </span>
      </button>
    </div>

    <div class="mt-2 text-xs text-[#9CA3AF]">
      {{ hint || `支持 JPG / JPEG / PNG / WEBP，单张不超过 5MB，最多 ${maxCount} 张` }}
    </div>

    <!-- Image Preview Modal -->
    <n-modal
      :show="Boolean(previewUrl)"
      preset="card"
      title="图片预览"
      class="max-w-[92vw] sm:max-w-[680px]"
      :bordered="false"
      @update:show="(val: boolean) => { if (!val) previewUrl = null }"
    >
      <div class="flex items-center justify-center bg-[#FAF9F6] rounded-xl p-2">
        <img
          v-if="previewUrl"
          :src="previewUrl"
          alt="大图预览"
          class="max-h-[70vh] max-w-full rounded-lg object-contain"
        />
      </div>
    </n-modal>
  </div>
</template>
