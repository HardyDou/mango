# Mango PMO Baseline

## 1. 概览

`mango-pmo` 是 Mango 的长期规范源，维护流程规则、角色定义、交付模板和 PMO 工具。业务项目不直接复制本目录，而是通过 `@mango/pmo` 和 `@mango/cli` 消费版本化快照。

生成到业务项目后的目录是 `business-pmo/mango-baseline`。它是可执行快照，不是业务需求、业务设计或验收证据的存放位置。

## 2. 功能清单

| 能力                   | 入口                                                                                                            | 说明                                                                                                                                                |
| ---------------------- | --------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------- |
| PMO preflight          | `tools/pmo-preflight.mjs`                                                                                       | 根据 role、phase、task、paths 输出 Must read 文件                                                                                                   |
| 交付契约检查           | `tools/delivery-contract-check.mjs`                                                                             | 校验设计说明和交付台账                                                                                                                              |
| 验收证据检查           | `tools/acceptance-evidence-check.mjs`                                                                           | 校验验收证据表和弱表达                                                                                                                              |
| README 作用域审计      | `tools/audit-module-readmes.mjs`、`tools/audit-readme-source-facts.mjs`                                         | 源仓审计固定 Mango 资产；业务 baseline 按 `mango.config.json.paths` 和业务能力地图审计仓库自有 README 与源码事实                                      |
| 规则路由               | rules index JSON                                                                                                | 维护规则、角色、阶段和 bundle 映射                                                                                                                  |
| 角色定义               | `agents/**`                                                                                                     | PM、Tech Lead、Dev、QA、PMO 的职责说明                                                                                                              |
| 模板资产               | `templates/README.md`、`templates/**`                                                                           | BRD、SRS、TDD、实施计划、交付契约和验收证据模板；旧 PRD 仅保留迁移入口                                                                                 |
| 交付模式               | `rules/11-delivery-assurance.md`、`contracts/delivery-assurance.json`、`skills/mango-design-delivery-assurance` | 自动隔离工作区，按 L0-L3 路由 SIMPLE、STANDARD、FULL；Mango 平台组件发布独立                                                                        |
| Agent 文本输出         | `rules/13-agent-text-output.md`                                                                           | 所有文本先给重点，使用受控语言，保留证据、失败边界和必要信息                                                                                         |
| 决策复核与评审选择     | `rules/14-decision-expert-review.md`                                                                      | 需要决定时组织三视角分析，询问并记录是否需要外部同行评审；不把 Agent 分析当成真实审批                         |
| PR 提交                | `rules/12-pr-submission.md`、`skills/mango-submit-pr`                                                          | Mango 主仓与业务仓共用；Runner 同源本地检查和最终 head 全绿后才精确暂存、Commit、Push、创建或更新 PR 并远端回读，不负责 Review、合并、发布或部署      |
| 任务收尾               | `skills/mango-wrap-up`、`rules/02-dev-environment.md`                                                            | 用户说「收尾」即按当前 `.mango/workspace.json` 停服务、释放并移除当前 worktree（默认 `--keep-db`）、删除已合并任务分支、关闭本任务已解决的 Issue、清理临时产物并报告最终状态；其他 worktree 的进程、注册、分支、数据库和 Issue 需单独授权 |
| 文档生命周期           | `contracts/*.json`、`tools/check-*-requirements.mjs`                                                            | STANDARD 检查单文件，FULL 对适用 BRD、SRS、TDD、实施计划执行结构、追踪和审批门禁                                                                    |
| 文档集合门禁           | `tools/check-document-set.mjs`                                                                                  | 扫描业务文档目录，阻断漏类型、未知类型、重复 ID、断链和失效摘要；合同声明的同 schema 历史 `pmoVersion` 必须由升级生成的路径、SHA-256 和版本基线锁定，并只应用该版本声明的精确历史章节变体 |
| 风险与保障基线门禁     | `tools/risk-verification.mjs`                                                                                   | 校验需求影响、方案风险、二者最大值、人工确认的 M01-M16 精确值和已启用措施证据；不补固定套餐                                                         |
| CI 措施选择            | `tools/assurance-ci-scope.mjs`                                                                                  | 从已解析模式基线读取 M01-M16；CI 只执行事实启用且适用于 CI 的能力                                                                                   |
| CI 影响范围分类        | `tools/classify-pmo-check-scope.mjs`                                                                            | 按 Git 改动裁剪已启用检查的 PMO、Java、投影和 README 影响范围；只缩小范围，不替用户选择措施                                                         |
| CI 事件模式判定        | `tools/resolve-pmo-check-event-mode.mjs`                                                                        | 将需要真实 diff 的事件与终态 PR 正文编辑分流，避免使用合并后失效的 base/head 范围                                                                   |
| 前端页面基线           | `tools/check-frontend-page-baseline.mjs`、`rules/frontend/07-admin-ui-common.md`                                 | 检查新增或修改页面的默认骨架；特殊页面可填写可复核原因后按类型或整页例外                                                                           |
| 业务 PR 风险合同       | `contracts/delivery-assurance.json`、`templates/business-pull-request-template.md`、`tools/risk-verification.mjs` | 同一 schema 定义字段、canonical 模板、PR 正文校验和模板结构校验                                                                                    |
| 模块架构债务预算       | `tools/check-architecture-debt-budget.mjs`                                                                      | 比较完整 Reactor 报告与 Git 基准，阻断新增、替换、跨模块迁移和预算回升，并支持按模块查询、递减及存量模块两 PR 受控首次纳管                           |
| 专项 Agent             | `agents/*-requirements-agent.md`、`agents/technical-design-agent.md`、`agents/implementation-plan-agent.md`     | 一个生命周期模板对应一个撰写 Agent                                                                                                                  |
| 可安装 Skills          | `skills/**`                                                                                                     | 保障方案确认、生命周期协调、按需理解解释、按需文档、工程、QA、Issue、模块、PR 提交和 PR review；仓库专用 `mango-release` 不进入业务分发                            |
| 全局实体例外           | `contracts/global-entity-exceptions.json`                                                                       | 按 Entity/table/owner/审批/到期日管理精确例外                                                                                                       |
| Mango 主仓分支保护策略 | `.github/branch-protection-policy.json`、`tools/branch-protection-policy.mjs`                                   | 声明并校验单 Owner 或多人维护模式，同时固定 Required Check 和历史保护项                                                                             |

