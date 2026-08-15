package com.company.finance.ontology.catalog.domain;

import java.util.List;
import java.util.Optional;

public interface OntologyRepository {
    boolean existsByCode(String code);
    Ontology save(Ontology ontology);
    Optional<Ontology> updateDraft(String ontologyId, long expectedRevision, Ontology updated);
    Optional<Ontology> updateMetadata(String ontologyId, String name, String description, java.time.Instant updatedAt, String updatedBy);
    Optional<Ontology> findById(String id);
    List<Ontology> findAll();
    boolean deleteById(String id);
}
