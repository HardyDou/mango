package io.mango.workflow.api;

import java.util.List;
import java.util.Map;

/** 自动派单自定义策略上下文契约。 */
public interface WorkflowAutoAssignmentContext {

    /** 当前租户。 */
    Long getTenantId();

    /** 流程实例 ID。 */
    String getProcessInstanceId();

    /** 流程定义 ID。 */
    String getProcessDefinitionId();

    /** 流程定义 key。 */
    String getProcessDefinitionKey();

    /** 任务 ID。 */
    String getTaskId();

    /** 节点标识。 */
    String getTaskDefinitionKey();

    /** 节点名称。 */
    String getTaskName();

    /** 业务键。 */
    String getBusinessKey();

    /** 节点配置的策略编码。 */
    String getStrategyCode();

    /** 已通过租户、成员、出勤过滤的候选人用户 ID（升序）。 */
    List<Long> getCandidates();

    /** 流程变量快照。 */
    Map<String, Object> getVariables();

    /** 节点扩展配置，可用于业务自定义参数。 */
    Map<String, Object> getExtension();
}
