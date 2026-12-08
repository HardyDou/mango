# 标准交付记录

> **写作与决定门禁：** 遵循 [`Agent 文本输出规范`](../../mango-pmo/rules/13-agent-text-output.md)。先写结论、影响和下一步，明确事实、失败语义与证据。

## 1. 元数据

- 任务 ID：2026-12-03-gateway-route-coverage
- 交付模式：STANDARD
- 需求影响：L2 - 网关是显式路由表，前缀缺失时请求直接被网关 404，页面表现为「模块加载失败」，影响所有经网关访问该模块的用户
- 方案风险：L2 - 新增一个 PMO 静态检查器并改网关路由配置；检查器本身只读源码与 YAML，路由配置改动会改变经网关的转发目标
- 最终风险：L2
- 工作区决策：CREATE

## 2. 目标与范围

- 目标：让「Controller 存在但网关没配路由」在 CI 阶段失败，而不是上线后由用户看到 404；同时把当前缺失的 21 个业务前缀补齐。
- 成功条件：`node mango-pmo/tools/check-gateway-routes.mjs` 在 main 上通过；人为删掉某个前缀时同一命令失败并指出缺失前缀与对应 Controller；网关路由表覆盖 `mango/**` 下所有带字面量类级 `@RequestMapping` 的 `@RestController`。
- 处理范围：新增检查器与其单测、豁免清单、CI 接入、网关 `application.yml` 路由表补全、业务仓 PMO 基线投影同步。
- 不处理范围：不改网关鉴权链路（`AuthGlobalFilter` 令牌透传单独处理）；不为新模块自动生成路由（仍以显式路由表为唯一来源）；不引入 `/api/**` 兜底路由。

## 3. 可观察系统要求

| ID | 参与者或入口 | 输入或前置条件 | 预期行为 | 失败语义 | 验收标准 |
|---|---|---|---|---|---|
| R1 | CI（PMO Documentation Checks） | PR 中某个模块新增了 `@RestController` 但网关未配该前缀 | 检查失败并列出前缀与 Controller 文件 | 退出码 1，`[FAIL] Gateway routes do not cover controller roots:` | 负向用例：删除 `/calendar` 路由后命令退出码 1 且输出含 `/calendar` |
| R2 | 运维/开发 | 网关 `Path=` 断言列表 | 每个 Controller 根路径都能命中某条路由 | 缺失即 R1 失败 | `Gateway route coverage passed: controllers=28, gatewayPrefixes=29, exempted=1` |
| R3 | 开发者 | 确实不该经网关暴露的路径（如 `/_job` worker 内部接口） | 在豁免清单登记后不再失败，但保留可审计理由 | 未登记即失败 | 豁免清单含 `/_job -- …`，且 `exempted=1` |
| R4 | 网关切面 | `/calendar`、`/notice` 等业务前缀请求 | 转发到平台服务而非网关自身 404 | 网关回 404 表示未命中路由 | 经网关 `GET /calendar/...`、`/notice/site/my/unread-count` 返回 200 |

## 4. 技术决定

| ID | 对应要求 | 接口/数据/权限/兼容性决定 | 影响路径 | 回滚方式 |
|---|---|---|---|---|
| D1 | R1 R2 | 检查器读取源码而不是运行时：扫描 `mango/**` 下 `*Controller.java` 的类级 `@RequestMapping` 字面量首段，与网关 `Path=` 首段比较 | 新增 `mango-pmo/tools/check-gateway-routes.mjs` | 删除文件与 CI 步骤 |
| D2 | R3 | 豁免走基线文件 `mango-pmo/baselines/gateway-route-exemptions.txt`（`<prefix> -- 原因`），与既有 `migration-create-table-duplicates.txt` 同构 | 新增基线文件 | 删除基线文件 |
| D3 | R2 R4 | 网关路由表补全为 26 个业务前缀，URI 环境变量化（`MANGO_PLATFORM_APP_URI` / `MANGO_INFORMATION_APP_URI` / `MANGO_BUSINESS_APP_URI`），默认值保持原有 `localhost:8081/8082` | `mango/mango-app/microservice/mango-gateway-app/src/main/resources/application.yml` | 还原该文件即可 |
| D4 | R1 | 检查器挂在 `preflight_scope`（始终执行）与 `pmo` job 的 `node --test` 列表，避免依赖 scope 分类结果 | `.github/workflows/pmo-doc-check.yml` | 移除两条步骤/一行参数 |
| D5 | R1 | `mango-pmo/tools` 会进入 `@mango/pmo` 包，因此同步业务仓基线投影 | `mango-business-starter/business-pmo/mango-baseline/` | 用 `sync-pmo-baseline.mjs --write` 回退到上一版 |

