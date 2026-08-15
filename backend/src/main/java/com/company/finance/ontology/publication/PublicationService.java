package com.company.finance.ontology.publication;

import com.company.finance.ontology.catalog.domain.Ontology;
import com.company.finance.ontology.modeling.application.OntologyDraftService;
import com.company.finance.ontology.shared.ConflictException;
import com.company.finance.ontology.shared.NotFoundException;
import com.company.finance.ontology.shared.UlidGenerator;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("mysql")
public class PublicationService {
    private final JdbcTemplate jdbc;
    private final OntologyDraftService drafts;
    private final ObjectMapper objectMapper;
    private final UlidGenerator ids;
    private final Clock clock;

    public PublicationService(JdbcTemplate jdbc, OntologyDraftService drafts, ObjectMapper objectMapper,
                              UlidGenerator ids, Clock clock) {
        this.jdbc = jdbc;
        this.drafts = drafts;
        this.objectMapper = objectMapper;
        this.ids = ids;
        this.clock = clock;
    }

    @Transactional
    public PublicationRecordView submit(String ontologyId, long revision, String requestedVersion,
                                        String comment, String actor) {
        Ontology ontology = drafts.get(ontologyId);
        if (ontology.revision() != revision) {
            throw new ConflictException("DRAFT_REVISION_CONFLICT", "草稿已被更新，请重新加载");
        }
        var report = drafts.validate(ontologyId);
        if (!report.valid()) {
            throw new ConflictException("DRAFT_VALIDATION_FAILED", "草稿校验未通过");
        }
        Integer duplicate = jdbc.queryForObject(
                "select count(*) from ontology_version where ontology_id=? and version_no=?",
                Integer.class, ontologyId, requestedVersion);
        if (duplicate != null && duplicate > 0) {
            throw new ConflictException("ONTOLOGY_VERSION_EXISTS", "版本号已存在");
        }
        String id = ids.next();
        String snapshot = json(ontology.draftSnapshot());
        Instant now = clock.instant();
        jdbc.update("""
                insert into publication_record
                  (id, ontology_id, draft_id, candidate_hash, requested_version_no, status,
                   validation_report, impact_report, request_comment, requested_at, requested_by)
                values (?, ?, ?, sha2(?,256), ?, 'IN_REVIEW', ?, ?, ?, ?, ?)
                """, id, ontologyId, ontology.draftId(), snapshot, requestedVersion,
                json(objectMapper.valueToTree(report)), "{}", comment, Timestamp.from(now), actor);
        jdbc.update("update ontology_draft set status='IN_REVIEW', updated_at=?, updated_by=? where id=?",
                Timestamp.from(now), actor, ontology.draftId());
        return get(id);
    }

    @Transactional
    public PublicationRecordView decide(String recordId, String decision, String comment, String actor) {
        PublicationRecordView record = get(recordId);
        if (!"IN_REVIEW".equals(record.status())) {
            throw new ConflictException("PUBLICATION_NOT_IN_REVIEW", "发布申请不在待审核状态");
        }
        Instant now = clock.instant();
        if ("REJECT".equals(decision)) {
            jdbc.update("""
                    update publication_record set status='REJECTED', reviewed_at=?, reviewed_by=?, review_comment=?
                     where id=? and status='IN_REVIEW'
                    """, Timestamp.from(now), actor, comment, recordId);
            jdbc.update("update ontology_draft set status='DRAFT', updated_at=?, updated_by=? where ontology_id=?",
                    Timestamp.from(now), actor, record.ontologyId());
            return get(recordId);
        }
        if (!"APPROVE".equals(decision)) {
            throw new IllegalArgumentException("Unsupported review decision: " + decision);
        }
        Ontology ontology = drafts.get(record.ontologyId());
        String versionId = ids.next();
        String snapshot = json(ontology.draftSnapshot());
        jdbc.update("""
                insert into ontology_version
                  (id, ontology_id, version_no, snapshot_json, snapshot_hash, change_summary,
                   status, published_at, published_by)
                values (?, ?, ?, ?, sha2(?,256), ?, 'PUBLISHED', ?, ?)
                """, versionId, ontology.id(), record.requestedVersion(), snapshot, snapshot,
                comment == null ? "" : comment, Timestamp.from(now), actor);
        project(versionId, ontology.draftSnapshot());
        projectMappings(versionId, ontology.draftId());
        jdbc.update("update ontology set current_version_id=?, updated_at=?, updated_by=? where id=?",
                versionId, Timestamp.from(now), actor, ontology.id());
        jdbc.update("""
                update ontology_draft set base_version_id=?, status='DRAFT', updated_at=?, updated_by=?
                 where ontology_id=?
                """, versionId, Timestamp.from(now), actor, ontology.id());
        jdbc.update("""
                update publication_record
                   set status='PUBLISHED', reviewed_at=?, reviewed_by=?, review_comment=?, published_version_id=?
                 where id=? and status='IN_REVIEW'
                """, Timestamp.from(now), actor, comment, versionId, recordId);
        return get(recordId);
    }

