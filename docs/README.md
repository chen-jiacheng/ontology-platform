# 项目文档索引

`docs/` 存放本体智能平台的产品方案、架构设计、数据模型和实施说明。建议按以下顺序阅读。

## 1. 总体理解

| 文档 | 用途 |
|---|---|
| [一期方案](phase-1-solution.md) | 明确一期目标、范围、角色和交付边界 |
| [实施路线图](implementation-roadmap.md) | 按阶段拆解建设任务、验收和团队职责 |
| [智能分析工作台](intelligent-analysis-workbench.md) | 说明问数、归因、预测和建议的产品交互 |

## 2. 本体建模与数据语义

| 文档 | 用途 |
|---|---|
| [可视化本体建模前端设计](frontend-modeling-design.md) | 建模页面、实体/属性/关系/指标交互设计 |
| [MySQL 核心模型](mysql-schema.md) | 本体、草稿、版本、映射和治理表结构 |
| [语义查询 DSL](semantic-query-dsl.md) | 自然语言到受控查询计划的安全契约 |

## 3. 智能分析与执行

| 文档 | 用途 |
|---|---|
| [Java 分析工具执行引擎](analysis-tool-engine.md) | 确定性查询、归因、预测和情景模拟执行边界 |
| [利润归因与预算预测](forecast-attribution-design.md) | 归因算法、预测结果、证据和建议表达方式 |

## 4. 与代码的对应关系

- 后端模块对应：`catalog`（本体目录）、`modeling`（草稿建模）、`mapping`（数据映射）、`intelligence`（大模型和问数）、`analysis`（归因预测）、`publication`（审核发布）。
- 数据库迁移对应：`../db/migration/`，由 Flyway 按版本顺序执行。
- 前端页面对应：`../frontend/src/views/`，页面入口和路由见 `../frontend/src/router/index.ts`。
- API 契约见 `../specs/openapi.yaml`。

## 5. 文档维护约定

1. 产品范围变化先更新 `phase-1-solution.md` 和 `implementation-roadmap.md`。
2. 页面交互变化同步更新 `frontend-modeling-design.md` 或 `intelligent-analysis-workbench.md`。
3. 表结构变化必须同时更新 `mysql-schema.md` 和新的 Flyway migration。
4. DSL 或执行引擎行为变化同步更新 `semantic-query-dsl.md`、`analysis-tool-engine.md`。
5. 新增文档先加入本索引，文件名使用小写 kebab-case。

