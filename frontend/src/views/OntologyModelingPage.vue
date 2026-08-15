<script setup lang="ts">
import { computed, markRaw, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Background } from '@vue-flow/background'
import { Controls } from '@vue-flow/controls'
import { Handle, MarkerType, Position, VueFlow, type Edge, type Node, type NodeMouseEvent } from '@vue-flow/core'
import { ontologyApi, type Ontology, type OntologyObject, type PublicationRecord, type ValidationReport } from '@/api/ontology'

const props = defineProps<{id: string}>()
const ontology = ref<Ontology>()
const loading = ref(false)
const saving = ref(false)
const selectedKey = ref<string>()
const selectedRelationCode = ref<string>()
const selectedMetricCode = ref<string>()
const selectedPropertyCode = ref<string>()
const selectedName = ref('')
const validation = ref<ValidationReport>()
const objectDialogVisible = ref(false)
const relationDialogVisible = ref(false)
const metricDialogVisible = ref(false)
const reviewDialogVisible = ref(false)
const reviewRecord = ref<PublicationRecord>()
const reviewForm = reactive({version: '1.1.0', comment: '本体模型变更发布'})
const newObject = reactive({key: '', code: '', name: '', kind: 'ENTITY'})
const newRelation = reactive({code: '', name: '', source: '', target: '', sourceCardinality: 'MANY', targetCardinality: 'ONE'})
const propertyDraft = reactive({code: '', name: '', dataType: 'STRING', nullable: true})
const relationDraft = reactive({code: '', name: '', source: '', target: '', sourceCardinality: 'MANY', targetCardinality: 'ONE'})
const metricDraft = reactive({code: '', name: '', metricType: 'BASE', aggregationType: 'SUM', expression: '', factObject: '', timeGrain: 'MONTH'})
const newMetric = reactive({code: '', name: '', metricType: 'BASE', aggregationType: 'SUM', expression: '', factObject: '', timeGrain: 'MONTH'})
const sections = reactive({entities: true, properties: true, relations: true, metrics: false})
const expandedPropertyEntities = reactive(new Set<string>())
const focusRelations = ref(false)
const viewMode = ref<'table'|'entity'>('table')
let nameSaveTimer: ReturnType<typeof setTimeout> | undefined

const layeredPositions: Record<string,{x:number;y:number}> = {
  monthly_budget: {x: 30, y: 50},
  payment_daily: {x: 30, y: 360},
  business_line: {x: 340, y: 50},
  merchant: {x: 340, y: 300},
  region: {x: 340, y: 550},
  product: {x: 650, y: 100},
  channel: {x: 650, y: 350},
  currency: {x: 650, y: 600},
}

const objects = computed(() => ontology.value?.draftSnapshot.objects ?? [])
const selected = computed(() => objects.value.find(item => item.key === selectedKey.value))
const selectedRelation = computed(() => ontology.value?.draftSnapshot.relations.find(item => item.code === selectedRelationCode.value))
const selectedMetric = computed(() => ontology.value?.draftSnapshot.metrics.find(item => item.code === selectedMetricCode.value))
const selectedProperty = computed(() => selected?.value?.properties?.find((property: any) => property.code === selectedPropertyCode.value) as any)
const aliasDraft = ref('')
const aliasTarget = computed(() => {
  if (selectedMetric.value) return {element: selectedMetric.value.code, elementKind: 'METRIC', name: selectedMetric.value.name}
  if (selectedProperty.value && selected.value) return {element: `${selected.value.key}.${selectedProperty.value.code}`, elementKind: 'PROPERTY', name: selectedProperty.value.name}
  if (selected.value) return {element: selected.value.key, elementKind: 'OBJECT', name: selected.value.name}
  return undefined
})
const aliases = computed(() => {
  const target = aliasTarget.value
  if (!target) return [] as string[]
  const term = (ontology.value?.draftSnapshot as any).terms?.find((item: any) => item.element === target.element && (item.elementKind ?? 'METRIC') === target.elementKind)
  return (term?.values ?? []).map((value: any) => typeof value === 'string' ? value : String(value.term ?? '')).filter(Boolean)
})
const metricEntityKeys = computed(() => {
  const keys = new Set<string>()
  if (selectedMetric.value?.factObject) keys.add(String(selectedMetric.value.factObject))
  return keys
})
const metricPropertyCodes = computed(() => {
  const metric = selectedMetric.value
  if (!metric) return new Set<string>()
  const codes = new Set<string>([metric.code])
  const expression = typeof metric.expression === 'string' ? metric.expression : JSON.stringify(metric.expression ?? '')
  for (const match of expression.matchAll(/[a-z][a-z0-9_]*/g)) codes.add(match[0])
  const dependencies: Record<string, string[]> = {
    gross_profit: ['payment_income', 'channel_cost'],
    gross_margin: ['payment_income', 'channel_cost'],
    risk_loss: ['fraud_loss', 'credit_loss'],
    budget_gross_profit: ['budget_income', 'budget_channel_cost'],
    budget_achievement: ['payment_income', 'budget_income'],
  }
  for (const code of dependencies[metric.code] ?? []) codes.add(code)
  return codes
})
const visibleRelations = computed(() => {
  const relations = ontology.value?.draftSnapshot.relations ?? []
  if (!selectedKey.value) return relations
  return relations.filter(relation => relation.source === selectedKey.value || relation.target === selectedKey.value)
})
const nodes = computed<Node[]>(() => objects.value.map((object, index) => ({
  id: object.key,
  type: viewMode.value === 'table' ? 'ontologyEntity' : 'ontologyCircle',
  position: (viewMode.value === 'entity' ? layeredPositions[object.key] : (ontology.value?.draftSnapshot as any).canvas?.positions?.[object.key])
    ?? layeredPositions[object.key]
    ?? {x: 40 + (index % 3) * 280, y: 50 + Math.floor(index / 3) * 200},
  sourcePosition: Position.Right,
  targetPosition: Position.Left,
  data: markRaw({label: object.name, kind: object.kind, code: object.code, entityKey: object.key, metricPropertyCodes: metricPropertyCodes.value, properties: object.properties ?? [], expanded: expandedPropertyEntities.has(object.key)}),
  class: `ontology-flow-node kind-${object.kind.toLowerCase()} ${viewMode.value === 'entity' ? 'entity-circle-node' : ''} ${selectedRelation.value ? (selectedRelation.value.source === object.key || selectedRelation.value.target === object.key ? 'relation-endpoint' : 'relation-muted') : selectedMetric.value ? (metricEntityKeys.value.has(object.key) ? 'metric-endpoint' : 'relation-muted') : ''}`,
})))
const edges = computed<Edge[]>(() => (ontology.value?.draftSnapshot.relations ?? []).map(relation => {
  const relationSelected = selectedRelationCode.value === relation.code
  const connected = relationSelected || (!selectedRelationCode.value && !selectedMetric.value && (!selectedKey.value || relation.source === selectedKey.value || relation.target === selectedKey.value))
  const visible = !focusRelations.value || connected
  return {
    id: relation.code,
    source: relation.source,
    target: relation.target,
    type: 'bezier',
    pathOptions: {curvature: viewMode.value === 'entity' ? 0.42 : 0.3},
    label: selectedMetric.value ? relation.name : connected ? relation.name : '',
    markerEnd: {type: MarkerType.ArrowClosed, color: relationSelected ? '#e07924' : connected ? '#4476d9' : '#b5bfce', width: relationSelected ? 18 : 14, height: relationSelected ? 18 : 14},
    style: {stroke: relationSelected ? '#e07924' : connected ? '#4476d9' : '#9daabd', strokeWidth: relationSelected ? 4 : connected ? 2 : 1.2, opacity: visible ? (connected ? 1 : selectedRelationCode.value ? 0.16 : 0.42) : 0, transition: 'opacity .18s ease, stroke .18s ease'},
    interactionWidth: visible ? 16 : 0,
  }
}))

