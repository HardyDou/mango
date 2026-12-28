# Mango Workflow

> **场景 / 路径：** `业务单据 -> 业务申请 -> 已发布流程 -> 审批任务 -> 业务状态回写`。
>
> **边界 / 源码：** Workflow 保存审批事实，不保存业务单据，也不决定业务最终状态；入口为 [`WorkflowBaseEntity.java`](mango-workflow-core/src/main/java/io/mango/workflow/core/entity/WorkflowBaseEntity.java)。先看“3. 后端接入”和“3.1”，再看“13. 问题排查”。

## 1. 概览

`mango-workflow` 提供流程定义、业务申请、审批任务、进度查询和模板能力。业务模块依赖 API 契约；Workflow 服务和管理后台依赖 starter。后端包分为三层：

| 包 | Maven 坐标 | 什么时候用 |
|----|------------|------------|
| `mango-workflow-api` | `io.mango.platform.workflow:mango-workflow-api` | 业务模块开发期依赖。只需要命令、查询、VO、枚举和 Java API 时引入它。 |
| `mango-workflow-core` | `io.mango.platform.workflow:mango-workflow-core` | workflow 内部实现包。业务模块通常不直接依赖。 |
| `mango-workflow-starter` | `io.mango.platform.workflow:mango-workflow-starter` | 部署 workflow 服务能力时引入。它注册 mapper、service、controller 和模块元数据。 |

前端包是 `@mango/workflow`，包含三类能力：

| 标识 | 能力 |
|------|------|
| `admin-pages` | 流程定义、流程模板、任务列表、任务详情、发起流程、自定义申请页面。 |
| `business-component` | 运行时表单渲染、审批进度树、审批时间线、业务申请和业务审批组件。 |
| `api-client` | workflow 后端接口封装。 |

## 2. 功能清单

| 能力 | 使用入口 |
|------|----------|
| 流程分类 | `/workflow/categories` 接口和流程管理页面。 |
| 流程定义 | `/workflow/definitions` 接口和流程定义页面。 |
| 设计器候选项 | `GET /workflow/definitions/designer-options`；通过 `WorkflowDesignerOptionProvider` 返回当前上下文中的用户、角色、岗位、组织和字典类型。 |
| 流程发布 | `/workflow/definitions/deploy` 或 `WorkflowDefinitionApi.ensurePublished()`。 |
| 流程模板 | `/workflow/templates` 接口和流程模板页面。 |
| 业务申请 | `WorkflowBusinessApplyApi` 或 `/workflow/business-applies`。 |
| 发起流程 | `WorkflowProcessApi.start()` 或 `/workflow/processes/start`。 |
| 撤回流程 | `WorkflowProcessApi.withdraw()` 或 `/workflow/processes/withdraw`。 |
| 待办和已办 | `/workflow/tasks/todo`、`/workflow/tasks/done`、任务列表页面。 |
| 办理人身份增强 | 任务和业务进度返回原始 `assigneeName`，并按当前租户批量补充 `assigneeId`、`assigneeDisplayName`；候选组未认领时不虚构用户。 |
| 审批处理 | `/workflow/tasks/complete`、`/workflow/tasks/complete-result`、`/workflow/tasks/reject`、`/workflow/tasks/return`、`/workflow/tasks/save`、`/workflow/tasks/transfer`、`/workflow/tasks/add-sign`。 |
| 抄送 | `/workflow/tasks/copied`、`/workflow/tasks/copied/read`。 |
| 业务进度查询 | `WorkflowBusinessProcessApi.latestByBusinessKeys()` 或 `/workflow/business-applies/progress/latest-batch`。 |
| 历史参与关系只读查询 | `WorkflowParticipationApi` 或 `/workflow/participations/access`、`/workflow/participations/my`；只返回当前租户、当前登录 `userId` 的参与事实，不授予任务办理权。 |
| 业务声明参与人 | `WorkflowParticipationApi.replaceBusinessParticipants()` 或 `POST /workflow/participations/business`；传入完整 `participantUserIds` 集合，后端按当前租户启用成员原子替换。 |
| 自动派单 | 审批节点 `assignmentMode=AUTO`；通过 `autoAssignmentStrategy` 选择 `ROUND_ROBIN`、`LEAST_TASKS`、`AFFINITY`、`NODE_AFFINITY`、`TOTAL_TASKS` 或业务 SPI 自定义策略码；候选为空返回 `AUTO_ASSIGN_NO_CANDIDATE` 并回滚节点事务。`NODE_AFFINITY` 可用 `nodeAffinityScope` 把复用范围从当前实例扩到同业务键或同亲和键；亲和命中不推进轮询游标。 |

## 3. 后端接入

业务模块开发时只依赖 API 契约：

```xml
<dependency>
    <groupId>io.mango.platform.workflow</groupId>
    <artifactId>mango-workflow-api</artifactId>
</dependency>
```

同一个后端应用需要提供 workflow 服务能力时，再引入 starter：

```xml
<dependency>
    <groupId>io.mango.platform.workflow</groupId>
    <artifactId>mango-workflow-starter</artifactId>
</dependency>
```

starter 的启用条件：

- classpath 中存在 `WorkflowDefinitionMapper`。
- `mango.workflow.enabled=true` 或未配置。
- 自动扫描 `io.mango.workflow.core.mapper`。
- 自动扫描 `io.mango.workflow.core` 和 `io.mango.workflow.starter`。

模块元数据位于 `mango-workflow-starter/src/main/resources/META-INF/mango/module.properties`：

```properties
module-name=mango-workflow
module-path=/workflow
```

常用 Java API：

| API | 用途 |
|-----|------|
| `WorkflowBusinessApplyApi.create()` | 创建业务申请记录。 |
| `WorkflowBusinessApplyApi.page()` | 查询申请分页。 |
| `WorkflowBusinessApplyApi.detail()` | 查询申请详情。 |
| `WorkflowBusinessApplyApi.history()` | 按业务类型和业务主键查询历史申请。 |
| `WorkflowBusinessApplyApi.latestProgress()` | 查询单个或批量业务单据的最新申请进度。 |
| `WorkflowBusinessApplyApi.latestByBusinessKeys()` | 批量查询业务主键对应的最新申请。 |
| `WorkflowBusinessApplyApi.findByProcessInstance()` | 仅供可信内部事件按流程实例读取关联申请和当前任务。 |
| `WorkflowBusinessProcessApi.latestByBusinessKeys()` | 业务列表补充流程状态时使用的窄接口。 |
| `WorkflowDefinitionApi.ensurePublished()` | 业务模块内置流程定义时，幂等确保流程已发布。 |
| `WorkflowProcessApi.start()` | 发起流程实例。 |
| `WorkflowProcessApi.withdraw()` | 同一租户内有权限的用户撤回运行中的业务审批流程。 |

业务模块只能依赖 `mango-workflow-api` 暴露的 `XxxApi`、Command、Query、VO、Enum 和事件 payload 契约。禁止业务模块注入或调用 `mango-workflow-core` 的 `IWorkflow*Service`、`Workflow*ServiceImpl`、`WorkflowEventPublisher`、`WorkflowDomainEvents` 等内部实现；本地单体由 `mango-workflow-starter` 的 Controller 承载 API Bean，远程调用由 `mango-workflow-starter-remote` 的 Feign client 承载 API Bean。

### 业务申请数据权限

`detail`、`history`、`latestProgress`、`byProcessInstance` 以及流程详情读取会在 Workflow 服务层统一执行业务数据权限校验，不再把 `workflow:business-apply:detail` 作为唯一保护。业务模块应在自己的业务表上实现 `WorkflowBusinessApplyDataPermissionProvider`，并用 `@WorkflowBusinessDataPermission(businessType = "...")` 声明负责的业务类型：

```java
@Component
@WorkflowBusinessDataPermission(businessType = "BUSINESS")
public final class BusinessWorkflowDataPermissionProvider
        implements WorkflowBusinessApplyDataPermissionProvider {
    public boolean supports(String businessType) {
        return "BUSINESS".equals(businessType);
    }

    public boolean canRead(WorkflowBusinessApplyAccessVO context) {
        // 在业务表校验当前用户的 owner、组织和租户范围。
        return businessQuery.canRead(context.getBusinessKey(), context.getTenantId(),
                context.getOrgId(), MangoContextHolder.userId());
    }
}
```

Workflow 只根据 `workflow_business_apply` 的持久化事实构造 `WorkflowBusinessApplyAccessVO`，不会直接访问业务表，也不信任请求参数中的租户或 owner。匹配的 Provider 均拒绝或缺少安全的租户/申请人上下文时，接口返回 `WorkflowCode.APPLY_ACCESS_DENIED`（HTTP/Java/Feign 语义一致）；批量进度接口会过滤无权记录。内部事件链路使用 `findByProcessInstance`，不套用用户态校验；其 HTTP 入口为 `INTERNAL`，不接受调用方提供的租户或 owner，外部用户仍只能调用受数据权限保护的 `byProcessInstance`。

创建申请字段：

| 字段 | 必填 | 含义 |
|------|------|------|
| `businessType` | 是 | 业务类型，最长 128。 |
| `businessKey` | 是 | 业务主键，最长 128。 |
| `applyCode` | 否 | 申请编号；为空时后端生成。 |
| `applyTitle` | 是 | 申请标题，最长 255。 |
| `applySummary` | 否 | 申请摘要，最长 1000。 |
| `processDefinitionId` | 否 | Mango 流程定义 ID。 |
| `processDefinitionKey` | 否 | 流程定义编码。 |
| `renderMode` | 否 | 渲染模式，默认 `DYNAMIC_FORM`。 |
| `applyPageKey` | 否 | 自定义申请页 key。 |
| `approvePageKey` | 否 | 自定义审批页 key。 |
| `formKey` | 否 | 表单 key。 |
| `formVersion` | 否 | 表单版本。 |
| `formJsonSnapshot` | 否 | 动态表单 JSON 快照。 |
| `formDataSnapshot` | 否 | 动态表单数据快照。 |
| `snapshotRef` | 否 | 业务快照引用，最长 255。 |
| `snapshotDigest` | 否 | 业务快照摘要，最长 128。 |
| `reapplyFromApplyId` | 否 | 重新申请来源申请 ID。 |
| `variables` | 否 | 流程变量。 |
| `extension` | 否 | 扩展配置。 |
| `filterAttributes` | 否 | 可筛属性数组（`[{key, values}]`），业务自定义键值，供任务列表精确过滤和消息内容使用；最多 20 个属性、单属性最多 50 个值，属性名以字母开头且只允许字母、数字、下划线、点和短横线，属性值不超过 255 字符。 |

发起流程字段：

| 字段 | 规则 | 含义 |
|------|------|------|
| `definitionId` | 和 `definitionKey` 至少传一个 | Mango 流程定义 ID。 |
| `definitionKey` | `definitionId` 为空时使用 | 按流程定义编码发起最新已发布流程。 |
| `businessKey` | 否 | 业务主键；为空时后端生成。 |
| `businessType` | 否 | 业务类型。 |
| `applyId` | 否 | 已创建的业务申请 ID。 |
| `renderMode` | 否 | 申请审批渲染模式。 |
| `applyPageKey` | 否 | 自定义申请页 key。 |
| `approvePageKey` | 否 | 自定义审批页 key。 |
| `snapshotRef` | 否 | 业务快照引用。 |
| `variables` | 否 | 发起表单变量。 |
| `selectedAssignees` | 否 | 发起人自选审批人，key 为节点 ID 或节点定义 key。 |

Java 调用示例：

```java
CreateWorkflowBusinessApplyCommand apply = new CreateWorkflowBusinessApplyCommand();
apply.setBusinessType("expense");
apply.setBusinessKey(String.valueOf(expenseId));
apply.setApplyTitle("费用报销审批");
apply.setProcessDefinitionKey("expense_reimbursement");
apply.setSnapshotRef("expense:" + expenseId);
apply.setVariables(Map.of("amount", amount, "deptId", deptId));

Long applyId = workflowBusinessApplyApi.create(apply).getData().getId();

StartWorkflowProcessCommand start = new StartWorkflowProcessCommand();
start.setDefinitionKey("expense_reimbursement");
start.setBusinessType("expense");
start.setBusinessKey(String.valueOf(expenseId));
start.setApplyId(applyId);
start.setVariables(apply.getVariables());
workflowProcessApi.start(start);
```

撤回运行中的业务审批时，调用方传 `applyId` 或 `processInstanceId`，至少填写一个，并提供非空 `reason`：

```java
WithdrawWorkflowProcessCommand withdraw = new WithdrawWorkflowProcessCommand();
withdraw.setApplyId(applyId);
withdraw.setReason("申请资料有误，重新提交");
WorkflowProcessWithdrawResultVO result = workflowProcessApi.withdraw(withdraw).getData();
```

撤回接口只要求操作人与申请属于同一租户，不再限制必须为原申请人；HTTP 权限码为 `workflow:process:withdraw`，具体哪些用户能看到并可操作由角色/列表数据权限控制。只有 `IN_APPROVAL` 可以首次撤回；已是 `WITHDRAWN` 时返回 `idempotent=true` 的成功结果，不重复删除实例、写流水或发布事件；草稿、待提交、通过、驳回、取消和终止等状态返回明确失败。成功后 Flowable 运行实例结束，申请和表单实例状态改为 `WITHDRAWN`，当前任务快照清空，并依次发布 `workflow.process.withdrawn` 与 `workflow.process.ended`。Workflow 只维护审批申请状态，业务单据是否允许撤回、业务状态迁移、快照恢复和重复消费仍由业务模块负责。

### 3.1 业务模块使用指南

业务模块通常只接入 `mango-workflow-api`，通过 Java API 发起流程、查询进度和订阅事件；只有承载 workflow 运行时的应用才接入 `mango-workflow-starter`。

典型接入步骤：

| 步骤 | 业务模块动作 | Workflow 入口 |
|------|--------------|---------------|
| 1 | 保存业务主表、明细、附件关系和业务快照引用 | 业务模块自有 service |
| 2 | 创建业务申请记录并发起流程实例 | `WorkflowProcessApi.startBusinessWorkflow()` / `POST /workflow/processes/start-business` |
| 3 | 业务列表批量展示审批状态、当前处理人和候选人 | `WorkflowBusinessApplyApi.latestProgress(businessType, businessKeys)` / `POST /workflow/business-applies/progress/latest-batch` |
| 4 | 审批页办理任务后立即刷新页面状态 | `POST /workflow/tasks/complete-result`、`reject-result`、`save-result`、`claim-result`、`unclaim-result` |
| 5 | 兼容旧代码时手工创建申请后发起流程 | `WorkflowBusinessApplyApi.create()` + `WorkflowProcessApi.start()` |
| 6 | 业务后台异步回写通过、驳回、当前节点或通知摘要 | 订阅 workflow 领域事件 |

