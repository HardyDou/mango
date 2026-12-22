package io.mango.workflow.api;

/**
 * 自动派单自定义分配策略扩展点。
 *
 * <p>业务方实现并注册为 Spring Bean，在节点设计器中将 {@code autoAssignmentStrategy}
 * 配置为 {@link #strategyCode()} 即可启用。返回值必须位于上下文候选集合内；
 * 未命中、返回非候选或执行失败时平台回落到 ROUND_ROBIN。
 */
public interface WorkflowAutoAssignmentStrategyProvider {

    /**
     * 策略编码，不能与平台内置编码（ROUND_ROBIN、LEAST_TASKS、AFFINITY、NODE_AFFINITY、TOTAL_TASKS）重复。
     *
     * @return 非空策略编码。
     */
    String strategyCode();

    /**
     * 为当前待分配任务选择一名候选人。
     *
     * @param context 当前派单上下文，候选集已按租户、权限和出勤过滤。
     * @return 候选人用户 ID；返回 {@code null} 或非候选用户时回落平台策略。
     */
    Long select(WorkflowAutoAssignmentContext context);
}