async function load() {
  loading.value = true
  try {
    ontology.value = await ontologyApi.get(props.id)
    if ((ontology.value.draftSnapshot as any).canvas?.layoutVersion !== 3) await resetLayout(false)
    // 默认不选中实体，保证初始状态展示全部关系；用户选择实体后再展开其属性和关联关系。
    selectedKey.value = undefined
    selectedName.value = ''
    selectedRelationCode.value = undefined
    selectedMetricCode.value = undefined
  } catch {
    ElMessage.error('本体草稿加载失败')
  } finally {
    loading.value = false
  }
}

function selectObject(object?: OntologyObject) {
  if (!object) return
  selectedRelationCode.value = undefined
  selectedMetricCode.value = undefined
  selectedPropertyCode.value = undefined
  selectedKey.value = object.key
  selectedName.value = object.name
}

function selectRelation(relation: any) {
  selectedRelationCode.value = relation.code
  selectedMetricCode.value = undefined
  selectedKey.value = undefined
  selectedPropertyCode.value = undefined
  Object.assign(relationDraft, {
    code: relation.code, name: relation.name, source: relation.source, target: relation.target,
    sourceCardinality: relation.sourceCardinality ?? 'MANY', targetCardinality: relation.targetCardinality ?? 'ONE',
  })
}

function selectProperty(code: string) {
  selectedPropertyCode.value = code
  selectedRelationCode.value = undefined
  selectedMetricCode.value = undefined
}

function toggleProperties(key: string) {
  if (expandedPropertyEntities.has(key)) expandedPropertyEntities.delete(key)
  else expandedPropertyEntities.add(key)
}

function selectMetric(metric: any) {
  selectedMetricCode.value = metric.code
  selectedRelationCode.value = undefined
  selectedKey.value = metric.factObject ? String(metric.factObject) : undefined
  selectedPropertyCode.value = undefined
  if (metric.factObject) expandedPropertyEntities.add(String(metric.factObject))
  Object.assign(metricDraft, {
    code: metric.code, name: metric.name, metricType: metric.metricType ?? 'BASE',
    aggregationType: metric.aggregationType ?? 'SUM', expression: typeof metric.expression === 'string' ? metric.expression : (metric.expression ? JSON.stringify(metric.expression) : ''),
    factObject: metric.factObject ?? '', timeGrain: metric.timeGrain ?? 'MONTH',
  })
}

function onNodeClick(event: NodeMouseEvent) {
  selectObject(objects.value.find(item => item.key === event.node.id))
}

function onEdgeClick(event: any) {
  const relation = ontology.value?.draftSnapshot.relations.find(item => item.code === event.edge.id)
  if (relation) selectRelation(relation)
}

