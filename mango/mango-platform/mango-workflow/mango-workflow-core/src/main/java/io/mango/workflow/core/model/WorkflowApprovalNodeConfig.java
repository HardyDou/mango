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
    /** 自动派单策略，缺失时兼容为 ROUND_ROBIN。 */
    private WorkflowAutoAssignmentStrategy autoAssignmentStrategy = WorkflowAutoAssignmentStrategy.ROUND_ROBIN;
    /** 节点亲和无历史办理人时的回退策略，缺失时保持待领取。 */
    private WorkflowNodeAffinityFallback nodeAffinityFallback = WorkflowNodeAffinityFallback.CLAIM;
    /** 节点亲和允许复用办理人的最远作用域，缺失时保持当前流程实例。 */
    private WorkflowNodeAffinityScope nodeAffinityScope = WorkflowNodeAffinityScope.PROCESS_INSTANCE;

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
