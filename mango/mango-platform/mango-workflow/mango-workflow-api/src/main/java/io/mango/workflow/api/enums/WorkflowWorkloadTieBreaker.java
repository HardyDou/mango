package io.mango.workflow.api.enums;

/** 累计有效工作量相同时的平手选择方式。 */
public enum WorkflowWorkloadTieBreaker {
    /** 按稳定用户 ID 轮询。 */
    ROUND_ROBIN,
    /** 在并列候选中随机选择。 */
    RANDOM
}
