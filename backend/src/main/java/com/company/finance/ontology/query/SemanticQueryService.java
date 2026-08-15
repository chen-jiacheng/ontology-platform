package com.company.finance.ontology.query;

import com.company.finance.ontology.shared.NotFoundException;
import com.company.finance.ontology.shared.UlidGenerator;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;

@Service
@Profile("mysql")
public class SemanticQueryService {
    private static final Map<String, String> METRICS = Map.ofEntries(
            Map.entry("transaction_amount", "SUM(transaction_amount)"),
            Map.entry("transaction_count", "SUM(transaction_count)"),
            Map.entry("payment_income", "SUM(payment_income)"),
            Map.entry("channel_cost", "SUM(channel_cost)"),
            Map.entry("gross_profit", "SUM(payment_income - channel_cost)"),
            Map.entry("gross_margin", "(SUM(payment_income)-SUM(channel_cost))/NULLIF(SUM(payment_income),0)"),
            Map.entry("budget_income", "SUM(budget_income)"),
            Map.entry("budget_channel_cost", "SUM(budget_channel_cost)"),
            Map.entry("service_fee_revenue", "SUM(service_fee_revenue)"),
            Map.entry("data_processing_revenue", "SUM(data_processing_revenue)"),
            Map.entry("cross_border_revenue", "SUM(cross_border_revenue)"),
            Map.entry("value_added_revenue", "SUM(value_added_revenue)"),
            Map.entry("client_incentive", "SUM(client_incentive)"),
            Map.entry("network_cost", "SUM(network_cost)"),
            Map.entry("fraud_loss", "SUM(fraud_loss)"),
            Map.entry("credit_loss", "SUM(credit_loss)"),
            Map.entry("operations_expense", "SUM(operations_expense)"),
            Map.entry("budget_gross_profit", "SUM(budget_income-budget_channel_cost)"),
            Map.entry("budget_achievement", "SUM(payment_income)/NULLIF(SUM(budget_income),0)"));
    private static final Map<String, String> DIMENSIONS = Map.of(
            "financial_period", "financial_period",
            "business_line", "business_line_code",
            "product", "product_code",
            "merchant", "merchant_code",
            "channel", "channel_code");

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final UlidGenerator ids;
    private final Clock clock;
    private final ConcurrentHashMap<String, QueryPlan> plans = new ConcurrentHashMap<>();
    private final String analyticsTable;
    private final String ontologyCode;
    private final String ontologyVersion;

