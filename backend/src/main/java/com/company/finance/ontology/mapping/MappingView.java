package com.company.finance.ontology.mapping;

public record MappingView(String id, String ontologyId, String elementKind, String elementCode,
                          String dataSourceId, String sourceObjectId, String sourceFieldId,
                          boolean valid, String validationMessage) {
}
