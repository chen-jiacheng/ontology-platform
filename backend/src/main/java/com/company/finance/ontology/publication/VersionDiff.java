package com.company.finance.ontology.publication;

import java.util.List;

public record VersionDiff(String fromVersion, String toVersion, List<Change> changes) {
    public record Change(String elementKind, String elementCode, String changeType, String beforeName, String afterName) {
    }
}
