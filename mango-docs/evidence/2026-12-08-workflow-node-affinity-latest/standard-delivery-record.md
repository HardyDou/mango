# 标准交付记录

> **结论：** 节点亲和 `NODE_AFFINITY` 的历史办理人取值由「最早」改为「最近」，三处历史查询排序倒序；`nodeAffinityScope`、`nodeAffinityFallback`、候选集校验与三层回溯顺序不变。模块 `mvn verify` 通过（284 tests，0 failure），无数据库结构与升级动作。

## 1. 元数据

- 任务 ID：Issue #1556 `[workflow] 节点亲和取最早办理人，驳回重提后派给最先接手的人`
- 交付模式：STANDARD
- 需求影响：L2 - Mango 平台审批能力的自动派单可观察行为变化，影响所有使用 `NODE_AFFINITY` 的节点
- 方案风险：L2 - 只改三处 SQL 排序与注释/文档，无结构、接口、权限变化；风险集中在「最早」→「最近」的语义切换本身
- 最终风险：L2
- 工作区决策：CREATE（preflight 判定 worktree-required，worktree `/data/work/mango/mango-1556-node-affinity-latest`，分支 `fix/1556-node-affinity-latest`，base `origin/main@a1f0cf02f`）

## 2. 目标与范围

- 目标：节点亲和应把任务派给「最近办过该节点的人」，而不是「最先接手的人」。
- 成功条件：同一节点存在多条办理记录时，命中时间最新的一条（时间相同按 id 最新）；跨实例回溯仍以「最近一次申请」优先。
- 处理范围：`WorkflowAutoAssignmentSelector` 的 `instanceNodeHandlers`、`businessKeyNodeHandlers`、`affinityKeyNodeHandlers` 三处排序；`WorkflowAutoAssignmentStrategy.NODE_AFFINITY` 枚举注释；`mango-workflow/README.md`、能力变更索引与沿用该表述的升级说明；相关集成测试断言。
- 不处理范围：`AFFINITY`（流程亲和，本身按最近，且实例内）、`ROUND_ROBIN`、`LEAST_TASKS` 策略；`nodeAffinityScope` 语义；数据库结构与 Flyway；前端节点配置面板（无字段变化）；不新增「最早/最近」开关。

## 3. 可观察系统要求

| ID | 参与者或入口 | 输入或前置条件 | 预期行为 | 失败语义 | 验收标准 |
|---|---|---|---|---|---|
| R1 | 审批节点 AUTO + `NODE_AFFINITY`，`nodeAffinityScope=PROCESS_INSTANCE` | 同实例同节点先 `CLAIM`(用户 A) 后 `COMPLETE`(用户 B)，A、B 都在候选集 | 自动派单命中 B | 无历史时按 `nodeAffinityFallback` 回退，行为不变 | 集成测试断言返回 B |
| R2 | 同上，`nodeAffinityScope=BUSINESS_KEY/AFFINITY_KEY` | 最近一次申请里该节点最新办理人是 B，旧申请办理人是 A | 命中 B；B 不在候选集时继续向前回溯至 A | 三层都无有效候选人时按 `nodeAffinityFallback` 回退 | 集成测试覆盖跨实例回溯仍取最近申请 |
| R3 | 退回后同实例重新到达该节点 | A 先办、B 后办同节点 | 派给 B | 与 R1 相同回退语义 | 与 R1 同一查询路径覆盖 |
| R4 | 其它策略与回退 | `AFFINITY`、`ROUND_ROBIN`、`LEAST_TASKS`、四种 `nodeAffinityFallback` | 行为与本改动前完全一致 | 不变 | 既有用例保持通过 |

## 4. 技术决定

