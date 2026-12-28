# 标准交付记录：新建 @mango/form 包

## 1. 元数据

- 任务 ID：mango-form-package
- 交付模式：STANDARD
- 需求影响：L2 - 新增前端公共能力包，进入共享组件与 npm 发布面
- 方案风险：L2 - 新增包边界、构建产物与发布链路，失败后可整包回退
- 最终风险：L2
- 工作区决策：CREATE（`D:\Project\mango-mango-form`，分支 `feat/mango-form`，workspace slot 153）
- 评审选择：AGENT_ONLY（用户未要求外部同行评审，保留后续发起入口）

## 2. 目标与范围

- 目标：在 Mango 主仓新增独立包 `@mango/form`，迁入电子保函系统的 `MangoForm` 与 `MangoFormField`；同时把配置驱动能力并入 Mango 的 `MangoSearchPanel`。
- 成功条件：包可构建、类型检查通过、组件测试通过、组件契约与架构边界检查通过；搜索面板现有模板用法不变。
- 处理范围：`mango-ui/packages/form/**`、`mango-ui/packages/common/components/MangoSearchPanel/**`、common 依赖与构建配置、`mango-ui/pnpm-lock.yaml`。
- 不处理范围：`FormCreate`、`@mango/information`、搜索面板视觉重构、电子保函业务仓切换。

## 3. 可观察系统要求

| ID | 参与者或入口 | 输入或前置条件 | 预期行为 | 失败语义 | 验收标准 |
|---|---|---|---|---|---|
| R1 | 业务项目消费者 | 安装 `@mango/form` 并引入 `./style.css` | 可导入 `MangoForm` 与公开类型 | 导入失败或类型缺失 | 构建产出 `index.js`、`index.d.ts`、`style.css` |
| R2 | 表单使用方 | 传入 `items` 与响应式 `model` | 渲染字段、分区、栅格，并按 key 回写 | 字段不渲染或值不回写 | 组件测试覆盖渲染、visible、onChange |
| R3 | 弹窗表单使用方 | `submitArea: 'builtin'` | 校验通过后触发 `submit(model)`，失败不触发 | 失败仍提交或重复提交 | 组件测试覆盖通过/失败/重置分支 |
| R4 | 页面骨架使用方 | `submitArea: false` | 不渲染提交区 | 出现双操作区 | 组件测试断言无提交区 |
| R5 | 搜索面板使用方 | 传入 `items` | 渲染配置字段并回写 model；不传 items 时模板插槽不变 | 配置字段不渲染或模板模式回归 | 新增 8 个搜索面板测试 + 既有 9 个布局测试通过 |

## 4. 技术决定

| ID | 对应要求 | 接口/数据/权限/兼容性决定 | 影响路径 | 回滚方式 |
|---|---|---|---|---|
| D1 | R1 | 包名 `@mango/form`，`FE1/foundation/platform`，`vue` 与 `element-plus` 为 peer | `packages/form/package.json` | 删除包并回退 lockfile |
| D2 | R1 | 样式通过 `src/index.ts` 引入 `src/style.css`，构建产出 `dist/style.css` | `src/index.ts`、`vite.config.ts` | 恢复样式入口 |
| D3 | R2 | 不依赖 `@mango/common`，表单内核自包含，避免同层循环依赖 | `src/**` | 回退依赖调整 |
| D4 | R3/R4 | 提交区由 `submitArea` 三分支控制，默认 `slot`，保持业务仓现有行为 | `src/types.ts`、`src/normalize.ts`、`MangoForm/index.vue` | 回退 submitArea 相关代码 |
| D5 | R1 | 只导出 `MangoForm` 和公开类型/工具，`MangoFormField` 保持内部单元 | `src/index.ts`、`component-contracts.json` | 调整导出 |
| D6 | R5 | `MangoSearchPanel` 新增可选 `items`，不传时保持原模板插槽路径不变；`common -> @mango/form` 同层同域依赖，构建 external 不内联 | `packages/common/package.json`、`vite.config.ts`、`MangoSearchPanel/index.vue` | 移除 items 分支和依赖 |
| D7 | R5 | 配置模式复用 `MangoForm` bare 渲染，字段插槽透传，折叠计数仍按 Grid 直接子元素工作 | `MangoSearchPanel/index.vue` | 回退面板改动 |

## 5. 实施清单

| ID | 对应决定 | 顺序 | 改动路径 | 完成条件 |
|---|---|---|---|---|
| I1 | D1 | 1 | `packages/form/package.json`、`tsconfig.json`、`vite.config.ts`、`vitest.config.ts` | 依赖安装成功，构建脚本可执行 |
| I2 | D2/D5 | 2 | `packages/form/src/index.ts`、`src/style.css` | 构建产出 JS、类型声明和样式 |
| I3 | D3/D4 | 3 | `src/types.ts`、`src/normalize.ts`、`src/validators.ts`、`components/**` | 类型检查与构建通过 |
| I4 | R1-R4 | 4 | `component-contracts.json`、`README.md`、`src/__tests__/MangoForm.spec.ts` | 契约检查通过，测试全部通过 |
| I5 | D6 | 5 | `packages/common/package.json`、`packages/common/vite.config.ts`、`packages/common/vitest.config.ts` | common 可构建并消费 form |
| I6 | D6/D7 | 6 | `packages/common/components/MangoSearchPanel/index.vue`、`README.md`、`__tests__/MangoSearchPanel.spec.ts` | 配置模式测试通过，模板模式测试不回归 |

