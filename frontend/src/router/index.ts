import { createRouter, createWebHistory } from 'vue-router'
import OntologyCatalogPage from '@/views/OntologyCatalogPage.vue'
import CreateOntologyPage from '@/views/CreateOntologyPage.vue'
import OntologyModelingPage from '@/views/OntologyModelingPage.vue'
import MappingWorkbenchPage from '@/views/MappingWorkbenchPage.vue'
import IntelligenceWorkbenchPage from '@/views/IntelligenceWorkbenchPage.vue'
import FinancialAnalysisPage from '@/views/FinancialAnalysisPage.vue'
import OntologyVersionsPage from '@/views/OntologyVersionsPage.vue'
import PlatformHomePage from '@/views/PlatformHomePage.vue'
import GovernancePage from '@/views/GovernancePage.vue'
import DataSourceManagementPage from '@/views/DataSourceManagementPage.vue'

export const router = createRouter({
  history: createWebHistory(),
  routes: [
    {path: '/', component: PlatformHomePage},
    {path: '/ontologies', component: OntologyCatalogPage},
    {path: '/ontologies/create', component: CreateOntologyPage},
    {path: '/ontologies/:id/model', component: OntologyModelingPage, props: true},
    {path: '/ontologies/:id/mappings', component: MappingWorkbenchPage, props: true},
    {path: '/ontologies/:id/versions', component: OntologyVersionsPage, props: true},
    {path: '/intelligence', component: IntelligenceWorkbenchPage},
    {path: '/analysis', component: FinancialAnalysisPage},
    {path: '/governance', component: GovernancePage},
    {path: '/data-sources', component: DataSourceManagementPage},
  ],
})
