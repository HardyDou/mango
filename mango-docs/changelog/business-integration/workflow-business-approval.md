# 业务审批接入：历史变更索引

> 本页只用于追溯历史影响，不是当前接入入口。当前步骤请回到[业务审批接入](../../guides/business-integration/workflow-business-approval.md)。

## 7. 变更影响记录

- 2026-12-22 Issue #1643：`NODE_AFFINITY` 的亲和命中（`PROCESS_INSTANCE`/`BUSINESS_KEY`/`AFFINITY_KEY`）不再推进 ROUND_ROBIN 游标 `workflow_auto_assignment_state.last_assigned_user_id`，只有轮询兜底、轮询平手或独立 ROUND_ROBIN 选中才推进；修复亲和命中后后续轮询漏轮、派单不均。配置项、接口和数据库结构不变。

- 2026-12-22 Issue #1644：新增 `autoAssignmentStrategy=TOTAL_TASKS`，按累计有效工作量选择最少者；`workloadScope` 支持 `ALL`/`PROCESS_DEFINITION`/`NODE`（`workloadProcessDefinitionKey`、`workloadNodeKey` 可覆盖当前流程/节点），`workloadDefinition` 支持 `COMPLETED_TASK`（完成任务记录）与 `COMPLETED_PROCESS`（已完成流程参与人去重），`workloadTieBreaker` 支持 `ROUND_ROBIN`/`RANDOM`。`LEAST_TASKS` 改为批量查询当前活动任务并用同一 `workloadTieBreaker` 处理平手（默认轮询），不再固定偏向最小 userId。接口入参、权限和数据库结构不变。

- 2026-12-22 Issue #1645：`mango-workflow-api` 新增 `WorkflowAutoAssignmentStrategyProvider` SPI 与 `WorkflowAutoAssignmentContext`，节点 `autoAssignmentStrategy` 可配置业务策略码；同类 Spring Bean 在 workflow 服务宿主侧被发现，内置编码不可覆盖。Provider 返回空、非候选、抛异常或未注册时回落 `ROUND_ROBIN`，候选资格、出勤、权限和租户校验不绕过。内置四策略保持默认兼容。

- 2026-12-16 Issue #1529：审批时间线 `WorkflowApprovalTimeline` 不再把内部 `taskDefinitionKey` 作为用户可见文案渲染，仅展示操作人、动作、意见等可读字段。接口返回字段、权限、租户隔离与数据不变。

- 2026-12-16 Issue #1613：`POST /workflow/tasks/page-by-business-key` 的 `sortBy=claimTime` 改为与展示值同口径排序（`coalesce(引擎 CLAIM_TIME_, 申请当前任务快照 claim_time)`），平台派单任务（`assignSource=DEFINITION`）不再因引擎认领时间为空全部落到 `ID_` 兜底，`asc`/`desc` 排序正确翻转。请求参数、响应字段、权限码、租户隔离与数据库结构不变。

- Issue #1556 把节点亲和 `NODE_AFFINITY` 的历史办理人取值从「最早」改为「最近」：同实例同节点按 `workflow_task_record` 的 `created_time`、`id` 倒序取最近办理人；`nodeAffinityScope=BUSINESS_KEY|AFFINITY_KEY` 的跨实例回溯仍先取最近一次申请，再取该申请内最近办理人。典型影响：节点 1 上 A 领取后释放、B 领取后驳回，业务重新提交（同一 `businessKey`）时任务派回 B，不再派回最先接手的 A；同一实例内退回后重新到达该节点时也派给最后一次处理该节点的人。`nodeAffinityScope`、`nodeAffinityFallback`、候选集校验、三层回溯顺序与 200 条回溯上限、`AFFINITY`/`ROUND_ROBIN`/`LEAST_TASKS` 行为、权限码、租户隔离与数据库结构均不变，无需升级动作。

- Issue #1437 把 `POST /workflow/tasks/page-by-business-key` 的状态参数从三态改为「分组值 + 细状态值」双入口：`statuses` 仍接受 `TODO`、`DONE`、`CANCELED` 三个分组，也可直接传 `COMPLETED`、`REJECTED`、`RETURNED`、`WITHDRAWN`、`TERMINATED` 五个细状态，多值取并集。`DONE` 现在包含本人驳回或退回、随后流程实例被删除的任务（依据任务级处理记录判定），被他人驳回牵连作废的任务仍归 `CANCELED`；五个细状态互斥且覆盖全量（`TERMINATED` 兜底「他人驳回导致本任务被作废」），`statuses=[DONE, CANCELED]` 与不传状态的行集完全一致。返回的 `status` 仍是三态，`cancelCause` 继续只用于展示（`DONE` 行也可能带 `cancelCause`）。处理人部门档改由平台数据范围（资源码 `workflow:task:list`）按登录人下发，业务不再传 `deptIds`（该参数废弃，传入会被拒绝），`scope=ORG` 改为报错并提示改用数据范围；数据范围配置为「全部」但用户缺少 `workflow:task:all` 时退化成本人范围并记 WARN，`TENANT`、`CUSTOM` 同样退化为 `SELF`。不传 `statuses` 与 `scope` 时生成的 SQL 与 `1.15.0` 逐字节一致，权限码、租户隔离、分页排序与错误码不变。