function onConnect(connection: any) {
  const source = String(connection?.source || '')
  const target = String(connection?.target || '')
  if (!source || !target || source === target || !objects.value.some(item => item.key === source) || !objects.value.some(item => item.key === target)) return
  const sourceName = objects.value.find(item => item.key === source)?.name || source
  const targetName = objects.value.find(item => item.key === target)?.name || target
  const baseCode = `${source}_to_${target}`.replace(/[^a-z0-9_]/g, '_').slice(0, 120)
  const existingCodes = new Set((ontology.value?.draftSnapshot.relations ?? []).map(item => item.code))
  let code = baseCode
  let index = 2
  while (existingCodes.has(code)) code = `${baseCode}_${index++}`
  Object.assign(newRelation, {
    code,
    name: `${sourceName}关联${targetName}`,
    source,
    target,
    sourceCardinality: 'MANY',
    targetCardinality: 'ONE',
  })
  relationDialogVisible.value = true
}

async function saveSelected(showMessage = true) {
  if (!ontology.value || !selected.value || !selectedName.value.trim()) return
  if (selected.value.name === selectedName.value.trim()) return
  saving.value = true
  try {
    const payload = {...selected.value, name: selectedName.value.trim()}
    ontology.value = await ontologyApi.updateDraft(ontology.value.id, ontology.value.revision, [{
      commandId: crypto.randomUUID(),
      type: 'UPDATE_OBJECT',
      payload,
    }])
    selectObject(ontology.value.draftSnapshot.objects.find(item => item.key === payload.key))
    validation.value = undefined
    if (showMessage) ElMessage.success('实体已保存')
  } catch {
    ElMessage.error('保存失败，草稿可能已被其他人更新')
  } finally {
    saving.value = false
  }
}

async function onNodeDragStop(event: any) {
  if (viewMode.value === 'entity') return
  if (!ontology.value || !event?.node?.id || !event?.node?.position) return
  const currentCanvas = (ontology.value.draftSnapshot as any).canvas ?? {}
  const positions = {...(currentCanvas.positions ?? {}), [event.node.id]: event.node.position}
  await applyCommand('UPDATE_CANVAS', {...currentCanvas, positions}, '', false)
}

async function resetLayout(announce = true) {
  if (!ontology.value) return
  const currentCanvas = (ontology.value.draftSnapshot as any).canvas ?? {}
  const keys = objects.value.map(item => item.key)
  const keySet = new Set(keys)
  const relations = (ontology.value.draftSnapshot.relations ?? []).filter(r => keySet.has(r.source) && keySet.has(r.target))
  const incoming = new Map(keys.map(key => [key, 0]))
  const outgoing = new Map<string, string[]>(keys.map(key => [key, []]))
  relations.forEach(relation => {
    if (relation.source !== relation.target) {
      incoming.set(relation.target, (incoming.get(relation.target) ?? 0) + 1)
      outgoing.get(relation.source)?.push(relation.target)
    }
  })
  const level = new Map<string, number>()
  const queue = keys.filter(key => (incoming.get(key) ?? 0) === 0)
  queue.forEach(key => level.set(key, 0))
  for (let cursor = 0; cursor < queue.length; cursor++) {
    const source = queue[cursor]
    if (!source) continue
    for (const target of outgoing.get(source) ?? []) {
      level.set(target, Math.max(level.get(target) ?? 0, (level.get(source) ?? 0) + 1))
      incoming.set(target, (incoming.get(target) ?? 1) - 1)
      if (incoming.get(target) === 0) queue.push(target)
    }
  }
  // 环路中的节点按未处理顺序接在末端，保证布局始终可完成。
  const maxLevel = Math.max(0, ...Array.from(level.values()))
  keys.filter(key => !level.has(key)).forEach((key, index) => level.set(key, maxLevel + 1 + Math.floor(index / 4)))
  const columns = new Map<number, string[]>()
  keys.forEach(key => {
    const column = columns.get(level.get(key) ?? 0) ?? []
    column.push(key)
    columns.set(level.get(key) ?? 0, column)
  })
  const positions: Record<string, {x: number; y: number}> = {}
  columns.forEach((column, columnIndex) => {
    const columnHeight = column.length * 230
    const startY = Math.max(40, 420 - columnHeight / 2)
    column.forEach((key, rowIndex) => {
      positions[key] = {x: 60 + columnIndex * 430, y: startY + rowIndex * 230}
    })
  })
  if (await applyCommand('UPDATE_CANVAS', {...currentCanvas, positions, layoutVersion: 4}, '', false) && announce) ElMessage.success('已按关系拓扑重新整理画布')
}

async function applyCommand(type: string, payload: Record<string, unknown>, success: string, showMessage = true) {
  if (!ontology.value) return false
  saving.value = true
  try {
    ontology.value = await ontologyApi.updateDraft(ontology.value.id, ontology.value.revision, [{
      commandId: crypto.randomUUID(), type, payload,
    }])
    validation.value = undefined
    if (showMessage && success) ElMessage.success(success)
    return true
  } catch {
    ElMessage.error('保存失败，草稿可能已被其他人更新')
    return false
  } finally {
    saving.value = false
  }
}

