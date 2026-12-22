package io.mango.workflow.core.model;

import io.mango.workflow.api.WorkflowAutoAssignmentContext;
import lombok.Builder;
import lombok.Getter;

import java.util.List;
import java.util.Map;

/** 自动派单自定义策略上下文实现。 */
@Getter
@Builder
public class WorkflowAutoAssignmentContextImpl implements WorkflowAutoAssignmentContext {

    private final Long tenantId;
    private final String processInstanceId;
    private final String processDefinitionId;
    private final String processDefinitionKey;
    private final String taskId;
    private final String taskDefinitionKey;
    private final String taskName;
    private final String businessKey;
    private final String strategyCode;
    private final List<Long> candidates;
    private final Map<String, Object> variables;
    private final Map<String, Object> extension;
}
