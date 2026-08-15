# 本体平台 MySQL 核心模型

本文给出一期逻辑表结构。正式物理结构以 `db/migration/` 下的 Flyway 迁移脚本为准；本文用于解释表之间的职责、关联和设计约束。

## 1. 通用约定

- MySQL 8.x，字符集 `utf8mb4`，时间统一保存 UTC。
- 主键使用有序 UUID/ULID 的二进制形式或企业统一 ID；API 对外使用字符串表示。
- 所有可变表包含 `created_at`、`created_by`、`updated_at`、`updated_by` 和 `revision`。
- `code` 是稳定业务编码，名称和说明允许随版本变化。
- 已发布版本不可原地更新。
- 软删除只用于草稿资源；发布资源通过状态和有效期管理。

## 2. 本体与版本

### `ontology`

| 字段 | 说明 |
|---|---|
| `id` | 本体 ID |
| `code` | 全局唯一编码 |
| `name` | 名称 |
| `domain_code` | 领域，例如支付财务 |
| `description` | 业务说明 |
| `owner_org_id` | 负责组织 |
| `owner_user_id` | 负责人 |
| `current_version_id` | 当前发布版本，可空 |
| `status` | ACTIVE/DEPRECATED |

### `ontology_draft`

| 字段 | 说明 |
|---|---|
| `id` | 草稿 ID |
| `ontology_id` | 所属本体 |
| `base_version_id` | 基于的发布版本 |
| `status` | DRAFT/VALIDATING/IN_REVIEW/REJECTED |
| `revision` | 乐观锁版本 |
| `locked_by` | 当前编辑人 |
| `lock_expires_at` | 编辑锁过期时间 |

### `ontology_version`

| 字段 | 说明 |
|---|---|
| `id` | 版本 ID |
| `ontology_id` | 所属本体 |
| `version_no` | 语义版本号 |
| `snapshot_json` | 完整不可变快照 |
| `snapshot_hash` | 内容摘要，用于完整性校验 |
| `change_summary` | 变更说明 |
| `published_at/by` | 发布时间与发布人 |
| `status` | PUBLISHED/DEPRECATED |

## 3. 模型元素

以下定义表都包含 `draft_id` 或 `version_id`，且两者只能有一个非空，用于区分可编辑草稿与发布内容。实现时也可采用工作表与版本表分离方案；一期优先采用分离方案以强化不可变约束。

### 草稿工作表

- `draft_object_type`
- `draft_object_property`
- `draft_relation_type`
- `draft_metric`
- `draft_metric_dimension`
- `draft_data_mapping`
- `draft_join_path`
- `draft_canvas_layout`

### 发布版本表

- `version_object_type`
- `version_object_property`
- `version_relation_type`
- `version_metric`
- `version_metric_dimension`
- `version_data_mapping`
- `version_join_path`

发布时由草稿工作表生成版本表记录和完整快照。运行时查询只读取发布版本表，不读取草稿。

## 4. 对象、属性与关系

### `*_object_type`

| 字段 | 说明 |
|---|---|
| `element_id` | 跨版本稳定的元素 ID |
| `code` | 本体版本内唯一编码 |
| `name` | 业务名称 |
| `kind` | ENTITY/FACT/DIMENSION |
| `description` | 业务定义 |
| `id_property_id` | 对象标识属性 |
| `display_property_id` | 默认展示属性 |
| `security_level` | 安全等级 |

### `*_object_property`

| 字段 | 说明 |
|---|---|
| `element_id` | 稳定元素 ID |
| `object_type_id` | 所属对象 |
| `code/name` | 编码与名称 |
| `data_type` | STRING/INTEGER/DECIMAL/BOOLEAN/DATE/DATETIME/ENUM |
| `nullable` | 是否可空 |
| `is_unique` | 是否唯一 |
| `enum_id` | 枚举引用 |
| `security_level` | 敏感级别 |

### `*_relation_type`

| 字段 | 说明 |
|---|---|
| `element_id` | 稳定元素 ID |
| `code/name` | 编码与名称 |
| `source_object_id` | 起点对象 |
| `target_object_id` | 终点对象 |
| `source_cardinality` | ONE/MANY |
| `target_cardinality` | ONE/MANY |
| `direction` | DIRECTED/BIDIRECTIONAL |

