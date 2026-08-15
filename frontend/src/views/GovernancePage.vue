<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { ontologyApi, type AccessPolicy, type AuditLog } from '@/api/ontology'
const active = ref('policies'); const policies = ref<AccessPolicy[]>([]); const logs = ref<AuditLog[]>([]); const loading = ref(false)
const roleNames: Record<string,string> = {PLATFORM_ADMIN:'平台管理员',FINANCE_MODELER:'财务建模人员',FINANCE_REVIEWER:'财务审核人员',DATA_ENGINEER:'数据工程师',FINANCE_ANALYST:'财务分析人员'}
const operationNames: Record<string,string> = {VIEW:'查看',MODEL_EDIT:'模型编辑',SUBMIT_REVIEW:'提交审核',PUBLISH:'发布',MAP_DATA:'数据映射',ANALYZE:'智能分析',AUDIT_VIEW:'审计查看'}
function parseArray(value:string) { try { return JSON.parse(value) as string[] } catch { return [] } }
function operationLabel(code:string) { return operationNames[code] ?? code }
async function load(){loading.value=true;try{[policies.value,logs.value]=await Promise.all([ontologyApi.listAccessPolicies(),ontologyApi.listAuditLogs()])}catch{ElMessage.error('治理数据加载失败')}finally{loading.value=false}}
onMounted(load)
</script>

<template><main class="governance-page" v-loading="loading">
  <header class="page-header"><div><p class="eyebrow">平台治理</p><h1>权限与审计</h1><p class="subtitle">管理内部角色能力范围，追踪平台关键操作。</p></div><el-button @click="load">刷新</el-button></header>
  <el-alert title="平台使用内部 SSO 网关传递用户与角色；权限按本体、操作和组织范围校验。平台不面向商户开放。" type="info" :closable="false" show-icon />
  <el-tabs v-model="active" style="margin-top:22px">
    <el-tab-pane label="角色权限策略" name="policies"><div class="policy-grid"><el-card v-for="p in policies" :key="p.code" shadow="never"><template #header><div class="policy-title"><strong>{{ roleNames[p.subject_ref] ?? p.name }}</strong><el-tag type="success">{{ p.status }}</el-tag></div></template><p class="policy-code">{{ p.subject_ref }}</p><div class="operation-tags"><el-tag v-for="op in parseArray(p.operations_json)" :key="op" effect="plain">{{ operationLabel(op) }}</el-tag></div><el-divider /><small>范围：DEMO 环境 / FINANCE 组织</small></el-card></div></el-tab-pane>
    <el-tab-pane label="访问审计日志" name="audit"><el-table :data="logs" border><el-table-column prop="occurred_at" label="时间" width="190"/><el-table-column prop="actor_id" label="操作者" width="150"/><el-table-column label="操作" width="120"><template #default="s">{{ operationLabel(s.row.action_code) }}</template></el-table-column><el-table-column prop="resource_id" label="资源" min-width="300"/><el-table-column label="结果" width="100"><template #default="s"><el-tag :type="s.row.outcome_code==='SUCCESS'?'success':'danger'">{{ s.row.outcome_code }}</el-tag></template></el-table-column><el-table-column prop="duration_ms" label="耗时(ms)" width="100"/></el-table></el-tab-pane>
  </el-tabs>
</main></template>
