package com.company.finance.ontology.catalog.application;

public record CreateOntologyCommand(
        String code,
        String name,
        String domainCode,
        String description,
        String ownerOrgId,
        String ownerUserId,
        String templateCode) {
}
