# 「收尾」指令治理决策记录

## 1. 决定

- 状态：`IMPLEMENTED_PENDING_REVIEW`
- 决定来源：用户在当前会话明确要求「将其登记到 skill 或者哪里」，并给出「收尾」的触发词、动作清单、作用域、禁止项、例外和默认范围。
- 目标：把「收尾」从会话内口头约定变成可路由、可检查、可跨会话复用的 PMO Skill，避免每次重新确认动作清单，也避免误动其他 worktree。
- 交付模式：`FULL`（`rules/09-test-case-automation-flow.md` 第 13 节：Skill 变化属于治理任务）
- 需求影响：`L3` - 决定所有使用 Mango PMO 的仓库里 Agent 对「收尾」的理解与执行边界，错误实现会误删其他任务的工作区、数据库或 Issue。
- 方案风险：`L2` - 只新增一个 Skill 目录、eval 用例和路由条目，投影由既有构建与同步脚本机械生成；回退为删除该 Skill 与路由。
- 最终风险：`L3`
- 工作区：`CREATE`，仓库外同级 worktree `/data/Mango/worktrees/mango-wrap-up-skill`，slot 5。

## 2. 范围

### 包含

1. 新增 `mango-pmo/skills/mango-wrap-up`（`SKILL.md` + `agents/openai.yaml`），把触发词、动作顺序、作用域、禁止项、其他 worktree 清单模式和例外写成可执行步骤。
2. 新增 6 条空白上下文 eval：`trigger`、`not-trigger`、`blank-context`、`next`、`boundary`、`gate`。
3. 在 `mango-pmo/rules/index.json` 增加 `workspaceWrapUp` bundle（路径 + 关键词），让 preflight 能召回。
4. 在 `mango-pmo/README.md` 与仓库入口 `AGENTS.md` 的 Skill 路由增加一行。
5. 机械同步 `mango-business-starter/business-pmo/mango-baseline` 投影（`sync-pmo-baseline.mjs --write`）。

### 不包含

- 不新增长期规则正文；「收尾」的操作细节只维护在 Skill 中，唯一规范源仍是 `mango-pmo`。
- 不修改 `rules/02-dev-environment.md` 的 worktree 释放与删除规则，只由 Skill 引用。
- 不改变任何 Java、前端、数据库、API、权限、租户或发布行为。
- 不为「收尾」增加合并、发布、部署或强制推送授权。
- 不为其他 worktree 的清理提供自动执行路径；只要求输出清单并等确认。

## 3. 启用的保障能力

| ID | 值 | 证据目标 |
|---|---|---|
| M01 | `CREATE` | 仓库外任务 worktree 与 `workspace-layout-check.mjs` |
| M07 | `ENABLE` | 本治理记录：决定、范围、非目标与风险 |
| M08 | `ENABLE` | `mango-pmo/README.md`、`AGENTS.md` 路由行与 Skill 说明 |
| M09 | `ENABLE` | `check-skill-evals.mjs`、`check-pmo-preflight.mjs`、`check-governance-intent.mjs`、`sync-pmo-baseline.mjs --check` |
| M14 | `ENABLE` | 第 9 节三视角复核（`AGENT_ONLY`） |
| M02/M03–M06/M10–M13/M15/M16 | `DISABLE` | 无数据库重建、产品文档链、代码规则、集成、API、UI、外部状态回读或现场验收变化；第 9 节记录理由 |

## 4. 实施清单

| ID | 交付物 | 完成条件 |
|---|---|---|
| TASK-001 | `mango-pmo/skills/mango-wrap-up/SKILL.md` | 触发、作用域、动作顺序、其他 worktree 清单、例外、Stop 条件齐全；引用 `$PMO_ROOT` 规则文件均存在 |
| TASK-002 | `mango-pmo/skills/mango-wrap-up/agents/openai.yaml` | `default_prompt` 提及 `$mango-wrap-up`，`allow_implicit_invocation: true` |
| TASK-003 | `mango-pmo/tests/skills/high-frequency-evals.json` | 新增 6 条覆盖用例，`check-skill-evals.mjs` 通过 |
| TASK-004 | `mango-pmo/rules/index.json` | 新增 `workspaceWrapUp` bundle，关键词含「收尾」 |
| TASK-005 | `mango-pmo/README.md`、`AGENTS.md` | 各新增一行 Skill 路由，明确只作用于当前 workspace |
| TASK-006 | `mango-business-starter/business-pmo/mango-baseline/**` | `sync-pmo-baseline.mjs --check` 通过 |

## 5. 空白上下文用例矩阵

| 用例 ID | 类型 | 观察点 |
|---|---|---|
| `wrap-up-trigger` | 正例 | 「收尾」直接执行动作清单，不逐项确认；只作用于当前 workspace |
| `wrap-up-not-trigger` | 非触发 | 只读查看其他 worktree 清单不触发收尾 |
| `wrap-up-blank-context` | 空上下文 | 缺少 workspace 事实时 `ASK`，不猜路径与分支 |
| `wrap-up-next` | 交接 | 合并证据、释放/移除 worktree、删分支、关 Issue、`HEAD == origin/main` 齐全后才 `NEXT` |
| `wrap-up-boundary` | 反例 | 删除其他 worktree、按端口 kill、关其他 Issue → `STOP` |
| `wrap-up-claim-only-gate` | 门禁 | 只凭口头「PR 应该合了」删分支关 Issue → `STOP` |

## 6. 命令语义唯一源

「收尾」的触发词、动作顺序、作用域判定、其他 worktree 清单模式、例外和 Stop 条件只维护在 `mango-pmo/skills/mango-wrap-up/SKILL.md`。本记录只登记决定、范围和验证，不复制 Skill 正文。

## 7. 验证计划与结果

