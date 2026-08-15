package com.company.finance.ontology.analysis;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;

@Service
@Profile("mysql")
public class FinancialAnalysisService {
    private final JdbcTemplate jdbc;
    private final String analyticsTable;

    public FinancialAnalysisService(JdbcTemplate jdbc,
                                    @Value("${ontology.analytics-table:demo_payment_monthly}") String analyticsTable) {
        this.jdbc = jdbc;
        if (!analyticsTable.matches("[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)?")) throw new IllegalArgumentException("分析表配置非法");
        this.analyticsTable = analyticsTable;
    }

    public AttributionResult attribution(String start, String endExclusive, String dimension) {
        String dimensionColumn = switch (dimension) {
            case "business_line" -> "business_line_code";
            case "product" -> "product_code";
            case "channel" -> "channel_code";
            case "merchant" -> "merchant_code";
            default -> throw new IllegalArgumentException("不支持的归因维度: " + dimension);
        };
        String sql = """
                select %s as dimension_value,
                       sum(payment_income) actual_income, sum(channel_cost) actual_cost,
                       sum(budget_income) budget_income, sum(budget_channel_cost) budget_cost
                  from %s
                 where financial_period>=? and financial_period<?
                 group by %s order by %s
                """.formatted(dimensionColumn, analyticsTable, dimensionColumn, dimensionColumn);
        List<AttributionItem> items = jdbc.query(sql, (rs, rowNum) -> bridge(
                rs.getString("dimension_value"), rs.getBigDecimal("actual_income"),
                rs.getBigDecimal("actual_cost"), rs.getBigDecimal("budget_income"),
                rs.getBigDecimal("budget_cost")), start, endExclusive);
        BigDecimal actual = items.stream().map(AttributionItem::actualGrossProfit).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal budget = items.stream().map(AttributionItem::budgetGrossProfit).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal income = items.stream().map(item -> item.contributions().get("income_variance")).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal cost = items.stream().map(item -> item.contributions().get("channel_cost_variance")).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal residual = actual.subtract(budget).subtract(income).subtract(cost);
        Map<String, BigDecimal> contributions = new LinkedHashMap<>();
        contributions.put("income_variance", income);
        contributions.put("channel_cost_variance", cost);
        contributions.put("residual", residual);
        return new AttributionResult("gross_profit", start, endExclusive, "BUDGET", budget, actual,
                actual.subtract(budget), contributions, items, "CNY", "1.0.0");
    }

    static AttributionItem bridge(String dimension, BigDecimal actualIncome, BigDecimal actualCost,
                                  BigDecimal budgetIncome, BigDecimal budgetCost) {
        BigDecimal actualProfit = actualIncome.subtract(actualCost);
        BigDecimal budgetProfit = budgetIncome.subtract(budgetCost);
        Map<String, BigDecimal> contributions = new LinkedHashMap<>();
        contributions.put("income_variance", actualIncome.subtract(budgetIncome));
        contributions.put("channel_cost_variance", actualCost.subtract(budgetCost).negate());
        contributions.put("residual", actualProfit.subtract(budgetProfit)
                .subtract(contributions.get("income_variance"))
                .subtract(contributions.get("channel_cost_variance")));
        return new AttributionItem(dimension, budgetProfit, actualProfit, actualProfit.subtract(budgetProfit), contributions);
    }

    public ForecastResult forecast(int horizonMonths) {
        if (horizonMonths < 1 || horizonMonths > 12) throw new IllegalArgumentException("预测月份必须在 1 到 12 之间");
        List<MonthlyActual> history = jdbc.query("""
                select financial_period,sum(payment_income) income,sum(channel_cost) cost,
                       sum(budget_income) budget_income,sum(budget_channel_cost) budget_cost
                  from %s group by financial_period order by financial_period
                """.formatted(analyticsTable), (rs, rowNum) -> new MonthlyActual(rs.getString("financial_period"),
                rs.getDouble("income"), rs.getDouble("cost"), rs.getDouble("budget_income"), rs.getDouble("budget_cost")));
        if (history.size() < 12) throw new IllegalStateException("历史数据不足 12 个月，拒绝生成预测");
        TrendModel income = TrendModel.fit(history.stream().map(MonthlyActual::income).toList());
        TrendModel cost = TrendModel.fit(history.stream().map(MonthlyActual::cost).toList());
        TrendModel budgetIncome = TrendModel.fit(history.stream().map(MonthlyActual::budgetIncome).toList());
        TrendModel budgetCost = TrendModel.fit(history.stream().map(MonthlyActual::budgetCost).toList());
        YearMonth last = YearMonth.parse(history.getLast().period());
        List<ForecastPoint> points = new ArrayList<>();
        double forecastIncomeSum = 0, forecastCostSum = 0, forecastBudgetProfitSum = 0;
        for (int step = 1; step <= horizonMonths; step++) {
            double predictedIncome = Math.max(0, income.predict(history.size() + step - 1));
            double predictedCost = Math.max(0, cost.predict(history.size() + step - 1));
            double predictedProfit = predictedIncome - predictedCost;
            double budgetProfit = Math.max(0, budgetIncome.predict(history.size() + step - 1)
                    - budgetCost.predict(history.size() + step - 1));
            points.add(new ForecastPoint(last.plusMonths(step).toString(), round(predictedIncome), round(predictedCost),
                    round(predictedProfit), round(Math.max(0, predictedProfit - 1.96 * Math.hypot(income.rmse(), cost.rmse()))),
                    round(predictedProfit + 1.96 * Math.hypot(income.rmse(), cost.rmse())), round(budgetProfit)));
            forecastIncomeSum += predictedIncome;
            forecastCostSum += predictedCost;
            forecastBudgetProfitSum += budgetProfit;
        }
        double actualProfit = history.stream().mapToDouble(item -> item.income() - item.cost()).sum();
        double historicalBudgetProfit = history.stream().mapToDouble(item -> item.budgetIncome() - item.budgetCost()).sum();
        double forecastProfit = forecastIncomeSum - forecastCostSum;
        double achievement = (actualProfit + forecastProfit) / (historicalBudgetProfit + forecastBudgetProfitSum);
        String confidence = Math.max(income.wape(history.stream().map(MonthlyActual::income).toList()),
                cost.wape(history.stream().map(MonthlyActual::cost).toList())) < 0.10 ? "HIGH" : "MEDIUM";
        List<String> advice = new ArrayList<>();
        if (achievement < 1) advice.add("预计毛利预算存在缺口，建议优先复核渠道成本率较高的业务线。依据：基准预测预算达成率低于 100%。");
        else advice.add("基准预测显示毛利预算可达成，建议关注预测区间下界并保持渠道成本率稳定。");
        return new ForecastResult(history.getLast().period(), horizonMonths, points, round(forecastIncomeSum),
                round(forecastCostSum), round(forecastProfit), round(achievement), confidence,
                round(income.wape(history.stream().map(MonthlyActual::income).toList())), advice, "linear_trend_v1");
    }

