package com.company.finance.ontology.intelligence;

import com.company.finance.ontology.query.SemanticQueryService;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("mysql")
public class RuleBasedModelGateway implements ModelGateway {
    private final SemanticQueryService queries;
    private final AliasVocabularyService vocabulary;

    public RuleBasedModelGateway(SemanticQueryService queries, AliasVocabularyService vocabulary) {
        this.queries = queries;
        this.vocabulary = vocabulary;
    }

    @Override
    public IntentResult understand(String question, JsonNode previousDsl) {
        question = vocabulary.normalize(question);
        List<String> metrics = new ArrayList<>();
        if (question.contains("交易额") || question.contains("交易金额") || question.contains("transaction_amount")) metrics.add("transaction_amount");
        if (question.contains("收入") || question.contains("payment_income")) metrics.add("payment_income");
        if (question.contains("成本") || question.contains("channel_cost")) metrics.add("channel_cost");
        if (question.contains("毛利率")) metrics.add("gross_margin");
        else if (question.contains("毛利") || question.contains("利润")) metrics.add("gross_profit");
        if (question.contains("预算") || question.contains("达成")) {
            metrics.add("budget_income");
            metrics.add("budget_gross_profit");
            metrics.add("budget_achievement");
        }
        if (metrics.isEmpty() && previousDsl != null) {
            for (JsonNode metric : previousDsl.path("metrics")) metrics.add(metric.path("code").asText());
        }
        if (metrics.isEmpty()) {
            return new IntentResult(null, null, true, "请明确要查询收入、渠道成本、毛利或交易金额中的哪一个指标。");
        }
        List<String> dimensions = new ArrayList<>();
        if (question.contains("业务线") || question.contains("business_line")) dimensions.add("business_line");
        if (question.contains("产品") || question.contains("product")) dimensions.add("product");
        if (question.contains("按渠道") || question.contains("各渠道") || question.contains("渠道拆")) dimensions.add("channel");
        if (question.contains("商户")) dimensions.add("merchant");
        if (question.contains("趋势") || question.contains("每月") || question.contains("月份")) dimensions.add("financial_period");
        if (dimensions.isEmpty() && question.contains("再按") && previousDsl != null) {
            for (JsonNode dimension : previousDsl.path("dimensions")) dimensions.add(dimension.path("code").asText());
        }
        JsonNode dsl = queries.standardDsl(metrics.stream().distinct().toList(), dimensions.stream().distinct().toList(),
                "2025-01-01", "2026-07-01");
        return new IntentResult(dsl, "按已发布支付财务本体解析指标与维度", false, null);
    }
}
