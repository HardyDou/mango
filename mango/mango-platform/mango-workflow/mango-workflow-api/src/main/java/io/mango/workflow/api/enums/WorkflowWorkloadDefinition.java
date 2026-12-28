package io.mango.workflow.api.enums;

/** 累计有效工作量的统计口径。 */
public enum WorkflowWorkloadDefinition {
    /** 已完成任务动作次数（workflow_task_record COMPLETE）。 */
    COMPLETED_TASK,
    /** 已办理完成流程去重次数（workflow_process_participant COMPLETED_HANDLER）。 */
    COMPLETED_PROCESS
}
