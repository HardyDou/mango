package io.mango.workflow.core.identity;

import io.mango.workflow.api.vo.WorkflowBusinessApplyCurrentTaskVO;
import io.mango.workflow.api.vo.WorkflowBusinessApplyProgressVO;
import io.mango.workflow.api.vo.WorkflowBusinessApplyVO;
import io.mango.workflow.api.vo.WorkflowTaskVO;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 工作流办理人身份批量增强服务接口。
 */
public interface IWorkflowAssigneeIdentityService {

    void enrichTasks(List<WorkflowTaskVO> tasks);

    void enrichCurrentTasks(List<WorkflowBusinessApplyCurrentTaskVO> tasks);

    void enrichBusinessApplies(Collection<WorkflowBusinessApplyVO> applies);

    void enrichProgresses(Collection<WorkflowBusinessApplyProgressVO> progresses);

    void enrichCurrentTasks(List<WorkflowBusinessApplyCurrentTaskVO> tasks,
                            Map<String, WorkflowAssigneeIdentity> identities);

    Map<String, WorkflowAssigneeIdentity> resolve(Collection<String> assigneeKeys);
}