    private void projectMappings(String versionId, String draftId) {
        jdbc.update("""
                insert into version_data_mapping
                  (id,ontology_version_id,element_kind,semantic_element_id,data_source_id,source_object_id,
                   source_field_id,expression_dsl,grain_json,time_field_id,valid_from,valid_to)
                select upper(left(sha2(concat(?,':',m.id),256),26)),?,m.element_kind,m.semantic_element_id,
                       m.data_source_id,m.source_object_id,m.source_field_id,m.expression_dsl,m.grain_json,
                       m.time_field_id,m.valid_from,m.valid_to
                  from draft_data_mapping m where m.draft_id=?
                """, versionId, versionId, draftId);
        jdbc.update("""
                insert into version_join_path
                  (id,ontology_version_id,element_id,code,name,source_object_element_id,
                   target_object_element_id,expected_cardinality,steps_json,priority_no)
                select upper(left(sha2(concat(?,':',j.id),256),26)),?,j.element_id,j.code,j.name,
                       j.source_object_element_id,j.target_object_element_id,j.expected_cardinality,
                       j.steps_json,j.priority_no
                  from draft_join_path j where j.draft_id=?
                """, versionId, versionId, draftId);
    }

    public PublicationRecordView get(String id) {
        return jdbc.query("""
                select id, ontology_id, status, requested_version_no, published_version_id,
                       requested_at, requested_by, reviewed_at, reviewed_by, review_comment
                  from publication_record where id=?
                """, this::map, id).stream().findFirst()
                .orElseThrow(() -> new NotFoundException("PUBLICATION_NOT_FOUND", "发布申请不存在"));
    }

    public List<PublicationRecordView> list(String ontologyId) {
        return jdbc.query("""
                select id, ontology_id, status, requested_version_no, published_version_id,
                       requested_at, requested_by, reviewed_at, reviewed_by, review_comment
                  from publication_record where ontology_id=? order by requested_at desc
                """, this::map, ontologyId);
    }

    public List<OntologyVersionView> versions(String ontologyId) {
        return jdbc.query("""
                select id, ontology_id, version_no, status, change_summary, published_at, published_by
                  from ontology_version where ontology_id=? order by published_at desc
                """, (rs, rowNum) -> new OntologyVersionView(
                rs.getString("id"), rs.getString("ontology_id"), rs.getString("version_no"),
                rs.getString("status"), rs.getString("change_summary"),
                rs.getTimestamp("published_at").toInstant(), rs.getString("published_by")), ontologyId);
    }

    public VersionDiff diff(String ontologyId, String fromVersion, String toVersion) {
        JsonNode from = snapshot(ontologyId, fromVersion);
        JsonNode to = snapshot(ontologyId, toVersion);
        List<VersionDiff.Change> changes = new ArrayList<>();
        compare("OBJECT", from.path("objects"), to.path("objects"), "code", changes);
        compare("RELATION", from.path("relations"), to.path("relations"), "code", changes);
        compare("METRIC", from.path("metrics"), to.path("metrics"), "code", changes);
        return new VersionDiff(fromVersion, toVersion, changes);
    }