业务模块推荐保存的关联字段：

| 字段 | 来源 | 用途 |
|------|------|------|
| `businessType` | 业务模块定义 | 区分业务类型，事件订阅和流程查询都依赖它。 |
| `businessKey` | 业务主键或业务编号 | 连接业务单据和 workflow 申请/流程。 |
| `applyId` | `WorkflowBusinessApplyApi.create()` 返回 | 查询申请详情、进度和历史记录。 |
| `processInstanceId` | `WorkflowProcessApi.start()` 返回 | 排查流程运行时、幂等回写和审计。 |
| `snapshotRef` | 业务模块定义 | 审批时读取稳定业务快照，避免审批中业务数据漂移。 |

业务模块不应直接查询 `workflow_business_apply`、`workflow_business_apply_current_task` 或 Flowable 运行时表，也不应依赖 workflow core service 读取这些数据。列表页使用批量进度 API，详情页使用申请/任务详情 API，办理动作使用 result API 返回的快照；这样租户、数据权限、候选人和分页规则都由 workflow 模块统一处理。

`POST /workflow/processes/start-business` 一次完成申请创建和流程发起，返回 `applyId`、`processInstanceId`、`processStatus`、第一个当前任务、`claimStatus`、`candidateUsers`、`candidateGroups` 和 `currentTasks`。业务侧已有申请记录创建逻辑时，仍可保留 `WorkflowBusinessApplyApi.create()` + `WorkflowProcessApi.start()` 兼容模式。

### 3.2 审批人来源与多人审批方式

审批节点把审批人来源解析成“用户集合”，再按 `approvalMode` 生成运行时任务：

| 来源 | 任务生成方式 |
|------|--------------|
| `SPECIFIED_USER` 多个用户 | 每个用户一条任务（多实例） |
| `SPECIFIED_ROLE`、`SPECIFIED_POST`、`SPECIFIED_ORG`、`ORG_LEADER`（指定组织） | 节点进入时把候选组展开为当前租户启用成员，每个成员一条任务（多实例） |
| `INITIATOR_SELECT` 多选、`FORM_USER` 多值 | 每个所选用户一条任务（多实例） |
| `assignmentMode=AUTO` | 不展开，按 `autoAssignmentStrategy` 从候选集派出一个办理人 |

`approvalMode` 对展开后的任务集生效：

- `OR_SIGN`：任一人完成后节点通过，其余任务以 `MI_END` 自动取消。
- `COUNTERSIGN`：按 `passRatio` 计算所需通过人数，默认 100% 即全部通过。
- `SEQUENTIAL`：按 `userId` 升序依次生成任务，前一人完成后才到达下一人。

展开发生在流程进入节点时，不在定义发布时固化：角色、岗位、组织成员变化对下一次进入该节点立即生效，不需要重新发布流程定义。展开结果为空时走节点 `emptyAssigneeStrategy`（默认转管理员），不会返回空集合让多实例节点静默通过。

多人审批方式只影响新进入该节点的流程实例。已发布流程定义里的 BPMN 不会重算，升级后重新发布定义才会按本规则生成任务。

### 3.3 参与关系与自动派单

参与关系 API 从 `MangoContextHolder` 取得 `tenantId`、`userId` 和 `memberId`，客户端不能覆盖租户。`access` 判断当前登录用户对 `processKey + businessKey` 是否有只读参与事实；`my` 提供有界分页，按最近参与时间和业务坐标稳定排序。参与类型包括 `INITIATOR`、`CURRENT_ASSIGNEE`、`COMPLETED_HANDLER` 和 `BUSINESS_PARTICIPANT`。历史参与人只能读取业务参与事实，不能因此获得认领、审批、驳回、退回或转办权限，任务操作仍由当前 assignee/candidate 校验。

业务启动命令可携带完整 `participantUserIds` 集合，也可调用 `POST /workflow/participations/business` 进行完整替换。Workflow 会先验证所有用户属于当前租户、账号和成员均启用且未离职，任何一个无效用户都会使整次声明零写入；不得用 username 代替授权身份。

审批节点配置 `assignmentMode` 缺失时按 `CLAIM` 兼容。设置为 `AUTO` 后，运行时从指定用户、角色、岗位、组织或组织主管展开当前租户有效成员，直接在节点事务内设置 assignee。`autoAssignmentStrategy` 缺失时按 `ROUND_ROBIN` 兼容；可为内置策略 `ROUND_ROBIN`、`LEAST_TASKS`、`AFFINITY`、`NODE_AFFINITY`、`TOTAL_TASKS`，或业务实现 `WorkflowAutoAssignmentStrategyProvider` 后声明的自定义策略码（内置编码保留，不允许自定义覆盖）。`ROUND_ROBIN` 只在轮询选中时推进 `last_assigned_user_id` 游标；`NODE_AFFINITY` 的亲和命中（实例/业务键/亲和键）是定向派单，不修改游标，只有无命中后的轮询兜底或平手轮询才推进。`LEAST_TASKS` 批量统计当前租户 `ACT_RU_TASK` 活动任务数（避免按候选人 N+1 查询），最少者唯一则选中，并列时按 `workloadTieBreaker`（默认 `ROUND_ROBIN`，可配 `RANDOM`）处理。`AFFINITY` 优先选择同一流程实例最近完成任务且仍在候选集中的用户，未命中时回退 `LEAST_TASKS`。`TOTAL_TASKS` 按累计有效工作量选择最少者：`workloadScope` 支持 `ALL`（默认，全部流程）、`PROCESS_DEFINITION`、`NODE`，分别可用 `workloadProcessDefinitionKey` / `workloadNodeKey` 指定范围，缺省时流程范围取当前实例的流程定义 Key、节点范围取当前节点 Key；`workloadDefinition` 支持 `COMPLETED_TASK`（默认，`workflow_task_record.action=COMPLETE` 按记录去重）和 `COMPLETED_PROCESS`（`workflow_process_participant.participant_type=COMPLETED_HANDLER` 按流程实例去重）；平手按 `workloadTieBreaker`（默认 `ROUND_ROBIN`，可配 `RANDOM`）。`ROUND_ROBIN` 平手推进游标，`RANDOM` 不推进。`NODE_AFFINITY` 优先选择同一节点最近处理过任务且仍在候选集中的用户；复用范围由 `nodeAffinityScope` 控制，缺失时按 `PROCESS_INSTANCE` 兼容，只查当前流程实例。`BUSINESS_KEY` 先查当前实例，再查同一 `businessType + businessKey` 的其他实例；`AFFINITY_KEY` 再向前查同一 `affinityKey` 的全部历史实例。`affinityKey` 由业务在创建申请或发起流程时传入，表示跨提交保持不变的稳定聚合键（例如项目 ID，不要带版本号），按 `tenant + businessType` 隔离，创建后不可修改。跨实例查询先取最近实例、再取该实例内最近办理人，最多回溯最近 200 条记录；历史办理人不在当前候选集时继续向前回溯。三层都无有效候选、或流程未登记申请中心时，按 `nodeAffinityFallback` 回退：`CLAIM`（默认，待领取）、`ROUND_ROBIN`、`RANDOM`、`LEAST_TASKS`。自动派单审计记录 `nodeAffinityScope`、`nodeAffinityHit`（`PROCESS_INSTANCE`/`BUSINESS_KEY`/`AFFINITY_KEY`/`FALLBACK`）和 `nodeAffinityFallback`，便于回查命中层级。自动派单写 `AUTO_ASSIGN` 记录时，`operator_id`/`operator_name` 记录本次派单的真实承办人（`variables_json.assigneeUserId` 同值），不是触发节点进入的发起人或上一步办理人；流转记录接口按该字段返回 `operatorName`，业务页面显示“自动派单 · 承办人”。`NODE_AFFINITY` 且 `nodeAffinityFallback=CLAIM` 时，候选集为空仍保留角色候选组并进入待领取，流程继续推进；其它策略或回退值在候选为空时返回 `AUTO_ASSIGN_NO_CANDIDATE`，不转 admin，流程推进和状态更新一起回滚。 候选集为空时 `TOTAL_TASKS` 同样返回 `AUTO_ASSIGN_NO_CANDIDATE`并回滚。业务 SPI 扩展点位于 `mango-workflow-api` 的 `WorkflowAutoAssignmentStrategyProvider`（`strategyCode()` + `select(WorkflowAutoAssignmentContext)`，上下文包含租户、流程实例/定义、任务、业务键、候选集合和变量）。单体部署把 Provider 声明为同一应用内的 Spring Bean；微服务部署把 Provider 作为 workflow 服务宿主侧的扩展包/自动配置 Bean 加载（接口在 `mango-workflow-api`，业务 BFF 不能跨进程直接注入 Bean）。返回值必须是当前候选集内的稳定 `userId`；Provider 缺失、抛出异常、返回空或非候选时统一回落 `ROUND_ROBIN`，不绕过候选、出勤、租户和权限校验。

### 3.4 设计器候选数据 Provider

流程定义设计器通过 `GET /workflow/definitions/designer-options` 一次加载用户、角色、岗位、组织树和字典类型。接口只要求 `workflow:definition:query`，客户端不传 `tenantId`，也不需要给 Workflow 菜单追加 `system:*`、`authorization:*`、Identity 或 Org 权限。默认 `WorkflowPlatformApiDesignerOptionProvider` 使用当前可信上下文调用各平台模块的公共 Java API。

承载 Workflow 的应用可以注册自己的 `WorkflowDesignerOptionProvider` Bean；自动配置使用 `@ConditionalOnMissingBean`，自定义 Bean 会替换默认实现。Provider 必须自行保证当前租户和数据范围，不得接受客户端租户标识。未配置 Provider 返回 `DESIGNER_OPTION_PROVIDER_MISSING`，任一上游加载失败返回 `DESIGNER_OPTION_LOAD_FAILED`；两种情况都不会伪装为空候选成功。

该 Provider 的 VO 只用于设计器展示，不能作为运行时任务授权事实。AUTO 派单仍由运行时候选目录重新验证稳定 `userId`、租户成员状态和候选范围。

#### 任务释放与改派

`POST /workflow/tasks/unclaim` 把任务交回本节点候选池，判据是承办人来源而不是 Flowable 的 `CLAIM_TIME_`：只有 `SELF_CLAIM`（本人认领）和 `AUTO_ASSIGN`（平台按轮询、最少任务、亲和或节点亲和派单）可以释放。角色、岗位、组织等审批人按人展开（`CANDIDATE_EXPAND`）、流程定义指定、发起人选择、表单指定、转办接手、管理员改派、退回指定和空办理人兜底都属于「平台已指定到具体人」，不支持自助释放，失败提示会说明来源原因，并在节点启用转办时追加"如需移交请使用转办"。

平台只回答两个问题：这个任务此刻能不能交回候选池（来源白名单，见 `releasable`）以及这个任务现在是谁的（`assigneeName`、`assigneeId`）。平台不判断「谁有资格发起释放」：能否调用由功能权限点 `workflow:task:unclaim` 控制，业务按钮按该权限点与 `releasable` 共同决定显隐。所以调用者不必是当前承办人——持有该权限点的运维或管理员可以把他人认领、平台派单的任务放回候选池，台账会同时记录实际操作人与原承办人（`originalAssignee`）。

释放只清空承办人并补齐当前候选人，不删除多实例子任务、不改审批人集合，所以会签和依次审批的计票口径不变。释放后的任务写入任务级标记 `mangoReleasedToPool`，运行时推进不再对它自动派单；节点再次进入会生成新任务，自动派单照常生效。释放前会按节点配置重新解析候选人，解析不出候选人时直接失败并保留原承办人，避免产生无人可领的任务。

管理员用 `POST /workflow/tasks/reassign` 处置承办人请假、调岗、离职或派错人：传 `targetUserId` 改派给具体人，传 `pool=true` 回收进候选池。接口只要求登录，服务端校验调用者是平台管理员（`admin` 账号或持有 `ROLE_ADMIN` 角色）或当前流程定义 `adminUsers` 中的流程管理员；普通用户不能改派他人任务。回收进池和释放共用同一条来源白名单，也不要求调用者是当前承办人；按人展开和指定类任务只能改派给具体人。改派要求当前租户启用成员，台账记录实际办理人和原承办人。转办、改派和退回指定都写入 `assignSource`，接手人不能再把这些任务放回池子。

平台写入 Flowable `ASSIGNEE_` 的值统一为登录用户名，无法解析用户名时回落用户 ID；历史数据里同时存在用户 ID 和用户名，读取侧仍按双形态解析。`GET /workflow/tasks/assignee-options` 按节点配置返回当前时候选成员，供转办和改派选择目标办理人，自动派单任务没有候选身份链也能拿到清单。

### 3.5 模板推送目标机构 Provider

流程模板页面只在打开“推送流程”弹窗后调用 `GET /workflow/templates/tenant-options`，接口使用 `workflow:template:push`，不在页面挂载时查询机构。默认 `WorkflowPlatformApiTemplateTenantOptionProvider` 通过 System 公共 Java API 读取启用机构，并只返回机构 ID、名称和编码；前端不调用 `/system/tenant/list`，也不需要 `system:tenant:list`。

承载 Workflow 的应用可以注册自定义 `WorkflowTemplateTenantOptionProvider` Bean；自动配置使用 `@ConditionalOnMissingBean`。Provider 缺失返回 `TEMPLATE_TENANT_OPTION_PROVIDER_MISSING`，上游失败返回 `TEMPLATE_TENANT_OPTION_LOAD_FAILED`，两种情况均不会伪装为空候选成功。

业务页面处理“审批通过”时有两种模式：

| 模式 | 入口 | 适合场景 |
|------|------|----------|
| 兼容模式 | `POST /workflow/tasks/complete` | 只关心任务完成成功，随后由列表或详情重新查询状态。 |
| 结果模式 | `POST /workflow/tasks/complete-result` | 完成任务后立即拿到刷新后的申请状态、当前节点、认领状态和候选人。 |