- Issue #1294 让一个工作台列表同时展示多个业务类型的任务，不再需要多次查询内存合并或把多业务归一成域级 `business_type`：`POST /workflow/tasks/page-by-business-key` 新增可选 `businessTypes`（业务类型集合，最多 20 个）与 `processDefinitionKeys`（流程定义 Key 集合，最多 100 个）。`businessTypes` 非空时按集合匹配且 `businessType` 单值被忽略，两者都为空时以 `业务类型不能为空` 拒绝；`@NotBlank` 从 `businessType` 移到 `businessTypes` 元素上，历史请求（只传 `businessType`）行为与生成的 SQL 完全不变。`businessType` 单值与 `businessTypes` 同时传时以集合为准。业务类型条件、申请属性子查询（`workflow_business_apply_attribute`）、`countTasks` 与 `selectTasks` 共用同一口径，`total` 与 `rows` 不会出现口径差；数据集权限适配器按已注册的业务类型合并成一次查询，未注册的类型保持可见。不新增接口、权限码、配置项与数据库结构，`scope`、租户隔离、`businessKeys`、`applyKeyword`、排序分页与错误码均不变。

- Issue #1282 让业务列表直接拿到释放资格，不再逐行查任务详情：`WorkflowBusinessApplyCurrentTaskVO` 新增 `unclaimable`（当前用户能否释放，与 `WorkflowTaskVO.unclaimable` 同源）、`assignSource`（`WorkflowTaskAssigneeSource`，未指派为空）、`claimTime`（本人认领为领取时间，平台派单为派单到达时间，未指派为空）。三字段随当前任务快照一起读取，覆盖 `currentTask`/`currentTasks` 全部返回点（申请分页、进度、办理结果、发起结果、事件 payload），不新增接口、权限点与配置项。`AUTO_ASSIGN`、`SELF_CLAIM` 为 `unclaimable=true`，`DEFINITION`、`RETURN_ASSIGN` 等来源为 `false`；`claimStatus` 仍不能替代它（四种来源都是 `ASSIGNED`）。新增 Flyway `V6__workflow_business_apply_current_task_claim_state.sql`，给 `workflow_business_apply_current_task` 加 `assign_source`、`claim_time` 两列且不回填：升级前已存在的当前任务行 `unclaimable=false`、`claimTime` 为空，任务再次刷新或流转后补齐。释放被拒错误码不变（业务码 `417013` / 平台码 `3663`），释放、改派、流转和租户隔离语义不变。

- Issue #1248 让业务按自己的字段筛选任务列表，不再需要先查业务表拼 `businessKeys`：`CreateWorkflowBusinessApplyCommand` 新增可选 `filterAttributes`（业务自定义键值，最多 20 个），新建 `PUT /workflow/business-applies/filter-attributes`（申请 ID 放在请求体）整体覆盖同一申请的可筛属性（用于版本状态这类提交后会变化的值）；`POST /workflow/tasks/page-by-business-key` 新增可选 `applyAttributeFilters`（条件间为且、同一条件多值为或，最多 10 个条件）、`applyTimeBegin` / `applyTimeEnd` 和 `sortBy=applyTime`。属性按申请保存，同一业务键多轮申请各自保留自己的值，查 V2 的属性只返回 V2 的任务；没有登记该属性的申请不匹配，切换到属性筛选前必须先回填存量申请。新增 Flyway `V5` 表 `workflow_business_apply_attribute`；不传新参数时行为与 1.8.0 完全一致，租户隔离、`scope`、权限码、`total` 口径、`businessKeys` 和 `applyKeyword` 语义不变。默认通知的按钮目标改由业务 `customConfig` 决定：`viewPath`/`viewQuery`/`viewActionLabel` 现在对待办到达通知同样生效（此前只对终态通知生效，待办通知固定跳 `workflow:task:detail`），新增 `viewActionEnabled=false` 可完全关闭默认按钮注入；未声明这些配置时行为不变。同一批属性也进入 `WorkflowEventPayloadVO.applyAttributes`，默认通知展开为 `applyAttribute_<key>` 消息变量（多值逗号拼接），可直接用于消息模板，未登记属性时不注入。平台不回读业务表，属性由业务写入，漏更新会直接体现在筛选结果。

- 节点亲和新增跨实例复用范围：审批节点 `autoAssignmentStrategy=NODE_AFFINITY` 时可配 `nodeAffinityScope=PROCESS_INSTANCE|BUSINESS_KEY|AFFINITY_KEY`，默认 `PROCESS_INSTANCE` 与 1.7.0 完全一致。业务在 `CreateWorkflowBusinessApplyCommand` 或 `StartBusinessWorkflowCommand` 传 `affinityKey`（稳定聚合键，跨提交不变，不要带版本号），平台按“当前实例 → 同一业务键 → 同一亲和键”逐层取历史节点办理人，命中者仍须在当前候选集内，否则继续回溯（最多 200 条）或走 `nodeAffinityFallback`。新增 Flyway `V4__workflow_node_affinity_scope.sql`：`workflow_business_apply` 加可空 `affinity_key` 和 `(tenant_id, business_type, affinity_key, process_instance_id)` 索引，不回填历史数据；未传亲和键或未登记申请中心的流程退化为实例级。自动派单审计记录补充 `nodeAffinityScope`、`nodeAffinityHit`。权限码、租户隔离、驳回/撤回语义、`AFFINITY` 与 `ROUND_ROBIN` 行为不变。
- Issue #1231 为 `POST /workflow/tasks/page-by-business-key` 增加可选参数 `applyKeyword`：模糊匹配申请编号（`apply_code`）、申请标题（`apply_title`）、申请摘要（`apply_summary`），输入中的 `%`、`_` 按字面匹配；`keyword` 语义不变，仍只匹配任务名称和节点定义 Key。业务需要平台侧按自己的字段（保函种类、项目编号等）搜索时，在创建申请单时把可检索文本写进 `applySummary`，推荐 `名称：值，名称：值` 结构；摘要创建后不再更新，提交后会变的业务值不能依赖它。变量白名单过滤和平台侧业务列本次不提供，业务字段的多选精确筛选继续使用 `businessKeys`。数据库结构、权限码、租户隔离、分页与排序口径不变。