| ID | 对应要求 | 接口/数据/权限/兼容性决定 | 影响路径 | 回滚方式 |
|---|---|---|---|---|
| D1 | R1、R3 | `instanceNodeHandlers` 排序 `created_time asc, id asc` → `desc, desc` | `mango/mango-platform/mango-workflow/mango-workflow-core/src/main/java/io/mango/workflow/core/service/impl/WorkflowAutoAssignmentSelector.java:159-170` | 改回 `asc` |
| D2 | R2 | 跨实例两处查询保留 `apply.created_time desc, apply.id desc`（最近申请优先），实例内改 `record.created_time desc, record.id desc` | 同文件 `businessKeyNodeHandlers`（:175-195）、`affinityKeyNodeHandlers`（:197-212） | 同上 |
| D3 | R1-R3 | 不加开关、不新增枚举值：`NODE_AFFINITY` 语义统一为「最近」，避免同一概念两种模式并存 | `mango-platform/mango-workflow/mango-workflow-api/src/main/java/io/mango/workflow/api/enums/WorkflowAutoAssignmentStrategy.java:11` | 回滚 D1/D2 即回到旧语义 |
| D4 | 兼容性 | 无 DDL、无接口/权限码变化；`nodeAffinityScope`、回溯上限 200、`UNCLAIM` 不参与候选过滤均不变 | `mango-workflow/README.md`、`mango-docs/changelog/business-integration/workflow-business-approval.md` | 文档回退随代码回退 |
| D5 | 会签风险 | 会签节点最后一个操作是驳回者时，重新提交会派回该驳回者；属期望行为，交付记录登记为已知语义 | 同上能力说明 | 如需恢复「最早」需新增策略值（未实现） |

## 5. 实施清单

| ID | 对应决定 | 顺序 | 改动路径 | 完成条件 |
|---|---|---|---|---|
| I1 | D1 | 1 | `WorkflowAutoAssignmentSelector.java` `instanceNodeHandlers` | 排序倒序，`mvn verify` 通过 |
| I2 | D2 | 2 | 同文件 `businessKeyNodeHandlers`、`affinityKeyNodeHandlers`（排序 + 两处 Javadoc「最早」→「最近」） | 同上 |
| I3 | D3 | 3 | `WorkflowAutoAssignmentStrategy` 枚举注释 | 注释与实现一致 |
| I4 | R1、R2 | 4 | `WorkflowTaskRuntimeServiceImplIntegrationTest`：用例更名 `nodeAffinityUsesLatestSameNodeHandlerAndAppliesConfiguredFallback`，断言 20L→10L | 用例通过 |
| I5 | D4 | 5 | `mango-workflow/README.md:251`、`mango-docs/guides/operations/workflow-approval-candidate-expand-upgrade.md:56`、`mango-docs/changelog/business-integration/workflow-business-approval.md` 新增 #1556 条目 | 文档无「最早办理人」残留（历史变更索引条目除外） |

## 6. 验收映射与结果