同一任务被并发或重复办理时，平台先按运行态任务和完成记录判定：任务已由其他审批人完成返回 `TASK_ALREADY_COMPLETED`；运行态任务不存在且没有完成记录时返回 `TASK_NOT_FOUND`。引擎在提交阶段出现并发冲突时，平台仅在该任务完成记录已落库的情况下转换为 `TASK_ALREADY_COMPLETED`；其它引擎异常继续抛出。业务侧按“任务已被其他审批人办理，请刷新后重试”提示，不再依赖捕获引擎外键异常。

业务模块订阅事件时，实现 `DomainEventSubscriber` 并按 `businessType` 过滤：

```java
package com.example.approval;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.mango.infra.event.api.DomainEvent;
import io.mango.infra.event.api.DomainEventSubscriber;
import io.mango.workflow.api.WorkflowEventTypes;
import io.mango.workflow.api.vo.WorkflowEventPayloadVO;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
public class ExpenseWorkflowEventSubscriber implements DomainEventSubscriber {

    private static final String BUSINESS_TYPE = "expense";
    private static final Set<String> SUPPORTED_EVENTS = Set.of(
            WorkflowEventTypes.TASK_ADVANCED,
            WorkflowEventTypes.PROCESS_COMPLETED,
            WorkflowEventTypes.PROCESS_REJECTED);

    private final ExpenseApprovalService expenseApprovalService;
    private final ObjectMapper objectMapper;

    public ExpenseWorkflowEventSubscriber(ExpenseApprovalService expenseApprovalService,
                                          ObjectMapper objectMapper) {
        this.expenseApprovalService = expenseApprovalService;
        this.objectMapper = objectMapper;
    }

    @Override
    public String eventType() {
        return "*";
    }

    @Override
    public void onEvent(DomainEvent event) {
        if (event == null
                || !SUPPORTED_EVENTS.contains(event.getEventType())
                || !BUSINESS_TYPE.equals(event.getBusinessType())) {
            return;
        }
        String businessKey = event.getBusinessKey();
        WorkflowEventPayloadVO payload = objectMapper.convertValue(event.getPayload(), WorkflowEventPayloadVO.class);
        if (WorkflowEventTypes.TASK_ADVANCED.equals(event.getEventType())) {
            expenseApprovalService.syncCurrentApprovalTask(businessKey, payload);
        } else if (WorkflowEventTypes.PROCESS_COMPLETED.equals(event.getEventType())) {
            expenseApprovalService.markApproved(businessKey, payload);
        } else if (WorkflowEventTypes.PROCESS_REJECTED.equals(event.getEventType())) {
            expenseApprovalService.markRejected(businessKey, payload);
        }
    }
}
```

事件订阅方使用 `WorkflowEventTypes` 判断类型，使用 `WorkflowEventPayloadVO` 解析 payload。不要引用 `io.mango.workflow.core.event.WorkflowDomainEvents` 或 `WorkflowEventPublisher`，这些类只属于 workflow 内部发布实现。

业务事件处理建议：

| 业务目标 | 使用事件 | 说明 |
|----------|----------|------|
| 同步首次或下一节点、当前办理人、待办摘要 | `workflow.task.advanced` | 发起流程并刷新首个任务快照后发布一次，后续节点在 `workflow_business_apply_current_task` 刷新后发布。 |
| 记录办理动作审计 | `workflow.task.completed` | 该事件只表示当前任务刚完成，不代表下一节点快照已刷新。 |
| 回写业务通过状态 | `workflow.process.completed` | 流程正常结束后发布。 |
| 回写业务驳回状态 | `workflow.process.rejected` | 流程被驳回后发布。 |
| 回写业务撤回状态 | `workflow.process.withdrawn` | 同租户内有权限的用户成功撤回运行中流程后发布，payload 包含撤回原因、操作人和 `ended=true`。 |
| 做流程结束清理 | `workflow.process.ended` | 驳回、撤回或终止都会触发。 |

事件订阅方应把 `eventId`、`processInstanceId + completedTaskId` 或 `businessType + businessKey + eventType` 作为幂等键，避免跨实例或跨服务投递时重复回写业务状态。

### 3.6 判定释放资格（任务列表与业务列表）

平台只给任务侧事实，「谁有资格发起释放」由调用方的功能权限决定。任务列表 `WorkflowTaskVO`（`/workflow/tasks/page-by-business-key`、`/detail`、`/todo` 等）与业务列表 `WorkflowBusinessApplyCurrentTaskVO` 都带同一组事实字段：

| 字段 | 出现在 | 语义 |
|------|--------|------|
| `releasable` | `WorkflowTaskVO` | 任务此刻能否交回候选池：有承办人且来源为 `SELF_CLAIM` 或 `AUTO_ASSIGN`。与调用者是谁无关，运维、管理员看到的同一个值。 |
| `releaseBlockedReason` | `WorkflowTaskVO` | 有承办人但不可释放时的任务侧原因（如「任务由他人转办给你…」）；可释放或无承办人时为 `null`。 |
| `unclaimable` | 两者 | 已废弃，等价于「`releasable` 且承办人是当前登录用户」，为 1.11.0 调用方保留一版，新代码读 `releasable` + `assigneeId`。 |
| `assignSource` | 两者 | 承办人来源。`SELF_CLAIM`（本人认领）、`AUTO_ASSIGN`（平台派单）可释放；`DEFINITION`、`RETURN_ASSIGN`、`REASSIGN`、`TRANSFER`、`INITIATOR_SELECT`、`FORM_USER`、`CANDIDATE_EXPAND`、`ADMIN_FALLBACK` 不可释放；未指派时为 `null`。 |
| `claimTime` | 两者 | 办理人获得任务的时间：本人认领为领取时间，平台派单为派单到达时间；未指派时为 `null`。 |

- `unclaimable` 的口径是「本人 + 来源白名单」，继续用于渲染「我的」释放按钮；要判断「这个任务能不能被释放」读 `releasable`，不要再叠加承办人判断。
- 字段随当前任务表一起读取，不产生额外查询；任务列表用 `left join workflow_business_apply_current_task`（`task_id` 唯一）取来源与领取时间，行数不变。释放、改派后按 `workflow.task.unclaimed`、`workflow.task.advanced` 事件刷新列表。
- 按钮渲染后任务可能已被改派，服务端仍会拒绝：按 `TASK_RELEASE_FORBIDDEN`（业务码 `417013`、平台码 `3663`）提示刷新，不要按成功处理。

`assign_source`、`claim_time` 由 Flyway `V6__workflow_business_apply_current_task_claim_state.sql` 加在 `workflow_business_apply_current_task` 上。升级前已存在的当前任务行这两列为 `NULL`，`releasable` 与 `unclaimable` 都返回 `false`（来源未知按不可释放处理）；任务再次刷新或流转后补齐。

「一个任务一行」不再只靠应用逻辑保证：`V7__workflow_business_apply_current_task_unique_key.sql` 先清理重复行（同 `tenant_id` + `task_id` 保留 `updated_at` 最新的一行，`updated_at` 相同保留 `id` 最大的一行；`task_id` 为空的行不参与清理），再加唯一键 `uk_workflow_business_apply_current_task (tenant_id, task_id)`，因此上面的 `left join` 不会把同一任务翻倍。迁移对老版本当前任务表（没有 `task_id` 列）自动跳过，重复执行不会失败。

## 4. 前端接入

安装前端包：

```bash
pnpm add @mango/workflow
```

管理后台需要注册页面时，从 `@mango/workflow` 的 `admin-pages` 子入口导入注册函数：

```ts
import { registerMangoWorkflowAdminPages } from '@mango/workflow/admin-pages';

registerMangoWorkflowAdminPages();
```

公开导出：

| 导出 | 标识 | 用途 |
|------|------|------|
| `WorkflowDefinitionView` | `admin-pages` | 流程定义管理页。 |
| `WorkflowTemplateView` | `admin-pages` | 流程模板管理页。 |
| `WorkflowTaskListView` | `admin-pages` | 待办、已办、抄送任务列表页。 |
| `WorkflowTaskDetailView` | `admin-pages` | 任务详情和审批处理页。 |
| `WorkflowStartProcessView` | `admin-pages` | 发起流程页。 |
| `WorkflowCustomApplyView` | `admin-pages` | 自定义申请页。 |
| `RuntimeFormRenderer` | `business-component` | 动态表单运行时渲染组件。 |
| `WorkflowProgressTree` | `business-component` | 审批进度树。 |
| `WorkflowApprovalTimeline` | `business-component` | 审批时间线。 |
| `WorkflowNodeTimeline` | `business-component` | 节点时间线。 |
| `api/workflow` | `api-client` | workflow HTTP API 封装。 |
| `workflowFormConfig` | `business-component` | workflow 表单配置。 |
| `components/runtimeForm` | `business-component` | 运行时表单组件导出。 |
| `components/businessApply` | `business-component` | 业务申请组件导出。 |
| `components/businessApproval` | `business-component` | 业务审批组件导出。 |

`WorkflowApprovalTimeline` 只展示操作人、动作（`actionName`）、意见等可读字段，不渲染内部 `taskDefinitionKey`；节点名称请用 `taskName` 或 `WorkflowNodeTimeline`。

页面注册 key：

| 页面 key | 用途 |
|----------|------|
| `workflow/definition/index` | 流程定义管理。 |
| `system/workflow-definition/index` | 兼容流程定义管理入口。 |
| `workflow/template/index` | 流程模板管理。 |
| `workflow-template/index` | 兼容流程模板管理入口。 |
| `workflow/task/todo/index` | 待办任务。 |
| `workflow/task/initiated/index` | 已发起任务列表入口。 |
| `workflow/task/done/index` | 已办任务。 |
| `workflow/task/copied/index` | 抄送任务。 |
| `workflow/task-list/index` | 通用任务列表。 |
| `workflow/task/detail/index` | 任务详情。 |
| `workflow/start-process/index` | 发起流程。 |
| `workflow/custom-apply/index` | 自定义申请。 |

额外前端路由：

| 路由 | 组件 key | 权限码 |
|------|----------|--------|
| `/workflow/task/detail` | `workflow/task/detail/index` | `workflow:task:detail` |
| `/workflow/custom-apply` | `workflow/custom-apply/index` | `workflow:custom-apply` |

## 5. 资源注入

工作流默认分类、模板分类、设计器节点和内置业务流程定义通过 `mango-resource` 注入，不在 Flyway 中写业务配置数据。`BOOTSTRAP_REQUIRED` 声明在 Runtime 前完成；Runtime 不再执行阻断启动的流程定义发布。资源文件放在：

```text
mango-workflow-starter/src/main/resources/META-INF/mango/resources/workflow-common-definition.yml
mango-workflow-starter/src/main/resources/META-INF/mango/resources/workflow-common-domain.yml
```

`workflow` 作为资源消费者提供以下处理器：

| 资源类型 | 落库表 | 合并键 |
|----------|--------|--------|
| `WORKFLOW_CATEGORY` | `workflow_category` | `tenantId + categoryCode` |
| `WORKFLOW_TEMPLATE_CATEGORY` | `workflow_template_category` | `tenantId + categoryCode` |
| `WORKFLOW_NODE_DEFINITION` | `workflow_node_definition` | `tenantId + nodeDefinitionCode` |
| `WORKFLOW_DEFINITION` | `workflow_definition` | `tenantId + definitionKey` |

`workflow` 作为资源提供方还会向其它模块注入：

| 资源类型 | 目标模块 | 声明入口 | 内容 |
|----------|----------|----------|------|
| `BUSINESS_DOMAIN` | `domain` | `workflow-common-domain.yml` | 工作流业务域 |
| `MESSAGE_TEMPLATE` | `notice` | `WorkflowMessageTemplateResourceProvider` | `workflow.task.assigned`、`workflow.process.completed`、`workflow.process.rejected` |

通知模板通过 Java `ResourceProvider` 声明，字段契约以 `mango-notice` 的 `MESSAGE_TEMPLATE` 说明为准。工作流节点只发布 `NoticeSendEvent`，由 notice 本地或远程 starter 在事务提交后发送，通知失败不阻断流程主链路。

通用约束：

| 字段 | 类型 | 必填 | 含义 |
|------|------|------|------|
| `id` | `STRING` | 是 | 资源稳定 ID，使用雪花 ID 字符串。 |
| `version` | `INT` | 是 | 资源版本，声明内容升级时递增。 |
| `biz-key` | `STRING` | 是 | 资源业务键，例如 `workflow.node.approval`。 |
| `target-module` | `STRING` | 是 | 固定为 `workflow`。 |

删除规则：

| 操作 | 行为 |
|------|------|
| `disable` | 将目标资源 `status` 更新为 `0`。 |
| `delete` | 物理删除目标资源行。 |

### 5.1 WORKFLOW_CATEGORY

`WORKFLOW_CATEGORY` 用于初始化流程分类。

| 字段 | 类型 | 必填 | 含义 |
|------|------|------|------|
| `categoryId` | `LONG` | 否 | 流程分类稳定 ID，不填时使用资源 ID。 |
| `tenantId` | `LONG` | 否 | 租户 ID，默认 `1`。 |
| `categoryCode` | `STRING` | 是 | 分类编码，租户内唯一。 |
| `categoryName` | `STRING` | 是 | 分类名称。 |
| `domainCode` | `STRING` | 否 | 业务域编码，默认 `COMMON`。 |
| `sort` | `INT` | 否 | 排序号，默认 `0`。 |
| `status` | `INT` | 否 | `1` 启用，`0` 禁用，默认 `1`。 |
| `remark` | `STRING` | 否 | 备注。 |

### 5.2 WORKFLOW_TEMPLATE_CATEGORY

`WORKFLOW_TEMPLATE_CATEGORY` 用于初始化流程模板分类。

| 字段 | 类型 | 必填 | 含义 |
|------|------|------|------|
| `categoryId` | `LONG` | 否 | 模板分类稳定 ID，不填时使用资源 ID。 |
| `tenantId` | `LONG` | 否 | 租户 ID，默认 `1`。 |
| `parentId` | `LONG` | 否 | 父分类 ID。 |
| `categoryCode` | `STRING` | 是 | 模板分类编码，租户内唯一。 |
| `categoryName` | `STRING` | 是 | 模板分类名称。 |
| `icon` | `STRING` | 否 | 前端图标标识。 |
| `sort` | `INT` | 否 | 排序号，默认 `0`。 |
| `status` | `INT` | 否 | `1` 启用，`0` 禁用，默认 `1`。 |
| `remark` | `STRING` | 否 | 备注。 |

### 5.3 WORKFLOW_NODE_DEFINITION

`WORKFLOW_NODE_DEFINITION` 用于初始化流程设计器可选节点定义。

