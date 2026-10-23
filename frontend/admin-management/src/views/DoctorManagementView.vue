<template>
  <div>
    <div class="content-header fade-in">
      <h2>医生管理</h2>
      <p>管理全院医生信息与出诊状态</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <el-input v-model="searchQuery" placeholder="搜索医生姓名…" clearable style="width:200px" />
        <el-select v-model="deptFilter" style="width:140px">
          <el-option value="all" label="全部科室" />
          <el-option v-for="d in departments" :key="d" :value="d" :label="d" />
        </el-select>
        <el-select v-model="titleFilter" style="width:130px">
          <el-option value="all" label="全部职称" />
          <el-option value="主任医师" label="主任医师" />
          <el-option value="副主任医师" label="副主任医师" />
          <el-option value="主治医师" label="主治医师" />
          <el-option value="主管检验师" label="主管检验师" />
        </el-select>
        <span class="record-count">共 {{ filteredDoctors.length }} 位医生</span>
        <el-button type="primary" size="small" @click="openAddModal">+ 新增医生</el-button>
      </div>

      <div class="table-wrapper">
        <el-table :data="filteredDoctors" stripe style="width:100%">
          <el-table-column prop="doctorAccountId" label="医生 ID" width="90" />
          <el-table-column prop="name" label="医生姓名" width="120">
            <template #default="{ row }"><strong>{{ row.name }}</strong></template>
          </el-table-column>
          <el-table-column prop="departmentName" label="所属科室" width="120" />
          <el-table-column prop="title" label="职称" width="120" />
          <el-table-column prop="username" label="账号" min-width="120" />
          <el-table-column prop="roleName" label="角色" width="100">
            <template #default="{ row }"><el-tag type="primary" size="small">{{ row.roleName || '医生' }}</el-tag></template>
          </el-table-column>
          <el-table-column label="出诊状态" width="100">
            <template #default="{ row }">
              <el-tag :type="row.enabled ? 'success' : 'info'" size="small">{{ row.enabled ? '出诊中' : '停诊' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="160" fixed="right">
            <template #default="{ row }">
              <el-button size="small" @click="openEditModal(row)">编辑</el-button>
              <el-button v-if="row.enabled" size="small" type="warning" plain @click="toggleDoctorStatus(row)">停用</el-button>
              <el-button v-else size="small" type="success" plain @click="toggleDoctorStatus(row)">启用</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <el-dialog v-model="modalOpen" :title="editingDoctor ? '编辑医生' : '新增医生'" width="500px">
      <el-form label-position="top">
        <el-form-item label="医生姓名" required>
          <el-input v-model="form.name" placeholder="请输入姓名" />
        </el-form-item>
        <el-form-item label="账号" required>
          <el-input v-model="form.username" placeholder="登录账号" />
        </el-form-item>
        <el-form-item v-if="!editingDoctor" label="密码" required>
          <el-input v-model="form.password" type="password" placeholder="设置登录密码" show-password />
        </el-form-item>
        <el-form-item v-else label="密码">
          <el-input v-model="form.password" type="password" placeholder="留空则不修改密码" show-password />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="所属科室" required>
              <el-select v-model="form.departmentName" style="width:100%">
                <el-option v-for="d in departments" :key="d" :value="d" :label="d" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="职称" required>
              <el-select v-model="form.title" style="width:100%">
                <el-option value="主任医师" label="主任医师" />
                <el-option value="副主任医师" label="副主任医师" />
                <el-option value="主治医师" label="主治医师" />
                <el-option value="住院医师" label="住院医师" />
                <el-option value="主管检验师" label="主管检验师" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="角色" required>
          <el-select v-model="form.roleId" style="width:100%">
            <el-option v-for="r in roleOptions" :key="r.roleId" :value="r.roleId" :label="r.roleName" />
          </el-select>
        </el-form-item>
        <el-form-item label="关联医生 ID">
          <el-input-number v-model="form.linkedDoctorId" :min="0" style="width:100%" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="closeModal">取消</el-button>
        <el-button type="primary" @click="saveDoctor">{{ editingDoctor ? '保存' : '创建' }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { useDoctorAccounts } from '@/composables/useUsers'
import { useDepartments } from '@/composables/useDepartments'
import { useRbacRoles } from '@/composables/useRbac'

const { doctors, fetchDoctors, saveDoctor: saveDoctorApi, toggleDoctorStatus: toggleDoctorStatusApi } = useDoctorAccounts()
const { items: deptItems, fetch: fetchDepts } = useDepartments()
const { items: rbacRoles, fetch: fetchRoles } = useRbacRoles()
onMounted(() => { fetchDoctors(); fetchDepts(); fetchRoles() })

const searchQuery = ref('')
const deptFilter = ref('all')
const titleFilter = ref('all')
const modalOpen = ref(false)
const editingDoctor = ref<any>(null)

const departments = computed(() => [...new Set(deptItems.value.map((d: any) => d.name))])
const roleOptions = computed(() => rbacRoles.value.filter((r: any) => r.enabled))
const form = ref({ name: '', username: '', password: '', departmentName: '神经内科', title: '主治医师', roleId: '', linkedDoctorId: 0 })

const filteredDoctors = computed(() => {
  return doctors.value.filter((d: any) => {
    if (searchQuery.value && !d.name.includes(searchQuery.value) && !d.username.includes(searchQuery.value)) return false
    if (deptFilter.value !== 'all' && d.departmentName !== deptFilter.value) return false
    if (titleFilter.value !== 'all' && d.title !== titleFilter.value) return false
    return true
  })
})

function openAddModal() {
  editingDoctor.value = null
  form.value = { name: '', username: '', password: '', departmentName: '神经内科', title: '主治医师', roleId: '', linkedDoctorId: 0 }
  modalOpen.value = true
}

function openEditModal(doc: any) {
  editingDoctor.value = doc
  form.value = { name: doc.name, username: doc.username, password: '', departmentName: doc.departmentName, title: doc.title, roleId: doc.roleId, linkedDoctorId: doc.linkedDoctorId || 0 }
  modalOpen.value = true
}

function closeModal() {
  modalOpen.value = false
  editingDoctor.value = null
}

async function saveDoctor() {
  if (!form.value.name || !form.value.username) return
  if (!editingDoctor.value && !form.value.password) {
    ElMessage.warning('新增医生必须设置密码')
    return
  }
  try {
    const data: any = { ...form.value }
    if (!data.password) delete data.password
    if (editingDoctor.value) {
      data.doctorAccountId = editingDoctor.value.doctorAccountId
    }
    await saveDoctorApi(data)
    if (editingDoctor.value) {
      Object.assign(editingDoctor.value, { name: form.value.name, username: form.value.username, departmentName: form.value.departmentName, title: form.value.title, roleId: form.value.roleId, linkedDoctorId: form.value.linkedDoctorId })
    } else {
      const role = roleOptions.value.find((r: any) => r.roleId === form.value.roleId)
      doctors.value.unshift({
        doctorAccountId: doctors.value.length + 1,
        username: form.value.username,
        name: form.value.name,
        roleId: form.value.roleId,
        roleName: role?.roleName || '',
        departmentName: form.value.departmentName,
        title: form.value.title,
        linkedDoctorId: form.value.linkedDoctorId,
        enabled: true,
      })
    }
    closeModal()
    ElMessage.success(editingDoctor.value ? '医生已更新' : '医生已创建')
  } catch {
    ElMessage.error('保存失败')
  }
}

function toggleDoctorStatus(doc: any) {
  const newEnabled = !doc.enabled
  toggleDoctorStatusApi({ doctorAccountId: doc.doctorAccountId, enabled: newEnabled }).then(() => {
    doc.enabled = newEnabled
    ElMessage.success(`医生已${newEnabled ? '启用' : '停用'}`)
  }).catch((err: any) => {
    ElMessage.error(err.message || '操作失败')
  })
}
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
</style>
