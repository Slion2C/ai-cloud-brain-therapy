import {
  presignExamAttachment,
  uploadFileToPresignedUrl,
  confirmExamAttachment,
  fetchExamAttachments,
  deleteExamAttachment,
} from '@/api/client'
import type {
  ExamAttachmentFileType,
  ExamAttachmentItem,
} from '@/types'

export interface UploadOptions {
  orderId: number
  fileType?: ExamAttachmentFileType
  description?: string
}

async function uploadAttachment(file: File, options: UploadOptions): Promise<ExamAttachmentItem> {
  const presigned = await presignExamAttachment({
    orderId: options.orderId,
    fileType: options.fileType,
    originalName: file.name,
    mimeType: file.type || 'application/octet-stream',
    sizeBytes: file.size,
    description: options.description,
  })
  await uploadFileToPresignedUrl(presigned.uploadUrl, file, presigned.requiredContentType)
  return await confirmExamAttachment(presigned.attachmentId)
}

export function useExamAttachment() {
  return {
    uploadAttachment,
    fetchExamAttachments,
    deleteExamAttachment,
  }
}