| 字段 | 类型 | 必填 | 含义 |
|------|------|------|------|
| `nodeDefinitionId` | `LONG` | 否 | 节点定义稳定 ID，不填时使用资源 ID。 |
| `tenantId` | `LONG` | 否 | 租户 ID，默认 `1`。 |
| `nodeDefinitionCode` | `STRING` | 是 | 节点定义编码，租户内唯一。 |
| `nodeType` | `STRING` | 是 | 节点类型，例如 `APPROVAL`、`SERVICE`。 |
| `nodeName` | `STRING` | 是 | 节点名称。 |
| `categoryCode` | `STRING` | 是 | 节点分类编码。 |
| `categoryName` | `STRING` | 是 | 节点分类名称。 |
| `description` | `STRING` | 否 | 节点说明。 |
| `bpmnType` | `STRING` | 是 | BPMN 节点类型。 |
| `executionType` | `STRING` | 是 | 执行类型。 |
| `color` | `STRING` | 否 | 前端展示颜色。 |
| `icon` | `STRING` | 否 | 前端图标标识。 |
| `propertySchema` | `JSON` | 否 | 节点属性 Schema。 |
| `defaultProperties` | `JSON` | 否 | 节点默认属性。 |
| `sort` | `INT` | 否 | 排序号，默认 `0`。 |
| `status` | `INT` | 否 | `1` 启用，`0` 禁用，默认 `1`。 |

### 5.4 WORKFLOW_DEFINITION

`WORKFLOW_DEFINITION` 用于初始化业务内置流程定义。Bootstrap Resource 处理器会按 `tenantId + definitionKey` 幂等创建或更新流程定义，把 `designerJson` 转换为 BPMN，并通过 `WorkflowDefinitionService.ensurePublished()` 真实发布到 Flowable；内容未变化的重入不会新增部署或版本。

声明同步创建的分类、流程定义与流程版本主键由 `tenantId + 领域/分类/流程编码/版本号` 派生（见 `PortableResourceIds#stable`），同名声明在空白库上回放得到相同主键，因此冷基线比对不会因主键变化而失败。Flowable 生成的 `deployment_id` 与 `process_definition_id`、以及记录本次发布时刻的 `last_deploy_time`、`publish_time` 属于引擎运行时数据，基线比对前会改写成稳定占位值；它们不作为声明内容比较。声明只负责创建或更新自身定义的流程，不支持通过声明改写已存在流程定义的主键或版本主键。

| 字段 | 类型 | 必填 | 含义 |
|------|------|------|------|
| `tenantId` | `LONG` | 否 | 租户 ID，默认 `1`。 |
| `domainCode` | `STRING` | 是 | 业务域编码。 |
| `categoryCode` | `STRING` | 是 | 流程分类编码。 |
| `categoryName` | `STRING` | 是 | 流程分类名称。 |
| `categorySort` | `INT` | 是 | 流程分类排序。 |
| `categoryRemark` | `STRING` | 否 | 流程分类备注。 |
| `orgId` | `LONG` | 否 | 所属组织 ID。 |
| `adminUsers` | `LIST` | 否 | 流程管理员用户名列表。 |
| `startEntryVisible` | `BOOLEAN` | 否 | 启动入口是否可见，默认 `true`。业务内嵌流程可设置为 `false`。 |
| `icon` | `STRING` | 否 | 流程图标。 |
| `definitionKey` | `STRING` | 是 | 流程编码，租户内唯一。 |
| `definitionName` | `STRING` | 是 | 流程名称。 |
| `designerJson` | `JSON` / `FILE` / `STRING` | 是 | 设计器 JSON 内容。`FILE` 只支持 `classpath:` 位置。 |
| `formCode` | `STRING` | 否 | 表单编码。 |
| `formJson` | `JSON` / `FILE` / `STRING` | 否 | 动态表单 JSON 配置。`FILE` 只支持 `classpath:` 位置。 |
| `remark` | `STRING` | 否 | 备注。 |

## 6. 数据权限

流程定义管理已接入角色数据权限。分页、已发布分页、详情、发布版本列表、发布版本详情，以及依赖详情读取的编辑、删除、状态调整、撤回和发布操作，都会按 `workflow:definition:list` 解析当前角色的数据范围。

字段映射：

| 数据权限语义 | workflow 映射 |
|--------------|---------------|
| 表名 | `workflow_definition` |
| 本人 | `created_by` |
| 组织、本人成员主部门、本人主部门及下级 | `org_id` |
| 租户 | `tenant_id` |

未安装授权数据权限能力时，workflow 保持原查询行为；安装后由 `DataScopeApplier` 追加本人、指定组织、本人主部门或本人主部门及下级范围条件，并校验 `workflow_definition` 存在当前规则需要的映射字段。租户隔离仍由 persistence 租户插件处理。

`workflow-common-role-data-scope.yml` 以 `SYNC_ONCE` 为租户 `1` 的 `ROLE_ADMIN` 初始化 `workflow:definition:list = ALL`，属正式资源，不依赖 demo 开关（全新库在 `demo-enabled=false` 下同样生效）。该规则只作用于租户内的流程定义管理数据范围；不会影响 `startEntryVisible`，该字段仍只控制审批管理的发起流程入口。若管理员已经维护过该数据范围，后续同步会保留运行时配置。

## 7. 快速开始

1. 后端引入 `mango-workflow-api`；Workflow 服务再引入 `mango-workflow-starter`。
2. 前端安装 `@mango/workflow` 并注册管理页面；确认 `AUTH_MENU` 已同步。
3. 创建并发布流程；内置流程使用 `WORKFLOW_DEFINITION`，不要在 Runtime 初始化代码中调用 `ensurePublished()`。
4. 业务先保存单据、附件和快照，再调用 `WorkflowBusinessApplyApi.create()` 与 `WorkflowProcessApi.start()`。
5. 列表用 `latestByBusinessKeys()` 批量补充状态；审批页用任务详情和 `*-result` 接口刷新状态。

### 启动入口可见性

流程定义支持 `startEntryVisible` 启动入口可见性，默认 `true`，保持既有流程可在审批管理“发起流程”入口展示。业务内嵌流程可以设置为 `false`，用于声明流程不能脱离业务对象独立发起。

- `startEntryVisible=true`：出现在审批管理发起流程列表，可由通用发起页启动。
- `startEntryVisible=false`：不出现在审批管理发起流程列表，也不作为通用发起入口展示。
- 业务页面或业务服务仍可通过 `WorkflowBusinessApplyApi.create()` 和 `WorkflowProcessApi.start()` 按 `definitionKey`、`businessType`、`businessKey` 发起流程。
- 管理端流程定义、版本、发布、启停、任务流转和业务上下文发起不受隐藏入口影响。
- 启动入口可见性不是权限控制；业务模块仍需校验业务发起权限、业务状态、快照和幂等。

### 6.1 按业务类型查询任务的范围规则（业务主键、多业务类型、流程定义、申请关键字与可筛属性可选）

`POST /workflow/tasks/page-by-business-key` 用于业务列表按业务类型读取全部任务；`businessKeys` 可选，传入时只返回这些业务主键的数据。返回在途、已办理和已终止任务，一行对应一个任务。数据范围分三层：

| 层 | 规则 |
|----|------|
| 租户 | 取 `workflow_business_apply.tenant_id`，SQL 层强制；缺少租户上下文直接报错 |
| 接口权限码 | `workflow:task:list`，保证只有本人范围权限的用户也能使用 |
| 数据范围 | 由平台数据范围配置决定，资源码 `workflow:task:list`：`SELF`（默认，含未配置）= 办理人是当前用户或当前用户是候选人或候选组匹配；`ALL` = 不做行级过滤，但服务端仍校验 `workflow:task:all` 权限码；`ORG` = 处理人所在组织命中配置的部门集合（可叠加「含本人」），部门集合为空且不含本人时不返回任何任务 |

约束：

- `businessType` 必填（与 `businessTypes` 至少传一个）；`businessKeys` 可选，不传或为空表示不限业务主键，数量不设上限。平台以一条只读 SQL 完成过滤、排序和分页。
- `businessTypes` 可选：业务类型集合（最多 20 个），用于一个列表同时展示多个业务类型。集合非空时按 `in` 匹配且 `businessType` 被忽略，两者都为空时以 `业务类型不能为空` 拒绝；只传 `businessType`、传空集合、不传新字段三种情况的 SQL 与 1.12.0 完全一致。申请属性子查询（`workflow_business_apply_attribute`）与主条件共用同一业务类型口径。
- `processDefinitionKeys` 可选：按 `workflow_business_apply.process_definition_key` 精确匹配（最多 100 个），null 或空集合表示不限流程定义；与 `businessTypes` 同时传时取交集。业务类型（业务域）、流程定义（同一业务域下的流程变体）、`taskDefinitionKeys`（节点）、`businessKeys`（业务对象）是四个粒度，互不替代。
- `applyAttributeFilters` 可选：按业务在申请上登记的 `filterAttributes` 精确收窄，条件之间为「且」、同一条件的多个值为「或」，最多 10 个条件、单条件最多 50 个值；没有该属性的申请不匹配。属性过滤与 `businessKeys`、`applyKeyword`、状态、时间和分页在同一条 SQL 内完成，`total` 仍是过滤后的真实任务数，不需要调用方先枚举业务主键。
- `applyTimeBegin` / `applyTimeEnd`：按申请创建时间（`workflow_business_apply.created_time`）闭区间过滤，与任务创建/处理时间互不影响。
- 不传 `page` / `size` 时按 `mango.workflow.task-query.unpaged-max-rows` 一次性返回，`total` 始终是过滤后的真实总数，用 `list.size() < total` 判断是否需要改用分页。
- 部门档（`ORG`）由平台数据范围配置下发，业务**不传部门参数**：前端传什么就能查到什么是一个越权入口，所以范围只由服务端按登录人解析。部门集合按配置里的组织项匹配，处理人归属取 `tenant_member_org`（人调岗后跟着新部门走），不展开子部门；未领取任务只在「当前用户是候选人或候选组匹配」时命中，未领取且非候选的任务不属于任何人的待办。
- `deptIds` 已废弃：传非空值会被拒绝（`deptIds 已废弃，请通过数据范围配置部门档`），保留字段只为让存量调用方在上线时立刻看到失败而不是静默按本人范围查询。`scope=ORG` 同样拒绝并提示改用数据范围配置。
- 数据范围配置为「全部」但当前用户没有 `workflow:task:all` 时，平台退化成本人范围并记一条 WARN，避免只配了列表权限的用户看到全租户任务；`TENANT` / `CUSTOM` 两种模式在本接口一律退化成本人范围并记 WARN（不做静默放开，也不让列表页 500）。
- `scope=ALL` 表示调用方明确要跨人视图，服务端仍校验 `workflow:task:all`，缺少权限返回 `TASK_QUERY_FORBIDDEN`。
- 业务申请可见性只在传入 `businessKeys` 且业务模块注册了 `WorkflowBusinessApplyDataPermissionProvider` 时参与收窄；不传 `businessKeys` 时不做逐申请 Provider 过滤，范围由租户、`scope` 和权限码决定。未注册 Provider 时本接口不做"申请人本人"兜底，因为该兜底属于按 ID 读详情的语义，与批量管理视图不兼容。
- 排序 `NULL` 归尾：`endTime`、`claimTime` 为空的任务在 `asc` 和 `desc` 下都排在最后。`claimTime` 与列表展示值同口径：任务无 `ACT_HI_TASKINST.CLAIM_TIME_` 时（平台派单任务）取 `workflow_business_apply_current_task.claim_time` 快照参与排序。
- `returned` 表示该申请是否发生过退回（依据 `workflow_task_record.action = 'RETURN'`）。退回不改变 `apply_status`，因此"退回待修改"用 `applyStatus=IN_APPROVAL + returned=true` 表达，不新增平台状态值。
- `lastReturnAt` / `lastReturnTarget` 表示该申请最近一次退回的时间和目标节点，取自最新一条 `RETURN` 动作记录的 `variables_json.targetTaskDefinitionKey`。
- `cancelCause` 是机器可读的原因：`CANCELED` 任务恒有值（`REJECTED` = 所在申请被驳回、`WITHDRAWN` = 申请已撤回、`TERMINATED` = 流程已终止/取消、`OTHER` = 被牵连作废等其他终止），`DONE` 任务在该任务上有驳回/退回处理记录时也有值（`REJECTED` / `RETURNED`），其余状态为 `null`。`deleteReason` 保留引擎原始文案，只能用于排查，不能用于状态判断。
- 返回的 `status` 仍是三态（待办 / 已办 / 已终止），细分状态只在入参 `statuses` 里可用；需要「只查被驳回」就用 `statuses=[REJECTED]`，不必再自己过滤 `cancelCause`。
- 状态判定以**任务级处理记录**（`workflow_task_record.action in ('RETURN','REJECT','AUTO_REJECT')`）为唯一依据：驳回会删除整个流程实例，被牵连终止的任务同样带 `DELETE_REASON_`，只有任务上的处理记录能区分「我驳回了」和「被别人连带终止」。
- `statuses` 接受分组值和细状态值，多值取并集，null 或空集合表示不限：
  - 分组值：待办 → 仅待办细状态；已办 → `{COMPLETED, REJECTED, RETURNED}`；已终止 → `{WITHDRAWN, TERMINATED}`。
  - 细状态：`COMPLETED` = 正常办结（`END_TIME_` 非空且无 `DELETE_REASON_`）、`REJECTED` = 该任务上有驳回记录、`RETURNED` = 该任务上有退回记录、`WITHDRAWN` = 申请已撤回、`TERMINATED` = 流程终止（含申请被终止/取消，以及**他人驳回导致本任务被作废**）。
  - 五个细状态互斥且覆盖全量：`TERMINATED` 是「有 `DELETE_REASON_`、本人既没驳回也没退回、申请状态不是 `WITHDRAWN`」的兜底桶，因此任意一行任务恰好命中一个细状态，`statuses=[DONE, CANCELED]` 与不限状态的行集完全一致（集成测试用「六态计数之和 == 总数 + 两两行集不相交」钉住这条性质）。
