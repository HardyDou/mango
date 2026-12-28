package io.mango.workflow.core.model;

import io.mango.workflow.api.enums.WorkflowApprovalMode;
import io.mango.workflow.api.enums.WorkflowAssignmentMode;
import io.mango.workflow.api.enums.WorkflowAutoAssignmentStrategy;
import io.mango.workflow.api.enums.WorkflowAssignmentModeSwitchType;
import com.fasterxml.jackson.annotation.JsonAlias;
import io.mango.workflow.api.enums.WorkflowAssigneeType;
import io.mango.workflow.api.enums.WorkflowEmptyAssigneeStrategy;
import io.mango.workflow.api.enums.WorkflowFormPermission;
import io.mango.workflow.api.enums.WorkflowNodeAffinityFallback;
import io.mango.workflow.api.enums.WorkflowNodeAffinityScope;
import io.mango.workflow.api.enums.WorkflowRejectStrategy;
import io.mango.workflow.api.enums.WorkflowWorkloadDefinition;
import io.mango.workflow.api.enums.WorkflowWorkloadScope;
import io.mango.workflow.api.enums.WorkflowWorkloadTieBreaker;
import lombok.Data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 审批节点结构化配置。
 */
@Data
public class WorkflowApprovalNodeConfig {

    /** 任务分配模式，缺失时兼容为 CLAIM。 */
    private WorkflowAssignmentMode assignmentMode = WorkflowAssignmentMode.CLAIM;
    /** 自动派单策略编码，支持平台内置策略与业务 SPI 自定义策略码；缺失时兼容为 ROUND_ROBIN。 */
    private String autoAssignmentStrategy = WorkflowAutoAssignmentStrategy.ROUND_ROBIN.name();
    /** 节点亲和无历史办理人时的回退策略，缺失时保持待领取。 */
    private WorkflowNodeAffinityFallback nodeAffinityFallback = WorkflowNodeAffinityFallback.CLAIM;
    /** 节点亲和允许复用办理人的最远作用域，缺失时保持当前流程实例。 */
    private WorkflowNodeAffinityScope nodeAffinityScope = WorkflowNodeAffinityScope.PROCESS_INSTANCE;
    /** TOTAL_TASKS 的工作量统计范围。 */
    private WorkflowWorkloadScope workloadScope = WorkflowWorkloadScope.ALL;
    /** workloadScope=PROCESS_DEFINITION 时指定的流程定义 key，为空时取当前流程定义 key。 */
    private String workloadProcessDefinitionKey;
    /** workloadScope=NODE 时指定的节点 key，为空时取当前节点 key。 */
    private String workloadNodeKey;
    /** TOTAL_TASKS 的累计工作量口径。 */
    private WorkflowWorkloadDefinition workloadDefinition = WorkflowWorkloadDefinition.COMPLETED_TASK;
    /** TOTAL_TASKS 最少工作量并列时的平手规则。 */
    private WorkflowWorkloadTieBreaker workloadTieBreaker = WorkflowWorkloadTieBreaker.ROUND_ROBIN;

    private WorkflowAssigneeType assigneeType = WorkflowAssigneeType.SPECIFIED_USER;
    private List<String> assigneeIds = new ArrayList<>();
    private List<String> roleIds = new ArrayList<>();
    private List<String> postIds = new ArrayList<>();
    private List<String> orgIds = new ArrayList<>();
    private String formUserField;
    private String formUserFieldType = "USER";
    private String expression;
    private String expressionName;
    private WorkflowApprovalMode approvalMode = WorkflowApprovalMode.COUNTERSIGN;
    private Integer passRatio = 100;
    private WorkflowEmptyAssigneeStrategy emptyAssigneeStrategy = WorkflowEmptyAssigneeStrategy.TO_ADMIN;
    private List<String> emptyAssigneeUserIds = new ArrayList<>();
    private WorkflowRejectStrategy rejectStrategy = WorkflowRejectStrategy.END_PROCESS;
    private Map<String, WorkflowFormPermission> formPermissions = new LinkedHashMap<>();
    private Map<String, WorkflowNodeActionConfig> actions = new LinkedHashMap<>();
    private Map<String, Object> extension = new LinkedHashMap<>();
    private WorkflowEventNotifyConfig eventNotify = new WorkflowEventNotifyConfig();
    private boolean initiatorSelectMultiple;
    private boolean orgLeaderUseInitiatorOrg = true;
    /** 是否按用户出勤状态过滤办理候选人，默认启用；未维护出勤记录的用户视为在岗。 */
    @JsonAlias({"enableAttendanceFilter", "filterByAttendance", "attendanceFilter"})
    private boolean attendanceFilterEnabled = true;
    /** 运行时派单模式开关来源，为空时使用静态 assignmentMode。 */
    @JsonAlias({"runtimeSwitchType", "assignmentDispatchSwitchType", "assignmentSwitchType"})
    private WorkflowAssignmentModeSwitchType assignmentModeSwitchType;
    /** 系统参数 key 或流程变量名称。 */
    @JsonAlias({"runtimeSwitchKey", "assignmentDispatchSwitchKey", "assignmentSwitchKey", "switchKey"})
    private String assignmentModeSwitchKey;

    public boolean hasEventNotify() {
        return eventNotify != null && eventNotify.enabled();
    }
}