Skill 按实际能力命名，而不是按发布包命名：只有治理编排使用 `mango-pmo-lifecycle`；不确定要解释、设计还是开发时先用 `$mango-ask`，理解“这是什么、谁负责、下一步看哪里”时使用 `$mango-explain`；询问规范如何执行时可生成规范执行卡片，它们只读、按需调用，确认后才路由到设计或开发。所有 Agent 文本输出遵循 `rules/13-agent-text-output.md`；需要作出范围、方案、验证、Issue、PR、发布或治理决定时遵循 `rules/14-decision-expert-review.md`。交付完成后用 `$mango-retro` 记录有证据的保留项、改变项和后续动作；它不替代 QA、Review 或审批。`mango-release` 仅存在于 Mango 主仓，不属于业务项目可安装 Skill。

## 3. 接入方式

业务项目通过 `@mango/cli` 提供的 `mango pmo ...` 命令管理 baseline。全局 CLI 只用于创建项目、历史项目升级和临时诊断：

```bash
npm view @mango/pmo@1.7.2 version --registry http://nexus.inner.yunxinbaokeji.com/repository/npm-group/
npm view @mango/cli@1.0.109 version --registry http://nexus.inner.yunxinbaokeji.com/repository/npm-group/
npm install -g @mango/cli@1.0.109 --registry http://nexus.inner.yunxinbaokeji.com/repository/npm-group/
```

两个 `npm view` 都返回精确版本后再执行安装。返回 404 表示该批次仍未发布，源码仓可见不等于业务项目已经可消费。

生成后的业务项目以项目内锁定版本为准：先执行 `cd frontend && pnpm install` 安装 `frontend` 中声明的 `@mango/cli`，再通过 `pnpm exec mango workspace ...`、`pnpm exec mango dev ...` 和 `pnpm exec mango frontend ...` 执行本地开发命令。系统 `PATH` 上的 `mango` 可能落后，不能作为业务项目版本依据。`scripts/dev-workspace.sh` 只保留为旧命令兼容入口。