## 6. 验收映射与结果

| 要求 ID | 验证方式 | 命令或步骤 | 结果 | 证据 |
|---|---|---|---|---|
| R1 | 构建 | `pnpm --filter @mango/form build` | PASS | `dist/index.js`、`dist/index.d.ts`、`dist/style.css` |
| R1 | 静态导出检查 | `pnpm component-contracts:check` | PASS | `component contracts PASS` |
| R2/R3/R4 | 组件测试 | `pnpm --filter @mango/form test` | PASS | 49 个用例全部通过（组件 15、normalize 15、validators 19） |
| R2 | 类型检查 | `pnpm exec vue-tsc -p packages/form/tsconfig.json --noEmit` | PASS | 无输出错误 |
| R1 | 代码规范 | `pnpm exec eslint packages/form --max-warnings 0` | PASS | 无错误 |
| R1 | 格式规范 | `pnpm exec prettier --check packages/form` | PASS | `All matched files use Prettier code style` |
| R1 | 样式规范 | `pnpm exec stylelint "packages/form/**/*.{vue,css}"` | PASS | 修正零值单位与 media range 写法 |
| R1 | 架构边界 | `pnpm check:boundaries` | PASS | `architecture PASS`、`frontend boundaries PASS` |
| R1 | 包导出 | `pnpm package-exports:check` | PASS | `Package export check passed` |
| R1 | 消费者类型检查 | `pnpm package-consumer:typecheck -- --reuse-build` | PASS | 退出码 0，tarball 打包与类型消费检查通过 |
| R1 | 产品目录 | `pnpm catalog:check` | BLOCKED | `Maven Effective Model export failed`；主工作区 main 执行同样失败，属于环境基线问题 |
| R5 | 搜索面板配置模式 | `pnpm --filter @mango/common exec vitest run components/MangoSearchPanel/__tests__/MangoSearchPanel.spec.ts` | PASS | 8 个用例通过（含未传 model 实例隔离、外层 el-form 绑定、items 空数组回落） |
| R5 | 搜索面板模板模式回归 | `pnpm --filter @mango/common exec vitest run components/MangoListPage/__tests__/MangoPageLayout.spec.ts` | PASS | 9 个既有用例通过 |
| R5 | common 构建 | `pnpm --filter @mango/common build` | PASS | `dist/index.js`、`dist/style.css` 正常 |
| R5 | 全仓构建 | `pnpm build` | PASS | 退出码 0 |
| R5 | 消费者类型检查 | `pnpm package-consumer:typecheck -- --reuse-build` | PASS | 退出码 0 |
| R5 | admin 样式聚合 | `pnpm admin:styles:check` | PASS | 生成文件一致，checked 20 package style exports |
| R5 | admin 模块样式治理 | `pnpm admin:module-styles:check` | PASS | 14 个官方模块通过 |

## 7. 例外与剩余风险

- 第二阶段已完成：`MangoSearchPanel` 增量支持 `items`，不传时保持原模板插槽路径；未替换电子保函业务包。
- `packages/admin/build-style-deps.mjs` 由样式生成器随 `common -> @mango/form` 依赖自动更新，仅表示构建依赖链。`@mango/form` 未登记进 `@mango/admin` 样式聚合，因此使用 `@mango/admin/style.css` 或 `@mango/common/style.css` 的项目仍需单独 `import '@mango/form/style.css'`，该要求已写入 `packages/form/README.md` 与 `MangoSearchPanel/README.md`；搜索面板 bare 模式所需控件宽度由面板自身样式兜底。`admin:styles:check` 与 `admin:module-styles:check` 均通过。
- 未做浏览器渲染走查；组件真实视觉效果和 90+ 平台页面回归在接入或发布前验证。
- `catalog:check` 未通过：`Maven Effective Model Export failed`，在主工作区 main 执行同样失败，与本包源码无关；提交 PR 前需要在具备 Maven 模型导出的环境复验。
- 未发布 npm，未切换电子保函业务仓；发布时必须先发 `@mango/form`，再发依赖它的 `@mango/common`，`@mango/common` 的版本 bump 与 23 个消费包固定版本在发布批次内同步。
- `@mango/form` 首次版本为 `0.1.0`，API 稳定前不承诺语义化兼容。

## 8. PR #1549 评审修复

| 阻塞项 | 修复 |
|---|---|
| 未传 `model` 时共写模块级 `EMPTY_MODEL` | `MangoSearchPanel` 改为实例级 `localModel`，外层 `el-form` 统一绑定 `searchModel`；README 明确配置模式必须传 `model`；新增双实例隔离与 el-form 绑定测试 |
| `bare` 未进入公共类型与文档 | `bare` 收进 `MangoFormProps` 并补 README Props 说明 |
| `component-contracts.json` 假覆盖证据 | 删除 5 个组件 10 处 `MangoSearchPanel.spec.ts` 登记，只保留 `MangoSearchPanel` 自身 |
| `@mango/form` 样式未进 admin 聚合 | 采用评审给出的文档方案：form README 与搜索面板 README 明确消费方单独引入；面板样式补齐 `el-input-number` 宽度 |
| 两套校验语义 | `validators.ts` 与 `toolsValidate` 同步校验真实出生日期、严格整数端口与各格式规则；新增 validators/common 测试 |
| 新增包 stylelint 报错 | `packages/form/src/style.css` 的 `0px` 改为 `0`，`max-width` 改为 `width <=` range 写法 |
