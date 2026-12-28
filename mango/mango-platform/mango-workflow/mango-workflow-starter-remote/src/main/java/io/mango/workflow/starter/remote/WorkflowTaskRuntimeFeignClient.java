package io.mango.workflow.starter.remote;

import io.mango.common.result.R;
import io.mango.common.vo.PageResult;
import io.mango.workflow.api.WorkflowTaskRuntimeApi;
import io.mango.workflow.api.command.AddSignWorkflowTaskCommand;
import io.mango.workflow.api.command.ClaimWorkflowTaskCommand;
import io.mango.workflow.api.command.CompleteWorkflowTaskCommand;
import io.mango.workflow.api.command.ReadWorkflowCopiedTaskCommand;
import io.mango.workflow.api.command.ReassignWorkflowTaskCommand;
import io.mango.workflow.api.command.RejectWorkflowTaskCommand;
import io.mango.workflow.api.command.ReturnWorkflowTaskCommand;
import io.mango.workflow.api.command.SaveWorkflowTaskDraftCommand;
import io.mango.workflow.api.command.TransferWorkflowTaskCommand;
import io.mango.workflow.api.query.WorkflowTaskPageQuery;
import io.mango.workflow.api.request.WorkflowActivityTimelineRequest;
import io.mango.workflow.api.request.WorkflowTaskBusinessPageRequest;
import io.mango.workflow.api.request.WorkflowTaskTraceRequest;
import io.mango.workflow.api.vo.WorkflowActivityTimelineVO;
import io.mango.workflow.api.vo.WorkflowMyTaskSummaryVO;
import io.mango.workflow.api.vo.WorkflowProcessDetailVO;
import io.mango.workflow.api.vo.WorkflowTaskActionResultVO;
import io.mango.workflow.api.vo.WorkflowTaskAssigneeVO;
import io.mango.workflow.api.vo.WorkflowTaskCompleteResultVO;
import io.mango.workflow.api.vo.WorkflowTaskDetailVO;
import io.mango.workflow.api.vo.WorkflowTaskRecordVO;
import io.mango.workflow.api.vo.WorkflowTaskSummaryVO;
import io.mango.workflow.api.vo.WorkflowTaskVO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.cloud.openfeign.SpringQueryMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * 审批中心任务运行时远程客户端。
 */
@FeignClient(name = "mango-workflow", contextId = "workflowTaskRuntimeFeignClient",
        path = "/workflow/tasks")
public interface WorkflowTaskRuntimeFeignClient extends WorkflowTaskRuntimeApi {

    @Override
    @GetMapping("/todo")
    R<PageResult<WorkflowTaskVO>> todo(@SpringQueryMap WorkflowTaskPageQuery query);

    @Override
    @GetMapping("/initiated")
    R<PageResult<WorkflowTaskVO>> initiated(@SpringQueryMap WorkflowTaskPageQuery query);

    @Override
    @GetMapping("/done")
    R<PageResult<WorkflowTaskVO>> done(@SpringQueryMap WorkflowTaskPageQuery query);

    @Override
    @GetMapping("/copied")
    R<PageResult<WorkflowTaskVO>> copied(@SpringQueryMap WorkflowTaskPageQuery query);

    @Override
    @PostMapping("/page-by-business-key")
    R<PageResult<WorkflowTaskVO>> pageByBusinessKey(
            @RequestBody WorkflowTaskBusinessPageRequest request);

    @Override
    @PostMapping("/trace-by-business-key")
    R<List<WorkflowTaskRecordVO>> traceByBusinessKey(@RequestBody WorkflowTaskTraceRequest request);

    @Override
    @PostMapping("/activity-timeline-by-business-key")
    R<List<WorkflowActivityTimelineVO>> activityTimelineByBusinessKey(
            @RequestBody WorkflowActivityTimelineRequest request);

    @Override
    @GetMapping("/todo/summary")
    R<WorkflowTaskSummaryVO> summary();

    @Override
    @GetMapping("/my/summary")
    R<WorkflowMyTaskSummaryVO> myTaskSummary();

    @Override
    @GetMapping("/detail")
    R<WorkflowTaskDetailVO> detail(@RequestParam("taskId") String taskId);

    @Override
    @PostMapping("/complete")
    R<Boolean> complete(@RequestBody CompleteWorkflowTaskCommand command);

    @Override
    @PostMapping("/complete-result")
    R<WorkflowTaskCompleteResultVO> completeWithResult(@RequestBody CompleteWorkflowTaskCommand command);

    @Override
    @PostMapping("/reject")
    R<Boolean> reject(@RequestBody RejectWorkflowTaskCommand command);

    @Override
    @PostMapping("/reject-result")
    R<WorkflowTaskActionResultVO> rejectWithResult(@RequestBody RejectWorkflowTaskCommand command);

    @Override
    @PostMapping("/return")
    R<WorkflowTaskCompleteResultVO> returnTask(@RequestBody ReturnWorkflowTaskCommand command);

    @Override
    @PostMapping("/save")
    R<Boolean> saveDraft(@RequestBody SaveWorkflowTaskDraftCommand command);

    @Override
    @PostMapping("/save-result")
    R<WorkflowTaskActionResultVO> saveDraftWithResult(@RequestBody SaveWorkflowTaskDraftCommand command);

    @Override
    @PostMapping("/transfer")
    R<Boolean> transfer(@RequestBody TransferWorkflowTaskCommand command);

    @Override
    @PostMapping("/reassign")
    R<Boolean> reassign(@RequestBody ReassignWorkflowTaskCommand command);

    @Override
    @GetMapping("/assignee-options")
    R<List<WorkflowTaskAssigneeVO>> assigneeOptions(@RequestParam("taskId") String taskId);

    @Override
    @PostMapping("/add-sign")
    R<Boolean> addSign(@RequestBody AddSignWorkflowTaskCommand command);

    @Override
    @PostMapping("/claim")
    R<Boolean> claim(@RequestBody ClaimWorkflowTaskCommand command);

    @Override
    @PostMapping("/claim-result")
    R<WorkflowTaskActionResultVO> claimWithResult(@RequestBody ClaimWorkflowTaskCommand command);

    @Override
    @PostMapping("/unclaim")
    R<Boolean> unclaim(@RequestBody ClaimWorkflowTaskCommand command);

    @Override
    @PostMapping("/unclaim-result")
    R<WorkflowTaskActionResultVO> unclaimWithResult(@RequestBody ClaimWorkflowTaskCommand command);

    @Override
    @PostMapping("/copied/read")
    R<Boolean> readCopied(@RequestBody ReadWorkflowCopiedTaskCommand command);

    @Override
    @GetMapping("/process-detail")
    R<WorkflowProcessDetailVO> processDetail(@RequestParam("processInstanceId") String processInstanceId);
}
