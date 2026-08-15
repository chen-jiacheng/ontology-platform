package com.company.finance.ontology.mapping;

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
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Profile("mysql")
public class DataMappingController {
    private final DataMappingService service;

    public DataMappingController(DataMappingService service) {
        this.service = service;
    }

    @GetMapping("/data-sources")
    public List<DataSourceView> sources() {
        return service.listSources();
    }

    @PostMapping("/data-sources")
    public DataSourceView register(@Valid @RequestBody RegisterSourceRequest request) {
        return service.registerSource(request.code(), request.name(), request.sourceType(),
                request.environmentCode(), request.connectionMode(), request.connectionRef(), request.jdbcUrl(),
                request.username(), request.password(), "platform.admin");
    }

    @PostMapping("/data-sources/test-connection")
    public java.util.Map<String, Object> testConnection(@Valid @RequestBody TestConnectionRequest request) {
        service.testConnection(request.jdbcUrl(), request.username(), request.password());
        return java.util.Map.of("success", true, "message", "连接成功");
    }

    @PostMapping("/data-sources/demo")
    public DataSourceView registerDemo() {
        return service.registerDemoMart("platform.admin");
    }

    @PostMapping("/data-sources/{sourceId}/sync")
    public DataSourceView sync(@PathVariable String sourceId) {
        return service.sync(sourceId);
    }

    @GetMapping("/data-sources/{sourceId}/metadata")
    public DataSourceView metadata(@PathVariable String sourceId) {
        return service.getSource(sourceId);
    }

    @GetMapping("/ontologies/{ontologyId}/draft/mappings")
    public List<MappingView> mappings(@PathVariable String ontologyId) {
        return service.mappings(ontologyId);
    }

    @PostMapping("/ontologies/{ontologyId}/draft/mappings")
    public MappingView map(@PathVariable String ontologyId, @Valid @RequestBody MappingRequest request) {
        return service.map(ontologyId, request.elementKind(), request.elementCode(), request.dataSourceId(),
                request.sourceObjectId(), request.sourceFieldId(), "data.engineer");
    }

    public record MappingRequest(@NotBlank String elementKind, @NotBlank String elementCode,
                                 @NotBlank String dataSourceId, @NotBlank String sourceObjectId,
                                 String sourceFieldId) {
    }

    public record RegisterSourceRequest(
            @NotBlank @Pattern(regexp = "^[a-z][a-z0-9_]{2,127}$") String code,
            @NotBlank String name,
            @NotBlank String sourceType,
            @NotBlank String environmentCode,
            @NotBlank String connectionMode,
            String connectionRef, String jdbcUrl, String username, String password) {
    }
    public record TestConnectionRequest(@NotBlank String jdbcUrl, @NotBlank String username, @NotBlank String password) {}
}
