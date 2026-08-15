package com.company.finance.ontology.intelligence;

import com.company.finance.ontology.catalog.domain.OntologyRepository;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** Converts configured business aliases to their canonical ontology element codes before intent parsing. */
@Service
@Profile("mysql")
public class AliasVocabularyService {
    private final OntologyRepository ontologies;

    public AliasVocabularyService(OntologyRepository ontologies) {
        this.ontologies = ontologies;
    }

    public String normalize(String question) {
        String normalized = question;
        for (var entry : aliases().entrySet()) normalized = normalized.replace(entry.getKey(), entry.getValue());
        return normalized;
    }

    public String promptContext() {
        if (aliases().isEmpty()) return "无额外同义词。";
        return aliases().entrySet().stream().map(entry -> entry.getKey() + " → " + entry.getValue())
                .reduce((left, right) -> left + "；" + right).orElse("无额外同义词。");
    }

    private Map<String, String> aliases() {
        Map<String, String> result = new LinkedHashMap<>();
        for (var ontology : ontologies.findAll()) {
            for (JsonNode group : ontology.draftSnapshot().path("terms")) {
                String element = group.path("element").asText();
                if (element.isBlank()) continue;
                String canonical = element.contains(".") ? element.substring(element.lastIndexOf('.') + 1) : element;
                for (JsonNode value : group.path("values")) {
                    String alias = value.isTextual() ? value.asText() : value.path("term").asText();
                    if (!alias.isBlank() && !alias.equals(canonical)) result.put(alias, canonical);
                }
            }
        }
        List<Map.Entry<String, String>> ordered = new ArrayList<>(result.entrySet());
        ordered.sort(Comparator.comparingInt((Map.Entry<String, String> entry) -> entry.getKey().length()).reversed());
        Map<String, String> sorted = new LinkedHashMap<>();
        ordered.forEach(entry -> sorted.put(entry.getKey(), entry.getValue()));
        return sorted;
    }
}
