package com.company.finance.ontology.modeling.application;

import java.util.List;

public record DraftValidationReport(boolean valid, List<Issue> issues) {
    public record Issue(String code, String severity, String message, String elementCode) {
    }
}
