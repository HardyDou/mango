# 标准交付记录

## 冷启动 DDL 噪音：检查器覆盖重复索引与多余 DROP，并补运维说明（Issue #1438）

## 1. 元数据

- 任务 ID：issue-1438-migration-noise
- 交付模式：STANDARD
- 需求影响：L2 - 扩展 CI 迁移检查器并在文档站新增一篇运维说明；不改变运行时行为、数据库结构和任何已发布迁移文件
- 方案风险：L2 - 需在既有脚本上增加两类解析规则，误报会阻断后续所有 PR 的 pmo-doc-check
- 最终风险：L2 - 真实仓库与三类 fixture 均已双向验证；未覆盖的是其他数据库方言
- 工作区决策：CREATE - `/data/work/mango/mango-1438-migration-noise`，分支 `chore/1438-migration-noise-checker`，基于 `origin/main` 89c482784

## 2. 目标与范围

- 目标：把 Issue #1438 的 5 条冷启动 DDL 噪音登记为历史基线，同时让 `check-migration-duplicates.mjs` 能在 CI 阻断后续新增的「同模块重复建表」「同一 CREATE TABLE 内重复索引」「DROP 从未创建的表」，并在 `mango-docs` 说明这些警告为什么无害。
- 成功条件：`node mango-pmo/tools/check-migration-duplicates.mjs` 在 `main` 上 PASS 且保留原 `groups=… allowlisted duplicates=…` 字段；三类违规在临时 fixture 上被识别并给出文件:行号；新增运维说明可从文档站索引到达。
- 处理范围：`mango-pmo/tools/check-migration-duplicates.mjs`、`mango-pmo/baselines/migration-create-table-duplicates.txt`、`mango-pmo/tests/migration-duplicates.test.mjs`、`mango-docs/guides/operations/fresh-install-ddl-warnings.md`、运维 README 与文档站 staging 配置。
- 不处理范围：任何 `db/migration/**/*.sql`（Flyway checksum）、`CHANGELOG.md`、`mango-ui/.changeset/*`、发布说明、`mango-business-starter` 内的基线快照脚本、PR 合并与发布。

## 3. 可观察系统要求

| ID | 参与者或入口 | 输入或前置条件 | 预期行为 | 失败语义 | 验收标准 |
|---|---|---|---|---|---|
| R-01 | CI `pmo-doc-check` 执行 `node mango-pmo/tools/check-migration-duplicates.mjs` | 于 `main` 或本分支执行 | 对历史噪音 PASS，并输出 `groups`、`duplicates`、`allowlisted` 旧字段 | 历史噪音被误报为失败时阻断全部 PR | 真实仓库执行 exit 0，且输出包含 `groups=30`、`duplicates=2`、`allowlisted=7` |
| R-02 | 新增迁移的作者 | 另一个迁移文件对同模块同一张表再写一次 `CREATE TABLE IF NOT EXISTS` | 报出模块/表与两个文件，exit 1 | 未阻断时重复建表继续扩散 | 既有跨文件用例继续 PASS，真实仓库仍为 `duplicates=2` |
| R-03 | 新增迁移的作者 | 同一个 `CREATE TABLE` 内两个索引列集合相同（列顺序不同） | 报出表名、两个索引名、各自 `文件:行号`，exit 1 | 漏报时重复索引继续写入历史脚本 | fixture `demo/t_order` 报 `idx_a（V1__init.sql:3）与 idx_b（V1__init.sql:4）列集合相同` |
| R-04 | 新增迁移的作者 | `DROP TABLE IF EXISTS` 的目标表没有任何迁移创建过 | 报出模块/表与 `文件:行号`，exit 1 | 漏报时遗留对不存在表的清理脚本 | fixture 报 `demo/t_gone 被 DROP TABLE 但没有任何迁移创建过它: V1__init.sql:6` |
| R-05 | 安装/运维人员 | 全新库首次启动后看到 5 条 DDL 提示 | 在运维文档找到现象、根因、无害判定与消失时机 | 文档缺失时运维会试图改历史迁移 | `mango-docs/guides/operations/fresh-install-ddl-warnings.md` 可从运维 README 表格与侧边栏到达 |
| R-06 | 基线与真实噪音的对账 | 基线文件中的键与真实发现的键 | 5 条已知噪音全部登记，无多余键（多余键会以 stale 警告暴露） | 键写错时 checker 仍失败 | `allowlisted=7`（2 条重复建表 + 4 组重复索引 + 1 条多余 DROP），无 stale 基线警告 |

## 4. 技术决定

