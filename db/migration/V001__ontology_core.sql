-- MySQL 8.x
-- Core ontology, versioning, mapping, analysis task, and audit schema.

CREATE TABLE ontology (
    id                    CHAR(26)     NOT NULL,
    code                  VARCHAR(128) NOT NULL,
    name                  VARCHAR(255) NOT NULL,
    domain_code           VARCHAR(64)  NOT NULL,
    description           TEXT         NULL,
    owner_org_id          VARCHAR(128) NOT NULL,
    owner_user_id         VARCHAR(128) NOT NULL,
    current_version_id    CHAR(26)     NULL,
    status                VARCHAR(32)  NOT NULL DEFAULT 'ACTIVE',
    created_at            DATETIME(3)  NOT NULL,
    created_by            VARCHAR(128) NOT NULL,
    updated_at            DATETIME(3)  NOT NULL,
    updated_by            VARCHAR(128) NOT NULL,
    revision              BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ontology_code (code),
    KEY idx_ontology_catalog (domain_code, status, updated_at),
    KEY idx_ontology_owner (owner_org_id, owner_user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE ontology_draft (
    id                    CHAR(26)     NOT NULL,
    ontology_id           CHAR(26)     NOT NULL,
    base_version_id       CHAR(26)     NULL,
    status                VARCHAR(32)  NOT NULL DEFAULT 'DRAFT',
    change_summary        TEXT         NULL,
    locked_by             VARCHAR(128) NULL,
    lock_expires_at       DATETIME(3)  NULL,
    created_at            DATETIME(3)  NOT NULL,
    created_by            VARCHAR(128) NOT NULL,
    updated_at            DATETIME(3)  NOT NULL,
    updated_by            VARCHAR(128) NOT NULL,
    revision              BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ontology_active_draft (ontology_id),
    KEY idx_draft_status (status, updated_at),
    CONSTRAINT fk_draft_ontology FOREIGN KEY (ontology_id) REFERENCES ontology (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE ontology_version (
    id                    CHAR(26)     NOT NULL,
    ontology_id           CHAR(26)     NOT NULL,
    version_no            VARCHAR(32)  NOT NULL,
    snapshot_json         JSON         NOT NULL,
    snapshot_hash         CHAR(64)     NOT NULL,
    change_summary        TEXT         NOT NULL,
    status                VARCHAR(32)  NOT NULL DEFAULT 'PUBLISHED',
    published_at          DATETIME(3)  NOT NULL,
    published_by          VARCHAR(128) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ontology_version (ontology_id, version_no),
    UNIQUE KEY uk_ontology_snapshot (ontology_id, snapshot_hash),
    KEY idx_version_published (ontology_id, published_at),
    CONSTRAINT fk_version_ontology FOREIGN KEY (ontology_id) REFERENCES ontology (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

ALTER TABLE ontology
    ADD CONSTRAINT fk_ontology_current_version
    FOREIGN KEY (current_version_id) REFERENCES ontology_version (id);

CREATE TABLE draft_object_type (
    id                    CHAR(26)     NOT NULL,
    draft_id              CHAR(26)     NOT NULL,
    element_id            CHAR(26)     NOT NULL,
    code                  VARCHAR(128) NOT NULL,
    name                  VARCHAR(255) NOT NULL,
    kind                  VARCHAR(32)  NOT NULL,
    description           TEXT         NULL,
    id_property_element_id CHAR(26)    NULL,
    display_property_element_id CHAR(26) NULL,
    security_level        VARCHAR(32)  NOT NULL DEFAULT 'INTERNAL',
    created_at            DATETIME(3)  NOT NULL,
    created_by            VARCHAR(128) NOT NULL,
    updated_at            DATETIME(3)  NOT NULL,
    updated_by            VARCHAR(128) NOT NULL,
    revision              BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_draft_object_code (draft_id, code),
    UNIQUE KEY uk_draft_object_element (draft_id, element_id),
    CONSTRAINT fk_draft_object_draft FOREIGN KEY (draft_id) REFERENCES ontology_draft (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE draft_object_property (
    id                    CHAR(26)     NOT NULL,
    draft_id              CHAR(26)     NOT NULL,
    object_element_id     CHAR(26)     NOT NULL,
    element_id            CHAR(26)     NOT NULL,
    code                  VARCHAR(128) NOT NULL,
    name                  VARCHAR(255) NOT NULL,
    data_type             VARCHAR(32)  NOT NULL,
    nullable_flag         BOOLEAN      NOT NULL DEFAULT TRUE,
    unique_flag           BOOLEAN      NOT NULL DEFAULT FALSE,
    enum_code             VARCHAR(128) NULL,
    security_level        VARCHAR(32)  NOT NULL DEFAULT 'INTERNAL',
    description           TEXT         NULL,
    ordinal_no            INT          NOT NULL DEFAULT 0,
    created_at            DATETIME(3)  NOT NULL,
    created_by            VARCHAR(128) NOT NULL,
    updated_at            DATETIME(3)  NOT NULL,
    updated_by            VARCHAR(128) NOT NULL,
    revision              BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_draft_property_code (draft_id, object_element_id, code),
    UNIQUE KEY uk_draft_property_element (draft_id, element_id),
    KEY idx_draft_property_object (draft_id, object_element_id),
    CONSTRAINT fk_draft_property_draft FOREIGN KEY (draft_id) REFERENCES ontology_draft (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE draft_relation_type (
    id                    CHAR(26)     NOT NULL,
    draft_id              CHAR(26)     NOT NULL,
    element_id            CHAR(26)     NOT NULL,
    code                  VARCHAR(128) NOT NULL,
    name                  VARCHAR(255) NOT NULL,
    source_object_element_id CHAR(26)  NOT NULL,
    target_object_element_id CHAR(26)  NOT NULL,
    source_cardinality    VARCHAR(16)  NOT NULL,
    target_cardinality    VARCHAR(16)  NOT NULL,
    direction             VARCHAR(32)  NOT NULL DEFAULT 'DIRECTED',
    required_flag         BOOLEAN      NOT NULL DEFAULT FALSE,
    description           TEXT         NULL,
    created_at            DATETIME(3)  NOT NULL,
    created_by            VARCHAR(128) NOT NULL,
    updated_at            DATETIME(3)  NOT NULL,
    updated_by            VARCHAR(128) NOT NULL,
    revision              BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_draft_relation_code (draft_id, code),
    UNIQUE KEY uk_draft_relation_element (draft_id, element_id),
    KEY idx_draft_relation_source (draft_id, source_object_element_id),
    KEY idx_draft_relation_target (draft_id, target_object_element_id),
    CONSTRAINT fk_draft_relation_draft FOREIGN KEY (draft_id) REFERENCES ontology_draft (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE draft_metric (
    id                    CHAR(26)     NOT NULL,
    draft_id              CHAR(26)     NOT NULL,
    element_id            CHAR(26)     NOT NULL,
    code                  VARCHAR(128) NOT NULL,
    name                  VARCHAR(255) NOT NULL,
    description           TEXT         NOT NULL,
    metric_type           VARCHAR(32)  NOT NULL,
    fact_object_element_id CHAR(26)    NOT NULL,
    aggregation_type      VARCHAR(32)  NOT NULL,
    expression_dsl        JSON         NOT NULL,
    time_grain            VARCHAR(16)  NOT NULL,
    currency_policy       JSON         NULL,
    owner_user_id         VARCHAR(128) NOT NULL,
    security_level        VARCHAR(32)  NOT NULL DEFAULT 'INTERNAL',
    created_at            DATETIME(3)  NOT NULL,
    created_by            VARCHAR(128) NOT NULL,
    updated_at            DATETIME(3)  NOT NULL,
    updated_by            VARCHAR(128) NOT NULL,
    revision              BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_draft_metric_code (draft_id, code),
    UNIQUE KEY uk_draft_metric_element (draft_id, element_id),
    KEY idx_draft_metric_fact (draft_id, fact_object_element_id),
    CONSTRAINT fk_draft_metric_draft FOREIGN KEY (draft_id) REFERENCES ontology_draft (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE draft_metric_dimension (
    id                    CHAR(26)     NOT NULL,
    draft_id              CHAR(26)     NOT NULL,
    metric_element_id     CHAR(26)     NOT NULL,
    dimension_object_element_id CHAR(26) NOT NULL,
    join_path_element_id  CHAR(26)     NULL,
    minimum_grain         VARCHAR(32)  NULL,
    default_flag          BOOLEAN      NOT NULL DEFAULT FALSE,
    PRIMARY KEY (id),
    UNIQUE KEY uk_draft_metric_dimension
      (draft_id, metric_element_id, dimension_object_element_id),
    CONSTRAINT fk_draft_metric_dimension_draft FOREIGN KEY (draft_id) REFERENCES ontology_draft (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE data_source (
    id                    CHAR(26)     NOT NULL,
    code                  VARCHAR(128) NOT NULL,
    name                  VARCHAR(255) NOT NULL,
    source_type           VARCHAR(64)  NOT NULL,
    dialect_code          VARCHAR(64)  NOT NULL,
    environment_code      VARCHAR(32)  NOT NULL,
    connection_ref        VARCHAR(512) NOT NULL,
    status                VARCHAR(32)  NOT NULL DEFAULT 'ACTIVE',
    created_at            DATETIME(3)  NOT NULL,
    created_by            VARCHAR(128) NOT NULL,
    updated_at            DATETIME(3)  NOT NULL,
    updated_by            VARCHAR(128) NOT NULL,
    revision              BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_data_source_code_env (code, environment_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE data_source_object (
    id                    CHAR(26)     NOT NULL,
    data_source_id        CHAR(26)     NOT NULL,
    catalog_name          VARCHAR(128) NULL,
    schema_name           VARCHAR(128) NULL,
    object_name           VARCHAR(128) NOT NULL,
    object_type           VARCHAR(32)  NOT NULL,
    description           TEXT         NULL,
    metadata_batch_id     CHAR(26)     NOT NULL,
    source_updated_at     DATETIME(3)  NULL,
    active_flag           BOOLEAN      NOT NULL DEFAULT TRUE,
    PRIMARY KEY (id),
    UNIQUE KEY uk_source_object (data_source_id, catalog_name, schema_name, object_name),
    CONSTRAINT fk_source_object_source FOREIGN KEY (data_source_id) REFERENCES data_source (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE data_source_field (
    id                    CHAR(26)     NOT NULL,
    source_object_id      CHAR(26)     NOT NULL,
    field_name            VARCHAR(255) NOT NULL,
    native_type           VARCHAR(255) NOT NULL,
    normalized_type       VARCHAR(32)  NOT NULL,
    nullable_flag         BOOLEAN      NOT NULL,
    ordinal_no            INT          NOT NULL,
    description           TEXT         NULL,
    security_level        VARCHAR(32)  NOT NULL DEFAULT 'INTERNAL',
    metadata_batch_id     CHAR(26)     NOT NULL,
    active_flag           BOOLEAN      NOT NULL DEFAULT TRUE,
    PRIMARY KEY (id),
    UNIQUE KEY uk_source_field (source_object_id, field_name),
    CONSTRAINT fk_source_field_object FOREIGN KEY (source_object_id) REFERENCES data_source_object (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE draft_data_mapping (
    id                    CHAR(26)     NOT NULL,
    draft_id              CHAR(26)     NOT NULL,
    element_kind          VARCHAR(32)  NOT NULL,
    semantic_element_id   CHAR(26)     NOT NULL,
    data_source_id        CHAR(26)     NOT NULL,
    source_object_id      CHAR(26)     NOT NULL,
    source_field_id       CHAR(26)     NULL,
    expression_dsl        JSON         NULL,
    grain_json            JSON         NULL,
    time_field_id         CHAR(26)     NULL,
    valid_from            DATETIME(3)  NULL,
    valid_to              DATETIME(3)  NULL,
    created_at            DATETIME(3)  NOT NULL,
    created_by            VARCHAR(128) NOT NULL,
    updated_at            DATETIME(3)  NOT NULL,
    updated_by            VARCHAR(128) NOT NULL,
    revision              BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_draft_mapping (draft_id, element_kind, semantic_element_id),
    KEY idx_mapping_source_object (source_object_id),
    CONSTRAINT fk_draft_mapping_draft FOREIGN KEY (draft_id) REFERENCES ontology_draft (id),
    CONSTRAINT fk_draft_mapping_source FOREIGN KEY (data_source_id) REFERENCES data_source (id),
    CONSTRAINT fk_draft_mapping_object FOREIGN KEY (source_object_id) REFERENCES data_source_object (id),
    CONSTRAINT fk_draft_mapping_field FOREIGN KEY (source_field_id) REFERENCES data_source_field (id),
    CONSTRAINT fk_draft_mapping_time_field FOREIGN KEY (time_field_id) REFERENCES data_source_field (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE draft_join_path (
    id                    CHAR(26)     NOT NULL,
    draft_id              CHAR(26)     NOT NULL,
    element_id            CHAR(26)     NOT NULL,
    code                  VARCHAR(128) NOT NULL,
    name                  VARCHAR(255) NOT NULL,
    source_object_element_id CHAR(26)  NOT NULL,
    target_object_element_id CHAR(26)  NOT NULL,
    expected_cardinality  VARCHAR(32)  NOT NULL,
    steps_json            JSON         NOT NULL,
    priority_no           INT          NOT NULL DEFAULT 100,
    created_at            DATETIME(3)  NOT NULL,
    created_by            VARCHAR(128) NOT NULL,
    updated_at            DATETIME(3)  NOT NULL,
    updated_by            VARCHAR(128) NOT NULL,
    revision              BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_draft_join_code (draft_id, code),
    UNIQUE KEY uk_draft_join_element (draft_id, element_id),
    CONSTRAINT fk_draft_join_draft FOREIGN KEY (draft_id) REFERENCES ontology_draft (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE draft_canvas_layout (
    draft_id              CHAR(26)     NOT NULL,
    layout_json           JSON         NOT NULL,
    updated_at            DATETIME(3)  NOT NULL,
    updated_by            VARCHAR(128) NOT NULL,
    revision              BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (draft_id),
    CONSTRAINT fk_canvas_draft FOREIGN KEY (draft_id) REFERENCES ontology_draft (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE publication_record (
    id                    CHAR(26)     NOT NULL,
    ontology_id           CHAR(26)     NOT NULL,
    draft_id              CHAR(26)     NOT NULL,
    candidate_hash        CHAR(64)     NOT NULL,
    requested_version_no  VARCHAR(32)  NOT NULL,
    status                VARCHAR(32)  NOT NULL,
    validation_report     JSON         NOT NULL,
    impact_report         JSON         NOT NULL,
    request_comment       TEXT         NULL,
    requested_at          DATETIME(3)  NOT NULL,
    requested_by          VARCHAR(128) NOT NULL,
    reviewed_at           DATETIME(3)  NULL,
    reviewed_by           VARCHAR(128) NULL,
    review_comment        TEXT         NULL,
    published_version_id  CHAR(26)     NULL,
    PRIMARY KEY (id),
    KEY idx_publication_queue (status, requested_at),
    CONSTRAINT fk_publication_ontology FOREIGN KEY (ontology_id) REFERENCES ontology (id),
    CONSTRAINT fk_publication_draft FOREIGN KEY (draft_id) REFERENCES ontology_draft (id),
    CONSTRAINT fk_publication_version FOREIGN KEY (published_version_id) REFERENCES ontology_version (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE access_policy (
    id                    CHAR(26)     NOT NULL,
    code                  VARCHAR(128) NOT NULL,
    name                  VARCHAR(255) NOT NULL,
    subject_type          VARCHAR(32)  NOT NULL,
    subject_ref           VARCHAR(128) NOT NULL,
    ontology_id           CHAR(26)     NULL,
    effect                VARCHAR(16)  NOT NULL DEFAULT 'ALLOW',
    operations_json       JSON         NOT NULL,
    scope_json            JSON         NOT NULL,
    mask_rules_json       JSON         NULL,
    status                VARCHAR(32)  NOT NULL DEFAULT 'ACTIVE',
    valid_from            DATETIME(3)  NULL,
    valid_to              DATETIME(3)  NULL,
    created_at            DATETIME(3)  NOT NULL,
    created_by            VARCHAR(128) NOT NULL,
    updated_at            DATETIME(3)  NOT NULL,
    updated_by            VARCHAR(128) NOT NULL,
    revision              BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_access_policy_code (code),
    KEY idx_access_subject (subject_type, subject_ref, status),
    CONSTRAINT fk_access_ontology FOREIGN KEY (ontology_id) REFERENCES ontology (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE analysis_task (
    id                    CHAR(26)     NOT NULL,
    task_type             VARCHAR(64)  NOT NULL,
    tool_code             VARCHAR(128) NOT NULL,
    tool_version          VARCHAR(64)  NOT NULL,
    requester_id          VARCHAR(128) NOT NULL,
    ontology_version_id   CHAR(26)     NOT NULL,
    permission_scope_hash CHAR(64)     NOT NULL,
    input_json            JSON         NOT NULL,
    status                VARCHAR(32)  NOT NULL,
    progress_percent      DECIMAL(5,2) NOT NULL DEFAULT 0,
    timeout_at            DATETIME(3)  NOT NULL,
    started_at            DATETIME(3)  NULL,
    completed_at          DATETIME(3)  NULL,
    error_code            VARCHAR(64)  NULL,
    error_message         VARCHAR(1024) NULL,
    created_at            DATETIME(3)  NOT NULL,
    PRIMARY KEY (id),
    KEY idx_analysis_queue (status, created_at),
    KEY idx_analysis_requester (requester_id, created_at),
    CONSTRAINT fk_analysis_version FOREIGN KEY (ontology_version_id) REFERENCES ontology_version (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE analysis_result (
    id                    CHAR(26)     NOT NULL,
    task_id               CHAR(26)     NOT NULL,
    result_json           JSON         NOT NULL,
    evidence_json         JSON         NOT NULL,
    data_as_of            DATETIME(3)  NOT NULL,
    result_hash           CHAR(64)     NOT NULL,
    expires_at            DATETIME(3)  NULL,
    created_at            DATETIME(3)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_analysis_result_task (task_id),
    CONSTRAINT fk_analysis_result_task FOREIGN KEY (task_id) REFERENCES analysis_task (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE audit_log (
    id                    CHAR(26)     NOT NULL,
    occurred_at           DATETIME(3)  NOT NULL,
    actor_id              VARCHAR(128) NOT NULL,
    action_code           VARCHAR(128) NOT NULL,
    resource_type         VARCHAR(64)  NOT NULL,
    resource_id           VARCHAR(128) NULL,
    trace_id              VARCHAR(128) NOT NULL,
    ontology_version_id   CHAR(26)     NULL,
    request_summary_json  JSON         NULL,
    outcome_code          VARCHAR(32)  NOT NULL,
    result_row_count      BIGINT       NULL,
    duration_ms           BIGINT       NULL,
    client_ip_hash        CHAR(64)     NULL,
    PRIMARY KEY (id),
    KEY idx_audit_actor_time (actor_id, occurred_at),
    KEY idx_audit_resource (resource_type, resource_id, occurred_at),
    KEY idx_audit_trace (trace_id),
    KEY idx_audit_time (occurred_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Version element tables intentionally arrive in V002 after the snapshot-to-relational
-- projection contract is finalized. Runtime query must never read draft tables.
