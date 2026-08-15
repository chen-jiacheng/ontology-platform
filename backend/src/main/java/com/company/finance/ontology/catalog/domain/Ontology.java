package com.company.finance.ontology.catalog.domain;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;

public record Ontology(
        String id,
        String code,
        String name,
        String domainCode,
        String description,
        String ownerOrgId,
        String ownerUserId,
        String status,
        String draftId,
        long revision,
        JsonNode draftSnapshot,
        Instant createdAt,
        Instant updatedAt) {
}