- `statuses=[DONE]` 返回「本人办过」的任务：常规完成，外加**本人驳回或退回、随后流程实例被删除**的任务；本人未办理、被牵连终止的任务落在 `CANCELED` / `TERMINATED`，不会混进「已办理」。
- `assigneeIds` 接受业务 `user_id`：引擎 `ASSIGNEE_` 存的是用户名时，平台通过 `identity_user.username` 映射，并强制经 `tenant_member` 校验该用户属于任务所在租户，跨租户同名用户不会串号。
- `sortBy=claimTime` 在本接口的 SQL 层可排序（与引擎 API 不同），仍保持空值归尾；排序键用 `coalesce(ACT_HI_TASKINST.CLAIM_TIME_, workflow_business_apply_current_task.claim_time)`，平台派单任务按快照时间升降序正确翻转，不会因引擎认领时间为空全部落到 `ID_` 兜底。
- 本接口按行同时填充用户态字段 `claimable`、`unclaimable`、`releasable`：`releasable` 只取决于任务事实，`claimable`、`unclaimable` 取决于调用者，与 `scope` 取值无关（`scope=ALL` 时他人任务也会给出自己的 `claimable`，`unclaimable` 恒为 `false`）。`claimStatus=NONE` 表示未认领且候选用户、候选组都为空，即「当前无人可领」，与运行态任务详情一致。
- `applyKeyword` 可选：模糊匹配申请编号（`apply_code`）、申请标题（`apply_title`）、申请摘要（`apply_summary`）三列中的任意一列；输入里的 `%`、`_`、`\` 按字面匹配。它和 `keyword` 互不替代，可以同时传：`keyword` 只匹配任务名称和节点定义 Key。
- 业务需要按自己的业务字段（保函种类、受益人、版本状态等）精确多选筛选时，创建申请时通过 `filterAttributes` 登记键值，列表查询用 `applyAttributeFilters`；版本状态这类提交后会变化的值用 `PUT /workflow/business-applies/filter-attributes`（请求体传 `applyId` 与新的属性数组）整体覆盖刷新。属性按申请保存，同一业务键多轮申请各自保留自己的值，查 V2 的属性只返回 V2 的任务。属性由业务写入，平台不做业务表回读，业务漏更新会被筛选结果直接体现。
- 业务需要平台侧按自己的业务字段（保函种类、项目编号等）搜索时，在创建申请单时把可检索文本写进 `applySummary`，推荐 `名称：值，名称：值` 结构，例如 `保函种类：履约保函，项目编号：BH2026001`。摘要只在创建时写入、之后不再更新，提交后会变化的业务值不能依赖摘要搜索；需要多选精确筛选时继续使用 `businessKeys`。

引擎列名事实：历史任务表的创建时间是 `ACT_HI_TASKINST.START_TIME_`，不是 `CREATE_TIME_`；`CREATE_TIME_` 只存在于运行态 `ACT_RU_TASK`。修改该查询时要按历史表真实列名书写，H2 集成测试的建表语句已按真实列名固定。

该查询直接读取 Flowable 历史任务表 `ACT_HI_TASKINST`，并关联 `workflow_business_apply`、`workflow_task_record`、`ACT_HI_IDENTITYLINK`、`ACT_RU_IDENTITYLINK`。它是只读查询，不改引擎表结构；Flowable 升级后必须回归 `WorkflowTaskHistoryMapperIntegrationTest` 与引擎 API 结果的一致性。

引擎表只有 `TENANT_ID_`，没有 Mango 租户列 `tenant_id`，平台租户插件按 `act_*` 前缀跳过它们。租户收敛只依赖 `workflow_business_apply.tenant_id` 与 `a.process_instance_id = t.PROC_INST_ID_` 的关联，不要在 XML 里手写 `t.TENANT_ID_` 作为租户条件。租户插件启用时的回归入口是 `WorkflowTaskHistoryTenantIntegrationTest`。

### 6.2 按业务键读取审批流转记录

`POST /workflow/tasks/trace-by-business-key`（Java：`WorkflowTaskRuntimeApi#traceByBusinessKey`）返回某个业务键下全部流程实例的任务级流转记录，用于审批详情面板展示发起、认领、通过、退回、驳回和多轮退回历史。

`POST /workflow/tasks/activity-timeline-by-business-key`（Java：`WorkflowTaskRuntimeApi#activityTimelineByBusinessKey`）返回同一业务键下全部流程实例的**活动级**时间轴，数据来自 Flowable 历史活动表，因此包含网关与事件节点；`kind` 字段区分 `TASK`/`GATEWAY`/`EVENT`/`OTHER`，非人工活动的 `assignee` 为 null。它是流转记录的补充而不是替代：流转记录带处理人与动作，活动时间轴带完整路径。

| 项 | 规则 |
|----|------|
| 入参 | `businessType`、`businessKey` 必填；`operatorIds`、`deptIds`、`actions`、`beginTime`、`endTime` 可选，传空表示不过滤 |
| 接口权限 | `workflow:task:list`；不校验 `workflow:task:all` |
| 数据范围 | 无。不调用 `WorkflowBusinessApplyAccessChecker`，不回落"仅申请人"，不返回 `3645` |
| 租户 | 由租户插件注入 `tenant_id`；`workflow_business_apply` 侧显式按租户过滤 |
| 返回 | 扁平 `List<WorkflowTaskRecordVO>`，`processInstanceId` 为分组键；多实例全部返回，无 `latestOnly` |
| 排序 | `createdTime` 升序，同一时间按 `id` 升序 |
| 字段 | `id`、`processInstanceId`、`taskId`、`taskName`、`taskDefinitionKey`、`action`、`actionName`、`operatorId`、`operatorName`、`comment`、`createdTime`；`variables` 恒为 null |
| 空值 | 无记录、跨租户、流程未登记业务申请时返回空集合 |
| 上限 | 超过 `mango.workflow.task-query.unpaged-max-rows`（默认 2000）时以 `TASK_QUERY_INVALID` 失败，不静默截断 |
| 返回动作 | `START` / `CLAIM` / `UNCLAIM` / `COMPLETE` / `REJECT` / `RETURN` / `TRANSFER` / `ADD_SIGN` / `READ` / `WITHDRAW` / `AUTO_*` / `EVENT_NOTIFY`；撤回在读取端并入 `workflow_business_apply_status_log` 的 `WITHDRAW` 行 |
| 不返回 | 网关/条件分支节点（不在本表）、处理变量、审计列、业务字段 |

撤回（`WITHDRAW`）不写 `workflow_task_record`：读取时把 `workflow_business_apply_status_log` 中该实例的 `WITHDRAW` 行映射成同一 VO 并入时间轴，因此升级前已撤回的历史申请也能看到；`processDetail` 仍只读任务记录，行为不变。撤回是实例级动作，同一实例若存在多条 `WITHDRAW` 脏数据，只返回最早一条（`id` 为状态流水主键，稳定不变）。

`operatorIds` 同时匹配 `operator_id` 与经 `identity_user.username` 解析出的 `operator_name`，覆盖只写入名称的历史记录；`deptIds` 按 `workflow_business_apply.applicant_dept_id` 过滤整条流程实例，因此会整体排除不匹配的实例。三个集合参数传 null 或空集合表示不过滤。

`AUTO_ASSIGN` 记录的 `operatorId`/`operatorName` 是本次自动派单的真实承办人，因此按办理人过滤流转记录同时命中“自动派单”记录。

安全边界：本接口不做行级权限判定。持有 `workflow:task:list` 且知道业务键的账号可以读取该业务键全部流转记录与审批意见原文；本地注入 API 调用不经过 HTTP 过滤器。业务侧必须先完成自己的业务鉴权，并由服务端解析业务键。

## 7. 配置说明

配置写在应用的 `application.yml` 或对应环境配置文件中。

`mango.workflow.enabled` 控制 workflow starter 是否启用。默认启用。

正式资源与演示资源分开登记。生产环境默认只扫描 `META-INF/mango/resources/`；需要在空白开发或演示环境装载三条示例流程时，显式开启 Resource Registry 的 demo 扫描。

```yaml
mango:
  workflow:
    enabled: true
  resource:
    registry:
      demo-enabled: false
```

演示环境开启方式：

```yaml
mango:
  resource:
    registry:
      demo-enabled: true
```

演示声明位于 `META-INF/mango/demo/workflow-demo-definition.yml`，使用 `INIT_ONLY`，只在目标流程不存在时初始化，不覆盖用户后续维护的流程定义。

## 8. YAML 配置字段

| 配置 | 默认值 | 含义 |
|------|--------|------|
| `mango.workflow.enabled` | `true` | 是否启用 workflow 自动配置。为 `false` 时不注册 mapper、service、controller 和初始化器。 |
| `mango.resource.registry.demo-enabled` | `false` | 是否额外扫描 `META-INF/mango/demo/`。只在空白开发或演示环境开启。 |
| `mango.workflow.task-query.unpaged-max-rows` | `2000` | 按业务类型查询任务时不传分页参数的单次返回上限；超出部分调用方改用 `page` / `size` 拉取。 |

### 8.1 任务状态词表（按端点区分）

`WorkflowTaskVO.status` 在不同端点上的取值**不是同一套词表**，前端若在同一页面混读两个端点的数据，必须先按来源端点选映射表：

| 端点 | `status` 取值 | 来源 |
|------|---------------|------|
| `POST /workflow/tasks/page-by-business-key` | 枚举名：`TODO` / `DONE` / `CANCELED` | `WorkflowTaskBusinessQueryService` 写 `WorkflowTaskRuntimeStatus.name()` |
| `GET /workflow/tasks/todo` | 中文标签：`待办` | `WorkflowTaskRuntimeService` 写 `WorkflowTaskRuntimeStatus.TODO.getLabel()` |
| `GET /workflow/tasks/done` | 中文标签：`已办` / `已终止` | 同上，`DONE.getLabel()` / `CANCELED.getLabel()` |

`cancelCause` 的可用范围也不同：

| 端点 | `cancelCause` |
|------|---------------|
| `page-by-business-key` | 有值。`CANCELED` 恒有值；`DONE` 仅在本人驳回/退回（`REJECTED` / `RETURNED`）时有值；`TODO` 为 `null` |
| `todo` / `done` | 恒为 `null`（历史任务上 `getDeleteReason()` 可取，但当前未回填） |

因此**判断办结、驳回、退回、终止只看 `cancelCause`，`status` 只做三态兜底**：`DONE` + `cancelCause` 为 `null` 是正常办结，`DONE` + `REJECTED` / `RETURNED` 是本人驳回/退回，`CANCELED` 一定有 `cancelCause`。`OTHER` 是兜底值（被牵连作废、外部删除实例、未知 deleteReason），不能当作正常终止对账。

## 9. 返回字段

常用返回对象：

| 返回对象 | 主要字段 | 什么时候用 |
|----------|----------|------------|
| `WorkflowBusinessApplyVO` | 申请 ID、业务类型、业务主键、申请标题、流程定义、渲染模式、只读 `viewPath`/`viewQuery`/`viewActionLabel`、状态、当前任务、快照引用、变量、扩展信息。 | 申请分页、详情、历史申请和创建申请后回显。 |
| `WorkflowBusinessApplyProgressVO` | 业务类型、业务主键、申请 ID、流程实例 ID、流程状态、当前任务、当前处理人、认领状态、候选用户/组、发起和结束时间。 | 业务列表展示审批状态和当前处理节点，支持批量查询。 |
| `WorkflowBusinessProcessVO` | 业务类型、业务主键、申请 ID、流程实例 ID、流程状态和当前任务摘要。 | 业务侧批量查询最新流程状态。 |
| `WorkflowProcessInstanceVO` | 流程实例 ID、流程定义信息、业务主键、发起人、状态、开始时间。 | 发起流程后的结果回显。 |
| `WorkflowStartResultVO` | 申请 ID、流程实例 ID、流程状态、当前任务、认领状态、候选用户/组。 | 业务侧一体化创建申请并发起流程后的结果回显。 |
| `WorkflowProcessWithdrawResultVO` | 申请/实例 ID、撤回前后状态、是否撤回、是否幂等、是否结束和原因。 | 业务侧确认撤回结果并同步刷新。 |
| `WorkflowTaskVO` | 任务 ID、流程实例、任务名称、办理人、候选信息、申请信息、创建时间，以及释放事实字段 `claimable`、`releasable`、`releaseBlockedReason`、`assignSource`、`claimTime`（`unclaimable` 已废弃，保留一版）。 | 待办、已办、抄送列表与业务任务分页。 |
| `WorkflowBusinessApplyCurrentTaskVO` | 当前任务 ID、节点定义 key、名称、办理人 ID/原始 key/显示名、认领状态、候选用户/组、到达时间，以及释放资格 `unclaimable`、`assignSource`、`claimTime`。 | 业务列表逐行展示当前节点、办理人和释放按钮，不需要再逐行查任务详情。 |
| `WorkflowTaskActionResultVO` | 已处理任务、业务申请、流程状态、当前任务、认领状态、候选用户/组、是否结束。 | 驳回、暂存、认领和释放后立即刷新业务状态。 |
| `WorkflowProcessDetailVO` | 流程实例、表单渲染配置、变量、审批记录，以及实例实际运行发布版本的 `designerJson`。 | 业务只读详情和流程轨迹渲染。 |
| `WorkflowTaskDetailVO` | 任务详情、表单渲染配置、变量、审批记录、节点动作配置，以及所属实例实际运行发布版本的 `designerJson`。 | 审批详情页渲染、按钮控制和流程轨迹渲染。 |
| `WorkflowDefinitionVO` | 流程定义 ID、编码、名称、分类、业务域、启动入口可见性、状态、发布版本和流程管理员。 | 流程定义管理和业务选择流程。 |
| `WorkflowDeployVO` | 部署 ID、流程定义 ID、流程定义 key、版本和发布结果。 | 发布流程或确保流程已发布后的结果。 |

## 10. API 与扩展

Workflow 参数校验约束统一由 `mango-workflow-api` 的 `XxxApi` 契约声明，starter Controller 通过接口继承约束，不再重复声明 Bean Validation 注解。HTTP 路径、请求与响应结构、校验规则、错误语义和流程业务逻辑均不变，调用方无需改造。

业务申请接口：

| 能力 | 接口 | 权限码 |
|------|------|--------|
| 创建业务申请 | `POST /workflow/business-applies` | `workflow:business-apply:create` |
| 更新申请可筛属性 | `PUT /workflow/business-applies/filter-attributes`（申请 ID 放在请求体） | `workflow:business-apply:create` |
| 申请分页 | `POST /workflow/business-applies/page` | `workflow:business-apply:list` |
| 申请详情 | `GET /workflow/business-applies/{applyId}` | `workflow:business-apply:detail` |
| 历史申请 | `GET /workflow/business-applies/history` | `workflow:business-apply:detail` |
| 最新进度 | `GET /workflow/business-applies/progress/latest` | `workflow:business-apply:detail` |
| 批量最新进度 | `POST /workflow/business-applies/progress/latest-batch` | `workflow:business-apply:list` |
| 按流程实例查申请 | `GET /workflow/business-applies/progress/by-process-instance` | `workflow:business-apply:detail` |
| 我的申请统计 | `GET /workflow/business-applies/my/summary` | `workflow:task:list` |