    private JsonNode snapshot(String ontologyId, String versionNo) {
        return jdbc.query("select snapshot_json from ontology_version where ontology_id=? and version_no=?",
                (rs, rowNum) -> {
                    try {
                        return objectMapper.readTree(rs.getString(1));
                    } catch (JsonProcessingException ex) {
                        throw new IllegalStateException("Invalid published snapshot", ex);
                    }
                }, ontologyId, versionNo).stream().findFirst()
                .orElseThrow(() -> new NotFoundException("ONTOLOGY_VERSION_NOT_FOUND", "本体版本不存在"));
    }

    private void compare(String kind, JsonNode before, JsonNode after, String keyField,
                         List<VersionDiff.Change> changes) {
        Map<String, JsonNode> left = index(before, keyField);
        Map<String, JsonNode> right = index(after, keyField);
        for (Map.Entry<String, JsonNode> entry : left.entrySet()) {
            JsonNode target = right.get(entry.getKey());
            if (target == null) {
                changes.add(new VersionDiff.Change(kind, entry.getKey(), "REMOVED", entry.getValue().path("name").asText(), null));
            } else if (!entry.getValue().equals(target)) {
                changes.add(new VersionDiff.Change(kind, entry.getKey(), "MODIFIED",
                        entry.getValue().path("name").asText(), target.path("name").asText()));
            }
        }
        for (Map.Entry<String, JsonNode> entry : right.entrySet()) {
            if (!left.containsKey(entry.getKey())) {
                changes.add(new VersionDiff.Change(kind, entry.getKey(), "ADDED", null, entry.getValue().path("name").asText()));
            }
        }
    }

    private Map<String, JsonNode> index(JsonNode array, String keyField) {
        Map<String, JsonNode> values = new LinkedHashMap<>();
        for (JsonNode item : array) values.put(item.path(keyField).asText(), item);
        return values;
    }

