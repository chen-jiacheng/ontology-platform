package com.company.finance.ontology.analysis;

import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/analysis")
@Profile("mysql")
public class FinancialAnalysisController {
    private final FinancialAnalysisService service;

    public FinancialAnalysisController(FinancialAnalysisService service) {
        this.service = service;
    }

    @PostMapping("/attribution")
    public FinancialAnalysisService.AttributionResult attribution(@RequestBody AttributionRequest request) {
        return service.attribution(request.start(), request.endExclusive(), request.dimension());
    }

    @PostMapping("/forecast")
    public FinancialAnalysisService.ForecastResult forecast(@RequestBody ForecastRequest request) {
        return service.forecast(request.horizonMonths());
    }

    @PostMapping("/scenario")
    public FinancialAnalysisService.ScenarioResult scenario(@RequestBody ScenarioRequest request) {
        return service.scenario(request.horizonMonths(), request.incomeGrowthPct(), request.costRateDeltaPct());
    }

    public record AttributionRequest(String start, String endExclusive, String dimension) {
    }
    public record ForecastRequest(int horizonMonths) {
    }
    public record ScenarioRequest(int horizonMonths, double incomeGrowthPct, double costRateDeltaPct) {
    }
}