- 新增 Workflow 节点亲和自动派单：审批节点 `assignmentMode=AUTO` 时可选 `autoAssignmentStrategy=NODE_AFFINITY`，优先派回同一流程实例、同一节点最早处理过任务且仍在候选集中的用户；无历史办理人或历史办理人已不在候选范围时，按 `nodeAffinityFallback` 回退到待领取、轮询、随机或任务量最少，默认待领取。该能力复用现有自动派单事务、候选解析和审计记录，不改变数据库结构、权限码和页面入口。

- Issue #1223 将 `POST /workflow/tasks/page-by-business-key` 的 `businessKeys` 改为可选：不传或为空表示只按 `businessType`、`scope`、阶段、任务状态、处理人、时间和分页查询，`total` 按任务数统计；传入 `businessKeys` 时仍按业务主键收窄。业务列表不再需要先查业务表取候选业务键，也不会因为业务键数量上限丢数据；不传业务键时不做逐申请 `WorkflowBusinessApplyDataPermissionProvider` 收窄，范围由租户、`scope` 和权限码决定。请求与响应字段、权限码、租户隔离和数据库结构不变。

- Issue #1220 修复 `POST /workflow/tasks/page-by-business-key` 在启用默认租户插件时 500：平台租户插件按 `act_*`、`flw_*` 前缀跳过 Flowable 引擎表，不再向 `ACT_HI_TASKINST`、`ACT_HI_IDENTITYLINK`、`ACT_RU_IDENTITYLINK` 追加不存在的 `tenant_id` 条件。租户隔离仍由 `workflow_business_apply.tenant_id` 收敛；业务项目可删除自己追加的 `ACT_*` 排除表配置。接口字段、权限码、事件、状态流转和页面 key 不变。

- Issue #1191 为 `POST /workflow/tasks/return` 增加可选 `targetAssigneeUserId`：退回后在同一事务内把本次退回新建的唯一任务指派给指定用户（`identity_user.id` 或 `username`），目标用户必须是当前租户启用成员；不要求退回人具备目标节点候选资格或 `transfer` 动作。目标用户无效、未生成任务或新建多条任务时以 `TASK_INVALID` 失败并整体回滚。业务审批发起、通过、驳回、撤回、事件类型、权限、租户隔离和页面 key 不变。

- Issue #1182 修复消息自定义按钮打开失败：工作流终态消息缺少可达兜底时，平台下发 `fallbackTargetKey=notice:site-message`，前端按「主目标 → fallbackTargetKey → 消息中心」解析，解析不到才提示原因，不再把用户停在“目标未注册或当前无权访问”。通知目标、事件类型、权限码、申请状态流转和审批接口不变；业务需要按钮直达自己的详情页时，在申请快照 `customConfig.viewPath` 配置站内路径。


- Issue #1179 修复审批退回的静默成功：`POST /workflow/tasks/return` 在引擎变更活动状态后校验目标节点确实产生待办任务，并在流程推进后校验没有停在原节点；不满足时以 `TASK_INVALID` 失败并回滚，不再返回成功。成功响应的 `actionResult` 由错误的 `COMPLETE` 改为 `RETURN`。退回仍然不需要回退连线、不需要目标节点动作配置、不需要历史活动 ID；目标为网关或汇聚时按流程定义解析到上游最近的已完成用户任务，多个候选或无候选时报错；业务审批发起、通过、驳回、撤回、事件类型、权限、租户隔离和页面 key 不变，业务侧只需要把退回失败按错误处理，不要先写“已退回”。

- Issue #732 新增租户隔离的 Workflow 参与关系 API 和审批节点自动派单。业务可通过 `participantUserIds` 原子声明只读参与人，历史参与关系与任务操作权限保持分离；流程设计器中旧节点缺少 `assignmentMode` 时按 `CLAIM`，显式 `AUTO` 时可使用数据库游标保护的 `ROUND_ROBIN`、按活动任务数选择的 `LEAST_TASKS` 或流程实例最近处理人优先的 `AFFINITY`（未命中回退 `LEAST_TASKS`），空候选返回 `AUTO_ASSIGN_NO_CANDIDATE` 并回滚。设计器候选项改由 Workflow 自有接口和可替换 `WorkflowDesignerOptionProvider` 提供，只使用 Workflow 定义权限并从可信上下文派生租户。V3 仅回填可证明的稳定用户 ID，username-only 历史不授权。

- Issue #870 为业务申请详情、历史、最新进度和流程详情增加 `WorkflowBusinessApplyDataPermissionProvider` 扩展点。业务模块在同一 Workflow 运行时中注册 Provider，并按 `businessType` 从自己的业务表校验 owner、组织和租户；普通业务员不再依赖全局 `workflow:business-apply:detail`。Workflow 使用持久化申请事实构造权限上下文，无权时返回 `APPLY_ACCESS_DENIED`，批量进度过滤无权记录。Provider 运行在实际承载 Workflow 服务的应用中，业务查询通过公开 Workflow API 完成；完整接入边界见 [Workflow README](../../../mango/mango-platform/mango-workflow/README.md#业务申请数据权限)，长期能力文档边界见 [能力说明维护规范](../../../mango-pmo/rules/08-capability-docs.md)。升级验证覆盖业务详情正反权限用例和业务代理兼容路径移除。
- Issue #902 为业务事件回调增加 `WorkflowBusinessApplyApi.findByProcessInstance()` 内部读取契约。事件订阅方只传 `processInstanceId`，本地调用直接读取持久化关联，远程调用走受签名保护的 `INTERNAL` HTTP 入口；调用方不能覆盖租户或 owner。页面、用户请求和普通业务查询继续使用 `detail`、`history`、`latestProgress`、`byProcessInstance`，并继续执行 `WorkflowBusinessApplyDataPermissionProvider` 校验。

