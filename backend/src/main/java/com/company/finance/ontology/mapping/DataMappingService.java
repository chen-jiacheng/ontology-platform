package com.company.finance.ontology.mapping;

import com.company.finance.ontology.catalog.domain.OntologyRepository;
import com.company.finance.ontology.shared.NotFoundException;
import com.company.finance.ontology.shared.UlidGenerator;
import java.sql.DatabaseMetaData;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import javax.sql.DataSource;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("mysql")
public class DataMappingService {
    private final JdbcTemplate jdbc;
    private final DataSource physicalDataSource;
    private final OntologyRepository ontologies;
    private final UlidGenerator ids;
    private final Clock clock;
    private final ConnectionSecretCipher secrets;

    public DataMappingService(JdbcTemplate jdbc, DataSource physicalDataSource,
                              OntologyRepository ontologies, UlidGenerator ids, Clock clock,
                              ConnectionSecretCipher secrets) {
        this.jdbc = jdbc;
        this.physicalDataSource = physicalDataSource;
        this.ontologies = ontologies;
        this.ids = ids;
        this.clock = clock;
        this.secrets = secrets;
    }

    @Transactional
    public DataSourceView registerDemoMart(String actor) {
        List<DataSourceView> existing = listSources();
        for (DataSourceView source : existing) {
            if (source.code().equals("demo_payment_mart")) return source;
        }
        String id = ids.next();
        Timestamp now = Timestamp.from(clock.instant());
        jdbc.update("""
                insert into data_source
                  (id, code, name, source_type, dialect_code, environment_code, connection_ref,
                   status, created_at, created_by, updated_at, updated_by, revision)
                values (?, 'demo_payment_mart', '支付财务演示数据集', 'MYSQL', 'MYSQL', 'DEMO',
                        'ONTOLOGY_DB', 'ACTIVE', ?, ?, ?, ?, 0)
                """, id, now, actor, now, actor);
        sync(id);
        return getSource(id);
    }

    @Transactional
    public DataSourceView registerSource(String code, String name, String sourceType,
                                         String environmentCode, String connectionMode, String connectionRef,
                                         String jdbcUrl, String username, String password, String actor) {
        if (!"MYSQL".equalsIgnoreCase(sourceType)) {
            throw new IllegalArgumentException("一期当前仅支持 MYSQL 元数据同步");
        }
        boolean external = "DIRECT".equalsIgnoreCase(connectionMode);
        if (external) validateExternal(jdbcUrl, username, password);
        else if (!"ONTOLOGY_DB".equals(connectionRef)) throw new IllegalArgumentException("连接引用尚未在内部连接注册表中启用");
        Integer duplicate = jdbc.queryForObject(
                "select count(*) from data_source where code=? and environment_code=?",
                Integer.class, code, environmentCode);
        if (duplicate != null && duplicate > 0) {
            throw new IllegalArgumentException("同一环境下数据源编码已存在");
        }
        String id = ids.next();
        Timestamp now = Timestamp.from(clock.instant());
        jdbc.update("""
                insert into data_source
                  (id,code,name,source_type,dialect_code,environment_code,connection_ref,connection_mode,
                   jdbc_url,username,password_ciphertext,status,created_at,created_by,updated_at,updated_by,revision)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,0)
                """, id, code, name, "MYSQL", "MYSQL", environmentCode, external ? "DIRECT" : connectionRef,
                external ? "DIRECT" : "MANAGED_REF", external ? jdbcUrl : null, external ? username : null,
                external ? secrets.encrypt(password) : null, "ACTIVE",
                now, actor, now, actor);
        return getSource(id);
    }

    public void testConnection(String jdbcUrl, String username, String password) {
        validateExternal(jdbcUrl, username, password);
        try (Connection ignored = externalConnection(jdbcUrl, username, password)) {
            // Connection establishment and validation are the test.
        } catch (SQLException ex) { throw new IllegalArgumentException("外部数据源连接失败: " + safeMessage(ex), ex); }
    }

