<script setup lang="ts">
import { ref, computed, watch } from 'vue'
import { ElUpload, ElButton, ElIcon, ElImage, ElImageViewer, ElMessage, ElPopconfirm } from 'element-plus'
import { UploadFilled, Delete, Document } from '@element-plus/icons-vue'
import { useExamAttachment } from '@/composables/useExamAttachment'
import type { ExamAttachmentFileType, ExamAttachmentItem } from '@/types'

const props = withDefaults(defineProps<{
  orderId: number
  fileType?: ExamAttachmentFileType
  disabled?: boolean
  accept?: string
  maxSizeMb?: number
}>(), {
  disabled: false,
  accept: 'image/jpeg,image/png,image/webp,application/pdf',
  maxSizeMb: 50,
})

const emit = defineEmits<{
  (e: 'change', items: ExamAttachmentItem[]): void
}>()

const { uploadAttachment, fetchExamAttachments, deleteExamAttachment } = useExamAttachment()

const attachments = ref<ExamAttachmentItem[]>([])
const uploading = ref(false)
const viewerVisible = ref(false)
const viewerUrls = ref<string[]>([])
const viewerIndex = ref(0)

const acceptList = computed(() => props.accept.split(',').map(s => s.trim()).filter(Boolean))

async function refresh() {
  if (!props.orderId) return
  try {
    attachments.value = await fetchExamAttachments({ orderId: props.orderId })
    emit('change', attachments.value)
  } catch (err: any) {
    ElMessage.error(err?.message || '加载附件失败')
  }
}

watch(() => props.orderId, () => {
  attachments.value = []
  refresh()
}, { immediate: true })

function validate(file: File): boolean {
  if (!acceptList.value.includes(file.type)) {
    ElMessage.warning(`不支持的文件类型: ${file.type || '未知'}`)
    return false
  }
  if (file.size > props.maxSizeMb * 1024 * 1024) {
    ElMessage.warning(`文件超过 ${props.maxSizeMb}MB`)
    return false
  }
  return true
}

async function handleRequest(options: any) {
  const file: File = options.file
  if (!validate(file)) return
  uploading.value = true
  try {
    const saved = await uploadAttachment(file, { orderId: props.orderId, fileType: props.fileType })
    attachments.value = [saved, ...attachments.value]
    emit('change', attachments.value)
    ElMessage.success('上传成功')
  } catch (err: any) {
    ElMessage.error(err?.message || '上传失败')
  } finally {
    uploading.value = false
  }
}

async function handleDelete(item: ExamAttachmentItem) {
  try {
    await deleteExamAttachment(item.id)
    attachments.value = attachments.value.filter(a => a.id !== item.id)
    emit('change', attachments.value)
    ElMessage.success('已删除')
  } catch (err: any) {
    ElMessage.error(err?.message || '删除失败')
  }
}

function isImage(item: ExamAttachmentItem): boolean {
  return item.mimeType.startsWith('image/')
}

function openViewer(item: ExamAttachmentItem) {
  const imageAttachments = attachments.value.filter(isImage)
  viewerUrls.value = imageAttachments.map(a => a.downloadUrl)
  viewerIndex.value = Math.max(0, imageAttachments.findIndex(a => a.id === item.id))
  viewerVisible.value = true
}

function formatSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`
}

defineExpose({ refresh })
</script>

<template>
  <div class="attachment-uploader">
    <el-upload
      :http-request="handleRequest"
      :show-file-list="false"
      :accept="accept"
      :multiple="true"
      :disabled="disabled || uploading || !orderId"
      drag
    >
      <el-icon class="upload-icon"><UploadFilled /></el-icon>
      <div class="upload-text">
        拖拽或点击上传检查影像
      </div>
      <div class="upload-hint">
        支持 JPG / PNG / WebP / PDF，单文件不超过 {{ maxSizeMb }}MB
      </div>
    </el-upload>

    <div v-if="attachments.length" class="attachment-grid">
      <div v-for="item in attachments" :key="item.id" class="attachment-card">
        <div class="attachment-thumb" @click="isImage(item) && openViewer(item)">
          <el-image
            v-if="isImage(item)"
            :src="item.downloadUrl"
            fit="cover"
            loading="lazy"
          />
          <el-icon v-else class="file-icon"><Document /></el-icon>
        </div>
        <div class="attachment-info">
          <div class="attachment-name" :title="item.originalName">{{ item.originalName }}</div>
          <div class="attachment-meta">
            <span>{{ item.fileType }}</span>
            <span>{{ formatSize(item.sizeBytes) }}</span>
          </div>
        </div>
        <div class="attachment-actions">
          <el-button
            v-if="!isImage(item)"
            link
            type="primary"
            tag="a"
            :href="item.downloadUrl"
            target="_blank"
          >
            查看
          </el-button>
          <el-popconfirm
            title="确定删除该附件？"
            confirm-button-text="删除"
            cancel-button-text="取消"
            @confirm="handleDelete(item)"
          >
            <template #reference>
              <el-button link type="danger" :icon="Delete">删除</el-button>
            </template>
          </el-popconfirm>
        </div>
      </div>
    </div>

    <el-image-viewer
      v-if="viewerVisible"
      :url-list="viewerUrls"
      :initial-index="viewerIndex"
      @close="viewerVisible = false"
    />
  </div>
</template>

<style scoped>
.attachment-uploader {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.upload-icon {
  font-size: 40px;
  color: var(--el-color-primary);
}

.upload-text {
  font-size: 14px;
  color: var(--el-text-color-primary);
  margin-top: 8px;
}

.upload-hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  margin-top: 4px;
}

.attachment-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(180px, 1fr));
  gap: 12px;
}

.attachment-card {
  border: 1px solid var(--el-border-color);
  border-radius: 10px;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  background: var(--el-bg-color);
}

.attachment-thumb {
  width: 100%;
  aspect-ratio: 4 / 3;
  background: var(--el-fill-color-lighter);
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  overflow: hidden;
}

.attachment-thumb .el-image {
  width: 100%;
  height: 100%;
}

.file-icon {
  font-size: 48px;
  color: var(--el-text-color-secondary);
}

.attachment-info {
  padding: 8px 10px 4px;
}

.attachment-name {
  font-size: 13px;
  color: var(--el-text-color-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.attachment-meta {
  display: flex;
  gap: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  margin-top: 2px;
}

.attachment-actions {
  display: flex;
  gap: 4px;
  padding: 4px 10px 8px;
  justify-content: flex-end;
}
</style>
