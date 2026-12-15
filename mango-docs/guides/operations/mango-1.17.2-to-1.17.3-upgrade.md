<!-- mango-release-upgrade-guide: generated -->
# Mango 1.17.2 → 1.17.3 升级指南

**适用对象：使用 Mango Maven 1.17.2 或更早版本的业务项目。** 本页由 Mango 发布计划自动生成；人按章节执行，Agent 按第 8 节逐项执行。

发布批次：`v2026.12.15-maven-1.17.3-remote-starters-release`。发布状态、完整制品校验和与不可变 Tag 以对应 GitHub Release 为准。

## 1. 本次升级范围

### Maven

- Maven / docs bundle：`1.17.2` → `1.17.3`
- 目标版本包含当前发布计划的全部 Maven 非应用坐标；不要只替换单个 starter。

### npm

`@mango/cli@1.5.3`

| 包 | 升级前 | 升级后 |
|---|---:|---:|
| `@mango/cli` | `1.5.2` | `1.5.3` |

## 2. 发布变更摘要

以下内容来自本批次发布说明；模块 README 是运行时事实源，若与本页冲突，以当前模块 README 为准。

### Changed

- Maven / docs bundle 由 `1.17.2` 升级到 `1.17.3`。
- 模块寻址：注册中心自报 `mango-modules` / `mango-module-paths` / `mango-module-contracts` / `mango-context-path` 成为首选来源，部署配置兜底并告警；模块清单收敛为共享工具，来源冲突启动期点名。
- 网关：业务路由按模块解析结果生成并统一走 LoadBalancer，每 `mango.gateway.route-refresh-seconds`（默认 30 秒）重建。
- 契约：新增模块契约版本与 `META-INF/mango/module-contracts.properties`，启动期校验；`mango.microservice.strict=true` 时不匹配直接失败。
- 引导：`mango.bootstrap.enabled=false` 让无持久化服务跳过引导；`ResourceBootstrapStepContributor` 在参与方模式下不再上报代际与围栏字段；新增 `mango.resource.sync.bootstrap-enabled` 开关。
- 资源登记：平台 `registerDeclarations` 接受无代际、无围栏的参与方声明；文件资源在平台不可读时回退到声明的 sha256；平台应用装配 `mango-resource-starter-remote` 以远程派发业务模块资源。
- 远程 starter：补齐 `SysConfigFeignClient`、`AdminBrandingFeignClient`、`DataScopeFeignClient`、`RoleFeignClient`、`WorkflowTaskRuntimeFeignClient` 及对应自动配置 bean；`SysOrgFeignClient` 更名为 `OrgFeignClient` 的 Bean 名对齐 `sysOrgFeignClient`。
- 内部调用：`InnerMappingScanner` 把 `@InternalAccess` 端点纳入内部路径；`MangoContextWebFilter` 在 `mango.web.gateway-trust-headers=true` 时从 `X-Mango-*` 主体头还原用户上下文。
- 预览服务：KV 默认进程内存，删除无效的 `spring.cloud.nacos.discovery.secret` 配置键。

## 3. 升级前检查

1. 确认数据库备份可恢复，尤其是 Resource Registry、Flyway history、Bootstrap receipt 和业务目标表。
2. 阅读当前版本对应的模块 README、能力地图和本文引用的专项指南。
3. 检查业务项目是否引用本批次删除或收紧的 API、配置、枚举、菜单或前端导出。
4. 记录当前 Maven、npm、CLI、PMO 版本以及构建锁文件；不要混用不同发布批次。
5. 先在预发布数据库执行只读检查，再进入维护窗口。

## 4. 依赖升级

### Maven

将业务项目 `backend/pom.xml` 的 Mango 版本锁定为：

```xml
<mango.version>1.17.3</mango.version>
```

同时确认 `io.mango:mango-docs-bundle:1.17.3` 可从 consume registry 解析。

### npm / CLI

按发布计划整体升级 npm 闭包，不要只升级聚合包：


`@mango/cli@1.5.3`

```bash
pnpm install
pnpm exec mango pmo check --locked
pnpm exec mango docs pull
```

CLI 生成项目使用本批次的 `@mango/cli`；不要用旧的全局 CLI 覆盖项目内锁定版本。

## 5. 数据库与启动验证

1. 备份后启动一次升级候选，等待 Flyway 与 Resource Bootstrap 完成。
2. 确认所有新增迁移成功，Bootstrap receipt 最终为 `FINALIZED`。
3. 对 Resource Registry 检查唯一键、同步模式、归属字段和冲突诊断。
4. 对业务模块执行本文第 2 节涉及的专项验证；迁移失败或身份冲突时停止，不要通过手工修改 Flyway history 绕过。

## 6. 业务回归

- 后端 API、配置、权限、菜单、初始化数据和租户边界。
- 前端构建、路由、页面注册、公开站点和已变更的 npm 导出。
- CLI 生成项目、PMO baseline、docs bundle 和 clean consumer。
- 对本批次 release notes 的 `Fixed`、`Added`、`Changed` 项逐项保留验证证据。

## 7. 回滚边界

- 已发布的 Maven/npm 坐标不可覆盖，只能发布新版本或回退消费者依赖。
- 数据库迁移是否可逆以对应模块 README 为准；不可逆数据操作需要在升级前完成归档或备份。
- 代码回退不等于数据回滚；保留升级前数据库快照、Bootstrap receipt、迁移日志和前端构建产物。

## 8. Agent 执行清单

| 步骤 | 动作 | 通过判据 | 停止条件 |
|---|---|---|---|
| 1 | 读取能力地图、模块 README、本文和专项升级指南 | 当前事实源与目标版本一致 | 文档冲突，先报告，不套用历史路径 |
| 2 | 盘点 API、配置、枚举、前端导出和数据库迁移影响 | 形成命中清单 | 发现破坏性引用未给出迁移方案 |
| 3 | 备份数据库和构建锁文件 | 可恢复证据已保存 | 无可验证备份 |
| 4 | 升级 Maven/npm/CLI 全闭包 | 依赖解析、构建与锁文件通过 | peer 冲突、坐标解析失败或混批次 |
| 5 | 执行迁移并启动 Bootstrap | Flyway 成功，receipt=FINALIZED | 迁移失败、冲突、ownership 未证明项未处理 |
| 6 | 执行 API、前端、CLI 和业务回归 | release notes 变更项均有证据 | 任一关键回归失败 |
| 7 | 保存升级证据并决定放行 | 命令、版本、日志、结果齐全 | 缺证据不要宣告完成 |

## 9. 关联记录

- GitHub Release：<https://github.com/HardyDou/mango/releases/tag/v2026.12.15-maven-1.17.3-remote-starters-release>
- 发布说明：仓库根目录 `CHANGELOG.md` 的本批次章节。
- 计划文件：
  - Release plan：`mango-ui/.changeset/release-plan.json`
  - Catalog：`mango-catalog/catalog.lock.json`
- 版本事实源：`mango-ui/packages/mango-cli/release-versions.json`