async function createObject() {
  if (!newObject.name.trim() || !/^[a-z][a-z0-9_]{2,127}$/.test(newObject.code)) {
    ElMessage.warning('请填写名称和合法的小写稳定编码')
    return
  }
  const key = newObject.key || newObject.code
  const payload = {key, code: newObject.code, name: newObject.name.trim(), kind: newObject.kind, properties: []}
  if (await applyCommand('ADD_OBJECT', payload, '实体已添加')) {
    objectDialogVisible.value = false
    selectObject(ontology.value?.draftSnapshot.objects.find(item => item.key === key))
    Object.assign(newObject, {key: '', code: '', name: '', kind: 'ENTITY'})
  }
}

async function removeSelected() {
  if (!selected.value) return
  await ElMessageBox.confirm(`删除“${selected.value.name}”后，引用它的关系和指标会导致校验失败。`, '删除实体', {type: 'warning'})
  if (await applyCommand('REMOVE_OBJECT', {key: selected.value.key}, '实体已删除')) {
    selectObject(objects.value[0])
  }
}

async function addProperty() {
  if (!selected.value || !propertyDraft.name.trim() || !/^[a-z][a-z0-9_]{1,127}$/.test(propertyDraft.code)) {
    ElMessage.warning('请填写属性名称和合法编码')
    return
  }
  const properties = [...(selected.value.properties ?? [])]
  if (properties.some(item => item.code === propertyDraft.code)) {
    ElMessage.warning('属性编码已存在')
    return
  }
  properties.push({...propertyDraft})
  const payload = {...selected.value, name: selectedName.value.trim(), properties}
  if (await applyCommand('UPDATE_OBJECT', payload, '属性已添加')) {
    selectObject(ontology.value?.draftSnapshot.objects.find(item => item.key === payload.key))
    Object.assign(propertyDraft, {code: '', name: '', dataType: 'STRING', nullable: true})
  }
}

async function removeProperty(code: unknown) {
  if (!selected.value) return
  const payload = {...selected.value, properties: (selected.value.properties ?? []).filter(item => item.code !== code)}
  if (await applyCommand('UPDATE_OBJECT', payload, '属性已删除')) {
    selectObject(ontology.value?.draftSnapshot.objects.find(item => item.key === payload.key))
  }
}

async function createRelation() {
  if (!newRelation.name.trim() || !newRelation.source || !newRelation.target || !/^[a-z][a-z0-9_]{2,127}$/.test(newRelation.code)) {
    ElMessage.warning('请完整填写关系信息')
    return
  }
  const payload = {...newRelation, direction: 'DIRECTED', required: false}
  if (await applyCommand('ADD_RELATION', payload, '关系已添加')) {
    relationDialogVisible.value = false
    Object.assign(newRelation, {code: '', name: '', source: '', target: '', sourceCardinality: 'MANY', targetCardinality: 'ONE'})
  }
}

async function removeRelation(code: string) {
  if (await applyCommand('REMOVE_RELATION', {code}, '关系已删除')) {
    selectedRelationCode.value = undefined
    selectObject(objects.value[0])
  }
}

async function saveRelation() {
  if (!selectedRelation.value || !relationDraft.name.trim() || !relationDraft.source || !relationDraft.target) return
  const payload = {...selectedRelation.value, ...relationDraft, name: relationDraft.name.trim()}
  if (await applyCommand('UPDATE_RELATION', payload, '关系已保存')) {
    const updated = ontology.value?.draftSnapshot.relations.find(item => item.code === payload.code)
    if (updated) selectRelation(updated)
  }
}

async function saveMetric() {
  if (!selectedMetric.value || !metricDraft.name.trim() || !metricDraft.factObject) return
  const payload = {...selectedMetric.value, ...metricDraft, name: metricDraft.name.trim()}
  if (await applyCommand('UPSERT_METRIC', payload, '指标口径已保存')) {
    const updated = ontology.value?.draftSnapshot.metrics.find(item => item.code === payload.code)
    if (updated) selectMetric(updated)
  }
}

