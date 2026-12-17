# 标准交付记录

## 1. 元数据

- 任务 ID：Issue #1613（平台任务分页 `claimTime` 排序对派单任务无效）
- 交付模式：STANDARD
- 需求影响：L1 - 修复列表排序 SQL，不改变接口契约
- 方案风险：L2 - 排序键从单列改为 `coalesce` 到业务快照列，需验证与展示值一致且不影响空值归尾
- 最终风险：L1 - 单条 SQL 排序分支改动，已有集成测试覆盖升序/降序与回归
- 工作区决策：REUSE - 复用于 `/data/work/mango/mango-1613-claimtime-sort`（分支 `fix/1613-claimtime-sort`，preflight M01=REUSE）

## 2. 目标与范围

- 目标：`POST /workflow/tasks/page-by-business-key` 按 `sortBy=claimTime` 排序时，平台派单任务与列表展示值同口径排序，`asc`/`desc` 正确翻转。
- 成功条件：真实启动服务后，插派单任务 fixture 调用接口返回顺序正确；集成测试覆盖旧 SQL 会失败的新用例；模块测试与门禁全绿。
- 处理范围：`WorkflowTaskHistoryMapper.xml` 的 `claimTime` 排序分支与 `WorkflowTaskHistoryMapperIntegrationTest` 用例；相关 README/指南/变更记录。
- 不处理范围：不改 `WorkflowTaskBusinessQueryService#resolveClaimTime` 展示逻辑、不改其他排序字段、不改数据库结构、不改权限与租户隔离。

## 3. 可观察系统要求

| ID | 参与者或入口 | 输入或前置条件 | 预期行为 | 失败语义 | 验收标准 |
|---|---|---|---|---|---|
| R1 | `POST /workflow/tasks/page-by-business-key` | 租户内两条派单任务（`assignSource=DEFINITION`，引擎 `CLAIM_TIME_` 为空，快照 `claim_time` 10:00:45 / 10:01:30） | `sortBy=claimTime, sortOrder=asc` 返回先 10:00:45 后 10:01:30；`desc` 相反 | 无快照时间的任务仍为空值归尾 | 真实服务 18014 接口返回 T1613A→T1613B（asc）、T1613B→T1613A（desc），total=2 |
| R2 | 同一接口（非派单/自领任务） | 引擎 `CLAIM_TIME_` 非空 | 仍按引擎认领时间排序，不回归 | — | 集成测试 `sortsDispatchedTasksBySnapshotClaimTimeInBothDirections` 现有用例通过 |

## 4. 技术决定

| ID | 对应要求 | 接口/数据/权限/兼容性决定 | 影响路径 | 回滚方式 |
|---|---|---|---|---|
| D1 | R1、R2 | `claimTime` 排序分支由 `case when t.CLAIM_TIME_ is null ... / t.CLAIM_TIME_` 改为 `case when coalesce(t.CLAIM_TIME_, ct.claim_time) is null then 1 else 0 end asc, coalesce(t.CLAIM_TIME_, ct.claim_time)`，与 `resolveClaimTime` 展示值一致 | `mango/mango-platform/mango-workflow/mango-workflow-core/src/main/resources/mapper/workflow/WorkflowTaskHistoryMapper.xml` | 回退两行 SQL 即可恢复原排序 |
| D2 | R1 | 新增集成测试覆盖升序/降序并断言旧 SQL 无法通过；同步 README 与业务指南/变更记录说明口径 | 测试与文档路径 | 回退测试与文档改动 |

## 5. 实施清单

| ID | 对应决定 | 顺序 | 改动路径 | 完成条件 |
|---|---|---|---|---|
| W1 | D1 | 1 | `mango/mango-platform/mango-workflow/mango-workflow-core/src/main/resources/mapper/workflow/WorkflowTaskHistoryMapper.xml` | SQL 改动编译并通过集成测试 |
| W2 | D2 | 2 | `mango/mango-platform/mango-workflow/mango-workflow-core/src/test/java/io/mango/workflow/core/service/impl/WorkflowTaskHistoryMapperIntegrationTest.java` | 新用例通过且旧 SQL 反跑失败 |
| W3 | D2 | 3 | `mango/mango-platform/mango-workflow/README.md`、`mango-docs/guides/business-integration/workflow-business-approval.md`、`mango-docs/changelog/business-integration/workflow-business-approval.md`、本记录 | 文档门禁通过 |

## 6. 验收映射与结果

| 要求 ID | 验证方式 | 命令或步骤 | 结果 | 证据 |
|---|---|---|---|---|
| R1 | 单元/集成测试 | `mvn -o -pl mango-platform/mango-workflow/mango-workflow-core -Dtest=WorkflowTaskHistoryMapperIntegrationTest test` | PASS：33 tests，含 `sortsDispatchedTasksBySnapshotClaimTimeInBothDirections`；旧 SQL 反跑失败（期望 T6 实际 T2） | surefire 报告 |
| R1 | 真实服务复测 | 18014 登录后插入 fixture（apply 8001/8002、T1613A/T1613B、current_task 1/2 快照 10:00:45/10:01:30），调用 `POST /workflow/tasks/page-by-business-key {"businessType":"VERIFY_1613","sortBy":"claimTime","sortOrder":"asc|desc"}` | PASS：asc T1613A→T1613B；desc T1613B→T1613A；total=2 | 本记录与接口响应 |
| R2 | 集成测试 | 同 R1 的测试类 | PASS：既有非派单排序用例保持通过 | surefire 报告 |

## 7. 例外与剩余风险

- 未在独立微服务/远程形态下复测，仅在单体本地真实 MySQL/Flowable 服务（18014）验证；SQL 层变更不依赖部署形态。
- 真实 MySQL 复测 fixture 是手插 `ACT_HI_TASKINST` + `workflow_business_apply_current_task` 快照行，未走完整「派单→引擎任务」链路；引擎认领时间非空路径由既有测试覆盖。