- 2026-08-03 修复空库 Bootstrap 装配业务 starter 时公开 Workflow API 注入提前创建 Flowable 的问题。Bootstrap 只注入延迟解析的公开 API 代理，migration 后的 Resource step 仍按需发布定义，Runtime 仍使用原 Controller。业务继续依赖 `mango-workflow-api`，不需要改为 core service、恢复 `forceSync()`、手工建表或开启 Flowable 自动建表。

- Issue #606 为开启 demo 资源的租户 `1` 默认 `ROLE_ADMIN` 初始化 `workflow:definition:list = ALL`，使全新数据库中的流程定义管理分页可读取租户内已发布定义；`INIT_ONLY` 首次遇到已有数据范围时保留人工配置。该修复不改变业务模块按 `definitionKey` 发起审批、任务办理、回调、状态回写或租户隔离；`startEntryVisible=false` 仍只隐藏审批中心发起入口，不隐藏流程定义管理记录。

- Issue #613/#614 修复工作流通知接收人和异步应用上下文：流程完成、驳回和结束事件携带原申请人，终态通知只发送给 `applicantId`；`workflow.task.advanced` 对共享候选任务按候选用户、角色、岗位、组织扩展同一个 `taskId`，对并行或多实例的已分配任务按每条运行时任务及其 `assigneeId` 分开发送。事件同时携带 `tenantId`、`appCode`、`realm`，Notice 本地和远程监听器发送前恢复这些字段，角色成员按原应用与登录域解析。没有有效接收人的事件直接跳过；`ORG_LEADER` 仍不扩大为整个组织。

- Issue #506 为 Maven `1.0.20` 已执行 Workflow V1 的数据库增加安全前向迁移。升级版本只兼容已知的 `1.0.20` V1 checksum，并通过 V2 幂等补齐 7 个审计列；`1.0.21`/`1.0.22` 创建的新数据库已有列时不会重复添加，未知 checksum 继续由 Flyway 阻断。业务审批 API、流程状态、权限、租户和页面行为不变；升级后检查 `flyway_schema_history_workflow` 的 V1/V2 状态和 Workflow README 列出的审计列。

- PR #502 统一由 `mango-workflow-api` 提供参数校验约束，starter Controller 继承契约而不重复声明。业务审批的 HTTP/Java API、请求与响应结构、校验规则、流程状态流转、权限和事件行为不变，业务调用方无需改造。

- PR #497 只把 Workflow 发布 Notice 事件时的租户标识显式写入事件契约，并同步 Payment 直接消费者；工作流定义、发起/审批/退回接口、业务状态回写、菜单权限和页面入口不变。业务审批通知继续使用既有业务类型与模板；未配置外部渠道账户时按 Notice 原有重试或取消策略处理。

- v2026.06.30-maven-1.0.1-admin-branding-cli-release 只对齐固定后端 Maven `1.0.1`、前端 npm 批次和 CLI/starter 版本锁；不改变业务审批发起、审批回调、状态回写、流程页面 key、后端公开 API、配置、菜单、权限、租户隔离、启动方式和运行时行为。业务项目应成组升级本发布批次的后端 `<mango.version>` 和前端 `@mango/*` 包，避免新旧前端依赖混装。

- v2026.06.29-workflow-return-cli-db-release 发布工作流退回能力和前端聚合版本锁。既有审批发起、通过、驳回、撤回和事件订阅流程保持兼容；使用退回动作前，先完成资源同步并给角色授予 `workflow:task:return` 权限。

## 9. 变更影响记录

- 2026-07-22 富文本托管图片基础能力因前端固定依赖传播，将 `@mango/workflow` 升至 `1.0.34`、`@mango/workflow-business-example` 升至 `1.0.33`；本次仅对齐 npm 版本矩阵，不新增或修改审批组件、审批发起、任务办理、回调、状态回写、流程页面 key、API、菜单、权限、租户隔离或本场景验收步骤。

- MySQL 8.4 告警治理将 Workflow 空库基线改为 `utf8mb4` 和无整数显示宽度 DDL，并把生成后端的 Flyway 基线对齐到 11.20.3；审批发起、任务办理、回调、状态回写、页面 key 和公开 API 均不改变。既有生产库不由本次基线改写转换字符集，新建数据库直接采用新基线。

- PR #490 一次性治理 Workflow 后端架构债务并重建空白数据库初始化边界：公开 HTTP 路径、Java API、任务流转、事件类型和业务审批接入方式保持不变；Flyway 只保留纯 DDL 的 V1，Flowable 必需元数据由启动初始化器按缺失项补齐，三条示例流程改为 `META-INF/mango/demo/` 下的 `INIT_ONLY` 声明且默认不加载。业务项目继续只依赖 `mango-workflow-api` 或 remote starter；本次数据库基线只支持新数据库，演示环境需显式设置 `mango.resource.registry.demo-enabled=true`。