## 5. 指标

### `*_metric`

| 字段 | 说明 |
|---|---|
| `element_id` | 稳定指标 ID |
| `code/name` | 指标编码与名称 |
| `description` | 指标业务口径 |
| `metric_type` | BASE/DERIVED/COMPOSITE |
| `fact_object_id` | 所属事实对象 |
| `aggregation_type` | SUM/COUNT/COUNT_DISTINCT/AVG/RATIO/CUSTOM |
| `expression_dsl` | 受控指标表达式，不直接保存自由 SQL |
| `time_grain` | DAY/MONTH/QUARTER/YEAR |
| `currency_policy` | 原币/本位币/指定币种及汇率规则 |
| `owner_user_id` | 口径负责人 |

### `*_metric_dimension`

保存指标允许使用的维度、最低数据粒度、连接路径和默认层级，避免用户组合出语义错误的查询。

## 6. 数据源与映射

### `data_source`

保存逻辑名称、类型、连接配置引用、SQL 方言、环境和状态。不得保存明文密码。

### `data_source_object` / `data_source_field`

保存从数仓或业务库同步的库、模式、表、视图、字段、类型、注释、更新时间和敏感分类。物理元数据带同步批次号，便于识别字段漂移。

### `*_data_mapping`

| 字段 | 说明 |
|---|---|
| `semantic_element_id` | 被映射的类、属性或指标 |
| `element_kind` | OBJECT/PROPERTY/METRIC |
| `data_source_id` | 数据源 |
| `source_object_id` | 表或视图 |
| `source_field_id` | 直接字段映射时使用 |
| `expression_dsl` | 派生字段或聚合表达式 |
| `grain_json` | 数据粒度声明 |
| `time_field_id` | 事实时间字段 |
| `valid_from/to` | 映射有效期 |

### `*_join_path` / `*_join_step`

连接路径由有序步骤组成，每一步记录左右表、左右字段、连接类型和预期基数。发布前以采样或统计信息验证基数，运行时查询只能选择已发布的连接路径。

## 7. 权限与审计

### `access_policy`

权限主体为公司内部用户、角色或组织，不是商户。策略包含：

- 可访问的本体和版本。
- 可访问的指标和维度。
- 法人、事业部、业务线和成本中心范围。
- 查看商户明细、导出和批量下载等操作权限。
- 字段掩码规则。

### `audit_log`

记录用户、操作、资源、模型版本、问题文本摘要、查询 DSL、查询计划 ID、SQL 摘要、数据范围、返回行数、耗时和导出行为。敏感原文根据公司审计规范加密或脱敏保存。

## 8. 关键约束与索引

- `ontology.code` 全局唯一。
- 各版本内 `(ontology_version_id, code)` 唯一。
- 各草稿内 `(ontology_draft_id, code)` 唯一。
- 版本号 `(ontology_id, version_no)` 唯一。
- 数据源物理对象按 `(data_source_id, catalog, schema, object_name)` 唯一。
- 审计表按月份分区或归档，避免影响在线事务表。
- 对目录搜索、负责人、状态、更新时间和依赖目标建立组合索引。
- JSON 快照不承担高频条件查询，必要字段必须投影到普通列。

## 9. 分析工具执行记录

### `analysis_task`

保存任务类型、工具编码和版本、发起用户、本体版本、权限范围摘要、参数摘要、任务状态、进度、超时、开始/结束时间和错误码。较大输入数据不直接写入任务表。

### `analysis_result`

保存结构化结果、证据引用、使用的数据截止时间、指标口径版本、结果摘要和保留期限。结果必须能够定位到对应查询计划和聚合数据集。

### `tool_definition`

保存已部署工具的编码、版本、参数 Schema、结果 Schema、权限要求、支持粒度、资源限制和启用状态。只有管理员批准并启用的工具才能被本体智能调用。

### `model_interaction_log`

保存模型适配器、模型标识、提示模板版本、脱敏上下文摘要、工具调用链、响应状态、耗时和令牌使用情况。默认不保存未经脱敏的完整业务输入和输出。
