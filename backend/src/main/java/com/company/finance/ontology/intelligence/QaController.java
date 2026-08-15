package com.company.finance.ontology.intelligence;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/qa/sessions")
@Profile("mysql")
public class QaController {
    private final QaService service;

    public QaController(QaService service) {
        this.service = service;
    }

    @PostMapping
    public QaService.Session create(@Valid @RequestBody CreateRequest request) {
        return service.create(request.ontologyCode(), request.ontologyVersion());
    }

    @PostMapping("/{sessionId}/messages")
    public QaService.QaResponse ask(@PathVariable String sessionId, @Valid @RequestBody MessageRequest request) {
        return service.ask(sessionId, request.message(), request.mode(), request.horizonMonths(), request.dimension());
    }

    public record CreateRequest(@NotBlank String ontologyCode, String ontologyVersion) {
    }

    public record MessageRequest(@NotBlank String message, String mode, Integer horizonMonths, String dimension) {
    }
}
