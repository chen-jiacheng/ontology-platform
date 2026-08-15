<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { ontologyApi, type QaResponse } from '@/api/ontology'

interface AnalysisContext { value: string; label: string; ontologyCode: string; version: string }
const defaultAnalysisContext: AnalysisContext = {value: 'payment_company_finance@2.0.0', label: '支付公司财务本体 · v2.0.0', ontologyCode: 'payment_company_finance', version: '2.0.0'}

const sessionId = ref('')
const question = ref('各业务线收入、渠道成本、毛利和预算达成情况')
const asking = ref(false)
const response = ref<QaResponse>()
const submittedQuestion = ref('')
const analysisMode = ref<'AUTO'|'QUERY'|'ATTRIBUTION'|'FORECAST'|'SCENARIO'>('AUTO')
const forecastSettings = reactive({horizonMonths: 6, dimension: 'business_line'})
const modeLabels: Record<string,string> = {AUTO:'自动识别',QUERY:'数据查询',ATTRIBUTION:'归因分析',FORECAST:'预测分析',SCENARIO:'情景模拟'}
const dimensionNames: Record<string,string> = {business_line:'业务线',product:'产品',channel:'渠道',merchant:'商户'}
const selectedContext = ref('payment_company_finance@2.0.0')
const analysisContexts = ref<AnalysisContext[]>([defaultAnalysisContext])
const currentContext = computed<AnalysisContext>(() => analysisContexts.value.find(item => item.value === selectedContext.value) ?? defaultAnalysisContext)
const columns = computed(() => response.value?.result?.rows[0] ? Object.keys(response.value.result.rows[0]) : [])
const metricLabels: Record<string,string> = {payment_income:'净收入',channel_cost:'总成本',gross_profit:'经营利润',gross_margin:'经营利润率',budget_income:'预算净收入',budget_gross_profit:'预算利润',budget_achievement:'预算达成率',transaction_amount:'交易金额',service_fee_revenue:'服务费收入',data_processing_revenue:'数据处理收入',cross_border_revenue:'跨境收入',value_added_revenue:'增值服务收入',client_incentive:'客户激励',network_cost:'网络成本',fraud_loss:'欺诈损失',credit_loss:'信用损失',operations_expense:'运营费用'}
const analysisForecastMax = computed(() => Math.max(1, ...(response.value?.analysis?.forecast?.points ?? []).map(point => point.upper95)))
const executionModeLabel = computed(() => response.value?.analysis?.type === 'FORECAST_ATTRIBUTION' ? '预测分析 + 归因' : response.value?.analysis?.type === 'ATTRIBUTION' ? '归因分析' : '数据查询')
const activeModelLabel = computed(() => response.value?.analysis?.lineage.find(item => item.label === '语义模型')?.value ?? String(response.value?.query?.llmModel ?? '规则引擎'))
const formatMoney = (value: number) => new Intl.NumberFormat('zh-CN', {maximumFractionDigits: 0}).format(value)

onMounted(async () => {
  try {
    const ontologies = await ontologyApi.list()
    const contexts = (await Promise.all(ontologies.map(async ontology => {
      const versions = await ontologyApi.listVersions(ontology.id)
      return versions.filter(version => version.status === 'PUBLISHED').map(version => ({
        value: `${ontology.code}@${version.versionNo}`,
        label: `${ontology.name} · v${version.versionNo}`,
        ontologyCode: ontology.code,
        version: version.versionNo,
      }))
    }))).flat()
    if (contexts.length) {
      analysisContexts.value = contexts
      selectedContext.value = contexts[0]!.value
    }
  } catch {
    // 使用内置的已发布分析主题兜底，不阻断问数入口。
  }
  await newSession(false)
})

async function newSession(clearQuestion = true) {
  sessionId.value = (await ontologyApi.createQaSession(currentContext.value.ontologyCode, currentContext.value.version)).id
  response.value = undefined
  submittedQuestion.value = ''
  if (clearQuestion) question.value = ''
}

async function changeContext() {
  await newSession()
  ElMessage.success(`已切换至${currentContext.value.label}`)
}

async function ask(text?: string) {
  const content = text ?? question.value
  if (!content.trim() || !sessionId.value) return
  asking.value = true
  try {
    response.value = await ontologyApi.ask(sessionId.value, content, {mode:analysisMode.value,horizonMonths:forecastSettings.horizonMonths,dimension:forecastSettings.dimension})
    submittedQuestion.value = content
    question.value = ''
  } catch {
    ElMessage.error('智能问数执行失败')
  } finally {
    asking.value = false
  }
}

function format(value: unknown, key: string) {
  if (typeof value !== 'number') return String(value ?? '')
  if (key.includes('margin') || key.includes('achievement')) return `${(value * 100).toFixed(2)}%`
  return new Intl.NumberFormat('zh-CN', {maximumFractionDigits: 2}).format(value)
}

