import { httpPost } from './http'
import type { UploadBizType } from '@/types/enums'
import type { UploadedFileResult } from '@/types/models'

export function uploadImage(
  file: File,
  bizType: UploadBizType | string = 'pet'
): Promise<UploadedFileResult> {
  const formData = new FormData()
  formData.append('file', file)
  formData.append('bizType', bizType)
  return httpPost<UploadedFileResult>('/files/upload', formData)
}
