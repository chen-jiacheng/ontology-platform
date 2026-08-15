package com.company.finance.ontology.publication;

import java.time.Instant;

public record OntologyVersionView(
        String id, String ontologyId, String versionNo, String status,
        String changeSummary, Instant publishedAt, String publishedBy) {
}