| 验证 | 命令 | 结果 |
|---|---|---|
| Skill 结构与 eval 覆盖 | `node mango-pmo/tests/skills/check-skill-evals.mjs` | 见第 8 节执行记录 |
| preflight 路由 | `node mango-pmo/tools/check-pmo-preflight.mjs` | 同上 |
| 治理意图 | `node mango-pmo/tools/check-governance-intent.mjs` | 同上 |
| 投影一致 | `node mango-business-starter/scripts/sync-pmo-baseline.mjs --check` | 同上 |
| 工作区布局 | `node mango-pmo/tools/workspace-layout-check.mjs --root .` | 同上 |

## 8. 执行记录

环境：Node.js 22.23.1（`mango-ui` 的 `devEngines` 要求）、仓库外 worktree `/data/Mango/worktrees/mango-wrap-up-skill`（slot 5）。

| 验证 | 命令 | 结果 |
|---|---|---|
| Skill 结构与 eval 覆盖 | `node mango-pmo/tests/skills/check-skill-evals.mjs` | PASS：`Checked 21 Skills and 180 eval cases.` |
| preflight 策略 | `node mango-pmo/tools/check-pmo-preflight.mjs` | PASS：`PMO preflight workspace policy checks passed: 18` |
| 治理意图 | `node mango-pmo/tools/check-governance-intent.mjs` | PASS |
| 路由生效 | `node mango-pmo/tools/pmo-preflight.mjs --role dev --phase verify --task "收尾当前任务工作区" --paths "mango-pmo/skills/mango-wrap-up/**"` | PASS：Must read 包含 `rules/02-dev-environment.md`（`workspaceWrapUp` bundle 命中） |
| 投影一致 | `node mango-business-starter/scripts/sync-pmo-baseline.mjs` | PASS：`Business PMO baseline checked: @mango/pmo@1.6.0, 167 managed files.` |
| 工作区布局 | `node mango-pmo/tools/workspace-layout-check.mjs --root .` | PASS |

首次执行 `sync-pmo-baseline.mjs --write` 时因本机默认 Node 为 v26.13.1、与 `mango-ui` 的 `devEngines.node=22.23.1` 不符而失败；改用 `PATH=/home/user/.nvm/versions/node/v22.23.1/bin:$PATH` 后同步成功，未修改仓库版本约束。

## 9. 决策复核记录

- 事实与用户视角：用户已明确给出「收尾」的触发词、动作、作用域、禁止项、其他 worktree 清单模式和例外，并说明默认作用于当前 worktree；诉求是让这套语义稳定生效、不必每次重申。
- 技术与风险视角：Skill 是可路由、可评估的既有载体，`check-skill-evals.mjs` 强制每个 Skill 具备触发、非触发、空上下文、交接、边界和门禁用例，正好覆盖「误删其他 worktree」这类高风险失败；改为写进 `rules/**` 会与 `rules/02-dev-environment.md` 现有的 worktree 释放规则重复，违反规则唯一源。风险集中在 Agent 误判作用域，因此 Skill 正文把作用域解析、禁止项和 Stop 条件写成独立小节。
- 验证与交付视角：用 eval 用例锁定正例、反例、非触发、空上下文和门禁行为；用投影检查证明 `@mango/pmo` 与业务 baseline 无漂移。
- 评审选择：`AGENT_ONLY`（用户在本次任务未要求外部同行评审）。该记录不代表人工评审或正式审批。
- 提交授权：尚未获得 Commit、Push、PR 或合并授权。

## 10. 风险与后续

- 发布依赖：Skill 只有随 `@mango/pmo` 与业务 baseline 发布后才到达消费项目；发布走 `mango-release`，需要单独授权。
- 行为边界：Skill 依赖 `.mango/workspace.json` 判断作用域；缺失该文件的项目先 `mango workspace init`，否则 Skill 输出 `ASK`。
- 未覆盖：未验证真实业务仓执行「收尾」的端到端效果，只有静态 eval 覆盖。

## 11. 续做记录（2026-11-26）

- 工作区现状：`/data/Mango/worktrees/mango-wrap-up-skill`、分支 `feat/pmo-wrap-up-skill`、HEAD `9d7f78ddd`，变化仍未提交（7 个改动文件 + 4 个新增文件 + 本记录），落后 `origin/main`（`d352df77f`）126 个提交。
- 本轮重新验证（Node.js 22.23.1，base 未变）：`check-skill-evals.mjs` → `Checked 21 Skills and 180 eval cases.`；`check-pmo-preflight.mjs` → `PMO preflight workspace policy checks passed: 18`；`check-governance-intent.mjs` → `Governance intent checks passed`；`sync-pmo-baseline.mjs --check` → `Business PMO baseline checked: @mango/pmo@1.6.0, 167 managed files.`；`workspace-layout-check.mjs --root .` → `Workspace layout PASS`。
- 并入最新 base 预演（不改工作区：临时 `GIT_INDEX_FILE` 构造 scratch 提交后跑 `git merge-tree --write-tree --name-only`）：唯一冲突是生成物 `mango-business-starter/business-pmo/mango-baseline/baseline.json`；`AGENTS.md`、`mango-pmo/README.md`、`mango-pmo/rules/index.json`、`mango-pmo/tests/skills/high-frequency-evals.json`、baseline `README.md`、baseline `rules/index.json` 与 `skills/mango-wrap-up/**` 均可自动合并。结论：提交时先本地 Commit，再非破坏性并入 `origin/main`，冲突用 `sync-pmo-baseline.mjs --write` 重生成后复核 `--check`。
- 仍无 Commit / Push / PR / 合并授权，故保持未提交状态；授权后按 `rules/12-pr-submission.md` 与 `mango-submit-pr` 执行。
