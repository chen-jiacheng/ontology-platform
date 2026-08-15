package com.company.finance.ontology.publication;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("mysql")
public class PublicationController {
    private final PublicationService service;

    public PublicationController(PublicationService service) {
        this.service = service;
    }

    @GetMapping("/api/v1/ontologies/{ontologyId}/reviews")
    public List<PublicationRecordView> list(@PathVariable String ontologyId) {
        return service.list(ontologyId);
    }

    @GetMapping("/api/v1/ontologies/{ontologyId}/versions")
    public List<OntologyVersionView> versions(@PathVariable String ontologyId) {
        return service.versions(ontologyId);
    }

    @GetMapping("/api/v1/ontologies/{ontologyId}/versions/diff")
    public VersionDiff diff(@PathVariable String ontologyId,
                            @RequestParam String from, @RequestParam String to) {
        return service.diff(ontologyId, from, to);
    }

    @PostMapping("/api/v1/ontologies/{ontologyId}/reviews")
    public PublicationRecordView submit(@PathVariable String ontologyId, @Valid @RequestBody SubmitRequest request) {
        return service.submit(ontologyId, request.revision(), request.requestedVersion(), request.comment(), request.actor());
    }

    @PostMapping("/api/v1/publication-records/{recordId}/decision")
    public PublicationRecordView decide(@PathVariable String recordId, @Valid @RequestBody DecisionRequest request) {
        return service.decide(recordId, request.decision(), request.comment(), request.actor());
    }

    public record SubmitRequest(long revision,
                                @NotBlank @Pattern(regexp = "^\\d+\\.\\d+\\.\\d+$") String requestedVersion,
                                @NotBlank String comment,
                                @NotBlank String actor) {
    }

    public record DecisionRequest(@NotBlank @Pattern(regexp = "APPROVE|REJECT") String decision,
                                  String comment,
                                  @NotBlank String actor) {
    }
}