- v2026.07.11-maven-1.0.14-cli-release 仅将当前后端实现向前发布为 Maven `1.0.14` 并更新 CLI 后端版本锁；不改变流程定义、业务申请/审批 API、任务操作、工作流事件、数据权限或验收步骤。

- v2026.07.11-npm-readme-forward-release 仅向前发布已更正的 package README 并传播精确 npm 依赖版本；不改变流程定义、业务申请/审批 API、任务操作、工作流事件、数据权限或本场景验收步骤。

- v2026.07.08-admin-page-layout-release 只发布后台统一页面骨架组件、运营列表页 CLI/starter 模板和前端 npm 版本锁；不改变业务审批发起、审批回调、状态回写、流程页面 key、后端公开 API、配置、菜单、权限、租户隔离、启动方式和运行时行为。业务项目升级时按发布说明成组升级前端 `@mango/*` 包和 `@mango/cli`。

- 本次 PR 将业务审批页面需要复用的 `workflow:*` 接口权限放到业务菜单自身的 `apiCodes` 中，而不是挂到 workflow 菜单或按钮节点下。业务员、业务经理、总经理等非风控角色可以因业务菜单获得审批接口权限，但不会被自动带出审批中心、风控审批或风控工作台菜单。新业务接入审批时，应在本业务菜单声明需要的 workflow 接口权限，并由业务后端继续校验单据状态、办理人、租户和幂等。

- v2026.07.07-maven-1.0.9-api-contract-release 发布 PR #400 的 workflow API 边界治理物料，并对齐 `@mango/workflow@1.0.23`、`@mango/workflow-business-example@1.0.22`、`@mango/admin-shell@1.0.36`、`@mango/admin@1.0.41` 和 `@mango/cli@1.0.60`。业务模块发起审批、任务办理、事件订阅和进度查询应继续只依赖 `mango-workflow-api` 或 remote starter，不直接引用 workflow core service/event，也不直接读取 workflow 表；既有业务审批发起、审批回调、状态回写、流程页面 key、菜单、权限码、租户隔离和组合入口保持兼容。

- PR #400 处理 workflow API 边界治理。业务模块发起业务审批可使用 `WorkflowProcessApi.startBusinessWorkflow()` 一次性创建业务申请并启动流程；审批、保存、认领和取消认领需要同步刷新页面时，使用任务 result API 读取 `progress.currentTask`、`claimStatus`、`candidateUsers` 和 `candidateGroups`。业务后端和事件订阅方只依赖 `mango-workflow-api` 或 remote starter，不依赖 workflow core service/event，也不直接读取 workflow 表。流程页面 key、菜单、权限码、租户隔离和既有 `WorkflowBusinessApplyApi.create()` + `WorkflowProcessApi.start()` 组合入口保持兼容。

- PR #388 支持站内消息动作的 `FLOW` 目标类型，业务模块可在消息中携带流程或任务入口动作；不改变业务审批发起、审批回调、状态回写、流程页面 key、后端公开 API、配置、菜单、权限、租户隔离、启动方式和运行时行为。排查审批消息动作无法打开流程时，额外确认消息动作 `targetKey`、隐藏业务参数、流程/任务权限和对应 workflow 页面注册。

- v2026.07.02-maven-1.0.6-home-widgets-cli-release 将工作流首页小组件归属到 `@mango/workflow@1.0.20` 并更新 CLI 版本锁；不改变业务审批发起、审批回调、状态回写、流程页面 key、后端公开 API、配置、菜单、权限、租户隔离、启动方式和运行时行为。业务项目升级时按发布说明成组升级后端 `<mango.version>`、前端 `@mango/*` 包和 `@mango/cli`。

- PR #356 新增 `WORKFLOW_DEFINITION` 资源声明处理器和 `WorkflowTaskRuntimeApi` 公共任务运行时 API。业务模块可通过资源声明随模块同步流程定义，也可依赖 `mango-workflow-api` 调用待办、已办、抄送、详情、签收、办理、驳回、保存、转办、加签和流程详情能力；既有 `WorkflowBusinessApplyApi.create()` 与 `WorkflowProcessApi.start()` 审批发起方式保持兼容，不改变流程页面 key、菜单、权限码、租户隔离、业务状态回写和页面验收入口。

- PR #295 只治理 Issue #183 后端测试规范、Mockito 审计和 workflow core service 集成测试；不改变业务审批发起、审批回调、状态回写、流程页面 key、后端公开 API、配置、菜单、权限、租户隔离、启动方式和运行时行为。

- Issue #233 明确审批任务完成后的流程推进时序：业务模块同步下一节点待办、当前办理人或业务状态时，使用 `workflow.task.advanced` 或 `POST /workflow/tasks/complete-result`；`workflow.task.completed` 只表示当前任务完成，不承诺当前任务快照已刷新。

- Issue #296 新增审批退回能力：`POST /workflow/tasks/return` 使用 `workflow:task:return` 权限，支持退回到最近历史用户任务节点或 `targetTaskDefinitionKey` 指定历史节点，并返回刷新后的当前任务快照。退回语义和驳回终止不同；业务模块可用接口响应或 `workflow.task.advanced` 同步业务当前节点、当前办理人和待办摘要。

- v2026.06.27-workflow-history-dialog-release 发布 `@mango/workflow@1.0.17`、`@mango/admin-shell@1.0.29`、`@mango/grid-widgets@1.0.6`、`@mango/workflow-business-example@1.0.16`、`@mango/admin@1.0.33` 和 `@mango/cli@1.0.46`，仅对齐工作流历史弹窗标题修复的 npm 物料、聚合包和 CLI/starter 版本锁；不改变业务审批发起、审批回调、状态回写、流程页面 key、后端公开 API、配置、菜单、权限、租户隔离、启动方式和运行时行为。

