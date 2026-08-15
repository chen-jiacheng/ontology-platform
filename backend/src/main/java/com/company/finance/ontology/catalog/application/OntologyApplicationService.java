package com.company.finance.ontology.catalog.application;

import com.company.finance.ontology.catalog.domain.Ontology;
import com.company.finance.ontology.catalog.domain.OntologyRepository;
import com.company.finance.ontology.catalog.template.OntologyTemplateCatalog;
import com.company.finance.ontology.shared.ConflictException;
import com.company.finance.ontology.shared.NotFoundException;
import com.company.finance.ontology.shared.UlidGenerator;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class OntologyApplicationService {
    private final OntologyRepository repository;
    private final OntologyTemplateCatalog templates;
    private final UlidGenerator ids;
    private final Clock clock;

    public OntologyApplicationService(
            OntologyRepository repository,
            OntologyTemplateCatalog templates,
            UlidGenerator ids,
            Clock clock) {
        this.repository = repository;
        this.templates = templates;
        this.ids = ids;
        this.clock = clock;
    }

    public Ontology create(CreateOntologyCommand command) {
        if (repository.existsByCode(command.code())) {
            throw new ConflictException("ONTOLOGY_CODE_EXISTS", "本体编码已存在");
        }
        var template = templates.load(command.templateCode());
        Instant now = clock.instant();
        return repository.save(new Ontology(
                ids.next(),
                command.code(),
                command.name(),
                command.domainCode(),
                command.description(),
                command.ownerOrgId(),
                command.ownerUserId(),
                "ACTIVE",
                ids.next(),
                0,
                template,
                now,
                now));
    }

    public Ontology get(String id) {
        return repository.findById(id)
                .orElseThrow(() -> new NotFoundException("ONTOLOGY_NOT_FOUND", "本体不存在"));
    }

    public List<Ontology> list() {
        return repository.findAll();
    }

    public Ontology updateMetadata(String id, String name, String description, String actor) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("本体名称不能为空");
        return repository.updateMetadata(id, name.trim(), description, clock.instant(), actor)
                .orElseThrow(() -> new NotFoundException("ONTOLOGY_NOT_FOUND", "本体不存在"));
    }

    public void delete(String id) {
        if (!repository.deleteById(id)) {
            throw new NotFoundException("ONTOLOGY_NOT_FOUND", "本体不存在");
        }
    }
}
