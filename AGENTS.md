# AGENTS.md — AI Coding Agent 指南

## 项目概述

本体智能平台（ontology-platform），面向互联网支付公司财务团队的一期平台。核心能力：本体可视化建模、MySQL 版本化存储、数仓字段映射、智能问数（LLM）、利润归因、预算预测与情景模拟。

## 技术栈

| 层 | 技术 |
|---|---|
| **后端** | Java 21 · Spring Boot 3.5.7 · Maven · Spring JDBC · Flyway · MySQL 8.0+ |
| **前端** | Vue 3.5 · TypeScript 5.9 · Vite 7 · Element Plus 2.x · Vue Flow · Pinia 3 · Axios |
| **包管理** | Maven（后端）、pnpm（前端） |
| **API 契约** | OpenAPI 3.x（`specs/openapi.yaml`） |

## 本地开发环境

后端通过 `backend/run-mysql-local.ps1` 脚本启动，该脚本会先加载 `backend/.env.local.ps1` 中的环境变量（数据库连接、LLM 配置等），再执行 `mvn spring-boot:run`。`.env.local.ps1` 已被 Git 忽略，首次搭建时参考 `.env.local.example.ps1` 创建。

前端通过 `pnpm dev` 启动，Vite 开发服务器将 `/api` 请求代理到后端 `http://localhost:18080`。

## 常用命令

```powershell
# ── 后端 ──
cd backend
.\run-mysql-local.ps1                    # 启动后端（端口 18080，加载 .env.local.ps1）
mvn -s ..\.mvn\settings.xml test         # 运行测试
mvn -s ..\.mvn\settings.xml compile      # 编译

# ── 前端 ──
cd frontend
pnpm install                             # 安装依赖
pnpm dev                                 # 启动开发服务器（端口 5173）
pnpm run typecheck                       # TypeScript 类型检查
pnpm run build                           # 生产构建
```

## 项目结构

```
ontology-project/
├── backend/src/main/java/com/company/finance/ontology/
│   ├── OntologyPlatformApplication.java    # Spring Boot 入口
│   ├── catalog/                            # 本体目录管理（CRUD、模板、仓储）
│   │   ├── adapter/                        #   仓储实现（JdbcOntologyRepository / InMemoryOntologyRepository）
│   │   ├── application/                    #   应用服务 & 命令
│   │   ├── domain/                         #   领域模型（Ontology record）& 仓储接口
│   │   ├── template/                       #   内置 JSON 模板加载
│   │   └── web/                            #   REST 控制器
│   ├── modeling/                           # 草稿建模（10 种命令、乐观并发、结构校验）
│   │   ├── application/                    #   OntologyDraftService、DraftCommand、DraftValidationReport
│   │   └── web/                            #   OntologyDraftController
│   ├── mapping/                            # 数据映射（数据源注册、JDBC 元数据同步、字段映射、AES-256-GCM 加密）
│   ├── intelligence/                       # 智能问数（DeepSeek LLM + 规则引擎降级、同义词归一化）
│   ├── analysis/                           # 财务分析（利润归因、线性趋势预测、95% 置信区间、情景模拟）
│   ├── publication/                        # 审核发布（版本投影、版本差异对比）
│   ├── query/                              # 语义查询 DSL 引擎（19 种指标 + 5 种维度白名单）
│   ├── governance/                         # 治理（角色授权拦截器 + API 审计日志）
│   └── shared/                             # 共享基础设施（UlidGenerator、异常类、全局配置）
├── frontend/src/
│   ├── api/ontology.ts                     # Axios API 客户端 & TypeScript 类型定义
│   ├── router/index.ts                     # Vue Router（10 个页面路由）
│   ├── views/                              # 页面组件（10 个）
│   ├── App.vue                             # 根组件（侧边栏导航 + RouterView）
│   ├── main.ts                             # 应用入口
│   └── styles.css                          # 全局样式（完整 UI 设计系统）
├── db/migration/                           # Flyway 迁移脚本（V001 ~ V008）
├── docs/                                   # 设计文档（一期方案、路线图、数据库模型、查询 DSL 等）
├── templates/                              # 本体 JSON 模板（3 种）
└── specs/openapi.yaml                      # API 契约
```

## 设计文档（`docs/`）

| 文件 | 内容 |
|---|---|
| `README.md` | 文档索引 |
| `phase-1-solution.md` | 一期整体方案 |
| `implementation-roadmap.md` | 实施路线图 |
| `mysql-schema.md` | MySQL 核心模型设计 |
| `frontend-modeling-design.md` | 前端可视化建模设计 |
| `semantic-query-dsl.md` | 语义查询 DSL 规范 |
| `analysis-tool-engine.md` | 分析工具执行引擎设计 |
| `intelligent-analysis-workbench.md` | 智能分析工作台设计 |
| `forecast-attribution-design.md` | 利润归因与预算预测设计 |

修改或新增功能前，建议先查阅相关设计文档以确保实现与设计一致。