- 本次 PR 修复 `WorkflowInstanceHistoryDialog` 内部历史申请标题重复显示问题，并为 `WorkflowInstanceHistory` 增加 `showTitle` 展示开关。该开关默认 `true`，业务页面直接使用历史申请组件时标题行为不变；内置弹窗会关闭组件内部标题，只保留弹窗标题。此次变更不改变业务审批发起、审批回调、状态回写、流程页面 key、后端公开 API、配置、菜单、权限、租户隔离、启动方式和运行时行为。

- Issue #275 修复标准审批任务详情页对流程定义管理接口的隐式依赖。办理人打开 `/workflow/task/detail` 或业务包装后的任务详情页时，页面只依赖任务详情、流程实例、业务申请、`formJson`、运行时变量、`renderConfig` 和可选运行时 `designerJson`；不再主动调用流程定义列表、详情或版本管理接口。业务项目不需要给普通审批办理人额外授予流程定义管理权限；若运行时详情未携带 `designerJson`，页面会降级展示审批记录，不阻断业务表单和审批操作。

- Issue #650 补齐业务运行时详情的流程图快照。`GET /workflow/tasks/detail`、`GET /workflow/processes/detail` 和兼容入口 `GET /workflow/tasks/process-detail` 使用 `LOGIN` 访问模式，已登录业务用户不需要任务详情、流程详情或流程定义管理权限；`designerJson` 按实例 `processDefinitionId` 读取不可变发布版本，历史实例不会漂移到最新定义。业务页面直接把该字段交给 `WorkflowProgressTree` 或 `WorkflowSidebar`，不要调用定义管理 API 绕行。

- v2026.06.27-system-component-release 同步发布 `@mango/workflow@1.0.16`、`@mango/workflow-business-example@1.0.15` 及其前端依赖批次，仅对齐 npm 物料和 CLI/starter 版本锁；不改变业务审批发起、审批回调、状态回写、流程页面 key、后端公开 API、配置、菜单、权限、租户隔离、启动方式和运行时行为。业务项目排查审批页面异常时，仍先确认前端包批次一致、页面 key 已注册、流程定义和任务数据有效。

- 本次 PR 调整内置审批任务详情页操作按钮栏布局：按钮栏只显示在左侧业务内容列下方并居中，右侧流程摘要栏下方不再显示操作区；内容较长时按钮栏仍在内容列底部粘性悬浮。此次变更不改变业务审批发起、审批回调、状态回写、流程页面 key、后端公开 API、配置、菜单、权限、租户隔离、启动方式和运行时行为。

- PR #268 新增 `@mango/workflow` 可复用审批详情 UI 组件：`WorkflowLayout`、`WorkflowSidebar`、`WorkflowInstanceSummary`、`WorkflowInstanceProgress`、`WorkflowDefinitionGraph`、`WorkflowDefinitionGraphDialog`、`WorkflowInstanceHistory` 和 `WorkflowInstanceHistoryDialog`。业务审批详情页可以优先使用 `WorkflowLayout + WorkflowSidebar` 组合左侧业务内容和右侧流程信息；任务详情页已复用该组件组。此次变更不改变业务审批发起、审批回调、状态回写、流程页面 key、后端公开 API、配置、菜单、权限、租户隔离、启动方式和运行时行为。业务项目继续通过 `WorkflowBusinessApplyApi.create()` 与 `WorkflowProcessApi.start()` 发起流程，并在业务后端自行校验权限、快照和幂等。

- 本次 PR 新增流程定义 `startEntryVisible` 启动入口可见性。业务内嵌流程可声明为“仅业务内嵌”，从审批中心发起流程列表隐藏；业务审批发起、审批回调、状态回写、流程页面 key、权限、租户隔离和业务上下文启动方式不变。业务模块仍应通过 `WorkflowBusinessApplyApi.create()` 与 `WorkflowProcessApi.start()` 按 `definitionKey`、`businessType`、`businessKey` 发起，并继续自行校验业务权限、快照和幂等。

- 本次 PR 新增 `@mango/grid-widgets` 我的申请系统小组件，并新增 `GET /workflow/business-applies/my/summary` 当前登录人申请统计接口；我的申请列表默认同时展示业务申请记录和直接发起的流程实例，并按流程实例 ID 去重，带 `statuses` 状态筛选时使用业务申请分页数据源。业务项目接入工作台后，可通过 `system.my-process` 展示审核中、已完成、已驳回和已撤回申请概览，列表跳转复用现有 `/workflow/task/initiated` 页面。

- Issue #264 发布 `@mango/workflow@1.0.14`、`@mango/workflow-business-example@1.0.13` 并随前端发布批次对齐 `@mango/admin-pages@1.0.11`、`@mango/system@1.0.10`；不改变业务审批发起、审批回调、状态回写、流程页面 key、公开 API、配置、权限、租户隔离、页面验收步骤、启动方式和运行时行为。本次仅同步发布锁和 package 边界，业务项目应成组升级同一批次前端包。
- PR #241 支持业务回传路径：业务系统跳转审批任务详情时可通过 `returnPath`（可选 `returnQuery`）指定审批完成后或点“返回”的落点，任务详情页顶部返回按钮按 `returnPath` 回到业务列表，不带则兜底回 Mango 默认待办/已办；同时精简审批任务详情页布局（流程信息右移、操作按钮条贴底固定）。不改变业务审批发起、审批回调、状态回写、流程页面 key、权限、租户隔离、启动方式和运行时行为。业务项目接入时，跳转 `/workflow/task/detail?taskId=xxx&returnPath=/业务列表` 即可让审批人返回业务上下文。

