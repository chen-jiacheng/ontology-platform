package com.company.finance.ontology.catalog.adapter;

import com.company.finance.ontology.catalog.domain.Ontology;
import com.company.finance.ontology.catalog.domain.OntologyRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Profile("mysql")
public class JdbcOntologyRepository implements OntologyRepository {
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public JdbcOntologyRepository(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean existsByCode(String code) {
        Integer count = jdbc.queryForObject(
                "select count(*) from ontology where code = ?", Integer.class, code);
        return count != null && count > 0;
    }

    @Override
    @Transactional
    public Ontology save(Ontology ontology) {
        String actor = ontology.ownerUserId();
        jdbc.update("""
                insert into ontology
                  (id, code, name, domain_code, description, owner_org_id, owner_user_id,
                   status, created_at, created_by, updated_at, updated_by, revision)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                ontology.id(), ontology.code(), ontology.name(), ontology.domainCode(),
                ontology.description(), ontology.ownerOrgId(), ontology.ownerUserId(), ontology.status(),
                Timestamp.from(ontology.createdAt()), actor, Timestamp.from(ontology.updatedAt()), actor,
                ontology.revision());

        String snapshot = writeJson(ontology.draftSnapshot());
        jdbc.update("""
                insert into ontology_draft
                  (id, ontology_id, status, change_summary, snapshot_json, snapshot_hash,
                   created_at, created_by, updated_at, updated_by, revision)
                values (?, ?, 'DRAFT', '', ?, sha2(?, 256), ?, ?, ?, ?, ?)
                """,
                ontology.draftId(), ontology.id(), snapshot, snapshot,
                Timestamp.from(ontology.createdAt()), actor, Timestamp.from(ontology.updatedAt()), actor,
                ontology.revision());
        return ontology;
    }

    @Override
    @Transactional
    public Optional<Ontology> updateDraft(String ontologyId, long expectedRevision, Ontology updated) {
        String snapshot = writeJson(updated.draftSnapshot());
        int affected = jdbc.update("""
                update ontology_draft
                   set snapshot_json = ?, snapshot_hash = sha2(?, 256),
                       updated_at = ?, updated_by = ?, revision = revision + 1
                 where ontology_id = ? and revision = ? and status = 'DRAFT'
                """, snapshot, snapshot, Timestamp.from(updated.updatedAt()), updated.ownerUserId(),
                ontologyId, expectedRevision);
        if (affected == 0) {
            return Optional.empty();
        }
        jdbc.update("""
                update ontology
                   set name = ?, description = ?, updated_at = ?, updated_by = ?, revision = revision + 1
                 where id = ?
                """, updated.name(), updated.description(), Timestamp.from(updated.updatedAt()),
                updated.ownerUserId(), ontologyId);
        return findById(ontologyId);
    }

    @Override
    public Optional<Ontology> updateMetadata(String ontologyId, String name, String description, java.time.Instant updatedAt, String updatedBy) {
        int affected = jdbc.update("update ontology set name = ?, description = ?, updated_at = ?, updated_by = ? where id = ?",
                name, description, Timestamp.from(updatedAt), updatedBy, ontologyId);
        return affected == 0 ? Optional.empty() : findById(ontologyId);
    }

    @Override
    public Optional<Ontology> findById(String id) {
        return jdbc.query("""
                select o.id, o.code, o.name, o.domain_code, o.description,
                       o.owner_org_id, o.owner_user_id, o.status,
                       d.id as draft_id, d.revision, d.snapshot_json,
                       o.created_at, o.updated_at
                  from ontology o
                  join ontology_draft d on d.ontology_id = o.id
                 where o.id = ?
                """, this::map, id).stream().findFirst();
    }

    @Override
    public List<Ontology> findAll() {
        return jdbc.query("""
                select o.id, o.code, o.name, o.domain_code, o.description,
                       o.owner_org_id, o.owner_user_id, o.status,
                       d.id as draft_id, d.revision, d.snapshot_json,
                       o.created_at, o.updated_at
                  from ontology o
                  join ontology_draft d on d.ontology_id = o.id
                 order by o.updated_at desc
                """, this::map);
    }

    @Override
    @Transactional
    public boolean deleteById(String id) {
        Integer count = jdbc.queryForObject("select count(*) from ontology where id = ?", Integer.class, id);
        if (count == null || count == 0) return false;

        // Break the ontology.current_version_id -> ontology_version cycle first.
        jdbc.update("update ontology set current_version_id = null where id = ?", id);
        jdbc.update("delete from analysis_result where task_id in (select id from analysis_task where ontology_version_id in (select id from ontology_version where ontology_id = ?))", id);
        jdbc.update("delete from analysis_task where ontology_version_id in (select id from ontology_version where ontology_id = ?)", id);
        jdbc.update("delete from audit_log where ontology_version_id in (select id from ontology_version where ontology_id = ?)", id);
        jdbc.update("delete from saved_analysis_view where ontology_id = ?", id);
        jdbc.update("delete from publication_record where ontology_id = ?", id);
        jdbc.update("delete from version_data_mapping where ontology_version_id in (select id from ontology_version where ontology_id = ?)", id);
        jdbc.update("delete from ontology_term where ontology_version_id in (select id from ontology_version where ontology_id = ?)", id);
        jdbc.update("delete from ontology_dependency where ontology_version_id in (select id from ontology_version where ontology_id = ?)", id);
        jdbc.update("delete from version_metric_dimension where ontology_version_id in (select id from ontology_version where ontology_id = ?)", id);
        jdbc.update("delete from version_join_path where ontology_version_id in (select id from ontology_version where ontology_id = ?)", id);
        jdbc.update("delete from version_relation_type where ontology_version_id in (select id from ontology_version where ontology_id = ?)", id);
        jdbc.update("delete from version_object_property where ontology_version_id in (select id from ontology_version where ontology_id = ?)", id);
        jdbc.update("delete from version_metric where ontology_version_id in (select id from ontology_version where ontology_id = ?)", id);
        jdbc.update("delete from version_object_type where ontology_version_id in (select id from ontology_version where ontology_id = ?)", id);
        jdbc.update("delete from ontology_version where ontology_id = ?", id);
        jdbc.update("delete from access_policy where ontology_id = ?", id);

        List<String> draftIds = jdbc.queryForList("select id from ontology_draft where ontology_id = ?", String.class, id);
        for (String draftId : draftIds) {
            jdbc.update("delete from draft_canvas_layout where draft_id = ?", draftId);
            jdbc.update("delete from draft_join_path where draft_id = ?", draftId);
            jdbc.update("delete from draft_data_mapping where draft_id = ?", draftId);
            jdbc.update("delete from draft_metric_dimension where draft_id = ?", draftId);
            jdbc.update("delete from draft_relation_type where draft_id = ?", draftId);
            jdbc.update("delete from draft_object_property where draft_id = ?", draftId);
            jdbc.update("delete from draft_metric where draft_id = ?", draftId);
            jdbc.update("delete from draft_object_type where draft_id = ?", draftId);
        }
        jdbc.update("delete from ontology_draft where ontology_id = ?", id);
        jdbc.update("delete from ontology where id = ?", id);
        return true;
    }

    private Ontology map(ResultSet rs, int rowNum) throws SQLException {
        try {
            return new Ontology(
                    rs.getString("id"), rs.getString("code"), rs.getString("name"),
                    rs.getString("domain_code"), rs.getString("description"),
                    rs.getString("owner_org_id"), rs.getString("owner_user_id"),
                    rs.getString("status"), rs.getString("draft_id"), rs.getLong("revision"),
                    objectMapper.readTree(rs.getString("snapshot_json")),
                    rs.getTimestamp("created_at").toInstant(), rs.getTimestamp("updated_at").toInstant());
        } catch (JsonProcessingException ex) {
            throw new SQLException("Invalid ontology draft snapshot", ex);
        }
    }

    private String writeJson(JsonNode node) {
        try {
            return objectMapper.writeValueAsString(node);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Invalid ontology draft snapshot", ex);
        }
    }
}
