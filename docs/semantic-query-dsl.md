# 语义查询 DSL v1

## 1. 目标

DSL 是自然语言、标准查询构建器和物理 SQL 之间的安全契约。它只引用已发布本体中的稳定编码，不包含物理表名、字段名或自由 SQL。

```text
自然语言/查询构建器
  → SemanticQuery DSL
  → 语义校验与权限收窄
  → QueryPlan
  → 目标数仓方言 SQL
```

## 2. 顶层结构

```json
{
  "ontology": {
    "code": "payment_finance",
    "version": "1.3.0"
  },
  "metrics": [
    {"code": "payment_income"},
    {"code": "gross_profit"},
    {"code": "gross_margin"}
  ],
  "dimensions": [
    {"code": "business_line", "level": "business_line"}
  ],
  "timeRange": {
    "type": "PERIOD",
    "period": "2026-07",
    "calendar": "FINANCIAL"
  },
  "filters": [],
  "comparisons": [
    {"type": "BUDGET", "budgetVersion": "FY2026_APPROVED"},
    {"type": "YEAR_OVER_YEAR"}
  ],
  "currency": {
    "mode": "REPORTING_CURRENCY",
    "code": "CNY",
    "fxPolicy": "FINANCE_MONTHLY_RATE"
  },
  "orderBy": [
    {"field": "gross_profit.variance.BUDGET", "direction": "ASC"}
  ],
  "limit": 50,
  "resultMode": "AGGREGATED"
}
```

## 3. 指标

`metrics` 至少一个，最多数量由服务端策略控制。指标可携带受支持的展示选项，但不得覆盖已发布口径：

```json
{
  "code": "payment_income",
  "alias": "收入",
  "format": {"unit": "TEN_THOUSAND", "decimals": 2}
}
```

`alias` 和 `format` 只影响展示，不改变计算。

## 4. 维度

```json
{
  "code": "merchant",
  "level": "merchant",
  "attributes": ["merchant_name", "merchant_industry"]
}
```

服务端校验指标是否允许该维度、粒度是否兼容、连接路径是否唯一，以及用户是否具有商户明细查看权限。

## 5. 时间范围

支持明确期间和受控预设：

```json
{"type": "PRESET", "preset": "LAST_CLOSED_MONTH", "calendar": "FINANCIAL"}
```

```json
{
  "type": "RANGE",
  "start": "2026-01-01",
  "endExclusive": "2026-08-01",
  "grain": "MONTH",
  "calendar": "FINANCIAL"
}
```

结束时间使用开区间，避免日期时间边界歧义。自然语言中的“本月”必须结合数据关账状态判断是否需要澄清。

## 6. 过滤条件

```json
{
  "field": "business_line.code",
  "operator": "IN",
  "values": ["CROSS_BORDER", "ONLINE_ACQUIRING"]
}
```

允许的操作符：`EQ`、`NE`、`IN`、`NOT_IN`、`GT`、`GTE`、`LT`、`LTE`、`BETWEEN`、`IS_NULL`、`IS_NOT_NULL`。字符串模糊查询只对本体明确标记可搜索的属性开放。

过滤组：

```json
{
  "logic": "AND",
  "conditions": [
    {"field": "region.code", "operator": "EQ", "values": ["SEA"]},
    {"field": "merchant.status", "operator": "EQ", "values": ["ACTIVE"]}
  ]
}
```

一期限制嵌套深度和条件数量。权限过滤由服务端附加，不能由客户端删除或放宽。

## 7. 比较

| 类型 | 说明 |
|---|---|
| `BUDGET` | 与指定已批准预算版本比较 |
| `PREVIOUS_PERIOD` | 与上一个等长期间比较 |
| `YEAR_OVER_YEAR` | 与去年对应期间比较 |
| `FORECAST_VERSION` | 与指定预测版本比较 |

比较结果由查询计划生成差值、变化率或达成率。百分点变化与百分比变化使用不同字段类型。

## 8. 币种

- `ORIGINAL`：按原币分组，不跨币种合计。
- `REPORTING_CURRENCY`：按财务批准汇率折算到报告币种。
- `CONSTANT_CURRENCY`：使用基准期间汇率进行可比分析。

跨币种合计而未指定合法折算策略时拒绝执行。

## 9. 下钻

下钻是在上一份 DSL 上产生受控变更：

```json
{
  "operation": "DRILL_DOWN",
  "baseQueryId": "01K...",
  "addDimension": {"code": "merchant", "level": "merchant"},
  "filters": [
    {"field": "product.code", "operator": "EQ", "values": ["CROSS_BORDER_PAY"]}
  ],
  "limit": 20
}
```

服务端重新执行全部语义和权限校验，不信任基础查询的前端副本。

## 10. 归因请求

```json
{
  "tool": "variance_bridge",
  "ontologyVersion": "1.3.0",
  "targetMetric": "gross_profit",
  "actualQuery": {},
  "baseline": {
    "type": "BUDGET",
    "version": "FY2026_APPROVED"
  },
  "factors": [
    "volume",
    "revenue_rate",
    "channel_cost_rate",
    "mix",
    "fx"
  ],
  "breakdownDimensions": ["business_line", "product", "channel"],
  "topN": 20
}
```

## 11. 预测请求

```json
{
  "tool": "forecast_baseline",
  "ontologyVersion": "1.3.0",
  "metrics": ["payment_income", "channel_cost"],
  "scope": {
    "dimensions": ["business_line"],
    "filters": []
  },
  "actualsThrough": "2026-07-31",
  "forecastThrough": "2026-12-31",
  "grain": "MONTH",
  "budgetVersion": "FY2026_APPROVED",
  "confidenceLevels": [0.8, 0.95]
}
```

毛利和毛利率由预测收入与成本一致推导，不允许在同一任务中产生相互矛盾的独立预测。

## 12. QueryPlan

DSL 校验通过后，服务端生成不可由客户端修改的计划：

```json
{
  "planId": "01K...",
  "ontologyVersionId": "01K...",
  "dslHash": "sha256:...",
  "permissionScopeHash": "sha256:...",
  "resolvedMetrics": [],
  "resolvedDimensions": [],
  "joinPathIds": [],
  "estimatedCost": {"level": "LOW", "scannedBytes": 0},
  "sensitivity": "INTERNAL",
  "requiresConfirmation": false,
  "expiresAt": "2026-08-14T10:05:00Z"
}
```

执行接口只接受未过期的 `planId`。计划绑定用户、权限范围、本体版本和 DSL 内容摘要。

## 13. 校验顺序

1. JSON Schema 和字段数量限制。
2. 本体与版本存在且已发布。
3. 指标、维度、属性和枚举存在。
4. 指标与维度的粒度和连接路径兼容。
5. 时间、币种和比较口径完整。
6. 用户具有本体、指标、维度和操作权限。
7. 服务端附加组织数据范围过滤。
8. 估算扫描量、执行时间和敏感等级。
9. 编译目标 SQL 并生成查询计划。

任一步失败都返回稳定错误码和可修正信息，不让大模型根据数据库错误自行猜测。

## 14. 版本策略

- DSL 协议使用独立的 `schemaVersion`，默认 `1.0`。
- 本体版本必须明确或由会话固定。
- 已保存分析视图升级到新本体版本前执行兼容性检查。
- 删除指标、改变聚合方式、改变事实粒度或币种口径视为破坏性变更。