## 架构约定

### 后端

- **模块化单体**：按业务领域拆分为 8 个模块 + 1 个 shared 模块，近似 DDD 分层。
- **分层模式**：`web`（REST 控制器）→ `application`（应用服务）→ `domain`（领域模型/仓储接口）→ `adapter`（仓储实现）。
- **持久化**：Spring JdbcTemplate + 原生 SQL，**不使用 ORM**。新增数据库操作时直接编写 SQL。
- **并发控制**：乐观锁（`revision` 字段），草稿编辑时校验 `expectedRevision`。
- **ID 策略**：ULID（`UlidGenerator`），26 位 Crockford Base32 编码；稳定元素 ID 使用 SHA-256 派生。
- **错误处理**：统一 RFC 7807 ProblemDetail 格式。抛出 `NotFoundException`（404）或 `ConflictException`（409），由 `ApiExceptionHandler` 统一处理。
- **Profile 机制**：
  - `local`（默认）：使用 `InMemoryOntologyRepository`，无需数据库。
  - `mysql`：启用完整 JDBC + Flyway + 治理拦截。
- **安全模型**：内部 SSO 身份头契约（`X-User-Id` / `X-Role`），`GovernanceInterceptor` 拦截所有 `/api/**` 请求进行角色权限检查和审计日志记录。
- **LLM 集成**：`ModelGateway` 接口可替换，`DeepSeekModelGateway`（`@Primary`）优先，LLM 不可用时降级为 `RuleBasedModelGateway`。

### 前端

- **单模块 SPA**：Vue 3 + Element Plus + Vue Flow。
- **路径别名**：`@` → `./src`（Vite 和 TypeScript 均已配置）。
- **API 层**：`api/ontology.ts` 统一封装所有后端 API 调用和 TypeScript 类型定义，使用 Axios 拦截器自动注入演示身份头。
- **状态管理**：Pinia 3（已挂载但当前页面主要使用组件本地状态）。
- **代理配置**：Vite 开发服务器将 `/api` 请求代理到 `http://localhost:18080`（可通过 `VITE_API_PROXY_TARGET` 环境变量覆盖）。

### 数据库

- **迁移管理**：Flyway，脚本位于 `db/migration/`，按 `V{NNN}__{description}.sql` 命名。
- **新增迁移**：递增版本号（当前最新 V008），放置于 `db/migration/` 目录。
- **构建时资源复制**：Maven 将 `../db/migration/*.sql` 复制到 classpath `db/migration/`。

### 模块间依赖关系

```
shared ← 所有模块
catalog ← modeling, mapping, intelligence, publication
modeling ← publication
query ← intelligence
analysis ← intelligence
governance ← 拦截所有 /api/** 请求（独立，不依赖其他业务模块）
```

## 编码规范

### Java

- 使用 Java 21 特性（record、sealed class、pattern matching、text block 等）。
- 领域模型和应用层命令/视图优先使用 `record` 类型。
- REST 控制器使用 `@RestController` + `@RequestMapping`，路径前缀 `/api/v1`。
- 服务层使用 `@Service`，仓储实现使用 `@Repository` + `@Profile` 注解区分环境。
- 所有写操作使用 `Idempotency-Key` 请求头保证幂等性。

### TypeScript / Vue

- 严格类型检查（`strict: true`，`noUncheckedIndexedAccess: true`）。
- 组件使用 `<script setup lang="ts">` 组合式 API。
- API 返回类型在 `api/ontology.ts` 中统一定义，新增接口时同步更新类型。
- 样式集中在 `styles.css` 全局文件，遵循现有 BEM 风格类名。

## 测试

- **后端**：JUnit 5 + Mockito，测试位于 `backend/src/test/java/`。运行：`mvn -s ..\.mvn\settings.xml test`。
- **前端**：Vitest，运行：`pnpm run test`。
- 新增功能应编写对应的单元测试，放置于相应模块的 test 目录下。

## 关键文件索引

| 用途 | 文件路径 |
|---|---|
| 后端启动入口 | `backend/src/main/java/.../OntologyPlatformApplication.java` |
| Maven 构建配置 | `backend/pom.xml` |
| 默认配置 | `backend/src/main/resources/application.yaml` |
| MySQL 配置 | `backend/src/main/resources/application-mysql.yaml` |
| 本地环境变量（已忽略） | `backend/.env.local.ps1`（参考 `.env.local.example.ps1` 创建） |
| 本地启动脚本 | `backend/run-mysql-local.ps1` |
| 前端入口 | `frontend/src/main.ts` |
| 前端路由 | `frontend/src/router/index.ts` |
| API 客户端 & 类型 | `frontend/src/api/ontology.ts` |
| Vite 配置 | `frontend/vite.config.ts` |
| OpenAPI 契约 | `specs/openapi.yaml` |
| 数据库迁移 | `db/migration/V001__ontology_core.sql` ~ `V008__external_data_source_connection.sql` |
