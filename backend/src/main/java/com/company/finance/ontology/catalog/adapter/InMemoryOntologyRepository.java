package com.company.finance.ontology.catalog.adapter;

import com.company.finance.ontology.catalog.domain.Ontology;
import com.company.finance.ontology.catalog.domain.OntologyRepository;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

@Repository
@Profile("local")
public class InMemoryOntologyRepository implements OntologyRepository {
    private final ConcurrentHashMap<String, Ontology> store = new ConcurrentHashMap<>();

    @Override
    public boolean existsByCode(String code) {
        return store.values().stream().anyMatch(item -> item.code().equals(code));
    }

    @Override
    public Ontology save(Ontology ontology) {
        store.put(ontology.id(), ontology);
        return ontology;
    }

    @Override
    public Optional<Ontology> updateDraft(String ontologyId, long expectedRevision, Ontology updated) {
        return Optional.ofNullable(store.computeIfPresent(ontologyId, (id, current) ->
                current.revision() == expectedRevision ? updated : current))
                .filter(value -> value.revision() == expectedRevision + 1);
    }

    @Override
    public Optional<Ontology> updateMetadata(String ontologyId, String name, String description, java.time.Instant updatedAt, String updatedBy) {
        return Optional.ofNullable(store.computeIfPresent(ontologyId, (id, current) -> new Ontology(
                current.id(), current.code(), name, current.domainCode(), description, current.ownerOrgId(),
                current.ownerUserId(), current.status(), current.draftId(), current.revision(), current.draftSnapshot(),
                current.createdAt(), updatedAt)));
    }

    @Override
    public Optional<Ontology> findById(String id) {
        return Optional.ofNullable(store.get(id));
    }

    @Override
    public List<Ontology> findAll() {
        return store.values().stream()
                .sorted(Comparator.comparing(Ontology::updatedAt).reversed())
                .toList();
    }

    @Override
    public boolean deleteById(String id) {
        return store.remove(id) != null;
    }
}
