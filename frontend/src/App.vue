<script setup lang="ts">
import { useRoute, useRouter } from 'vue-router'

const route = useRoute()
const router = useRouter()
const items = [
  {path: '/', label: '本体驾驶舱', icon: 'House'},
  {path: '/ontologies', label: '本体建模', icon: 'Collection'},
  {path: '/data-sources', label: '数据源管理', icon: 'Connection'},
  {path: '/intelligence', label: '智能问数', icon: 'ChatDotRound'},
  {path: '/analysis', label: '归因与预测', icon: 'DataAnalysis'},
  {path: '/governance', label: '权限与审计', icon: 'Lock'},
]
function navigate(path: string) { if (route.path !== path) router.push(path) }
</script>

<template>
  <div class="platform-layout">
    <aside class="platform-sidebar">
      <div class="platform-brand"><span class="brand-mark">O</span><div><strong>本体智能平台</strong><small>Ontology Intelligence</small></div></div>
      <nav>
        <button v-for="item in items" :key="item.path" :class="{active: route.path === item.path}" @click="navigate(item.path)">
          <span class="nav-dot" />{{ item.label }}
        </button>
      </nav>
    </aside>
    <section class="platform-content"><RouterView /></section>
  </div>
</template>