`POST /workflow/business-applies/page` 的可选过滤项：`businessType`、`businessKey`、`keyword`（申请编号/标题/摘要）、`statuses`、`latestOnly`、`applicantId`、`applicantDeptIds`、`currentTaskDefinitionKeys`、`currentAssigneeIds`、`startedAtBegin`、`startedAtEnd`。

`applicantDeptIds` 按申请创建时快照在 `workflow_business_apply.applicant_dept_id` 上的**发起部门**过滤，用于「本部门发起的申请」（Issue #1439）：

- 与任务侧「本部门处理中」正交，两者不共用参数；不要用任务侧已下线的 `deptIds`。
- **平台不做组织递归**：下级部门由调用方展开后传入；一次最多 200 个，超过返回参数校验错误。
- 传空数组或不传都不加该过滤；数组里只有 `null` 时按「无匹配」返回空页（不会退化成本部门之外的全量）。
- 与 `applicantId` 同时传递时取交集。
- 发起部门是**快照**（申请归属），与处理人部门（实时查询）不同口径；跨部门调动后历史申请仍归原部门。

流程实例接口：

| 能力 | 接口 | 访问要求 |
|------|------|--------|
| 发起流程 | `POST /workflow/processes/start` | `workflow:process:start` |
| 创建业务申请并发起流程 | `POST /workflow/processes/start-business` | `workflow:process:start` |
| 撤回运行中的业务审批 | `POST /workflow/processes/withdraw` | `workflow:process:withdraw`，同租户内有权限的用户可操作 |
| 我的发起 | `GET /workflow/processes/initiated` | `workflow:task:list` |
| 流程详情 | `GET /workflow/processes/detail` | `LOGIN`，仅要求登录 |
| 流程历史 | `GET /workflow/processes/history` | `workflow:process:detail` |

参与关系接口：

| 能力 | 接口 | 访问要求 |
|------|------|--------|
| 单业务只读可见性 | `GET /workflow/participations/access` | `LOGIN`；只使用当前租户和登录 `userId` |
| 我的参与业务分页 | `GET /workflow/participations/my` | `LOGIN`；服务端将页大小限制为 100 |
| 完整替换业务声明参与人 | `POST /workflow/participations/business` | `workflow:participation:declare` |

任务接口：

| 能力 | 接口 | 访问要求 |
|------|------|--------|
| 待办 | `GET /workflow/tasks/todo` | `workflow:task:list` |
| 已发起任务入口 | `GET /workflow/tasks/initiated` | `workflow:task:list` |
| 已办 | `GET /workflow/tasks/done` | `workflow:task:list` |
| 任务详情 | `GET /workflow/tasks/detail` | `LOGIN`，仅要求登录 |
| 按任务接口查询流程详情 | `GET /workflow/tasks/process-detail` | `LOGIN`，仅要求登录 |
| 审批通过 | `POST /workflow/tasks/complete` | `workflow:task:complete` |
| 审批通过并返回推进结果 | `POST /workflow/tasks/complete-result` | `workflow:task:complete` |
| 审批驳回 | `POST /workflow/tasks/reject` | `workflow:task:reject` |
| 审批驳回并返回结果 | `POST /workflow/tasks/reject-result` | `workflow:task:reject` |
| 审批退回 | `POST /workflow/tasks/return` | `workflow:task:return` |
| 暂存 | `POST /workflow/tasks/save` | `workflow:task:save` |
| 暂存并返回结果 | `POST /workflow/tasks/save-result` | `workflow:task:save` |
| 转办 | `POST /workflow/tasks/transfer` | `workflow:task:transfer` |
| 加签 | `POST /workflow/tasks/add-sign` | `workflow:task:add-sign` |
| 认领 | `POST /workflow/tasks/claim` | `workflow:task:claim` |
| 认领并返回结果 | `POST /workflow/tasks/claim-result` | `workflow:task:claim` |
| 释放 | `POST /workflow/tasks/unclaim` | `workflow:task:unclaim` |
| 释放并返回结果 | `POST /workflow/tasks/unclaim-result` | `workflow:task:unclaim` |
| 改派或回收进候选池 | `POST /workflow/tasks/reassign` | 登录；平台管理员或当前流程定义管理员 |
| 查询任务可选办理人 | `GET /workflow/tasks/assignee-options?taskId=` | `workflow:task:list` |
| 待办统计 | `GET /workflow/tasks/todo/summary` | `workflow:task:list` |
| 我的任务统计 | `GET /workflow/tasks/my/summary` | `workflow:task:list` |
| 抄送列表 | `GET /workflow/tasks/copied` | `workflow:task:list` |
| 按业务类型查询任务（业务主键可选） | `POST /workflow/tasks/page-by-business-key` | `workflow:task:list`；`scope=ALL` 还需要 `workflow:task:all` |
| 按业务键读取审批流转记录 | `POST /workflow/tasks/trace-by-business-key` | `workflow:task:list`；无数据范围与申请级校验 |
| 按业务键读取活动时间轴 | `POST /workflow/tasks/activity-timeline-by-business-key` | `workflow:task:list`；无数据范围与申请级校验 |
| 抄送已阅 | `POST /workflow/tasks/copied/read` | `workflow:task:read-copied` |

`POST /workflow/tasks/complete`、`reject`、`save`、`claim`、`unclaim` 保持兼容，只返回布尔成功结果。业务审批页在办理后需要立即刷新业务申请状态、当前任务、当前办理人、认领状态或判断流程是否结束时，优先使用对应的 `*-result` 接口；返回体包含已处理任务、流程实例、是否结束、业务申请状态和刷新后的当前任务快照。

流程实例和任务详情是业务渲染入口，只要求用户已登录，不要求流程定义管理权限或详情资源权限。两个详情响应中的 `designerJson` 按运行实例的 Flowable `processDefinitionId` 从不可变发布版本读取；流程定义发布新版本后，历史实例仍返回启动时版本。精确快照缺失时字段为空，前端降级展示审批记录，不读取最新定义，也不调用流程定义管理接口。

`complete-result` 返回字段：

| 字段 | 含义 |
|------|------|
| `completedTaskId` | 刚完成或发起退回的源 Flowable 任务 ID。 |
| `completedTaskDefinitionKey` | 刚完成或发起退回的源 BPMN 任务定义 key。 |
| `processInstanceId` | 流程实例 ID。 |
| `ended` | 流程是否已经结束。 |
| `applyId` | 业务申请 ID。 |
| `businessType` | 业务类型。 |
| `businessKey` | 业务主键。 |
| `applyStatus` | 刷新后的业务申请状态。 |
| `applyStatusName` | 刷新后的业务申请状态名称。 |
| `currentTaskNames` | 刷新后的当前节点名称，多个任务用逗号拼接。 |
| `currentTaskDefinitionKeys` | 刷新后的当前节点定义 key，多个任务用逗号拼接。 |
| `currentAssigneeNames` | 刷新后的当前处理人名称，多个任务用逗号拼接。 |
| `currentTaskId` / `currentTaskName` / `taskDefinitionKey` | 第一个当前任务的 ID、名称和定义 key。 |
| `assigneeName` | Flowable 原始办理人 key；兼容字段 `assignee` 同样保留该原始 key。 |
| `assigneeId` / `assigneeDisplayName` | 当前租户身份解析得到的用户 ID（字符串语义）和显示名；解析失败时为空。 |
| `claimStatus` | 当前任务认领状态：`NONE`、`UNCLAIMED`、`ASSIGNED`。 |
| `candidateUsers` / `candidateGroups` | 当前任务候选用户和候选组。 |
| `currentTasks` | 刷新后的当前任务快照，来源于 `workflow_business_apply_current_task`，包含认领状态和候选人。 |

`POST /workflow/tasks/return` 用于把当前任务退回到历史用户任务节点，流程实例保持运行。入参支持 `targetTaskDefinitionKey`；不传时默认退回当前流程实例中最近一个已完成的不同用户任务节点。默认退回策略面向串行用户任务链路；并行、多实例、重复节点或需要固定业务语义的复杂流程，应在节点动作配置或业务审批页中显式传入 `targetTaskDefinitionKey`。接口返回结构与 `complete-result` 一致，业务审批页可以直接使用刷新后的 `currentTasks` 快照同步当前节点和当前办理人。退回场景也会发布 `workflow.task.advanced`，其中 `completedTask*` 表示发起退回的源任务。

退回不要求回退连线或目标节点动作配置。目标为已完成历史用户任务时直接退回；目标为网关或汇聚时按流程定义向上游解析到最近的已完成用户任务，多个候选或没有候选时报错，因为把执行移动到汇聚网关会被网关直接带回原节点。退回是失败可见的操作：引擎变更活动状态后，若目标节点没有待办任务，或流程推进后仍停原节点，调用以 `TASK_INVALID` 失败并回滚；成功响应的 `actionResult` 为 `RETURN`。

需要退回后直接回到指定处理人时，传可选 `targetAssigneeUserId`。它接受 `identity_user.id`（推荐）或 `username`，要求目标用户是当前租户启用成员；只要求调用人能办理当前任务，不要求调用人是目标节点候选人或具备目标节点 `transfer` 动作。该参数仅在本次退回在目标节点新建唯一任务时生效；目标用户无效、未生成任务或新建多条任务时以 `TASK_INVALID` 失败并整体回滚。指定后平台在同一事务内写入 assignee（覆盖节点原办理人或自动派单结果）、刷新当前任务投影和参与关系，并随 `workflow.task.advanced` 通知新办理人。

```java
ReturnWorkflowTaskCommand command = new ReturnWorkflowTaskCommand();
command.setTaskId(currentTaskId);
command.setTargetTaskDefinitionKey("first_review");
command.setTargetAssigneeUserId(String.valueOf(previousHandlerUserId));
command.setComment("退回原初审专员");
taskRuntimeApi.returnTask(command);
```

工作流领域事件：

| 事件类型 | 发布时机 | 主要用途 |
|----------|----------|----------|
| `workflow.task.completed` | 当前任务完成记录写入后、流程推进快照刷新前 | 记录“哪个任务刚被完成”，不保证 `workflow_business_apply_current_task` 已是下一节点。 |
| `workflow.task.advanced` | 发起流程或完成、退回任务后，流程运行时任务和业务申请当前任务快照刷新完成后 | 同步首次或下一节点待办、刷新业务侧当前任务、发送 `workflow.task.assigned` 通知。 |
| `workflow.task.rejected` | 任务驳回并结束流程后 | 回写任务驳回事实；不产生默认通知。 |
| `workflow.task.saved` | 任务暂存并刷新当前任务快照后 | 同步草稿或审批页状态。 |
| `workflow.task.claimed` | 候选任务被认领并刷新当前任务快照后 | 同步当前处理人和认领状态。 |
| `workflow.task.unclaimed` | 候选任务释放并刷新当前任务快照后 | 同步待领取状态和候选人。 |
| `workflow.process.completed` | 流程正常完成后 | 回写业务通过状态。 |
| `workflow.process.rejected` | 流程被驳回后 | 回写业务驳回状态。 |
| `workflow.process.withdrawn` | 同租户内有权限的用户成功撤回运行中流程后 | 回写业务撤回状态；包含原因、申请人、操作人和 `ended=true`。 |
| `workflow.process.ended` | 流程被驳回、撤回或终止后 | 做流程结束类清理。 |

事件通过 `mango-infra-event` 的 `IDomainEventPublisher` 发布。单体单实例默认可使用内存总线；单体多实例、微服务或微服务多实例部署时，应启用 `mango.event.outbox.enabled=true`，跨进程分发再配置 `mango.event.transport=redis-stream`。事件是至少一次投递语义，订阅方必须按 `eventId`、`processInstanceId + completedTaskId` 或业务主键自做幂等。需要同步拿到刷新后快照的前端/业务调用，不要依赖异步事件回读，应使用 `complete-result` 或 `return` 响应。业务订阅方只使用 `mango-workflow-api` 中的 `WorkflowEventTypes` 和 `WorkflowEventPayloadVO` 作为契约，禁止引用 workflow core 事件实现类。

`workflow.task.advanced` payload 字段：

| 字段 | 含义 |
|------|------|
| `processInstanceId` | 流程实例 ID。 |
| `eventType` | 事件类型，和 `DomainEvent.eventType` 保持一致。 |
| `tenantId` | 当前租户 ID。 |
| `appCode` / `realm` | 事件产生时的应用编码和登录域；异步 Notice 消费时用于恢复角色解析上下文。 |
| `operatorId` / `operatorName` | 当前操作人。 |
| `businessType` | 业务类型。 |
| `businessKey` | 业务主键。 |
| `applyId` | 业务申请 ID。 |
| `applicantId` / `applicantName` | 原申请人；流程最终通过或驳回通知使用 `applicantId` 作为接收人。 |
| `applyTitle` / `applySummary` | 业务申请的可读标题和摘要快照；默认通知使用 `applyTitle` 展示业务标题。 |
| `applyAttributes` | 业务申请登记的可筛属性 JSON 对象：键由业务自定义，值为该属性的全部取值；事件订阅方可直接读取结构化值。 |
| `viewPath` | 从业务申请 `formJsonSnapshot.customConfig.viewPath` 派生的只读站内路径；仅安全的应用内绝对路径用于通知目标。 |
| `viewQuery` | 从 `customConfig.viewQuery` 派生的只读查询参数；声明后站内信目标只携带这些参数。 |
| `viewActionLabel` | 从 `customConfig.viewActionLabel` 派生的只读按钮文案；缺省时使用平台默认文案。 |
| `viewActionEnabled` | 从 `customConfig.viewActionEnabled` 派生的只读开关；`false` 时默认通知不注入按钮动作。 |
| `processDefinitionId` | Flowable 流程定义 ID。 |
| `definitionId` / `definitionKey` / `definitionName` | Mango 流程定义 ID、编码和可读名称；默认通知只使用 `definitionName` 展示流程名称。 |
| `completedTaskId` | 刚完成或发起退回的源任务 ID。 |
| `completedTaskDefinitionKey` | 刚完成或发起退回的源任务定义 key。 |
| `completedTaskName` | 刚完成或发起退回的源任务名称。 |
| `comment` | 审批意见。 |
| `ended` | 流程是否已经结束。 |
| `applyStatus` | 刷新后的业务申请状态编码。 |
| `applyStatusName` | 刷新后的业务申请状态名称。 |
| `currentTaskNames` | 刷新后的当前节点名称。 |
| `currentTaskDefinitionKeys` | 刷新后的当前节点定义 key。 |
| `currentAssigneeNames` | 刷新后的当前处理人名称。 |
| `currentTask` | 第一个当前任务快照。 |
| `taskId` / `taskDefinitionKey` / `taskName` | 第一个当前任务的 ID、定义 key 和名称。 |
| `assignee` | 兼容字段，保留第一个当前任务的 Flowable 原始办理人 key。 |
| `assigneeId` / `assigneeDisplayName` | 第一个当前任务的租户用户 ID（字符串语义）和显示名；未认领或解析失败时为空。 |
| `assigneeName` | 第一个当前任务的 Flowable 原始办理人 key。 |
| `claimStatus` | 第一个当前任务认领状态：`NONE`、`UNCLAIMED`、`ASSIGNED`。 |
| `candidateUsers` / `candidateGroups` | 第一个当前任务候选用户和候选组。 |
| `currentTasks` | 刷新后的当前任务明细，包含原始 `assigneeName`、增强 `assigneeId`/`assigneeDisplayName`、`claimStatus`、`candidateUsers`、`candidateGroups`、`arrivedAt`，以及释放资格 `unclaimable`、`assignSource`、`claimTime`。 |
| `variables` | 流程变量快照。 |

