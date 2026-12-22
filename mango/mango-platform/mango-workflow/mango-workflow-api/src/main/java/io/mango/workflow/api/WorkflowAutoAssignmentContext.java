package io.mango.workflow.api;

import lombok.Builder;
import lombok.Getter;

import java.util.List;
import java.util.Map;

/** 自动派单自定义策略上下文。 */
@Getter
@Builder
public class WorkflowAutoAssignmentContext {

    /** 当前租户。 */
    private final Long tenantId;
    /** 流程实例 ID。 */
    private final String processInstanceId;
    /** 流程定义 ID。 */
    private final String processDefinitionId;
    /** 流程定义 key。 */
    private final String processDefinitionKey;
    /** 任务 ID。 */
    private final String taskId;
    /** 节点标识。 */
    private final String taskDefinitionKey;
    /** 节点名称。 */
    private final String taskName;
    /** 业务键。 */
    private final String businessKey;
    /** 节点配置的策略编码。 */
    private final String strategyCode;
    /** 已通过租户、成员、出勤过滤的候选人用户 ID（升序）。 */
    private final List<Long> candidates;
    /** 流程变量快照。 */
    private final Map<String, Object> variables;
    /** 节点扩展配置，可用于业务自定义参数。 */
    private final Map<String, Object> extension;
}