    @Transactional
    public DataSourceView sync(String sourceId) {
        getSourceRow(sourceId);
        String batchId = ids.next();
        try (var connection = openSourceConnection(sourceId)) {
            String catalog = connection.getCatalog();
            DatabaseMetaData metadata = connection.getMetaData();
            jdbc.update("update data_source_object set active_flag=false where data_source_id=?", sourceId);
            try (ResultSet tables = metadata.getTables(catalog, null, "%", new String[]{"TABLE", "VIEW"})) {
                while (tables.next()) {
                    String tableName = tables.getString("TABLE_NAME");
                    String objectId = upsertObject(sourceId, catalog, "", tableName,
                            tables.getString("TABLE_TYPE"), tables.getString("REMARKS"), batchId);
                    syncFields(metadata, catalog, tableName, objectId, batchId);
                }
            }
            jdbc.update("update data_source set last_sync_at=?,last_sync_status='SUCCESS',last_sync_message=?,updated_at=? where id=?",
                    Timestamp.from(clock.instant()), "元数据同步完成", Timestamp.from(clock.instant()), sourceId);
        } catch (SQLException ex) {
            jdbc.update("update data_source set last_sync_at=?,last_sync_status='FAILED',last_sync_message=?,updated_at=? where id=?",
                    Timestamp.from(clock.instant()), safeMessage(ex), Timestamp.from(clock.instant()), sourceId);
            throw new IllegalStateException("同步数据源元数据失败", ex);
        }
        return getSource(sourceId);
    }

    private Connection openSourceConnection(String sourceId) throws SQLException {
        return jdbc.query("select connection_mode,jdbc_url,username,password_ciphertext from data_source where id=?",
                rs -> {
                    if (!rs.next()) throw new SQLException("数据源不存在");
                    if (!"DIRECT".equals(rs.getString("connection_mode"))) return physicalDataSource.getConnection();
                    return externalConnection(rs.getString("jdbc_url"), rs.getString("username"),
                            secrets.decrypt(rs.getString("password_ciphertext")));
                }, sourceId);
    }

    private Connection externalConnection(String jdbcUrl, String username, String password) throws SQLException {
        Properties props = new Properties();
        props.setProperty("user", username); props.setProperty("password", password);
        props.setProperty("connectTimeout", "5000"); props.setProperty("socketTimeout", "10000");
        Connection connection = DriverManager.getConnection(jdbcUrl, props);
        if (!connection.isValid(5)) { connection.close(); throw new SQLException("连接验证失败"); }
        return connection;
    }

    private void validateExternal(String jdbcUrl, String username, String password) {
        if (jdbcUrl == null || !jdbcUrl.startsWith("jdbc:mysql://")) throw new IllegalArgumentException("一期仅支持 jdbc:mysql:// 外部连接");
        if (username == null || username.isBlank()) throw new IllegalArgumentException("外部数据源用户名不能为空");
        if (password == null || password.isBlank()) throw new IllegalArgumentException("外部数据源密码不能为空");
    }

    private String safeMessage(SQLException ex) {
        String message = ex.getMessage();
        if (message == null) return "数据库连接异常";
        return message.length() > 900 ? message.substring(0, 900) : message;
    }

    public List<DataSourceView> listSources() {
        return jdbc.query("select id,code,name,source_type,environment_code,status from data_source order by updated_at desc",
                (rs, rowNum) -> new DataSourceView(rs.getString("id"), rs.getString("code"), rs.getString("name"),
                        rs.getString("source_type"), rs.getString("environment_code"), rs.getString("status"), List.of()));
    }