## 5. 实施清单

| ID | 对应决定 | 顺序 | 改动路径 | 完成条件 |
|---|---|---|---|---|
| I1 | D1 D2 | 1 | `mango-pmo/tools/check-gateway-routes.mjs`、`mango-pmo/baselines/gateway-route-exemptions.txt` | 命令在本仓通过且负向可控 |
| I2 | D3 | 2 | `mango/mango-app/microservice/mango-gateway-app/src/main/resources/application.yml` | 路由覆盖全部 Controller 根路径 |
| I3 | D4 | 3 | `.github/workflows/pmo-doc-check.yml` | 步骤与测试列表已登记 |
| I4 | D5 | 4 | `mango-business-starter/business-pmo/mango-baseline/` | `sync-pmo-baseline.mjs` 检查态通过（174 managed files） |
| I5 | D1 | 5 | `mango-pmo/tests/check-gateway-routes.test.mjs` | 8 个用例全绿，含真实仓库回归用例 |

## 6. 验收映射与结果

| 要求 ID | 验证方式 | 命令或步骤 | 结果 | 证据 |
|---|---|---|---|---|
| R1 | 负向对照 | 临时从 `Path=` 删除 `/calendar/**` 后运行检查器 | 退出码 1，输出 `/calendar <- mango/mango-platform/mango-calendar/.../CalendarAdminController.java, ...` | 本地终端输出 |
| R2 | 正向检查 | `node mango-pmo/tools/check-gateway-routes.mjs` | PASS，`controllers=28, gatewayPrefixes=29, exempted=1` | 本地终端输出 |
| R3 | 豁免生效 | 移除豁免文件后运行检查器 | 失败并列出 `/_job`；恢复后通过 | 本地终端输出 |
| R4 | 网关实测 | 经网关请求 `/calendar/...`、`/notice/site/my/unread-count`、`/information/forms/page` | 全部 200（此前 `/calendar`、`/notice` 为网关自身 404） | 本地 8080 网关 + 5555 单体 |
| R1 | 单测 | `node --test mango-pmo/tests/check-gateway-routes.test.mjs` | 8 pass / 0 fail，其中 `repository gateway routes cover every controller root` 直接跑真实仓库 | 本地终端输出 |
| R1 | 基线投影 | `node mango-business-starter/scripts/sync-pmo-baseline.mjs` | `Business PMO baseline checked: @mango/pmo@1.7.1, 174 managed files.` | 本地终端输出 |

## 7. 例外与剩余风险

- 检查器只识别类级 `@RequestMapping` 的字符串字面量；使用常量拼接的 Controller 会被列为 `unknown` 并只打印提示，不计失败。当前仓库该情况为 0。
- 豁免清单是人工维护的白名单，可能被当作「消红按钮」滥用；本次只有 `/_job` 一条，登记理由要求写明设计原因。
- 网关路由表仍是显式枚举：新模块漏配会被本检查器拦住，但**前缀内部**新增 Controller（不复用既有前缀）不会被发现，因为检查粒度是首段。
- 本记录不含网关鉴权（`AuthGlobalFilter` 令牌透传）的修复，那部分单独提交。
