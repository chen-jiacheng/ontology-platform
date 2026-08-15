package com.company.finance.ontology.modeling.application;

import com.fasterxml.jackson.databind.JsonNode;

public record DraftCommand(String commandId, String type, JsonNode payload) {
}
