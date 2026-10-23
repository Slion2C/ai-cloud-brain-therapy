<template>
  <div>
    <div class="content-header fade-in">
      <h2>菜单管理</h2>
      <p>管理系统导航菜单树</p>
    </div>
    <div class="section-card">
      <div class="filter-bar">
        <span class="record-count">共 {{ flatMenus.length }} 个菜单项</span>
        <el-button type="primary" size="small" @click="openAddModal">+ 新增菜单</el-button>
      </div>
      <el-table :data="menus" row-key="menuId" default-expand-all stripe style="width:100%">
        <el-table-column prop="menuName" label="菜单名称" min-width="180" />
        <el-table-column prop="path" label="路径" width="180" />
        <el-table-column prop="icon" label="图标" width="80" />
        <el-table-column prop="sort" label="排序" width="60" />
        <el-table-column label="状态" width="70">
          <template #default="{ row }">
            <el-tag :type="row.enabled ? 'success' : 'info'" size="small">{{ row.enabled ? '启用' : '禁用' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="280" fixed="right">
          <template #default="{ row }">
            <div style="display:flex;gap:4px;flex-wrap:nowrap;">
              <el-button size="small" @click="openEditModal(row)">编辑</el-button>
              <el-button size="small" @click="openAddModal(row)">子菜单</el-button>
              <el-button v-if="row.enabled" size="small" type="warning" plain @click="toggleStatus(row)">禁用</el-button>
              <el-button v-else size="small" type="success" plain @click="toggleStatus(row)">启用</el-button>
              <el-button size="small" type="danger" plain @click="deleteMenu(row)">删除</el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>
    </div>
    <el-dialog v-model="dialogOpen" :title="editingItem ? '编辑菜单' : '新增菜单'" width="500px">
      <el-form label-position="top">
        <el-form-item label="上级菜单">
          <el-select v-model="form.parentId" style="width:100%" placeholder="留空为顶级菜单" clearable>
            <el-option v-for="m in flatMenus" :key="m.menuId" :value="m.menuId" :label="m.menuName" />
          </el-select>
        </el-form-item>
        <el-form-item label="菜单名称" required>
          <el-input v-model="form.menuName" placeholder="请输入菜单名称" />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="路由路径" required>
              <el-input v-model="form.path" placeholder="eg. /users" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="图标">
              <el-input v-model="form.icon" placeholder="图标名称" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="排序">
              <el-input-number v-model="form.sortOrder" :min="1" :max="999" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="启用">
              <el-switch v-model="form.enabled" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="dialogOpen = false">取消</el-button>
        <el-button type="primary" @click="saveItem">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useRbacMenus } from '@/composables/useRbac'
import type { RbacMenu } from '@/types'
import { ElMessage, ElMessageBox } from 'element-plus'

const { items: menus, fetch: fetchMenus, save: saveMenuApi } = useRbacMenus()

onMounted(() => {
  fetchMenus()
})
const dialogOpen = ref(false)
const editingItem = ref<RbacMenu | null>(null)
const form = ref<Partial<RbacMenu>>({})

const flatMenus = computed(() => {
  const result: RbacMenu[] = []
  function walk(items: RbacMenu[]) {
    for (const m of items) {
      result.push(m)
      if (m.children) walk(m.children)
    }
  }
  walk(menus.value)
  return result
})

function openAddModal(parent?: RbacMenu) {
  editingItem.value = null
  form.value = { menuName: '', path: '', icon: '', sortOrder: 1, enabled: true, parentId: parent?.menuId ?? null }
  dialogOpen.value = true
}

function openEditModal(item: RbacMenu) {
  editingItem.value = item
  form.value = { ...item, parentId: item.parentId ?? null }
  dialogOpen.value = true
}

async function saveItem() {
  try {
    await saveMenuApi(form.value)
    if (editingItem.value) {
      Object.assign(editingItem.value, form.value)
      ElMessage.success('菜单已更新')
    } else {
      const maxId = Math.max(...flatMenus.value.map(m => m.menuId), 0)
      const newItem: RbacMenu = {
        ...form.value as RbacMenu,
        menuId: maxId + 1,
      }
      if (newItem.parentId) {
        const parent = findMenuById(menus.value, newItem.parentId)
        if (parent) {
          if (!parent.children) parent.children = []
          parent.children.push(newItem)
        }
      } else {
        menus.value.push(newItem)
      }
      ElMessage.success('菜单已创建')
    }
    dialogOpen.value = false
  } catch {
    ElMessage.error('保存失败')
  }
}

function findMenuById(items: RbacMenu[], id: number): RbacMenu | null {
  for (const m of items) {
    if (m.menuId === id) return m
    if (m.children) {
      const found = findMenuById(m.children, id)
      if (found) return found
    }
  }
  return null
}

function toggleStatus(item: RbacMenu) {
  item.enabled = !item.enabled
  ElMessage.success(`菜单已${item.enabled ? '启用' : '禁用'}`)
}

function deleteMenu(item: RbacMenu) {
  if (item.children && item.children.length > 0) {
    ElMessage.warning('该菜单包含子菜单，无法删除')
    return
  }
  ElMessageBox.confirm(`确定删除菜单「${item.menuName}」吗？`, '确认删除', {
    confirmButtonText: '删除',
    cancelButtonText: '取消',
    type: 'warning',
  }).then(() => {
    removeMenu(menus.value, item.menuId)
    ElMessage.success('菜单已删除')
  }).catch(() => {
    // cancelled
  })
}

function removeMenu(items: RbacMenu[], menuId: number): boolean {
  const index = items.findIndex(m => m.menuId === menuId)
  if (index >= 0) {
    items.splice(index, 1)
    return true
  }
  for (const m of items) {
    if (m.children && removeMenu(m.children, menuId)) return true
  }
  return false
}
</script>


<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
</style>