默认通知会把 `applyAttributes` 展开成 `applyAttribute_<key>` 消息变量（多值按英文逗号拼接），消息模板可直接写 `{{applyAttribute_guaranteeTypeCode}}`；没有登记属性时不注入任何变量，模板保持原有行为。

默认工作流通知只包含三类：`workflow.task.assigned`、`workflow.process.completed`、`workflow.process.rejected`。标题和正文只展示可读流程名称、业务标题以及“待审核、审核通过、审核未通过”结果；不会把 `businessType`、`definitionKey`、`taskDefinitionKey` 或 `businessKey` 当作用户文案。流程名称或业务标题缺失时分别使用“流程”和“业务申请”，驳回原因缺失时使用“未填写”。

`workflow.task.assigned` 按运行时任务发送：首次提交和后续节点到达都会通知实际办理人。任务已有 `assigneeId` 时只通知该办理人；候选组节点在 `CLAIM` 模式下已展开为每人一条任务，因此每个成员收到指向自己 `taskId` 的通知。只有仍保留候选组的任务（例如 `assignmentMode=AUTO` 且回退到待领取）才把候选用户以及 `ROLE:<id>`、`POST:<id>`、`ORG:<id>` 转成同一个任务的 Notice 接收目标，目标中的全部有效成员收到指向同一 `taskId` 的通知。并行或多实例产生多个运行时任务时，每个任务分别发送并使用 `eventId + taskId` 幂等，不能把接收人聚合到第一条任务。流程已经结束或没有可解析接收人时跳过通知；`ORG_LEADER:<id>` 不会降级为全组织通知。

`workflow.process.completed` 和 `workflow.process.rejected` 使用业务申请中的 `applicantId`，分别向原申请人发送一次最终结果通知。草稿、认领、取消认领、撤回、任务驳回和通用 `workflow.process.ended` 事件不产生默认通知。事件异步转为 Notice 时会连同 `tenantId`、`appCode`、`realm` 恢复应用上下文，确保角色候选目标按原应用和登录域解析。

Maven `1.0.29` 会把业务申请快照中的 `customConfig.viewPath` 派生到 `WorkflowBusinessApplyVO` 和 `WorkflowEventPayloadVO`。完成、拒绝和结束类 Notice 优先使用安全的应用内 `viewPath` 作为查看目标，并在目标参数中携带对应的通用 Workflow `fallbackTargetKey`；没有配置、配置为外部地址或目标不可访问时，前端回退到已办、我发起等通用页面。终态消息的目标是办理人视角的菜单页（`workflow:task:done` 等），收件人没有对应菜单授权时，平台统一给出 `fallbackTargetKey=notice:site-message`，前端退到消息中心，不再出现“目标未注册或当前无权访问”的死路。业务需要按钮直达自己的详情页时，必须在申请快照的 `customConfig.viewPath` 配置站内路径。该字段只读派生，不新增数据库列，不把任意外部 URL 交给 Shell 路由。

### 默认通知开关

默认通知由 `WorkflowNoticeAutoConfiguration` 装配，配置 `mango.workflow.notice.enabled=false` 后不再注册 `WorkflowNoticeDomainEventSubscriber`：`workflow.task.assigned`、`workflow.process.completed`、`workflow.process.rejected` 三类默认消息不再产生，工作流领域事件、待办同步和业务回写不受影响。业务需要自己的通知文案、渠道或收件人时，关闭默认通知并订阅公开事件自行发送通知，不要再通过删除 Spring Bean 定义的方式停用默认链路。

### 默认通知的查看目标

终端用户可以点击的查看目标来自业务申请快照的 `customConfig`，三个字段都只读派生，都不新增数据库列：

| 字段 | 必填 | 含义 |
|------|------|------|
| `viewPath` | 否 | 应用内绝对路径，例如 `/guarantee/finance/payment-vouchers`；必须以 `/` 开头，不含 `?`、`#`、反斜杠和控制字符，外部 URL 会被丢弃并回退通用页面。 |
| `viewQuery` | 否 | 目标路径的查询参数对象。只接受单层标量值，嵌套对象和集合被丢弃；声明后站内信目标只携带这些参数，不再把整份通知参数拼进路由。 |
| `viewActionLabel` | 否 | 站内信按钮文案，最长 32 个字符。仅在 `viewPath` 生效且目标命中自定义路径时使用；缺省或非法时回退“去审批/查看申请”。 |
| `viewActionEnabled` | 否 | 是否注入默认通知按钮，默认 `true`。设为 `false` 时默认通知不注入任何按钮动作，消息只保留标题、正文和查看目标，点击入口由业务自己的页面或消息中心承接。 |

`viewPath`、`viewQuery`、`viewActionLabel` 对 `workflow.task.assigned`、`workflow.process.completed`、`workflow.process.rejected` 三类默认通知都生效：声明后待办到达通知也跳到业务自己的待办/领取列表，不再强制指向平台 `workflow:task:detail`；未声明时保持平台默认目标。业务想要“点击后定位到列表某一行”，把行标识放进 `viewQuery`，前端按查询参数定位，不需要在通知参数里加保留键。按钮动作的类型仍是 `ROUTE`，平台不支持业务在默认通知里注入 `EVENT` 类型动作（会改变业务状态的动作必须由业务页面或自己的通知发送）。

申请创建示例：

```java
Map<String, Object> customConfig = Map.of(
        "viewPath", "/guarantee/finance/payment-vouchers",
        "viewQuery", Map.of("receiptId", receiptId, "orderNo", orderNo, "focus", "payment-confirm"),
        "viewActionLabel", "去确认",
        "viewActionEnabled", false);
apply.setFormJsonSnapshot(objectMapper.writeValueAsString(
        Map.of("customConfig", customConfig)));
```

事件消费选择：

| 场景 | 推荐入口 |
|------|----------|
| 审批页点通过后立即刷新页面、业务卡片或跳转判断 | 调用 `POST /workflow/tasks/complete-result`，直接使用响应里的刷新后快照。 |
| 业务模块异步回写审批中状态、下一节点处理人或待办摘要 | 订阅 `workflow.task.advanced`。 |
| 审计“某个任务已完成”或记录办理动作 | 订阅 `workflow.task.completed`。 |
| 回写业务通过状态 | 订阅 `workflow.process.completed`。 |
| 回写业务驳回状态 | 订阅 `workflow.task.rejected` 或 `workflow.process.rejected`，按业务状态机选择一个入口并保持幂等。 |

部署形态建议：

| 部署形态 | 事件分发方式 | 说明 |
|----------|--------------|------|
| 单体单实例 | 本地事件总线即可 | 订阅方和 workflow 在同一 JVM 内，适合本地开发和简单部署。 |
| 单体多实例 | Outbox + 跨进程 transport | 多个实例都可能完成任务或消费事件，订阅方按事件 ID 或业务幂等键去重。 |
| 微服务单实例 | Outbox + 跨服务 transport | workflow 服务和业务服务不在同一进程，业务侧不要依赖本地 Spring 事件。 |
| 微服务多实例 | Outbox + 跨服务 transport | 按至少一次投递处理，业务回写、通知、待办同步都要有幂等键。 |

常用配置示例：

```yaml
mango:
  event:
    outbox:
      enabled: true
    transport: redis-stream
```

流程配置接口：

| 能力 | 接口 | 权限码 |
|------|------|--------|
| 流程分类分页 | `GET /workflow/categories/page` | `workflow:definition:list` |
| 流程分类列表 | `GET /workflow/categories/list` | `workflow:definition:list` |
| 流程分类详情 | `GET /workflow/categories/detail` | `workflow:definition:query` |
| 新增流程分类 | `POST /workflow/categories` | `workflow:definition:add` |
| 修改流程分类 | `PUT /workflow/categories` | `workflow:definition:edit` |
| 删除流程分类 | `DELETE /workflow/categories` | `workflow:definition:delete` |
| 流程定义分页 | `GET /workflow/definitions/page` | `workflow:definition:list` |
| 流程定义详情 | `GET /workflow/definitions/detail` | `workflow:definition:query` |
| 新增流程定义 | `POST /workflow/definitions` | `workflow:definition:add` |
| 修改流程定义 | `PUT /workflow/definitions` | `workflow:definition:edit` |
| 删除流程定义 | `DELETE /workflow/definitions` | `workflow:definition:delete` |
| 调整状态 | `PUT /workflow/definitions/status` | `workflow:definition:status` |
| 撤回未发布修改 | `POST /workflow/definitions/discard-draft` | `workflow:definition:edit` |
| 发布流程 | `POST /workflow/definitions/deploy` | `workflow:definition:deploy` |
| 确保已发布 | `POST /workflow/definitions/internal/ensure-published` | 内部接口 |
| 发布版本列表 | `GET /workflow/definitions/versions` | `workflow:definition:query` |
| 发布版本详情 | `GET /workflow/definitions/version-detail` | `workflow:definition:query` |
| 节点目录 | `GET /workflow/definitions/node-catalog` | `workflow:definition:query` |

模板接口：

| 能力 | 接口 | 权限码 |
|------|------|--------|
| 模板分类分页 | `GET /workflow/template-categories/page` | `workflow:template:list` |
| 模板分类列表 | `GET /workflow/template-categories/list` | `workflow:template:list` |
| 模板分类详情 | `GET /workflow/template-categories/detail` | `workflow:template:query` |
| 新增模板分类 | `POST /workflow/template-categories` | `workflow:template:add` |
| 修改模板分类 | `PUT /workflow/template-categories` | `workflow:template:edit` |
| 删除模板分类 | `DELETE /workflow/template-categories` | `workflow:template:delete` |
| 模板分页 | `GET /workflow/templates/page` | `workflow:template:list` |
| 模板详情 | `GET /workflow/templates/detail` | `workflow:template:query` |
| 新增模板 | `POST /workflow/templates` | `workflow:template:add` |
| 删除模板 | `DELETE /workflow/templates` | `workflow:template:delete` |
| 流程转模板 | `POST /workflow/templates/from-definition` | `workflow:template:add` |
| 模板导入流程 | `POST /workflow/templates/create-definition` | `workflow:template:create-definition` |
| 批量导入模板 | `POST /workflow/templates/import` | `workflow:template:create-definition` |
| 推送模板 | `POST /workflow/templates/push` | `workflow:template:push` |

节点执行扩展：

| 类型 | 用途 |
|------|------|
| `NONE` | 不执行额外动作。 |
| `EVENT_PUBLISH` | 发布 `WorkflowNodeExecutionEvent` Spring 事件。 |
| `SPRING_BEAN` | 调用实现 `WorkflowNodeExecutable` 的 Spring Bean。 |
| `HTTP_URL` | 当前执行器会失败，不能作为可用远程调用能力。 |
| `REMOTE_SERVICE` | 当前执行器会失败，不能作为可用远程调用能力。 |

Spring Bean 节点示例：

```java
package com.example.workflow;

import io.mango.workflow.core.engine.WorkflowNodeExecutable;
import io.mango.workflow.core.engine.WorkflowNodeExecutionContext;
import org.springframework.stereotype.Component;

@Component("orderApprovalCallback")
public class OrderApprovalCallback implements WorkflowNodeExecutable {

    @Override
    public void execute(WorkflowNodeExecutionContext context) {
        String processInstanceId = context.getExecution().getProcessInstanceId();
        Object businessKey = context.getVariables().get("businessKey");
        // 执行业务回调时要使用业务自己的幂等键。
    }
}
```

## 11. 数据与初始化

Flyway migration 路径：

```text
mango-workflow-core/src/main/resources/db/migration/workflow/V1__init_workflow.sql
mango-workflow-core/src/main/resources/db/migration/workflow/V2__add_workflow_audit_columns.sql
mango-workflow-core/src/main/resources/db/migration/workflow/V3__workflow_participation_auto_assignment.sql
```

核心业务表：

```text
workflow_category
workflow_definition
workflow_template_category
workflow_template
workflow_node_definition
workflow_definition_version
workflow_form_instance
workflow_task_record
workflow_copied_task
workflow_business_apply
workflow_business_apply_current_task
workflow_business_apply_status_log
workflow_process_participant
workflow_auto_assignment_state
```

`V1__init_workflow.sql` 是当前空白数据库基线，只负责 12 张 Workflow 业务表及索引的 DDL，不写业务数据，也不写 Flowable 元数据。早期迁移的最终结构已经合并到 V1。Flowable 与 Workflow 表统一使用 `utf8mb4`；Flowable 标识列所在表使用 `utf8mb4_bin` 保持大小写敏感的二进制比较，布尔状态使用无显示宽度的 `tinyint`，可在 MySQL 8.4 空库中无 UTF8MB3 和整数显示宽度弃用告警地创建。

V3 新增参与关系投影和自动派单游标。迁移只使用可证明的 `operator_id`、`assignee_id`、租户和流程坐标回填 `INITIATOR`、`COMPLETED_HANDLER`、`CURRENT_ASSIGNEE`；只有 username 的历史记录不会猜测授权身份，也不会被回填为可读参与人。V3 的回填使用唯一键保护并可重复执行。

