package com.company.finance.ontology.mapping;

import java.util.List;

public record DataSourceView(String id, String code, String name, String sourceType,
                             String environmentCode, String status, List<PhysicalObject> objects) {
    public record PhysicalObject(String id, String catalogName, String schemaName, String objectName,
                                 String objectType, String description, List<PhysicalField> fields) {
    }
    public record PhysicalField(String id, String fieldName, String nativeType,
                                String normalizedType, boolean nullable, int ordinalNo, String description) {
    }
}
