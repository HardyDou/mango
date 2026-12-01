# Mango Agent 入口

本文件面向 Codex 和通用 Agent，只做入口和路由。长期规则只维护在 `mango-pmo`，不要在入口文件复制规则正文。

## 1. 规范源

- PMO 总流程：[mango-pmo/rules/00-dev-flow.md](./mango-pmo/rules/00-dev-flow.md)
- 文档资产边界：[mango-pmo/rules/06-document-assets.md](./mango-pmo/rules/06-document-assets.md)
- 能力说明维护：[mango-pmo/rules/08-capability-docs.md](./mango-pmo/rules/08-capability-docs.md)
- Agent 文本输出：[mango-pmo/rules/13-agent-text-output.md](./mango-pmo/rules/13-agent-text-output.md)
- 决策与同行评审：[mango-pmo/rules/14-decision-expert-review.md](./mango-pmo/rules/14-decision-expert-review.md)
- 规则索引：[mango-pmo/rules/index.json](./mango-pmo/rules/index.json)

## 2. Preflight

正式交付、验证、发布、提交、PR、规范治理或需要改变受版本控制文件时，先按 PMO 总流程判断是否执行 preflight。

```bash
node mango-pmo/tools/pmo-preflight.mjs \
  --role <pm|tech-lead|dev|qa|pmo> \
  --phase <requirement|design|develop|verify|release|governance> \
  --task "<用户任务>" \
  --paths "<可能影响的路径，逗号分隔>" \
  --reuseCurrentTask <true|false>
```

只有当前非 main worktree 明确属于同一任务或同一 PR 时传 `true`；新任务传 `false`。该事实由 Agent 根据会话和任务分支直接判断，不逐次询问。执行后读取输出中 `Must read` 的每一个文件原文。

## 3. 角色路由

| 任务类型 | role | phase |
|----------|------|-------|
| 需求、PRD、验收标准 | `pm` | `requirement` |
| 架构、边界、API、数据库设计 | `tech-lead` | `design` |
| 编码、修复、重构 | `dev` | `develop` |
| 测试、E2E、验收 | `qa` | `verify` |
| 规范、流程、Agent 入口治理 | `pmo` | `governance` |

## 4. Skill 路由

- Mango 主仓与业务仓的 Commit、Push、创建或更新 PR 使用项目级 `mango-submit-pr`；本仓入口为 [mango-submit-pr](./mango-pmo/skills/mango-submit-pr/SKILL.md)。它不负责 Review、发布或部署；PR 合并授权遵循 [Pull Request 提交规范](./mango-pmo/rules/12-pr-submission.md)。
- 仅 Mango 主仓平台组件的发布、发布验证、发布恢复和发布收尾使用仓库内 [mango-release](./mango-pmo/skills/mango-release/SKILL.md)。Mango 普通 PR、业务 PR、业务应用发布以及用户级、插件级或其它外部通用 release skill 均不在该入口的适用范围内。
- 用户说「收尾」时使用仓库内 [mango-wrap-up](./mango-pmo/skills/mango-wrap-up/SKILL.md)：按当前 `.mango/workspace.json` 停当前服务、释放并移除当前 worktree（默认 `--keep-db`）、删除已合并的当前任务分支、关闭本任务已解决的 Issue、清理临时产物并报告最终状态。只作用于当前 workspace；其他 worktree 的进程、注册、分支、数据库和 Issue 需要单独授权。
