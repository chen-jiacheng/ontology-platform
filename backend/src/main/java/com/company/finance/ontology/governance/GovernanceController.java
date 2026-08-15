package com.company.finance.ontology.governance;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/governance")
@Profile("mysql")
public class GovernanceController {
    private final JdbcTemplate jdbc;

    public GovernanceController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/audit-logs")
    public List<Map<String, Object>> auditLogs() {
        return jdbc.queryForList("""
                select occurred_at,actor_id,action_code,resource_type,resource_id,outcome_code,duration_ms
                  from audit_log order by occurred_at desc limit 100
                """);
    }

    @GetMapping("/access-policies")
    public List<Map<String, Object>> policies() {
        return jdbc.queryForList("""
                select code,name,subject_type,subject_ref,operations_json,scope_json,status
                  from access_policy order by code
                """);
    }
}
