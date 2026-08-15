-- MySQL 8.x
-- Immutable relational projection of published ontology versions.

CREATE TABLE version_object_type (
    id                    CHAR(26)     NOT NULL,
    ontology_version_id   CHAR(26)     NOT NULL,
    element_id            CHAR(26)     NOT NULL,
    code                  VARCHAR(128) NOT NULL,
    name                  VARCHAR(255) NOT NULL,
    kind                  VARCHAR(32)  NOT NULL,
    description           TEXT         NULL,
    id_property_element_id CHAR(26)    NULL,
    display_property_element_id CHAR(26) NULL,
    security_level        VARCHAR(32)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_version_object_code (ontology_version_id, code),
    UNIQUE KEY uk_version_object_element (ontology_version_id, element_id),
    KEY idx_version_object_kind (ontology_version_id, kind),
    CONSTRAINT fk_version_object_version
      FOREIGN KEY (ontology_version_id) REFERENCES ontology_version (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE version_object_property (
    id                    CHAR(26)     NOT NULL,
    ontology_version_id   CHAR(26)     NOT NULL,
    object_element_id     CHAR(26)     NOT NULL,
    element_id            CHAR(26)     NOT NULL,
    code                  VARCHAR(128) NOT NULL,
    name                  VARCHAR(255) NOT NULL,
    data_type             VARCHAR(32)  NOT NULL,
    nullable_flag         BOOLEAN      NOT NULL,
    unique_flag           BOOLEAN      NOT NULL,
    enum_code             VARCHAR(128) NULL,
    security_level        VARCHAR(32)  NOT NULL,
    description           TEXT         NULL,
    ordinal_no            INT          NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_version_property_code
      (ontology_version_id, object_element_id, code),
    UNIQUE KEY uk_version_property_element
      (ontology_version_id, element_id),
    KEY idx_version_property_object
      (ontology_version_id, object_element_id),
    CONSTRAINT fk_version_property_version
      FOREIGN KEY (ontology_version_id) REFERENCES ontology_version (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE version_relation_type (
    id                    CHAR(26)     NOT NULL,
    ontology_version_id   CHAR(26)     NOT NULL,
    element_id            CHAR(26)     NOT NULL,
    code                  VARCHAR(128) NOT NULL,
    name                  VARCHAR(255) NOT NULL,
    source_object_element_id CHAR(26)  NOT NULL,
    target_object_element_id CHAR(26)  NOT NULL,
    source_cardinality    VARCHAR(16)  NOT NULL,
    target_cardinality    VARCHAR(16)  NOT NULL,
    direction             VARCHAR(32)  NOT NULL,
    required_flag         BOOLEAN      NOT NULL,
    description           TEXT         NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_version_relation_code (ontology_version_id, code),
    UNIQUE KEY uk_version_relation_element (ontology_version_id, element_id),
    KEY idx_version_relation_source
      (ontology_version_id, source_object_element_id),
    KEY idx_version_relation_target
      (ontology_version_id, target_object_element_id),
    CONSTRAINT fk_version_relation_version
      FOREIGN KEY (ontology_version_id) REFERENCES ontology_version (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE version_metric (
    id                    CHAR(26)     NOT NULL,
    ontology_version_id   CHAR(26)     NOT NULL,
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
    security_level        VARCHAR(32)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_version_metric_code (ontology_version_id, code),
    UNIQUE KEY uk_version_metric_element (ontology_version_id, element_id),
    KEY idx_version_metric_fact
      (ontology_version_id, fact_object_element_id),
    CONSTRAINT fk_version_metric_version
      FOREIGN KEY (ontology_version_id) REFERENCES ontology_version (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE version_metric_dimension (
    id                    CHAR(26)     NOT NULL,
    ontology_version_id   CHAR(26)     NOT NULL,
    metric_element_id     CHAR(26)     NOT NULL,
    dimension_object_element_id CHAR(26) NOT NULL,
    join_path_element_id  CHAR(26)     NULL,
    minimum_grain         VARCHAR(32)  NULL,
    default_flag          BOOLEAN      NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_version_metric_dimension
      (ontology_version_id, metric_element_id, dimension_object_element_id),
    CONSTRAINT fk_version_metric_dimension_version
      FOREIGN KEY (ontology_version_id) REFERENCES ontology_version (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE version_data_mapping (
    id                    CHAR(26)     NOT NULL,
    ontology_version_id   CHAR(26)     NOT NULL,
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
    PRIMARY KEY (id),
    UNIQUE KEY uk_version_mapping
      (ontology_version_id, element_kind, semantic_element_id),
    KEY idx_version_mapping_source (data_source_id, source_object_id),
    CONSTRAINT fk_version_mapping_version
      FOREIGN KEY (ontology_version_id) REFERENCES ontology_version (id),
    CONSTRAINT fk_version_mapping_source
      FOREIGN KEY (data_source_id) REFERENCES data_source (id),
    CONSTRAINT fk_version_mapping_object
      FOREIGN KEY (source_object_id) REFERENCES data_source_object (id),
    CONSTRAINT fk_version_mapping_field
      FOREIGN KEY (source_field_id) REFERENCES data_source_field (id),
    CONSTRAINT fk_version_mapping_time_field
      FOREIGN KEY (time_field_id) REFERENCES data_source_field (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE version_join_path (
    id                    CHAR(26)     NOT NULL,
    ontology_version_id   CHAR(26)     NOT NULL,
    element_id            CHAR(26)     NOT NULL,
    code                  VARCHAR(128) NOT NULL,
    name                  VARCHAR(255) NOT NULL,
    source_object_element_id CHAR(26)  NOT NULL,
    target_object_element_id CHAR(26)  NOT NULL,
    expected_cardinality  VARCHAR(32)  NOT NULL,
    steps_json            JSON         NOT NULL,
    priority_no           INT          NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_version_join_code (ontology_version_id, code),
    UNIQUE KEY uk_version_join_element (ontology_version_id, element_id),
    KEY idx_version_join_endpoints
      (ontology_version_id, source_object_element_id, target_object_element_id),
    CONSTRAINT fk_version_join_version
      FOREIGN KEY (ontology_version_id) REFERENCES ontology_version (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE ontology_dependency (
    id                    CHAR(26)     NOT NULL,
    ontology_version_id   CHAR(26)     NOT NULL,
    source_element_id     CHAR(26)     NOT NULL,
    source_element_kind   VARCHAR(32)  NOT NULL,
    target_element_id     CHAR(26)     NOT NULL,
    target_element_kind   VARCHAR(32)  NOT NULL,
    dependency_type       VARCHAR(32)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_version_dependency
      (ontology_version_id, source_element_id, target_element_id, dependency_type),
    KEY idx_dependency_target
      (ontology_version_id, target_element_id, dependency_type),
    CONSTRAINT fk_dependency_version
      FOREIGN KEY (ontology_version_id) REFERENCES ontology_version (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE ontology_term (
    id                    CHAR(26)     NOT NULL,
    ontology_version_id   CHAR(26)     NOT NULL,
    semantic_element_id   CHAR(26)     NOT NULL,
    term                  VARCHAR(255) NOT NULL,
    term_type             VARCHAR(32)  NOT NULL,
    language_code         VARCHAR(16)  NOT NULL DEFAULT 'zh-CN',
    normalized_term       VARCHAR(255) NOT NULL,
    priority_no           INT          NOT NULL DEFAULT 100,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ontology_term
      (ontology_version_id, semantic_element_id, normalized_term),
    KEY idx_term_lookup
      (ontology_version_id, normalized_term, priority_no),
    CONSTRAINT fk_term_version
      FOREIGN KEY (ontology_version_id) REFERENCES ontology_version (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE saved_analysis_view (
    id                    CHAR(26)     NOT NULL,
    code                  VARCHAR(128) NOT NULL,
    name                  VARCHAR(255) NOT NULL,
    description           TEXT         NULL,
    ontology_id           CHAR(26)     NOT NULL,
    ontology_version_id   CHAR(26)     NOT NULL,
    version_policy        VARCHAR(32)  NOT NULL DEFAULT 'PINNED',
    query_dsl             JSON         NOT NULL,
    visualization_json    JSON         NOT NULL,
    layout_json           JSON         NULL,
    owner_user_id         VARCHAR(128) NOT NULL,
    share_scope_json      JSON         NOT NULL,
    refresh_policy_json   JSON         NULL,
    status                VARCHAR(32)  NOT NULL DEFAULT 'ACTIVE',
    created_at            DATETIME(3)  NOT NULL,
    created_by            VARCHAR(128) NOT NULL,
    updated_at            DATETIME(3)  NOT NULL,
    updated_by            VARCHAR(128) NOT NULL,
    revision              BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_saved_view_code (code),
    KEY idx_saved_view_owner (owner_user_id, updated_at),
    KEY idx_saved_view_ontology (ontology_id, status),
    CONSTRAINT fk_saved_view_ontology
      FOREIGN KEY (ontology_id) REFERENCES ontology (id),
    CONSTRAINT fk_saved_view_version
      FOREIGN KEY (ontology_version_id) REFERENCES ontology_version (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Immutability is enforced in the application transaction boundary:
-- version_* rows may only be inserted during publication and never updated.
-- Production database roles should additionally deny UPDATE/DELETE on version_* tables.