    public SemanticQueryService(JdbcTemplate jdbc, ObjectMapper mapper, UlidGenerator ids, Clock clock,
                                @Value("${ontology.analytics-table:demo_payment_monthly}") String analyticsTable,
                                @Value("${ontology.analytics-ontology-code:payment_company_finance}") String ontologyCode,
                                @Value("${ontology.analytics-ontology-version:2.0.0}") String ontologyVersion) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.ids = ids;
        this.clock = clock;
        if (!analyticsTable.matches("[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)?")) throw new IllegalArgumentException("分析表配置非法");
        this.analyticsTable = analyticsTable;
        this.ontologyCode = ontologyCode;
        this.ontologyVersion = ontologyVersion;
    }

    public QueryPlan plan(JsonNode dsl) {
        List<String> metrics = strings(dsl.path("metrics"), "code");
        List<String> dimensions = strings(dsl.path("dimensions"), "code");
        if (metrics.isEmpty()) throw new IllegalArgumentException("至少选择一个指标");
        rejectUnknown(metrics, METRICS.keySet(), "指标");
        rejectUnknown(dimensions, DIMENSIONS.keySet(), "维度");
        if (dimensions.size() > 5 || metrics.size() > 10) throw new IllegalArgumentException("查询维度或指标过多");
        int limit = Math.min(Math.max(dsl.path("limit").asInt(100), 1), 1000);
        ObjectNode normalized = dsl.deepCopy();
        normalized.put("limit", limit);
        String planId = ids.next();
        QueryPlan plan = new QueryPlan(planId, normalized, metrics, dimensions, "INTERNAL", false,
                clock.instant().plus(5, ChronoUnit.MINUTES));
        plans.put(planId, plan);
        return plan;
    }

    public QueryResult execute(String planId) {
        QueryPlan plan = plans.get(planId);
        if (plan == null || plan.expiresAt().isBefore(clock.instant())) {
            throw new NotFoundException("QUERY_PLAN_EXPIRED", "查询计划不存在或已过期");
        }
        List<Object> parameters = new ArrayList<>();
        StringBuilder sql = new StringBuilder("select ");
        List<String> selects = new ArrayList<>();
        for (String dimension : plan.dimensions()) selects.add(DIMENSIONS.get(dimension) + " as `" + dimension + "`");
        for (String metric : plan.metrics()) selects.add(METRICS.get(metric) + " as `" + metric + "`");
        sql.append(String.join(",", selects)).append(" from ").append(analyticsTable).append(" where 1=1");
        JsonNode timeRange = plan.dsl().path("timeRange");
        if (timeRange.hasNonNull("start")) {
            sql.append(" and financial_period >= ?");
            parameters.add(timeRange.path("start").asText().substring(0, 7));
        }
        if (timeRange.hasNonNull("endExclusive")) {
            sql.append(" and financial_period < ?");
            parameters.add(timeRange.path("endExclusive").asText().substring(0, 7));
        }
        for (JsonNode filter : plan.dsl().path("filters")) {
            String field = filter.path("field").asText();
            String column = DIMENSIONS.get(field);
            if (column == null) throw new IllegalArgumentException("不允许过滤字段: " + field);
            String operator = filter.path("operator").asText("EQ");
            if (!"EQ".equals(operator)) throw new IllegalArgumentException("一期仅允许 EQ 过滤");
            sql.append(" and ").append(column).append(" = ?");
            parameters.add(filter.path("value").asText());
        }
        if (!plan.dimensions().isEmpty()) {
            sql.append(" group by ").append(String.join(",", plan.dimensions().stream().map(DIMENSIONS::get).toList()));
        }
        sql.append(" limit ?");
        parameters.add(plan.dsl().path("limit").asInt());
        List<Map<String, Object>> rows = jdbc.queryForList(sql.toString(), parameters.toArray());
        String dataAsOf = jdbc.queryForObject("select date_format(max(data_as_of),'%Y-%m-%dT%H:%i:%sZ') from " + analyticsTable, String.class);
        return new QueryResult("COMPLETED", planId, plan.metrics(), plan.dimensions(), rows, dataAsOf,
                List.of(Map.of("type", "ONTOLOGY_VERSION", "value", ontologyCode + ":" + ontologyVersion),
                        Map.of("type", "PHYSICAL_SOURCE", "value", analyticsTable),
                        Map.of("type", "QUERY_PLAN", "value", planId)));
    }

    public JsonNode standardDsl(List<String> metrics, List<String> dimensions, String start, String endExclusive) {
        ObjectNode dsl = mapper.createObjectNode();
        dsl.put("schemaVersion", "1.0");
        ObjectNode ontology = dsl.putObject("ontology");
        ontology.put("code", ontologyCode);
        ontology.put("version", ontologyVersion);
        var metricArray = dsl.putArray("metrics");
        metrics.forEach(code -> metricArray.addObject().put("code", code));
        var dimensionArray = dsl.putArray("dimensions");
        dimensions.forEach(code -> dimensionArray.addObject().put("code", code));
        ObjectNode time = dsl.putObject("timeRange");
        if (start != null) time.put("start", start);
        if (endExclusive != null) time.put("endExclusive", endExclusive);
        dsl.putArray("filters");
        dsl.put("limit", 100);
        return dsl;
    }

    private List<String> strings(JsonNode values, String field) {
        List<String> result = new ArrayList<>();
        for (JsonNode value : values) result.add(value.isTextual() ? value.asText() : value.path(field).asText());
        return result;
    }

    private void rejectUnknown(List<String> values, Set<String> allowed, String label) {
        for (String value : values) if (!allowed.contains(value)) throw new IllegalArgumentException("未知" + label + ": " + value);
    }

    public record QueryPlan(String planId, JsonNode dsl, List<String> metrics, List<String> dimensions,
                            String sensitivity, boolean requiresConfirmation, Instant expiresAt) {
    }

    public record QueryResult(String status, String planId, List<String> metrics, List<String> dimensions,
                              List<Map<String, Object>> rows, String dataAsOf, List<Map<String, String>> evidence) {
    }
}
