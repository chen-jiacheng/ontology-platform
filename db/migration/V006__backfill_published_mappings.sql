INSERT IGNORE INTO version_data_mapping
  (id,ontology_version_id,element_kind,semantic_element_id,data_source_id,source_object_id,
   source_field_id,expression_dsl,grain_json,time_field_id,valid_from,valid_to)
SELECT UPPER(LEFT(SHA2(CONCAT(v.id,':',m.id),256),26)),v.id,m.element_kind,m.semantic_element_id,
       m.data_source_id,m.source_object_id,m.source_field_id,m.expression_dsl,m.grain_json,
       m.time_field_id,m.valid_from,m.valid_to
  FROM ontology o
  JOIN ontology_version v ON v.id=o.current_version_id
  JOIN ontology_draft d ON d.ontology_id=o.id
  JOIN draft_data_mapping m ON m.draft_id=d.id;

INSERT IGNORE INTO version_join_path
  (id,ontology_version_id,element_id,code,name,source_object_element_id,target_object_element_id,
   expected_cardinality,steps_json,priority_no)
SELECT UPPER(LEFT(SHA2(CONCAT(v.id,':',j.id),256),26)),v.id,j.element_id,j.code,j.name,
       j.source_object_element_id,j.target_object_element_id,j.expected_cardinality,j.steps_json,j.priority_no
  FROM ontology o
  JOIN ontology_version v ON v.id=o.current_version_id
  JOIN ontology_draft d ON d.ontology_id=o.id
  JOIN draft_join_path j ON j.draft_id=d.id;