Mango Maven `1.0.20` 发布的 V1 缺少 7 个 Workflow 审计列，`1.0.21`/`1.0.22` 的 V1 已包含这些列。升级到包含 V2 的版本时，`beforeValidate__workflow_v1_checksum_compatibility.sql` 会把这两个已知历史 V1 checksum 修复为当前 V1 checksum，随后 V2 按 `information_schema.columns` 检查并补齐缺失列。由 `1.0.21`/`1.0.22` 创建的新数据库已有这些列，V2 会安全跳过已有列。其它未知 V1 checksum 仍由 Flyway 校验阻断，不能通过关闭 `validate-on-migrate` 绕过。

升级后可以检查 `flyway_schema_history_workflow` 中 V1、V2 均为成功状态，并核对以下列：

```text
workflow_task_record.created_by
workflow_copied_task.created_by
workflow_business_apply_current_task.created_by
workflow_business_apply_current_task.updated_by
workflow_business_apply_status_log.created_by
workflow_business_apply_status_log.updated_by
workflow_business_apply_status_log.updated_at
```

Flowable 启动所需的 `ACT_GE_PROPERTY` 元数据由 `WorkflowEngineMetadataInitializer` 在引擎初始化前按缺失项补齐。该初始化器依赖数据库初始化完成：使用 `MangoApplication` 时必须先完成 `bootstrap apply`；仍使用 `SpringApplication.run` 且未配置 `mango.bootstrap.mode` 的兼容直启应用，由 Persistence 兼容初始化器先执行 workflow EXPAND migration。该访问明确绕过租户插件，因为 Flowable 元数据表没有 `tenant_id` 字段；随后仍由 Flowable 自己完成引擎配置项维护。

Bootstrap context 会为 `mango-workflow-api` 的本地公开 API 注入延迟代理。业务 starter 可以按公开边界注入 `WorkflowTaskRuntimeApi`、`WorkflowProcessApi`、`WorkflowBusinessApplyApi` 等接口，Bean 装配本身不会创建 Controller、Runtime Service 或 Flowable 引擎；真正调用 API 时才解析原 Controller。`runtime` 模式仍直接使用 Controller，不经过该代理。Bootstrap 的 Resource step 在 migration 完成后继续按需创建 Workflow ResourceHandler 和 Flowable，不改变流程定义发布顺序。

`ACT_*`、`FLW_*` 属于直接集成的 Flowable 引擎表，字段和主键由 Flowable 数据模型定义，默认不参与 Mango Persistence 的业务表 Schema 标准字段校验。Mango 自有 `workflow_*` 表仍必须通过 `id`、审计、租户和组织字段校验。

正式分类、业务域、节点目录和菜单等必需数据在 `META-INF/mango/resources/` 按资源类型声明，由 Resource Registry 同步；流程菜单、按钮权限等授权数据仍属于 authorization 数据边界。费用报销、合同盖章、请假三条示例流程单独位于 `META-INF/mango/demo/`，默认不加载，开启 `mango.resource.registry.demo-enabled=true` 后按 `INIT_ONLY` 初始化。

## 12. 管理入口

菜单由 `mango-workflow-starter/src/main/resources/META-INF/mango/resources/workflow-common-menu.json` 的 `AUTH_MENU` 资源注入，应用编码是 `internal-admin`。“审批管理”以 `parentCode=data` 挂载在“平台能力”下，既有 `/workflow` 路由、子路由和页面 key 均保持不变。

| 菜单 | 路径 | 组件 | 权限码 |
|------|------|------|--------|
| 流程管理 | `/workflow/manage` | 无，作为流程管理分组入口 | 无 |
| 流程模板 | `/workflow/manage/template` | `workflow/template/index` | `workflow:template:list` |
| 流程定义 | `/workflow/manage/definition` | `workflow/definition/index` | `workflow:definition:list` |

按钮和接口权限码：

```text
workflow:process:start
workflow:process:withdraw
workflow:process:detail
workflow:task:list
workflow:task:detail
workflow:task:complete
workflow:task:reject
workflow:task:return
workflow:task:save
workflow:task:transfer
workflow:task:add-sign
workflow:participation:declare
workflow:task:claim
workflow:task:unclaim
workflow:task:read-copied
workflow:business-apply:create
workflow:business-apply:list
workflow:business-apply:detail
workflow:definition:list
workflow:definition:query
workflow:definition:add
workflow:definition:edit
workflow:definition:delete
workflow:definition:status
workflow:definition:deploy
workflow:template:list
workflow:template:query
workflow:template:add
workflow:template:edit
workflow:template:delete
workflow:template:create-definition
workflow:template:push
```

## 13. 问题排查

**引入 API 后没有 HTTP 接口**

`mango-workflow-api` 只提供契约。部署 workflow 服务能力的应用需要引入 `mango-workflow-starter`，并确认 `mango.workflow.enabled` 没有被设为 `false`。

**保存流程定义后仍不能发起**

保存只是草稿。需要调用 `POST /workflow/definitions/deploy` 发布，或调用 `WorkflowDefinitionApi.ensurePublished()` 确保流程已发布。

**业务列表要展示审批状态**

不要在业务 SQL 里直接拼 workflow 表。用 `WorkflowBusinessProcessApi.latestByBusinessKeys(businessType, keys)` 或 `POST /workflow/business-applies/progress/latest-batch` 批量查询。

**空白库没有演示流程**

这是默认行为。生产启动只同步正式资源；空白开发或演示环境需要示例流程时，设置 `mango.resource.registry.demo-enabled=true`，并确认 Resource Registry 已同步 `META-INF/mango/demo/workflow-demo-definition.yml`。

**空白库启动提示 `ACT_GE_PROPERTY` 不存在**

先确认 `mango.persistence.flyway.modules.workflow.enabled=true`。使用 `MangoApplication` 时检查当前 generation 是否已成功执行 `bootstrap apply`；若调用链显示业务 Bean 注入 `WorkflowTaskRuntimeApi` 等公开接口后提前创建 `WorkflowTaskController`，升级到包含 Bootstrap API 延迟代理的版本。仍使用 `SpringApplication.run` 的兼容直启应用不要配置 `mango.bootstrap.mode`，并确认应用使用包含 Issue #674 修复的 Persistence starter。禁止手工预建 `ACT_GE_PROPERTY`、开启 Flowable 自动建表或单独执行 Workflow V1 绕过初始化顺序。

**默认管理员打开流程定义管理后列表为空**

确认 demo 资源同步成功，并检查租户 `1` 的 `ROLE_ADMIN` 是否存在有效的 `workflow:definition:list` 数据范围。Workflow demo 会以 `INIT_ONLY` 初始化 `ALL`；若该规则缺失，应检查 `AUTH_ROLE` 是否先于 `AUTH_ROLE_DATA_SCOPE` 同步成功，而不是通过修改 `startEntryVisible` 绕过管理数据权限。

**HTTP_URL 或 REMOTE_SERVICE 节点执行失败**

这两个执行器当前不是可用远程调用能力。需要节点回调时使用 `EVENT_PUBLISH` 或 `SPRING_BEAN`。

**节点“启用通知”后没有收到回调**

审批节点配置里的 `eventNotify`（启用通知、回调地址、请求方法、载荷模板）目前只写一条 `EVENT_NOTIFY` 任务记录，不发 HTTP 请求也不发布事件；它只用于留痕。需要真实回调时用 `SPRING_BEAN` 节点执行扩展实现，不要依赖这个开关。

**菜单看不到流程管理**

检查 workflow starter 的 `AUTH_MENU` 资源是否同步，确认 `authorization_menu` 有 `/workflow/manage/template`、`/workflow/manage/definition`，并确认当前角色已获得对应 `workflow:template:list` 或 `workflow:definition:list` 权限。

**改了公开 API 或 Controller 后 `WorkflowApiSurfaceContractTest` 变红**

这个测试是公开契约哨兵：它对 `WorkflowTaskRuntimeApi` 等 8 个公开接口的「方法名 → 泛型返回类型」和 8 个 Controller 的「verb + path + 方法名 → 返回类型 + `@ApiAccess`」各算一个 SHA-256。给 VO、Query、Request 加字段不会改变指纹，只有增删公开方法、改返回契约、增删端点或改权限才会。确认是有意变更时，把失败信息里给出的实际指纹粘到 `API_FINGERPRINT` / `HTTP_FINGERPRINT` 常量，并在 PR 描述里写明契约变更；不是有意变更就回退改动，不要更新常量、也不要跳过测试。

根 POM `mango/pom.xml` 已在 `pluginManagement` 统一声明 Surefire 3.2.5（Issue #1300），workflow 模块即使不继承 `mango-parent` 也能跑真正的 JUnit 5 用例，普通 `mvn test` 即可：

```bash
mvn -f mango/pom.xml -pl :mango-workflow-starter -Denforcer.skip=true -DskipTests=false test
```

如果看到 `Tests run: 0`，说明该模块解析回了 Surefire 2.x，用 `node mango-pmo/tools/check-surefire-versions.mjs` 定位。CI 的 `pmo-doc-check` 里有独立 job `workflow_contract` 跑这一步，改了 `mango/mango-platform/mango-workflow/**` 就会触发，结论计入 `pmo-doc-check` 汇总门槛。

**前端打开菜单提示页面不存在**

确认管理后台已经注册 `@mango/workflow` 的 `admin-pages` 子入口，并且菜单里的组件路径能映射到 `workflow/template/index` 或 `workflow/definition/index` 页面 key。

## 升级与兼容

### 1.15 → 1.16 任务状态词表

1.16 起 `WorkflowTaskQueryStatus` 改为六态（`COMPLETED` / `REJECTED` / `RETURNED` / `WITHDRAWN` / `TERMINATED` / `PENDING` 等），`statuses` 的聚合含义随之上移：`DONE = {COMPLETED, REJECTED, RETURNED}`、`CANCELED = {WITHDRAWN, TERMINATED}`。**「本人驳回/本人退回」从 `CANCELED` 移到 `DONE`**，`statuses=[DONE]` 的结果集会因此变大；`[DONE, CANCELED]` 的并集与 1.15 的「不过滤」等价，业务侧无需改动。区分四种去向看 `WorkflowTaskVO.cancelCause`（见 §8.1）。



| 适用版本 | 变更 | 影响 | 需要做的事 | 验证 | 回滚 |
|----------|------|------|------------|------|------|
| Maven 1.9.0 起（Issue #1263） | 角色、岗位、组织、组织负责人审批人按节点 `approvalMode` 展开为每人一条任务 | 行为变化：这类节点不再生成一条待领取共享任务，改为每个成员一条待办；`COUNTERSIGN` 默认值下角色节点从“一人处理”变为“全体成员通过”；已发布定义不受影响，重新发布后按新规则生成 | 升级前确认这类节点的多人审批方式符合预期；不需要“全体通过”的节点改选 `OR_SIGN`，或改用 `assignmentMode=AUTO` 派单。迁移步骤见 [审批人候选组展开升级指南](../../../mango-docs/guides/operations/workflow-approval-candidate-expand-upgrade.md) | `WorkflowTaskRuntimeServiceIntegrationTest`、`WorkflowDesignerBpmnConverterTest`、模块 `mvn verify` | 回退节点 `approvalMode` 配置并重新发布定义；引擎侧回退需回到升级前版本 |
| Maven 1.9.0 起（Issue #1248） | 新增 `workflow_business_apply_attribute` 表（Flyway `V5`）、`filterAttributes` 创建字段、`PUT /workflow/business-applies/filter-attributes`、任务查询的 `applyAttributeFilters` / `applyTimeBegin` / `applyTimeEnd` / `sortBy=applyTime` | 全部为新增可选能力，不传新参数时行为与 1.8.0 完全一致；`WorkflowBusinessApplyApi` 新增一个方法，自定义实现该接口的代码需要实现 `updateFilterAttributes` | 业务按需上报可筛属性；切换到属性筛选前先回填存量申请，否则属性过滤会排除未登记的历史申请 | `WorkflowTaskAttributeFilterIntegrationTest`、`WorkflowApiSurfaceContractTest`、模块 `mvn verify` | 删除新参数与接口调用即可回退；新表无读取路径时可保留 |

## 13.1 数据权限 Grant 试点

该能力当前为**半成品**，默认 `mango.data-grant.enabled=false`（机制不生效），刷新/直链进入详情页时数据权限无法恢复（issue #1420），**禁止在生产启用**；下面是启用后的行为。

业务申请列表 `POST /workflow/business-applies/page` 与详情 `GET /workflow/business-applies/detail` 已接入数据权限 Grant：
列表成功响应带 `X-Mango-Data-Grant`，详情请求回传该头时在进入 Controller 前判定记录是否在集合内，不在集合返回 404
（文案与「资源不存在」一致）。默认 `mango.data-grant.mode=optional`，未回传时行为与之前完全一致；
切到 `enforce` 后未回传 Grant 的详情请求返回 403 + `X-Mango-Data-Grant-Required: 1`。详见
[`mango-authorization-data-grant-starter`](../mango-authorization/mango-authorization-data-grant-starter/README.md)。

## 14. 相关文档

- [Workflow 办理人身份特性升级指南](../../../mango-docs/guides/operations/workflow-assignee-identity-upgrade.md)

- [前端 workflow 包](../../../mango-ui/packages/workflow/README.md)
- [能力说明维护规范](../../../mango-pmo/rules/08-capability-docs.md)

## 资源声明同步模式（#1098）

资源声明的 `sync-mode` 已收敛为 `SYNC_ALWAYS` 和 `SYNC_ONCE`：`AUTO` 映射为 `SYNC_ALWAYS`，`INIT_ONLY`、`MANUAL`、`LOCKED` 映射为 `SYNC_ONCE`。旧值仍可读取并会在启动时输出弃用告警，新声明只写新值。语义与迁移规则见 `mango-resource` README 的 `sync-mode` 章节。

### workflow_process_participant 主键

`workflow_process_participant` 的 `id` 历史上是 `AUTO_INCREMENT`（`V3__workflow_participation_auto_assignment.sql`），而实体 `WorkflowProcessParticipantEntity` 走平台雪花主键（`IdType.ASSIGN_ID`），自增属性从未被使用。`V8__workflow_process_participant_snowflake_id.sql` 去掉了自增属性，列类型与已有数据不变；`V3` 的 `INSERT ... SELECT` 依赖自增，但它在 `V8` 之前执行，全新安装不受影响。
