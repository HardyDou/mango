# 标准交付记录

## 1. 元数据

- 任务 ID：Issue #1529（`WorkflowApprovalTimeline` 把 `taskDefinitionKey` 当角色名/用户文案渲染）
- 交付模式：STANDARD
- 需求影响：L1 - 组件展示文案修复，不改接口与数据结构
- 方案风险：L1 - 仅移除内部字段渲染并补组件契约测试
- 最终风险：L1 - 删除一个用户可见的原始节点 key 展示，第三方若依赖该文本需改用 `taskName`
- 工作区决策：REUSE - 复用于 `/data/work/mango/mango-1529-timeline-role-name`（分支 `fix/1529-timeline-role-name`，preflight M01=REUSE）

## 2. 目标与范围

- 目标：`WorkflowApprovalTimeline` 只渲染可读文案（操作人、动作、意见等），任何情况下不把内部 `taskDefinitionKey` 当用户可见标签。
- 成功条件：组件契约测试断言不含 `risk_specialist_review` 且保留「初审」「韩子琦」；真实启动前端 + 后端后打开 `/components/workflow` 审批记录不出现 `dept_approve`，console 无错误。
- 处理范围：`mango-ui/packages/workflow/src/components/trace/WorkflowApprovalTimeline.vue`、`workflowRichTextComment.contract.spec.ts`、workflow README（前端包与后端模块）、业务指南与变更记录。
- 不处理范围：不改 `taskName` 数据来源、不改接口返回字段、不改其他时间线组件、不改权限与租户。

## 3. 可观察系统要求

| ID | 参与者或入口 | 输入或前置条件 | 预期行为 | 失败语义 | 验收标准 |
|---|---|---|---|---|---|
| R1 | `WorkflowApprovalTimeline` 组件 | records 含 `taskName:'部门负责人审批'`, `taskDefinitionKey:'dept_approve'`, `operatorName:'李四'` | 页面显示操作人/动作/意见，不显示 `dept_approve` | 操作人为空时显示 `-` | 真实服务 30016 浏览器 `/components/workflow`→「审批记录」显示「部门负责人审批 / 通过 / 李四」，不含 `dept_approve`，console errors=[] |
| R2 | 组件契约测试 | 同上 fixture | 断言包含可读文案、不包含内部 key | 测试失败即回归 | `vitest run workflowRichTextComment.contract.spec.ts` → 3 passed |

## 4. 技术决定

| ID | 对应要求 | 接口/数据/权限/兼容性决定 | 影响路径 | 回滚方式 |
|---|---|---|---|---|
| D1 | R1、R2 | 删除模板中 `<span v-if="record.taskDefinitionKey">{{ record.taskDefinitionKey }}</span>`，不引入新字段 | `mango-ui/packages/workflow/src/components/trace/WorkflowApprovalTimeline.vue` | 恢复该 span 即回滚 |
| D2 | R2 | 在 `workflowRichTextComment.contract.spec.ts` 增加断言不含 `risk_specialist_review` 的契约用例 | 测试文件 | 删除用例即回滚 |
| D3 | R1 | 文档说明只展示可读字段，节点名称使用 `taskName` 或 `WorkflowNodeTimeline` | 前后端 README、业务指南、changelog、本记录 | 回退文档 |

## 5. 实施清单

| ID | 对应决定 | 顺序 | 改动路径 | 完成条件 |
|---|---|---|---|---|
| W1 | D1 | 1 | `mango-ui/packages/workflow/src/components/trace/WorkflowApprovalTimeline.vue` | 删除 taskDefinitionKey 文案渲染 |
| W2 | D2 | 2 | `mango-ui/packages/workflow/src/components/trace/__tests__/workflowRichTextComment.contract.spec.ts` | 新增用例通过 |
| W3 | D3 | 3 | `mango-ui/packages/workflow/README.md`、`mango/mango-platform/mango-workflow/README.md`、`mango-docs/guides/business-integration/workflow-business-approval.md`、`mango-docs/changelog/business-integration/workflow-business-approval.md`、本记录 | 文档门禁通过 |

## 6. 验收映射与结果

| 要求 ID | 验证方式 | 命令或步骤 | 结果 | 证据 |
|---|---|---|---|---|
| R2 | 前端单元测试 | `vitest run --config vitest.config.ts src/components/trace/__tests__/workflowRichTextComment.contract.spec.ts` | PASS：3 passed | 命令输出 |
| R1 | 真实前后端浏览器复测 | 1529 worktree 启后端 18016 与 vite 30016；Playwright 登录 `/login` 后打开 `http://127.0.0.1:30016/#/components/workflow`，点击「审批记录」标签 | PASS：正文含「部门负责人审批」「李四」，不含 `dept_approve`，console errors=[] | 截图 `/tmp/1529-workflow.png`、脚本 `/tmp/verify1529.mjs` |

## 7. 例外与剩余风险

- 浏览器复测使用本地 vite 直启（因 pnpm devEngines 与 Node 版本冲突绕过 CLI 前端阶段），未走完整 `mango dev start` 前端壳；后端 18016 与 MySQL 为真实启动。
- 未在独立部署的工作流微服务前端壳（admin-shell 独立路由）复测；组件级行为一致。
- 若外部页面曾把该组件输出当作节点名展示来源，本次不再输出 `taskDefinitionKey`，需改用 `taskName` 或 `WorkflowNodeTimeline`。
