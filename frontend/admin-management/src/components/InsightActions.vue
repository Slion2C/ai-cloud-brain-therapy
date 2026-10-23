<template>
  <div class="ai-actions">
    <router-link v-if="insight.taskId" :to="{ path: '/ai/tasks', query: { task: insight.taskId } }" class="btn btn-outline btn-sm">查看任务</router-link>
    <template v-else-if="canOperate && insight.decision === 'PENDING'">
      <el-button type="primary" size="small" :loading="busy" @click="open">转为任务</el-button>
      <el-button size="small" :disabled="busy" @click="reject">暂不采纳</el-button>
    </template>
    <span v-else class="ai-muted">已不采纳</span>
    <router-link :to="insight.actionPath">查看业务 →</router-link>
  </div>
  <el-dialog v-model="visible" title="将建议转为管理任务" width="min(540px, 94vw)">
    <h3>{{ insight.title }}</h3><p class="ai-evidence">{{ insight.evidence }}</p>
    <el-form label-position="top" @submit.prevent>
      <el-form-item label="负责人" required><el-select v-model="ownerId" placeholder="选择管理员" style="width:100%"><el-option v-for="a in admins" :key="a.adminAccountId" :value="a.adminAccountId" :label="a.name || a.username" /></el-select></el-form-item>
      <el-form-item label="截止日期" required><el-date-picker v-model="dueDate" type="date" value-format="YYYY-MM-DD" :disabled-date="(d: Date) => localDate(d) < localDate()" /></el-form-item>
    </el-form>
    <template #footer><el-button @click="visible=false">取消</el-button><el-button type="primary" :loading="busy" :disabled="!ownerId || !dueDate" @click="create">创建任务</el-button></template>
  </el-dialog>
</template>
<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { intelligence, localDate, type Admin, type Insight } from '@/api/intelligence'
import { hasAdminPermission } from '@/auth/access'
const props = defineProps<{ insight: Insight }>()
const emit = defineEmits<{ changed: [] }>()
const visible = ref(false), busy = ref(false), admins = ref<Admin[]>([]), ownerId = ref<number>(), dueDate = ref(localDate())
const canOperate = hasAdminPermission('admin:ai:operate')
async function open() { busy.value = true; try { admins.value = await intelligence<Admin[]>('/task-owners'); visible.value = true } catch(e) { ElMessage.error((e as Error).message) } finally { busy.value = false } }
async function create() { busy.value = true; try { await intelligence('/tasks', { insightId: props.insight.id, ownerId: ownerId.value, dueDate: dueDate.value }); visible.value=false; ElMessage.success('任务已创建'); emit('changed') } catch(e) { ElMessage.error((e as Error).message) } finally { busy.value=false } }
async function reject() { busy.value = true; try { await intelligence(`/insights/${props.insight.id}/reject`, {}); emit('changed') } catch(e) { ElMessage.error((e as Error).message) } finally { busy.value=false } }
</script>
