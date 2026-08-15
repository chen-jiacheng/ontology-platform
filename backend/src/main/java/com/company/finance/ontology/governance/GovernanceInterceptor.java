package com.company.finance.ontology.governance;

import com.company.finance.ontology.shared.UlidGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
@Profile("mysql")
public class GovernanceInterceptor implements HandlerInterceptor {
    private static final String START = GovernanceInterceptor.class.getName() + ".start";
    private static final String USER = GovernanceInterceptor.class.getName() + ".user";
    private static final String ACTION = GovernanceInterceptor.class.getName() + ".action";

    private final JdbcTemplate jdbc;
    private final UlidGenerator ids;
    private final Clock clock;
    private final ObjectMapper mapper;

    public GovernanceInterceptor(JdbcTemplate jdbc, UlidGenerator ids, Clock clock, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.ids = ids;
        this.clock = clock;
        this.mapper = mapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if (!request.getRequestURI().startsWith("/api/")) return true;
        String user = request.getHeader("X-User-Id");
        String role = request.getHeader("X-Role");
        String action = action(request.getMethod(), request.getRequestURI());
        request.setAttribute(START, System.nanoTime());
        request.setAttribute(USER, user);
        request.setAttribute(ACTION, action);
        if (user == null || user.isBlank() || role == null || role.isBlank()) {
            reject(response, 401, "AUTH_CONTEXT_REQUIRED", "缺少内部身份或角色上下文");
            return false;
        }
        Integer allowed = jdbc.queryForObject("""
                select count(*) from access_policy
                 where subject_type='ROLE' and subject_ref=? and effect='ALLOW' and status='ACTIVE'
                   and json_contains(operations_json,json_quote(?),'$')
                   and (valid_from is null or valid_from<=utc_timestamp(3))
                   and (valid_to is null or valid_to>utc_timestamp(3))
                """, Integer.class, role, action);
        if (allowed == null || allowed == 0) {
            reject(response, 403, "OPERATION_FORBIDDEN", "当前内部角色无权执行该操作");
            return false;
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        Object started = request.getAttribute(START);
        Object user = request.getAttribute(USER);
        Object action = request.getAttribute(ACTION);
        if (!(started instanceof Long start) || user == null || action == null) return;
        try {
            long durationMs = (System.nanoTime() - start) / 1_000_000;
            String summary = mapper.writeValueAsString(Map.of(
                    "method", request.getMethod(), "uri", request.getRequestURI(),
                    "query", request.getQueryString() == null ? "" : request.getQueryString()));
            jdbc.update("""
                    insert into audit_log
                      (id,occurred_at,actor_id,action_code,resource_type,resource_id,trace_id,
                       request_summary_json,outcome_code,duration_ms)
                    values (?,?,?,?,?,?,?,?,?,?)
                    """, ids.next(), Timestamp.from(clock.instant()), user.toString(), action.toString(),
                    "HTTP_API", request.getRequestURI(), traceId(request), summary,
                    ex == null && response.getStatus() < 400 ? "SUCCESS" : "FAILED", durationMs);
        } catch (Exception ignored) {
            // Audit failure must be surfaced by monitoring but must not corrupt the business response.
        }
    }

    private String action(String method, String uri) {
        if (uri.matches("/api/v1/ontologies/[^/]+") && "DELETE".equals(method)) return "MODEL_EDIT";
        if (uri.contains("/analysis") || uri.contains("/qa/") || uri.contains("semantic-queries")) return "ANALYZE";
        if (uri.contains("/decision")) return "PUBLISH";
        if (uri.contains("/reviews") && "POST".equals(method)) return "SUBMIT_REVIEW";
        if ((uri.contains("/mappings") || uri.contains("/data-sources")) && !"GET".equals(method)) return "MAP_DATA";
        if ((uri.contains("/draft") && !"GET".equals(method)) || (uri.equals("/api/v1/ontologies") && "POST".equals(method))) return "MODEL_EDIT";
        return "VIEW";
    }

    private void reject(HttpServletResponse response, int status, String code, String detail) throws Exception {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        mapper.writeValue(response.getOutputStream(), Map.of("type", "urn:ontology-platform:problem:" + code.toLowerCase(),
                "title", status == 401 ? "Unauthorized" : "Forbidden", "status", status, "code", code, "detail", detail));
    }

    private String traceId(HttpServletRequest request) {
        String trace = request.getHeader("X-Trace-Id");
        return trace == null || trace.isBlank() ? ids.next() : trace;
    }
}