历史项目如果还没有兼容脚本或项目内 CLI，可以先使用全局 CLI 执行 PMO 升级。项目已经启用架构债务门禁但还没有项目预算时，必须先按第 8 节完成两阶段治理迁移；首次治理 PR 不加 `--sync-shell`，避免兼容脚本进入严格的 PMO/workflow diff。预算建立后如确有需要，再用独立 PR 同步兼容脚本。升级后回到 `frontend` 安装项目内依赖，并用 `pnpm exec mango ...` 执行日常命令。

常用 baseline 命令：

```bash
mango pmo status --project-dir .
mango pmo check --project-dir .
mango pmo upgrade --project-dir . --to 1.7.2 --dry-run
mango pmo upgrade --project-dir . --to 1.7.2 --sync-shell
mango pmo check --project-dir . --locked
```

升级成功后，规则、合同、模板和 Agent 位于 `business-pmo/mango-baseline`，项目 Skill 位于 `.agents/skills`，版本身份位于 `business-pmo/pmo-lock.json`。项目级 Skill 已足够支持业务仓内的 Agent 路由，不要求同时安装用户级 Codex plugin。

页面基线误判或页面确属特殊场景时，在对应 `.vue` 文件中登记例外：按类型使用 `<!-- mango-page-baseline-exception <list|detail|form|dialog>: <具体、可复核的原因> -->`；整个页面均不适用默认骨架时使用 `<!-- mango-page-baseline-exception all: <具体、可复核的原因> -->`。原因缺失或过短不会生效；完整规则见 `rules/frontend/07-admin-ui-common.md`，CI 失败输出也会直接提示这两种格式。

业务项目需要暂停整个页面基线时，在 `mango.config.json` 显式设置 `pmoChecks.frontendPageBaseline=false`。缺失时默认启用；仅布尔值有效，错误类型或配置读取失败会阻断 PMO 检查。该开关只跳过页面基线，风险合同、业务文档、后端质量和稳定 `pmo-doc-check` 汇总仍执行。

业务仓日常命令使用项目内 CLI：

```bash
cd frontend
pnpm install
pnpm exec mango pmo check --project-dir .. --locked
pnpm exec mango workspace init
pnpm exec mango dev doctor
```

正式任务前执行：

```bash
node business-pmo/mango-baseline/tools/pmo-preflight.mjs \
  --role dev \
  --phase develop \
  --task "新增业务模块" \
  --paths "backend,frontend,business-docs"
```

业务仓启用 M08 时执行锁定 baseline 内的 README 审计，不调用 Mango 源仓路径：

```bash
node business-pmo/mango-baseline/tools/audit-module-readmes.mjs
node business-pmo/mango-baseline/tools/audit-readme-source-facts.mjs
```

审计从脚本所在仓库解析项目根，并读取 `mango.config.json.paths`。业务能力地图固定为 `<businessDocs>/capabilities/README.md`；它必须引用至少一个位于配置后端或前端目录内的本仓 README。错误根目录、越界路径、缺少能力地图或空审计集合都会直接失败。

## 4. 配置说明

| 配置入口                                           | 字段                                                    | 含义                                                                     |
| -------------------------------------------------- | ------------------------------------------------------- | ------------------------------------------------------------------------ |
| rules index JSON                                   | `always`                                                | 每次 preflight 固定加载的规则                                            |
| rules index JSON                                   | `roles`                                                 | 按角色加载的规则                                                         |
| rules index JSON                                   | `phases`                                                | 按阶段加载的规则                                                         |
| rules index JSON                                   | `bundles`                                               | 按关键词和路径加载的规则包                                               |
| `baseline.json`                                    | `packageVersion`                                        | 业务仓当前 baseline 包版本                                               |
| `baseline.json`                                    | `files[].sha256`                                        | 业务仓 baseline 漂移检查依据                                             |
| 业务仓 `mango.config.json`                         | `paths.backend`、`paths.frontend`、`paths.businessDocs` | 声明后端、前端和业务文档的仓库相对目录，供 GitHub/Gitea 标准门禁统一解析 |
| 业务仓 `mango.config.json`                         | `pmoChecks.frontendPageBaseline`                        | 默认 `true`；仅显式布尔 `false` 跳过前端页面基线，其它 PMO 门禁保持启用  |
| Mango 主仓 `.github/branch-protection-policy.json` | `governanceMode`、Required Check、review 和历史保护字段 | GitHub `main` 分支保护的受版本控制期望状态                               |

## 5. API 与扩展