- 本次 PR 新增 `@mango/grid-widgets` 我的待办系统小组件，并新增 `GET /workflow/tasks/todo/summary` 待办统计接口；业务审批发起、审批回调、状态回写、流程页面 key、流程定义配置、租户隔离和页面验收步骤不变。业务项目接入工作台后，可通过 `system.my-todo` 展示待审批、待处理、待确认和已超时任务概览，列表跳转仍复用现有待办和抄送页面。

- PR #222 对齐 `@mango/numgen`、`@mango/template`、`@mango/workflow` 内部依赖的 `@mango/system` 版本到本地最新发布物料集合；不改变业务审批发起、审批回调、状态回写、流程页面 key、公开 API、配置、权限、租户隔离、页面验收步骤、启动方式和运行时行为。业务项目应成组安装同一批次的本地 `@mango/*` tarball，避免新旧内部依赖混装导致安装解析失败。

- PR #216 加固前端 `@mango/*` npm 包发布边界，非 CLI 包不再发布 `src` 等源码目录，并补充发布包 tarball 和业务消费 typecheck 基线；不改变业务审批发起、审批回调、状态回写、流程页面 key、权限、租户隔离、页面验收步骤、启动方式和运行时行为。业务项目应继续使用公开 package 入口和样式入口，升级到后续发布的新包版本后重新运行前端 typecheck。

- PR #199 将工作流菜单、接口权限和默认资源声明纳入 Resource Registry 注入链路，并修正菜单码/权限码复用风险；不改变业务审批发起、审批回调、状态回写、流程页面 key、权限判断、租户隔离和页面验收步骤。清库重建或 1.0 rebase 升级后，排查工作流菜单、待办接口 403、流程定义或节点定义缺失时，需要同时确认 `AUTH_MENU`、`API_RESOURCE`、`WORKFLOW_CATEGORY`、`WORKFLOW_TEMPLATE_CATEGORY` 和 `WORKFLOW_NODE_DEFINITION` 声明同步成功。
- PR #195 加固前端 `@mango/*` 包的 `exports`、`types` 和生成声明文件，使业务项目通过发布后的 `dist` 产物独立消费；不改变业务审批发起、审批回调、状态回写、流程页面 key、权限、租户隔离、页面验收步骤、启动方式和运行时行为。业务项目应继续使用公开 package 入口和 `./style.css`，不要依赖包内 `src` 路径。
- PR #194 发布资源注册中心版本并升级 `@mango/workflow@1.0.11`、`@mango/workflow-business-example@1.0.11`、`@mango/admin@1.0.23`、`@mango/common@1.0.10`、`@mango/cli@1.0.34` 等前端包；不改变业务审批发起、审批回调、状态回写、流程页面 key、权限、租户隔离、页面验收步骤和运行时行为。业务升级时应成组升级前端 `@mango/*` 包并刷新后端 Mango `1.0.0-SNAPSHOT` 依赖。
- PR #193 新增 `mango-resource` 注册中心并将工作流分类、模板分类、节点定义和消息模板默认数据迁移为资源声明同步；不改变业务审批发起、审批回调、状态回写、流程页面 key、权限、租户隔离和页面验收步骤。排查流程定义或节点定义缺失时，需要同时确认 `WORKFLOW_CATEGORY`、`WORKFLOW_TEMPLATE_CATEGORY` 和 `WORKFLOW_NODE_DEFINITION` 声明是否已同步。
- PR #171 将流程定义列表作为角色数据权限业务接入样例，`workflow:definition:list` 可按显式数据权限过滤；不改变业务审批发起、审批回调、状态回写、页面 key 和租户隔离方式。
- PR #153 Maven revision 支持只调整构建和发布版本解析，不改变业务审批的公开 API、配置、权限、租户、页面和运行时行为。
- PR #157 支付异常单依赖环修复和 workflow API/core 边界收敛只调整内部 Bean 依赖，不改变业务审批接入的公开 API、配置、权限、租户、页面和运行时行为。
- PR 本次持久化基线与 README 发布物料治理只补充业务开发查看 Mango 能力文档的入口，并让 npm 包携带 package README；不改变业务审批发起、审批回调、状态回写、流程页面 key、权限、租户隔离、启动和运行时行为。

- Issue #354 为 Resource Registry 增加资源类型依赖排序，仅改变同一同步批次内 handler 执行顺序，例如 `WORKFLOW_CATEGORY` 和 `WORKFLOW_NODE_DEFINITION` 先于 `WORKFLOW_DEFINITION` 同步；不改变业务审批发起、审批回调、状态回写、流程页面 key、后端公开 API、配置、菜单、权限、租户隔离、启动方式和运行时行为。排查流程定义或节点定义缺失时仍确认对应资源声明同步成功、目标 handler 消费成功以及流程定义发布结果。

- Issue #322 仅放宽 Mango 前端包在当前已认证主版本内的 `peerDependencies` 范围，并明确 `pinia@3`、`vue-i18n@10+`、`vue-router@5` 暂未纳入当前认证范围；不改变业务审批发起、审批回调、状态回写、流程页面 key、后端公开 API、配置、菜单、权限、租户隔离、启动方式和运行时行为。业务项目安装依赖时如出现 peer warning，应先按 `mango-ui/README.md` 的认证范围对齐前端包批次，审批业务异常仍按流程定义、任务运行时接口、权限和业务回调链路排查。