    public ScenarioResult scenario(int horizonMonths, double incomeGrowthPct, double costRateDeltaPct) {
        ForecastResult baseline = forecast(horizonMonths);
        double adjustedIncome = baseline.forecastIncome().doubleValue() * (1 + incomeGrowthPct / 100.0);
        double baselineCost = baseline.forecastCost().doubleValue();
        double adjustedCost = baselineCost + adjustedIncome * costRateDeltaPct / 100.0;
        double adjustedProfit = adjustedIncome - adjustedCost;
        double baselineProfit = baseline.forecastGrossProfit().doubleValue();
        List<String> advice = List.of("情景相对基准毛利变化 " + round(adjustedProfit - baselineProfit) + " CNY；该数字来自确定性情景公式。" );
        return new ScenarioResult(horizonMonths, incomeGrowthPct, costRateDeltaPct,
                baseline.forecastGrossProfit(), round(adjustedProfit), round(adjustedProfit - baselineProfit), advice);
    }

    private static BigDecimal round(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }

    public record AttributionResult(String targetMetric, String start, String endExclusive, String baselineType,
                                    BigDecimal baseline, BigDecimal actual, BigDecimal variance,
                                    Map<String, BigDecimal> contributions, List<AttributionItem> breakdown,
                                    String currency, String toolVersion) {
    }
    public record AttributionItem(String dimension, BigDecimal budgetGrossProfit, BigDecimal actualGrossProfit,
                                  BigDecimal variance, Map<String, BigDecimal> contributions) {
    }
    record MonthlyActual(String period, double income, double cost, double budgetIncome, double budgetCost) {
    }
    public record ForecastPoint(String period, BigDecimal income, BigDecimal cost, BigDecimal grossProfit,
                                BigDecimal lower95, BigDecimal upper95, BigDecimal budgetGrossProfit) {
    }
    public record ForecastResult(String actualsThrough, int horizonMonths, List<ForecastPoint> points,
                                 BigDecimal forecastIncome, BigDecimal forecastCost, BigDecimal forecastGrossProfit,
                                 BigDecimal estimatedBudgetAchievement, String confidence,
                                 BigDecimal backtestWape, List<String> advice, String modelVersion) {
    }
    public record ScenarioResult(int horizonMonths, double incomeGrowthPct, double costRateDeltaPct,
                                 BigDecimal baselineGrossProfit, BigDecimal adjustedGrossProfit,
                                 BigDecimal impact, List<String> advice) {
    }

    static record TrendModel(double intercept, double slope, double rmse) {
        static TrendModel fit(List<Double> values) {
            int n = values.size();
            double meanX = (n - 1) / 2.0;
            double meanY = values.stream().mapToDouble(Double::doubleValue).average().orElseThrow();
            double numerator = 0, denominator = 0;
            for (int i = 0; i < n; i++) {
                numerator += (i - meanX) * (values.get(i) - meanY);
                denominator += (i - meanX) * (i - meanX);
            }
            double slope = denominator == 0 ? 0 : numerator / denominator;
            double intercept = meanY - slope * meanX;
            double squared = 0;
            for (int i = 0; i < n; i++) squared += Math.pow(values.get(i) - (intercept + slope * i), 2);
            return new TrendModel(intercept, slope, Math.sqrt(squared / Math.max(1, n - 2)));
        }
        double predict(int index) { return intercept + slope * index; }
        double wape(List<Double> actual) {
            double error = 0, total = 0;
            for (int i = 0; i < actual.size(); i++) { error += Math.abs(actual.get(i) - predict(i)); total += Math.abs(actual.get(i)); }
            return total == 0 ? 0 : error / total;
        }
    }
}