async function removeMetric() {
  const metric = selectedMetric.value
  if (!metric) return
  await ElMessageBox.confirm(
    `删除“${metric.name}”后，引用它的数据映射和已发布版本不会被自动修改，请确认当前草稿中的删除操作。`,
    '删除指标口径',
    {type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消'},
  )
  if (await applyCommand('REMOVE_METRIC', {code: metric.code}, '指标口径已删除')) {
    selectedMetricCode.value = undefined
    selectedPropertyCode.value = undefined
    selectedKey.value = objects.value[0]?.key
    if (selectedKey.value) selectObject(objects.value.find(item => item.key === selectedKey.value))
  }
}

async function createMetric() {
  if (!newMetric.name.trim() || !/^[a-z][a-z0-9_]{2,127}$/.test(newMetric.code) || !newMetric.factObject) {
    ElMessage.warning('请填写指标名称、合法编码和归属实体')
    return
  }
  if (ontology.value?.draftSnapshot.metrics.some(metric => metric.code === newMetric.code)) {
    ElMessage.warning('指标编码已存在')
    return
  }
  const payload = {...newMetric, name: newMetric.name.trim()}
  if (await applyCommand('UPSERT_METRIC', payload, '指标口径已添加')) {
    metricDialogVisible.value = false
    Object.assign(newMetric, {code: '', name: '', metricType: 'BASE', aggregationType: 'SUM', expression: '', factObject: objects.value.find(item => item.kind === 'FACT')?.key ?? objects.value[0]?.key ?? '', timeGrain: 'MONTH'})
    const created = ontology.value?.draftSnapshot.metrics.find(metric => metric.code === payload.code)
    if (created) selectMetric(created)
  }
}

async function saveAliases(values: string[]) {
  const target = aliasTarget.value
  if (!target) return false
  const payload = {element: target.element, elementKind: target.elementKind, type: 'SYNONYM', values}
  return applyCommand(values.length ? 'UPSERT_TERM' : 'REMOVE_TERM', payload, '同义词已保存')
}

async function addAlias() {
  const alias = aliasDraft.value.trim()
  if (!alias) return
  if (aliases.value.includes(alias)) { ElMessage.warning('该同义词已存在'); return }
  if (await saveAliases([...aliases.value, alias])) aliasDraft.value = ''
}

async function removeAlias(alias: string) {
  await saveAliases(aliases.value.filter((item: string) => item !== alias))
}

async function runValidation() {
  try {
    validation.value = await ontologyApi.validateDraft(props.id)
    if (validation.value.valid) ElMessage.success('结构校验通过')
    else ElMessage.error(`发现 ${validation.value.issues.length} 个问题`)
  } catch {
    ElMessage.error('校验执行失败')
  }
}

async function openReview() {
  if (!validation.value?.valid) await runValidation()
  if (!validation.value?.valid) return
  const records = await ontologyApi.listReviews(props.id)
  reviewRecord.value = records.find(item => item.status === 'IN_REVIEW')
  reviewDialogVisible.value = true
}

async function submitReview() {
  if (!ontology.value) return
  try {
    reviewRecord.value = await ontologyApi.submitReview(ontology.value.id, ontology.value.revision, reviewForm.version, reviewForm.comment)
    ElMessage.success('已提交审核，草稿已冻结')
  } catch {
    ElMessage.error('提交审核失败，请检查版本号或校验结果')
  }
}

async function approveReview() {
  if (!reviewRecord.value) return
  try {
    reviewRecord.value = await ontologyApi.decideReview(reviewRecord.value.id, 'APPROVE', '审核通过')
    ElMessage.success(`版本 ${reviewRecord.value.requestedVersion} 已发布`)
    reviewDialogVisible.value = false
    await load()
  } catch {
    ElMessage.error('发布失败')
  }
}

watch(selectedName, () => {
  if (nameSaveTimer) clearTimeout(nameSaveTimer)
  if (selected.value && selectedName.value.trim() && selectedName.value.trim() !== selected.value.name) {
    nameSaveTimer = setTimeout(() => saveSelected(false), 800)
  }
})
onUnmounted(() => { if (nameSaveTimer) clearTimeout(nameSaveTimer) })
onMounted(load)
</script>

<template>
  <main v-loading="loading" class="modeling-shell">
    <header class="modeling-header">
      <span />
      <div class="modeling-title">
        <strong>{{ ontology?.name ?? '加载中' }}</strong>
        <el-tag type="warning" effect="plain">草稿 r{{ ontology?.revision ?? 0 }}</el-tag>
      </div>
      <div class="header-actions">
        <span class="save-state">{{ saving ? '保存中' : '已保存' }}</span>
        <el-button @click="runValidation">运行校验</el-button>
        <el-button type="primary" @click="openReview">提交审核</el-button>
      </div>
    </header>
    <section class="modeling-grid" v-if="ontology">
      <aside class="resource-panel">
        <div class="ontology-element-legend"><span>本体核心元素</span><strong>实体</strong><i>·</i><strong>属性</strong><i>·</i><strong>关系</strong></div>
        <section class="resource-section">
          <div class="resource-heading"><button class="resource-toggle" @click="sections.entities=!sections.entities"><span>{{ sections.entities?'▾':'▸' }}</span><h3>实体</h3><em>{{ objects.length }}</em></button><el-button link type="primary" @click="objectDialogVisible = true">新增</el-button></div>
          <div v-show="sections.entities" class="resource-section-body"><button v-for="object in objects" :key="object.key" class="resource-item" :class="{active: selectedKey === object.key}" @click="selectObject(object)"><span>{{ object.name }}</span><small>{{ object.kind }}</small></button></div>
        </section>
        <section class="resource-section">
          <div class="resource-heading"><button class="resource-toggle" @click="sections.properties=!sections.properties"><span>{{ sections.properties?'▾':'▸' }}</span><h3>属性</h3><em>{{ selected?.properties?.length ?? 0 }}</em></button></div>
          <div v-show="sections.properties" class="resource-section-body"><p v-if="!selected" class="resource-empty">选择实体后查看属性</p><button v-for="property in selected?.properties??[]" :key="String(property.code)" class="property-resource-item" :class="{active:selectedPropertyCode===property.code}" @click="selectProperty(String(property.code))"><span><strong>{{ property.name }}</strong><small>{{ property.code }}</small></span><small>{{ property.dataType }}</small></button></div>
        </section>
        <section class="resource-section">
          <div class="resource-heading"><button class="resource-toggle" @click="sections.relations=!sections.relations"><span>{{ sections.relations?'▾':'▸' }}</span><h3>关系</h3><em>{{ visibleRelations.length }}</em></button><el-button link type="primary" @click="relationDialogVisible = true">新增</el-button></div>
          <div v-show="sections.relations" class="resource-section-body"><p v-if="selectedKey && !visibleRelations.length" class="resource-empty">当前实体暂无关系</p><button v-for="relation in visibleRelations" :key="relation.code" class="relation-item" :class="{active:selectedRelationCode===relation.code}" @click="selectRelation(relation)"><span><strong>{{ relation.name }}</strong><small>{{ relation.source }} → {{ relation.target }}</small></span></button></div>
        </section>
        <section class="resource-section">
          <div class="resource-heading"><button class="resource-toggle" @click="sections.metrics=!sections.metrics"><span>{{ sections.metrics?'▾':'▸' }}</span><h3>指标口径</h3><em>{{ ontology.draftSnapshot.metrics.length }}</em></button><el-button link type="primary" @click="newMetric.factObject=objects.find(item => item.kind === 'FACT')?.key ?? objects[0]?.key ?? ''; metricDialogVisible=true">新增</el-button></div>
          <div v-show="sections.metrics" class="resource-section-body"><button v-for="metric in ontology.draftSnapshot.metrics" :key="metric.code" class="metric-item" :class="{active:selectedMetricCode===metric.code}" @click="selectMetric(metric)"><span>{{ metric.name }}</span><small>{{ metric.metricType ?? 'BASE' }} · {{ metric.aggregationType ?? 'SUM' }}</small></button></div>
        </section>
      </aside>
      <section class="flow-canvas">
        <div class="canvas-toolbar">
          <el-button-group>
            <el-button size="small" :type="viewMode==='table'?'primary':'default'" @click="viewMode='table'">ER 表结构</el-button>
            <el-button size="small" :type="viewMode==='entity'?'primary':'default'" @click="viewMode='entity'">实体关系</el-button>
          </el-button-group>
          <el-switch v-model="focusRelations" active-text="只看选中关系" />
          <el-button size="small" @click="resetLayout">重新布局</el-button>
        </div>
        <VueFlow :key="viewMode" :nodes="nodes" :edges="edges" fit-view-on-init :connectable="true" @node-click="onNodeClick" @edge-click="onEdgeClick" @connect="onConnect" @node-drag-stop="onNodeDragStop">
          <Background :gap="22" :size="1" pattern-color="#c9d1df" />
          <Controls />
          <template #node-ontologyEntity="{ data }">
            <Handle type="target" :position="Position.Left" class="er-handle" />
            <div class="er-node-header">
              <span class="er-kind">{{ data.kind === 'FACT' ? '事实' : data.kind === 'DIMENSION' ? '维度' : '普通实体' }}</span>
              <strong>{{ data.label }}</strong>
              <small>{{ data.code }}</small>
            </div>
            <div class="er-field-list">
              <div v-for="(property,index) in data.properties" v-show="Number(index) < 4 || data.expanded" :key="property.code" class="er-field-row" :class="{ 'metric-property-highlight': selectedMetric && data.entityKey === selectedMetric.factObject && data.metricPropertyCodes.has(property.code) }">
                <span><b>{{ index === 0 ? 'PK' : '·' }}</b><span class="er-property-name"><strong>{{ property.name }}</strong><small>{{ property.code }}</small></span></span>
                <small>{{ property.dataType }}</small>
              </div>
              <button v-if="data.properties.length > 4" class="er-more-fields er-more-fields-button" @click.stop="toggleProperties(data.entityKey)">{{ data.expanded ? '收起属性' : `还有 ${data.properties.length - 4} 个属性` }}</button>
              <div v-if="!data.properties.length" class="er-more-fields">暂无属性</div>
            </div>
            <Handle type="source" :position="Position.Right" class="er-handle" />
          </template>
          <template #node-ontologyCircle="{ data }">
            <Handle type="target" :position="Position.Left" class="er-handle circle-handle" />
            <div class="entity-circle-content">
              <small>{{ data.kind === 'FACT' ? '事实实体' : data.kind === 'DIMENSION' ? '维度实体' : '普通实体' }}</small>
              <strong>{{ data.label }}</strong>
              <span>{{ data.code }}</span>
            </div>
            <Handle type="source" :position="Position.Right" class="er-handle circle-handle" />
          </template>
        </VueFlow>
      </section>
      <aside class="inspector-panel">
        <template v-if="selectedRelation">
          <p class="eyebrow">关系配置</p>
          <h2>{{ selectedRelation.name }}</h2>
          <el-form label-position="top">
            <el-form-item label="关系名称"><el-input v-model="relationDraft.name" /></el-form-item>
            <el-form-item label="稳定编码"><el-input :model-value="relationDraft.code" disabled /></el-form-item>
            <div class="form-grid"><el-form-item label="起点实体"><el-select v-model="relationDraft.source" style="width:100%"><el-option v-for="item in objects" :key="item.key" :label="item.name" :value="item.key" /></el-select></el-form-item><el-form-item label="终点实体"><el-select v-model="relationDraft.target" style="width:100%"><el-option v-for="item in objects" :key="item.key" :label="item.name" :value="item.key" /></el-select></el-form-item></div>
            <div class="form-grid"><el-form-item label="起点基数"><el-select v-model="relationDraft.sourceCardinality" style="width:100%"><el-option label="一" value="ONE"/><el-option label="多" value="MANY"/></el-select></el-form-item><el-form-item label="终点基数"><el-select v-model="relationDraft.targetCardinality" style="width:100%"><el-option label="一" value="ONE"/><el-option label="多" value="MANY"/></el-select></el-form-item></div>
            <div class="relation-summary"><span>{{ objects.find(o=>o.key===relationDraft.source)?.name }}</span><strong>{{ relationDraft.sourceCardinality==='ONE'?'1':'N' }} → {{ relationDraft.targetCardinality==='ONE'?'1':'N' }}</strong><span>{{ objects.find(o=>o.key===relationDraft.target)?.name }}</span></div>
            <div class="inspector-actions"><el-button type="primary" :loading="saving" @click="saveRelation">保存关系</el-button><el-button type="danger" plain @click="removeRelation(selectedRelation.code)">删除关系</el-button></div>
          </el-form>
          <el-divider />
          <el-alert title="画布已高亮当前关系及两端实体，可直接点击其他关系切换配置。" type="info" :closable="false" show-icon />
        </template>
        <template v-else-if="selectedMetric">
          <p class="eyebrow">指标口径配置</p>
          <h2>{{ selectedMetric.name }}</h2>
          <el-form label-position="top">
            <el-form-item label="指标名称"><el-input v-model="metricDraft.name" /></el-form-item>
            <el-form-item label="稳定编码"><el-input :model-value="metricDraft.code" disabled /></el-form-item>
            <div class="form-grid"><el-form-item label="指标类型"><el-select v-model="metricDraft.metricType" style="width:100%"><el-option label="基础指标" value="BASE"/><el-option label="派生指标" value="DERIVED"/></el-select></el-form-item><el-form-item label="时间粒度"><el-select v-model="metricDraft.timeGrain" style="width:100%"><el-option label="日" value="DAY"/><el-option label="月" value="MONTH"/><el-option label="年" value="YEAR"/></el-select></el-form-item></div>
            <div class="form-grid"><el-form-item label="聚合方式"><el-select v-model="metricDraft.aggregationType" style="width:100%"><el-option label="求和 SUM" value="SUM"/><el-option label="比率 RATIO" value="RATIO"/><el-option label="自定义 CUSTOM" value="CUSTOM"/></el-select></el-form-item><el-form-item label="归属实体"><el-select v-model="metricDraft.factObject" style="width:100%"><el-option v-for="item in objects" :key="item.key" :label="item.name" :value="item.key" /></el-select></el-form-item></div>
            <el-form-item label="计算表达式"><el-input v-model="metricDraft.expression" type="textarea" :rows="3" placeholder="基础指标可留空；派生指标填写受控表达式" /></el-form-item>
            <div class="inspector-actions"><el-button type="primary" :loading="saving" @click="saveMetric">保存指标口径</el-button><el-button type="danger" plain :loading="saving" @click="removeMetric">删除指标口径</el-button></div>
          </el-form>
          <el-divider content-position="left">同义词</el-divider>
          <section class="alias-manager"><p>规范名称：{{ aliasTarget?.name }}。这些别名会被归一到当前指标口径。</p><div class="alias-tags"><el-tag v-for="alias in aliases" :key="alias" closable @close="removeAlias(alias)">{{ alias }}</el-tag><span v-if="!aliases.length" class="resource-empty">尚未配置同义词</span></div><div class="alias-editor"><el-input v-model="aliasDraft" placeholder="例如：交易额" @keyup.enter="addAlias"/><el-button @click="addAlias">添加</el-button></div></section>
          <el-divider />
          <el-alert title="指标口径会随本体版本发布，问数和预测服务按此定义执行。" type="info" :closable="false" show-icon />
        </template>
        <template v-else>
        <p class="eyebrow">实体配置</p>
        <h2>{{ selected?.name }}</h2>
        <el-form v-if="selected" label-position="top">
          <el-form-item label="业务名称"><el-input v-model="selectedName" /><small>停止输入后自动保存</small></el-form-item>
          <el-form-item label="稳定编码"><el-input :model-value="selected.code" disabled /></el-form-item>
          <el-form-item label="实体类型"><el-input :model-value="selected.kind" disabled /></el-form-item>
          <div class="inspector-actions"><el-button type="primary" :loading="saving" @click="saveSelected">保存实体</el-button><el-button type="danger" plain @click="removeSelected">删除实体</el-button></div>
        </el-form>
        <el-divider content-position="left">属性</el-divider>
        <div v-for="property in selected?.properties ?? []" :key="String(property.code)" class="property-row">
          <span><strong>{{ property.name }}</strong><small>{{ property.code }} · {{ property.dataType }}</small></span>
          <el-button link type="danger" @click="removeProperty(property.code)">删除</el-button>
        </div>
        <div class="property-editor" v-if="selected">
          <el-input v-model="propertyDraft.name" placeholder="属性名称" />
          <el-input v-model="propertyDraft.code" placeholder="属性编码" />
          <el-select v-model="propertyDraft.dataType"><el-option v-for="type in ['STRING','INTEGER','DECIMAL','BOOLEAN','DATE','DATETIME']" :key="type" :label="type" :value="type" /></el-select>
          <el-button @click="addProperty">添加属性</el-button>
        </div>
        <el-divider content-position="left">同义词</el-divider>
        <section class="alias-manager" v-if="aliasTarget"><p>规范名称：{{ aliasTarget.name }}{{ selectedProperty ? '（当前属性）' : '（当前实体）' }}。多个业务名词都会归一到该元素。</p><div class="alias-tags"><el-tag v-for="alias in aliases" :key="alias" closable @close="removeAlias(alias)">{{ alias }}</el-tag><span v-if="!aliases.length" class="resource-empty">尚未配置同义词</span></div><div class="alias-editor"><el-input v-model="aliasDraft" placeholder="例如：红包金、批次类型" @keyup.enter="addAlias"/><el-button @click="addAlias">添加</el-button></div></section>
        <el-divider />
        <section v-if="validation" class="validation-summary">
          <el-alert :title="validation.valid ? '结构校验通过' : `发现 ${validation.issues.length} 个问题`" :type="validation.valid ? 'success' : 'error'" :closable="false" show-icon />
          <p v-for="issue in validation.issues" :key="`${issue.code}-${issue.elementCode}`">{{ issue.message }}</p>
        </section>
        <el-alert v-else title="修改后可运行结构校验" type="info" :closable="false" show-icon />
        </template>
      </aside>
    </section>
    <el-dialog v-model="objectDialogVisible" title="新增实体" width="480px">
      <el-form label-position="top">
        <el-form-item label="业务名称"><el-input v-model="newObject.name" /></el-form-item>
        <el-form-item label="稳定编码"><el-input v-model="newObject.code" /></el-form-item>
        <el-form-item label="实体类型"><el-select v-model="newObject.kind" style="width:100%"><el-option label="普通实体" value="ENTITY" /><el-option label="事实实体" value="FACT" /><el-option label="维度实体" value="DIMENSION" /></el-select></el-form-item>
      </el-form>
      <template #footer><el-button @click="objectDialogVisible=false">取消</el-button><el-button type="primary" @click="createObject">创建</el-button></template>
    </el-dialog>
    <el-dialog v-model="relationDialogVisible" title="新增关系" width="520px">
      <el-form label-position="top">
        <el-form-item label="关系名称"><el-input v-model="newRelation.name" /></el-form-item>
        <el-form-item label="稳定编码"><el-input v-model="newRelation.code" /></el-form-item>
        <div class="form-grid"><el-form-item label="起点实体"><el-select v-model="newRelation.source"><el-option v-for="item in objects" :key="item.key" :label="item.name" :value="item.key" /></el-select></el-form-item><el-form-item label="终点实体"><el-select v-model="newRelation.target"><el-option v-for="item in objects" :key="item.key" :label="item.name" :value="item.key" /></el-select></el-form-item></div>
      </el-form>
      <template #footer><el-button @click="relationDialogVisible=false">取消</el-button><el-button type="primary" @click="createRelation">创建</el-button></template>
    </el-dialog>
    <el-dialog v-model="metricDialogVisible" title="新增指标口径" width="560px">
      <el-form label-position="top">
        <div class="form-grid"><el-form-item label="指标名称"><el-input v-model="newMetric.name" placeholder="例如：月度经营利润" /></el-form-item><el-form-item label="稳定编码"><el-input v-model="newMetric.code" placeholder="monthly_operating_profit" /></el-form-item></div>
        <div class="form-grid"><el-form-item label="指标类型"><el-select v-model="newMetric.metricType" style="width:100%"><el-option label="基础指标" value="BASE"/><el-option label="派生指标" value="DERIVED"/></el-select></el-form-item><el-form-item label="时间粒度"><el-select v-model="newMetric.timeGrain" style="width:100%"><el-option label="日" value="DAY"/><el-option label="月" value="MONTH"/><el-option label="年" value="YEAR"/></el-select></el-form-item></div>
        <div class="form-grid"><el-form-item label="聚合方式"><el-select v-model="newMetric.aggregationType" style="width:100%"><el-option label="求和 SUM" value="SUM"/><el-option label="比率 RATIO" value="RATIO"/><el-option label="自定义 CUSTOM" value="CUSTOM"/></el-select></el-form-item><el-form-item label="归属实体"><el-select v-model="newMetric.factObject" style="width:100%"><el-option v-for="item in objects" :key="item.key" :label="item.name" :value="item.key" /></el-select></el-form-item></div>
        <el-form-item label="计算表达式"><el-input v-model="newMetric.expression" type="textarea" :rows="3" placeholder="基础指标可留空；派生指标填写受控表达式" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="metricDialogVisible=false">取消</el-button><el-button type="primary" :loading="saving" @click="createMetric">创建指标</el-button></template>
    </el-dialog>
    <el-dialog v-model="reviewDialogVisible" title="审核与发布" width="520px">
      <template v-if="!reviewRecord">
        <el-form label-position="top">
          <el-form-item label="发布版本"><el-input v-model="reviewForm.version" /></el-form-item>
          <el-form-item label="变更说明"><el-input v-model="reviewForm.comment" type="textarea" :rows="3" /></el-form-item>
        </el-form>
        <el-alert title="提交后草稿进入待审核状态，审核前不可继续编辑。" type="info" :closable="false" />
      </template>
      <template v-else>
        <el-descriptions :column="1" border><el-descriptions-item label="版本">{{ reviewRecord.requestedVersion }}</el-descriptions-item><el-descriptions-item label="状态">{{ reviewRecord.status }}</el-descriptions-item></el-descriptions>
      </template>
      <template #footer><el-button @click="reviewDialogVisible=false">关闭</el-button><el-button v-if="!reviewRecord" type="primary" @click="submitReview">提交审核</el-button><el-button v-else-if="reviewRecord.status==='IN_REVIEW'" type="success" @click="approveReview">批准发布</el-button></template>
    </el-dialog>
  </main>
</template>
