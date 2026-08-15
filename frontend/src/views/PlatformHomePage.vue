<script setup lang="ts">
import { useRouter } from 'vue-router'
const router = useRouter()
const capabilities = [
  {title:'本体建模',desc:'创建本体，并在模型内完成可视化设计、数据映射与版本管理',path:'/ontologies',tag:'模型'},
  {title:'数据源管理',desc:'配置受管数据连接，导入并维护表、视图和字段元数据',path:'/data-sources',tag:'数据'},
  {title:'智能问数',desc:'使用业务语言查询收入、成本、毛利与预算',path:'/intelligence',tag:'智能'},
  {title:'归因与预测',desc:'利润差异归因、预算预测、情景模拟和建议',path:'/analysis',tag:'分析'},
  {title:'权限与审计',desc:'查看角色操作权限、数据范围和访问审计',path:'/governance',tag:'安全'},
]
const indicators = [
  {name:'本月收入',value:'¥ 12,680 万',change:'+8.6%',tone:'up',note:'较上月'},
  {name:'本月毛利',value:'¥ 3,242 万',change:'+5.2%',tone:'up',note:'较上月'},
  {name:'综合毛利率',value:'25.57%',change:'-0.8%',tone:'down',note:'较上月'},
  {name:'预算达成率',value:'96.4%',change:'差额 468 万',tone:'warn',note:'当前进度'},
]
const insights = [
  {level:'warning',title:'预算达成存在缺口',detail:'本月收入预算达成率 96.4%，建议关注收单业务线。'},
  {level:'success',title:'毛利保持增长',detail:'本月毛利较上月增长 5.2%，跨境支付贡献较高。'},
  {level:'info',title:'渠道成本率上升',detail:'部分渠道成本率连续两周上升，可进入归因分析查看。'},
]
</script>

<template>
  <main class="platform-home">
    <header class="home-hero">
      <div><p class="eyebrow">ONTOLOGY INTELLIGENCE COCKPIT</p><h1>本体驾驶舱</h1><p>基于统一业务语义，掌握经营表现、识别异常并快速进入智能分析。</p></div>
      <div class="cockpit-period"><span>数据周期</span><strong>2026 年 8 月</strong><small>更新于 08-15 10:30</small></div>
    </header>
    <section class="cockpit-indicators">
      <article v-for="item in indicators" :key="item.name"><span>{{ item.name }}</span><strong>{{ item.value }}</strong><small :class="item.tone">{{ item.change }}</small><em>{{ item.note }}</em></article>
    </section>
    <section class="cockpit-main">
      <div class="cockpit-overview"><div class="section-title"><div><h2>经营概览</h2><p>收入、毛利与预算执行趋势</p></div><el-button text type="primary" @click="router.push('/intelligence')">用自然语言分析 →</el-button></div>
        <div class="trend-placeholder"><div class="trend-bars"><i v-for="height in [42,55,48,69,62,78,72,88,81,96,90,104]" :key="height" :style="{height:`${height}px`}" /></div><div class="trend-legend"><span><i class="income" />收入趋势</span><span><i class="profit" />毛利保持增长</span></div></div>
      </div>
      <div class="cockpit-insights"><div class="section-title"><div><h2>智能洞察</h2><p>需要关注的经营信号</p></div></div><button v-for="item in insights" :key="item.title" @click="router.push('/analysis')"><i :class="item.level"/><div><strong>{{ item.title }}</strong><p>{{ item.detail }}</p></div><span>›</span></button></div>
    </section>
    <section><div class="section-title"><div><h2>工作台</h2><p>进入平台各项管理与分析能力</p></div></div>
      <div class="capability-grid"><button v-for="item in capabilities" :key="item.path" @click="router.push(item.path)"><el-tag effect="plain">{{ item.tag }}</el-tag><h3>{{ item.title }}</h3><p>{{ item.desc }}</p><span>进入 →</span></button></div>
    </section>
  </main>
</template>
