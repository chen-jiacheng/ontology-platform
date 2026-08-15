package com.company.finance.ontology.modeling.application;

import com.company.finance.ontology.catalog.domain.Ontology;
import com.company.finance.ontology.catalog.domain.OntologyRepository;
import com.company.finance.ontology.shared.ConflictException;
import com.company.finance.ontology.shared.NotFoundException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;

@Service
public class OntologyDraftService {
    private final OntologyRepository repository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public OntologyDraftService(OntologyRepository repository, ObjectMapper objectMapper, Clock clock) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public Ontology get(String ontologyId) {
        return repository.findById(ontologyId)
                .orElseThrow(() -> new NotFoundException("ONTOLOGY_NOT_FOUND", "本体不存在"));
    }

    public Ontology apply(String ontologyId, long revision, List<DraftCommand> commands) {
        Ontology current = get(ontologyId);
        if (current.revision() != revision) {
            throw new ConflictException("DRAFT_REVISION_CONFLICT", "草稿已被更新，请重新加载");
        }
        ObjectNode snapshot = current.draftSnapshot().deepCopy();
        for (DraftCommand command : commands) {
            applyCommand(snapshot, command);
        }
        Ontology updated = new Ontology(
                current.id(), current.code(), current.name(), current.domainCode(), current.description(),
                current.ownerOrgId(), current.ownerUserId(), current.status(), current.draftId(),
                current.revision() + 1, snapshot, current.createdAt(), clock.instant());
        return repository.updateDraft(ontologyId, revision, updated)
                .orElseThrow(() -> new ConflictException("DRAFT_REVISION_CONFLICT", "草稿已被更新，请重新加载"));
    }

    public DraftValidationReport validate(String ontologyId) {
        JsonNode snapshot = get(ontologyId).draftSnapshot();
        List<DraftValidationReport.Issue> issues = new ArrayList<>();
        Set<String> objectKeys = uniqueCodes(snapshot.path("objects"), "key", "OBJECT_CODE_DUPLICATE", issues);
        uniqueCodes(snapshot.path("metrics"), "code", "METRIC_CODE_DUPLICATE", issues);
        for (JsonNode relation : snapshot.path("relations")) {
            String code = relation.path("code").asText();
            if (!objectKeys.contains(relation.path("source").asText())) {
                issues.add(issue("RELATION_SOURCE_MISSING", "ERROR", "关系起点对象不存在", code));
            }
            if (!objectKeys.contains(relation.path("target").asText())) {
                issues.add(issue("RELATION_TARGET_MISSING", "ERROR", "关系终点对象不存在", code));
            }
        }
        for (JsonNode metric : snapshot.path("metrics")) {
            if (!objectKeys.contains(metric.path("factObject").asText())) {
                issues.add(issue("METRIC_FACT_MISSING", "ERROR", "指标事实对象不存在", metric.path("code").asText()));
            }
        }
        return new DraftValidationReport(issues.stream().noneMatch(i -> i.severity().equals("ERROR")), issues);
    }

    private void applyCommand(ObjectNode snapshot, DraftCommand command) {
        switch (command.type()) {
            case "ADD_OBJECT" -> array(snapshot, "objects").add(command.payload().deepCopy());
            case "UPDATE_OBJECT" -> replaceByKey(array(snapshot, "objects"), "key", command.payload());
            case "REMOVE_OBJECT" -> removeByKey(array(snapshot, "objects"), "key", command.payload().path("key").asText());
            case "ADD_RELATION" -> array(snapshot, "relations").add(command.payload().deepCopy());
            case "UPDATE_RELATION" -> replaceByKey(array(snapshot, "relations"), "code", command.payload());
            case "REMOVE_RELATION" -> removeByKey(array(snapshot, "relations"), "code", command.payload().path("code").asText());
            case "UPSERT_METRIC" -> upsertByKey(array(snapshot, "metrics"), "code", command.payload());
            case "REMOVE_METRIC" -> {
                String code = command.payload().path("code").asText();
                removeByKey(array(snapshot, "metrics"), "code", code);
                removeTermByElement(array(snapshot, "terms"), code, "METRIC");
            }
            case "UPSERT_TERM" -> upsertTerm(array(snapshot, "terms"), command.payload());
            case "REMOVE_TERM" -> removeTerm(array(snapshot, "terms"), command.payload());
            case "UPDATE_CANVAS" -> snapshot.set("canvas", command.payload().deepCopy());
            default -> throw new IllegalArgumentException("Unsupported draft command: " + command.type());
        }
    }