    public DataSourceView getSource(String sourceId) {
        DataSourceView base = getSourceRow(sourceId);
        List<DataSourceView.PhysicalObject> objects = jdbc.query("""
                select id,catalog_name,schema_name,object_name,object_type,description from data_source_object
                 where data_source_id=? and active_flag=true order by object_name
                """, (rs, rowNum) -> {
            String objectId = rs.getString("id");
            var fields = jdbc.query("""
                    select id,field_name,native_type,normalized_type,nullable_flag,ordinal_no,description
                      from data_source_field where source_object_id=? and active_flag=true order by ordinal_no
                    """, (frs, index) -> new DataSourceView.PhysicalField(
                    frs.getString("id"), frs.getString("field_name"), frs.getString("native_type"),
                    frs.getString("normalized_type"), frs.getBoolean("nullable_flag"), frs.getInt("ordinal_no"),
                    frs.getString("description")), objectId);
            return new DataSourceView.PhysicalObject(objectId, rs.getString("catalog_name"), rs.getString("schema_name"),
                    rs.getString("object_name"), rs.getString("object_type"), rs.getString("description"), fields);
        }, sourceId);
        return new DataSourceView(base.id(), base.code(), base.name(), base.sourceType(),
                base.environmentCode(), base.status(), objects);
    }

    @Transactional
    public MappingView map(String ontologyId, String elementKind, String elementCode,
                           String sourceId, String sourceObjectId, String sourceFieldId, String actor) {
        var ontology = ontologies.findById(ontologyId)
                .orElseThrow(() -> new NotFoundException("ONTOLOGY_NOT_FOUND", "本体不存在"));
        validatePhysical(sourceId, sourceObjectId, sourceFieldId);
        String stableId = StableElementIds.of(elementKind.toLowerCase(), elementCode);
        String existing = jdbc.query("""
                select id from draft_data_mapping
                 where draft_id=? and element_kind=? and semantic_element_id=?
                """, (rs, rowNum) -> rs.getString(1), ontology.draftId(), elementKind, stableId)
                .stream().findFirst().orElse(null);
        Timestamp now = Timestamp.from(clock.instant());
        String id = existing == null ? ids.next() : existing;
        if (existing == null) {
            jdbc.update("""
                    insert into draft_data_mapping
                      (id,draft_id,element_kind,semantic_element_id,data_source_id,source_object_id,
                       source_field_id,created_at,created_by,updated_at,updated_by,revision)
                    values (?,?,?,?,?,?,?,?,?,?,?,0)
                    """, id, ontology.draftId(), elementKind, stableId, sourceId, sourceObjectId,
                    sourceFieldId, now, actor, now, actor);
        } else {
            jdbc.update("""
                    update draft_data_mapping set data_source_id=?,source_object_id=?,source_field_id=?,
                           updated_at=?,updated_by=?,revision=revision+1 where id=?
                    """, sourceId, sourceObjectId, sourceFieldId, now, actor, id);
        }
        return new MappingView(id, ontologyId, elementKind, elementCode, sourceId, sourceObjectId,
                sourceFieldId, true, "映射有效");
    }

    public List<MappingView> mappings(String ontologyId) {
        var ontology = ontologies.findById(ontologyId)
                .orElseThrow(() -> new NotFoundException("ONTOLOGY_NOT_FOUND", "本体不存在"));
        Map<String, String> elementCodes = semanticElementCodes(ontology.draftSnapshot());
        return jdbc.query("""
                select m.id,m.element_kind,m.semantic_element_id,m.data_source_id,m.source_object_id,m.source_field_id
                  from draft_data_mapping m where m.draft_id=? order by m.element_kind,m.semantic_element_id
                """, (rs, rowNum) -> new MappingView(rs.getString("id"), ontologyId,
                rs.getString("element_kind"), elementCodes.getOrDefault(rs.getString("semantic_element_id"), rs.getString("semantic_element_id")),
                rs.getString("data_source_id"), rs.getString("source_object_id"),
                rs.getString("source_field_id"), true, "映射有效"), ontology.draftId());
    }

    private DataSourceView getSourceRow(String sourceId) {
        return jdbc.query("select id,code,name,source_type,environment_code,status from data_source where id=?",
                (rs, rowNum) -> new DataSourceView(rs.getString("id"), rs.getString("code"), rs.getString("name"),
                        rs.getString("source_type"), rs.getString("environment_code"), rs.getString("status"), List.of()), sourceId)
                .stream().findFirst().orElseThrow(() -> new NotFoundException("DATA_SOURCE_NOT_FOUND", "数据源不存在"));
    }

