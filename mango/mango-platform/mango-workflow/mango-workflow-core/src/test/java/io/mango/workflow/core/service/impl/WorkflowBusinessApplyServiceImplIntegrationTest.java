package io.mango.workflow.core.service.impl;

import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.mango.common.exception.BizException;
import io.mango.infra.context.api.MangoContextHolder;
import io.mango.infra.context.api.MangoContextSnapshot;
import io.mango.infra.persistence.starter.PersistenceMybatisPlusAutoConfiguration;
import io.mango.workflow.api.command.CreateWorkflowBusinessApplyCommand;
import io.mango.workflow.api.command.UpdateWorkflowBusinessApplyFilterAttributesCommand;
import io.mango.workflow.api.enums.WorkflowCode;
import io.mango.workflow.api.enums.WorkflowTaskAssigneeSource;
import io.mango.workflow.api.query.WorkflowBusinessApplyPageQuery;
import io.mango.workflow.core.identity.WorkflowAssigneeIdentityService;
import io.mango.workflow.core.mapper.WorkflowBusinessApplyMapper;
import io.mango.workflow.core.support.WorkflowTaskAssigneeSourceResolver;
import org.flowable.engine.TaskService;
import org.flowable.identitylink.api.IdentityLink;
import org.flowable.task.api.Task;
import org.flowable.task.api.TaskQuery;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SpringBootTest(classes = {
        DataSourceAutoConfiguration.class,
        JdbcTemplateAutoConfiguration.class,
        TransactionAutoConfiguration.class,
        MybatisPlusAutoConfiguration.class,
        PersistenceMybatisPlusAutoConfiguration.class,
        WorkflowBusinessApplyServiceImplIntegrationTest.TestConfig.class
})
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:workflow_business_apply_service;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.flyway.enabled=false",
        "mango.persistence.mybatis-plus.tenant.enabled=false"
})
class WorkflowBusinessApplyServiceImplIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private WorkflowBusinessApplyService service;

    @Autowired
    private TaskService taskService;

    @Autowired
    private WorkflowTaskAssigneeSourceResolver assignSourceResolver;

    @BeforeEach
    void setUp() {
        MangoContextHolder.clear();
        rebuildTables();
    }

    @AfterEach
    void tearDown() {
        MangoContextHolder.clear();
    }

    @Test
    void createPersistsAffinityKeyAndKeepsAppliesWithoutItEmpty() {
        MangoContextHolder.set(MangoContextSnapshot.empty()
                .withSecurity(1001L, "1", "admin", "USER", "USER", 1L, "internal-admin"));

        CreateWorkflowBusinessApplyCommand scoped = new CreateWorkflowBusinessApplyCommand();
        scoped.setBusinessType("BAOHAN_RC_PROJECT_REVIEW");
        scoped.setBusinessKey("BIZ-P1-V1");
        scoped.setAffinityKey("  PROJECT-P1  ");
        scoped.setApplyTitle("项目风控审批");
        var created = service.create(scoped);

        assertThat(created.getAffinityKey()).isEqualTo("PROJECT-P1");
        assertThat(jdbcTemplate.queryForObject(
                "select affinity_key from workflow_business_apply where id = ?", String.class, created.getId()))
                .isEqualTo("PROJECT-P1");

        CreateWorkflowBusinessApplyCommand unscoped = new CreateWorkflowBusinessApplyCommand();
        unscoped.setBusinessType("BAOHAN_RC_PROJECT_REVIEW");
        unscoped.setBusinessKey("BIZ-P2-V1");
        unscoped.setApplyTitle("另一个项目");
        var unscopedApply = service.create(unscoped);

        assertThat(unscopedApply.getAffinityKey()).isNull();
        assertThat(unscopedApply.getBusinessKey()).isEqualTo("BIZ-P2-V1");
    }

    @Test
    void createPersistsFilterAttributesAsOneRowPerKey() {
        MangoContextHolder.set(MangoContextSnapshot.empty()
                .withSecurity(1001L, "1", "admin", "USER", "USER", 1L, "internal-admin"));
        CreateWorkflowBusinessApplyCommand command = new CreateWorkflowBusinessApplyCommand();
        command.setBusinessType("BAOHAN_RC_PROJECT_REVIEW");
        command.setBusinessKey("BIZ-A1");
        command.setApplyTitle("项目风控审批");
        command.setFilterAttributes(List.of(
                attribute("guaranteeTypeCode", " PERF "),
                attribute("beneficiary", "中铁三局", " 中铁四局 ", "中铁三局")));

        var created = service.create(command);

        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select attr_key, attr_value from workflow_business_apply_attribute where apply_id = ? "
                        + "order by attr_key, attr_value", created.getId());
        assertThat(rows).hasSize(3);
        assertThat(rows.get(0)).containsEntry("attr_key", "beneficiary")
                .containsEntry("attr_value", "中铁三局");
        assertThat(rows.get(1)).containsEntry("attr_key", "beneficiary")
                .containsEntry("attr_value", "中铁四局");
        assertThat(rows.get(2)).containsEntry("attr_key", "guaranteeTypeCode")
                .containsEntry("attr_value", "PERF");
    }

    @Test
    void createWithoutFilterAttributesWritesNoAttributeRow() {
        MangoContextHolder.set(MangoContextSnapshot.empty()
                .withSecurity(1001L, "1", "admin", "USER", "USER", 1L, "internal-admin"));
        CreateWorkflowBusinessApplyCommand command = new CreateWorkflowBusinessApplyCommand();
        command.setBusinessType("BAOHAN_RC_PROJECT_REVIEW");
        command.setBusinessKey("BIZ-A2");
        command.setApplyTitle("项目风控审批");

        var created = service.create(command);

        assertThat(jdbcTemplate.queryForObject(
                "select count(1) from workflow_business_apply_attribute where apply_id = ?",
                Long.class, created.getId())).isZero();
    }

    @Test
    void updateFilterAttributesReplacesAllValuesAndClearsOnEmptyMap() {
        MangoContextHolder.set(MangoContextSnapshot.empty()
                .withSecurity(1001L, "1", "admin", "USER", "USER", 1L, "internal-admin"));
        CreateWorkflowBusinessApplyCommand command = new CreateWorkflowBusinessApplyCommand();
        command.setBusinessType("BAOHAN_RC_PROJECT_REVIEW");
        command.setBusinessKey("BIZ-A3");
        command.setApplyTitle("项目风控审批");
        command.setFilterAttributes(List.of(
                attribute("versionStatus", "PENDING"),
                attribute("guaranteeTypeCode", "PERF")));
        var created = service.create(command);

        service.updateFilterAttributes(updateCommand(created.getId(), attribute("versionStatus", "REVIEWED")));

        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select attr_key, attr_value from workflow_business_apply_attribute where apply_id = ?",
                created.getId());
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0)).containsEntry("attr_key", "versionStatus")
                .containsEntry("attr_value", "REVIEWED");

        service.updateFilterAttributes(updateCommand(created.getId()));

        assertThat(jdbcTemplate.queryForObject(
                "select count(1) from workflow_business_apply_attribute where apply_id = ?",
                Long.class, created.getId())).isZero();
    }

    @Test
    void updateFilterAttributesRejectsInvalidKeyAndMissingApply() {
        MangoContextHolder.set(MangoContextSnapshot.empty()
                .withSecurity(1001L, "1", "admin", "USER", "USER", 1L, "internal-admin"));

        assertThatThrownBy(() -> service.updateFilterAttributes(
                updateCommand(999L, attribute("guaranteeTypeCode", "PERF"))))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("业务申请不存在");

        insertApply(1L, 1001L, "IN_APPROVAL");

        assertThatThrownBy(() -> service.updateFilterAttributes(
                updateCommand(1L, attribute("1invalid", "PERF"))))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("可筛属性名只支持字母开头");

        assertThatThrownBy(() -> service.updateFilterAttributes(
                updateCommand(1L, attribute("beneficiary", " "))))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("可筛属性值不能为空");
    }

    @Test
    void updateFilterAttributesRejectsDuplicateKeysAfterTrimming() {
        MangoContextHolder.set(MangoContextSnapshot.empty()
                .withSecurity(1001L, "1", "admin", "USER", "USER", 1L, "internal-admin"));
        insertApply(2L, 1001L, "IN_APPROVAL");
        assertThatThrownBy(() -> service.updateFilterAttributes(updateCommand(2L,
                attribute("beneficiary", "中铁三局"),
                attribute(" beneficiary ", "中铁四局"))))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("可筛属性名重复");
    }

    @Test
    void mySummaryCountsCurrentUserBusinessApplyStatusesThroughRealMapper() {
        MangoContextHolder.set(MangoContextSnapshot.empty()
                .withSecurity(1001L, "1", "admin", "USER", "USER", 1L, "internal-admin"));
        insertApply(1L, 1001L, "SUBMITTED");
        insertApply(2L, 1001L, "IN_APPROVAL");
        insertApply(3L, 1001L, "IN_APPROVAL");
        insertApply(4L, 1001L, "APPROVED");
        insertApply(5L, 1001L, "REJECTED");
        insertApply(6L, 1001L, "WITHDRAWN");
        insertApply(7L, 1002L, "IN_APPROVAL");
        insertApply(8L, 1001L, "DRAFT");

        var summary = service.mySummary();

        assertThat(summary.getInReview()).isEqualTo(3L);
        assertThat(summary.getCompleted()).isEqualTo(1L);
        assertThat(summary.getRejected()).isEqualTo(1L);
        assertThat(summary.getWithdrawn()).isEqualTo(1L);
    }

    @Test
    void mySummaryReturnsZeroWhenUserContextMissing() {
        insertApply(1L, 1001L, "IN_APPROVAL");

        var summary = service.mySummary();

        assertThat(summary.getInReview()).isZero();
        assertThat(summary.getCompleted()).isZero();
        assertThat(summary.getRejected()).isZero();
        assertThat(summary.getWithdrawn()).isZero();
    }

    @Test
    void detailDerivesCustomViewPathFromFormSnapshot() {
        MangoContextHolder.set(MangoContextSnapshot.empty()
                .withSecurity(1001L, "1", "applicant", "USER", "USER", 1L, "internal-admin"));
        insertApply(10L, 1001L, "APPROVED");
        jdbcTemplate.update("""
                update workflow_business_apply
                set form_json_snapshot = ?
                where id = ?
                """, "{\"mode\":\"CUSTOM\",\"customConfig\":{\"viewPath\":\" /expense/apply/detail \"}}", 10L);

        var detail = service.detail(10L);

        assertThat(detail.getViewPath()).isEqualTo("/expense/apply/detail");
    }

    @Test
    void detailDerivesCustomViewQueryAndActionLabelFromFormSnapshot() {
        MangoContextHolder.set(MangoContextSnapshot.empty()
                .withSecurity(1001L, "1", "applicant", "USER", "USER", 1L, "internal-admin"));
        insertApply(12L, 1001L, "APPROVED");
        jdbcTemplate.update("""
                update workflow_business_apply
                set form_json_snapshot = ?
                where id = ?
                """, """
                {"mode":"CUSTOM","customConfig":{
                  "viewPath":" /guarantee/finance/payment-vouchers ",
                  "viewQuery":{"receiptId":"R-1","orderNo":" O-1 ","blank":"  ","nested":{"a":1}},
                  "viewActionLabel":" 去确认 "}}
                """, 12L);

        var detail = service.detail(12L);

        assertThat(detail.getViewPath()).isEqualTo("/guarantee/finance/payment-vouchers");
        assertThat(detail.getViewQuery().toMap())
                .containsExactly(Map.entry("receiptId", "R-1"), Map.entry("orderNo", "O-1"));
        assertThat(detail.getViewActionLabel()).isEqualTo("去确认");
    }

    @Test
    void detailDerivesViewActionSwitchFromFormSnapshot() {
        MangoContextHolder.set(MangoContextSnapshot.empty()
                .withSecurity(1001L, "1", "applicant", "USER", "USER", 1L, "internal-admin"));
        insertApply(14L, 1001L, "IN_APPROVAL");
        insertApply(15L, 1001L, "IN_APPROVAL");
        jdbcTemplate.update("update workflow_business_apply set form_json_snapshot = ? where id = ?",
                "{\"customConfig\":{\"viewActionEnabled\":false}}", 14L);
        jdbcTemplate.update("update workflow_business_apply set form_json_snapshot = ? where id = ?",
                "{\"customConfig\":{\"viewPath\":\"/baohan/audit\"}}", 15L);

        assertThat(service.detail(14L).getViewActionEnabled()).isFalse();
        assertThat(service.detail(15L).getViewActionEnabled()).isTrue();
    }

    @Test
    void detailIgnoresUnusableViewActionLabel() {
        MangoContextHolder.set(MangoContextSnapshot.empty()
                .withSecurity(1001L, "1", "applicant", "USER", "USER", 1L, "internal-admin"));
        insertApply(13L, 1001L, "APPROVED");
        jdbcTemplate.update("""
                update workflow_business_apply
                set form_json_snapshot = ?
                where id = ?
                """, """
                {"mode":"CUSTOM","customConfig":{"viewActionLabel":"
                超长按钮文案超长按钮文案超长按钮文案超长按钮文案超长按钮文案"}}
                """, 13L);

        assertThat(service.detail(13L).getViewActionLabel()).isNull();
    }

    @Test
    void missingProviderAllowsSameTenantProcessLookup() {
        MangoContextHolder.set(MangoContextSnapshot.empty()
                .withSecurity(1002L, "1", "operator", "USER", "USER", 1L, "internal-admin"));
        insertApply(11L, 1001L, "IN_APPROVAL");
        jdbcTemplate.update("""
                update workflow_business_apply
                set process_instance_id = 'PROC-11'
                where id = 11
                """);

        assertThat(service.byProcessInstance("PROC-11"))
                .extracting("id", "processInstanceId")
                .containsExactly(11L, "PROC-11");
        assertThat(service.findByProcessInstance("PROC-11"))
                .extracting("id", "processInstanceId")
                .containsExactly(11L, "PROC-11");
    }

    @Test
    void refreshCurrentTasksPreservesRawFlowableAssigneeKey() {
        MangoContextHolder.set(MangoContextSnapshot.empty()
                .withSecurity(1001L, "1", "admin", "USER", "USER", 1L, "internal-admin"));
        insertApply(15L, 1001L, "IN_APPROVAL");
        jdbcTemplate.update("""
                update workflow_business_apply
                set process_instance_id = 'PROC-15'
                where id = 15
                """);
        Task task = mock(Task.class);
        when(task.getId()).thenReturn("TASK-15");
        when(task.getProcessInstanceId()).thenReturn("PROC-15");
        when(task.getTaskDefinitionKey()).thenReturn("review");
        when(task.getName()).thenReturn("复核");
        when(task.getAssignee()).thenReturn(" reviewer ");
        TaskQuery taskQuery = mock(TaskQuery.class);
        when(taskService.createTaskQuery()).thenReturn(taskQuery);
        when(taskQuery.processInstanceId("PROC-15")).thenReturn(taskQuery);
        when(taskQuery.orderByTaskCreateTime()).thenReturn(taskQuery);
        when(taskQuery.asc()).thenReturn(taskQuery);
        when(taskQuery.list()).thenReturn(List.of(task));
        when(taskService.getIdentityLinksForTask("TASK-15")).thenReturn(List.of());

        var refreshed = service.refreshCurrentTasksAndReturn("PROC-15");

        assertThat(refreshed.getCurrentTasks()).singleElement()
                .satisfies(currentTask -> assertThat(currentTask.getAssigneeName()).isEqualTo(" reviewer "));
        assertThat(jdbcTemplate.queryForObject("""
                select assignee_name
                from workflow_business_apply_current_task
                where apply_id = 15
                """, String.class)).isEqualTo(" reviewer ");
    }

    @Test
    void refreshCurrentTasksPersistsUnclaimedCandidateTaskWhenAssigneeIsNull() {
        MangoContextHolder.set(MangoContextSnapshot.empty()
                .withSecurity(1001L, "1", "admin", "USER", "USER", 1L, "internal-admin"));
        insertApply(16L, 1001L, "IN_APPROVAL");
        jdbcTemplate.update("""
                update workflow_business_apply
                set process_instance_id = 'PROC-16'
                where id = 16
                """);
        Task task = mock(Task.class);
        when(task.getId()).thenReturn("TASK-16");
        when(task.getProcessInstanceId()).thenReturn("PROC-16");
        when(task.getTaskDefinitionKey()).thenReturn("risk_review");
        when(task.getName()).thenReturn("风控审核");
        when(task.getAssignee()).thenReturn(null);
        IdentityLink candidateGroup = mock(IdentityLink.class);
        when(candidateGroup.getGroupId()).thenReturn("risk-reviewers");
        TaskQuery taskQuery = mock(TaskQuery.class);
        when(taskService.createTaskQuery()).thenReturn(taskQuery);
        when(taskQuery.processInstanceId("PROC-16")).thenReturn(taskQuery);
        when(taskQuery.orderByTaskCreateTime()).thenReturn(taskQuery);
        when(taskQuery.asc()).thenReturn(taskQuery);
        when(taskQuery.list()).thenReturn(List.of(task));
        when(taskService.getIdentityLinksForTask("TASK-16")).thenReturn(List.of(candidateGroup));

        var refreshed = service.refreshCurrentTasksAndReturn("PROC-16");

        assertThat(refreshed.getCurrentTasks()).singleElement().satisfies(currentTask -> {
            assertThat(currentTask.getAssigneeId()).isNull();
            assertThat(currentTask.getAssigneeName()).isNull();
            assertThat(currentTask.getClaimStatus().name()).isEqualTo("UNCLAIMED");
            assertThat(currentTask.getCandidateGroups()).containsExactly("risk-reviewers");
        });
        assertThat(jdbcTemplate.queryForMap("""
                select assignee_id, assignee_name, claim_status, assign_source, claim_time, candidate_groups
                from workflow_business_apply_current_task
                where apply_id = 16
                """)).containsEntry("assignee_id", null)
                .containsEntry("assignee_name", null)
                .containsEntry("claim_status", "UNCLAIMED")
                .containsEntry("assign_source", null)
                .containsEntry("claim_time", null)
                .containsEntry("candidate_groups", "risk-reviewers");
    }

    @Test
    void refreshCurrentTasksPersistsReleaseEligibilityForSelfClaimedTask() {
        MangoContextHolder.set(MangoContextSnapshot.empty()
                .withSecurity(1001L, "1", "admin", "USER", "USER", 1L, "internal-admin"));
        insertApply(17L, 1002L, "IN_APPROVAL");
        jdbcTemplate.update("""
                update workflow_business_apply
                set process_instance_id = 'PROC-17'
                where id = 17
                """);
        LocalDateTime arrivedAt = LocalDateTime.of(2026, 11, 15, 9, 30);
        LocalDateTime claimTime = LocalDateTime.of(2026, 11, 15, 10, 15);
        Task task = mock(Task.class);
        when(task.getId()).thenReturn("TASK-17");
        when(task.getProcessInstanceId()).thenReturn("PROC-17");
        when(task.getTaskDefinitionKey()).thenReturn("review");
        when(task.getName()).thenReturn("复核");
        when(task.getAssignee()).thenReturn("1001");
        when(task.getCreateTime()).thenReturn(toDate(arrivedAt));
        when(task.getClaimTime()).thenReturn(toDate(claimTime));
        when(assignSourceResolver.resolve(task)).thenReturn(WorkflowTaskAssigneeSource.SELF_CLAIM);
        TaskQuery taskQuery = mock(TaskQuery.class);
        when(taskService.createTaskQuery()).thenReturn(taskQuery);
        when(taskQuery.processInstanceId("PROC-17")).thenReturn(taskQuery);
        when(taskQuery.orderByTaskCreateTime()).thenReturn(taskQuery);
        when(taskQuery.asc()).thenReturn(taskQuery);
        when(taskQuery.list()).thenReturn(List.of(task));
        when(taskService.getIdentityLinksForTask("TASK-17")).thenReturn(List.of());

        var refreshed = service.refreshCurrentTasksAndReturn("PROC-17");

        assertThat(refreshed.getCurrentTasks()).singleElement().satisfies(currentTask -> {
            assertThat(currentTask.getAssignSource()).isEqualTo(WorkflowTaskAssigneeSource.SELF_CLAIM);
            assertThat(currentTask.getClaimTime()).isEqualTo(claimTime);
            assertThat(currentTask.getUnclaimable()).isTrue();
        });
        assertThat(jdbcTemplate.queryForMap("""
                select assign_source, claim_time
                from workflow_business_apply_current_task
                where apply_id = 17
                """))
                .containsEntry("assign_source", "SELF_CLAIM")
                .hasEntrySatisfying("claim_time", value -> assertThat(value).isNotNull());
    }

    @Test
    void refreshCurrentTasksKeepsCurrentTaskUnreleasableWhenSourceOrAssigneeDoesNotAllowRelease() {
        MangoContextHolder.set(MangoContextSnapshot.empty()
                .withSecurity(1001L, "1", "admin", "USER", "USER", 1L, "internal-admin"));
        insertApply(18L, 1002L, "IN_APPROVAL");
        jdbcTemplate.update("""
                update workflow_business_apply
                set process_instance_id = 'PROC-18'
                where id = 18
                """);
        LocalDateTime arrivedAt = LocalDateTime.of(2026, 11, 15, 9, 30);
        Task definitionTask = mock(Task.class);
        when(definitionTask.getId()).thenReturn("TASK-18-DEFINITION");
        when(definitionTask.getProcessInstanceId()).thenReturn("PROC-18");
        when(definitionTask.getTaskDefinitionKey()).thenReturn("review");
        when(definitionTask.getName()).thenReturn("复核");
        when(definitionTask.getAssignee()).thenReturn("1001");
        when(definitionTask.getCreateTime()).thenReturn(toDate(arrivedAt));
        when(assignSourceResolver.resolve(definitionTask)).thenReturn(WorkflowTaskAssigneeSource.DEFINITION);
        Task otherAssigneeTask = mock(Task.class);
        when(otherAssigneeTask.getId()).thenReturn("TASK-18-AUTO");
        when(otherAssigneeTask.getProcessInstanceId()).thenReturn("PROC-18");
        when(otherAssigneeTask.getTaskDefinitionKey()).thenReturn("approve");
        when(otherAssigneeTask.getName()).thenReturn("审批");
        when(otherAssigneeTask.getAssignee()).thenReturn("2002");
        when(otherAssigneeTask.getCreateTime()).thenReturn(toDate(arrivedAt));
        when(assignSourceResolver.resolve(otherAssigneeTask)).thenReturn(WorkflowTaskAssigneeSource.AUTO_ASSIGN);
        TaskQuery taskQuery = mock(TaskQuery.class);
        when(taskService.createTaskQuery()).thenReturn(taskQuery);
        when(taskQuery.processInstanceId("PROC-18")).thenReturn(taskQuery);
        when(taskQuery.orderByTaskCreateTime()).thenReturn(taskQuery);
        when(taskQuery.asc()).thenReturn(taskQuery);
        when(taskQuery.list()).thenReturn(List.of(definitionTask, otherAssigneeTask));
        when(taskService.getIdentityLinksForTask("TASK-18-DEFINITION")).thenReturn(List.of());
        when(taskService.getIdentityLinksForTask("TASK-18-AUTO")).thenReturn(List.of());

        var refreshed = service.refreshCurrentTasksAndReturn("PROC-18");

        assertThat(refreshed.getCurrentTasks()).hasSize(2).allSatisfy(
                currentTask -> assertThat(currentTask.getUnclaimable()).isFalse());
        assertThat(refreshed.getCurrentTasks())
                .filteredOn(currentTask -> "TASK-18-DEFINITION".equals(currentTask.getTaskId()))
                .singleElement()
                .satisfies(currentTask -> {
                    assertThat(currentTask.getAssignSource()).isEqualTo(WorkflowTaskAssigneeSource.DEFINITION);
                    assertThat(currentTask.getClaimTime()).isEqualTo(arrivedAt);
                });
        assertThat(refreshed.getCurrentTasks())
                .filteredOn(currentTask -> "TASK-18-AUTO".equals(currentTask.getTaskId()))
                .singleElement()
                .extracting("assignSource", "assigneeName")
                .containsExactly(WorkflowTaskAssigneeSource.AUTO_ASSIGN, "2002");
    }

    @Test
    void lockWithdrawalTargetOnlyReturnsApplyInCurrentTenant() {
        MangoContextHolder.set(MangoContextSnapshot.empty()
                .withSecurity(1001L, "1", "operator", "USER", "USER", 1L, "internal-admin"));
        insertApply(20L, 2002L, "IN_APPROVAL");
        jdbcTemplate.update("update workflow_business_apply set tenant_id = 2 where id = 20");

        assertThat(service.lockWithdrawalTarget(20L, null)).isNull();
    }

    @Test
    void markWithdrawnPersistsTerminalStateClearsTasksAndWritesAuditLogThroughRealMappers() {
        MangoContextHolder.set(MangoContextSnapshot.empty()
                .withSecurity(1001L, "1", "applicant", "USER", "USER", 1L, "internal-admin"));
        insertApply(20L, 1001L, "IN_APPROVAL");
        jdbcTemplate.update("""
                update workflow_business_apply
                set process_instance_id = 'PROC-20',
                    current_task_names = '财务审批',
                    current_task_definition_keys = 'finance_approve',
                    current_assignee_names = 'approver'
                where id = 20
                """);
        insertCurrentTask(200L, 20L, "PROC-20");

        var locked = service.lockWithdrawalTarget(20L, null);
        var withdrawn = service.markWithdrawn("PROC-20", " 申请资料有误 ");

        assertThat(locked.getApplyStatus().name()).isEqualTo("IN_APPROVAL");
        assertThat(withdrawn.getApplyStatus().name()).isEqualTo("WITHDRAWN");
        assertThat(withdrawn.getCurrentTasks()).isEmpty();
        assertThat(jdbcTemplate.queryForObject("""
                select apply_status from workflow_business_apply where id = 20
                """, String.class)).isEqualTo("WITHDRAWN");
        assertThat(jdbcTemplate.queryForMap("""
                select current_task_names, current_task_definition_keys, current_assignee_names
                from workflow_business_apply where id = 20
                """)).allSatisfy((key, value) -> assertThat(value).isNull());
        assertThat(jdbcTemplate.queryForObject("""
                select count(*) from workflow_business_apply_current_task where apply_id = 20
                """, Long.class)).isZero();
        assertThat(jdbcTemplate.queryForMap("""
                select tenant_id, apply_id, from_status, to_status, action, action_name,
                       operator_id, operator_name, comment, process_instance_id
                from workflow_business_apply_status_log where apply_id = 20
                """))
                .containsEntry("tenant_id", 1L)
                .containsEntry("apply_id", 20L)
                .containsEntry("from_status", "IN_APPROVAL")
                .containsEntry("to_status", "WITHDRAWN")
                .containsEntry("action", "WITHDRAW")
                .containsEntry("action_name", "撤回")
                .containsEntry("operator_id", 1001L)
                .containsEntry("operator_name", "applicant")
                .containsEntry("comment", "申请资料有误")
                .containsEntry("process_instance_id", "PROC-20");
    }

    private void rebuildTables() {
        jdbcTemplate.execute("drop table if exists workflow_business_apply_attribute");
        jdbcTemplate.execute("drop table if exists workflow_business_apply_current_task");
        jdbcTemplate.execute("drop table if exists workflow_business_apply_status_log");
        jdbcTemplate.execute("drop table if exists workflow_business_apply");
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
                create table workflow_business_apply_current_task (
                    id bigint not null,
                    tenant_id bigint,
                    org_id bigint,
                    apply_id bigint,
                    business_type varchar(128),
                    business_key varchar(128),
                    process_instance_id varchar(128),
                    task_id varchar(128),
                    task_definition_key varchar(128),
                    task_name varchar(255),
                    assignee_id bigint,
                    assignee_name varchar(128),
                    claim_status varchar(64),
                    assign_source varchar(64),
                    claim_time timestamp,
                    candidate_users text,
                    candidate_groups text,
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
                    task_definition_key varchar(128),
                    process_instance_id varchar(128),
                    created_by bigint,
                    created_time timestamp,
                    created_at timestamp,
                    updated_by bigint,
                    updated_time timestamp,
                    updated_at timestamp,
                    primary key (id)
                )
                """);
    }

    private io.mango.workflow.api.query.WorkflowApplyAttributeQuery attribute(String key, String... values) {
        io.mango.workflow.api.query.WorkflowApplyAttributeQuery attribute =
                new io.mango.workflow.api.query.WorkflowApplyAttributeQuery();
        attribute.setKey(key);
        attribute.setValues(List.of(values));
        return attribute;
    }

    private UpdateWorkflowBusinessApplyFilterAttributesCommand updateCommand(
            Long applyId, io.mango.workflow.api.query.WorkflowApplyAttributeQuery... attributes) {
        UpdateWorkflowBusinessApplyFilterAttributesCommand command =
                new UpdateWorkflowBusinessApplyFilterAttributesCommand();
        command.setApplyId(applyId);
        command.setFilterAttributes(List.of(attributes));
        return command;
    }

    private java.util.Date toDate(LocalDateTime time) {
        return java.util.Date.from(time.atZone(java.time.ZoneId.systemDefault()).toInstant());
    }

    @Test
    void pageFiltersByApplicantDeptIdsSnapshot() {
        MangoContextHolder.set(MangoContextSnapshot.empty()
                .withSecurity(1001L, "1", "admin", "USER", "USER", 1L, "internal-admin"));
        insertApplyWithDept(1L, 1001L, 20L, "IN_APPROVAL");
        insertApplyWithDept(2L, 1002L, 21L, "IN_APPROVAL");
        insertApplyWithDept(3L, 1003L, 30L, "IN_APPROVAL");
        insertApplyWithDept(4L, 1004L, null, "IN_APPROVAL");

        WorkflowBusinessApplyPageQuery single = new WorkflowBusinessApplyPageQuery();
        single.setApplicantDeptIds(List.of(20L));

        assertThat(service.page(single).getList()).extracting(io.mango.workflow.api.vo.WorkflowBusinessApplyVO::getId)
                .containsExactly(1L);

        WorkflowBusinessApplyPageQuery multiple = new WorkflowBusinessApplyPageQuery();
        multiple.setApplicantDeptIds(List.of(21L, 30L));

        assertThat(service.page(multiple).getList()).extracting(io.mango.workflow.api.vo.WorkflowBusinessApplyVO::getId)
                .containsExactlyInAnyOrder(2L, 3L);

        WorkflowBusinessApplyPageQuery absent = new WorkflowBusinessApplyPageQuery();

        assertThat(service.page(absent).getList()).extracting(io.mango.workflow.api.vo.WorkflowBusinessApplyVO::getId)
                .containsExactlyInAnyOrder(1L, 2L, 3L, 4L);
    }

    @Test
    void pageIntersectsApplicantIdWithApplicantDeptIds() {
        MangoContextHolder.set(MangoContextSnapshot.empty()
                .withSecurity(1001L, "1", "admin", "USER", "USER", 1L, "internal-admin"));
        insertApplyWithDept(1L, 1001L, 20L, "IN_APPROVAL");
        insertApplyWithDept(2L, 1001L, 21L, "IN_APPROVAL");
        insertApplyWithDept(3L, 1002L, 20L, "IN_APPROVAL");

        WorkflowBusinessApplyPageQuery hit = new WorkflowBusinessApplyPageQuery();
        hit.setApplicantId(1001L);
        hit.setApplicantDeptIds(List.of(20L));

        assertThat(service.page(hit).getList()).extracting(io.mango.workflow.api.vo.WorkflowBusinessApplyVO::getId).containsExactly(1L);

        WorkflowBusinessApplyPageQuery miss = new WorkflowBusinessApplyPageQuery();
        miss.setApplicantId(1001L);
        miss.setApplicantDeptIds(List.of(30L, 31L));

        assertThat(service.page(miss).getList()).isEmpty();
    }

    @Test
    void pageTreatsApplicantDeptIdsWithoutValueAsNoMatch() {
        MangoContextHolder.set(MangoContextSnapshot.empty()
                .withSecurity(1001L, "1", "admin", "USER", "USER", 1L, "internal-admin"));
        insertApplyWithDept(1L, 1001L, 20L, "IN_APPROVAL");

        WorkflowBusinessApplyPageQuery query = new WorkflowBusinessApplyPageQuery();
        query.setApplicantDeptIds(java.util.Collections.singletonList(null));

        assertThat(service.page(query).getList()).isEmpty();
    }

    private void insertApplyWithDept(Long id, Long applicantId, Long applicantDeptId, String status) {
        jdbcTemplate.update("""
                insert into workflow_business_apply (
                    id, tenant_id, apply_code, business_type, business_key, apply_title,
                    applicant_id, applicant_dept_id, applicant_name, apply_status, latest_flag,
                    created_at, updated_at
                ) values (?, 1, ?, 'RESOURCE', ?, '资源申请', ?, ?, '测试申请人', ?, true, ?, ?)
                """, id, "APPLY-" + id, "BIZ-" + id, applicantId, applicantDeptId, status,
                LocalDateTime.now(), LocalDateTime.now());
    }

    private void insertApply(Long id, Long applicantId, String status) {
        jdbcTemplate.update("""
                insert into workflow_business_apply (
                    id, tenant_id, apply_code, business_type, business_key, apply_title,
                    applicant_id, applicant_name, apply_status, latest_flag, created_at, updated_at
                ) values (?, 1, ?, 'RESOURCE', ?, '资源申请', ?, '测试申请人', ?, true, ?, ?)
                """, id, "APPLY-" + id, "BIZ-" + id, applicantId, status, LocalDateTime.now(), LocalDateTime.now());
    }

    private void insertCurrentTask(Long id, Long applyId, String processInstanceId) {
        jdbcTemplate.update("""
                insert into workflow_business_apply_current_task (
                    id, tenant_id, apply_id, business_type, business_key, process_instance_id,
                    task_id, task_definition_key, task_name, assignee_id, assignee_name,
                    claim_status, arrived_at, created_at, updated_at
                ) values (?, 1, ?, 'RESOURCE', ?, ?, ?, 'finance_approve', '财务审批',
                          2001, 'approver', 'ASSIGNED', ?, ?, ?)
                """, id, applyId, "BIZ-" + applyId, processInstanceId, "TASK-" + id,
                LocalDateTime.now(), LocalDateTime.now(), LocalDateTime.now());
    }

    @Configuration
    @Import({WorkflowBusinessApplyService.class, WorkflowBusinessApplyAccessChecker.class,
            WorkflowAssigneeIdentityService.class})
    @MapperScan("io.mango.workflow.core.mapper")
    static class TestConfig {

        @Bean
        PlatformTransactionManager transactionManager(DataSource dataSource) {
            return new DataSourceTransactionManager(dataSource);
        }

        @Bean
        ObjectMapper objectMapper() {
            return new ObjectMapper();
        }

        @Bean
        TaskService taskService() {
            return mock(TaskService.class);
        }

        @Bean
        WorkflowTaskAssigneeSourceResolver assignSourceResolver() {
            return mock(WorkflowTaskAssigneeSourceResolver.class);
        }
    }
}