- v2026.07.04-maven-1.0.8-platform-release 未改动工作流业务审批接入链路，不改变业务审批发起、审批回调、状态回写、流程页面 key、后端公开 API、配置、菜单、权限、租户隔离、启动方式和运行时行为。本次首页、通知和文件发布批次不会影响审批业务排障路径，审批异常仍按流程定义、任务运行时接口、权限和业务回调链路排查。

- PR #414 仅收口首页工作台的 `我的待办`、`我的任务`、`我的申请` 小组件权限：卡片同时校验 `workflow:task:list` 和对应工作流页面入口，缺少任一项时首页显示“缺少权限”并禁用查看交互；不改变业务审批发起、审批回调、状态回写、流程页面 key、后端公开 API、配置、菜单、权限、租户隔离、启动方式和运行时行为。业务审批异常仍按流程定义、任务运行时接口、权限和业务回调链路排查。

- v2026.07.07-maven-1.0.13-menu-api-codes-release 仅发布 menuCode/apiCodes 权限模型的 Maven、npm 和 CLI 版本批次；不改变业务审批发起、审批回调、状态回写、流程页面 key、后端公开 API、配置、菜单、权限、租户隔离、启动方式和运行时行为。业务菜单仍应在自身 `apiCodes` 中声明需要复用的 workflow 接口权限，避免因接口权限带出 workflow 或风控菜单。

- v2026.07.11-npm-lock-sync-release 仅同步 `@mango/*` npm 发布批次、CLI/starter 版本锁和包消费者验证；不改变业务审批发起、审批回调、状态回写、流程页面 key、后端公开 API、配置、菜单、权限、租户隔离、启动方式和运行时行为。业务项目应将相关前端包与 `@mango/cli` 成组升级。

- Resource 历史债务治理仅迁移 Workflow Resource Handler/Provider 的本地 SPI 依赖，资源依赖排序和声明内容不变；不改变审批发起、任务处理、回调、状态回写、页面 key、API、菜单、权限、租户隔离和本场景排障步骤。

## 2026-07-20 工作流通知与菜单影响

- 审批中心的菜单入口调整为 `平台能力 / 审批中心`，原 `/workflow` 及子路由、权限码、审批 API、状态回调保持不变。
- `workflow.task.assigned` 通知会按每条当前运行时任务解析直接办理人、候选用户、`ROLE`、`POST`、`ORG` 接收目标；流程已结束或没有有效接收目标时不再投递空接收人通知。`ORG_LEADER` 不会被扩大为整个组织，仍需上游提供明确候选用户或后续增加专用接收目标能力。

## 2026-07-19 前端规范候选影响

- 本次前端规范候选只统一该前端包的组件合同、显式样式入口、Host 请求客户端注入和质量门禁；不改变审批发起、任务处理、回调、状态回写、流程页面 key、后端 API、菜单、权限和租户隔离。业务项目主动升级完整前端包矩阵后，重新执行本指南既有审批闭环即可。

## 2026-07-31 工作流通知跳转影响

- `v2026.07.31-maven-1.0.29-pmo-1.3.7-cli-1.0.93-notice-file-dialog-release` 让工作流通知携带可查看目标：待处理状态进入对应办理页，已完成、驳回或结束状态优先使用流程 `customConfig.viewPath`，缺失或无效时回退到通用任务或申请详情页。该变化只影响通知详情和实时提醒中的主操作，不改变审批发起、任务处理、回调、状态回写、流程页面 key、权限或租户隔离。业务流程如配置自定义查看页，应确认 `viewPath` 已在 Host 注册，并分别验证进行中与终态通知的跳转。

## 2026-08-03 Mango 1.0.31 发布影响

- Mango `1.0.31` 不改变审批发起、任务处理、回调、状态回写、流程页面 key、公开 API、菜单、权限或租户隔离语义。使用 `1.0.30` 或其它 `1.0.3x` 版本的业务项目应成组升级完整 release tuple，先通过独立 Bootstrap 验证 Workflow 相关 Resource 声明，再复验“发起 -> 办理 -> 终态回写 -> 通知跳转”闭环；直接读取 workflow 表或混装旧版单包都不属于该发布矩阵的受支持消费方式。

## 2026-08-06 前端依赖批次发布影响

- 本发布候选成组更新 `@mango/workflow@1.0.40`、`@mango/workflow-business-example@1.0.39` 及其固定前端依赖，但不发布 Maven，也不改变审批发起、任务处理、回调、状态回写、流程页面 key、API、菜单、权限或租户隔离语义。业务项目升级完整 npm 批次后，继续按本指南复验既有审批闭环，不能混装本批次的新旧单包。

## 2026-11-22 活动时间轴接口（Issue #1235）

- 新增 `POST /workflow/tasks/activity-timeline-by-business-key`（`WorkflowTaskRuntimeApi#activityTimelineByBusinessKey`），读取业务键下全部流程实例的活动级时间轴，含网关与事件节点，`kind` 区分 `TASK` / `GATEWAY` / `EVENT` / `OTHER`。
- 数据来源为 Flowable 历史活动表，不写 `workflow_task_record`；与既有 `trace-by-business-key` 互补，后者字段与语义不变。
- 权限复用 `workflow:task:list`；活动数超过 `unpaged-max-rows` 时以 `TASK_QUERY_INVALID` 失败；非人工活动的 `assignee` 为 null。
- 业务侧无需改动既有接入；需要完整路径时才调用新接口。