    private Map<String, String> semanticElementCodes(com.fasterxml.jackson.databind.JsonNode snapshot) {
        Map<String, String> result = new HashMap<>();
        for (var object : snapshot.path("objects")) {
            String objectKey = object.path("key").asText();
            result.put(StableElementIds.of("object", objectKey), objectKey);
            for (var property : object.path("properties")) {
                String code = objectKey + "." + property.path("code").asText();
                result.put(StableElementIds.of("property", code), code);
            }
        }
        for (var metric : snapshot.path("metrics")) {
            String code = metric.path("code").asText();
            result.put(StableElementIds.of("metric", code), code);
        }
        return result;
    }

    private String upsertObject(String sourceId, String catalog, String schema, String name, String type,
                                String description, String batchId) {
        String existing = jdbc.query("""
                select id from data_source_object
                 where data_source_id=? and catalog_name=? and schema_name=? and object_name=?
                """, (rs, rowNum) -> rs.getString(1), sourceId, catalog, schema, name).stream().findFirst().orElse(null);
        if (existing != null) {
            jdbc.update("update data_source_object set object_type=?,description=?,metadata_batch_id=?,active_flag=true where id=?",
                    type, description, batchId, existing);
            return existing;
        }
        String id = ids.next();
        jdbc.update("""
                insert into data_source_object
                  (id,data_source_id,catalog_name,schema_name,object_name,object_type,description,metadata_batch_id,active_flag)
                values (?,?,?,?,?,?,?,?,true)
                """, id, sourceId, catalog, schema, name, type, description, batchId);
        return id;
    }

    private void syncFields(DatabaseMetaData metadata, String catalog, String tableName,
                            String objectId, String batchId) throws SQLException {
        try (ResultSet fields = metadata.getColumns(catalog, null, tableName, "%")) {
            while (fields.next()) {
                String name = fields.getString("COLUMN_NAME");
                String existing = jdbc.query("select id from data_source_field where source_object_id=? and field_name=?",
                        (rs, rowNum) -> rs.getString(1), objectId, name).stream().findFirst().orElse(null);
                String nativeType = fields.getString("TYPE_NAME");
                String description = fields.getString("REMARKS");
                boolean nullable = fields.getInt("NULLABLE") != DatabaseMetaData.columnNoNulls;
                int ordinal = fields.getInt("ORDINAL_POSITION");
                if (existing == null) {
                    jdbc.update("""
                            insert into data_source_field
                              (id,source_object_id,field_name,native_type,normalized_type,nullable_flag,
                               ordinal_no,description,metadata_batch_id,active_flag)
                            values (?,?,?,?,?,?,?,?,?,true)
                            """, ids.next(), objectId, name, nativeType, normalize(nativeType), nullable, ordinal, description, batchId);
                } else {
                    jdbc.update("""
                            update data_source_field set native_type=?,normalized_type=?,nullable_flag=?,ordinal_no=?,description=?,
                                   metadata_batch_id=?,active_flag=true where id=?
                            """, nativeType, normalize(nativeType), nullable, ordinal, description, batchId, existing);
                }
            }
        }
    }

    private void validatePhysical(String sourceId, String objectId, String fieldId) {
        Integer count = jdbc.queryForObject("""
                select count(*) from data_source_object o
                left join data_source_field f on f.source_object_id=o.id and f.id=?
                where o.id=? and o.data_source_id=? and (? is null or f.id is not null)
                """, Integer.class, fieldId, objectId, sourceId, fieldId);
        if (count == null || count == 0) throw new IllegalArgumentException("物理表或字段不属于所选数据源");
    }

    private String normalize(String nativeType) {
        String type = nativeType.toUpperCase();
        if (type.contains("INT")) return "INTEGER";
        if (type.contains("DECIMAL") || type.contains("NUMERIC") || type.contains("DOUBLE")) return "DECIMAL";
        if (type.equals("DATE")) return "DATE";
        if (type.contains("TIME")) return "DATETIME";
        if (type.contains("BOOL") || type.equals("BIT")) return "BOOLEAN";
        return "STRING";
    }
}
