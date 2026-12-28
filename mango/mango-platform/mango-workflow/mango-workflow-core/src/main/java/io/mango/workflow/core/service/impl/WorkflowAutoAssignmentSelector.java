package io.mango.workflow.core.service.impl;

import io.mango.infra.context.api.MangoContextHolder;
import io.mango.workflow.core.model.WorkflowApprovalNodeConfig;
import io.mango.workflow.core.support.WorkflowRuntimeAssignmentSupport;
import io.mango.workflow.api.enums.WorkflowAutoAssignmentStrategy;
import io.mango.workflow.api.enums.WorkflowNodeAffinityFallback;
import io.mango.workflow.api.enums.WorkflowNodeAffinityScope;
import io.mango.workflow.api.enums.WorkflowWorkloadDefinition;
import io.mango.workflow.api.enums.WorkflowWorkloadScope;
import io.mango.workflow.api.enums.WorkflowWorkloadTieBreaker;
import org.flowable.task.api.Task;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/** Selects an assignee for an AUTO workflow task. */
final class WorkflowAutoAssignmentSelector {

    private final JdbcTemplate jdbcTemplate;

    WorkflowAutoAssignmentSelector(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 自动派单结果。
     *
     * @param userId 选中用户；{@code null} 表示保持待领取
     * @param affinityScope 命中亲和的层级；{@code null} 表示本次没有命中亲和
     * @param advanceRoundRobinCursor 本次是否按轮询规则选中，需要推进轮询游标
     */
    record Decision(Long userId, WorkflowNodeAffinityScope affinityScope, boolean advanceRoundRobinCursor) {
        Decision(Long userId, WorkflowNodeAffinityScope affinityScope) {
            this(userId, affinityScope, false);
        }
    }

    /** 将配置的策略码解析为平台内置策略；自定义策略码或非法值返回 null。 */
    static WorkflowAutoAssignmentStrategy resolveBuiltInStrategy(String code) {
        if (!StringUtils.hasText(code)) {
            return WorkflowAutoAssignmentStrategy.ROUND_ROBIN;
        }
        try {
            return WorkflowAutoAssignmentStrategy.valueOf(code.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    Long select(Task task, List<Long> candidates, Long previous, WorkflowAutoAssignmentStrategy strategy) {
        return select(task, candidates, previous, strategy, WorkflowNodeAffinityFallback.CLAIM);
    }

    Long select(Task task, List<Long> candidates, Long previous, WorkflowAutoAssignmentStrategy strategy,
                WorkflowNodeAffinityFallback nodeAffinityFallback) {
        return decide(task, candidates, previous, strategy, nodeAffinityFallback,
                WorkflowNodeAffinityScope.PROCESS_INSTANCE).userId();
    }

    Decision decide(Task task, List<Long> candidates, Long previous, WorkflowAutoAssignmentStrategy strategy,
                    WorkflowNodeAffinityFallback nodeAffinityFallback,
                    WorkflowNodeAffinityScope nodeAffinityScope) {
        WorkflowApprovalNodeConfig config = new WorkflowApprovalNodeConfig();
        if (strategy != null) {
            config.setAutoAssignmentStrategy(strategy.name());
        }
        if (nodeAffinityFallback != null) {
            config.setNodeAffinityFallback(nodeAffinityFallback);
        }
        if (nodeAffinityScope != null) {
            config.setNodeAffinityScope(nodeAffinityScope);
        }
        return decide(task, candidates, previous, config);
    }

    Decision decide(Task task, List<Long> candidates, Long previous, WorkflowApprovalNodeConfig config) {
        if (candidates == null || candidates.isEmpty()) {
            return new Decision(null, null, false);
        }
        WorkflowApprovalNodeConfig resolvedConfig = config == null ? new WorkflowApprovalNodeConfig() : config;
        WorkflowAutoAssignmentStrategy resolved = resolveBuiltInStrategy(resolvedConfig.getAutoAssignmentStrategy());
        if (resolved == null) {
            resolved = WorkflowAutoAssignmentStrategy.ROUND_ROBIN;
        }
        WorkflowNodeAffinityFallback fallback = resolvedConfig.getNodeAffinityFallback() == null
                ? WorkflowNodeAffinityFallback.CLAIM : resolvedConfig.getNodeAffinityFallback();
        WorkflowNodeAffinityScope scope = resolvedConfig.getNodeAffinityScope() == null
                ? WorkflowNodeAffinityScope.PROCESS_INSTANCE : resolvedConfig.getNodeAffinityScope();
        if (resolved == WorkflowAutoAssignmentStrategy.NODE_AFFINITY) {
            Decision nodeAffinity = nodeAffinityDecision(task, candidates, scope);
            if (nodeAffinity != null) {
                return nodeAffinity;
            }
            return switch (fallback) {
                case CLAIM -> new Decision(null, null, false);
                case RANDOM -> new Decision(randomCandidate(candidates), null, false);
                case ROUND_ROBIN -> new Decision(
                        WorkflowRuntimeAssignmentSupport.nextRoundRobinCandidate(candidates, previous), null, true);
                case LEAST_TASKS -> leastTasksDecision(candidates, previous, resolvedConfig);
            };
        }
        if (resolved == WorkflowAutoAssignmentStrategy.AFFINITY) {
            Long affinity = affinityCandidate(task, candidates);
            if (affinity != null) {
                return new Decision(affinity, null, false);
            }
        }
        if (resolved == WorkflowAutoAssignmentStrategy.LEAST_TASKS
                || resolved == WorkflowAutoAssignmentStrategy.AFFINITY) {
            return leastTasksDecision(candidates, previous, resolvedConfig);
        }
        if (resolved == WorkflowAutoAssignmentStrategy.TOTAL_TASKS) {
            return totalTasksDecision(task, candidates, previous, resolvedConfig);
        }
        return new Decision(WorkflowRuntimeAssignmentSupport.nextRoundRobinCandidate(candidates, previous), null, true);
    }

    private Decision totalTasksDecision(Task task, List<Long> candidates, Long previous,
                                        WorkflowApprovalNodeConfig config) {
        WorkflowWorkloadScope scope = config.getWorkloadScope() == null
                ? WorkflowWorkloadScope.ALL : config.getWorkloadScope();
        WorkflowWorkloadDefinition definition = config.getWorkloadDefinition() == null
                ? WorkflowWorkloadDefinition.COMPLETED_TASK : config.getWorkloadDefinition();
        WorkflowWorkloadTieBreaker tieBreaker = config.getWorkloadTieBreaker() == null
                ? WorkflowWorkloadTieBreaker.ROUND_ROBIN : config.getWorkloadTieBreaker();
        String processDefinitionKey = trimToNull(config.getWorkloadProcessDefinitionKey());
        if (scope == WorkflowWorkloadScope.PROCESS_DEFINITION && processDefinitionKey == null) {
            processDefinitionKey = currentDefinitionKey(task.getProcessInstanceId());
        }
        String nodeKey = scope == WorkflowWorkloadScope.NODE ? trimToNull(config.getWorkloadNodeKey()) : null;
        if (scope == WorkflowWorkloadScope.NODE && nodeKey == null) {
            nodeKey = task.getTaskDefinitionKey();
        }
        Map<Long, Long> counts = workloadCounts(task, candidates, scope, definition,
                processDefinitionKey, nodeKey);
        long min = candidates.stream().mapToLong(candidate -> counts.getOrDefault(candidate, 0L)).min().orElse(0L);
        List<Long> tied = candidates.stream()
                .filter(candidate -> counts.getOrDefault(candidate, 0L) == min)
                .sorted(Long::compareTo)
                .toList();
        if (tied.size() == 1) {
            return new Decision(tied.get(0), null, false);
        }
        if (tieBreaker == WorkflowWorkloadTieBreaker.RANDOM) {
            return new Decision(randomCandidate(tied), null, false);
        }
        return new Decision(WorkflowRuntimeAssignmentSupport.nextRoundRobinCandidate(tied, previous), null, true);
    }

    private Map<Long, Long> workloadCounts(Task task, List<Long> candidates, WorkflowWorkloadScope scope,
                                           WorkflowWorkloadDefinition definition,
                                           String processDefinitionKey, String nodeKey) {
        Map<Long, Long> counts = new LinkedHashMap<>();
        for (Long candidate : candidates) {
            counts.put(candidate, 0L);
        }
        String placeholders = String.join(",", java.util.Collections.nCopies(candidates.size(), "?"));
        List<Object> args = new ArrayList<>();
        args.add(MangoContextHolder.tenantId());
        args.addAll(candidates);
        String sql;
        if (definition == WorkflowWorkloadDefinition.COMPLETED_PROCESS) {
            StringBuilder sqlBuilder = new StringBuilder("""
                    select participant.user_id, count(distinct participant.process_instance_id)
                    from workflow_process_participant participant
                    """);
            if (processDefinitionKey != null) {
                sqlBuilder.append(" join workflow_form_instance form")
                        .append(" on form.tenant_id = participant.tenant_id")
                        .append(" and form.process_instance_id = participant.process_instance_id");
            }
            sqlBuilder.append(" where participant.tenant_id = ?")
                    .append(" and participant.participant_type = 'COMPLETED_HANDLER'")
                    .append(" and participant.active = 1")
                    .append(" and participant.user_id in (").append(placeholders).append(")");
            if (processDefinitionKey != null) {
                sqlBuilder.append(" and form.definition_key = ?");
                args.add(processDefinitionKey);
            }
            if (nodeKey != null) {
                sqlBuilder.append(" and exists (select 1 from workflow_task_record record")
                        .append(" where record.tenant_id = participant.tenant_id")
                        .append(" and record.process_instance_id = participant.process_instance_id")
                        .append(" and record.operator_id = participant.user_id")
                        .append(" and record.action = 'COMPLETE'")
                        .append(" and record.task_definition_key = ?)");
                args.add(nodeKey);
            }
            sqlBuilder.append(" group by participant.user_id");
            sql = sqlBuilder.toString();
        } else {
            StringBuilder sqlBuilder = new StringBuilder("""
                    select record.operator_id, count(distinct record.id)
                    from workflow_task_record record
                    """);
            if (processDefinitionKey != null) {
                sqlBuilder.append(" join workflow_form_instance form")
                        .append(" on form.tenant_id = record.tenant_id")
                        .append(" and form.process_instance_id = record.process_instance_id");
            }
            sqlBuilder.append(" where record.tenant_id = ?")
                    .append(" and record.action = 'COMPLETE'")
                    .append(" and record.operator_id in (").append(placeholders).append(")");
            if (processDefinitionKey != null) {
                sqlBuilder.append(" and form.definition_key = ?");
                args.add(processDefinitionKey);
            }
            if (nodeKey != null) {
                sqlBuilder.append(" and record.task_definition_key = ?");
                args.add(nodeKey);
            }
            sqlBuilder.append(" group by record.operator_id");
            sql = sqlBuilder.toString();
        }
        jdbcTemplate.query(sql, resultSet -> {
            long userId = resultSet.getLong(1);
            if (counts.containsKey(userId)) {
                counts.put(userId, resultSet.getLong(2));
            }
        }, args.toArray());
        return counts;
    }

    private String currentDefinitionKey(String processInstanceId) {
        if (!StringUtils.hasText(processInstanceId)) {
            return null;
        }
        List<String> keys = jdbcTemplate.query("""
                select definition_key
                from workflow_form_instance
                where tenant_id = ? and process_instance_id = ?
                  and definition_key is not null and definition_key <> ''
                order by id desc
                limit 1
                """, (resultSet, rowNum) -> resultSet.getString(1),
                MangoContextHolder.tenantId(), processInstanceId);
        return keys.isEmpty() ? null : trimToNull(keys.get(0));
    }

    private static String trimToNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }

    Long leastTasksCandidate(List<Long> candidates) {
        return selectLeastTasksCandidate(candidates, activeTaskCounts(candidates));
    }

    private Decision leastTasksDecision(List<Long> candidates, Long previous,
                                        WorkflowApprovalNodeConfig config) {
        Map<Long, Long> taskCounts = activeTaskCounts(candidates);
        long min = candidates.stream()
                .mapToLong(candidate -> taskCounts.getOrDefault(candidate, 0L))
                .min().orElse(0L);
        List<Long> tied = candidates.stream()
                .filter(candidate -> taskCounts.getOrDefault(candidate, 0L) == min)
                .sorted(Long::compareTo)
                .toList();
        if (tied.size() == 1) {
            return new Decision(tied.get(0), null, false);
        }
        WorkflowWorkloadTieBreaker tieBreaker = config.getWorkloadTieBreaker() == null
                ? WorkflowWorkloadTieBreaker.ROUND_ROBIN : config.getWorkloadTieBreaker();
        if (tieBreaker == WorkflowWorkloadTieBreaker.RANDOM) {
            return new Decision(randomCandidate(tied), null, false);
        }
        return new Decision(WorkflowRuntimeAssignmentSupport.nextRoundRobinCandidate(tied, previous), null, true);
    }

    private Map<Long, Long> activeTaskCounts(List<Long> candidates) {
        Map<Long, Long> taskCounts = new LinkedHashMap<>();
        Map<String, Long> candidateByIdentifier = new HashMap<>();
        for (Long candidate : candidates) {
            taskCounts.put(candidate, 0L);
            candidateByIdentifier.put(String.valueOf(candidate), candidate);
        }
        if (candidates.isEmpty()) {
            return taskCounts;
        }
        String idPlaceholders = String.join(",", java.util.Collections.nCopies(candidates.size(), "?"));
        List<Object> identityArgs = new ArrayList<>();
        identityArgs.add(MangoContextHolder.tenantId());
        identityArgs.addAll(candidates);
        try {
            jdbcTemplate.query("select id, username from identity_user where tenant_id = ? and id in (" + idPlaceholders + ")",
                    resultSet -> {
                        Long candidate = resultSet.getLong(1);
                        String username = resultSet.getString(2);
                        if (taskCounts.containsKey(candidate) && StringUtils.hasText(username)) {
                            candidateByIdentifier.put(username, candidate);
                        }
                    }, identityArgs.toArray());
        } catch (DataAccessException ignored) {
            // Minimal test schemas may not contain identity_user; numeric identifiers still match directly.
        }
        String placeholders = String.join(",", java.util.Collections.nCopies(candidateByIdentifier.size(), "?"));
        List<Object> args = new ArrayList<>();
        args.add(MangoContextHolder.tenantId());
        args.addAll(candidateByIdentifier.keySet());
        jdbcTemplate.query("""
                select task.ASSIGNEE_, count(*)
                from ACT_RU_TASK task
                join workflow_form_instance form on form.process_instance_id = task.PROC_INST_ID_
                where form.tenant_id = ? and task.ASSIGNEE_ in (""" + placeholders + """
                )
                group by task.ASSIGNEE_
                """, resultSet -> {
            Long candidate = candidateByIdentifier.get(resultSet.getString(1));
            if (candidate != null) {
                taskCounts.put(candidate, resultSet.getLong(2));
            }
        }, args.toArray());
        return taskCounts;
    }

    static Long randomCandidate(List<Long> candidates) {
        if (candidates == null || candidates.isEmpty()) {
            return null;
        }
        return candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
    }

    static Long selectLeastTasksCandidate(List<Long> candidates, Map<Long, Long> taskCounts) {
        return candidates.stream()
                .min(Comparator.comparingLong((Long candidate) -> taskCounts.getOrDefault(candidate, 0L))
                        .thenComparingLong(Long::longValue))
                .orElse(null);
    }

    long activeTaskCount(Long userId) {
        Long count = jdbcTemplate.queryForObject("""
                select count(*)
                from ACT_RU_TASK task
                join workflow_form_instance form on form.process_instance_id = task.PROC_INST_ID_
                where task.ASSIGNEE_ = ? and form.tenant_id = ?
                """, Long.class, String.valueOf(userId), MangoContextHolder.tenantId());
        return count == null ? 0L : count;
    }

    Long affinityCandidate(Task task, List<Long> candidates) {
        List<Long> recent = jdbcTemplate.query("""
                select user_id
                from workflow_process_participant
                where tenant_id = ? and process_instance_id = ?
                  and participant_type = 'COMPLETED_HANDLER'
                  and active = 1 and user_id is not null
                order by last_participated_at desc, id desc
                """, (resultSet, rowNum) -> resultSet.getLong("user_id"),
                MangoContextHolder.tenantId(), task.getProcessInstanceId());
        return selectAffinityCandidate(candidates, recent);
    }

    Long nodeAffinityCandidate(Task task, List<Long> candidates) {
        return selectNodeAffinityCandidate(candidates, instanceNodeHandlers(task));
    }

    /**
     * 按由近及远逐层选择节点亲和办理人：当前实例、同一业务键、同一亲和键。
     * 某一层查不到历史或历史办理人都不在候选集时继续下一层。
     */
    private Decision nodeAffinityDecision(Task task, List<Long> candidates, WorkflowNodeAffinityScope scope) {
        Long instanceHandler = selectNodeAffinityCandidate(candidates, instanceNodeHandlers(task));
        if (instanceHandler != null) {
            return new Decision(instanceHandler, WorkflowNodeAffinityScope.PROCESS_INSTANCE, false);
        }
        if (scope == null || scope == WorkflowNodeAffinityScope.PROCESS_INSTANCE) {
            return null;
        }
        WorkflowAffinityKeys keys = affinityKeys(task.getProcessInstanceId());
        if (keys == null) {
            return null;
        }
        Long businessKeyHandler = selectNodeAffinityCandidate(candidates, businessKeyNodeHandlers(task, keys));
        if (businessKeyHandler != null) {
            return new Decision(businessKeyHandler, WorkflowNodeAffinityScope.BUSINESS_KEY, false);
        }
        if (scope != WorkflowNodeAffinityScope.AFFINITY_KEY || !StringUtils.hasText(keys.affinityKey())) {
            return null;
        }
        Long affinityKeyHandler = selectNodeAffinityCandidate(candidates, affinityKeyNodeHandlers(task, keys));
        return affinityKeyHandler == null
                ? null : new Decision(affinityKeyHandler, WorkflowNodeAffinityScope.AFFINITY_KEY, false);
    }

    private List<Long> instanceNodeHandlers(Task task) {
        return jdbcTemplate.query("""
                select operator_id
                from workflow_task_record
                where tenant_id = ? and process_instance_id = ? and task_definition_key = ?
                  and action in ('CLAIM', 'COMPLETE', 'REJECT', 'RETURN')
                  and operator_id is not null
                order by created_time desc, id desc
                """, (resultSet, rowNum) -> resultSet.getLong("operator_id"),
                MangoContextHolder.tenantId(), task.getProcessInstanceId(), task.getTaskDefinitionKey());
    }

    /**
     * 同一业务键下的历史办理人；排除当前实例，当前实例由第一层负责。
     * 排序先最近实例、再实例内最近办理人，最多回溯 200 条记录。
     */
    private List<Long> businessKeyNodeHandlers(Task task, WorkflowAffinityKeys keys) {
        return jdbcTemplate.query("""
                select record.operator_id
                from workflow_task_record record
                join workflow_business_apply apply
                  on apply.tenant_id = record.tenant_id
                 and apply.process_instance_id = record.process_instance_id
                where record.tenant_id = ? and apply.business_type = ? and apply.business_key = ?
                  and record.process_instance_id <> ? and record.task_definition_key = ?
                  and record.action in ('CLAIM', 'COMPLETE', 'REJECT', 'RETURN')
                  and record.operator_id is not null
                order by apply.created_time desc, apply.id desc, record.created_time desc, record.id desc
                limit 200
                """, (resultSet, rowNum) -> resultSet.getLong("operator_id"),
                MangoContextHolder.tenantId(), keys.businessType(), keys.businessKey(),
                task.getProcessInstanceId(), task.getTaskDefinitionKey());
    }

    /**
     * 同一亲和键下的历史办理人；排除当前实例，当前实例由第一层负责。
     * 排序先最近实例、再实例内最近办理人，最多回溯 200 条记录。
     */
    private List<Long> affinityKeyNodeHandlers(Task task, WorkflowAffinityKeys keys) {
        return jdbcTemplate.query("""
                select record.operator_id
                from workflow_task_record record
                join workflow_business_apply apply
                  on apply.tenant_id = record.tenant_id
                 and apply.process_instance_id = record.process_instance_id
                where record.tenant_id = ? and apply.business_type = ? and apply.affinity_key = ?
                  and record.process_instance_id <> ? and record.task_definition_key = ?
                  and record.action in ('CLAIM', 'COMPLETE', 'REJECT', 'RETURN')
                  and record.operator_id is not null
                order by apply.created_time desc, apply.id desc, record.created_time desc, record.id desc
                limit 200
                """, (resultSet, rowNum) -> resultSet.getLong("operator_id"),
                MangoContextHolder.tenantId(), keys.businessType(), keys.affinityKey(),
                task.getProcessInstanceId(), task.getTaskDefinitionKey());
    }

    /** 读取当前实例登记的业务坐标；未登记业务的流程返回 {@code null}，调用方退回当前实例作用域。 */
    private WorkflowAffinityKeys affinityKeys(String processInstanceId) {
        if (!StringUtils.hasText(processInstanceId)) {
            return null;
        }
        List<WorkflowAffinityKeys> keys = jdbcTemplate.query("""
                select business_type, business_key, affinity_key
                from workflow_business_apply
                where tenant_id = ? and process_instance_id = ?
                order by id desc
                limit 1
                """, (resultSet, rowNum) -> new WorkflowAffinityKeys(
                resultSet.getString("business_type"),
                resultSet.getString("business_key"),
                resultSet.getString("affinity_key")),
                MangoContextHolder.tenantId(), processInstanceId);
        if (keys.isEmpty() || !StringUtils.hasText(keys.get(0).businessType())
                || !StringUtils.hasText(keys.get(0).businessKey())) {
            return null;
        }
        return keys.get(0);
    }

    static Long selectNodeAffinityCandidate(List<Long> candidates, List<Long> historyHandlers) {
        return selectAffinityCandidate(candidates, historyHandlers);
    }

    static Long selectAffinityCandidate(List<Long> candidates, List<Long> recentHandlers) {
        Set<Long> candidateSet = new HashSet<>(candidates);
        return recentHandlers.stream().filter(candidateSet::contains).findFirst().orElse(null);
    }

    /** 当前实例登记的业务坐标；亲和键可为空。 */
    private record WorkflowAffinityKeys(String businessType, String businessKey, String affinityKey) {
    }
}
