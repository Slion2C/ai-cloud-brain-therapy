<template>
  <div>
    <div class="section-card mb-md">
      <div class="create-bar">
        <div class="create-avatar">王</div>
        <div class="create-info">
          <div class="create-name">王建国 <span class="create-meta">男 · 67 岁</span></div>
          <div class="create-complaint">主诉: 突发性头痛伴呕吐 2 小时</div>
        </div>
      </div>
    </div>

    <div class="section-card">
      <div class="section-title">检查/检验申请</div>
      <div class="section-body">
        <div class="exam-section">
          <div class="exam-group">
            <h4 class="exam-group-title">检验项目</h4>
            <div v-for="item in examCategories.lab" :key="item.id" class="exam-checkbox">
              <label>
                <input type="checkbox" :value="item.id" v-model="selectedLab" />
                {{ item.name }}
              </label>
            </div>
          </div>
          <div class="exam-group">
            <h4 class="exam-group-title">影像项目</h4>
            <div v-for="item in examCategories.imaging" :key="item.id" class="exam-checkbox">
              <label>
                <input type="checkbox" :value="item.id" v-model="selectedImaging" />
                {{ item.name }}
              </label>
            </div>
          </div>
        </div>
        <div class="form-group" style="margin-top:16px;">
          <label>备注</label>
          <input type="text" class="form-control" v-model="notes" placeholder="检查目的或注意事项" />
        </div>
      </div>
      <div class="form-footer">
        <button class="btn btn-secondary" @click="$router.back()">取消</button>
        <button class="btn btn-primary" @click="submitOrder" :disabled="selectedLab.length === 0 && selectedImaging.length === 0">
          {{ submitting ? '提交中...' : '确认开单' }}
        </button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">// @ts-nocheck
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { EXAM_CATEGORIES } from '@/data/mockData'

const router = useRouter()
const selectedLab = ref([])
const selectedImaging = ref([])
const notes = ref('')
const submitting = ref(false)
const examCategories = EXAM_CATEGORIES

function submitOrder() {
  if (selectedLab.value.length === 0 && selectedImaging.value.length === 0) return
  submitting.value = true
  setTimeout(() => {
    submitting.value = false
    router.push('/orders')
  }, 600)
}
</script>

<style scoped>
.create-bar { display: flex; align-items: center; gap: 12px; padding: 14px 20px; }
.create-avatar { width: 38px; height: 38px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); display: grid; place-items: center; font: 600 14px/1 var(--font-display); flex-shrink: 0; }
.create-info { flex: 1; min-width: 0; }
.create-name { font: 600 14px/1 var(--font-body); display: flex; align-items: center; flex-wrap: wrap; gap: 4px; }
.create-meta { font: 400 12px/1 var(--font-body); color: var(--muted); }
.create-complaint { font: 400 12px/1 var(--font-body); color: var(--muted); margin-top: 3px; }
.exam-section { display: grid; grid-template-columns: 1fr 1fr; gap: 20px; }
.exam-group-title { font: 600 13px/1 var(--font-body); color: var(--fg); margin-bottom: 10px; padding-bottom: 6px; border-bottom: 1px solid var(--border); }
.exam-checkbox { margin-bottom: 6px; }
.exam-checkbox label { display: flex; align-items: center; gap: 6px; font: 400 13px/1.4 var(--font-body); cursor: pointer; }
.form-footer { padding: 14px 20px; border-top: 1px solid var(--border); display: flex; gap: 10px; justify-content: flex-end; }
</style>
