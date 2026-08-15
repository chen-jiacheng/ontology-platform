-- The editable aggregate snapshot is the authoritative draft write model.
-- Normalized draft_* tables are projections used for validation, search, and diff.

ALTER TABLE ontology_draft
    ADD COLUMN snapshot_json JSON NOT NULL AFTER change_summary,
    ADD COLUMN snapshot_hash CHAR(64) NOT NULL AFTER snapshot_json;

CREATE INDEX idx_draft_snapshot_hash
    ON ontology_draft (ontology_id, snapshot_hash);
