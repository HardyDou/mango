package io.mango.workflow.core.service.impl;

import io.mango.authorization.api.AuthorizationQuery;
import io.mango.authorization.api.IAuthorizationProvider;
import io.mango.authorization.api.vo.AuthorizationSnapshotVO;
import io.mango.workflow.core.model.WorkflowProcessStartedContext;
import io.mango.common.exception.BizException;
import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.mango.infra.context.api.MangoContextHolder;
import io.mango.infra.context.api.MangoContextSnapshot;
import io.mango.infra.event.api.DomainEvent;
import io.mango.infra.event.api.IDomainEventPublisher;
import io.mango.infra.persistence.starter.PersistenceMybatisPlusAutoConfiguration;
import io.mango.identity.api.AuthUserProvider;
import io.mango.identity.api.TenantMemberProvider;
import io.mango.identity.api.vo.AuthUserVO;
import io.mango.identity.api.vo.TenantMemberVO;
import io.mango.system.api.spi.SystemConfigProvider;
import io.mango.workflow.api.WorkflowAutoAssignmentContext;
import io.mango.workflow.api.WorkflowAutoAssignmentStrategyProvider;
import io.mango.workflow.api.WorkflowEventTypes;
import io.mango.workflow.api.command.AddSignWorkflowTaskCommand;
import io.mango.workflow.api.command.ClaimWorkflowTaskCommand;
import io.mango.workflow.api.command.CompleteWorkflowTaskCommand;
import io.mango.workflow.api.command.CreateWorkflowBusinessApplyCommand;
import io.mango.workflow.api.command.ReassignWorkflowTaskCommand;
import io.mango.workflow.api.command.RejectWorkflowTaskCommand;
import io.mango.workflow.api.command.ReturnWorkflowTaskCommand;
import io.mango.workflow.api.command.SaveWorkflowTaskDraftCommand;
import io.mango.workflow.api.command.TransferWorkflowTaskCommand;
import io.mango.workflow.api.command.WorkflowJsonRequest;
import io.mango.workflow.api.enums.WorkflowAutoAssignmentStrategy;
import io.mango.workflow.api.enums.WorkflowNodeAffinityFallback;
import io.mango.workflow.api.enums.WorkflowNodeAffinityScope;
import io.mango.workflow.api.enums.WorkflowTaskAction;
import io.mango.workflow.api.enums.WorkflowWorkloadDefinition;
import io.mango.workflow.api.enums.WorkflowWorkloadScope;
import io.mango.workflow.api.enums.WorkflowWorkloadTieBreaker;
import io.mango.workflow.api.enums.WorkflowTaskAssigneeSource;
import io.mango.workflow.api.enums.WorkflowTaskClaimStatus;
import io.mango.workflow.api.enums.WorkflowCode;
import io.mango.workflow.api.enums.WorkflowApplyStatus;
import io.mango.workflow.core.engine.WorkflowAssigneeCollection;
import io.mango.workflow.core.engine.WorkflowAssigneeResolver;
import io.mango.workflow.core.engine.WorkflowDesignerBpmnConverter;
import io.mango.workflow.core.model.WorkflowApprovalNodeConfig;
import io.mango.workflow.core.engine.WorkflowCandidateGroupProvider;
import io.mango.workflow.core.event.WorkflowEventPublisher;
import io.mango.workflow.core.identity.WorkflowAssigneeIdentityService;
import io.mango.workflow.api.vo.WorkflowBusinessApplyCurrentTaskVO;
import io.mango.workflow.api.vo.WorkflowTaskActionResultVO;
import io.mango.workflow.api.vo.WorkflowTaskRecordVO;
import io.mango.workflow.core.convert.WorkflowTaskRecordConverter;
import io.mango.workflow.core.entity.WorkflowTaskRecordEntity;
import io.mango.workflow.core.mapper.WorkflowBusinessApplyCurrentTaskMapper;
import io.mango.workflow.core.mapper.WorkflowBusinessApplyMapper;
import io.mango.workflow.core.mapper.WorkflowBusinessApplyStatusLogMapper;
import io.mango.workflow.core.mapper.WorkflowAutoAssignmentStateMapper;
import io.mango.workflow.core.mapper.WorkflowCopiedTaskMapper;
import io.mango.workflow.core.mapper.WorkflowDefinitionMapper;
import io.mango.workflow.core.mapper.WorkflowFormInstanceMapper;
import io.mango.workflow.core.mapper.WorkflowTaskRecordMapper;
import io.mango.workflow.core.service.IWorkflowBusinessApplyService;
import io.mango.workflow.core.service.IWorkflowParticipationService;
import io.mango.workflow.core.service.IWorkflowTaskRuntimeService;
import org.flowable.engine.HistoryService;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.engine.repository.ProcessDefinition;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.identitylink.api.IdentityLink;
import org.flowable.task.api.Task;
import org.flowable.task.api.history.HistoricTaskInstance;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SpringBootTest(
        classes = WorkflowTaskRuntimeServiceIntegrationTest.TestApplication.class,
        properties = {
                "spring.datasource.url=jdbc:h2:mem:workflow_task_runtime_it;MODE=LEGACY;DB_CLOSE_DELAY=-1",
                "spring.datasource.username=sa",
                "spring.datasource.password=",
                "spring.datasource.driver-class-name=org.h2.Driver",
                "spring.flyway.enabled=false",
                "flowable.database-schema-update=true",
                "flowable.async-executor-activate=false",
                "mango.persistence.flyway.enabled=false",
                "mango.persistence.mybatis-plus.tenant.enabled=false",
                "mango.persistence.schema-validation.enabled=false"
        })
class WorkflowTaskRuntimeServiceIntegrationTest {

