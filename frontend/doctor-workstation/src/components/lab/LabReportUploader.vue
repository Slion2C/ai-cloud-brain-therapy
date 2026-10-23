<template>
  <div class="lab-upload" :class="{ 'has-files': hasFiles, 'is-dragging': dragging, 'is-disabled': disabled }">
    <input ref="input" class="file-input" type="file" multiple accept="image/jpeg,image/png,image/webp,application/pdf" :disabled="disabled" aria-label="上传检验报告" @change="choose" />
    <button type="button" class="drop-zone" :disabled="disabled" @click="input?.click()" @dragenter.prevent="enter" @dragover.prevent="dragOver" @dragleave.prevent="leave" @drop.prevent="drop">
      <span v-if="uploading" class="lab-spinner" aria-hidden="true" />
      <svg v-else viewBox="0 0 48 48" width="44" height="44" fill="none" aria-hidden="true"><path d="M13 34H10a8 8 0 0 1-1-16 15 15 0 0 1 29-2 9 9 0 0 1 0 18h-3" fill="currentColor" opacity=".15"/><path d="M13 34H10a8 8 0 0 1-1-16 15 15 0 0 1 29-2 9 9 0 0 1 0 18h-3M24 39V21m-7 7 7-7 7 7" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"/></svg>
      <strong>{{ uploading ? '正在上传报告…' : dragging ? '松开以上传报告' : hasFiles ? '拖拽或点击继续上传报告' : '拖拽或点击上传检验报告' }}</strong>
      <span>支持 JPG / PNG / WebP / PDF，单文件不超过 50MB</span>
      <small v-if="!hasFiles&&!uploading">上传后可在此预览原始报告，并在右侧识别、核对指标</small>
    </button>
  </div>
</template>

<script setup lang="ts">
import {ref} from 'vue'
const props=defineProps<{hasFiles:boolean;disabled?:boolean;uploading?:boolean}>()
const emit=defineEmits<{upload:[files:File[]]}>()
const input=ref<HTMLInputElement>(),dragging=ref(false)
let depth=0
function enter(){if(!props.disabled){depth++;dragging.value=true}}
function leave(){depth=Math.max(0,depth-1);if(!depth)dragging.value=false}
function dragOver(event:DragEvent){if(event.dataTransfer)event.dataTransfer.dropEffect=props.disabled?'none':'copy'}
function drop(event:DragEvent){depth=0;dragging.value=false;if(!props.disabled&&event.dataTransfer?.files.length)emit('upload',Array.from(event.dataTransfer.files))}
function choose(event:Event){const target=event.target as HTMLInputElement;if(!props.disabled&&target.files?.length)emit('upload',Array.from(target.files));target.value=''}
</script>

<style scoped>
.file-input{display:none}
.lab-upload .drop-zone{width:100%;min-height:360px;padding:28px 20px;border:1px dashed var(--border);border-radius:8px;background:var(--bg);display:flex;flex-direction:column;align-items:center;justify-content:center;gap:10px;color:var(--accent);transition:border-color .15s,background .15s;cursor:pointer}
.drop-zone strong{font:500 14px/1.6 var(--font-body);color:var(--fg)}
.drop-zone span:not(.lab-spinner),.drop-zone small{font:400 12px/1.6 var(--font-body);color:var(--muted)}
.lab-upload:not(.is-disabled) .drop-zone:hover,.lab-upload.is-dragging .drop-zone{border-color:var(--accent);background:var(--accent-soft)}
.lab-upload .drop-zone:focus-visible{outline:2px solid var(--accent);outline-offset:3px}
.has-files .drop-zone{min-height:112px;padding:14px;gap:4px}.has-files svg{width:26px;height:26px}
@media(max-width:640px){.lab-upload:not(.has-files) .drop-zone{min-height:240px}}
</style>
