package io.mango.workflow.api.enums;

/** 累计有效工作量统计的流程范围。 */
public enum WorkflowWorkloadScope {
    /** 当前租户全部流程。 */
    ALL,
    /** 指定流程定义。 */
    PROCESS_DEFINITION,
    /** 指定审批节点。 */
    NODE
}
