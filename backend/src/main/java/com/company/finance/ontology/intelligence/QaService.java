package com.company.finance.ontology.intelligence;

import com.company.finance.ontology.analysis.FinancialAnalysisService;
import com.company.finance.ontology.query.SemanticQueryService;
import com.company.finance.ontology.shared.NotFoundException;
import com.company.finance.ontology.shared.UlidGenerator;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Clock;
import java.time.Instant;
import java.text.DecimalFormat;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Profile;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
@Profile("mysql")
public class QaService {
    private final ModelGateway model;
    private final SemanticQueryService queries;
    private final UlidGenerator ids;
    private final Clock clock;
    private final FinancialAnalysisService analysis;
    private final String analyticsTable;
    private final ConcurrentHashMap<String, Session> sessions = new ConcurrentHashMap<>();

    public QaService(ModelGateway model, SemanticQueryService queries, UlidGenerator ids, Clock clock,
                     FinancialAnalysisService analysis,
                     @Value("${ontology.analytics-table:demo_payment_monthly}") String analyticsTable) {
        this.model = model;
        this.queries = queries;
        this.ids = ids;
        this.clock = clock;
        this.analysis = analysis;
        this.analyticsTable = analyticsTable;
    }

    public Session create(String ontologyCode, String ontologyVersion) {
        Session session = new Session(ids.next(), ontologyCode,
                ontologyVersion == null || ontologyVersion.isBlank() ? "1.0.0" : ontologyVersion,
                null, clock.instant());
        sessions.put(session.id(), session);
        return session;
    }

    public QaResponse ask(String sessionId, String question, String mode, Integer requestedHorizon, String requestedDimension) {
        Session session = sessions.get(sessionId);
        if (session == null) throw new NotFoundException("QA_SESSION_NOT_FOUND", "问数会话不存在");
        if (!"QUERY".equals(mode) && ("FORECAST".equals(mode) || "ATTRIBUTION".equals(mode) || "SCENARIO".equals(mode) || isAnalysisQuestion(question)))
            return analyze(session, question, mode, requestedHorizon, requestedDimension);
        ModelGateway.IntentResult intent = model.understand(question, session.lastDsl());
        if (intent.needsClarification()) {
            return new QaResponse("NEEDS_CLARIFICATION", intent.clarification(), null, null, List.of(), List.of(), null);
        }
        var plan = queries.plan(intent.dsl());
        var result = queries.execute(plan.planId());
        sessions.put(sessionId, new Session(session.id(), session.ontologyCode(), session.ontologyVersion(), intent.dsl(), session.createdAt()));
        String summary = summarize(result);
        return new QaResponse("COMPLETED", summary, intent.dsl(), result,
                List.of(Map.of("type", "TABLE", "title", "查询结果")),
                List.of("按业务线拆分", "查看月度趋势", "分析毛利差异"), null);
    }

    private boolean isAnalysisQuestion(String question) {
        return question.contains("预测") || question.contains("未来") || question.contains("归因")
                || question.contains("原因") || question.contains("为什么") || question.contains("亏损")
                || question.contains("建议") || question.contains("情景");
    }

