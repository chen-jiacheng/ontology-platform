<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { ontologyApi, type Ontology, type OntologyVersion, type VersionDiff } from '@/api/ontology'

const props = defineProps<{id: string}>()
const ontology = ref<Ontology>()
const versions = ref<OntologyVersion[]>([])
const from = ref('')
const to = ref('')
const diff = ref<VersionDiff>()
const loading = ref(false)
const canCompare = computed(() => from.value && to.value && from.value !== to.value)
const changeLabels: Record<string,string> = {ADDED:'新增',REMOVED:'删除',MODIFIED:'修改'}

async function load() {
  loading.value = true
  try {
    ;[ontology.value, versions.value] = await Promise.all([ontologyApi.get(props.id), ontologyApi.listVersions(props.id)])
    if (versions.value.length > 1) {
      to.value = versions.value[0]!.versionNo
      from.value = versions.value[1]!.versionNo
    }
  } catch { ElMessage.error('版本历史加载失败') } finally { loading.value = false }
}

async function compare() {
  if (!canCompare.value) return
  try { diff.value = await ontologyApi.diffVersions(props.id, from.value, to.value) }
  catch { ElMessage.error('版本差异加载失败') }
}

onMounted(load)
</script>

<template>
  <main class="analysis-shell" v-loading="loading">
    <header class="modeling-header">
      <span />
      <div class="modeling-title"><strong>{{ ontology?.name }} · 版本历史</strong><el-tag effect="plain">不可变发布版本</el-tag></div>
      <span />
    </header>
    <section class="analysis-content">
      <el-card shadow="never">
        <el-table :data="versions" border empty-text="尚无发布版本">
          <el-table-column prop="versionNo" label="版本" width="110" />
          <el-table-column prop="status" label="状态" width="110" />
          <el-table-column prop="changeSummary" label="变更说明" />
          <el-table-column prop="publishedBy" label="发布人" width="150" />
          <el-table-column label="发布时间" width="190"><template #default="s">{{ new Date(s.row.publishedAt).toLocaleString('zh-CN') }}</template></el-table-column>
        </el-table>
      </el-card>
      <el-card shadow="never" style="margin-top:20px">
        <template #header><strong>版本对比</strong></template>
        <el-form inline>
          <el-form-item label="基线"><el-select v-model="from" style="width:140px"><el-option v-for="v in versions" :key="v.id" :label="v.versionNo" :value="v.versionNo" /></el-select></el-form-item>
          <el-form-item label="目标"><el-select v-model="to" style="width:140px"><el-option v-for="v in versions" :key="v.id" :label="v.versionNo" :value="v.versionNo" /></el-select></el-form-item>
          <el-button type="primary" :disabled="!canCompare" @click="compare">比较</el-button>
        </el-form>
        <el-table v-if="diff" :data="diff.changes" border empty-text="两个版本无语义差异">
          <el-table-column prop="elementKind" label="元素类型" width="130" />
          <el-table-column prop="elementCode" label="稳定编码" />
          <el-table-column label="变更" width="100"><template #default="s"><el-tag>{{ changeLabels[s.row.changeType] ?? s.row.changeType }}</el-tag></template></el-table-column>
          <el-table-column prop="beforeName" label="变更前" />
          <el-table-column prop="afterName" label="变更后" />
        </el-table>
        <el-empty v-else description="请选择两个不同版本进行比较" :image-size="70" />
      </el-card>
    </section>
  </main>
</template>
