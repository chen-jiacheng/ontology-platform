import axios from 'axios'

export interface Ontology {
  id: string
  code: string
  name: string
  domainCode: string
  description?: string
  ownerOrgId: string
  ownerUserId: string
  status: 'ACTIVE' | 'DEPRECATED'
  draftId: string
  revision: number
  draftSnapshot: OntologyTemplate
  createdAt: string
  updatedAt: string
}

export interface OntologyTemplate {
  schemaVersion: string
  template: {code: string; name: string; version: string}
  objects: OntologyObject[]
  relations: Array<{code: string; name: string; source: string; target: string; sourceCardinality?: string; targetCardinality?: string; direction?: string; required?: boolean}>
  metrics: Array<{code: string; name: string; metricType?: string; aggregationType?: string; expression?: string; factObject?: string; timeGrain?: string; [key: string]: unknown}>
}

export interface OntologyObject {
  key: string
  code: string
  name: string
  kind: string
  properties?: Array<Record<string, unknown>>
  [key: string]: unknown
}

export interface DraftCommand {
  commandId: string
  type: string
  payload: Record<string, unknown>
}

export interface ValidationReport {
  valid: boolean
  issues: Array<{code: string; severity: 'ERROR' | 'WARNING' | 'SUGGESTION'; message: string; elementCode?: string}>
}

export interface PublicationRecord {
  id: string
  ontologyId: string
  status: 'IN_REVIEW' | 'REJECTED' | 'PUBLISHED'
  requestedVersion: string
  publishedVersionId?: string
  requestedAt: string
}

export interface OntologyVersion {
  id: string
  ontologyId: string
  versionNo: string
  status: string
  changeSummary: string
  publishedAt: string
  publishedBy: string
}

export interface VersionDiff {
  fromVersion: string
  toVersion: string
  changes: Array<{elementKind: string; elementCode: string; changeType: string; beforeName?: string; afterName?: string}>
}

export interface DataSourceView {
  id: string
  code: string
  name: string
  sourceType: string
  environmentCode: string
  status: string
  objects: Array<{id: string; objectName: string; objectType: string; description?: string; fields: Array<{id: string; fieldName: string; nativeType: string; normalizedType: string; nullable: boolean; description?: string}>}>
}

export interface MappingView {
  id: string
  ontologyId: string
  elementKind: string
  elementCode: string
  dataSourceId: string
  sourceObjectId: string
  sourceFieldId?: string
  valid: boolean
  validationMessage: string
}

export interface QaResponse {
  status: 'NEEDS_CLARIFICATION' | 'COMPLETED'
  answer: string
  query?: Record<string, unknown>
  result?: {metrics: string[]; dimensions: string[]; rows: Array<Record<string, unknown>>; dataAsOf: string; evidence: Array<Record<string, string>>}
  nextActions: string[]
  analysis?: {
    type: 'FORECAST_ATTRIBUTION' | 'ATTRIBUTION'
    metric: string
    horizonMonths?: number
    forecast?: ForecastResult
    attribution?: AttributionResult
    conclusions: string[]
    recommendations: Array<{level:string; title:string; rationale:string; action:string; risk:string}>
    lineage: Array<{label:string; value:string}>
  }
}

export interface AttributionResult {
  targetMetric: string
  baseline: number
  actual: number
  variance: number
  contributions: Record<string, number>
  breakdown: Array<{dimension: string; budgetGrossProfit: number; actualGrossProfit: number; variance: number; contributions: Record<string, number>}>
  currency: string
  toolVersion: string
}

export interface ForecastResult {
  actualsThrough: string
  horizonMonths: number
  points: Array<{period: string; income: number; cost: number; grossProfit: number; lower95: number; upper95: number; budgetGrossProfit: number}>
  forecastIncome: number
  forecastCost: number
  forecastGrossProfit: number
  estimatedBudgetAchievement: number
  confidence: string
  backtestWape: number
  advice: string[]
  modelVersion: string
}

export interface ScenarioResult {
  horizonMonths: number
  incomeGrowthPct: number
  costRateDeltaPct: number
  baselineGrossProfit: number
  adjustedGrossProfit: number
  impact: number
  advice: string[]
}

export interface AccessPolicy {
  code: string; name: string; subject_type: string; subject_ref: string
  operations_json: string; scope_json: string; status: string
}
export interface AuditLog {
  occurred_at: string; actor_id: string; action_code: string; resource_type: string
  resource_id: string; outcome_code: string; duration_ms: number
}

export interface CreateOntologyRequest {
  code: string
  name: string
  domainCode: string
  description?: string
  ownerOrgId: string
  ownerUserId: string
  templateCode?: string
}

const client = axios.create({baseURL: '/api/v1', timeout: 30_000})
client.interceptors.request.use(config => {
  config.headers['X-User-Id'] = 'demo.finance'
  config.headers['X-Role'] = 'PLATFORM_ADMIN'
  return config
})