| 要求 ID | 验证方式 | 命令或步骤 | 结果 | 证据 |
|---|---|---|---|---|
| R1、R3 | 集成测试（H2 + 真实 JDBC 查询） | `mvn -o -pl mango-platform/mango-workflow/mango-workflow-core -am test -Dtest=WorkflowTaskRuntimeServiceImplIntegrationTest` | PASS（28 tests，0 failure） | `WorkflowTaskRuntimeServiceImplIntegrationTest` 用例 `nodeAffinityUsesLatestSameNodeHandlerAndAppliesConfiguredFallback` 断言 `nodeAffinityCandidate` = 10L |
| R2 | 集成测试 | 同上类的 `nodeAffinityBusinessKeyScopeReusesHandlerFromPreviousInstanceOfSameBusinessKey`、`nodeAffinityAffinityKeyScopeBacktracksLatestInstancesAndFallsBackWhenHandlersAreNotCandidates`、`nodeAffinityAffinityKeyScopeDoesNotCrossBusinessTypeOrBusinessKeyOwners` | PASS | 同上 surefire 报告 |
| R4 | 模块全量测试与质量门禁 | `mvn -o -pl mango-platform/mango-workflow/mango-workflow-api,mango-platform/mango-workflow/mango-workflow-core verify` | PASS（284 tests，0 failure，5 skipped 为既有 `WorkflowMigrationUpgradeIntegrationTest` 跳过） | `mango-platform/mango-workflow/mango-workflow-core/target/surefire-reports/` |
| R1-R4 | 测试质量门禁 | `node mango-pmo/tools/test-quality-check.mjs --base origin/main` | PASS: 1 file(s) | 命令输出 |
| R1、R2 | 业务链路集成测试（Flowable 引擎 + 审批配置） | `mvn -o -pl mango-platform/mango-workflow/mango-workflow-core test -Dtest=WorkflowTaskRuntimeServiceIntegrationTest` | PASS（26 tests） | 含 `NODE_AFFINITY`、`AFFINITY_KEY`、`ROLE_NODE_AFFINITY_RETURN` 场景，以及 `nodeAffinityRejectThenResubmitDispatchesToLatestHandler`、`nodeAffinityAcrossInstancesPrefersLatestApplyThenLatestHandler`（钉住「申请时间分层」前缀）、`nodeAffinityFallsBackToNextRecentHandlerWhenLatestIsNotCandidate`（最近办理人已不在候选集时逐条回退） |
| R1、R2 | 跨实例查询执行计划（真实 MySQL 8.4） | 在 `127.0.0.1:33306` 新建库 `mango_explain_1556`，按 `db/migration/workflow/V1..V8` 建真实表结构并灌 2000 条 `workflow_business_apply` / 5000 条 `workflow_task_record`，对 `businessKeyNodeHandlers`、`affinityKeyNodeHandlers` 各执行一次 `EXPLAIN` | 均走 `idx_workflow_business_apply_biz_latest` / `idx_workflow_business_apply_affinity`（ref/range，2 行）+ `idx_workflow_task_record_proc`（ref，约 3 行），只剩 `Using temporary; Using filesort`（排序 + `limit 200`）；未额外加索引。未 `ANALYZE` 前优化器曾选 hash join 全表扫描（5000 行），统计刷新后消失 | 本机 MySQL 8.4.11 执行计划输出 |
| R2 | 真实 MySQL 8.4 + Flowable 引擎端到端 | 本机 `127.0.0.1:33306` 建库 `mango_verify_1556`，以 MySQL 数据源执行 A 领取→释放→B 领取→B 驳回→重新提交，分别覆盖 `AFFINITY_KEY` 与 `BUSINESS_KEY` 复用范围 | PASS：两种范围下重新提交后节点任务 assignee 均为 `finance`（最近办理人），旧行为会落到 `admin` | 临时验证用例未入库，结果见 PR #1557 评审说明 |

## 7. 例外与剩余风险

- 行为切换无开关：所有使用 `NODE_AFFINITY` 的节点一起变化；如需保留「最早」，必须新增策略枚举值（本次不实现，已登记在 D3/D5）。
- 会签或多人接手的节点：最后操作者可能只是点了驳回的人，重新提交会回到该人；已与需求方确认这是期望语义。
- 已在真实 MySQL 8.4 + Flowable 引擎下复现用户场景：`AFFINITY_KEY`、`BUSINESS_KEY` 两种复用范围各一条用例，A 领取→释放→B 领取→驳回→重新提交后派单均落到 B（`finance`）。
- 未验证：完整 monolith 应用（含权限、租户、前端）的 HTTP 端到端链路，以及 UI 走查（本次无前端改动）。
- 未执行：`mango-release` 发布流程与本 PR 无关，发布批次由发布负责人决定。
- 排序兜底：`workflow_task_record.created_time` 为 `datetime`，同秒批量写入时靠 `id desc` 兜底。`id` 在 `V1__init_workflow.sql` 中即 `bigint NOT NULL`（无 `AUTO_INCREMENT`），由 `BaseEntity` 的 `@TableId(type = IdType.ASSIGN_ID)` 雪花生成（`V8__workflow_process_participant_snowflake_id.sql` 与本表无关，它只是去掉 `workflow_process_participant` 遗留的自增属性）。单实例内雪花 ID 单调递增，同一秒多条记录取 `id desc` 即最后写入的一条；多实例并发写入同一秒时顺序可能交错，极端情况仍可能取错，属可接受残余风险。
- 发布义务：`NODE_AFFINITY` 无开关且所有节点一起变更，发布批次必须在 `mango-ui/.changeset/release-notes.txt` 的 Changed 段单列一条，明确写出「驳回/退回后重新提交会派给最近的办理人，与旧行为（最早办理人）不同」。
