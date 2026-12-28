## 1.7.4 - 2026-12-28

### Added

- 新增 `check-module-metadata-paths.mjs` 并接入 `check-pom-inheritance` 与 PMO gates，校验 `META-INF/mango/module.properties` 模块路径重复、预算裁剪与显式声明；补充 POM 继承回归测试。
- 同步 `mango-business-starter/business-pmo/mango-baseline` 到 `@mango/pmo@1.7.4`。

### PMO Required Checks

- `check-module-metadata-paths.mjs`
  - Migration: 随 `@mango/pmo@1.7.4` 同步到业务项目 baseline，并接入现有 `check-pom-inheritance`、PMO gate 与生成工作流校验。
  - Exception: 无静默例外；历史模块路径超过配置预算时需在网关或对应运行时配置显式声明。
  - Verify: 执行 `node mango-pmo/tools/check-module-metadata-paths.mjs` 或 `mango pmo check --locked`，确认模块路径元数据无重复、无未声明路径。

## 1.7.3 - 2026-12-21

### Changed

- 同步 infra 纯库边界规则：infra 模块不得依赖 `io.mango.platform.*` 且不得声明 `META-INF/mango/module.properties`，并补充测试与后端 API/测试规范说明。
- 架构债务预算同步 realtime、system、authorization 模块迁移后的基线；`mango-business-starter` 业务 PMO 基线同步到 `@mango/pmo@1.7.3`。

## 1.7.2 - 2026-12-08

- `check-admin-aggregate.mjs` 把 `profile` 内的依赖计为已聚合，修复 `STARTER_NOT_AGGREGATED` 误报。
- 新增 `check-gateway-routes.mjs`：控制器根路径必须被网关前缀覆盖或登记豁免。

## 1.7.1 - 2026-12-02

### Added

- `agents/03-dev-agent.md` 新增「本项目 dev 实例」一节：`mango-dev-01` 归 pm 管理、默认不分配任务，派任务前必须先在 Issue 登记分派范围与验收口径。
- `tools/check-migration-duplicates.mjs` 新增「同一 `CREATE TABLE` 内同列索引重复」与「`DROP` 从未创建的表」两类判定，历史基线白名单扩到 7 条。

### Changed

- `mango-business-starter/business-pmo/mango-baseline` 同步到 `@mango/pmo@1.7.1`。

## 1.7.0 - 2026-12-02

### Added

- `skills/mango-wrap-up/SKILL.md`：把当前工作区的结项流程（停当前服务、释放并移除 worktree、删除已合并任务分支、关闭本任务已解决的 Issue、清理临时产物）固化为可执行技能，只作用于当前 `.mango/workspace.json` 登记的工作区。
- 规则集补 SVC-010 多参数服务方法与 MODEL-001/002 官方范式，`mango-business-starter` 基线同步。

### Changed

- `check-migration-duplicates.mjs` 等规则的基线口径与任务状态词表文档对齐，workflow 任务状态按端点区分并补 1.15→1.16 的 `DONE`/`CANCELED` 迁移说明。
- 文档：FileLength 2000 的豁免口径与拆分范式、接入白名单配置键名与探针实测对照。

## 1.6.4 - 2026-11-23

### Added

- `tools/check-admin-aggregate.mjs`：校验官方能力模块的 starter 聚合、Flyway 模块开关与 Resource 声明可达三者一致，并接入 PMO gates。
- `tools/check-migration-duplicates.mjs`：禁止同一迁移模块内两个文件创建同名表，历史重复登记在 `baselines/migration-create-table-duplicates.txt`。

### Fixed

- 架构债预算校验的 `--base-ref` 支持 `HEAD^`、`origin/main~2` 这类 git revision 语法，修复 `Mango Architecture Debt Inventory` 定时任务长期失败。

## 1.6.3 - 2026-11-19

### Added

- `tools/workflow-contract-fingerprint.mjs`：从上一批次标签计算 `workflow-contract-fingerprint`（`api`、`web`、`changed`、`since`）与 `workflow-compatible-additions`，并提供 `--verify-release-notes` 校验发布说明中的契约块；配套用例 `tests/workflow-contract-fingerprint.test.mjs`。
- `mango-docs/guides/operations/workflow-contract-fingerprint.md` 说明指纹算法、`# WARN` 语义与发布门禁用法。

### Changed

- `mango-release` Skill 的 Readiness 要求触碰 `mango-workflow` 的批次携带契约块，`pmo-doc-check` 增加对应校验入口。