    private ArrayNode array(ObjectNode root, String field) {
        JsonNode value = root.get(field);
        if (value instanceof ArrayNode array) return array;
        ArrayNode created = objectMapper.createArrayNode();
        root.set(field, created);
        return created;
    }

    private void replaceByKey(ArrayNode array, String field, JsonNode payload) {
        String key = required(payload, field);
        for (int i = 0; i < array.size(); i++) {
            if (array.get(i).path(field).asText().equals(key)) {
                array.set(i, payload.deepCopy());
                return;
            }
        }
        throw new NotFoundException("DRAFT_ELEMENT_NOT_FOUND", "草稿元素不存在: " + key);
    }

    private void upsertByKey(ArrayNode array, String field, JsonNode payload) {
        String key = required(payload, field);
        for (int i = 0; i < array.size(); i++) {
            if (array.get(i).path(field).asText().equals(key)) {
                array.set(i, payload.deepCopy());
                return;
            }
        }
        array.add(payload.deepCopy());
    }

    private void removeByKey(ArrayNode array, String field, String key) {
        for (int i = 0; i < array.size(); i++) {
            if (array.get(i).path(field).asText().equals(key)) {
                array.remove(i);
                return;
            }
        }
        throw new NotFoundException("DRAFT_ELEMENT_NOT_FOUND", "草稿元素不存在: " + key);
    }

    private void upsertTerm(ArrayNode terms, JsonNode payload) {
        String element = required(payload, "element");
        String elementKind = required(payload, "elementKind");
        for (int i = 0; i < terms.size(); i++) {
            JsonNode current = terms.get(i);
            if (element.equals(current.path("element").asText()) && elementKind.equals(current.path("elementKind").asText("METRIC"))) {
                terms.set(i, payload.deepCopy());
                return;
            }
        }
        terms.add(payload.deepCopy());
    }

    private void removeTerm(ArrayNode terms, JsonNode payload) {
        String element = required(payload, "element");
        String elementKind = required(payload, "elementKind");
        removeTermByElement(terms, element, elementKind);
    }

    private void removeTermByElement(ArrayNode terms, String element, String elementKind) {
        for (int i = 0; i < terms.size(); i++) {
            JsonNode current = terms.get(i);
            if (element.equals(current.path("element").asText()) && elementKind.equals(current.path("elementKind").asText("METRIC"))) {
                terms.remove(i);
                return;
            }
        }
    }

    private String required(JsonNode payload, String field) {
        String value = payload.path(field).asText();
        if (value.isBlank()) throw new IllegalArgumentException("Missing command payload field: " + field);
        return value;
    }

    private Set<String> uniqueCodes(JsonNode array, String field, String issueCode,
                                    List<DraftValidationReport.Issue> issues) {
        Set<String> codes = new HashSet<>();
        for (JsonNode item : array) {
            String code = item.path(field).asText();
            if (code.isBlank()) issues.add(issue(issueCode, "ERROR", "编码不能为空", null));
            else if (!codes.add(code)) issues.add(issue(issueCode, "ERROR", "编码重复", code));
        }
        return codes;
    }

    private DraftValidationReport.Issue issue(String code, String severity, String message, String elementCode) {
        return new DraftValidationReport.Issue(code, severity, message, elementCode);
    }
}
