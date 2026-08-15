package com.company.finance.ontology.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class FinancialAnalysisServiceTest {
    @Test
    void attributionContributionsReconcileExactly() {
        var item = FinancialAnalysisService.bridge("DOMESTIC",
                new BigDecimal("120"), new BigDecimal("50"),
                new BigDecimal("110"), new BigDecimal("45"));

        BigDecimal sum = item.contributions().values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);

        assertThat(item.budgetGrossProfit().add(sum)).isEqualByComparingTo(item.actualGrossProfit());
        assertThat(item.contributions().get("residual")).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void trendModelRecoversLinearSeries() {
        var model = FinancialAnalysisService.TrendModel.fit(java.util.List.of(10d, 12d, 14d, 16d));
        assertThat(model.predict(4)).isEqualTo(18d);
        assertThat(model.wape(java.util.List.of(10d, 12d, 14d, 16d))).isZero();
    }
}