| ID | 对应要求 | 接口/数据/权限/兼容性决定 | 影响路径 | 回滚方式 |
|---|---|---|---|---|
| D-01 | R-01/R-02 | 保留原有模块分组与重复建表判定，只在同一遍历中累积索引与 DROP 事实，不改 CLI 参数与旧输出字段 | `mango-pmo/tools/check-migration-duplicates.mjs` | 回退到 #1434 版本脚本与 2 行基线 |
| D-02 | R-03 | 索引列规范化后比较：去反引号、去前缀长度、去 ASC/DESC、小写、排序，因此列顺序无关；UNIQUE 与非唯一索引列集合相同也视为重复（非唯一索引冗余） | `INDEX_DEFINITION_PATTERN`、`normalizeIndexColumns` | 删除索引规则分支 |
| D-03 | R-04 | 先收集全部迁移创建的表名，再判定 DROP 目标；因此「先建后删」跨文件仍合法，只在目标从未出现时报错 | `DROP_TABLE_PATTERN`、`createdEverywhere` | 删除 DROP 规则分支 |
| D-04 | R-01/R-06 | 基线键格式扩展为三种：`<模块>:<表>`、`<模块>:<表>#index:<按字母序的索引A>+<索引B>`、`<模块>:<表>#drop`；沿用「一行一个键 + ` -- 原因`」格式 | `mango-pmo/baselines/migration-create-table-duplicates.txt` | 恢复 2 行基线并回退脚本 |
| D-05 | R-05 | 运维说明独立成页并登记到文档站 staging 与侧边栏，不改 `CHANGELOG.md`、changeset 和发布说明 | `mango-docs/guides/operations/fresh-install-ddl-warnings.md`、`mango-docs/guides/operations/README.md`、`mango-docs/.vitepress/stage-public-docs.mjs` | 删除页面与三处登记 |

## 5. 实施清单

| ID | 对应决定 | 顺序 | 改动路径 | 完成条件 |
|---|---|---:|---|---|
| I-01 | D-01/D-02/D-03 | 1 | `mango-pmo/tools/check-migration-duplicates.mjs` | 三类规则在同一遍历内完成，CLI 与旧输出字段不变 |
| I-02 | D-04 | 2 | `mango-pmo/baselines/migration-create-table-duplicates.txt` | 7 个键覆盖全部真实噪音，无 stale 键 |
| I-03 | D-02/D-03/D-04 | 3 | `mango-pmo/tests/migration-duplicates.test.mjs` | 新增 4 个用例覆盖重复索引、多余 DROP、先建后删合法、索引/DROP 基线放行 |
| I-04 | D-05 | 4 | `mango-docs/guides/operations/fresh-install-ddl-warnings.md` | 现象、根因、无害判定、消失时机齐备 |
| I-05 | D-05 | 5 | `mango-docs/guides/operations/README.md`、`mango-docs/.vitepress/stage-public-docs.mjs` | 页面进入 publicDocs、sidebarGuideLinks 与侧边栏 |

## 6. 验收映射与结果

| 要求 ID | 验证方式 | 命令或步骤 | 结果 | 证据 |
|---|---|---|---|---|
| R-01/R-02/R-06 | 真实仓库门禁 | `node mango-pmo/tools/check-migration-duplicates.mjs`（node 22.23.1） | PASS，exit 0，`groups=30, duplicates=2, allowlisted=7, indexDuplicates=4, danglingDrops=1`，无 stale 警告 | 终端输出 |
| R-03/R-04 | 检查器单测 | `node --test mango-pmo/tests/migration-duplicates.test.mjs`（node 22.23.1） | PASS，9 tests / 9 pass / 0 fail | 终端输出 |
| R-03/R-04 | 临时目录假迁移 | 在 `mktemp -d` 下构造 `demo/V1__init.sql`（同列两索引 + DROP 未创建表），执行 `node mango-pmo/tools/check-migration-duplicates.mjs --root <tmp>` | FAIL 预期成立，exit 1，报出 `idx_a（V1__init.sql:3）与 idx_b（V1__init.sql:4）` 与 `t_gone … V1__init.sql:6`；临时目录已删除，仓库无残留 | 终端输出 |
| R-05 | 文档门禁 | `node mango-pmo/tools/check-capability-docs.mjs`；`node mango-pmo/tools/check-business-guides.mjs` | PASS（改动的 10 个文件被检查；5 篇 guide 通过） | 终端输出 |
| 流程 | 工作区与交付记录门禁 | `node mango-pmo/tools/workspace-layout-check.mjs --root .`；`node mango-pmo/tools/check-standard-delivery-record.mjs mango-docs/plans/2026-12-02-issue-1438-migration-noise-delivery-record.md` | PASS | 终端输出 |

## 7. 例外与剩余风险

- 索引重复判定按列集合相等，不比较索引用法差异（如 UNIQUE 约束语义）：因此基线多登记了两条 Issue 正文未点名的历史冗余（`notice:notice_channel_config_route_tag#index:…`、`payment:payment_virtual_channel_payment#index:…`）。它们与同一规则一致，未来前向清理时一并处理。
- 检查器只解析 MySQL 方言的 `KEY/INDEX` 与 `DROP TABLE`；其它数据库方言的迁移不在当前仓库形态内，未覆盖。
- `mango-business-starter/business-pmo/mango-baseline/tools/check-migration-duplicates.mjs` 是同一脚本的打包快照，本次未同步；它随基线快照在发布批次更新，CI 不校验两者一致。
- 历史迁移本身按 Issue 约定不修改，5 条噪音在迁移压缩窗口前会继续出现。