    @Autowired
    private DataSource dataSource;
    @Autowired
    private RepositoryService repositoryService;
    @Autowired
    private RuntimeService runtimeService;
    @Autowired
    private TaskService taskService;
    @Autowired
    private HistoryService historyService;
    @Autowired
    private IWorkflowBusinessApplyService businessApplyService;
    @Autowired
    private IWorkflowTaskRuntimeService taskRuntimeService;
    @Autowired
    private WorkflowAssigneeResolver assigneeResolver;
    @Autowired
    private CollectingDomainEventPublisher eventPublisher;
    @Autowired
    private TenantMemberProvider tenantMemberProvider;
    @Autowired
    private AuthUserProvider authUserProvider;
    @Autowired
    private WorkflowTaskRecordMapper taskRecordMapper;
    @Autowired
    private WorkflowCandidateGroupProvider candidateGroupProvider;
    @Autowired
    private TestSystemConfigProvider systemConfigProvider;
    @Autowired
    private TestCustomStrategyProvider customStrategyProvider;
    @Autowired
    private TestAuthorizationProvider authorizationProvider;
    private WorkflowAutoAssignmentSelector selector;
    private long attendanceId;

    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        MangoContextHolder.clear();
        MangoContextHolder.set(MangoContextSnapshot.empty()
                .withSecurity(1001L, "1", "admin", "USER", "ORG", 1001L, "internal-admin"));
        jdbcTemplate = new JdbcTemplate(dataSource);
        selector = new WorkflowAutoAssignmentSelector(jdbcTemplate);
        systemConfigProvider.clear();
        customStrategyProvider.reset();
        authorizationProvider.reset();
        attendanceId = 1L;
        eventPublisher.clear();
        rebuildWorkflowTables();
    }

    @AfterEach
    void tearDown() {
        MangoContextHolder.clear();
    }

    @Test
    void nodeAffinityRestoresFirstNodeHandlerAfterReturnAndUsesClaimWhenNoHistory() {
        prepareActiveMembers();

        StartedWorkflow started = startNodeAffinityWorkflow("BIZ-NODE-AFFINITY");
        taskRuntimeService.advanceRuntimeTasks(started.processInstanceId());

        Task firstNodeTask = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("first_review")
                .singleResult();
        assertThat(firstNodeTask).isNotNull();
        assertThat(firstNodeTask.getAssignee()).isNull();
        assertThat(taskService.getIdentityLinksForTask(firstNodeTask.getId()))
                .extracting(link -> link.getUserId())
                .contains("admin", "finance");

        switchUser(1001L, "admin");
        ClaimWorkflowTaskCommand claim = new ClaimWorkflowTaskCommand();
        claim.setTaskId(firstNodeTask.getId());
        taskRuntimeService.claim(claim);
        CompleteWorkflowTaskCommand completeFirst = new CompleteWorkflowTaskCommand();
        completeFirst.setTaskId(firstNodeTask.getId());
        completeFirst.setComment("初审通过");
        taskRuntimeService.complete(completeFirst);

        Task secondNodeTask = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("second_review")
                .singleResult();
        assertThat(secondNodeTask).isNotNull();
        assertThat(secondNodeTask.getAssignee()).isEqualTo("finance");

        switchUser(1002L, "finance");
        ReturnWorkflowTaskCommand returnCommand = new ReturnWorkflowTaskCommand();
        returnCommand.setTaskId(secondNodeTask.getId());
        returnCommand.setTargetTaskDefinitionKey("first_review");
        returnCommand.setComment("退回初审");
        taskRuntimeService.returnTask(returnCommand);

        Task returnedFirstNodeTask = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("first_review")
                .singleResult();
        assertThat(returnedFirstNodeTask).isNotNull();
        // 平台派单统一写登录用户名作为 Flowable 办理人 key，用户 ID 只出现在台账和审计字段。
        assertThat(returnedFirstNodeTask.getAssignee()).isEqualTo("admin");
        assertThat(currentTaskDefinitionKeys(started.applyId())).containsExactly("first_review");
    }

    @Test
    void autoAssignedTaskCanBeReleasedToPoolAndIsNotDispatchedAgain() {
        // Issue #1275：平台派单任务必须能交回候选池，且交回后同一个任务不会被重新派回。
        prepareActiveMembers();
        StartedWorkflow started = startAutoAssignWorkflow("BIZ-RELEASE-1275");

        Task dispatched = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("auto_review")
                .singleResult();
        assertThat(dispatched).isNotNull();
        assertThat(dispatched.getAssignee()).isEqualTo("admin");

        switchUser(1001L, "admin");
        WorkflowTaskActionResultVO released = taskRuntimeService
                .unclaimWithResult(claimOf(dispatched.getId()));
        assertThat(released.getActionResult()).isEqualTo(WorkflowTaskAction.UNCLAIM);

        Task releasedTask = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("auto_review")
                .singleResult();
        assertThat(releasedTask.getAssignee()).isNull();
        assertThat(taskService.getIdentityLinksForTask(releasedTask.getId()))
                .extracting(link -> link.getUserId() == null ? link.getGroupId() : link.getUserId())
                .contains("admin", "finance");

        // 再次推进流程时，已释放的任务不能再被自动派回原承办人。
        switchUser(1001L, "admin");
        taskRuntimeService.advanceRuntimeTasks(started.processInstanceId());
        assertThat(taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("auto_review")
                .singleResult()
                .getAssignee()).isNull();

        // 池中的任务可以被节点候选人重新领取。
        switchUser(1002L, "finance");
        taskRuntimeService.claim(claimOf(releasedTask.getId()));
        assertThat(taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("auto_review")
                .singleResult()
                .getAssignee()).isEqualTo("finance");
    }

    @Test
    void issue1282CurrentTaskSnapshotExposesReleaseEligibilityOfRealEngineTasks() {
        // Issue #1282：业务列表只读当前任务快照即可判定释放资格，不需要逐行调用任务详情接口。
        prepareActiveMembers();

        // 平台派单：AUTO_ASSIGN，承办人本人可释放，派单到达时间作为领取时间。
        StartedWorkflow auto = startAutoAssignWorkflow("BIZ-1282-AUTO");
        Task autoTask = taskService.createTaskQuery()
                .processInstanceId(auto.processInstanceId())
                .taskDefinitionKey("auto_review")
                .singleResult();
        assertThat(autoTask).isNotNull();
        switchUser(1001L, "admin");
        WorkflowBusinessApplyCurrentTaskVO dispatched = singleCurrentTask(auto.applyId());
        assertThat(dispatched.getAssigneeName()).isEqualTo("admin");
        assertThat(dispatched.getClaimStatus()).isEqualTo(WorkflowTaskClaimStatus.ASSIGNED);
        assertThat(dispatched.getAssignSource()).isEqualTo(WorkflowTaskAssigneeSource.AUTO_ASSIGN);
        assertThat(dispatched.getUnclaimable()).isTrue();
        assertThat(dispatched.getClaimTime()).isNotNull();

        // 真实释放回候选池后，快照的释放资格与实际状态一起回落，不再残留可释放标记。
        taskRuntimeService.unclaimWithResult(claimOf(autoTask.getId()));
        WorkflowBusinessApplyCurrentTaskVO released = singleCurrentTask(auto.applyId());
        assertThat(released.getAssigneeName()).isNull();
        assertThat(released.getClaimStatus()).isEqualTo(WorkflowTaskClaimStatus.UNCLAIMED);
        assertThat(released.getAssignSource()).isNull();
        assertThat(released.getClaimTime()).isNull();
        assertThat(released.getUnclaimable()).isFalse();

        // 本人认领：SELF_CLAIM，承办人本人可释放，其他人看到同一个 ASSIGNED 任务却不可释放。
        switchUser(1002L, "finance");
        taskRuntimeService.claim(claimOf(autoTask.getId()));
        WorkflowBusinessApplyCurrentTaskVO claimedByFinance = singleCurrentTask(auto.applyId());
        assertThat(claimedByFinance.getClaimStatus()).isEqualTo(WorkflowTaskClaimStatus.ASSIGNED);
        assertThat(claimedByFinance.getAssignSource()).isEqualTo(WorkflowTaskAssigneeSource.SELF_CLAIM);
        assertThat(claimedByFinance.getUnclaimable()).isTrue();
        assertThat(claimedByFinance.getClaimTime()).isNotNull();

        switchUser(1001L, "admin");
        WorkflowBusinessApplyCurrentTaskVO observedByOthers = singleCurrentTask(auto.applyId());
        assertThat(observedByOthers.getClaimStatus()).isEqualTo(WorkflowTaskClaimStatus.ASSIGNED);
        assertThat(observedByOthers.getAssignSource()).isEqualTo(WorkflowTaskAssigneeSource.SELF_CLAIM);
        assertThat(observedByOthers.getUnclaimable()).isFalse();

        // 流程定义直接指定办理人：claimStatus 同样是 ASSIGNED，但不可释放，真实释放按平台码 3663 拒绝。
        StartedWorkflow definitionAssigned = startNodeAffinityWorkflow("BIZ-1282-DEFINITION");
        taskRuntimeService.advanceRuntimeTasks(definitionAssigned.processInstanceId());
        Task firstReview = taskService.createTaskQuery()
                .processInstanceId(definitionAssigned.processInstanceId())
                .taskDefinitionKey("first_review")
                .singleResult();
        switchUser(1002L, "finance");
        taskRuntimeService.claim(claimOf(firstReview.getId()));
        CompleteWorkflowTaskCommand completeFirst = new CompleteWorkflowTaskCommand();
        completeFirst.setTaskId(firstReview.getId());
        completeFirst.setComment("初审通过");
        taskRuntimeService.complete(completeFirst);

        Task secondReview = taskService.createTaskQuery()
                .processInstanceId(definitionAssigned.processInstanceId())
                .taskDefinitionKey("second_review")
                .singleResult();
        assertThat(secondReview.getAssignee()).isEqualTo("finance");
        WorkflowBusinessApplyCurrentTaskVO definitionTask = singleCurrentTask(definitionAssigned.applyId());
        assertThat(definitionTask.getClaimStatus()).isEqualTo(WorkflowTaskClaimStatus.ASSIGNED);
        assertThat(definitionTask.getAssignSource()).isEqualTo(WorkflowTaskAssigneeSource.DEFINITION);
        assertThat(definitionTask.getUnclaimable()).isFalse();
        assertThat(definitionTask.getClaimTime()).isNotNull();

        BizException denied = catchThrowableOfType(
                () -> taskRuntimeService.unclaimWithResult(claimOf(secondReview.getId())), BizException.class);
        assertThat(denied).isNotNull();
        assertThat(denied.getCode()).isEqualTo(WorkflowCode.TASK_RELEASE_FORBIDDEN.getCode());
        assertThat(denied.getMessage()).contains(WorkflowTaskAssigneeSource.DEFINITION.releaseBlockedMessage());
    }

    @Test
    void issue1275RoleNodeAffinityDispatchCanBeReleasedBackToPool() {
        // 复刻 Issue #1275：角色候选池 + 节点亲和（PROCESS_INSTANCE）+ 回退 CLAIM。
        // 第一轮本人认领并办理，退回后平台按亲和派回同一人，承办人把任务释放回候选池。
        prepareRoleMembers();
        StartedWorkflow started = startRoleNodeAffinityReturnWorkflow("BIZ-1275");

        Task firstReview = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("risk_specialist_review")
                .singleResult();
        assertThat(firstReview.getAssignee()).isNull();
        assertThat(taskService.getIdentityLinksForTask(firstReview.getId()))
                .extracting(link -> link.getGroupId() == null ? link.getUserId() : link.getGroupId())
                .contains(WorkflowAssigneeResolver.GROUP_ROLE_PREFIX + "817");

        switchMember(1002L, "finance", 1002L);
        taskRuntimeService.claim(claimOf(firstReview.getId()));
        CompleteWorkflowTaskCommand complete = new CompleteWorkflowTaskCommand();
        complete.setTaskId(firstReview.getId());
        complete.setComment("初审通过");
        taskRuntimeService.complete(complete);

        Task supervisorReview = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("risk_manager_review")
                .singleResult();
        assertThat(supervisorReview.getAssignee()).isEqualTo("finance");

        ReturnWorkflowTaskCommand returnCommand = new ReturnWorkflowTaskCommand();
        returnCommand.setTaskId(supervisorReview.getId());
        returnCommand.setTargetTaskDefinitionKey("risk_specialist_review");
        returnCommand.setComment("退回专员补充材料");
        taskRuntimeService.returnTask(returnCommand);

        // 平台按节点亲和把初审派回上一轮办理人 finance：assignee 有值，但没有领取时间。
        Task redispatched = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("risk_specialist_review")
                .singleResult();
        assertThat(redispatched.getAssignee()).isEqualTo("finance");
        assertThat(historyService.createHistoricTaskInstanceQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("risk_specialist_review")
                .finished()
                .singleResult().getClaimTime()).isNotNull();

        // 升级前这里会被「任务已被认领」和「只能释放通过认领获得的任务」同时拒绝；升级后必须能交回候选池。
        switchMember(1002L, "finance", 1002L);
        WorkflowTaskActionResultVO released = taskRuntimeService.unclaimWithResult(claimOf(redispatched.getId()));
        assertThat(released.getActionResult()).isEqualTo(WorkflowTaskAction.UNCLAIM);

        Task poolTask = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("risk_specialist_review")
                .singleResult();
        assertThat(poolTask.getAssignee()).isNull();
        assertThat(poolTask.getId()).isEqualTo(redispatched.getId());
        assertThat(taskService.getIdentityLinksForTask(poolTask.getId()))
                .extracting(link -> link.getGroupId() == null ? link.getUserId() : link.getGroupId())
                .contains(WorkflowAssigneeResolver.GROUP_ROLE_PREFIX + "817");

        // 释放后流程推进不能把任务重新派回 finance。
        switchUser(1001L, "admin");
        taskRuntimeService.advanceRuntimeTasks(started.processInstanceId());
        assertThat(taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("risk_specialist_review")
                .singleResult()
                .getAssignee()).isNull();

        // 另一名候选专员可以接手。
        switchMember(1004L, "legal", 1004L);
        taskRuntimeService.claim(claimOf(poolTask.getId()));
        assertThat(taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("risk_specialist_review")
                .singleResult()
                .getAssignee()).isEqualTo("legal");
    }

    @Test
    void definitionAdministratorCanReassignOnlyOwnWorkflow() {
        prepareActiveMembers();
        StartedWorkflow started = startFinanceAutoAssignWorkflow("BIZ-DEF-ADMIN");
        runtimeService.setVariable(started.processInstanceId(), "mangoDefinitionAdminUsers", List.of("finance_manager"));
        Task task = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("finance_review")
                .singleResult();
        assertThat(task.getAssignee()).isEqualTo("finance");

        switchMember(1002L, "finance_manager", 1002L);
        assertThat(taskRuntimeService.assigneeOptions(task.getId())).isNotEmpty();
        ReassignWorkflowTaskCommand reassign = new ReassignWorkflowTaskCommand();
        reassign.setTaskId(task.getId());
        reassign.setTargetUserId("admin");
        reassign.setComment("流程管理员改派");
        taskRuntimeService.reassign(reassign);
        assertThat(taskService.createTaskQuery().taskId(task.getId()).singleResult().getAssignee())
                .isEqualTo("admin");

        switchUser(1001L, "admin");
        StartedWorkflow other = startFinanceAutoAssignWorkflow("BIZ-DEF-OTHER");
        Task otherTask = taskService.createTaskQuery()
                .processInstanceId(other.processInstanceId())
                .taskDefinitionKey("finance_review")
                .singleResult();
        switchMember(1002L, "finance_manager", 1002L);
        ReassignWorkflowTaskCommand denied = new ReassignWorkflowTaskCommand();
        denied.setTaskId(otherTask.getId());
        denied.setTargetUserId("admin");
        assertThatThrownBy(() -> taskRuntimeService.reassign(denied))
                .hasMessageContaining("无权改派任务");
        assertThatThrownBy(() -> taskRuntimeService.assigneeOptions(otherTask.getId()))
                .hasMessageContaining("无权查看该任务的可选办理人");
    }

    @Test
    void taskVariablesCannotEscalateDefinitionAdministrator() {
        prepareActiveMembers();
        String config = """
                {"assignmentMode":"AUTO","autoAssignmentStrategy":"ROUND_ROBIN","assigneeType":"SPECIFIED_USER",
                 "assigneeIds":["finance"],"actions":{"complete":{"enabled":true},"save":{"enabled":true},"transfer":{"enabled":true}}}
                """;
        StartedWorkflow started = startCustomAutoWorkflow("BIZ-DEF-ADMIN-TAMPER",
                "admin_tamper_runtime", config, Map.of());
        runtimeService.setVariable(started.processInstanceId(), "mangoDefinitionAdminUsers", List.of("someone_else"));
        Task task = singleTask(started.processInstanceId());

        switchMember(1002L, "finance", 1002L);
        SaveWorkflowTaskDraftCommand draft = new SaveWorkflowTaskDraftCommand();
        draft.setTaskId(task.getId());
        draft.setComment("草稿");
        draft.setVariables(WorkflowJsonRequest.of(Map.of("mangoDefinitionAdminUsers", List.of("finance"))));
        taskRuntimeService.saveDraft(draft);

        ReassignWorkflowTaskCommand reassign = new ReassignWorkflowTaskCommand();
        reassign.setTaskId(task.getId());
        reassign.setTargetUserId("admin");
        assertThatThrownBy(() -> taskRuntimeService.reassign(reassign))
                .hasMessageContaining("无权改派任务");
    }

    @Test
    void platformAdministratorRoleCanReassignTasks() {
        prepareActiveMembers();
        StartedWorkflow started = startFinanceAutoAssignWorkflow("BIZ-ROLE-ADMIN");
        Task task = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("finance_review")
                .singleResult();

        switchMember(1005L, "workflow_operator", 1005L);
        authorizationProvider.setRoles(Set.of("ROLE_ADMIN"));
        ReassignWorkflowTaskCommand reassign = new ReassignWorkflowTaskCommand();
        reassign.setTaskId(task.getId());
        reassign.setTargetUserId("admin");
        taskRuntimeService.reassign(reassign);
        assertThat(taskService.createTaskQuery().taskId(task.getId()).singleResult().getAssignee())
                .isEqualTo("admin");
    }

    @Test
    void administratorRecyclesPlatformDispatchedTaskIntoPool() {
        // 管理员把「已派给他人」的平台派单任务回收进候选池：承办人请假或离职时不能只靠本人释放。
        prepareActiveMembers();
        StartedWorkflow started = startFinanceAutoAssignWorkflow("BIZ-ADMIN-POOL");

        Task dispatched = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("finance_review")
                .singleResult();
        assertThat(dispatched.getAssignee()).isEqualTo("finance");

        switchUser(1001L, "admin");
        ReassignWorkflowTaskCommand poolCommand = new ReassignWorkflowTaskCommand();
        poolCommand.setTaskId(dispatched.getId());
        poolCommand.setPool(Boolean.TRUE);
        poolCommand.setComment("承办人请假，回收进候选池");
        taskRuntimeService.reassign(poolCommand);

        Task recycled = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("finance_review")
                .singleResult();
        assertThat(recycled.getAssignee()).isNull();
        assertThat(recycled.getId()).isEqualTo(dispatched.getId());
        assertThat(taskService.getIdentityLinksForTask(recycled.getId()))
                .extracting(link -> link.getUserId() == null ? link.getGroupId() : link.getUserId())
                .contains("finance");

        Map<String, Object> record = jdbcTemplate.queryForMap("""
                select action, comment, variables_json
                from workflow_task_record
                where task_id = ? and action = 'REASSIGN'
                """, dispatched.getId());
        assertThat(record.get("COMMENT")).isEqualTo("承办人请假，回收进候选池");
        assertThat(String.valueOf(record.get("VARIABLES_JSON")))
                .contains("originalAssignee")
                .contains("mangoReleasedToPool");

        // 来源不可释放的任务，管理员只能改派给具体人，不能回收进池。
        switchUser(1002L, "finance");
        taskRuntimeService.claim(claimOf(recycled.getId()));
        TransferWorkflowTaskCommand transfer = new TransferWorkflowTaskCommand();
        transfer.setTaskId(recycled.getId());
        transfer.setTargetUserId("admin");
        taskRuntimeService.transfer(transfer);

        switchUser(1001L, "admin");
        ReassignWorkflowTaskCommand rejectPool = new ReassignWorkflowTaskCommand();
        rejectPool.setTaskId(recycled.getId());
        rejectPool.setPool(Boolean.TRUE);
        assertThatThrownBy(() -> taskRuntimeService.reassign(rejectPool))
                .hasMessageContaining("当前任务不支持释放")
                .hasMessageContaining("任务由他人转办给你");
        assertThat(taskService.createTaskQuery().taskId(recycled.getId()).singleResult().getAssignee())
                .isEqualTo("admin");
    }

    @Test
    void transferredTaskCannotBeReleasedByItsNewOwner() {
        prepareActiveMembers();
        StartedWorkflow started = startAutoAssignWorkflow("BIZ-TRANSFER-RELEASE");
        Task task = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("auto_review")
                .singleResult();
        assertThat(task.getAssignee()).isEqualTo("admin");

        TransferWorkflowTaskCommand transfer = new TransferWorkflowTaskCommand();
        transfer.setTaskId(task.getId());
        transfer.setTargetUserId("finance");
        transfer.setComment("转给财务");
        taskRuntimeService.transfer(transfer);

        switchUser(1002L, "finance");
        assertThatThrownBy(() -> taskRuntimeService.unclaim(claimOf(task.getId())))
                .hasMessageContaining("当前任务不支持释放")
                .hasMessageContaining("任务由他人转办给你")
                .hasMessageContaining("如需移交请使用转办");
        assertThat(taskService.createTaskQuery().taskId(task.getId()).singleResult().getAssignee())
                .isEqualTo("finance");
    }

    @Test
    void nodeAffinityClaimKeepsTaskPendingWhenConfiguredRoleHasNoMembers() {
        prepareActiveMembers();
        jdbcTemplate.execute("alter table tenant_member add column user_id bigint");
        jdbcTemplate.update("update tenant_member set user_id = id");
        createAuthorizationTables();

        StartedWorkflow started = startEmptyRoleNodeAffinityWorkflow("BIZ-EMPTY-ROLE", "CLAIM");
        taskRuntimeService.advanceRuntimeTasks(started.processInstanceId());

        Task roleTask = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("role_review")
                .singleResult();
        assertThat(roleTask).isNotNull();
        assertThat(roleTask.getAssignee()).isNull();
        assertThat(taskService.getIdentityLinksForTask(roleTask.getId()))
                .extracting(link -> link.getGroupId())
                .contains("ROLE:999");
        assertThat(runtimeService.createProcessInstanceQuery()
                .processInstanceId(started.processInstanceId())
                .count()).isEqualTo(1L);
    }

    @Test
    void nodeAffinityNonClaimFallbackStillFailsWhenCandidatesEmpty() {
        prepareActiveMembers();
        jdbcTemplate.execute("alter table tenant_member add column user_id bigint");
        jdbcTemplate.update("update tenant_member set user_id = id");
        createAuthorizationTables();

        StartedWorkflow started = startEmptyRoleNodeAffinityWorkflow("BIZ-EMPTY-ROLE-FAIL", "ROUND_ROBIN");

        assertThatThrownBy(() -> taskRuntimeService.advanceRuntimeTasks(started.processInstanceId()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining(WorkflowCode.AUTO_ASSIGN_NO_CANDIDATE.getMessage());
    }

    @Test
    void completeWithResultPublishesAdvancedEventAfterCurrentTasksRefresh() {
        StartedWorkflow started = startIssue233Workflow("BIZ-233");

        Task managerTask = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("manager_approve")
                .singleResult();
        assertThat(managerTask).isNotNull();

        CompleteWorkflowTaskCommand command = new CompleteWorkflowTaskCommand();
        command.setTaskId(managerTask.getId());
        command.setComment("同意");
        var result = taskRuntimeService.completeWithResult(command);

        assertThat(result.getEnded()).isFalse();
        assertThat(result.getApplyId()).isEqualTo(started.applyId());
        assertThat(result.getApplyStatus()).isEqualTo(WorkflowApplyStatus.IN_APPROVAL);
        assertThat(result.getCurrentTasks()).singleElement()
                .returns("finance_approve", task -> task.getTaskDefinitionKey())
                .returns("finance", task -> task.getAssigneeName());

        assertThat(currentTaskDefinitionKeys(started.applyId())).containsExactly("finance_approve");

        List<String> eventTypes = eventPublisher.events().stream()
                .map(DomainEvent::getEventType)
                .toList();
        assertThat(eventTypes).contains(WorkflowEventTypes.TASK_COMPLETED, WorkflowEventTypes.TASK_ADVANCED);
        assertThat(eventTypes.indexOf(WorkflowEventTypes.TASK_COMPLETED))
                .isLessThan(eventTypes.indexOf(WorkflowEventTypes.TASK_ADVANCED));

        DomainEvent advancedEvent = eventPublisher.events().stream()
                .filter(event -> WorkflowEventTypes.TASK_ADVANCED.equals(event.getEventType()))
                .findFirst()
                .orElseThrow();
        assertThat(advancedEvent.getPayload())
                .containsEntry("completedTaskDefinitionKey", "manager_approve")
                .containsEntry("ended", false)
                .containsEntry("applyId", started.applyId())
                .containsEntry("currentTaskDefinitionKeys", "finance_approve")
                .containsEntry("currentAssigneeNames", "finance");
        assertThat((List<?>) advancedEvent.getPayload().get("currentTasks")).singleElement()
                .satisfies(currentTask -> assertThat(((Map<?, ?>) currentTask).get("taskDefinitionKey"))
                        .isEqualTo("finance_approve"));
    }

    @Test
    void completeWithResultReturnsAlreadyCompletedForStaleTask() {
        StartedWorkflow started = startIssue233Workflow("BIZ-STALE-TASK");
        Task managerTask = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("manager_approve")
                .singleResult();
        CompleteWorkflowTaskCommand command = new CompleteWorkflowTaskCommand();
        command.setTaskId(managerTask.getId());
        command.setComment("同意");
        taskRuntimeService.completeWithResult(command);

        assertThatThrownBy(() -> taskRuntimeService.completeWithResult(command))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.getCode()).isEqualTo(WorkflowCode.TASK_ALREADY_COMPLETED.getCode()));
    }

    @Test
    void returnTaskMovesRuntimeExecutionBackToFinishedUserTaskAndRefreshesCurrentTasks() {
        StartedWorkflow started = startIssue233Workflow("BIZ-296");
        Task managerTask = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("manager_approve")
                .singleResult();
        CompleteWorkflowTaskCommand completeCommand = new CompleteWorkflowTaskCommand();
        completeCommand.setTaskId(managerTask.getId());
        completeCommand.setComment("提交财务");
        taskRuntimeService.completeWithResult(completeCommand);
        eventPublisher.clear();

        Task financeTask = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("finance_approve")
                .singleResult();
        assertThat(financeTask).isNotNull();
        switchUser(1002L, "finance");
        ReturnWorkflowTaskCommand returnCommand = new ReturnWorkflowTaskCommand();
        returnCommand.setTaskId(financeTask.getId());
        returnCommand.setComment("退回经理补充");
        var result = taskRuntimeService.returnTask(returnCommand);

        assertThat(result.getEnded()).isFalse();
        assertThat(result.getApplyId()).isEqualTo(started.applyId());
        assertThat(result.getCurrentTasks()).singleElement()
                .returns("manager_approve", task -> task.getTaskDefinitionKey())
                .returns("admin", task -> task.getAssigneeName());
        assertThat(currentTaskDefinitionKeys(started.applyId())).containsExactly("manager_approve");
        assertThat(taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("manager_approve")
                .count()).isEqualTo(1);
        assertThat(taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("finance_approve")
                .count()).isZero();

        DomainEvent advancedEvent = eventPublisher.events().stream()
                .filter(event -> WorkflowEventTypes.TASK_ADVANCED.equals(event.getEventType()))
                .findFirst()
                .orElseThrow();
        assertThat(advancedEvent.getPayload())
                .containsEntry("completedTaskDefinitionKey", "finance_approve")
                .containsEntry("ended", false)
                .containsEntry("applyId", started.applyId())
                .containsEntry("currentTaskDefinitionKeys", "manager_approve")
                .containsEntry("currentAssigneeNames", "admin");
    }

    @Test
    void returnTaskAssignsSpecifiedTargetAssigneeToNewRuntimeTask() {
        StartedWorkflow started = startIssue233Workflow("BIZ-1191-ASSIGN");
        Task managerTask = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("manager_approve")
                .singleResult();
        CompleteWorkflowTaskCommand completeCommand = new CompleteWorkflowTaskCommand();
        completeCommand.setTaskId(managerTask.getId());
        completeCommand.setComment("提交财务");
        taskRuntimeService.completeWithResult(completeCommand);

        Task financeTask = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("finance_approve")
                .singleResult();
        switchUser(1002L, "finance");
        when(tenantMemberProvider.getEnabledMember(2001L, 1L)).thenReturn(member(2001L));
        ReturnWorkflowTaskCommand returnCommand = new ReturnWorkflowTaskCommand();
        returnCommand.setTaskId(financeTask.getId());
        returnCommand.setTargetAssigneeUserId("2001");
        returnCommand.setComment("退回原经理");

        var result = taskRuntimeService.returnTask(returnCommand);

        Task returnedTask = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("manager_approve")
                .singleResult();
        assertThat(returnedTask).isNotNull();
        assertThat(returnedTask.getAssignee()).isEqualTo("2001");
        assertThat(result.getCurrentTasks()).singleElement()
                .returns("manager_approve", task -> task.getTaskDefinitionKey())
                .returns("2001", task -> task.getAssigneeName());
        assertThat(currentTaskDefinitionKeys(started.applyId())).containsExactly("manager_approve");
    }

    @Test
    void returnTaskRejectsInvalidTargetAssigneeWithoutMovingRuntimeTask() {
        StartedWorkflow started = startIssue233Workflow("BIZ-1191-INVALID");
        Task managerTask = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("manager_approve")
                .singleResult();
        CompleteWorkflowTaskCommand completeCommand = new CompleteWorkflowTaskCommand();
        completeCommand.setTaskId(managerTask.getId());
        completeCommand.setComment("提交财务");
        taskRuntimeService.completeWithResult(completeCommand);

        Task financeTask = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("finance_approve")
                .singleResult();
        switchUser(1002L, "finance");
        ReturnWorkflowTaskCommand returnCommand = new ReturnWorkflowTaskCommand();
        returnCommand.setTaskId(financeTask.getId());
        returnCommand.setTargetAssigneeUserId("9999");
        returnCommand.setComment("退回原经理");

        assertThatThrownBy(() -> taskRuntimeService.returnTask(returnCommand))
                .isInstanceOf(io.mango.common.exception.BizException.class)
                .hasMessageContaining("退回目标办理人不是当前租户的启用成员");
        assertThat(taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("finance_approve").count()).isEqualTo(1);
        assertThat(taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("manager_approve").count()).isZero();
    }

    @Test
    void nonAssigneeReleasesPlatformDispatchedTaskIntoPool() {
        // Issue #1286：平台只回答「任务能不能释放」与「承办人是谁」，不再校验由谁发起释放。
        prepareActiveMembers();
        StartedWorkflow started = startAutoAssignWorkflow("BIZ-RELEASE-BY-OTHER");
        Task dispatched = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("auto_review")
                .singleResult();
        assertThat(dispatched.getAssignee()).isEqualTo("admin");

        switchUser(1002L, "finance");
        WorkflowBusinessApplyCurrentTaskVO before = singleCurrentTask(started.applyId());
        assertThat(before.getAssigneeName()).isEqualTo("admin");
        assertThat(before.getAssignSource()).isEqualTo(WorkflowTaskAssigneeSource.AUTO_ASSIGN);
        assertThat(before.getUnclaimable()).isFalse();

        WorkflowTaskActionResultVO released = taskRuntimeService
                .unclaimWithResult(claimOf(dispatched.getId()));
        assertThat(released.getActionResult()).isEqualTo(WorkflowTaskAction.UNCLAIM);
        assertThat(taskService.createTaskQuery().taskId(dispatched.getId()).singleResult().getAssignee())
                .isNull();

        Map<String, Object> record = jdbcTemplate.queryForMap("""
                select action, variables_json
                from workflow_task_record
                where task_id = ? and action = 'UNCLAIM'
                """, dispatched.getId());
        assertThat(String.valueOf(record.get("VARIABLES_JSON")))
                .contains("originalAssignee")
                .contains("admin");

        WorkflowBusinessApplyCurrentTaskVO after = singleCurrentTask(started.applyId());
        assertThat(after.getAssigneeName()).isNull();
        assertThat(after.getAssignSource()).isNull();
        assertThat(after.getClaimStatus()).isEqualTo(WorkflowTaskClaimStatus.UNCLAIMED);
    }

    @Test
    void releaseReportsTaskSideReasonWhenSourceBlocksIt() {
        // 释放被拒时给出的不是「你没权限」，而是任务侧事实：转办来源不允许交回候选池。
        prepareActiveMembers();
        StartedWorkflow started = startAutoAssignWorkflow("BIZ-RELEASE-BLOCKED");
        Task task = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("auto_review")
                .singleResult();
        TransferWorkflowTaskCommand transfer = new TransferWorkflowTaskCommand();
        transfer.setTaskId(task.getId());
        transfer.setTargetUserId("finance");
        taskRuntimeService.transfer(transfer);

        switchUser(1001L, "admin");
        assertThatThrownBy(() -> taskRuntimeService.unclaimWithResult(claimOf(task.getId())))
                .hasMessageContaining("当前任务不支持释放")
                .hasMessageContaining("任务由他人转办给你");
        WorkflowBusinessApplyCurrentTaskVO vo = singleCurrentTask(started.applyId());
        assertThat(vo.getAssignSource()).isEqualTo(WorkflowTaskAssigneeSource.TRANSFER);
        assertThat(vo.getUnclaimable()).isFalse();
    }

    @Test
    void releaseOnUnassignedTaskReportsNothingToRelease() {
        prepareActiveMembers();
        StartedWorkflow started = startAutoAssignWorkflow("BIZ-RELEASE-TWICE");
        Task dispatched = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("auto_review")
                .singleResult();

        switchUser(1001L, "admin");
        taskRuntimeService.unclaimWithResult(claimOf(dispatched.getId()));

        switchUser(1002L, "finance");
        assertThatThrownBy(() -> taskRuntimeService.unclaimWithResult(claimOf(dispatched.getId())))
                .hasMessageContaining("任务当前没有承办人，无需释放。");
    }

    @Test
    void autoAssignSkipsLeaveCandidatesAndRestoresWhenTheyReturn() {
        prepareActiveMembers();
        LocalDateTime now = LocalDateTime.now();
        putAttendance(1001L, "LEAVE", now.minusDays(1), null);
        String config = """
                {"assignmentMode":"AUTO","autoAssignmentStrategy":"ROUND_ROBIN","assigneeType":"SPECIFIED_USER",
                 "assigneeIds":["admin","finance"],"actions":{"complete":{"enabled":true}}}
                """;
        StartedWorkflow first = startCustomAutoWorkflow("BIZ-ATT-1", "attendance_round_robin",
                config, Map.of());
        Task firstTask = singleTask(first.processInstanceId());
        assertThat(firstTask.getAssignee()).isEqualTo("finance");

        jdbcTemplate.update("update identity_user_attendance set effective_to = ? where user_id = ?",
                now.minusSeconds(1), 1001L);
        putAttendance(1001L, "ON_DUTY", now.minusDays(2), null);
        StartedWorkflow second = startCustomAutoWorkflow("BIZ-ATT-2", "attendance_round_robin",
                config, Map.of());
        Task secondTask = singleTask(second.processInstanceId());
        assertThat(secondTask.getAssignee()).isEqualTo("admin");
    }

    @Test
    void attendanceOutsideEffectiveWindowDoesNotFilterCandidate() {
        prepareActiveMembers();
        LocalDateTime now = LocalDateTime.now();
        putAttendance(1001L, "LEAVE", now.minusDays(2), now.minusHours(1));
        String config = """
                {"assignmentMode":"AUTO","autoAssignmentStrategy":"ROUND_ROBIN","assigneeType":"SPECIFIED_USER",
                 "assigneeIds":["admin","finance"],"actions":{"complete":{"enabled":true}}}
                """;
        StartedWorkflow started = startCustomAutoWorkflow("BIZ-ATT-WINDOW", "attendance_window", config, Map.of());
        assertThat(singleTask(started.processInstanceId()).getAssignee()).isEqualTo("admin");
    }

    @Test
    void attendanceFilterCanBeDisabledPerNode() {
        prepareActiveMembers();
        putAttendance(1001L, "LEAVE", LocalDateTime.now().minusDays(1), null);
        String config = """
                {"assignmentMode":"AUTO","autoAssignmentStrategy":"ROUND_ROBIN","assigneeType":"SPECIFIED_USER",
                 "assigneeIds":["admin","finance"],"attendanceFilterEnabled":false,
                 "actions":{"complete":{"enabled":true}}}
                """;
        StartedWorkflow started = startCustomAutoWorkflow("BIZ-ATT-DISABLED", "attendance_disabled", config, Map.of());
        assertThat(singleTask(started.processInstanceId()).getAssignee()).isEqualTo("admin");
    }

    @Test
    void autoAssignPoolStrategyKeepsTaskClaimableAndProcessAlive() {
        prepareRoleMembers();
        LocalDateTime now = LocalDateTime.now();
        putAttendance(1002L, "LEAVE", now.minusDays(1), null);
        putAttendance(1003L, "LEAVE", now.minusDays(1), null);
        putAttendance(1004L, "LEAVE", now.minusDays(1), null);
        String config = """
                {"assignmentMode":"AUTO","autoAssignmentStrategy":"ROUND_ROBIN","assigneeType":"SPECIFIED_ROLE",
                 "roleIds":["817"],"emptyAssigneeStrategy":"FALLBACK_TO_CLAIM",
                 "actions":{"complete":{"enabled":true}}}
                """;
        StartedWorkflow started = startCustomAutoWorkflow("BIZ-POOL-1", "attendance_pool", config, Map.of());
        Task task = singleTask(started.processInstanceId());
        assertThat(task.getAssignee()).isNull();
        assertThat(taskService.getIdentityLinksForTask(task.getId()))
                .extracting(IdentityLink::getGroupId)
                .contains("ROLE:817");
        assertThat(runtimeService.createProcessInstanceQuery()
                .processInstanceId(started.processInstanceId()).count()).isEqualTo(1L);

        jdbcTemplate.update("update identity_user_attendance set effective_to = ? where user_id = ?",
                now.minusSeconds(1), 1002L);
        putAttendance(1002L, "ON_DUTY", now.minusDays(2), null);
        switchMember(1002L, "finance", 1002L);
        taskRuntimeService.claim(claimOf(task.getId()));
        assertThat(taskService.createTaskQuery().taskId(task.getId()).singleResult().getAssignee())
                .isEqualTo("finance");

        putAttendance(1002L, "LEAVE", now.minusHours(1), null);
        String aliasConfig = config.replace("FALLBACK_TO_CLAIM", "TO_POOL");
        StartedWorkflow alias = startCustomAutoWorkflow("BIZ-POOL-2", "attendance_pool_alias",
                aliasConfig, Map.of());
        assertThat(singleTask(alias.processInstanceId()).getAssignee()).isNull();
    }

    @Test
    void runtimeSystemConfigSwitchControlsAutoVsClaimAndOnlyAffectsNewTasks() {
        prepareActiveMembers();
        String key = "risk.initial.auto.dispatch";
        String config = """
                {"assignmentMode":"AUTO","autoAssignmentStrategy":"ROUND_ROBIN","assigneeType":"SPECIFIED_USER",
                 "assigneeIds":["admin","finance"],"assignmentModeSwitchType":"SYSTEM_CONFIG",
                 "assignmentModeSwitchKey":"risk.initial.auto.dispatch",
                 "actions":{"complete":{"enabled":true}}}
                """;
        systemConfigProvider.put(key, "false");
        StartedWorkflow pooled = startCustomAutoWorkflow("BIZ-SW-SYS-FALSE", "attendance_switch_system", config, Map.of());
        Task pooledTask = singleTask(pooled.processInstanceId());
        assertThat(pooledTask.getAssignee()).isNull();
        assertThat(taskService.getIdentityLinksForTask(pooledTask.getId()))
                .extracting(link -> link.getUserId() == null ? link.getGroupId() : link.getUserId())
                .contains("admin", "finance");

        systemConfigProvider.put(key, "true");
        assertThat(taskService.createTaskQuery().taskId(pooledTask.getId()).singleResult().getAssignee()).isNull();
        StartedWorkflow auto = startCustomAutoWorkflow("BIZ-SW-SYS-TRUE", "attendance_switch_system", config, Map.of());
        assertThat(singleTask(auto.processInstanceId()).getAssignee()).isEqualTo("admin");

        systemConfigProvider.put(key, "invalid");
        StartedWorkflow invalidFallback = startCustomAutoWorkflow("BIZ-SW-SYS-INVALID", "attendance_switch_system",
                config, Map.of());
        // 非法值回退节点静态默认 AUTO。
        assertThat(singleTask(invalidFallback.processInstanceId()).getAssignee()).isNotNull();

        systemConfigProvider.remove(key);
        StartedWorkflow missingFallback = startCustomAutoWorkflow("BIZ-SW-SYS-MISSING", "attendance_switch_system",
                config, Map.of());
        assertThat(singleTask(missingFallback.processInstanceId()).getAssignee()).isNotNull();
    }

    @Test
    void runtimeProcessVariableSwitchControlsClaimAndAutoWithStaticFallback() {
        prepareActiveMembers();
        String config = """
                {"assignmentMode":"CLAIM","autoAssignmentStrategy":"ROUND_ROBIN","assigneeType":"SPECIFIED_USER",
                 "assigneeIds":["admin","finance"],"assignmentModeSwitchType":"PROCESS_VARIABLE",
                 "assignmentModeSwitchKey":"autoDispatch","actions":{"complete":{"enabled":true}}}
                """;
        StartedWorkflow off = startCustomAutoWorkflow("BIZ-SW-VAR-OFF", "attendance_switch_variable",
                config, Map.of("autoDispatch", false));
        assertThat(singleTask(off.processInstanceId()).getAssignee()).isNull();
        StartedWorkflow on = startCustomAutoWorkflow("BIZ-SW-VAR-ON", "attendance_switch_variable",
                config, Map.of("autoDispatch", true));
        assertThat(singleTask(on.processInstanceId()).getAssignee()).isEqualTo("admin");
        StartedWorkflow missing = startCustomAutoWorkflow("BIZ-SW-VAR-MISSING", "attendance_switch_variable",
                config, Map.of());
        assertThat(singleTask(missing.processInstanceId()).getAssignee()).isNull();
        StartedWorkflow invalid = startCustomAutoWorkflow("BIZ-SW-VAR-INVALID", "attendance_switch_variable",
                config, Map.of("autoDispatch", "unknown-value"));
        assertThat(singleTask(invalid.processInstanceId()).getAssignee()).isNull();
    }

    @Test
    void nodeAffinitySkipsLeaveHistoricalHandlerWhenTaskReturned() {
        prepareActiveMembers();
        StartedWorkflow started = startNodeAffinityWorkflow("BIZ-AFF-LEAVE");
        taskRuntimeService.advanceRuntimeTasks(started.processInstanceId());
        Task first = taskService.createTaskQuery().processInstanceId(started.processInstanceId())
                .taskDefinitionKey("first_review").singleResult();
        switchUser(1001L, "admin");
        taskRuntimeService.claim(claimOf(first.getId()));
        CompleteWorkflowTaskCommand completeFirst = new CompleteWorkflowTaskCommand();
        completeFirst.setTaskId(first.getId());
        completeFirst.setComment("初审通过");
        taskRuntimeService.complete(completeFirst);

        Task second = taskService.createTaskQuery().processInstanceId(started.processInstanceId())
                .taskDefinitionKey("second_review").singleResult();
        putAttendance(1001L, "LEAVE", LocalDateTime.now().minusDays(1), null);

        switchUser(1002L, "finance");
        ReturnWorkflowTaskCommand returnCommand = new ReturnWorkflowTaskCommand();
        returnCommand.setTaskId(second.getId());
        returnCommand.setTargetTaskDefinitionKey("first_review");
        returnCommand.setComment("退回初审");
        taskRuntimeService.returnTask(returnCommand);

        Task returned = taskService.createTaskQuery().processInstanceId(started.processInstanceId())
                .taskDefinitionKey("first_review").singleResult();
        assertThat(returned).isNotNull();
        assertThat(returned.getAssignee()).isNull();
    }


    @Test
    void nodeAffinityHitDoesNotAdvanceRoundRobinCursorAndFallbackContinuesFromLastPoll() {
        prepareRoleMembers();
        repositoryService.createDeployment()
                .name("affinity-round-robin-runtime")
                .addString("affinity-round-robin.bpmn20.xml", cycleAffinityBpmn())
                .deploy();

        StartedWorkflow first = startDeployedWorkflow("cycle_affinity_runtime", "SCOPED_AFFINITY",
                "BIZ-CYCLE-1", "AFF-CYCLE-1");
        assertThat(singleCycleTask(first.processInstanceId()).getAssignee()).isEqualTo("finance");
        assertThat(roundRobinCursor()).isEqualTo(1002L);

        jdbcTemplate.update("""
                insert into workflow_business_apply
                    (id, tenant_id, apply_code, business_type, business_key, affinity_key, apply_title,
                     process_instance_id, created_at, created_time)
                values (?, 1, ?, 'SCOPED_AFFINITY', ?, ?, '历史亲和实例', ?, current_timestamp, current_timestamp)
                """, 990001L, "APPLY-990001", "BIZ-CYCLE-HISTORY", "AFF-CYCLE-1", "proc-cycle-history");
        insertCompleteRecord(990002L, "proc-cycle-history", "cycle_review", 1004L);

        StartedWorkflow hit = startDeployedWorkflow("cycle_affinity_runtime", "SCOPED_AFFINITY",
                "BIZ-CYCLE-2", "AFF-CYCLE-1");
        assertThat(singleCycleTask(hit.processInstanceId()).getAssignee()).isEqualTo("legal");
        assertThat(roundRobinCursor()).isEqualTo(1002L);

        StartedWorkflow fallback = startDeployedWorkflow("cycle_affinity_runtime", "SCOPED_AFFINITY",
                "BIZ-CYCLE-3", "AFF-CYCLE-2");
        assertThat(singleCycleTask(fallback.processInstanceId()).getAssignee()).isEqualTo("safety");
        assertThat(roundRobinCursor()).isEqualTo(1003L);
    }

    @Test
    void totalTasksSelectsLowestCompletedTaskWorkloadAndAppliesTieRules() {
        prepareActiveMembers();
        Task task = mockTask("pi-total", "review");
        WorkflowApprovalNodeConfig config = totalTasksConfig(WorkflowWorkloadScope.ALL,
                WorkflowWorkloadDefinition.COMPLETED_TASK, null, null, WorkflowWorkloadTieBreaker.ROUND_ROBIN);
        insertCompleteRecord(1L, "pi-1", "review", 1002L);
        insertCompleteRecord(2L, "pi-2", "review", 1002L);
        insertCompleteRecord(3L, "pi-1", "review", 1003L);
        insertCompleteRecord(4L, "pi-2", "review", 1004L);
        insertCompleteRecord(5L, "pi-1", "review", 1001L);
        insertCompleteRecord(6L, "pi-2", "review", 1001L);

        WorkflowAutoAssignmentSelector.Decision roundRobin = selector.decide(
                task, List.of(1001L, 1002L, 1003L, 1004L), 1003L, config);
        assertThat(roundRobin.userId()).isEqualTo(1004L);
        assertThat(roundRobin.advanceRoundRobinCursor()).isTrue();

        config.setWorkloadTieBreaker(WorkflowWorkloadTieBreaker.RANDOM);
        WorkflowAutoAssignmentSelector.Decision random = selector.decide(
                task, List.of(1001L, 1002L, 1003L, 1004L), 1003L, config);
        assertThat(random.userId()).isIn(1003L, 1004L);
        assertThat(random.advanceRoundRobinCursor()).isFalse();
    }

    @Test
    void totalTasksHonorsNodeAndProcessDefinitionWorkloadScopes() {
        prepareActiveMembers();
        Task task = mockTask("pi-node", "review");
        insertFormInstance("pi-node", "DEF_TARGET");
        insertCompleteRecord(11L, "pi-node", "review", 1002L);
        insertCompleteRecord(12L, "pi-node", "review", 1002L);
        insertCompleteRecord(13L, "pi-node", "review", 1002L);
        insertCompleteRecord(14L, "pi-node", "other_node", 1003L);
        insertCompleteRecord(15L, "pi-node", "review", 1003L);
        insertCompleteRecord(16L, "pi-node", "review", 1004L);
        insertCompleteRecord(17L, "pi-node", "review", 1004L);

        WorkflowApprovalNodeConfig nodeConfig = totalTasksConfig(WorkflowWorkloadScope.NODE,
                WorkflowWorkloadDefinition.COMPLETED_TASK, null, "review",
                WorkflowWorkloadTieBreaker.ROUND_ROBIN);
        WorkflowAutoAssignmentSelector.Decision nodeDecision = selector.decide(
                task, List.of(1002L, 1003L, 1004L), 1002L, nodeConfig);
        assertThat(nodeDecision.userId()).isEqualTo(1003L);

        insertFormInstance("proc-def-a1", "DEF_TARGET");
        insertFormInstance("proc-def-a2", "DEF_TARGET");
        insertFormInstance("proc-def-b1", "DEF_OTHER");
        insertParticipant(21L, "proc-def-a1", 1002L);
        insertParticipant(22L, "proc-def-a2", 1002L);
        insertParticipant(23L, "proc-def-b1", 1003L);
        insertParticipant(24L, "proc-def-a1", 1004L);
        insertParticipant(25L, "proc-def-a2", 1002L);
        WorkflowApprovalNodeConfig processConfig = totalTasksConfig(WorkflowWorkloadScope.PROCESS_DEFINITION,
                WorkflowWorkloadDefinition.COMPLETED_PROCESS, "DEF_TARGET", null,
                WorkflowWorkloadTieBreaker.ROUND_ROBIN);
        WorkflowAutoAssignmentSelector.Decision processDecision = selector.decide(
                task, List.of(1002L, 1003L, 1004L), 1002L, processConfig);
        assertThat(processDecision.userId()).isEqualTo(1003L);
    }

    @Test
    void leastTasksUsesBatchActiveCountsWithUsernamesAndDoesNotAlwaysPickSmallestUserId() {
        prepareActiveMembers();
        jdbcTemplate.update("insert into identity_user (id, tenant_id, username) values (?, ?, ?)",
                1002L, "1", "finance");
        jdbcTemplate.update("insert into identity_user (id, tenant_id, username) values (?, ?, ?)",
                1003L, "1", "safety");
        jdbcTemplate.update("insert into identity_user (id, tenant_id, username) values (?, ?, ?)",
                1004L, "1", "legal");
        deployLeastTaskWorkflow();
        startLeastTaskInstance("LEAST-1", "finance");
        startLeastTaskInstance("LEAST-2", "safety");
        startLeastTaskInstance("LEAST-3", "safety");
        startLeastTaskInstance("LEAST-4", "legal");
        startLeastTaskInstance("LEAST-5", "legal");

        WorkflowApprovalNodeConfig config = new WorkflowApprovalNodeConfig();
        config.setAutoAssignmentStrategy("LEAST_TASKS");
        config.setWorkloadTieBreaker(WorkflowWorkloadTieBreaker.ROUND_ROBIN);
        Task task = mockTask("pi-active", "review");
        WorkflowAutoAssignmentSelector.Decision decision = selector.decide(
                task, List.of(1002L, 1003L, 1004L), 1002L, config);
        assertThat(decision.userId()).isEqualTo(1002L);
        assertThat(decision.advanceRoundRobinCursor()).isFalse();

        startLeastTaskInstance("LEAST-6", "finance");
        WorkflowAutoAssignmentSelector.Decision tied = selector.decide(
                task, List.of(1002L, 1003L, 1004L), 1002L, config);
        assertThat(tied.userId()).isEqualTo(1003L);
        assertThat(tied.advanceRoundRobinCursor()).isTrue();
    }

    @Test
    void customAssignmentStrategyReceivesContextAndFallsBackOnInvalidOrFailedSelection() {
        prepareActiveMembers();
        String customConfig = """
                {
                  "assignmentMode": "AUTO",
                  "autoAssignmentStrategy": "CUSTOM_PICK",
                  "assigneeType": "SPECIFIED_USER",
                  "assigneeIds": ["admin", "finance"],
                  "extension": {"segment": "A"},
                  "actions": {"complete": {"enabled": true}}
                }
                """;
        customStrategyProvider.selected = 1002L;
        StartedWorkflow picked = startCustomAutoWorkflow("BIZ-CUSTOM-1", "custom_spi_runtime",
                customConfig, Map.of("riskScore", 7));
        assertThat(singleTask(picked.processInstanceId()).getAssignee()).isEqualTo("finance");
        WorkflowAutoAssignmentContext context = customStrategyProvider.context;
        assertThat(context.getTenantId()).isEqualTo(1L);
        assertThat(context.getTaskDefinitionKey()).isEqualTo("auto_review");
        assertThat(context.getProcessDefinitionKey()).isEqualTo("custom_spi_runtime");
        assertThat(context.getBusinessKey()).isEqualTo("BIZ-CUSTOM-1");
        assertThat(context.getStrategyCode()).isEqualTo("CUSTOM_PICK");
        assertThat(context.getCandidates()).containsExactly(1001L, 1002L);
        assertThat(context.getVariables()).containsEntry("riskScore", 7);
        assertThat(context.getExtension()).containsEntry("segment", "A");

        customStrategyProvider.selected = 999L;
        StartedWorkflow invalid = startCustomAutoWorkflow("BIZ-CUSTOM-2", "custom_spi_invalid",
                customConfig, Map.of());
        assertThat(singleTask(invalid.processInstanceId()).getAssignee()).isEqualTo("admin");

        customStrategyProvider.fail = true;
        StartedWorkflow failed = startCustomAutoWorkflow("BIZ-CUSTOM-3", "custom_spi_failed",
                customConfig, Map.of());
        assertThat(singleTask(failed.processInstanceId()).getAssignee()).isEqualTo("admin");

        customStrategyProvider.fail = false;
        String unknownConfig = customConfig.replace("CUSTOM_PICK", "UNKNOWN_STRATEGY");
        StartedWorkflow unknown = startCustomAutoWorkflow("BIZ-CUSTOM-4", "custom_spi_unknown",
                unknownConfig, Map.of());
        assertThat(singleTask(unknown.processInstanceId()).getAssignee()).isEqualTo("admin");
    }

    private WorkflowApprovalNodeConfig totalTasksConfig(WorkflowWorkloadScope scope,
                                                         WorkflowWorkloadDefinition definition,
                                                         String processDefinitionKey,
                                                         String nodeKey,
                                                         WorkflowWorkloadTieBreaker tieBreaker) {
        WorkflowApprovalNodeConfig config = new WorkflowApprovalNodeConfig();
        config.setAutoAssignmentStrategy("TOTAL_TASKS");
        config.setWorkloadScope(scope);
        config.setWorkloadDefinition(definition);
        config.setWorkloadProcessDefinitionKey(processDefinitionKey);
        config.setWorkloadNodeKey(nodeKey);
        config.setWorkloadTieBreaker(tieBreaker);
        return config;
    }

    private Task mockTask(String processInstanceId, String taskDefinitionKey) {
        Task task = mock(Task.class);
        when(task.getProcessInstanceId()).thenReturn(processInstanceId);
        when(task.getTaskDefinitionKey()).thenReturn(taskDefinitionKey);
        when(task.getProcessDefinitionId()).thenReturn("pd-test");
        when(task.getId()).thenReturn("task-test");
        return task;
    }

    private void insertFormInstance(String processInstanceId, String definitionKey) {
        Long id = jdbcTemplate.queryForObject(
                "select coalesce(max(id), 0) + 1 from workflow_form_instance", Long.class);
        jdbcTemplate.update("""
                insert into workflow_form_instance
                    (id, tenant_id, process_instance_id, definition_key, created_at, updated_at)
                values (?, 1, ?, ?, current_timestamp, current_timestamp)
                """, id, processInstanceId, definitionKey);
    }

    private void insertCompleteRecord(long id, String processInstanceId, String taskDefinitionKey,
                                      long operatorId) {
        jdbcTemplate.update("""
                insert into workflow_task_record
                    (id, tenant_id, process_instance_id, task_definition_key, action, action_name,
                     operator_id, created_time)
                values (?, 1, ?, ?, 'COMPLETE', '审批完成', ?, current_timestamp)
                """, id, processInstanceId, taskDefinitionKey, operatorId);
    }

    private void insertParticipant(long id, String processInstanceId, long userId) {
        jdbcTemplate.update("""
                insert into workflow_process_participant
                    (id, tenant_id, process_instance_id, user_id, participant_type, active,
                     last_participated_at)
                values (?, 1, ?, ?, 'COMPLETED_HANDLER', true, current_timestamp)
                """, id, processInstanceId, userId);
    }

    private void deployLeastTaskWorkflow() {
        String bpmn = """
                <?xml version="1.0" encoding="UTF-8"?>
                <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                             xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                             xmlns:flowable="http://flowable.org/bpmn"
                             targetNamespace="http://mango.io/workflow/test">
                  <process id="least_task_runtime" name="Least Task Runtime" isExecutable="true">
                    <startEvent id="start"/>
                    <sequenceFlow id="flow_start_least" sourceRef="start" targetRef="least_review"/>
                    <userTask id="least_review" name="在办任务" flowable:assignee="${assignee}"/>
                    <sequenceFlow id="flow_least_end" sourceRef="least_review" targetRef="end"/>
                    <endEvent id="end"/>
                  </process>
                </definitions>
                """;
        repositoryService.createDeployment()
                .name("least-task-runtime")
                .addString("least-task-runtime.bpmn20.xml", bpmn)
                .deploy();
    }

    private void startLeastTaskInstance(String businessKey, String assignee) {
        ProcessInstance instance = runtimeService.startProcessInstanceByKey(
                "least_task_runtime", businessKey, Map.of("assignee", assignee));
        insertFormInstance(instance.getProcessInstanceId(), "least_task_runtime");
    }

    private StartedWorkflow startDeployedWorkflow(String processKey, String businessType,
                                                  String businessKey, String affinityKey) {
        ProcessDefinition processDefinition = repositoryService.createProcessDefinitionQuery()
                .processDefinitionKey(processKey).latestVersion().singleResult();
        CreateWorkflowBusinessApplyCommand applyCommand = new CreateWorkflowBusinessApplyCommand();
        applyCommand.setBusinessType(businessType);
        applyCommand.setBusinessKey(businessKey);
        applyCommand.setAffinityKey(affinityKey);
        applyCommand.setApplyTitle("自动派单回归集成测试");
        applyCommand.setProcessDefinitionKey(processKey);
        Long applyId = businessApplyService.create(applyCommand).getId();
        ProcessInstance instance = runtimeService.startProcessInstanceByKey(processKey, businessKey, Map.of(
                "businessType", businessType,
                "businessKey", businessKey,
                "applyId", String.valueOf(applyId),
                "mangoInitiator", "finance"));
        businessApplyService.markProcessStarted(new WorkflowProcessStartedContext(
                applyId, 1276L, processKey, processDefinition.getId(), processDefinition.getName(),
                instance.getProcessInstanceId()));
        taskRuntimeService.advanceRuntimeTasks(instance.getProcessInstanceId());
        return new StartedWorkflow(applyId, instance.getProcessInstanceId());
    }

    private Task singleCycleTask(String processInstanceId) {
        return taskService.createTaskQuery().processInstanceId(processInstanceId)
                .taskDefinitionKey("cycle_review").singleResult();
    }

    private Long roundRobinCursor() {
        List<Long> values = jdbcTemplate.query(
                "select last_assigned_user_id from workflow_auto_assignment_state where task_definition_key = 'cycle_review'",
                (resultSet, rowNum) -> (Long) resultSet.getObject(1));
        return values.isEmpty() ? null : values.get(0);
    }

    private String cycleAffinityBpmn() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                             xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                             xmlns:flowable="http://flowable.org/bpmn"
                             xmlns:mango="http://mango.io/workflow"
                             targetNamespace="http://mango.io/workflow/test">
                  <process id="cycle_affinity_runtime" name="Cycle Affinity Runtime" isExecutable="true">
                    <startEvent id="start"/>
                    <sequenceFlow id="flow_start_cycle" sourceRef="start" targetRef="cycle_review"/>
                    <userTask id="cycle_review" name="风控专员复核">
                      <extensionElements>
                        <mango:mangoApprovalConfig><![CDATA[{"assignmentMode":"AUTO","autoAssignmentStrategy":"NODE_AFFINITY","nodeAffinityFallback":"ROUND_ROBIN","nodeAffinityScope":"AFFINITY_KEY","assigneeType":"SPECIFIED_USER","assigneeIds":["finance","safety","legal"],"actions":{"complete":{"enabled":true}}}]]></mango:mangoApprovalConfig>
                      </extensionElements>
                    </userTask>
                    <sequenceFlow id="flow_cycle_end" sourceRef="cycle_review" targetRef="end"/>
                    <endEvent id="end"/>
                  </process>
                </definitions>
                """;
    }

    private void putAttendance(Long userId, String status, LocalDateTime from, LocalDateTime to) {
        jdbcTemplate.update("""
                insert into identity_user_attendance
                    (id, tenant_id, user_id, attendance_status, effective_from, effective_to, remark)
                values (?, ?, ?, ?, ?, ?, ?)
                """, attendanceId++, 1L, userId, status, from, to, "test");
    }

    private Task singleTask(String processInstanceId) {
        return taskService.createTaskQuery().processInstanceId(processInstanceId)
                .taskDefinitionKey("auto_review").singleResult();
    }

    private StartedWorkflow startCustomAutoWorkflow(String businessKey, String processKey,
                                                    String approvalConfigJson, Map<String, Object> extraVariables) {
        String bpmn = """
                <?xml version="1.0" encoding="UTF-8"?>
                <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                             xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                             xmlns:flowable="http://flowable.org/bpmn"
                             xmlns:mango="http://mango.io/workflow"
                             targetNamespace="http://mango.io/workflow/test">
                  <process id="%s" name="Custom Auto Runtime" isExecutable="true">
                    <startEvent id="start"/>
                    <sequenceFlow id="flow_start_review" sourceRef="start" targetRef="auto_review"/>
                    <userTask id="auto_review" name="初审">
                      <extensionElements>
                        <mango:mangoApprovalConfig><![CDATA[%s]]></mango:mangoApprovalConfig>
                      </extensionElements>
                    </userTask>
                    <sequenceFlow id="flow_review_end" sourceRef="auto_review" targetRef="end"/>
                    <endEvent id="end"/>
                  </process>
                </definitions>
                """.formatted(processKey, approvalConfigJson);
        repositoryService.createDeployment()
                .name(processKey + "-" + businessKey)
                .addString(processKey + ".bpmn20.xml", bpmn)
                .deploy();
        ProcessDefinition processDefinition = repositoryService.createProcessDefinitionQuery()
                .processDefinitionKey(processKey).latestVersion().singleResult();
        CreateWorkflowBusinessApplyCommand applyCommand = new CreateWorkflowBusinessApplyCommand();
        applyCommand.setBusinessType("CUSTOM_AUTO");
        applyCommand.setBusinessKey(businessKey);
        applyCommand.setApplyTitle("自定义派单集成测试");
        applyCommand.setProcessDefinitionKey(processKey);
        Long applyId = businessApplyService.create(applyCommand).getId();
        java.util.Map<String, Object> variables = new java.util.LinkedHashMap<>();
        variables.put("businessType", "CUSTOM_AUTO");
        variables.put("businessKey", businessKey);
        variables.put("applyId", String.valueOf(applyId));
        variables.putAll(extraVariables);
        ProcessInstance instance = runtimeService.startProcessInstanceByKey(processKey, businessKey, variables);
        businessApplyService.markProcessStarted(new WorkflowProcessStartedContext(
                applyId, 1300L, processKey, processDefinition.getId(),
                processDefinition.getName(), instance.getProcessInstanceId()));
        taskRuntimeService.advanceRuntimeTasks(instance.getProcessInstanceId());
        return new StartedWorkflow(applyId, instance.getProcessInstanceId());
    }

    private void prepareActiveMembers() {
        AuthUserVO admin = authUser(1001L, "admin");
        AuthUserVO finance = authUser(1002L, "finance");
        when(authUserProvider.getByUsernameForAuth("admin")).thenReturn(admin);
        when(authUserProvider.getByUsernameForAuth("finance")).thenReturn(finance);
        when(authUserProvider.getByIdForAuth(1001L)).thenReturn(admin);
        when(authUserProvider.getByIdForAuth(1002L)).thenReturn(finance);
        when(tenantMemberProvider.getEnabledMember(1001L, 1L)).thenReturn(member(1001L));
        when(tenantMemberProvider.getEnabledMember(1002L, 1L)).thenReturn(member(1002L));
        jdbcTemplate.execute("drop table if exists tenant_member");
        jdbcTemplate.execute("""
                create table tenant_member (
                    id bigint not null,
                    tenant_id bigint not null,
                    status int not null,
                    left_at timestamp,
                    primary key (id)
                )
                """);
        jdbcTemplate.update("insert into tenant_member (id, tenant_id, status, left_at) values (?, ?, ?, ?)",
                1001L, 1L, 1, null);
        jdbcTemplate.update("insert into tenant_member (id, tenant_id, status, left_at) values (?, ?, ?, ?)",
                1002L, 1L, 1, null);
    }

    private TenantMemberVO member(Long userId) {
        TenantMemberVO member = new TenantMemberVO();
        member.setMemberId(userId);
        member.setTenantId(1L);
        member.setUserId(userId);
        member.setStatus(1);
        return member;
    }

    @Test
    void returnTaskWithExplicitTargetAndClientVariablesMovesRuntimeTask() {
        StartedWorkflow started = startIssue233Workflow("BIZ-1179");
        Task managerTask = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("manager_approve")
                .singleResult();
        CompleteWorkflowTaskCommand completeCommand = new CompleteWorkflowTaskCommand();
        completeCommand.setTaskId(managerTask.getId());
        completeCommand.setComment("提交财务");
        taskRuntimeService.completeWithResult(completeCommand);

        Task financeTask = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("finance_approve")
                .singleResult();
        switchUser(1002L, "finance");
        ReturnWorkflowTaskCommand returnCommand = new ReturnWorkflowTaskCommand();
        returnCommand.setTaskId(financeTask.getId());
        returnCommand.setTargetTaskDefinitionKey("manager_approve");
        returnCommand.setComment("退回");
        returnCommand.setVariables(io.mango.workflow.api.command.WorkflowJsonRequest.of(Map.of(
                "targetTaskDefinitionKey", "manager_approve",
                "decision", "RETURN")));

        var result = taskRuntimeService.returnTask(returnCommand);

        assertThat(result.getActionResult()).isEqualTo(io.mango.workflow.api.enums.WorkflowTaskAction.RETURN);
        assertThat(result.getCurrentTasks()).singleElement()
                .returns("manager_approve", task -> task.getTaskDefinitionKey());
        assertThat(taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("manager_approve")
                .count()).isEqualTo(1);
        assertThat(taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("finance_approve")
                .count()).isZero();
    }

    @Test
    void returnTaskMovesRuntimeTaskOnBusinessRiskReviewDesignerModel() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper()
                .configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        WorkflowDesignerBpmnConverter converter = new WorkflowDesignerBpmnConverter(objectMapper, assigneeResolver);
        String designerJson;
        try (var stream = java.util.Objects.requireNonNull(
                getClass().getResourceAsStream("/workflow/issue-1179-risk-review-designer.json"))) {
            designerJson = new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        String processKey = "WF_GUARANTEE_RISK_REVIEW";
        repositoryService.createDeployment()
                .name("issue-1179-risk-review")
                .addBpmnModel(processKey + ".bpmn20.xml", converter.toModel(designerJson, processKey, "保函风控审核"))
                .deploy();
        ProcessDefinition processDefinition = repositoryService.createProcessDefinitionQuery()
                .processDefinitionKey(processKey).latestVersion().singleResult();

        CreateWorkflowBusinessApplyCommand applyCommand = new CreateWorkflowBusinessApplyCommand();
        applyCommand.setBusinessType("GUARANTEE");
        applyCommand.setBusinessKey("BIZ-1179-RISK");
        applyCommand.setApplyTitle("Issue 1179 业务流程复现");
        applyCommand.setProcessDefinitionKey(processKey);
        Long applyId = businessApplyService.create(applyCommand).getId();
        ProcessInstance instance = runtimeService.startProcessInstanceByKey(processKey, "BIZ-1179-RISK", Map.of(
                "businessType", "GUARANTEE",
                "businessKey", "BIZ-1179-RISK",
                "applyId", String.valueOf(applyId),
                "mangoInitiator", "admin",
                "submitManager", "是",
                "managerReviewRequired", true
        ));
        businessApplyService.markProcessStarted(new WorkflowProcessStartedContext(
                applyId, 1179L, processKey, processDefinition.getId(), processDefinition.getName(),
                instance.getProcessInstanceId()));

        Task specialistTask = taskService.createTaskQuery()
                .processInstanceId(instance.getProcessInstanceId())
                .taskDefinitionKey("risk_specialist_review")
                .singleResult();
        assertThat(specialistTask).isNotNull();
        CompleteWorkflowTaskCommand completeCommand = new CompleteWorkflowTaskCommand();
        completeCommand.setTaskId(specialistTask.getId());
        completeCommand.setComment("初审通过");
        taskRuntimeService.completeWithResult(completeCommand);

        Task supervisorTask = taskService.createTaskQuery()
                .processInstanceId(instance.getProcessInstanceId())
                .taskDefinitionKey("risk_supervisor_review")
                .singleResult();
        assertThat(supervisorTask).isNotNull();
        ReturnWorkflowTaskCommand returnCommand = new ReturnWorkflowTaskCommand();
        returnCommand.setTaskId(supervisorTask.getId());
        returnCommand.setTargetTaskDefinitionKey("risk_specialist_review");
        returnCommand.setComment("退回专员");
        returnCommand.setVariables(WorkflowJsonRequest.of(Map.of(
                "targetTaskDefinitionKey", "risk_specialist_review",
                "decision", "RETURN")));

        var result = taskRuntimeService.returnTask(returnCommand);

        assertThat(result.getActionResult()).isEqualTo(WorkflowTaskAction.RETURN);
        assertThat(result.getCurrentTasks()).singleElement()
                .returns("risk_specialist_review", task -> task.getTaskDefinitionKey());
        assertThat(taskService.createTaskQuery()
                .processInstanceId(instance.getProcessInstanceId())
                .taskDefinitionKey("risk_specialist_review").count()).isEqualTo(1);
        assertThat(taskService.createTaskQuery()
                .processInstanceId(instance.getProcessInstanceId())
                .taskDefinitionKey("risk_supervisor_review").count()).isZero();
        assertThat(currentTaskDefinitionKeys(applyId)).containsExactly("risk_specialist_review");
    }

    @Test
    void nodeAffinityReusesHandlerAcrossInstancesOfSameAffinityKeyAndKeepsProjectsIsolated() {
        prepareActiveMembers();
        StartedWorkflow first = startScopedAffinityWorkflow("BIZ-P1-V1", "PROJECT-P1");
        taskRuntimeService.advanceRuntimeTasks(first.processInstanceId());
        Task firstTask = taskService.createTaskQuery()
                .processInstanceId(first.processInstanceId())
                .taskDefinitionKey("scoped_review")
                .singleResult();
        assertThat(firstTask.getAssignee()).isNull();

        switchUser(1001L, "admin");
        ClaimWorkflowTaskCommand claim = new ClaimWorkflowTaskCommand();
        claim.setTaskId(firstTask.getId());
        taskRuntimeService.claim(claim);
        CompleteWorkflowTaskCommand complete = new CompleteWorkflowTaskCommand();
        complete.setTaskId(firstTask.getId());
        complete.setComment("初审通过");
        taskRuntimeService.complete(complete);

        StartedWorkflow resubmitted = startScopedAffinityWorkflow("BIZ-P1-V2", "PROJECT-P1");
        taskRuntimeService.advanceRuntimeTasks(resubmitted.processInstanceId());
        Task resubmittedTask = taskService.createTaskQuery()
                .processInstanceId(resubmitted.processInstanceId())
                .taskDefinitionKey("scoped_review")
                .singleResult();
        assertThat(resubmittedTask.getAssignee()).isEqualTo("admin");

        StartedWorkflow otherProject = startScopedAffinityWorkflow("BIZ-P2-V1", "PROJECT-P2");
        taskRuntimeService.advanceRuntimeTasks(otherProject.processInstanceId());
        Task otherProjectTask = taskService.createTaskQuery()
                .processInstanceId(otherProject.processInstanceId())
                .taskDefinitionKey("scoped_review")
                .singleResult();
        assertThat(otherProjectTask.getAssignee()).isNull();
    }

    @Test
    void nodeAffinityRejectThenResubmitDispatchesToLatestHandler() {
        // Issue #1556：A 领取后释放、B 领取后驳回，重新提交应派给最近办理人 B，而不是最先接手的 A。
        prepareActiveMembers();
        StartedWorkflow first = startScopedAffinityWorkflow("BIZ-REJECT-V1", "PROJECT-REJECT");
        taskRuntimeService.advanceRuntimeTasks(first.processInstanceId());
        Task firstTask = taskService.createTaskQuery()
                .processInstanceId(first.processInstanceId())
                .taskDefinitionKey("scoped_review")
                .singleResult();
        assertThat(firstTask.getAssignee()).isNull();

        switchUser(1001L, "admin");
        taskRuntimeService.claim(claimOf(firstTask.getId()));
        taskRuntimeService.unclaimWithResult(claimOf(firstTask.getId()));

        switchUser(1002L, "finance");
        taskRuntimeService.claim(claimOf(firstTask.getId()));
        RejectWorkflowTaskCommand reject = new RejectWorkflowTaskCommand();
        reject.setTaskId(firstTask.getId());
        reject.setComment("材料不全，退回重提");
        assertThat(taskRuntimeService.reject(reject)).isTrue();
        assertThat(runtimeService.createProcessInstanceQuery()
                .processInstanceId(first.processInstanceId()).count()).isZero();

        StartedWorkflow resubmitted = startScopedAffinityWorkflow("BIZ-REJECT-V2", "PROJECT-REJECT");
        taskRuntimeService.advanceRuntimeTasks(resubmitted.processInstanceId());
        Task resubmittedTask = taskService.createTaskQuery()
                .processInstanceId(resubmitted.processInstanceId())
                .taskDefinitionKey("scoped_review")
                .singleResult();
        assertThat(resubmittedTask.getAssignee()).isEqualTo("finance");
    }

    @Test
    void nodeAffinityAcrossInstancesPrefersLatestApplyThenLatestHandler() {
        // 跨实例按申请时间分层：先比申请（apply.created_time desc），实例内才比办理时间。
        // 这里故意让较早申请的实例里存在更晚的操作（admin），断言仍取较新申请层里的 finance。
        prepareActiveMembers();
        StartedWorkflow started = startScopedAffinityWorkflow("BIZ-LAYER-V1", "PROJECT-LAYER");
        taskRuntimeService.advanceRuntimeTasks(started.processInstanceId());
        Task task = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("scoped_review")
                .singleResult();

        insertApplyRow(9001L, "pi-layer-old", "BIZ-LAYER-OLD", "2026-01-01 09:00:00");
        insertApplyRow(9002L, "pi-layer-new", "BIZ-LAYER-NEW", "2026-01-01 10:00:00");
        insertTaskRecordRow(9101L, "pi-layer-old", 1001L, "2026-01-01 12:00:00");
        insertTaskRecordRow(9102L, "pi-layer-new", 1002L, "2026-01-01 09:30:00");

        WorkflowAutoAssignmentSelector.Decision decision = selector.decide(task, List.of(1001L, 1002L), null,
                WorkflowAutoAssignmentStrategy.NODE_AFFINITY, WorkflowNodeAffinityFallback.CLAIM,
                WorkflowNodeAffinityScope.AFFINITY_KEY);
        assertThat(decision.userId()).isEqualTo(1002L);
        assertThat(decision.affinityScope()).isEqualTo(WorkflowNodeAffinityScope.AFFINITY_KEY);
    }

    @Test
    void nodeAffinityFallsBackToNextRecentHandlerWhenLatestIsNotCandidate() {
        // Issue #1556 验收补充：最近办理人已不在候选集时，按由近及远逐条回退，而不是直接落到 nodeAffinityFallback。
        prepareActiveMembers();
        StartedWorkflow first = startScopedAffinityWorkflow("BIZ-GONE-V1", "PROJECT-GONE");
        taskRuntimeService.advanceRuntimeTasks(first.processInstanceId());
        Task firstTask = taskService.createTaskQuery()
                .processInstanceId(first.processInstanceId())
                .taskDefinitionKey("scoped_review")
                .singleResult();
        switchUser(1001L, "admin");
        taskRuntimeService.claim(claimOf(firstTask.getId()));
        taskRuntimeService.unclaimWithResult(claimOf(firstTask.getId()));
        switchUser(1002L, "finance");
        taskRuntimeService.claim(claimOf(firstTask.getId()));
        CompleteWorkflowTaskCommand complete = new CompleteWorkflowTaskCommand();
        complete.setTaskId(firstTask.getId());
        complete.setComment("初审通过");
        taskRuntimeService.complete(complete);

        // 新申请把候选人收窄到 admin：最近的 finance 已不在候选集，应回退到次近且仍在候选集的 admin。
        StartedWorkflow narrowed = startScopedAffinityWorkflow("BIZ-GONE-V2", "PROJECT-GONE", "\"admin\"");
        taskRuntimeService.advanceRuntimeTasks(narrowed.processInstanceId());
        Task narrowedTask = taskService.createTaskQuery()
                .processInstanceId(narrowed.processInstanceId())
                .taskDefinitionKey("scoped_review")
                .singleResult();
        assertThat(narrowedTask.getAssignee()).isEqualTo("admin");
    }

    @Test
    void autoAssignRecordAttributesRealAssigneeInsteadOfTriggeringUser() {
        prepareActiveMembers();
        StartedWorkflow first = startScopedAffinityWorkflow("BIZ-1269-V1", "PROJECT-1269");
        taskRuntimeService.advanceRuntimeTasks(first.processInstanceId());
        Task firstTask = taskService.createTaskQuery()
                .processInstanceId(first.processInstanceId())
                .taskDefinitionKey("scoped_review")
                .singleResult();

        switchUser(1002L, "finance");
        ClaimWorkflowTaskCommand claim = new ClaimWorkflowTaskCommand();
        claim.setTaskId(firstTask.getId());
        taskRuntimeService.claim(claim);
        CompleteWorkflowTaskCommand complete = new CompleteWorkflowTaskCommand();
        complete.setTaskId(firstTask.getId());
        complete.setComment("初审通过");
        taskRuntimeService.complete(complete);

        switchUser(1001L, "admin");
        StartedWorkflow resubmitted = startScopedAffinityWorkflow("BIZ-1269-V2", "PROJECT-1269");
        taskRuntimeService.advanceRuntimeTasks(resubmitted.processInstanceId());

        Task resubmittedTask = taskService.createTaskQuery()
                .processInstanceId(resubmitted.processInstanceId())
                .taskDefinitionKey("scoped_review")
                .singleResult();
        assertThat(resubmittedTask.getAssignee()).isEqualTo("finance");

        Map<String, Object> autoAssignRecord = jdbcTemplate.queryForMap("""
                select operator_id, operator_name, variables_json
                from workflow_task_record
                where process_instance_id = ? and action = 'AUTO_ASSIGN'
                """, resubmitted.processInstanceId());
        assertThat(((Number) autoAssignRecord.get("OPERATOR_ID")).longValue()).isEqualTo(1002L);
        assertThat(autoAssignRecord.get("OPERATOR_NAME")).isEqualTo("finance");
        assertThat((String) autoAssignRecord.get("VARIABLES_JSON")).contains("\"assigneeUserId\":1002");

        WorkflowTaskRecordEntity record = taskRecordMapper.selectOne(new LambdaQueryWrapper<WorkflowTaskRecordEntity>()
                .eq(WorkflowTaskRecordEntity::getProcessInstanceId, resubmitted.processInstanceId())
                .eq(WorkflowTaskRecordEntity::getAction, WorkflowTaskAction.AUTO_ASSIGN.name()));
        assertThat(WorkflowTaskRecordConverter.toVo(record, null))
                .returns(1002L, WorkflowTaskRecordVO::getOperatorId)
                .returns("finance", WorkflowTaskRecordVO::getOperatorName)
                .returns("自动派单", WorkflowTaskRecordVO::getActionName);
    }

    /** 切换登录用户并显式设置租户成员，角色候选组按成员 ID 展开。 */
    private void switchMember(Long userId, String principalName, Long memberId) {
        MangoContextHolder.set(MangoContextSnapshot.empty()
                .withSecurity(userId, memberId, "1", principalName, "USER", "ORG", 1001L, "internal-admin"));
    }

    private void switchUser(Long userId, String principalName) {
        MangoContextHolder.set(MangoContextSnapshot.empty()
                .withSecurity(userId, "1", principalName, "USER", "ORG", userId, principalName));
    }

    private StartedWorkflow startEmptyRoleNodeAffinityWorkflow(String businessKey, String fallback) {
        repositoryService.createDeployment()
                .name("empty-role-affinity-runtime")
                .addString("empty-role-affinity.bpmn20.xml", emptyRoleNodeAffinityBpmn(fallback))
                .deploy();
        ProcessDefinition processDefinition = repositoryService.createProcessDefinitionQuery()
                .processDefinitionKey("empty_role_affinity_runtime")
                .latestVersion()
                .singleResult();

        CreateWorkflowBusinessApplyCommand applyCommand = new CreateWorkflowBusinessApplyCommand();
        applyCommand.setBusinessType("NODE_AFFINITY_EMPTY_ROLE");
        applyCommand.setBusinessKey(businessKey);
        applyCommand.setApplyTitle("空候选角色节点亲和集成测试");
        applyCommand.setProcessDefinitionKey("empty_role_affinity_runtime");
        Long applyId = businessApplyService.create(applyCommand).getId();

        ProcessInstance instance = runtimeService.startProcessInstanceByKey(
                "empty_role_affinity_runtime", businessKey, Map.of(
                        "businessType", "NODE_AFFINITY_EMPTY_ROLE",
                        "businessKey", businessKey,
                        "applyId", String.valueOf(applyId),
                        "mangoInitiator", "admin"
                ));
        businessApplyService.markProcessStarted(new WorkflowProcessStartedContext(
                applyId, 1234L, "empty_role_affinity_runtime", processDefinition.getId(),
                processDefinition.getName(), instance.getProcessInstanceId()));
        return new StartedWorkflow(applyId, instance.getProcessInstanceId());
    }

    private String emptyRoleNodeAffinityBpmn(String fallback) {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                             xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                             xmlns:flowable="http://flowable.org/bpmn"
                             xmlns:mango="http://mango.io/workflow"
                             targetNamespace="http://mango.io/workflow/test">
                  <process id="empty_role_affinity_runtime" name="Empty Role Affinity Runtime" isExecutable="true">
                    <startEvent id="start"/>
                    <sequenceFlow id="flow_start_role" sourceRef="start" targetRef="role_review"/>
                    <userTask id="role_review" name="角色审批">
                      <extensionElements>
                        <mango:mangoApprovalConfig><![CDATA[{"assignmentMode":"AUTO","autoAssignmentStrategy":"NODE_AFFINITY","nodeAffinityFallback":"%s","assigneeType":"SPECIFIED_ROLE","roleIds":["999"],"actions":{"complete":{"enabled":true}}}]]></mango:mangoApprovalConfig>
                      </extensionElements>
                    </userTask>
                    <sequenceFlow id="flow_role_end" sourceRef="role_review" targetRef="end"/>
                    <endEvent id="end"/>
                  </process>
                </definitions>
                """.formatted(fallback);
    }

    private StartedWorkflow startNodeAffinityWorkflow(String businessKey) {
        repositoryService.createDeployment()
                .name("node-affinity-runtime")
                .addString("node-affinity.bpmn20.xml", nodeAffinityBpmn())
                .deploy();
        ProcessDefinition processDefinition = repositoryService.createProcessDefinitionQuery()
                .processDefinitionKey("node_affinity_runtime")
                .latestVersion()
                .singleResult();

        CreateWorkflowBusinessApplyCommand applyCommand = new CreateWorkflowBusinessApplyCommand();
        applyCommand.setBusinessType("NODE_AFFINITY");
        applyCommand.setBusinessKey(businessKey);
        applyCommand.setApplyTitle("节点亲和集成测试");
        applyCommand.setProcessDefinitionKey("node_affinity_runtime");
        Long applyId = businessApplyService.create(applyCommand).getId();

        ProcessInstance instance = runtimeService.startProcessInstanceByKey("node_affinity_runtime", businessKey, Map.of(
                "businessType", "NODE_AFFINITY",
                "businessKey", businessKey,
                "applyId", String.valueOf(applyId),
                "mangoInitiator", "admin"
        ));
        businessApplyService.markProcessStarted(new WorkflowProcessStartedContext(
                applyId, 1234L, "node_affinity_runtime", processDefinition.getId(), processDefinition.getName(),
                instance.getProcessInstanceId()));
        return new StartedWorkflow(applyId, instance.getProcessInstanceId());
    }

    private void insertApplyRow(Long id, String processInstanceId, String businessKey, String createdAt) {
        jdbcTemplate.update("""
                insert into workflow_business_apply
                    (id, tenant_id, apply_code, business_type, business_key, affinity_key, apply_title,
                     process_instance_id, created_at)
                values (?, ?, ?, 'SCOPED_AFFINITY', ?, 'PROJECT-LAYER', '跨实例分层用例', ?, ?)
                """, id, MangoContextHolder.tenantId(), "APPLY-" + id, businessKey, processInstanceId, createdAt);
    }

    private void insertTaskRecordRow(Long id, String processInstanceId, Long operatorId, String createdTime) {
        jdbcTemplate.update("""
                insert into workflow_task_record
                    (id, tenant_id, process_instance_id, task_definition_key, action, action_name,
                     operator_id, created_time)
                values (?, ?, ?, 'scoped_review', 'CLAIM', '认领', ?, ?)
                """, id, MangoContextHolder.tenantId(), processInstanceId, operatorId, createdTime);
    }

    private StartedWorkflow startScopedAffinityWorkflow(String businessKey, String affinityKey) {
        return startScopedAffinityWorkflow(businessKey, affinityKey, "\"admin\",\"finance\"");
    }

    private StartedWorkflow startScopedAffinityWorkflow(String businessKey, String affinityKey, String assigneeIds) {
        repositoryService.createDeployment()
                .name("scoped-affinity-runtime")
                .addString("scoped-affinity.bpmn20.xml", scopedAffinityBpmn(assigneeIds))
                .deploy();
        ProcessDefinition processDefinition = repositoryService.createProcessDefinitionQuery()
                .processDefinitionKey("scoped_affinity_runtime")
                .latestVersion()
                .singleResult();

        CreateWorkflowBusinessApplyCommand applyCommand = new CreateWorkflowBusinessApplyCommand();
        applyCommand.setBusinessType("SCOPED_AFFINITY");
        applyCommand.setBusinessKey(businessKey);
        applyCommand.setAffinityKey(affinityKey);
        applyCommand.setApplyTitle("跨实例节点亲和集成测试");
        applyCommand.setProcessDefinitionKey("scoped_affinity_runtime");
        Long applyId = businessApplyService.create(applyCommand).getId();

        ProcessInstance instance = runtimeService.startProcessInstanceByKey("scoped_affinity_runtime", businessKey, Map.of(
                "businessType", "SCOPED_AFFINITY",
                "businessKey", businessKey,
                "applyId", String.valueOf(applyId),
                "mangoInitiator", "admin"
        ));
        businessApplyService.markProcessStarted(new WorkflowProcessStartedContext(
                applyId, 1234L, "scoped_affinity_runtime", processDefinition.getId(), processDefinition.getName(),
                instance.getProcessInstanceId()));
        return new StartedWorkflow(applyId, instance.getProcessInstanceId());
    }

    private String scopedAffinityBpmn(String assigneeIds) {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                             xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                             xmlns:flowable="http://flowable.org/bpmn"
                             xmlns:mango="http://mango.io/workflow"
                             targetNamespace="http://mango.io/workflow/test">
                  <process id="scoped_affinity_runtime" name="Scoped Affinity Runtime" isExecutable="true">
                    <startEvent id="start"/>
                    <sequenceFlow id="flow_start_scoped" sourceRef="start" targetRef="scoped_review"/>
                    <userTask id="scoped_review" name="风控审批">
                      <extensionElements>
                        <mango:mangoApprovalConfig><![CDATA[{"assignmentMode":"AUTO","autoAssignmentStrategy":"NODE_AFFINITY","nodeAffinityFallback":"CLAIM","nodeAffinityScope":"AFFINITY_KEY","assigneeType":"SPECIFIED_USER","assigneeIds":[%s],"actions":{"complete":{"enabled":true}}}]]></mango:mangoApprovalConfig>
                      </extensionElements>
                    </userTask>
                    <sequenceFlow id="flow_scoped_end" sourceRef="scoped_review" targetRef="end"/>
                    <endEvent id="end"/>
                  </process>
                </definitions>
                """.formatted(assigneeIds);
    }

    private String nodeAffinityBpmn() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                             xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                             xmlns:flowable="http://flowable.org/bpmn"
                             xmlns:mango="http://mango.io/workflow"
                             targetNamespace="http://mango.io/workflow/test">
                  <process id="node_affinity_runtime" name="Node Affinity Runtime" isExecutable="true">
                    <startEvent id="start"/>
                    <sequenceFlow id="flow_start_first" sourceRef="start" targetRef="first_review"/>
                    <userTask id="first_review" name="初审">
                      <extensionElements>
                        <mango:mangoApprovalConfig><![CDATA[{"assignmentMode":"AUTO","autoAssignmentStrategy":"NODE_AFFINITY","nodeAffinityFallback":"CLAIM","assigneeType":"SPECIFIED_USER","assigneeIds":["admin","finance"],"actions":{"complete":{"enabled":true},"returnTask":{"enabled":true}}}]]></mango:mangoApprovalConfig>
                      </extensionElements>
                    </userTask>
                    <sequenceFlow id="flow_first_second" sourceRef="first_review" targetRef="second_review"/>
                    <userTask id="second_review" name="复审" flowable:assignee="finance">
                      <extensionElements>
                        <mango:mangoApprovalConfig><![CDATA[{"actions":{"complete":{"enabled":true},"returnTask":{"enabled":true}}}]]></mango:mangoApprovalConfig>
                      </extensionElements>
                    </userTask>
                    <sequenceFlow id="flow_second_end" sourceRef="second_review" targetRef="end"/>
                    <endEvent id="end"/>
                  </process>
                </definitions>
                """;
    }

    private StartedWorkflow startAutoAssignWorkflow(String businessKey) {
        repositoryService.createDeployment()
                .name("auto-assign-release-runtime")
                .addString("auto-assign-release.bpmn20.xml", autoAssignReleaseBpmn())
                .deploy();
        ProcessDefinition processDefinition = repositoryService.createProcessDefinitionQuery()
                .processDefinitionKey("auto_assign_release_runtime")
                .latestVersion()
                .singleResult();
        CreateWorkflowBusinessApplyCommand applyCommand = new CreateWorkflowBusinessApplyCommand();
        applyCommand.setBusinessType("AUTO_ASSIGN_RELEASE");
        applyCommand.setBusinessKey(businessKey);
        applyCommand.setApplyTitle("派单释放集成测试");
        applyCommand.setProcessDefinitionKey(processDefinition.getKey());
        Long applyId = businessApplyService.create(applyCommand).getId();
        ProcessInstance instance = runtimeService.startProcessInstanceByKey(processDefinition.getKey(),
                businessKey, Map.of(
                        "businessType", "AUTO_ASSIGN_RELEASE",
                        "businessKey", businessKey,
                        "applyId", String.valueOf(applyId)));
        businessApplyService.markProcessStarted(new WorkflowProcessStartedContext(
                applyId, 1234L, processDefinition.getKey(), processDefinition.getId(), processDefinition.getName(),
                instance.getProcessInstanceId()));
        taskRuntimeService.advanceRuntimeTasks(instance.getProcessInstanceId());
        return new StartedWorkflow(applyId, instance.getProcessInstanceId());
    }

    private StartedWorkflow startFinanceAutoAssignWorkflow(String businessKey) {
        repositoryService.createDeployment()
                .name("finance-auto-assign-runtime")
                .addString("finance-auto-assign.bpmn20.xml", financeAutoAssignBpmn())
                .deploy();
        ProcessDefinition processDefinition = repositoryService.createProcessDefinitionQuery()
                .processDefinitionKey("finance_auto_assign_runtime")
                .latestVersion()
                .singleResult();
        CreateWorkflowBusinessApplyCommand applyCommand = new CreateWorkflowBusinessApplyCommand();
        applyCommand.setBusinessType("FINANCE_AUTO_ASSIGN");
        applyCommand.setBusinessKey(businessKey);
        applyCommand.setApplyTitle("管理员回收派单任务集成测试");
        applyCommand.setProcessDefinitionKey(processDefinition.getKey());
        Long applyId = businessApplyService.create(applyCommand).getId();
        ProcessInstance instance = runtimeService.startProcessInstanceByKey(processDefinition.getKey(),
                businessKey, Map.of(
                        "businessType", "FINANCE_AUTO_ASSIGN",
                        "businessKey", businessKey,
                        "applyId", String.valueOf(applyId)));
        businessApplyService.markProcessStarted(new WorkflowProcessStartedContext(
                applyId, 1275L, processDefinition.getKey(), processDefinition.getId(),
                processDefinition.getName(), instance.getProcessInstanceId()));
        taskRuntimeService.advanceRuntimeTasks(instance.getProcessInstanceId());
        return new StartedWorkflow(applyId, instance.getProcessInstanceId());
    }

    private String financeAutoAssignBpmn() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                             xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                             xmlns:flowable="http://flowable.org/bpmn"
                             xmlns:mango="http://mango.io/workflow"
                             targetNamespace="http://mango.io/workflow/test">
                  <process id="finance_auto_assign_runtime" name="Finance Auto Assign Runtime" isExecutable="true">
                    <startEvent id="start"/>
                    <sequenceFlow id="flow_start_review" sourceRef="start" targetRef="finance_review"/>
                    <userTask id="finance_review" name="财务复核">
                      <extensionElements>
                        <mango:mangoApprovalConfig><![CDATA[{"assignmentMode":"AUTO","autoAssignmentStrategy":"ROUND_ROBIN","assigneeType":"SPECIFIED_USER","assigneeIds":["finance"],"actions":{"complete":{"enabled":true},"transfer":{"enabled":true}}}]]></mango:mangoApprovalConfig>
                      </extensionElements>
                    </userTask>
                    <sequenceFlow id="flow_review_end" sourceRef="finance_review" targetRef="end"/>
                    <endEvent id="end"/>
                  </process>
                </definitions>
                """;
    }

    private String autoAssignReleaseBpmn() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                             xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                             xmlns:flowable="http://flowable.org/bpmn"
                             xmlns:mango="http://mango.io/workflow"
                             targetNamespace="http://mango.io/workflow/test">
                  <process id="auto_assign_release_runtime" name="Auto Assign Release Runtime" isExecutable="true">
                    <startEvent id="start"/>
                    <sequenceFlow id="flow_start_review" sourceRef="start" targetRef="auto_review"/>
                    <userTask id="auto_review" name="初审">
                      <extensionElements>
                        <mango:mangoApprovalConfig><![CDATA[{"assignmentMode":"AUTO","autoAssignmentStrategy":"ROUND_ROBIN","assigneeType":"SPECIFIED_USER","assigneeIds":["admin","finance"],"actions":{"complete":{"enabled":true},"transfer":{"enabled":true}}}]]></mango:mangoApprovalConfig>
                      </extensionElements>
                    </userTask>
                    <sequenceFlow id="flow_review_end" sourceRef="auto_review" targetRef="end"/>
                    <endEvent id="end"/>
                  </process>
                </definitions>
                """;
    }

    private ClaimWorkflowTaskCommand claimOf(String taskId) {
        ClaimWorkflowTaskCommand command = new ClaimWorkflowTaskCommand();
        command.setTaskId(taskId);
        return command;
    }

    private AuthUserVO authUser(Long userId, String username) {
        AuthUserVO user = new AuthUserVO();
        user.setUserId(userId);
        user.setUsername(username);
        user.setStatus(1);
        return user;
    }

    private StartedWorkflow startIssue233Workflow(String businessKey) {
        repositoryService.createDeployment()
                .name("issue-233-runtime")
                .addString("issue-233.bpmn20.xml", twoStepApprovalBpmn())
                .deploy();
        ProcessDefinition processDefinition = repositoryService.createProcessDefinitionQuery()
                .processDefinitionKey("issue_233_runtime")
                .latestVersion()
                .singleResult();

        CreateWorkflowBusinessApplyCommand applyCommand = new CreateWorkflowBusinessApplyCommand();
        applyCommand.setBusinessType("ISSUE_233");
        applyCommand.setBusinessKey(businessKey);
        applyCommand.setApplyTitle("Issue 233 集成测试");
        applyCommand.setProcessDefinitionKey("issue_233_runtime");
        Long applyId = businessApplyService.create(applyCommand).getId();

        ProcessInstance instance = runtimeService.startProcessInstanceByKey("issue_233_runtime", businessKey, Map.of(
                "businessType", "ISSUE_233",
                "businessKey", businessKey,
                "applyId", String.valueOf(applyId),
                "mangoInitiator", "admin"
        ));
        businessApplyService.markProcessStarted(new WorkflowProcessStartedContext(
                applyId,
                233L,
                "issue_233_runtime",
                processDefinition.getId(),
                processDefinition.getName(),
                instance.getProcessInstanceId()));
        return new StartedWorkflow(applyId, instance.getProcessInstanceId());
    }

    private WorkflowBusinessApplyCurrentTaskVO singleCurrentTask(Long applyId) {
        List<WorkflowBusinessApplyCurrentTaskVO> currentTasks = businessApplyService.detail(applyId).getCurrentTasks();
        assertThat(currentTasks).hasSize(1);
        return currentTasks.getFirst();
    }

    private List<String> currentTaskDefinitionKeys(Long applyId) {
        return jdbcTemplate.queryForList("""
                select task_definition_key
                from workflow_business_apply_current_task
                where apply_id = ?
                order by arrived_at
                """, String.class, applyId);
    }

    private void rebuildWorkflowTables() {
        jdbcTemplate.execute("drop table if exists identity_user");
        jdbcTemplate.execute("""
                create table identity_user (
                    id bigint not null,
                    tenant_id varchar(64) not null,
                    username varchar(100) not null,
                    primary key (id)
                )
                """);
        jdbcTemplate.execute("drop table if exists workflow_process_participant");
        jdbcTemplate.execute("""
                create table workflow_process_participant (
                    id bigint not null,
                    tenant_id bigint not null,
                    process_instance_id varchar(128) not null,
                    user_id bigint,
                    participant_type varchar(32) not null,
                    active boolean not null,
                    last_participated_at timestamp,
                    primary key (id)
                )
                """);
        jdbcTemplate.execute("drop table if exists identity_user_attendance");
        jdbcTemplate.execute("""
                create table identity_user_attendance (
                    id bigint not null,
                    tenant_id bigint not null,
                    user_id bigint not null,
                    attendance_status varchar(32) not null,
                    effective_from timestamp not null,
                    effective_to timestamp,
                    remark varchar(255),
                    primary key (id)
                )
                """);
        jdbcTemplate.execute("drop table if exists workflow_auto_assignment_state");
        jdbcTemplate.execute("drop table if exists workflow_business_apply_attribute");
        jdbcTemplate.execute("drop table if exists workflow_business_apply_current_task");
        jdbcTemplate.execute("drop table if exists workflow_business_apply_status_log");
        jdbcTemplate.execute("drop table if exists workflow_task_record");
        jdbcTemplate.execute("drop table if exists workflow_copied_task");
        jdbcTemplate.execute("drop table if exists workflow_form_instance");
        jdbcTemplate.execute("drop table if exists workflow_business_apply");
        jdbcTemplate.execute("""
                create table workflow_auto_assignment_state (
                    id bigint not null,
                    process_definition_id varchar(128),
                    task_definition_key varchar(128),
                    last_assigned_user_id bigint,
                    tenant_id bigint,
                    org_id bigint,
                    created_by bigint,
                    created_at timestamp,
                    updated_by bigint,
                    updated_at timestamp,
                    primary key (id)
                )
                """);
        jdbcTemplate.execute("""
                create table workflow_business_apply_attribute (
                    id bigint not null,
                    tenant_id bigint,
                    org_id bigint,
                    apply_id bigint,
                    business_type varchar(128),
                    attr_key varchar(64),
                    attr_value varchar(255),
                    created_by bigint,
                    created_at timestamp,
                    updated_by bigint,
                    updated_at timestamp,
                    primary key (id)
                )
                """);
        jdbcTemplate.execute("""
                create table workflow_business_apply (
                    id bigint not null,
                    tenant_id bigint,
                    org_id bigint,
                    apply_code varchar(128),
                    business_type varchar(128),
                    business_key varchar(128),
                    affinity_key varchar(128),
                    apply_title varchar(255),
                    apply_summary varchar(1000),
                    applicant_id bigint,
                    applicant_name varchar(128),
                    applicant_dept_id bigint,
                    applicant_dept_name varchar(128),
                    process_definition_id bigint,
                    process_definition_key varchar(128),
                    engine_process_definition_id varchar(128),
                    process_instance_id varchar(128),
                    process_name varchar(255),
                    apply_status varchar(64),
                    current_task_names varchar(1000),
                    current_task_definition_keys varchar(1000),
                    current_assignee_names varchar(1000),
                    render_mode varchar(64),
                    apply_page_key varchar(128),
                    approve_page_key varchar(128),
                    form_key varchar(128),
                    form_version int,
                    form_json_snapshot text,
                    form_data_snapshot text,
                    snapshot_ref varchar(255),
                    snapshot_digest varchar(128),
                    variables_json text,
                    extension_json text,
                    reapply_from_apply_id bigint,
                    latest_flag boolean,
                    created_by bigint,
                    created_time timestamp,
                    created_at timestamp,
                    updated_by bigint,
                    updated_time timestamp,
                    updated_at timestamp,
                    primary key (id)
                )
                """);
        jdbcTemplate.execute("""
                create table workflow_business_apply_current_task (
                    id bigint not null,
                    tenant_id bigint,
                    org_id bigint,
                    apply_id bigint,
                    business_type varchar(128),
                    business_key varchar(128),
                    process_instance_id varchar(128),
                    task_id varchar(128),
                    task_definition_key varchar(255),
                    task_name varchar(255),
                    assignee_id bigint,
                    assignee_name varchar(128),
                    claim_status varchar(32) not null default 'ASSIGNED',
                    assign_source varchar(64),
                    claim_time timestamp,
                    candidate_users varchar(1000),
                    candidate_groups varchar(1000),
                    arrived_at timestamp,
                    created_by bigint,
                    created_at timestamp,
                    updated_by bigint,
                    updated_at timestamp,
                    primary key (id)
                )
                """);
        jdbcTemplate.execute("""
                create table workflow_business_apply_status_log (
                    id bigint not null,
                    tenant_id bigint,
                    org_id bigint,
                    apply_id bigint,
                    from_status varchar(64),
                    to_status varchar(64),
                    action varchar(64),
                    action_name varchar(128),
                    operator_id bigint,
                    operator_name varchar(128),
                    comment varchar(1000),
                    task_id varchar(128),
                    task_definition_key varchar(255),
                    process_instance_id varchar(128),
                    created_by bigint,
                    created_at timestamp,
                    updated_by bigint,
                    updated_at timestamp,
                    primary key (id)
                )
                """);
        jdbcTemplate.execute("""
                create table workflow_task_record (
                    id bigint not null,
                    tenant_id bigint,
                    org_id bigint,
                    process_instance_id varchar(128),
                    task_id varchar(128),
                    task_name varchar(255),
                    task_definition_key varchar(255),
                    action varchar(64),
                    action_name varchar(128),
                    operator_id bigint,
                    operator_name varchar(128),
                    comment varchar(1000),
                    variables_json text,
                    created_time timestamp,
                    created_by bigint,
                    created_at timestamp,
                    updated_by bigint,
                    updated_at timestamp,
                    primary key (id)
                )
                """);
        jdbcTemplate.execute("""
                create table workflow_form_instance (
                    id bigint not null,
                    tenant_id bigint,
                    org_id bigint,
                    process_instance_id varchar(128),
                    business_key varchar(128),
                    definition_id bigint,
                    definition_key varchar(128),
                    definition_name varchar(255),
                    process_definition_id varchar(128),
                    process_definition_version int,
                    form_code varchar(128),
                    form_json text,
                    variables_json text,
                    status varchar(64),
                    created_by bigint,
                    created_time timestamp,
                    created_at timestamp,
                    updated_by bigint,
                    updated_time timestamp,
                    updated_at timestamp,
                    primary key (id)
                )
                """);
        jdbcTemplate.execute("""
                create table workflow_copied_task (
                    id bigint not null,
                    tenant_id bigint,
                    org_id bigint,
                    process_instance_id varchar(128),
                    process_definition_id varchar(128),
                    process_name varchar(255),
                    process_key varchar(128),
                    business_key varchar(128),
                    node_definition_key varchar(255),
                    node_name varchar(255),
                    copied_user_id varchar(128),
                    copied_user_name varchar(128),
                    message varchar(1000),
                    read_flag boolean,
                    read_time timestamp,
                    created_time timestamp,
                    created_by bigint,
                    created_at timestamp,
                    updated_by bigint,
                    updated_at timestamp,
                    primary key (id)
                )
                """);
    }

    private String twoStepApprovalBpmn() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                             xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                             xmlns:flowable="http://flowable.org/bpmn"
                             xmlns:mango="http://mango.io/workflow"
                             targetNamespace="http://mango.io/workflow/test">
                  <process id="issue_233_runtime" name="Issue 233 Runtime" isExecutable="true">
                    <startEvent id="start"/>
                    <sequenceFlow id="flow_start_manager" sourceRef="start" targetRef="manager_approve"/>
                    <userTask id="manager_approve" name="经理审批" flowable:assignee="admin">
                      <extensionElements>
                        <mango:mangoApprovalConfig><![CDATA[{"actions":{"complete":{"enabled":true}}}]]></mango:mangoApprovalConfig>
                      </extensionElements>
                    </userTask>
                    <sequenceFlow id="flow_manager_finance" sourceRef="manager_approve" targetRef="finance_approve"/>
                    <userTask id="finance_approve" name="财务审批" flowable:assignee="finance">
                      <extensionElements>
                        <mango:mangoApprovalConfig><![CDATA[{"actions":{"complete":{"enabled":true},"returnTask":{"enabled":true,"requireComment":true}}}]]></mango:mangoApprovalConfig>
                      </extensionElements>
                    </userTask>
                    <sequenceFlow id="flow_finance_end" sourceRef="finance_approve" targetRef="end"/>
                    <endEvent id="end"/>
                  </process>
                </definitions>
                """;
    }

    @Test
    void orSignRoleNodeExpandsEachRoleMemberToOwnTask() {
        prepareRoleMembers();
        StartedWorkflow started = startRoleOrSignWorkflow("BIZ-ROLE-OR-SIGN", "817");

        taskRuntimeService.advanceRuntimeTasks(started.processInstanceId());

        List<Task> tasks = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("risk_manager_review")
                .list();
        assertThat(tasks).hasSize(3);
        assertThat(tasks).extracting(Task::getAssignee).containsExactlyInAnyOrder("finance", "safety", "legal");
        assertThat(taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("risk_manager_review")
                .taskUnassigned().count()).isZero();
        assertThat(taskService.getIdentityLinksForTask(tasks.get(0).getId()))
                .extracting(IdentityLink::getGroupId)
                .containsOnlyNulls();

        switchUser(1002L, "finance");
        assertThat(taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("risk_manager_review")
                .taskAssignee("finance").count()).isEqualTo(1);
        switchUser(1004L, "legal");
        assertThat(taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("risk_manager_review")
                .taskAssignee("legal").count()).isEqualTo(1);

        String financeTaskId = tasks.stream()
                .filter(task -> "finance".equals(task.getAssignee()))
                .findFirst()
                .orElseThrow()
                .getId();
        switchUser(1002L, "finance");
        CompleteWorkflowTaskCommand complete = new CompleteWorkflowTaskCommand();
        complete.setTaskId(financeTaskId);
        complete.setComment("风控经理同意");
        var result = taskRuntimeService.completeWithResult(complete);

        assertThat(result.getEnded()).isTrue();
        assertThat(taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("risk_manager_review").count()).isZero();
        List<HistoricTaskInstance> historic = historyService.createHistoricTaskInstanceQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("risk_manager_review")
                .list();
        assertThat(historic).hasSize(3);
        assertThat(historic.stream().filter(task -> !"finance".equals(task.getAssignee())))
                .allMatch(task -> "MI_END".equals(task.getDeleteReason()));
    }

    @Test
    void orSignRoleNodeWithNoMemberFallsBackToEmptyAssigneeStrategy() {
        prepareRoleMembers();
        StartedWorkflow started = startRoleOrSignWorkflow("BIZ-ROLE-OR-SIGN-EMPTY", "999");

        taskRuntimeService.advanceRuntimeTasks(started.processInstanceId());

        List<Task> tasks = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("risk_manager_review")
                .list();
        assertThat(tasks).singleElement()
                .returns("admin", Task::getAssignee);
    }

    @Test
    void disabledRoleIsExcludedFromWorkflowCandidatesAndNodeAffinityDispatch() {
        prepareRoleMembers();
        StartedWorkflow started = startRoleNodeAffinityReturnWorkflow("BIZ-ROLE-DISABLED-AFFINITY");
        taskRuntimeService.advanceRuntimeTasks(started.processInstanceId());

        Task firstReview = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("risk_specialist_review")
                .singleResult();
        switchMember(1002L, "finance", 1002L);
        taskRuntimeService.claim(claimOf(firstReview.getId()));
        CompleteWorkflowTaskCommand complete = new CompleteWorkflowTaskCommand();
        complete.setTaskId(firstReview.getId());
        complete.setComment("初审通过");
        taskRuntimeService.complete(complete);

        Task supervisorReview = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("risk_manager_review")
                .singleResult();
        jdbcTemplate.update("update authorization_role set status = 0 where id = 817");
        assertThat(candidateGroupProvider.memberUserIds("ROLE:817")).isEmpty();

        ReturnWorkflowTaskCommand returnCommand = new ReturnWorkflowTaskCommand();
        returnCommand.setTaskId(supervisorReview.getId());
        returnCommand.setTargetTaskDefinitionKey("risk_specialist_review");
        returnCommand.setComment("退回专员补充材料");
        taskRuntimeService.returnTask(returnCommand);

        Task redispatched = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("risk_specialist_review")
                .singleResult();
        assertThat(redispatched.getAssignee()).isNull();
    }

    @Test
    void roleCandidatesMustMatchCurrentBindingContext() {
        prepareRoleMembers();
        jdbcTemplate.update("update authorization_subject_role set app_code = 'other-app' where role_id = 817");
        assertThat(candidateGroupProvider.memberUserIds("ROLE:817")).isEmpty();

        jdbcTemplate.update("""
                update authorization_subject_role
                set app_code = 'internal-admin', actor_type = 'OTHER'
                where role_id = 817
                """);
        assertThat(candidateGroupProvider.memberUserIds("ROLE:817")).isEmpty();

        jdbcTemplate.update("""
                update authorization_subject_role
                set actor_type = 'USER', party_id = 99
                where role_id = 817
                """);
        assertThat(candidateGroupProvider.memberUserIds("ROLE:817")).isEmpty();
    }

    @Test
    void roleMembershipAndAccountStatusChangesTakeEffectOnNextDispatch() {
        prepareRoleMembers();
        assertThat(candidateGroupProvider.memberUserIds("ROLE:817"))
                .containsExactly(1002L, 1003L, 1004L);

        // 老成员离开角色。
        jdbcTemplate.update("delete from authorization_subject_role where role_id = 817 and subject_id = 1002");
        assertThat(candidateGroupProvider.memberUserIds("ROLE:817"))
                .containsExactly(1003L, 1004L);

        // 账号停用：IdentityUserService 停用账号写的是 tenant_member.status=0。
        jdbcTemplate.update("update tenant_member set status = 0 where id = 1003");
        assertThat(candidateGroupProvider.memberUserIds("ROLE:817"))
                .containsExactly(1004L);

        // 新成员加入角色。
        AuthUserVO newcomer = authUser(1005L, "newcomer");
        when(authUserProvider.getByIdForAuth(1005L)).thenReturn(newcomer);
        when(authUserProvider.getByUsernameForAuth("newcomer")).thenReturn(newcomer);
        when(tenantMemberProvider.getEnabledMember(1005L, 1L)).thenReturn(member(1005L));
        jdbcTemplate.update("insert into tenant_member (id, tenant_id, user_id, status, left_at) values (?, ?, ?, ?, ?)",
                1005L, 1L, 1005L, 1, null);
        jdbcTemplate.update("""
                insert into authorization_subject_role
                    (tenant_id, subject_type, subject_id, role_id, app_code, actor_type, party_type, party_id)
                values (?, ?, ?, ?, ?, ?, ?, ?)
                """, 1L, "TENANT_MEMBER", 1005L, 817L, "internal-admin", "USER", "ORG", 1001L);
        jdbcTemplate.update("delete from authorization_subject_role where role_id = 817 and subject_id = 1004");
        assertThat(candidateGroupProvider.memberUserIds("ROLE:817"))
                .containsExactly(1005L);

        StartedWorkflow started = startRoleOrSignWorkflow("BIZ-ROLE-LIFECYCLE", "817");
        taskRuntimeService.advanceRuntimeTasks(started.processInstanceId());
        Task task = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("risk_manager_review")
                .singleResult();
        assertThat(task.getAssignee()).isEqualTo("newcomer");

        jdbcTemplate.update("update tenant_member set status = 0 where id = 1005");
        assertThat(candidateGroupProvider.memberUserIds("ROLE:817")).isEmpty();
    }

    @Test
    void orSignRoleNodeSupportsAddSignOnExpandedTask() {
        prepareRoleMembers();
        StartedWorkflow started = startRoleOrSignWorkflow("BIZ-ROLE-OR-SIGN-ADD", "817");
        taskRuntimeService.advanceRuntimeTasks(started.processInstanceId());
        String financeTaskId = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("risk_manager_review")
                .taskAssignee("finance")
                .singleResult()
                .getId();

        switchUser(1002L, "finance");
        AddSignWorkflowTaskCommand addSign = new AddSignWorkflowTaskCommand();
        addSign.setTaskId(financeTaskId);
        addSign.setTargetUserIds(List.of("audit"));
        addSign.setComment("补签合规");
        taskRuntimeService.addSign(addSign);

        List<Task> tasks = taskService.createTaskQuery()
                .processInstanceId(started.processInstanceId())
                .taskDefinitionKey("risk_manager_review")
                .list();
        assertThat(tasks).hasSize(4);
        assertThat(tasks).extracting(Task::getAssignee)
                .containsExactlyInAnyOrder("finance", "safety", "legal", "audit");
    }

    private void prepareRoleMembers() {
        AuthUserVO finance = authUser(1002L, "finance");
        AuthUserVO safety = authUser(1003L, "safety");
        AuthUserVO legal = authUser(1004L, "legal");
        when(authUserProvider.getByIdForAuth(1002L)).thenReturn(finance);
        when(authUserProvider.getByIdForAuth(1003L)).thenReturn(safety);
        when(authUserProvider.getByIdForAuth(1004L)).thenReturn(legal);
        when(authUserProvider.getByUsernameForAuth("finance")).thenReturn(finance);
        when(authUserProvider.getByUsernameForAuth("safety")).thenReturn(safety);
        when(authUserProvider.getByUsernameForAuth("legal")).thenReturn(legal);
        for (long memberId = 1002L; memberId <= 1004L; memberId++) {
            when(tenantMemberProvider.getEnabledMember(memberId, 1L)).thenReturn(member(memberId));
        }
        jdbcTemplate.execute("drop table if exists tenant_member");
        jdbcTemplate.execute("""
                create table tenant_member (
                    id bigint not null,
                    tenant_id bigint not null,
                    user_id bigint,
                    status int not null,
                    left_at timestamp,
                    primary key (id)
                )
                """);
        for (long memberId = 1002L; memberId <= 1004L; memberId++) {
            jdbcTemplate.update("insert into tenant_member (id, tenant_id, user_id, status, left_at) values (?, ?, ?, ?, ?)",
                    memberId, 1L, memberId, 1, null);
        }
        createAuthorizationTables();
        jdbcTemplate.update("insert into authorization_role (id, tenant_id, app_code, status) values (?, ?, ?, ?)",
                817L, 1L, "internal-admin", 1);
        for (long memberId = 1002L; memberId <= 1004L; memberId++) {
            jdbcTemplate.update("""
                    insert into authorization_subject_role
                        (tenant_id, subject_type, subject_id, role_id, app_code, actor_type, party_type, party_id)
                    values (?, ?, ?, ?, ?, ?, ?, ?)
                    """, 1L, "TENANT_MEMBER", memberId, 817L, "internal-admin", "USER", "ORG", 1001L);
        }
    }

    private void createAuthorizationTables() {
        jdbcTemplate.execute("drop table if exists authorization_subject_role");
        jdbcTemplate.execute("drop table if exists authorization_role");
        jdbcTemplate.execute("""
                create table authorization_role (
                    id bigint not null,
                    tenant_id bigint not null,
                    app_code varchar(64),
                    status int not null,
                    primary key (id)
                )
                """);
        jdbcTemplate.execute("""
                create table authorization_subject_role (
                    tenant_id bigint not null,
                    subject_type varchar(32),
                    subject_id bigint not null,
                    role_id bigint not null,
                    app_code varchar(64),
                    actor_type varchar(32),
                    party_type varchar(64),
                    party_id bigint
                )
                """);
    }

    private StartedWorkflow startRoleNodeAffinityReturnWorkflow(String businessKey) {
        repositoryService.createDeployment()
                .name("role-node-affinity-return-runtime")
                .addString("role-node-affinity-return.bpmn20.xml", roleNodeAffinityReturnBpmn())
                .deploy();
        ProcessDefinition processDefinition = repositoryService.createProcessDefinitionQuery()
                .processDefinitionKey("role_node_affinity_return_runtime")
                .latestVersion()
                .singleResult();

        CreateWorkflowBusinessApplyCommand applyCommand = new CreateWorkflowBusinessApplyCommand();
        applyCommand.setBusinessType("ROLE_NODE_AFFINITY_RETURN");
        applyCommand.setBusinessKey(businessKey);
        applyCommand.setApplyTitle("角色节点亲和退回释放集成测试");
        applyCommand.setProcessDefinitionKey("role_node_affinity_return_runtime");
        Long applyId = businessApplyService.create(applyCommand).getId();

        ProcessInstance instance = runtimeService.startProcessInstanceByKey("role_node_affinity_return_runtime",
                businessKey, Map.of(
                        "businessType", "ROLE_NODE_AFFINITY_RETURN",
                        "businessKey", businessKey,
                        "applyId", String.valueOf(applyId),
                        "mangoInitiator", "admin"));
        businessApplyService.markProcessStarted(new WorkflowProcessStartedContext(
                applyId, 1275L, "role_node_affinity_return_runtime", processDefinition.getId(),
                processDefinition.getName(), instance.getProcessInstanceId()));
        taskRuntimeService.advanceRuntimeTasks(instance.getProcessInstanceId());
        return new StartedWorkflow(applyId, instance.getProcessInstanceId());
    }

    private String roleNodeAffinityReturnBpmn() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                             xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                             xmlns:flowable="http://flowable.org/bpmn"
                             xmlns:mango="http://mango.io/workflow"
                             targetNamespace="http://mango.io/workflow/test">
                  <process id="role_node_affinity_return_runtime" name="Role Node Affinity Return" isExecutable="true">
                    <startEvent id="start"/>
                    <sequenceFlow id="flow_start_specialist" sourceRef="start" targetRef="risk_specialist_review"/>
                    <userTask id="risk_specialist_review" name="风控专员初审">
                      <extensionElements>
                        <mango:mangoApprovalConfig><![CDATA[{"assigneeType":"SPECIFIED_ROLE","roleIds":["817"],"assignmentMode":"AUTO","autoAssignmentStrategy":"NODE_AFFINITY","nodeAffinityScope":"PROCESS_INSTANCE","nodeAffinityFallback":"CLAIM","actions":{"complete":{"enabled":true},"returnTask":{"enabled":true}}}]]></mango:mangoApprovalConfig>
                      </extensionElements>
                    </userTask>
                    <sequenceFlow id="flow_specialist_manager" sourceRef="risk_specialist_review" targetRef="risk_manager_review"/>
                    <userTask id="risk_manager_review" name="风控经理复核" flowable:assignee="finance">
                      <extensionElements>
                        <mango:mangoApprovalConfig><![CDATA[{"actions":{"complete":{"enabled":true},"returnTask":{"enabled":true}}}]]></mango:mangoApprovalConfig>
                      </extensionElements>
                    </userTask>
                    <sequenceFlow id="flow_manager_end" sourceRef="risk_manager_review" targetRef="end"/>
                    <endEvent id="end"/>
                  </process>
                </definitions>
                """;
    }

    private StartedWorkflow startRoleOrSignWorkflow(String businessKey, String roleId) {
        ObjectMapper objectMapper = new ObjectMapper()
                .configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        WorkflowDesignerBpmnConverter converter = new WorkflowDesignerBpmnConverter(objectMapper, assigneeResolver);
        String designerJson = """
                {
                  "id": "root",
                  "nodeType": "ROOT",
                  "nodeName": "发起",
                  "childNode": {
                    "id": "risk_manager_review",
                    "nodeType": "APPROVAL",
                    "nodeName": "风控经理复核",
                    "properties": {
                      "approvalConfig": {
                        "assigneeType": "SPECIFIED_ROLE",
                        "roleIds": ["%s"],
                        "approvalMode": "OR_SIGN",
                        "actions": {"complete": {"enabled": true}, "addSign": {"enabled": true}}
                      }
                    }
                  }
                }
                """.formatted(roleId);
        String processKey = "role_or_sign_runtime";
        repositoryService.createDeployment()
                .name("role-or-sign-runtime")
                .addBpmnModel(processKey + ".bpmn20.xml", converter.toModel(designerJson, processKey, "角色或签审批"))
                .deploy();
        ProcessDefinition processDefinition = repositoryService.createProcessDefinitionQuery()
                .processDefinitionKey(processKey).latestVersion().singleResult();

        CreateWorkflowBusinessApplyCommand applyCommand = new CreateWorkflowBusinessApplyCommand();
        applyCommand.setBusinessType("ROLE_OR_SIGN");
        applyCommand.setBusinessKey(businessKey);
        applyCommand.setApplyTitle("角色或签集成测试");
        applyCommand.setProcessDefinitionKey(processKey);
        Long applyId = businessApplyService.create(applyCommand).getId();

        ProcessInstance instance = runtimeService.startProcessInstanceByKey(processKey, businessKey, Map.of(
                "businessType", "ROLE_OR_SIGN",
                "businessKey", businessKey,
                "applyId", String.valueOf(applyId),
                "mangoInitiator", "admin"
        ));
        businessApplyService.markProcessStarted(new WorkflowProcessStartedContext(
                applyId, 1263L, processKey, processDefinition.getId(), processDefinition.getName(),
                instance.getProcessInstanceId()));
        return new StartedWorkflow(applyId, instance.getProcessInstanceId());
    }

    private record StartedWorkflow(Long applyId, String processInstanceId) {
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @EnableTransactionManagement
    @Import({
            DataSourceAutoConfiguration.class,
            TransactionAutoConfiguration.class,
            MybatisPlusAutoConfiguration.class,
            PersistenceMybatisPlusAutoConfiguration.class,
            WorkflowAssigneeResolver.class,
            WorkflowAssigneeCollection.class,
            WorkflowCandidateGroupProvider.class,
            WorkflowAssigneeIdentityService.class,
            WorkflowEventPublisher.class,
            WorkflowBusinessApplyService.class,
            WorkflowRuntimeCandidateLinker.class,
            io.mango.workflow.core.support.WorkflowTaskAssigneeSourceResolver.class,
            WorkflowTaskViewAssembler.class,
            WorkflowTaskRuntimeService.class
    })
    @MapperScan(basePackageClasses = {
            WorkflowBusinessApplyMapper.class,
            WorkflowBusinessApplyCurrentTaskMapper.class,
            WorkflowBusinessApplyStatusLogMapper.class,
            WorkflowAutoAssignmentStateMapper.class,
            WorkflowCopiedTaskMapper.class,
            WorkflowDefinitionMapper.class,
            WorkflowFormInstanceMapper.class,
            WorkflowTaskRecordMapper.class
    })
    static class TestApplication {

        @Bean
        CollectingDomainEventPublisher collectingDomainEventPublisher() {
            return new CollectingDomainEventPublisher();
        }

        @Bean
        ObjectMapper objectMapper() {
            return new ObjectMapper();
        }

        @Bean
        IWorkflowParticipationService workflowParticipationService() {
            return mock(IWorkflowParticipationService.class);
        }

        @Bean
        AuthUserProvider authUserProvider() {
            return mock(AuthUserProvider.class);
        }

        @Bean
        TenantMemberProvider tenantMemberProvider() {
            return mock(TenantMemberProvider.class);
        }

        @Bean
        TestSystemConfigProvider systemConfigProvider() {
            return new TestSystemConfigProvider();
        }

        @Bean
        TestCustomStrategyProvider customStrategyProvider() {
            return new TestCustomStrategyProvider();
        }

        @Bean
        TestAuthorizationProvider authorizationProvider() {
            return new TestAuthorizationProvider();
        }
    }

    static class TestAuthorizationProvider implements IAuthorizationProvider {

        private volatile Set<String> roleCodes = Set.of();

        void reset() {
            roleCodes = Set.of();
        }

        void setRoles(Set<String> roles) {
            roleCodes = Set.copyOf(roles);
        }

        @Override
        public AuthorizationSnapshotVO load(AuthorizationQuery query) {
            return AuthorizationSnapshotVO.of(roleCodes, Set.of(), Set.of());
        }
    }

    static class TestCustomStrategyProvider implements WorkflowAutoAssignmentStrategyProvider {

        private volatile Long selected;
        private volatile boolean fail;
        private volatile WorkflowAutoAssignmentContext context;

        void reset() {
            selected = null;
            fail = false;
            context = null;
        }

        @Override
        public String strategyCode() {
            return "CUSTOM_PICK";
        }

        @Override
        public Long select(WorkflowAutoAssignmentContext context) {
            this.context = context;
            if (fail) {
                throw new IllegalStateException("custom strategy failed");
            }
            return selected;
        }
    }

    static class TestSystemConfigProvider implements SystemConfigProvider {

        private final Map<String, String> values = new ConcurrentHashMap<>();

        void put(String key, String value) {
            values.put(key, value);
        }

        void remove(String key) {
            values.remove(key);
        }

        void clear() {
            values.clear();
        }

        @Override
        public String getValue(String configKey) {
            return values.get(configKey);
        }

        @Override
        public Boolean getBooleanValue(String configKey, Boolean defaultValue) {
            String value = values.get(configKey);
            return value == null ? defaultValue : Boolean.valueOf(value);
        }

        @Override
        public Integer getIntegerValue(String configKey, Integer defaultValue) {
            String value = values.get(configKey);
            if (value == null) {
                return defaultValue;
            }
            try {
                return Integer.valueOf(value);
            } catch (NumberFormatException ignored) {
                return defaultValue;
            }
        }
    }

    static class CollectingDomainEventPublisher implements IDomainEventPublisher {

        private final List<DomainEvent> events = new ArrayList<>();

        @Override
        public void publish(DomainEvent event) {
            events.add(event);
        }

        List<DomainEvent> events() {
            return List.copyOf(events);
        }

        void clear() {
            events.clear();
        }
    }
}