    private QaResponse analyze(Session session, String question, String mode, Integer requestedHorizon, String requestedDimension) {
        ModelGateway.IntentResult semanticIntent = model.understand(question, session.lastDsl());
        String llmModel = semanticIntent.dsl() == null ? "规则引擎降级" : semanticIntent.dsl().path("llmModel").asText("规则引擎降级");
        int horizon = requestedHorizon == null ? parseHorizon(question) : Math.max(1, Math.min(12, requestedHorizon));
        String dimension = requestedDimension == null || !List.of("business_line", "product", "channel", "merchant").contains(requestedDimension)
                ? parseDimension(question) : requestedDimension;
        var attribution = analysis.attribution("2025-01", "2026-07", dimension);
        boolean forecasting = "FORECAST".equals(mode) || "SCENARIO".equals(mode) || question.contains("预测") || question.contains("未来") || question.contains("预算");
        var forecast = forecasting ? analysis.forecast(horizon) : null;
        var worst = attribution.breakdown().stream().min((left, right) -> left.variance().compareTo(right.variance())).orElse(null);
        var lossMaking = attribution.breakdown().stream()
                .filter(item -> item.actualGrossProfit().signum() < 0)
                .min((left, right) -> left.actualGrossProfit().compareTo(right.actualGrossProfit())).orElse(null);
        String worstName = worst == null ? "当前分析范围" : worst.dimension();
        String focusName = lossMaking == null ? worstName : lossMaking.dimension();
        String answer = forecast == null
                ? "已完成经营利润分析，重点关注 " + focusName + (lossMaking == null
                    ? "，预算差异为 " + formatMoney(worst == null ? attribution.variance() : worst.variance()) + " 元。"
                    : "，分析期经营亏损 " + formatMoney(lossMaking.actualGrossProfit().abs()) + " 元；最大预算负向差异来自 " + worstName + "。")
                : "预计未来 " + horizon + " 个月毛利为 " + formatMoney(forecast.forecastGrossProfit()) + " 元，预算达成率 "
                    + forecast.estimatedBudgetAchievement().multiply(java.math.BigDecimal.valueOf(100)).setScale(2, java.math.RoundingMode.HALF_UP)
                    + "%；" + (lossMaking == null ? "当前最大负向贡献来自 " + worstName : focusName + " 当前持续亏损，应优先评估预算和产品策略") + "。";
        List<String> conclusions = new java.util.ArrayList<>();
        conclusions.add("实际毛利较预算差异 " + formatMoney(attribution.variance()) + " 元，收入与渠道成本贡献已通过恒等校验。");
        if (forecast != null) conclusions.add("预测基于截至 " + forecast.actualsThrough() + " 的历史数据，回测 WAPE 为 " + forecast.backtestWape() + "。");
        if (worst != null) conclusions.add(worstName + " 是当前最大负向贡献项，毛利差异 " + formatMoney(worst.variance()) + " 元。");
        if (lossMaking != null) conclusions.add(lossMaking.dimension() + " 的实际经营利润为 " + formatMoney(lossMaking.actualGrossProfit()) + " 元，是明确的亏损业务范围。");
        List<Recommendation> recommendations = new java.util.ArrayList<>();
        if (forecast != null && forecast.estimatedBudgetAchievement().compareTo(java.math.BigDecimal.ONE) < 0) {
            recommendations.add(new Recommendation("WARNING", "控制低效业务新增预算",
                    focusName + (lossMaking == null ? " 对毛利差异的负向贡献较大" : " 当前经营利润为负") + "，且整体预算达成率预计低于 100%。",
                    "先暂停该范围新增预算，完成渠道成本与客户留存专项复核后再决定是否退出。",
                    "直接停止业务可能造成客户流失、合同违约或关联收入下降，需先运行退出情景测算。"));
            recommendations.add(new Recommendation("OPPORTUNITY", "向高毛利业务倾斜预算",
                    "应优先选择持续正向贡献且预测区间稳定的业务范围。",
                    "将候选预算调整方案加入情景模拟，比较整体毛利、收入和预算达成率后审批。",
                    "预算迁移效果依赖业务承接能力，不能仅依据单期毛利决定。"));
        } else {
            recommendations.add(new Recommendation("INFO", "继续下钻负向贡献项",
                    worstName + " 是当前最值得解释的范围。", "按产品、渠道和商户继续拆分，并运行改善情景。",
                    "归因结果说明贡献关系，不自动等同于因果关系。"));
        }
        List<LineageItem> lineage = List.of(
                new LineageItem("本体版本", session.ontologyCode() + " · v" + session.ontologyVersion()),
                new LineageItem("指标口径", "gross_profit = payment_income - channel_cost"),
                new LineageItem("分析范围", "2025-01 至 2026-06 · " + dimension),
                new LineageItem("数据来源", analyticsTable + "（通过本体字段映射访问）"),
                new LineageItem("归因工具", attribution.toolVersion()),
                new LineageItem("预测工具", forecast == null ? "未执行" : forecast.modelVersion()),
                new LineageItem("语义模型", llmModel)
        );
        AnalysisPayload payload = new AnalysisPayload(forecast == null ? "ATTRIBUTION" : "FORECAST_ATTRIBUTION",
                "gross_profit", horizon, forecast, attribution, conclusions, recommendations, lineage);
        return new QaResponse("COMPLETED", answer, null, null,
                List.of(Map.of("type", forecast == null ? "WATERFALL" : "FORECAST", "title", "智能分析结果")),
                List.of("为什么这个业务范围持续亏损？", "按产品继续归因", "模拟停止低效产品线后的影响"), payload);
    }

    private int parseHorizon(String question) {
        Matcher matcher = Pattern.compile("(?:未来|预测)[^0-9一二三四五六七八九十]{0,5}([0-9]{1,2})\\s*个?月").matcher(question);
        if (matcher.find()) return Math.max(1, Math.min(12, Integer.parseInt(matcher.group(1))));
        Map<String, Integer> chinese = Map.of("三", 3, "六", 6, "九", 9, "十二", 12);
        for (var entry : chinese.entrySet()) if (question.contains(entry.getKey() + "个月")) return entry.getValue();
        return 6;
    }

    private String parseDimension(String question) {
        if (question.contains("商户")) return "merchant";
        if (question.contains("渠道")) return "channel";
        if (question.contains("产品")) return "product";
        return "business_line";
    }

    private String formatMoney(java.math.BigDecimal value) {
        return new DecimalFormat("#,##0").format(value);
    }

    private String summarize(SemanticQueryService.QueryResult result) {
        if (result.rows().isEmpty()) return "当前条件下没有可用数据。";
        if (result.rows().size() == 1) return "已按发布口径完成查询，结果见指标明细。";
        return "已返回 " + result.rows().size() + " 组结果，可继续按产品、渠道或商户下钻。";
    }

    public record Session(String id, String ontologyCode, String ontologyVersion, JsonNode lastDsl, Instant createdAt) {
    }

    public record QaResponse(String status, String answer, JsonNode query,
                             SemanticQueryService.QueryResult result,
                             List<Map<String, String>> visualizations, List<String> nextActions,
                             AnalysisPayload analysis) {
    }
    public record AnalysisPayload(String type, String metric, int horizonMonths,
                                  FinancialAnalysisService.ForecastResult forecast,
                                  FinancialAnalysisService.AttributionResult attribution,
                                  List<String> conclusions, List<Recommendation> recommendations,
                                  List<LineageItem> lineage) {}
    public record Recommendation(String level, String title, String rationale, String action, String risk) {}
    public record LineageItem(String label, String value) {}
}
