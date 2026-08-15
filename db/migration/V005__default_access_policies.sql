INSERT INTO access_policy
  (id,code,name,subject_type,subject_ref,effect,operations_json,scope_json,status,
   created_at,created_by,updated_at,updated_by,revision)
VALUES
  (UPPER(LEFT(SHA2('role-platform-admin',256),26)),'role_platform_admin','平台管理员','ROLE','PLATFORM_ADMIN','ALLOW',
   JSON_ARRAY('VIEW','MODEL_EDIT','SUBMIT_REVIEW','PUBLISH','MAP_DATA','ANALYZE','AUDIT_VIEW'),JSON_OBJECT('environment','DEMO','organizations',JSON_ARRAY('FINANCE')),'ACTIVE',UTC_TIMESTAMP(3),'system',UTC_TIMESTAMP(3),'system',0),
  (UPPER(LEFT(SHA2('role-finance-modeler',256),26)),'role_finance_modeler','财务建模人员','ROLE','FINANCE_MODELER','ALLOW',
   JSON_ARRAY('VIEW','MODEL_EDIT','SUBMIT_REVIEW','ANALYZE'),JSON_OBJECT('environment','DEMO','organizations',JSON_ARRAY('FINANCE')),'ACTIVE',UTC_TIMESTAMP(3),'system',UTC_TIMESTAMP(3),'system',0),
  (UPPER(LEFT(SHA2('role-finance-reviewer',256),26)),'role_finance_reviewer','财务审核人员','ROLE','FINANCE_REVIEWER','ALLOW',
   JSON_ARRAY('VIEW','PUBLISH','ANALYZE','AUDIT_VIEW'),JSON_OBJECT('environment','DEMO','organizations',JSON_ARRAY('FINANCE')),'ACTIVE',UTC_TIMESTAMP(3),'system',UTC_TIMESTAMP(3),'system',0),
  (UPPER(LEFT(SHA2('role-data-engineer',256),26)),'role_data_engineer','数据工程师','ROLE','DATA_ENGINEER','ALLOW',
   JSON_ARRAY('VIEW','MAP_DATA','ANALYZE'),JSON_OBJECT('environment','DEMO','organizations',JSON_ARRAY('FINANCE')),'ACTIVE',UTC_TIMESTAMP(3),'system',UTC_TIMESTAMP(3),'system',0),
  (UPPER(LEFT(SHA2('role-finance-analyst',256),26)),'role_finance_analyst','财务分析人员','ROLE','FINANCE_ANALYST','ALLOW',
   JSON_ARRAY('VIEW','ANALYZE'),JSON_OBJECT('environment','DEMO','organizations',JSON_ARRAY('FINANCE')),'ACTIVE',UTC_TIMESTAMP(3),'system',UTC_TIMESTAMP(3),'system',0);
