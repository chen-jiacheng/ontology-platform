package com.company.finance.ontology.catalog.web;

import com.company.finance.ontology.catalog.application.CreateOntologyCommand;
import com.company.finance.ontology.catalog.application.OntologyApplicationService;
import com.company.finance.ontology.catalog.domain.Ontology;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/ontologies")
public class OntologyController {
    private final OntologyApplicationService service;

    public OntologyController(OntologyApplicationService service) {
        this.service = service;
    }

    @GetMapping
    public List<Ontology> list() {
        return service.list();
    }

    @GetMapping("/{ontologyId}")
    public Ontology get(@PathVariable String ontologyId) {
        return service.get(ontologyId);
    }

    @DeleteMapping("/{ontologyId}")
    public ResponseEntity<Void> delete(@PathVariable String ontologyId) {
        service.delete(ontologyId);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{ontologyId}")
    public Ontology updateMetadata(@PathVariable String ontologyId, @Valid @RequestBody UpdateOntologyRequest request) {
        return service.updateMetadata(ontologyId, request.name(), request.description(), "demo.finance");
    }

    @PostMapping
    public ResponseEntity<Ontology> create(@Valid @RequestBody CreateOntologyRequest request) {
        Ontology created = service.create(new CreateOntologyCommand(
                request.code(), request.name(), request.domainCode(), request.description(),
                request.ownerOrgId(), request.ownerUserId(), request.templateCode()));
        return ResponseEntity.created(URI.create("/api/v1/ontologies/" + created.id())).body(created);
    }

    public record CreateOntologyRequest(
            @NotBlank @Pattern(regexp = "^[a-z][a-z0-9_]{2,127}$") String code,
            @NotBlank @Size(max = 255) String name,
            @NotBlank @Size(max = 64) String domainCode,
            @Size(max = 4000) String description,
            @NotBlank String ownerOrgId,
            @NotBlank String ownerUserId,
            String templateCode) {
    }

    public record UpdateOntologyRequest(@NotBlank @Size(max = 255) String name, @Size(max = 4000) String description) {}
}