| API / 扩展点                         | 输入                                                        | 输出                                                                                          |
| ------------------------------------ | ----------------------------------------------------------- | --------------------------------------------------------------------------------------------- |
| `pmo-preflight.mjs`                  | role、phase、task、paths                                    | Must read、workspace policy、required checks                                                  |
| `delivery-contract-check.mjs`        | design、ledger、mode                                        | 台账覆盖和状态检查结果                                                                        |
| `acceptance-evidence-check.mjs`      | evidence、min rows                                          | 验收证据表检查结果                                                                            |
| `check-document-set.mjs`             | business docs root                                          | 自动发现并检查目录内生命周期文档及其上游关系                                                  |
| `risk-verification.mjs`              | PR Markdown body                                            | 风险最大值、人工确认的措施值、启用证据和停用剩余风险                                          |
| `assurance-ci-scope.mjs`             | 已通过保障基线合同的 PR Markdown body                       | M01-M16 是否由策略、事实或人工例外启用的 CI 输出                                              |
| `mango-design-delivery-assurance`    | 当前目标、范围和事实                                        | 工作区策略、风险定级、三档模式和充分验证基线                                                  |
| `classify-pmo-check-scope.mjs`       | Git base/head                                               | PMO/后端/投影/README 布尔范围、Maven `none`、`partial`、`governance` 模式和 project selectors |
| `check-architecture-debt-budget.mjs` | 完整 Reactor 报告、当前预算、Git base ref、模块选择器或首次纳管身份路径 | 全局或模块债务比较、递减要求、稳定身份差异和首次纳管审计                                      |
| `@mango/pmo`                         | `dist/baseline.json`、`dist/baseline/**`                    | 可发布 PMO baseline 包                                                                        |
| `@mango/pmo` plugin projection       | `.codex-plugin/plugin.json`、`skills/**`                    | 与 npm 包同版本的 Codex plugin/Skill 投影                                                     |
| `mango pmo check`                    | business project root                                       | baseline 漂移状态                                                                             |
| `mango pmo upgrade`                  | business project root                                       | 已升级 baseline 快照                                                                          |

## 6. 数据与初始化

本目录不包含数据库 migration、菜单、权限、租户或业务初始化数据。

| 类型              | 位置                                                | 初始化方式                               |
| ----------------- | --------------------------------------------------- | ---------------------------------------- |
| baseline 快照     | `business-pmo/mango-baseline`                       | `mango init` 或 `mango pmo sync/upgrade` |
| baseline manifest | `business-pmo/mango-baseline/baseline.json`         | `@mango/pmo` build 生成                  |
| 业务文档          | `business-docs/**`                                  | 业务项目自行维护                         |
| 本地端口和 DB     | `.mango/workspace.json`、`.mango/dev-workspace.env` | `mango workspace init` 分配              |

## 7. 管理入口

本目录没有页面菜单和后端管理接口。管理入口是 CLI 和 PMO 工具：

| 任务                  | 命令                                                                                       |
| --------------------- | ------------------------------------------------------------------------------------------ |
| 检查业务仓 baseline   | `mango pmo check --project-dir .`                                                          |
| 升级历史业务 baseline | `mango pmo upgrade --project-dir .`                                                        |
| 输出任务规则          | `node business-pmo/mango-baseline/tools/pmo-preflight.mjs ...`                             |
| 检查交付台账          | `node business-pmo/mango-baseline/tools/delivery-contract-check.mjs ...`                   |
| 检查决策复核记录      | `node business-pmo/mango-baseline/tools/check-decision-review.mjs --document <path>`       |
| 检查全部业务文档      | `node business-pmo/mango-baseline/tools/check-document-set.mjs --root business-docs`       |
| 检查业务能力 README   | `node business-pmo/mango-baseline/tools/audit-module-readmes.mjs`                          |
| 核对业务 README 事实  | `node business-pmo/mango-baseline/tools/audit-readme-source-facts.mjs`                     |
| 检查全局架构债务预算  | `node mango-pmo/tools/check-architecture-debt-budget.mjs --base-ref <base-sha>`            |
| 检查单个模块债务      | `node mango-pmo/tools/check-architecture-debt-budget.mjs --module <moduleKey\|artifactId>` |
| 首次纳管存量模块      | 先用完整 Reactor 和 `-Dmango.architecture.inventoryOnly=true` 生成报告，再执行 `node mango-pmo/tools/check-architecture-debt-budget.mjs --onboard-module <moduleKey-prefix> --module-properties <path> --base-ref <base-sha> --reason "<reason>" --write` |
| 业务项目首次纳管      | 使用项目自有 `business-pmo/architecture-debt-budget.json`；完整命令和 GitHub/Gitea required check 入口见生成项目 `business-pmo/README.md` |

