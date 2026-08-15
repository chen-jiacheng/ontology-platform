package com.company.finance.ontology.publication;

import java.time.Instant;

public record PublicationRecordView(
        String id,
        String ontologyId,
        String status,
        String requestedVersion,
        String publishedVersionId,
        Instant requestedAt,
        String requestedBy,
        Instant reviewedAt,
        String reviewedBy,
        String reviewComment) {
}
