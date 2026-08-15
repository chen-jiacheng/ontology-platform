package com.company.finance.ontology.query;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/semantic-queries")
@Profile("mysql")
public class SemanticQueryController {
    private final SemanticQueryService service;

    public SemanticQueryController(SemanticQueryService service) {
        this.service = service;
    }

    @PostMapping("/plan")
    public SemanticQueryService.QueryPlan plan(@RequestBody JsonNode dsl) {
        return service.plan(dsl);
    }

    @PostMapping("/execute")
    public SemanticQueryService.QueryResult execute(@Valid @RequestBody ExecuteRequest request) {
        return service.execute(request.planId());
    }

    public record ExecuteRequest(@NotBlank String planId, boolean confirmed) {
    }
}