`check-decision-review.mjs` 从“评审选择与记录”章节读取唯一的评审选择和非空询问记录，按表头校验每一行，而非在整行匹配关键词。记录中的方式与所选方式一致；无开放阻断时在“阻断问题”列填写 `None` 或 `无`。`AGENT_ONLY` 的结论支持 `PASS`、`RECORDED`，外部评审结论支持 `PASS`；空结论、`BLOCKED` 和未解决阻断均会失败。明确记录“未指定，按 AGENT_ONLY 继续”仍可通过，不要求即时人工答复。规范与权限边界见[决策复核规范](./rules/14-decision-expert-review.md)。

## 8. 存量业务项目升级与模块纳管

新生成项目已经包含空的 `business-pmo/architecture-debt-budget.json` 和当前治理 workflow，不执行“缺失预算迁移”。旧项目按下面顺序建立独立 PR；任何一步都不得与下一步或业务代码合并到同一个 PR。

### 8.1 PR 1：升级 PMO 和治理 workflow

从目标分支最新提交创建分支，记录 PR 的精确 base SHA，然后只升级 PMO、项目 Skill、PR 模板托管区段和 GitHub/Gitea workflow：

```bash
BASE_SHA="$(git rev-parse origin/main)"

mango pmo upgrade --project-dir . --to 1.3.9 --dry-run
mango pmo upgrade --project-dir . --to 1.3.9
mango pmo check --project-dir . --locked
```

workflow 缺失、带 Mango marker 或匹配已知历史标准 hash 时，CLI 会安全安装或升级。无法识别的自定义 workflow 默认零写入失败；只有评审确认整文件改由 Mango 托管时，才重跑带 `--adopt-governance` 的 upgrade，原始字节会保存在项目 `.mango` 下的 PMO 备份目录。

该 PR 不加 `--sync-shell`，不修改业务源码、POM、运行配置或数据库文件。required check 使用 `inventoryOnly` 完整 Reactor 报告识别“预算尚缺失且本次只是治理升级”；`--baseline-only` 不能批准该迁移。检查通过并合并后再开始下一步。

### 8.2 PR 2：初始化项目预算

从已合并 PR 1 的目标分支新建分支，现场生成完整 Reactor inventory，并只新增预算文件：

```bash
BASE_SHA="$(git rev-parse origin/main)"

mvn -B -ntp -f backend/pom.xml \
  -DskipTests \
  -Dmango.architecture.mode=changed \
  -Dmango.architecture.base="$BASE_SHA" \
  -Dmango.architecture.skip=false \
  -Dmango.architecture.requireFullReactor=true \
  -Dmango.architecture.inventoryOnly=true \
  -Dmango.check.rule=all \
  -Dmango.check.gate=no-new-violations \
  -Dmango.check.changedOnly=false \
  -Dmango.check.baseRef="$BASE_SHA" \
  -Dmango.check.requireFullScope=true \
  -Dmango.check.staticFailurePolicy=block \
  verify

node business-pmo/mango-baseline/tools/check-architecture-debt-budget.mjs \
  --report backend/target/mango-architecture-report.json \
  --baseline business-pmo/architecture-debt-budget.json \
  --write
```

提交前确认 diff 只新增 `business-pmo/architecture-debt-budget.json`。required check 必须在可信 CI 针对同一 base SHA 重新生成完整报告；开发者上传的报告、`--baseline-only`、空报告或夹带其它文件都不能批准首次预算。

### 8.3 PR 3：纳管一个已有模块

仅当目标存量模块在 base 中缺少 starter `module.properties` 时使用此步骤。一个 PR 只添加目标 starter 的身份文件并更新预算，不包含业务源码、POM、配置、规则升级或其它模块。暂存身份文件后，用与 8.2 相同的完整 Reactor 命令生成 inventory，再执行：

