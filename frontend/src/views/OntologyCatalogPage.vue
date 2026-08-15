<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ontologyApi, type Ontology } from '@/api/ontology'

const router = useRouter()
const loading = ref(false)
const items = ref<Ontology[]>([])
const editVisible = ref(false)
const editing = ref<Ontology | null>(null)
const editForm = ref({name: '', description: ''})
const formatDateTime = (value: string) => new Intl.DateTimeFormat('zh-CN', {
  year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hour12: false,
}).format(new Date(value)).replace(/\//g, '-')

async function load() {
  loading.value = true
  try {
    items.value = await ontologyApi.list()
  } catch {
    ElMessage.error('本体目录加载失败')
  } finally {
    loading.value = false
  }
}

async function removeOntology(item: Ontology) {
  try {
    await ElMessageBox.confirm(
      '删除“' + item.name + '”将级联删除草稿、版本、映射、权限策略和分析记录，且无法恢复。是否继续？',
      '删除本体',
      {type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消'},
    )
    await ontologyApi.delete(item.id)
    items.value = items.value.filter(current => current.id !== item.id)
    ElMessage.success('本体及关联数据已删除')
  } catch (error: any) {
    if (error !== 'cancel' && error !== 'close') {
      const detail = error?.response?.data?.detail || error?.response?.data?.message
      ElMessage.error(detail ? `本体删除失败：${detail}` : '本体删除失败')
    }
  }
}

function openEdit(item: Ontology) {
  editing.value = item
  editForm.value = {name: item.name, description: item.description || ''}
  editVisible.value = true
}

async function saveEdit() {
  if (!editing.value || !editForm.value.name.trim()) return ElMessage.warning('请输入本体名称')
  try {
    const updated = await ontologyApi.updateMetadata(editing.value.id, editForm.value)
    const index = items.value.findIndex(item => item.id === updated.id)
    if (index >= 0) items.value[index] = updated
    editVisible.value = false
    ElMessage.success('本体信息已更新')
  } catch (error: any) {
    ElMessage.error(error?.response?.data?.detail || '本体信息更新失败')
  }
}

onMounted(load)
</script>

<template>
  <main class="page-shell">
    <header class="page-header">
      <div>
        <p class="eyebrow">模型资产</p>
        <h1>本体建模</h1>
        <p class="subtitle">统一管理实体、属性、关系、指标口径和数仓映射。</p>
      </div>
      <el-button type="primary" size="large" @click="router.push('/ontologies/create')">创建本体</el-button>
    </header>

    <el-card v-loading="loading" shadow="never">
      <el-empty v-if="!loading && items.length === 0" description="尚未创建本体">
        <el-button type="primary" @click="router.push('/ontologies/create')">从模板创建</el-button>
      </el-empty>
      <el-table v-else :data="items">
        <el-table-column prop="name" label="名称" width="160" show-overflow-tooltip />
        <el-table-column prop="code" label="编码" width="150" />
        <el-table-column prop="domainCode" label="领域" width="140" />
        <el-table-column prop="status" label="状态" width="85" />
        <el-table-column label="更新时间" width="175" class-name="nowrap-cell">
          <template #default="scope">{{ formatDateTime(scope.row.updatedAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="530" align="left">
          <template #default="scope">
            <div class="table-actions">
              <el-button size="small" type="primary" @click="router.push(`/ontologies/${scope.row.id}/model`)">
                可视化建模
              </el-button>
              <el-button size="small" plain @click="router.push(`/ontologies/${scope.row.id}/mappings`)">
                数据源映射
              </el-button>
              <el-button size="small" plain @click="router.push(`/ontologies/${scope.row.id}/versions`)">
                版本管理
              </el-button>
              <el-button size="small" plain @click="openEdit(scope.row)">编辑本体</el-button>
              <el-button size="small" type="danger" plain @click="removeOntology(scope.row)">
                删除本体
              </el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
    <el-dialog v-model="editVisible" title="编辑本体" width="480px">
      <el-form label-position="top">
        <el-form-item label="本体名称" required><el-input v-model="editForm.name" maxlength="255" show-word-limit /></el-form-item>
        <el-form-item label="业务说明"><el-input v-model="editForm.description" type="textarea" :rows="3" maxlength="4000" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" @click="saveEdit">保存</el-button>
      </template>
    </el-dialog>
  </main>
</template>
