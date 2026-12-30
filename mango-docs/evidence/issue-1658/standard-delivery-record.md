# 标准交付记录

## 1. 元数据

- 任务 ID：#1658
- 交付模式：STANDARD
- 需求影响：L2 - 修改 `PERSISTENCE_SCHEMA` 构建期持久化规则，并为业务项目新增显式主键例外清单契约
- 方案风险：L2 - 涉及 Maven 插件规则解析、运行时 Schema 校验及业务项目配置；失败会阻断构建或漏检主键，但有定向单测和既有 verify 覆盖
- 最终风险：L2
- 工作区决策：REUSE - `/data/work/mango/mango-1658`，分支 `fix/1658-composite-primary-key`

## 2. 目标与范围

- 目标：支持 PostgreSQL 分区表以 `id` 为首的复合主键，同时保持普通表必须以 `id` 作为单列主键的约束；对非分区业务表提供受控例外机制。
- 成功条件：分区表 `PRIMARY KEY (id, 分区键)` 通过 `mango:check`；普通表复合主键被拒绝；例外清单支持 owner、理由、审批、有效期及主键一致性校验；文档和 baseline 同步。
- 处理范围：`CheckMojo`、`PrimaryKeyExceptionManifestLoader`、运行时 `SchemaValidationRunner`、相关测试、持久化 README 与 PMO 规则/基线。
- 不处理范围：不自动迁移业务数据库、不更改 SQL 执行器、不提供运行时分区/例外判定。

## 3. 可观察系统要求

| ID | 参与者或入口 | 输入或前置条件 | 预期行为 | 失败语义 | 验收标准 |
|---|---|---|---|---|---|
| R1 | `mango:check` / `PERSISTENCE_SCHEMA` | 分区表 DDL，主键为 `(id, 分区键)` | 校验通过 | 报告主键规则错误 | `CheckMojoTest` 分区表测试通过 |
| R2 | `mango:check` / `PERSISTENCE_SCHEMA` | 非分区表复合主键且无例外 | 校验失败，提示必须以 id 作为主键 | 返回失败结果 | `CheckMojoTest` 反向测试通过 |
| R3 | `mango:check` / `PERSISTENCE_SCHEMA` | 非分区复合主键并登记有效例外 | 在 owner/reason/approval/expiry 合法且主键一致时通过 | 缺失/过期/不一致时失败 | `PrimaryKeyExceptionManifestLoaderTest` 通过 |
| R4 | 运行时 `SchemaValidationRunner` | 数据库表主键元数据 | 基于 `KEY_SEQ` 判断主键第一列必须为 `id` | 校验失败并输出明确原因 | `SchemaValidationRunnerTest` 通过 |
| R5 | 文档与基线 | 规则变更 | 规则文档、README、baseline 与实现一致 | CI 文档检查失败 | PMO baseline 同步及文档检查通过 |

## 4. 技术决定

| ID | 对应要求 | 接口/数据/权限/兼容性决定 | 影响路径 | 回滚方式 |
|---|---|---|---|---|
| D1 | R1, R2 | 普通表保持单列 `PRIMARY KEY (id)`；仅检测到 `PARTITION BY` 的分区表允许 `PRIMARY KEY (id, ...)` 且 id 必须第一列 | `CheckMojo` | 回退 CheckMojo 规则分支 |
| D2 | R3 | 非分区复合主键必须登记 `business-pmo/primary-key-exceptions.json`，包含 owner、reason、approvalRef、approvedBy、expiresOn，并校验实际主键与是否分区 | `PrimaryKeyExceptionManifestLoader`、`CheckMojo` | 回退 loader 与 manifest 支持，恢复严格单列主键 |
| D3 | R1, R2 | 解析 SQL 时屏蔽注释和字符串，支持 PostgreSQL `GENERATED ... IDENTITY`、`PARTITION BY RANGE` 与主键 ALTER 语句 | `CheckMojo` | 回退 SQL 解析辅助方法 |
| D4 | R4 | 运行时只校验主键第一列为 `id`；分区与例外合法性以构建期 `mango:check` 为准，文档明确口径 | `SchemaValidationRunner`、README、PMO 规则 | 回退 runner 校验实现 |

## 5. 实施清单

| ID | 对应决定 | 顺序 | 改动路径 | 完成条件 |
|---|---|---|---|---|
| I1 | D1, D3 | 1 | `mango/mango-tools/mango-maven-plugin/src/main/java/io/mango/plugin/check/CheckMojo.java` | 分区表与普通表规则和 SQL 解析实现完成 |
| I2 | D2 | 2 | `mango/mango-tools/mango-maven-plugin/src/main/java/io/mango/plugin/architecture/PrimaryKeyExceptionManifestLoader.java` | 例外清单加载与校验完成 |
| I3 | D4 | 3 | `mango/mango-infra/mango-infra-persistence/mango-infra-persistence-starter/src/main/java/io/mango/infra/persistence/starter/SchemaValidationRunner.java` | 运行时主键元数据校验完成 |
| I4 | R1-R5 | 4 | `CheckMojoTest.java`、`PrimaryKeyExceptionManifestLoaderTest.java`、`SchemaValidationRunnerTest.java` | 定向测试全部通过 |
| I5 | R5 | 5 | `mango-pmo/rules/backend/07-persistence.md`、`mango-business-starter/business-pmo/mango-baseline/**`、`README.md` | 文档与 baseline 同步完成 |

## 6. 验收映射与结果

| 要求 ID | 验证方式 | 命令或步骤 | 结果 | 证据 |
|---|---|---|---|---|
| R1-R4 | 定向单测 | `mvn -pl mango-tools/mango-maven-plugin,mango-infra/mango-infra-persistence/mango-infra-persistence-starter -Dtest=CheckMojoTest,PrimaryKeyExceptionManifestLoaderTest,SchemaValidationRunnerTest -DfailIfNoTests=false test` | PASS | 最终测试命令通过，见提交前验证记录 |
| R1-R4 | 模块构建 | `mvn -pl mango-tools/mango-maven-plugin,mango-infra/mango-infra-persistence/mango-infra-persistence-starter -DskipTests verify` | PASS | RC=0，`git diff --check` 通过 |
| R5 | PMO baseline | `PATH=/home/user/.nvm/versions/node/v22.23.1/bin:$PATH node mango-business-starter/scripts/sync-pmo-baseline.mjs --write` | PASS | `Business PMO baseline synced: @mango/pmo@1.7.4, 175 managed files` |
| R5 | PR 门禁 | `node mango-pmo/tools/test-quality-check.mjs --base origin/main`、`node mango-pmo/tools/workspace-layout-check.mjs --root .` | PASS | 两检查均 PASS |

## 7. 例外与剩余风险

- None