```bash
node business-pmo/mango-baseline/tools/check-architecture-debt-budget.mjs \
  --report backend/target/mango-architecture-report.json \
  --baseline business-pmo/architecture-debt-budget.json \
  --onboard-module <moduleKey-prefix> \
  --module-properties <starter-module-properties-path> \
  --base-ref "$BASE_SHA" \
  --reason "<已评审的存量纳管原因>" \
  --write
```

工具会把精确 base、原预算 hash、身份文件 hash、模块范围和 inventory hash 写入不可变 `moduleOnboardings`。required check 会现场重建完整 inventory 并逐项复验；纳管记录以后只能保留，模块预算只能递减。该 PR 合并后才能开始对应业务改造。

### 8.4 后续业务 PR 与恢复

正常业务 PR 不再写入新纳管记录。CI 对直接受影响模块运行质量门禁，并用 `--baseline-only --base-ref <base-sha>` 证明已提交预算未抬高；债务减少时才用完整报告和 `--write` 降低对应模块预算。

PMO 升级需要恢复时先执行 `mango pmo rollback --project-dir . --dry-run`，确认后再执行 rollback。它会按备份字节级恢复 workflow 和 PR 模板，但永远不覆盖、删除或回滚项目自有预算。兼容脚本确需同步时，在预算迁移完成后的独立 PR 使用 `mango pmo sync --project-dir . --sync-shell`。

## 9. 快速开始

1. 在 Mango 主仓修改 `mango-pmo/**`。
2. 执行 `pnpm -F @mango/pmo build` 生成 package baseline。
3. 执行 `pnpm -F @mango/pmo check` 校验包内工具。
4. 在业务项目执行 `mango pmo upgrade --project-dir . --dry-run` 查看升级计划。
5. 确认后执行 `mango pmo upgrade --project-dir .`。

## 10. 问题排查

| 问题                         | 原因                                         | 处理方式                                                       |
| ---------------------------- | -------------------------------------------- | -------------------------------------------------------------- |
| `mango pmo check` 报 changed | baseline 文件被手改或版本落后                | 确认不是业务需求改动后执行 `mango pmo upgrade --project-dir .` |
| `pmo check --locked` 报 PR template missing / differs | 项目缺少 PR 模板或 Risk 区段与锁定合同漂移 | 使用项目内 CLI 执行 `mango pmo sync --project-dir .`；重复区段先人工合并 |
| preflight Missing PMO file   | rules index JSON 指向不存在文件              | 修复 `mango-pmo` 源并重新发布 baseline                         |
| 业务路径未命中规则           | rules index JSON bundle paths 不覆盖业务目录 | 在 mango-pmo rules index 补充路径                              |
| 业务 README 审计误报源仓路径  | 使用了旧 PMO baseline，或从脚本安装目录推断项目根 | 升级到包含 Issue #806 修复的 PMO/CLI tuple，执行业务 baseline 内的两条审计命令 |
| 首次纳管提示 `onboarding-report-required` | required check 只执行了 `--baseline-only` | 在独立纳管 PR 的可信 CI 中现场生成完整 Reactor 报告，并执行普通 `--base-ref` 检查 |
| 初始化预算提示 `initial-budget-report-required` | 首次项目预算只跑了 baseline-only | 用只含预算文件的独立治理 PR，在可信 CI 现场生成完整 Reactor 报告并复验 |
| Maven 范围误命中 `src` 下的夹具 `pom.xml` | 使用了未跳过源码目录的旧范围分类器 | 升级到包含资源启动范围修复的 PMO/CLI tuple；新版只把 Reactor 项目目录纳入 selector，不把 `src` 内测试夹具当作独立项目 |
| 历史项目仍引用主仓路径       | 旧 `AGENTS.md` 未升级                        | 执行 `mango pmo upgrade --project-dir . --write-agents`        |
| `npm view` 返回 404          | 目标 PMO/CLI 批次尚未发布                    | 等待发布状态机完成并从 npm-group 回查后再升级业务项目          |

## 11. 相关文档

- [PMO 总流程](./rules/00-dev-flow.md)
- [开发环境规范](./rules/02-dev-environment.md)
- [AI 编码红线](./rules/03-ai-coding-redlines.md)
- [AI 交付质量门禁](./rules/05-ai-delivery-quality.md)
- [Mango Issue 登记 Runbook](./rules/07-mango-issue-runbook.md)