export const ontologyApi = {
  async list(): Promise<Ontology[]> {
    return (await client.get<Ontology[]>('/ontologies')).data
  },
  async get(id: string): Promise<Ontology> {
    return (await client.get<Ontology>(`/ontologies/${id}`)).data
  },
  async delete(id: string): Promise<void> {
    await client.delete(`/ontologies/${id}`)
  },
  async updateMetadata(id: string, request: {name: string; description?: string}): Promise<Ontology> {
    return (await client.patch<Ontology>(`/ontologies/${id}`, request, {headers: {'Idempotency-Key': crypto.randomUUID()}})).data
  },
  async create(request: CreateOntologyRequest): Promise<Ontology> {
    return (await client.post<Ontology>('/ontologies', request, {
      headers: {'Idempotency-Key': crypto.randomUUID()},
    })).data
  },
  async updateDraft(id: string, revision: number, commands: DraftCommand[]): Promise<Ontology> {
    return (await client.patch<Ontology>(`/ontologies/${id}/draft`, {revision, commands}, {
      headers: {'Idempotency-Key': crypto.randomUUID()},
    })).data
  },
  async validateDraft(id: string): Promise<ValidationReport> {
    return (await client.post<ValidationReport>(`/ontologies/${id}/draft/validate`, {}, {
      headers: {'Idempotency-Key': crypto.randomUUID()},
    })).data
  },
  async submitReview(id: string, revision: number, requestedVersion: string, comment: string): Promise<PublicationRecord> {
    return (await client.post<PublicationRecord>(`/ontologies/${id}/reviews`, {
      revision, requestedVersion, comment, actor: 'finance.modeler',
    }, {headers: {'Idempotency-Key': crypto.randomUUID()}})).data
  },
  async decideReview(recordId: string, decision: 'APPROVE' | 'REJECT', comment: string): Promise<PublicationRecord> {
    return (await client.post<PublicationRecord>(`/publication-records/${recordId}/decision`, {
      decision, comment, actor: 'finance.reviewer',
    }, {headers: {'Idempotency-Key': crypto.randomUUID()}})).data
  },
  async listReviews(id: string): Promise<PublicationRecord[]> {
    return (await client.get<PublicationRecord[]>(`/ontologies/${id}/reviews`)).data
  },
  async listVersions(id: string): Promise<OntologyVersion[]> {
    return (await client.get<OntologyVersion[]>(`/ontologies/${id}/versions`)).data
  },
  async diffVersions(id: string, from: string, to: string): Promise<VersionDiff> {
    return (await client.get<VersionDiff>(`/ontologies/${id}/versions/diff`, {params: {from, to}})).data
  },
  async listDataSources(): Promise<DataSourceView[]> {
    return (await client.get<DataSourceView[]>('/data-sources')).data
  },
  async getDataSource(id: string): Promise<DataSourceView> {
    return (await client.get<DataSourceView>(`/data-sources/${id}/metadata`)).data
  },
  async registerDemoSource(): Promise<DataSourceView> {
    return (await client.post<DataSourceView>('/data-sources/demo', {})).data
  },
  async registerDataSource(request: {code:string;name:string;sourceType:string;environmentCode:string;connectionMode:string;connectionRef?:string;jdbcUrl?:string;username?:string;password?:string}): Promise<DataSourceView> {
    return (await client.post<DataSourceView>('/data-sources', request)).data
  },
  async testDataSource(request: {jdbcUrl:string;username:string;password:string}): Promise<{success:boolean;message:string}> {
    return (await client.post<{success:boolean;message:string}>('/data-sources/test-connection', request)).data
  },
  async syncDataSource(id: string): Promise<DataSourceView> {
    return (await client.post<DataSourceView>(`/data-sources/${id}/sync`, {})).data
  },
  async listMappings(id: string): Promise<MappingView[]> {
    return (await client.get<MappingView[]>(`/ontologies/${id}/draft/mappings`)).data
  },
  async saveMapping(id: string, request: Omit<MappingView, 'id'|'ontologyId'|'valid'|'validationMessage'>): Promise<MappingView> {
    return (await client.post<MappingView>(`/ontologies/${id}/draft/mappings`, request)).data
  },
  async createQaSession(ontologyCode = 'payment_company_finance', ontologyVersion = '2.0.0'): Promise<{id: string}> {
    return (await client.post<{id: string}>('/qa/sessions', {ontologyCode, ontologyVersion})).data
  },
  async ask(sessionId: string, message: string, options?: {mode?:string;horizonMonths?:number;dimension?:string}): Promise<QaResponse> {
    return (await client.post<QaResponse>(`/qa/sessions/${sessionId}/messages`, {message,...options})).data
  },
  async attribution(start = '2025-01', endExclusive = '2026-07', dimension = 'business_line'): Promise<AttributionResult> {
    return (await client.post<AttributionResult>('/analysis/attribution', {start, endExclusive, dimension})).data
  },
  async forecast(horizonMonths = 6): Promise<ForecastResult> {
    return (await client.post<ForecastResult>('/analysis/forecast', {horizonMonths})).data
  },
  async scenario(horizonMonths: number, incomeGrowthPct: number, costRateDeltaPct: number): Promise<ScenarioResult> {
    return (await client.post<ScenarioResult>('/analysis/scenario', {horizonMonths, incomeGrowthPct, costRateDeltaPct})).data
  },
  async listAccessPolicies(): Promise<AccessPolicy[]> {
    return (await client.get<AccessPolicy[]>('/governance/access-policies')).data
  },
  async listAuditLogs(): Promise<AuditLog[]> {
    return (await client.get<AuditLog[]>('/governance/audit-logs')).data
  },
}
