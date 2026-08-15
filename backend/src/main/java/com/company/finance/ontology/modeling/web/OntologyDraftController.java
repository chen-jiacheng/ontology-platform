package com.company.finance.ontology.modeling.web;

import com.company.finance.ontology.catalog.domain.Ontology;
import com.company.finance.ontology.modeling.application.DraftCommand;
import com.company.finance.ontology.modeling.application.DraftValidationReport;
import com.company.finance.ontology.modeling.application.OntologyDraftService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/ontologies/{ontologyId}/draft")
public class OntologyDraftController {
    private final OntologyDraftService service;

    public OntologyDraftController(OntologyDraftService service) {
        this.service = service;
    }

    @GetMapping
    public Ontology get(@PathVariable String ontologyId) {
        return service.get(ontologyId);
    }

    @PatchMapping
    public Ontology apply(@PathVariable String ontologyId, @Valid @RequestBody ApplyRequest request) {
        return service.apply(ontologyId, request.revision(), request.commands());
    }

    @PostMapping("/validate")
    public DraftValidationReport validate(@PathVariable String ontologyId) {
        return service.validate(ontologyId);
    }

    public record ApplyRequest(@Min(0) long revision, @NotEmpty List<DraftCommand> commands) {
    }
}
