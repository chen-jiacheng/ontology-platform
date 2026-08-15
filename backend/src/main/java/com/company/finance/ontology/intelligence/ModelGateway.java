package com.company.finance.ontology.intelligence;

import com.fasterxml.jackson.databind.JsonNode;

public interface ModelGateway {
    IntentResult understand(String question, JsonNode previousDsl);

    record IntentResult(JsonNode dsl, String interpretation, boolean needsClarification, String clarification) {
    }
}
