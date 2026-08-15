package com.company.finance.ontology.analysis;

public interface AnalysisTool<I, O> {
    String code();
    String version();
    O execute(I input);
}
