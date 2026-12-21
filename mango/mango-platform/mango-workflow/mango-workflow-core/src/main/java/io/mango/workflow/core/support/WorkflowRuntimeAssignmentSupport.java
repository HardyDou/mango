package io.mango.workflow.core.support;

import io.mango.common.result.Require;
import io.mango.identity.api.enums.UserAttendanceStatus;
import io.mango.identity.api.vo.AuthUserVO;
import io.mango.infra.context.api.MangoContextHolder;
import io.mango.system.api.spi.SystemConfigProvider;
import io.mango.workflow.api.enums.WorkflowAssignmentMode;
import io.mango.workflow.api.enums.WorkflowAssignmentModeSwitchType;
import io.mango.workflow.api.enums.WorkflowCode;
import io.mango.workflow.core.model.WorkflowApprovalNodeConfig;
import org.flowable.engine.RuntimeService;
import org.flowable.task.api.Task;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * 运行时派单的出勤过滤与模式开关规则。
 */
public final class WorkflowRuntimeAssignmentSupport {

    private WorkflowRuntimeAssignmentSupport() {
    }

    public static List<Long> resolveCandidates(JdbcTemplate jdbcTemplate, Long tenantId,
                                               List<Long> candidates, WorkflowApprovalNodeConfig config) {
        List<Long> resolved = config == null || config.isAttendanceFilterEnabled()
                ? new ArrayList<>(filterOnDuty(jdbcTemplate, tenantId, candidates)) : candidates;
        resolved.sort(Long::compareTo);
        return resolved;
    }

    public static List<Long> filterOnDuty(JdbcTemplate jdbcTemplate, Long tenantId, List<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return userIds == null ? List.of() : userIds;
        }
        try {
            String placeholders = String.join(",", java.util.Collections.nCopies(userIds.size(), "?"));
            LocalDateTime now = LocalDateTime.now();
            List<Object> args = new ArrayList<>();
            args.add(tenantId);
            args.addAll(userIds);
            args.add(now);
            args.add(now);
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    "select user_id, attendance_status from identity_user_attendance "
                            + "where tenant_id = ? and user_id in (" + placeholders + ") "
                            + "and effective_from <= ? and (effective_to is null or effective_to > ?) "
                            + "order by effective_from desc, id desc", args.toArray());
            Map<Long, String> statusByUser = new HashMap<>();
            for (Map<String, Object> row : rows) {
                Object userId = row.get("user_id");
                if (userId instanceof Number number) {
                    statusByUser.putIfAbsent(number.longValue(), String.valueOf(row.get("attendance_status")));
                }
            }
            return userIds.stream()
                    .filter(userId -> UserAttendanceStatus.isOnDuty(statusByUser.get(userId)))
                    .toList();
        } catch (RuntimeException ignored) {
            // 出勤表尚未迁移或极端查询失败时保守失败开放，不阻断原有派单。
            return userIds;
        }
    }

    public static List<String> filterOnDutyIdentifiers(JdbcTemplate jdbcTemplate, Long tenantId,
                                                       List<String> users, Function<String, Long> resolver) {
        if (users == null || users.isEmpty()) {
            return users;
        }
        List<Long> ids = new ArrayList<>();
        for (String user : users) {
            Long id = resolver.apply(user);
            if (id != null) {
                ids.add(id);
            }
        }
        Set<Long> onDuty = new HashSet<>(filterOnDuty(jdbcTemplate, tenantId, ids));
        return users.stream().filter(user -> {
            Long id = resolver.apply(user);
            return id == null || onDuty.contains(id);
        }).toList();
    }

    public static boolean isEmptyStrategyPool(WorkflowApprovalNodeConfig config) {
        if (config == null) {
            return false;
        }
        return config.getEmptyAssigneeStrategy() != null && config.getEmptyAssigneeStrategy().isPool();
    }

    public static boolean hasRuntimeAssignmentSwitch(WorkflowApprovalNodeConfig config) {
        return config != null && config.getAssignmentModeSwitchType() != null
                && StringUtils.hasText(config.getAssignmentModeSwitchKey());
    }

    public static WorkflowAssignmentMode effectiveAssignmentMode(
            Task task, WorkflowApprovalNodeConfig config, Map<String, Object> variables,
            ObjectProvider<SystemConfigProvider> systemConfigProvider, RuntimeService runtimeService) {
        WorkflowAssignmentMode fallback = config.getAssignmentMode() == null
                ? WorkflowAssignmentMode.CLAIM : config.getAssignmentMode();
        if (!hasRuntimeAssignmentSwitch(config)) {
            return fallback;
        }
        String key = config.getAssignmentModeSwitchKey().trim();
        String raw = null;
        if (config.getAssignmentModeSwitchType() == WorkflowAssignmentModeSwitchType.SYSTEM_CONFIG) {
            SystemConfigProvider provider = systemConfigProvider.getIfAvailable();
            raw = provider == null ? null : provider.getValue(key);
        } else {
            try {
                Object variable = runtimeService.getVariable(task.getProcessInstanceId(), key);
                raw = variable == null ? null : String.valueOf(variable);
            } catch (RuntimeException ignored) {
                raw = null;
            }
            if (raw == null && variables != null && variables.get(key) != null) {
                raw = String.valueOf(variables.get(key));
            }
        }
        if (!StringUtils.hasText(raw)) {
            return fallback;
        }
        String normalized = raw.trim().toLowerCase();
        if ("true".equals(normalized) || "1".equals(normalized) || "yes".equals(normalized) || "on".equals(normalized)) {
            return WorkflowAssignmentMode.AUTO;
        }
        if ("false".equals(normalized) || "0".equals(normalized) || "no".equals(normalized) || "off".equals(normalized)) {
            return WorkflowAssignmentMode.CLAIM;
        }
        return fallback;
    }

    public static Long nextRoundRobinCandidate(List<Long> sortedCandidates, Long previous) {
        if (previous != null) {
            for (Long candidate : sortedCandidates) {
                if (candidate.compareTo(previous) > 0) {
                    return candidate;
                }
            }
        }
        return sortedCandidates.get(0);
    }

    public static void requireCandidates(List<Long> candidates, Task task, WorkflowApprovalNodeConfig config) {
        if (!candidates.isEmpty()) {
            return;
        }
        String message = "tenant=" + MangoContextHolder.tenantId()
                + ", processDefinitionId=" + task.getProcessDefinitionId()
                + ", nodeKey=" + task.getTaskDefinitionKey()
                + ", nodeName=" + task.getName()
                + ", assigneeType=" + (config.getAssigneeType() == null ? "UNKNOWN" : config.getAssigneeType().name())
                + ", candidateSource=resolvedUsers";
        Require.isTrue(false, WorkflowCode.AUTO_ASSIGN_NO_CANDIDATE,
                WorkflowCode.AUTO_ASSIGN_NO_CANDIDATE.getMessage() + "（" + message + "）");
    }
}