    private void project(String versionId, JsonNode snapshot) {
        for (JsonNode object : snapshot.path("objects")) {
            String rowId = ids.next();
            String elementId = stableElementId("object", object.path("key").asText());
            jdbc.update("""
                    insert into version_object_type
                      (id, ontology_version_id, element_id, code, name, kind, description,
                       id_property_element_id, display_property_element_id, security_level)
                    values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, rowId, versionId, elementId, object.path("code").asText(), object.path("name").asText(),
                    object.path("kind").asText(), object.path("description").asText(null),
                    nullableStable("property", object.path("idProperty").asText()),
                    nullableStable("property", object.path("displayProperty").asText()),
                    object.path("securityLevel").asText("INTERNAL"));
            int ordinal = 0;
            for (JsonNode property : object.path("properties")) {
                jdbc.update("""
                        insert into version_object_property
                          (id, ontology_version_id, object_element_id, element_id, code, name, data_type,
                           nullable_flag, unique_flag, enum_code, security_level, description, ordinal_no)
                        values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """, ids.next(), versionId, elementId,
                        stableElementId("property", object.path("key").asText() + "." + property.path("code").asText()),
                        property.path("code").asText(), property.path("name").asText(), property.path("dataType").asText(),
                        property.path("nullable").asBoolean(true), property.path("unique").asBoolean(false),
                        property.path("enumCode").asText(null), property.path("securityLevel").asText("INTERNAL"),
                        property.path("description").asText(null), ordinal++);
            }
        }
        for (JsonNode relation : snapshot.path("relations")) {
            jdbc.update("""
                    insert into version_relation_type
                      (id, ontology_version_id, element_id, code, name, source_object_element_id,
                       target_object_element_id, source_cardinality, target_cardinality, direction,
                       required_flag, description)
                    values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, ids.next(), versionId, stableElementId("relation", relation.path("code").asText()),
                    relation.path("code").asText(), relation.path("name").asText(),
                    stableElementId("object", relation.path("source").asText()),
                    stableElementId("object", relation.path("target").asText()),
                    relation.path("sourceCardinality").asText(), relation.path("targetCardinality").asText(),
                    relation.path("direction").asText("DIRECTED"), relation.path("required").asBoolean(false),
                    relation.path("description").asText(null));
        }
        for (JsonNode metric : snapshot.path("metrics")) {
            String metricElementId = stableElementId("metric", metric.path("code").asText());
            jdbc.update("""
                    insert into version_metric
                      (id, ontology_version_id, element_id, code, name, description, metric_type,
                       fact_object_element_id, aggregation_type, expression_dsl, time_grain,
                       currency_policy, owner_user_id, security_level)
                    values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, ids.next(), versionId, metricElementId, metric.path("code").asText(), metric.path("name").asText(),
                    metric.path("description").asText(""), metric.path("metricType").asText(),
                    stableElementId("object", metric.path("factObject").asText()), metric.path("aggregationType").asText(),
                    json(metric.path("expression")), metric.path("timeGrain").asText(),
                    metric.has("currencyPolicy") ? json(metric.path("currencyPolicy")) : null,
                    "finance", metric.path("securityLevel").asText("INTERNAL"));
            for (JsonNode dimension : metric.path("dimensions")) {
                jdbc.update("""
                        insert into version_metric_dimension
                          (id, ontology_version_id, metric_element_id, dimension_object_element_id, default_flag)
                        values (?, ?, ?, ?, false)
                        """, ids.next(), versionId, metricElementId, stableElementId("object", dimension.asText()));
            }
        }
        for (JsonNode termGroup : snapshot.path("terms")) {
            for (JsonNode term : termGroup.path("values")) {
                String kind = termGroup.path("elementKind").asText("METRIC").toLowerCase();
                jdbc.update("""
                        insert into ontology_term
                          (id, ontology_version_id, semantic_element_id, term, term_type, normalized_term)
                        values (?, ?, ?, ?, ?, ?)
                        """, ids.next(), versionId, stableElementId(kind, termGroup.path("element").asText()),
                        term.asText(), termGroup.path("type").asText(), term.asText().trim().toLowerCase());
            }
        }
    }

    private String stableElementId(String kind, String key) {
        byte[] digest;
        try {
            digest = java.security.MessageDigest.getInstance("SHA-256")
                    .digest((kind + ":" + key).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
        StringBuilder value = new StringBuilder(26);
        char[] alphabet = "0123456789ABCDEFGHJKMNPQRSTVWXYZ".toCharArray();
        java.math.BigInteger number = new java.math.BigInteger(1, digest);
        java.math.BigInteger radix = java.math.BigInteger.valueOf(32);
        for (int i = 0; i < 26; i++) {
            java.math.BigInteger[] parts = number.divideAndRemainder(radix);
            value.append(alphabet[parts[1].intValue()]);
            number = parts[0];
        }
        return value.reverse().toString();
    }

    private String nullableStable(String kind, String key) {
        return key == null || key.isBlank() ? null : stableElementId(kind, key);
    }

    private PublicationRecordView map(ResultSet rs, int rowNum) throws SQLException {
        Timestamp reviewed = rs.getTimestamp("reviewed_at");
        return new PublicationRecordView(
                rs.getString("id"), rs.getString("ontology_id"), rs.getString("status"),
                rs.getString("requested_version_no"), rs.getString("published_version_id"),
                rs.getTimestamp("requested_at").toInstant(), rs.getString("requested_by"),
                reviewed == null ? null : reviewed.toInstant(), rs.getString("reviewed_by"),
                rs.getString("review_comment"));
    }

    private String json(JsonNode node) {
        try {
            return objectMapper.writeValueAsString(node);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Invalid JSON", ex);
        }
    }
}