const escapeHtml = (value: unknown) => String(value ?? '').replace(/[&<>"']/g, char => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[char] ?? char))
function reportHtml() {
  if (!response.value) return ''
  const analysis = response.value.analysis
  const conclusions = analysis?.conclusions.map(item => `<li>${escapeHtml(item)}</li>`).join('') ?? `<li>${escapeHtml(response.value.answer)}</li>`
  const recommendations = analysis?.recommendations.map(item => `<section><h3>${escapeHtml(item.title)}</h3><p>${escapeHtml(item.rationale)}</p><p><b>建议动作：</b>${escapeHtml(item.action)}</p><p class="risk"><b>决策风险：</b>${escapeHtml(item.risk)}</p></section>`).join('') ?? ''
  const lineage = analysis?.lineage.map(item => `<tr><th>${escapeHtml(item.label)}</th><td>${escapeHtml(item.value)}</td></tr>`).join('') ?? ''
  const forecastRows = analysis?.forecast?.points.map(point => `<tr><td>${point.period}</td><td>${formatMoney(point.grossProfit)}</td><td>${formatMoney(point.budgetGrossProfit)}</td><td>${formatMoney(point.lower95)} ～ ${formatMoney(point.upper95)}</td></tr>`).join('') ?? ''
  const breakdownRows = analysis?.attribution?.breakdown.map(item => `<tr><td>${escapeHtml(item.dimension)}</td><td>${formatMoney(item.budgetGrossProfit)}</td><td>${formatMoney(item.actualGrossProfit)}</td><td>${formatMoney(item.variance)}</td></tr>`).join('') ?? ''
  return `<!doctype html><html><head><meta charset="utf-8"><title>智能分析报告</title><style>@page{size:A4;margin:18mm}body{font-family:"Microsoft YaHei",Arial;color:#25324b;line-height:1.65;font-size:12px}header{border-bottom:2px solid #315fbd;padding-bottom:14px;margin-bottom:20px}h1{font-size:24px;margin:0 0 6px}h2{font-size:17px;margin-top:24px;border-left:4px solid #4778dc;padding-left:9px}h3{font-size:14px;margin-bottom:4px}small,.meta{color:#667085}blockquote{margin:12px 0;padding:12px 16px;background:#f2f6fd;border-radius:6px}table{width:100%;border-collapse:collapse;margin:10px 0}th,td{padding:8px;border:1px solid #dfe5ed;text-align:left}th{background:#f5f7fa}.risk{color:#8a5360}footer{margin-top:28px;padding-top:10px;border-top:1px solid #dfe5ed;color:#7a8799}</style></head><body><header><h1>本体智能分析报告</h1><div class="meta">${escapeHtml(currentContext.value.label)} · 导出时间 ${new Date().toLocaleString('zh-CN')}</div></header><h2>分析问题</h2><blockquote>${escapeHtml(submittedQuestion.value)}</blockquote><h2>分析结论</h2><p><b>${escapeHtml(response.value.answer)}</b></p><ul>${conclusions}</ul>${analysis?.forecast?`<h2>预测结果</h2><table><thead><tr><th>期间</th><th>预测毛利</th><th>预算毛利</th><th>95% 预测区间</th></tr></thead><tbody>${forecastRows}</tbody></table>`:''}${analysis?.attribution?`<h2>差异归因</h2><table><thead><tr><th>分析范围</th><th>预算毛利</th><th>实际毛利</th><th>差异</th></tr></thead><tbody>${breakdownRows}</tbody></table>`:''}${recommendations?`<h2>经营建议与风险</h2>${recommendations}`:''}${lineage?`<h2>数据来源与计算依据</h2><table>${lineage}</table>`:''}<footer>本报告由本体智能平台生成。经营建议不自动执行，需结合业务、合同及风险评估进行人工审批。</footer></body></html>`
}
function exportReport(type: 'pdf' | 'word') {
  const html = reportHtml()
  if (!html) return
  const filename = `智能分析报告-${new Date().toISOString().slice(0,10)}`
  if (type === 'word') {
    const blob = new Blob(['\ufeff', html], {type:'application/msword;charset=utf-8'})
    const url = URL.createObjectURL(blob); const link = document.createElement('a'); link.href=url; link.download=`${filename}.doc`; link.click(); URL.revokeObjectURL(url)
    ElMessage.success('Word 报告已导出')
    return
  }
  const printWindow = window.open('', '_blank', 'noopener,noreferrer')
  if (!printWindow) { ElMessage.warning('请允许浏览器打开打印窗口'); return }
  printWindow.document.write(html); printWindow.document.close(); printWindow.focus(); setTimeout(() => printWindow.print(), 250)
}
</script>

<template>
  <main class="intelligence-shell">
    <header class="modeling-header">
      <span />
      <div class="modeling-title"><strong>智能问数</strong><el-select v-model="selectedContext" class="qa-context-select" aria-label="选择分析主题和本体版本" @change="changeContext"><el-option v-for="item in analysisContexts" :key="item.value" :label="item.label" :value="item.value" /></el-select></div>
      <span />
    </header>
    <section class="qa-workspace">
      <aside class="qa-session-sidebar">
        <el-button type="primary" plain style="width:100%" @click="newSession">＋ 新建会话</el-button>
        <p class="qa-section-label">当前会话</p>
        <button class="qa-session-item active"><span>经营分析问数</span><small>{{ currentContext.label }}</small></button>
        <p class="qa-section-label">示例问题</p>
        <button class="qa-prompt-item" @click="ask('各业务线收入、渠道成本、毛利和预算达成情况')">各业务线利润与预算达成</button>
        <button class="qa-prompt-item" @click="ask('每月收入和毛利趋势')">月度收入与毛利趋势</button>
        <button class="qa-prompt-item" @click="ask('各商户毛利情况')">商户毛利下钻</button>
        <div class="qa-security-note"><strong>受控语义查询</strong><span>指标口径、数据权限和查询范围均由服务端校验</span></div>
      </aside>
      <section class="qa-conversation">
        <div class="qa-thread">
          <div v-if="!response" class="qa-welcome">
            <div class="qa-ai-mark">AI</div>
            <h1>想分析什么业务问题？</h1>
            <p>直接使用业务语言提问，平台会根据已发布本体生成受控查询并返回可追溯结果。</p>
            <div class="qa-welcome-prompts"><button @click="ask('各业务线收入、渠道成本、毛利和预算达成情况')">各业务线收入和毛利表现</button><button @click="ask('每月收入和毛利趋势')">查看月度经营趋势</button><button @click="ask('各商户毛利情况')">分析商户毛利贡献</button></div>
          </div>
          <template v-else>
            <div class="qa-message user"><div class="qa-avatar user">我</div><div class="qa-bubble">{{ submittedQuestion }}</div></div>
            <div class="qa-message assistant"><div class="qa-avatar assistant">AI</div><div class="qa-answer">
              <el-alert v-if="response.status==='NEEDS_CLARIFICATION'" :title="response.answer" type="warning" :closable="false" show-icon />
              <template v-else>
                <div class="qa-answer-heading"><div><span>分析结论 <el-tag size="small" effect="plain">已采用：{{ executionModeLabel }}</el-tag><el-tag size="small" type="info" effect="plain">{{ activeModelLabel }}</el-tag></span><h2>{{ response.answer }}</h2></div><div class="qa-answer-actions"><el-tag type="success">查询完成</el-tag><el-dropdown trigger="click" @command="exportReport"><el-button size="small">导出报告⌄</el-button><template #dropdown><el-dropdown-menu><el-dropdown-item command="pdf">导出 PDF</el-dropdown-item><el-dropdown-item command="word">导出 Word</el-dropdown-item></el-dropdown-menu></template></el-dropdown></div></div>
                <template v-if="response.analysis">
                  <div v-if="response.analysis.forecast" class="qa-analysis-kpis"><article><span>未来 {{ response.analysis.horizonMonths }} 个月预测毛利</span><strong>¥ {{ formatMoney(response.analysis.forecast.forecastGrossProfit) }}</strong></article><article><span>预计预算达成率</span><strong :class="{negative:response.analysis.forecast.estimatedBudgetAchievement<1}">{{ (response.analysis.forecast.estimatedBudgetAchievement*100).toFixed(2) }}%</strong></article><article><span>预测质量</span><strong>{{ response.analysis.forecast.confidence==='HIGH'?'高':'中' }}</strong><small>WAPE {{ (response.analysis.forecast.backtestWape*100).toFixed(2) }}%</small></article></div>
                  <div v-if="response.analysis.forecast" class="qa-forecast-visual"><div class="qa-forecast-title"><strong>预测趋势与预算对比</strong><span>阴影范围表示 95% 预测区间</span></div><div class="qa-forecast-bars"><div v-for="point in response.analysis.forecast.points" :key="point.period"><span class="range" :style="{height:`${point.upper95/analysisForecastMax*100}%`}"/><i class="budget" :style="{height:`${point.budgetGrossProfit/analysisForecastMax*100}%`}"/><i class="forecast" :style="{height:`${point.grossProfit/analysisForecastMax*100}%`}"/><small>{{ point.period.slice(5) }}月</small></div></div></div>
                  <div class="qa-analysis-grid"><section><div class="qa-analysis-section-title"><strong>关键结论</strong><span>由确定性工具计算</span></div><ul><li v-for="item in response.analysis.conclusions" :key="item">{{ item }}</li></ul><div v-if="response.analysis.attribution" class="qa-loss-ranking"><button v-for="item in response.analysis.attribution.breakdown" :key="item.dimension"><span>{{ item.dimension }}</span><strong :class="{negative:item.variance<0}">{{ item.variance>0?'+':'' }}{{ formatMoney(item.variance) }}</strong><i><em :style="{width:`${Math.min(100,Math.abs(item.variance)/Math.max(1,Math.abs(response.analysis.attribution.variance))*100)}%`}"/></i></button></div></section><section><div class="qa-analysis-section-title"><strong>经营建议</strong><span>建议不自动执行</span></div><article v-for="item in response.analysis.recommendations" :key="item.title" class="qa-recommendation"><el-tag size="small" :type="item.level==='WARNING'?'warning':'success'">{{ item.level==='WARNING'?'需关注':'机会' }}</el-tag><div><strong>{{ item.title }}</strong><p>{{ item.rationale }}</p><p><b>建议动作：</b>{{ item.action }}</p><small><b>决策风险：</b>{{ item.risk }}</small></div></article></section></div>
                  <el-collapse class="qa-lineage"><el-collapse-item title="查看预测值来源、指标口径与执行工具"><div v-for="item in response.analysis.lineage" :key="item.label"><span>{{ item.label }}</span><strong>{{ item.value }}</strong></div></el-collapse-item></el-collapse>
                </template>
                <template v-else>
                  <div class="qa-result-summary"><div><span>结果行数</span><strong>{{ response.result?.rows.length ?? 0 }}</strong></div><div><span>指标数量</span><strong>{{ response.result?.metrics.length ?? 0 }}</strong></div><div><span>数据截至</span><strong>{{ response.result?.dataAsOf?.slice(0,10) }}</strong></div></div>
                  <el-tabs class="qa-result-tabs"><el-tab-pane label="数据结果"><el-table :data="response.result?.rows" border stripe><el-table-column v-for="column in columns" :key="column" :label="metricLabels[column] ?? column" :prop="column" min-width="140"><template #default="scope">{{ format(scope.row[column], column) }}</template></el-table-column></el-table></el-tab-pane><el-tab-pane label="口径与证据"><div class="qa-evidence"><div v-for="item in response.result?.evidence" :key="item.value"><span>{{ item.type }}</span><strong>{{ item.value }}</strong></div><pre>{{ JSON.stringify(response.query, null, 2) }}</pre></div></el-tab-pane></el-tabs>
                </template>
                <div class="qa-followups"><span>继续追问</span><el-button v-for="item in response.nextActions" :key="item" size="small" @click="ask(item)">{{ item }}</el-button></div>
              </template>
            </div></div>
          </template>
        </div>
        <div class="qa-composer"><div class="qa-composer-box"><div class="qa-mode-toolbar"><div class="qa-mode-selector"><span>分析模式</span><el-radio-group v-model="analysisMode" size="small"><el-radio-button value="AUTO">自动识别</el-radio-button><el-radio-button value="QUERY">数据查询</el-radio-button><el-radio-button value="ATTRIBUTION">归因分析</el-radio-button><el-radio-button value="FORECAST">预测分析</el-radio-button><el-radio-button value="SCENARIO">情景模拟</el-radio-button></el-radio-group></div><div v-if="analysisMode==='FORECAST'||analysisMode==='ATTRIBUTION'" class="qa-mode-settings"><el-select v-if="analysisMode==='FORECAST'" v-model="forecastSettings.horizonMonths" size="small" style="width:105px"><el-option v-for="month in [3,6,9,12]" :key="month" :label="`未来 ${month} 月`" :value="month"/></el-select><el-select v-model="forecastSettings.dimension" size="small" style="width:105px"><el-option v-for="(name,key) in dimensionNames" :key="key" :label="`按${name}`" :value="key"/></el-select></div></div><el-input v-model="question" type="textarea" :autosize="{minRows:2,maxRows:5}" resize="none" :placeholder="analysisMode==='FORECAST'?'输入要预测的指标和业务范围，例如：预测毛利并解释预算缺口':'输入业务问题，例如：各业务线本月毛利和预算达成情况'" @keydown.ctrl.enter="ask()"/><div class="qa-composer-footer"><span><el-tag size="small" effect="plain">{{ modeLabels[analysisMode] }}</el-tag> Ctrl + Enter 发送 · 结果基于已发布指标口径</span><el-button type="primary" :loading="asking" :disabled="!question.trim()" @click="ask()">发送问题</el-button></div></div></div>
      </section>
    </section>
  </main>
</template>
