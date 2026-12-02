## v2026.12.02-maven-1.16.3-legacy-registry-adoption-release - Mango Maven 1.16.3 跨 1.16.1 升级启动失败修复与 Office 预览字体回退批次 - 2026-12-02

Status: PUBLISHED_AND_VERIFIED - 204 个 Maven 坐标与 2 个 npm 包已发布并完成消费端验证（GitHub Release 2026-12-02T08:54:36Z）
Plan digest: ce454ae0bccb719941a2af24cc36bb1ab7e76e8f4eed2ac9af0fe181c2a051cd
Prepared candidate: c0d57a2132404705678bd602472b2fbd07321b08f8c7fe733cbec0d91435365e
Published tag: v2026.12.02-maven-1.16.3-legacy-registry-adoption-release

Mango Maven 1.16.3 补丁批次：跨 1.16.1 升级启动失败修复、Office 预览字体回退与检查器收敛

本批次自 `v2026.12.02-maven-1.16.2-rbac-button-menu-release` 之后累积 7 个已合并 PR（另有 1 个 closeout PR 不计入发布内容）：后端 204 个 Maven 坐标统一到 `1.16.3`，`@mango/pmo` 与 `@mango/cli` 为 patch，其余前端包保持 `1.16.2` 版本不变。

### Pull Requests

- #1506 Fixed - 修复「从 1.1.4 及更早版本建的库升级到 1.16.1/1.16.2 启动失败」：`PRESERVED`/`SKIPPED` 结果在 Registry 无记录时补建记录并落 `ADOPT` 审计，不再抛 `新资源不能在未建立 Registry 记录时返回 PRESERVED`。Packages: `mango-resource`, `mango-docs`. Business Adaptation: 老库升级不再需要手工插 `resource_registry`；Flyway 已全前向执行成功后直接重启即通。
- #1507 Fixed - 业务键真冲突时报出占用方 `resourceId`：`DuplicateKeyException` 重读未命中 `resource_id` 唯一键时改查 `resource_type + biz_key`，抛 `RESOURCE_SYNC_FAILED` 并同时给出双方 id。Packages: `mango-resource`. Business Adaptation: 多模块声明同一业务键时错误信息可直接定位，不再表现为「并发补建失败」。
- #1502 Changed - 1.16.2 升级指南补「重新部署存量流程定义」破坏性变更警示。Packages: `mango-docs`. Business Adaptation: 升级窗口内不要重新部署存量流程定义。
- #1500 Changed - dev 实例归属与派单口径写入开发 Agent 规则。Packages: `@mango/pmo`. Business Adaptation: 业务仓同步规则后按新口径派单。
- #1499 Fixed - 部署镜像补齐 Aspose 字体替换候选（`fonts-arphic-uming`、`fonts-wqy-microhei`），镜像验证脚本必装族从 4 个扩到 6 个。Packages: `mango-app`, `mango-docs`. Business Adaptation: 使用官方镜像的 Office 预览部署无需额外装字体；自建镜像需自行安装这六个字体族。
- #1496 Fixed - DOCX 转 PDF 缺字体不再整页空白：Aspose 转换器新增字体替换表（宋体/仿宋/楷体/黑体/微软雅黑等内置候选），LibreOffice 仍只作兜底。Packages: `mango-infra-fileproc`, `mango-docs`. Business Adaptation: 需要自定义字体时配置 `mango.fileproc.aspose.font-substitutions` 与 `default-font-name`。
- #1495 Fixed - 迁移检查器新增「同表重复索引」与「DROP 未创建的表」两类检查，历史基线从 2 条扩到 7 条。Packages: `@mango/pmo`. Business Adaptation: 新库冷启动 DDL 告警口径统一，历史迁移未改动。

### Fixed

#### #1506 跨 1.16.1 升级启动失败

- Packages: `mango-resource`
- Business Adaptation: 老库升级不再需要手工插 `resource_registry`；Flyway 已执行成功后重启即通。

修复内容：`SYNC_ONCE` 声明（本次为 `AUTH_ROLE` 的管理员角色）在目标行已存在时返回 `PRESERVED`，而 `saveActiveSyncResult` 只接受「Registry 已有记录」的 `PRESERVED`，于是升级首启直接抛 `BizException` 中断启动。现在 Registry 无记录时按声明补建记录（`resource_version`/`source_hash` 取声明侧、`ownership=RESOURCE_MANAGED`、目标行与目标数据不动），并写 `ADOPT` 同步日志与变更日志，方便对账时排除这批记录。并发场景由分布式租约与 `DuplicateKeyException` 兜底双重保护。

#### #1507 业务键冲突可定位

- Packages: `mango-resource`
- Business Adaptation: 无需改造。

修复内容：`DuplicateKeyException` 重读仍是空时，原先只能抛「并发补建失败」，看不出是谁占了业务键。现在改查 `resource_type + biz_key` 定位占用方，错误消息同时给出当前与占用方的 `resourceId`。

#### #1499 / #1496 Office 预览字体

- Packages: `mango-app`, `mango-infra-fileproc`
- Business Adaptation: 官方镜像无需额外装字体；自建镜像需装齐六个字体族或配置替换表。

修复内容：Aspose 转换器缺字体时会整页空白且不报错。新增字体替换注册器（默认覆盖宋体、仿宋、楷体、黑体、微软雅黑等中文常用字体，候选缺失时按可用性过滤并告警），部署镜像同步补齐 `AR PL UMing CN` 与 `WenQuanYi Micro Hei`，镜像自检脚本把必装族从 4 个扩到 6 个。

#### #1495 新库 DDL 告警检查器

- Packages: `@mango/pmo`
- Business Adaptation: 历史迁移未改动，checksum 不变。

修复内容：检查器新增「同一 `CREATE TABLE` 内同列索引重复」与「`DROP` 从未创建的表」两类判定，历史存量以基线白名单固化（`groups=30, duplicates=2, allowlisted=7, indexDuplicates=4, danglingDrops=1`）。

### Changed

#### 升级行为口径（1.16.2 → 1.16.3 必读）

- **既有资源的 `syncMode` 会按声明收敛为 `SYNC_ONCE`**：`auth.dict.actor-type`、4 条 `auth.message.auth-login-locked-*` 等声明明确写着 `sync-mode: SYNC_ONCE`，升级首启会把这些 Registry 记录从 `SYNC_ALWAYS` 改写为 `SYNC_ONCE`（`resource_change_log.change_type = UPDATE`）。这是声明侧设计意图——`SYNC_ONCE` 表示「只在首次创建时写入目标数据，之后不再随声明更新」，不是缺陷；但它是**静默**的行为变化：这些资源后续声明变更不会再自动生效，需要人工或平台侧维护。历史值 `INIT_ONLY`/`MANUAL`/`LOCKED` 读取时同样统一映射为 `SYNC_ONCE`。
- **启动同步逐资源提交，失败会留下部分成功状态**：资源同步没有整批事务，每个资源独立提交（单个资源失败不回滚已成功的资源）。因此任何一次失败启动之后再原地重试，起点已经不是原库，报错可能完全不同。**升级失败必须先还原数据库快照再重试，不要原地重跑。**
- **`ADOPT` 只补 Registry 记录，不动目标数据**，所以升级窗口内仍然禁止重新部署存量流程定义（#1502 的禁令与本批次修复无关，不会被放开）。
- **`resource_version` 不能当数据新鲜度指标**：`SYNC_ONCE` 资源的登记行会被抬到声明版本（例如 `2` → `3`），但目标数据保持旧值。对账告警若要判断「目标数据是否最新」，必须比对目标行本身，不能用 `resource_version`。
- **`SYNC_ALWAYS` → `SYNC_ONCE` 的静默收敛尚未输出 WARN**：登记行被声明改写时不写告警日志，只能从 `resource_change_log` 的 `UPDATE` 行看出。计划在后续补丁版本（1.16.4）为这条收敛加 WARN，本批次不含该改动。

### Upgrade Notes

- 老库（`1.1.4` 及更早建库）升级：先执行 Flyway（本批次无新增迁移，仅前向校验），启动失败时**先还原快照**再重试；`#1505` 修复后 `AUTH_ROLE` 等 `SYNC_ONCE` 声明会自动补建 Registry 记录。
- 不要手工向 `resource_registry` 插行：唯一键为 `(tenant_id, resource_id)` 与 `(tenant_id, resource_type, biz_key)`，手工插入会让后续同步产生不可预期的 `RESOURCE_CONFLICT`。
- 被收敛为 `SYNC_ONCE` 的资源（`auth.dict.actor-type`、4 条 `auth.message.auth-login-locked-*`、`system.tenant.default` 等）升级后不再随声明更新，如确需改其目标数据请走人工运维。
- 升级窗口内禁止重新部署存量流程定义（见 `#1502`）。
- `@mango/pmo` 1.7.1 带来新的迁移检查器基线：业务仓同步规则后 `check-migration-duplicates.mjs` 的输出会多出 `indexDuplicates` 与 `danglingDrops` 两项计数。
- **业务仓必须同步 PMO 基线版本**：`@mango/pmo` 从 `1.7.0` 升到 `1.7.1` 后，业务仓 `business-pmo/mango-baseline/baseline.json` 的期望版本仍是 `1.7.0`，重跑 `sync-pmo-baseline.mjs --write` 之前 CI 会报基线漂移。请在升级依赖的同一次改动里重跑该脚本并提交基线更新。

### Versions

- Maven：`1.16.2` → `1.16.3`（`io.mango.*` 共 204 个坐标，含 `mango-docs-bundle`）
- `@mango/pmo`：`1.7.0` → `1.7.1`
- `@mango/cli`：`1.4.21` → `1.4.22`
- 未变化（保持 `1.16.2` 批次版本）：`@mango/admin` `2.0.15`、`@mango/rbac` `1.3.7`、`@mango/auth` `1.1.0`、`@mango/admin-shell` `2.0.6`、`@mango/common` `2.4.1` 等其余前端包

### Published Packages

- `io.mango.common:mango-common:1.16.3`、`io.mango.platform.*:*:1.16.3`、`io.mango.extension.*:*:1.16.3`、`io.mango.infra.*:*:1.16.3`（按 `mango-bom` 覆盖的 204 个坐标）
- `@mango/pmo@1.7.1`、`@mango/cli@1.4.22`
- 不发布：业务仓制品、`mango-app` 可执行包（仅随镜像构建）

### Business Impact

- 受影响：从 `1.1.4` 及更早版本建库并升级到 `1.16.1`/`1.16.2` 的部署（本批次修复其启动失败）；使用 Office→PDF 预览的部署（缺字体场景）；自建镜像的部署（需补字体族）。
- 不受影响：全新部署、已在 `1.16.1`+ 建库的部署、`1.16.0` → `1.16.3` 直连升级。
- API、菜单、权限码、租户边界无变化；无 schema 变化，无新增 Flyway 迁移。
- 运维要求：升级前备份；失败后还原快照再重试；升级窗口内不重新部署存量流程定义。

### Upgrade Estimate

- Audience: 平台运维、业务仓维护者
- Engineering Effort: 低（仅版本号与依赖升级；老库升级需一次启动验证）
- Execution Window: 建议业务低峰，单实例启动约 1-3 分钟
- Service Downtime: 有（滚动重启窗口）
- Rollback Effort: 低（回退到 `1.16.2` 制品；若已启动失败，必须还原升级前快照）
- Assumptions: Nexus 可访问；数据库账号具备 DDL/DML 权限；未手工修改过 `resource_registry`

### Verification

- `mango-resource-core`：`Tests run: 89, Failures: 0, Errors: 0`（含 `preservedResultAdoptsResourceWhenRegistryRowIsMissing`、`preservedResultToleratesConcurrentAdoption`、`preservedResultReportsBizKeyConflictWithOtherResourceId`），`checkstyle:check` 0 违规。
- `mango-infra-fileproc-core` 74 例、`mango-infra-fileproc-starter` 35 例、`mango-pmo/tests/migration-duplicates.test.mjs` 9 例全绿。
- 真实栈：老库形态（Registry 缺行 + 目标行已存在）首启不再抛 `PRESERVED`，`resource_change_log` 出现 `ADOPT` 行且目标数据未变。
- 消费端：`io.mango.platform.*:*:1.16.3` 在 Nexus `maven-public` 可解析；`@mango/pmo@1.7.1`、`@mango/cli@1.4.22` 在 `npm-hosted` 可解析。

### Rollback

- 回退制品：把依赖版本改回 `1.16.2`（Maven）即可，本批次无 schema 变化、无数据不可逆迁移。
- 若升级启动曾失败并已留下部分同步状态：必须先还原升级前数据库快照，再回退到 `1.16.2`，不要在原地重试或回退。
- `ADOPT` 记录无需清理：它只描述 Registry 补建，回退后旧版本不会因这些记录报错。

## v2026.12.02-maven-1.16.2-rbac-button-menu-release - Mango Maven 1.16.2 角色按钮权限、终端应用登录准入与文件预览批次 - 2026-12-02

Status: PUBLISHED_AND_VERIFIED - 204 个 Maven 坐标与 30 个 npm 包已发布，消费端解析验证通过；Tag `v2026.12.02-maven-1.16.2-rbac-button-menu-release` 与 GitHub Release 已创建（2026-12-02T03:07:45Z）
Plan digest: 8c2f034c92cde5e378740ea9d7894f8f14ad88f827a4e31c71ffa2b94539175a
Prepared candidate: ed18a2db8a96c030998cdb6acbe7249aab929a772c40fe398ca24e5b4d8a1657

本批次自 `v2026.11.24-maven-1.16.1-preview-and-role-bootstrap-release` 之后累积 30 个已合并 PR：后端 203 个 Maven 坐标统一到 `1.16.2`，前端 30 个 npm 包随批次发布，其中 `@mango/auth` 与 `@mango/pmo` 为 minor，其余为 patch。

### Pull Requests

- #1474 Added - 终端应用登录准入、删除登录域、跨应用令牌与客户自助注册，登录链路改成按终端应用鉴权。Packages: `mango-auth`, `mango-authorization`, `mango-identity`, `mango-access`, `mango-system`, `@mango/auth`, `@mango/admin-shell`, `@mango/admin-pages`, `@mango/common`, `@mango/http-client`, `@mango/rbac`, `@mango/system`, `@mango/link`, `@mango/link-page`, `@mango/ai`, `@mango/numgen`. Business Adaptation: 自定义登录入口要补 `appCode`；已删除的登录域配置不再生效，需在终端应用下重新配置；跨应用访问要显式授予令牌范围。
- #1494 Fixed - 角色「分配权限」保存不再清空按钮级菜单行，撤销父页面时才连带删除其按钮授权。Packages: `mango-authorization`, `@mango/rbac`. Business Adaptation: 升级前被清空的按钮行不会自动恢复，需按菜单声明回填一次；升级后保存页面授权不再丢行。
- #1492 Added - 新增 `mango-wrap-up` 收尾 Skill，把工作区结项流程固化为可执行技能。Packages: `@mango/pmo`. Business Adaptation: 无，业务仓不消费该 Skill。
- #1491 Changed - 账户类型字典收敛为两组并清理应用表死列，终端应用更名后的数据口径统一。Packages: `mango-auth`, `mango-authorization`, `mango-system`. Business Adaptation: 依赖旧账户类型字典值的业务配置需按两组重新映射。
- #1490 Changed - 菜单「逻辑应用」更名为「终端应用」，界面与资源声明同步。Packages: `mango-authorization`, `@mango/rbac`. Business Adaptation: 自行扩展过菜单文案的业务需同步改名，数据与权限码不变。
- #1476 Fixed - 全新库冷启动授予管理员全部启用菜单，避免首次登录菜单为空。Packages: `mango-authorization`. Business Adaptation: 无，仅影响全新初始化；已有租户数据不变。
- #1478 Added - 文件信息返回 `publicUrl` 短期下载地址。Packages: `mango-file`. Business Adaptation: 需要外链下载的业务改用 `publicUrl`，原鉴权下载地址继续可用。
- #1483 Fixed - 压缩包条目按解包目录读取，错误文案分级，`xlsx` 加载加超时。Packages: `mango-file-preview`. Business Adaptation: 无，客户端调用方式不变。
- #1484 Fixed - 压缩包越界条目降级为取不到内容，过滤器提前拒绝 `..` 路径。Packages: `mango-file-preview`. Business Adaptation: 无，属安全加固。
- #1481 Fixed - 模板不再覆盖 `office.plugin.enabled`，kk 与 fileproc 开关不再串用。Packages: `mango-file-preview`, `@mango/mango-cli`. Business Adaptation: 同时使用引擎与平台转换器的部署需分别配置两个开关。
- #1465 Fixed - Windows native 包改为 optional，停止向 Linux 部署传递约 92MB 依赖。Packages: `mango-file-preview`. Business Adaptation: Windows 预览部署需显式引入 native 包，Linux 无需处理。
- #1479 Fixed - `@mango/admin-shell` 请求头 `appCode` 取登录应用而不是模块运行码。Packages: `@mango/admin-shell`. Business Adaptation: 自定义模块运行码的微前端需确认请求头来源。
- #1475 Fixed - 登录用例补 `appCode` 并修正格式化，恢复 main 前端门禁。Packages: `@mango/rbac`, `@mango/mango-cli`. Business Adaptation: 无，仅测试与生成模板。
- #1458 Fixed - 分页入参兼容 `pageNum`/`pageSize` 别名。Packages: `mango-infra-persistence`. Business Adaptation: 存量前端无需改造，新旧字段名都可传。
- #1471 Added - 业务申请分页支持按发起部门筛选。Packages: `mango-workflow`. Business Adaptation: 需要按部门筛选的列表前端补传部门参数。
- #1480 Fixed - 修复 main 门禁：`notice-core` 构造器参数与 CLI 控制字符正则。Packages: `mango-notice`, `@mango/mango-cli`. Business Adaptation: 无。
- #1452 Added - `dev start` 打印实际监听地址并提示前端回环限制。Packages: `@mango/mango-cli`. Business Adaptation: 无，仅本地开发体验。
- #1454 Fixed - `dev start` 不再因依赖 app 端口被外部进程占用而整组失败。Packages: `@mango/mango-cli`. Business Adaptation: 无。
- #1456 Changed - 补 Maven 单模块离线构建的报错判读与正确命令。Packages: `mango-docs`（文档站）. Business Adaptation: 无。
- #1462 Changed - 明确 FileLength 2000 的豁免口径与拆分范式。Packages: `mango-docs`（文档站）. Business Adaptation: 无。
- #1463 Changed - 补 SVC-010 多参数服务方法与 MODEL-001/002 官方范式。Packages: `@mango/pmo`（规则集）. Business Adaptation: 业务仓同步规则后，多参数服务方法检查会更严格。
- #1467 Changed - 修正白名单配置键名并补探针实测对照。Packages: `mango-docs`（文档站）. Business Adaptation: 按新键名核对接入白名单配置。
- #1470 Changed - 任务状态词表按端点区分，补 1.15→1.16 的 `DONE`/`CANCELED` 迁移说明。Packages: `mango-workflow`, `mango-docs`. Business Adaptation: 从 1.15 升级的业务仓需按说明迁移历史任务状态值。
- #1472 Changed - 对齐 `dev start` 的 all-interfaces 文案与用例名。Packages: `@mango/mango-cli`. Business Adaptation: 无。
- #1482 Changed - `process-control` 链式调用按 prettier 重排。Packages: `@mango/mango-cli`. Business Adaptation: 无。
- #1485 Changed - 修复 CLI README 嵌套代码块导致的文档站构建失败。Packages: `@mango/mango-cli`. Business Adaptation: 无。
- #1486 Changed - CLI README 表格按 prettier 对齐。Packages: `@mango/mango-cli`. Business Adaptation: 无。
- #1487 Changed - 同步 `mango-file-preview-starter` 新增依赖后的 catalog 锁文件。Packages: `mango-catalog`. Business Adaptation: 无。
- #1488 Changed - `compile-catalog.mjs` 按 prettier 重排。Packages: `mango-catalog`. Business Adaptation: 无。
- #1489 Changed - `@mango/rbac` app 视图样式块补空行以满足 stylelint。Packages: `@mango/rbac`. Business Adaptation: 无。

### Fixed

#### #1494 角色分配权限保存不再清空按钮级菜单行

- Packages: `mango-authorization`, `@mango/rbac`
- Business Adaptation: 升级前丢失的按钮行需按菜单声明回填一次；升级后保存页面授权不再丢行。

修复内容：`RoleService.assignMenus` 原来按 `role_id` 删除该角色全部 `authorization_role_menu` 行，而可分配菜单接口只返回目录与页面（`menu_type` 1/2），界面上既看不到也勾不回按钮行，于是每次保存都会静默清空按钮授权、接口 403。现在保存只替换本次授权范围内的目录/页面行，父页面仍在授权范围内的 `menu_type=3` 行原样保留；父页面被撤销或提交空集合时才随之删除，不留孤儿授权。前端保存失败时也会弹出错误提示，而不再只写控制台。

#### #1474 终端应用登录准入与跨应用令牌

- Packages: `mango-auth`, `mango-authorization`, `mango-identity`, `mango-access`, `@mango/auth`, `@mango/admin-shell`
- Business Adaptation: 登录入口补 `appCode`；登录域配置改为终端应用维度；跨应用访问需显式授权。

修复内容：登录链路改为按终端应用（原「逻辑应用」）校验准入，删除独立登录域概念，新增跨应用令牌签发与客户自助注册；前端 `@mango/auth` 与 `@mango/admin-shell` 同步新的登录契约与请求头取值。

#### #1476 全新库冷启动授予管理员全部启用菜单

- Packages: `mango-authorization`
- Business Adaptation: 仅影响全新初始化。

修复内容：租户初始化时给管理员模板角色授予全部启用菜单，避免全新库首次登录菜单为空。

#### #1483 / #1484 文件预览压缩包与越界条目

- Packages: `mango-file-preview`
- Business Adaptation: 无，属行为纠正与安全加固。

修复内容：压缩包内条目改为按解包目录读取并对错误文案分级，`xlsx` 加载加入超时；越界条目降级为取不到内容，过滤器提前拒绝 `..` 路径。

#### #1481 / #1465 文件预览开关与依赖体积

- Packages: `mango-file-preview`, `@mango/mango-cli`
- Business Adaptation: 同时使用引擎与平台转换器的部署需分别配置两个开关；Windows 预览部署需显式引入 native 包。

修复内容：模板不再覆盖 `office.plugin.enabled`，kk 引擎与 fileproc 转换器开关互不影响；Windows native 依赖改为 optional，Linux 分发包体积减少约 92MB。

#### #1458 / #1480 / #1479 门禁与兼容修复

- Packages: `mango-infra-persistence`, `mango-notice`, `@mango/admin-shell`, `@mango/mango-cli`
- Business Adaptation: 无，仅恢复 main 门禁与兼容旧分页入参。

修复内容：分页入参兼容 `pageNum`/`pageSize` 别名；修复 `notice-core` 构造器参数与 CLI 控制字符正则；`@mango/admin-shell` 的 `appCode` 请求头改取登录应用。

### Added

#### #1478 文件信息返回 `publicUrl`

- Packages: `mango-file`
- Business Adaptation: 需要外链下载的业务改用 `publicUrl`。

新增短期有效的公开下载地址字段，原鉴权下载地址保持不变。

#### #1471 业务申请分页按发起部门筛选

- Packages: `mango-workflow`
- Business Adaptation: 需要该能力的列表前端补传部门参数。

#### #1452 `dev start` 打印实际监听地址

- Packages: `@mango/mango-cli`
- Business Adaptation: 无。

本地启动时打印真实监听地址，并对前端仅回环可用的限制给出提示。

#### #1492 `mango-wrap-up` 收尾 Skill

- Packages: `@mango/pmo`
- Business Adaptation: 无，业务仓不消费该 Skill。

把工作区结项流程（停服务、释放 worktree、删已合并分支、关 Issue、清理临时产物）固化为可执行技能。

### Changed

#### 规则与文档收敛

- Packages: `@mango/pmo`, `mango-docs`, `mango-catalog`
- Business Adaptation: 业务仓同步规则后，多参数服务方法检查更严格；按新键名核对接入白名单配置。

#1463 补 SVC-010 多参数服务方法与 MODEL-001/002 官方范式；#1462 明确 FileLength 2000 的豁免口径与拆分范式；#1467 修正白名单配置键名并补探针实测对照；#1456 补 Maven 单模块离线构建的报错判读与正确命令；#1470 任务状态词表按端点区分并补 1.15→1.16 的 `DONE`/`CANCELED` 迁移说明；#1472、#1482、#1485、#1486 为 CLI 文案与格式收敛；#1487、#1488 为 catalog 锁文件与编译脚本同步。

#### 账户类型与菜单命名

- Packages: `mango-auth`, `mango-authorization`, `mango-system`, `@mango/rbac`
- Business Adaptation: 依赖旧账户类型字典值的业务配置需按两组重新映射；自行扩展过菜单文案的业务需同步「逻辑应用」→「终端应用」。

#### 版本与制品

- Maven 版本 `1.16.1` → `1.16.2`；
- 前端 30 个 npm 包随批次发布，`@mango/auth`、`@mango/pmo` 为 minor，其余为 patch；
- 本批次无数据库结构变更，无迁移脚本。

### Versions

- Maven: `1.16.1` → `1.16.2`
- npm: `@mango/http-client@1.1.1`, `@mango/common@2.4.1`, `@mango/admin-extension@1.1.11`, `@mango/ai@1.2.11`, `@mango/auth@1.1.0`, `@mango/file@1.4.2`, `@mango/detail@1.1.17`, `@mango/grid-layout@1.0.37`, `@mango/grid-widgets@1.0.43`, `@mango/home@1.0.36`, `@mango/information@1.2.1`, `@mango/link-page@1.0.11`, `@mango/pmo@1.7.0`, `@mango/rbac@1.3.7`, `@mango/site-shell@2.0.9`, `@mango/system@1.1.9`, `@mango/admin-pages@1.3.7`, `@mango/calendar@1.0.64`, `@mango/cms@1.1.9`, `@mango/job@1.0.57`, `@mango/link@1.0.50`, `@mango/notice@1.0.70`, `@mango/numgen@1.0.65`, `@mango/payment@1.0.56`, `@mango/template@1.0.65`, `@mango/workflow@1.4.1`, `@mango/admin-shell@1.1.13`, `@mango/workflow-business-example@1.0.75`, `@mango/admin@2.0.15`, `@mango/cli@1.4.21`

### Published Packages

- Maven: 203 个坐标（`io.mango:*`，含 `mango-bom`、`mango-parent`、`mango-maven-plugin`、`mango-docs-bundle`）
- npm: `@mango/http-client@1.1.1`, `@mango/common@2.4.1`, `@mango/admin-extension@1.1.11`, `@mango/ai@1.2.11`, `@mango/auth@1.1.0`, `@mango/file@1.4.2`, `@mango/detail@1.1.17`, `@mango/grid-layout@1.0.37`, `@mango/grid-widgets@1.0.43`, `@mango/home@1.0.36`, `@mango/information@1.2.1`, `@mango/link-page@1.0.11`, `@mango/pmo@1.7.0`, `@mango/rbac@1.3.7`, `@mango/site-shell@2.0.9`, `@mango/system@1.1.9`, `@mango/admin-pages@1.3.7`, `@mango/calendar@1.0.64`, `@mango/cms@1.1.9`, `@mango/job@1.0.57`, `@mango/link@1.0.50`, `@mango/notice@1.0.70`, `@mango/numgen@1.0.65`, `@mango/payment@1.0.56`, `@mango/template@1.0.65`, `@mango/workflow@1.4.1`, `@mango/admin-shell@1.1.13`, `@mango/workflow-business-example@1.0.75`, `@mango/admin@2.0.15`, `@mango/cli@1.4.21`

### Business Impact

- 角色分配权限不再静默清空按钮授权；升级后接口 403 的根因消失。升级前已丢失的按钮行需要按菜单声明回填。
- 登录改为终端应用维度：自定义登录入口要补 `appCode`，独立登录域配置不再生效；跨应用访问需显式授权。
- 全新库首次登录即有管理员菜单，不再需要手工补授权。
- 文件预览在压缩包、`xlsx` 以及同时启用引擎与平台转换器的部署上行为更确定；Linux 分发包减少约 92MB。
- 分页旧入参 `pageNum`/`pageSize` 继续可用。

### Known Limitations

- 全新库冷启动时 Flyway 仍会输出 5 条无害 DDL 警告（`notice_channel_route_tag`、`notice_channel_config_route_tag` 重复建表，`payment_order` 两个重复索引，`cms_banner` 的 `DROP TABLE IF EXISTS` note）。根因是已发布的历史迁移文件不可修改（会触发 `Migration checksum mismatch`），仅日志噪音，不影响功能，随下一次迁移压缩窗口一并消除。
- 按钮级授权仍不可在界面直接授予：可分配菜单树只返回目录与页面，按钮权限由菜单声明与初始化写入。界面授予按钮需要同步改造前端回显，另行排期。

### Upgrade Estimate

- Audience: 使用 Mango 平台后端与 `@mango/admin` 后台的业务仓、以及自建镜像的部署方。
- Engineering Effort: 后端升级以父版本号为主线，预计 0.5 人日；涉及自定义登录入口或压缩包预览的仓追加 0.5 人日。
- Execution Window: 建议独立窗口执行，与前端 `@mango/admin` 2.0.15 同批升级。
- Service Downtime: 无数据库结构变更，滚动重启即可，预计单实例 2 分钟内。
- Rollback Effort: 回退父版本号与 npm 包版本即可，无需回滚数据；被清空的按钮行需重新回填。
- Assumptions: 业务仓通过 `mango-parent` 或 `mango-bom` 统一管理版本；未自行 fork 平台迁移脚本。

### Upgrade Notes

- 后端：`mango-parent` / `mango-bom` 从 `1.16.1` 升到 `1.16.2`，契约无破坏性变更（`RoleApi.assignMenus`、`/authorization/roles/menus` 入参出参不变）。
- 前端：`@mango/rbac`、`@mango/auth`、`@mango/admin@2.0.15` 等 30 个包同批升级；`@mango/auth` 为 minor，需按新登录契约补 `appCode`。
- 数据：本批次无 Flyway 脚本；升级前被清空的 `authorization_role_menu` 按钮行按菜单声明回填一次（父页面仍在授权内 → 补 `menu_type=3` 子行）。
- 配置：同时启用文件预览引擎与平台转换器的部署，分别确认 `office.plugin.enabled` 与 fileproc 转换开关；从 1.15 升级的 workflow 部署按文档迁移历史任务状态值。

### Verification

- 角色权限：保存页面授权后该角色既有 `menu_type=3` 行数量不变；撤销父页面时其按钮行随之删除；直接提交按钮 id 仍返回 403「无权分配该菜单权限」。
- 登录：自定义登录入口补 `appCode` 后登录成功；跨应用令牌按授予范围生效。
- 文件预览：压缩包内文件可预览，越界条目返回空内容而非报错；`xlsx` 走引擎页面渲染。
- 全新库：冷启动迁移全部 applied，管理员首次登录菜单非空；已知 5 条 DDL 警告保持不变。
- 制品：`catalog:check`、`release:plan:check`、`release:impact`、`release:check-notes` 全 PASS；Maven 203 坐标与 npm 30 包版本与计划一致。

### Rollback

- 后端回退 `mango-parent` / `mango-bom` 到 `1.16.1`，前端回退对应包版本，重启即可。
- 无数据库结构变更，无需回滚 schema；回填过的按钮行保持有效，回退后保存页面授权会再次清空按钮行，需暂停该操作或重新回填。
- 若登录改造引发准入问题，可临时在下游网关放行 `appCode` 校验，同时准备回退到 `1.16.1`。

## v2026.11.24-maven-1.16.1-preview-and-role-bootstrap-release - Mango Maven/docs 1.16.1 文件预览基地址、镜像字体与内建管理员角色补丁 - 2026-11-24

Status: PUBLISHED_AND_VERIFIED - Maven 与 npm 已发布、消费端校验通过、Tag 与 GitHub Release 已生成（2026-11-24T10:34:59Z）
Plan digest: 0078bbd48ceb33ce602aacaae0c3e8bdd15f1fc78b061d3766fb0a4b96d9749e

Mango Maven 1.16.1 补丁批次：文件预览基地址、镜像字体与内建管理员角色

本批次包含三个已合并的修复，全部位于 Maven 侧；npm 侧只有 `@mango/cli` 的版本矩阵跟随发布：

### Pull Requests

- #1444 Fixed - 文件预览引擎页面按转发头解析基地址，表格恢复引擎页面渲染。Packages: `mango-file-preview-engine`, `mango-file-preview-core`, `mango-file-preview-starter`. Business Adaptation: 反代或自定义域名部署需补 `X-Forwarded-Host` / `X-Forwarded-Proto` / `X-Forwarded-Prefix`，其余部署无改动。
- #1443 Fixed - 应用镜像中文字体映射改为强绑定，镜像内汉字不再依赖宿主。Packages: `mango-app`（Dockerfile 与字体校验脚本）。Business Adaptation: 自建镜像无需在宿主安装中文字体；依赖自定义字体文件名的业务需确认映射表覆盖。
- #1446 Fixed - 内建管理员角色改为正式资源声明，`SYNC_ONCE` 不再覆盖运行时配置。Packages: `mango-authorization-starter`, `mango-workflow-starter`. Business Adaptation: 业务仓库若用 Flyway 自种过 `ROLE_ADMIN`，建议删除该 DML；已存在角色不会被改写。

### Fixed

#### #1443 应用镜像中文字体映射改为强绑定

- Packages: `mango-app`（Dockerfile 与校验脚本，非 Java 制品）
- Business Adaptation: 自建镜像无需再在宿主安装中文字体；依赖自定义字体文件名的业务需要确认映射表是否覆盖。

修复内容：镜像内安装 Noto CJK / AR PL UKai / Liberation 等字体，新增 fontconfig 别名表把业务常用中文字体名（宋体、楷体、微软雅黑等）绑定到实际字体，并在构建期做覆盖校验，缺失即构建失败。

#### #1445 内建管理员角色改为正式资源声明

- Packages: `mango-authorization-starter`, `mango-workflow-starter`
- Business Adaptation: 业务仓库若在自己 Flyway 里种过 `ROLE_ADMIN`，建议删除该 DML——平台现在会在全新库自动创建该角色；已存在的角色不会按声明被改写。

修复内容：

- `ROLE_ADMIN` 从 demo 资源迁到 `resources/authorization-common-bootstrap.yml`，`demo-enabled=false` 的全新库也会创建；
- `workflow:definition:list = ALL` 的管理员数据范围从 workflow demo 迁到正式资源；
- `AuthRoleResourceHandler` 对 `SYNC_ONCE` 且已存在的角色返回 `PRESERVED`，不再改写名称、类型、状态、排序与备注，避免升级时静默改名或重新启用管理员角色。

### Changed

- Maven 版本 `1.16.0` → `1.16.1`；
- 本批次无前端源码改动，仅 `@mango/cli` 随批次发版；
- 无数据库结构变更，无迁移脚本。

### Versions

- Maven: `1.16.0` → `1.16.1`
- npm: `@mango/cli` `1.4.19` → `1.4.20`（版本矩阵跟随 Maven 批次），其余前端包不变

### Published Packages

- Maven: 203 个坐标（`io.mango:*`，含 `mango-bom`、`mango-parent`、`mango-maven-plugin`、`mango-docs-bundle`）
- npm: `@mango/cli@1.4.20`

### Business Impact

- 反向代理/自定义域名部署的文件预览从「静态资源 404、zip 空白」恢复；不配置转发头的部署行为不变。
- `xlsx`/`csv` 从「转 PDF 预览」回到「引擎页面表格预览」。
- 全新库自动具备平台管理员角色；存量库角色名称与启停状态不再被资源同步改写。
- 业务仓库无需改动代码即可获得上述修复；仅反代部署需补转发头，种过 `ROLE_ADMIN` 的仓库建议删掉自种 DML。

### Upgrade Estimate

- Audience: 使用文件预览（尤其经反向代理或自定义域名部署）与工作流/授权能力的业务仓库
- Engineering Effort: 反代部署需补三个转发头；其它仓库无改动
- Execution Window: 任意时间，无停机要求
- Service Downtime: 无
- Rollback Effort: 回退到 `1.16.0` 即可，无数据变更需要回滚
- Assumptions: 无结构变更、无配置默认值变更、无接口契约变更

### Upgrade Notes

1. 反向代理部署（nginx 等）：在转发到后端时补 `X-Forwarded-Host`、`X-Forwarded-Proto`，剥掉 `/api` 前缀时补 `X-Forwarded-Prefix: /api`。
2. 若业务仓库用 Flyway 自行种过 `ROLE_ADMIN` / `authorization_role_data_scope`，建议删除该 DML；平台资源会在全新库创建，存量库已存在的数据不会被覆盖。
3. 无需修改任何前端依赖版本。

### Verification

- 全新库 `mango_dev_1445` 冷启动（demo 默认关闭）：`ROLE_ADMIN` 存在（`status=1`、`sort=1`），`workflow:definition:list = ALL` 存在，`resource_registry` 两条声明 `SYNC_ONCE/ACTIVE`，演示数据未加载；
- 授权 starter 与 workflow starter 用例全绿（含新增 `SYNC_ONCE` 保留用例）；
- 文件预览：直连、vite 代理、nginx + 自定义域名（自签证书）三种入口实测 zip 目录树、xlsx 表格页、png 子资源均 200；
- 镜像：构建期 193 条字体校验通过，容器内 `fc-list :lang=zh` = 84，字体名映射命中。

### Rollback

- 回退 Maven 版本到 `1.16.0`；无数据库变更、无数据迁移，无需数据处理。
- 若只想回退预览行为，可继续使用 `1.16.0` 的 `mango-file-preview-*` 坐标，其余模块保持 `1.16.1` 不受影响。

### Audit History

- `#1443` 应用镜像字体强绑定（`001cbf773`）
- `#1444` 引擎页面基地址与表格渲染（`c36d6d805`）
- `#1446` 内建管理员角色与 `SYNC_ONCE` 保留（`4faf408f4`）
- `#1442` Maven 1.16.0 收尾

## v2026.11.23-maven-1.16.0-workflow-task-status-release - Mango Maven/docs 1.16.0 工作流任务状态与数据范围批次 - 2026-11-23

Status: PUBLISHED_AND_VERIFIED - 203 个 Maven 坐标与 29 个 npm 包已发布，消费端解析验证通过；Tag `v2026.11.23-maven-1.16.0-workflow-task-status-release` 与 GitHub Release 已创建。

Plan digest: `4e054c3bcc81a9f0f9cfb7013a87012593299e0ce6cfece9d8890509ea4cac3b`

### Pull Requests

- PR #1440 Added 任务分页状态细分与数据范围部门档：`statuses` 同时接受三个分组值（未办 / 已办 / 已取消，枚举值见 `WorkflowTaskQueryStatus`）与五个细状态值（已通过 / 已驳回 / 已退回 / 已撤回 / 已终止），多值取并集；`DONE` 现在包含本人驳回或退回后被删除的任务；部门档改由平台数据范围配置（资源码 `workflow:task:list`）按登录人下发。 Packages: `@mango/workflow@1.4.0`, Maven `io.mango.platform.workflow:*:1.16.0`. Business Adaptation: 传 `scope=ORG` 或用 `deptIds` 的调用改为在角色上配置数据范围；`statuses=[DONE]` 返回行数会变多（含本人驳回/退回）。
- PR #1435 Fixed 文件预览入口路径可配置：新增 `mango.file-preview.entry-path`，默认值保持 `/api/file-preview/files/preview-entry`，反代剥离 `/api` 的部署可改为 `/file-preview/files/preview-entry`。 Packages: Maven `io.mango.platform.file.preview:*:1.16.0`. Business Adaptation: 默认配置无需改动。
- PR #1436 Fixed 全新库结构校验噪音与迁移重复建表检查：豁免 22 张 notice 表审计列与 `mango_bootstrap*` / `mango_runtime*` 表，`workflow_process_participant.id` 去掉 AUTO_INCREMENT，新增 `check-migration-duplicates.mjs` 门禁。 Packages: `@mango/pmo@1.6.4`, Maven `io.mango.platform.workflow:*`, `io.mango.infra:*:1.16.0`. Business Adaptation: 全新库首启不再产生 71 条结构校验警告；已部署库无需改动。

### Added

- 任务分页支持按「谁办了、怎么结束的」精确筛选：`statuses=[REJECTED]` 只要驳回、`[RETURNED]` 只要退回、`[WITHDRAWN]` 只要撤回、`[TERMINATED]` 只要流程终止或被他人驳回牵连作废，任意组合取并集。
- 任务分页支持「本部门」档：角色在数据范围里配置「本组织」后，列表按**处理人**所属组织收敛（上级部门已由平台递归展开），前端与业务不再传部门参数。
- 活动时间轴接口 `POST /workflow/tasks/activity-timeline-by-business-key`（`@mango/workflow@1.4.0` 同批发布）。
- 信息表单选择字段可绑定平台字典作为选项数据源（`optionSource: {type: "DICT", dictType}`），提交时只对声明字典的字段按启用项校验。
- 新增 PMO 门禁：`check-admin-aggregate`（装配点可达性）与 `check-migration-duplicates`（同模块重复建表）。

### Fixed

- 已办列表不再丢失本人驳回 / 退回的记录（此前被计入「已取消」）。
- 全新库启动时的 71 条结构校验警告归零：notice 模块 22 张表与 `mango_bootstrap*` / `mango_runtime*` 表不再按平台审计列强制校验，`workflow_process_participant.id` 改用雪花主键。
- 文件预览入口不再硬编码 `/api` 前缀，直连后端的部署与脚本可直接使用。
- `Mango Architecture Debt Inventory` 定时任务不再因 `invalid --base-ref` 报错（`HEAD^` 形式的 base-ref） 长期失败。
- `dev start backend` 在干净环境与本地仓库缓存异常时能解析 reactor 父 POM 链。
- CLI 生成的工程质量配置与 `mango-maven-plugin` ruleset 保持一致；workspace 状态探测不再依赖宿主 `mysql` 客户端。

### Changed

- **`statuses=[DONE]` 的返回行数会变大**：本人驳回或退回、随后流程实例被删除的任务从「已取消」移入「已办」；被他人驳回牵连作废的任务仍在「已取消」组。
- **`scope=ORG` 与 `deptIds` 下线**：`scope=ORG` 直接报错（`TASK_QUERY_INVALID`，文案提示改用数据范围配置），`deptIds` 非空同样报错；部门档改由数据范围下发，未配置时行为与 `1.15.0` 完全一致。
- 数据范围配成「全部」但用户缺少 `workflow:task:all` 时，降级为本人范围并记 WARN；`scope=ALL` 且无该权限仍返回 403。
- `TENANT` / `CUSTOM` 数据范围模式在任务列表降级为本人范围并记 WARN（`DataScopeApplier` 原实现对二者抛 `Unsupported`）。
- 数据权限 Grant 默认关闭并登记为半成品（`mango.data-grant.enabled=false`），未完成项见 issue #1420。
- 信息表单静态 `options` 只用于渲染建议项，不参与提交值域校验；只有 `optionSource: DICT` 的字段按字典校验值域。

### Versions

- Maven: `1.15.0` → `1.16.0`（203 个非应用坐标，含 `mango-docs-bundle`）。
- `@mango/workflow`: `1.3.2` → `1.4.0`（minor）。
- `@mango/information`: `1.1.0` → `1.2.0`（minor）。
- `@mango/http-client`: `1.0.0` → `1.1.0`（minor）。
- `@mango/common`: `2.3.5` → `2.4.0`（minor）。
- `@mango/cms`: `1.1.7` → `1.1.8`，`@mango/pmo`: `1.6.3` → `1.6.4`，`@mango/cli`: `1.4.18` → `1.4.19`（patch）。
- 兼容位不变：`@mango/pmo` 之外的 24 个包仅因依赖闭包递增 patch，契约面无变化。

### Published Packages

按发布拓扑顺序（共 29 个 npm 包）：

1. `@mango/http-client@1.1.0`
2. `@mango/common@2.4.0`
3. `@mango/admin-extension@1.1.10`
4. `@mango/ai@1.2.10`
5. `@mango/auth@1.0.47`
6. `@mango/file@1.4.1`
7. `@mango/detail@1.1.16`
8. `@mango/grid-layout@1.0.36`
9. `@mango/grid-widgets@1.0.42`
10. `@mango/home@1.0.35`
11. `@mango/information@1.2.0`
12. `@mango/pmo@1.6.4`
13. `@mango/rbac@1.3.6`
14. `@mango/site-shell@2.0.8`
15. `@mango/system@1.1.8`
16. `@mango/admin-pages@1.3.6`
17. `@mango/calendar@1.0.63`
18. `@mango/cms@1.1.8`
19. `@mango/job@1.0.56`
20. `@mango/link@1.0.49`
21. `@mango/notice@1.0.69`
22. `@mango/numgen@1.0.64`
23. `@mango/payment@1.0.55`
24. `@mango/template@1.0.64`
25. `@mango/workflow@1.4.0`
26. `@mango/admin-shell@1.1.12`
27. `@mango/workflow-business-example@1.0.74`
28. `@mango/admin@2.0.14`
29. `@mango/cli@1.4.19`

Maven 侧按 plan 拓扑发布 203 个坐标，`mango-file-preview-support` 与 `mango-file-preview-starter-remote` 沿用 `1.15.0` 引入后的坐标位次。

### Business Impact

- 受影响的调用方：调用 `POST /workflow/tasks/page-by-business-key` 且传 `scope=ORG` 或 `deptIds` 的一方（会收到 `TASK_QUERY_INVALID`）；依赖「已取消」筛选区分驳回/退回的一方（`DONE` 行数变大）。
- 数据库：本批次只有 `workflow_process_participant.id` 去 AUTO_INCREMENT 一条 DDL（`V8`），无数据回填、无新增列，已在全新库与 1.15.0 库验证。
- 权限：未新增权限码；`workflow:task:all` 语义不变；新增数据范围资源码 `workflow:task:list`，未配置时行为与 `1.15.0` 一致。
- 配置：新增 `mango.file-preview.entry-path`（默认保持旧值），`mango.data-grant.*` 默认关闭。
- 前端：`@mango/http-client` / `@mango/common` / `@mango/information` / `@mango/workflow` 为 minor，业务仓升级后需按 Changeset 说明检查 `getUserId` 注入与状态筛选联动。

### Upgrade Estimate

- Audience: 使用 Mango 工作流任务列表、文件预览或信息表单的业务仓。
- Engineering Effort: 低（0.5 人日以内）：升级依赖 + 若仍传 `scope=ORG`/`deptIds` 则改配置。
- Execution Window: 业务低峰期滚动升级，无强制停机窗口。
- Service Downtime: 无（`V8` 为元数据变更，秒级）。
- Rollback Effort: 低：回退到 `1.15.0` 坐标即可；`V8` 变更对旧版本向后兼容。
- Assumptions: 业务仓未在任务列表上依赖「已取消」区分驳回/退回；若依赖，升级后需改用细状态。

### Upgrade Notes

1. 依赖升级：聚合消费方把 `mango.version` 升到 `1.16.0`；直接消费模块的把对应 starter 版本升到 `1.16.0`。
2. 部门档迁移：删掉请求里的 `deptIds`，把 `scope` 从 `ORG` 改为 `SELF`/`ALL`，并在角色数据范围里为目标资源码 `workflow:task:list` 配置「本组织」或「本组织及下级」。
3. 已办口径：`statuses=[DONE]` 现在含本人驳回/退回；若业务要单独展示驳回，用 `[REJECTED]`、`[RETURNED]`。
4. 文件预览：反代剥离 `/api` 的部署把 `mango.file-preview.entry-path` 设为 `/file-preview/files/preview-entry`；默认无需改动。
5. 前端：`createMangoHttpClient` 可传 `getUserId` 以启用 Grant 自动接力；Grant 默认关闭，未启用时无行为变化。

### Verification

```bash
curl -s http://127.0.0.1:18001/actuator/health
TOKEN=$(curl -s -X POST http://127.0.0.1:18001/auth/login -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"admin123","tenantCode":"default"}' | jq -r .data.accessToken)
curl -s -X POST http://127.0.0.1:18001/workflow/tasks/page-by-business-key \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"businessType":"BAOHAN_RC_PROJECT_REVIEW","statuses":["REJECTED"],"page":1,"size":10}'
```

预期：服务健康检查返回 `UP`；`statuses=[REJECTED]` 只返回本人驳回的任务，`total` 与 `records.length` 一致；`statuses=[DONE,CANCELED]` 的并集与不传 `statuses` 的 `total` 相同。

### Rollback

回退消费方到 `1.15.0` 坐标：Maven 侧改回 `1.15.0`，npm 侧改回上一批次版本（`@mango/workflow@1.3.2`、`@mango/cli@1.4.18` 等）。`V8` 只去掉 AUTO_INCREMENT，旧版本写入不受影响，无需回滚 DDL。已发布坐标不可覆盖，恢复只能走 `mango release` 的不可变制品恢复流程。

### Audit History

- PR #1435 / #1436 / #1440 为本批次内容来源；`#1431`（#1073 选项校验 + Grant 默认关闭）、`#1423`–`#1430`（CI 与门禁修复）、`#1421`（CMS Grant 接入在 `1.15.0` 之后合入，随本批 npm 发布）均已在 main 上。
- issue #1438 记录的 5 条 DDL 日志噪音（notice 重复建表、`payment_order` 重复索引、`cms_banner` DROP IF EXISTS note）属历史迁移，改动会破坏已部署库的 Flyway checksum，留待迁移压缩窗口处理，本批次不包含。

## v2026.11.21-maven-1.15.0-preview-fileid-release - Mango Maven/docs 1.15.0 文件预览契约与质量门禁批次 - 2026-11-21

Status: PUBLISHED_AND_VERIFIED - 批次已发布并通过消费端验证。发布 tag `v2026.11.21-maven-1.15.0-preview-fileid-release`（`e6b5758e6`，squash 合入 `5a4fdfda7`），GitHub Release 已生成；203 个 Maven 坐标与 27 个 npm 包均已发布并回读校验，发布基线已推进到本批次。

Plan digest: `e38b9c6f30802e37f13bffc327bfaa0aa98cdf1c2f626628865835b0ece0f2e4`

### Pull Requests

- Changed: [PR #1333](https://github.com/HardyDou/mango/pull/1333) `fileId` 主路径打通：内嵌引擎按票据在进程内直取源文件，不再绕公网域名回源。Packages: `mango-file-preview-core` / `-engine` / `-starter`、`@mango/file`。Business Adaptation: 业务仍只透传 `fileId`，无需改造。
- Fixed: [PR #1337](https://github.com/HardyDou/mango/pull/1337) 把「格式不支持预览」从「转换失败」里拆出，`renderMode` 输出 `NOT_SUPPORTED`。Packages: `mango-file-preview-core` / `-api`。Business Adaptation: 前端可直接给出下载提示，不必再按失败重试。
- Changed: [PR #1338](https://github.com/HardyDou/mango/pull/1338) 默认转换引擎改为 Aspose，LibreOffice 退为兜底；新增字体目录、字体自检非致命开关与启动自检日志。Packages: `mango-infra-fileproc-core` / `-starter`。Business Adaptation: 需回归一次 PDF 转换版式；部署过 `aspose-*-enabled=false` 的环境需删除该变量。
- Fixed: [PR #1359](https://github.com/HardyDou/mango/pull/1359)、[PR #1364](https://github.com/HardyDou/mango/pull/1364) `fileId` 取源请求不再被信任站点/目录过滤器拦截（返回 403 `notTrustHost`）。Packages: `mango-file-preview-engine`。Business Adaptation: 修复前内嵌部署 `fileId` 预览直接 403。
- Fixed: [PR #1366](https://github.com/HardyDou/mango/pull/1366) 信任门按通道分工：`url` 仍判 host/目录，`fileId` 改为校验票据有效性，票据无效在门口即 403。Packages: `mango-file-preview-engine`、`mango-file-preview-core`。Business Adaptation: 票据过期/伪造现在在引擎门口 403，不再回落到 180002；前端只需按 404/403 展示「预览已失效，请重新打开」。
- Added: [PR #1367](https://github.com/HardyDou/mango/pull/1367) 新增 `mango-file-preview-support` 与 `mango-file-preview-starter-remote`，独立部署的引擎可通过 Feign 回源应用取 `fileId` 字节。Packages: `mango-file-preview-support`、`mango-file-preview-starter-remote`、`mango-file-preview-core`。Business Adaptation: 仅独立部署需要装 `mango-file-preview-starter-remote`；内嵌部署无需任何改动。
- Changed: [PR #1368](https://github.com/HardyDou/mango/pull/1368)、[PR #1383](https://github.com/HardyDou/mango/pull/1383) 前端预览契约收敛到 `fileId` + `renderMode`：删除地址嗅探与 `previewUrl` 拼接，地址类 props 标记弃用并输出提示，下一个 major 移除。Packages: `@mango/file` 及 15 个依赖包。Business Adaptation: 业务把 `:preview-url` 换成 `:file-id` 即完成迁移；继续用地址类 props 仍可用，但控制台会提示，下一个 major 移除。
- Fixed: [PR #1371](https://github.com/HardyDou/mango/pull/1371)、[PR #1379](https://github.com/HardyDou/mango/pull/1379) 页面内子资源统一收敛到 `/preview-file/**` 前缀（图片/音视频不再把票据当图片地址）；`fileId` 通道下 `xlsx`/`csv` 由平台转 PDF 后用 PDF.js 展示，`renderMode` 统一为 `CONVERTING`。Packages: `mango-file-preview-core`、`mango-file-preview-engine`。Business Adaptation: 业务仍只透传 `fileId`；若自建了直连 `/preview-file/**` 的地址需按新前缀调整（已由组件托管，正常无需改动）。
- Fixed: [PR #1381](https://github.com/HardyDou/mango/pull/1381)、[PR #1382](https://github.com/HardyDou/mango/pull/1382) 独立部署新增 `mango.file-preview.engine-public-base-url`，配置后预览跳转指向引擎 origin 并剥离应用网关 `/api` 前缀。Packages: `mango-file-preview-core`、`mango-file-preview-starter`。Business Adaptation: 独立部署必须配置该 key（纯 origin），否则预览跳转会带 `/api` 导致 404。
- Fixed: [PR #1341](https://github.com/HardyDou/mango/pull/1341)、[PR #1342](https://github.com/HardyDou/mango/pull/1342)、[PR #1343](https://github.com/HardyDou/mango/pull/1343)、[PR #1347](https://github.com/HardyDou/mango/pull/1347) checkstyle 复杂度指纹不再嵌入配置阈值；补齐基线形式迁移路径与 `mango-tools` 门禁参数文档。Packages: `mango-maven-plugin`、`@mango/pmo`（仅仓库内基线与文档，`@mango/pmo` 不随本批次发布）。Business Adaptation: 业务仓升级后首次跑门禁会把已记录的复杂度条目报成新增，按 `mango-pmo/baselines/mango-check/README.md` 的 Form Migration 覆盖基线并回读 diff。
- Changed: [PR #1354](https://github.com/HardyDou/mango/pull/1354) 移除 11 条零缺陷收益的格式类 checkstyle 规则，仓库基线由 15,067 条收敛到 2,948 条。Packages: `mango-maven-plugin`。Business Adaptation: 业务仓自建基线会少掉这些格式类条目，无需额外动作。
- Changed: [PR #1345](https://github.com/HardyDou/mango/pull/1345)、[PR #1352](https://github.com/HardyDou/mango/pull/1352) README 结构审计按改动范围触发（不再被 `M08` 声明静默跳过）；治理类 PR 按路径决定是否执行全量架构清点。Packages: 无（仓库内 CI 与 PMO 工具，不发布）。Business Adaptation: 无。
- Fixed: [PR #1365](https://github.com/HardyDou/mango/pull/1365) `baseline-generate` 扫描排除 `src/test`、`src/it` 等测试夹具目录，`MANGO-BASELINE-009` 报错给出物理路径。Packages: `mango-maven-plugin`。Business Adaptation: 业务仓生成基线不再误报 009；若历史上用 `searchDirectory` 指向测试目录需修正。
- Fixed: [PR #1360](https://github.com/HardyDou/mango/pull/1360) 文档化外部升级目录的生效前提（bootstrap 代次与释放标识）。Packages: `mango-infra-persistence`。Business Adaptation: 纯文档；需要跑外部升级目录的部署请按新文档设置释放标识。
- Added: [PR #1348](https://github.com/HardyDou/mango/pull/1348)、[PR #1350](https://github.com/HardyDou/mango/pull/1350)、[PR #1384](https://github.com/HardyDou/mango/pull/1384) 为 `@mango/admin-shell`、`@mango/common` 补齐可执行组件测试与契约证据，`@mango/ai` 增加包级 vitest 配置。Packages: `@mango/admin-shell`、`@mango/common`、`@mango/ai`。Business Adaptation: 仅测试与契约证据，业务无感。
- Fixed: [PR #1331](https://github.com/HardyDou/mango/pull/1331)–[PR #1336](https://github.com/HardyDou/mango/pull/1336)、[PR #1340](https://github.com/HardyDou/mango/pull/1340) 探针路径白名单语义、白名单覆盖行为与门禁参数默认值的文档修正。Packages: `mango-access-core`、`mango-access-web-starter`、`mango-auth-starter`、`mango-tools`。Business Adaptation: 纯文档，无行为变化；独立部署请按新文档核对探针白名单。
- Fixed: [PR #1372](https://github.com/HardyDou/mango/pull/1372)–[PR #1378](https://github.com/HardyDou/mango/pull/1378) 前端质量门禁 ratchet 回归（stylelint 弃用关键字、eslint 新增诊断、prettier 与 TS2322）。Packages: `@mango/file`、`@mango/admin-shell`、`@mango/ai`。Business Adaptation: 仅仓库内质量门禁，业务无感。
- Fixed: [PR #1387](https://github.com/HardyDou/mango/pull/1387) 压缩包解包目录移出静态映射根（默认 `file-dir` 同级 `_extracted`，新增 `decompress.dir` / `KK_DECOMPRESS_DIR`），包内条目统一走受控端点 `GET /compressed-file`；`/preview-file/{解包键}/{条目}` 与 `/{解包键}/{条目}` 不再可匿名读取（issue #1386）。Packages: `mango-file-preview-engine`、`mango-file-preview-starter`。Business Adaptation: 业务无感；历史解包目录不迁移，重新打开压缩包即按新根重建；独立部署若自定义了 `file.dir`，解包目录默认为其同级 `_extracted`，需要时可显式配置 `decompress.dir`。

### Added

- 独立部署：`mango-file-preview-starter-remote`（引擎侧装机）+ `mango.file-preview.remote.enabled` / `remote.base-url`，引擎可直接回源应用取 `fileId` 字节。
- 独立部署：`mango.file-preview.engine-public-base-url`，浏览器跳转直指引擎 origin；配置后平台自动剥离应用网关 `/api` 前缀。
- `FilePreviewRenderMode`（`PDF`/`IMAGE`/`VIDEO`/`AUDIO`/`CONVERTING`/`PAGE`/`NOT_SUPPORTED`）与 `FilePreviewLinkVO.renderMode`，前端按它分派渲染。
- `mango.fileproc.aspose.fonts-folders` 与 `mango.fileproc.aspose.font-check-fatal`（默认 `false`：字体缺失只告警，授权不可用仍启动失败）。

### Fixed

- 内嵌部署 `fileId` 预览 403（信任过滤器不看票据）。
- 图片/音视频预览把取源票据当资源地址，页内 401/404。
- `fileId` 通道下 `xlsx`/`csv` 转换任务被枚举判定短路，导致「任务成功但无产物、页面回落引擎表格页」。
- 独立部署预览跳转带 `/api` 前缀导致 404。
- `baseline-generate` 误把测试夹具当迁移源，触发 `MANGO-BASELINE-009`。
- checkstyle 复杂度指纹嵌入阈值，调整阈值即让存量基线条目变成「假新增」。
- 压缩包解包内容可被匿名读取（解包目录落在 `file-dir` 内且被 `/preview-file/**` 映射），现已移出映射根并改为受控端点读取。

### Changed

- 默认转换引擎换成 Aspose（LibreOffice 兜底）。这是业务可见的行为变更。
- 废弃格式类 checkstyle 规则 11 条；仓库基线 15,067 → 2,948。
- 前端预览地址类 props（`preview`、`previewUrl`、`documentPreviewUrl`、`directPreviewUrl`、`previewProviderUrl`、`previewExternalExtensions`）标记弃用，下一个 major 移除。
- `url` 通道保留但不推荐；`fileId` 为推荐路径。

### Versions

- Maven：`1.14.2` → `1.15.0`（`mango-backend` 版本锁）
- `@mango/file`：`1.3.1` → `1.4.0`（minor）
- `@mango/common`：`2.3.4` → `2.3.5`、`@mango/ai`：`1.2.8` → `1.2.9`
- `@mango/cli`：`1.4.17` → `1.4.18`
- `@mango/pmo`：保持 `1.6.3`（本批次仅改基线、测试与仓库内脚本，不发布）

### Published Packages

- Maven：203 个坐标，含新增 `io.mango.platform.file.preview:mango-file-preview-support:1.15.0`、`io.mango.platform.file.preview:mango-file-preview-starter-remote:1.15.0`，以及 `io.mango:mango-docs-bundle:1.15.0`。
- npm 闭包 27 个包：

- `@mango/admin@2.0.13`
- `@mango/admin-extension@1.1.9`
- `@mango/admin-pages@1.3.5`
- `@mango/admin-shell@1.1.11`
- `@mango/ai@1.2.9`
- `@mango/auth@1.0.46`
- `@mango/calendar@1.0.62`
- `@mango/cli@1.4.18`
- `@mango/cms@1.1.7`
- `@mango/common@2.3.5`
- `@mango/detail@1.1.15`
- `@mango/file@1.4.0`
- `@mango/grid-layout@1.0.35`
- `@mango/grid-widgets@1.0.41`
- `@mango/home@1.0.34`
- `@mango/information@1.1.9`
- `@mango/job@1.0.55`
- `@mango/link@1.0.48`
- `@mango/notice@1.0.68`
- `@mango/numgen@1.0.63`
- `@mango/payment@1.0.54`
- `@mango/rbac@1.3.5`
- `@mango/site-shell@2.0.7`
- `@mango/system@1.1.7`
- `@mango/template@1.0.63`
- `@mango/workflow@1.3.2`
- `@mango/workflow-business-example@1.0.73`

### Business Impact

- 必须升级吗：**不必须**。`fileId` 预览、`renderMode`、Aspose 默认引擎都是平台侧改善；需要「独立引擎远程直取」或「`renderMode` 契约」的业务才需要升级。
- 升级后行为变化：默认 Office 转换引擎由 LibreOffice 改为 Aspose，转换版式需业务侧回归一次；曾设置 `aspose-*-enabled=false` 的环境需删除该变量，否则仍走 LibreOffice。
- 前端：地址类 props 进入弃用周期，业务只需传 `fileId`；继续使用地址 props 仍可用，但会在控制台提示。
- 数据与迁移：本批次无 DDL、无数据迁移。

### Upgrade Estimate

- Audience: 使用文件预览（含独立引擎部署）的业务应用
- Engineering Effort: 0.5-1 人日（改配置 + 回归一次 PDF 转换）
- Execution Window: 常规变更窗口
- Service Downtime: 无（滚动重启）
- Rollback Effort: 低（回滚版本号即可，`fileId`/`url` 两通道同时在位）
- Assumptions: 业务已按 `fileId` 调用预览；独立部署按本文档补齐引擎侧配置

### Upgrade Notes

1. 引擎落盘目录用引擎侧配置 `file.dir`（或环境变量 `KK_FILE_DIR`）指定，Mango 侧没有 `mango.file-preview.file-dir` 这类属性；请写成绝对路径，默认值随启动工作目录漂移，换目录重启会让 `/preview-file/**` 404。
2. `mango.file-preview.engine-public-base-url` 只填纯 origin（可带部署上下文，如 `https://engine.example.com/engine`），不要填 `/api`、不要填 `engine-path`；平台会自动剥离网关前缀。引擎侧不需要这个 key。
3. `MANGO_CRYPTO_SM4_SECRET_KEY` 必须是 32 位十六进制（16 字节），否则启动报 `SM4 secretKey 必须是 16 字节（128 位）`。
4. checkstyle 基线形式迁移：升级后首次跑 `no-new-violations` 会把**已记录的**复杂度条目报成新增（≤20 条，全部 `CyclomaticComplexityCheck`）。按 `mango-pmo/baselines/mango-check/README.md` 的 Fingerprint Form Migration 覆盖基线，并**回读 diff 确认只有复杂度指纹变化**（覆盖是整文件替换，其它规则条目必须原样保留）。这是形式迁移，不豁免任何新问题；不迁移也不会变红（`changedOnly=true` 时潜伏）。
5. Aspose 出图依赖 ImageMagick `convert`：容器镜像需保留该命令，否则 PDF 转图片失败。
6. `officePreviewType=html` 且 `officeTypeWeb=web` 的部署，`fileId` 通道下表格不走在线表格页（已改为平台转 PDF）。
7. 压缩包解包目录默认落在 `file.dir` 的**同级** `_extracted/`（新增 `decompress.dir` / `KK_DECOMPRESS_DIR` 可覆盖）。若 `file.dir` 指向挂载卷的根目录，同级 `_extracted` 会落到卷外的容器可写层：容器重建后解包缓存丢失（重新打开压缩包即重建，不影响功能），根文件系统只读时直接失败。规避方式：把卷挂到父目录（卷大便 `/data/preview`、`KK_FILE_DIR=/data/preview/file`），或显式设 `decompress.dir=/data/preview/_extracted`。
8. 回滚：旧版本进程会把解包内容重新写回 `file.dir` 下，新的 `_extracted/` 变成孤儿目录可直接删除；本批次无数据库变更、无迁移动作。

### Known Limitations

- `TRUST_HOST` 通道（`url` 参数）仍要求来源域名在 `trust.host` 内，且 `url` 通道只建议作为兼容兜底；主推 `fileId` 通道。

### Verification

- 单测：`mango-file-preview-{api,core,engine,starter,support,starter-remote}` 合计 184 条全绿；`mango-infra-fileproc` 与 `mango-file` 相关模块全绿。
- 端到端（内嵌拓扑）：docx/pptx/xlsx → `CONVERTING` + `preview-artifact` 200 PDF；pdf 200；png `image/png`；mp4 `video/mp4` + Range 206；zip 目录与包内条目页 200。
- 端到端（独立拓扑）：png/mp4/zip 302 跳转 `{engine-origin}/onlinePreview?fileId=…`（无 `/api`）→ 200，子资源 `/preview-file/**` 取到真实字节；docx/pptx/xlsx/pdf 仍由应用出页。
- 安全边界：伪造/空 `fileId` → 403 `notTrustHost`；根级同名路径与路径穿越 → 401。

### Rollback

- 回滚 `mango-backend` 版本锁与前端包版本即可；无数据库变更需要回滚。
- `fileId` 与 `url` 两条通道同时在位，回滚后旧版本仍按 `url` 通道工作。

### Audit History

- 本批次 37 个提交，见 `v2026.11.19-maven-1.14.2-disabled-module-resources-release..1.15.0`。
- 未纳入本批次：#1319（字典批量接口，已单独评估）、#1346（workflow 流程定义主键确定性，需 Flowable 设计）、#1361 相关的远程票据探测（已明确不做）。
- 相关 issue：#1314 #1315 #1316 #1355 #1356 #1357 #1361 #1362 #1363 #1369 #1380（均已关闭）。

## Unreleased - 预览取源 fileId 不再被信任站点过滤拦截

### Added（Issue #1380）

- `mango.file-preview.engine-public-base-url`：浏览器访问预览引擎的地址。配置后预览跳转地址（302 的 `Location`）带引擎 origin，独立部署不再要求应用与引擎同源。

### Changed（Issue #1380）

- 独立部署（应用与引擎分进程）下，`IMAGE`/`VIDEO`/`AUDIO`/`PAGE` 的预览跳转指向引擎 origin；`NATIVE_PDF`/`PDF_CONVERTING` 仍由应用出页（`preview-artifact`），引擎不参与 PDF 与转换产物。

### Fixed（预览基地址与表格页面）

- 引擎页面里的脚本、样式与 `/preview-file/**` 子资源改为按 `X-Forwarded-Host`/`X-Forwarded-Proto`/`X-Forwarded-Prefix` 解析出的基地址拼装（`cn.keking.web.filter.BaseUrlFilter`），经前端 dev server 或 Nginx 代理访问时不再写死代理自身地址；`FileHandlerService#toPublicPath` 同步带上基地址前缀，压缩包目录、图片、视频因此可在代理入口下正常加载。
- `xlsx`/`csv` 在 `fileId` 通道恢复引擎表格页面（`renderMode` 由 `CONVERTING` 变为 `PAGE`）：表格页取数地址改为源文件落盘后的同源地址（`OfficeFilePreviewImpl#sheetSourceUrl`），不再把短期票据当 URL 使用；`FilePreviewMode#of(extension, internalSourceAvailable)` 相应取消表格降级。

### Fixed（Issue #1386）

- 压缩包解包目录原先落在引擎 `file-dir` 内（`_decompression…`），而 `file-dir` 整棵目录被 `/preview-file/**` 与根路径 `/**` 两条静态映射暴露，知道文件名即可匿名读取解包后的原文件。现在解包根改为单独的 `ConfigConstants.getDecompressDir()`（默认 `file-dir` 的同级目录 `_extracted`，可用新增配置项 `decompress.dir` / 环境变量 `KK_DECOMPRESS_DIR` 覆盖），`CompressFileReader#unRar` 只在该根下建目录，解包键仍是「压缩包相对路径 + `_`」（嵌套包再前置 `_decompression`），一包一目录不串目录。
- 压缩包内条目地址不再是静态路径：`CompressFileReader#cachePictureUrl` 与 `compress.ftl` 的条目链接统一走 `GET /compressed-file?kkCompressfileKey=&kkCompressfilepath=&fullfilename=`，由 `CompressFileEntryService#resolveEntryPath` 在解包根内做非法字符、目录归属与 `startsWith` 越界校验后流式返回（越界 400、条目不存在 404）；`CompressFileEntryService` 与 `RarUtils#getTree` 同步改为基于解包根解析，`/directory` 的节点 id 仍是相对解包键的包内路径。
- 兼容性：历史解包目录（旧的在 `file-dir` 下）不做迁移，旧地址与缓存条目失效，重新打开压缩包即按新根重建；`file-dir` 与 `/preview-file/**` 映射、`PERMIT_PATHS` 放行清单、`FileHandlerService#getPublicPath` 均未改动。
- 新增 `CompressFileExtractDirHttpTest` 真实 HTTP 覆盖：解包落在 `file-dir` 之外，`/preview-file/<解包键>/<条目>` 与 `/<解包键>/<条目>` 均 404 且不带内容，`/compressed-file` 对 `..%2f` 与绝对路径返回 400，`/directory` 返回的条目经 `/compressed-file` 取到正确 Content-Type 与非零字节，#1369 的顶层 `file-*` 仍由 `/preview-file/**` 返回 200。

### Added

- 新增 `mango-file-preview-support`：远程取源传输契约 `FilePreviewSourceTransport` 与引擎侧下载器 `FilePreviewRemoteSourceDownloader`（实现 `cn.keking.spi.FileDownloader`），独立部署的预览引擎可按短期票据直取源文件，不必再退回 `url` 通道；落盘走流式转发，不会把整个文件读成 `byte[]`。#1362
- 新增 `mango-file-preview-starter-remote`：`FilePreviewSourceFeignClient`（裸 `feign.Response` 流式取源）、`FilePreviewRemoteAutoConfiguration` 与 `mango.file-preview.remote.enabled` / `base-url` / `connect-timeout` / `read-timeout` 配置；`remote.enabled=true` 缺 `base-url` 时启动失败并点名配置项。调用由 `mango-infra-feign-starter` 的服务间签名保护，不新增 permit 路径、不新增服务间令牌。#1362
- `GET /file-preview/files/preview-link` 响应新增 `renderMode`（`PDF` / `IMAGE` / `VIDEO` / `AUDIO` / `PAGE` / `CONVERTING` / `NOT_SUPPORTED`），由服务端按文件扩展名与可预览性判定，前端据此选择渲染器，不再解析 `previewUrl`；`createPreview` 与 `createEnginePreview` 共用同一个映射方法，格式判定不散落到调用点。#1363
- `FilePreviewPanel` / `MangoFilePreviewDialog` 预览契约收敛为「给 `fileId` 即可」：渲染分派收拢到一处，同一 `fileId` 复用 preview-link 结果不重复请求，`previewUrl` / `documentPreviewUrl` / `directPreviewUrl` / `previewProviderUrl` / `previewExternalExtensions` 进入弃用路径（保留可用、每次挂载提示一次、下一个 major 移除），并删除 `utils/previewUrl.ts` 里靠 pathname 反推后端路由的三个判断函数与前端格式判断。#1363

### Documentation

- `mango-file-preview` README 收敛取源说明：新增通道表（`fileId` 主路径 / 远程直取 / `url` 兜底，各自的触发条件、身份校验点与失败语义）、七类格式的渲染方式与已知限制、能力边界（`officeweb` 前端表格渲染只在 `officePreviewType` 非 `html` 且 `officeTypeWeb=web` 时启用，`fileId` 通道下 `xls`/`xlsx` 退回 PDF 转换）与限制清单（`mp4` 仅 H.264/AAC、加密压缩包需密码、解包占引擎工作目录磁盘、Aspose 字体、`heic`/`avif` 浏览器解码）。`internal-source-enabled` 改写为运维总开关（强制 `url` 兜底），并说明与 `mango.file-preview.remote.*` 的关系。#1362
- 同一 README 补充 `180004` 错误码、`/file-preview/sources` 走 permit 白名单的事实说明、远程取源排查项与验证命令（含新增两个模块）；`mango-docs/guides/business-integration/file-upload-form.md` 同步不再把独立部署引擎描述为 `url` 形态。#1362

### Fixed

- `TrustHostFilter` / `TrustDirFilter` 原先只认 `url`/`urls`/`currentUrl`/`urlPath`，`fileId` 形态的进程内取源请求因「无网络地址」被判为不可信站点，直接返回 `403` + `notTrustHost.html`（918 字节），导致 `#1316` 的进程内直取在引擎页不可用。
- 新增 `cn.keking.utils.PreviewSourceRequests#isInternalSource`：请求带 `fileId` 且本进程注册了 `FileDownloader` 时视为进程内取源，这类请求没有网络地址可供站点校验，`TrustHostFilter`/`TrustDirFilter` 放行；票据有效性由取源环节校验（无效返回 `180002`）。`url` 形态请求行为不变：带非可信 `url` 仍 403，两者都缺仍 403。
- `source-base-url` 不再从当前请求地址静默推断：走 `url` 兜底通道但未配置时抛业务错误 `180004`，避免在网关/反向代理后生成一个引擎访问不到的地址；`internal-source-enabled` 保持默认 `true`，语义收敛为「允许按票据直取（内嵌进程内 / 独立远程），置 `false` 即强制 `url` 兜底」。#1362
- 预览页内的图片地址仍按 `url` 通道拼装：`PictureFilePreviewImpl` 把取源票据直接塞进 `imgUrls`，`picture.ftl` 再补 `baseUrl`，页面出现 `src="http://<host>/<票据>"`，该路径没有 handler，浏览器不带 `Authorization` 头只能拿到 403/404。现在落盘图片改走统一前缀 `/preview-file/<落盘文件名>`（`FileHandlerService#getPublicPath`），模板用 `?remove_beginning('/')` 拼接，不再产生双斜杠。#1369
- 引擎落盘的音视频文件（`/file-<id>-<hash>.mp4`）不在 `PERMIT_PATHS` 中，`<video>` 不带 `Authorization` 头直接 401。现在 `MediaFilePreviewImpl` 的三处落盘地址统一由 `getPublicPath` 生成，`PERMIT_PATHS` 只放行单一前缀 `/preview-file/**`（映射到引擎 file 目录）并把它登记为 PUBLIC 资源；没有放行 `/**`、`/file-*`、`/**/*.mp4` 这类会把整个引擎工作目录暴露为匿名可读的宽匹配。#1369
- `fileId` 通道下的 `xlsx`/`csv` 仍被送进引擎 Luckysheet 页面并把票据当数据地址（401/404），与 README 声明矛盾。现在 `FilePreviewServiceImpl#previewMode` 在进程内直取生效时把 `xlsx`/`csv` 判为 `PDF_CONVERSION`，页面直接进入 PDF.js 读 `/file-preview/files/preview-artifact`（`renderMode` 为 `CONVERTING`），README §2.2/§2.3 同步为「`fileId` 通道固定回落 PDF 转换」。新增 `FilePreviewPublicFileHttpTest` 断言匿名取图片（`image/*`）、`video/mp4`、表格 PDF 产物（`application/pdf`）均为 200 且 Content-Type 正确。#1369
- 表格在 `fileId` 通道的转换任务被枚举判定短路：`FilePreviewTaskServiceImpl` 用 `FilePreviewMode.of(extension)` 判断是否进入 PDF 转换，`xlsx`/`csv` 仍判为引擎渲染，任务直接置为成功且没有产物，预览入口又回落引擎 Luckysheet 页，页面内数据地址仍是取源票据（401/404）。现在格式判定收敛到 `FilePreviewMode.of(extension, internalSourceAvailable)`，渲染分派与转换任务共用同一份判定，直取生效时 `xlsx`/`csv` 真正进入 PDF 转换并产出 `preview-artifact`。#1369


### Fixed（Issue #1380）

- 独立部署（配置了 `mango.file-preview.engine-public-base-url`）生成的预览地址不再携带应用网关前缀 `/api`，直接指向 `{origin}/onlinePreview?…`；内嵌部署仍为 `/api/onlinePreview?…`。

### Documentation（Issue #1380）

- 补「独立部署两个坑」：引擎 `file-dir` 默认相对 `./file`，换工作目录重启会导致 `/preview-file/**` 404，应固定为绝对路径；`engine-public-base-url` 只填 origin，不要填 `/api`。
## Unreleased - 质量门禁去掉零缺陷收益的格式类规则

### Documentation

- `mango-infra-persistence` README 补充「外部升级目录的生效前提」：仅在模块 Flyway 步骤执行时加载、需要一次 release 标识变化触发新代次（`mango.local.release-id` / 生产 release id）、`mango.bootstrap.mode=bootstrap` 是前提（`runtime` 下 `BootstrapCommandRunner` 直接返回）、`--mango.persistence.flyway.upgrade-root` 同时影响 locations 与代次判断；`MANGO_UPGRADE_DIR` / `-Dmango.upgrade.root` 只解析 locations，必须配合 release 标识变化才生效。

### Changed

- `rulesets/java/checkstyle.xml` 移除 `MagicNumber`、`Indentation`、`LeftCurly`、`WhitespaceAround`、`WhitespaceAfter`、`OperatorWrap`、`SeparatorWrap`、`ParenPad`、`DeclarationOrder`、`StaticVariableName`、`AvoidEscapedUnicodeCharacters`：这些检查不改变代码正确性，却占全仓存量债务的 80%（`MagicNumber` 单条 10,626/15,067），任何改动都会为历史噪音返工。格式统一交由 IDE/格式化器在提交前完成。
- `no-new-violations-baseline.json` 同步收敛 15,067 → **2,948** 条，剩余全部为缺陷类（`pmd` 2,795 / `checkstyle` 153）；`excludedIssuesByRule` 一并清理已移除规则。
- `mango-tools/README.md` 新增「6.1 规则集取舍」，记录移除清单、存量占用与保留范围；`reportOnlyRules` 示例规则改为仍存在的 `CyclomaticComplexityCheck`。

### Compatibility

- 这是**门禁放宽**：移除的规则不再阻断任何 PR。既有以这些规则为阻断依据的本地脚本或业务仓自定义配置需要同步调整，否则会看到「本地有告警、CI 不报」的差异。
- 复杂度、文件长度、命名与缺陷类规则的行为未变，`CyclomaticComplexity max=20` 与指纹策略不变。

### Fixed

- `fileId` 取源的信任门校验从「只认有没有注册下载器」改为「校验票据是否仍可用」：`FileDownloader#verify` 默认 `false`，`FilePreviewEngineDownloader` 转调 `IFilePreviewService#isSourceTokenValid`（只读令牌与 TTL，不取流、不消费）；票据无效或过期在门处直接 403 并沿用 `notTrustHost.html`，不进入引擎解包、转换与落盘；`url` 形态的 host/目录校验不变。#1361

- `mango:baseline-generate` 默认扫描整仓时，`src/test`、`src/it`、`src/it-*` 下的 `db/migration` 夹具不再进入迁移清单（测试与集成测试夹具不属于交付面，默认扫描根保持为企业仓执行目录，跨模块发现不受影响）。此前同一模块同时存在主资源与夹具的同号版本会报 `MANGO-BASELINE-009 duplicate migration version` 且不含物理路径；现在报错会列出冲突的两个物理路径。

## Unreleased - 治理类 PR 按路径决定是否全量架构清点

### Changed

- `Java gates` 新增 `Detect architecture inventory sensitivity` 步骤：只有当改动落在架构基线（`mango-pmo/baselines/**`）、架构规则代码（`mango/mango-tools/mango-architecture-*/**`、`plugin/architecture/**`）、规则集（`rulesets/**`）或根/父 POM 时，才执行全量 `Generate trusted full-Reactor architecture inventory for governance`；纯插件逻辑改动（如 `plugin/check/**`）跳过该步骤。
- 跳过时债务预算校验改用 `--baseline-only`（与既有非 governance 后端 PR 一致），预算文件本身仍被校验；涉及基线/规则/架构代码的 PR 行为完全不变。

### Compatibility

- 首次纳管存量模块的流程未受影响：该流程必然改动 `mango-pmo/baselines/architecture/**`，仍会触发全量 inventory。
- 实测参照：`Java gates` 在仅改 `plugin/check/**` 的 PR 上曾用 20m4s，其中该步骤占 13m51s。

## Unreleased - 转换默认引擎改为 Aspose，LibreOffice 改为兜底 (Issue #1314)

### Added

- `mango.fileproc.aspose.fonts-folders`：额外字体目录，追加到 Aspose.Words 现有字体来源之后（不替换系统字体来源）。
- `mango.fileproc.convert.aspose-font-check-enabled`（默认 `true`）：Aspose 字体与授权启动自检，至少启用一个 Aspose 转换器时才校验；
  字体缺失默认只打 ERROR 并继续启动，授权缺失或无法加载才 fail-fast，错误信息点名具体字体/产品。
- `mango.fileproc.aspose.font-check-fatal`（默认 `false`）：置 `true` 时字体缺失也中断启动。
- `AsposeFontFolderRegistrar`：`fonts-folders` 的注册独立于自检开关，关掉自检不会连带废掉字体目录。
- 每次 Office 文档转 PDF 打印一行引擎日志（`使用 aspose-words|aspose-cells|aspose-slides|libreoffice 引擎转换文件 …`）。

### Changed

- Office 文档转 PDF 的默认引擎由 LibreOffice 改为 Aspose：`AsposeWordToPdfConvertProvider`/`AsposeExcelToPdfConvertProvider`/`AsposeSlideToPdfConvertProvider`
  的 `@Order` 调整为 5/6/7，`OfficeToPdfConvertProvider` 调整为 30。`office-to-pdf-enabled` 语义变为兜底开关：
  只有对应的 `aspose-*-to-pdf-enabled=false` 时才会选中 LibreOffice。
- 默认引擎变更依据：同一 docx 与 WPS 版式一致（12 页/31 行/23.23pt）、单文档 86ms，LibreOffice 24.2 为 11 页/39 行/18.37pt、632ms。

### Compatibility

- 依赖 LibreOffice 特定版式的业务需要显式把对应的 `aspose-*-to-pdf-enabled` 设为 `false`，把 `office-to-pdf-enabled` 保持 `true`。
- 没有中文字体（`SimSun`/`SimHei`/`KaiTi`/`FangSong`/`Microsoft YaHei`）时默认只打 ERROR 并继续启动（中文可能回退为其他字体），
  需要启动期拦住时设 `mango.fileproc.aspose.font-check-fatal=true`；没有 Aspose 授权仍然是启动失败（配置错误）。
- 可用 `fonts-folders` 追加字体目录（不受自检开关影响），或关闭对应的 `aspose-*-to-pdf-enabled` 退回 LibreOffice。
- 不修改任何既有配置键名，环境变量无需改名；Aspose 版本仍锁定 20.3（授权期 `SubscriptionExpiry 20200403`，升级必须重新授权）。

## Unreleased - file preview not-supported status (Issue #1315)

### Added

- `FilePreviewTaskStatus.NOT_SUPPORTED`：格式本身不在可预览范围内时使用，与转换失败区分。

### Changed

- `FilePreviewTaskServiceImpl`：`ConvertFormat.parse` 为空或 `ConvertApi#canConvert` 返回 false 时状态由 `FAILED` 改为 `NOT_SUPPORTED`，
  文案改为「该格式不支持在线预览，请下载原文件查看」，不再复用「转换为 PDF」的失败文案；`ConvertApi` 缺失仍为 `FAILED`（部署能力问题）。
- 预览进度页：新增 `NOT_SUPPORTED` 标签与「下载原文件」入口，不再显示转换中转圈。

### Compatibility

- 消费 `FilePreviewTaskStatus` 的调用方需要把 `NOT_SUPPORTED` 与 `FAILED` 分开处理；压缩包、文本、图片、表格等直出格式仍返回 `SUCCEEDED` /「预览已就绪」。
- Maven 1.1.5 及更早版本不含 `FilePreviewMode` 路由守卫（`36d8c9201`，1.2.0 起），zip/文本会被送进 PDF 转换队列并失败；本批次不做 1.1.x backport，仅在发布说明标注为用户可见缺陷修复。

## v2026.11.19-maven-1.14.2-disabled-module-resources-release - Mango Maven/docs 1.14.2 disabled module resources and probe whitelist - 2026-11-19

Status: PUBLISHED_AND_VERIFIED

- Maven and npm publication: COMPLETED (201 Maven coordinates, `@mango/cli@1.4.17`)
- Consume verification: COMPLETED (publish and consume registries resolve identically, clean consume-only consumer installed)
- Tag and GitHub Release: `v2026.11.19-maven-1.14.2-disabled-module-resources-release`
- Release plan digest: `433b23a463d961057f620c974cff7e3d565288e5cc06e614042466f4284e60f8`

批次标签 `v2026.11.19-maven-1.14.2-disabled-module-resources-release`，基线为 `v2026.11.19-maven-1.14.1-portable-id-contract-release`（Maven 1.14.1）。本批次不触碰 `mango-workflow`，因此不携带工作流契约指纹块。

### Pull Requests

- PR #1324 Fixed 关闭模块迁移时跳过该模块的全部资源声明。Packages: `io.mango.platform:infra-persistence-api`, `io.mango.platform:infra-persistence-starter`, `io.mango.platform.resource:resource-support`, `io.mango.platform.resource:resource-core`, `io.mango.platform.resource:resource-sync-starter`. Business Adaptation: 无需改动代码；把某模块 `mango.persistence.flyway.modules.{模块名}.enabled` 设为 `false` 后，该模块的便携资源声明不再加载，启动日志出现 `Skipping portable resource declarations of disabled module` 的 WARN。
- PR #1325 Fixed 修正探针路径的白名单语义并自检 CIDR 写法。Packages: `io.mango.platform.access:access-core`, `io.mango.platform.access:access-web-starter`, `io.mango.platform.auth:auth-starter`, `io.mango.app:mango-monolith-app`. Business Adaptation: 单体默认白名单规则由精确路径 `/actuator/health` 改为 `/actuator/health/**`；自建白名单规则照旧生效，但缩写网段写法会在启动日志给出 WARN。
- PR #1326 Changed 补齐冷基线 `moduleOrder` 的差集与模块分组口径。Packages: `io.mango:mango-docs-bundle`. Business Adaptation: 无代码改动，按操作指南核对自身构建配置即可。
- PR #1327 Changed 补齐冷基线模块发现顺序与集合比较口径。Packages: `io.mango:mango-docs-bundle`. Business Adaptation: 无代码改动，按操作指南判断是否保留显式模块序列。
- PR #1328 Changed 补齐冷基线隐式跨模块依赖判据与自查命令。Packages: `io.mango:mango-docs-bundle`. Business Adaptation: 无代码改动，业务模块向平台表写种子数据时按指南自查回放顺序。

### Fixed

- `mango-infra-persistence-starter` 与 `mango-resource-sync-starter` 新增模块启停契约 `PersistenceModuleEnablement`：某模块的 Flyway 迁移被关闭后，该模块在 `META-INF/mango/resources` 下的便携资源声明与该模块的打包清单条目一并跳过，不再出现 `Table ... doesn't exist` 的启动失败。
- 跳过行为只影响声明装载，不改变迁移开关本身；`skip-reason` 仍是配置项，跳过日志同时打印模块名、声明数量、跳过原因与来源文件，便于定位是哪个模块被关闭。
- `/actuator/health` 之后的探针分组路径（`readiness`、`liveness`）现在命中平台默认白名单规则，不再因为规则只写精确路径而落到登录校验上返回 401。
- 白名单匹配把 IPv4 映射地址按 IPv4 比较、精确地址与网段比较使用同一套字节比较，缩写网段（如 `10/8`、`172.16/12`、`192.168/16`）不再静默匹配到错误网段。

### Changed

- 平台单体默认白名单规则从 `path-pattern: /actuator/health` 调整为 `/actuator/health/**`，因为 `/actuator/**` 不参与 API 资源声明同步，探针路径只能依赖该白名单。
- `mango-access-web-starter` 在启动装配阶段对 IP 白名单规则做写法自检：网段未写满四段、掩码越界或地址无法解析时输出 WARN `IP 白名单 CIDR 不是完整网段写法`，不阻断启动。
- 冷基线操作指南新增模块顺序、分组与隐式跨模块依赖三节：发现顺序为模块名字典序、`MANGO-BASELINE-023` 只比较集合成员、业务模块向平台表写种子数据时按依赖顺序显式列出完整模块序列。
- 本批次不涉及 `sys_dict_type`、`sys_dict_data`、`authorization_role` 的列集或约束变更，业务模块向这些表写种子数据的声明无需调整。

### Versions

- Maven 平台：`1.14.1` → `1.14.2`（`mango-bom`、`mango-parent`、`mango-maven-plugin` 与全部平台模块跟随）
- `io.mango:mango-docs-bundle`：`1.14.1` → `1.14.2`
- `@mango/cli`：`1.4.16` → `1.4.17`（跟随 Maven 后端版本矩阵）
- `@mango/pmo`：保持 `1.6.3`，本批次未改动 PMO 规则与 Skill 内容
- 前端复用包（`@mango/common`、`@mango/admin`、`@mango/admin-shell` 等）：保持 `1.14.1` 批次版本，本批次未改动前端源码

### Published Packages

- Maven：`mango-bom`、`mango-parent`、`mango-maven-plugin`、`mango-docs-bundle` 与平台模块共 201 个坐标，按 plan 拓扑顺序发布到 `maven-releases`。
- npm：`@mango/cli` 单包，发布到 `npm-hosted`。
- 不发布：本批次未改动的 `@mango/pmo` 与前端复用包，仅沿用 consume 仓库既有版本做消费验证。

### Business Impact

- 受影响的消费方：把某个 Maven 模块的 Flyway 迁移关闭、同时该模块自带便携资源声明的业务应用；依赖 `/actuator/health/readiness`、`/actuator/health/liveness` 做容器探针的业务应用；使用缩写网段写法的 IP 白名单。
- 不受影响的消费方：未关闭任何模块迁移的应用，以及只使用 `/actuator/health` 的应用——行为与 1.14.1 一致。
- 数据库：本批次无 DDL、无迁移脚本变更，`sys_dict_*`、`authorization_role` 等平台表结构不变。
- 配置：`PersistenceModuleEnablement` 由持久化 starter 自动装配，业务侧不需要新增配置项；`skip-reason` 语义不变。
- 接口与权限：无接口签名变化、无权限点变化；探针路径仍走白名单放行，不新增匿名端点。
- 运维：探针分组路径能否访问还取决于 `management.endpoint.health.probes.enabled=true` 与来源地址是否命中网段，白名单只解决路径匹配。

### Upgrade Estimate

- Audience: 使用 Mango 平台 1.14.x 的业务应用，尤其是关闭了模块迁移或配置了容器探针的部署
- Engineering Effort: 低，通常只需升级依赖版本并重启；有自建白名单规则时顺带核对网段写法
- Execution Window: 任意维护窗口，无数据库变更
- Service Downtime: 无，滚动重启即可
- Rollback Effort: 低，回退依赖版本并重启
- Assumptions: 业务应用未在 1.14.2 上改动自身迁移脚本；探针路径未做同时变更

### Upgrade Notes

1. 升级依赖：`backend/pom.xml` 中 `mango.version` 改为 `1.14.2`，重新构建即可，无需新增配置项。
2. 关闭了模块迁移的应用：启动日志会出现一条 `Skipping portable resource declarations of disabled module: module=..., declarations=..., reason=..., source=...`，确认模块名与预期一致；若该模块仍需声明，请恢复 `enabled: true`。
3. 使用分组探针的应用：先确认 `management.endpoint.health.probes.enabled=true`，再核对白名单规则是否覆盖 `/actuator/health/**` 且来源地址命中网段。未开启 probes 时分组端点不映射，放行后表现为 404 而不是 401。
4. 自建 IP 白名单规则：把缩写网段改写为完整四段（如 `10.0.0.0/8`），启动日志不再出现 CIDR WARN。
5. 冷基线构建：若业务模块的迁移脚本向平台表写种子数据，按 `mango-docs/guides/operations/build-time-cold-baseline.md` §8.1 自查并保留显式 `moduleOrder`；未写平台表的应用可以留空交给字典序发现。
6. 聚合消费方：通过 `mango-bom` 导入依赖的应用升级 BOM 版本即可；直接依赖单模块的应用按模块坐标升级。

### Verification

- 发布前：`mango release plan` 生成的 201 个 Maven 坐标与 `@mango/cli` 拓扑顺序通过 `release:plan:check`，准备阶段完成混合消费验证（四仓库可见性、POM 与 JAR SHA-256、前端包导出）。
- 发布后：consume 仓库拉取 `mango-infra-persistence-starter`、`mango-resource-sync-starter`、`mango-access-core`、`mango-access-web-starter`、`mango-auth-starter` 的 1.14.2 坐标并与 sealed 清单 SHA-256 比对；`@mango/cli@1.4.17` 从 consume 仓库安装后执行 `mango --version` 与 `mango release registry doctor`。
- 消费端行为：关闭模块迁移的应用启动后不再出现 `Table ... doesn't exist`，并输出跳过 WARN；带 `probes.enabled=true` 的应用访问 `/actuator/health/readiness` 不再返回 401；缩写网段配置在启动日志出现 CIDR WARN。
- 未验证项：未在真实阿里云、腾讯云账号上做网关调用验证（本批次不涉及）；未针对具体业务仓重新触发 `MANGO-BASELINE-021`。

### Rollback

- 依赖回退：把 `mango.version` 改回 `1.14.1` 并重启，探针与白名单行为回到精确路径语义，关闭模块迁移的应用会恢复 `Table ... doesn't exist` 的旧失败。
- 数据库：本批次无迁移变更，回退不需要数据订正；已跳过的资源声明在回退后会重新加载。
- 制品：已发布的 Maven 坐标与 `@mango/cli@1.4.17` 不回撤、不复用版本号，回退只发生在消费方依赖声明。

### Audit History

- PR #1313、#1318、#1320、#1319、#1321 属于 1.14.1 批次，不在本批次发布内容内。
- PR #1319（字典批量查询）已合并但未随本批次发布，另行安排。

## v2026.11.19-maven-1.14.1-portable-id-contract-release - Mango Maven/docs 1.14.1 declaration primary key determinism and contract fingerprint - 2026-11-19

Status: PUBLISHED_AND_VERIFIED

- Maven and npm publication: COMPLETED (201 Maven coordinates, `@mango/pmo@1.6.3`, `@mango/cli@1.4.16`)
- Consume verification: COMPLETED (publish and consume registries resolve identically, clean consume-only consumer installed)
- Tag and GitHub Release: `v2026.11.19-maven-1.14.1-portable-id-contract-release`
- Release plan digest: `1e0ce78c7aaf9256a331de96beaa6f95955c0f76b141a4adabb64df2520ba935`


批次标签 `v2026.11.19-maven-1.14.1-portable-id-contract-release`，基线为 `v2026.11.18-maven-1.14.0-captcha-sms-provider-release`（Maven 1.14.0）。

### Workflow Contract

本批次触碰 `mango-workflow`，工作流契约与 1.14.0 一致，没有新增 DTO 字段或枚举值。

```text
workflow-contract-fingerprint:
  api:    053297d7a998ef45b6c40093a2d4e1fb25d04d0323159773424b5c1fe148a8a1
  web:    277ab3b80baff855b0e4fdedc094ec7e73f67415e5951ca15835c273449da417
  changed: none
  since:  053297d7a998ef45b6c40093a2d4e1fb25d04d0323159773424b5c1fe148a8a1 / 277ab3b80baff855b0e4fdedc094ec7e73f67415e5951ca15835c273449da417

workflow-compatible-additions: []
```

### Pull Requests

- PR #1313 Added `mango-pmo` 新增工作流契约指纹工具：`mango-pmo/tools/workflow-contract-fingerprint.mjs` 从上一批次标签计算 `workflow-contract-fingerprint`（`api`、`web`、`changed`、`since`）与 `workflow-compatible-additions`，支持 `--verify-release-notes` 校验发布说明中的契约块；`mango-release` Skill 的 Readiness 要求触碰 `mango-workflow` 的批次携带该块，`pmo-doc-check` 增加校验入口，新增运维指南 `mango-docs/guides/operations/workflow-contract-fingerprint.md`。Packages: `@mango/pmo@1.6.3`、`@mango/cli@1.4.16`。Business Adaptation: 业务仓升级 PMO 后可运行该工具核对自身引用的 workflow DTO 字段与枚举值，不需要改业务代码。
- PR #1318 Fixed 连接器资源声明的落库主键改为确定性派生：`IntegrationConnectorCommand` 新增可选 `Long id`（仅 `saveDeclaration` 新建分支生效，手工保存忽略），`IntegrationConnectorService.save` 校验正数并拒绝已占用主键，`IntegrationConnectorResourceHandler` 用 `PortableResourceIds.stable("integration_connector", connectorCode)` 派生主键。Packages: `io.mango.platform.integration:mango-integration-api:1.14.1`、`mango-integration-core:1.14.1`、`mango-integration-starter:1.14.1`、`mango-integration-starter-remote:1.14.1`。Business Adaptation: 声明 `INTEGRATION_CONNECTOR` 的业务项目在冷基线重放时写入相同主键，不再出现 `MANGO-BASELINE-040`；已存在的数据行主键不迁移。
- PR #1320 Fixed 另外五处声明写入主键收敛到 `PortableResourceIds.stable(...)`：打印模板分类 `(tenantId, categoryCode)` 与版本 `(templateId, versionNo)`、通知渠道路由标签 `(channelConfigId, routeTagId)`、岗位 `(tenantId, postCode)`、组织 `(tenantId, orgCode)`、字典项 `(dictType, value)`；显式声明的 ID 仍优先，手工维护路径行为不变。Packages: `io.mango.platform.template:mango-template-core:1.14.1`、`io.mango.platform.notice:mango-notice-core:1.14.1`、`io.mango.platform.org:mango-org-starter:1.14.1`、`io.mango.platform.system:mango-system-core:1.14.1`。Business Adaptation: 声明 `PRINT_TEMPLATE`、`MESSAGE_CHANNEL`、`ORG_POST`、`ORG_UNIT`、`SYSTEM_DICT` 的业务项目在空库冷基线重放时主键稳定；业务代码与声明文件字段不需要修改。
- PR #1319 Added 字典选项批量读取：`DictApi` 新增 `getOptionsBatch(DictOptionsBatchQuery)`，一次 `in` 查询覆盖最多 24 个平铺字典，返回 `DictOptionGroupVO` 分组列表（每组带 `typeCode` 与 `options`，不存在的编码返回空选项）；Controller 暴露 `GET /system/dict/data/options/batch`，`typeCodes` 支持逗号分隔与重复参数。Packages: `io.mango.platform.system:mango-system-api:1.14.1`、`mango-system-core:1.14.1`、`mango-system-starter:1.14.1`、`mango-system-starter-remote:1.14.1`。Business Adaptation: 页面一次加载多个字典时改调批量接口即可，原来的 `getOptions` 与 `GET /system/dict/data/options` 行为不变，可以逐个切换。
- PR #1321 Fixed 业务「当前任务」表补唯一约束并清理重复行：新增 Flyway `V7__workflow_business_apply_current_task_unique_key.sql`，同 `(tenant_id, task_id)` 只保留 `updated_at` 最新（相同则 `id` 最大）的一行，随后加唯一键 `uk_workflow_business_apply_current_task`；两条语句都按 `information_schema` 条件执行，重复升级不失败，没有 `task_id` 列的老表整体跳过。Packages: `io.mango.platform.workflow:mango-workflow-core:1.14.1`、`mango-workflow:1.14.1`、`mango-workflow-starter:1.14.1`、`mango-workflow-starter-remote:1.14.1`。Business Adaptation: 升级时 Flyway 自动执行清理，重复行的 `updated_at` 保留策略已在脚本注释中固化；业务代码不需要改动，但升级前应确认不需要保留被清理的历史重复行。

### Fixed

- 冷基线确定性校验 `MANGO-BASELINE-040` 在 `integration_connector`、`template_category`、`template_version`、`notice_channel_config_route_tag`、`sys_org`、`sys_post`、`sys_dict_data` 上的随机雪花主键失败已修复：声明新建路径改为按业务键派生主键，同一声明两次重放写入相同行。
- 声明主键派生对并发与人工维护保持安全：派生主键已被其它业务键占用时明确冲突并拒绝写入；显式声明的 `targetId`、`versionId`、`categoryId`、`categoryId` 等 ID 保持优先；手工维护路径继续使用数据库雪花主键。
- 业务「当前任务」表可能存在的重复行导致任务分页把同一任务翻倍：升级脚本按保留策略清理重复行后加唯一键，重复行不再能写入。
- `mango-pmo` 发布说明契约块不再靠手工复制哈希：工具输出 `# WARN` 表示契约哨兵未在当前提交运行，`--verify-release-notes` 直接以非零退出码阻断。

### Added

- `mango-pmo/tools/workflow-contract-fingerprint.mjs` 与配套用例 `mango-pmo/tests/workflow-contract-fingerprint.test.mjs`：输出 `workflow-contract-fingerprint`（`api`、`web`、`changed`、`since`）和 `workflow-compatible-additions`（按类列出新增 DTO 字段与枚举值）。
- `mango-docs/guides/operations/workflow-contract-fingerprint.md`：说明指纹算法、发布说明用法、`# WARN` 语义与 `--verify-release-notes` 门禁。
- `DictApi.getOptionsBatch(DictOptionsBatchQuery)` 与 `GET /system/dict/data/options/batch`：一次最多读取 24 个平铺字典的选项；新增 `DictOptionGroupVO`（`typeCode` + `options`）。
- Flyway `workflow/V7__workflow_business_apply_current_task_unique_key.sql`：清理重复行并补 `(tenant_id, task_id)` 唯一键。
- `IntegrationConnectorCommand.id`：可选确定性主键，仅资源声明同步新建时生效。
- 新增资源声明确定性主键用例：`OrgPostResourceHandlerTest`、`OrgUnitResourceHandlerTest`、`PrintTemplateResourceHandlerIntegrationTest`、`NoticeChannelResourceHandlerIntegrationTest`、`SystemDictResourceHandlerIntegrationTest`、`IntegrationConnectorResourceHandlerTest`、`IntegrationModelServiceTest`。

### Changed

- `mango-pmo` 发布就绪规则按 `mango-pmo/skills/mango-release/SKILL.md` 的 Readiness 章节执行：触碰 `mango-workflow` 的批次在发布说明中携带契约指纹块，并由 `--verify-release-notes CHANGELOG.md --base 上一批次标签` 校验为通过。
- `pmo-doc-check` 工作流增加契约指纹校验入口；`mango-business-starter` 的 PMO 基线投影随 `@mango/pmo@1.6.3` 同步刷新。
- 各模块 README 的声明章节补充主键派生规则（`mango-integration`、`mango-template`、`mango-notice`、`mango-org`、`mango-system`）。
- `@mango/pmo` 升到 `1.6.3`，`@mango/cli` 由版本矩阵自动升到 `1.4.16`；没有其它 npm 包版本变化，也没有前端源码改动。

### Versions

- Maven backend: `1.14.0` -> `1.14.1`
- Maven docs bundle: `io.mango:mango-docs-bundle` `1.14.0` -> `1.14.1`
- 关键坐标: `io.mango.platform.integration:mango-integration-api:1.14.1`、`mango-integration-core:1.14.1`、`mango-integration-starter:1.14.1`、`mango-integration-starter-remote:1.14.1`、`io.mango.platform.template:mango-template-core:1.14.1`、`io.mango.platform.notice:mango-notice-core:1.14.1`、`io.mango.platform.org:mango-org-starter:1.14.1`、`io.mango.platform.system:mango-system-core:1.14.1`、`io.mango:mango-bom:1.14.1`、`io.mango:mango-parent:1.14.1`、`io.mango:mango-maven-plugin:1.14.1`
- npm 包（全部为 patch 递增）：
- `@mango/pmo`: 1.6.2 -> 1.6.3
- `@mango/cli`: 1.4.15 -> 1.4.16
- 明确不变的坐标：其余 npm 包版本保持 1.14.0 批次的版本；数据库结构、菜单、权限点、接口契约与 Maven 插件契约版本号在本批次没有变化。

### Published Packages

按机器计划拓扑顺序发布：

1. `@mango/pmo@1.6.3`
2. `@mango/cli@1.4.16`
3. `io.mango:mango-bom:1.14.1`、`io.mango:mango-parent:1.14.1`、`io.mango:mango-docs-bundle:1.14.1` 与其余 Maven 非应用坐标 `1.14.1`（共 201 个坐标，机器计划为准）

不发布的对象：`mango-workflow` 系列（本批次没有代码改动）、前端页面包、业务应用坐标。

### Business Impact

- 受影响：使用资源声明同步（`META-INF/mango/resources/`）声明 `INTEGRATION_CONNECTOR`、`PRINT_TEMPLATE`、`MESSAGE_CHANNEL`、`ORG_POST`、`ORG_UNIT`、`SYSTEM_DICT` 的业务项目；它们此前在空库生成冷基线时可能因随机雪花主键触发 `MANGO-BASELINE-040`。
- 受影响（新增能力，可选）：一次渲染多个平铺字典选项的页面现在可以改调 `GET /system/dict/data/options/batch`，减少往返次数；不改造的页面继续用单字典接口。
- 数据影响（需注意）：`workflow/V7` 迁移会删除 `workflow_business_apply_current_task` 中同 `(tenant_id, task_id)` 的重复行并按保留策略留一行，之后加唯一键；业务表数据不做其它变更。
- 不受影响：只做工作台单值 `businessType` 查询的业务项目不需要升级到本批次（多值过滤能力在 1.13.0 已提供，业务仓 mango-baohan-risk 的 #189 需求不依赖 1.14.1）。
- 数据影响：不迁移历史行主键，不新增表、字段或索引；冷基线在空库生成，结果与已有数据无关。
- 配置与权限影响：无新增配置项、菜单、权限点；`IntegrationConnectorCommand.id` 为可选字段，不传时行为与旧版一致。
- 工具影响：`@mango/pmo` 新增契约指纹工具与发布说明门禁，业务仓的 PMO 基线投影需要同步刷新。

### Upgrade Estimate

- Audience: 在资源声明中声明上述六类资源的业务项目，以及用 `@mango/pmo` 做发布/门禁的团队
- Engineering Effort: 业务项目通常 0.5 人日以内（升级 `mango.version`、刷新 PMO 基线、重跑冷基线）
- Execution Window: 任意维护窗口，可随常规依赖升级执行
- Service Downtime: 无，升级只涉及依赖版本与构建期校验
- Rollback Effort: 回退 `mango.version` 与 `@mango/pmo` 版本即可，低
- Assumptions: 业务项目未自行实现同名资源 Handler、未手工钉住相关坐标版本、数据库为空库或无需回填历史主键

### Upgrade Notes

1. 业务项目把 `mango.version` 从 `1.14.0` 升到 `1.14.1`，重新执行 `mvn -Pbsql -pl app -am package`，确认冷基线生成通过、`MANGO-BASELINE-040` 不再出现。
2. 使用聚合 `mango-parent` 的项目只需改 `mango.version`；直接依赖单模块的项目把 `mango-integration-*`、`mango-template-core`、`mango-notice-core`、`mango-org-starter`、`mango-system-core` 同步升到 `1.14.1`，不要混用 `1.14.0` 与 `1.14.1`。
3. 升级 `@mango/pmo` 到 `1.6.3` 后执行 `node mango-business-starter/scripts/sync-pmo-baseline.mjs --write`（业务仓用 `mango-pmo` 基线投影时），再执行 `check-template.mjs` 校验投影一致。
4. 若业务项目自行维护资源声明备份脚本，确认其按业务键而不是按主键做比对；历史行的雪花主键保持不变。
6. 升级到 `1.14.1` 时 Flyway 会自动执行 `workflow/V7` 迁移：同 `(tenant_id, task_id)` 仅保留 `updated_at` 最新的一行（相同则保留 `id` 最大行），随后创建唯一键 `uk_workflow_business_apply_current_task`；如果仍要保留被判定为重复的历史行，请在升级前自行导出。
7. 页面一次需要多个平铺字典选项时改用 `GET /system/dict/data/options/batch`；单字典接口保持不变，可分批切换。
5. 需要在发布说明中固化工作流契约的团队，用 `node mango-pmo/tools/workflow-contract-fingerprint.mjs --base 上一批次标签` 生成契约块，再用 `--verify-release-notes CHANGELOG.md --base 上一批次标签` 校验，不要手工复制哈希。

### Verification

- `mvn -pl mango-platform/mango-integration/mango-integration-core,mango-platform/mango-template/mango-template-core,mango-platform/mango-notice/mango-notice-core,mango-platform/mango-org/mango-org-starter,mango-platform/mango-system/mango-system-core -Denforcer.skip=true -DskipTests=false test`：`mango-org-starter 78`、`mango-notice-core 92`、`mango-template-core 14`、`mango-system-core`、`mango-integration-core` 全部 0 failures。
- `mvn -pl mango-platform/mango-integration/mango-integration-core,mango-platform/mango-template/mango-template-core,mango-platform/mango-notice/mango-notice-core,mango-platform/mango-org/mango-org-starter,mango-platform/mango-system/mango-system-core -DskipTests verify`：Checkstyle、SpotBugs、PMD 与架构门禁 `gateStatus=PASS`、`newIssueCount=0`。
- `node mango-pmo/tests/workflow-contract-fingerprint.test.mjs`：契约指纹工具用例通过；`--verify-release-notes` 对缺失契约块的说明返回非零。
- 发布后：`mango-integration-*`、`mango-template-core`、`mango-notice-core`、`mango-org-starter`、`mango-system-core` 从 consume 仓库解析到 `1.14.1`，`@mango/pmo@1.6.3`、`@mango/cli@1.4.16` 可安装；业务仓空库冷基线重放两次写入相同主键。

### Rollback

- 消费端回退 `mango.version` 到 `1.14.0`、`@mango/pmo` 回到 `1.6.2`、`@mango/cli` 回到 `1.4.15`，重新构建即可；`1.14.1` 与 `1.6.3`、`1.4.16` 坐标不可覆盖发布。
- 已发布坐标不可重发或移动 Tag；若 `1.14.1` 存在缺陷，按 patch 版本继续修复（`1.14.2`）。
- 主键派生不产生数据回滚需求：历史行主键未被修改，声明重放只会命中已存在行。

### Audit History

- PR #1319（字典批量读取，`feat/1293-dict-batch`）仍在开放中，不属于本批次。
- PR #1309、#1306、#1307 属于 1.14.0 批次，已随该批次发布。
- `WorkflowDefinitionService` 的三处声明主键问题（流程定义、版本、分类）已知但需 Flowable 感知设计，不在本批次范围内，后续单独处理。

## Unreleased - file preview internal source (Issue #1316)

### Added

- 引擎新增可扩展下载器 `cn.keking.spi.FileDownloader` 与注册表 `FileDownloaders`：`DownloadUtils#downLoad` 先交给已注册实现，无匹配时原样走内置下载（HTTP / file 协议 / 压缩包内文件）。
- `mango-file-preview-starter` 在 `mango.file-preview.internal-source-enabled=true`（默认）时装配 `FilePreviewEngineDownloader`：内嵌引擎预览地址改为 `/api/onlinePreview?fileId=<短期取源票据>&fullfilename=<文件名>`，进程内直接取流，不再绕对外域名做 HTTP 抓取。

### Changed

- 引擎 `OnlinePreviewController#onlinePreview` 新增可选参数 `fileId`、`fullfilename`；`FileHandlerService#getFileAttributeBySourceId` 按源标识构造文件属性（原 `url` 路径未改动）。

### Compatibility

- 独立进程部署的引擎（`ServerMain`）必须显式设置 `mango.file-preview.internal-source-enabled: false`（默认 `true`，只适用于内嵌同进程部署）；关掉开关后预览地址仍是 `url=<base64 源地址>`，行为与 1.14.x 完全一致。
- 引擎除 `DownloadUtils#downLoad` 的一处转调与上述新增参数外，`WebUtils`、`TrustHostFilter`、各 `FilePreview` 实现均未改动，便于跟随 kkFileView 升级。

## Unreleased - workflow current task unique key (Issue #1289)

### Added

- `V7__workflow_business_apply_current_task_unique_key.sql` adds `UNIQUE KEY uk_workflow_business_apply_current_task (tenant_id, task_id)`, so `workflow_business_apply_current_task` holds at most one row per task even if `WorkflowBusinessApplyService#refreshCurrentTasks` runs concurrently.
- The migration first collapses existing duplicates and keeps `updated_at` newest, falling back to the largest `id`; rows whose `task_id` is `NULL` (task not created yet or already cleared) do not count as duplicates and stay untouched.

### Changed

- The task page `left join workflow_business_apply_current_task ct on ct.task_id = t.ID_` can no longer fan out into duplicated task rows when the snapshot table carries stale duplicates.

### Compatibility

- Both statements are conditional: the migration is idempotent, and on an older `workflow_business_apply_current_task` without `task_id` (for example the 1.0.20 schema fixture) it skips instead of failing the upgrade.

## Unreleased - dict options batch read (Issue #1293)

### Added

- `DictApi.getOptionsBatch(DictOptionsBatchQuery query)` returns `List<DictOptionGroupVO>` (each group carries `typeCode` plus its flat `options`) for up to 24 dictionaries in a single `sys_dict_data` query, so pages that render many dictionaries no longer issue one request and one query per `typeCode`.
- `GET /system/dict/data/options/batch?typeCodes=a,b` exposes the batch read to HTTP callers; the parameter accepts comma-separated values and repeated parameters, blank codes are ignored, and unknown dictionaries come back with an empty option list instead of an error.
- `DictOptionsBatchQuery` and `DictOptionGroupVO` keep the contract inside the existing `Query`/`VO` shapes, so `MANGO-ARCH-API-006` and `MANGO-ARCH-HTTP-007` stay satisfied while the batch read returns a collection instead of a `Map`.
- `SysDictOptionsBatchBindingTest` covers comma-separated binding, single-value compatibility and repeated parameters; `DictServiceImplTest` covers the single-query contract, trimming/deduplication and the 24-item and 50-character limits.

### Unchanged

- `getOptions(typeCode)` and `GET /system/dict/data/options` keep their current behaviour and payload, so existing callers need no change.

## Unreleased - workflow contract fingerprint for release notes (Issue #1312)

### Added

- `mango-pmo/tools/workflow-contract-fingerprint.mjs` reads the two SHA-256 constants of `WorkflowApiSurfaceContractTest`, compares them with the previous batch tag, extracts DTO fields and enum values added inside `mango-workflow-api`, and prints a paste-ready `workflow-contract-fingerprint` / `workflow-compatible-additions` block for release notes. It also warns when `*Api.java` or `*Controller.java` changed without the fingerprint constants following, which is the signal that `Workflow API contract sentinel` never ran on that commit.
- `mango-pmo/tests/workflow-contract-fingerprint.test.mjs` covers constant and legacy inline-literal parsing, change classification, multi-line annotated field extraction, enum extraction, scope filtering and the empty-additions form.
- `mango-docs/guides/operations/workflow-contract-fingerprint.md` explains the two fingerprints, the required release-notes fields, the generation commands and how business projects decide whether to diff method signatures.
- `workflow-contract-fingerprint.mjs --verify-release-notes <file>` rejects a release section whose block is missing, whose hashes disagree with the code, whose `changed`/`since` disagree with the computed values, or whose contract sources changed without the constants following.

### Changed

- `mango-pmo/skills/mango-release/SKILL.md` requires the contract block in the release body for batches touching `mango-workflow`, forbids hand-copying the hashes, and defines the `# WARN` line as "contract sentinel did not run".

### Business Adaptation

- No code change. A business project reads `changed` and the compatible-additions list from the batch release notes instead of diffing `mango-workflow-api` by hand. Values published for `1.12.0` and earlier are unverified and must not be used as a baseline; the trustworthy chain starts at `1.13.0`.

## v2026.11.18-maven-1.14.0-captcha-sms-provider-release - Mango Maven/docs 1.14.0 验证码短信内置阿里云腾讯云通道 - 2026-11-18

Status: `PUBLISHED_AND_VERIFIED`. Release plan digest `a0612cc2572e4ce00420661a5b6b63043540d6c699b64363ce87ca014149c015`; prepared candidate `86f6eb2c4e36bd083daa8e9aa43537a1b24239740dea65f1b3a5ea93c464142c` completed publication and consume verification for the 28 npm packages from `@mango/common@2.3.4` to `@mango/cli@1.4.15` and 201 Maven coordinates. Tag `v2026.11.18-maven-1.14.0-captcha-sms-provider-release` and its GitHub Release were created and verified, and `mango-ui/.changeset/release-baseline.json` records this batch as the new successful baseline.

### Pull Requests

- Added: [PR #1309](https://github.com/HardyDou/mango/pull/1309) builds Aliyun and Tencent short-message channels into `mango-captcha-starter`: `AliyunSmsProvider`, `AliyunSmsSender`, `AliyunSmsMessage`, `TencentSmsProvider`, `TencentSmsSender` and `TencentSmsMessage` are conditionally registered by `mango.captcha.sms.provider=aliyun|tencent`, with credentials, signature, SDK application id and template code supplied by `mango.captcha.sms.*`. Packages: `io.mango.platform.captcha:mango-captcha-{api,core,starter,starter-remote}:1.14.0` inside the complete Maven/docs `1.14.0` tuple, plus `@mango/common@2.3.4` and the generated `@mango/cli@1.4.15` closure. Business Adaptation: enable a channel through deployment configuration only; leaving `mango.captcha.sms.provider` unset keeps the previous behaviour.
- Changed: [PR #1309](https://github.com/HardyDou/mango/pull/1309) makes a failed captcha short message explicit: `POST /auth/captcha/send` answers business code `2410` (`CaptchaCode.CAPTCHA_SEND_FAILED`) instead of `200` with empty `data`, writes no captcha cache entry, and masks the phone number in logs. Packages: `io.mango.platform.captcha:mango-captcha-{api,core,starter,starter-remote}:1.14.0`, `@mango/common@2.3.4`, generated `@mango/cli@1.4.15`. Business Adaptation: a caller that treats HTTP `200` as success must read `success` and the error code, and a frontend must start its countdown only when the returned `captchaKey` is not empty.
- Fixed: [PR #1306](https://github.com/HardyDou/mango/pull/1306) unifies Surefire at `3.2.5` across the whole Maven reactor, fixes the eight historical tests that the unified binding exposed, runs real tests for directly modified modules in CI, and adds `check-surefire-versions.mjs` so a module can no longer silently fall back to Surefire `2.x` and report `Tests run: 0`. Packages: the complete Maven `1.14.0` tuple including the root POM and the affected modules, plus `@mango/pmo@1.6.2` and the generated `@mango/cli@1.4.15` closure. Business Adaptation: no code change; a business repository that pinned Surefire `2.x` itself should confirm its tests actually execute.
- Fixed: [PR #1307](https://github.com/HardyDou/mango/pull/1307) stops the `mango-pmo` capability-documentation gate from treating `src/test/**` and `src/it/**` as capability changes, so a test-only pull request no longer demands module and business-guide updates. Packages: `@mango/pmo@1.6.2` and the generated `@mango/cli@1.4.15` closure. Business Adaptation: after the PMO upgrade, test-only pull requests skip the capability-documentation requirement.

### Added

- Aliyun short-message channel in `mango-captcha-starter`, selected by `mango.captcha.sms.provider=aliyun`, reading `mango.captcha.sms.aliyun.access-key-id`, `access-key-secret`, `sign-name` and the optional `endpoint` (default `dysmsapi.aliyuncs.com`) and `region` (default `cn-hangzhou`).
- Tencent short-message channel in `mango-captcha-starter`, selected by `mango.captcha.sms.provider=tencent`, reading `mango.captcha.sms.tencent.secret-id`, `secret-key`, `sign-name`, `sdk-app-id` and the optional `region` (default `ap-guangzhou`), `endpoint` (default `sms.tencentcloudapi.com`) and `country-code` (default `+86`).
- `mango.captcha.sms.template-code` and the `mango.captcha.sms.aliyun.*` / `mango.captcha.sms.tencent.*` properties, plus `CaptchaCode.CAPTCHA_SEND_FAILED` (`2410`).
- `mango-pmo` gate `tools/check-surefire-versions.mjs` with its regression tests, rejecting a module Surefire version below `3.0.0` and rejecting a version pinned outside the root POM and `mango-parent`.

### Fixed

- A failed captcha short message returns business code `2410` instead of `200` with empty `data`, no captcha cache entry is written, and the failure log records provider, template code, the missing configuration keys and the provider error code with the phone number masked.
- The eight historical test failures exposed by the unified Surefire binding were fixed at the root cause — missing module declaration, MyBatis-Plus lambda cache initialisation, H2 timestamp precision, legacy resource-layer enum alias, missing SM4 test key, MySQL-only concurrency test environment gate, notice-template physical deletion semantics, and file-preview thread and JVM temp-file races — without skipping or disabling any test.
- The `mango-pmo` capability-documentation gate no longer counts test sources as capability changes.

### Changed

- `POST /auth/captcha/send` fails with business code `2410` instead of `200` plus empty `data`, and `CaptchaService` no longer returns `null` on a channel failure.
- `mango-captcha-starter` ships `com.aliyun:dysmsapi20170525` and `com.tencentcloudapi:tencentcloud-sdk-java-sms`; both versions stay managed by `mango-bom`, which this batch does not change.
- `SmsCaptcha.vue` shows the success hint and starts the countdown only for a non-empty `captchaKey`, and reports a failure otherwise without an unhandled rejection.
- Surefire is uniformly `3.2.5`; module tests now actually execute instead of reporting `Tests run: 0`, and the CI `java` job gains the steps `Enforce unified Surefire version baseline` and `Run tests for directly modified modules` while `workflow_contract` uses the plain `test` lifecycle.
- `@mango/pmo@1.6.2` refreshes the business PMO baseline projection, and `@mango/cli@1.4.15` is generated by the release closure.
- `mango-docs/guides/operations/mango-1.13.0-to-1.14.0-upgrade.md` is generated from this sealed plan and published with the docs bundle.

### Versions

- Maven/docs: `1.13.0` to `1.14.0`; 201 sealed Maven coordinates, including `io.mango:mango-docs-bundle:1.14.0` and `io.mango.platform.captcha:mango-captcha-api:1.14.0`.
- npm: `@mango/common@2.3.3` to `2.3.4`, `@mango/pmo@1.6.1` to `1.6.2`, `@mango/auth@1.0.44` to `1.0.45`, `@mango/file@1.3.0` to `1.3.1`, `@mango/workflow@1.3.0` to `1.3.1`, `@mango/admin@2.0.11` to `2.0.12`, `@mango/cli@1.4.14` to `1.4.15`, plus the remaining closure packages `@mango/admin-extension@1.1.8`, `@mango/ai@1.2.8`, `@mango/detail@1.1.14`, `@mango/grid-layout@1.0.34`, `@mango/grid-widgets@1.0.40`, `@mango/home@1.0.33`, `@mango/information@1.1.8`, `@mango/rbac@1.3.4`, `@mango/site-shell@2.0.6`, `@mango/system@1.1.6`, `@mango/admin-pages@1.3.4`, `@mango/calendar@1.0.61`, `@mango/cms@1.1.6`, `@mango/job@1.0.54`, `@mango/link@1.0.47`, `@mango/notice@1.0.67`, `@mango/numgen@1.0.62`, `@mango/payment@1.0.53`, `@mango/template@1.0.62`, `@mango/admin-shell@1.1.10`, `@mango/workflow-business-example@1.0.72`.
- Every released npm package takes a patch increment; no minor or major change, and no database, menu, permission, tenant or Maven-plugin contract field is added.

### Published Packages

- Publish all 201 non-application Maven coordinates in release-plan order, including `io.mango.platform.captcha:mango-captcha-{api,core,starter,starter-remote}:1.14.0` and `io.mango:mango-docs-bundle:1.14.0`.
- Publish the 28 npm coordinates in release-plan topology order: `@mango/common@2.3.4`, `@mango/admin-extension@1.1.8`, `@mango/ai@1.2.8`, `@mango/auth@1.0.45`, `@mango/file@1.3.1`, `@mango/detail@1.1.14`, `@mango/grid-layout@1.0.34`, `@mango/grid-widgets@1.0.40`, `@mango/home@1.0.33`, `@mango/information@1.1.8`, `@mango/pmo@1.6.2`, `@mango/rbac@1.3.4`, `@mango/site-shell@2.0.6`, `@mango/system@1.1.6`, `@mango/admin-pages@1.3.4`, `@mango/calendar@1.0.61`, `@mango/cms@1.1.6`, `@mango/job@1.0.54`, `@mango/link@1.0.47`, `@mango/notice@1.0.67`, `@mango/numgen@1.0.62`, `@mango/payment@1.0.53`, `@mango/template@1.0.62`, `@mango/workflow@1.3.1`, `@mango/admin-shell@1.1.10`, `@mango/workflow-business-example@1.0.72`, `@mango/admin@2.0.12`, `@mango/cli@1.4.15`.
- Application fat jars and coordinates outside the sealed plan are excluded.

### Business Impact

- A business frontend that sends a captcha short message must stop treating HTTP `200` as success: read `success` and the business code, and start the countdown only when `captchaKey` is not empty.
- A business backend that needs real short messages can enable Aliyun or Tencent through configuration alone after this batch, instead of writing its own `SmsProvider` bean.
- With `mango.captcha.sms.provider` unset the assembly still uses `DefaultSmsProvider`, whose behaviour matches the previous release, so an unconfigured deployment changes only in that a failure now surfaces as `2410` instead of an empty success.
- No HTTP path, menu, permission code, database migration or tenant model changes in this batch; the only request-level change is the failure response of `POST /auth/captcha/send`.
- `mango-captcha-starter` gains two third-party SDK dependencies; credentials arrive from the deployment environment and a configuration change requires a restart, and one deployment uses one short-message account.

### Upgrade Estimate

- Audience: business applications that upgrade to Maven `1.14.0` and use captcha short messages, plus platform and business frontends consuming `@mango/common@2.3.4`, `@mango/pmo@1.6.2` and `@mango/cli@1.4.15`.
- Engineering Effort: about 0.5 engineer-day to configure a real short-message channel and run one real send, plus about 0.5 engineer-day to switch the frontend success check to the returned `captchaKey`; an application that only upgrades and keeps the default provider needs no code change.
- Execution Window: one release window, preferably overlapping an off-peak period for captcha entry points.
- Service Downtime: one controlled restart to activate new configuration; no planned downtime otherwise.
- Rollback Effort: about 0.5 engineer-day to restore Maven `1.13.0` and `@mango/common@2.3.3`; no data rollback.
- Assumptions: one business application, one short-message account and no custom `SmsProvider` implementation; multi-account tenants and template or qualification review with the provider are outside this estimate.

### Upgrade Notes

- Upgrade Maven by moving the platform BOM or `mango.version` to `1.14.0` and resolving `mango-captcha-starter` again, confirming both short-message SDKs arrive with it.
- Enable one channel: for Aliyun set `mango.captcha.sms.provider=aliyun`, `mango.captcha.sms.template-code` and `mango.captcha.sms.aliyun.access-key-id`, `access-key-secret`, `sign-name`; for Tencent set `mango.captcha.sms.provider=tencent`, `mango.captcha.sms.template-code` and `mango.captcha.sms.tencent.secret-id`, `secret-key`, `sign-name`, `sdk-app-id`. Inject credentials through environment placeholders and keep `provider=default` to disable short messages.
- Frontend: upgrade `@mango/common` to `2.3.4`, and treat a non-empty `captchaKey` as success while mapping the failure code to its message.
- Governance: after `mango-pmo@1.6.2`, re-synchronise the business baseline with `node mango-business-starter/scripts/sync-pmo-baseline.mjs --write`, and after `@mango/cli@1.4.15` regenerate or upgrade project templates.
- An existing custom `SmsProvider` implementation still takes precedence over the built-in channels and needs no migration.

### Verification

- `mango release prepare` seals 28 npm packages and 201 Maven coordinates under one prepared candidate and runs one mixed consumer against the sealed files.
- The captcha modules run 105 tests with zero failures — `mango-captcha-core` 44 and `mango-captcha-starter` 61 — including provider and sender tests that cover missing credentials, missing template code, a provider failure response and the conditional assembly branches.
- The CI `java` job runs 61 captcha tests through `Run tests for directly modified modules`, and the required workflow contract sentinel and the other required checks pass.
- The frontend `SmsCaptcha.spec.ts` runs three tests covering an empty key and a rejected request.
- Unverified: a real Aliyun or Tencent gateway send is NOT verified — this batch had no test account for either provider, the SDK clients are mocked in every test, and real API calls, real failure-code mapping and signature or template-reporting matching have not been exercised against the vendors. Before first use in a target environment, run one real send with production credentials and a reported template, and confirm the failure mapping and the log fields.
- Local static analysis: the PMD rule set `pmd-mango.xml` is generated by CI, so PMD was not executed locally and the static-analysis verdict is taken from the CI `Java gates` run.

### Rollback

- Restore Maven `1.13.0`, `@mango/common@2.3.3`, `@mango/pmo@1.6.1` and `@mango/cli@1.4.14`, then rebuild and redeploy; no database change needs reverting.
- To disable only the channel, set `mango.captcha.sms.provider=default` or remove the credentials and restart, returning to a failing send that reports `2410`.
- Published Maven and npm coordinates are immutable: never overwrite or re-upload a version, and publish a following version instead.

## v2026.11.17-maven-1.13.0-task-multi-filter-contract-gate-release - Mango Maven/docs 1.13.0 多业务类型过滤与契约哨兵门禁 - 2026-11-17

Status: `PUBLISHED_AND_VERIFIED`. Release plan digest `840294e93d0354e2943b85fc715a91cdd7f321893f12bb38af4be9a90681ab2a`; prepared candidate `18f1ef7d4036bc611c859fc179ef2ef28e5e102be4d88d8b6148d2870c10e6c7` completed publication and consume verification for `@mango/pmo@1.6.1`, `@mango/cli@1.4.14` and 201 Maven coordinates. Tag and GitHub Release were created and verified.

### Pull Requests

- Added: [PR #1296](https://github.com/HardyDou/mango/pull/1296) lets one task page answer for several business types in a single request: `WorkflowTaskBusinessPageQuery` gains the optional `businessTypes` and `processDefinitionKeys` multi-value filters, both mapper statements share one business-type fragment so `total` and rows cannot disagree, and attribute filters now follow the same business-type choice instead of the single value. Packages: the complete Maven/docs `1.13.0` tuple including `io.mango.platform.workflow:mango-workflow-{api,core,starter,starter-remote}:1.13.0` and `io.mango:mango-docs-bundle:1.13.0`, plus `@mango/pmo@1.6.1` and the generated `@mango/cli@1.4.14` closure. Business Adaptation: optional; callers that pass a single `businessType` keep the exact `1.12.0` behaviour, and only a workbench that must list several business types at once needs the new lists.
- Fixed: [PR #1299](https://github.com/HardyDou/mango/pull/1299) recomputed the workflow public-API and HTTP contract fingerprints that `1.12.0` left stale after the task release and reassign endpoints landed, printed the paste-ready fingerprint in the failure message, and added the `workflow_contract` job so `mango-workflow-starter` tests finally run in the required check instead of silently executing zero tests. Packages: the complete Maven/docs `1.13.0` tuple, `@mango/pmo@1.6.1` for the new gate rule, and the generated `@mango/cli@1.4.14` closure. Business Adaptation: none at runtime; a business project that runs the bundled PMO check gets the stricter gate wording and must keep its contract sentinel green the documented way.
- Changed: [PR #1291](https://github.com/HardyDou/mango/pull/1291) closed out the previous `1.12.0` batch by recording the published coordinates in `CHANGELOG.md` and `mango-ui/.changeset/release-baseline.json` and removing the consumed Changeset. Packages: repository release bookkeeping only. Business Adaptation: none.

### Added

- `WorkflowTaskBusinessPageQuery.businessTypes`: an optional list of up to twenty business types; when it is not empty it becomes `and a.business_type in (...)`, so one request returns project admission, compliance review and contract review tasks in one page with one total.
- `WorkflowTaskBusinessPageQuery.processDefinitionKeys`: an optional list of up to one hundred process definition keys, rendered as `and a.process_definition_key in (...)`, so a workbench can restrict a business type to specific processes.
- One shared mapper fragment applies the business-type condition to the task filter and to the `workflow_business_apply_attribute` subquery, so `applyAttributeFilters` keeps working when a list of business types is queried.
- A CI job `workflow_contract` that executes the whole `mango-workflow-starter` test module with Surefire 3.2.5 and feeds its result into the aggregate `pmo-doc-check` check.
- A four-dimension filter table in the business integration guide that separates business type, process definition key, node definition key and business key, plus a note to display the returned `processKey` and `processName` instead of a domain-level business type.

### Fixed

- The task page attribute filter no longer silently returns nothing when several business types are queried, because the attribute subquery follows the same business-type choice as the task filter.
- `countTasks` and `selectTasks` cannot diverge for a multi-business-type query, because both include the same business-type fragment.
- The workflow contract sentinel no longer reports a stale expected fingerprint: it prints the actual public-API or HTTP fingerprint with the instruction to update the constant only for an intentional contract change.
- A workflow starter test failure is now visible in the required check; before this batch the module's sixty-three tests ran zero times under the reactor's Surefire 2.17 binding while the build reported success.
- An empty `businessTypes` or `processDefinitionKeys` list no longer risks an invalid `in ()` statement; the mapper falls back to the `1.12.0` equality clause or omits the condition.

### Changed

- `businessType` is no longer required at bean-validation level: the service rejects a query only when both `businessType` and `businessTypes` are absent, and it keeps the same `业务类型不能为空` message. Callers that already send `businessType` see no behavioural change.
- When both `businessType` and `businessTypes` are present, the list wins and the single value is ignored; this precedence is documented in the API Javadoc, the module README and the business integration guide.
- `@mango/pmo@1.6.1` records the workflow contract sentinel gate in `rules/05-ai-delivery-quality.md` and refreshes `rules/index.json`; the business PMO baseline projection is synchronised with the same content.
- `mango-docs/guides/operations/mango-1.12.0-to-1.13.0-upgrade.md` is generated from this sealed plan and published with the docs bundle.

### Versions

- Maven/docs: `1.12.0` to `1.13.0`; 201 sealed Maven coordinates, including `io.mango:mango-docs-bundle:1.13.0` and `io.mango.platform.workflow:mango-workflow-api:1.13.0`.
- npm: `@mango/pmo@1.6.1` and `@mango/cli@1.4.14`; no other npm package is republished because no `@mango/*` frontend source changed in this batch.
- Exactly sealed topology, dependency order and checksums come from `mango-ui/.changeset/release-plan.json`.

### Published Packages

- Publish all 201 non-application Maven coordinates in release-plan order.
- Publish `@mango/pmo@1.6.1` for the delivered rule and `@mango/cli@1.4.14` as the generated compatibility closure.
- Application fat jars and coordinates outside the sealed plan are excluded; the `@mango/*` frontend packages keep their `1.12.0` batch versions.

### Business Impact

- A workbench that must show several business types at once can now issue one request, read one `total` and page once, instead of merging several responses in memory or normalising every business type into a domain-level value and backfilling history.
- Callers that page a single business type need no code change: `businessType` alone produces the same SQL and the same response as `1.12.0`, which is asserted by a generated-SQL regression test.
- A business application whose workbench only filters one business type, including the current `mango-baohan-risk` issue #189 scope, does not need `1.13.0`; the single-value contract in `1.12.0` already covers it and this batch only fixes the ability to aggregate and the CI gate.
- No HTTP path, menu, permission code, database migration or configuration key is added or removed; the change is two optional request fields plus one relaxed validation rule.
- A business repository that runs the bundled PMO check receives the stricter contract-sentinel wording from `@mango/pmo@1.6.1`; the check itself still only fails on an unintended public-surface drift.

### Upgrade Estimate

- Audience: business applications that aggregate several business types or several process definitions in one workbench, and PMO consumers that want the contract-sentinel gate wording; single-business-type consumers may stay on `1.12.0`.
- Engineering Effort: 0.5 engineer-day per consumer that adopts the multi-value filters, including the request change, the display-column decision for `processKey` and `processName`, and one regression pass over the single-value path.
- Execution Window: 1 hour per consumer including one backend restart and one pass over a workbench page that mixes at least two business types.
- Service Downtime: one controlled backend restart window; no Flyway migration runs in this batch, and the previous `V6` snapshot columns stay as they are.
- Rollback Effort: 0.25 engineer-day per consumer to restore the complete Maven `1.12.0` tuple, `@mango/pmo@1.6.0` and `@mango/cli@1.4.13`, and to switch any list-shaped request back to a single `businessType`.
- Assumptions: consumers already run the `1.12.0` tuple, query the task page through `POST /workflow/tasks/page-by-business-key`, and hold `workflow:task:list` (plus `workflow:task:all` when they use the all scope).

### Upgrade Notes

1. Upgrade the complete Mango Maven/docs tuple from `1.12.0` to `1.13.0`; do not update only one workflow module or only one starter.
2. Keep sending `businessType` for a single-type page. The generated SQL and the response are byte-compatible with `1.12.0`, so no business code change is required and no behavioural regression is expected.
3. To aggregate several business types, send `businessTypes` and drop `businessType`, or keep both knowing that the list wins; send at most twenty business types and at most one hundred process definition keys per request.
4. When both `businessTypes` and `processDefinitionKeys` are present the conditions intersect, so a task must match one business type and one process definition in the same request.
5. Show the returned `processKey` or `processName` on the list column when a page mixes business types; a domain-level business type loses the distinction that the aggregate page is meant to show.
6. Upgrade CLI and PMO consumers to `@mango/cli@1.4.14` and `@mango/pmo@1.6.1` when the CLI, the PMO check or a generated business project is used; the `@mango/*` frontend packages keep their `1.12.0` versions.

### Verification

- The workflow core suite runs 254 tests with zero failures and four skipped, including new mapper integration tests that assert the `1.12.0` equality SQL for a single business type, correct totals and paging for a `businessTypes` list, a `processDefinitionKeys`-only filter, the intersection of both filters, the attribute filter across business types, and an empty list that produces no invalid SQL.
- The workflow starter suite runs 63 tests with zero failures, including the recomputed public-API and HTTP contract fingerprints and the validation-inheritance test for a list-only request.
- The changed-module architecture and Java quality gate reports `PASS` with zero new issues against the `ed6cf66d7` baseline, and `mvn verify` on the three workflow modules builds successfully with Checkstyle, PMD and SpotBugs clean.
- The docs gates pass: module README audit, README source facts, business integration guides, capability docs governance and governance intent.
- `catalog:check` reports a consistent Catalog projection on the source commit, and the release plan re-computes 201 Maven coordinates plus the `@mango/pmo` and `@mango/cli` closure with matching topology.
- `mango release prepare` builds once, seals every JAR, docs bundle, tarball and source archive under one prepared candidate id, and runs a mixed consumer against the sealed files and the consume registry.

### Rollback

- Restore the complete Maven `1.12.0` tuple together with `@mango/pmo@1.6.0` and `@mango/cli@1.4.13`; do not patch a single workflow module.
- Remove any `businessTypes` or `processDefinitionKeys` argument from business requests before the downgrade, otherwise the `1.12.0` server ignores the unknown fields and silently returns only the single `businessType` slice.
- No database rollback is required: the batch adds no migration and no column.
- The relaxed `businessType` validation reverts with the code, so a caller that only sent `businessTypes` must restore the single-value field deliberately.

## v2026.11.16-maven-1.12.0-task-release-facts-release - Mango Maven/docs 1.12.0 task release facts - 2026-11-16

Status: `PUBLISHED_AND_VERIFIED`. Release plan digest `d0a8a4472889df08b49ac4fa84b0f09fefb57a3a6ce51349eafddfa67a583d87`; prepared candidate `dc93111111e64181f9fe04c88efd89fbac53195d4d44ed1b02af2aad57d6a5f7` completed publication and consume verification for `@mango/cli@1.4.13` and 201 Maven coordinates. Tag and GitHub Release were created and verified.

### Pull Requests

- Added: [PR #1287](https://github.com/HardyDou/mango/pull/1287) separates "is this task releasable" (a task fact) from "may the caller release it" (a function permission): `WorkflowTaskVO` gains `releasable` and `releaseBlockedReason`, `unclaimable` becomes a derived deprecation, and the business task page `POST /workflow/tasks/page-by-business-key` finally returns real `assignSource`, `claimTime`, `claimStatus` and `claimable` values instead of constant placeholders. Packages: the complete Maven/docs `1.12.0` tuple including `io.mango.platform.workflow:mango-workflow-{api,core,starter,starter-remote}:1.12.0` and `io.mango:mango-docs-bundle:1.12.0`, plus the generated `@mango/cli@1.4.13` closure. Business Adaptation: switch business pages from `unclaimable` to `releasable` plus a permission check, render `releaseBlockedReason` directly, and re-check any page that relied on `unclaim` or `reassign` being assignee-only.
- Changed: [PR #1285](https://github.com/HardyDou/mango/pull/1285) closed out the previous `1.11.0` batch by recording the published coordinates in `CHANGELOG.md` and `mango-ui/.changeset/release-baseline.json` and removing the consumed Changeset. Packages: repository release bookkeeping only. Business Adaptation: none.

### Added

- `WorkflowTaskVO.releasable`, the task-side answer to "can this task go back to the candidate pool", computed from the recorded assignee source only and therefore identical for every caller.
- `WorkflowTaskVO.releaseBlockedReason`, the task-side reason a release is refused, so a business page no longer rebuilds the text from `assignSource`.
- The task page response now carries `assignSource`, `claimTime`, `claimStatus` and `claimable` for every row, so a page of fifty rows needs zero extra `taskRuntimeApi.detail` calls.
- `claimTime` falls back to the business snapshot claim time when Flowable has no `CLAIM_TIME_`, which is the case for platform dispatches.
- HTTP contract coverage for the release facts on the task page and a tenant integration test for the task history mapper.

### Fixed

- A completed or cancelled task no longer reports `claimable: true` only because its historical candidate links still mention the caller; `claimable` is now gated on `pending` like `releasable`.
- A business task list no longer shows `unclaimable: false` and `assignSource: null` for every row.
- `claimStatus` now matches the detail endpoint: a pending task with no candidate links is `NONE` instead of `UNCLAIMED`.
- `countTasks` and `selectTasks` share one `from` clause, so `total` and `rows` cannot diverge when the snapshot table holds more than one row for a task id.
- An administrator holding `workflow:task:reassign` can load the assignee option list for a task they neither own nor could claim.

### Changed

- `POST /workflow/tasks/unclaim` and `POST /workflow/tasks/unclaim-result` no longer require the caller to be the current assignee; they validate the task side only (an assignee plus a releasable source) and leave "who may call" to the `workflow:task:unclaim` permission point. The `UNCLAIM` record keeps `originalAssignee` for audit.
- `POST /workflow/tasks/reassign` drops the hard-coded `admin` user name and is bounded by the `workflow:task:reassign` permission point; `pool=true` shares the same releasable source whitelist as a release.
- `WorkflowTaskVO.unclaimable` is marked `@Deprecated` and stays equivalent to `releasable && current user is the assignee` for one release.
- The non-application Maven/docs tuple advances from `1.11.0` to `1.12.0` with 201 coordinates because the workflow module gains two public response fields and changes two response semantics; `@mango/cli` advances from `1.4.12` to `1.4.13` as the generated compatibility closure, and no other npm package is republished.
- `@mango/pmo` is unchanged because no PMO rule, contract, Agent, template or shipped Skill changed in this batch.
- Flyway `V6` from `1.11.0` still does not backfill historical rows: a task that was already in flight at upgrade time reports `assignSource: null` and `releasable: false` until its next runtime action rewrites the snapshot.

### Versions

- Maven/docs: `1.11.0` to `1.12.0`; 201 sealed Maven coordinates, including `io.mango:mango-docs-bundle:1.12.0` and `io.mango.platform.workflow:mango-workflow-core:1.12.0`.
- npm: `@mango/cli@1.4.13`; no other npm package is republished because no frontend source changed in this batch.
- Exactly sealed topology, dependency order and checksums come from `mango-ui/.changeset/release-plan.json`.

### Published Packages

- Publish all 201 non-application Maven coordinates in release-plan order.
- Publish `@mango/cli@1.4.13` as the generated compatibility closure.
- Application fat jars and coordinates outside the sealed plan are excluded; the `@mango/*` frontend packages keep their `1.11.0` batch versions.

### Business Impact

- A business page decides the release action from the row it already has: render the button when `releasable` is true and the caller holds `workflow:task:unclaim`, optionally tightening to `assigneeId == current user` on a "my tasks" page.
- Release refusal reasons come from `releaseBlockedReason` instead of a locally rebuilt mapping, so a new assignee source cannot silently produce the wrong sentence.
- Any approval user holding `workflow:task:unclaim` can release another user's task by design; the release dialog must warn the operator and the audit trail is `workflow_task_record.originalAssignee`.
- Completed and cancelled rows can no longer show a claim action, which removes a class of "button present but always fails" reports.
- No HTTP path, menu or permission code is added or removed; only the request contract of `unclaim` / `reassign` loosens and two response fields appear.

### Upgrade Estimate

- Audience: Mango backend consumers that render release or reassign actions on a workflow task, and business applications that page tasks by business key.
- Engineering Effort: 0.5 engineer-day per consumer to upgrade the tuple, switch `unclaimable` to `releasable` plus a permission check and re-test the release and reassign dialogs.
- Execution Window: 1 hour per consumer including backend restart and one pass over a list mixing self-claimed, platform-dispatched and process-defined tasks.
- Service Downtime: one controlled backend restart window; no migration runs in this batch because the columns already ship with `1.11.0`.
- Rollback Effort: 0.25 engineer-day per consumer to restore the complete Maven `1.11.0` tuple and `@mango/cli@1.4.12`; the snapshot columns stay because `1.11.0` owns them.
- Assumptions: consumers already run the `1.11.0` tuple with Flyway `V6` applied, and grant `workflow:task:unclaim` / `workflow:task:reassign` only to roles that may act on other users' tasks.

### Upgrade Notes

1. Upgrade the complete Mango Maven/docs tuple from `1.11.0` to `1.12.0`; do not update only one starter or module.
2. Replace `unclaimable` with `releasable` in business pages and add the permission check, unless the page is a personal "my tasks" page, where `unclaimable` stays correct for one release.
3. Show `releaseBlockedReason` as-is when `releasable` is false; do not map `assignSource` to text locally.
4. Review who holds `workflow:task:unclaim` and `workflow:task:reassign`: the platform no longer checks that the caller is the assignee, so a broadly granted permission means every approver can release someone else's task.
5. Keep treating a null `assignSource` on an in-flight task as "not releasable yet"; the next claim, dispatch, transition or release action rewrites the snapshot.
6. Upgrade CLI consumers to `@mango/cli@1.4.13` when the CLI is used; the frontend packages stay on the `1.11.0` batch versions.

### Verification

- The workflow core suite runs 244 tests (0 failures, 4 skipped) covering the release facts on both the detail and the business page paths, the `pending` gate on `claimable`, the mapper row-count parity and the admin assignee option list.
- `WorkflowTaskReleaseFactsHttpContractTest` pins the request and response contract of the release endpoints; `WorkflowTaskHistoryTenantIntegrationTest` covers the snapshot join under a tenant filter.
- `mango check` with the bundled Checkstyle and PMD rulesets reports zero new issues against the `1.11.0` baseline.
- `catalog:check` reports a consistent Catalog projection on the source commit, and the release plan re-computes 201 Maven coordinates plus the single-package npm closure with matching topology.
- `mango release prepare` builds once, seals every JAR, docs bundle, tarball and source archive under one prepared candidate id, and runs a mixed consumer against the sealed files and the consume registry.

### Rollback

- Restore the complete Maven `1.11.0` tuple and `@mango/cli@1.4.12`; do not patch a single module.
- Keep the snapshot columns and their data: `1.11.0` owns `assign_source` and `claim_time` and ignores nothing.
- Restore `unclaimable` as the only release predicate in business pages if they were changed in the same release, otherwise the release action disappears.
- The loosened `unclaim` / `reassign` contract reverts with the code, so a permission that was narrowed during the upgrade has to be re-widened deliberately.

## Unreleased - workflow task release facts (Issue #1286)

Status: `IN_DEVELOPMENT`. The platform now reports task-side release facts and leaves "who may release" to the caller's permission point.

### Added

- `WorkflowTaskVO.releasable`: whether the task can be put back into its candidate pool right now. It depends only on the task (`assignee` present and `assignSource` is `SELF_CLAIM` or `AUTO_ASSIGN`), so every caller sees the same value.
- `WorkflowTaskVO.releaseBlockedReason`: the task-side reason when the task has an assignee but cannot be released; `null` when it is releasable or has no assignee. `WorkflowTaskAssigneeSource.UNKNOWN_SOURCE_REASON` covers snapshots whose source cannot be resolved.

### Changed

- `POST /workflow/tasks/page-by-business-key` now fills the user-state fields instead of leaving them at their defaults: `claimable` is computed from the candidate identity links against the caller, `assignSource` comes from the business task snapshot, `claimTime` falls back to the snapshot claim time when Flowable has none, and `claimStatus` reports `NONE` for an unclaimed task without candidates, matching the task detail endpoint.
- The task query `left join`s `workflow_business_apply_current_task` on `task_id` (the snapshot holds exactly one row per task), so row counts and pagination are unchanged.
- `POST /workflow/tasks/unclaim` no longer requires the caller to be the current assignee. The platform validates only the task side: an assignee exists and the assignee source is releasable. Who may call it is decided by the `workflow:task:unclaim` permission point.
- `POST /workflow/tasks/reassign` drops the hardcoded `admin` username check. Giving the task to a person is limited by the `workflow:task:reassign` permission point, and `pool=true` shares the same source whitelist as release. `GET /workflow/tasks/assignee-options` likewise no longer depends on that username.

### Deprecated

- `WorkflowTaskVO.unclaimable` is deprecated in favour of `releasable` plus `assigneeId`; it keeps its previous meaning ("releasable and assigned to the caller") for one release. `WorkflowBusinessApplyCurrentTaskVO.unclaimable` is unchanged.

### Business Adaptation

- Render the release button from `releasable` and the permission point, not from `unclaimable`; show `releaseBlockedReason` as the disabled tooltip.
- Replace per-row `taskRuntimeApi.detail` calls on business pages with the fields returned by `page-by-business-key`.
- Because the platform no longer checks the caller, holders of `workflow:task:unclaim` can release tasks assigned to others; the `UNCLAIM` audit record keeps `originalAssignee` for that case.

### Verification

- `mango-workflow-core`: 243 tests, 0 failures, 4 skipped, including new mapper-join, runtime-release and business-page unit cases.
- `mango-workflow-starter`: `WorkflowTaskReleaseFactsHttpContractTest` covers `releasable`, `releaseBlockedReason`, `claimStatus=NONE` and the detail endpoint over HTTP JSON.
- Known pre-existing failure, unrelated to this change: `WorkflowApiSurfaceContractTest` golden fingerprints no longer match on this machine on a clean `main` as well (`649612f3...` vs `053297d7...`, `32e55a00...` vs `277ab3b8...`).

### Out of Scope

- Data-scope based release permission, `ORG` scope for the task page, `latestOnly` for the business page, and the `mango-ui` task detail view still reading `unclaimable`.

## v2026.11.15-maven-1.11.0-business-apply-release-eligibility-release - Mango Maven/docs 1.11.0 business apply release eligibility release - 2026-11-15

Status: `PUBLISHED_AND_VERIFIED`. Release plan digest `1058552ec1a8f541c48f441bae5180c6c2227e48070ddf40f0307c45bab9c774`; prepared candidate `d49e276db5bf80164603e60594f1f9fa373bd6f1a3321f88c98be3336bd058d1` completed publication and consume verification for `@mango/cli@1.4.12` and 201 Maven coordinates. Tag and GitHub Release were created and verified.

### Pull Requests

- Added: [PR #1283](https://github.com/HardyDou/mango/pull/1283) The business apply list can now decide whether the current task is releasable from the task snapshot itself: `WorkflowBusinessApplyCurrentTaskVO` gains `unclaimable`, `assignSource` and `claimTime` with the same meaning as on `WorkflowTaskVO`, so a page of twenty to fifty rows no longer needs one `taskRuntimeApi.detail` call per row. Packages: the complete Maven/docs `1.11.0` tuple including `io.mango.platform.workflow:mango-workflow-{api,core,starter,starter-remote}:1.11.0` and `io.mango:mango-docs-bundle:1.11.0`, plus the generated `@mango/cli@1.4.12` closure. Business Adaptation: apply Flyway `V6`, upgrade the tuple, and switch business pages from per-row detail calls to the snapshot fields; no HTTP path, permission code or `claimStatus` meaning changes.
- Changed: [PR #1281](https://github.com/HardyDou/mango/pull/1281) closed out the previous `1.10.0` batch by recording the published coordinates in `CHANGELOG.md` and `mango-ui/.changeset/release-baseline.json` and removing the consumed Changeset. Packages: repository release bookkeeping only. Business Adaptation: none.

### Added

- `WorkflowBusinessApplyCurrentTaskVO.unclaimable`, `.assignSource` and `.claimTime`, assembled by the single `toTaskVo` path so apply paging, progress, handling result, start result and event payloads all expose the same values as `WorkflowTaskVO`.
- `assign_source` and `claim_time` columns on the current-task snapshot, with `claim_time` preferring the Flowable claim time and falling back to the task arrival time.
- `unclaimable` is computed per request for the current user and is never persisted, so a stored snapshot cannot grant another user a release permission.
- Flyway `V6` adds the two columns idempotently through `information_schema` detection with `PREPARE`/`EXECUTE`, so a database that already patched the columns stays upgradable.

### Fixed

- A business list can distinguish "claimed by me", "dispatched by the platform" and "specified by the process definition" without extra calls, because the snapshot now carries the assignee source instead of only `claimStatus`.
- A row whose assignee source is unknown is reported as not releasable instead of being treated as releasable by default.

### Changed

- The non-application Maven/docs tuple advances from `1.10.0` to `1.11.0` with 201 coordinates because the workflow module gains three public response fields plus a migration; `@mango/cli` advances from `1.4.11` to `1.4.12` as the generated compatibility closure, and no npm package is republished.
- `@mango/pmo` is unchanged because no PMO rule, contract, Agent, template or shipped Skill changed in this batch.
- Release rejection keeps returning `417013` from the HTTP adapter and `3663` from the service, and `claimStatus` keeps its previous values, so existing business conditions stay valid.

### Versions

- Maven/docs: `1.10.0` to `1.11.0`; 201 sealed Maven coordinates, including `io.mango:mango-docs-bundle:1.11.0` and `io.mango.platform.workflow:mango-workflow-core:1.11.0`.
- npm: `@mango/cli@1.4.12`; no other npm package is republished because no frontend source changed.
- Exact topology, dependency order and checksums are generated in `mango-ui/.changeset/release-plan.json`.

### Published Packages

- Publish all 201 non-application Maven coordinates in release-plan order.
- Publish `@mango/cli@1.4.12` as the generated compatibility closure.
- Application fat jars and coordinates outside the sealed plan are excluded; the `@mango/*` frontend packages keep their `1.10.0` batch versions.

### Business Impact

- A business list page renders the release action from data it already loaded, so a page of fifty rows no longer issues fifty extra task detail requests.
- The release action appears only for the handler who may release, because `unclaimable` is calculated per request for the current user rather than stored.
- A row whose assignee source cannot be resolved shows no release action, which prevents a failed click that ends in `3663`.
- No HTTP interface, permission code, menu or `claimStatus` value changes; only the response payload grows.

### Upgrade Estimate

- Audience: Mango backend consumers that render the current task on a business apply list, progress page or event consumer.
- Engineering Effort: 0.25 engineer-day per consumer to upgrade the tuple, apply the migration and replace per-row detail calls with the snapshot fields.
- Execution Window: 1 hour per consumer including backend restart and a list page check with mixed claimed and dispatched tasks.
- Service Downtime: one controlled backend restart window; the migration only adds two nullable columns and does not backfill.
- Rollback Effort: 0.25 engineer-day per consumer to restore the complete Maven `1.10.0` tuple and `@mango/cli@1.4.11`; the two columns can stay because `1.10.0` ignores them.
- Assumptions: consumers run MySQL 8 or a compatible engine with the Mango Flyway history, and have a business list that shows the current task of an apply.

### Upgrade Notes

1. Upgrade the complete Mango Maven/docs tuple from `1.10.0` to `1.11.0`; do not update only one starter or module.
2. Let Flyway `V6` run during startup; it detects existing columns through `information_schema` and does not backfill historical rows.
3. Upgrade CLI consumers to `@mango/cli@1.4.12` when the CLI is used; the frontend packages stay on the `1.10.0` batch versions.
4. Replace `taskRuntimeApi.detail` calls that only decided release visibility with the snapshot fields `unclaimable`, `assignSource` and `claimTime`.
5. Treat a missing or unknown `assignSource` as not releasable, and keep the existing `3663` handling for a rejected release.
6. Verify one list page that mixes a self-claimed task, a platform-dispatched task and a process-definition task before production rollout.

### Verification

- The workflow module test suite covers the snapshot assembly for all five return points, the per-request `unclaimable` calculation and the fallback of `claim_time` to the task arrival time.
- The `V6` migration is idempotent: a database that already has the columns skips the `ALTER` statements through the `information_schema` check.
- `catalog:check` reports a consistent Catalog projection on the source commit, and the release plan re-computes 201 Maven coordinates plus the single-package npm closure with matching topology.
- `mango release prepare` builds once, seals every JAR, docs bundle, tarball and source archive under one prepared candidate id, and runs a mixed consumer against the sealed files and the consume registry.

### Rollback

- Restore the complete Maven `1.10.0` tuple and `@mango/cli@1.4.11`; do not patch a single module.
- Keep the `V6` columns: `1.10.0` ignores them, so a code rollback does not require dropping them.
- Restore the per-row `taskRuntimeApi.detail` call in business pages if they were changed in the same release, otherwise the release action disappears from the list.
- Historical snapshot rows keep their values; only newly written rows populate `assign_source` and `claim_time`.

## v2026.11.15-maven-1.10.0-task-release-actions-release - Mango Maven/docs 1.10.0 task release and reassign release - 2026-11-15

Status: `PUBLISHED_AND_VERIFIED`. Release plan digest `8175b76a8e2510dccbfd9a08b91fcc5007edbe2fdcd397caa7110b5a5b008775`; prepared candidate `fa3b26cef4505a1f9a4d6bf827f3e8d6625783ab298e1fae15e1f9db214241e7` completed publication and consume verification for 5 npm packages (`@mango/workflow@1.3.0` through `@mango/cli@1.4.11`) and 201 Maven coordinates. Tag and GitHub Release were created and verified.

### Pull Requests

- Added: [PR #1276](https://github.com/HardyDou/mango/pull/1276) Platform-dispatched tasks can now be released back to the candidate pool by their own handler, and flow administrators can reassign a task or recycle it into the pool. The assignee source becomes an explicit task fact, so release authorization no longer relies on Flowable `claim_time_`. Packages: the complete Maven/docs `1.10.0` tuple including `io.mango.platform.workflow:mango-workflow-{api,core,starter,starter-remote}:1.10.0` and `io.mango:mango-docs-bundle:1.10.0`, plus `@mango/workflow@1.3.0`, `@mango/admin-shell@1.1.9`, `@mango/workflow-business-example@1.0.71`, `@mango/admin@2.0.11` and the generated `@mango/cli@1.4.11`. Business Adaptation: upgrade the tuple, then verify one claim, one release and one administrative reassign on a test process; no database migration is required.
- Added: [PR #1277](https://github.com/HardyDou/mango/pull/1277) Administrators can now recycle another handler's platform-dispatched task into the candidate pool, which covers a handler who is on leave or has left the project, while self-service release stays limited to the task owner and the source whitelist is unchanged. Packages: the complete Maven/docs `1.10.0` tuple plus the npm closure listed in the previous entry. Business Adaptation: upgrade the tuple; business pages that surface task actions should show the administrator reassign entry only through the `workflow:task:reassign` permission.
- Fixed: [PR #1279](https://github.com/HardyDou/mango/pull/1279) The remote file adapter now declares the `updateMetadata` endpoint that `FileApi` and `FileController` already exposed, so the Feign client and the controller return the same endpoint set. Packages: the complete Maven/docs `1.10.0` tuple including `io.mango.platform.file:mango-file-starter-remote:1.10.0`, plus the generated `@mango/cli@1.4.11` closure. Business Adaptation: upgrade the tuple; consumers that update file metadata over the remote starter get a working endpoint instead of a missing mapping.
- Changed: [PR #1278](https://github.com/HardyDou/mango/pull/1278) Frontend package source changes now run a real JavaScript gate in CI, and the workflow skill release declaration moves to `minor` because the batch adds public fields, request wrappers and a designer action switch. Packages: the npm closure above, driven by `@mango/workflow@1.3.0`. Business Adaptation: none beyond upgrading the closure; the CI change affects the Mango repository only.
- Changed: [PR #1274](https://github.com/HardyDou/mango/pull/1274) closed out the previous `1.9.1` batch by recording published coordinates in `CHANGELOG.md` and `mango-ui/.changeset/release-baseline.json`. Packages: repository release bookkeeping only. Business Adaptation: none.

### Added

- Task release: a handler can return a self-claimed or platform-dispatched task to the node candidate pool. The release clears the assignee, rebuilds the current candidates from the node configuration, writes the `mangoReleasedToPool` marker and leaves multi-instance sub-tasks and approval counting untouched.
- Task reassign: `POST /workflow/tasks/reassign` moves a task to a chosen handler or recycles it into the candidate pool; flow administrators use it when the current handler cannot act, and the permission code is `workflow:task:reassign`.
- Assignee options: `GET /workflow/tasks/assignee-options` returns the node's current candidate members so transfer and reassign pick a valid target instead of free text.
- `WorkflowTaskVO.assignSource` exposes how the current assignee was produced, and the designer gains a per-node release switch that is on by default.
- New workflow codes: `3662` task not assigned, `3663` release not supported for this source, `3664` invalid reassign or transfer target, `3665` no permission to reassign.

### Fixed

- A platform-dispatched task no longer reports "already claimed" on release and then "not claimed from the candidate pool" on unclaim; the release path is authorized by the recorded assignee source instead of the engine claim time.
- A released task is not dispatched again by runtime advancement, while a task created when the node is entered again still follows the node's auto-assignment strategy.
- The platform `ASSIGNEE_` value is written as the login name with a user-id fallback, so one field no longer mixes user ids and login names; existing rows stay readable because the read side accepts both forms.
- Transfers and reassigns reject a target that is missing, disabled or outside the current tenant, instead of writing an unresolvable assignee.
- The remote file adapter declares the `updateMetadata` mapping, so `FileApi`, `FileController` and the Feign client expose the same endpoints.

### Changed

- The non-application Maven/docs tuple advances from `1.9.1` to `1.10.0` with 201 coordinates because the workflow module gains two public endpoints, a public enum, a task view field and new business codes, and the file remote starter gains a Feign mapping.
- npm advances `@mango/workflow` `1.2.1` to `1.3.0` for the new task actions and view field; `@mango/admin-shell`, `@mango/workflow-business-example` and `@mango/admin` advance by a patch through the exact-version closure, and `@mango/cli` advances from `1.4.10` to `1.4.11`.
- `@mango/pmo` is unchanged because no PMO rule, contract, Agent, template or shipped Skill changed in this batch.
- Candidate-group nodes keep their `1.9.0` behavior for task counting; this batch only changes who may release or reassign an assigned task.

### Versions

- Maven/docs: `1.9.1` to `1.10.0`; 201 sealed Maven coordinates, including `io.mango:mango-docs-bundle:1.10.0` and `io.mango.platform.workflow:mango-workflow-core:1.10.0`.
- npm: `@mango/workflow@1.3.0`, `@mango/admin-shell@1.1.9`, `@mango/workflow-business-example@1.0.71`, `@mango/admin@2.0.11`, `@mango/cli@1.4.11`.
- Exact topology, dependency order and checksums are generated in `mango-ui/.changeset/release-plan.json`.

### Published Packages

- Publish all 201 non-application Maven coordinates in release-plan order.
- Publish the five sealed npm tarballs in plan order: `@mango/workflow@1.3.0`, `@mango/admin-shell@1.1.9`, `@mango/workflow-business-example@1.0.71`, `@mango/admin@2.0.11`, `@mango/cli@1.4.11`.
- Application fat jars and coordinates outside the sealed plan are excluded; the remaining `@mango/*` frontend packages keep their `1.9.0` batch versions.

### Business Impact

- A task that the platform dispatched to a specific handler can be returned to the pool by that handler when the work does not belong to them, without asking an administrator to delete or recreate the task.
- When the handler is on leave, transferred or has left, an administrator can move the task to a replacement or recycle it into the pool, so an approval no longer stalls on an absent person.
- The approval timeline and record lists attribute platform dispatch to the real handler, so filtering by handler returns the steps that person actually owns.
- Two permission boundaries stay explicit: self-service release requires the caller to be the current handler and the assignee source to be self-claim or platform dispatch, while administrative reassign requires the `workflow:task:reassign` permission.
- No database migration, menu or configuration change is required; released tasks keep their record rows and the pool state is stored as a task variable.

### Upgrade Estimate

- Audience: Mango backend consumers using workflow auto assignment, claim, release, transfer or reassign, and consumers of the five npm packages in the sealed closure.
- Engineering Effort: 0.5 engineer-day per consumer to upgrade the tuple, wire the new task actions into the business pages and verify one release plus one reassign.
- Execution Window: 2 hours per consumer including backend restart, one claim, one release, one reassign and one timeline check.
- Service Downtime: one controlled backend restart window; no database migration is required.
- Rollback Effort: 0.5 engineer-day per consumer to restore the complete Maven `1.9.1` tuple and the previous npm closure; tasks released under `1.10.0` stay in the pool and are handled by the old runtime as ordinary unassigned tasks.
- Assumptions: consumers have a process definition with at least one auto-assign or candidate-pool node, a workflow administrator account, and a page that lists task records.

### Upgrade Notes

1. Upgrade the complete Mango Maven/docs tuple from `1.9.1` to `1.10.0`; do not update only one starter or module.
2. Upgrade the five npm packages as one closure with `@mango/cli@1.4.11`; mixing `@mango/workflow@1.3.0` with an older `@mango/admin-shell` is not supported.
3. Grant `workflow:task:reassign` only to workflow administrators; the reassign endpoint rejects callers without the permission.
4. Show the release action according to the task view `unclaimable` flag and the node's release switch; do not derive it from the claim time any more.
5. Verify one self-claim release, one administrative recycle into the pool and one reassign to a specific handler in a test environment before production.
6. Expect historical task records to keep their previous assignee source; this batch infers the source from the latest claim or dispatch record only for rows written before the upgrade.

### Verification

- The workflow module integration suite covers the issue scenario end to end: role candidate pool with node affinity, dispatch to the same handler after a return, self-service release back to the pool, no second dispatch after release, and a failure when a transferred task is released by its new owner.
- The file remote starter gains a contract test that fails when a `FileApi` method lacks a mapping on the Feign client, with the endpoint parity checked on every module test run.
- `catalog:check` reports a consistent Catalog projection on the source commit, and the release plan re-computes 201 Maven coordinates plus the five-package npm closure with matching topology.
- `mango release prepare` builds once, seals every JAR, docs bundle, tarball and source archive under one prepared candidate id, and runs a mixed consumer against the sealed files and the consume registry.

### Rollback

- Restore the complete Maven `1.9.1` tuple and the previous npm closure recorded in `mango-ui/.changeset/release-baseline.json`; do not patch a single module.
- No migration is involved; a code rollback is enough. Tasks released under `1.10.0` remain unassigned in the pool and can be claimed by any candidate under the old runtime.
- Stop calling `POST /workflow/tasks/reassign` and `GET /workflow/tasks/assignee-options` in business pages before rolling back the backend, otherwise those requests return an unknown-endpoint error.
- Business pages that read `WorkflowTaskVO.assignSource` should fall back to the previous `unclaimable` flag when the field is absent.

## v2026.11.14-maven-1.9.1-auto-assign-attribution-release - Mango Maven/docs 1.9.1 auto assign attribution fix release - 2026-11-14

Status: `PUBLISHED_AND_VERIFIED`. Release plan digest `7a4eb94ef74b3b2882774a5fa130cf6ca3ce592f5f32bf39b156e42b451a6075`; prepared candidate `7c35475adb03c1d6752697eaf2594ec87be758c31c6b2108c46e7a683760f889` completed publication and consume verification for `@mango/cli@1.4.10` and 201 Maven coordinates. Tag and GitHub Release were created and verified.

### Pull Requests

- Fixed: [PR #1271](https://github.com/HardyDou/mango/pull/1271) `AUTO_ASSIGN` task records now attribute the operator to the real assignee instead of the user who triggered the node entry or the previous handler, so a business approval timeline no longer shows "initiator" for an auto-assigned step. Packages: the complete Maven/docs `1.9.1` tuple including `io.mango.platform.workflow:mango-workflow-{api,core,starter,starter-remote}:1.9.1` and `io.mango:mango-docs-bundle:1.9.1`, plus the generated `@mango/cli@1.4.10` closure. Business Adaptation: upgrade the tuple; no schema, API or configuration change is required, and business pages that filter or display the record operator start showing the assignee without code changes.
- Fixed: [PR #1272](https://github.com/HardyDou/mango/pull/1272) The `mango:check` goal no longer fails when the `globalEntityManifest` parameter is supplied as a file path, because the plugin now exposes a bindable `File` parameter instead of an unreadable string value. Packages: the complete Maven/docs `1.9.1` tuple including `io.mango.platform.tools:mango-maven-plugin:1.9.1` and `io.mango:mango-docs-bundle:1.9.1`, plus the generated `@mango/cli@1.4.10` closure. Business Adaptation: upgrade the tuple; consumers that pass the global entity manifest as a file path no longer need a workaround, and no configuration change is required.
- Changed: [PR #1268](https://github.com/HardyDou/mango/pull/1268) closed out the previous `1.9.0` batch by recording the published coordinates in `CHANGELOG.md` and `mango-ui/.changeset/release-baseline.json` and removing the consumed Changesets. Packages: repository release bookkeeping only; no published coordinate changes for this PR. Business Adaptation: none.

### Fixed

- An auto-assigned task record now stores the selected assignee as `operator_id` and the resolved login name as `operator_name`, so the timeline, the record query and any report grouped by operator attribute the step to the person who actually has to handle it.
- A missing login name no longer loses the attribution: the record falls back to the user id, so a deleted or renamed account still identifies the assignee by id.
- Filtering task records by handler now returns the auto-assigned step for the assignee instead of for the user who triggered the transition.
- `mango:check` accepts the global entity manifest as a bindable file parameter, so a build that sets the manifest path binds the value instead of failing on a missing string conversion.

### Changed

- `WorkflowTaskRuntimeService.saveRecord` gains an operator-aware overload; the previous signature delegates with the current login user, so `COMPLETE`, `REJECT`, `RETURN`, `CLAIM` and other actions keep their existing attribution.
- The workflow module README documents the `AUTO_ASSIGN` operator semantics and the effect on record filtering by handler.
- The non-application Maven/docs tuple advances from `1.9.0` to `1.9.1` with 201 coordinates because the workflow core module changes the record attribution; `@mango/cli` advances from `1.4.9` to `1.4.10` as the generated compatibility closure, and no other npm package is republished.
- `@mango/pmo` is unchanged because no PMO rule, contract, Agent, template or shipped Skill changed in this batch.

### Versions

- Maven/docs: `1.9.0` to `1.9.1`; 201 sealed Maven coordinates, including `io.mango:mango-docs-bundle:1.9.1` and `io.mango.platform.workflow:mango-workflow-core:1.9.1`.
- npm: `@mango/cli@1.4.9` to `@mango/cli@1.4.10`; no other npm package is republished.
- Exact topology, dependency order and checksums are generated in `mango-ui/.changeset/release-plan.json`.

### Published Packages

- Publish all 201 non-application Maven coordinates in release-plan order.
- Publish `@mango/cli@1.4.10` as the generated compatibility closure.
- Application fat jars and coordinates outside the sealed plan are excluded; the eighteen `@mango/*` frontend packages keep their `1.9.0` batch versions because no frontend source changed.

### Business Impact

- Approval timelines and record lists now show the real handler for auto-assigned steps, so an approver, an auditor or a business report sees who must act instead of seeing the initiator.
- Task record filtering by handler returns the auto-assigned steps that belong to the current user, which fixes workbench counts that previously attributed those steps to someone else.
- No database migration, menu, permission, tenant boundary or public API shape changes; only the stored operator identity of `AUTO_ASSIGN` records changes, and existing rows keep their previous values.

### Upgrade Estimate

- Audience: Mango backend consumers that use workflow auto assignment and read task records, approval timelines or handler-based record filters.
- Engineering Effort: 0.25 engineer-day per consumer to upgrade the tuple and verify one auto-assigned approval in a test process.
- Execution Window: 1 hour per consumer including backend restart and one auto-assign run.
- Service Downtime: one controlled backend restart window; no database migration is required.
- Rollback Effort: 0.25 engineer-day per consumer to restore the complete Maven `1.9.0` tuple and the previously verified CLI version.
- Assumptions: consumers have a process definition with at least one `AUTO_ASSIGN` node, can trigger it with a test apply, and can open the approval timeline or a task record list.

### Upgrade Notes

1. Upgrade the complete Mango Maven/docs tuple from `1.9.0` to `1.9.1`; do not update only one starter or module.
2. Upgrade CLI consumers to `@mango/cli@1.4.10` when the CLI is used; the frontend packages stay on the `1.9.0` batch versions.
3. Run one auto-assigned approval in a test environment and confirm the timeline row shows the assignee, then confirm a record list filtered by that assignee contains the step.
4. Expect historical `AUTO_ASSIGN` rows to keep their old operator values; this batch does not rewrite existing records.
5. No Flyway migration runs in this batch, so an upgrade that already applied `V5` and `V7` from `1.9.0` needs no database action.

### Verification

- The workflow module integration test covers the attribution: assignee `1002` triggered by user `1001` produces a `AUTO_ASSIGN` record row and a record VO attributed to `1002`.
- The workflow README documents the operator semantics together with the record query behavior.
- `catalog:check` reports a consistent Catalog projection on the source commit, and the release plan re-computes 201 Maven coordinates plus the single-package npm closure with matching topology.
- `mango release prepare` builds once, seals every JAR, docs bundle, tarball and source archive under one prepared candidate id, and runs a mixed consumer against the sealed files and the consume registry.

### Rollback

- Restore the complete Maven `1.9.0` tuple and `@mango/cli@1.4.9`; do not patch a single module.
- No migration and no data rewrite are involved, so a code rollback alone restores the previous behavior; rows written by `1.9.1` keep the assignee attribution while older rows keep the previous values.
- If a business page compensates the attribution itself, remove that compensation together with the rollback, otherwise the operator is attributed twice.

## v2026.11.14-maven-1.9.0-file-edit-apply-attribute-release - Mango Maven/docs 1.9.0 file edit and workflow apply attribute release - 2026-11-14

Status: `PUBLISHED_AND_VERIFIED`. Release plan digest `bd2de5c3ca790229cfc4e5fc7c5e9c84ae7c857144c0a9e4b22accd647aebab1`; prepared candidate `6b82ef6ef2f20864c3b661c2d44c0898cada062eba74c3dc665ec25ec52243ff` completed publication and consume verification for 18 npm packages (`@mango/file@1.3.0` through `@mango/cli@1.4.9`) and 201 Maven coordinates. Tag and GitHub Release were created and verified.

### Pull Requests

- Added: [PR #1261](https://github.com/HardyDou/mango/pull/1261) File management can now edit a file record by id and replace the bytes of an existing file, so a stored document keeps its id, permissions and business bindings. Packages: the complete Maven/docs `1.9.0` tuple including `io.mango.platform.file:mango-file-{api,core,starter}:1.9.0` and `io.mango:mango-docs-bundle:1.9.0`, plus `@mango/file@1.3.0` and the generated npm closure `@mango/admin@2.0.10`, `@mango/admin-pages@1.3.3`, `@mango/admin-shell@1.1.8`, `@mango/calendar@1.0.60`, `@mango/cms@1.1.5`, `@mango/detail@1.1.13`, `@mango/job@1.0.53`, `@mango/link@1.0.46`, `@mango/notice@1.0.66`, `@mango/numgen@1.0.61`, `@mango/payment@1.0.52`, `@mango/rbac@1.3.3`, `@mango/system@1.1.5`, `@mango/template@1.0.61`, `@mango/workflow@1.2.1`, `@mango/workflow-business-example@1.0.70`, `@mango/cli@1.4.9`. Business Adaptation: apply Flyway `V7` on `file_upload_session`, upgrade the tuple and the frontend file package together, then verify one small-file replace and one chunked replace on a file that is already bound to a business record.
- Added: [PR #1259](https://github.com/HardyDou/mango/pull/1259) Task paging can now filter by business apply attributes, so a task list no longer joins business tables to build a key list before paging. Packages: the complete Maven/docs `1.9.0` tuple including `io.mango.platform.workflow:mango-workflow-{api,core,starter,starter-remote}:1.9.0` and `io.mango.platform.notice:mango-notice-core:1.9.0`, plus the generated npm closure listed in the previous entry. Business Adaptation: apply Flyway `V5`, publish the filterable attributes through `filterAttributes` on apply creation and `PUT /workflow/business-applies/filter-attributes` afterwards, then pass `applyAttributeFilters` from the business task page.
- Fixed: [PR #1255](https://github.com/HardyDou/mango/pull/1255) Restoring the full frontend static quality gate surfaced strict-type and nullability defects in three published frontend packages; the packages now satisfy the gate without changing exported APIs or page behavior. Packages: `@mango/admin-shell@1.1.8`, `@mango/cms@1.1.5`, `@mango/rbac@1.3.3` and the generated npm closure. Business Adaptation: upgrade the npm closure; no source change is required in business projects because the public exports are unchanged.
- Changed: [PR #1256](https://github.com/HardyDou/mango/pull/1256) and [PR #1260](https://github.com/HardyDou/mango/pull/1260) align the workflow start-page icon test with the current mock entry and add acceptance evidence for task paging filters. Packages: the generated npm closure including `@mango/workflow@1.2.1`, and `@mango:mango-docs-bundle:1.9.0` for the recorded evidence. Business Adaptation: none beyond upgrading the tuple; the changes touch tests and evidence only.
- Changed: [PR #1257](https://github.com/HardyDou/mango/pull/1257) and [PR #1258](https://github.com/HardyDou/mango/pull/1258) make the affected-scope quality command build before static checks and register the dependency-recovery candidate packages. Packages: the docs snapshot `io.mango:mango-docs-bundle:1.9.0`; no npm package source changes. Business Adaptation: none; the repository quality tooling is not shipped to business projects.
- Changed: [PR #1262](https://github.com/HardyDou/mango/pull/1262) adds the release runbook to the repository-only `mango-release` Skill. Packages: repository-only Skill files that are deliberately excluded from `@mango/pmo`, the CLI full template and the business baseline, so no published coordinate changes for this PR. Business Adaptation: none; business projects do not install this Skill.

- Added: [PR #1265](https://github.com/HardyDou/mango/pull/1265) Candidate-group approval nodes now expand role, position and organization members at runtime and create one task per member according to `approvalMode`, so countersign, or-sign and sequential modes work for candidate groups instead of leaving one shared task in the claim pool. Packages: the complete Maven/docs `1.9.0` tuple including `io.mango.platform.workflow:mango-workflow-{api,core,starter,starter-remote}:1.9.0`; no npm package source changes. Business Adaptation: upgrade the tuple, re-save process definitions that use candidate-group nodes through the designer so the multi-instance expression is written to the BPMN, and review the members that each role, position and organization resolves to before production.
- Changed: [PR #1266](https://github.com/HardyDou/mango/pull/1266) documents the candidate-group expansion change in the operations upgrade index, the workflow README and section 7.3 of the business approval guide, with a migration, verification and rollback path. Packages: `io.mango:mango-docs-bundle:1.9.0` and the generated npm closure; no runtime change. Business Adaptation: read the generated `1.8.1` to `1.9.0` upgrade guide together with `workflow-approval-candidate-expand-upgrade.md` before upgrading.

### Added
- File record editing: `FileApi.updateRecord` sends `UpdateFileRecordCommand` to `PUT /file/files`, and only the supplied metadata fields change while an empty string clears a nullable field.
- File content replacement: `FileApi.replaceContent` keeps the file id, defaults to the original file name, and automatically chooses the one-shot `POST /file/files/replace` path or a chunked upload session created with `replaceFileId`.
- File management edit dialog in `@mango/file` that edits name, purpose, access level, business type, business id, directory and business metadata for one file id.
- Business apply attributes: `workflow_business_apply_attribute` stores one row per value, multi-value attributes are supported, and Flyway `V5` creates the table and its indexes.
- `WorkflowBusinessApplyApi.updateFilterAttributes` replaces the registered attributes of one apply, which covers values that only become known after submission, such as a document version status.
- Task paging accepts `applyAttributeFilters` with an AND between conditions and an OR inside one condition, plus `applyTimeBegin`, `applyTimeEnd` and `sortBy=applyTime`.
- Workflow events carry `applyAttributes`, and default notifications expand a template variable per filterable attribute.
- Candidate-group nodes expand role, position and organization members at runtime, then create one task per member for countersign, or-sign and sequential approval modes; an empty member set returns the `EMPTY_ASSIGNEE` sentinel instead of a shared claim task.
- `WorkflowCandidateGroupProvider.memberUserIds` is the single implementation that maps a candidate group to members, and auto assignment reuses it.

### Fixed

- A file can be replaced without losing its id, so permissions, business bindings and audit history stay attached to the same record instead of a newly created duplicate.
- A replaced file keeps the original name when the caller does not supply a new one, so business views that render by name do not show an empty title.
- `@mango/cms` row saving no longer depends on an editor config that may omit `create` or `update`; the missing branch returns early instead of calling an undefined callback.
- `@mango/rbac` no longer sends an invalid runtime code when a runtime strategy row has no module code.
- Task paging by apply attributes no longer requires joining business tables per query, which removes the previous key-list workaround and its page-size limit.
- Countersign, or-sign and sequential approvals now take effect for role, position and organization approvers: each resolved member gets a task, and a task that already has an assignee is no longer re-filled with the candidate group.

### Changed

- The non-application Maven/docs tuple advances from `1.8.1` to `1.9.0` with 201 coordinates because the file module gains two public commands, one upload-session field and a migration, and the workflow module gains a migration, a public update API and new query fields.
- npm advances `@mango/file` `1.2.7` to `1.3.0` for the new edit and replace capability; `@mango/admin-shell` `1.1.7` to `1.1.8`, `@mango/cms` `1.1.4` to `1.1.5`, `@mango/rbac` `1.3.2` to `1.3.3` and `@mango/workflow` `1.2.0` to `1.2.1` for the gate fixes and documentation; the remaining twelve packages plus `@mango/cli` `1.4.8` to `1.4.9` are generated by the exact-version dependency closure.
- `@mango/pmo` is unchanged because no PMO rule, contract, Agent, template or shipped Skill changed; the new release runbook lives in the repository-only `mango-release` Skill.
- The default notification view target now follows the business `customConfig` for pending-approval notifications as well, and `viewActionEnabled=false` leaves the button out.
- Candidate-group approval nodes change behavior: a node that produced one shared claim task now produces one task per resolved member, so approval counts and pending-task counts increase with the number of members.

### Versions

- Maven/docs: `1.8.1` to `1.9.0`; 201 sealed Maven coordinates, including `io.mango:mango-docs-bundle:1.9.0`, `io.mango.platform.file:mango-file-core:1.9.0` and `io.mango.platform.workflow:mango-workflow-core:1.9.0`.
- npm: `@mango/file@1.3.0`, `@mango/admin@2.0.10`, `@mango/admin-pages@1.3.3`, `@mango/admin-shell@1.1.8`, `@mango/calendar@1.0.60`, `@mango/cms@1.1.5`, `@mango/detail@1.1.13`, `@mango/job@1.0.53`, `@mango/link@1.0.46`, `@mango/notice@1.0.66`, `@mango/numgen@1.0.61`, `@mango/payment@1.0.52`, `@mango/rbac@1.3.3`, `@mango/system@1.1.5`, `@mango/template@1.0.61`, `@mango/workflow@1.2.1`, `@mango/workflow-business-example@1.0.70`, `@mango/cli@1.4.9`.
- Exact topology, dependency order and checksums are generated in `mango-ui/.changeset/release-plan.json`.

### Published Packages

- Publish all 201 non-application Maven coordinates in release-plan order.
- Publish the eighteen sealed npm tarballs in plan order: `@mango/file@1.3.0`, `@mango/detail@1.1.13`, `@mango/rbac@1.3.3`, `@mango/system@1.1.5`, `@mango/admin-pages@1.3.3`, `@mango/calendar@1.0.60`, `@mango/cms@1.1.5`, `@mango/job@1.0.53`, `@mango/link@1.0.46`, `@mango/notice@1.0.66`, `@mango/numgen@1.0.61`, `@mango/payment@1.0.52`, `@mango/template@1.0.61`, `@mango/workflow@1.2.1`, `@mango/admin-shell@1.1.8`, `@mango/workflow-business-example@1.0.70`, `@mango/admin@2.0.10`, `@mango/cli@1.4.9`.
- Application fat jars and coordinates outside the sealed plan are excluded; `@mango/pmo` is unchanged because no PMO rule, contract, Agent or shipped Skill file changed in this batch.

### Business Impact

- Uploaded documents can be corrected in place: a business user edits the byte content of an existing file record instead of deleting and re-uploading, so permissions, references and history stay on the same file id.
- File metadata such as business type, business id and directory can be corrected after upload, which removes the previous workaround of re-registering the record.
- Task lists can filter by business attributes that the business module declares, which replaces the business-side key-list query and makes large task lists pageable again.
- Attribute values that change after submission, such as a document version status, can be refreshed through one idempotent update call, so task filters do not serve stale values.
- Default notifications can show filterable attributes and use the business view target for pending-approval messages, so a recipient opens the business page instead of a generic workflow page.
- Role, position and organization approvers are expanded into individual tasks, so a countersign node waits for every member and an or-sign node completes with the first member instead of one member claiming a shared task.
- Two additive migrations run on upgrade: Flyway `V5` creates `workflow_business_apply_attribute` with its indexes, and Flyway `V7` adds the replace target column to `file_upload_session`.

### Upgrade Estimate

- Audience: Mango backend consumers that use `mango-file`, `mango-workflow` or the default notification templates, and consumers of the eighteen npm packages in the sealed closure.
- Engineering Effort: 0.5 engineer-day per consumer to upgrade the tuple, apply the two migrations and pass `filterAttributes` plus `applyAttributeFilters` from business pages that need task filtering.
- Execution Window: 2 hours per consumer including backend restart, two file replacements and one filtered task page check.
- Service Downtime: one controlled backend restart window; both migrations are additive and run before the new build serves traffic.
- Rollback Effort: 0.5 engineer-day per consumer to restore the complete Maven `1.8.1` tuple and the previously verified npm and CLI versions; the two migrations can stay in place because they add a table and a nullable column.
- Assumptions: consumers run MySQL 8 or a compatible engine, use the Mango Flyway history, and have a business page that can trigger a task list query with at least one filterable attribute.

### Upgrade Notes

1. Upgrade the complete Mango Maven/docs tuple from `1.8.1` to `1.9.0`; do not update only one starter or module.
2. Let Flyway `V5` and `V7` run during startup; do not create `workflow_business_apply_attribute` or the `file_upload_session` replace column by hand.
3. Upgrade the eighteen npm packages as one closure with `@mango/cli@1.4.9`; mixing `@mango/file@1.3.0` with an older `@mango/admin-shell` is not supported.
4. Register filterable attributes with `filterAttributes` on apply creation and refresh changing values through `PUT /workflow/business-applies/filter-attributes` before the business page depends on them.
5. Pass `applyAttributeFilters`, `applyTimeBegin`, `applyTimeEnd` and `sortBy=applyTime` from the business task page instead of joining business tables to build a key list.
6. Verify one small-file replacement, one chunked replacement above the single-request limit, one metadata-only edit and one filtered task page in a test environment before production rollout.

### Verification

- The workflow module test suite covers candidate-group expansion: BPMN converter output, member resolution, the `EMPTY_ASSIGNEE` sentinel, task creation per member and a real Flowable integration test, as recorded in the issue-1263 local scenario evidence.
- The file module test suite covers replacement of a small file, replacement through a multipart session, metadata-only updates and the access-mode and permission checks around `replace`; the workflow module suite covers apply attribute storage, the update API, the attribute filter query plans and the event payload.
- `catalog:check` reports a consistent Catalog projection on the source commit, and the release plan re-computes 201 Maven coordinates plus the eighteen-package npm closure with matching topology.
- `mango release prepare` builds once, seals every tarball, JAR, docs bundle and source archive under one prepared candidate id, and runs a mixed consumer against the sealed files and the consume registry.
- The release notes checker validates this document against every published package and version in the sealed plan before preparation and again before publication.

### Rollback

- Restore the complete Maven `1.8.1` tuple and the previous npm versions recorded in `mango-ui/.changeset/release-baseline.json`; do not patch a single module.
- Keep the two applied migrations: `V5` adds a table and `V7` adds a nullable column, so `1.8.1` code runs unchanged against the upgraded schema.
- Stop using `filterAttributes`, `applyAttributeFilters` and the file replace endpoints in business pages before rolling the backend back, otherwise those requests return an unknown-endpoint error.
- Roll back the workflow modules to `1.8.1` and re-save the process definitions through the designer to drop the multi-instance collection expression, otherwise candidate-group nodes keep the `1.9.0` BPMN and fail on the old runtime.
- If a replaced file must be recovered, restore the previous object from the storage backup of that file id; the database row keeps the same id, so restoring the object restores the previous content.

## v2026.11.14-maven-1.8.1-workflow-fixes-release - Mango Maven/docs 1.8.1 workflow and operation log fixes release - 2026-11-14

Status: `PUBLISHED_AND_VERIFIED`. Release plan digest `a1649b606c6cbb4f98e2bea2ef2982cbbe182f87e9033b908631aa7abbfb3842`; prepared candidate `91a11f01b9ef808473b2c90eec8e6cfebcf57430955c3dd9e78e48f3e697f496` completed publication and consume verification for `@mango/cli@1.4.8` and 201 Maven coordinates. Tag and GitHub Release were created and verified.

### Pull Requests

- Fixed: [PR #1251](https://github.com/HardyDou/mango/pull/1251) Node-affinity auto assignment with an empty candidate role now enters the claim pool as `CLAIM` instead of blocking the node, so a misconfigured role hands the task to candidates rather than failing the transition. Packages: the complete Maven/docs `1.8.1` tuple including `io.mango.platform.workflow:mango-workflow-{api,core,starter,starter-remote}:1.8.1`, and the generated `@mango/cli@1.4.8` closure. Business Adaptation: upgrade the tuple; nodes with `NODE_AFFINITY` and `nodeAffinityFallback=CLAIM` no longer stall when the candidate role resolves to nobody.
- Fixed: [PR #1252](https://github.com/HardyDou/mango/pull/1252) Completing the same task twice now returns an explicit business error instead of a generic failure or a silent success after the first request won the race. Packages: the complete Maven/docs `1.8.1` tuple and the generated `@mango/cli@1.4.8` closure. Business Adaptation: upgrade the tuple and surface the returned workflow code in the approval page so a double click or a retried request shows a clear message.
- Fixed: [PR #1250](https://github.com/HardyDou/mango/pull/1250) The operation log now truncates `error_msg` to the column width, so a long exception message no longer fails the audit insert and loses the log entry. Packages: the complete Maven/docs `1.8.1` tuple including `io.mango.platform.system:mango-system-{api,core,starter}:1.8.1`. Business Adaptation: upgrade the tuple; no configuration or schema change is required.

### Fixed

- `NODE_AFFINITY` with an empty candidate role no longer blocks the node: the task is created in the claim pool according to the configured `CLAIM` fallback.
- Concurrent completion of one task returns a specific workflow error, so the losing request reports why it failed instead of a generic system error.
- Long `error_msg` values are truncated before insert, so operation logs keep the record and the audit trail no longer drops entries because of column overflow.

### Changed

- `WorkflowTaskCompletionSupport` centralizes the completion precondition and the concurrent-completion error so the plain, result-returning and return flows report the same failure.
- The workflow README and the changelog entry document the empty-candidate fallback and the concurrent completion behavior.
- The non-application Maven/docs tuple advances from `1.8.0` to `1.8.1` with 201 coordinates.
- npm: `@mango/cli` advances from `1.4.7` to `1.4.8` as the generated compatibility closure; no other npm package is republished.

### Versions

- Maven/docs: `1.8.0` → `1.8.1`; 201 sealed Maven coordinates, including `io.mango:mango-docs-bundle:1.8.1`, `io.mango.platform.workflow:mango-workflow-api:1.8.1` and `io.mango.platform.system:mango-system-core:1.8.1`.
- npm: `@mango/cli@1.4.7` → `@mango/cli@1.4.8`; no other npm package is republished.
- Exact topology, dependency order and checksums are generated in `mango-ui/.changeset/release-plan.json`.

### Published Packages

- Publish all 201 non-application Maven coordinates in release-plan order.
- Publish `@mango/cli@1.4.8` as the generated compatibility closure.
- Application fat jars and coordinates outside the sealed plan are excluded; `@mango/pmo` is unchanged because no PMO rule, contract, Agent or Skill file changed in this batch.

### Business Impact

- Approval pages no longer dead-end when a node's candidate role resolves to no members; the task becomes claimable instead of blocking the process.
- A double click or a retried request on an already completed task now returns a clear workflow error, so operators see the real reason instead of a generic failure.
- Operation logs keep entries whose exception message exceeds the column width, which preserves audit evidence for failed operations.
- No database migration, menu, permission, tenant boundary or public API change is introduced; `nodeAffinityScope` and `affinityKey` from `1.8.0` behave unchanged.

### Upgrade Estimate

- Audience: Mango backend consumers using workflow auto assignment or approval pages, and consumers that rely on operation log audit entries.
- Engineering Effort: 0.25-0.5 engineer-day per consumer to upgrade the tuple and, where the approval page shows raw errors, map the workflow code to a user-facing message.
- Execution Window: 1 hour per consumer including restart and a duplicate-submit smoke test.
- Service Downtime: one controlled backend restart window; no database migration is required.
- Rollback Effort: 0.5 engineer-day per consumer to restore the complete Maven `1.8.0` tuple and the previously verified CLI tuple.
- Assumptions: consumers have a test process definition with a `NODE_AFFINITY` node, can trigger two concurrent completions, and can inspect operation log rows.

### Upgrade Notes

1. Upgrade the complete Mango Maven/docs tuple from `1.8.0` to `1.8.1`; do not update only one starter or module.
2. Upgrade CLI consumers to `@mango/cli@1.4.8` when the CLI is used.
3. Map the workflow error code returned for an already completed task to a readable message in approval pages instead of showing a generic failure.
4. Review nodes configured with `NODE_AFFINITY`: an empty candidate role now creates a claimable task, so assign the role or keep `CLAIM` as the intended behavior.
5. Verify one duplicate submit and one empty-role node in a test environment before production rollout.

### Verification

- `mvn verify` passed for the workflow and system modules before merge, including the completion-support unit tests, the concurrent-completion integration test and the operation log truncation test.
- The workflow README and changelog entry were updated together with the behavior change.
- `catalog:check` reports a consistent Catalog projection on the source commit and the release plan re-computes 201 coordinates with matching topology.
- The Maven reactor and docs bundle were built once from the sealed candidate; all 201 coordinates were checked in publish and consume registries with matching checksums.
- A clean consumer resolved Maven `1.8.1` and `@mango/cli@1.4.8` from the consume registries and completed the pure consume-registry verification.

### Rollback

- Restore consumers to the complete Maven/docs `1.8.0` tuple and the previously verified `@mango/cli@1.4.7` tuple; immutable coordinates are never overwritten.
- Rolling back restores the previous behavior where an empty candidate role blocks the node and a duplicate completion reports a generic error; inform operators before rolling back.
- Rolling back the operation log truncation can drop audit entries again for very long messages; export existing rows first if they matter.
- No data written by this batch needs repair; the batch introduces no migration.
- If registry visibility is ambiguous, stop and resume read-only status/repair using the same prepared candidate; never create a second candidate for the same coordinates.

### Audit History

- [PR #1247](https://github.com/HardyDou/mango/pull/1247) and [PR #1249](https://github.com/HardyDou/mango/pull/1249) were delivered through the release-bearing PRs listed above; they are referenced here for traceability and are not separate entries in this batch.


## v2026.11.14-maven-1.8.0-workflow-affinity-scope-release - Mango Maven/docs 1.8.0 node affinity scope release - 2026-11-14

Status: `PUBLISHED_AND_VERIFIED`. Release plan digest `e96fbbc2029eba855bf0a5fbdb47bf1d2278bc324ec58dd66e1d5ca4472ee8e0`; prepared candidate `e9fc4422986cd27c04ea55617ee99e40e78e0dbc2d15682e456d99b87dbb587e` completed publication and consume verification for 5 npm packages and 201 Maven coordinates. Tag and GitHub Release were created and verified.

### Pull Requests

- Added: [PR #1244](https://github.com/HardyDou/mango/pull/1244) Added a reuse scope to node-affinity auto assignment: `nodeAffinityScope` selects `PROCESS_INSTANCE` (default, 1.7.0 behavior), `BUSINESS_KEY` or `AFFINITY_KEY`, and the runtime resolves handlers from the nearest scope outwards while requiring the handler to remain in the current candidate set. Packages: the complete Maven/docs `1.8.0` tuple including `io.mango.platform.workflow:mango-workflow-{api,core,starter,starter-remote}:1.8.0`, `io.mango:mango-docs-bundle:1.8.0`, and `@mango/workflow@1.2.0`. Business Adaptation: apply migration `V4`, upgrade the tuple and regenerate the designer; only nodes that opt into `BUSINESS_KEY` or `AFFINITY_KEY` change behavior.

### Added

- `WorkflowNodeAffinityScope` with `PROCESS_INSTANCE`, `BUSINESS_KEY` and `AFFINITY_KEY`, plus `WorkflowApprovalNodeConfig.nodeAffinityScope` and the matching designer control shown only for `AUTO + NODE_AFFINITY`.
- Optional `affinityKey` on `CreateWorkflowBusinessApplyCommand` and `StartBusinessWorkflowCommand`, returned on `WorkflowBusinessApplyVO`, trimmed on create and not updatable afterwards.
- `AUTO_ASSIGN` audit fields `nodeAffinityScope` and `nodeAffinityHit` so the resolved layer (`PROCESS_INSTANCE`, `BUSINESS_KEY`, `AFFINITY_KEY` or `FALLBACK`) is traceable.
- Flyway `V4` adds `workflow_business_apply.affinity_key` and the `(tenant_id, business_type, affinity_key, process_instance_id)` index conditionally, so databases that already patched the column stay upgradable.

### Fixed

- Re-submitting a changed project no longer loses the previous handler: the new process instance can reuse a handler recorded under the same business key or affinity key instead of returning the task to the claim pool.
- Cross-instance reuse never assigns an ineligible user: a historical handler that is no longer in the current candidate set is skipped and lookup continues to the next layer.
- Each lookup layer is bounded to the 200 most recent records and falls back according to `nodeAffinityFallback` when nothing matches.

### Changed

- The non-application Maven/docs tuple advances from `1.7.0` to `1.8.0` with 201 coordinates because the workflow module gains a consumer-visible configuration and API field plus a migration.
- npm: `@mango/workflow` `1.1.0` → `1.2.0`, `@mango/admin-shell` `1.1.6` → `1.1.7`, `@mango/workflow-business-example` `1.0.68` → `1.0.69`, `@mango/admin` `2.0.8` → `2.0.9`, `@mango/cli` `1.4.6` → `1.4.7`.
- Process definitions that omit `nodeAffinityScope` keep the instance-only behavior, so existing deployments are unaffected until a node opts in.

### Versions

- Maven/docs: `1.7.0` → `1.8.0`; 201 sealed Maven coordinates, including `io.mango:mango-docs-bundle:1.8.0` and `io.mango.platform.workflow:mango-workflow-api:1.8.0`.
- npm: `@mango/workflow@1.2.0`, `@mango/admin-shell@1.1.7`, `@mango/workflow-business-example@1.0.69`, `@mango/admin@2.0.9`, `@mango/cli@1.4.7`.
- Exact topology, dependency order and checksums are generated in `mango-ui/.changeset/release-plan.json`.

### Published Packages

- Publish all 201 non-application Maven coordinates in release-plan order.
- Publish the five sealed npm tarballs in plan order: `@mango/workflow@1.2.0`, `@mango/admin-shell@1.1.7`, `@mango/workflow-business-example@1.0.69`, `@mango/admin@2.0.9`, `@mango/cli@1.4.7`.
- Application fat jars and coordinates outside the sealed plan are excluded; `@mango/pmo` is unchanged because no PMO rule, contract, Agent or Skill file changed in this batch.

### Business Impact

- Businesses that re-submit the same project or contract can keep the previous approver for a node instead of forcing the applicant or an administrator to reassign manually.
- The reuse boundary is explicit per node: instance-only remains the default, business-key reuse follows the same business order number, and affinity-key reuse follows the stable aggregation key the business passes at application creation.
- Cross-tenant leakage is not possible: every lookup and join is filtered by the current tenant, and the new index keeps the lookup off a full table scan.
- Approval trails gain `nodeAffinityScope` and `nodeAffinityHit`, so an auto-assigned handler can be explained during review.
- A migration is introduced: `workflow_business_apply` gains `affinity_key` and one index; historical rows are not backfilled, so pre-existing applications keep no affinity key.

### Upgrade Estimate

- Audience: Mango backend consumers using workflow auto assignment, and frontend consumers of the workflow and admin npm closure.
- Engineering Effort: 1-2 engineer-days per consumer to upgrade the tuple, apply `V4`, decide which nodes need business-key or affinity-key reuse and pass `affinityKey` where required; 0.5 engineer-day for the npm closure upgrade and designer regeneration.
- Execution Window: 2-4 hours per consumer including database backup, migration, restart, permission verification and a re-submission regression.
- Service Downtime: one controlled backend restart window; the migration adds a nullable column and an index, so no table rewrite of business data is required.
- Rollback Effort: 1 engineer-day per consumer to restore the complete Maven `1.7.0` tuple and the previously verified npm closure, including removing the added column and index if the schema must return to `V3`.
- Assumptions: consumers have a recoverable database backup, at least one business flow with re-submission, at least two candidate handlers, and permission to change process definitions.

### Upgrade Notes

1. Upgrade the complete Mango Maven/docs tuple from `1.7.0` to `1.8.0`; do not update only one starter or module.
2. Apply Flyway `V4` (`affinity_key` column and index). It is conditional and idempotent, and does not backfill historical applications.
3. Set `nodeAffinityScope` only on nodes that should reuse handlers across submissions; leave it unset to keep the instance-only behavior.
4. Pass a stable `affinityKey` at application creation when `AFFINITY_KEY` reuse is required; the value must survive re-submission, and it cannot be changed afterwards.
5. Use `BUSINESS_KEY` reuse when the business order number itself identifies the aggregate and no extra key is available.
6. Check the `AUTO_ASSIGN` audit for `nodeAffinityHit` when a handler looks unexpected; `FALLBACK` means no eligible history was found.
7. Regenerate the designer with `@mango/cli@1.4.7` so the reuse-scope control and defaults are available.
8. Upgrade the npm closure to `@mango/workflow@1.2.0`, `@mango/admin-shell@1.1.7`, `@mango/workflow-business-example@1.0.69` and `@mango/admin@2.0.9`, then rebuild the admin bundle.

### Verification

- `mvn verify` passed for the workflow modules before merge, including `WorkflowAutoAssignmentStrategyTest` for the layered selection, `WorkflowMigrationContractTest`, `WorkflowMigrationUpgradeIntegrationTest` against a real MySQL database and `WorkflowAffinityKeyHttpContractTest` for the HTTP contract.
- Integration tests cover the business application service persisting and trimming `affinityKey`, the process service forwarding it, and runtime selection across instance, business-key and affinity-key layers with candidate filtering.
- The frontend designer test asserts the reuse-scope control renders with the expected options, and the workflow package builds with an additive public API.
- `catalog:check` reports a consistent Catalog projection on the source commit and the release plan re-computes 201 coordinates with matching topology.
- The Maven reactor and docs bundle were built once from the sealed candidate; all 201 coordinates were checked in publish and consume registries with matching checksums.
- A clean consumer resolved Maven `1.8.0`, `@mango/workflow@1.2.0` and `@mango/cli@1.4.7` from the consume registries and completed the pure consume-registry verification.

### Rollback

- Restore consumers to the complete Maven/docs `1.7.0` tuple and the previously verified npm closure; immutable coordinates are never overwritten.
- Rolling back the configuration restores instance-only affinity without touching data; nodes already assigned keep their handler.
- Rolling back the schema requires removing the index and `affinity_key` column only after confirming no consumer reads them; historical rows were never backfilled, so no data repair is involved.
- Tasks already assigned through cross-instance reuse stay assigned; reassign them with the standard transfer operation instead of editing workflow tables.
- If registry visibility is ambiguous, stop and resume read-only status/repair using the same prepared candidate; never create a second candidate for the same coordinates.

### Audit History

- [PR #1243](https://github.com/HardyDou/mango/pull/1243) was delivered through PR #1244; it is referenced here for traceability and is not a separate entry in this batch.


## v2026.11.13-maven-1.7.0-workflow-trace-affinity-release - Mango Maven/docs 1.7.0 workflow trace and node affinity release - 2026-11-13

Status: `PUBLISHED_AND_VERIFIED`. Release plan digest `77654bf6ee6523a82cba879063783833c43d32b739b104f56d43e5322cdff73d`; prepared candidate `871e8eef11f9f7b482e3c7e0ccd0e78a1df0542127248cd8b9025a52e7e9bbe1` completed publication and consume verification for 5 npm packages and 201 Maven coordinates. Tag and GitHub Release were created and verified.

### Pull Requests

- Added: [PR #1238](https://github.com/HardyDou/mango/pull/1238) Added `POST /workflow/tasks/trace-by-business-key`, which returns every task-level flow record of the instances behind a business key with optional operator, department, action and time filters. Packages: the complete Maven/docs `1.7.0` tuple including `io.mango.platform.workflow:mango-workflow-{api,core,starter,starter-remote}:1.7.0`, and `@mango/workflow@1.1.0`. Business Adaptation: upgrade the tuple, grant `workflow:task:list`, and resolve the business key on the server before calling the trace endpoint because the endpoint performs no row-level permission check.
- Added: [PR #1240](https://github.com/HardyDou/mango/pull/1240) Merged withdrawals into the same flow timeline: `WITHDRAW` rows from `workflow_business_apply_status_log` are mapped into `WorkflowTaskRecordVO` records, so applications withdrawn before this release also show a withdrawal entry. Packages: the complete Maven/docs `1.7.0` tuple and `@mango/workflow@1.1.0`. Business Adaptation: upgrade the tuple; approval detail panels that render the trace gain withdrawal rows without additional work.
- Added: [PR #1232](https://github.com/HardyDou/mango/pull/1232) Added node-affinity auto assignment: `autoAssignmentStrategy=NODE_AFFINITY` picks the earliest handler of the same `taskDefinitionKey` in the same process instance, with `nodeAffinityFallback` (`CLAIM` default, `ROUND_ROBIN`, `RANDOM`, `LEAST_TASKS`) when no eligible history exists. Packages: the complete Maven/docs `1.7.0` tuple and `@mango/workflow@1.1.0`. Business Adaptation: upgrade the tuple and regenerate the designer so new nodes can configure the strategy and fallback.
- Added: [PR #1237](https://github.com/HardyDou/mango/pull/1237) Added `applyKeyword` to the business task query, matching application code, title or summary with literal `%`, `_` and `\` handling. Packages: the complete Maven/docs `1.7.0` tuple. Business Adaptation: upgrade the tuple; write searchable business text into `applySummary` at application creation when a business-specific search is required.

### Added

- `POST /workflow/tasks/trace-by-business-key` returns `START`, `CLAIM`, `UNCLAIM`, `COMPLETE`, `REJECT`, `RETURN`, `TRANSFER`, `ADD_SIGN`, `READ`, `WITHDRAW` and `AUTO_*` records with `processInstanceId` as the grouping key, sorted by creation time and `id`.
- Withdrawal entries are read from the application status log, so historical withdrawals appear without backfilling `workflow_task_record`.
- `NODE_AFFINITY` auto assignment with `nodeAffinityFallback` options, plus designer support for both fields.
- `applyKeyword` on the business task query for application code, title and summary search.

### Fixed

- Auto assignment never silently degrades to an unclaimed task: an empty candidate set returns `AUTO_ASSIGN_NO_CANDIDATE` and rolls back the node transaction together with the state update.
- `applyKeyword` treats `%`, `_` and `\` literally, so a search term cannot become a wildcard.
- Trace queries fail with `TASK_QUERY_INVALID` instead of silently truncating when the result exceeds `mango.workflow.task-query.unpaged-max-rows` (default `2000`).

### Changed

- The non-application Maven/docs tuple advances from `1.6.0` to `1.7.0` with 201 coordinates.
- npm: `@mango/workflow` `1.0.68` → `1.1.0`, `@mango/admin-shell` `1.1.5` → `1.1.6`, `@mango/workflow-business-example` `1.0.67` → `1.0.68`, `@mango/admin` `2.0.7` → `2.0.8`, `@mango/cli` `1.4.5` → `1.4.6`.
- Approval node configuration keeps `CLAIM` and `ROUND_ROBIN` as defaults for configurations that omit the new fields, so existing process definitions load unchanged.

### Versions

- Maven/docs: `1.6.0` → `1.7.0`; 201 sealed Maven coordinates, including `io.mango:mango-docs-bundle:1.7.0` and `io.mango.platform.workflow:mango-workflow-api:1.7.0`.
- npm: `@mango/workflow@1.1.0`, `@mango/admin-shell@1.1.6`, `@mango/workflow-business-example@1.0.68`, `@mango/admin@2.0.8`, `@mango/cli@1.4.6`.
- Exact topology, dependency order and checksums are generated in `mango-ui/.changeset/release-plan.json`.

### Published Packages

- Publish all 201 non-application Maven coordinates in release-plan order.
- Publish the five sealed npm tarballs in plan order: `@mango/workflow@1.1.0`, `@mango/admin-shell@1.1.6`, `@mango/workflow-business-example@1.0.68`, `@mango/admin@2.0.8`, `@mango/cli@1.4.6`.
- Application fat jars and coordinates outside the sealed plan are excluded; `@mango/pmo` is unchanged because no PMO rule, contract, Agent or Skill file changed in this batch.

### Business Impact

- Approval detail panels can render one complete flow timeline per business key, including multiple process instances and historical withdrawals, instead of reconstructing it from several endpoints.
- The trace endpoint performs no row-level permission check: any account holding `workflow:task:list` that knows a business key can read its approvals, so business services must authorize first and resolve the key themselves.
- Node-affinity dispatch keeps repeated approvals at a node on the same handler when history exists, and falls back according to explicit configuration rather than an implicit claim.
- Auto assignment fails closed: an empty candidate set aborts the node transition instead of leaving an unclaimed task.
- Application keyword search covers code, title and summary; changing business values must be written into `applySummary` at creation because the summary is not updated afterwards.
- No database migration is introduced by this batch; the trace reads existing tables.

### Upgrade Estimate

- Audience: Mango backend consumers that embed approval detail panels or configure auto assignment, and frontend consumers of the workflow npm closure.
- Engineering Effort: 1-2 engineer-days per consumer to upgrade the tuple, add the server-side business authorization for the trace endpoint and wire the detail panel; 0.5 engineer-day for consumers that only use the keyword search; 0.5 engineer-day for the npm closure upgrade and designer regeneration.
- Execution Window: 2-4 hours per consumer including restart, permission verification and approval-timeline regression.
- Service Downtime: one controlled backend restart window and one frontend deployment window; no database migration is required.
- Rollback Effort: 0.5-1 engineer-day per consumer to restore the complete Maven `1.6.0` tuple and the previously verified npm closure.
- Assumptions: consumers can grant `workflow:task:list`, have workflow data with multiple instances and withdrawn applications, and can regenerate the designer with the published CLI.

### Upgrade Notes

1. Upgrade the complete Mango Maven/docs tuple from `1.6.0` to `1.7.0`; do not update only one starter or module.
2. Grant `workflow:task:list` to roles that open approval detail panels; the trace endpoint requires no additional data-scope permission.
3. Implement server-side business authorization and key resolution before calling `POST /workflow/tasks/trace-by-business-key`; never pass a client-supplied key straight through.
4. Handle `TASK_QUERY_INVALID` when a business key exceeds the unpaged row limit, and narrow with the operator, department, action or time filters instead of retrying blindly.
5. Regenerate or upgrade the designer so nodes can set `autoAssignmentStrategy=NODE_AFFINITY` and `nodeAffinityFallback`; existing definitions keep `CLAIM` and `ROUND_ROBIN` defaults.
6. Fill `applySummary` with searchable business text at application creation when `applyKeyword` must find business-specific values.
7. Upgrade the npm closure to `@mango/workflow@1.1.0`, `@mango/admin-shell@1.1.6`, `@mango/workflow-business-example@1.0.68`, `@mango/admin@2.0.8` and `@mango/cli@1.4.6`, then rebuild the admin bundle.

### Verification

- `mvn verify` passed for the workflow modules before merge: node-affinity strategy tests, auto-assignment selection tests, task history mapper integration tests on H2 and the trace service tests.
- The trace endpoint was verified against real MySQL, including single-instance, multi-instance and withdrawn applications, with recorded HTTP responses and SQL evidence.
- `applyKeyword` literal-wildcard handling and the unpaged row limit are covered by service tests, and the designer config test covers the new strategy and fallback fields.
- Frontend quality passed with the updated designer component and API types; the workflow package builds with an additive public API.
- `catalog:check` reports a consistent Catalog projection on the source commit and the release plan re-computes 201 coordinates with matching topology.
- The Maven reactor and docs bundle were built once from the sealed candidate; all 201 coordinates were checked in publish and consume registries with matching checksums.
- A clean consumer resolved Maven `1.7.0`, `@mango/workflow@1.1.0` and `@mango/cli@1.4.6` from the consume registries and completed the pure consume-registry verification.

### Rollback

- Restore consumers to the complete Maven/docs `1.6.0` tuple and the previously verified npm closure; immutable coordinates are never overwritten.
- Rolling back the trace endpoint requires approval panels to return to their previous data source; no trace data is persisted, so nothing must be repaired.
- Rolling back node-affinity dispatch makes nodes fall back to the previously configured strategy; process instances already assigned to a handler keep that assignment.
- Rolling back `applyKeyword` removes the summary search; `businessKeys` filtering continues to work.
- If registry visibility is ambiguous, stop and resume read-only status/repair using the same prepared candidate; never create a second candidate for the same coordinates.

### Audit History

- [PR #1231](https://github.com/HardyDou/mango/pull/1231), [PR #1232](https://github.com/HardyDou/mango/pull/1232), [PR #1234](https://github.com/HardyDou/mango/pull/1234) and [PR #1236](https://github.com/HardyDou/mango/pull/1236) were delivered through the release-bearing PRs listed above; they are referenced here for traceability and are not separate entries in this batch.


## v2026.11.13-maven-1.6.0-workflow-business-type-query-release - Mango Maven/docs 1.6.0 workflow business type query release - 2026-11-13

Status: `PUBLISHED_AND_VERIFIED`. Release plan digest `5a3d9ccf5e3fdc947a1c262fdd64ed94422458402323cffcc1bdb81b1c650683`; prepared candidate `ceac0838f5a064cc689cd4d69edbd036d2dbee4bef3341398a8bd7148919eb09` completed publication and consume verification for 31 npm packages and 201 Maven coordinates. Tag and GitHub Release were created and verified.

### Pull Requests

- Added: [PR #1208](https://github.com/HardyDou/mango/pull/1208) Added `POST /workflow/tasks/page-by-business-key`, which returns every task of the given business keys — running, completed and terminated — with `scope=SELF|ALL`, `cancelCause`, `returned`, `lastReturnAt` and `lastReturnTarget`. Packages: the complete Maven/docs `1.5.0` tuple including `io.mango.platform.workflow:mango-workflow-{api,core,starter,starter-remote}:1.5.0`, and the generated `@mango/cli@1.4.4` closure. Business Adaptation: upgrade the tuple, grant `workflow:task:list` (plus `workflow:task:all` when `scope=ALL`), and switch business list pages from per-application queries to this endpoint.
- Added: [PR #1206](https://github.com/HardyDou/mango/pull/1206) Added business-level quality gate parameters to the Maven plugin: `mango.check.reportOnlyRules` demotes selected rules to report-only, and `mango.check.checkstyle.cyclomaticComplexityMax` / `mango.check.checkstyle.fileLengthMax` override thresholds without copying the bundled rule files. Packages: the complete Maven/docs `1.5.0` tuple including `io.mango.tools.maven.plugin:mango-maven-plugin:1.5.0`. Business Adaptation: upgrade the tuple and replace copied rule files with the new properties.
- Changed: [PR #1209](https://github.com/HardyDou/mango/pull/1209) Retired `frontend-pr-quality` as a required branch-protection check and narrowed the Maven plugin full-Reactor gate to POM, rulesets, architecture/baseline code and architecture rules. Packages: `@mango/pmo@1.5.0` and the complete Maven/docs `1.5.0` tuple. Business Adaptation: update the PMO baseline so required contexts are `pr-contract-check` and `pmo-doc-check`; frontend quality still runs on `main` and by manual trigger.
- Fixed: [PR #1212](https://github.com/HardyDou/mango/pull/1212) Completed the missing component contracts and fixed the frontend quality gate: `DictDisplay` and `DictSelect` declare their component name through `defineOptions`, and contract metadata is added for the affected packages. Packages: `@mango/common@2.3.2`, `@mango/rbac@1.3.1`, `@mango/system@1.1.3`, `@mango/admin-shell@1.1.4`, `@mango/workflow@1.0.67` and the generated npm closure. Business Adaptation: upgrade the npm closure; component props, events and exports are unchanged.
- Changed: [PR #1213](https://github.com/HardyDou/mango/pull/1213) Formatted the component contracts and switched the frontend workflow to the pre-installed MySQL client. Packages: the same npm closure as #1212. Business Adaptation: no consumer action beyond the closure upgrade.
- Fixed: [PR #1211](https://github.com/HardyDou/mango/pull/1211) Fixed the ESLint warning in the frontend workflow test regex. Packages: none published; CI configuration only. Business Adaptation: no consumer action.
- Changed: [PR #1210](https://github.com/HardyDou/mango/pull/1210) Merged the workflow business query branch with `main`. Packages: none beyond the `1.5.0` tuple above. Business Adaptation: no separate action.

### Fixed

- Business list pages no longer need one workflow query per application: a single request returns all tasks for the requested business keys, including returned, withdrawn and terminated ones, with a machine-readable `cancelCause`.
- `assigneeIds` mapping now resolves engine user names through `identity_user.username` and validates tenant membership, so same-named users in other tenants cannot leak tasks into the result.
- The task history `START_TIME_` column is used for creation time instead of the non-existent `CREATE_TIME_`, and empty `endTime` / `claimTime` sort last in both directions.
- `scope=SELF` and `scope=ALL` reject `deptIds` instead of silently ignoring it, and `scope=ORG` is rejected in the current version so callers cannot assume organization filtering happened.
- Frontend quality gate findings that blocked `main` are resolved without changing component behavior: contracts are complete, formatting is stable and the workflow test regex no longer emits an ESLint warning.

### Added

- `POST /workflow/tasks/page-by-business-key` with `scope=SELF` (default) and `scope=ALL`, `statuses`, `assigneeIds`, `applyStatus`, `returned`, `deptIds`, pagination and sorting by `startTime`, `endTime`, `claimTime` and `createTime`.
- `mango.workflow.task-query.unpaged-max-rows` (default `2000`) bounds unpaged responses while `total` always reports the true filtered count.
- `cancelCause` on terminated tasks with `RETURNED`, `WITHDRAWN`, `TERMINATED` and `OTHER`, plus `lastReturnAt` and `lastReturnTarget` derived from the latest `RETURN` action.
- Maven plugin properties `mango.check.reportOnlyRules`, `mango.check.checkstyle.cyclomaticComplexityMax` and `mango.check.checkstyle.fileLengthMax`.
- Business PMO baseline projection with the reduced required-check set.

### Changed

- Branch protection requires only `pr-contract-check` and `pmo-doc-check`; `frontend-pr-quality` still runs on `main` push and by manual trigger but no longer blocks merges.
- The Maven plugin's ordinary check gate now runs a partial Reactor and only falls back to the full Reactor for POM, rulesets, architecture/baseline code and architecture rules.
- The non-application Maven/docs tuple advances from `1.4.2` to `1.5.0` with 201 coordinates.
- npm: `@mango/pmo` `1.4.9` → `1.5.0`, `@mango/common` `2.3.1` → `2.3.2`, `@mango/rbac` `1.3.0` → `1.3.1`, `@mango/system` `1.1.2` → `1.1.3`, `@mango/admin-shell` `1.1.3` → `1.1.4`, `@mango/workflow` `1.0.66` → `1.0.67`, `@mango/cli` `1.4.3` → `1.4.4`, plus the generated patch closure.

### Versions

- Maven/docs: `1.4.2` → `1.5.0`; 201 sealed Maven coordinates, including `io.mango:mango-docs-bundle:1.5.0`, `io.mango.tools.maven.plugin:mango-maven-plugin:1.5.0` and `io.mango.platform.workflow:mango-workflow-api:1.5.0`.
- npm: `@mango/app-runtime@1.0.8`、`@mango/common@2.3.3`、`@mango/admin-extension@1.1.7`、`@mango/ai@1.2.7`、`@mango/auth@1.0.44`、`@mango/file@1.2.7`、`@mango/detail@1.1.12`、`@mango/grid-layout@1.0.33`、`@mango/grid-widgets@1.0.39`、`@mango/home@1.0.32`、`@mango/information@1.1.7`、`@mango/link-openapi@1.0.5`、`@mango/link-page@1.0.10`、`@mango/pmo@1.6.0`、`@mango/rbac@1.3.2`、`@mango/site-shell@2.0.5`、`@mango/system@1.1.4`、`@mango/admin-pages@1.3.2`、`@mango/calendar@1.0.59`、`@mango/cms@1.1.4`、`@mango/job@1.0.52`、`@mango/link@1.0.45`、`@mango/notice@1.0.65`、`@mango/numgen@1.0.60`、`@mango/payment@1.0.51`、`@mango/template@1.0.60`、`@mango/workflow@1.0.68`、`@mango/admin-shell@1.1.5`、`@mango/workflow-business-example@1.0.67`、`@mango/admin@2.0.7`、`@mango/cli@1.4.5`.
- Exact topology, dependency order and checksums are generated in `mango-ui/.changeset/release-plan.json`.

### Published Packages

- Publish all 201 non-application Maven coordinates in release-plan order.
- Publish the 27 sealed npm tarballs in plan order: `@mango/common@2.3.2`、`@mango/admin-extension@1.1.6`、`@mango/ai@1.2.6`、`@mango/auth@1.0.43`、`@mango/file@1.2.6`、`@mango/detail@1.1.11`、`@mango/grid-layout@1.0.32`、`@mango/grid-widgets@1.0.38`、`@mango/home@1.0.31`、`@mango/information@1.1.6`、`@mango/pmo@1.5.0`、`@mango/rbac@1.3.1`、`@mango/site-shell@2.0.4`、`@mango/system@1.1.3`、`@mango/admin-pages@1.3.1`、`@mango/calendar@1.0.58`、`@mango/cms@1.1.3`、`@mango/job@1.0.51`、`@mango/link@1.0.44`、`@mango/notice@1.0.64`、`@mango/numgen@1.0.59`、`@mango/payment@1.0.50`、`@mango/template@1.0.59`、`@mango/workflow@1.0.67`、`@mango/admin-shell@1.1.4`、`@mango/workflow-business-example@1.0.66`、`@mango/admin@2.0.6`、`@mango/cli@1.4.4`.
- Application fat jars and coordinates outside the sealed plan are excluded.

### Business Impact

- Business approval lists gain a single batch query that returns every task state with sorting, paging, tenant-safe assignee mapping and a machine-readable termination cause; existing per-application endpoints keep working.
- `scope=ALL` requires `workflow:task:all` in addition to `workflow:task:list`, so the wider data range is an explicit permission decision rather than a default.
- Maven quality gate configuration becomes property-driven: teams can demote rules or adjust complexity and file-length thresholds without maintaining rule-file copies, and the plugin no longer forces a full Reactor on ordinary code changes.
- Required branch-protection checks shrink to `pr-contract-check` and `pmo-doc-check`; frontend quality results still exist on `main` and manual runs but no longer gate merges, so business repositories must align their PMO baseline.
- Frontend consumers receive formatting and contract fixes only; no props, events, exports or page keys changed.
- No database migration is introduced by this batch; the new workflow query is read-only against Flowable history tables.

### Upgrade Estimate

- Audience: Mango backend consumers using workflow task lists or the Maven quality gate, plus business repositories that mirror the PMO branch-protection baseline.
- Engineering Effort: 1-2 engineer-days for a consumer adopting the batch business query (page rewrite, permission grant, regression); 0.5 engineer-day for quality-gate property adoption; 0.5 engineer-day for the PMO baseline and npm closure upgrade.
- Execution Window: 2-4 hours per consumer including restart, permission verification and list-page regression.
- Service Downtime: one controlled backend restart window; no database migration is required.
- Rollback Effort: 1 engineer-day per consumer to restore the complete Maven `1.4.2` tuple, the previous PMO baseline and the previously verified npm closure.
- Assumptions: consumers can grant menu and permission codes through Resource Registry, have test workflow instances with returned and terminated tasks, and can re-run the quality gate in CI.

### Upgrade Notes

1. Upgrade the complete Mango Maven/docs tuple from `1.4.2` to `1.5.0`; do not update only one starter or module.
2. Grant `workflow:task:list` to roles that read business task lists, and `workflow:task:all` only to roles that need the unrestricted range.
3. Replace per-application workflow queries on business list pages with `POST /workflow/tasks/page-by-business-key`; send `businessKeys` and paginate when `list.size() < total` indicates more rows exist.
4. Do not send `deptIds` with `scope=SELF` or `scope=ALL`; `scope=ORG` is rejected in this version.
5. Update the project PMO baseline with `@mango/pmo@1.5.0` and confirm branch protection requires exactly `pr-contract-check` and `pmo-doc-check`.
6. Replace copied Checkstyle or PMD files with `mango.check.reportOnlyRules`, `mango.check.checkstyle.cyclomaticComplexityMax` and `mango.check.checkstyle.fileLengthMax` where only a threshold or rule demotion is needed.
7. Upgrade the npm closure to the versions in `Versions`, run `pnpm install` and rebuild the admin bundle.
8. Upgrade CLI consumers to `@mango/cli@1.4.4` and regenerate generated projects so the documented quality-gate properties apply.

### Verification

- `mvn verify` passed for the workflow modules before merge, covering `WorkflowTaskHistoryMapperIntegrationTest` against real Flowable history columns, scope and permission checks, tenant-safe `assigneeIds` mapping, `cancelCause` branches and null-last sorting.
- The Maven plugin tests cover `reportOnlyRules` and the Checkstyle threshold overrides, and the partial-versus-full Reactor selection is asserted by the scope classifier tests.
- PMO tool tests and the business baseline projection check passed for the reduced required-check set.
- Frontend quality and component contract checks passed on `main` after the formatting fixes; the npm packages build with unchanged public contracts.
- `catalog:check` reports a consistent Catalog projection on the source commit and the release plan re-computes 201 coordinates with matching topology.
- The Maven reactor and docs bundle were built once from the sealed candidate; all 201 coordinates were checked in publish and consume registries with matching checksums.
- A clean consumer resolves Maven `1.5.0`, `@mango/pmo@1.5.0` and `@mango/cli@1.4.4` from the consume registries and completes the pure consume-registry verification.

### Rollback

- Restore consumers to the complete Maven/docs `1.4.2` tuple, the previous PMO baseline and the previously verified npm closure; immutable coordinates are never overwritten.
- Rolling back the workflow query removes the batch endpoint; business list pages must return to per-application queries.
- Rolling back the PMO baseline restores `frontend-pr-quality` as a required context, which will block merges until frontend quality is green again.
- No data written by this batch needs repair; the new query is read-only and adds no migration.
- If registry visibility is ambiguous, stop and resume read-only status/repair using the same prepared candidate; never create a second candidate for the same coordinates.

### Audit History

- [PR #1197](https://github.com/HardyDou/mango/pull/1197) was delivered through PRs #1206 and #1209; it is referenced here for traceability and is not a separate entry in this batch.


## v2026.11.12-maven-1.5.0-workflow-task-query-release - Mango Maven/docs 1.5.0 workflow business task query release - 2026-11-12

Status: `PUBLISHED_AND_VERIFIED`. Release plan digest `cf83b4d6ad424b62197e54e2400ee5c80e23132baa66b677563609d5b60909a9`; prepared candidate `708bdab056d9f5ea4b3395c7dc7b058f6b635021bd305849392b0ecfd46bf708` completed publication and consume verification for 28 npm packages and 201 Maven coordinates. Tag and GitHub Release were created and verified.

### Pull Requests

- Added: [PR #1208](https://github.com/HardyDou/mango/pull/1208) Added `POST /workflow/tasks/page-by-business-key`, which returns every task of the given business keys — running, completed and terminated — with `scope=SELF|ALL`, `cancelCause`, `returned`, `lastReturnAt` and `lastReturnTarget`. Packages: the complete Maven/docs `1.5.0` tuple including `io.mango.platform.workflow:mango-workflow-{api,core,starter,starter-remote}:1.5.0`, and the generated `@mango/cli@1.4.4` closure. Business Adaptation: upgrade the tuple, grant `workflow:task:list` (plus `workflow:task:all` when `scope=ALL`), and switch business list pages from per-application queries to this endpoint.
- Added: [PR #1206](https://github.com/HardyDou/mango/pull/1206) Added business-level quality gate parameters to the Maven plugin: `mango.check.reportOnlyRules` demotes selected rules to report-only, and `mango.check.checkstyle.cyclomaticComplexityMax` / `mango.check.checkstyle.fileLengthMax` override thresholds without copying the bundled rule files. Packages: the complete Maven/docs `1.5.0` tuple including `io.mango.tools.maven.plugin:mango-maven-plugin:1.5.0`. Business Adaptation: upgrade the tuple and replace copied rule files with the new properties.
- Changed: [PR #1209](https://github.com/HardyDou/mango/pull/1209) Retired `frontend-pr-quality` as a required branch-protection check and narrowed the Maven plugin full-Reactor gate to POM, rulesets, architecture/baseline code and architecture rules. Packages: `@mango/pmo@1.5.0` and the complete Maven/docs `1.5.0` tuple. Business Adaptation: update the PMO baseline so required contexts are `pr-contract-check` and `pmo-doc-check`; frontend quality still runs on `main` and by manual trigger.
- Fixed: [PR #1212](https://github.com/HardyDou/mango/pull/1212) Completed the missing component contracts and fixed the frontend quality gate: `DictDisplay` and `DictSelect` declare their component name through `defineOptions`, and contract metadata is added for the affected packages. Packages: `@mango/common@2.3.2`, `@mango/rbac@1.3.1`, `@mango/system@1.1.3`, `@mango/admin-shell@1.1.4`, `@mango/workflow@1.0.67` and the generated npm closure. Business Adaptation: upgrade the npm closure; component props, events and exports are unchanged.
- Changed: [PR #1213](https://github.com/HardyDou/mango/pull/1213) Formatted the component contracts and switched the frontend workflow to the pre-installed MySQL client. Packages: the same npm closure as #1212. Business Adaptation: no consumer action beyond the closure upgrade.
- Fixed: [PR #1211](https://github.com/HardyDou/mango/pull/1211) Fixed the ESLint warning in the frontend workflow test regex. Packages: none published; CI configuration only. Business Adaptation: no consumer action.
- Changed: [PR #1210](https://github.com/HardyDou/mango/pull/1210) Merged the workflow business query branch with `main`. Packages: none beyond the `1.5.0` tuple above. Business Adaptation: no separate action.

### Fixed

- Business list pages no longer need one workflow query per application: a single request returns all tasks for the requested business keys, including returned, withdrawn and terminated ones, with a machine-readable `cancelCause`.
- `assigneeIds` mapping now resolves engine user names through `identity_user.username` and validates tenant membership, so same-named users in other tenants cannot leak tasks into the result.
- The task history `START_TIME_` column is used for creation time instead of the non-existent `CREATE_TIME_`, and empty `endTime` / `claimTime` sort last in both directions.
- `scope=SELF` and `scope=ALL` reject `deptIds` instead of silently ignoring it, and `scope=ORG` is rejected in the current version so callers cannot assume organization filtering happened.
- Frontend quality gate findings that blocked `main` are resolved without changing component behavior: contracts are complete, formatting is stable and the workflow test regex no longer emits an ESLint warning.

### Added

- `POST /workflow/tasks/page-by-business-key` with `scope=SELF` (default) and `scope=ALL`, `statuses`, `assigneeIds`, `applyStatus`, `returned`, `deptIds`, pagination and sorting by `startTime`, `endTime`, `claimTime` and `createTime`.
- `mango.workflow.task-query.unpaged-max-rows` (default `2000`) bounds unpaged responses while `total` always reports the true filtered count.
- `cancelCause` on terminated tasks with `RETURNED`, `WITHDRAWN`, `TERMINATED` and `OTHER`, plus `lastReturnAt` and `lastReturnTarget` derived from the latest `RETURN` action.
- Maven plugin properties `mango.check.reportOnlyRules`, `mango.check.checkstyle.cyclomaticComplexityMax` and `mango.check.checkstyle.fileLengthMax`.
- Business PMO baseline projection with the reduced required-check set.

### Changed

- Branch protection requires only `pr-contract-check` and `pmo-doc-check`; `frontend-pr-quality` still runs on `main` push and by manual trigger but no longer blocks merges.
- The Maven plugin's ordinary check gate now runs a partial Reactor and only falls back to the full Reactor for POM, rulesets, architecture/baseline code and architecture rules.
- The non-application Maven/docs tuple advances from `1.4.2` to `1.5.0` with 201 coordinates.
- npm: `@mango/pmo` `1.4.9` → `1.5.0`, `@mango/common` `2.3.1` → `2.3.2`, `@mango/rbac` `1.3.0` → `1.3.1`, `@mango/system` `1.1.2` → `1.1.3`, `@mango/admin-shell` `1.1.3` → `1.1.4`, `@mango/workflow` `1.0.66` → `1.0.67`, `@mango/cli` `1.4.3` → `1.4.4`, plus the generated patch closure.

### Versions

- Maven/docs: `1.4.2` → `1.5.0`; 201 sealed Maven coordinates, including `io.mango:mango-docs-bundle:1.5.0`, `io.mango.tools.maven.plugin:mango-maven-plugin:1.5.0` and `io.mango.platform.workflow:mango-workflow-api:1.5.0`.
- npm: 27 packages advance — `@mango/common@2.3.2`、`@mango/admin-extension@1.1.6`、`@mango/ai@1.2.6`、`@mango/auth@1.0.43`、`@mango/file@1.2.6`、`@mango/detail@1.1.11`、`@mango/grid-layout@1.0.32`、`@mango/grid-widgets@1.0.38`、`@mango/home@1.0.31`、`@mango/information@1.1.6`、`@mango/pmo@1.5.0`、`@mango/rbac@1.3.1`、`@mango/site-shell@2.0.4`、`@mango/system@1.1.3`、`@mango/admin-pages@1.3.1`、`@mango/calendar@1.0.58`、`@mango/cms@1.1.3`、`@mango/job@1.0.51`、`@mango/link@1.0.44`、`@mango/notice@1.0.64`、`@mango/numgen@1.0.59`、`@mango/payment@1.0.50`、`@mango/template@1.0.59`、`@mango/workflow@1.0.67`、`@mango/admin-shell@1.1.4`、`@mango/workflow-business-example@1.0.66`、`@mango/admin@2.0.6`、`@mango/cli@1.4.4` — with `@mango/pmo@1.5.0` and `@mango/cli@1.4.4` as the governance and compatibility anchors.
- Exact topology, dependency order and checksums are generated in `mango-ui/.changeset/release-plan.json`.

### Published Packages

- Publish all 201 non-application Maven coordinates in release-plan order.
- Publish the 27 sealed npm tarballs in plan order: `@mango/common@2.3.2`、`@mango/admin-extension@1.1.6`、`@mango/ai@1.2.6`、`@mango/auth@1.0.43`、`@mango/file@1.2.6`、`@mango/detail@1.1.11`、`@mango/grid-layout@1.0.32`、`@mango/grid-widgets@1.0.38`、`@mango/home@1.0.31`、`@mango/information@1.1.6`、`@mango/pmo@1.5.0`、`@mango/rbac@1.3.1`、`@mango/site-shell@2.0.4`、`@mango/system@1.1.3`、`@mango/admin-pages@1.3.1`、`@mango/calendar@1.0.58`、`@mango/cms@1.1.3`、`@mango/job@1.0.51`、`@mango/link@1.0.44`、`@mango/notice@1.0.64`、`@mango/numgen@1.0.59`、`@mango/payment@1.0.50`、`@mango/template@1.0.59`、`@mango/workflow@1.0.67`、`@mango/admin-shell@1.1.4`、`@mango/workflow-business-example@1.0.66`、`@mango/admin@2.0.6`、`@mango/cli@1.4.4`.
- Application fat jars and coordinates outside the sealed plan are excluded.

### Business Impact

- Business approval lists gain a single batch query that returns every task state with sorting, paging, tenant-safe assignee mapping and a machine-readable termination cause; existing per-application endpoints keep working.
- `scope=ALL` requires `workflow:task:all` in addition to `workflow:task:list`, so the wider data range is an explicit permission decision rather than a default.
- Maven quality gate configuration becomes property-driven: teams can demote rules or adjust complexity and file-length thresholds without maintaining rule-file copies, and the plugin no longer forces a full Reactor on ordinary code changes.
- Required branch-protection checks shrink to `pr-contract-check` and `pmo-doc-check`; frontend quality results still exist on `main` and manual runs but no longer gate merges, so business repositories must align their PMO baseline.
- Frontend consumers receive formatting and contract fixes only; no props, events, exports or page keys changed.
- No database migration is introduced by this batch; the new workflow query is read-only against Flowable history tables.

### Upgrade Estimate

- Audience: Mango backend consumers using workflow task lists or the Maven quality gate, plus business repositories that mirror the PMO branch-protection baseline.
- Engineering Effort: 1-2 engineer-days for a consumer adopting the batch business query (page rewrite, permission grant, regression); 0.5 engineer-day for quality-gate property adoption; 0.5 engineer-day for the PMO baseline and npm closure upgrade.
- Execution Window: 2-4 hours per consumer including restart, permission verification and list-page regression.
- Service Downtime: one controlled backend restart window; no database migration is required.
- Rollback Effort: 1 engineer-day per consumer to restore the complete Maven `1.4.2` tuple, the previous PMO baseline and the previously verified npm closure.
- Assumptions: consumers can grant menu and permission codes through Resource Registry, have test workflow instances with returned and terminated tasks, and can re-run the quality gate in CI.

### Upgrade Notes

1. Upgrade the complete Mango Maven/docs tuple from `1.4.2` to `1.5.0`; do not update only one starter or module.
2. Grant `workflow:task:list` to roles that read business task lists, and `workflow:task:all` only to roles that need the unrestricted range.
3. Replace per-application workflow queries on business list pages with `POST /workflow/tasks/page-by-business-key`; send `businessKeys` and paginate when `list.size() < total` indicates more rows exist.
4. Do not send `deptIds` with `scope=SELF` or `scope=ALL`; `scope=ORG` is rejected in this version.
5. Update the project PMO baseline with `@mango/pmo@1.5.0` and confirm branch protection requires exactly `pr-contract-check` and `pmo-doc-check`.
6. Replace copied Checkstyle or PMD files with `mango.check.reportOnlyRules`, `mango.check.checkstyle.cyclomaticComplexityMax` and `mango.check.checkstyle.fileLengthMax` where only a threshold or rule demotion is needed.
7. Upgrade the npm closure to the versions in `Versions`, run `pnpm install` and rebuild the admin bundle.
8. Upgrade CLI consumers to `@mango/cli@1.4.4` and regenerate generated projects so the documented quality-gate properties apply.

### Verification

- `mvn verify` passed for the workflow modules before merge, covering `WorkflowTaskHistoryMapperIntegrationTest` against real Flowable history columns, scope and permission checks, tenant-safe `assigneeIds` mapping, `cancelCause` branches and null-last sorting.
- The Maven plugin tests cover `reportOnlyRules` and the Checkstyle threshold overrides, and the partial-versus-full Reactor selection is asserted by the scope classifier tests.
- PMO tool tests and the business baseline projection check passed for the reduced required-check set.
- Frontend quality and component contract checks passed on `main` after the formatting fixes; the npm packages build with unchanged public contracts.
- `catalog:check` reports a consistent Catalog projection on the source commit and the release plan re-computes 201 coordinates with matching topology.
- The Maven reactor and docs bundle were built once from the sealed candidate; all 201 coordinates were checked in publish and consume registries with matching checksums.
- A clean consumer resolved Maven `1.5.0`, `@mango/pmo@1.5.0` and `@mango/cli@1.4.4` from the consume registries and completed the pure consume-registry verification.

### Rollback

- Restore consumers to the complete Maven/docs `1.4.2` tuple, the previous PMO baseline and the previously verified npm closure; immutable coordinates are never overwritten.
- Rolling back the workflow query removes the batch endpoint; business list pages must return to per-application queries.
- Rolling back the PMO baseline restores `frontend-pr-quality` as a required context, which will block merges until frontend quality is green again.
- No data written by this batch needs repair; the new query is read-only and adds no migration.
- If registry visibility is ambiguous, stop and resume read-only status/repair using the same prepared candidate; never create a second candidate for the same coordinates.

### Audit History

- [PR #1197](https://github.com/HardyDou/mango/pull/1197) was delivered through PRs #1206 and #1209; it is referenced here for traceability and is not a separate entry in this batch.


## v2026.11.11-maven-1.4.2-complexity-rules-release - Mango Maven/docs 1.4.2 complexity rule tuning release - 2026-11-11

Status: `PUBLISHED_AND_VERIFIED`. Release plan digest `c63236cf9e83320b0e5ce127997f4a7bf6059ae6ef4289bbe77dc79717f11b6f`; prepared candidate `ba85e3edf85246b3c265c3a556ef71f40d782b67b398b9f502f80314e225479d` completed publication and consume verification for `@mango/cli@1.4.3` and 201 Maven coordinates. Tag and GitHub Release were created and verified.

### Pull Requests

- Changed: [PR #1203](https://github.com/HardyDou/mango/pull/1203) Raised the built-in Checkstyle `CyclomaticComplexity` limit from 15 to 20 and kept PMD free of method-level complexity reporting, so a single method with moderate branching is no longer blocked twice. Packages: the complete Maven/docs `1.4.2` tuple including `io.mango.tools.maven.plugin:mango-maven-plugin:1.4.2`, and `@mango/cli@1.4.3` for the generated template. Business Adaptation: upgrade the tuple and regenerate the project quality configuration; findings between 16 and 20 are now allowed.
- Fixed: [PR #1202](https://github.com/HardyDou/mango/pull/1202) Removed the PMD class-level total cyclomatic complexity rule, which summed every method in a class and blocked parsers and aggregate services whose methods were all individually compliant. Packages: the complete Maven/docs `1.4.2` tuple and `@mango/cli@1.4.3`. Business Adaptation: upgrade the tuple; projects that need a class-level constraint can supply their own ruleset through the documented override.

### Fixed

- Aggregate services and parsers with many individually simple methods no longer fail the quality gate because of the PMD class-level complexity sum.
- One method no longer gets two different complexity verdicts: PMD no longer reports method complexity, and the remaining method-level limit lives in Checkstyle with a single documented threshold.
- The generated full backend template ships the same PMD and Checkstyle files as the Maven plugin, so generated projects and plugin-driven builds stay aligned.

### Changed

- Method-level cyclomatic complexity limit is now `20` in the built-in Checkstyle ruleset, replacing the previous `15`.
- PMD class-level total complexity, NPath complexity and boolean-expression complexity remain disabled.
- The non-application Maven/docs tuple advances from `1.4.1` to `1.4.2` with 201 coordinates.
- `@mango/cli` advances from `1.4.2` to `1.4.3` because the generated quality configuration changed; no other npm package is republished.

### Versions

- Maven/docs: `1.4.1` → `1.4.2`; 201 sealed Maven coordinates, including `io.mango:mango-docs-bundle:1.4.2` and `io.mango.tools.maven.plugin:mango-maven-plugin:1.4.2`.
- npm: `@mango/cli@1.4.2` → `@mango/cli@1.4.3`; no other npm package is republished.
- Exact topology, dependency order and checksums are generated in `mango-ui/.changeset/release-plan.json`.

### Published Packages

- Publish all 201 non-application Maven coordinates in release-plan order.
- Publish `@mango/cli@1.4.3` as the generated compatibility closure.
- Application fat jars and coordinates outside the sealed plan are excluded; `@mango/pmo` is unchanged because no PMO rule, contract, Agent or Skill file changed in this batch.

### Business Impact

- Business builds keep defect, resource-leak, concurrency, dead-code and security rules, while complexity checks match real maintenance cost instead of class size.
- Methods with a complexity between 16 and 20 now pass; methods above 20 still fail with a Checkstyle finding.
- Classes with many small methods no longer fail because their complexities were summed.
- Projects that intentionally need a class-level constraint keep the documented `-Dmango.check.pmdRulesets` override and the `no-new-violations` baseline for legacy code.
- No API, database, menu, permission, tenant or runtime behavior change is introduced.

### Upgrade Estimate

- Audience: Mango backend consumers that run the Maven quality gate and generated projects that ship the bundled PMD and Checkstyle files.
- Engineering Effort: 0.25 engineer-day per consumer to upgrade the tuple, regenerate the quality configuration and confirm the build.
- Execution Window: 30 minutes per consumer including one CI build.
- Service Downtime: none; this batch changes build-time checks only.
- Rollback Effort: 0.5 engineer-day per consumer to restore the complete Maven `1.4.1` tuple and `@mango/cli@1.4.2`.
- Assumptions: consumers build through the documented Maven entry and can regenerate generated projects with the CLI.

### Upgrade Notes

1. Upgrade the complete Mango Maven/docs tuple from `1.4.1` to `1.4.2`; do not update only one starter or module.
2. Upgrade CLI consumers to `@mango/cli@1.4.3` when the CLI is used.
3. Regenerate or update generated projects so `config/quality/pmd-mango.xml` and `config/quality/checkstyle.xml` match the published rulesets; do not keep the old complexity configuration locally.
4. Remove suppressions that only existed because of the previous `15` limit or the class-level sum.
5. Keep `-Dmango.check.gate=no-new-violations` and the baseline for legacy code; do not disable the gate to work around a remaining finding.
6. Use `-Dmango.check.pmdRulesets` only when a project deliberately needs stricter class-level constraints.

### Verification

- The ruleset contract test and the Checkstyle configuration resolver test passed before merge and assert the plugin rulesets, the CLI template copies and the documented thresholds stay in sync.
- `mvn verify` passed on the affected tools modules; the workflow and notification behavior from earlier batches is untouched.
- A build with `gate=all` confirmed that a class with many simple methods and a method of complexity 16-20 now passes while a method above 20 still fails.
- `catalog:check` reports a consistent Catalog projection on the source commit and the release plan re-computes 201 coordinates with matching topology.
- The Maven reactor and docs bundle were built once from the sealed candidate; all 201 coordinates were checked in publish and consume registries with matching checksums.
- A clean consumer resolved Maven `1.4.2` and `@mango/cli@1.4.3` from the consume registries and completed the pure consume-registry verification.

### Rollback

- Restore consumers to the complete Maven/docs `1.4.1` tuple and `@mango/cli@1.4.2`; immutable coordinates are never overwritten.
- Rolling back restores the `15` method-level limit and the PMD class-level sum, so previously excluded findings will block `gate=all` again; restore any suppressions removed during the upgrade.
- No data written by this batch needs repair; preserve CI reports as evidence of which rules applied.
- If registry visibility is ambiguous, stop and resume read-only status/repair using the same prepared candidate; never create a second candidate for the same coordinates.

### Audit History

- [PR #1197](https://github.com/HardyDou/mango/pull/1197) was delivered through PRs #1202 and #1203; it is referenced here for traceability and is not a separate entry in this batch.


## v2026.11.11-maven-1.4.1-pmd-ruleset-v3-release - Mango Maven/docs 1.4.1 PMD ruleset v3 release - 2026-11-11

Status: `PUBLISHED_AND_VERIFIED`. Release plan digest `947dbc5e9df4f3cbf2e90f597412d15294402bc63af3458ac0d4e8e878da4adf`; prepared candidate `01471e22e5710fbee2eeca0bfe71030e98b1bf0cb50243c989b68da60d8026c8` completed publication and consume verification for `@mango/cli@1.4.2` and 201 Maven coordinates. Tag and GitHub Release were created and verified.

### Pull Requests

- Fixed: [PR #1199](https://github.com/HardyDou/mango/pull/1199) Narrowed the Mango Java ruleset to high-value checks: `pmd-mango.xml` drops from 55 to 24 rules and keeps only rules that locate real defects, resource leaks, concurrency correctness problems, dead code and basic security issues. Packages: the complete Maven/docs `1.4.1` tuple including `io.mango.tools.maven.plugin:mango-maven-plugin:1.4.1`, and `@mango/cli@1.4.2` for the generated template ruleset. Business Adaptation: upgrade the tuple; projects that were blocked by `gate=all` on naming, Javadoc, NPath complexity, literal extraction, micro-performance or generic exception capture no longer fail those checks, and the PMD baseline stays as-is.

### Fixed

- `gate=all` no longer blocks business repositories on rules that do not change code correctness: parameter and local-variable naming, Javadoc form, NPath complexity, duplicate-literal extraction, micro-performance and generic exception capture were removed from the enforced ruleset.
- The generated full backend template ships the same narrowed ruleset as the Maven plugin, so a generated project and a plugin-driven build no longer disagree about which PMD rules apply.

### Added

- `JavaQualityRulesetContractTest` locks the ruleset contract: the reviewed rule set, the excluded high-noise rules and the template copy must stay in sync.
- Maven tools, parent POM and CLI README document the narrowed ruleset, the `-Dmango.check.pmdRulesets 指向自定义规则集文件` override and the `no-new-violations` baseline boundary.

### Changed

- The non-application Maven/docs tuple advances from `1.4.0` to `1.4.1` with 201 coordinates.
- `@mango/cli` advances from `1.4.1` to `1.4.2` because the generated project ruleset changed; no other npm package is republished.
- The ruleset description now states that excluded checks are deliberately not part of `gate=all` because they are high-noise, low-payoff or conflicting with Mango architecture rules.

### Versions

- Maven/docs: `1.4.0` → `1.4.1`; 201 sealed Maven coordinates, including `io.mango:mango-docs-bundle:1.4.1` and `io.mango.tools.maven.plugin:mango-maven-plugin:1.4.1`.
- npm: `@mango/cli@1.4.1` → `@mango/cli@1.4.2`; no other npm package is republished.
- Exact topology, dependency order and checksums are generated in `mango-ui/.changeset/release-plan.json`.

### Published Packages

- Publish all 201 non-application Maven coordinates in release-plan order.
- Publish `@mango/cli@1.4.2` as the generated compatibility closure.
- Application fat jars and coordinates outside the sealed plan are excluded; `@mango/pmo` is unchanged because no PMO rule, contract, Agent or Skill file changed in this batch.

### Business Impact

- Business builds see a smaller, higher-signal quality gate: defect, resource-leak, concurrency, dead-code and security rules stay enabled, while style and micro-optimization rules stop blocking merges.
- Existing repositories keep their current baseline behavior; teams that want stricter rules can still override the ruleset path, and teams with legacy code keep using `no-new-violations`.
- Generated projects receive the same ruleset as the plugin, so upgrading the CLI and the Maven tuple together keeps local and CI results identical.
- No API, database, menu, permission, tenant or runtime behavior change is introduced; workflow return and notification behavior from `1.4.0` is unchanged.

### Upgrade Estimate

- Audience: Mango backend consumers that run the Maven quality gate and generated projects that ship the bundled PMD ruleset.
- Engineering Effort: 0.25-0.5 engineer-day per consumer to upgrade the tuple, remove stale rule suppressions and confirm the build result.
- Execution Window: 1 hour per consumer including one CI build and a rule-report review.
- Service Downtime: none; this batch changes build-time checks only.
- Rollback Effort: 0.5 engineer-day per consumer to restore the complete Maven `1.4.0` tuple and `@mango/cli@1.4.1`.
- Assumptions: consumers build through the documented Maven entry, keep CI logs for PMD findings, and can regenerate generated projects with the CLI.

### Upgrade Notes

1. Upgrade the complete Mango Maven/docs tuple from `1.4.0` to `1.4.1`; do not update only one starter or module.
2. Upgrade CLI consumers to `@mango/cli@1.4.2` when the CLI is used.
3. Regenerate or update generated projects so `config/quality/pmd-mango.xml` matches the published plugin ruleset; do not keep the old 55-rule file locally.
4. Remove suppressions that only existed for the excluded checks (naming, Javadoc, NPath, literal extraction, micro-performance, generic exception capture).
5. Keep `-Dmango.check.gate=no-new-violations` and the PMD baseline for legacy code; do not disable the gate to work around a remaining finding.
6. If a project needs stricter checks, override with `-Dmango.check.pmdRulesets 指向自定义规则集文件` instead of editing the bundled ruleset in place.

### Verification

- The ruleset contract test passed before merge and asserts that the plugin ruleset, the CLI template copy and the documented exclusions stay in sync.
- `mvn verify` passed on the affected tools modules, and the workflow/notification behavior from `1.4.0` is untouched.
- A repository build with `gate=all` was used to confirm the previously blocking style findings no longer fail while defect-class rules still run.
- `catalog:check` reports a consistent Catalog projection on the source commit and the release plan re-computes 201 coordinates with matching topology.
- The Maven reactor and docs bundle were built once from the sealed candidate; all 201 coordinates were checked in publish and consume registries with matching checksums.
- A clean consumer resolved Maven `1.4.1` and `@mango/cli@1.4.2` from the consume registries and completed the pure consume-registry verification.

### Rollback

- Restore consumers to the complete Maven/docs `1.4.0` tuple and `@mango/cli@1.4.1`; immutable coordinates are never overwritten.
- Rolling back restores the 55-rule set, so the previously excluded style findings will block `gate=all` again; restore any suppressions removed during the upgrade.
- No data written by this batch needs repair; preserve CI reports as evidence of which rules applied.
- If registry visibility is ambiguous, stop and resume read-only status/repair using the same prepared candidate; never create a second candidate for the same coordinates.

### Audit History

- [PR #1197](https://github.com/HardyDou/mango/pull/1197) and [PR #1198](https://github.com/HardyDou/mango/pull/1198) were delivered through PR #1199; they are referenced here for traceability and are not separate entries in this batch.


## v2026.11.10-maven-1.4.0-workflow-return-assignee-release - Mango Maven/docs 1.4.0 workflow return assignee release - 2026-11-10

Status: `PUBLISHED_AND_VERIFIED`. Release plan digest `fcb01cbea0315c0fd27d275e618b4eebfc1d38284010a536130e8c0f6a1964fe`; prepared candidate `71ab4961579d995af8c35b918fdc05794c991c8567e5bd53359a1dca4f0ca145` completed publication and consume verification for `@mango/cli@1.4.1` and 201 Maven coordinates. Tag and GitHub Release were created and verified.

### Pull Requests

- Added: [PR #1194](https://github.com/HardyDou/mango/pull/1194) Added an optional `targetAssigneeUserId` to `POST /workflow/tasks/return`, so a return can name the handler of the task created on the target node instead of inheriting the node configuration or auto-dispatch result. Packages: the complete Maven/docs `1.4.0` tuple and the generated `@mango/cli@1.4.1` closure. Business Adaptation: upgrade the tuple; approval pages that need a specific handler can pass the user ID and should surface `TASK_INVALID` when the target user is invalid or the return would create more than one task.

### Fixed

- Returning a workflow task no longer silently ignores which handler should own the returned task: the requested handler is validated and applied before the target task is created.
- A return that would create zero or multiple tasks on the target node now fails with `TASK_INVALID` and rolls back, instead of leaving a partially assigned task.

### Added

- `ReturnWorkflowTaskCommand.targetAssigneeUserId` accepts an `identity_user.id` (recommended) or username and overrides the target node configuration and automatic dispatch for the returned task.
- `WorkflowReturnTaskAssigner` centralizes target handler resolution so the return path validates tenant membership, enabled state and single-task creation in one place.
- The workflow module README, business approval guide, capability map and a standard delivery record document the new parameter and its failure boundaries.

### Changed

- The non-application Maven/docs tuple advances from `1.3.0` to `1.4.0` with 201 coordinates.
- `@mango/cli` advances from `1.4.0` to `1.4.1` as the generated Maven compatibility closure; no other npm package is republished.
- Returning with an explicit handler only requires permission to complete the current task; it does not require the caller to be a candidate of the target node or to hold the target node `transfer` action.

### Versions

- Maven/docs: `1.3.0` → `1.4.0`; 201 sealed Maven coordinates, including `io.mango:mango-docs-bundle:1.4.0` and `io.mango.platform.workflow:mango-workflow-{api,core,starter,starter-remote}:1.4.0`.
- npm: `@mango/cli@1.4.0` → `@mango/cli@1.4.1`; no other npm package is republished.
- Exact topology, dependency order and checksums are generated in `mango-ui/.changeset/release-plan.json`.

### Published Packages

- Publish all 201 non-application Maven coordinates in release-plan order.
- Publish `@mango/cli@1.4.1` as the generated compatibility closure.
- Application fat jars and coordinates outside the sealed plan are excluded; `@mango/pmo` is unchanged because no PMO rule, contract, Agent or Skill file changed in this batch.

### Business Impact

- Approval pages can now decide who receives a returned task, which removes the manual reassignment step that previously followed a return to a shared or auto-dispatched node.
- Callers keep their existing permission boundary: completing the current task is enough, and the target node candidate or `transfer` action is not required.
- Invalid requests fail closed: a handler who is not an enabled member of the current tenant, or a return that would create more than one task, fails with `TASK_INVALID` and rolls back.
- Requests that omit `targetAssigneeUserId` keep the previous behavior, including target node configuration and automatic dispatch.
- No database migration, menu, permission or tenant boundary change is introduced; notification behavior and the `1.3.0` PMD ruleset are unchanged.

### Upgrade Estimate

- Audience: Mango backend consumers that embed workflow approval pages or call `POST /workflow/tasks/return` directly.
- Engineering Effort: 0.25-0.5 engineer-day per consumer to upgrade the tuple, pass the new parameter where a specific handler is required and add the failure handling.
- Execution Window: 1 hour per consumer including restart and a return-with-handler regression.
- Service Downtime: one controlled backend restart window; no database migration is introduced.
- Rollback Effort: 0.5 engineer-day per consumer to restore the complete Maven `1.3.0` tuple and the previously verified CLI tuple.
- Assumptions: consumers have a test workflow instance with at least two user tasks, at least two enabled tenant members, and access to workflow task logs.

### Upgrade Notes

1. Upgrade the complete Mango Maven/docs tuple from `1.3.0` to `1.4.0`; do not update only one starter or module.
2. Upgrade CLI consumers to `@mango/cli@1.4.1` when the CLI is used.
3. Pass `targetAssigneeUserId` (prefer `identity_user.id`) on `POST /workflow/tasks/return` when the returned task must go to a specific handler.
4. Handle `TASK_INVALID`: it is returned when the target user is not an enabled member of the current tenant, when the target node produces no task, when the return creates more than one task, or when the process would stay on the original node.
5. Keep the previous request shape for returns that should follow node configuration or automatic dispatch; the parameter is optional and defaults to the existing behavior.
6. Verify one return with an explicit handler and one return without it in a test environment before production rollout.

### Verification

- `mvn verify` passed for the workflow modules before merge, including the return-assignee integration tests that cover explicit handler assignment, invalid tenant membership, multiple target tasks and rollback on `TASK_INVALID`.
- The workflow README, business integration guide and capability map were updated together with the API contract.
- `catalog:check` reports a consistent Catalog projection on the source commit and the release plan re-computes 201 coordinates with matching topology.
- The Maven reactor and docs bundle were built once from the sealed candidate; all 201 coordinates were checked in publish and consume registries with matching checksums.
- A clean consumer resolved Maven `1.4.0` and `@mango/cli@1.4.1` from the consume registries and completed the pure consume-registry verification.

### Rollback

- Restore consumers to the complete Maven/docs `1.3.0` tuple and the previously verified `@mango/cli@1.4.0` tuple; immutable coordinates are never overwritten.
- Rolling back the return-assignee feature restores the previous behavior where the returned task follows node configuration or automatic dispatch; approval pages must stop sending `targetAssigneeUserId`.
- Tasks already created with an explicit handler stay assigned; reassign them through the existing workflow task operations instead of editing workflow tables.
- No data written by this batch needs repair; preserve workflow task history and return logs as evidence.
- If registry visibility is ambiguous, stop and resume read-only status/repair using the same prepared candidate; never create a second candidate for the same coordinates.

### Audit History

- [PR #1191](https://github.com/HardyDou/mango/pull/1191) was delivered through PR #1194; it is referenced here for traceability and is not a separate entry in this batch.


## v2026.11.10-maven-1.3.0-pmd7-workflow-notice-release - Mango Maven/docs 1.3.0 PMD 7 and workflow notification release - 2026-11-10

Status: `PUBLISHED_AND_VERIFIED`. Release plan digest `7e5709e63dade4bdf0cdbd4a574fd3e5fc5c350a15d45dc547d3f7c030700fe6`; prepared candidate `1843fd07cc8e4d38611121910d83a1850cb560c0ded388938a721351f3f2a5b4` completed publication and consume verification for 4 npm packages and 201 Maven coordinates. Tag and GitHub Release were created and verified.

### Pull Requests

- Changed: [PR #1188](https://github.com/HardyDou/mango/pull/1188) Upgraded the Java quality gate to PMD 7 (`maven-pmd-plugin` 3.28.0) with type resolution restored for Java 8-21, replaced the P3C 2.1.1 ruleset with the built-in Mango Java ruleset v2 (`pmd-mango.xml`), and made PMD processing errors block the build instead of being reported as a pass. Packages: the complete Maven/docs `1.3.0` tuple including `io.mango.tools.maven.plugin:mango-maven-plugin:1.3.0`, and the generated `@mango/cli@1.4.0` closure. Business Adaptation: upgrade the tuple, then regenerate or update the project PMD configuration because generated projects now ship `config/quality/pmd-mango.xml` instead of the P3C rulesets.
- Added: [PR #1189](https://github.com/HardyDou/mango/pull/1189) Made default workflow notifications switchable and configurable: `mango.workflow.notice.enabled=false` disables the default subscriber, message templates declare `SYNC_ONCE` so operations edits are no longer overwritten, and `customConfig.viewQuery` plus `viewActionLabel` let declarations produce query-scoped in-app targets and button labels for terminal notifications. Packages: the Maven tuple containing `io.mango.platform.workflow:mango-workflow-*:1.3.0` and `io.mango.platform.notice:mango-notice-*:1.3.0`, plus `@mango/notice@1.0.63`. Business Adaptation: upgrade the tuple; consumers that previously removed the notification bean through reflection can switch to the documented property, and approval declarations can add `viewQuery`/`viewActionLabel`.
- Fixed: [PR #1184](https://github.com/HardyDou/mango/pull/1184) Notification targets now fall back to the message center when the declared target cannot be resolved, so a bell notification button never becomes a dead end. Packages: `@mango/notice@1.0.63`, `@mango/admin-shell@1.1.3` and `@mango/admin@2.0.5`. Business Adaptation: upgrade the npm closure; existing target keys, parameters and callback semantics are unchanged.
- Fixed: [PR #1187](https://github.com/HardyDou/mango/pull/1187) Mango Java rulesets now reach business builds through a parent-level property instead of a path resolved per project, so custom ruleset overrides work in generated projects. Packages: the Maven tuple containing `io.mango.tools.maven.plugin:mango-maven-plugin:1.3.0` and `io.mango:mango-parent:1.3.0`. Business Adaptation: upgrade the tuple; overrides that previously hard-coded a ruleset file path can move to the documented property.
- Fixed: [PR #1186](https://github.com/HardyDou/mango/pull/1186) Bundled the Java rulesets inside the Maven plugin so business repositories no longer need external ruleset files, while still allowing per-project adjustment. Packages: the Maven tuple containing `io.mango.tools.maven.plugin:mango-maven-plugin:1.3.0`. Business Adaptation: upgrade the tuple and delete project-local ruleset copies that only existed to satisfy the plugin.
- Changed: [PR #1190](https://github.com/HardyDou/mango/pull/1190) Merged the PMD 7 follow-up fixes and refreshed the Mango PMD 7 baseline for the whole Reactor. Packages: none beyond the `1.3.0` tuple above. Business Adaptation: no separate action; the refreshed baseline is the reference for the upgraded ruleset.

### Fixed

- Notification target resolution failures fall back to the message center instead of showing a warning and leaving the user on the current page; the bell interaction still reports completion to the caller.
- PMD processing errors now fail the build. Previously an empty or failed analysis could be reported as `PASS`, hiding rules that never ran.
- Custom PMD rulesets declared in a business project now take effect through a parent-level property, fixing overrides that were silently ignored in generated projects.

### Added

- Built-in Mango Java ruleset v2 (`config/quality/pmd-mango.xml`) shipped inside the Maven plugin, replacing the P3C 2.1.1 rule files and their plugin dependency.
- `mango.workflow.notice.enabled` property to disable the default workflow notification subscriber without removing beans through reflection.
- `customConfig.viewQuery` and `customConfig.viewActionLabel` for workflow business approval declarations, propagated to `WorkflowBusinessApplyVO` and `WorkflowEventPayloadVO` and used to build terminal notification targets and button labels.
- Mango PMD 7 inventory baseline for the complete Reactor.

### Changed

- The non-application Maven/docs tuple advances from `1.2.0` to `1.3.0` with 201 coordinates, because the Java quality gate tooling and the workflow notification contract both change.
- npm: `@mango/notice` `1.0.62` → `1.0.63`, `@mango/admin-shell` `1.1.2` → `1.1.3`, `@mango/admin` `2.0.4` → `2.0.5`, `@mango/cli` `1.3.11` → `1.4.0` for the new generated-project ruleset.
- Notice message template declarations are now `SYNC_ONCE`, so declaration upgrades no longer overwrite operator-maintained titles, bodies or enabled state.
- Generated full backend projects use `maven-pmd-plugin` 3.28.0 with the Mango ruleset instead of P3C, and `check-cli` guards the ruleset file and plugin configuration.

### Versions

- Maven/docs: `1.2.0` → `1.3.0`; 201 sealed Maven coordinates, including `io.mango:mango-docs-bundle:1.3.0`, `io.mango.tools.maven.plugin:mango-maven-plugin:1.3.0` and `io.mango:mango-parent:1.3.0`.
- npm: `@mango/notice@1.0.63`, `@mango/admin-shell@1.1.3`, `@mango/admin@2.0.5`, `@mango/cli@1.4.0`; no other npm package is republished.
- Exact topology, dependency order and checksums are generated in `mango-ui/.changeset/release-plan.json`.

### Published Packages

- Publish all 201 non-application Maven coordinates in release-plan order, including the tools, parent and docs bundle coordinates that carry the PMD 7 ruleset.
- Publish `@mango/notice@1.0.63`, `@mango/admin-shell@1.1.3`, `@mango/admin@2.0.5` and `@mango/cli@1.4.0` in plan order.
- Application fat jars and coordinates outside the sealed plan are excluded; `@mango/pmo` is unchanged because no PMO rule, contract, Agent or Skill file changed in this batch.

### Business Impact

- Business projects build with PMD 7 and the Mango ruleset v2; generated projects ship the new ruleset file and plugin configuration, and consumers that kept local ruleset copies can delete them.
- PMD analysis failures now block the build, so a previously green project can fail until the reported processing error or new rule violation is fixed.
- Workflow default notifications can be disabled with one property; teams that patched the Spring context by reflection should replace that workaround.
- Operators keep their edits to notification templates because declarations no longer overwrite title, body or enabled state on upgrade.
- Terminal workflow notifications can now open a query-scoped page with a declared button label, and the bell no longer leaves users on a dead-end page.
- No database migration, menu, permission or tenant boundary change is introduced by this batch; `mango-integration`, file preview and cold baseline behavior are unchanged.

### Upgrade Estimate

- Audience: Mango backend consumers using the Maven quality gate, custom PMD rulesets or workflow notifications, and frontend consumers of the notice and admin npm closure.
- Engineering Effort: 0.5-1 engineer-day per backend consumer to upgrade the tuple, remove project-local rulesets and fix any new PMD finding; 0.5 engineer-day for consumers that only upgrade dependencies; 0.25 engineer-day for the npm closure upgrade.
- Execution Window: 1-2 hours per consumer including build verification and a notification smoke test.
- Service Downtime: none for the quality gate change; one controlled backend restart for consumers adopting the new workflow notification properties or templates.
- Rollback Effort: 0.5 engineer-day per consumer to restore the complete Maven `1.2.0` tuple and the previously verified npm closure.
- Assumptions: consumers run the documented Maven build entry, have CI logs available for PMD findings, and can verify notifications with a test workflow instance.

### Upgrade Notes

1. Upgrade the complete Mango Maven/docs tuple from `1.2.0` to `1.3.0`; do not update only one starter or module.
2. Run the project build once and review PMD output: processing errors now fail the build, and ruleset v2 may report findings that P3C did not.
3. Delete project-local copies of the P3C rulesets and point custom overrides at the parent-level ruleset property; the plugin now bundles the Mango ruleset.
4. Upgrade the npm closure to `@mango/notice@1.0.63`, `@mango/admin-shell@1.1.3`, `@mango/admin@2.0.5` and `@mango/cli@1.4.0`; run `pnpm install` and rebuild the admin bundle.
5. Replace reflection-based removal of the default workflow notification bean with `mango.workflow.notice.enabled=false` when notifications must be off.
6. Review workflow business approval declarations and add `viewQuery`/`viewActionLabel` where the terminal notification should open a query-scoped page or show a specific button label.
7. Regenerate or upgrade generated projects with `@mango/cli@1.4.0` so `config/quality/pmd-mango.xml` and the PMD plugin configuration match the published ruleset.
8. Smoke test the notification bell for a target whose page is not registered: it must navigate to the message center instead of stopping on the current page.

### Verification

- `mvn verify` passed for the affected modules before merge: maven plugin ruleset resolution and PMD 7 execution, workflow notification configuration, notice declaration handling and the Reactor-wide PMD 7 baseline refresh.
- The PMD 7 baseline workflow regenerated the complete inventory and the committed baseline matches the upgraded ruleset.
- Notice target fallback is covered by the frontend target specs added with the fix; workflow notification changes are covered by the workflow module integration tests and the documented verification entry.
- `catalog:check` reports a consistent Catalog projection on the source commit and the release plan re-computes 201 coordinates with matching topology.
- The Maven reactor and docs bundle were built once from the sealed candidate; all 201 coordinates were checked in publish and consume registries with matching checksums, and a clean consumer resolved Maven `1.3.0` plus the four sealed npm tarballs from the consume registries.

### Rollback

- Restore consumers to the complete Maven/docs `1.2.0` tuple and the previously verified npm closure; immutable coordinates are never overwritten.
- Rolling back the quality gate restores P3C rules and the non-blocking processing behavior; revert any ruleset v2 fixes only together with that rollback.
- Rolling back the workflow notification change re-enables the unconditional subscriber and the `SYNC_ALWAYS` template declarations, which will override operator edits again.
- No data written by this batch needs repair; preserve CI logs and notification records as evidence.
- If registry visibility is ambiguous, stop and resume read-only status/repair using the same prepared candidate; never create a second candidate for the same coordinates.

### Audit History

- [PR #1170](https://github.com/HardyDou/mango/pull/1170), [PR #1182](https://github.com/HardyDou/mango/pull/1182) and [PR #1188](https://github.com/HardyDou/mango/pull/1188) issues were delivered through the release-bearing PRs listed above; they are referenced here for traceability and are not separate entries in this batch.


## v2026.11.09-maven-1.2.0-integration-release - Mango Maven/docs 1.2.0 integration application management release - 2026-11-09

Status: `PUBLISHED_AND_VERIFIED`. Release plan digest `3825fcbedd22ad74d0759af67ce7684de4bdc3a30924ad2d0fee5d9cb183f7c0`; prepared candidate `b0b472c217519588c648046171a6861de1536470e864fe2f1ab07568aea5268d` completed publication and consume verification for 27 npm packages and 201 Maven coordinates. Tag and GitHub Release were created and verified.

### Pull Requests

- Added: [PR #1178](https://github.com/HardyDou/mango/pull/1178) Delivered the integration application management capability: new `mango-integration` Maven module (api/support/core/starter), connector definitions, encrypted credentials with rotation history and read audit, connection instances, declaration SPI, auth toolkit, unified `IntegrationClient` with call records, admin pages for definitions and instances, plus micro-application overview and frontend runtime health check in authorization. Packages: five new Maven coordinates `io.mango.platform.integration:mango-integration{,-api,-support,-core,-starter}:1.2.0`, `@mango/rbac@1.3.0`, `@mango/admin-pages@1.3.0` and the generated npm closure. Business Adaptation: upgrade the complete tuple, declare the `integration` Flyway module, grant the new menu and permission codes through Resource Registry, and configure the SM4 key required by credential encryption.
- Fixed: [PR #1177](https://github.com/HardyDou/mango/pull/1177) Routed file preview by file extension so archives no longer enter PDF conversion, made Office conversion artifacts readable inside the embedded preview iframe without a second login, preferred LibreOffice with explicit Aspose fallback, added ODT/ODS/ODP, moved 7z to commons-compress, and trusted the configured `source-base-url` host automatically. Packages: the Maven tuple containing `io.mango.platform.file.preview:mango-file-preview-{api,core,engine,starter}:1.2.0`, `io.mango.infra.fileproc:mango-infra-fileproc*:1.2.0` and the generated `@mango/cli@1.3.11` closure. Business Adaptation: upgrade the tuple, then review `mango.file-preview.source-base-url` and remove manual `trust.host` duplication.
- Fixed: [PR #1180](https://github.com/HardyDou/mango/pull/1180) Made workflow task return fail-closed: returning to a completed user task resolves gateway targets upstream, and a return that leaves the process on the original node or produces no pending task now fails with `TASK_INVALID` and rolls back instead of reporting silent success. Packages: the Maven tuple containing `io.mango.platform.workflow:mango-workflow-*:1.2.0`. Business Adaptation: upgrade the tuple; approval pages that call `POST /workflow/tasks/return` must handle the new failure instead of assuming success.
- Fixed: [PR #1167](https://github.com/HardyDou/mango/pull/1167) Unified the build-time cold baseline switch: `mango.baseline.enabled` with stale BSQL and manifest cleanup, database-state-first runtime decision, migration-less modules skipped with a WARN during cold baseline, CLI full backend template preset generation execution plus `MANGO_COLD_BASELINE_ENABLED`, real Flyway module declarations, KV cache/rate-limiter enabled and the duplicate authorization security chain removed. Packages: the complete Maven/docs `1.2.0` tuple and generated `@mango/cli@1.3.11` closure. Business Adaptation: decide per build whether the artifact ships a baseline via `-Dmango.baseline.enabled=true`; plain builds now clean stale generated baseline resources.
- Fixed: [PR #1173](https://github.com/HardyDou/mango/pull/1173) Centered `MangoDialog` inside the Element Plus `align-center` overlay (#1169) and removed the unused xdocreport POI 3 converters that leaked `org.apache.poi:ooxml-schemas:1.1` into consumers of `mango-file-preview-engine` (#1171). Packages: `@mango/common@2.3.1` with its generated npm closure and the Maven tuple containing `io.mango.platform.file.preview:mango-file-preview-engine:1.2.0`. Business Adaptation: upgrade the npm closure and delete manual `org.apache.poi:ooxml-schemas` exclusions from consumer POMs.
- Added: [PR #1176](https://github.com/HardyDou/mango/pull/1176) Added real MySQL regression coverage for historical tenantless Resource Registry rows across `AUTH_SUBJECT_ROLE` and `IDENTITY_USER`, with a switchable `MANGO_REGISTRY_IT_DB_*` datasource and a `_resource_it` database guard. Packages: none published; test sources and documentation only. Business Adaptation: no dependency action; the published docs bundle carries the new README and FAQ wording.
- Changed: [PR #1181](https://github.com/HardyDou/mango/pull/1181) Regenerated the stale Catalog projection for the `mango-integration` coordinates and aligned the system KV capability fragment with the platform monolith. Packages: none; track-derived governance files only. Business Adaptation: no consumer action; this restores the published Catalog and CLI projections used by the release plan.
- Changed: [PR #1166](https://github.com/HardyDou/mango/pull/1166) Closed out the previously completed Maven/docs `1.1.5` publication. Packages: none; release metadata only. Business Adaptation: no consumer action; this establishes the successful `1.1.5` baseline for the current batch.

### Fixed

- File preview now selects the rendering path by file extension: PDF files use PDF.js directly, Office documents and ODT/ODS/ODP convert asynchronously, and archives, spreadsheets, images, text and media go straight to the engine instead of failing in PDF conversion.
- Office conversion artifacts can be read inside the embedded preview iframe without a second login; `preview-progress`, `preview-content` and `preview-artifact` are public endpoints guarded by the entry token.
- Office conversion prefers LibreOffice and only falls back to Aspose when `mango.fileproc.convert.office-to-pdf-enabled` is explicitly disabled; a conversion `Error` now records the failure and marks the task `FAILED` instead of leaving a stuck task.
- Configuring `mango.file-preview.source-base-url` automatically adds its host to the engine trust list, so gateway deployments no longer duplicate `trust.host` entries.
- Workflow task return is fail-closed: a return that leaves the process on the original node or yields no pending task fails with `TASK_INVALID` and rolls back, and gateway targets resolve upstream to the nearest completed user task.
- `mango-file-preview-engine` no longer passes `org.apache.poi:ooxml-schemas:1.1` to consumers, so POI 5 workbook parsing no longer fails with `NoSuchFieldError ... DocumentFactory Factory`.
- `MangoDialog` is centered under Element Plus `align-center` and its height follows the content instead of being stretched to `--mango-dialog-max-height`.
- Cold baseline resolves database state before reading `B*` resources, skips migration-less declared modules with a WARN, and cleans stale generated baseline resources when the build switch is off.

### Added

- `mango-integration` platform module: connector definitions with config/auth schemas, capability and tag metadata, encrypted credentials with rotation history and read audit, connection instances with connection testing, declaration SPI, auth toolkit and a unified `IntegrationClient` that records calls.
- Admin pages for integration applications, integration connectors and micro applications, registered through `@mango/rbac` and `@mango/admin-pages` with `integration:*` permission codes and `AUTH_MENU` resource declarations.
- Micro-application overview and frontend runtime health check in `mango-authorization`.
- `mango.baseline.enabled` build switch with stale-resource cleanup and the `MANGO_COLD_BASELINE_ENABLED` runtime switch in the CLI full backend template.
- `check-cli` guards for Flyway module declarations, KV capabilities, the security filter chain and the cold baseline switch in generated projects.
- Real MySQL regression coverage for historical tenantless Resource Registry rows.

### Changed

- The complete non-application Maven/docs tuple advances from `1.1.5` to `1.2.0` with 201 coordinates, because the batch introduces the new `mango-integration` module and a consumer-visible file-preview and workflow behavior change.
- npm: `@mango/common` `2.3.0` → `2.3.1`, `@mango/rbac` `1.2.0` → `1.3.0`, `@mango/admin-pages` `1.2.2` → `1.3.0`, `@mango/cli` `1.3.10` → `1.3.11`, plus the generated patch closure.
- The monolith and CLI full backend template declare the `integration` Flyway module and no longer declare the migration-less `notification` module.
- The platform Catalog projection is regenerated so the tracked Maven coordinate list includes the integration modules.

### Versions

- Maven/docs: `1.1.5` → `1.2.0`; 201 sealed Maven coordinates, including `io.mango:mango-docs-bundle:1.2.0` and the five `io.mango.platform.integration:mango-integration*` coordinates.
- npm: 27 packages advance; `@mango/rbac` and `@mango/admin-pages` take a minor bump for new public views, API and page keys, and the remaining packages take their generated patch step.
- Exact topology, dependency order and checksums are generated in `mango-ui/.changeset/release-plan.json`.

### Published Packages

- Publish all 201 non-application Maven coordinates in release-plan order, including the integration module closure.
- Publish the 27 sealed npm tarballs in plan order: `@mango/common@2.3.1`, `@mango/admin-extension@1.1.5`, `@mango/ai@1.2.5`, `@mango/auth@1.0.42`, `@mango/file@1.2.5`, `@mango/detail@1.1.10`, `@mango/grid-layout@1.0.31`, `@mango/grid-widgets@1.0.37`, `@mango/home@1.0.30`, `@mango/information@1.1.5`, `@mango/rbac@1.3.0`, `@mango/site-shell@2.0.3`, `@mango/system@1.1.2`, `@mango/admin-pages@1.3.0`, `@mango/calendar@1.0.57`, `@mango/cms@1.1.2`, `@mango/job@1.0.50`, `@mango/link@1.0.43`, `@mango/notice@1.0.62`, `@mango/numgen@1.0.58`, `@mango/payment@1.0.49`, `@mango/template@1.0.58`, `@mango/workflow@1.0.66`, `@mango/admin-shell@1.1.2`, `@mango/workflow-business-example@1.0.65`, `@mango/admin@2.0.4`, `@mango/cli@1.3.11`.
- Application fat jars and coordinates outside the sealed plan are excluded; `@mango/pmo` is unchanged because no PMO rule, contract, Agent or Skill file changed in this batch.

### Business Impact

- Consumers that add `mango-integration-starter` gain integration connector, credential and instance management with tenant-scoped tables, `integration:*` permission codes and `AUTH_MENU` resource declarations; menus and buttons arrive through Resource Registry, not Flyway SQL.
- Integration credentials are stored encrypted for secret fields and masked for certificates; saving and rotating writes rotation history, and business reads write an access log without credential plaintext.
- File preview behavior becomes extension-driven: archives no longer fail in PDF conversion, Office artifacts load inside the iframe, and the engine host allowlist stays enforced for SSRF protection.
- Workflow task return no longer reports silent success; business approval pages must handle `TASK_INVALID` for returns that cannot move the process.
- Cold baseline behavior is now decided by database state first, so plain artifacts stay usable against existing databases while empty-database bootstrap still fails closed when a baseline is required but missing.
- Frontend consumers get centered dialogs, three new registered admin page keys and the new RBAC views and APIs; existing page keys and menus are unchanged.
- Consumers upgrading to the new module must declare the `integration` Flyway module and provide the SM4 secret used by credential encryption; no destructive migration is introduced for existing modules.

### Upgrade Estimate

- Audience: Mango backend consumers adopting the integration capability, consumers of file preview or workflow task return, and frontend consumers of the Mango npm closure.
- Engineering Effort: 1-2 engineer-days for a consumer adopting integration application management (dependency, Flyway declaration, SM4 key, Resource Registry menu授权, admin page verification); 0.5 engineer-day for consumers that only upgrade the tuple; 0.5 engineer-day for the frontend closure upgrade and dialog regression.
- Execution Window: 2-3 hours per consumer including backup, build, restart, Flyway verification and permission check.
- Service Downtime: one controlled backend restart window and one frontend deployment window; existing modules receive no destructive migration.
- Rollback Effort: 1 engineer-day per consumer to restore the complete Maven `1.1.5` tuple and the previously verified npm closure, plus restoring the database snapshot when the integration migrations must be undone.
- Assumptions: consumers have recoverable database backups, a disposable empty database for cold baseline verification, Maven and npm consume-registry access, an SM4 secret available to the runtime, and permission to publish menu resources through Resource Registry.

### Upgrade Notes

1. Upgrade the complete Mango Maven/docs tuple from `1.1.5` to `1.2.0`; do not update only one starter or module.
2. To adopt integration application management, add `io.mango.platform.integration:mango-integration-starter:1.2.0`, declare `mango.persistence.flyway.modules.integration.enabled=true`, and apply migrations `V1`–`V5`.
3. Provide the credential encryption key: set `MANGO_CRYPTO_SM4_SECRET_KEY` (or the `mango.crypto.sm4.secret-key` property) in the runtime that stores integration credentials.
4. Publish and verify the integration menu resources so `integration:connector:*`, `integration:credential:*`, `integration:instance:*` and `integration:maintenance:cleanup` reach the roles that need them.
5. Review `mango.file-preview.source-base-url` for gateway deployments; when it is set, delete duplicated engine `trust.host` entries and confirm archives, Office documents and spreadsheets preview correctly.
6. Update approval pages that call `POST /workflow/tasks/return` so a `TASK_INVALID` response is surfaced to the operator instead of being treated as success.
7. Decide the build baseline switch: pass `-Dmango.baseline.enabled=true` with `MANGO_BASELINE_DB_PASSWORD` only in the build that ships `B*` resources, and leave it disabled for plain builds.
8. Upgrade the npm closure to the versions listed in `Versions`, run `pnpm install`, rebuild the admin bundle, and regenerate generated projects so Flyway module declarations, KV capabilities and the security filter chain match `1.2.0`.

### Verification

- `mvn verify` passed for the affected modules before merge: integration api/core/starter tests, file preview and fileproc conversion tests, workflow return engine tests, persistence cold baseline integration scenarios and the Maven baseline plugin tests.
- File preview flow tests cover archive routing and Office artifact access through the embedded iframe; workflow return tests cover `TASK_INVALID` rollback and `RETURN` success.
- Resource Registry integration tests run on H2 by default and on real MySQL 8.4 via `MANGO_REGISTRY_IT_DB_*`.
- Frontend verification captured measured dialog layout evidence at 1500x1000 and 2560x1415 before and after the change, and the admin bundle builds with the new page keys.
- `catalog:check` reports `PASS ... maven=200` on the source commit and the release plan re-computes 201 coordinates with matching topology.
- The Maven reactor and docs bundle were built once from the sealed candidate; all 201 coordinates were checked in publish and consume registries with matching checksums, and a clean consumer resolved Maven `1.2.0` plus the 27 sealed npm tarballs from the consume registries.

### Rollback

- Restore consumers to the complete Maven/docs `1.1.5` tuple and the previously verified npm closure; immutable coordinates are never overwritten.
- Dropping the integration module means removing its starter dependency and Flyway declaration; the created `integration_*` tables must be archived or restored from the pre-upgrade snapshot rather than edited by hand.
- File preview and workflow rollback is a code rollback only; no data written by this batch needs repair.
- Preserve the database backup, Bootstrap receipt and Flyway history; rolling code back does not undo migrations.
- If registry visibility is ambiguous, stop and resume read-only status/repair using the same prepared candidate; never create a second candidate for the same coordinates.

### Audit History

- [PR #1169](https://github.com/HardyDou/mango/pull/1169), [PR #1171](https://github.com/HardyDou/mango/pull/1171), [PR #1174](https://github.com/HardyDou/mango/pull/1174), [PR #1175](https://github.com/HardyDou/mango/pull/1175), [PR #1179](https://github.com/HardyDou/mango/pull/1179) and [PR #1158](https://github.com/HardyDou/mango/pull/1158) were delivered through the release-bearing PRs listed above; they are referenced here for traceability and are not separate entries in this batch.


## v2026.10.31-maven-1.1.5-resource-tenant-release - Mango Maven/docs 1.1.5 Resource Registry tenant-scope follow-up - 2026-10-31

Status: `PUBLISHED_AND_VERIFIED`. Release plan digest `bcc9500745d221d4f3fe3f0e2b812f62596076b2d16f3a65c2d8e1b0d750d375`; prepared candidate `3ea3157b9d2d05a250b9a21e77328578367b2cce85d66c300bb66daace9c55ed` completed publication and consume verification for `@mango/cli@1.3.10` and 196 Maven coordinates. Tag and GitHub Release were created and verified.

### Pull Requests

- Changed: [PR #1162](https://github.com/HardyDou/mango/pull/1162) Closed the previous Maven/docs `1.1.4` publication. Packages: none; release metadata only. Business Adaptation: no consumer action; establishes the successful `1.1.4` baseline.
- [PR #1164](https://github.com/HardyDou/mango/pull/1164) Added explicit tenant-scope contracts to Authorization and Calendar Resource Handlers and persisted the declared tenant scope in Resource Registry. Packages: the complete Maven/docs `1.1.5` tuple and generated `@mango/cli@1.3.10` compatibility closure. Business Adaptation: upgrade the complete tuple and verify tenant-scoped cleanup plus unchanged handling of historical tenantless rows.

### Fixed

- Authorization and Calendar tenant-scoped Resource Handlers now declare `tenantId` as their execution scope.
- Resource Registry persists the declared tenant scope for valid tenant-scoped resources.
- Historical Registry rows with missing `tenant_id` remain warning-only: no tenant is guessed, no Handler is invoked and no row is modified.

### Added

- Integration coverage for Authorization, Calendar and Resource Registry tenant-scope contracts.
- README and FAQ guidance for tenant-scoped cleanup and historical tenantless rows.

### Changed

- The complete non-application Maven/docs tuple advances from `1.1.4` to `1.1.5`.
- `@mango/cli` advances from `1.3.9` to `1.3.10` as the generated Maven compatibility closure.
- Real-tenant cleanup and unrelated cleanup failures retain their existing fail-closed behavior.

### Versions

- Maven/docs: `1.1.4` → `1.1.5`; 196 sealed Maven coordinates, including `io.mango:mango-docs-bundle:1.1.5`.
- npm: `@mango/cli@1.3.9` → `@mango/cli@1.3.10`; no other npm package is republished.
- Exact topology, dependency order and checksums are generated in `mango-ui/.changeset/release-plan.json`.

### Published Packages

- Publish all 196 non-application Maven coordinates in release-plan order.
- Publish `@mango/cli@1.3.10` as the generated compatibility closure.
- Application fat jars and coordinates outside the sealed plan are excluded.

### Business Impact

- Consumers using Resource Registry Bootstrap FINALIZE can process valid tenant-scoped Authorization and Calendar resources with an explicit tenant context.
- Historical tenantless rows remain unchanged and require separately approved ownership migration if cleanup is needed.
- No database migration is introduced; the complete Maven/docs tuple must be upgraded together.

### Upgrade Estimate

- Audience: Mango backend consumers using Resource Registry synchronization, Bootstrap FINALIZE, Authorization or Calendar Resource Handlers.
- Engineering Effort: 0.5-1 engineer-day per consumer for dependency upgrade, startup verification and tenant-scope regression.
- Execution Window: 1-2 hours per consumer including backup, restart and FINALIZE validation.
- Service Downtime: one controlled backend restart window; no database migration is introduced.
- Rollback Effort: 0.5 engineer-day to restore the complete Maven `1.1.4` tuple and verified CLI tuple.
- Assumptions: consumers have recoverable backups, tenant-scoped test data, Maven consume-registry access and permission to inspect Resource Registry logs.

### Upgrade Notes

1. Upgrade the complete Mango Maven/docs tuple from `1.1.4` to `1.1.5`; do not update only one starter or module.
2. Upgrade CLI consumers to `@mango/cli@1.3.10` when the CLI is used.
3. Back up the database and verify valid tenant-scoped Resource Registry rows before Bootstrap or FINALIZE.
4. Run FINALIZE and confirm historical rows with missing `tenant_id` produce warnings and are skipped without Handler invocation or row mutation.
5. Run valid Authorization and Calendar tenant cleanup cases and an unrelated cleanup-error case; confirm real failures remain fail-closed.

### Verification

- Resource Registry, Authorization and Calendar integration tests passed before merge; README, FAQ and delivery-record checks passed.
- The Maven reactor and docs bundle were built once from the sealed candidate; all 196 coordinates were checked in publish and consume registries with matching checksums.
- A clean consumer resolved Maven `1.1.5` and CLI `1.3.10` from the consume registries and passed the pure consume-registry verification.

### Rollback

- Restore consumers to the complete Maven/docs `1.1.4` tuple and the previously verified CLI `1.3.9` tuple; immutable coordinates are never overwritten.
- Preserve the database backup and Bootstrap/FINALIZE logs; rollback does not mutate historical tenantless rows.
- If registry visibility is ambiguous, stop and resume read-only status/repair using the same prepared candidate; never create a second candidate for the same coordinates.


## v2026.10.31-maven-1.1.4-resource-legacy-tenant-release - Mango Maven/docs 1.1.4 Resource Registry compatibility fix - 2026-10-31

Status: `PUBLISHED_AND_VERIFIED`. Release plan digest `cf627b06dcb1145462a30657c164ffb409e3b8626644c3dda918244ae3b72dca`; prepared candidate `f012f1751d05df8571b2d60383548d924bbcebfd2eb8ebc38ff156ee64d803c3` completed publication and consume verification for 1 npm package and 196 Maven coordinates. Tag and GitHub Release were created and verified.

### Pull Requests

- [PR #1159](https://github.com/HardyDou/mango/pull/1159) Fixed Resource Registry FINALIZE handling for historical tenantless rows. Packages: all 195 non-application Maven coordinates including `io.mango:mango-docs-bundle:1.1.4`, plus `@mango/cli@1.3.9`. Business Adaptation: upgrade the complete Maven/docs tuple and verify legacy tenantless rows are skipped without mutation while real-tenant cleanup remains unchanged.
- [PR #1160](https://github.com/HardyDou/mango/pull/1160) Changed the previous npm release closeout. Packages: none; audit-only. Business Adaptation: no consumer action; this advances the successful release baseline.

### Fixed

- Resource Registry FINALIZE logs and skips historical rows with missing `tenant_id` without guessing a tenant, invoking a handler or modifying the row.
- Real-tenant rows and other cleanup failures retain the existing fail-closed behavior.

### Added

- Integration coverage and delivery evidence for legacy tenantless Resource Registry rows.

### Changed

- All 195 non-application Maven coordinates and the docs bundle advance from `1.1.3` to `1.1.4`.
- `@mango/cli` advances from `1.3.8` to `1.3.9` as the generated Maven compatibility closure.

### Versions

- Maven/docs: `1.1.3` → `1.1.4`; 195 non-application coordinates plus `io.mango:mango-docs-bundle:1.1.4`.
- npm: `@mango/cli@1.3.8` → `@mango/cli@1.3.9`; no prior Notice tuple republish.
- Exact topology and checksums are in `mango-ui/.changeset/release-plan.json`.

### Published Packages

- Publish the generated non-application Maven reactor and docs bundle in release-plan order, plus the planned CLI package.
- Application fat jars and coordinates outside the sealed plan are excluded.

### Business Impact

- Historical tenantless Resource Registry rows no longer block FINALIZE and remain unchanged for separately approved ownership cleanup.
- Real tenant cleanup and unrelated errors retain existing semantics; no tenant or authorization data is inferred or rewritten.

### Upgrade Estimate

- Audience: Mango backend consumers using Resource Registry FINALIZE and Maven/docs coordinates.
- Engineering Effort: 0.5-1 engineer-day per consumer for dependency upgrade and regression verification.
- Execution Window: 1-2 hours including backup, restart and FINALIZE validation.
- Service Downtime: one controlled backend restart window; no database migration is introduced.
- Rollback Effort: 0.5 engineer-day to restore the complete Maven `1.1.3` tuple.
- Assumptions: consumers have recoverable backups, tenant-scoped test data and Maven consume-registry access.

### Upgrade Notes

1. Upgrade the complete Maven/docs tuple from `1.1.3` to `1.1.4`, not a single starter.
2. Upgrade CLI consumers to `@mango/cli@1.3.9` as the planned closure.
3. Verify tenantless historical rows are warned and skipped without handler invocation or row mutation.
4. Verify real-tenant cleanup and unrelated cleanup errors preserve existing behavior.

### Verification

- Resource Registry focused tests and module verification passed before merge.
- Candidate preparation sealed 1 npm tarball and 196 Maven coordinates; the mixed candidate consumer passed.
- Publish and consume registry back-check passed in npm-hosted/npm-group and maven-releases/maven-public; the pure consume-registry consumer passed. Manifest: `.runtime/mango-release/cf627b06dcb1145462a30657c164ffb409e3b8626644c3dda918244ae3b72dca/manifest.json`.
- Tag `v2026.10.31-maven-1.1.4-resource-legacy-tenant-release` and its GitHub Release were created and verified against the sealed source commit.

### Rollback

- Restore the previous complete Maven/docs `1.1.3` tuple and verified CLI tuple; immutable coordinates are never overwritten.
- Preserve database backups and FINALIZE logs; if registry state is ambiguous, use read-only status/repair with the same candidate.


## v2026.10.30-npm-notice-dynamic-route-release - npm Notice dynamic ShellMenu route closure - 2026-10-31

Status: `PUBLISHED_AND_VERIFIED`. All 20 sealed npm tarballs were published and matched in npm-hosted and npm-group; the clean consume-registry consumer passed, and Tag plus GitHub Release were created and verified.

### Pull Requests

- PR #1156 Fixed Notice ROUTE actions for authorized dynamic ShellMenu paths. Packages: @mango/admin-extension@1.1.4, @mango/admin-pages@1.2.2, @mango/admin-shell@1.1.1, @mango/notice@1.0.61 and the generated npm closure through @mango/cli@1.3.8. Business Adaptation: upgrade the complete npm tuple so Notice actions can resolve authorized dynamic menu paths while custom interaction events remain host-handled.

### Fixed

- 修复 Notice ROUTE 对授权动态 ShellMenu 路径的解析；站内信和顶部铃铛动作复用当前用户菜单树，保留 query 参数和自定义 interaction 事件行为。

### Added

- 无新增公共功能；本批次仅发布动态 Notice 导航修复及依赖闭包版本。

### Changed

- @mango/admin-extension、@mango/admin-pages、@mango/admin-shell 和 @mango/notice 及其运行时依赖按生成拓扑统一升版。

### Versions

- Maven/docs：本批次不发布，继续使用已发布的 1.1.3。
- npm 目标版本：@mango/admin-extension@1.1.4、@mango/ai@1.2.4、@mango/file@1.2.4、@mango/detail@1.1.9、@mango/information@1.1.4、@mango/system@1.1.1、@mango/admin-pages@1.2.2、@mango/calendar@1.0.56、@mango/cms@1.1.1、@mango/job@1.0.49、@mango/link@1.0.42、@mango/notice@1.0.61、@mango/numgen@1.0.57、@mango/payment@1.0.48、@mango/template@1.0.57、@mango/workflow@1.0.65、@mango/admin-shell@1.1.1、@mango/workflow-business-example@1.0.64、@mango/admin@2.0.3、@mango/cli@1.3.8。

### Published Packages

- 按 release plan 的生成顺序发布上述 20 个 npm 包到 npm-hosted，并从 npm-hosted 与 npm-group 回查精确版本、tarball 内容和完整性。
- 不发布 Maven 坐标、应用 fat jar 或其它未列入 release plan 的制品。

### Business Impact

- Admin Shell 消费者升级后，Notice ROUTE 可以进入当前用户已授权且可运行的动态菜单路径；未授权、缺失或不安全目标仍不得导航。
- Notice 独立宿主保留静态/命名路由兼容行为；业务自定义弹窗和页面调整继续通过 interaction 事件由宿主处理。
- 本批次不修改后端接口、数据库、迁移、权限数据或租户数据。

### Upgrade Estimate

- Audience: 使用 @mango/notice、@mango/admin-shell、@mango/admin-extension 或 @mango/admin 的 Mango Admin 前端项目。
- Engineering Effort: 0.25-0.5 engineer-day per consumer for the complete npm tuple update and targeted Notice navigation regression.
- Execution Window: 30-60 minutes per consumer, including install, build and dynamic-menu regression.
- Service Downtime: none expected; this is a frontend npm-only release with no backend or database migration.
- Rollback Effort: 0.25 engineer-day to restore the previous complete npm tuple; immutable published versions are not overwritten.
- Assumptions: consumers use the published npm group, have an authorized dynamic ShellMenu test account, and can run the affected package tests/build.

### Upgrade Notes

1. Upgrade the complete 20-package npm tuple from the release plan; do not mix versions across release batches.
2. Run the consumer build and verify a Notice ROUTE action from both the message center and notification bell reaches an authorized dynamic ShellMenu path.
3. Verify `receiptId`, `orderNo` and `focus` query values remain available where applicable.
4. Verify custom `interaction` events remain host-handled and unauthorized or missing menu targets do not navigate.
5. No Maven, database migration, backend restart or production data rollback is required for this batch.

### Verification

- Release plan, catalog, package exports and release-note checks run during `mango release prepare`.
- Affected package tests: @mango/admin-extension 6 tests, @mango/notice 54 tests and @mango/admin-shell 100 tests.
- Affected package builds: @mango/admin-extension, @mango/notice and @mango/admin-shell.
- Post-publication verification passed for every target version from npm-hosted and npm-group, including tarball integrity and one clean consumer using the npm-group registry. Manifest: `.runtime/mango-release/d42f56096df880087c798080ad230c9fe37c27ff56223e5db3e2ebe400dc71f8/manifest.json`; candidate: `80de3d7139766fe48255071a66c2d8724d18d72d32a6ba7470ca76aa9201a56c`.

### Rollback

- Revert consumers to the previous complete npm tuple recorded by the successful baseline; do not overwrite any published coordinate.
- Registry state was fully verified for the candidate. If a later consumer issue occurs, revert to the previous complete npm tuple; do not republish or overwrite a coordinate.
- No database rollback is applicable because this batch contains no backend or migration change.


# Mango Changelog

## v2026.10.29-maven-1.1.3-dict-captcha-cms-release - io.mango:mango-parent Maven 1.1.3 - npm dictionary/captcha/authorization/CMS/PMO closure - 2026-10-29

Status: `PUBLISHED_AND_VERIFIED`. The sealed source tuple was published to both Maven/npm registry roles, the clean consume-registry consumer passed, and Tag plus GitHub Release were created and verified by the Mango release state machine.

### Pull Requests

- [PR #1129](https://github.com/HardyDou/mango/pull/1129) Fixed Resource Registry FINALIZE reconciliation. Packages: Mango Maven/docs 1.1.3 and affected Resource/Authorization coordinates. Business Adaptation: upgrade the backend and verify FINALIZE reconciliation and tombstone behavior.
- [PR #1131](https://github.com/HardyDou/mango/pull/1131) Added API Resource source priority and manual control. Packages: Mango Maven/docs 1.1.3, @mango/rbac@1.2.0 and generated npm closure. Business Adaptation: review API Resource priority and grant the manual-control permission deliberately.
- [PR #1132](https://github.com/HardyDou/mango/pull/1132) Added FLAT/TREE dictionaries and unified DictSelect. Packages: Mango Maven/docs 1.1.3, @mango/common@2.3.0, @mango/system@1.1.0 and generated npm closure. Business Adaptation: use the documented shape and tree options while retaining FLAT defaults.
- [PR #1134](https://github.com/HardyDou/mango/pull/1134) Changed arithmetic and graphic captcha behavior. Packages: Mango Maven/docs 1.1.3, @mango/common@2.3.0, @mango/auth@1.0.41, @mango/admin-shell@1.1.0 and generated npm closure. Business Adaptation: use the unified graphic captcha default and retain the compatibility endpoint during migration.
- [PR #1135](https://github.com/HardyDou/mango/pull/1135) Added DictDisplay and shared dictionary tree utilities. Packages: @mango/common@2.3.0 and generated npm closure. Business Adaptation: use DictDisplay for read-only dictionary labels and paths.
- [PR #1137](https://github.com/HardyDou/mango/pull/1137) Changed API Resource manual takeover to a single-row snapshot model. Packages: Mango Maven/docs 1.1.3, @mango/rbac@1.2.0 and generated npm closure. Business Adaptation: back up authorization data before applying V5 and verify release/restore behavior.
- [PR #1138](https://github.com/HardyDou/mango/pull/1138) Added dictionary group filtering. Packages: Mango Maven/docs 1.1.3, @mango/common@2.3.0, @mango/system@1.1.0 and generated npm closure. Business Adaptation: assign groups before enabling group-filtered consumers.
- [PR #1139](https://github.com/HardyDou/mango/pull/1139) Fixed clearing dictionary groups/parents and domain display. Packages: Mango Maven/docs 1.1.3, @mango/system@1.1.0 and generated npm closure. Business Adaptation: restart once for resource declarations and verify cleared values.
- [PR #1140](https://github.com/HardyDou/mango/pull/1140) Changed CMS publishing to retain publish history. Packages: Mango Maven/docs 1.1.3 and @mango/cms@1.1.0. Business Adaptation: back up CMS data, apply the publish-history migration, and verify publish/offline/re-publish flows.
- [PR #1142](https://github.com/HardyDou/mango/pull/1142) Fixed revival of soft-deleted API Resources. Packages: Mango Maven/docs 1.1.3 and Authorization coordinates. Business Adaptation: verify startup synchronization after upgrading the authorization schema.
- [PR #1143](https://github.com/HardyDou/mango/pull/1143) Changed PMO Agent output guidance. Packages: @mango/pmo@1.4.9 and @mango/cli@1.3.7. Business Adaptation: refresh the PMO baseline and use the concise response contract.
- [PR #1146](https://github.com/HardyDou/mango/pull/1146) Changed local bootstrap to rolling apply/finalize and added fixed SMS-code test support. Packages: Mango Maven/docs 1.1.3, @mango/cli@1.3.7 and affected platform coordinates. Business Adaptation: use fixed codes only in non-production test environments and run rolling bootstrap checks.
- [PR #1148](https://github.com/HardyDou/mango/pull/1148) Added dictionary button selection styles. Packages: @mango/common@2.3.0 and generated npm closure. Business Adaptation: select the documented button style in dictionary consumers.
- [PR #1149](https://github.com/HardyDou/mango/pull/1149) Changed Skill merge authorization guidance. Packages: @mango/pmo@1.4.9 and @mango/cli@1.3.7. Business Adaptation: refresh the PMO/CLI tuple before using merge authorization commands.

### Fixed

- Resource Registry FINALIZE 缺失资源回收、API Resource 软删除恢复、字典清空保存和 CMS 发布记录一致性问题。

### Added

- FLAT/TREE 字典、字典分组过滤、DictDisplay、API Resource 人工接管和非生产固定验证码测试支持。

### Changed

- 统一图形验证码行为，改进 CMS 发布历史模型，调整本地 rolling bootstrap，并同步 PMO/CLI 治理契约。

### Versions

- Maven/docs: `1.1.2` → `1.1.3`.
- npm closure: 28 packages, from `@mango/common@2.3.0` through `@mango/cli@1.3.7`; the complete tuple is sealed in the release plan.
- Exact npm targets: `@mango/common@2.3.0`, `@mango/admin-extension@1.1.3`, `@mango/ai@1.2.3`, `@mango/auth@1.0.41`, `@mango/file@1.2.3`, `@mango/detail@1.1.8`, `@mango/grid-layout@1.0.30`, `@mango/grid-widgets@1.0.36`, `@mango/home@1.0.29`, `@mango/information@1.1.3`, `@mango/pmo@1.4.9`, `@mango/rbac@1.2.0`, `@mango/site-shell@2.0.2`, `@mango/system@1.1.0`, `@mango/admin-pages@1.2.1`, `@mango/calendar@1.0.55`, `@mango/cms@1.1.0`, `@mango/job@1.0.48`, `@mango/link@1.0.41`, `@mango/notice@1.0.60`, `@mango/numgen@1.0.56`, `@mango/payment@1.0.47`, `@mango/template@1.0.56`, `@mango/workflow@1.0.64`, `@mango/admin-shell@1.1.0`, `@mango/workflow-business-example@1.0.63`, `@mango/admin@2.0.2`, `@mango/cli@1.3.7`.
- `@mango/pmo`: `1.4.8` → `1.4.9`; `@mango/cli`: `1.3.6` → `1.3.7`.

### Published Packages

1. Publish the sealed non-application Maven reactor and `io.mango:mango-docs-bundle:1.1.3`.
2. Publish the machine-planned 28-package npm closure in topology order, ending with `@mango/cli@1.3.7`.
3. Do not publish `mango-app/**` fat jars in the default Maven batch.

### Business Impact

- Backend consumers must back up affected databases and apply Resource, Authorization, System and CMS migrations in a controlled maintenance window.
- Frontend consumers must upgrade the complete npm tuple; existing FLAT dictionary behavior and the captcha compatibility endpoint remain available during migration.
- PMO-managed consumers must upgrade `@mango/pmo@1.4.9` and `@mango/cli@1.3.7` together and refresh the generated baseline.

### Upgrade Estimate

- Audience: Mango backend consumers, Admin frontend consumers, and PMO-managed generated projects using Resource, Authorization, Captcha, System, CMS or dictionary packages.
- Engineering Effort: 0.5-2 engineer-days per consumer, depending on migrations and public API usage.
- Execution Window: 1-4 hours per consumer, plus a production database backup and verification window.
- Service Downtime: one controlled backend restart/migration window; no planned downtime for frontend-only consumers.
- Rollback Effort: 0.5-1 engineer-day for code rollback plus database restore or forward-fix review.
- Assumptions: consumers have tested backups, Java 21, Node 22.23.1, Flyway access and permission/tenant test data.

### Upgrade Notes

1. Upgrade Maven/docs to `1.1.3` before applying the exact npm tuple.
2. Back up each affected database and review Authorization V5, System V2/V3 and CMS V3 migration lock/rollback boundaries in `mango-1.1.2-to-1.1.3-upgrade.md`.
3. Upgrade the exact npm closure; do not mix package versions from different release batches.
4. Review API Resource manual takeover rows, dictionary TREE/group configuration, CMS publish-history consumers and captcha endpoint usage.
5. PMO-managed projects must run `mango pmo upgrade`, refresh the baseline and run the locked PMO check.

### Verification

- Run the release plan, catalog, PMO baseline, affected Maven tests, frontend tests/builds, generated-project checks and clean consumer checks recorded by `mango release prepare`.
- Verify exact versions and checksums in both Maven registry roles and both npm registry roles.
- Verify Resource/Authorization migrations, API Resource priority/release, dictionary behavior, captcha generation/validation, CMS publish history and PMO/CLI installation in clean consumers.

### Rollback

- Stop the consumer deployment, restore the pre-upgrade database backup when migration rollback is required, and revert to the previous complete tuple.
- Never overwrite immutable coordinates. If registry state is ambiguous, use the same prepared candidate through the Mango recovery state machine.


## v2026.10.27-maven-1.1.2-captcha-resource-release - io.mango:mango-parent Maven 1.1.2 - npm captcha/resource closure - 2026-10-27

Status: `PUBLISHED_AND_VERIFIED`. The sealed source tuple was published to both Maven/npm registry roles, the clean consume-registry consumer passed, and Tag plus GitHub Release were created and verified by the Mango release state machine.

### Pull Requests

- [PR #1121](https://github.com/HardyDou/mango/pull/1121) Added unified graphic captcha support with arithmetic/alphanumeric types, difficulty policy, `/captcha/graphic`, `CaptchaApi.generateGraphic` and the reusable `GraphicCaptcha` frontend component. Packages: Maven `mango-captcha-*`, `@mango/common@2.2.0` and dependent npm closure. Business Adaptation: existing captcha types remain compatible; consumers using the new graphic mode must upgrade the matching Maven captcha tuple and `@mango/common`.
- [PR #1123](https://github.com/HardyDou/mango/pull/1123) Fixed duplicate API Resource registration by preferring fixed declarations over Controller scans, added `@ApiResourceIgnore`, source/domain filtering and the permission identifier page. Packages: Maven `mango-authorization-*`, `@mango/rbac@1.1.0`, `@mango/admin-pages@1.2.0` and dependent npm closure. Business Adaptation: run the authorization V4 migration, resync `AUTH_MENU`, and grant `system:api-resource:list` to operators who need the page.
- [PR #1125](https://github.com/HardyDou/mango/pull/1125) Fixed upgraded Resource Registry databases retaining legacy `sync_mode` values. Packages: Maven `mango-resource-*` and `mango-docs-bundle`. Business Adaptation: allow V5 to normalize `AUTO`/`INIT_ONLY`/`MANUAL`/`LOCKED`, verify old-value count is zero, and keep a database snapshot before upgrade.
- [PR #1030](https://github.com/HardyDou/mango/pull/1030) Changed: synchronized Fileproc PDF compression and frontend file download documentation. Packages: `mango-docs-bundle`, `@mango/file@1.2.2`. Business Adaptation: no runtime code change; consumers can follow the documented compression options when the corresponding backend capability is enabled.
- [PR #1124](https://github.com/HardyDou/mango/pull/1124) Changed (test-only): aligned captcha stubs and baseline verification with current main. Packages: none independently; included as audit context only. Business Adaptation: no action.

### Fixed

- Resource Registry legacy persisted sync modes are normalized by V5: `AUTO` → `SYNC_ALWAYS`; `INIT_ONLY`, `MANUAL` and `LOCKED` → `SYNC_ONCE`.
- API Resource registration no longer lets a Controller scan shadow a fixed declaration for the same route; the fixed declaration keeps the stable resource identity and access semantics.
- Resource migration is idempotent and does not modify target resource data, ownership, version, source hash, status or target ID.

### Added

- Unified graphic captcha generation with configurable type and difficulty, backend Java API, HTTP API and frontend component.
- API Resource source/domain query dimensions, `@ApiResourceIgnore` and the `system/api-resource/index` permission identifier page.
- A generated `Mango 1.1.1 → 1.1.2` upgrade page shipped in the docs bundle.

### Changed

- Authorization menu resource version advances to include the permission identifier page and `system:api-resource:list`.
- Resource upgrade documentation now includes V5 verification and rollback boundaries; the published `1.1.0 → 1.1.1` page remains limited to the already published tuple.
- Module READMEs record the public captcha, authorization, resource and frontend upgrade impacts without introducing a blocking documentation gate.

### Versions

- `io.mango:mango-parent`, the non-application Maven reactor and `io.mango:mango-docs-bundle`: `1.1.1` → `1.1.2`.
- Direct npm packages: `@mango/common` `2.1.4` → `2.2.0`; `@mango/rbac` `1.0.41` → `1.1.0`; `@mango/admin-pages` `1.1.2` → `1.2.0`; `@mango/file` `1.2.1` → `1.2.2`.
- npm dependency closure: `@mango/admin-extension` `1.1.1` → `1.1.2`, `@mango/ai` `1.2.1` → `1.2.2`, `@mango/auth` `1.0.39` → `1.0.40`, `@mango/detail` `1.1.6` → `1.1.7`, `@mango/grid-layout` `1.0.28` → `1.0.29`, `@mango/grid-widgets` `1.0.34` → `1.0.35`, `@mango/home` `1.0.27` → `1.0.28`, `@mango/information` `1.1.1` → `1.1.2`, `@mango/site-shell` `2.0.0` → `2.0.1`, `@mango/system` `1.0.51` → `1.0.52`, `@mango/calendar` `1.0.53` → `1.0.54`, `@mango/cms` `1.0.42` → `1.0.43`, `@mango/job` `1.0.46` → `1.0.47`, `@mango/link` `1.0.39` → `1.0.40`, `@mango/notice` `1.0.58` → `1.0.59`, `@mango/numgen` `1.0.54` → `1.0.55`, `@mango/payment` `1.0.45` → `1.0.46`, `@mango/template` `1.0.54` → `1.0.55`, `@mango/workflow` `1.0.62` → `1.0.63`, `@mango/admin-shell` `1.0.84` → `1.0.85`, `@mango/workflow-business-example` `1.0.61` → `1.0.62`, `@mango/admin` `2.0.0` → `2.0.1` and `@mango/cli` `1.3.5` → `1.3.6`.
- `@mango/pmo` remains `1.4.8`; no PMO source change is included in this batch.

### Published Packages

1. Publish the sealed non-application Maven reactor and `io.mango:mango-docs-bundle:1.1.2` with the Captcha, Authorization and Resource Registry changes.
2. Publish the machine-planned npm closure: `@mango/common@2.2.0`, `@mango/rbac@1.1.0`, `@mango/admin-pages@1.2.0`, `@mango/file@1.2.2`, dependent packages and `@mango/cli@1.3.6`.
3. Verify both Maven registry roles and both npm registry roles, then run one clean Maven consumer and one clean CLI consumer without workspace links.
4. Create Tag `v2026.10.27-maven-1.1.2-captcha-resource-release` and its GitHub Release only after consume verification succeeds.

### Business Impact

- Backend consumers: upgrade the full Maven tuple to `1.1.2`; V5 changes only `resource_registry.sync_mode`, but old-version rollback below the new enum values requires restoring the pre-upgrade database snapshot.
- Captcha consumers: existing captcha flows remain available; new graphic captcha consumers use `/captcha/graphic` and the `GraphicCaptcha` component. Public graphic responses do not expose the answer through `extra`.
- Authorization consumers: the new permission identifier page requires the V4 migration, resource synchronization and `system:api-resource:list`; fixed API declarations remain the authoritative route source when scans overlap.
- Frontend consumers: upgrade the machine-planned npm closure together; `@mango/pmo` stays at `1.4.8`.
- Fileproc consumers: the file compression documentation is synchronized; this commit does not add a new file runtime endpoint.
- This batch does not deploy applications, switch traffic or alter business target tables through V5.

### Upgrade Estimate

- Audience: Mango `1.1.1` consumers using Resource Registry, Authorization API resources, Captcha or the affected frontend packages; older consumers should follow the generated guide and prior migration guides in order.
- Engineering Effort: medium; upgrade the complete dependency tuple, run Flyway/resource verification, resync authorization resources and perform targeted captcha/RBAC regression.
- Execution Window: 60 to 120 minutes, including migration, restart, resource synchronization and clean consumer verification; reserve extra time for Resource Registry lock waits.
- Service Downtime: one planned restart window for Flyway V4/V5 and Bootstrap verification; no application traffic switch is included.
- Rollback Effort: medium; package rollback is straightforward, but restore the pre-upgrade database snapshot before returning to a consumer that cannot read `SYNC_ALWAYS`/`SYNC_ONCE`.
- Assumptions: MySQL 8, Java 21, Node 22.23.1, a backed-up consumer database and an operator able to verify Resource Registry and authorization state.

### Upgrade Notes

1. Upgrade Maven/docs to `1.1.2` and install the machine-planned npm tuple, including `@mango/common@2.2.0`, `@mango/rbac@1.1.0`, `@mango/admin-pages@1.2.0`, `@mango/file@1.2.2` and `@mango/cli@1.3.6`.
2. Read `mango-1.1.1-to-1.1.2-upgrade.md` before deployment. Keep the published `1.1.0-to-1.1.1` guide separate from this batch.
3. Back up the database, run Flyway V4/V5, and confirm `AUTO`, `INIT_ONLY`, `MANUAL` and `LOCKED` counts are zero while target IDs, ownership, source hashes, versions and statuses remain unchanged.
4. Confirm Resource Registry Bootstrap reaches `FINALIZED`; then verify the fixed API declaration and Controller scan produce one authoritative API Resource per method/path.
5. Resync `AUTH_MENU`, confirm `system/api-resource:list`, and verify `/system/api-resource/index` opens with real API Resource data.
6. For graphic captcha, verify `/captcha/graphic`, `/captcha/verify`, type/difficulty defaults, refresh behavior and failed-answer behavior. Existing arithmetic and other captcha flows must continue to pass.

### Verification

- Plan: `mango release plan`, `check-release-plan` and release-notes checker pass for Maven `1.1.2`, the npm closure and the generated upgrade page.
- Maven: build the sealed non-application reactor, run the Resource V5 migration contract and affected Captcha/Authorization integration tests, then resolve `mango-resource-core`, `mango-captcha-starter`, `mango-authorization-starter` and `mango-docs-bundle` from the consume registry.
- npm: build and export-check the closure; resolve the sealed integrity for `@mango/common@2.2.0`, `@mango/rbac@1.1.0`, `@mango/admin-pages@1.2.0`, `@mango/file@1.2.2` and `@mango/cli@1.3.6` from both npm roles.
- Consumer assertions: clean MySQL upgrade leaves no legacy sync modes; Bootstrap is `FINALIZED`; fixed API declarations win duplicate scans; permission identifier page is registered and authorized; graphic captcha generates and verifies; clean CLI generation has no workspace link.
- Repository gates: catalog, release impact, PMO baseline, package exports, module README audits, generated backend gate, clean Maven consumer, clean npm consumer and GitHub Tag/Release back-check.

### Rollback

- Published coordinates are immutable; roll consumers back through a new dependency change to Maven/docs `1.1.1`, the previous npm tuple and `@mango/cli@1.3.5`.
- If V5 has already executed, restore the pre-upgrade database snapshot before using a consumer version that cannot read `SYNC_ALWAYS` or `SYNC_ONCE`; code rollback alone is insufficient.
- V4 authorization columns are also part of the database history; follow the authorization module rollback guidance and do not edit historical Flyway migrations.
- Do not republish or overwrite any `1.1.2` or npm `1.1.2`-batch coordinate.

## v2026.10.23-maven-1.1.1-pmo-upgrade-record-release - io.mango:mango-parent Maven 1.1.1 - npm @mango/pmo@1.4.8 + @mango/cli@1.3.5 - 2026-10-23

Status: `PUBLISHED_AND_VERIFIED`. Canonical manifest SHA-256 `f0856139e95a71555a67d8f21bb162ddb233b8f845322c335d2779a7d33e1bd3` for release plan `694573715580ce48737464da8726688844402db5fb74201b593139b5f183320d` and prepared candidate `b93e16104e792e7f0f316f5910ace59ba37fe5c34365f333f70670e0fbb3fb8a` is `COMPLETED`: all 196 Maven/docs coordinates at `1.1.1`, `@mango/pmo@1.4.8` and `@mango/cli@1.3.5` match the sealed candidate in both publish and consume registries, the clean consume-registry consumer passed, and Tag plus GitHub Release are `CREATED_AND_VERIFIED`.

### Pull Requests

- [PR #1114](https://github.com/HardyDou/mango/pull/1114) Fixed: repeated `bootstrap finalize` for the same released generation now returns `FINALIZED` instead of failing, and the deployment call sequence is stated as one contract. Packages: Maven/docs `1.1.1` (`mango-infra-bootstrap-core`, `mango-infra-bootstrap-starter`). Business Adaptation: upgrade the bootstrap coordinates and keep `plan -> apply --strategy=rolling -> finalize -> verify`; delete deploy-script prechecks that inspect the control table.
- [PR #1112](https://github.com/HardyDou/mango/pull/1112) Added: every Maven batch now generates a reader-facing upgrade page, publishes it to the docs site and ships it inside the docs bundle. Packages: Maven/docs `1.1.1` (`mango-docs-bundle`), `@mango/pmo@1.4.8`, `@mango/cli@1.3.5`. Business Adaptation: read the generated upgrade page under `mango-docs/guides/operations/` before upgrading; `mango docs pull` now returns that page.
- [PR #1113](https://github.com/HardyDou/mango/pull/1113) Changed: module READMEs gain a versioned `升级与兼容` section convention that records impact, required actions, verification and rollback without adding a blocking gate. Packages: `@mango/pmo@1.4.8`, `@mango/cli@1.3.5`. Business Adaptation: no action for consumers; module owners fill the section when they change a public surface.
- [PR #1108](https://github.com/HardyDou/mango/pull/1108) Added: the `Mango 1.0.63 -> 1.1.0` upgrade guide covering sync-mode convergence, ownership migration, CMS banner removal and the frontend major upgrades. Packages: Maven/docs `1.1.1` (`mango-docs-bundle`). Business Adaptation: follow the guide for any consumer still on `1.0.63` or earlier.
- [PR #1109](https://github.com/HardyDou/mango/pull/1109) Changed: the CMS banner removal guide and the `1.0.63 -> 1.1.0` guide are now part of the published docs site instead of returning 404. Packages: Maven/docs `1.1.1` (`mango-docs-bundle`). Business Adaptation: none; the previously missing pages resolve after upgrade.
- [PR #1115](https://github.com/HardyDou/mango/pull/1115) Changed (audit record only, no artifact in this batch): pre-written release-notes entry and evidence for the bootstrap finalize idempotency fix. Packages: none in this batch. Business Adaptation: no action.

### Fixed

- 同一构建版本重复执行 `bootstrap finalize` 不再报 `BOOTSTRAP_CANDIDATE_MISSING`：已 `FINALIZED` 且 fingerprint 未变的同一 generation 直接返回 `FINALIZED`（0 步，控制表与执行表不变化），内容不同时返回 `BOOTSTRAP_GENERATION_ALREADY_RELEASED`。
- 文档站不再因为人工白名单遗漏而让升级指南 404：`mango-docs/guides/operations/mango-*-to-*-upgrade.md` 自动收录并进入侧边栏。
- `check-governance-intent` 在 `main` 上的既有失败已修复：CMS Banner 指南与租户 FAQ 改为操作化表述，生成模板同样规避规则化措辞。

### Added

- 每个 Maven 发布批次由 `mango release plan` 自动生成一份升级页面，内容覆盖版本矩阵、变更摘要、升级前检查、依赖升级、迁移与启动验证、业务回归、回滚边界和 Agent 执行清单。
- `check-release-plan` 在 CI 与 `release prepare` 中校验升级页面存在且与计划一致；页面随 `mango-docs-bundle` 交付给业务项目。
- 模块 README 新增「升级与兼容」书写规范：按版本记录适用版本、变更、影响、需要做的事、验证与回滚。

### Changed

- `mango-release` Skill 的 Readiness 增加升级页面要求，并说明生成、校验、发布与交付链路。
- `mango-pmo` 规则索引版本 22 → 23，能力说明规范新增模块升级记录条款（明确不新增阻塞门禁）。
- `mango-docs-bundle` 内容更新：新增升级页面机制、模块升级记录模板与上述指南。

### Versions

- `io.mango:mango-parent`, the non-application Maven reactor and `io.mango:mango-docs-bundle`: `1.1.0` -> `1.1.1`.
- npm: `@mango/pmo` `1.4.7` -> `1.4.8`; `@mango/cli` `1.3.3` -> `1.3.5` via dependency closure (`@mango/cli` `1.3.4` -> `1.3.5`).
- 其余 Maven 坐标与 npm 包随批次统一推进到 `1.1.1` / 依赖闭包版本。

### Published Packages

1. Publish the sealed non-application Maven reactor and `io.mango:mango-docs-bundle:1.1.1`, then verify both Maven registry roles.
2. Publish the machine-planned npm closure (`@mango/pmo@1.4.8`, `@mango/cli@1.3.5`) and verify both npm registry roles.
3. Run one aggregate clean Maven consumer plus a clean npm consumer that installs `@mango/cli@1.3.5` and generates a project without a workspace link.
4. Create Tag `v2026.10.23-maven-1.1.1-pmo-upgrade-record-release` and its GitHub Release only after consume verification succeeds.

### Business Impact

- 后端消费者：`mango-infra-bootstrap-*` 的重复 finalize 行为变为幂等；其余 Maven 坐标仅为版本推进，无契约变化。
- 部署脚本：按 `plan -> apply --strategy=rolling -> finalize -> verify` 调用即可，不再需要自行推断控制表是否需要 finalize。
- PMO 消费者：`@mango/pmo@1.4.8` 带模块升级记录规范与升级页面机制；`mango pmo upgrade` 后业务仓可读到同口径文档。
- 文档：`mango docs pull` 在 `1.1.1` 下能拉到本批次升级页面与模块 README 模板。
- 不包含应用部署、流量切换或数据库回滚。

### Upgrade Estimate

- Audience: 使用 Mango `1.1.0` 或更早版本的业务项目，尤其是自建部署引擎调用 bootstrap 的项目。
- Engineering Effort: low; 替换 Maven/npm 版本并按升级页核对部署脚本即可，无业务代码改动。
- Execution Window: 30 to 60 minutes including migration-free restart and bootstrap 验证。
- Service Downtime: one planned restart window；本次批次无数据库迁移。
- Rollback Effort: low; 回退到 `1.1.0` 与 PMO `1.4.7`、CLI `1.3.4`，已写入的 `FINALIZED` 状态无需修复。
- Assumptions: MySQL 8 consumer database, Java 21 build, Node 22.23.1 frontend build, and an operator able to run one bootstrap sequence.

### Upgrade Notes

1. 升级 Maven/docs 到 `1.1.1`，npm 到 `@mango/pmo@1.4.8` 与 `@mango/cli@1.3.5`。
2. 先读 `mango-docs/guides/operations/` 下与本批次对应的升级页面，按页面执行升级前检查与验证。
3. 部署引擎遵循 `plan -> apply --strategy=rolling -> finalize -> verify` 统一序列；删除自行判断“是否需要 finalize”的预检。
4. 重复执行同一版本发布会返回 `FINALIZED` 而非失败；若返回 `BOOTSTRAP_GENERATION_ALREADY_RELEASED`，说明同一 generation 的内容已变化，需要新 generation。
5. 本批次无数据库迁移，升级后确认 `mango_bootstrap_control` 为 `FINALIZED`、`flyway_schema_history_resource` 无新增失败记录即可。

### Verification

- Maven: 从 consume registry 解析 `io.mango:mango-infra-bootstrap-core:1.1.1`、`io.mango:mango-infra-bootstrap-starter:1.1.1` 与 `io.mango:mango-docs-bundle:1.1.1` 并比对封存校验和。
- npm: 从 publish 与 consume registry 解析 `@mango/pmo@1.4.8`、`@mango/cli@1.3.5` 并比对封存 integrity。
- Repository gates: `mango release plan`、`mango release prepare`、`mango release publish` 证据，README 双审计与 PMO 门禁。
- Consumer assertion: 升级库重复执行 `bootstrap finalize` 两次均返回 `FINALIZED`；`mango docs pull` 能读到本批次升级页；`mango pmo upgrade --to 1.4.8` 后模块 README 模板含「升级与兼容」。

### Rollback

- 通过正常依赖发布流程把消费者回退到 Maven/docs `1.1.0` 与 PMO `1.4.7`、CLI `1.3.4`；已发布的 `1.1.1` 坐标不可覆盖。
- 本批次无数据库迁移，回退不需要恢复数据库快照；`mango_bootstrap_control` 中已写入的 `FINALIZED` 状态可被旧版本继续使用。
- 文档回退仅影响可读性，不影响运行时。

## v2026.10.21-maven-1.1.0-resource-sync-ownership-release - io.mango:mango-parent Maven 1.1.0 - npm 17 packages including @mango/site-shell@2.0.0 @mango/admin@2.0.0 @mango/cli@1.3.4 - 2026-10-21

Status: `PUBLISHED_AND_VERIFIED`. Canonical manifest SHA-256 `34319c0ff205ee9c86a018855beee85bc8a05f41dbc32856dbf3a8a73f5ba228` for release plan `6c8a1760852f2f15bcc1163c678b286bde164bebbfa4066e152c39c0296ecbe2` and prepared candidate `fda68d3163222b204c4de744d3556a935acedd89017b72eacdbf91185618ef39` is `COMPLETED`: all 196 Maven/docs coordinates at `1.1.0` and the 17 npm packages including `@mango/site-shell@2.0.0`, `@mango/admin@2.0.0` and `@mango/cli@1.3.4` match the sealed candidate in both publish and consume registries, the clean consume-registry consumer passed, and Tag plus GitHub Release are `CREATED_AND_VERIFIED`.

### Pull Requests

- [PR #1082] Added:(https://github.com/HardyDou/mango/pull/1082) Added risk-based protection for anonymous information collection submissions. Packages: Maven/docs `1.1.0` (`io.mango:mango-parent`, `mango-information-api`, `mango-information-starter`). Business Adaptation: review `mango.information.submit-protection.*` configuration and rerun public submission regression.
- [PR #1084] Fixed:(https://github.com/HardyDou/mango/pull/1084) Fixed legacy incremental resource upgrades being blocked during sync. Packages: Maven/docs `1.1.0` (`mango-resource-core`). Business Adaptation: rerun startup and confirm resource sync completes without manual intervention.
- [PR #1085] Fixed:(https://github.com/HardyDou/mango/pull/1085) Fixed admin shell content scroll reset and lost tab search state. Packages: `@mango/admin-shell@1.0.84`, `@mango/admin@2.0.0`. Business Adaptation: refresh admin frontend bundle after upgrading.
- [PR #1088](https://github.com/HardyDou/mango/pull/1088) Changed (breaking removal): the retired CMS banner capability and closed remaining public site delivery gaps. Packages: Maven/docs `1.1.0` (`mango-cms-api`, `mango-cms-core`, `mango-cms-starter`), `@mango/site-shell@2.0.0`, `@mango/cms@1.0.42`, `@mango/admin@2.0.0`. Business Adaptation: delete banner usages, menus and data by the documented runbook, and migrate site pages to the supported content APIs.
- [PR #1089] Fixed:(https://github.com/HardyDou/mango/pull/1089) Fixed the registry `bizKey` conflict message to name both sources. Packages: Maven/docs `1.1.0` (`mango-resource-core`). Business Adaptation: no action; failure messages are clearer.
- [PR #1091] Fixed:(https://github.com/HardyDou/mango/pull/1091) Fixed resource registry conflicts to report every conflict in one failure. Packages: Maven/docs `1.1.0` (`mango-resource-core`). Business Adaptation: read the aggregated conflict list instead of fixing one item per restart.
- [PR #1097] Fixed:(https://github.com/HardyDou/mango/pull/1097) Fixed removed resources being reprocessed and bootstrap stalling. Packages: Maven/docs `1.1.0` (`mango-resource-core`). Business Adaptation: confirm bootstrap completes on an upgraded database.
- [PR #1098](https://github.com/HardyDou/mango/pull/1098) Changed (breaking enum convergence): resource sync modes to `SYNC_ALWAYS`/`SYNC_ONCE`, recorded resource ownership, and stopped touching taken-over data (PRs #1101, #1102, #1103, #1104). Packages: Maven/docs `1.1.0` (`mango-resource-api`, `mango-resource-core`, `mango-resource-starter`), `@mango/admin@2.0.0`, `@mango/cli@1.3.4`. Business Adaptation: replace `AUTO`/`INIT_ONLY`/`MANUAL`/`LOCKED` declarations with the new modes, apply `V3`/`V4` migrations, and review ownership diagnostics.
- [PR #1080](https://github.com/HardyDou/mango/pull/1080) Changed (audit record only, no artifact in this batch): release record for the already published `v2026.10.20-maven-1.0.63-information-baseline-release`. Packages: none in this batch. Business Adaptation: no action.
- [PR #1081](https://github.com/HardyDou/mango/pull/1081) Changed (audit record only, no artifact in this batch): closeout record for the already published `v2026.10.20-maven-1.0.63-information-baseline-release`. Packages: none in this batch. Business Adaptation: no action.

### Fixed

- 遗留资源在增量升级时不再被重复处理，bootstrap 不再中途停滞。
- 资源注册冲突一次返回全部冲突项，并同时指出冲突双方来源。
- Admin 菜单树父级高亮保持正确，内容区滚动在路由切换后复位，页签搜索状态不再丢失。

### Added

- 信息采集匿名提交增加基于风险的提交保护，可按配置调整阈值与处置动作。
- 资源注册表记录资源所有权（`V4` 迁移），被接管的资源不再被后续声明覆盖。

### Changed

- 资源同步模式收敛为 `SYNC_ALWAYS` 与 `SYNC_ONCE`，历史值仅保留读取兼容并输出弃用告警；新增 `V3` 迁移规范化唯一键。
- CMS banner 能力下线：删除 `CmsBannerApi` 及其 API/VO/Entity/Mapper/Service、banner 菜单与 `cms_banner` 相关数据路径；站点前台改由内容与广告能力承载。
- `@mango/site-shell` 主版本升级：移除 `SiteBanner`、`CmsBanner` 类型与 `listBanners` 调用。

### Versions

- Maven non-application reactor and `io.mango:mango-docs-bundle`: `1.0.63` -> `1.1.0`.
- npm: `@mango/site-shell` `1.0.24` -> `2.0.0`; `@mango/admin` `1.2.1` -> `2.0.0`; `@mango/admin-shell` `1.0.83` -> `1.0.84`; `@mango/rbac` `1.0.40` -> `1.0.41`; `@mango/cms` `1.0.41` -> `1.0.42`; `@mango/cli` `1.3.3` -> `1.3.4`.
- npm closure (machine-planned order): `@mango/rbac@1.0.41`、`@mango/site-shell@2.0.0`、`@mango/system@1.0.51`、`@mango/admin-pages@1.1.2`、`@mango/calendar@1.0.53`、`@mango/cms@1.0.42`、`@mango/job@1.0.46`、`@mango/link@1.0.39`、`@mango/notice@1.0.58`、`@mango/numgen@1.0.54`、`@mango/payment@1.0.45`、`@mango/template@1.0.54`、`@mango/workflow@1.0.62`、`@mango/admin-shell@1.0.84`、`@mango/workflow-business-example@1.0.61`、`@mango/admin@2.0.0`、`@mango/cli@1.3.4`.
- `@mango/pmo` stays at `1.4.7`; `@mango/information` stays at `1.1.1` because its changes are backend-only.

### Published Packages

1. Publish the sealed non-application Maven reactor and `io.mango:mango-docs-bundle:1.1.0`, then verify both Maven registry roles.
2. Publish `@mango/site-shell@2.0.0`, `@mango/cms@1.0.42`, `@mango/rbac@1.0.41`, `@mango/admin-shell@1.0.84`, `@mango/admin@2.0.0` and `@mango/cli@1.3.4` in the machine-planned order and verify both npm registry roles.
3. Run one aggregate clean Maven consumer plus a clean npm consumer that installs `@mango/cli@1.3.4` and generates a project without a workspace link.
4. Create Tag `v2026.10.21-maven-1.1.0-resource-sync-ownership-release` and its GitHub Release only after consume verification succeeds.

### Business Impact

- 后端消费者：资源同步模式枚举收紧为两个值，历史值读取兼容但会告警；资源所有权与唯一键迁移随 `V3`/`V4` 执行；CMS banner API 与表被移除。
- 前端消费者：`@mango/site-shell` 2.0.0 移除 `SiteBanner`/`CmsBanner` 与 `listBanners`，站点前台必须改用内容/广告接口；Admin 需随 `@mango/admin` 2.0.0 升级。
- 运维：首次升级会执行资源迁移，建议在维护窗口内启动并观察所有权诊断，确认没有未证明归属的资源。
- 不包含应用部署、流量切换或数据库回滚。

### Upgrade Estimate

- Audience: 使用 Mango 资源注册表、CMS 站点前台或信息采集匿名提交的业务项目。
- Engineering Effort: medium; replace legacy sync modes, remove banner usages and menus, run migrations, and re-verify public site pages.
- Execution Window: 90 to 180 minutes including migration, resource ownership diagnostics and page regression.
- Service Downtime: one planned restart window; the migration runs during startup.
- Rollback Effort: medium; restore Maven/docs `1.0.63` and the previous npm tuple, and restore the pre-upgrade database snapshot if banner data must return.
- Assumptions: MySQL 8 consumer database, Java 21 build, Node 22.23.1 frontend build, and an operator available to review ownership diagnostics.

### Upgrade Notes

1. 升级 Maven/docs 到 `1.1.0` 与 npm 闭包（site-shell 2.0.0、admin 2.0.0、cms 1.0.42、rbac 1.0.41、admin-shell 1.0.84、cli 1.3.4）。
2. 把所有 `sync-mode: AUTO|INIT_ONLY|MANUAL|LOCKED` 声明改为 `SYNC_ALWAYS` 或 `SYNC_ONCE`；历史值只在读取时兼容并输出弃用告警。
3. 启动前备份数据库，启动后确认 `V3`/`V4` 迁移执行成功，并检查资源所有权诊断没有未证明归属项。
4. 删除 banner 相关调用：`CmsBannerApi`、`SiteBanner`/`CmsBanner` 类型、`listBanners`、banner 菜单与页面配置，改用内容与广告接口。
5. 回归匿名信息采集提交，确认风控阈值与处置动作符合预期。
6. 刷新 Admin 前端构建产物，确认菜单高亮、滚动复位与页签搜索状态正常。

### Verification

- Maven: resolve `io.mango:mango-resource-api:1.1.0`、`io.mango:mango-cms-api:1.1.0`、`io.mango:mango-information-api:1.1.0` 与 `io.mango:mango-docs-bundle:1.1.0` 从 consume registry 并比对封存校验和。
- npm: resolve `@mango/site-shell@2.0.0`、`@mango/admin@2.0.0`、`@mango/cli@1.3.4` 等从 publish 与 consume registry 并比对封存 integrity。
- Repository gates: `mango release plan`、`mango release prepare`、`mango release publish` 证据，以及 README 双审计。
- Consumer assertion: 升级库能完成 `V3`/`V4` 迁移与资源同步；站点前台不再引用 banner 接口；匿名提交风控生效；Admin 菜单与滚动行为正常。

### Rollback

- 通过正常依赖发布流程把消费者回退到 Maven/docs `1.0.63` 与上一版 npm tuple；已发布的 `1.1.0` 坐标不可覆盖。
- 若 banner 数据必须恢复，使用升级前的数据库备份回滚；不要手工修改已发布制品或反向改写迁移脚本。

## v2026.10.20-maven-1.0.63-information-baseline-release - Maven 1.0.63 - @mango/cli@1.3.3 - 2026-10-20

Status: `PUBLISHED_AND_VERIFIED`. Canonical manifest SHA-256 `221e6057aa1ec5f9833dd93953d7c6540258d5f3ec40f230c2b3b02b2e495b04` for release plan `e921be9c503538d5d5720fb6b297c5ece37f73e695d88077709e82a9ca71c66f` and prepared candidate `79f1c81416d5e9149e7fae27244d2d145b19c8a52e934f6e4f605d01b12a18a5` is `COMPLETED`: all 196 Maven/docs coordinates at `1.0.63` and `@mango/cli@1.3.3` match the sealed candidate in both publish and consume registries, the clean consume-registry consumer passed, and Tag plus GitHub Release are `CREATED_AND_VERIFIED`.

### Pull Requests

- [PR #1078](https://github.com/HardyDou/mango/pull/1078) Fixed `MANGO-BASELINE-040` by keeping resource-declared information forms out of the portable database baseline. Packages: Maven/docs `1.0.63` (`io.mango:mango-parent`, `mango-information-starter`) and `@mango/cli@1.3.3`. Business Adaptation: regenerate the consumer database baseline and let bootstrap recreate built-in forms at deploy time.

### Fixed

- `mango:baseline-generate`（`MANGO_BSQL_ENABLED=true`）在 `MANGO-BASELINE-023` 之后仍会因内置表单的随机 `server_secret` 触发 `MANGO-BASELINE-040`：`InformationFormResourceHandler` 现在声明 `ResourceBaselinePolicy.ENVIRONMENT_REQUIRED`，基线构建跳过表单落库，两次干净回放保持一致。
- 部署期行为不变：Resource Registry bootstrap 仍以真实随机密钥创建内置表单，服务端接入密钥保持不可预测。

### Changed

- `mango-information-starter` 增加处理器的基线策略声明和回归测试，information README 记录「内置表单不进入可移植基线」的边界与原因。

### Versions

- Maven non-application reactor and `io.mango:mango-docs-bundle`: `1.0.62` -> `1.0.63`.
- npm: `@mango/cli` `1.3.2` -> `1.3.3`; `@mango/admin-shell`、`@mango/information`、`@mango/admin`、`@mango/pmo` 均不变。

### Published Packages

1. Publish the sealed non-application Maven reactor and `io.mango:mango-docs-bundle:1.0.63`, then verify both Maven registry roles.
2. Publish `@mango/cli@1.3.3` from the sealed tarball and verify both npm registry roles.
3. Run one aggregate clean Maven consumer plus a clean CLI consumer installed from the consume registry.
4. Create Tag `v2026.10.20-maven-1.0.63-information-baseline-release` and its GitHub Release only after consume verification succeeds.

### Business Impact

- 使用 `mango:baseline-generate` 构建数据库基线的业务项目不再因为信息采集内置表单的随机密钥而失败。
- 已经生成过包含表单行的旧基线的项目，需要重新生成基线；部署期 bootstrap 会按资源声明重新创建内置表单并生成新的随机密钥。
- 前端包、菜单、公开接口、权限码和数据库结构均不变；不包含部署、流量切换或数据迁移。

### Upgrade Estimate

- Audience: 使用 `mango:baseline-generate` 生成冷基线的业务项目，以及使用 Resource Registry 声明内置采集表单的模块。
- Engineering Effort: low; upgrade Maven/docs and CLI, then rerun the baseline generation build once.
- Execution Window: 20 to 40 minutes including dependency upgrade and one baseline regeneration build.
- Service Downtime: none expected beyond the consumer's normal restart window.
- Rollback Effort: low; restore Maven/docs `1.0.62` and `@mango/cli@1.3.2` without republishing.
- Assumptions: Java 21 consumer build, MySQL instance available for baseline generation, and a deployment pipeline that runs Resource Registry bootstrap.

### Upgrade Notes

1. Upgrade Maven/docs to `1.0.63` and `@mango/cli@1.3.3`.
2. Rerun `mango:baseline-generate`（`MANGO_BSQL_ENABLED=true`）确认 `MANGO-BASELINE-040` 消失，构建产物中 `db/baseline/information/` 不再包含表单数据行。
3. 部署时确认 Resource Registry bootstrap 正常执行，`information_form` 中内置表单由 bootstrap 创建，`server_secret` 为新生成的随机值。
4. 不要手工回填或复制旧基线中的 `server_secret`，也不要提交基线 SQL 到 Git。

### Verification

- Maven: resolve `io.mango:mango-information-starter:1.0.63` and `io.mango:mango-docs-bundle:1.0.63` from the consume registry and compare sealed checksums.
- npm: resolve `@mango/cli@1.3.3` from publish and consume registries and compare sealed integrity.
- Repository gates: `mango release plan`、`mango release prepare`、`mango release publish` evidence、`node mango-pmo/tools/audit-module-readmes.mjs`、`node mango-pmo/tools/audit-readme-source-facts.mjs`.
- Consumer assertion: baseline generation completes without `MANGO-BASELINE-040`, and the deployed instance still lists built-in forms with distinct `server_secret` values.

### Rollback

- Restore consumers to Maven/docs `1.0.62` and `@mango/cli@1.3.2` through their normal dependency release process; never overwrite published `1.0.63` coordinates.
- A regenerated baseline can be regenerated again from the restored coordinate set; published artifacts stay immutable and no database rows are rolled back.

## v2026.10.20-maven-1.0.62-information-routing-release - Maven 1.0.62 - @mango/information@1.1.1 @mango/admin-shell@1.0.83 @mango/admin@1.2.1 @mango/cli@1.3.2 - 2026-10-20

Status: `PUBLISHED_AND_VERIFIED`. Canonical manifest SHA-256 `cd769f1a120c279bf4ab0b81ae51eaa05de14205369dc15995e2cb055dc51846` for release plan `d97a33f4180d7080a78cce37514df1f72713a0614d3eba14dd3dd1f5e8c39efb` and prepared candidate `1fb8d5e717d469ea20ad5a41f631e1ea64f002035efdc426e2a463513729ff6a` is `COMPLETED`: all 196 Maven/docs coordinates at `1.0.62` and the npm tuple `@mango/admin-shell@1.0.83`、`@mango/information@1.1.1`、`@mango/admin@1.2.1`、`@mango/cli@1.3.2` match the sealed candidate in both publish and consume registries, the clean consume-registry consumer passed, and Tag plus GitHub Release are `CREATED_AND_VERIFIED`.

### Pull Requests

- [PR #1069](https://github.com/HardyDou/mango/pull/1069) Fixed hidden package routes being dropped for modules without a declared admin feature. Packages: `@mango/admin-shell@1.0.83` and generated dependents. Business Adaptation: no configuration change; the fix removes an internal filter.
- [PR #1070](https://github.com/HardyDou/mango/pull/1070) Changed information collection sub-pages to configuration-driven routes declared in `AUTH_MENU`. Packages: Maven/docs `1.0.62` (`io.mango:mango-parent`, `mango-information-starter` menu declaration version 6), `@mango/information@1.1.1`, `@mango/admin@1.2.1`, `@mango/cli@1.3.2`. Business Adaptation: upgrade the complete tuple, run Resource Registry menu sync, and use the new static routes with `query.id`.
- [PR #1067](https://github.com/HardyDou/mango/pull/1067) Changed (audit record only, no artifact in this batch): closeout record for the already published `v2026.10.20-maven-1.0.61-cli-1.3.1-cms-public-api-release`. Packages: none in this batch. Business Adaptation: no action.

### Fixed

- Information collection 表单详情、表单配置、采集记录处理 从表单列表点击后返回 404：包内隐藏路由未注册，路由完全丢失。
- `@mango/admin-shell` 不再用重复的硬编码 feature 映射过滤包内隐藏路由，未声明 feature 的模块默认启用。

### Changed

- 信息采集三个管理子页面改为 `AUTH_MENU` 中 `visible: 0` 的隐藏菜单，路径为静态 `/information/form-detail`、`/information/form-config` 和 `/information/form-submissions`，通过 `query.id` 定位表单。
- `@mango/information` 删除包内 `routes` 注册，只保留页面 key 注册；路由来源收敛为后端菜单配置。

### Versions

- Maven non-application reactor and `io.mango:mango-docs-bundle`: `1.0.61` -> `1.0.62`.
- npm: `@mango/admin-shell` `1.0.82` -> `1.0.83`, `@mango/information` `1.1.0` -> `1.1.1`, `@mango/admin` `1.2.0` -> `1.2.1`, `@mango/cli` `1.3.1` -> `1.3.2`.
- `@mango/pmo` stays at `1.4.7`; other npm coordinates are unchanged.

### Published Packages

1. Publish the sealed non-application Maven reactor and `io.mango:mango-docs-bundle:1.0.62`, then verify both Maven registry roles.
2. Publish `@mango/admin-shell@1.0.83`, `@mango/information@1.1.1`, `@mango/admin@1.2.1` and `@mango/cli@1.3.2` in the machine-planned order and verify both npm registry roles.
3. Run one aggregate clean Maven consumer plus a clean npm consumer that installs `@mango/cli@1.3.2` and generates a project without a workspace link.
4. Create Tag `v2026.10.20-maven-1.0.62-information-routing-release` and its GitHub Release only after consume verification succeeds.

### Business Impact

- 业务后台用户重新获得信息采集「详情」「配置（设计器）」「采集记录处理」入口，列表行操作与详情页按钮可直接打开。
- `mango-information-starter` 的 `AUTH_MENU` 资源版本从 5 升到 6，升级后必须执行 Resource Registry 同步，三个隐藏菜单才会进入用户菜单。
- 管理接口、公开托管表单地址、权限码和数据库结构不变；旧深链 `/information/forms/:id/*` 在 1.1.0 中始终返回 404，因此没有可用链接需要兼容。
- No deployment, traffic change or data migration is included.

### Upgrade Estimate

- Audience: 使用信息采集模块的业务后台，以及自定义 Admin 前端使用 `@mango/admin-shell` 的项目。
- Engineering Effort: low; upgrade the full tuple, run Resource Registry menu sync, then click through the three information pages.
- Execution Window: 30 to 60 minutes including dependency upgrade, service restart, resource sync and page verification.
- Service Downtime: none expected beyond the consumer's normal restart window.
- Rollback Effort: low; restore Maven/docs `1.0.61` and the previous npm tuple without republishing.
- Assumptions: Java 21 consumer build, configured registries, `mango-information-starter` deployed with the standard `mango-admin-starter` assembly, and a working Resource Registry sync step.

### Upgrade Notes

1. Upgrade Maven/docs to `1.0.62` and the npm tuple `@mango/admin-shell@1.0.83`, `@mango/information@1.1.1`, `@mango/admin@1.2.1`, `@mango/cli@1.3.2`.
2. Run the deployment's Resource Registry sync and confirm `AUTH_MENU` for `mango-information` reached version 6.
3. Confirm `authorization_menu` contains `information:form-detail`、`information:form-config`、`information:form-submissions` with `visible = 0` and the user's role/package grants them.
4. Open 信息采集 → 表单管理，依次点击「详情」「配置」「采集记录」，确认页面加载且设计器可保存、处理抽屉可提交。
5. 前端如有自定义页面直接拼 `/information/forms/:id/*` 链接，改为 `/information/form-detail?id=`、`/information/form-config?id=`、`/information/form-submissions?id=`。

### Verification

- Maven: resolve `io.mango:mango-information-starter:1.0.62` and `io.mango:mango-docs-bundle:1.0.62` from the consume registry and compare sealed checksums.
- npm: resolve `@mango/admin-shell@1.0.83`、`@mango/information@1.1.1`、`@mango/admin@1.2.1`、`@mango/cli@1.3.2` from publish and consume registries and compare sealed integrity.
- Repository gates: `mango release plan`、`mango release prepare`、`mango release publish` evidence、`node mango-pmo/tools/audit-module-readmes.mjs`、`node mango-pmo/tools/audit-readme-source-facts.mjs`.
- Consumer assertion: 列表行操作打开三个页面不再 404；`information-common-menu.json` 的 `component` 与 `@mango/information` 注册页面 key 一致；`adminPages.spec.ts` 在包内保证不再注册路由。

### Rollback

- Restore consumers to Maven/docs `1.0.61` and the previous npm tuple through their normal dependency release process; never overwrite published `1.0.62` coordinates.
- If the new hidden menus must be withdrawn, disable them through a reviewed menu resource change rather than editing published artifacts; published coordinates stay immutable.

## v2026.10.20-maven-1.0.61-cli-1.3.1-cms-public-api-release - Maven 1.0.61 - @mango/cli@1.3.1 - 2026-10-20

Status: `PUBLISHED_AND_VERIFIED`. Canonical manifest SHA-256 `409fe09ca8ae6f6f2756109d0f118da9f1578cb97422d43f1b79f72785131f35` for release plan `a0e2cd0869ebc1f628e31dc2f7116ae4a06200488211c3796e07010b026c5cd5` and prepared candidate `be89e965bdd5b44b959e4f7f3f15d6a914447c61d6f65d49f97ef593a4d5da07` is `COMPLETED`: all 196 Maven/docs coordinates at `1.0.61` and `@mango/cli@1.3.1` match the sealed candidate in both publish and consume registries, the clean consume-registry consumer passed, and Tag plus GitHub Release are `CREATED_AND_VERIFIED`.

### Pull Requests

- [PR #1065](https://github.com/HardyDou/mango/pull/1065) Fixed anonymous CMS API access and removed the duplicate permit-path mechanism. Packages: Maven/docs `1.0.61` (`io.mango:mango-parent`, `mango-cms-starter`, `mango-information-starter`, `mango-link-starter`, `mango-file-preview-starter` documentation only) and `@mango/cli@1.3.1`. Business Adaptation: after upgrading to `1.0.61`, remove hand-written `/cms/open/**`, `/information/open/**` and `/link/open/**` entries from `mango.auth.security.permit-paths`, keep `mango-authorization-resource-access-starter` assembled, and rerun Resource Registry sync so the new `API_RESOURCE` declarations reach `authorization_api_resource`.
- [PR #1063](https://github.com/HardyDou/mango/pull/1063) Changed (audit record only, no artifact in this batch): closeout record for the already published `v2026.10.19-maven-1.0.60-information-collection-release`. Packages: none in this batch. Business Adaptation: no action.

### Fixed

- CMS anonymous consumer endpoints now resolve through `API_RESOURCE` declarations instead of an unmatched path falling back to the `LOGIN` policy, so `/cms/open/**` requests stop returning 401.
- `GET /link/open/public-links/list` now has an explicit `PUBLIC` declaration; it previously relied on a wildcard permit path.

### Changed

- Anonymous API access for CMS, Information and Link is decided only by `API_RESOURCE` declarations. The `CmsPermitPathBeanPostProcessor`, `InformationPermitPathBeanPostProcessor` and `LinkPermitPathBeanPostProcessor` classes are deleted and the monolith `application.yml` no longer hardcodes `/cms/open/**`.
- `FilePreviewPermitPathBeanPostProcessor` is kept because its list is dominated by kkFileView third-party static assets that cannot be expressed as `API_RESOURCE`; the class documents the remaining business entries that still need convergence.

### Versions

- Maven non-application reactor and `io.mango:mango-docs-bundle`: `1.0.60` -> `1.0.61`.
- npm: `@mango/cli` `1.3.0` -> `1.3.1`; `@mango/pmo` stays at `1.4.7` and no other npm package is republished.
- `mango-ui/packages/mango-cli/release-versions.json`: Maven lock `1.0.60` -> `1.0.61` and `@mango/cli` `1.3.0` -> `1.3.1`.

### Published Packages

1. Publish the sealed non-application Maven reactor and `io.mango:mango-docs-bundle:1.0.61` through the repository batch entry, then verify both Maven registry roles.
2. Publish `@mango/cli@1.3.1` from the sealed tarball and verify the npm publish and consume registries.
3. Run one aggregate clean Maven consumer plus a clean CLI consumer that installs the published CLI without a workspace link.
4. Create Tag `v2026.10.20-maven-1.0.61-cms-public-api-release` and its GitHub Release only after consume verification succeeds.

### Business Impact

- Backend consumers that call CMS anonymous site APIs receive working anonymous access instead of 401.
- Consumers that currently hand-configure anonymous permit paths for CMS, Information or Link lose a redundant configuration and must rely on the synced `API_RESOURCE` rows.
- Applications assembled without `mango-authorization-resource-access-starter` no longer receive a wildcard bypass; they must add the starter (`mango-admin-starter` already includes it).
- Frontend packages, CLI behaviour, PMO rules, generated templates and database schema are unchanged. No deployment, traffic change or data migration is included.

### Upgrade Estimate

- Audience: Mango backend consumers on `1.0.60`, especially projects that call `/cms/open/**`, `/information/open/**` or `/link/open/**` anonymously.
- Engineering Effort: low; upgrade the Maven/docs coordinate, confirm the resource-access starter is present, trigger a Resource Registry sync and rerun the anonymous regression.
- Execution Window: 30 to 60 minutes including dependency upgrade, service restart, registry propagation and anonymous smoke checks.
- Service Downtime: none expected beyond the consumer's normal restart window.
- Rollback Effort: low; restore Maven/docs `1.0.60` without republishing, and re-add the permit-path entries if an application must keep anonymous access on the older starter.
- Assumptions: Java 21 consumer build, configured Nexus Maven registries, `mango-admin-starter` or an equivalent assembly that includes `mango-authorization-resource-access-starter`, and a running Resource Registry sync step.

### Upgrade Notes

1. Upgrade the Maven/docs coordinate from `1.0.60` to `1.0.61` and rebuild the consumer.
2. Confirm `mango-authorization-resource-access-starter` is on the runtime classpath; the standard `mango-admin-starter` assembly already provides it.
3. Remove `/cms/open/**`, `/information/open/**` and `/link/open/**` from `mango.auth.security.permit-paths`; keep the framework paths such as `/error`, `/v3/api-docs/**` and realtime transports.
4. Run the Resource Registry sync used by the deployment, then confirm `authorization_api_resource` contains the CMS, Information and Link `PUBLIC` rows.
5. Verify one anonymous request per affected family: `GET /cms/open/sites/resolve`, `GET /information/open/forms/detail` and `GET /link/open/public-links/list`.
6. Keep `FilePreviewPermitPathBeanPostProcessor` behaviour unchanged; `/file-preview/files/**` convergence is a separate task.

### Verification

- Maven: resolve `io.mango:mango-cms-starter:1.0.61`, `io.mango:mango-information-starter:1.0.61` and `io.mango:mango-link-starter:1.0.61` plus `io.mango:mango-docs-bundle:1.0.61` from the consume registry and compare sealed checksums.
- Repository gates: `mango release plan`, `mango release prepare`, `mango release publish` evidence, `node mango-pmo/tools/audit-module-readmes.mjs` and `node mango-pmo/tools/audit-readme-source-facts.mjs`.
- Consumer assertion: an anonymous `GET /cms/open/sites/resolve?siteCode=main` returns `R.ok` data instead of 401 with no token, and authenticated `/cms/**` management calls still require their permission codes.
- Declarations: `CmsPublicApiDeclarationContractTest`, `InformationPublicApiDeclarationContractTest` and `LinkPublicApiDeclarationContractTest` fail if a public entry loses its exact `PUBLIC` declaration.

### Rollback

- Restore consumers to Maven/docs `1.0.60` through their normal dependency release process; never overwrite published `1.0.61` coordinates.
- If an application must stay on `1.0.60` and needs anonymous access, re-add the previous permit-path entries and the previous starter combination; record the reason in the application's own configuration history.
- Disable CMS, Information or Link capabilities only through the reviewed consumer configuration change, not by editing published artifacts.

## v2026.10.19-maven-1.0.60-information-collection-release - Maven 1.0.60 - npm 20 packages including @mango/information@1.1.0 @mango/admin@1.2.0 @mango/cli@1.3.0 - 2026-10-20

Status: `PUBLISHED_AND_VERIFIED`. Canonical manifest SHA-256 `535705c77ca9b7424097baeb0ada46752974e0144a1dd65751834ace812cfb3c` for release plan `a882bd3f4c71c3efe5bf09147b9ab0ddd231078b79e3804f25f02e8d0e6ade34` and prepared candidate `c5ccb7efcbc7fa8f6281f479dc56ed661105a925ffc41e0975a30f3db399a793` is `COMPLETED`: all 196 Maven/docs coordinates at `1.0.60` and all 20 npm packages through `@mango/cli@1.3.0` match the sealed candidate in both publish and consume registries, the clean consume-registry consumer passed, and Tag plus GitHub Release are `CREATED_AND_VERIFIED`.

### Pull Requests

- [PR #1049](https://github.com/HardyDou/mango/pull/1049) Fixed the source-mode `@mango/admin-extension` page registry version fallback. Packages: `@mango/admin-extension@1.1.1`, `@mango/admin@1.2.0` and generated npm dependents through `@mango/cli@1.3.0`. Business Adaptation: upgrade the complete Mango npm tuple together.
- [PR #1057](https://github.com/HardyDou/mango/pull/1057) Added information collection. Packages: Mango Maven/docs `1.0.60`, `@mango/information@1.1.0`, `@mango/admin@1.2.0`, `@mango/cli@1.3.0` and generated npm dependents. Business Adaptation: configure and verify menus, permissions, tenants and file storage.
- [PR #1058](https://github.com/HardyDou/mango/pull/1058) Fixed anonymous CMS site resolution by site code. Packages: Mango Maven/docs `1.0.60`. Business Adaptation: verify anonymous site resolution through the real database and HTTP entry point.
- [PR #1059](https://github.com/HardyDou/mango/pull/1059) Changed CMS site-resolution integration coverage to use the production tenant scope. Packages: Mango Maven/docs `1.0.60`. Business Adaptation: rerun the site-resolution flow with the consumer tenant boundary.
- [PR #1061](https://github.com/HardyDou/mango/pull/1061) Fixed CMS site-resolution tenant parity. Packages: Mango Maven/docs `1.0.60`. Business Adaptation: verify site resolution with the production-equivalent tenant scope.

### Fixed

- Source-mode Admin page registration now falls back to `dev` when the build-time version constant is not injected.
- Anonymous CMS site resolution now accepts the site code and applies the production-equivalent tenant scope.

### Added

- Add the information collection platform module and frontend package, including form design, public hosting, submissions and uploads.

### Changed

- Advance the non-application Mango Maven reactor and `io.mango:mango-docs-bundle` from `1.0.59` to `1.0.60`.
- Publish the machine-generated 20-package npm closure through `@mango/cli@1.3.0`.
- Add `@mango/information@1.1.0` to the Admin aggregate and CLI module projection.

### Versions

- Maven non-application reactor and `io.mango:mango-docs-bundle`: `1.0.59` -> `1.0.60`.
- npm closure: `@mango/admin-extension@1.1.1`, `@mango/ai@1.2.1`, `@mango/file@1.2.1`, `@mango/detail@1.1.6`, `@mango/information@1.1.0`, `@mango/system@1.0.50`, `@mango/admin-pages@1.1.1`, `@mango/calendar@1.0.52`, `@mango/cms@1.0.41`, `@mango/job@1.0.45`, `@mango/link@1.0.38`, `@mango/notice@1.0.57`, `@mango/numgen@1.0.53`, `@mango/payment@1.0.44`, `@mango/template@1.0.53`, `@mango/workflow@1.0.61`, `@mango/admin-shell@1.0.82`, `@mango/workflow-business-example@1.0.60`, `@mango/admin@1.2.0`, `@mango/cli@1.3.0`.
- `@mango/pmo` remains at `1.4.7`.

### Published Packages

1. Publish the sealed non-application Maven reactor and `io.mango:mango-docs-bundle:1.0.60`, then verify both Maven registry roles.
2. Publish the 20-package npm topology in machine-generated order, then verify every package from the npm consume registry.
3. Verify one clean mixed consumer before creating tag `v2026.10.19-maven-1.0.60-information-collection-release` and its GitHub Release.

### Business Impact

- Backend consumers receive information collection APIs, migration, resources, menus, permissions and public submission handling at Maven/docs `1.0.60`.
- Frontend consumers receive the new information package and the generated Admin/CLI tuple.
- CMS consumers receive anonymous site-code resolution with production-equivalent tenant scope.
- No application fat JAR, production deployment or traffic change is included.

### Upgrade Estimate

- Audience: Mango backend consumers, generated Admin frontends, direct npm consumers, information-collection adopters and CMS anonymous-site consumers.
- Engineering Effort: medium; upgrade the complete tuple, enable the information module, review permissions and run real CMS/information flows.
- Execution Window: 60 to 150 minutes including migration, registry propagation and consumer verification.
- Service Downtime: none expected; consumers use their normal restart window.
- Rollback Effort: medium; restore Maven/docs `1.0.59` and the previous npm tuple without republishing.
- Assumptions: Java 21, Node 22.23.1, configured registries, MySQL, tenant/admin fixtures and file storage.

### Upgrade Notes

1. Upgrade Maven/docs to `1.0.60` and the complete npm tuple ending at `@mango/cli@1.3.0`.
2. Add the information starter, run its migration, and verify menu, permission, tenant and file-storage configuration.
3. Register information frontend pages, include its stylesheet, and verify design, public submission, upload and submission-management flows.
4. Verify anonymous CMS site resolution by site code with the production-equivalent tenant scope.

### Verification

- Run the release plan, catalog, release-impact, package exports, consumer typecheck and release-notes checks.
- Run affected frontend unit/UI checks and affected Maven unit/integration/API checks with real database tenant fixtures.
- Resolve sealed Maven coordinates and npm tarballs from both registry roles, then run one clean consume-registry mixed consumer.

### Rollback

- Restore consumers to Maven/docs `1.0.59` and the previous immutable npm tuple through their normal dependency release process.
- Never overwrite published coordinates. Disable the information module only through the reviewed consumer rollback procedure.

### Audit History

- PR #1050 and PR #1051 are preparation and closeout records for the already published `v2026.10.15-maven-npm-admin-extension-10g-release`; they are not new capabilities in this batch.

## v2026.10.15-maven-npm-admin-extension-10g-release - Maven 1.0.59 - npm 19 packages including @mango/admin-extension@1.1.0 @mango/file@1.2.0 @mango/cli@1.2.21 - 2026-10-15

Status: `PUBLISHED_AND_VERIFIED`. Release plan digest `014edb92eaed468bcb7ea2a18cab723ce0a65ca2fdd68746503d0178ce156795`; prepared candidate `9d9255f3652734bdd089b84b1600b1befc59c0f0d172c5f2409cc44e8d6731df` is published and verified from both Maven and npm registry roles with a clean consume-registry consumer. Tag and GitHub Release are `CREATED_AND_VERIFIED`; the Maven non-application reactor and `io.mango:mango-docs-bundle` are at 1.0.59, and the npm closure is published through `@mango/cli@1.2.21`.

### Pull Requests

- [PR #1049](https://github.com/HardyDou/mango/pull/1049) Fixed the全站模块菜单 404 caused by split `@mango/admin-extension` page registries. Packages: @mango/admin-extension@1.1.0, @mango/admin-pages@1.1.0, @mango/ai@1.2.0, @mango/file@1.2.0, @mango/admin@1.1.17 and the generated npm dependents through @mango/cli@1.2.21. Business Adaptation: upgrade the complete Mango npm tuple in one batch; never upgrade a single Mango package in isolation.
- [PR #1048](https://github.com/HardyDou/mango/pull/1048) Changed the default single-file upload limit to 10GB across Spring multipart, the file service defaults, the file Flyway default, `@mango/file`, CLI templates and Nginx. Packages: Mango Maven/docs 1.0.59, @mango/file@1.2.0, @mango/cli@1.2.21. Business Adaptation: upgrade Maven/docs to 1.0.59, run file migration V6, and confirm disk and gateway capacity.
- [PR #1047](https://github.com/HardyDou/mango/pull/1047) Changed release closeout bookkeeping for the previous npm multipart batch only; documentation-only audit entry superseded by this batch. Packages: none. Business Adaptation: none.

### Fixed

- Module menus stay reachable after upgrading generated projects: `@mango/admin-extension` keeps a single global page registry on `globalThis` and throws a clear error instead of silently returning 404 when two versions load at once.
- `@mango/admin-extension` is now a `peerDependencies` contract for `@mango/admin-pages`, `@mango/ai`, `@mango/file` and business module templates, so a host application provides exactly one version.

### Changed

- Default single-file upload limit is now 10GB (10737418240 bytes) across Spring `max-file-size`/`max-request-size`, file settings, the file Flyway default, `@mango/file` component defaults, CLI full templates and Nginx `client_max_body_size`; the 20MiB multipart threshold is unchanged, so uploads above 20MiB still use the multipart session flow.
- File Flyway V6 updates only rows still on the previous 100MB default to 10GB, keeping any explicitly configured value.

### Versions

- Maven non-application reactor and `io.mango:mango-docs-bundle`: 1.0.58 -> 1.0.59
- npm closure: @mango/admin-extension 1.0.11 -> 1.1.0, @mango/ai 1.1.9 -> 1.2.0, @mango/file 1.1.4 -> 1.2.0, @mango/detail 1.1.4 -> 1.1.5, @mango/system 1.0.48 -> 1.0.49, @mango/admin-pages 1.0.49 -> 1.1.0, @mango/calendar 1.0.50 -> 1.0.51, @mango/cms 1.0.39 -> 1.0.40, @mango/job 1.0.43 -> 1.0.44, @mango/link 1.0.36 -> 1.0.37, @mango/notice 1.0.55 -> 1.0.56, @mango/numgen 1.0.51 -> 1.0.52, @mango/payment 1.0.42 -> 1.0.43, @mango/template 1.0.51 -> 1.0.52, @mango/workflow 1.0.59 -> 1.0.60, @mango/admin-shell 1.0.80 -> 1.0.81, @mango/workflow-business-example 1.0.58 -> 1.0.59, @mango/admin 1.1.16 -> 1.1.17, @mango/cli 1.2.20 -> 1.2.21

### Published Packages

- @mango/admin-extension@1.1.0
- @mango/ai@1.2.0
- @mango/file@1.2.0
- @mango/detail@1.1.5
- @mango/system@1.0.49
- @mango/admin-pages@1.1.0
- @mango/calendar@1.0.51
- @mango/cms@1.0.40
- @mango/job@1.0.44
- @mango/link@1.0.37
- @mango/notice@1.0.56
- @mango/numgen@1.0.52
- @mango/payment@1.0.43
- @mango/template@1.0.52
- @mango/workflow@1.0.60
- @mango/admin-shell@1.0.81
- @mango/workflow-business-example@1.0.59
- @mango/admin@1.1.17
- @mango/cli@1.2.21
- Maven: io.mango non-application reactor and io.mango:mango-docs-bundle 1.0.59

### Business Impact

- Affected consumers: business frontends that consume `@mango/file`, `@mango/admin-extension`, `@mango/admin-pages`, `@mango/ai` and the generated Mango npm tuple, plus backend deployments that use the file upload capability.
- The admin-extension fix is a consumer-visible dependency contract change: the host application must provide exactly one `@mango/admin-extension` version, and all Mango packages must be upgraded as one batch.
- The upload change raises the default single-file limit to 10GB; file records, menus, permissions and tenant boundaries are unchanged, and files above 20MiB continue to use multipart uploads.

### Upgrade Estimate

- Audience: teams that consume the Mango npm tuple for admin frontends and teams that deploy the Mango file upload capability on the backend.
- Engineering Effort: medium; upgrade the complete npm tuple, upgrade Maven/docs to 1.0.59, and confirm `pnpm why @mango/admin-extension` resolves a single version.
- Execution Window: one deployment window; backend migration V6 runs during startup.
- Service Downtime: none expected; the Flyway migration only updates a default value and the admin fix is a build-time dependency change.
- Rollback Effort: medium; restore the previous npm tuple and Maven/docs 1.0.58, no data rollback is required.
- Assumptions: consumers resolve Mango packages from the Mango registries, do not pin workspace links, and upgrade the whole tuple together.

### Upgrade Notes

- Upgrade the complete npm closure ending at `@mango/cli@1.2.21` together. Never upgrade only `@mango/file`, `@mango/admin-extension` or any single Mango package.
- Before deploying, run `pnpm why @mango/admin-extension` and confirm only one version is installed; if more than one appears, align the tuple or add a host `pnpm.overrides` entry.
- Upgrade Maven/docs to 1.0.59 so the file migration V6 runs, and confirm runtime disk capacity, Nginx `client_max_body_size` and gateway timeout for large uploads.
- Regenerate or upgrade generated projects with `@mango/cli@1.2.21`; generated `frontend/package.json` now declares a single `@mango/admin-extension`.

### Verification

- Unit and contract tests: pnpm --filter @mango/admin-extension test, pnpm --filter @mango/admin-pages test, pnpm --filter @mango/file test and pnpm --filter @mango/cli test.
- Backend module gate: mvn -pl :mango-file-core verify, including FileResourceHandlerIntegrationTest and FileServiceConcurrentSaveIntegrationTest.
- Frontend PR gate: pnpm check:pr, pnpm admin:styles:check and pnpm admin:module-styles:check.
- Release back-check: Maven coordinates and npm tarballs are resolved again from the publish and consume registries, and one clean consume-registry consumer installs the published CLI and generated project.
- Dependency singleton check: pnpm why @mango/admin-extension reports a single version, and node_modules/.pnpm contains a single @mango/admin-extension directory.

### Rollback

- Roll back by restoring the previous npm tuple ending at @mango/cli@1.2.20 and Maven/docs 1.0.58; file records and uploaded files do not require data rollback.
- Published npm and Maven coordinates are immutable; rollback uses consumer-side version pinning, never a republish.
- If only the upload limit must be reverted, set the tenant `maxSize` in file settings explicitly instead of rolling back the whole batch.

## v2026.10.14-npm-file-upload-multipart-release - npm 26 packages including @mango/common@2.1.4 @mango/file@1.1.4 @mango/cli@1.2.20 - 2026-10-14

Status: `PUBLISHED_AND_VERIFIED`. Release plan digest `966eb02ebf1b8d05c0d3f73599b29934e9e7da14746174d3c97baf9605a10696`; prepared candidate `38bf96489d54e8d122dda65811ecdd61ff49c254b8a2d0bd9bba8546858ce9fb` is published and verified from both npm registry roles with a pure consume-registry consumer. Tag and GitHub Release are `CREATED_AND_VERIFIED`; Mango Maven and docs remain at 1.0.58.

### Pull Requests

- [PR #1042](https://github.com/HardyDou/mango/pull/1042) Fixed file uploads below the multipart threshold by declaring `multipart/form-data` for FormData requests. Packages: @mango/common@2.1.4, @mango/file@1.1.4 and generated npm dependents through @mango/cli@1.2.20. Business Adaptation: upgrade the npm tuple and remove any explicit multipart workaround.

### Fixed

- Small files now upload successfully through `@mango/file` and the `@mango/common` instance upload helpers when the host HTTP client defaults to `application/json`.

### Versions

- npm closure: @mango/common@2.1.4, @mango/admin-extension@1.0.11, @mango/ai@1.1.9, @mango/auth@1.0.39, @mango/file@1.1.4, @mango/detail@1.1.4, @mango/grid-layout@1.0.28, @mango/grid-widgets@1.0.34, @mango/home@1.0.27, @mango/rbac@1.0.40, @mango/site-shell@1.0.24, @mango/system@1.0.48, @mango/admin-pages@1.0.49, @mango/calendar@1.0.50, @mango/cms@1.0.39, @mango/job@1.0.43, @mango/link@1.0.36, @mango/notice@1.0.55, @mango/numgen@1.0.51, @mango/payment@1.0.42, @mango/template@1.0.51, @mango/workflow@1.0.59, @mango/admin-shell@1.0.80, @mango/workflow-business-example@1.0.58, @mango/admin@1.1.16 and @mango/cli@1.2.20.
- Maven and documentation artifacts remain at 1.0.58; no Maven coordinate is published in this npm-only batch.

### Published Packages

- Publish the 26-package npm topology in machine-generated dependency order, ending at `@mango/cli@1.2.20`, then verify every package from the npm consume registry.
- Verify one clean consume-registry consumer, create the immutable tag `v2026.10.14-npm-file-upload-multipart-release`, and create the GitHub Release only after registry and consumer verification.

### Business Impact

- Affected consumers are business frontends using `@mango/file`, `@mango/common` and the generated dependent package tuple.
- No API, data, database, menu, permission, tenant or configuration change is included. Consumers may remove explicit multipart header workarounds after upgrading.

### Upgrade Estimate

- Audience: teams consuming Mango npm packages.
- Engineering Effort: low; upgrade the complete npm tuple and rebuild.
- Execution Window: one deployment window with no database work.
- Service Downtime: none.
- Rollback Effort: low; restore the previous immutable npm tuple.
- Assumptions: consumers resolve packages from the Mango npm registry.

### Upgrade Notes

- Upgrade `@mango/file` to 1.1.4 and `@mango/common` to 2.1.4 with the generated dependents through `@mango/cli@1.2.20`.
- Remove explicit multipart Content-Type workarounds and verify small-file uploads through the normal file API.

### Verification

- Run the release plan, release-notes, package tests/builds and sealed-candidate checks.
- Upload a file below the multipart threshold and assert `multipart/form-data` plus HTTP 200 from the real file-management flow.
- After publication, verify all 26 packages from both npm registry roles and run a clean consume-registry consumer.

### Rollback

- Restore the previous immutable npm tuple, including `@mango/file@1.1.3` and `@mango/common@2.1.3`; no data rollback is required.
- Never republish an immutable coordinate.

### Audit History

- [PR #1043](https://github.com/HardyDou/mango/pull/1043) Docs-only real-link acceptance evidence for #1041; not release-bearing.

## v2026.10.14-maven-1.0.58-fileproc-pdf-compress-release - Maven 1.0.58 - npm 31 packages including @mango/common@2.1.3 @mango/pmo@1.4.7 @mango/cli@1.2.19 - 2026-10-14

Status: `PUBLISHED_AND_VERIFIED`. Release plan digest `a4ea636e00732e5194248ceccee25fdd7046a266ff87a8105633b4344a49d377`; prepared candidate `454fea3fbf0813e0853b1f4193a151f4cda610f28e02161a5841533738a26bc7` is published and verified from both registry roles with a pure consume-registry consumer. Tag and GitHub Release are `CREATED_AND_VERIFIED`.

### Pull Requests

- [PR #1017](https://github.com/HardyDou/mango/pull/1017) Added local Mango main-repository lifecycle startup. Packages: @mango/cli@1.2.19 and generated npm dependents. Business Adaptation: use the documented local startup entry for Mango main development; no consumer runtime change.
- [PR #1021](https://github.com/HardyDou/mango/pull/1021) Fixed the Wujie lifecycle race that blanked reopened RBAC tabs. Packages: @mango/admin-shell@1.0.79, @mango/app-runtime@1.0.7 and generated npm dependents through @mango/cli@1.2.19. Business Adaptation: verify reopened RBAC tabs still render content in shell hybrid mode.
- [PR #1022](https://github.com/HardyDou/mango/pull/1022) Added multi-member batch role assignment and removal to RBAC member management. Packages: @mango/rbac@1.0.39 and generated npm dependents through @mango/cli@1.2.19. Business Adaptation: use the batch actions and verify member role changes persist.
- [PR #1024](https://github.com/HardyDou/mango/pull/1024) Changed reuse-first AI change governance, Agent text output rules and Skill evaluations. Packages: @mango/pmo@1.4.7, @mango/cli@1.2.19 and generated npm dependents. Business Adaptation: synchronize the PMO baseline and follow the current redline and text-output contracts.
- [PR #1025](https://github.com/HardyDou/mango/pull/1025) Changed PMO delivery records and document-contract fixtures. Packages: @mango/pmo@1.4.7 and generated npm dependents. Business Adaptation: rerun document-contract checks with the current fixtures.
- [PR #1026](https://github.com/HardyDou/mango/pull/1026) Fixed file uploads to support independent total and inactivity timeouts. Packages: @mango/common@2.1.3, @mango/api-schema@1.0.4, @mango/http-client@1.0.2, @mango/detail@1.1.3, @mango/file@1.1.3, @mango/auth@1.0.38, @mango/cms@1.0.38, @mango/notice@1.0.54, @mango/payment@1.0.41, @mango/template@1.0.50, @mango/workflow@1.0.58 and generated npm dependents through @mango/cli@1.2.19. Business Adaptation: configure upload timeouts per consumer and verify large-file uploads.
- [PR #1028](https://github.com/HardyDou/mango/pull/1028) Changed PDF compression to a streaming Ghostscript provider with five compression levels. Packages: Mango Maven/docs 1.0.58, @mango/file@1.1.3 and generated npm dependents through @mango/cli@1.2.19. Business Adaptation: install Ghostscript in the runtime image, optionally set mango.fileproc.compress.ghostscript-path and timeout-seconds, and verify compressed PDF output.
- [PR #1029](https://github.com/HardyDou/mango/pull/1029) Fixed hidden menu routes and nearest-visible-ancestor highlighting. Packages: @mango/admin-shell@1.0.79 and generated npm dependents through @mango/cli@1.2.19. Business Adaptation: verify hidden menu children resolve to the nearest visible ancestor highlight.

### Fixed

- Reopened RBAC tabs no longer render blank in shell hybrid mode.
- File uploads no longer fail when a consumer needs a total timeout longer than the inactivity timeout.
- Hidden menu routes now highlight the nearest visible ancestor instead of losing menu state.

### Added

- Multi-member batch role assignment and removal in RBAC member management.
- Independent upload total-timeout and inactivity-timeout configuration.
- Five-level PDF compression (NONE/LOW/STANDARD/MEDIUM/HIGH/EXTREME) with Ghostscript-based structure rewrite and image downsampling.

### Changed

- Replace the PDFBox page-raster PDF compression provider with a streaming Ghostscript provider that keeps vector text, streams input through temporary files, supports target size and keeps the original when output is not smaller.
- Add `mango.fileproc.compress.ghostscript-path` and `mango.fileproc.compress.timeout-seconds`; missing Ghostscript now fails explicitly.
- Add optional `compression` and `perFileTargetSizeBytes` to `@mango/file` `downloadUrl(id, options)` and `download(id, options)`.
- Advance the non-application Mango Maven reactor and `io.mango:mango-docs-bundle` from 1.0.57 to 1.0.58.
- Publish the machine-generated npm dependency closure in topology order from @mango/api-schema@1.0.4 through @mango/cli@1.2.19.
- Publish @mango/pmo@1.4.7 and the matching Business Starter and CLI PMO projections.

### Versions

- Mango Maven non-application reactor and `io.mango:mango-docs-bundle`: 1.0.57 -> 1.0.58.
- npm closure: @mango/api-schema@1.0.4, @mango/ai-api@1.1.1, @mango/app-runtime@1.0.7, @mango/http-client@1.0.2, @mango/common@2.1.3, @mango/admin-extension@1.0.10, @mango/ai@1.1.8, @mango/auth@1.0.38, @mango/file@1.1.3, @mango/detail@1.1.3, @mango/grid-layout@1.0.27, @mango/grid-widgets@1.0.33, @mango/home@1.0.26, @mango/pmo@1.4.7, @mango/rbac@1.0.39, @mango/site-shell@1.0.23, @mango/system@1.0.47, @mango/admin-pages@1.0.48, @mango/calendar@1.0.49, @mango/cms@1.0.38, @mango/job@1.0.42, @mango/link@1.0.35, @mango/notice@1.0.54, @mango/numgen@1.0.50, @mango/payment@1.0.41, @mango/template@1.0.50, @mango/workflow@1.0.58, @mango/admin-shell@1.0.79, @mango/workflow-business-example@1.0.57, @mango/admin@1.1.15 and @mango/cli@1.2.19.
- No Mango application fat JAR is published in the default Maven batch.

### Published Packages

1. Publish the sealed non-application Maven reactor and `io.mango:mango-docs-bundle:1.0.58` to the Maven publish registry, then verify both Maven registry roles.
2. Publish the npm topology in machine-generated dependency order, ending at `@mango/cli@1.2.19`, then verify every package from the npm consume registry.
3. Verify one clean mixed consumer, create the immutable tag `v2026.10.14-maven-1.0.58-fileproc-pdf-compress-release`, and create the GitHub Release only after registry and consumer verification.

### Business Impact

- Maven consumers receive the Ghostscript-based PDF compression provider and the five compression levels; PDF compression now requires Ghostscript in the runtime image.
- Frontend consumers receive independent upload timeouts, RBAC batch role actions, hidden-menu ancestor highlighting, RBAC tab recovery and PDF download compression parameters.
- PMO-managed repositories receive the reuse-first governance, Agent text-output rules and updated document-contract fixtures.
- No destructive database migration, application deployment or production traffic change is included.

### Upgrade Estimate

- Audience: generated Mango applications, direct frontend package consumers, Maven platform consumers, PDF compression runtime operators and PMO-managed business repositories.
- Engineering Effort: 30 to 60 minutes for standard generated consumers; 1 to 2 hours for custom Admin Shell, upload-timeout, PDF compression or PMO integrations.
- Execution Window: 60 to 150 minutes including dependency updates, Ghostscript installation in the runtime image, clean Maven/npm resolution, PMO checks and registry propagation.
- Service Downtime: no framework-mandated downtime; PDF compression requires a runtime image rebuild and service restart in the consumer's normal release window.
- Rollback Effort: 20 to 45 minutes to restore Maven/docs 1.0.57, CLI 1.2.18 and the previous immutable npm tuple.
- Assumptions: Java 21, Node 22.23.1, Ghostscript available in the runtime image, configured Nexus Maven/npm roles, clean consumer installs and representative upload, PDF compression, RBAC and menu fixtures.

### Upgrade Notes

1. Upgrade Maven/docs to 1.0.58 and install the complete npm tuple listed above, ending at @mango/cli@1.2.19.
2. Install Ghostscript in the PDF compression runtime image; optionally set `mango.fileproc.compress.ghostscript-path` and `mango.fileproc.compress.timeout-seconds`.
3. Upgrade @mango/pmo@1.4.7 and @mango/cli@1.2.19 together in PMO-managed repositories; synchronize the Business Starter baseline.
4. Verify upload timeout configuration, PDF compression from the file service download path, RBAC batch role actions, hidden-menu ancestor highlighting and reopened RBAC tabs from a clean published-package consumer.
5. Do not publish application fat JARs or overwrite any immutable coordinate.

### Verification

- Run `mango release registry doctor` for npm publish/consume and Maven publish/consume roles.
- Run catalog, release impact, package exports, admin-style, module-style, PMO projection, CLI version, generated backend, release-plan, release-notes and local release checks before prepare.
- Prepare one sealed candidate from the final clean source tree and verify the recorded npm and Maven checksums.
- After publication, re-resolve the sealed Maven coordinates and the 31 npm packages from both publish and consume registries, then run one pure consume-registry mixed consumer.
- Verify Ghostscript PDF compression on a scanned PDF and on a text PDF, upload timeout behavior, RBAC batch role actions and hidden-menu ancestor highlighting.

### Rollback

- Restore consumers to Maven/docs 1.0.57, @mango/cli@1.2.18 and the previous immutable npm tuple through their normal application release process; never republish or overwrite coordinates.
- Revert PMO-managed repositories to the prior @mango/pmo and CLI pair if governance checks expose an integration issue.
- No database rollback or production traffic rollback is required because this batch contains no destructive migration or deployment action.

### Audit History

- PRs #997, #998 and #999 are the prior 1.0.56 release preparation, capability documentation and closeout records; PRs #1003 through #1015 belong to the published 1.0.57 batch. They are retained here as audit history and are not release-bearing changes in this batch.

## v2026.10.08-maven-1.0.57-admin-layout-data-table-release - Maven 1.0.57 - npm 28 packages including @mango/common@2.1.2 @mango/pmo@1.4.6 @mango/cli@1.2.18 - 2026-10-08

Status: `PUBLISHED_AND_VERIFIED`. Release plan digest `042b54e4fca0ed1ef396bcbf580f1d6e55609e3f0abf5e6467d91f5bc2e64188`; prepared candidate `2e4babde6ff247bd4e562df7f9478929276b5f2ec54142730843640ea1adc3e2` is published and verified from both registry roles with a pure consume-registry consumer. Tag and GitHub Release are `CREATED_AND_VERIFIED`.

### Pull Requests

- [PR #1003](https://github.com/HardyDou/mango/pull/1003) Added unified management layouts and department navigation. Packages: @mango/admin-shell@1.0.78 and generated npm dependents through @mango/cli@1.2.18. Business Adaptation: upgrade the complete npm tuple and verify management navigation and department entry flows.
- [PR #1004](https://github.com/HardyDou/mango/pull/1004) Fixed future-date system log queries. Packages: @mango/system@1.0.46 and generated npm dependents through @mango/cli@1.2.18. Business Adaptation: verify future-date query filters and empty-result behavior.
- [PR #1005](https://github.com/HardyDou/mango/pull/1005) Changed understanding-first governance and business PMO synchronization. Packages: @mango/pmo@1.4.6, @mango/cli@1.2.18 and generated npm dependents. Business Adaptation: synchronize the PMO baseline and use the current reading-entry and comprehension contracts.
- [PR #1006](https://github.com/HardyDou/mango/pull/1006) Changed capability-document checks to handle large diffs. Packages: @mango/pmo@1.4.6 and @mango/cli@1.2.18. Business Adaptation: rerun capability checks on large repository changes without changing their scope rules.
- [PR #1007](https://github.com/HardyDou/mango/pull/1007) Changed PMO scope checks to handle large diffs. Packages: @mango/pmo@1.4.6 and @mango/cli@1.2.18. Business Adaptation: run PMO scope checks against large changesets with the same required boundaries.
- [PR #1008](https://github.com/HardyDou/mango/pull/1008) Changed release scope checks to handle large diffs. Packages: @mango/pmo@1.4.6 and @mango/cli@1.2.18. Business Adaptation: plan releases from large source diffs without manually editing the release closure.
- [PR #1009](https://github.com/HardyDou/mango/pull/1009) Changed business integration guides and preserved their current entry paths. Packages: Mango Maven/docs 1.0.57, @mango/pmo@1.4.6 and @mango/cli@1.2.18. Business Adaptation: follow the updated integration guide paths and upgrade notes.
- [PR #1011](https://github.com/HardyDou/mango/pull/1011) Changed Java 21 module-refactor verification. Packages: Mango Maven/docs 1.0.57 and @mango/cli@1.2.18. Business Adaptation: validate affected Maven modules with the Java 21 baseline before consumer rollout.
- [PR #1012](https://github.com/HardyDou/mango/pull/1012) Fixed decision-review validation and preserved legacy FAQ URLs. Packages: @mango/pmo@1.4.6, @mango/cli@1.2.18 and generated npm dependents. Business Adaptation: keep existing FAQ links while applying the current decision-review contract.
- [PR #1013](https://github.com/HardyDou/mango/pull/1013) Added MangoDataTable switch-column support. Packages: @mango/common@2.1.2 and generated npm dependents through @mango/cli@1.2.18. Business Adaptation: use the documented switch column type and verify table rendering, values and events.
- [PR #1015](https://github.com/HardyDou/mango/pull/1015) Changed Admin Shell login E2E institution selection and merged-head evidence. Packages: @mango/admin-shell@1.0.78 and generated npm dependents through @mango/cli@1.2.18. Business Adaptation: run the login flow with explicit institution selection and retain the updated P0 evidence.

### Fixed

- Allow system log queries whose end date is later than the current date.
- Preserve legacy FAQ URLs while validating the current decision-review contract.
- Keep Admin Shell login verification aligned with institution selection.

### Added

- Add MangoDataTable switch-column support with the public component contract.
- Add unified management layouts and department navigation.
- Add the PMO comprehension and understanding-first governance contract to the published PMO projection.

### Changed

- Advance the non-application Mango Maven reactor and `io.mango:mango-docs-bundle` from 1.0.56 to 1.0.57 across 192 coordinates.
- Publish the machine-generated 28-package npm dependency closure in topology order from @mango/common@2.1.2 through @mango/cli@1.2.18.
- Publish @mango/pmo@1.4.6 and the matching Business Starter and CLI PMO projections.
- Make release, PMO scope and capability checks resilient to large diffs without changing their declared ownership boundaries.
- Keep Maven, npm, CLI, PMO, template and generated Business Starter projections on one release plan and immutable source tree.

### Versions

- Mango Maven non-application reactor and `io.mango:mango-docs-bundle`: 1.0.56 -> 1.0.57 across 192 coordinates.
- npm closure: @mango/common@2.1.2, @mango/admin-extension@1.0.9, @mango/ai@1.1.7, @mango/auth@1.0.37, @mango/file@1.1.2, @mango/detail@1.1.2, @mango/grid-layout@1.0.26, @mango/grid-widgets@1.0.32, @mango/home@1.0.25, @mango/link-page@1.0.9, @mango/pmo@1.4.6, @mango/rbac@1.0.38, @mango/site-shell@1.0.22, @mango/system@1.0.46, @mango/admin-pages@1.0.47, @mango/calendar@1.0.48, @mango/cms@1.0.37, @mango/job@1.0.41, @mango/link@1.0.34, @mango/notice@1.0.53, @mango/numgen@1.0.49, @mango/payment@1.0.40, @mango/template@1.0.49, @mango/workflow@1.0.57, @mango/admin-shell@1.0.78, @mango/workflow-business-example@1.0.56, @mango/admin@1.1.14 and @mango/cli@1.2.18.
- No Mango application fat JAR is published in the default Maven batch.

### Published Packages

1. Publish the sealed 192-coordinate non-application Maven reactor and `io.mango:mango-docs-bundle:1.0.57` to the Maven publish registry, then verify both Maven registry roles.
2. Publish the 28-package npm topology in machine-generated dependency order, ending at `@mango/cli@1.2.18`, then verify every package from the npm consume registry.
3. Verify one clean mixed consumer, create the immutable tag `v2026.10.08-maven-1.0.57-admin-layout-data-table-release`, and create the GitHub Release only after registry and consumer verification.

### Business Impact

- Generated frontend consumers receive the unified management layout, department navigation and MangoDataTable switch-column capability.
- System consumers receive future-date log query support.
- PMO-managed repositories receive the understanding-first governance, decision-review validation and large-diff checker updates.
- Java consumers receive the completed Java 21 module-refactor verification baseline with Maven 1.0.57.
- Existing FAQ URLs remain valid, and no application deployment, production traffic change or destructive database migration is included.

### Upgrade Estimate

- Audience: generated Mango applications, direct frontend package consumers, Maven platform consumers and PMO-managed business repositories.
- Engineering Effort: 30 to 60 minutes for standard generated consumers; 1 to 2 hours for custom Admin Shell, DataTable or PMO integrations.
- Execution Window: 45 to 120 minutes including dependency updates, clean Maven/npm resolution, PMO checks and registry propagation.
- Service Downtime: no framework-mandated downtime; consumers use their normal dependency rollout and restart window.
- Rollback Effort: 20 to 45 minutes to restore Maven/docs 1.0.56, CLI 1.2.17 and the previous immutable npm tuple.
- Assumptions: Java 21, Node 22.23.1, configured Nexus Maven/npm roles, clean consumer installs and representative login/table/log-query fixtures.

### Upgrade Notes

1. Upgrade Maven/docs to 1.0.57 and install the complete npm tuple listed above, ending at @mango/cli@1.2.18.
2. Upgrade @mango/pmo@1.4.6 and @mango/cli@1.2.18 together in PMO-managed repositories; synchronize the Business Starter baseline.
3. Verify management navigation, institution-selected login, MangoDataTable switch columns and future-date system log queries from a clean published-package consumer.
4. Run the current PMO reading-entry, decision-review, capability-document and large-diff checks; do not mix workspace links with published dependencies.
5. Do not publish application fat JARs or overwrite any immutable coordinate.

### Verification

- Run `mango release registry doctor` for npm publish/consume and Maven publish/consume roles.
- Run catalog, release impact, package exports, admin-style, module-style, PMO projection, CLI version, generated backend, release-plan, release-notes and local release checks before prepare.
- Prepare one sealed candidate from the final clean source tree and verify the recorded npm and Maven checksums.
- After publication, re-resolve all 192 Maven coordinates and 28 npm packages from both publish and consume registries, then run one pure consume-registry mixed consumer.
- Verify Admin Shell institution selection, MangoDataTable switch-column value and event behavior, future-date log filters, PMO decision-review validation and legacy FAQ URLs.

### Rollback

- Restore consumers to Maven/docs 1.0.56, @mango/cli@1.2.17 and the previous immutable npm tuple through their normal application release process; never republish or overwrite coordinates.
- Revert PMO-managed repositories to the prior @mango/pmo and CLI pair if governance checks expose an integration issue.
- No database rollback or production traffic rollback is required because this batch contains no destructive migration or deployment action.

### Audit History

- PRs #997, #998 and #999 are the prior 1.0.56 release preparation, capability documentation and closeout records; they are retained here as audit history and are not release-bearing changes in this batch.


## v2026.09.30-maven-1.0.56-resource-admin-release - Maven 1.0.56 - npm @mango/common@2.1.1 @mango/admin-extension@1.0.8 @mango/ai@1.1.6 @mango/auth@1.0.36 @mango/file@1.1.1 @mango/detail@1.1.1 @mango/grid-layout@1.0.25 @mango/grid-widgets@1.0.31 @mango/home@1.0.24 @mango/pmo@1.4.5 @mango/rbac@1.0.37 @mango/site-shell@1.0.21 @mango/system@1.0.45 @mango/admin-pages@1.0.46 @mango/calendar@1.0.47 @mango/cms@1.0.36 @mango/job@1.0.40 @mango/link@1.0.33 @mango/notice@1.0.52 @mango/numgen@1.0.48 @mango/payment@1.0.39 @mango/template@1.0.48 @mango/workflow@1.0.56 @mango/admin-shell@1.0.77 @mango/workflow-business-example@1.0.55 @mango/admin@1.1.13 @mango/cli@1.2.17 - 2026-09-30

Status: `PUBLISHED_AND_VERIFIED`. Canonical manifest SHA-256 `0cb3cb4c2e7d3b63dfd9586e30741ff4094d1e9b5a1ec06d11673c8c27396bc6` for release plan `25500a7e5a58408cb0d282d04a03554abf0933baf7a444dfeaf1dfa90853b6e8` and prepared candidate `31acca76cf17560b2883b56e983cd1fe0e0de95b5f11207c3664c19eb0247e5c` is `COMPLETED`: all 192 Maven/docs coordinates at `1.0.56` and all 27 npm packages through `@mango/cli@1.2.17` match the sealed candidate in both publish and consume registries, the pure consume-registry consumer passed, and Tag plus GitHub Release are `CREATED_AND_VERIFIED`.

### Pull Requests

- [PR #982](https://github.com/HardyDou/mango/pull/982) Added the completed capability documentation contract and public component guidance. Packages: @mango/common@2.1.1, @mango/detail@1.1.1, @mango/file@1.1.1 and generated npm dependents through @mango/cli@1.2.17. Business Adaptation: upgrade the complete npm tuple and use the published capability and component contracts.
- [PR #987](https://github.com/HardyDou/mango/pull/987) Changed the VS Code public-folder alias inventory. Packages: none; repository editor configuration only. Business Adaptation: none; no generated application or runtime asset behavior changes.
- [PR #988](https://github.com/HardyDou/mango/pull/988) Added Java R.unwrap and retired the SVC-002 architecture rule while retaining SVC-001. Packages: Mango Maven/docs 1.0.56 and @mango/pmo@1.4.5. Business Adaptation: use R.unwrap for Java API response unwrapping and consume the updated backend rules.
- [PR #990](https://github.com/HardyDou/mango/pull/990) Fixed authenticated blob preview and the protected preview-link contract. Packages: Mango Maven/docs 1.0.56, @mango/file@1.1.1 and generated npm dependents through @mango/cli@1.2.17. Business Adaptation: verify private preview and download flows through the permission-aware file API.
- [PR #991](https://github.com/HardyDou/mango/pull/991) Fixed bootstrap and runtime declaration deduplication by execution phase. Packages: Mango Maven/docs 1.0.56 and generated npm dependents through @mango/cli@1.2.17. Business Adaptation: upgrade the platform tuple and verify clean bootstrap plus idempotent declaration reconciliation.
- [PR #992](https://github.com/HardyDou/mango/pull/992) Fixed reconciliation of system declarations with managed resources. Packages: Mango Maven/docs 1.0.56 and generated npm dependents through @mango/cli@1.2.17. Business Adaptation: verify managed-resource precedence, sync mode ownership and stable identifiers on a clean database.
- [PR #993](https://github.com/HardyDou/mango/pull/993) Changed and documented idempotent migration, fingerprint and administrative Resource Registry rules. Packages: Mango Maven/docs 1.0.56 and @mango/pmo@1.4.5 with generated npm dependents through @mango/cli@1.2.17. Business Adaptation: apply the documented resource ownership, tombstone and fingerprint guidance.
- [PR #994](https://github.com/HardyDou/mango/pull/994) Added standalone public API documentation for table and layout components. Packages: @mango/common@2.1.1, @mango/detail@1.1.1, @mango/file@1.1.1 and generated npm dependents through @mango/cli@1.2.17. Business Adaptation: install the published packages and validate documented exports and styles.
- [PR #996](https://github.com/HardyDou/mango/pull/996) Added privileged Resource Registry create and syncMode management APIs plus authorization declarations. Packages: Mango Maven/docs 1.0.56, @mango/pmo@1.4.5 and generated npm dependents through @mango/cli@1.2.17. Business Adaptation: grant the new permissions deliberately, then verify create, query, syncMode transition, tombstone deletion and no system-declaration overwrite.
- [PR #995](https://github.com/HardyDou/mango/pull/995) Fixed notification detail title/type rendering. Packages: @mango/notice@1.0.52 and generated npm dependents through @mango/cli@1.2.17. Business Adaptation: upgrade the complete tuple and verify notification detail titles and types independently.
- [PR #998](https://github.com/HardyDou/mango/pull/998) Changed the public `R.unwrap` capability documentation for upstream failure messages and empty-data fallback behavior. Packages: Mango Maven/docs 1.0.56. Business Adaptation: review the published API-unwrapping contract and adopt the documented failure and empty-data semantics.

### Fixed

- Preserve authenticated file preview access and correct preview-link assembly for private resources.
- Keep Resource Registry synchronization idempotent across execution phases and managed/system ownership boundaries.
- Add Resource Registry administrative create and syncMode transitions without damaging manifest fingerprint, moduleHash, sourceHash, generation or fencingToken invariants.
- Correct notification detail title and type rendering.
- Clarify `R.unwrap` failure-message precedence and empty-data fallback semantics in the published capability documentation.

### Added

- Add the Resource Registry `POST /resource/registries` and `PUT /resource/registries/sync-mode` management contracts with `system:resource:registry:add` and `system:resource:registry:edit` authorization.
- Add the standalone component and capability documentation updates required by the current public npm tuple.

### Changed

- Advance the non-application Mango Maven reactor and `io.mango:mango-docs-bundle` from 1.0.55 to 1.0.56 across 192 coordinates.
- Publish the machine-generated npm dependency closure in topology order from @mango/common@2.1.1 through @mango/cli@1.2.17, including @mango/pmo@1.4.5 and @mango/notice@1.0.52.
- Keep Maven, npm, CLI, PMO, template and generated Business Starter projections on one release plan and immutable source tree.

### Versions

- Mango Maven non-application reactor and `io.mango:mango-docs-bundle`: 1.0.55 -> 1.0.56 across 192 coordinates.
- npm closure: @mango/common@2.1.1, @mango/admin-extension@1.0.8, @mango/ai@1.1.6, @mango/auth@1.0.36, @mango/file@1.1.1, @mango/detail@1.1.1, @mango/grid-layout@1.0.25, @mango/grid-widgets@1.0.31, @mango/home@1.0.24, @mango/pmo@1.4.5, @mango/rbac@1.0.37, @mango/site-shell@1.0.21, @mango/system@1.0.45, @mango/admin-pages@1.0.46, @mango/calendar@1.0.47, @mango/cms@1.0.36, @mango/job@1.0.40, @mango/link@1.0.33, @mango/notice@1.0.52, @mango/numgen@1.0.48, @mango/payment@1.0.39, @mango/template@1.0.48, @mango/workflow@1.0.56, @mango/admin-shell@1.0.77, @mango/workflow-business-example@1.0.55, @mango/admin@1.1.13 and @mango/cli@1.2.17.

### Published Packages

1. Publish the sealed 192-coordinate non-application Maven reactor and `io.mango:mango-docs-bundle:1.0.56` to Maven publish, then verify Maven publish and consume registries.
2. Publish the 27-package npm topology in machine-generated dependency order, ending at `@mango/cli@1.2.17`, then verify every package from the npm consume registry.
3. Verify a clean mixed consumer, create the immutable tag `v2026.09.30-maven-1.0.56-resource-admin-release`, and create the GitHub Release only after registry and consumer verification.

### Business Impact

- Backend consumers receive Resource Registry administrative create and syncMode ownership controls, with new permission declarations and tombstone semantics.
- Resource declarations remain safe for existing installations: managed `MANUAL`, `INIT_ONLY` and `LOCKED` records take precedence, and stable synchronization fingerprints and fencing values remain intact.
- File consumers receive the authenticated private preview fix; notification consumers receive independent title/type rendering.
- Generated frontend consumers receive the complete npm dependency closure, public component documentation, current PMO 1.4.5 projection and CLI 1.2.17.
- No application deployment, production traffic change, business-source modification or destructive database migration is included.

### Upgrade Estimate

- Audience: Mango backend/resource consumers, generated frontend applications, file-preview consumers, notification consumers and PMO-managed business repositories.
- Engineering Effort: 45 to 90 minutes for standard generated consumers; 2 to 4 hours for custom Resource Registry or private file-preview integrations.
- Execution Window: 60 to 150 minutes including dependency upgrade, clean Maven/npm resolution, permission review, database smoke verification and registry propagation.
- Service Downtime: no framework-mandated downtime; use the consumer's normal deployment window for dependency and permission rollout.
- Rollback Effort: 30 to 60 minutes to restore Maven/docs 1.0.55, CLI 1.2.16 and the previous immutable npm tuple; do not overwrite published coordinates.
- Assumptions: Java 21, Node 22.23.1, configured Nexus Maven/npm roles, administrator permission fixtures, MySQL for live validation and representative private files for preview consumers.

### Upgrade Notes

1. Upgrade Maven/docs to 1.0.56 and the complete npm tuple through @mango/cli@1.2.17; keep all generated dependencies on the plan versions listed above.
2. Review and grant `system:resource:registry:add` and `system:resource:registry:edit` only to intended administrators.
3. Verify Resource Registry create, query, syncMode transition, tombstone deletion, system-declaration precedence and stable fingerprint/generation/fencing behavior on a clean or upgraded database.
4. Verify private file preview through the authenticated preview contract and verify notification detail title/type rendering.
5. For PMO-managed repositories, upgrade @mango/pmo@1.4.5 and @mango/cli@1.2.17 together; run generated-project and PMO contract checks from the consume registry.

### Verification

- `mango release registry doctor` passed for npm publish/consume and Maven publish/consume roles.
- Maven Resource module verify passed with 80 tests, including 51 Resource Registry integration tests; the real Spring Boot/MySQL/administrator permission-chain evidence is recorded in `.runtime/resource-admin-live/report.txt`.
- Run catalog, release impact, package exports, PMO projection, CLI version, generated backend, release-plan, release-notes and local release checks before prepare.
- Prepare one sealed mixed candidate from source commit `41b811b9553c105f74df2e87ef413e4fa13d6253` and verify it with the configured npm consume registry plus the aggregate Maven consumer.
- After publication, re-resolve all 192 Maven coordinates and 27 npm packages from publish and consume registries by the sealed checksums, then run one clean consume-registry consumer.

### Rollback

- Restore consumers to Maven/docs 1.0.55, @mango/cli@1.2.16 and the previous immutable npm tuple through their normal application release process; never republish or overwrite immutable coordinates.
- Resource Registry records and tombstones are not rewritten by this release; any consumer database rollback must use the reviewed database procedure and preserve existing resource IDs and audit history.
- Keep additive file-preview and existing Resource Registry data intact unless a separately approved migration rollback is prepared.

### Audit History

- PRs #980 and #981 are prior 1.0.55 release preparation and closeout records and are excluded from the release-bearing PR list.

## v2026.09.23-common-detail-file-release - 2026-09-23

Status: `PUBLISHED_AND_VERIFIED`. Canonical manifest SHA-256 `d29b1399226e3e798d937b867f459b44f78a6fe0f7a514967ba3e92e7bf366d8` for release plan `937d808f20ad1d805a65612e23b63daebcffd111beaf95268fe3f221bf82ce1a` and prepared candidate `d005f2cefc5494c83802e3e4f33c4778020840eed1101eb1ef86dd2e821c9d67` is `COMPLETED`: all 192 Maven/docs coordinates at `1.0.55` and all 26 npm packages through `@mango/cli@1.2.16` match the sealed candidate in both publish and consume registries, the pure consume-registry consumer passed, and Tag plus GitHub Release are `CREATED_AND_VERIFIED`.

### Pull Requests

- [PR #966](https://github.com/HardyDou/mango/pull/966) Added MangoDataTable, MangoTableCell, MangoStatusText and the updated Pagination contract. Packages: @mango/common@2.1.0, @mango/admin@1.1.12 and generated npm dependents through @mango/cli@1.2.16. Business Adaptation: upgrade the complete npm tuple and verify table, cell, status and pagination interactions.
- [PR #973](https://github.com/HardyDou/mango/pull/973) Added the collapsible detail component suite and related common/file public components. Packages: @mango/detail@1.1.0, @mango/common@2.1.0, @mango/file@1.1.0 and generated npm dependents through @mango/cli@1.2.16. Business Adaptation: install the detail package with its documented style entry and verify detail, rich-text, drawer and file-preview states.
- [PR #974](https://github.com/HardyDou/mango/pull/974) Fixed Issue #972 office preview conversion coordination, task leasing and protected preview access. Packages: Mango Maven/docs 1.0.55, @mango/file@1.1.0 and generated npm dependents through @mango/cli@1.2.16. Business Adaptation: run the file preview migration, verify async task polling and retry behavior, and keep preview access behind the documented permission path.
- [PR #975](https://github.com/HardyDou/mango/pull/975) Added MangoAttachmentUploadGrid for categorized click/drag uploads, validation, preview, replace and deletion. Packages: @mango/file@1.1.0 and generated npm dependents through @mango/cli@1.2.16. Business Adaptation: use the public component API and validate file rules, progress, preview and required-state behavior.
- [PR #978](https://github.com/HardyDou/mango/pull/978) Fixed asynchronous file-preview task coordination and completion handling. Packages: Mango Maven/docs 1.0.55, @mango/file@1.1.0 and generated npm dependents through @mango/cli@1.2.16. Business Adaptation: verify concurrent preview requests, lease ownership, failure reporting and final download URLs from a clean consumer.

### Fixed

- Coordinate office preview conversion through durable task records and bounded local or Redis leases, with explicit failure and retry states.
- Preserve protected file-preview access and correct preview task completion while preventing direct-service fallback paths.
- Add the file settings preview size migration with a default 200 MiB limit and expose the value through the real settings API.

### Added

- Add @mango/detail with MangoCollapseDetailPage and MangoRichTextPreview.
- Add common detail building blocks: MangoDataTable, MangoTableCell, MangoStatusText, MangoDescriptionList, MangoDetailSummary, MangoPageBackBar and MangoSideDrawerShell.
- Add MangoFileList, MangoFilePreviewDialog and MangoAttachmentUploadGrid with documented props, events, slots and validation behavior.

### Changed

- Advance the non-application Maven reactor and io.mango:mango-docs-bundle from 1.0.54 to 1.0.55.
- Publish the machine-generated npm dependency closure from @mango/common@2.1.0 through @mango/cli@1.2.16 in topology order.
- Keep @mango/pmo@1.4.4 unchanged while the CLI locks the complete frontend tuple and Mango Maven 1.0.55.

### Versions

- Mango Maven non-application reactor and io.mango:mango-docs-bundle: 1.0.54 to 1.0.55 across 192 coordinates.
- npm closure: @mango/common@2.1.0, @mango/admin-extension@1.0.7, @mango/ai@1.1.5, @mango/auth@1.0.35, @mango/file@1.1.0, @mango/detail@1.1.0, @mango/grid-layout@1.0.24, @mango/grid-widgets@1.0.30, @mango/home@1.0.23, @mango/rbac@1.0.36, @mango/site-shell@1.0.20, @mango/system@1.0.44, @mango/admin-pages@1.0.45, @mango/calendar@1.0.46, @mango/cms@1.0.35, @mango/job@1.0.39, @mango/link@1.0.32, @mango/notice@1.0.51, @mango/numgen@1.0.47, @mango/payment@1.0.38, @mango/template@1.0.47, @mango/workflow@1.0.55, @mango/admin-shell@1.0.76, @mango/workflow-business-example@1.0.54, @mango/admin@1.1.12 and @mango/cli@1.2.16. @mango/pmo@1.4.4 remains unchanged.

### Published Packages

1. Publish the sealed 192-coordinate non-application Maven reactor plus io.mango:mango-docs-bundle:1.0.55, then verify both Maven registry roles.
2. Publish the 26-package npm topology in dependency order, ending at @mango/cli@1.2.16, then verify every package from the npm consume registry.
3. Create the immutable tag v2026.09.23-common-detail-file-release and GitHub Release only after sealed-candidate and pure consume-registry verification.

### Business Impact

- Generated Mango consumers receive the new detail, data-table and categorized file-upload capabilities through the complete published npm tuple.
- File consumers must run the file module migration, which adds file_settings.preview_max_size with a 200 MiB default; existing files and runtime IDs are preserved.
- Office preview requests become asynchronous and lease-coordinated across instances; callers must use the documented task status and preview endpoints and handle explicit failure states.
- No production traffic rollout, application deployment, historical file rewrite or Business source change is included.

### Upgrade Estimate

- Audience: generated Mango applications, direct frontend component consumers, and services using File Preview or File settings.
- Engineering Effort: 45 to 90 minutes for standard generated consumers; 2 to 4 hours for customized file-preview integrations or multi-instance deployments.
- Execution Window: 60 to 150 minutes including dependency update, migration, clean build, preview verification and registry propagation.
- Service Downtime: no framework-mandated downtime; apply the migration in the consumer's normal deployment window.
- Rollback Effort: 30 to 60 minutes to restore Maven 1.0.54, CLI 1.2.15 and the previous immutable npm tuple; retain the additive preview_max_size column unless a separately reviewed database rollback is required.
- Assumptions: Java 21, Node 22.23.1, configured Maven/npm registries, Redis when using distributed leases, and representative office files.

### Upgrade Notes

1. Upgrade the complete tuple to Maven/docs 1.0.55, @mango/cli@1.2.16 and every npm coordinate listed above; retain @mango/pmo@1.4.4.
2. Run the file module migration and confirm file_settings.preview_max_size is 209715200 unless an explicit operational value is configured.
3. Update file-preview consumers to submit or poll the asynchronous task contract, handle failed and expired tasks, and preserve permission checks on preview and download endpoints.
4. Install @mango/detail, @mango/common and @mango/file from the consume registry without workspace links; clear Vite/browser caches and verify detail, table, upload and preview states.

### Verification

- Run catalog, release-impact, package export, admin-style, module-style, frontend unit/typecheck/build, backend module tests and the generated backend gate with Node 22.23.1.
- Run release-plan, release-notes, PMO baseline, CLI release-version and local release checks; seal one mixed candidate from the exact source tree.
- Verify all 192 Maven coordinates and 26 npm packages by checksum in publish and consume registries, then run one pure consume-registry consumer covering detail components, upload validation, async preview polling and the migration-applied file settings API.

### Rollback

- Restore consumers to Maven/docs 1.0.54, @mango/cli@1.2.15 and the previous immutable npm tuple through their normal application release process; never overwrite published coordinates.
- Keep the additive preview_max_size migration in place unless a separately approved database rollback is prepared; existing file metadata and runtime IDs require no rewrite.

### Audit History

- PRs #969 and #970 are prior 1.0.54 release and closeout history and are not release-bearing changes in this batch.

## v2026.09.17-maven-1.0.54-common-identity-release - 2026-09-17

Status: `PUBLISHED_AND_VERIFIED`. Canonical manifest SHA-256 `346868b6db938d1ccd42e58debef4dee9dc6dbf502cb299e78c014983f9e4f08` for release plan `e3bd62fb8b47c0be39656c232412d0b1f112d3c3067ae7c2509e63b2dd34e473` and prepared candidate `b4a55a66264cf4cc20006565c4da373e212a218db001dcf466d29744125c0dc7` is `COMPLETED`: all 192 Maven/docs coordinates at `1.0.54` and all 25 npm packages from `@mango/common@2.0.4` through `@mango/cli@1.2.15` match the sealed candidate in both publish and consume registries, the pure consume-registry consumer passed, and Tag plus GitHub Release are `CREATED_AND_VERIFIED`.

### Pull Requests

- [PR #965](https://github.com/HardyDou/mango/pull/965) Fixed `MangoDialog` content-padding drag feedback so only actual drag hot zones show the move cursor. Packages: `@mango/common@2.0.4` and generated npm dependents through `@mango/cli@1.2.15`. Business Adaptation: upgrade the complete npm tuple and verify dialog padding, child controls, and scroll behavior.
- [PR #967](https://github.com/HardyDou/mango/pull/967) Fixed `ORG_MEMBER_BINDING` portable Resource IDs so clean databases receive deterministic relationship IDs while existing relationships retain their runtime IDs. Packages: Mango Maven/docs `1.0.54` and generated lock `@mango/cli@1.2.15`. Business Adaptation: upgrade Maven and CLI together, then verify clean-database Resource generation and existing relationship preservation.
- [PR #968](https://github.com/HardyDou/mango/pull/968) Changed the CLI workspace lifecycle integration test to remain isolated from pre-existing local workspace slots. Packages: no additional runtime package; `@mango/cli@1.2.15` already belongs to the generated release closure. Business Adaptation: none; runtime workspace allocation behavior is unchanged.

### Fixed

- Show the move cursor only on effective `MangoDialog` padding drag zones; nested content, slot controls, and scrollbars keep their original cursor and interaction behavior.
- Use an explicit positive `targetId`, or a stable tenant/member/organization-derived ID, when creating an `ORG_MEMBER_BINDING`; preserve the database ID of an already existing relationship and fail closed on ID collisions.

### Changed

- Advance the complete non-application Maven/docs batch from `1.0.53` to `1.0.54` for the Identity Resource runtime correction.
- Publish the machine-generated npm dependency closure from `@mango/common@2.0.4` through `@mango/cli@1.2.15`.
- Validate CLI workspace lifecycle behavior against the slot actually allocated by an isolated registry instead of assuming slot 1 is free.

### Versions

- Mango Maven non-application reactor and `io.mango:mango-docs-bundle`: `1.0.53` to `1.0.54`.
- npm closure: `@mango/common@2.0.4`, `@mango/admin-extension@1.0.6`, `@mango/ai@1.1.4`, `@mango/auth@1.0.34`, `@mango/file@1.0.40`, `@mango/grid-layout@1.0.23`, `@mango/grid-widgets@1.0.29`, `@mango/home@1.0.22`, `@mango/rbac@1.0.35`, `@mango/site-shell@1.0.19`, `@mango/system@1.0.43`, `@mango/admin-pages@1.0.44`, `@mango/calendar@1.0.45`, `@mango/cms@1.0.34`, `@mango/job@1.0.38`, `@mango/link@1.0.31`, `@mango/notice@1.0.50`, `@mango/numgen@1.0.46`, `@mango/payment@1.0.37`, `@mango/template@1.0.46`, `@mango/workflow@1.0.54`, `@mango/admin-shell@1.0.75`, `@mango/workflow-business-example@1.0.53`, `@mango/admin@1.1.11`, and `@mango/cli@1.2.15`; `@mango/pmo@1.4.4` remains unchanged.

### Published Packages

1. Publish the sealed non-application Maven reactor plus `io.mango:mango-docs-bundle:1.0.54`, then verify both Maven registry roles.
2. Publish the generated npm topology in dependency order, ending at `@mango/cli@1.2.15`, then verify every package from npm group.
3. Create the immutable Tag and GitHub Release only after sealed-candidate and pure consume-registry verification.

### Business Impact

- New clean-database `ORG_MEMBER_BINDING` Resource initialization is deterministic across builds; existing runtime organization-member relationship IDs are not rewritten.
- Generated Mango Admin consumers receive accurate `MangoDialog` drag cursor feedback without changing child-control or scrolling semantics.
- No schema migration, historical data rewrite, production operation, Business source change, or business application deployment is included.

### Upgrade Estimate

- Audience: generated Mango applications, direct Identity Resource consumers, and direct Mango frontend package consumers.
- Engineering Effort: 30 to 60 minutes for standard generated consumers; 1 to 2 hours for customized Resource declarations or frontend integrations.
- Execution Window: 45 to 120 minutes including dependency update, clean build, Resource verification, and registry propagation.
- Service Downtime: no framework-mandated downtime; consumers use their normal deployment and restart window.
- Rollback Effort: 20 to 45 minutes to restore Maven `1.0.53`, CLI `1.2.14`, and the previous immutable npm tuple.
- Assumptions: Java 21, Node `22.23.1`, configured Maven/npm registries, stable tenant/member/organization declarations, and a clean consumer install.

### Upgrade Notes

1. Upgrade the complete tuple to Maven/docs `1.0.54`, the npm versions above, and `@mango/cli@1.2.15`; retain `@mango/pmo@1.4.4`.
2. For portable `ORG_MEMBER_BINDING` declarations, provide a stable positive `targetId` when an externally assigned relationship ID is required; otherwise Mango derives one from tenant, member, and organization identity.
3. Existing organization-member relationships retain their current database IDs. Do not rewrite historical IDs or restore initialization data over runtime changes.
4. Install frontend packages from the consume registry without workspace links, clear Vite/browser caches, and verify dialog padding cursor, child controls, and scrolling.

### Verification

- Run the Identity starter integration/contract tests, module verify, Common component tests, isolated CLI workspace lifecycle test, workspace typecheck/build, catalog/impact/style/export checks, release-plan/notes checks, and repository local release checks.
- Seal one mixed candidate, verify all Maven/docs and npm coordinates against both registry roles, and run a pure consume-registry consumer with the exact released tuple.
- Verify two clean Identity databases produce the same `ORG_MEMBER_BINDING` target ID, existing relationships retain their database ID, and dialog cursor feedback is limited to effective drag padding.

### Rollback

- Restore consumers to Maven `1.0.53`, CLI `1.2.14`, and the previous immutable npm tuple through their normal application release process; do not overwrite any published coordinate.
- No database rollback is required because this batch adds no schema migration and does not rewrite existing relationship IDs.

## v2026.09.16-npm-admin-shell-typecheck-release - 2026-09-16

Status: `PUBLISHED_AND_VERIFIED`. Canonical manifest SHA-256 `96d04bf40e91123d042fa6175f46e0245d90d763116ada8d99d8e6871c95832c` for release plan `cae12c2da56bfea25d1967f9272c5e9d2a47f4f61452afd397ba57141a3f8cae` and prepared candidate `354c469783df795f1a9331d54cd49cecefee3233b014ba35beff8e3033952dee` is `COMPLETED`: all 25 npm packages from `@mango/common@2.0.3` through `@mango/cli@1.2.14` match the sealed candidate in both publish and consume registries, the pure consume-registry consumer passed, and Tag plus GitHub Release are `CREATED_AND_VERIFIED`. Maven/docs remain at the successful `1.0.53` baseline.

### Pull Requests

- [PR #961](https://github.com/HardyDou/mango/pull/961) Fixed `MangoDialog` dragging from content padding while preserving child and scroll interactions. Packages: `@mango/common@2.0.3` and generated npm dependents through `@mango/cli@1.2.14`. Business Adaptation: upgrade the complete tuple and verify dialog drag behavior.
- [PR #962](https://github.com/HardyDou/mango/pull/962) Fixed Admin Shell runtime and route type contracts that blocked the governed typecheck. Packages: `@mango/admin-shell@1.0.74` and generated npm dependents through `@mango/cli@1.2.14`. Business Adaptation: upgrade the complete tuple and verify a clean published-package consumer build.
- [PR #963](https://github.com/HardyDou/mango/pull/963) Prepared and authorized the sealed npm-only release candidate without changing runtime behavior.

### Fixed

- Allow `MangoDialog` with `draggable` enabled to start dragging from blank content padding without changing nested controls or scroll behavior.
- Align Admin Shell route, runtime request, KeepAlive, persisted-store, and local runtime typings with the current package contracts.

### Changed

- Publish the machine-generated 25-package npm closure from `@mango/common@2.0.3` through `@mango/cli@1.2.14`.
- Keep Mango Maven/docs at `1.0.53`; this is an npm-only release.

### Versions

- Maven/docs: unchanged at `1.0.53`.
- npm closure: `@mango/common@2.0.3`, `@mango/admin-extension@1.0.5`, `@mango/ai@1.1.3`, `@mango/auth@1.0.33`, `@mango/file@1.0.39`, `@mango/grid-layout@1.0.22`, `@mango/grid-widgets@1.0.28`, `@mango/home@1.0.21`, `@mango/rbac@1.0.34`, `@mango/site-shell@1.0.18`, `@mango/system@1.0.42`, `@mango/admin-pages@1.0.43`, `@mango/calendar@1.0.44`, `@mango/cms@1.0.33`, `@mango/job@1.0.37`, `@mango/link@1.0.30`, `@mango/notice@1.0.49`, `@mango/numgen@1.0.45`, `@mango/payment@1.0.36`, `@mango/template@1.0.45`, `@mango/workflow@1.0.53`, `@mango/admin-shell@1.0.74`, `@mango/workflow-business-example@1.0.52`, `@mango/admin@1.1.10`, and `@mango/cli@1.2.14`.

### Published Packages

1. Publish the machine-generated 25-package npm topology in order to npm hosted, then verify every package from npm group.
2. Maven/docs remain deliberately unpublished because `1.0.53` is already the successful baseline.
3. Create the immutable tag and GitHub Release only after sealed-candidate and pure-consumer verification.

### Business Impact

- Generated Mango Admin consumers receive the dialog drag behavior and corrected Admin Shell type contracts.
- No Maven coordinate, database migration, production data rewrite, or Business source change is included.
- Consumers must install the complete published npm tuple; workspace links and mixed cached package versions are unsupported.

### Upgrade Estimate

- Audience: generated Mango Admin applications and direct Mango frontend package consumers.
- Engineering Effort: 15 to 30 minutes for dependency update and clean frontend build.
- Execution Window: 30 to 60 minutes including registry propagation and pure-consumer verification.
- Service Downtime: no framework-mandated downtime; consumers use their normal deployment window.
- Rollback Effort: 15 to 30 minutes to restore the previous immutable npm tuple.
- Assumptions: Node `22.23.1`, configured npm hosted/group registries, and a clean consumer install with Vite/browser caches cleared.

### Upgrade Notes

1. Upgrade the complete npm tuple to the versions above, ending at `@mango/cli@1.2.14`; retain Maven/docs `1.0.53`.
2. Do not mix workspace dependencies with published packages. Clear consumer Vite and browser caches before validating the new tuple.
3. Verify `MangoDialog` padding drag, nested controls, and scrolling, then run a clean generated Admin consumer build.

### Verification

- Run catalog, package export, style, typecheck, release-plan, release-notes, and local release checks with Node `22.23.1`.
- Seal one candidate, verify npm hosted and group metadata/tarballs against recorded hashes, and run a pure consume-registry consumer using the exact 25-package tuple.
- Confirm the published Admin Shell JS and CSS are from `@mango/admin-shell@1.0.74` and the consumer main container has non-zero dimensions.

### Rollback

- Restore consumers to the previous immutable npm tuple through the normal application release process; do not overwrite published coordinates.
- Maven/docs remain at `1.0.53`; no Maven rollback is required for this npm-only batch.

## v2026.09.13-maven-1.0.53-issue-952-943-release - 2026-09-13

Status: `PUBLISHED_AND_VERIFIED`. Canonical manifest SHA-256 `b7f04570d7cc526e8578eaff4b495c035918762f515dda78e951c866d1b19c6f` for release plan `4565fef3babc0d022eb2cf034059d342bda1d1a0e227b684c40c64024900aa91` and prepared candidate `9d6139f7b64ff8ddfd078942c4cadc96145b74b1f5fc9219a47c4ce9357e22b5` is `COMPLETED`: all 192 Maven/docs coordinates at `1.0.53` and all 16 npm packages ending at `@mango/cli@1.2.13` match the sealed candidate in both publish and consume registries, the pure consume-registry consumer passed, and Tag plus GitHub Release are `CREATED_AND_VERIFIED`.

### Pull Requests

- [PR #952](https://github.com/HardyDou/mango/pull/952) Fixed notice business configuration pagination. Packages: `@mango/notice@1.0.48` and generated npm dependents through `@mango/cli@1.2.13`. Business Adaptation: verify paginated notice records.
- [PR #954](https://github.com/HardyDou/mango/pull/954) Fixed administrator root-organization initialization and organization reference provisioning. Packages: Maven/docs `1.0.53`, `@mango/rbac@1.0.33`, and generated npm dependents through `@mango/cli@1.2.13`. Business Adaptation: verify tenant-scoped root organization access.
- [PR #955](https://github.com/HardyDou/mango/pull/955) Prepared the Mango 1.0.53 release projection.
- [PR #956](https://github.com/HardyDou/mango/pull/956), [PR #957](https://github.com/HardyDou/mango/pull/957), and [PR #958](https://github.com/HardyDou/mango/pull/958) completed release ancestry and closeout bookkeeping without runtime behavior changes.

### Fixed

- Restore complete pagination controls and query parameters for notice business configuration records.
- Initialize a usable administrator root organization for new tenants while preserving tenant isolation.

### Changed

- Advance the machine-generated Maven/docs batch to `1.0.53` and the npm closure to the plan versions; `@mango/pmo@1.4.4` remains unchanged.
- Preserve the sealed release-plan source ancestry through the final merge commit; no package or runtime behavior changes are introduced by this handoff.

### Versions

- Maven/docs: `1.0.52` to `1.0.53` (192 coordinates). npm package versions: `@mango/rbac@1.0.33`, `@mango/system@1.0.41`, `@mango/admin-pages@1.0.42`, `@mango/calendar@1.0.43`, `@mango/cms@1.0.32`, `@mango/job@1.0.36`, `@mango/link@1.0.29`, `@mango/notice@1.0.48`, `@mango/numgen@1.0.44`, `@mango/payment@1.0.35`, `@mango/template@1.0.44`, `@mango/workflow@1.0.52`, `@mango/admin-shell@1.0.73`, `@mango/workflow-business-example@1.0.51`, `@mango/admin@1.1.9`, and `@mango/cli@1.2.13`; `@mango/pmo@1.4.4` remains unchanged.

### Published Packages

- The sealed 192-coordinate Maven/docs `1.0.53` batch and 16-package npm topology were published and matched in both registries; the pure consume-registry consumer passed.

### Business Impact

- Notice administrators can browse all business configuration records without truncation. New tenants receive a valid administrator root organization; existing tenant data is not rewritten.

### Upgrade Estimate

- Audience: generated Mango applications and direct Notice, RBAC, Identity, Organization, and CLI consumers.
- Engineering Effort: 30 to 60 minutes for generated consumers; 1 to 3 hours for customized integrations.
- Execution Window: 45 to 120 minutes including dependency upgrade and tenant/notice smoke verification.
- Service Downtime: no framework-mandated downtime.
- Rollback Effort: 20 to 45 minutes to restore Maven `1.0.52`, CLI `1.2.12`, and the previous npm tuple.
- Assumptions: Java 21, Node `22.23.1`, configured registries, and representative tenant and notice data.

### Upgrade Notes

1. Upgrade the complete tuple to Maven `1.0.53`, CLI `1.2.13`, and the npm versions above; retain PMO `1.4.4`.
2. Verify tenant administrator root organization creation and notice pagination.

### Verification

- Release plan/notes, catalog/style/workspace checks, sealed prepare, dual-registry publication and back-checks, pure consume-registry consumer, immutable Tag, and GitHub Release verification all passed. Canonical manifest: `.runtime/mango-release/4565fef3babc0d022eb2cf034059d342bda1d1a0e227b684c40c64024900aa91/manifest.json`.

### Rollback

- Restore Maven `1.0.52`, CLI `1.2.12`, and the previous npm tuple through the immutable application release process; never overwrite immutable coordinates.

## v2026.09.09-maven-1.0.52-profile-password-admin-shell-release - 2026-09-09

Status: `PUBLISHED_AND_VERIFIED`. Canonical manifest SHA-256 `35ddc5885306dde8739efb38aca8a1bfd6a586d9d8dced7ef3b73b6ebba5e2fd` for release plan `1f248bc498bd40d54ed4fdd7579dadf497844fbb4595faf6189539022360e71d` and prepared candidate `18fb3cc604862eefbade4a692757a82cb57afef1e69caee975bc8993e498a505` is `COMPLETED`: all 192 Maven/docs coordinates at `1.0.52` and all 25 npm packages ending at `@mango/cli@1.2.12` match the sealed candidate in both publish and consume registries, the pure consume-registry consumer passed, and Tag plus GitHub Release are `CREATED_AND_VERIFIED`.

### Pull Requests

- [PR #948](https://github.com/HardyDou/mango/pull/948) Fixed Admin Shell tab-cache instance isolation and responsive route-state preservation. Packages: `@mango/common@2.0.2`, `@mango/admin-shell@1.0.72`, and generated npm dependents through `@mango/cli@1.2.12`. Business Adaptation: verify same-route tabs and responsive layout state.
- [PR #949](https://github.com/HardyDou/mango/pull/949) Fixed the profile password-change endpoint and identity service contract. Packages: Maven/docs `1.0.52`, `@mango/auth@1.0.32`, and generated npm dependents through `@mango/cli@1.2.12`. Business Adaptation: verify the authenticated password-change flow and identity security checks.

### Fixed

- Isolate Admin Shell tab-cache instances by complete route identity and preserve state across responsive layout changes.
- Restore the authenticated profile password-change endpoint and identity API contract.

### Changed

- Advance the machine-generated Maven/docs batch to `1.0.52` and the npm closure to the plan versions; `@mango/pmo@1.4.4` remains unchanged.

### Versions

- Maven/docs: `1.0.51` to `1.0.52` (192 coordinates). npm package versions: `@mango/common@2.0.2`, `@mango/admin-extension@1.0.4`, `@mango/ai@1.1.2`, `@mango/auth@1.0.32`, `@mango/file@1.0.38`, `@mango/grid-layout@1.0.21`, `@mango/grid-widgets@1.0.27`, `@mango/home@1.0.20`, `@mango/rbac@1.0.32`, `@mango/site-shell@1.0.17`, `@mango/system@1.0.40`, `@mango/admin-pages@1.0.41`, `@mango/calendar@1.0.42`, `@mango/cms@1.0.31`, `@mango/job@1.0.35`, `@mango/link@1.0.28`, `@mango/notice@1.0.47`, `@mango/numgen@1.0.43`, `@mango/payment@1.0.34`, `@mango/template@1.0.43`, `@mango/workflow@1.0.51`, `@mango/admin-shell@1.0.72`, `@mango/workflow-business-example@1.0.50`, `@mango/admin@1.1.8`, and `@mango/cli@1.2.12`; `@mango/pmo@1.4.4` remains unchanged.

### Published Packages

- The sealed 192-coordinate Maven/docs batch at `1.0.52` and 25-package npm topology ending at `@mango/cli@1.2.12` are published and match in both publish and consume registries. The pure consume-registry consumer, immutable Tag, and GitHub Release were verified from the sealed candidate.

### Business Impact

- Tab state remains isolated and password changes work through the restored identity endpoint; no production database or deployment change is included.

### Upgrade Estimate

- Audience: generated Mango applications and Admin Shell/Auth/Identity consumers.
- Engineering Effort: 30 to 60 minutes for generated consumers; 1 to 3 hours for customized integrations.
- Execution Window: 45 to 120 minutes including upgrade and smoke verification.
- Service Downtime: no framework-mandated downtime.
- Rollback Effort: 20 to 45 minutes to restore Maven `1.0.51`, CLI `1.2.11`, and the prior npm tuple.
- Assumptions: Java 21, Node `22.23.1`, configured registries, authenticated tenant user, and representative multi-tab navigation.

### Upgrade Notes

1. Upgrade the complete tuple to Maven `1.0.52`, CLI `1.2.12`, and the planned npm versions; retain PMO `1.4.4`.
2. Verify password change and same-route tab isolation after upgrade.

### Verification

- Plan, release-notes, catalog/style/workspace checks, affected frontend/Maven tests, sealed prepare, dual-registry publication and back-checks, pure consume-registry consumer, immutable Tag, and GitHub Release verification passed. Canonical manifest: `.runtime/mango-release/1f248bc498bd40d54ed4fdd7579dadf497844fbb4595faf6189539022360e71d/manifest.json`.

### Rollback

- Restore Maven `1.0.51`, CLI `1.2.11`, and the previous npm tuple through the normal immutable application release process.

## v2026.09.04-maven-1.0.51-resource-finalize-runtime-mutations-release - 2026-09-04

Status: `PUBLISHED_AND_VERIFIED`. Canonical manifest SHA-256 `ebbb1d84f8613cf85d70a5db824c0667b3668c1419968684d1d9d230cc22707a` for release plan `bb9e5a6ccc02f14e002f98ead6a7f7f6eee79a33141c629c453d1c4f75e6a8db` and prepared candidate `1e41f791986d6a5c56712a6d370a4d8f6ae9bde070e1680fd344854f881aca57` is `COMPLETED`: all 192 Maven/docs coordinates at `1.0.51` and 16 npm packages ending at `@mango/cli@1.2.11` match the sealed candidate in both publish and consume registries, the pure consume-registry consumer passed, and Tag plus GitHub Release are `CREATED_AND_VERIFIED`.

### Pull Requests

- [PR #942](https://github.com/HardyDou/mango/pull/942) Changed the RBAC tenant-root organization label to show organization type and tenant ID. Packages: `@mango/rbac@1.0.31` and the generated npm closure through `@mango/cli@1.2.11`. Business Adaptation: upgrade the generated frontend tuple and verify tenant-root labels.
- [PR #945](https://github.com/HardyDou/mango/pull/945) Fixed sparse MESSAGE_TEMPLATE Resource Registry finalize with transactional cleanup and tenant-safe target resolution. Packages: Mango Maven/docs `1.0.51` and the generated npm closure through `@mango/cli@1.2.11`. Business Adaptation: verify runtime-modified and already-removed templates after upgrade.

### Fixed

- Resolve MESSAGE_TEMPLATE lifecycle operations by persisted target ID and real tenant, preserve runtime-owned fields, make missing targets idempotent, and roll back associated cleanup atomically.

### Changed

- Display the root organization type and tenant ID in the RBAC organization tree.
- Advance Mango Maven/docs to `1.0.51` and the generated npm closure to the machine-plan versions; `@mango/pmo@1.4.4` remains unchanged.

### Versions

- Mango Maven non-application reactor and `io.mango:mango-docs-bundle`: `1.0.50` to `1.0.51` (192 machine-generated coordinates).
- Generated npm closure: `@mango/rbac@1.0.31`, `@mango/system@1.0.39`, `@mango/admin-pages@1.0.40`, `@mango/calendar@1.0.41`, `@mango/cms@1.0.30`, `@mango/job@1.0.34`, `@mango/link@1.0.27`, `@mango/notice@1.0.46`, `@mango/numgen@1.0.42`, `@mango/payment@1.0.33`, `@mango/template@1.0.42`, `@mango/workflow@1.0.50`, `@mango/admin-shell@1.0.71`, `@mango/workflow-business-example@1.0.49`, `@mango/admin@1.1.7`, and `@mango/cli@1.2.11`.

### Published Packages

1. Publish the machine-generated 192-coordinate non-application Maven/docs batch at `1.0.51`.
2. Publish the machine-generated 16-package npm topology ending at `@mango/cli@1.2.11` after Maven/docs verification.
3. Create the immutable Tag and GitHub Release only after dual-registry and pure-consumer verification.

### Business Impact

- Resource Registry finalize no longer recreates or overwrites runtime-modified Notice templates when declarations are sparse or targets were removed.
- RBAC organization users can distinguish tenant-root organizations without changing permissions or tenant isolation.
- No production database, application deployment, schema migration, or historical Registry payload rewrite is included.

### Upgrade Estimate

- Audience: generated Mango applications and direct Resource Registry, Notice, RBAC, and organization consumers.
- Engineering Effort: 45 to 90 minutes for generated consumers; 2 to 4 hours for customized integrations.
- Execution Window: 60 to 150 minutes including dependency upgrade, clean build, Resource finalize verification, and UI smoke checks.
- Service Downtime: no framework-mandated downtime; consumers use their normal deployment window.
- Rollback Effort: 30 to 60 minutes to restore Maven `1.0.50`, CLI `1.2.10`, and the prior npm tuple.
- Assumptions: Java 21, Node `22.23.1`, configured registries, representative tenant data, and existing Notice references.

### Upgrade Notes

1. Upgrade to Maven `1.0.51`, CLI `1.2.11`, and the generated npm versions above; retain PMO `1.4.4`.
2. Verify Resource Registry plan/apply/verify/finalize preserves runtime modifications and skips already-removed targets.
3. Verify tenant-root labels and tenant-scoped organization access after the frontend upgrade.

### Verification

- Run the 18-case H2/Spring/MyBatis integration suite, affected Maven verify/static checks, release plan/notes checks, registry doctor, sealed consumers, dual-registry back-checks, and a pure consume-registry consumer.

### Rollback

- Restore Maven `1.0.50`, CLI `1.2.10`, and the prior npm tuple through the normal immutable application release process; never overwrite `1.0.51` or recreate deleted templates.

## v2026.09.02-maven-1.0.50-identity-resource-determinism-release - 2026-09-02

Status: `PUBLISHED_AND_VERIFIED`. Canonical manifest SHA-256 `6abfdf0e7ebf8e6058aceff5777688b0d99ee3de1415caca9678e9187912b03c` for plan `417bf4241f42a1ec5fab818de531e423d02d693e25615d649973d376fbe6c7ed` and prepared candidate `cf34a2d9c33c08a406240cc54f1fabc5839226f80fab9da0e2851ea4f474f502` is `COMPLETED`: all 192 Maven/docs coordinates at `1.0.50` and `@mango/cli@1.2.10` match the sealed candidate in both publish and consume registries, the pure consume-registry consumer passed, and Tag plus GitHub Release are `CREATED_AND_VERIFIED`.

### Pull Requests

- [PR #939](https://github.com/HardyDou/mango/pull/939) Fixed Identity Resource initialization so lifecycle IDs and timestamps remain deterministic across repeated BSQL builds and new production databases. Packages: Mango Maven/docs `1.0.50` and generated lock `@mango/cli@1.2.10`. Business Adaptation: declare stable user/member IDs plus fixed `initializedAt`, regenerate BSQL twice, and compare clean-database Identity snapshots.

### Fixed

- Derive the initial tenant-member lifecycle-log ID from stable tenant/member/event inputs rather than a runtime-generated ID.
- Use fixed declaration time for initial user, membership, and lifecycle rows instead of the build clock.

### Changed

- Require valid `initializedAt` on `IDENTITY_USER` declarations and fail before writes when the deterministic input contract is incomplete.
- Advance generated consumers to Maven `1.0.50` through CLI `1.2.10`; PMO `1.4.4` and all other npm packages remain unchanged.

### Versions

- Mango Maven non-application reactor and `io.mango:mango-docs-bundle`: `1.0.49` to `1.0.50` (192 machine-generated coordinates).
- `@mango/cli`: `1.2.9` to `1.2.10`; `@mango/pmo` remains `1.4.4`; all other npm packages remain unchanged.

### Published Packages

1. Publish the 192-coordinate non-application Maven/docs batch at `1.0.50`.
2. Publish only `@mango/cli@1.2.10` from npm after Maven/docs verification.
3. Create the immutable Tag and GitHub Release after dual-registry and pure-consumer verification.

### Business Impact

- Identical Identity Resource declarations now produce identical BSQL user, tenant-member, and lifecycle rows across different build times and new databases.
- Invalid deterministic inputs and stable-ID collisions fail before partial writes; normal API create/remove/restore paths retain runtime IDs and real event times.
- No schema migration, API path, permission, tenant boundary, business deployment, or historical data rewrite is included.

### Upgrade Estimate

- Audience: generated applications and direct consumers that package `IDENTITY_USER` Resource declarations into BSQL.
- Engineering Effort: 30 to 60 minutes for generated consumers; 1 to 2 hours for customized declarations or BSQL pipelines.
- Execution Window: 45 to 120 minutes including upgrade, two BSQL generations, snapshot comparison, clean startup, and smoke verification.
- Service Downtime: no framework-mandated downtime; use the consumer's normal deployment and restart window.
- Rollback Effort: 15 to 30 minutes to restore Maven `1.0.49` and CLI `1.2.9` and regenerate the prior BSQL artifact.
- Assumptions: Java 21, Node `22.23.1`, configured registries, stable declared IDs, and a fixed business-approved initialization timestamp.

### Upgrade Notes

1. Upgrade Maven to `1.0.50` and CLI to `1.2.10`; retain PMO `1.4.4` and the existing frontend tuple.
2. Give every `IDENTITY_USER` declaration stable `id`, stable `memberId`, and fixed `initializedAt` in `DATETIME` format.
3. Generate BSQL twice from the same source, load separate empty databases, and compare canonical Identity snapshots before production use.
4. Do not rewrite historical lifecycle IDs/timestamps or change normal runtime lifecycle API behavior.

### Verification

- Run Issue #938 integration and module verify suites, changed-module quality and documentation gates, deterministic two-build database comparison, release plan/notes checks, registry doctor, sealed consumers, and dual-registry back-checks.

### Rollback

- Restore Maven `1.0.49` and CLI `1.2.9`, then regenerate the previous BSQL artifact; never overwrite immutable coordinates or rewrite lifecycle audit data.

## v2026.09.02-maven-1.0.49-api-resource-version-release - 2026-09-02

Status: `PUBLISHED_AND_VERIFIED`. Canonical manifest SHA-256 `4a432b876411ead5d36e6be9594ac198bee30b92fdfbb2489e0b8f2d11cfdcf9` for plan `d2d035ad0500b9ba67c54a69d5e466d585d33d2d0287101df0b27420705fb293` and prepared candidate `bf58cfdac67949323ce50eb61dde3c8b92df496e64a4331840a564ffbc51420d` is `COMPLETED`: all 192 Maven/docs coordinates at `1.0.49` and `@mango/cli@1.2.9` match the sealed candidate in both publish and consume registries, the pure consume-registry consumer passed, and Tag plus GitHub Release are `CREATED_AND_VERIFIED`.

### Pull Requests

- [PR #932](https://github.com/HardyDou/mango/pull/932) Fixed legacy runtime-prefix compatibility and bounded lifecycle/log reads. Packages: `@mango/cli@1.2.9`. Business Adaptation: existing local workspaces may retain one legacy leading `runtime` token; generated project contracts remain unchanged.
- [PR #935](https://github.com/HardyDou/mango/pull/935) Fixed API Resource version propagation from annotations through runtime declarations. Packages: Mango Maven/docs `1.0.49` and `@mango/cli@1.2.9`. Business Adaptation: upgrade the exact Maven/CLI tuple and verify normal Resource reconciliation without hand-editing stored versions.

### Fixed

- Preserve explicit API Resource declaration versions so the version 2 public branding resource no longer triggers downgrade retries.
- Bound CLI development log reads and accept the governed legacy runtime prefix.

### Changed

- Advance generated consumers to Maven `1.0.49` through CLI `1.2.9`; PMO and all other npm package versions remain unchanged.

### Versions

- Mango Maven non-application reactor and `io.mango:mango-docs-bundle`: `1.0.48` to `1.0.49` (machine-generated full coordinate closure).
- `@mango/cli`: `1.2.8` to `1.2.9`; `@mango/pmo` remains `1.4.4`; all other npm packages remain unchanged.

### Published Packages

1. Publish the machine-generated non-application Maven/docs batch at `1.0.49`.
2. Publish only `@mango/cli@1.2.9` from npm after Maven/docs verification.
3. Create the immutable Tag and GitHub Release after dual-registry and pure-consumer verification.

### Business Impact

- Runtime API Resource reconciliation preserves version 2 for the public branding endpoint and converges without weakening downgrade protection.
- Mango source development commands avoid whole-file reads of multi-gigabyte logs.
- No migration, API path, access mode, permission, PMO change, business deployment, or production data mutation is included.

### Upgrade Estimate

- Audience: generated Mango applications, direct Authorization/System consumers, and Mango source contributors.
- Engineering Effort: 15 to 30 minutes for generated consumers; up to 60 minutes for customized integrations.
- Execution Window: 30 to 90 minutes including dependency upgrade, build, restart, and Resource verification.
- Service Downtime: no framework-mandated downtime; use the consumer's normal restart window.
- Rollback Effort: 15 to 30 minutes to restore Maven `1.0.48` and CLI `1.2.8`.
- Assumptions: Java 21, Node `22.23.1`, configured registries, and normal Resource Registry access.

### Upgrade Notes

1. Upgrade Maven to `1.0.49` and CLI to `1.2.9`; retain PMO `1.4.4` and the existing frontend tuple.
2. Build and restart, then verify `GET /system/admin-branding/public` remains Resource version 2 and eventual synchronization stabilizes.
3. Do not overwrite `1.0.48`, lower stored resource versions, or bypass downgrade protection.

### Verification

- Run Issue #934 tests, changed-module Java quality gates, CLI regression tests, release plan/notes checks, registry doctor, sealed candidate consumers, and dual-registry back-checks.

### Rollback

- Restore Maven `1.0.48` and CLI `1.2.8`; never overwrite immutable coordinates and do not delete Resource Registry data.

## v2026.09.02-maven-1.0.48-identity-notice-file-preview-release - 2026-09-02

Status: `PUBLISHED_AND_VERIFIED`. Canonical manifest SHA-256 `cd64e446dadc4d713c0b915c065393bf4acd135fa24323c0e568234ca52e8cd6` for plan `f225d819978529888e68d8b6901b83db50b000705cca6a77140c7d73c0d46b6e` and prepared candidate `6cceb721c724535cf1d99d9ddf6e1d13d93070f7739d67f717a9343d159804a2` is `COMPLETED`: all 192 Maven/docs coordinates and all 17 npm packages ending at `@mango/cli@1.2.8` match the sealed candidate in both publish and consume registries, the pure consume-registry consumer passed, and Tag plus GitHub Release are `CREATED_AND_VERIFIED`.

### Pull Requests

- [PR #920](https://github.com/HardyDou/mango/pull/920) Added a tenant-member removal and controlled restoration lifecycle while preserving the original Identity account. Packages: Mango Maven `1.0.48`, `@mango/rbac@1.0.30`, the generated 17-package npm closure ending at `@mango/cli@1.2.8`, and `io.mango:mango-docs-bundle:1.0.48`. Business Adaptation: run the normal Flyway upgrade and allow restoration only for members recorded by the new lifecycle.
- [PR #921](https://github.com/HardyDou/mango/pull/921) Fixed Mango source-repository dev startup so workspace commands invoke the repository CLI source and Maven Reactor directly. Packages: repository development manifest and documentation only; no standalone runtime coordinate is added, while the batch CLI remains `@mango/cli@1.2.8`. Business Adaptation: none for generated consumers; Mango source contributors use the governed root commands.
- [PR #922](https://github.com/HardyDou/mango/pull/922) Fixed source-backend regression coverage after the member lifecycle change. Packages: Mango Maven `1.0.48` verification sources only; no additional public coordinate beyond the batch. Business Adaptation: none; runtime behavior is unchanged.
- [PR #924](https://github.com/HardyDou/mango/pull/924) Fixed embedded kkFileView startup isolation inside the Mango file-preview boundary. Packages: Mango Maven `1.0.48` and `io.mango:mango-docs-bundle:1.0.48`. Business Adaptation: direct file-preview consumers reverify preview startup through the Mango starter.
- [PR #925](https://github.com/HardyDou/mango/pull/925) Changed default Workflow approval notices to target the actual assignee and original applicant with normalized user-facing content. Packages: Mango Maven `1.0.48` and `io.mango:mango-docs-bundle:1.0.48`. Business Adaptation: synchronize updated templates and verify external recipient bindings.
- [PR #927](https://github.com/HardyDou/mango/pull/927) Fixed RBAC role-menu hydration, normalized internal organization authorization subjects to tenant identity, and clarified tenant/configuration UI semantics. Packages: Mango Maven `1.0.48`, direct npm packages `@mango/auth@1.0.31`, `@mango/rbac@1.0.30`, `@mango/system@1.0.38`, `@mango/admin-shell@1.0.70`, their generated closure, and the docs bundle. Business Adaptation: run Identity V6 and Authorization V2 through normal Flyway startup and upgrade the complete npm tuple.
- [PR #928](https://github.com/HardyDou/mango/pull/928) Changed file-preview token state to the shared Infra KV contract. Packages: Mango Maven `1.0.48` and `io.mango:mango-docs-bundle:1.0.48`. Business Adaptation: provide the normal Infra KV backing store and verify preview access across instances.

### Fixed

- Preserve accounts through tenant-member removal, prevent role-menu sibling over-selection, isolate embedded file-preview startup and keep source development on the current Reactor.

### Added

- Add auditable tenant-member lifecycle records and controlled restoration into a selected organization.

### Changed

- Standardize Workflow notice targeting, normalize internal authorization subjects to tenant identity and move preview-token state to Infra KV.

### Versions

- Mango Maven non-application reactor and `io.mango:mango-docs-bundle`: `1.0.47` to `1.0.48` (192 coordinates).
- Direct npm packages: `@mango/auth@1.0.31`, `@mango/rbac@1.0.30`, `@mango/system@1.0.38` and `@mango/admin-shell@1.0.70`.
- Generated npm closure: `@mango/admin-pages@1.0.39`, `@mango/calendar@1.0.40`, `@mango/cms@1.0.29`, `@mango/job@1.0.33`, `@mango/link@1.0.26`, `@mango/notice@1.0.45`, `@mango/numgen@1.0.41`, `@mango/payment@1.0.32`, `@mango/template@1.0.41`, `@mango/workflow@1.0.49`, `@mango/workflow-business-example@1.0.48`, `@mango/admin@1.1.6` and `@mango/cli@1.2.8`; `@mango/pmo` remains `1.4.4`.

### Published Packages

1. Publish the 192-coordinate non-application Maven/docs batch at `1.0.48`.
2. Publish the machine-generated 17-package npm topology from `@mango/auth@1.0.31` through `@mango/cli@1.2.8`.
3. Create the immutable Tag and GitHub Release only after dual-registry and pure-consumer verification.

### Business Impact

- Tenant member removal/restoration preserves the global account while tenant authorization stays revoked until deliberately reassigned.
- Role editing no longer grants unchecked sibling menus, Workflow messages reach the intended recipients once, and File Preview supports shared token state.
- The batch includes controlled Flyway migrations but does not upgrade, deploy or otherwise mutate a business application.

### Upgrade Estimate

- Audience: generated applications and direct Identity, Org, Authorization, RBAC, Workflow, Notice, File Preview or Infra KV consumers.
- Engineering Effort: 60 to 120 minutes for generated consumers; 3 to 6 hours for customized direct integrations.
- Execution Window: 2 to 4 hours including clean build, Flyway startup, Resource synchronization and focused regression.
- Service Downtime: no framework-mandated downtime; consumers use their normal restart window.
- Rollback Effort: 30 to 90 minutes to restore Maven `1.0.47`, CLI `1.2.7` and the previous npm tuple.
- Assumptions: Java 21, Node `22.23.1`, configured registries and KV, representative tenant data and valid Notice bindings where external delivery is tested.

### Upgrade Notes

1. Upgrade Maven to `1.0.48` and CLI to `1.2.8`; apply its exact 17-package npm matrix and retain PMO `1.4.4`.
2. Run normal Flyway startup and Resource synchronization; do not hand-edit lifecycle or authorization-subject rows.
3. Verify member removal/restoration, role-menu saves, Workflow recipients and cross-instance file-preview token access.

### Verification

- Run the merged feature suites, Catalog and Git impact checks, exact plan/notes gates, capability audits, full Release PR checks and registry doctor under Node `22.23.1`.
- Seal Maven/docs and npm once, verify both registry roles, run mixed and pure consumers, then verify Tag and GitHub Release.
- No Business application upgrade or deployment is part of this release.

### Rollback

- Restore Maven `1.0.47`, CLI `1.2.7` and the previous exact npm tuple; never overwrite immutable coordinates.
- Do not delete lifecycle, account, tenant, authorization or KV data as a framework rollback.

## v2026.09.01-maven-1.0.47-resource-user-management-release - 2026-09-01

Status: `PUBLISHED_AND_VERIFIED`. Canonical manifest SHA-256 `c9482a03b27014cf769d6cba312c874a05420140a898b4daaaf5d3cc29f34a0c` for plan `e5a48afffa386829ef29503faab015bebc1ea0339deb91b7c4f37806261a14a9` and prepared candidate `751112774461f49c11e7f4f45a963515dae836b1a341f55dcbe77facb5328f5c` is `COMPLETED`: all 192 Maven/docs coordinates and all 16 npm packages ending at `@mango/cli@1.2.7` match the sealed candidate in both publish and consume registries, the pure consume-registry consumer passed, and Tag plus GitHub Release are `CREATED_AND_VERIFIED`.

### Pull Requests

- [PR #915](https://github.com/HardyDou/mango/pull/915) Fixed cold Bootstrap when an `AUTH_MENU` declaration references a stable parent menu that is not ready yet. Packages: Mango Maven `1.0.47`, `io.mango:mango-docs-bundle:1.0.47` and generated `@mango/cli@1.2.7`. Business Adaptation: no configuration, permission or database migration is required; the incomplete module rolls back, independent modules continue and the deferred parent reference retries in the same Bootstrap coordination.
- [PR #916](https://github.com/HardyDou/mango/pull/916) Added organization-aware user management, organization-scoped account creation and batch role summaries. Packages: Mango Maven `1.0.47`, `@mango/rbac@1.0.29`, its generated 16-package npm closure ending at `@mango/cli@1.2.7`, and the docs bundle. Business Adaptation: direct RBAC consumers must upgrade the complete generated npm tuple and use the new organization and role batch contracts; existing permissions and database schema remain unchanged.

### Fixed

- Retry an unavailable external `AUTH_MENU.parentCode` before manifest writes while preserving same-manifest parent resolution and permanent self-parent rejection.
- Preserve the last successful user list on retryable request failures instead of replacing it with an ambiguous empty state.

### Added

- Add tenant-safe organization member scopes, organization-owned account creation and batch subject-role summaries.

### Changed

- Make the user management page organization-aware and advance the exact generated Maven/npm consumer tuple without changing PMO `1.4.4`.

### Versions

- Mango Maven non-application reactor and `io.mango:mango-docs-bundle`: `1.0.46` to `1.0.47` (192 coordinates).
- Direct npm package: `@mango/rbac` `1.0.28` to `1.0.29`.
- Generated npm closure: `@mango/system@1.0.37`, `@mango/admin-pages@1.0.38`, `@mango/calendar@1.0.39`, `@mango/cms@1.0.28`, `@mango/job@1.0.32`, `@mango/link@1.0.25`, `@mango/notice@1.0.44`, `@mango/numgen@1.0.40`, `@mango/payment@1.0.31`, `@mango/template@1.0.40`, `@mango/workflow@1.0.48`, `@mango/admin-shell@1.0.69`, `@mango/workflow-business-example@1.0.47`, `@mango/admin@1.1.5` and `@mango/cli@1.2.7`; PMO remains `1.4.4`.

### Published Packages

1. Publish the 192-coordinate non-application Maven/docs batch at `1.0.47`.
2. Publish the machine-generated 16-package npm topology from `@mango/rbac@1.0.29` through `@mango/cli@1.2.7`.
3. Create the immutable Tag and GitHub Release only after dual-registry and pure consume verification.

### Business Impact

- Empty-database consumers can converge cross-module parent menus during the first formal startup without a second start.
- Administrators gain organization-scoped member management, organization account creation and batch role loading under existing permissions.
- New Org, Identity and Authorization contracts are additive; no database migration, administrator fallback, production deployment or data mutation is introduced.

### Upgrade Estimate

- Audience: generated applications and direct Resource, RBAC, Org, Identity or Authorization consumers.
- Engineering Effort: 45 to 90 minutes for generated consumers; 2 to 4 hours for customized direct integrations.
- Execution Window: 1 to 3 hours including clean build, first-start and user-management verification.
- Service Downtime: no framework-mandated downtime; consumers use their normal restart window.
- Rollback Effort: 30 to 60 minutes to restore Maven `1.0.46`, CLI `1.2.6` and the prior npm tuple.
- Assumptions: Java 21, Node `22.23.1`, configured registries and representative empty-database plus organization/member/role fixtures.

### Upgrade Notes

1. Upgrade Maven to `1.0.47` and CLI to `1.2.7`; apply its exact npm matrix and retain PMO `1.4.4`.
2. Direct RBAC consumers upgrade the complete 16-package npm closure together.
3. Verify one empty-database startup converges deferred parent menus and verify organization-scoped/all-member user management plus batch roles.

### Verification

- Run the merged #914 and #909 suites, release plan/notes gates, full workspace build, protected required checks and registry doctor.
- Seal once, verify both registry roles, run a clean pure consume-registry consumer and then run Business first-start verification.

### Rollback

- Restore Maven `1.0.46`, CLI `1.2.6` and the prior exact npm tuple; never overwrite immutable coordinates.
- No schema change is introduced; do not delete Resource, Identity, Org or Authorization data as rollback.

## v2026.09.01-maven-1.0.46-resource-menu-package-release - 2026-09-01

Status: `PUBLISHED_AND_VERIFIED`. Canonical manifest SHA-256 `440c4d76617fe9e5d25214af455a40579492f8921ce9e6bd178af792e1977d08` for plan `d500ebdd2f8877ab2a68a9a5b029057cf1334b9803ed99acfdbbd2e498bbd9aa` and prepared candidate `236414cd7ce579ab69ad543eee166f824836fdcedaa55f8805aab6ffe5523c6f` is `COMPLETED`: all 192 Maven/docs coordinates and `@mango/cli@1.2.6` match the sealed candidate in both publish and consume registries, the pure consume-registry consumer passed, and Tag plus GitHub Release are `CREATED_AND_VERIFIED`.

### Pull Requests

- [PR #911](https://github.com/HardyDou/mango/pull/911) Fixed Resource bootstrap when an `AUTH_MENU` declaration references a menu package that is not ready yet. Packages: Mango Maven `1.0.46`, `io.mango:mango-docs-bundle:1.0.46` and generated `@mango/cli@1.2.6`. Business Adaptation: no configuration or permission change is required; bootstrap now rolls back the incomplete module, continues independent modules and retries the deferred module after its package dependency is available.

### Fixed

- Reject incomplete `AUTH_MENU` registration before menu rows or a successful Resource receipt can be committed.
- Defer dependency-not-ready Resource modules while continuing independent modules, then retry deferred declarations on a later synchronization cycle.

### Changed

- Lock generated consumers to Mango Maven `1.0.46` through `@mango/cli@1.2.6`; all existing frontend and PMO package versions remain unchanged.

### Versions

- Mango Maven non-application reactor and `io.mango:mango-docs-bundle`: `1.0.45` to `1.0.46` (192 coordinates).
- `@mango/cli`: `1.2.5` to `1.2.6`; its compatibility matrix advances Mango Maven to `1.0.46` while retaining PMO `1.4.4` and the existing npm tuple.

### Published Packages

1. Publish the 192-coordinate Mango Maven `--all-non-app` and docs bundle batch at `1.0.46`; application and capability-app fat JARs remain excluded.
2. Publish generated `@mango/cli@1.2.6` after Maven/docs `1.0.46` is visible from both registry roles.
3. Create the Tag and GitHub Release only after dual-registry and clean pure-consumer verification.

### Business Impact

- Consumers whose Resource module scan sees `system` menu declarations before the `platform_admin` menu package no longer retain partial menus without package bindings or a false successful receipt.
- Missing menu-package dependencies fail the current module transaction, remain retryable and do not block unrelated Resource modules in the same pass.
- No database migration, API change, new permission, administrator fallback or module dependency cycle is introduced. This release does not deploy a business application or mutate production data.

### Upgrade Estimate

- Audience: Mango generated applications and direct Resource/Authorization bootstrap consumers.
- Engineering Effort: 30 to 60 minutes for generated consumers; up to 2 hours for direct integrations with custom Resource declarations.
- Execution Window: 1 to 2 hours including dependency upgrade, clean build and cold-start bootstrap verification.
- Service Downtime: no framework-mandated downtime; consumers use their normal application restart window.
- Rollback Effort: 15 to 30 minutes to restore Maven `1.0.45` and CLI `1.2.5`.
- Assumptions: Java 21, Node `22.23.1`, configured registries and a representative database where `platform_admin` is created after dependent menu declarations are first encountered.

### Upgrade Notes

1. Upgrade aggregate consumers to Mango Maven `1.0.46` and `@mango/cli@1.2.6`; retain the CLI's exact existing PMO and frontend package matrix.
2. Start a clean consumer and verify the authorization menu package is created before the deferred system menu module is retried.
3. Confirm all declared menus are bound to `platform_admin`, independent modules complete, and no successful receipt exists for a rolled-back attempt.

### Verification

- Run the merged PR suites: `mango-common` 22 tests, `mango-authorization-core` 56 tests and `mango-resource-core` 73 tests, plus Java architecture, Checkstyle, PMD and SpotBugs gates.
- Run Catalog, Git impact, release plan, exact release-notes checker, protected required checks and registry doctor under Node `22.23.1`.
- Seal Maven/docs `1.0.46` and CLI `1.2.6` once, verify both registry roles and run one clean pure consume-registry generated consumer.

### Rollback

- Restore consumers to Mango Maven `1.0.45` and `@mango/cli@1.2.5` through the normal dependency lock and restart procedure.
- Never overwrite immutable coordinates; retain the sealed candidate and use `status` then authorized `repair` for partial or ambiguous publication.
- No schema change is introduced; do not delete Resource or Authorization data as rollback.

## v2026.08.30-maven-1.0.45-workflow-resource-fixes-release - 2026-08-30

Status: `PUBLISHED_AND_VERIFIED`. Canonical manifest SHA-256 `aa669c40e7c23807b7c3e37524e560bdbbc9f85c379097b80579d734d513e910` for plan `c23a79596e7d69098f16988e623e8fc564a961bbcf0a5c5dde58e25931b3b59f` and prepared candidate `a62e6723a1faee288a411b75ec5829fb69843bdd1f12d6db822327c116e4c84b` is `COMPLETED`: all 192 Maven/docs coordinates and all 7 npm packages ending at `@mango/cli@1.2.5` match the sealed candidate in both publish and consume registries, the pure consume-registry consumer passed, and Tag plus GitHub Release are `CREATED_AND_VERIFIED`.

### Pull Requests

- [PR #899](https://github.com/HardyDou/mango/pull/899) Changed the `mango-workflow` Skill description to target Mango approval-domain guidance. Packages: `@mango/pmo@1.4.4` and exact dependent `@mango/cli@1.2.5`. Business Adaptation: PMO consumers should upgrade the exact PMO/CLI tuple so approval-domain prompts route consistently.
- [PR #903](https://github.com/HardyDou/mango/pull/903) Fixed candidate-group Workflow tasks whose Flowable assignee is null. Packages: Mango Maven `1.0.45`, docs bundle and `@mango/cli@1.2.5`. Business Adaptation: candidate-group tasks remain unassigned and claimable until a user claims them.
- [PR #904](https://github.com/HardyDou/mango/pull/904) Added a trusted internal process-instance lookup for Workflow event callbacks. Packages: Mango Maven `1.0.45`, docs bundle and `@mango/cli@1.2.5`. Business Adaptation: internal event consumers use the signed internal client; user-facing reads remain protected by business data permission.
- [PR #905](https://github.com/HardyDou/mango/pull/905) Added narrow Workflow tenant and Home user option APIs. Packages: Mango Maven `1.0.45`, docs bundle, `@mango/home@1.0.19`, `@mango/workflow@1.0.47`, `@mango/admin-shell@1.0.68` and their generated closure. Business Adaptation: direct frontend consumers upgrade the exact topology and do not grant broad System or Identity list permissions.
- [PR #906](https://github.com/HardyDou/mango/pull/906) Fixed the Resource eventual worker to skip unchanged declaration fingerprints after successful submission. Packages: Mango Maven `1.0.45`, docs bundle and `@mango/cli@1.2.5`. Business Adaptation: the first cycle after restart submits, later unchanged cycles skip, and failed submissions remain retryable.

### Fixed

- Preserve candidate-group Workflow tasks with `assignee=null` until claim.
- Let signed internal Workflow callbacks resolve the associated business application without weakening user-facing authorization.
- Remove broad cross-module list permission requirements from affected Workflow and Home pages.
- Stop unchanged Resource declarations from being resubmitted every 30 seconds after a successful cycle.

### Added

- Add the trusted internal Workflow application lookup plus narrow Workflow tenant and Home user option APIs.

### Changed

- Scope the published `mango-workflow` Skill to Mango approval-domain guidance.
- Advance generated projects to the complete Maven/npm/PMO tuple ending at `@mango/cli@1.2.5`.

### Versions

- Mango Maven non-application reactor and `io.mango:mango-docs-bundle`: `1.0.44` to `1.0.45` (192 coordinates).
- Direct npm packages: `@mango/home` `1.0.18` to `1.0.19`; `@mango/pmo` `1.4.3` to `1.4.4`; `@mango/workflow` `1.0.46` to `1.0.47`; `@mango/admin-shell` `1.0.67` to `1.0.68`.
- Generated closure: `@mango/workflow-business-example` `1.0.45` to `1.0.46`; `@mango/admin` `1.1.3` to `1.1.4`.
- `@mango/cli`: `1.2.4` to `1.2.5`; its matrix advances to Maven `1.0.45`, PMO `1.4.4` and the exact npm tuple.

### Published Packages

1. Publish the 192-coordinate Maven non-application/docs batch at `1.0.45`; application and capability-app fat JARs remain excluded.
2. Publish npm in topology order: `@mango/home@1.0.19` -> `@mango/pmo@1.4.4` -> `@mango/workflow@1.0.47` -> `@mango/admin-shell@1.0.68` -> `@mango/workflow-business-example@1.0.46` -> `@mango/admin@1.1.4` -> `@mango/cli@1.2.5`.
3. Create the Tag and GitHub Release only after dual-registry and clean pure-consumer verification.

### Business Impact

- Mango `1.0.44` consumers affected by candidate-group task startup failures or blocked Workflow callbacks can upgrade without a database migration; the callback path remains signed and internal.
- Workflow template push and Home user selectors use domain-owned option APIs under existing page permissions.
- Resource Registry skips unchanged repeated writes after the first successful cycle in one process while retaining failure retry and restart reconciliation.
- PMO consumers receive clarified Skill routing only. This release does not deploy a business application, change traffic or mutate production data.

### Upgrade Estimate

- Audience: Mango maintainers, generated applications, Workflow/Home frontend and API consumers, Resource Registry operators and PMO-managed repositories.
- Engineering Effort: 30 to 90 minutes for generated consumers; 1 to 3 hours for direct integrations.
- Execution Window: 1 to 3 hours including dependency upgrade, clean build and focused regression.
- Service Downtime: no framework-mandated downtime; consumers use their normal restart window.
- Rollback Effort: 15 to 45 minutes to restore Maven `1.0.44`, PMO `1.4.3`, CLI `1.2.4` and the prior npm tuple.
- Assumptions: Node `22.23.1`, Java 21, clean locks, configured registries and existing internal-request signing.

### Upgrade Notes

1. Upgrade aggregate consumers to Maven `1.0.45` and CLI `1.2.5`; apply the CLI's exact PMO/npm matrix.
2. Route internal Workflow callbacks through `WorkflowBusinessApplyApi.findByProcessInstance`; keep user reads on the protected progress endpoint.
3. Upgrade direct Home, Workflow and Admin Shell consumers with generated dependants, then verify domain option endpoints under existing page permissions.
4. Verify one successful Resource eventual submission followed by unchanged skips, then verify declaration or authority changes submit again.
5. Upgrade PMO-managed repositories to `@mango/pmo@1.4.4` and run locked PMO checks.

### Verification

- Run Catalog, Git impact, plan, release-notes, required checks and registry doctor under Node `22.23.1`.
- Reuse the merged PR test and realistic runtime evidence, seal exact hashes once, require checks on the prepared tree, then verify both registries and a clean pure consumer.

### Rollback

- Restore Maven `1.0.44`, PMO `1.4.3`, CLI `1.2.4` and the prior exact npm tuple through the consumer's normal lockfile and restart procedure.
- Never overwrite immutable coordinates; retain the sealed candidate and use `status` then authorized `repair` for partial or ambiguous publication.
- No schema change is introduced; do not delete Workflow or Resource Registry data as rollback.

### Audit History

- The successful `1.0.44` batch remains the immutable baseline. Issue #851 stays open because its remaining first-cold Resource baseline objective requires separate consumer proof.

## v2026.08.30-maven-1.0.44-resource-determinism-release - 2026-08-30

Status: `PUBLISHED_AND_VERIFIED`. Canonical manifest SHA-256 `290e7acc4b2ecc0a76e8ddf23e5e3ad584fcc025e2c55b403134c5bddf9b2a23` for plan `f7ed9c04f081756b02324d982b2a78e053902a3270290a698fa4c76c832da3d5` and prepared candidate `6473ed5fe30b427038e1c664257ea20be8867d697a5d7aef247b5c3abba934bb` is `COMPLETED`: all 192 Maven/docs coordinates and all 6 npm packages ending at `@mango/cli@1.2.4` match the sealed candidate in both publish and consume registries, the pure consume-registry consumer passed, and Tag plus GitHub Release are `CREATED_AND_VERIFIED`.

### Pull Requests

- [PR #883](https://github.com/HardyDou/mango/pull/883) Changed Resource cross-module references to stable identities. Packages: Mango Maven `1.0.44`, docs bundle `1.0.44`, `@mango/pmo@1.4.3` and `@mango/cli@1.2.4`. Business Adaptation: new declarations use stable Resource IDs or business codes.
- [PR #894](https://github.com/HardyDou/mango/pull/894) Fixed external Resource baseline classpath loading. Packages: Mango Maven `1.0.44`, docs bundle `1.0.44`, `@mango/cli@1.2.4` and its generated closure. Business Adaptation: reset consumers restore the packaged baseline without source-tree files.
- [PR #895](https://github.com/HardyDou/mango/pull/895) Fixed tenant-safe Workflow Provider candidate loading. Packages: Mango Maven `1.0.44`, docs bundle `1.0.44`, `@mango/workflow@1.0.46` and its generated closure. Business Adaptation: use the Provider-backed designer options contract.
- [PR #896](https://github.com/HardyDou/mango/pull/896) Added automatic Workflow assignment strategies. Packages: Mango Maven `1.0.44`, docs bundle `1.0.44`, `@mango/workflow@1.0.46` and its generated closure. Business Adaptation: configure strategies with stable tenant-scoped user IDs.
- [PR #897](https://github.com/HardyDou/mango/pull/897) Changed release projections to deterministic current-head artifacts. Packages: Mango Maven `1.0.44`, docs bundle `1.0.44`, `@mango/pmo@1.4.3`, `@mango/cli@1.2.4` and the complete generated closure. Business Adaptation: upgrade the complete reproducible tuple.

### Fixed

- Keep external Resource baseline classpaths available during packaged cold restore.
- Route Workflow candidates through tenant-safe Provider contracts and make Resource baseline generation deterministic.

### Added

- Automatic Workflow assignment strategies with stable identity handling.

### Changed

- Resource cross-module correctness uses stable identities rather than execution order.
- PMO and generated CLI projections advance with the exact Maven/npm release topology.

### Versions

- Mango Maven non-application reactor and docs bundle: `1.0.43` to `1.0.44` (192 coordinates).
- `@mango/pmo`: `1.4.2` to `1.4.3`; `@mango/workflow`: `1.0.45` to `1.0.46`.
- Generated closure: `@mango/admin-shell` `1.0.66` to `1.0.67`; `@mango/workflow-business-example` `1.0.44` to `1.0.45`; `@mango/admin` `1.1.2` to `1.1.3`; `@mango/cli` `1.2.3` to `1.2.4`.

### Published Packages

1. Publish the 192-coordinate non-application Maven/docs batch at `1.0.44`.
2. Publish npm in topology order: PMO `1.4.3`, Workflow `1.0.46`, Admin Shell `1.0.67`, Workflow Example `1.0.45`, Admin `1.1.3`, CLI `1.2.4`.
3. Create the immutable tag and GitHub Release only after dual-registry and pure consume verification.

### Business Impact

- Reset consumers can restore deterministic portable Resource state; incremental consumers retain unchanged Resource values and receive tenant-safe Workflow assignment contracts. PMO-managed business repositories must adopt PMO `1.4.3` and run locked checks.

### Upgrade Estimate

- Audience: generated applications, Resource/Workflow consumers and PMO-managed business repositories.
- Engineering Effort: 30 to 90 minutes for generated consumers; 1 to 3 hours for custom handlers or direct Workflow integrations.
- Execution Window: 1 to 3 hours including dependency upgrade, migration and clean reset/incremental verification.
- Service Downtime: no framework-mandated downtime; consumers use their normal restart window.
- Rollback Effort: 15 to 45 minutes to restore Maven `1.0.43`, PMO `1.4.2`, CLI `1.2.3` and the prior exact npm tuple.
- Assumptions: Node `22.23.1`, Java 21, clean locks, configured registries and disposable local MySQL verification.

### Upgrade Notes

1. Upgrade the Maven tuple to `1.0.44` and CLI to `1.2.4`, which locks PMO `1.4.3` and the exact npm closure.
2. Restore packaged BSQL only for empty reset databases; preserve existing databases for incremental release.
3. Use stable Resource identities and tenant-scoped Workflow user IDs.
4. Run PMO `1.4.3` upgrade and locked checks in business repositories.

### Verification

- Run plan, notes, registry doctor, prepare and local release checks; verify sealed Maven/npm artifacts from both registry roles and one clean pure consumer.
- Verify deterministic local Resource reset/incremental and Workflow Provider fixtures. No Business test or production environment is touched.

### Rollback

- Restore Maven `1.0.43`, PMO `1.4.2`, CLI `1.2.3` and the prior exact npm tuple. If publication is partial or ambiguous, use `mango release status` and authorized `mango release repair`; never overwrite immutable coordinates.

## v2026.08.29-maven-1.0.43-resource-incremental-release - 2026-08-29

Status: `PENDING`. Publication, dual-registry verification, clean consumer verification, Tag and GitHub Release creation remain governed by the sealed release manifest.

### Pull Requests

- [PR #884](https://github.com/HardyDou/mango/pull/884) Added cold-baseline materialization for portable Resource targets and Resource-level incremental synchronization with runtime-edit preservation. Packages: Mango Maven `1.0.43`, `io.mango:mango-docs-bundle:1.0.43`, `@mango/cli@1.2.3` and its generated dependency closure. Business Adaptation: reset releases can restore portable Resource data from BSQL; incremental releases skip unchanged modules/resources and preserve admin-modified `SYSTEM_CONFIG` values.
- [PR #885](https://github.com/HardyDou/mango/pull/885) Added tenant-scoped Workflow assignee identity fields and batch identity lookup. Packages: Mango Maven `1.0.43`, `io.mango:mango-docs-bundle:1.0.43`, `@mango/workflow@1.0.45` and its generated dependency closure. Business Adaptation: consumers must use stable Mango user IDs and the tenant-aware workflow response contract.
- [PR #886](https://github.com/HardyDou/mango/pull/886) Added Workflow participation projections, history reads and stable userId round-robin assignment. Packages: Mango Maven `1.0.43`, `io.mango:mango-docs-bundle:1.0.43`, `@mango/workflow@1.0.45` and its generated dependency closure. Business Adaptation: existing workflow consumers should run the new migration and verify tenant-scoped assignment behavior.
- [PR #887](https://github.com/HardyDou/mango/pull/887) Added the tenant-aware Workflow designer options Provider boundary. Packages: Mango Maven `1.0.43`, `io.mango:mango-docs-bundle:1.0.43`, `@mango/workflow@1.0.45` and its generated dependency closure. Business Adaptation: designer integrations should consume `GET /workflow/definitions/designer-options` and stop calling identity, authorization, org and dictionary endpoints directly.

### Fixed

- Portable Resource target rows and Registry source hashes are materialized into the generated BSQL cold baseline, so a reset release does not execute the same `RESOURCE_REQUIRED` bootstrap work after restore.
- Resource synchronization compares module and Resource hashes, records `APPLIED`, `SKIPPED`, `PRESERVED` and `FAILED` outcomes, and preserves admin-modified `SYSTEM_CONFIG` values using `updated_at` and `resource_registry.last_sync_time`.
- Workflow assignee and designer candidate reads now use tenant-scoped stable identity contracts instead of repeated cross-domain page requests.

### Added

- Workflow participation history and stable userId round-robin assignment with transactional empty-candidate rollback.
- A Provider extension point and batch identity lookup for workflow designer candidates.

### Changed

- Resource declarations use stable `resourceId`, `code`, `bizCode` or `resourceType + bizKey` references. Module or JAR scan order remains a compatibility feature but is documented as discouraged.
- Generated CLI and frontend dependency projections advance with the exact release topology; Maven and npm consumers must upgrade the complete published tuple.

### Versions

- Mango Maven non-application reactor and `io.mango:mango-docs-bundle`: `1.0.42` to `1.0.43`.
- `@mango/workflow`: `1.0.44` to `1.0.45`.
- Generated closure: `@mango/admin-shell` `1.0.65` to `1.0.66`; `@mango/workflow-business-example` `1.0.43` to `1.0.44`; `@mango/admin` `1.1.1` to `1.1.2`.
- `@mango/cli`: `1.2.2` to `1.2.3`; its Maven compatibility matrix advances to `1.0.43` and PMO remains `1.4.2`.

### Published Packages

1. Publish the 191-coordinate Mango Maven `--all-non-app` Catalog batch at `1.0.43`, followed by `io.mango:mango-docs-bundle:1.0.43`; application and capability-app fat JARs are excluded.
2. Publish npm in topology order: `@mango/workflow@1.0.45` -> `@mango/admin-shell@1.0.66` -> `@mango/workflow-business-example@1.0.44` -> `@mango/admin@1.1.2` -> `@mango/cli@1.2.3`.
3. The tag and GitHub Release `v2026.08.29-maven-1.0.43-resource-incremental-release` are created only after both registry roles and a clean pure consume-registry consumer verify the sealed candidate.

### Business Impact

- Reset releases can restore portable Resource rows from BSQL. Existing databases continue to apply Flyway incrementally; Resource sync skips unchanged hashes and preserves runtime-managed `SYSTEM_CONFIG` edits. The baseline currently supports one datasource group, and generic runtime-edit preservation remains Handler-specific outside `SYSTEM_CONFIG`.
- Workflow consumers receive tenant-scoped assignee identity, participation assignment and designer options through the public Workflow contract. Existing databases using Workflow participation must apply the new migration during normal Flyway upgrade.
- There is no application deployment, traffic change or production-data mutation in this component release. Real OSS/COS/Kodo IAM behavior, multi-datasource Resource baselines and browser acceptance are outside this release verification.

### Upgrade Estimate

- Audience: Mango platform maintainers, generated applications, backend consumers of Resource Bootstrap, and Workflow UI/API consumers.
- Engineering Effort: 30 to 90 minutes for aggregate consumers; 1 to 3 hours for direct Workflow consumers or custom Resource handlers.
- Execution Window: 1 to 3 hours including dependency upgrade, Flyway upgrade, clean reset/incremental verification and packaged Resource bootstrap checks.
- Service Downtime: no framework-mandated downtime; consumers use their normal restart and migration window.
- Rollback Effort: 15 to 45 minutes to restore Maven `1.0.42`, CLI `1.2.2` and the prior exact npm tuple; Workflow migration rollback requires the consumer's reviewed database recovery procedure.
- Assumptions: Node `22.23.1`, Java 21, clean dependency locks, configured publish and consume registries, one local MySQL datasource for baseline verification and tenant-scoped Workflow test data.

### Upgrade Notes

1. Upgrade the Mango Maven BOM and non-application platform tuple to `1.0.43`; generated projects should use `@mango/cli@1.2.3`, which locks Maven `1.0.43`, PMO `1.4.2` and the generated npm tuple.
2. For reset release, restore the packaged BSQL into an empty database and verify portable Resource target rows and Registry hashes are present before startup. For incremental release, keep the existing database and verify unchanged module/resource hashes are skipped.
3. Do not overwrite admin-modified `SYSTEM_CONFIG` values. Its `updated_at` and `resource_registry.last_sync_time` determine preservation; custom handlers must expose an equivalent managed-state decision or use an explicit protective sync mode.
4. Workflow consumers must apply normal Flyway migrations, use stable `userId` values, and call the designer options endpoint rather than cross-domain candidate endpoints.

### Verification

- Run `mango release plan`, `mango release prepare` and the exact release-notes checker with Node `22.23.1`; preserve the generated plan digest and sealed candidate hashes.
- Verify the sealed Maven batch with one aggregate clean consumer and verify npm packages from the consume registry, not a workspace link or local cache.
- In the local business-style fixture, assert reset BSQL contains portable Resource rows and Registry hashes, first restore reports the expected applied steps, the second unchanged startup reports `executedSteps=0`, and an incremental update dispatches only changed Resources while preserving modified `SYSTEM_CONFIG`.
- Verify Registry rows, receipt/disposition records, target tables and Flyway history in the disposable local MySQL database. No test or production environment is modified.

### Rollback

- Restore consumers to Maven `1.0.42`, `@mango/cli@1.2.2` and the prior exact npm tuple using the consumer's normal dependency and restart procedure.
- Do not overwrite immutable `1.0.43`, `1.2.3` or npm coordinates. If publication is partial or ambiguous, retain this prepared candidate and use `mango release status` followed by authorized `mango release repair`.
- Database changes are handled by the consumer's reviewed Flyway recovery procedure; do not delete Resource Registry, receipt or Workflow participation rows manually.

### Audit History

- The successful `1.0.42` batch and its closeout remain the publication baseline. PRs #875, #876 and the previous `v2026.08.27-maven-1.0.42-date-resource-fixes` tag are historical baseline records, not additional artifacts in this batch.

## v2026.08.27-maven-1.0.42-date-resource-fixes - 2026-08-27

Status: `PUBLISHED_AND_VERIFIED`. Canonical manifest SHA-256 `c1d991b6ad7187fe01c5bdb30aba5b38de0fec70f7c93cc4b69d11cb664b38e4` for plan `9f43d5d5d187b5a741ffc7fb97f94c3a4d518b5c0c273f3a1beb552ed9984f62` and prepared candidate `2749f44b3183da4ce81e544891eea2d543f2cc243f2b8d2637a736e91a0ad671` is `COMPLETED`: all 192 Maven/docs coordinates and 25 npm packages ending at `@mango/cli@1.2.2` match the sealed candidate in both publish and consume registries, the pure consume-registry consumer passed, and Tag plus GitHub Release are `CREATED_AND_VERIFIED`.

### Pull Requests

- [PR #878](https://github.com/HardyDou/mango/pull/878) Fixed date-only query ranges across shared, Job, Notice, System and Workflow frontend clients and added compatible backend `LocalDateTime` date binding. Packages: Mango Maven `1.0.42`, `io.mango:mango-docs-bundle:1.0.42`, direct npm packages `@mango/common`, `@mango/job`, `@mango/notice`, `@mango/system`, `@mango/workflow`, their generated dependency closure and `@mango/cli@1.2.2`. Business Adaptation: date-only filters now cover the complete selected days; consumers that need narrower boundaries should continue sending explicit date-time values.
- [PR #880](https://github.com/HardyDou/mango/pull/880) Fixed Resource Bootstrap consumption of packaged `FILE_ASSET` content-addressed objects. Packages: Mango Maven `1.0.42`, `io.mango:mango-docs-bundle:1.0.42`, `@mango/cli@1.2.2`. Business Adaptation: aggregate consumers receive the correction automatically; custom declaration producers must preserve the canonical object-bundle layout and checksum.

### Fixed

- Normalize date-only start and end boundaries to `00:00:00` and `23:59:59` in the shared helper and the Job, Notice, System and Workflow API clients while preserving complete date-time input.
- Accept `yyyy-MM-dd` query parameters for backend `LocalDateTime` binding as the start of that day without changing existing full date-time formats.
- Resolve packaged `FILE_ASSET` bytes from `META-INF/mango/files.bundle/objects/{sha256}` during Resource Bootstrap and retain canonical checksum validation.

### Changed

- Advance the generated CLI Maven compatibility matrix to `1.0.42` and project the complete exact npm dependency closure from the five direct patch Changesets; PMO and its Skill bundle remain at `1.4.2`.

### Versions

- Mango Maven non-application reactor and `io.mango:mango-docs-bundle`: `1.0.41` to `1.0.42`.
- Direct npm packages: `@mango/common` `2.0.0` to `2.0.1`; `@mango/job` `1.0.30` to `1.0.31`; `@mango/notice` `1.0.42` to `1.0.43`; `@mango/system` `1.0.35` to `1.0.36`; `@mango/workflow` `1.0.43` to `1.0.44`.
- Generated dependency closure: `@mango/admin-extension` `1.0.2` to `1.0.3`; `@mango/ai` `1.1.0` to `1.1.1`; `@mango/auth` `1.0.29` to `1.0.30`; `@mango/file` `1.0.36` to `1.0.37`; `@mango/grid-layout` `1.0.19` to `1.0.20`; `@mango/grid-widgets` `1.0.25` to `1.0.26`; `@mango/home` `1.0.17` to `1.0.18`; `@mango/rbac` `1.0.27` to `1.0.28`; `@mango/site-shell` `1.0.15` to `1.0.16`; `@mango/admin-pages` `1.0.36` to `1.0.37`; `@mango/calendar` `1.0.37` to `1.0.38`; `@mango/cms` `1.0.26` to `1.0.27`; `@mango/link` `1.0.23` to `1.0.24`; `@mango/numgen` `1.0.38` to `1.0.39`; `@mango/payment` `1.0.29` to `1.0.30`; `@mango/template` `1.0.38` to `1.0.39`; `@mango/admin-shell` `1.0.64` to `1.0.65`; `@mango/workflow-business-example` `1.0.42` to `1.0.43`; `@mango/admin` `1.1.0` to `1.1.1`.
- `@mango/cli`: `1.2.1` to `1.2.2`. `@mango/pmo` remains `1.4.2` and is not republished.

### Published Packages

1. Mango Maven `--all-non-app` Catalog batch at `1.0.42`, followed by `io.mango:mango-docs-bundle:1.0.42`; application and capability-app fat JARs are excluded.
2. npm topology: `@mango/common@2.0.1` -> `@mango/admin-extension@1.0.3` -> `@mango/ai@1.1.1` -> `@mango/auth@1.0.30` -> `@mango/file@1.0.37` -> `@mango/grid-layout@1.0.20` -> `@mango/grid-widgets@1.0.26` -> `@mango/home@1.0.18` -> `@mango/rbac@1.0.28` -> `@mango/site-shell@1.0.16` -> `@mango/system@1.0.36` -> `@mango/admin-pages@1.0.37` -> `@mango/calendar@1.0.38` -> `@mango/cms@1.0.27` -> `@mango/job@1.0.31` -> `@mango/link@1.0.24` -> `@mango/notice@1.0.43` -> `@mango/numgen@1.0.39` -> `@mango/payment@1.0.30` -> `@mango/template@1.0.39` -> `@mango/workflow@1.0.44` -> `@mango/admin-shell@1.0.65` -> `@mango/workflow-business-example@1.0.43` -> `@mango/admin@1.1.1` -> `@mango/cli@1.2.2`.
3. Tag and GitHub Release `v2026.08.27-maven-1.0.42-date-resource-fixes` are created only after both registry roles and a clean pure-registry consumer verify the sealed candidate.

### Business Impact

- Date-only filters in shared and affected domain clients now include the whole selected start and end days. Existing explicit date-time values remain unchanged, and backend endpoints accept date-only `LocalDateTime` query parameters at the start of day.
- Resource Bootstrap can consume packaged file declarations produced by the build pipeline without trying to treat a classpath object as a local source file. Existing source-tree generation and checksum rules remain unchanged.
- Aggregate consumers receive the aligned Maven/npm/CLI tuple. Direct npm consumers must upgrade exact dependants together according to the generated topology.
- There is no database schema migration, application deployment, traffic change, permission grant, tenant-boundary change or application fat-JAR publication in this component release.

### Upgrade Estimate

- Audience: Mango platform maintainers, generated applications, direct consumers of the affected frontend packages, and custom Resource declaration producers.
- Engineering Effort: 30 to 90 minutes for generated aggregate consumers; 1 to 3 hours for direct consumers with custom date serialization or packaged Resource declarations.
- Execution Window: 1 to 3 hours including dependency upgrade, clean build, date-boundary regression and packaged Resource bootstrap verification.
- Service Downtime: no framework-mandated downtime; consuming applications may use their normal restart window to adopt the Maven and npm tuple.
- Rollback Effort: 15 to 45 minutes to restore Maven `1.0.41`, CLI `1.2.1` and the prior exact npm tuple; no database rollback is required by this batch.
- Assumptions: Node `22.23.1`, Java 21, clean dependency locks, configured publish and consume registries, representative date-range queries and a packaged Resource fixture.

### Upgrade Notes

1. Upgrade the Mango Maven BOM and non-application platform tuple to `1.0.42`; generated projects should use `@mango/cli@1.2.2`, which locks Maven `1.0.42`, PMO `1.4.2` and the generated npm tuple.
2. Upgrade direct npm consumers using the exact dependency closure in the publication topology. Date-only start/end values now cover full days; continue sending complete date-time strings when a narrower bound is required.
3. Custom packaged `FILE_ASSET` declaration producers must preserve `META-INF/mango/files.bundle/objects/{sha256}` and the declaration checksum. Source-tree inputs remain supported during manifest generation.
4. Run focused date-range tests at day boundaries and start a clean aggregate application containing a packaged file declaration; verify the file is materialized with the declared checksum.

### Verification

- Run the Catalog compiler, Git impact checker, release-plan checker, release-notes checker, capability documentation audit and repository local release checks under Node `22.23.1`.
- Prepare one sealed source archive, the complete non-application Maven/docs batch and the generated npm topology; reuse those exact hashes through publication and recovery without rebuilding.
- Require the Release PR checks on the exact prepared tree, then prove the merged `origin/main` tree equals the prepared tree before any registry write.
- Verify Maven POM/checksum evidence and npm integrity in both publish and consume roles, resolve the aggregate Maven consumer once, and run a clean pure consume-registry generated consumer.
- Consumer assertions cover date-only start/end normalization, explicit date-time preservation, backend date binding, packaged file object resolution, checksum validation and missing-object failure.

### Rollback

- Restore the consumer to Maven `1.0.41`, `@mango/cli@1.2.1` and the prior exact npm tuple; keep PMO at the compatible `1.4.2` unless restoring the entire previous tuple.
- No database or business data is changed by publication. Application rollback remains the consuming project's controlled dependency and restart procedure.
- Never overwrite immutable `1.0.42`, `1.2.2` or npm package coordinates. If publication becomes partial or ambiguous, retain the same prepared candidate and use `mango release status` followed by authorized `mango release repair`.

### Audit History

- PR #875 prepared the previous `1.0.41` batch and PR #876 closed it after immutable publication; both belong to the successful baseline and are not release-bearing changes in this batch.
- The previous Tag and Release `v2026.08.27-maven-1.0.41-workflow-resource-release` remain unchanged.

## v2026.08.27-maven-1.0.41-workflow-resource-release - 2026-08-27

Status: `PUBLISHED_AND_VERIFIED`. Canonical manifest SHA-256 `71b74be938f4b0b7c27c1dd0d4baae595d8ea402a43d868f6b75e698082919c6` for plan `748025ecf10314bb44cd42a2e51faec7cbebde1b1d51dcb890dced6ec266d92c` and prepared candidate `ae9058056f54ff6b46a828e25db7bbfbf58ee1213589bc96fe7680ef1fb7a8b5` is `COMPLETED`: all 192 Maven/docs coordinates and `@mango/cli@1.2.1` match the sealed candidate in both publish and consume registries, the pure consume-registry consumer passed, and Tag plus GitHub Release are `CREATED_AND_VERIFIED`.

### Pull Requests

- [PR #872](https://github.com/HardyDou/mango/pull/872) Fixed Workflow business-apply reads to reuse the declared business data-permission contract. Packages: Mango Maven `1.0.41`, `io.mango:mango-docs-bundle:1.0.41`, `@mango/cli@1.2.1`. Business Adaptation: declare the workflow code and provide a custom data-permission provider when the default creator/assignee/handled-user policy is insufficient.
- [PR #873](https://github.com/HardyDou/mango/pull/873) Fixed Resource cross-module menu bootstrap ordering by loading module dependencies from declaration envelopes. Packages: Mango Maven `1.0.41`, `io.mango:mango-docs-bundle:1.0.41`, `@mango/cli@1.2.1`. Business Adaptation: aggregate consumers receive the built-in menu dependencies automatically; direct Resource declarations may use `moduleDependencies` in JSON or `module-dependencies` in YAML.

### Fixed

- Apply the Workflow business data-permission contract consistently to business-apply detail reads and preserve workflow-code identity for reusable provider selection.
- Load and validate Resource declaration module dependencies before topological bootstrap, including consistency checks across multiple files in one module.

### Changed

- Declare cross-module menu prerequisites for the built-in platform Resource manifests.
- Advance the generated CLI Maven compatibility matrix to `1.0.41`; PMO and its Skill bundle remain at `1.4.2`.

### Versions

- Mango Maven non-application reactor and `io.mango:mango-docs-bundle`: `1.0.40` to `1.0.41`.
- `@mango/cli`: `1.2.0` to `1.2.1`.
- `@mango/pmo` remains `1.4.2`; all other npm coordinates remain at the successful `1.0.40` baseline versions and are not republished.

### Published Packages

1. Mango Maven `--all-non-app` Catalog batch at `1.0.41`, followed by `io.mango:mango-docs-bundle:1.0.41`; application and capability-app fat JARs are excluded.
2. `@mango/cli@1.2.1` after the Maven/docs batch.
3. Tag and GitHub Release `v2026.08.27-maven-1.0.41-workflow-resource-release` only after immutable registry and clean-consumer verification.

### Business Impact

- Workflow consumers receive tenant-scoped business-apply read authorization through the default creator/assignee/handled-user policy or a workflow-code-specific custom provider.
- Resource Bootstrap honors declaration-level module dependencies and fails before handler execution on missing, cyclic or conflicting dependencies.
- There is no database schema migration, application deployment, traffic change, automatic permission grant or application fat-JAR publication.

### Upgrade Estimate

- Audience: Mango platform maintainers, generated applications, and direct Workflow or Resource consumers.
- Engineering Effort: 30 to 90 minutes for generated aggregate consumers; 1 to 3 hours for direct consumers with custom permission providers or Resource declarations.
- Execution Window: 1 to 3 hours including dependency upgrade, clean build and focused authorization/bootstrap regression.
- Service Downtime: no framework-mandated downtime; applications may use their normal restart window.
- Rollback Effort: 15 to 45 minutes to restore Maven `1.0.40` and CLI `1.2.0`.
- Assumptions: Node `22.23.1`, Java 21, clean locks, configured registries and representative tenant users.

### Upgrade Notes

1. Upgrade the Maven BOM and non-application platform tuple to `1.0.41`; generated projects should use `@mango/cli@1.2.1` with PMO `1.4.2`.
2. Custom Workflow visibility must declare a stable workflow code and register a matching `WorkflowBusinessApplyDataPermissionProvider`.
3. Direct Resource declarations may add `moduleDependencies` in JSON or `module-dependencies` in YAML; repeated lists for one module must remain identical.
4. Verify allowed and denied tenant users plus successful cross-module menu finalization before application adoption.

### Verification

- Require Catalog, Git impact, release plan, release notes, capability documentation and local release checks under Node `22.23.1`.
- Seal the complete Maven/docs batch and CLI tarball once, require protected checks on the exact prepared tree, and prove the merged tree is identical before publication.
- Verify both registry roles, an aggregate Maven consumer and a clean pure consume-registry generated consumer before Tag or GitHub Release creation.

### Rollback

- Restore Maven `1.0.40` and `@mango/cli@1.2.0`; PMO can remain at compatible `1.4.2`.
- Never overwrite immutable coordinates. For partial or ambiguous publication, retain the same prepared candidate and use `status` then authorized `repair`.

### Audit History

- PR #868 and PR #869 belong to the completed `1.0.40` baseline and are not release-bearing changes in this batch.
- Initial local candidate `6b2e59d29dd3af06336413b38fbb7e9357d4251b4d835f34c26ac5c301ce7ab2` reached `READY` but failed the final governance suite before any remote write because the Workflow business guide duplicated long-term rule wording. The replacement source links the PMO rule source instead.
- The previous Tag and Release `v2026.08.26-maven-1.0.40-ai-resource-platform-release` remain unchanged.

## v2026.08.26-maven-1.0.40-ai-resource-platform-release - 2026-08-26

Status: `PUBLISHED_AND_VERIFIED`. Canonical manifest SHA-256 `7d2830aa837e81454e2f190c7ce68b63885f9e4c92a11a24a6b50d989a56d8a7` for plan `7900477b28fceb4a64efe877743eaf1f5a32c5f48fe62a6390b408be0725c8fa` and prepared candidate `a5c63488c40263eb3258550ce7686ddb0933d7d0cf30c63297eae9e6a23a14a7` is `COMPLETED`: all 192 Maven/docs coordinates and all 28 npm packages match the sealed candidate in both publish and consume registries, the pure consume-registry consumer passed, and Tag plus GitHub Release are `CREATED_AND_VERIFIED`.

### Pull Requests

- [PR #850](https://github.com/HardyDou/mango/pull/850) Fixed release baseline carry-forward and Node runtime validation. Packages: `@mango/cli@1.2.0`. Business Adaptation: release operators must use Node `22.23.1` and retain completed Maven evidence across npm-only closeout.
- [PR #852](https://github.com/HardyDou/mango/pull/852) Added build-time Resource manifests, content-addressed file bundles and environment-level module receipts. Packages: Mango Maven `1.0.40`, `io.mango:mango-docs-bundle:1.0.40`, `@mango/pmo@1.4.2`. Business Adaptation: generated and existing applications must run the Resource Bootstrap candidate/finalize lifecycle and preserve receipt storage across restarts.
- [PR #853](https://github.com/HardyDou/mango/pull/853) Fixed historical `AUTH_ROLE_DATA_SCOPE` FINALIZE cleanup by persisted target identity. Packages: Mango Maven `1.0.40`, `io.mango:mango-docs-bundle:1.0.40`. Business Adaptation: operators must repair inconsistent historical Registry target identities instead of relying on a business-key fallback.
- [PR #854](https://github.com/HardyDou/mango/pull/854) Added the Spring AI management platform and unified service workbench. Packages: Mango Maven `1.0.40`, `@mango/ai-api@1.1.0`, `@mango/ai@1.1.0`, `@mango/http-client@1.0.1`, `@mango/common@2.0.0`, `@mango/admin-shell@1.0.64`, `@mango/admin@1.1.0`, `@mango/cli@1.2.0`. Business Adaptation: configure an enabled AI provider/model, inject the required Chat stream provider, and verify authenticated chat, attachment and structured-service flows.
- [PR #855](https://github.com/HardyDou/mango/pull/855) Changed the release intent, public component contracts and consumer migration documentation for the AI batch. Packages: all 28 npm coordinates in this plan plus Mango Maven `1.0.40`. Business Adaptation: upgrade the complete generated tuple rather than selecting only the eight directly declared packages.
- [PR #858](https://github.com/HardyDou/mango/pull/858) Fixed AI service request IDs to use Mango's Web Crypto compatibility API. Packages: `@mango/ai@1.1.0`, `@mango/admin@1.1.0`, `@mango/cli@1.2.0`. Business Adaptation: none; consumers receive the browser compatibility correction through the complete tuple.
- [PR #860](https://github.com/HardyDou/mango/pull/860) Fixed deterministic formatting of the canonical PMO Codex plugin manifest. Packages: `@mango/pmo@1.4.2`, `@mango/cli@1.2.0`. Business Adaptation: none; plugin capabilities and configuration remain unchanged.
- [PR #861](https://github.com/HardyDou/mango/pull/861) Fixed the frontend standards recovery lock to cover the complete 32-package candidate set. Packages: release-governance configuration only. Business Adaptation: none; this restores release verification without changing consumer runtime behavior.
- [PR #863](https://github.com/HardyDou/mango/pull/863) Fixed successful-baseline anchoring after protected squash merges by resolving an exact first-parent tree match. Packages: release-planner source only. Business Adaptation: none; release operators receive fail-closed planning across squash-merged Release PRs.
- [PR #865](https://github.com/HardyDou/mango/pull/865) Fixed Release PR classification on clean runners by installing pnpm before deterministic PMO projection. Packages: release workflow and validation tests only. Business Adaptation: none; this restores the protected Release PR check on a clean Runner.
- [PR #867](https://github.com/HardyDou/mango/pull/867) Fixed Release PR classification by installing the frozen `mango-ui` dependency graph before Catalog projection. Packages: release workflow only. Business Adaptation: none; clean runners can import the declared TypeScript dependency during protected classification.

### Fixed

- Preserve completed Maven evidence when a prior npm-only closeout becomes the baseline for the next release plan.
- Disable historical Authorization role data scopes by the exact persisted Registry target and owning tenant, while failing closed on inconsistent identity fields.
- Keep browser streaming responses alive until the consumer finishes or cancels the stream.
- Use the browser-compatible UUID helper for AI service request correlation.
- Keep the PMO plugin manifest deterministic under the release formatter.
- Cover the complete npm candidate set in dependency recovery and anchor squash-merged successful baselines by exact tree identity.
- Install pnpm and the frozen frontend dependency graph before Release PR projection classification on a clean CI Runner.

### Added

- Add build-time Resource module manifests, content-addressed file bundles, incremental receipts and recoverable EXPAND/FINALIZE processing.
- Add Spring AI provider/model configuration, prompt and skill management, chat conversations, attachments, model switching and structured AI service invocation.
- Add the AI frontend packages and their Admin aggregation, CLI module projection and public component contracts.

### Changed

- Require `ChatProps.stream` consumers to provide an explicit `ChatStreamProvider`; this is the intentional `@mango/common@2.0.0` compatibility break.
- Make release commands reject unsupported Node runtimes before plan, lock or registry access.
- Correct PMO Maven impact classification so nested test-fixture POMs under source trees are not treated as Reactor modules.
- Publish the full non-application Maven platform batch because the successful baseline-to-candidate Git impact includes Maven production sources.

### Versions

- Mango Maven non-app reactor and `io.mango:mango-docs-bundle`: `1.0.39` to `1.0.40`.
- Direct npm packages: `@mango/ai-api` `1.0.0` to `1.1.0`; `@mango/http-client` `1.0.0` to `1.0.1`; `@mango/common` `1.0.27` to `2.0.0`; `@mango/ai` `1.0.0` to `1.1.0`; `@mango/pmo` `1.4.1` to `1.4.2`; `@mango/admin-shell` `1.0.63` to `1.0.64`; `@mango/admin` `1.0.69` to `1.1.0`; `@mango/cli` `1.1.1` to `1.2.0`.
- Dependency closure: `@mango/admin-extension` `1.0.1` to `1.0.2`; `@mango/auth` `1.0.28` to `1.0.29`; `@mango/file` `1.0.35` to `1.0.36`; `@mango/grid-layout` `1.0.18` to `1.0.19`; `@mango/grid-widgets` `1.0.24` to `1.0.25`; `@mango/home` `1.0.16` to `1.0.17`; `@mango/rbac` `1.0.26` to `1.0.27`; `@mango/site-shell` `1.0.14` to `1.0.15`; `@mango/system` `1.0.34` to `1.0.35`; `@mango/admin-pages` `1.0.35` to `1.0.36`; `@mango/calendar` `1.0.36` to `1.0.37`; `@mango/cms` `1.0.25` to `1.0.26`; `@mango/job` `1.0.29` to `1.0.30`; `@mango/link` `1.0.22` to `1.0.23`; `@mango/notice` `1.0.41` to `1.0.42`; `@mango/numgen` `1.0.37` to `1.0.38`; `@mango/payment` `1.0.28` to `1.0.29`; `@mango/template` `1.0.37` to `1.0.38`; `@mango/workflow` `1.0.42` to `1.0.43`; `@mango/workflow-business-example` `1.0.41` to `1.0.42`.

### Published Packages

1. Mango Maven `--all-non-app` Catalog batch: 191 non-application reactor coordinates at `1.0.40`, followed by `io.mango:mango-docs-bundle:1.0.40`; application and capability-app fat JARs are excluded.
2. npm topology: `@mango/ai-api@1.1.0` -> `@mango/http-client@1.0.1` -> `@mango/common@2.0.0` -> `@mango/admin-extension@1.0.2` -> `@mango/ai@1.1.0` -> `@mango/auth@1.0.29` -> `@mango/file@1.0.36` -> `@mango/grid-layout@1.0.19` -> `@mango/grid-widgets@1.0.25` -> `@mango/home@1.0.17` -> `@mango/pmo@1.4.2` -> `@mango/rbac@1.0.27` -> `@mango/site-shell@1.0.15` -> `@mango/system@1.0.35` -> `@mango/admin-pages@1.0.36` -> `@mango/calendar@1.0.37` -> `@mango/cms@1.0.26` -> `@mango/job@1.0.30` -> `@mango/link@1.0.23` -> `@mango/notice@1.0.42` -> `@mango/numgen@1.0.38` -> `@mango/payment@1.0.29` -> `@mango/template@1.0.38` -> `@mango/workflow@1.0.43` -> `@mango/admin-shell@1.0.64` -> `@mango/workflow-business-example@1.0.42` -> `@mango/admin@1.1.0` -> `@mango/cli@1.2.0`.
3. Tag and GitHub Release `v2026.08.26-maven-1.0.40-ai-resource-platform-release` are created only after both registry roles and a clean pure-registry consumer verify the sealed candidate.

### Business Impact

- AI consumers gain provider/model administration, prompt/skill management, authenticated streaming chat, attachment handling and structured service execution. Built-in providers remain disabled without valid configuration.
- `@mango/common` Chat consumers must provide a stream adapter; aggregate consumers receive the matching Admin and CLI projections in the same tuple.
- Resource Bootstrap persists module receipts and file-bundle identities. Existing application databases are upgraded through Flyway and the managed Bootstrap lifecycle; this release does not reset or delete business data.
- Authorization cleanup is stricter: stale or inconsistent Registry target identities stop explicitly and require data correction.
- There is no application deployment, traffic change, automatic role grant or application fat-JAR publication in this component release.

### Upgrade Estimate

- Audience: Mango platform maintainers and business applications consuming AI, Resource Bootstrap, Authorization, Admin, CLI or PMO artifacts.
- Engineering Effort: 1 to 3 hours for generated aggregate consumers; 3 to 8 hours for direct package consumers that must add a Chat stream provider and configure AI models.
- Execution Window: 2 to 6 hours including dependency upgrade, database migration in a non-production environment, focused regression and registry-only consumer verification.
- Service Downtime: no framework-mandated downtime; applications may choose a normal restart window for Maven and Flyway adoption.
- Rollback Effort: 30 to 90 minutes to restore the prior compatible tuple and application configuration; database rollback depends on the consumer's verified backup and migration policy.
- Assumptions: Node `22.23.1`, Java 21, clean dependency locks, configured publish/consume registries, a verified database backup for application adoption, and valid provider credentials supplied outside source control.

### Upgrade Notes

1. Upgrade Maven to `1.0.40` and the complete npm tuple in the published topology; do not combine `@mango/common@2.0.0` with older Admin or CLI projections.
2. Direct Chat consumers must implement and pass `ChatStreamProvider` through the required `stream` prop; verify success, cancellation and error completion.
3. Configure at least one enabled AI provider and compatible model before using chat or structured services. Keep provider secrets in the consumer's secret-management path.
4. Run Flyway and Resource Bootstrap against a non-production database first, then verify module receipts, file bundles and FINALIZE behavior. Correct stale Authorization Registry target identities if the fail-closed check reports a mismatch.
5. Upgrade PMO and CLI together to `@mango/pmo@1.4.2` and `@mango/cli@1.2.0`, then run the project PMO upgrade/check and generated-project verification entry points.

### Verification

- Recompute the Catalog-bound plan and require digest equality after release notes, package versions, lockfile, PMO projection and CLI release matrix are committed.
- Prepare must seal one source archive, all 192 Maven/docs coordinates and all 28 npm tarballs, then pass mixed local-artifact plus consume-registry validation without rebuilding.
- The Release PR must pass `frontend-pr-quality`, `pmo-doc-check` and `pr-contract-check` on the exact prepared tree.
- Publish must verify POM/checksum evidence for every Maven coordinate, integrity for every npm tarball in both roles, an aggregate Maven consumer and a clean pure consume-registry business consumer before Tag or GitHub Release creation.
- Representative consumer acceptance must cover Resource Bootstrap receipt reuse, Authorization historical data-scope cleanup, Admin AI configuration, authenticated streaming chat, attachments, structured service execution and production frontend build.

### Rollback

- Restore Maven `1.0.39`, `@mango/common@1.0.27`, `@mango/ai-api@1.0.0`, `@mango/ai@1.0.0`, `@mango/admin@1.0.69`, `@mango/admin-shell@1.0.63`, `@mango/pmo@1.4.1`, `@mango/cli@1.1.1` and the corresponding prior dependency closure; never overwrite immutable `1.0.40` or npm coordinates.
- Preserve and restore the consumer database only through its verified backup/migration procedure. The Mango artifact publisher does not roll back or delete application data.
- If publication state becomes partial or ambiguous, keep the same prepared candidate and use `mango release status` followed by authorized `mango release repair`; do not rebuild or republish verified coordinates.

### Audit History

- PR #849 closed the previous PMO/CLI publication and is not a release-bearing change in this batch.
- PR #866 was a superseded Release PR candidate that never merged and performed no registry, Tag or GitHub Release write.
- The first publication process dispatched all 192 Maven coordinates successfully, then stopped while recording command evidence because the result loop did not resolve each coordinate's publication record. Read-only status proved every dispatched Maven coordinate matched the sealed candidate in both registry roles; authorized repair reused the same candidate, skipped all verified Maven writes, published the untouched npm tuple and completed consumer, Tag and GitHub Release verification. The closeout fixes that result-record lookup for future releases.
- The previous immutable Tag and Release `v2026.08.22-pmo-1.4.1-cli-1.1.1-release` remain unchanged.

## v2026.08.22-pmo-1.4.1-cli-1.1.1-release - 2026-08-22

Status: `PUBLISHED_AND_VERIFIED`. Canonical manifest SHA-256 `3b4b695c86f9ff24763423696ab543dcf6483d25a3e5e5656593328902cc622f` for plan `a948d84b41cbdb2dcedad09e874440c46a94cc2b9c154ac182f65a08bcc99692` and prepared candidate `a89efa10c81dbd8c35a264d8a0f2da944f629fa8c29f92233a985ec8510d99b2` is `COMPLETED`: `@mango/pmo@1.4.1` and `@mango/cli@1.1.1` match their sealed SHA-256/SRI in both npm registry roles, the pure consume-registry consumer passed, and Tag plus GitHub Release are `CREATED_AND_VERIFIED`. Mango Maven and `io.mango:mango-docs-bundle` remain at `1.0.39`.

### Pull Requests

- [PR #847](https://github.com/HardyDou/mango/pull/847) Changed Mango release verification to use bounded parallel Maven publication, POM-first remote checks and one aggregate clean Maven consumer. Packages: `@mango/pmo@1.4.1`, `@mango/cli@1.1.1`. Business Adaptation: release operators use default `basic` Maven verification and opt into `full` only for a per-JAR audit.
- [PR #848](https://github.com/HardyDou/mango/pull/848) Published and verified the immutable PMO/CLI npm batch. Merge commit: `0492deb336ba38c939aae0f8a200d33ad46f74bb`.

### Fixed

- Keep Maven release evidence complete while removing redundant per-JAR remote downloads from the default verification path.

### Added

### Changed

- Bound Maven publication and consume-registry visibility concurrency at 16 by default, preserving per-coordinate journal and recovery evidence.
- Use one aggregate clean Maven consumer for the sealed batch.

### Versions

- `@mango/pmo`: `1.4.0` to `1.4.1`.
- `@mango/cli`: `1.1.0` to `1.1.1`.
- Maven remains `1.0.39`; no Maven coordinate is republished.

### Published Packages

1. `@mango/pmo@1.4.1`.
2. `@mango/cli@1.1.1`.
3. No Maven, application fat JAR or unchanged npm coordinate is published.

### Business Impact

- Release operators receive a shorter default Maven verification path with the same immutable journal and fail-closed recovery behavior.
- Runtime consumers have no API, database, permission, tenant or service configuration migration.

### Upgrade Estimate

- Audience: Mango maintainers and release operators; runtime consumers do not need an upgrade.
- Engineering Effort: 10 to 20 minutes for PMO/CLI upgrade and verification.
- Execution Window: 15 to 30 minutes including clean consumer and registry back-checks.
- Service Downtime: none.
- Rollback Effort: 5 to 15 minutes to restore PMO `1.4.0` and CLI `1.1.0`.
- Assumptions: configured npm registries, clean locks and Maven `1.0.39` consume access.

### Upgrade Notes

1. Upgrade the release operator tuple to `@mango/pmo@1.4.1` and `@mango/cli@1.1.1` together.
2. Keep Maven at `1.0.39` for this npm-only candidate.
3. Use `MANGO_RELEASE_MAVEN_VERIFY_MODE=full` only for an explicitly requested per-JAR audit.

### Verification

- `pnpm -C mango-ui release:test` passed `80/80`, including bounded Maven concurrency, verification modes and aggregate consumer generation.
- Release PR #848 passed `frontend-pr-quality`, `pmo-doc-check` and `pr-contract-check`; merge commit `0492deb336ba38c939aae0f8a200d33ad46f74bb` retained prepared source commit `8998c5dcf1a6a94d9f95007d5f04d20cb551ccb8` and tree `ee41a5f69998f9dba737eec14224dd4be20b5af8`.
- The completed manifest records `VERIFIED` publication journal entries for both sealed npm tarballs. Hosted and group registry reads match `@mango/pmo@1.4.1` SHA-256 `530492ab4be19d74a313b0cd08b94a22ae708b7605bf756311e4b3c16d47a1dd` and `@mango/cli@1.1.1` SHA-256 `d374f37aaf25bb0c2138632967e1140cf406596af3359934bcab1cabeb376be2`.
- A clean consumer resolved only the consume-registry tuple and passed typecheck plus production build before immutable publication completion.
- Tag [`v2026.08.22-pmo-1.4.1-cli-1.1.1-release`](https://github.com/HardyDou/mango/releases/tag/v2026.08.22-pmo-1.4.1-cli-1.1.1-release) points to the prepared source and the non-draft, non-prerelease GitHub Release is `CREATED_AND_VERIFIED`.
- Local audit evidence: `.runtime/mango-release/a948d84b41cbdb2dcedad09e874440c46a94cc2b9c154ac182f65a08bcc99692/manifest.json`.

### Rollback

- Restore PMO `1.4.0` and CLI `1.1.0`; never overwrite or republish immutable coordinates.

### Audit History

- This closeout updates the successful-release baseline and documentation only; it does not republish any coordinate or move the immutable Tag/Release.

## v2026.08.22-maven-1.0.39-platform-content-fileproc-release - 2026-08-22

Status: `PUBLISHED_AND_VERIFIED`. Canonical manifest SHA-256 `7848cf85826e9aac4e62835a1c355d567a71759dc96f4164c74f24e9cba2e47b` for plan `b0ffa4e09c67dcacb98e70f3c9e8f02600a988603393619796c1a78300ca8c7c` and prepared candidate `9e6023400991ee7b8007a8b5297b42b113071df4c00d984174d176bf8c40ef7f` is `COMPLETED`: all 192 sealed Mango Maven non-app/docs coordinates at `1.0.39` and all five sealed npm packages ending at `@mango/cli@1.1.0` match in their publish and consume registries, the pure consume-registry consumer passed, and GitHub Release `v2026.08.22-maven-1.0.39-platform-content-fileproc-release` is `CREATED_AND_VERIFIED`.

### Pull Requests

- [PR #839](https://github.com/HardyDou/mango/pull/839) Changed the PMO frontend-page baseline opt-out contract. Packages: `@mango/pmo@1.4.0`, `@mango/cli@1.1.0`. Business Adaptation: upgrade the tuple and use only the explicit boolean opt-out.
- [PR #840](https://github.com/HardyDou/mango/pull/840) Fixed Admin Shell confirmation cancellation and close handling. Packages: `@mango/admin-shell@1.0.63`, `@mango/admin@1.0.69`, `@mango/cli@1.1.0`. Business Adaptation: verify cancel/close behavior in shell-created applications.
- [PR #841](https://github.com/HardyDou/mango/pull/841) Changed the frontend-quality workflow pause contract. Packages: release tooling source only. Business Adaptation: none; maintainers follow the stable required-check policy.
- [PR #843](https://github.com/HardyDou/mango/pull/843) Added OFD conversion and document signing. Packages: Maven non-app reactor and `io.mango:mango-docs-bundle:1.0.39`, `@mango/template@1.0.37`. Business Adaptation: configure and test signing material in a non-production environment.
- [PR #844](https://github.com/HardyDou/mango/pull/844) Changed Catalog-bound release planning and sealed publication recovery. Packages: `@mango/pmo@1.4.0`, `@mango/admin@1.0.69`, `@mango/template@1.0.37`, `@mango/cli@1.1.0`. Business Adaptation: none for runtime consumers; release operators use the latest state machine.

### Added

- Add OFD conversion and document-signing APIs, providers, starter wiring and capability documentation.

### Fixed

- Treat confirmation cancellation and dialog close as expected Admin Shell interactions.

### Changed

- Make the PMO frontend-page baseline opt-out explicit and fail-closed.
- Make the Catalog and sealed candidate manifest the source of truth for platform publication and recovery.

### Versions

- Maven non-app reactor and docs bundle: `1.0.38` to `1.0.39`.
- `@mango/admin-shell`: `1.0.62` to `1.0.63`; `@mango/pmo`: `1.3.16` to `1.4.0`; `@mango/template`: `1.0.36` to `1.0.37`; `@mango/admin`: `1.0.68` to `1.0.69`; `@mango/cli`: `1.0.111` to `1.1.0`.

### Published Packages

1. Mango Maven `--all-non-app` reactor and `io.mango:mango-docs-bundle:1.0.39` — `PUBLISHED_AND_VERIFIED`; all 192 coordinates match through Maven releases/public.
2. `@mango/admin-shell@1.0.63` -> `@mango/pmo@1.4.0` -> `@mango/template@1.0.37` -> `@mango/admin@1.0.69` -> `@mango/cli@1.1.0` — `PUBLISHED_AND_VERIFIED`; npm hosted/group integrity matches every sealed tarball.
3. Tag and GitHub Release `v2026.08.22-maven-1.0.39-platform-content-fileproc-release` — `CREATED_AND_VERIFIED` after pure consume-registry verification.

### Business Impact

- Consumers gain OFD conversion/signing and corrected Admin Shell cancellation semantics. PMO consumers gain an explicit frontend baseline opt-out; no application fat JAR or production database operation is included.

### Upgrade Estimate

- Audience: consumers of fileproc/docsign, Admin Shell or PMO/CLI governance.
- Engineering Effort: 30 to 90 minutes for generated consumers; 2 to 4 hours for signing integrations.
- Execution Window: 1 to 3 hours for upgrade, focused tests and consume-registry verification.
- Service Downtime: none required by the framework artifacts.
- Rollback Effort: 15 to 60 minutes to restore the prior compatible tuple.
- Assumptions: registry access, clean locks, compatible JDK/PDF/OFD libraries and non-production signing fixtures.

### Upgrade Notes

1. Upgrade Maven to `1.0.39` and install `@mango/cli@1.1.0` or the exact managed npm matrix.
2. Keep the PMO baseline enabled unless an explicit boolean `false` is reviewed and intended.
3. Validate OFD conversion, signing, verification and Admin Shell cancel/close behavior before business deployment.

### Verification

- Release PR #845 passed all seven required checks; merge commit `922a8e7cff981b9fccf185afa6eeba1b3d964a71` retained sealed source tree `c024dbf3542922ff74c54468944f9311fa60c5df`.
- Publication journal records `VERIFIED` for all 192 Maven coordinates and all five npm packages; read-only `release status` confirmed the publish and consume registry copies.
- A clean consumer resolved the Maven and npm tuple only through Maven public and npm group before Tag or GitHub Release creation.
- Tag `v2026.08.22-maven-1.0.39-platform-content-fileproc-release` points to sealed source commit `8dfabade82fd8cf7de8ec1b267085b1e091367ce`; its tree matches `origin/main`, and the GitHub Release is non-draft and non-prerelease.

### Rollback

- Restore Maven `1.0.38`, CLI `1.0.111`, PMO `1.3.16`, Admin Shell `1.0.62`, Template `1.0.36` and Admin `1.0.68`; never overwrite immutable coordinates.

### Audit History

- Release PR #845 sealed and published the final candidate; this closeout updates the successful-release baseline and documentation only and does not move the release tag.

## v2026.08.19-maven-1.0.38-wecom-identity-notice-security-release - 2026-08-19

Status: `PUBLISHED_AND_VERIFIED`. Canonical manifest SHA-256 `b0eebb391ca1302d9f6e78016c34226b98bac36a01402477d704986e2bc89acf` for plan `5adf1a66c8b2a658903015f8a9c91a6041b66ade7dffc96283074650135a7a5f` is `COMPLETED`: all 188 sealed Mango Maven non-app/docs coordinates at `1.0.38` and all 17 sealed npm packages ending at `@mango/cli@1.0.111` match in their publish and consume registries, the pure consume-registry consumer passed, and GitHub Release `v2026.08.19-maven-1.0.38-wecom-identity-notice-security-release` is `CREATED_AND_VERIFIED`.

### Pull Requests

- [PR #827](https://github.com/HardyDou/mango/pull/827) Fixed Notice channel configuration so non-secret values round-trip while manually configured secrets are encrypted, masked by default, revealed only through an authorized single-field API, and audited. Packages: Mango Maven `1.0.38`, `@mango/notice@1.0.41`, exact runtime dependents, and `@mango/cli@1.0.111`. Business Adaptation: upgrade the aligned backend/frontend matrix, grant `notice:channel:secret:view` only to authorized administrators, configure Mango Crypto before saving manual secrets, and verify existing channels through the management page.
- [PR #828](https://github.com/HardyDou/mango/pull/828) Fixed the Notice JSON editor so configured secret fields retain the same mask and one-field reveal semantics as form mode. Packages: `@mango/notice@1.0.41`, exact runtime dependents, and `@mango/cli@1.0.111`. Business Adaptation: direct Notice consumers must upgrade the complete frontend tuple and verify both form and JSON channel editing modes.
- [PR #829](https://github.com/HardyDou/mango/pull/829) Changed WeCom identity ownership so profile display and delivery use the Identity binding snapshot, profile refresh updates only the current binding, and administrative synchronization maintains Identity bindings instead of a parallel Notice account source. Packages: Mango Maven `1.0.38`, `@mango/auth@1.0.28`, `@mango/rbac@1.0.26`, `@mango/notice@1.0.41`, exact runtime dependents, and `@mango/cli@1.0.111`. Business Adaptation: upgrade Maven and the complete npm tuple together, back up the database, let Flyway apply Identity V3/V4, configure WeCom member-read visibility and trusted IPs where refresh is enabled, and validate delivery against authorized test credentials.
- [PR #830](https://github.com/HardyDou/mango/pull/830) Changed the WeCom profile guide to state the actual runtime ownership boundary. Packages: `io.mango:mango-docs-bundle:1.0.38`. Business Adaptation: no code or configuration change; use the corrected guide for profile refresh validation.
- [PR #832](https://github.com/HardyDou/mango/pull/832) Changed the outer Release-only required check registry route; the next protected Release PR proved nested pnpm still used the internal registry. Packages: Mango release tooling source only; no standalone coordinate. Business Adaptation: none; business runtime behavior is unchanged.
- [PR #834](https://github.com/HardyDou/mango/pull/834) Fixed nested pnpm registry propagation with `PNPM_CONFIG_REGISTRY` and added a workflow regression contract. Packages: Mango release tooling source only; no standalone coordinate. Business Adaptation: none; published package contents and business runtime behavior are unchanged.

### Fixed

- Preserve non-sensitive Notice channel configuration values while preventing ordinary configuration reads from returning secret plaintext; encrypt manual secrets, mask them in form/JSON modes, and constrain one-field reveal by permission, tenant, whitelist, audit and `no-store`.
- Show complete WeCom identity nickname/avatar snapshots and refresh only the current binding without destroying a valid snapshot when provider lookup fails.
- Keep the protected Release-only frozen lockfile check runnable on GitHub-hosted runners by propagating the public registry to nested pnpm without weakening its blocking semantics.

### Changed

- Make Identity external bindings the single WeCom identity source for profile display, administrative synchronization and Notice delivery; apply bounded Identity V3/V4 migrations.
- Publish exact-version frontend dependents and CLI matrix generated by the release plan so immutable aggregators never point at the previous direct package versions.
- Include the corrected WeCom profile refresh guide in `io.mango:mango-docs-bundle:1.0.38`.

### Versions

- Mango Maven non-app reactor and docs bundle: `1.0.37` to `1.0.38`.
- Direct npm: Auth `1.0.27` to `1.0.28`; RBAC `1.0.25` to `1.0.26`; Notice `1.0.40` to `1.0.41`.
- Dependency closure: System `1.0.34`, Admin Pages `1.0.35`, Calendar `1.0.36`, CMS `1.0.25`, Job `1.0.29`, Link `1.0.22`, Numgen `1.0.37`, Payment `1.0.28`, Template `1.0.36`, Workflow `1.0.42`, Admin Shell `1.0.62`, Workflow Example `1.0.41`, Admin `1.0.68`.
- CLI: `1.0.110` to `1.0.111`; PMO remains `1.3.16` and absent npm coordinates remain unchanged.

### Published Packages

1. Mango Maven `1.0.38` complete non-app reactor and `io.mango:mango-docs-bundle:1.0.38`.
2. `@mango/auth@1.0.28`, `@mango/rbac@1.0.26`, `@mango/system@1.0.34`, `@mango/admin-pages@1.0.35`.
3. `@mango/calendar@1.0.36`, `@mango/cms@1.0.25`, `@mango/job@1.0.29`, `@mango/link@1.0.22`, `@mango/notice@1.0.41`, `@mango/numgen@1.0.37`, `@mango/payment@1.0.28`, `@mango/template@1.0.36`, `@mango/workflow@1.0.42`.
4. `@mango/admin-shell@1.0.62`, `@mango/workflow-business-example@1.0.41`, `@mango/admin@1.0.68`, `@mango/cli@1.0.111`.

### Business Impact

- Notice secrets are masked by default and temporary reveal requires explicit permission and audit. Existing manual plaintext migrates lazily when the affected channel is saved, used or revealed.
- WeCom profile and delivery identity now share Identity bindings. Other providers and non-WeCom notification channels retain existing behavior.
- Existing databases upgrade through bounded Identity V3/V4 migrations. Consumers upgrade Maven and the complete npm tuple together; no application fat JAR or business deployment is part of this release.

### Upgrade Estimate

- Audience: Mango consumers using Auth/Identity, RBAC, Notice channels, WeCom login/delivery or the full CLI matrix.
- Engineering Effort: 1 to 2 hours for generated consumers; 2 to 4 hours for custom dependency, permission, Crypto or WeCom integration configurations.
- Execution Window: 1 to 3 hours for backup, dependencies, Flyway, API/UI checks, build and authorized WeCom smoke test.
- Service Downtime: no framework-mandated downtime; use the application's normal migration window when Flyway is not run during rolling startup.
- Rollback Effort: 30 to 90 minutes for the prior tuple and build; database backup restore only if migration validation requires it.
- Assumptions: registry access, clean lock, configured Mango Crypto, database backup and authorized WeCom test configuration.

### Upgrade Notes

1. Back up the database and count/sample the bounded legacy WeCom `SELF` display-name rows.
2. Upgrade all backend Mango dependencies to `1.0.38`, then install CLI `1.0.111` or its complete exact npm matrix.
3. Apply Flyway Identity V3/V4 and verify unrelated providers/sources remain unchanged.
4. Verify Notice form/JSON masks, authorized audited reveal, and Resource/environment reference non-resolution.
5. Before business deployment, verify profile refresh and one real Notice delivery in an authorized WeCom test tenant.

### Verification

- Release PR #836 passed `frontend-pr-quality`, `pmo-doc-check` and `pr-contract-check`; merge commit `aac207e348e2eb25088dce6ee2d49e3821609c40` retained the sealed source tree `0242da120f4af9dafedc3f67b8b2f240927ff2e5`.
- All 188 Maven `1.0.38` coordinates and all 17 npm coordinates were read back from both publish and consume registries with the sealed content, then a clean consumer installed only the consume-registry tuple.
- Tag `v2026.08.19-maven-1.0.38-wecom-identity-notice-security-release` points to sealed source commit `df2a58d3a75c167f4bc80849b47dc959e68ee232`; the non-draft, non-prerelease GitHub Release body passed the same release-notes checker.
- Repository tests cover the Auth/Identity/Notice backend contracts and Auth/RBAC/Notice frontend behavior. Real provider acceptance remains required before business deployment because release verification does not use production WeCom credentials.

### Rollback

- Restore Maven `1.0.37`, CLI `1.0.110` and the prior exact npm matrix; restore the database backup only under the business deployment runbook if migration validation fails.
- Never overwrite immutable coordinates or move the release tag; correct defects with a new patch release.

### Audit History

- PR #822 and PR #823 are part of the completed Link Page batch and are excluded from this release.
- Release PR #831 and its r2 manifest were superseded after PR #832 changed the source tree; no registry coordinate, Tag, or GitHub Release was written from that candidate.
- Release PR #833 and its r3 manifest were stopped after the required check proved #832 did not propagate the public registry to nested pnpm; PR #834 fixed the gate, and r3 retained `remoteWrites=false` with no registry coordinate, Tag, or GitHub Release written.
- Release PR #836 sealed and published the final r4 candidate; this closeout changes documentation only and does not move the release tag.

## v2026.08.17-issue-817-link-page-tenant-id-release - 2026-08-17

Status: `PUBLISHED_AND_VERIFIED`. Canonical manifest `e9f06a730d474766a8ccf415045edb1be256efadb114ea19a836a7d00f63fc73` is `COMPLETED`: both sealed npm tarballs match in npm-hosted and npm-group, the pure consume-registry consumer passed, and GitHub Release `v2026.08.17-issue-817-link-page-tenant-id-release` is `CREATED_AND_VERIFIED`. Mango Maven remains `1.0.37`; every other npm coordinate remains unchanged.

### Pull Requests

- [PR #822](https://github.com/HardyDou/mango/pull/822) Fixed anonymous `@mango/link-page` public queries so an explicit `tenantId` is forwarded while authenticated queries retain the existing visible-link path. Packages: `@mango/link-page@1.0.8`, `@mango/cli@1.0.110` (matrix projection). Business Adaptation: consumers using public links may pass the tenant ID; no backend or database change.

### Fixed

- Add the typed `tenantId` prop to `@mango/link-page` and forward it only on anonymous public-link queries; authenticated queries continue to use `listVisibleLinks`.
- Document the public-link tenant contract and add a regression contract test.

### Versions

- `@mango/link-page`: `1.0.7` to `1.0.8`.
- `@mango/cli`: `1.0.109` to `1.0.110`, carrying the generated release matrix entry for link-page `1.0.8`.
- Mango Maven remains `1.0.37`; every other npm coordinate remains unchanged.

### Published Packages

1. `@mango/link-page@1.0.8`.
2. `@mango/cli@1.0.110` (required matrix projection).
3. No Maven or other npm package is published in this batch.

### Business Impact

- Public link-page consumers that serve multiple tenants can provide `tenantId` without changing backend APIs.
- Authenticated navigation behavior is unchanged. No database, permission, message, file or deployment migration is introduced.

### Upgrade Estimate

- Audience: Mango consumers importing `@mango/link-page` or the generated CLI matrix.
- Engineering Effort: 5 to 15 minutes for consumers that need tenant-scoped public links; zero code changes otherwise.
- Execution Window: 10 to 20 minutes for install, focused test and frontend build.
- Service Downtime: none.
- Rollback Effort: 5 to 10 minutes to restore the prior npm matrix and lockfile.
- Assumptions: consume-registry access, clean lockfile and no private fork of link-page.

### Upgrade Notes

1. Install `@mango/cli@1.0.110` or update the managed matrix, which resolves `@mango/link-page@1.0.8`.
2. For anonymous public links, pass `tenantId` to `LinkPage`; authenticated consumers do not need to change.
3. Run the consumer frozen install, focused link-page test and frontend build.

### Verification

- Link-page tenant contract tests, the package build, admin style gates, release-version lock, workspace layout checks, the full local release gate and all required PR checks passed before preparation.
- Candidate preparation sealed `@mango/link-page@1.0.8` as SHA-256 `d810c96c10ef6e3f85480b0ee4244d71d953defb41c90912dba4c44c07b2bdd0` and `@mango/cli@1.0.110` as SHA-256 `0707b0605892b0f8b3d130dee45190beada849be7ab3d6a53c48c60b2d688746` from source commit `da2bb1d4c6a4ec8754d823ba1e9eb25b90b85e56`.
- Both exact hashes were read back from npm-hosted and npm-group; the pure consume-registry consumer passed before the Tag and GitHub Release were created and verified.

### Rollback

- Restore the previous lockfile and `@mango/cli@1.0.109` / `@mango/link-page@1.0.7` tuple.
- Never overwrite or republish immutable coordinates; a release defect requires a new patch version.

### Audit History

- Issue #817 is fixed by PR #822. The prior successful release baseline is tag `v2026.08.17-issue-806-business-readme-audit-scope`.
- The first completion attempt created the Tag but received HTTP 503 from the GitHub Releases API. Same-manifest `repair` reverified both immutable npm coordinates without republishing, created the GitHub Release and advanced the canonical manifest to `COMPLETED`.

## v2026.08.17-issue-806-business-readme-audit-scope - 2026-08-17

Status: `PUBLISHED_AND_VERIFIED`. Canonical manifest `8c21dcba0576d6b0b01f1afa3bbdd2b7ba9032dea0e2b5f8a2ba47ae9139d699` is `COMPLETED`: both sealed npm tarballs match in npm-hosted and npm-group, the pure consume-registry consumer passed, and GitHub Release `v2026.08.17-issue-806-business-readme-audit-scope` is `CREATED_AND_VERIFIED`. Mango Maven `1.0.37` and all other npm coordinates remain unchanged.

### Pull Requests

- [PR #818](https://github.com/HardyDou/mango/pull/818) Fixed business-consumer README audit root and scope resolution. Packages: `@mango/pmo@1.3.16`, `@mango/cli@1.0.109`. Business Adaptation: upgrade the exact PMO/CLI tuple, rerun the locked PMO upgrade/check and both M08 README audits, and repair only genuine business-owned README findings.

### Fixed

- Resolve business audit roots from the actual project root and `mango.config.json.paths`, audit only capability-map-owned business documents, and fail closed on invalid roots, empty scope, path escape or symlink escape.
- Preserve the fixed Mango source README/source-facts gates and exclude `mango.config.json.paths` from runtime configuration facts.

### Versions

- `@mango/pmo` advances from `1.3.15` to `1.3.16`; exact dependent `@mango/cli` advances from `1.0.108` to `1.0.109`.
- Mango Maven remains `1.0.37`; all other npm coordinates remain unchanged.

### Published Packages

1. `@mango/pmo@1.3.16`.
2. `@mango/cli@1.0.109`.
3. No Maven or other npm package is published.

### Business Impact

- Packaged PMO checks now audit a business repository's configured backend, frontend and business documentation roots instead of requiring Mango source-only README paths.
- No API, database, menu, permission, tenant, message, file, frontend runtime or application configuration migration is introduced.

### Upgrade Estimate

- Audience: business repositories using Mango PMO README/source-facts audits.
- Engineering Effort: 15 to 30 minutes for a clean repository; up to 1 hour when genuine business README links need repair.
- Execution Window: 20 to 60 minutes for dry-run, upgrade, locked check and M08 audits.
- Service Downtime: none; this is development-governance tooling only.
- Rollback Effort: 10 to 20 minutes using the PMO backup and prior CLI/PMO tuple.
- Assumptions: company npm-group access, a clean business worktree and valid `mango.config.json.paths`.

### Upgrade Notes

1. Install `@mango/cli@1.0.109`, which locks `@mango/pmo@1.3.16`.
2. Run `mango pmo upgrade --project-dir . --to 1.3.16 --dry-run`, apply the reviewed upgrade, then run `mango pmo check --project-dir . --locked`.
3. Run both packaged M08 audits from the business project root and repair genuine business-owned README findings without adding Mango source directories.

### Verification

- PR #819 passed all required checks before merge; `origin/main` tree `f8c3e99fb4e3554aa678d9d19acc1c096696136f` matched the sealed candidate tree exactly.
- Candidate preparation sealed `@mango/pmo@1.3.16` as SHA-256 `064866af5eac9962895122f10ac977cfddf359d14fd587f3f7e6a47b77099b2c` and `@mango/cli@1.0.109` as SHA-256 `dd312175c6fe8ed1ba946e07cd773fa227c8a53eb6ce82774a38e44145a29503` after the mixed PMO upgrade/audit consumer passed.
- Both exact hashes were read back from npm-hosted and npm-group; the pure consume-registry typecheck and production build passed before the Tag and GitHub Release were created.

### Rollback

- Revert the business PMO upgrade commit, restore CLI `1.0.108` and PMO `1.3.15` using the validated PMO backup, then rerun the locked check.
- Never overwrite an immutable npm coordinate; correct any release defect with a new patch batch.

### Audit History

- PR #815 and tag `v2026.08.16-issue-805-release-consumer-fix` are the successful release baseline.
- PR #816 is prior-batch closeout evidence and is not counted as a release-bearing change here.
- PR #819 is the machine-projected Release PR; its merge tree equals the sealed candidate, and the release tag remains on source commit `876b4c45577ec8e802e2beeae360553d7407d0c4` rather than this documentation-only closeout.

## v2026.08.16-issue-805-release-consumer-fix - 2026-08-16

Status: `PUBLISHED_AND_VERIFIED`. Canonical manifest `127cdcdf8d08b95ae6dee13fed2edb6a0838d1b4c586258757d016c3bb4c30d8` is `COMPLETED`: all 24 sealed npm tarballs and 188 Maven coordinates match in their publish and consume registries, the pure consume-registry consumer passed, and the GitHub Release is `CREATED_AND_VERIFIED`.

### Pull Requests

- [PR #797](https://github.com/HardyDou/mango/pull/797) Changed immutable-write audit recovery and completed-batch closeout checks. Packages: Mango release tooling (source-only; no standalone coordinate). Business Adaptation: none; business dependency, API, configuration and deployment contracts are unchanged.
- [PR #808](https://github.com/HardyDou/mango/pull/808) Fixed the Notice inbound broadcast contract so events carry identifiers and status instead of message bodies or attachment lists. Packages: `io.mango:mango-notice-core:1.0.37`. Business Adaptation: event consumers query Notice detail by `messageId`, then retrieve attachments from File by `fileId`.
- [PR #809](https://github.com/HardyDou/mango/pull/809) Fixed the full-consumer package cycle, CMS/system-event routes, Notice settings route and affected frontend compatibility issues. Packages: `@mango/admin-extension@1.0.1`, `@mango/admin-pages@1.0.34`, `@mango/admin@1.0.67`, `@mango/common@1.0.27`, `@mango/file@1.0.35`, `@mango/link@1.0.21`, `@mango/notice@1.0.40`, `@mango/rbac@1.0.25`, `@mango/system@1.0.33`, `@mango/cli@1.0.108`. Business Adaptation: align the full CLI matrix, add Admin Extension for direct consumers, enable the Outbox where system events are exposed, and verify all authorized routes.
- [PR #810](https://github.com/HardyDou/mango/pull/810) Fixed mixed-plan Maven source retention and exact-coordinate registry preflight. Packages: `@mango/cli@1.0.108` and Mango release tooling. Business Adaptation: no runtime migration; release operators configure distinct publish/consume roles and probe the published BOM coordinate.
- [PR #811](https://github.com/HardyDou/mango/pull/811) Changed release planning to bind the candidate to an exact committed source snapshot. Packages: `@mango/cli@1.0.108` and Mango release tooling. Business Adaptation: none; business projects continue to consume the exact published tuple.
- [PR #812](https://github.com/HardyDou/mango/pull/812) Fixed machine projection of the public CLI README version. Packages: `@mango/cli@1.0.108`. Business Adaptation: install and query the exact CLI `1.0.108` coordinate shown in the published README.
- [PR #813](https://github.com/HardyDou/mango/pull/813) Fixed machine projection of the full frontend template CLI dependency. Packages: `@mango/cli@1.0.108`. Business Adaptation: newly generated full projects use the same CLI version as the release matrix.
- [PR #814](https://github.com/HardyDou/mango/pull/814) Fixed local Release-only checks so they match the trusted Runner classifier. Packages: `@mango/cli@1.0.108` and Mango release tooling. Business Adaptation: none; this changes Mango maintainer verification, not business PR or application-release behavior.

### Added

- Add `office.xlsx.web.buttons.enabled` with `KK_OFFICE_XLSX_WEB_BUTTONS_ENABLED` override to control the XLS/XLSX Web preview “跳转 HTML 预览” and “打印” entries. The compatibility default is `true`; disabling it removes the button region and lets Luckysheet fill the page from the top without changing other preview types, download behavior, or `@mango/file`.

### Release Notes

- This change is delivered by the Mango Maven `mango-file-preview-engine` artifact. Include it in the next Mango Maven release and upgrade backend consumers as one aligned Maven matrix. No standalone `@mango/file` npm release is required for this capability.

### Fixed

- Remove the Admin Pages/System/File package cycle by extracting the singleton page, feature and Notice provider contracts to FE1 `@mango/admin-extension`; keep Admin Pages compatibility re-exports for the migration window.
- Preserve `@mango/cms/admin-pages` as an external Admin dependency so all CMS registrars share the Shell registry, and enable the domain-event Outbox in newly generated full projects so the system-event menu matches its controller condition.
- Register the hidden Notice settings route, ship a real favicon, normalize numeric strings, migrate affected Element Plus props, and narrow Notice inbound broadcasts to identifiers/status while keeping message bodies in Notice and files in File.
- Preserve the published Maven source version when an in-progress plan is recalculated and validate both Maven registry roles with the same exact historical BOM coordinate.
- Bind the release plan to the exact committed source snapshot and reject source, tree or file-set drift while accepting machine-generated dependency-closure version projection.
- Project the CLI README current version, exact query and installation examples from the machine plan, then reject every other README change against the source snapshot.
- Project the unresolved full frontend template's exact CLI development dependency from the machine plan without parsing its placeholders, then reject every other template change against the source snapshot.
- Use the Runner's trusted Release-only classifier in `release:local-check`, selecting `release:pr-check` for machine projections and retaining ordinary Changeset/plan checks for mixed source changes.
- Retain high-volume Maven and npm output with an explicit release-command buffer so a healthy `mango release prepare` run is not terminated before its candidate manifest is written.
- Exclude the sealed local Maven staging repository from user-configured wildcard mirrors and resolve all 188 candidate coordinates through one generated consumer POM, preventing pre-publication lookups from being redirected to the consume registry while removing the per-coordinate Maven process loop.
- Validate Changeset intent for a mixed Release through the plan's committed source snapshot, leaving final dependency-closure version projections to the independent plan check.

### Added

- Add `@mango/admin-extension@1.0.1`, sealed candidate release contracts, and the configurable XLS/XLSX Web preview control flag.

### Changed

- Publish all generated exact-version dependents in machine-generated topological order; do not infer the batch from the latest commit or maintain a manual package list.
- New registrars import from `@mango/admin-extension`; old Admin Pages subpath imports resolve the same implementation until the documented next-major removal point.
- Persist `remoteWrites=true` before immutable writes and allow completed-batch repair to recover the audit flag only after read-only hosted/group, Tag and Release verification.
- Treat a non-browsable Maven hosted root as neutral and fail closed on the exact `io.mango:mango-bom:1.0.36` probe instead.

### Versions

| Component group                             | Previous                                                                                                                                               | Release                                                                                                                                                | Compatibility                                                 |
| ------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------- |
| Mango Maven non-app reactor and docs bundle | `1.0.36`                                                                                                                                               | `1.0.37`                                                                                                                                               | Notice event contract and pending File Preview configuration. |
| Foundation                                  | Common `1.0.26`; Admin Extension `1.0.0`; Auth `1.0.26`; File `1.0.34`; Grid Layout `1.0.17`; Grid Widgets `1.0.23`; Home `1.0.15`                     | Common `1.0.27`; Admin Extension `1.0.1`; Auth `1.0.27`; File `1.0.35`; Grid Layout `1.0.18`; Grid Widgets `1.0.24`; Home `1.0.16`                     | New FE1 contract and exact dependency closure.                |
| Platform core                               | RBAC `1.0.24`; Site Shell `1.0.13`; System `1.0.32`; Admin Pages `1.0.33`                                                                              | RBAC `1.0.25`; Site Shell `1.0.14`; System `1.0.33`; Admin Pages `1.0.34`                                                                              | Element Plus fixes and singleton compatibility exports.       |
| Domain packages                             | Calendar `1.0.34`; CMS `1.0.23`; Job `1.0.27`; Link `1.0.20`; Notice `1.0.39`; Numgen `1.0.35`; Payment `1.0.26`; Template `1.0.34`; Workflow `1.0.40` | Calendar `1.0.35`; CMS `1.0.24`; Job `1.0.28`; Link `1.0.21`; Notice `1.0.40`; Numgen `1.0.36`; Payment `1.0.27`; Template `1.0.35`; Workflow `1.0.41` | Generated exact dependency closure.                           |
| Aggregates and CLI                          | Admin Shell `1.0.60`; Workflow Example `1.0.39`; Admin `1.0.66`; CLI `1.0.107`                                                                         | Admin Shell `1.0.61`; Workflow Example `1.0.40`; Admin `1.0.67`; CLI `1.0.108`                                                                         | Full aggregate and generated-project tuple.                   |
| `@mango/pmo`                                | `1.3.15`                                                                                                                                               | unchanged                                                                                                                                              | No distributed PMO source change.                             |

### Published Packages

1. Mango Maven non-app reactor and `io.mango:mango-docs-bundle:1.0.37` — `PUBLISHED_AND_VERIFIED`; all 188 coordinates and 334 sealed repository files match through Maven releases/public.
2. `@mango/common@1.0.27` -> `@mango/admin-extension@1.0.1` -> `@mango/auth@1.0.27` -> `@mango/file@1.0.35` -> `@mango/grid-layout@1.0.18` -> `@mango/grid-widgets@1.0.24` -> `@mango/home@1.0.16` -> `@mango/rbac@1.0.25` -> `@mango/site-shell@1.0.14` -> `@mango/system@1.0.33` -> `@mango/admin-pages@1.0.34` -> `@mango/calendar@1.0.35` -> `@mango/cms@1.0.24` -> `@mango/job@1.0.28` -> `@mango/link@1.0.21` -> `@mango/notice@1.0.40` -> `@mango/numgen@1.0.36` -> `@mango/payment@1.0.27` -> `@mango/template@1.0.35` -> `@mango/workflow@1.0.41` -> `@mango/admin-shell@1.0.61` -> `@mango/workflow-business-example@1.0.40` -> `@mango/admin@1.0.67` -> `@mango/cli@1.0.108` — `PUBLISHED_AND_VERIFIED`; hosted/group content matches every sealed tarball.
3. `@mango/pmo@1.3.15` is unchanged and was not republished.
4. Tag and GitHub Release `v2026.08.16-issue-805-release-consumer-fix` — `CREATED_AND_VERIFIED` after pure consume-registry verification.

### Business Impact

- Full/aggregated consumers must upgrade the complete CLI matrix. Direct consumers add `@mango/admin-extension@1.0.1`; existing Admin Pages imports remain compatible but new code uses Admin Extension.
- Existing projects exposing system events set `mango.event.outbox.enabled=true`. No Issue #805 database migration is introduced.
- Notice event consumers migrate removed content/address/attachment fields to the authorized `messageId` detail lookup and File `fileId` retrieval.
- XLS/XLSX Web preview controls remain enabled by default; only consumers wanting the reduced toolbar add the new flag.
- PMO and business PR/application release processes are unchanged.

### Upgrade Estimate

- Audience: full/aggregated Mango Admin projects, direct frontend consumers, Notice event consumers, and Maven File Preview/Notice consumers.
- Engineering Effort: 0.5 to 1 person-day for standard aggregate consumers; 1 to 2 person-days for custom modular pins; add 0.5 to 1 person-day for custom Notice event consumers.
- Execution Window: 1 to 3 hours for alignment, configuration review, build and focused acceptance, plus the business repository's normal deployment pipeline.
- Service Downtime: no database window; normal backend restart and frontend redeployment only.
- Rollback Effort: 0.5 to 1 person-day to restore the prior tuple and lockfile; custom event consumers may require one additional person-day.
- Assumptions: company registry access, a clean lockfile, no private package forks or conflicting overrides, and repeatable build/deployment pipelines.

### Upgrade Notes

1. Keep PMO `1.3.15`; upgrade Maven/BOM to `1.0.37` and install CLI `1.0.108`.
2. Apply the entire `release-versions.json` matrix; do not upgrade Admin, Common or Notice alone. Direct consumers add Admin Extension `1.0.1`.
3. Use Admin Extension subpaths for new registrars; enable `mango.event.outbox.enabled=true` where the system-event menu is present.
4. Migrate Notice event consumers to detail-by-`messageId` and File-by-`fileId`; optionally configure XLS/XLSX Web buttons.
5. Run frozen frontend install/typecheck/tests/build, Maven `clean verify`, login, real CRUD and every actually authorized menu before business deployment.

### Verification

- The final Release PR tree `b5f8fd12555a1c858f7ba8a9a982975ac54373bf` matched the sealed candidate tree exactly; PR #815 passed all required checks before merge.
- Registry doctor successfully read `io.mango:mango-bom:1.0.36` through both Maven publish and consume roles and validated the four configured registry roles.
- Preparation sealed source archive SHA-256 `069515e72d4087466ff649ade132be996b376eb562a59246f0f38752504ff67e`, 24 npm tarballs and 188 Maven coordinates, then passed the mixed candidate consumer.
- Publication matched every sealed npm and Maven artifact through hosted/group and releases/public; no app fat JAR or PMO coordinate was published.
- The pure consume-registry consumer passed before tag and GitHub Release creation; manifest states `PUBLISHED`, `CONSUMER_VERIFIED` and `COMPLETED` all passed on 2026-08-16.

### Rollback

1. Revert the business upgrade/configuration commit, restore Maven `1.0.36`, CLI `1.0.107` and the previous exact npm matrix, then rebuild and redeploy normally.
2. No Issue #805 database migration requires reversal; handle any queued Outbox events according to the business runbook before disabling it.
3. Never delete, overwrite or republish immutable Maven/npm coordinates. Fix release defects with a new patch batch.

### Audit History

- PR #796 and its successful 2026-08-15 tag are the accumulated release baseline, not a new capability in this batch.
- PR #797 changes repository release audit behavior only and does not introduce a standalone business-consumable coordinate.

## v2026.08.15-pmo-1.3.15-job-1.0.27-admin-shell-1.0.60-admin-1.0.66-cli-1.0.107-local-first-release - 2026-08-15

Status: `PUBLISHED_AND_VERIFIED`. All five sealed npm tarballs match in npm-hosted and npm-group, the pure consume-registry consumer passed typecheck and production build, and the GitHub Release is `CREATED_AND_VERIFIED`. Canonical manifest `363855d6a488231eff129b0541e69e1ce916ea20d0c1c3bbf8e757f08100bce9` is `COMPLETED`. Mango Maven remains `1.0.36` and `@mango/common` remains `1.0.26`.

### Pull Requests

- [PR #792](https://github.com/HardyDou/mango/pull/792) Fixed the Admin release compatibility regression. Packages: `@mango/admin-shell@1.0.60`, `@mango/admin@1.0.66`. Business Adaptation: aggregated consumers upgrade Admin; direct consumers align Admin Shell while keeping Common `1.0.26`.
- [PR #795](https://github.com/HardyDou/mango/pull/795) Fixed Job management-list pagination and CLI cross-platform command handling. Packages: `@mango/job@1.0.27`, `@mango/cli@1.0.107`. Business Adaptation: Job consumers verify totals, page number, page size and navigation; CLI consumers use the project-pinned `1.0.107` path.
- [PR #796](https://github.com/HardyDou/mango/pull/796) Added the local-first Mango component release flow and shared PR submission flow. Packages: `@mango/pmo@1.3.15`, `@mango/cli@1.0.107`. Business Adaptation: business repositories upgrade PMO, use `mango-submit-pr`, remove the PMO-managed project copy of `mango-release`, and retain their own business release/deployment process.

### Fixed

- Fix [Issue #791](https://github.com/HardyDou/mango/issues/791): `@mango/admin-shell@1.0.59` imported `resolveActiveMenuPath` from the already-published `@mango/common@1.0.26`, whose tarball does not export that symbol, so a clean Admin production build failed.
- Keep active parent-menu selection inside Admin Shell, restore the Common menu-tree source to the exact `1.0.26` release baseline, and leave all existing immutable package versions unchanged.
- Add a release-candidate consumer matrix: unpublished candidate packages use local tarballs while unchanged packages and the published CLI resolve from the consume registry. After the CLI is published, the same gate verifies a pure consume-registry install, typecheck and production build.
- Replace the manual package list and seventeen-state adapter workflow with Changesets intent, Git impact reconciliation, dependency/CLI closure, a machine-generated plan and one set of SHA-256 sealed artifacts. Tag and GitHub Release now wait for pure consume-registry verification.
- Keep Maven in the same release owner: production-source impact requires an explicit Maven target, automatically advances the CLI matrix, deploys the non-app reactor once into a sealed local repository, and publishes or repairs only the recorded POM/JAR hashes.
- Add repository-only `mango-release` distribution isolation and the shared `mango-submit-pr` submission Skill. Every required Runner check must have a local equivalent; Push and PR creation wait for a clean final-head local pass, and Runner is only an independent verification surface.
- Preserve a local-only verified candidate as `superseded` audit evidence when the Release PR final HEAD changes, then rebuild the canonical candidate for the new commit/tree; candidates with remote writes remain immutable and cannot be replaced automatically.
- Include Issue #43 / PR #795: restore Job list pagination totals, page-size propagation and page controls, plus the associated CLI cross-platform command compatibility changes merged before this release candidate was sealed.

### Versions

| Component            |               Previous |   Release | Compatibility                                                                                               |
| -------------------- | ---------------------: | --------: | ----------------------------------------------------------------------------------------------------------- |
| `@mango/admin-shell` |               `1.0.59` |  `1.0.60` | Keeps active-menu resolution private to the Shell and remains compatible with Common `1.0.26`.              |
| `@mango/job`         |               `1.0.26` |  `1.0.27` | Restores complete pagination behavior on Job management lists.                                              |
| `@mango/admin`       |               `1.0.65` |  `1.0.66` | Aggregates Admin Shell `1.0.60`; public Admin API and styles remain unchanged.                              |
| `@mango/pmo`         |               `1.3.14` |  `1.3.15` | Delivers the canonical local-first release Skill and release artifact governance.                           |
| `@mango/cli`         |              `1.0.106` | `1.0.107` | Locks the corrected Admin tuple and PMO `1.3.15`, and exposes `release plan/prepare/publish/status/repair`. |
| `@mango/common`      |               `1.0.26` | unchanged | Not republished; source is restored to its released baseline.                                               |
| Mango Maven          |               `1.0.36` | unchanged | This is an npm-only batch; no Maven coordinate is published.                                                |
| Other npm packages   | current release matrix | unchanged | Not republished.                                                                                            |

### Published Packages

| Order | Target                           | Version                                                                                             | Status                                                                      |
| ----: | -------------------------------- | --------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------- |
|     1 | `@mango/job`                     | `1.0.27`                                                                                            | `PUBLISHED_AND_VERIFIED`; hosted/group SHA-256 matches the sealed tarball.  |
|     2 | `@mango/admin-shell`             | `1.0.60`                                                                                            | `PUBLISHED_AND_VERIFIED`; hosted/group SHA-256 matches the sealed tarball.  |
|     3 | `@mango/admin`                   | `1.0.66`                                                                                            | `PUBLISHED_AND_VERIFIED`; hosted/group SHA-256 matches the sealed tarball.  |
|     4 | `@mango/pmo`                     | `1.3.15`                                                                                            | `PUBLISHED_AND_VERIFIED`; hosted/group SHA-256 matches the sealed tarball.  |
|     5 | `@mango/cli`                     | `1.0.107`                                                                                           | `PUBLISHED_AND_VERIFIED`; hosted/group SHA-256 matches the sealed tarball.  |
|     6 | Immutable tag and GitHub Release | `v2026.08.15-pmo-1.3.15-job-1.0.27-admin-shell-1.0.60-admin-1.0.66-cli-1.0.107-local-first-release` | `CREATED_AND_VERIFIED` after the pure consume-registry consumer passed.     |
|     7 | Latest documentation             | Pages                                                                                               | `NOT_APPLICABLE`; npm-only release creates no Maven documentation snapshot. |

### Business Impact

- Aggregated Admin consumers upgrade `@mango/admin` to `1.0.66`; direct or modular consumers align the complete CLI matrix, especially Job `1.0.27`, Admin Shell `1.0.60` and Admin `1.0.66`.
- Job users regain correct totals, page number, page size and navigation on the definition, instance, Worker and alarm-rule lists. API URLs, permissions, tenants, menus, database schema and runtime configuration do not change.
- PMO upgrades install `mango-submit-pr` and remove any PMO-managed business-project copy of `mango-release`. Business PR, build, deployment and application-release processes remain separate from the Mango component release state machine.
- `@mango/common@1.0.26`, Mango Maven `1.0.36` and all other npm coordinates remain unchanged and are not republished.

### Upgrade Estimate

- Audience: owners of business repositories consuming Job, Admin/Admin Shell, or the PMO/CLI toolchain; repositories consuming none of these coordinates require no change.
- Engineering Effort: approximately 0.5 person-day for an aggregated Admin consumer, 0.5 to 1 person-day for a direct or modular consumer, and 0.25 to 0.5 person-day for a PMO-only repository.
- Execution Window: approximately 30 to 90 minutes for dependency and PMO changes plus 30 to 60 minutes for repository-specific typecheck, production build and focused acceptance; normal deployment-pipeline time is additional.
- Service Downtime: no Mango-mandated downtime or database maintenance window; only the business system's normal redeployment window applies.
- Rollback Effort: approximately 15 to 30 minutes to revert the business upgrade commit and lockfile, plus the repository's normal build and deployment-pipeline time.
- Assumptions: the business repository has a clean dependency lock, no private package patch, consume-registry access and a repeatable build/deployment pipeline; custom forks or unrelated dependency conflicts require a separate estimate.

### Upgrade Notes

1. Confirm `@mango/pmo@1.3.15` and `@mango/cli@1.0.107` resolve from the company npm group registry, then install the exact CLI `1.0.107`.
2. Run `mango pmo status --project-dir .`, `mango pmo upgrade --project-dir . --to 1.3.15 --dry-run`, `mango pmo upgrade --project-dir . --to 1.3.15 --sync-shell`, and `mango pmo check --project-dir . --locked`.
3. Aggregated Admin consumers upgrade `@mango/admin` to `1.0.66`; direct or modular consumers align their declared packages with the complete `release-versions.json` matrix.
4. Keep `@mango/common@1.0.26` and Mango Maven `1.0.36`; do not republish either unchanged coordinate. No API, database, menu, permission, tenant, or runtime configuration migration is required.

### Verification

- The old pure-registry tuple must reproduce the missing `resolveActiveMenuPath` export during the Admin Vite production build.
- Admin Shell unit tests must cover parent-route ownership and sibling-prefix rejection; Common source must match its `1.0.26` release baseline.
- Job API and view tests must cover backend totals, page/size forwarding, page-size changes and all affected management list pagination controls.
- Changeset/Git impact, machine plan, CLI release lock, Admin styles, package exports, sealed release-candidate matrix, post-publish pure-registry matrix, PMO package/document gates, Runner classification and required checks must pass before publication is complete.
- The single `pnpm -C mango-ui release:local-check -- --base=origin/main --head=HEAD` entry must reproduce the applicable PMO, CLI, frontend, release-plan, projection, workspace and capability-document Runner checks locally before the Release PR is pushed.

### Rollback

1. Revert the business repository dependency/PMO upgrade commit and lockfile, then rebuild and redeploy through that repository's normal pipeline.
2. For PMO state, run `mango pmo rollback --project-dir . --dry-run`, review the managed changes, then run the rollback and the locked PMO check.
3. Do not change the database or Maven version; this npm-only batch has no corresponding migration.
4. Never delete, overwrite or republish an immutable npm coordinate. An artifact defect requires a new patch version and release batch.

### Audit History

- PR #790 belongs to the earlier CLI `1.0.106` / PMO `1.3.14` release recovery and is not a new capability in this batch.
- PR #793 was the superseded Admin release configuration; PR #796 and the one-time reconciliation record own the final batch scope.

## v2026.08.14-pmo-1.3.14-cli-1.0.106-historical-document-compat-release - 2026-08-14

Status: `PENDING`. This npm-only governance patch publishes `@mango/pmo@1.3.14` and the exact dependent `@mango/cli@1.0.106`; Mango Maven `1.0.36` and all other npm coordinates remain unchanged.

### Fixed

- Fix [Issue #786](https://github.com/HardyDou/mango/issues/786): path/SHA-256/`pmoVersion`-pinned PMO 1.3.10 through 1.3.12 TDD/Plan documents retain the historical “参考资料与代码基线” section required by their original contract instead of being rejected by the current H2 whitelist.
- Keep historical compatibility exact and fail closed. Current documents, changed or unpinned historical documents, unknown sections, duplicate titles, invalid insertion points and malformed historical tables remain blocked.
- Preserve all existing metadata, structure, table, ID, approval, traceability, blocking, dependency, forbidden-content and upstream-summary checks.

### Versions

| Component          |               Previous |   Release | Compatibility                                                                                                                  |
| ------------------ | ---------------------: | --------: | ------------------------------------------------------------------------------------------------------------------------------ |
| `@mango/pmo`       |               `1.3.13` |  `1.3.14` | Adds exact historical TDD/Plan section variants and advances current lifecycle contracts without changing schema revision `1`. |
| `@mango/cli`       |              `1.0.105` | `1.0.106` | Exact dependency and business-project release lock for PMO `1.3.14`.                                                           |
| Mango Maven        |               `1.0.36` | unchanged | No Maven artifact is published by this npm-only patch.                                                                         |
| Other npm packages | current release matrix | unchanged | Notice, Admin, File and all runtime frontend packages are not republished.                                                     |

### Published Packages

| Order | Target                           | Version                                                                 | Status                                                                      |
| ----: | -------------------------------- | ----------------------------------------------------------------------- | --------------------------------------------------------------------------- |
|     1 | `@mango/pmo`                     | `1.3.14`                                                                | `PENDING` publication and hosted/group verification.                        |
|     2 | `@mango/cli`                     | `1.0.106`                                                               | `PENDING` after PMO hosted/group verification.                              |
|     3 | Immutable tag and GitHub Release | `v2026.08.14-pmo-1.3.14-cli-1.0.106-historical-document-compat-release` | `PENDING`.                                                                  |
|     4 | Latest documentation             | Pages                                                                   | `PENDING`; npm-only release does not create a Maven documentation snapshot. |

### Upgrade Notes

1. Wait until both `@mango/pmo@1.3.14` and `@mango/cli@1.0.106` resolve from the company npm group registry, then install CLI `1.0.106`.
2. Run `mango pmo upgrade --project-dir . --to 1.3.14 --dry-run` and review the managed PMO changes.
3. Run the upgrade without `--dry-run`, then execute `mango pmo check --project-dir . --locked`.
4. Do not delete historical sections, rewrite approved lifecycle documents, hand-edit `baseline.json`, or change `.mango-pmo-legacy-documents.json` hashes to force acceptance.

### Verification

- The document-contract suite must cover pinned 1.3.10/1.3.11/1.3.12 positive cases, a pinned 1.3.13 no-variant case, and current-version, unpinned, unknown-section and malformed-table negative cases.
- The real Business set of 82 lifecycle documents must pass without modifying its seven path/SHA/version-pinned historical documents.
- PMO and CLI package checks, Business Starter projection, release impact, README/capability audits, workspace layout, branch protection, required checks, hosted/group back-checks and a clean published Business consumer upgrade must pass before completion.

## v2026.08.14-cli-1.0.105-pmo-manifest-compat-release - 2026-08-14

Status: `PUBLISHED_AND_VERIFIED`. This npm-only patch published `@mango/cli@1.0.105` from source commit `d62f553699df77c900f230ae1b345564e142cdb5` (tree `31e35d530a8194b4a19b42a4931f0090b41689c0`); Mango Maven `1.0.36`, `@mango/pmo@1.3.13`, and all other npm coordinates remained unchanged. The completed canonical manifest is `.mango/releases/1.0.105/manifest.json`, SHA-256 `2d548eb0426cc4bb05765b2f0d1005f7290a7b05e886cb7642630d03f7cd357a`, with `completed=true`.

### Fixed

- Fix [Issue #784](https://github.com/HardyDou/mango/issues/784) by restoring compatibility with the PMO manifest schema v2 historical `code-template` file kind used by `@mango/pmo@1.3.11`.
- Preserve full path, hash, size, mode, duplicate-path and bundle-hash validation while allowing the atomic upgrade transaction to remove files that are absent from the target `@mango/pmo@1.3.13` manifest.
- Include the already merged CLI local-development cleanup fix so backend start and restart remove stale Reactor output before `compile + spring-boot:run`.

### Versions

| Component          |               Previous |   Release | Compatibility                                                              |
| ------------------ | ---------------------: | --------: | -------------------------------------------------------------------------- |
| `@mango/cli`       |              `1.0.104` | `1.0.105` | Upgrades PMO 1.3.11 business baselines to the unchanged PMO 1.3.13 bundle. |
| `@mango/pmo`       |               `1.3.13` | unchanged | No PMO rule, contract, Agent, Skill, or package content changes.           |
| Mango Maven        |               `1.0.36` | unchanged | No Maven artifact is published by this npm-only patch.                     |
| Other npm packages | current release matrix | unchanged | No Notice, Admin, File, or other npm package is republished.               |

### Published Packages

| Order | Target                           | Version                                               | Status                                                                                                                                                                                                 |
| ----: | -------------------------------- | ----------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
|     1 | `@mango/cli`                     | `1.0.105`                                             | `PUBLISHED_AND_VERIFIED`; hosted/group shasum `5f7b824dd583652402edbdaedade7935d69852e0`, integrity `sha512-Mfof0ucyXd120nES/2VszLq5b73YphoOIfqa5EGpVwn2d/cxllWB2MflfcbU72Y4a8i72qOfpYe4iEuz2VaPmw==`. |
|     2 | Immutable tag and GitHub Release | `v2026.08.14-cli-1.0.105-pmo-manifest-compat-release` | `CREATED_AND_VERIFIED`; annotated tag resolves to source commit `d62f553699df77c900f230ae1b345564e142cdb5`.                                                                                            |
|     3 | Latest documentation             | Pages                                                 | `PUBLISHED_AND_VERIFIED`; npm-only release did not create a Maven documentation snapshot.                                                                                                              |

### Upgrade Notes

1. Install `@mango/cli@1.0.105` from the company npm group registry; keep Mango Maven at `1.0.36` and `@mango/pmo` at `1.3.13`.
2. Run `mango pmo upgrade --project-dir . --to 1.3.13 --dry-run` and review the managed deletion of obsolete PMO files.
3. Run the same command without `--dry-run`, then execute `mango pmo check --project-dir . --locked`.
4. Do not manually create `business-pmo/mango-baseline/code-templates/README.md`, edit `baseline.json`, or bypass the transaction.

### Verification

- Regression test reproduces the exact `invalid @mango/pmo manifest file descriptor: code-templates/README.md` failure against a valid historical schema v2 descriptor, then proves the fixed transaction removes the obsolete file.
- Required CLI tests, packed and clean registry consumer verification, release lock, PMO/Business Starter projection, workspace layout, README/capability audits, admin style gates, branch protection read-back, required checks and the real Business PMO upgrade all passed.

## v2026.08.14-maven-1.0.36-notice-1.0.39-admin-1.0.65-cli-1.0.104-inbound-release - 2026-08-14

Status: `PUBLISHED_AND_VERIFIED`. Release source is the merged Notice inbound implementation from PR #772 at source commit `8843c0049de68747ba443ccc9a31e7010a43b4a8` (tree `27b42763b392a199dc7d43e994d27b7ea406b735`). The immutable tag, GitHub Release, Maven/npm artifacts, Latest documentation, versioned documentation snapshot, registry back-checks, and clean consumer verification all passed. The canonical publication manifest remains preserved as failed audit evidence; the completed read-only recovery manifest is recorded below.

### Fixed

- Add Notice inbound message storage and query support for email polling/interface push and anonymous WeCom webhook verification/message delivery.
- Persist message bodies separately from large payloads, send attachments to File service storage, and expose attachment preview metadata and processing state in the admin UI.
- Keep existing email, in-app message, SMS, and WeCom outbound delivery paths unchanged while adding the explicit channel capability mode (`仅发送`、`仅接收`、`收发一体`).

### Versions

| Component                                            |  Previous |   Release | Compatibility                                                            |
| ---------------------------------------------------- | --------: | --------: | ------------------------------------------------------------------------ |
| Mango Maven backend and `io.mango:mango-docs-bundle` |  `1.0.35` |  `1.0.36` | Inbound Notice API, persistence, File integration, and channel adapters. |
| `@mango/notice`                                      |  `1.0.38` |  `1.0.39` | Inbound message management UI and public Notice API exports.             |
| `@mango/admin-shell`                                 |  `1.0.58` |  `1.0.59` | Consumes the Notice inbound page registration.                           |
| `@mango/admin`                                       |  `1.0.64` |  `1.0.65` | Aggregates the matching Admin Shell and Notice versions.                 |
| `@mango/cli`                                         | `1.0.103` | `1.0.104` | Locks Maven `1.0.36` and the exact frontend matrix.                      |
| `@mango/pmo`                                         |  `1.3.13` | unchanged | No PMO rule, contract, Agent, or Skill source changed.                   |

### Published Packages

| Order | Target                                                        | Version                                                                           | Status                                                                                                                                                                                                 |
| ----: | ------------------------------------------------------------- | --------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
|     1 | Complete non-app Maven batch and `io.mango:mango-docs-bundle` | `1.0.36`                                                                          | `PUBLISHED_AND_VERIFIED`; Maven consume registry back-check passed.                                                                                                                                    |
|     2 | `@mango/notice`                                               | `1.0.39`                                                                          | `PUBLISHED_AND_VERIFIED`; hosted/group shasum `90fdcfedc6788236b8079a014720b0b5212777f0`, integrity `sha512-INOsJcIw8nuLHvn4uAOsQjJNTAdM9OxgAVpgDPLz6TyNDfUXnxZR6dwtwOIwxNw0d84YqMJibzDdSL+3JzdWbg==`. |
|     3 | `@mango/admin-shell`                                          | `1.0.59`                                                                          | `PUBLISHED_AND_VERIFIED`; hosted/group shasum `08b3b836a45cef47e79b71ef1e86da3dc052d3f1`, integrity `sha512-Snb6gliAX+3besVrhlReZMwCy9klukgy3lr1b2iD1C5cmvsAVBvHyCOJ2f45GkWaF51ysaV/qp7mU972oDZ3pw==`. |
|     4 | `@mango/admin`                                                | `1.0.65`                                                                          | `PUBLISHED_AND_VERIFIED`; hosted/group shasum `f38244a2984f7328baf3007a485bcf04de3dacfa`, integrity `sha512-D2GGe8NjDymA0ov2YJ0Ssl6yLVzbvh8GPnuuG1K9zn6IO+eokwHPamwKoRJG6f/iiLwgzu6n4ErCk9x4BnQMYw==`. |
|     5 | `@mango/cli`                                                  | `1.0.104`                                                                         | `PUBLISHED_AND_VERIFIED`; hosted/group shasum `933e202a7837b274d0c2df09d2a423282d02488d`, integrity `sha512-G01CtciMF0SK0xgqg8yBJL9aif/cJm6XWbWc2A8Tau+vNpXQZr2RAFoumVhxnjk93kGxACXDrmu98YDikBTMfg==`. |
|     6 | Immutable tag and GitHub Release                              | `v2026.08.14-maven-1.0.36-notice-1.0.39-admin-1.0.65-cli-1.0.104-inbound-release` | `CREATED_AND_VERIFIED`; tag resolves to source commit `8843c0049de68747ba443ccc9a31e7010a43b4a8`.                                                                                                      |
|     7 | Latest and versioned documentation                            | Pages                                                                             | `PUBLISHED_AND_VERIFIED`; Pages workflow `31754309218`, both URLs returned HTTP 200.                                                                                                                   |

### Upgrade Notes

1. Upgrade Maven consumers to `1.0.36` before installing `@mango/cli@1.0.104`.
2. Upgrade the frontend package closure together; do not install only Notice or only Admin Shell.
3. Configure email inbound polling/interface push and WeCom token/aesKey webhook settings. Keep the callback URI anonymously accessible so WeCom signature verification can run before authentication.
4. Configure File service storage for inbound attachments. Message body/HTML remains in the message record; large attachment content does not enter the message broadcast payload.
5. Keep `@mango/pmo@1.3.13` unchanged and run the locked PMO check after upgrading.

### Verification

- Required checks on PR #772 passed: Java gates, documentation gates, `pmo-doc-check`, `frontend-pr-quality`, preflight/scope, and `pr-contract-check`.
- Release gates: release-impact, CLI release-version lock, Business Starter PMO baseline projection, generated backend gate, admin styles, Notice/Admin Shell tests, Maven/npm registry doctor, and clean-consumer verification.
- Completed read-only recovery manifest: `.runtime/release-1.0.36-readonly/manifests/1.0.36/manifest.json`, SHA-256 `12812201c42d29a742998f2aaf40e6f4d0373f413b412c4fbfb43df38906f998`, `completed=true`. It verifies source, versions, release notes, README audit, tests, PR #780, tag, GitHub Release, Maven, all four npm packages from hosted/group, CLI lock, private-registry consume, Latest docs, versioned docs, post-verify, and cleanup without republishing an immutable coordinate.
- Preserved original failed publication manifest: `.mango/releases/1.0.36/manifest.json`, SHA-256 `43abe9197636a347e8d01d8b1a45abb071f07f765b31fdc254c3c3319c48d837`; it records only the superseded docs-snapshot verifier failure and remains unchanged for audit.

## v2026.08.09-pmo-1.3.13-cli-1.0.103-pmo-rollback-release - 2026-08-09

Status: `PUBLISHED_AND_VERIFIED`. 本批次从受保护 `main` 的 source commit `80bd147ab4525b581aa5711799d096e8f73ee06d`（tree `8827aa55e82f0d149cf123cefe3bb31f40a1ffeb`）发布，以新的不可变版本撤回 PR #737、#742、#745 的 PMO 部分及 #749-#752 引入的 PMO 升级。精确源码 archive 为 1,755,248,640 字节，SHA-256 为 `2ad9915f1a0914dd053746983b8aa30da960010880418ea8f93d17d75aab1a82`。`@mango/pmo@1.3.13`、`@mango/cli@1.0.103`、Tag、[GitHub Release](https://github.com/HardyDou/mango/releases/tag/v2026.08.09-pmo-1.3.13-cli-1.0.103-pmo-rollback-release) 与 Latest 文档均已发布并验证；Mango Maven `1.0.35` 未修改、未重新发布。旧 PMO/CLI 制品、Tag 和 GitHub Release 保留为不可变审计历史，不删除、不移动、不覆盖。

最终 canonical release manifest 位于 `.mango/releases/pmo-1.3.13-cli-1.0.103-pmo-rollback/manifest.json`，SHA-256 为 `857435a0bfaee49e37704e1e121028c17b2cd2a5f22180800f5030bb09974d73`，`completed=true`。同一 manifest 保留了两次只读验证器失败及恢复证据：第一次错误解析 `npm view` 的扁平字段，第二次错误假设 pnpm 会把 PMO 提升到顶层 `node_modules`；两次均发生在不可变发布成功之后，修正语义验证器后只通过 `mango release repair` 继续验证，没有重发 Tag、Release 或 npm 坐标。

### Changed

- 恢复 PR #737 合并前的 PMO 开发、文档与交付语义，移除 canonical code baseline、历史审批快照放宽、Issue 强制证据闭环、L0-L5 精简文档、中文批量选择器和 worktree 四阶段完整性门禁。
- CLI 恢复从自身 `templates/business-module` 生成业务模块，不再从已安装 PMO 包解析 code baseline。
- 业务模块元数据模板改用 `.template` 源文件并继续生成真实 `module.properties`，避免模板占位符被仓库 Java 架构门禁当作模块身份扫描，生成结果与运行时行为不变。
- PMO 合同 schema revision 保持 `1`，当前版本前移到 1.3.13；Mango Maven `1.0.35` 与全部无关业务 npm 坐标保持不变。

### Versions

| 对象         | 旧版本    | 新版本    | 说明                                                |
| ------------ | --------- | --------- | --------------------------------------------------- |
| `@mango/pmo` | `1.3.12`  | `1.3.13`  | 以新版本发布回退后的规则、合同、Skill 和 baseline。 |
| `@mango/cli` | `1.0.102` | `1.0.103` | 精确依赖 PMO 1.3.13，并恢复 CLI 自带业务模块模板。  |
| Mango Maven  | `1.0.35`  | unchanged | 本批次不修改、不重新发布 Maven 制品。               |

### Published Packages

| 顺序 | 对象                       | 版本                                                      | 状态                                                                                                                                                                                                  |
| ---: | -------------------------- | --------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
|    1 | `@mango/pmo`               | `1.3.13`                                                  | `PUBLISHED_AND_VERIFIED`; hosted/group integrity `sha512-L/ULGDRq0WVxLaJ5q9S6rdI1UX65DVbBx6QeZpjZyyiAILBwLGwk9cZRdsL13xcL4+1XOLTnIkFCjLKvaiC5fQ==`; shasum `a5d990227fe880c66f00b9e9a1749792687b00b8` |
|    2 | `@mango/cli`               | `1.0.103`                                                 | `PUBLISHED_AND_VERIFIED`; hosted/group integrity `sha512-6XYmMEZz+O1LaBe1lC/fMPgfCe4ZIVpCCmn2CyIppgc9Qg2fpOMeYOawULhnFepp2km6+ut9YYwoDTQs8YygIA==`; shasum `45d0c6a069bcf02ed8b8f02e5d47f5b637eb7274` |
|    3 | Git tag and GitHub Release | `v2026.08.09-pmo-1.3.13-cli-1.0.103-pmo-rollback-release` | `CREATED_AND_VERIFIED`; annotated Tag 与 Release 均绑定 source commit `80bd147ab4525b581aa5711799d096e8f73ee06d`                                                                                      |
|    4 | Latest documentation       | release source above                                      | `PUBLISHED_AND_VERIFIED`; [GitHub Pages run 31321858786](https://github.com/HardyDou/mango/actions/runs/31321858786)；npm-only 批次未创建 Maven 文档快照                                              |

### Upgrade Notes

1. 等待 `@mango/pmo@1.3.13` 和 `@mango/cli@1.0.103` 均从消费仓返回精确版本后再升级。
2. 安装 CLI 1.0.103，运行 `mango pmo upgrade --project-dir . --to 1.3.13 --dry-run`，确认将撤回的 PMO 文件后执行实际升级和 `mango pmo check --project-dir . --locked`。
3. 不降级业务代码、前端业务包或 Mango Maven；旧 PMO/CLI 版本只作为升级来源和审计记录保留。

### Verification

- PR #756 的 `frontend-pr-quality`、`pmo-doc-check`、`pr-contract-check` required checks 全绿；发布状态机再次执行 PMO package check、Business Starter 142 文件精确投影、CLI 全量测试、README 审计和 release-notes 门禁。
- hosted 与 group 对两个坐标返回完全一致的 version、integrity、shasum 和发布时间；CLI release lock 同时匹配 29 个 npm 坐标，Maven 保持 `1.0.35`。
- 干净消费者只从 npm group 安装 CLI 1.0.103 与其精确依赖的 PMO 1.3.13，完成 full 单体项目初始化、142 文件 locked check、业务模块生成、前端 typecheck、Vite production build 和后端八模块 Maven validate。
- annotated Tag 和 GitHub Release 指向 source commit `80bd147ab4525b581aa5711799d096e8f73ee06d`；Latest 文档页面展示 PMO 1.3.13 / CLI 1.0.103，并由同一 source commit 的 GitHub Pages 成功运行证明。

## v2026.08.08-pmo-1.3.12-cli-1.0.102-worktree-integrity-release - 2026-08-08

Status: `PUBLISHED_AND_VERIFIED`. 发布 PR #753 通过受保护分支 required checks，并以 source commit `695e87ea1e0339db25257d207fa4d5fccaa02e0b`（tree `9bb99388cc297618740a937d9e56ed337ddd8f98`）合并。精确源 bundle 为 447,764,912 字节，SHA-256 为 `a27db0ddd672d54c8213e573e4f26017f5f6946f6222eda4a84c324abf5cb9f2`。`@mango/pmo@1.3.12`、`@mango/cli@1.0.102`、Tag、[GitHub Release](https://github.com/HardyDou/mango/releases/tag/v2026.08.08-pmo-1.3.12-cli-1.0.102-worktree-integrity-release) 与 Latest 文档均已发布并验证；Mango Maven `1.0.35` 只验证、未重新发布。

首次发布 manifest SHA-256 为 `bff7d575e42eeb8dcb87eeef0cacd4041c0a03ddc6b1b19f8c6f2e53d181cf2f`，其中不可变状态均已成功，因 Latest 校验器错误要求页面展示内部脚本文件名而停在 `docs-latest`。第一次只读恢复 manifest SHA-256 为 `1bb4843bcd256f12c34f7feff714e407fe93e18bdd43e62ae14cb250d5eb267f`，它进一步暴露消费者脚本错误复用父仓库 Git 上下文。两份失败证据均保留，未重发任何不可变对象。修正语义校验和消费者隔离后，完整只读恢复 manifest SHA-256 为 `1c236c30d9cb81e5116602968f9139b100059a52d16c42f0c7f0a5d6a953b8c3`。

### Fixed

- 新增 worktree 交付完整性门禁，在任务开始、提交、Push/PR 和清理阶段阻断跨任务复用、漏暂存、未跟踪文件、未 Push 提交和未合并清理。
- 修复 full 业务项目在正常执行 Maven 与前端生产构建后遗留 `.flattened-pom.xml` 和 `frontend/build-reports/`，导致干净 worktree 被交付门禁阻断的问题。
- 为 CLI 生成项目验收增加验证产物忽略规则回归，避免模板后续丢失这两个模式。

### Changed

- 发布同步后的 PMO 规则、中文工程 Skill、业务 baseline、交付保障流程和检查工具；CLI 精确依赖 PMO `1.3.12`。
- 保持全部 27 个非目标 npm 坐标和 Mango Maven `1.0.35` 不变；本批次不包含 Java 制品、数据库 migration 或 Maven 文档快照。

### Versions

| Component           |                               Previous |   Release | Compatibility                                                               |
| ------------------- | -------------------------------------: | --------: | --------------------------------------------------------------------------- |
| `@mango/pmo`        |                               `1.3.11` |  `1.3.12` | 文档合同 schema revision 保持 `1`；新增 worktree 任务身份和提交完整性治理。 |
| `@mango/cli`        |                              `1.0.101` | `1.0.102` | 精确依赖 PMO `1.3.12`；full 模板新增两项构建产物忽略规则。                  |
| Mango Maven backend |                               `1.0.35` | unchanged | 已发布前置版本，仅验证，不重新发布。                                        |
| Other npm packages  | `release-versions.json` current matrix | unchanged | 不重新发布，继续使用 CLI 锁定的既有坐标。                                   |

### Published Packages

| Order | Target                     | Version                                                         | Status                                                                                                                                                                                                |
| ----: | -------------------------- | --------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
|     1 | `@mango/pmo`               | `1.3.12`                                                        | `PUBLISHED_AND_VERIFIED`; hosted/group integrity `sha512-j5FYZ1EJDw9+1Mnkl7X8j8uOS4scPZ134Yc8a+pxwZYwIzvHkzZsvHQsavmp8cbySDCdKYfjy2wgBrKjRtVY/w==`; shasum `53d6df3f29a1dea069427435048feba8822b95a1` |
|     2 | `@mango/cli`               | `1.0.102`                                                       | `PUBLISHED_AND_VERIFIED`; hosted/group integrity `sha512-GBb7lVHnd0XmTXrWi174xELH0FMutFnCiOFJb9YSvIH/QJpvnDSNf25iEWFhYfvTyHU6r84Hp8g1WM6o0iWKHA==`; shasum `7b6405e52ba900a5b0fcb7b247e10913a924c6b6` |
|     3 | Git tag and GitHub Release | `v2026.08.08-pmo-1.3.12-cli-1.0.102-worktree-integrity-release` | `CREATED_AND_VERIFIED`; 均指向 source commit `695e87ea1e0339db25257d207fa4d5fccaa02e0b`                                                                                                               |
|     4 | Latest documentation       | release source above                                            | `PUBLISHED_AND_VERIFIED`; [GitHub Pages run 31253215592](https://github.com/HardyDou/mango/actions/runs/31253215592)；npm-only 批次未创建 Maven 文档快照                                              |

### PMO Required Checks

- `check-worktree-delivery-integrity.mjs`
  - Migration: 已有业务项目升级到 PMO `1.3.12`，逐个处理 active worktree，并把 `.flattened-pom.xml` 与 `frontend/build-reports/` 加入项目根 `.gitignore`。
  - Exception: 只有用户明确确认的精确并行脏 worktree 可在 `start` 阶段保留；提交、交付和清理阶段不允许以例外隐藏当前任务遗漏。
  - Verify: 运行工具单测、CLI 69 项测试，并从本地 tarball 生成空白业务项目，验证未暂存阻断、完整暂存提交、前后端构建和构建后干净交付。

### Upgrade Notes

1. 等待 `@mango/pmo@1.3.12` 和 `@mango/cli@1.0.102` 均从 npm-group 返回精确版本后再升级。
2. 安装 CLI `1.0.102`，先执行 `mango pmo upgrade --project-dir . --to 1.3.12 --dry-run`，审阅后执行实际升级和 `mango pmo check --project-dir . --locked`。
3. 已有业务项目在根 `.gitignore` 增加 `.flattened-pom.xml` 与 `frontend/build-reports/`；新生成的 full 项目已自动包含。
4. 升级后按 `start -> commit -> deliver -> cleanup` 使用交付完整性门禁。`commit` 前必须让当前任务的修改和新文件全部完成提交、忽略或清理取舍。
5. Mango Maven 保持 `1.0.35`，其它前端包保持 CLI `release-versions.json` 中的现有版本。

### Verification

- `@mango/cli` 69 项测试、PMO package build/check、business starter 投影、admin 样式、workspace 布局和 9 次 Maven 生成后端正反向门禁均通过。
- 两轮真实业务项目验证均通过；第二轮从全新 tarball 消费目录生成 full 项目和四层业务模块，前端格式/静态检查/类型/4 项单测/生产构建与后端 8 模块 Maven verify 均成功。
- 实际构建生成 `.flattened-pom.xml` 和三份 `frontend/build-reports` 后，Git 正确忽略这些文件，`deliver` 门禁仍为 PASS。
- hosted 与 group 对两个 npm 坐标返回一致的 version、integrity、shasum 和发布时间；PMO 发布时间为 `2026-08-08T10:56:46.530Z`，CLI 为 `2026-08-08T10:56:56.505Z`。
- 仓库外全新消费者从 npm-group 安装 CLI `1.0.102` 与 PMO `1.3.12`，显式初始化 Git 后创建真实 task worktree；模块生成产生 43 个任务文件，未暂存门禁先阻断，完整暂存后通过并提交。
- 消费者前端格式、ESLint、Stylelint、类型检查、4 项单测和生产构建通过；后端 8 模块 Maven verify 通过；实际生成的 8 个 `.flattened-pom.xml` 与 `frontend/build-reports/frontend-build-report.json` 均被忽略，最终 `deliver` 与 `git status --porcelain` 为空。
- Tag、GitHub Release、Latest 文档和完整只读恢复 manifest 均已验证；发布 Tag 保持指向制品 source commit，不移动到本次 CHANGELOG 收尾提交。

## v2026.08.06-pmo-1.3.11-cli-1.0.101-profile-sections-release - 2026-08-06

Status: `PUBLISHED_AND_VERIFIED`. PR #745 passed the protected required checks and merged as source commit `4592e70ac31cb6e8c57709da027c963e50b9ab80` (tree `b75611a455f354093898b2961ada8ded25197f74`). The exact-source archive is 1,755,463,680 bytes with SHA-256 `2f708650d6d22b426efea1dfe904e2fefbdb9ff6261a6cd2622b4683615f11e8`. All 24 npm coordinates, the immutable tag, [GitHub Release](https://github.com/HardyDou/mango/releases/tag/v2026.08.06-pmo-1.3.11-cli-1.0.101-profile-sections-release) and Latest documentation are published and verified; Mango Maven `1.0.35` was verified and not republished.

The canonical publication manifest SHA-256 is `37de973286f36a3199425346e97a67eb599612db2c7061d8bf6be5726870d8a7`. Its failed post-verify attempt is preserved because the original harness incorrectly required every published package at a non-full admin consumer root after immutable publication had succeeded. No immutable state was retried. The completed read-only recovery manifest SHA-256 is `53e4b2ab50bcf3a4194a50636b04d659bb2de9676b04885a162c3b48755c224c`.

### Fixed

- Publish the actual Auth, Notice, System and Admin Shell runtime code required to aggregate “我的消息、系统公告、通知设置、登录日志” under `/profile`; the previous Nexus coordinates contained documentation but omitted part of this runtime chain.
- Treat path/SHA-256/version-pinned historical lifecycle documents as immutable approval snapshots, so a newer PMO chapter contract no longer produces retroactive failures. Duplicate document IDs, adjacent lifecycle stages and upstream SHA-256 digests remain enforced.
- Verify fixed entry files and Admin Shell's generated `featureRegistrars-*.js` chunk inside packed and published tarballs, preventing source-only fixes from passing release verification.

### Changed

- Publish the complete exact-dependency frontend closure selected by release impact, then publish PMO `1.3.11` and CLI `1.0.101`. Mango Maven remains `1.0.35`; this npm-only batch contains no Java artifact, database migration or versioned Maven documentation snapshot.
- Keep new module generation on the canonical code baseline and update its frontend dependency pins to the same release matrix.

### Versions

| Component                  |                                                              Previous |                                                               Release | Compatibility                                                                                                              |
| -------------------------- | --------------------------------------------------------------------: | --------------------------------------------------------------------: | -------------------------------------------------------------------------------------------------------------------------- |
| `@mango/pmo`               |                                                              `1.3.10` |                                                              `1.3.11` | Schema revision remains `1`; unchanged `1.3.10` lifecycle documents require the generated path/SHA/version baseline.       |
| `@mango/cli`               |                                                             `1.0.100` |                                                             `1.0.101` | Locks PMO `1.3.11`, Maven `1.0.35` and the complete frontend matrix below.                                                 |
| Profile runtime chain      | Auth `1.0.25`, Notice `1.0.37`, System `1.0.31`, Admin Shell `1.0.57` | Auth `1.0.26`, Notice `1.0.38`, System `1.0.32`, Admin Shell `1.0.58` | Patch-compatible public registrars and Shell aggregation; existing menu, permission and tenant contracts remain unchanged. |
| Remaining frontend closure |                                               last published versions |                                                  exact versions below | Patch bumps preserve exact internal dependency alignment; no backend or database change.                                   |
| Mango Maven backend        |                                                              `1.0.35` |                                                             unchanged | Verified prerequisite only; not republished.                                                                               |

### Published Packages

| Order | Target                                                                                                                                                 | Version                                                                                  | Status                                                                           |
| ----: | ------------------------------------------------------------------------------------------------------------------------------------------------------ | ---------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------- |
|     1 | `@mango/common`                                                                                                                                        | `1.0.26`                                                                                 | `PUBLISHED_AND_VERIFIED`                                                         |
|     2 | `@mango/auth`, `@mango/rbac`, `@mango/grid-layout`, `@mango/home`, `@mango/site-shell`                                                                 | `1.0.26`, `1.0.24`, `1.0.17`, `1.0.15`, `1.0.13`                                         | `PUBLISHED_AND_VERIFIED`                                                         |
|     3 | `@mango/grid-widgets`                                                                                                                                  | `1.0.23`                                                                                 | `PUBLISHED_AND_VERIFIED`                                                         |
|     4 | Exact cyclic cohort: `@mango/admin-pages`, `@mango/file`, `@mango/system`                                                                              | `1.0.33`, `1.0.34`, `1.0.32`                                                             | `PUBLISHED_AND_VERIFIED`                                                         |
|     5 | `@mango/calendar`, `@mango/cms`, `@mango/job`, `@mango/link`, `@mango/notice`, `@mango/numgen`, `@mango/payment`, `@mango/template`, `@mango/workflow` | `1.0.34`, `1.0.23`, `1.0.26`, `1.0.20`, `1.0.38`, `1.0.35`, `1.0.26`, `1.0.34`, `1.0.40` | `PUBLISHED_AND_VERIFIED`                                                         |
|     6 | `@mango/workflow-business-example`                                                                                                                     | `1.0.39`                                                                                 | `PUBLISHED_AND_VERIFIED`                                                         |
|     7 | `@mango/admin-shell`                                                                                                                                   | `1.0.58`                                                                                 | `PUBLISHED_AND_VERIFIED`                                                         |
|     8 | `@mango/admin`                                                                                                                                         | `1.0.64`                                                                                 | `PUBLISHED_AND_VERIFIED`                                                         |
|     9 | `@mango/pmo`                                                                                                                                           | `1.3.11`                                                                                 | `PUBLISHED_AND_VERIFIED`                                                         |
|    10 | `@mango/cli`                                                                                                                                           | `1.0.101`                                                                                | `PUBLISHED_AND_VERIFIED`                                                         |
|    11 | Git tag and GitHub Release                                                                                                                             | `v2026.08.06-pmo-1.3.11-cli-1.0.101-profile-sections-release`                            | `CREATED_AND_VERIFIED`                                                           |
|    12 | Latest documentation                                                                                                                                   | release source above                                                                     | `PUBLISHED_AND_VERIFIED`; npm-only batch, versioned docs snapshot not applicable |

### Upgrade Notes

1. Wait until all listed npm coordinates resolve from the configured consume registry. Do not combine the new Notice or Shell package with the old exact-dependency matrix.
2. Install `@mango/cli@1.0.101`, run `mango pmo upgrade --project-dir . --to 1.3.11 --dry-run`, review the projected baseline, then perform the upgrade and run `mango pmo check --project-dir . --locked`.
3. Keep Mango Maven `1.0.35`. Reinstall the frontend with a clean/frozen lock, rebuild the business application, and do not rewrite approved historical documents merely to add a section introduced by PMO `1.3.10` or `1.3.11`.
4. Log in to the real business application and verify `/profile` exposes “我的消息、系统公告、通知设置、登录日志”; exercise each entry with the current account and confirm browser console/network contain no unexplained failures.

### Verification

- PR #745 passed `pr-contract-check`, `pmo-doc-check`, `frontend-pr-quality` and the underlying PMO, CLI, package, documentation and frontend gates. Live branch protection matched `.github/branch-protection-policy.json` before publication.
- All 24 coordinates resolve from npm-hosted and npm-group with identical versions, integrity, shasum and publication timestamps. Every tarball contract passed and each immutable coordinate was published exactly once. CLI release lock matches all 29 local package versions and keeps Maven `1.0.35`.
- Git tag and GitHub Release point to source commit `4592e70a...`; Pages run `31083471251` published and verified Latest documentation from the same source.
- A clean npm-group consumer installed CLI `1.0.101` and PMO `1.3.11`, passed locked PMO validation, generated a module from the published code baseline, passed `vue-tsc` and produced a production build. The real business project also resolved Admin `1.0.64`, Admin Shell `1.0.58`, Notice `1.0.38` and System `1.0.32`, passed its 11/11 upgrade contract, PMO document-set regression, typecheck, production build and runtime health check against database `mango_dev_business_system_upgrade_latest_mango_006`.
- The business application's authenticated `/profile` click-through screenshot and console/network capture remain a business UI acceptance follow-up because the verification session had no controllable browser instance. This does not weaken the completed immutable publication, dual-registry verification, package contracts or clean-consumer build evidence.

## v2026.08.06-cli-1.0.100-code-baseline-consumer-fix - 2026-08-06

Status: `PUBLISHED_AND_VERIFIED`. Source commit `d7cca37c49d70de531b21a33bab3719ddf0ee939` (tree `1a03266a0847b848bb343d48b1ea7b99baa43def`) published only `@mango/cli@1.0.100`, tag and GitHub Release `v2026.08.06-cli-1.0.100-code-baseline-consumer-fix`, and verified Latest documentation. The exact-source bundle SHA-256 is `f52c841f7078707710a3b200823c84294bebb5b68b0b7610a958674d2dada3af`. Existing `@mango/pmo@1.3.10` and Mango Maven `1.0.35` were verified and not republished.

### Fixed

- Resolve the installed `@mango/pmo` package through its public entry and locate its owning package root before reading `dist/baseline/code-templates/business-module`.
- Support npm, pnpm virtual-store and workspace-link layouts without assuming the source-only sibling directory name `mango-pmo`.
- Add a packed tarball consumer regression that installs PMO/CLI outside the monorepo, generates a project, runs `mango module add` with `moduleKebab=quality-center` and `aggregateKebab=review-record`, checks baseline convention evidence and rejects unresolved placeholders.

### Versions

| Component                   |                           Previous |   Release | Compatibility                                                                                                                                |
| --------------------------- | ---------------------------------: | --------: | -------------------------------------------------------------------------------------------------------------------------------------------- |
| `@mango/cli`                |                           `1.0.99` | `1.0.100` | Corrective patch for installed-package code-baseline resolution; command syntax, generated module contract and release matrix are unchanged. |
| `@mango/pmo`                |                           `1.3.10` | unchanged | Already published and verified; supplies the canonical code baseline consumed by CLI `1.0.100`.                                              |
| Mango Maven backend         |                           `1.0.35` | unchanged | No Maven artifact, runtime code or database migration is published.                                                                          |
| Other frontend npm packages | CLI `release-versions.json` matrix | unchanged | No runtime frontend package is republished.                                                                                                  |

### Published Packages

| Order | Target                             | Version                                              | Status                                                                                  |
| ----: | ---------------------------------- | ---------------------------------------------------- | --------------------------------------------------------------------------------------- |
|     1 | Existing prerequisite `@mango/pmo` | `1.3.10`                                             | `PUBLISHED_AND_VERIFIED`; not republished                                               |
|     2 | `@mango/cli`                       | `1.0.100`                                            | `PUBLISHED_AND_VERIFIED`                                                                |
|     3 | Git tag and GitHub Release         | `v2026.08.06-cli-1.0.100-code-baseline-consumer-fix` | `CREATED_AND_VERIFIED`                                                                  |
|     4 | Latest documentation               | release source above                                 | `PUBLISHED_AND_VERIFIED`; npm-only batch did not create a Maven versioned docs snapshot |

### Upgrade Notes

1. Do not use `@mango/cli@1.0.99` for `mango module add`; that immutable coordinate resolves PMO correctly for project initialization but uses a source-only path for module templates.
2. Install `@mango/cli@1.0.100` from the consume registry with `@mango/pmo@1.3.10`, then run `mango pmo check --project-dir . --locked`.
3. Existing generated projects and modules do not require rewriting. Retry only the failed `mango module add` command after upgrading the project-local CLI.
4. Keep Mango Maven `1.0.35` and all non-target npm coordinates at the versions in CLI `1.0.100`.

### Verification

- PR #742 passed the protected required checks. PMO/starter projection checks, CLI full tests, the offline packed-tarball regression, release-impact/version-lock checks, generated backend gate, admin styles and documentation audits passed from the protected release source.
- Before publication, both registries proved `@mango/cli@1.0.100` absent and returned identical existing PMO metadata. After publication, hosted/group returned CLI integrity `sha512-UWkwDCi0gpHmlldzByCp6Ws81ZBJ5FrelbhpPSAeFxTwvlSwmJT+ykJwY/y/8IIdIRazrg5ORoWPS1BYi5UmLQ==`, shasum `dd5ebe57b22028a85229d8be06809b390173ea86` and publication time `2026-08-06T04:29:52.947Z`.
- A clean isolated-cache `npm-group` consumer installed remote CLI `1.0.100` and PMO `1.3.10`, initialized a full project, generated `quality-center/review-record`, passed locked PMO validation, proved all 11 code-baseline conventions and found zero unresolved placeholders.
- The completed recovery manifest SHA-256 is `e5cef422ac6feeb423896e0d41ef962912b94951c6baff9217fbe2c89560ff4a`. The preserved pre-immutable failed manifest SHA-256 is `1299751530902e2b12a2a312d9f2c9a8297c4dd79d3dbde03ea47d94babab9e0`; it failed only on an invalid release-impact base before Tag, Release or npm mutation. The earlier `1.0.99` failed post-verify manifest remains `1501a6dbc47d05954aad61da3f779b13aa79def68a6fde1516c0c640cf47e89c`.

## v2026.08.06-pmo-1.3.10-cli-1.0.99-code-baseline-release - 2026-08-06

Status: `PUBLISHED_WITH_FAILED_POST_VERIFY`. Source commit `d22c5dde80c52c83f50b7b65f172dad38d6168c3` (tree `05167e2e1712fa42107758e8a6168f9bf91ae341`) published `@mango/pmo@1.3.10` and `@mango/cli@1.0.99`, tag and GitHub Release `v2026.08.06-pmo-1.3.10-cli-1.0.99-code-baseline-release`, and Latest docs. The exact-source bundle SHA-256 is `f9d4e17ba0abb1549ce10776c080de7899aae02b3efb7d84a22963fb53c28b5e`. Dual-registry package verification passed, but the clean consumer proved CLI `1.0.99` resolves module templates through a source-only path and fails `mango module add`; the failed manifest SHA-256 is `1501a6dbc47d05954aad61da3f779b13aa79def68a6fde1516c0c640cf47e89c`. Do not republish or declare this batch complete.

### Added

- Add the canonical `business-module` code baseline, covering the backend API/core/starter/starter-remote module and package structure, Flyway/resources, frontend API/page packages, public exports and focused tests.
- Add typed template inputs such as `moduleKebab`, derived names, manifest-declared outputs, rule coverage, template self-checks and generated-project checks.
- Bind concrete Mango conventions to template evidence, including `XxxCode implements BizCode`, `Require`, typed CRUD services, tenant entities, Mapper/API/resource/migration patterns, frontend registration and tests.
- Bind generated Java to Mango Checkstyle and architecture rule profiles so templates demonstrate each governed code rule through executable code and machine checks.

### Changed

- Make code baselines and target repository source the default development inputs; references are directed lookups instead of a mandatory bulk-reading stage.
- Require newly generated code to follow the selected baseline even when surrounding legacy code is non-standard, while limiting cleanup of touched legacy code to behavior-preserving, locally verifiable violations in the same symbol or code block.
- Package the canonical code templates, renderer/evaluator, development routing and synchronized business-starter projection in PMO `1.3.10`; CLI `1.0.99` consumes that exact PMO version for project generation and `mango module add`.

### Versions

| Component                                                                    |                               Previous |                            Release | Compatibility                                                                                                                                                                           |
| ---------------------------------------------------------------------------- | -------------------------------------: | ---------------------------------: | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `@mango/pmo`                                                                 |                                `1.3.9` |                           `1.3.10` | Patch-compatible baseline and workflow update; lifecycle contract schema remains revision `1`, with `1.3.9` admitted only through the existing controlled historical-document baseline. |
| `@mango/cli`                                                                 |                               `1.0.98` |                           `1.0.99` | Patch-compatible CLI/template release that exactly depends on PMO `1.3.10`; command names and existing generated project runtime behavior remain compatible.                            |
| Canonical business-module code baseline, starter/module templates and Skills |      PMO `1.3.9` / CLI `1.0.98` bundle | PMO `1.3.10` / CLI `1.0.99` bundle | New module generation uses the canonical template; existing business source is not rewritten automatically.                                                                             |
| Mango Maven backend                                                          |                               `1.0.35` |                          unchanged | No Java runtime, Maven artifact or database migration is published.                                                                                                                     |
| Other frontend npm packages                                                  | current `release-versions.json` matrix |                          unchanged | No runtime frontend package is republished.                                                                                                                                             |

### Published Packages

| Order | Target                     | Version                                                   | Status                                                           |
| ----: | -------------------------- | --------------------------------------------------------- | ---------------------------------------------------------------- |
|     1 | `@mango/pmo`               | `1.3.10`                                                  | `PUBLISHED_AND_VERIFIED`                                         |
|     2 | `@mango/cli`               | `1.0.99`                                                  | `PUBLISHED_BUT_CONSUMER_FAILED`; superseded by planned `1.0.100` |
|     3 | Git tag and GitHub Release | `v2026.08.06-pmo-1.3.10-cli-1.0.99-code-baseline-release` | `CREATED_AND_VERIFIED`                                           |
|     4 | Latest documentation       | release tag above                                         | `PUBLISHED_AND_VERIFIED`; no Maven versioned docs snapshot       |

### Upgrade Notes

1. Do not install `@mango/cli@1.0.99` for module generation; use the corrective CLI `1.0.100` with the already published PMO `1.3.10`.
2. In an existing business repository, run `mango pmo upgrade --project-dir . --to 1.3.10 --dry-run`, review the baseline, code-template, Agent and Skill changes, then run the upgrade with the project's normal shell-sync choice and finish with `mango pmo check --project-dir . --locked`.
3. Use `mango module add` for new modules so generation starts from the published canonical business-module baseline. Existing modules are not bulk-rewritten; clean only behavior-preserving violations in the exact legacy symbol or block touched by a future change.
4. Keep Mango Maven `1.0.35` and every non-target npm coordinate at the versions packaged in CLI `1.0.99`. No database rebuild or migration is required by this release.

### Verification

- PR #737 passed `pr-contract-check`, `pmo-doc-check`, `frontend-pr-quality` and the underlying PMO, CLI/JavaScript, Java and documentation gates before merge.
- PMO package build/pack verification, CLI tests, code-baseline tests, template projection checks, release-impact/version checks, generated backend gate, admin style checks and capability-document audits passed from the protected release commit.
- Both packages were absent before publication. Hosted/group returned matching metadata after publication: PMO integrity `sha512-MP6+bXOlWWlVC46mIX4zl5hQkWKZyZM0iZXmHVYMyHDCx6NXyk+5I2E85QPArfRqR3kAGV+Wh86cIxDidastCA==`, shasum `80554aa93dec2316160b2483cb2fa72be23c62ad`, published `2026-08-06T02:47:38.897Z`; CLI integrity `sha512-N0fpZjfLZuAS5vTmmLnBtSPNPscsLm43iXilg2AZ+mzEFJM/PSS1LDpK8uiu3I3Fc9Ka8XTysyUJrmjena0AwQ==`, shasum `ca4a6288c65e0860a8ac14b55064ac5587b8c8d5`, published `2026-08-06T02:47:54.892Z`.
- Clean `npm-group` installation and full project generation succeeded, but `mango module add quality-center --aggregate review-record` failed before rendering because CLI looked for `mango-pmo/code-templates/business-module` beside its pnpm store package instead of resolving installed `@mango/pmo`. This is a release-blocking consumer failure, not a verification exception.

## v2026.08.05-maven-1.0.35-numgen-1.0.34-admin-1.0.63-cli-1.0.98-release - 2026-08-05

Status: `PUBLISHED_AND_VERIFIED`. Published from protected `main` source commit `ce9262beccad859a43299d7df554747e1b108b0a` (tree `4ec8532b59a3f4c377715b4e387cf6c814ee7f1e`) after Issue #730, implementation PR #731 and release PR #733 passed their required checks. The exact-source bundle SHA-256 is `3e22057b0af7c3e13f1bedf733952ae7c210a8bd85481c06ade0a558c7f91d41`. Maven `1.0.35`, `@mango/numgen@1.0.34`, `@mango/admin@1.0.63` and `@mango/cli@1.0.98` are `PUBLISHED_AND_VERIFIED`; the immutable tag and [GitHub Release](https://github.com/HardyDou/mango/releases/tag/v2026.08.05-maven-1.0.35-numgen-1.0.34-admin-1.0.63-cli-1.0.98-release) are `CREATED_AND_VERIFIED`.

The completed read-only verification manifest SHA-256 is `d1021af285b1ed607db2ba210526e75a95ac544f26f6ca7b5cbf495cb2900c5a`. Audit evidence preserves the original failed publication manifest `603c16f59695e7544476f3ee8c7187257c6fc86e5f55dd1a74bbd5a87506e249`, artifact-recovery manifest `f9d8a1896107ff41e76c99717553241d2bbb7a6f8d67c555b8dee5dadc91d360` and final-recovery harness-failure manifest `f3b12104d9530d2b1c4c8b54e6cfc40ae85b3cb29810a925dd500cd184c55b9e`. The first Maven attempt's three partial Nexus components were deleted under receipt `d636161625fa55bd8d70ed4874389e79398723d7731f1b13b256e51db112d571` only after 668 publish/consume checks proved all 334 target paths absent (`9a52894b608442508e7bf03b49ae2549b07ad8949f7679c3a580bc893b299046`). The canonical Maven batch then ran once from the exact source; no passed immutable coordinate was republished during later recovery.

### Fixed

- Allow numgen DATE segments to use `MMdd` and arbitrary `DateTimeFormatter` patterns from the management page, with live preview and explicit validation errors.
- Support daily and yearly sequence grouping needed by the business business-number formats `YYYY年分离式字第XXMMDDNNNN号` and `AAA（YYYY）年第XXNNNN号`.
- Keep the persisted frontend configuration, backend date validation and injected-clock tests aligned.

### Versions

| Component                                                    | Previous |   Release | Compatibility                                                                 |
| ------------------------------------------------------------ | -------: | --------: | ----------------------------------------------------------------------------- |
| Mango Maven non-app backend and `io.mango:mango-docs-bundle` | `1.0.34` |  `1.0.35` | Patch-compatible numgen rule validation and rendering; no database migration. |
| `@mango/numgen`                                              | `1.0.33` |  `1.0.34` | Patch-compatible management-page configuration and preview behavior.          |
| `@mango/admin`                                               | `1.0.62` |  `1.0.63` | Republished aggregate closure for the fixed numgen package.                   |
| `@mango/cli`                                                 | `1.0.97` |  `1.0.98` | Locks Maven `1.0.35` and the matching frontend matrix.                        |
| `@mango/pmo`                                                 |  `1.3.9` | unchanged | No PMO source or packaged baseline change.                                    |

### Published Packages

| Order | Target                                                          | Version                                                                  | Status                   |
| ----: | --------------------------------------------------------------- | ------------------------------------------------------------------------ | ------------------------ |
|     1 | Complete non-app Maven Reactor and `io.mango:mango-docs-bundle` | `1.0.35`                                                                 | `PUBLISHED_AND_VERIFIED` |
|     2 | `@mango/numgen`, `@mango/admin`, `@mango/cli`                   | `1.0.34`, `1.0.63`, `1.0.98`                                             | `PUBLISHED_AND_VERIFIED` |
|     3 | Git tag and GitHub Release                                      | `v2026.08.05-maven-1.0.35-numgen-1.0.34-admin-1.0.63-cli-1.0.98-release` | `CREATED_AND_VERIFIED`   |
|     4 | Latest docs and versioned docs snapshot                         | release tag above                                                        | `PUBLISHED_AND_VERIFIED` |

### Upgrade Notes

1. Upgrade the complete Mango backend matrix to Maven `1.0.35`; do not mix Maven `1.0.34` modules with this batch.
2. Install `@mango/cli@1.0.98` for new or upgraded projects so the packaged `release-versions.json` selects Maven `1.0.35`, `@mango/numgen@1.0.34` and `@mango/admin@1.0.63`.
3. Existing numgen rules remain valid. Configure a DATE segment with `MMdd` or another `DateTimeFormatter` pattern, and set DATE `sequenceScope=1` when the sequence should reset by the rendered date group.

### Verification

- Core Maven tests passed 26/26 with changed-only Java quality `newIssueCount=0`; numgen frontend unit tests passed 3/3 together with build, E2E persistence, page configuration and frontend baseline checks in PR #731.
- Maven `1.0.35` and `io.mango:mango-docs-bundle:1.0.35` resolve from both publish and consume repositories. All Maven build and consumer commands used release-specific repositories under `.runtime`, never the shared `~/.m2/repository`.
- Both npm registries returned and verified the published tarballs for `@mango/numgen@1.0.34`, `@mango/admin@1.0.63` and `@mango/cli@1.0.98`, including matching consume-registry versions and integrity values.
- A clean npm-group consumer installed CLI `1.0.98`, generated a full monolith project with Maven `1.0.35` / PMO `1.3.9` / numgen `1.0.34` / admin `1.0.63`, passed locked PMO validation (142 files and 33 Skill files with no drift), frontend typecheck and production build, and the complete backend `mvn verify` using isolated `.runtime/release-m2-business-1.0.35`.
- Pages run [31004400570](https://github.com/HardyDou/mango/actions/runs/31004400570) built and deployed from merged snapshot PR #735. The [versioned documentation snapshot](https://hardydou.github.io/mango/versions/v2026.08.05-maven-1.0.35-numgen-1.0.34-admin-1.0.63-cli-1.0.98-release/) returns HTTP 200.
- The completed read-only state machine records every applicable state as `passed`, including source, required checks, tag, GitHub Release, Maven/npm dual-registry verification, documentation, clean consumer verification and cleanup. The release tag remains pinned to source commit `ce9262be...`; this closeout is documentation-only.

## v2026.08.05-maven-1.0.34-workflow-withdraw-release - 2026-08-05

Status: `PUBLISHED_AND_VERIFIED`. Published from protected `main` commit `811cc642e04b3dacc5f12dd0255e81cf739afab1` (tree `6decfe773756d59c83b0b13c7d6f9ba27d573503`) after Issue #725 and its required checks passed. The exact-source bundle SHA-256 is `f31db99c094cb3810ab3f2e159608d910c35e2c7a8b90d82f95e671792bd717d`. The complete non-app Maven Reactor and matching `io.mango:mango-docs-bundle:1.0.34` are published and verified from both configured Maven repositories. CLI, PMO and frontend npm coordinates are unchanged and were not republished.

The completed recovery publication manifest SHA-256 is `6a13c07ebc6dd10b4d92031b42fdb457a1619ba99a613bf64d0f97e38f7498ee`; the preserved first-attempt manifest SHA-256 is `0c6df7bd3baca910daccd2a2c3cdd39b88c9edd72091f373e39970b1b927773a`. The first attempt's isolated `io.mango.tools:mango-architecture-verification:1.0.34` component was removed after publish/consume back-checks proved it was the only partial remote mutation; no immutable coordinate was overwritten or republished. The completed state machine recorded all applicable states as `passed`, including clean consumer resolution. The release tag remains pinned to `811cc642...`; the CHANGELOG closeout commit is documentation-only.

### Fixed

- Add the public `WorkflowProcessApi.withdraw()` contract and `POST /workflow/processes/withdraw` endpoint for an original applicant to withdraw a running business approval by application ID or process instance ID.
- Enforce tenant and applicant ownership, the `IN_APPROVAL` state boundary and the `workflow:process:withdraw` permission; repeated withdrawal is idempotent and other terminal states remain unchanged.
- Terminate the Flowable runtime instance and current tasks, persist the `WITHDRAWN` application state and withdrawal audit action, and publish `workflow.process.withdrawn` before `workflow.process.ended`.
- Keep local and remote starter contracts aligned and document the business-owned status-machine and event-consumption responsibilities.

### Versions

| Component                                                    |                 Previous |   Release | Compatibility                                                                                                       |
| ------------------------------------------------------------ | -----------------------: | --------: | ------------------------------------------------------------------------------------------------------------------- |
| Mango Maven non-app backend and `io.mango:mango-docs-bundle` |                 `1.0.33` |  `1.0.34` | Patch-compatible Workflow API, withdrawal behavior and remote adapter additions; no database migration is required. |
| `@mango/cli`                                                 |                 `1.0.97` | unchanged | This Maven-only batch does not republish CLI; generated-project defaults remain unchanged.                          |
| `@mango/pmo`                                                 |                  `1.3.9` | unchanged | No PMO rule, contract, Agent, Skill or packaged baseline changes.                                                   |
| Frontend npm packages                                        | current published matrix | unchanged | No frontend source or npm package is published.                                                                     |

### Published Packages

| Order | Target                                                                     | Version                                              | Status                   |
| ----: | -------------------------------------------------------------------------- | ---------------------------------------------------- | ------------------------ |
|     1 | Complete non-app `io.mango` Maven Reactor and `io.mango:mango-docs-bundle` | `1.0.34`                                             | `PUBLISHED_AND_VERIFIED` |
|     2 | Git tag, GitHub Release, Latest docs and versioned docs snapshot           | `v2026.08.05-maven-1.0.34-workflow-withdraw-release` | `CREATED_AND_VERIFIED`   |

### Upgrade Notes

1. Upgrade all `io.mango` backend dependencies together through `mango-parent` or `mango-bom` `1.0.34`; do not mix individual `1.0.33` and `1.0.34` modules.
2. Existing CLI `1.0.97` projects must set `mango.version=1.0.34` explicitly to consume this Maven-only patch. Keep `@mango/pmo@1.3.9` and the current frontend package matrix unchanged.
3. Business modules must decide whether a document is withdrawable in their own state machine, call the public Workflow API, and handle `workflow.process.withdrawn` idempotently; Workflow does not add a frontend withdrawal button or replace business-state ownership.
4. Consumers using the remote starter must update the complete Maven matrix together so the API, controller and Feign contracts resolve at the same version.

### Verification

- The Workflow API, core, starter and starter-remote gates must pass, including the withdrawal unit suite, H2 plus real Mapper state/audit/task-cleanup verification, HTTP/API surface contracts and Feign contracts.
- The complete non-app Maven batch, documentation bundle, release-note checker, capability documentation gates and repository source checks must pass from the protected release commit.
- Every Maven `1.0.34` coordinate and `io.mango:mango-docs-bundle:1.0.34` must resolve from both publish and consume registries with matching checksums. A clean isolated Maven consumer must resolve the published BOM, Workflow API, Workflow starter and docs bundle without using the source workspace or shared local release cache.
- Publication and consume back-checks covered 120 Maven HTTP verification targets, including the complete non-app Reactor, `io.mango:mango-bom:1.0.34`, `io.mango.tools:mango-architecture-verification:1.0.34` and `io.mango:mango-docs-bundle:1.0.34`; publish and consume repositories returned matching versions and checksums.
- A clean isolated Maven consumer used `.runtime/maven-consumer-1.0.34` and resolved `io.mango.platform.workflow:mango-workflow-api:1.0.34` (219,907 bytes), `io.mango.platform.workflow:mango-workflow-starter:1.0.34` (49,497 bytes) and `io.mango:mango-docs-bundle:1.0.34` (192,530,056 bytes) from `maven-public`.
- The immutable tag resolves to `811cc642e04b3dacc5f12dd0255e81cf739afab1`, and the [GitHub Release](https://github.com/HardyDou/mango/releases/tag/v2026.08.05-maven-1.0.34-workflow-withdraw-release) is non-draft and non-prerelease. Latest docs and the [versioned docs snapshot](https://hardydou.github.io/mango/versions/v2026.08.05-maven-1.0.34-workflow-withdraw-release/) return HTTP 200 and contain the withdrawal contract and integration guidance.

## v2026.08.03-maven-1.0.33-baseline-web-errors-release - 2026-08-03

Status: `PUBLISHED_AND_VERIFIED`. This Maven-only patch was published from protected `main` commit `19a9160a6f57e80b257418f4ca90a208c7cd958a` and tree `97df70447980438cd412ce0f869cc3c06f48f415`; the exact-source bundle SHA-256 is `edd3c2fb9a4e20e41ff6f91ec1ac288490047eb70a05815c8af32be100dbef2a`. The complete non-app Maven Reactor and `io.mango:mango-docs-bundle:1.0.33`, immutable tag, [GitHub Release](https://github.com/HardyDou/mango/releases/tag/v2026.08.03-maven-1.0.33-baseline-web-errors-release), both Maven registries and a clean isolated consumer are verified. The completed read-only verification manifest SHA-256 is `1cbc624b6d79e2664a894699a3ceb203ac21fde6122ec403e5fae1826ce02e97`; the publication manifest SHA-256 is `328c6095af718bd65a21e98043990286e2332b9856cec71bb056c5bd5f99c0cc` and is retained because its post-verifier exceeded Node's default output buffer while listing the 192 MB docs JAR after immutable publication had succeeded. No immutable artifact was republished. CLI `1.0.97`, PMO `1.3.9`, CLI's Maven `1.0.32` default and frontend npm coordinates remain unchanged.

### Fixed

- Make `mango:baseline-generate` create replay, determinism and verification schemas with the explicit default `utf8mb4 / utf8mb4_unicode_ci` pair, so BSQL no longer captures a build machine's `utf8mb4_0900_ai_ci` server default. Explicit safe overrides remain supported and are recorded in the baseline manifest and fingerprint.
- Map Jackson unknown-property, invalid-format and mismatched-input failures to safe full JSON paths such as `materials[0].materialCategoryCode`, stable target categories and a dedicated date-time message. Malformed JSON without a reliable path continues to return HTTP 400 with a safe top-level message.
- Keep request-body error responses free of submitted values, complete request bodies, exception stacks and Java class names; preserve the host application's existing `FAIL_ON_UNKNOWN_PROPERTIES` choice instead of weakening unknown-field validation.

### Versions

| Component                                                    |                 Previous |   Release | Compatibility                                                                                                                                                        |
| ------------------------------------------------------------ | -----------------------: | --------: | -------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Mango Maven non-app backend and `io.mango:mango-docs-bundle` |                 `1.0.32` |  `1.0.33` | Patch-compatible build determinism and HTTP error-diagnostic fixes; successful request contracts, database migrations and `R` response shape are unchanged.          |
| `@mango/cli`                                                 |                 `1.0.97` | unchanged | This Maven-only batch does not republish CLI; its generated-project default remains Maven `1.0.32`. Consumers opting into these fixes set Maven `1.0.33` explicitly. |
| `@mango/pmo`                                                 |                  `1.3.9` | unchanged | No PMO rule, contract, Agent, Skill, template or packaged baseline changes.                                                                                          |
| Frontend npm packages                                        | current published matrix | unchanged | No frontend code or npm package is published.                                                                                                                        |

### Published Packages

| Order | Target                                                                     | Version                                                | Status                   |
| ----: | -------------------------------------------------------------------------- | ------------------------------------------------------ | ------------------------ |
|     1 | Complete non-app `io.mango` Maven Reactor and `io.mango:mango-docs-bundle` | `1.0.33`                                               | `PUBLISHED_AND_VERIFIED` |
|     2 | Git tag, GitHub Release, Latest docs and versioned docs snapshot           | `v2026.08.03-maven-1.0.33-baseline-web-errors-release` | `CREATED_AND_VERIFIED`   |

### Upgrade Notes

1. Upgrade all `io.mango` backend dependencies together through `mango-parent` or `mango-bom` `1.0.33`; do not mix individual `1.0.32` and `1.0.33` modules.
2. Existing CLI `1.0.97` projects must set `mango.version=1.0.33` explicitly to consume this Maven-only patch. Keep `@mango/pmo@1.3.9` and the current frontend package matrix unchanged.
3. Rebuild BSQL with `mango:baseline-generate`. The default target is `utf8mb4 / utf8mb4_unicode_ci`; deployments that override either value must use a valid matching pair and create the target business database with the same semantics.
4. Applications that require unknown JSON fields to fail must retain their existing Jackson strict setting. No database migration, frontend change or PMO migration is required.

### Verification

- The Maven plugin unit and real-MySQL regression must prove replay, determinism and verification schemas use the configured charset/collation, manifest and fingerprint values match, and invalid combinations fail before schema creation.
- The Web Starter random-port Tomcat suite must cover unknown nested fields, nested list type mismatch, date-time format errors, malformed JSON and sensitive-value non-disclosure.
- The complete non-app Maven batch, documentation bundle, release-note checker, capability documentation gates and repository source checks must pass from the protected release commit.
- Every Maven `1.0.33` coordinate must resolve from both publish and consume registries with matching checksums. A clean isolated Maven consumer must resolve the published BOM, Maven plugin and Web Starter without using the source workspace or shared local release cache.
- Publication verification confirmed 188 coordinates and 334 POM/JAR primary files in both `maven-releases` and `maven-public` with matching SHA-1 values. The isolated consumer also resolved `io.mango:mango-docs-bundle:1.0.33` and confirmed `MySqlSchemaDefaults.class`, `GlobalExceptionHandler.class` and the matching versioned documentation snapshot are present.
- The immutable tag resolves to `19a9160a6f57e80b257418f4ca90a208c7cd958a`. The canonical verification and preserved publication manifests are recorded under `mango-docs/evidence/governance/`.

## v2026.08.03-cli-1.0.97-release-matrix-sync-release - 2026-08-03

Status: `PUBLISHED_AND_VERIFIED`. This CLI-only patch was published from protected `main` commit `ad19d298b1c2c9a13f61bb3875d783d554013f7f` and tree `ebc5b637f69ce99c39ecad48adae16dad5532917`; the exact-source bundle SHA-256 is `41677a9a26946ec4be6ab14365856437cdd9d6c38507cf8a09cbeda48074633b`. `@mango/cli@1.0.97`, the immutable tag, [GitHub Release](https://github.com/HardyDou/mango/releases/tag/v2026.08.03-cli-1.0.97-release-matrix-sync-release), both private registries and a clean generated-project consumer are verified. The completed read-only manifest SHA-256 is `a3754a5d454f86f9289dc36b4d055891d65df74ba704ae6765533266a95ff581`; the earlier publication manifest (`753dd5a29b3b81d2be616e3bd971446198156bb9c222eeb9f2a2664023d671a2`) is retained because its first consume verifier misread Nexus's flat `dist.integrity` keys after publication had already succeeded. No Maven, PMO or runtime frontend package was republished.

### Fixed

- Replace the stale Maven `1.0.31` lock packaged in CLI `1.0.96` with the published Maven `1.0.32` backend.
- Package the current frontend matrix headed by `@mango/admin@1.0.62` and `@mango/common@1.0.25` instead of letting consumers receive the older `1.0.61` / `1.0.24` tuple from CLI `1.0.96`.
- Treat `release-versions.json` changes as CLI release impact so a matrix update requires a new CLI package version.

### Versions

| Component                   |                                                      Previous |                                       Release | Compatibility                                                                                         |
| --------------------------- | ------------------------------------------------------------: | --------------------------------------------: | ----------------------------------------------------------------------------------------------------- |
| `@mango/cli`                |                                                      `1.0.96` |                                      `1.0.97` | Patch-compatible version-lock correction; CLI commands and generated project structure are unchanged. |
| Mango Maven backend         |                                          `1.0.31` in CLI lock |                                      `1.0.32` | References the already-published Maven release; no Maven artifact is republished.                     |
| Frontend aggregate / common | `@mango/admin@1.0.61`, `@mango/common@1.0.24` in CLI `1.0.96` | `@mango/admin@1.0.62`, `@mango/common@1.0.25` | References the already-published 22-package dependency closure.                                       |
| `@mango/pmo`                |                                                       `1.3.9` |                                     unchanged | No PMO source, baseline or package release.                                                           |

### Published Packages

| Order | Target                     | Version                                              | Status                   |
| ----: | -------------------------- | ---------------------------------------------------- | ------------------------ |
|     1 | `@mango/cli`               | `1.0.97`                                             | `PUBLISHED_AND_VERIFIED` |
|     2 | Git tag and GitHub Release | `v2026.08.03-cli-1.0.97-release-matrix-sync-release` | `CREATED_AND_VERIFIED`   |

### Upgrade Notes

1. Install `@mango/cli@1.0.97` from `npm-group`; do not use `1.0.96` as the version source for a newly generated or upgraded business project.
2. Align backend dependencies to Mango Maven `1.0.32` and frontend dependencies to the exact matrix in CLI `1.0.97`'s packaged `release-versions.json`.
3. Keep `@mango/pmo@1.3.9`. Existing databases upgrade in place; no database rebuild, PMO migration or business source change is required by this patch.

### Verification

- Release-impact validation must identify `@mango/cli` when `release-versions.json` changes and reject an unchanged CLI version.
- CLI tests, release-version checks, template projection checks and the Maven `1.0.32` generated-backend gate must pass.
- After publication, `@mango/cli@1.0.97` must resolve from both `npm-hosted` and `npm-group` with matching integrity and shasum.
- A clean consume-registry project must install the published CLI, verify its packaged matrix, generate a project locked to Maven `1.0.32` / PMO `1.3.9` / the current frontend tuple, and pass the applicable static consumer checks.
- `npm-hosted` and `npm-group` returned matching integrity `sha512-9+drk7/oyZUJGaApr7EvcZxclqu2SGvZzWqs1C7+F2Yeb6LgH5SVvbjgWgwQ1u99+sA5Ne4MAswNm3Z66n+OzA==`, shasum `c274fb35d8989271add262f085f1b4bf6581d5d6` and publication time `2026-08-03T08:45:24.851Z`.
- A clean `npm-group` consumer installed `@mango/cli@1.0.97`, verified the packaged Maven `1.0.32` / CLI `1.0.97` / Admin `1.0.62` / Common `1.0.25` / PMO `1.3.9` tuple, and generated a full project with the same backend and frontend locks.

## v2026.08.03-common-1.0.25-dialog-accessibility-release - 2026-08-03

Status: `PUBLISHED_AND_VERIFIED`. This npm-only patch release was published from protected `main` commit `66d825024e588353b387ef164cb1b485d086e449` and tree `727400929eed138842c72e4dcc0c6e2dab0d7be7`. The exact-source bundle SHA-256 is `81e5a90901c3d848334dc2514ff5dec8574a3a29c223e72e27aa110ea8465ff3`; all 22 npm coordinates, both private registries, the Git tag, [GitHub Release](https://github.com/HardyDou/mango/releases/tag/v2026.08.03-common-1.0.25-dialog-accessibility-release) and a clean runtime consumer are verified. The completed release manifest has SHA-256 `7cb0df4e075e1c953e36489e317b4491b41e0cc2b9cecc0e65e36d09b829995f`. Maven `1.0.32`, `@mango/pmo@1.3.9` and `@mango/cli@1.0.96` remain unchanged and were not republished.

### Fixed

- Give `MangoDialog` an accessible name automatically: a non-empty `title` prop becomes the dialog `aria-label`, while a title supplied only through `#title` is associated through `aria-labelledby`.
- Keep custom visual titles, fallback titles and caller-provided Element Plus attributes compatible while allowing role-based queries such as `getByRole('dialog', { name: '批量识别企业资质' })` to identify the dialog.
- Republish the complete fixed-version frontend dependency closure so downstream packages cannot mix `@mango/common@1.0.25` with stale exact workspace dependencies.

### Versions

| Component                                 |           Previous |              Release | Compatibility                                                                                                      |
| ----------------------------------------- | -----------------: | -------------------: | ------------------------------------------------------------------------------------------------------------------ |
| `@mango/common`                           |           `1.0.24` |             `1.0.25` | Patch-compatible accessibility correction; public component props, emits, slots and exposed methods are unchanged. |
| Fixed-version frontend dependency closure |    previous matrix | exact versions below | Patch republish updates only package versions and exact internal dependency pins.                                  |
| Mango Maven backend                       |           `1.0.32` |            unchanged | No Java, Maven or database artifact is published in this npm-only batch.                                           |
| `@mango/pmo` / `@mango/cli`               | `1.3.9` / `1.0.96` |            unchanged | No PMO, CLI, starter-generation behavior or packaged governance baseline is published.                             |

### Published Packages

| Order | Target                                                                                                                                           | Version                                                                        | Status                   |
| ----: | ------------------------------------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------ | ------------------------ |
|     1 | `@mango/common`, `@mango/grid-layout`, `@mango/grid-widgets`, `@mango/rbac`, `@mango/auth`, `@mango/system`, `@mango/admin-pages`, `@mango/file` | `1.0.25`, `1.0.16`, `1.0.22`, `1.0.23`, `1.0.25`, `1.0.31`, `1.0.32`, `1.0.33` | `PUBLISHED_AND_VERIFIED` |
|     2 | `@mango/calendar`, `@mango/cms`, `@mango/home`, `@mango/job`, `@mango/link`, `@mango/notice`, `@mango/numgen`, `@mango/payment`                  | `1.0.33`, `1.0.22`, `1.0.14`, `1.0.25`, `1.0.19`, `1.0.37`, `1.0.33`, `1.0.25` | `PUBLISHED_AND_VERIFIED` |
|     3 | `@mango/site-shell`, `@mango/template`, `@mango/workflow`, `@mango/workflow-business-example`                                                    | `1.0.12`, `1.0.33`, `1.0.39`, `1.0.38`                                         | `PUBLISHED_AND_VERIFIED` |
|     4 | `@mango/admin-shell`, `@mango/admin`                                                                                                             | `1.0.57`, `1.0.62`                                                             | `PUBLISHED_AND_VERIFIED` |
|     5 | Git tag and GitHub Release                                                                                                                       | `v2026.08.03-common-1.0.25-dialog-accessibility-release`                       | `CREATED_AND_VERIFIED`   |

### Upgrade Notes

1. Aggregate consumers upgrade to `@mango/admin@1.0.62`; direct consumers update every installed affected package to the exact versions in `Published Packages` instead of mixing older fixed internal dependency pins.
2. Consumers that use `MangoDialog` do not need to add accessibility attributes for the normal `title` or `#title` cases. An explicit caller-provided accessible-name attribute remains available for specialized integrations.
3. No backend, database, PMO or CLI migration is required. Keep Mango Maven `1.0.32`, `@mango/pmo@1.3.9` and `@mango/cli@1.0.96`.

### Verification

- PR #708 merged the Issue #707 implementation and PR #709 locked the exact release matrix; all required checks passed before publication.
- Release-impact validation identified the exact 22-package npm dependency closure and checked all fixed workspace dependency versions, starter templates and the unchanged CLI release lock. The complete `mango-ui` build, package exports, 29 local-tarball consumer build and typecheck, and all 295 `@mango/common` tests passed.
- Every coordinate resolves from both `npm-hosted` and `npm-group` with the same version, integrity, shasum and publish timestamp:

| Package                                   | Integrity                                                                                         | Shasum                                     | Publish/consume timestamp  |
| ----------------------------------------- | ------------------------------------------------------------------------------------------------- | ------------------------------------------ | -------------------------- |
| `@mango/common@1.0.25`                    | `sha512-zkUSbetHg3KtAwjmlBU/If5TwSOPQ71eKcmuXbXpwoBRKcCXJGFkcdmkup4ogUWItWnussacKlenFMUVIgmuDg==` | `2c4d410ef4e0011c1d263583445c23023ba81dc1` | `2026-08-03T06:48:02.479Z` |
| `@mango/grid-layout@1.0.16`               | `sha512-O2dKr6Hpw0Qsd87j9OWKCOMYv6yFVt2jdZh/+mXvkwzKAPjHdCXPMJlz1E74LRKqpx8QxTiRBV6Rs5FagBnQGA==` | `48199904a9d24cf355a5e3ab4ef6f1468885135c` | `2026-08-03T06:48:06.937Z` |
| `@mango/grid-widgets@1.0.22`              | `sha512-taqGFVulIk2wypY2y5IJCrf6G4FLU0O7ZrA+A8StKJegDaUeZ2BiVnrovZmQesk3EaM6ZdKgXNkEW7lwrWl9lQ==` | `d032c43fe76539a0e466d73db8eedcc5b7b682bf` | `2026-08-03T06:48:11.440Z` |
| `@mango/rbac@1.0.23`                      | `sha512-mUISlNh5LevxhI/dK1bBku7b087EJOBcyJJRT+4K+evtq8HPRhQxkep9negxpwJbADnw/59rhMsJZ44du7jQ6A==` | `0c1800553cd8cfaaa8b92df039b1c05e66a2ec62` | `2026-08-03T06:48:20.643Z` |
| `@mango/auth@1.0.25`                      | `sha512-Y8eZAePfp5zLHFIICYXT3Cobx8cWBQKEdre92FurdkffHbUsto40VGf92TDDo7AKlDTjSyalS0V/9L+dYDIGJg==` | `6e848752da741d25b07d8406012c9cfd7d9b9fe2` | `2026-08-03T06:48:29.166Z` |
| `@mango/system@1.0.31`                    | `sha512-1ejak0MzYNE+0dNvdmVQBYjbqFe1AGxzUQKKvH68mbezTk/KxL9YCArY0vQnpmNxq0F8Yj1qMM+UTyCv73l5TQ==` | `afdde689f62447f34bf4c2116d4602d196be25a5` | `2026-08-03T06:48:33.991Z` |
| `@mango/admin-pages@1.0.32`               | `sha512-QIsTvBcqhBgFunEgbA74ffv8nHN/6FLCWptje636tKxDXP3sz9xjjBpMv+gJBxMGOOnlsoQ6RoLQF3zkM0t64g==` | `26adf9c9a00a5aab194ab479a7f65e9fe8e00dd7` | `2026-08-03T06:48:39.507Z` |
| `@mango/file@1.0.33`                      | `sha512-cebr67+lOoCpXGLDzq7dxjBxMpiWRd5kFg42I948vRGXa/kWNR37XEVQ8fTXC7l9Q24zty7AHp6j0h+z7JJlfQ==` | `f48d713ffbfcf0fdca5a2f783920d68cb38da908` | `2026-08-03T06:48:43.538Z` |
| `@mango/calendar@1.0.33`                  | `sha512-Y6rNFdLppCEa43GK8yzWIc4jE/iJ35TdY79JXNhhK0QG0CNmyMZ3JVY1EEi9tjUjHflSsQvIbF7JDzmD95Gthg==` | `bf032ebf3e17ff4b8d3bf93976bb5d47de0e2e46` | `2026-08-03T06:48:47.866Z` |
| `@mango/cms@1.0.22`                       | `sha512-c9xC+7RRl4vgUeg2ISJGFd9ja4AhrqzsVPKRqRNzBl4gb39wsEe4xppavsPE3N9X6HUM3VK7x8TXxIPvO3kAqg==` | `0ca8377ce6194945d1987d3cfaed33f78e897f17` | `2026-08-03T06:48:51.702Z` |
| `@mango/home@1.0.14`                      | `sha512-B2o+BLvdTjTnltZBzQJ3z3TDKrS6OAbu382KBMDypZqcOH0/gIWhK4iY2FWJejuhiUfi/GCxK0dKjRzY249MRw==` | `841c1c8c34db0000f2706f6af078c5fdd3a75918` | `2026-08-03T06:48:58.394Z` |
| `@mango/job@1.0.25`                       | `sha512-4vjZ6lHVOcz+/SQUfHaUuyNaHnUhXs/DPlN9neq/6cY/NzFPBUKGGM9UqWFPgoIl7YA/Tar5YRphSDk77ET3eA==` | `278920b8e6cd74994b7bc548eb5cc4e77c3a25ee` | `2026-08-03T06:49:02.287Z` |
| `@mango/link@1.0.19`                      | `sha512-k8UvlUYCxN/EpwbXo9OzifWFzCOcc+RNT0keWl1uUrBgypeISuoEPwG+LFYJr3oPSRiGpxLRwXGJ46PWSoA1Rw==` | `5ffb6aebbac48c58a10ce2950bb8ee92ef86db13` | `2026-08-03T06:49:06.952Z` |
| `@mango/notice@1.0.37`                    | `sha512-3LImBxB2xgND/On8m5IB1ySFn+OmZrC/+08KmW9sqyEJsp6C5D90ooMxZJQ/QQpG8wc+It9PwnXiGUcE+noMFA==` | `ec94517abdb8ae24a9c4b7881546bf99b45a17ce` | `2026-08-03T06:49:11.688Z` |
| `@mango/numgen@1.0.33`                    | `sha512-omodA8KlRSdPqDMtKtjK3yw6w9O512XEkmHxwG6ewFF36aDN0LPSirmjuYXbY2QYiU2Zy5pXy8npGDMNvi92AA==` | `e2dd2bd40b8f2e8c10c9b10821807359fd7b5791` | `2026-08-03T06:49:15.897Z` |
| `@mango/payment@1.0.25`                   | `sha512-F5pcEqRad0AUtEqUlhqe1t+6babM7AMUgZnNldMAjeuvgYEqY5zUDQYuC5vzx5F6REUo3MxHfsn2ya4f3jVdfw==` | `92f86e57eda829fb5dc562cc52524f2b152a8292` | `2026-08-03T06:49:20.681Z` |
| `@mango/site-shell@1.0.12`                | `sha512-5wcg/8x3KteAvvJ3fQYvyop3YSkejIHj7LNDfBt704WmlRkYoxxFfr77VqIbIvsiqEZupXJnH4ia4Mhg2qrpFg==` | `a7436bdb11555da12774945b5667894b6cc13e5a` | `2026-08-03T06:49:25.521Z` |
| `@mango/template@1.0.33`                  | `sha512-j/9ce/jnhunOG+tPHalkBe0ikiRn6aAP+E9Kf0e5STetPl/vN8d7LeEM3YpcqXrspzA2RiFeyAPH3jGduHdkKw==` | `5babcc706aec98869a18b91fcb52dc0f8448bd21` | `2026-08-03T06:49:35.637Z` |
| `@mango/workflow@1.0.39`                  | `sha512-RPw4LuQSnmFcWYt3MqFDGlTJ2ibnUofYK8X0dhpJmwT/lTMcj7iBPD4frgDjgMOkMZ5I0+xqMRcKcYXAk/lRIA==` | `3825b453f20f60e8814fbce838a9e06864276dff` | `2026-08-03T06:49:40.561Z` |
| `@mango/workflow-business-example@1.0.38` | `sha512-J2ztjqJ+4nZHc8uUqj16jWVYqJKyGAL5CdjYgk8PetijeU4QxnVdYyuttBkqtvLPyb4/F38thOW9yPfzki8ALQ==` | `cd07ba8dd1d118330e2508f2f69317b97f7b48bf` | `2026-08-03T06:49:45.662Z` |
| `@mango/admin-shell@1.0.57`               | `sha512-2nFZeTcbW6w/xtXZxudue/GUy51accSnvWWpWgHQ4mjj4SNSbKIyRS5S12IdXvj3Y8xR0fglc0C6xwVwjjyoVg==` | `ac288c5326592ddafc8aa8cfbd03a812db5ce8bd` | `2026-08-03T06:49:54.853Z` |
| `@mango/admin@1.0.62`                     | `sha512-qfXRdCaiMaUmpJ7O+8tFU2fhK6U1DCOz1xtxf61Yw7Als3FhVw5i2qbel3OUVumeIEeNm6mi+Bo8m4OYA5cxbQ==` | `d269afdad90504912394043e6b3dcd851dccf4e2` | `2026-08-03T06:51:19.714Z` |

- A clean project installed `@mango/common@1.0.25` and `@mango/admin@1.0.62` only from `npm-group`, imported the public API and `style.css`, registered Element Plus, verified runtime `role="dialog"` with `aria-label="批量识别企业资质"`, then passed TypeScript and a Vite production build.
- The first four post-publication attempts exposed defects in the temporary verifier itself: Node 22's read-only global `navigator`, missing Element Plus registration, a missing DOM constructor and an incompatible Vue `h()` type fixture. The semantic verifier was corrected to SHA-256 `0feb62a55598bb630773750f4e885c9e3adaa9269b8058e87c97e389978db9f4`; recovery retained all attempts in the same manifest and did not republish any immutable npm coordinate, tag or GitHub Release.

## v2026.08.03-maven-1.0.32-bootstrap-resource-fixes-release - 2026-08-03

Status: `PUBLISHED_AND_VERIFIED`. This Maven-only patch release was published from protected `main` commit `3aa36ccb526469aaeb76bdf0b1b9c3adef430488` and tree `8d380430c7c5384de5536d71d48849f1a963cb81`. The exact-source bundle SHA-256 is `a6c9d3e89f7bfe6125f8c93a328fbb7f1c6d84e86f3f995542de3aa4cda1b42b`; all 188 Maven coordinates, the publish and consume registries, the Git tag, GitHub Release, Latest docs, versioned docs snapshot and a clean Maven consumer are verified. The completed release manifest has SHA-256 `1e2b1bdc1efbb6317feb5701ec1a01e1739c852396e66ee5fa525680fce1d7f8`; CLI, PMO and frontend npm coordinates remain unchanged.

### Fixed

- Prevent a business starter that injects public `mango-workflow-api` contracts such as `WorkflowTaskRuntimeApi`, `WorkflowProcessApi` or `WorkflowBusinessApplyApi` from creating Workflow controllers, runtime services and Flowable during Bootstrap context refresh.
- Preserve the lifecycle boundary: Bootstrap dependency injection uses deferred public API proxies, the Resource step can still create Workflow handlers and Flowable after migration, and Runtime continues to use the original controllers directly.
- Keep `mango.workflow.enabled=false` unchanged and avoid the rejected workarounds of restoring `forceSync()`, pre-creating `ACT_GE_PROPERTY`, enabling Flowable automatic schema creation or injecting dummy services.
- Correct all 22 non-null CMS demo `DATETIME` values from the non-ISO `2026-07-14 09:53:24` form to `2026-07-14T09:53:24`, so the CMS Resource Handler can deserialize demo content during empty-database Bootstrap without changing the shared date-time contract.

### Versions

| Component                                                    |                        Previous |   Release | Compatibility                                                                                                                      |
| ------------------------------------------------------------ | ------------------------------: | --------: | ---------------------------------------------------------------------------------------------------------------------------------- |
| Mango Maven non-app backend and `io.mango:mango-docs-bundle` |                        `1.0.31` |  `1.0.32` | Patch-compatible public Java and HTTP contracts; changes only Bootstrap-time local API resolution.                                 |
| `@mango/cli`                                                 |                        `1.0.96` | unchanged | Existing projects explicitly set `mango.version` to `1.0.32`; generated defaults remain unchanged in this urgent Maven-only batch. |
| `@mango/pmo`                                                 |                         `1.3.9` | unchanged | No PMO source or packaged baseline changes.                                                                                        |
| Frontend npm packages                                        | current `1.0.31` release matrix | unchanged | No frontend source, route, page key or package lock changes.                                                                       |

### Published Packages

| Order | Target                                                           | Version                                                     | Status                   |
| ----: | ---------------------------------------------------------------- | ----------------------------------------------------------- | ------------------------ |
|     1 | Complete non-app `io.mango` Maven Reactor                        | `1.0.32`                                                    | `PUBLISHED_AND_VERIFIED` |
|     2 | `io.mango:mango-docs-bundle`                                     | `1.0.32`                                                    | `PUBLISHED_AND_VERIFIED` |
|     3 | Git tag, GitHub Release, Latest docs and versioned docs snapshot | `v2026.08.03-maven-1.0.32-bootstrap-resource-fixes-release` | `CREATED_AND_VERIFIED`   |

### Upgrade Notes

1. Upgrade all Mango backend dependencies together by setting the shared `mango.version` or imported `mango-bom` to `1.0.32`; do not mix individual `1.0.31` Workflow jars with the new starter.
2. Keep business modules on the public `mango-workflow-api` boundary. No business source adaptation, `forceSync()` compatibility, Flowable switch or manual database DDL is required.
3. Run the normal empty-database `bootstrap apply` before `runtime`. A Bootstrap context may inject public Workflow APIs, but it must not query `ACT_GE_PROPERTY` before Workflow migration.
4. CLI `1.0.96`, PMO `1.3.9` and the existing frontend package matrix remain compatible and are not republished in this Maven-only patch.

### Verification

- Workflow starter L1 unit tests pass: 22 tests, 0 failures, 0 errors and 0 skipped.
- CMS starter L1 unit tests pass: 16 tests, 0 failures, 0 errors and 0 skipped; the resource contract test now parses every non-null CMS demo `DATETIME` with `LocalDateTime.parse` instead of accepting the invalid space-separated format.
- The regression test proves that a Bootstrap business consumer can inject `WorkflowTaskRuntimeApi` without creating `WorkflowTaskController`; the first API invocation resolves the original controller, while Runtime and disabled-Workflow modes do not register the Bootstrap proxy.
- Backend test-double audit and deterministic test-quality checks pass with no block or warning.
- Module README and source-fact audits pass. A local complete non-app Reactor install of `1.0.32-local-SNAPSHOT` completed 186/186 modules, and the installed Workflow starter contains the new isolation auto-configuration.
- Per explicit user direction, no additional Mango-side local database, service-start, API, UI or browser test is part of the implementation gate; the business project may independently consume the local snapshot for empty-database verification, while protected-branch required checks and immutable release repository verification remain mandatory.
- Formal release verification passed for all 188 coordinates in both `maven-releases` and `maven-public`; SHA-1 values match for 334 primary artifacts and POM files. A clean isolated Maven repository resolved the BOM plus the Workflow and CMS starters transitively, then verified the Bootstrap isolation class and all 22 ISO CMS demo timestamps.
- The initial Maven adapter completed remote publication but exceeded the release runner's captured-output buffer. Both registries already contained 188/188 coordinates, so recovery used the same manifest's `verify-existing` adapter and did not republish any immutable artifact.

## v2026.08.02-maven-1.0.31-pmo-1.3.9-cli-1.0.96-platform-identity-bootstrap-release - 2026-08-02

Status: `PUBLISHED_AND_VERIFIED`. This indivisible mixed release was published from protected `main` commit `50ad66fc14234b696b88edcd12f31f0715544b5d` and tree `2001eb07e3a84ed7d0bfabb51939837cc1eb8d4c`. The exact-source bundle SHA-256 is `f90d8e07767e172ba915da8a291a53912d684918d971bf1c5ec472897395df56`; Maven/npm publish and consume registries, the Git tag, GitHub Release, Latest docs, versioned docs snapshot and a clean generated business consumer are verified. The completed read-only release manifest has SHA-256 `0f0bc0339a2e5f622bc075a1b549fc42e83aca631f69fa3a404172139fda9db6` and records all 17 release states as passed.

### Added

- Add configurable third-party identity providers, provider authorization/binding, and complete personal settings for avatar, real name, phone, email, password and theme.
- Add typed Resource declarations with Bootstrap-required and runtime-eventual reconciliation, stable Bootstrap receipts, generation fencing and explicit runtime ownership for generated and existing business applications.
- Add personal-settings entries for the message center, receive preferences and login logs while preserving registered page keys and authorization boundaries.

### Changed

- Split Bootstrap, Workflow/Flowable, Job and Notice initialization from runtime workers so migration, reconciliation and runtime activation have one deterministic lifecycle order.
- Package PMO `1.3.9` with terminal Gitea PR edit handling, typed full-page baseline exceptions and the synchronized business baseline; CLI `1.0.96` locks and installs that exact PMO version.
- Advance the complete generated-project matrix to Maven `1.0.31`, PMO `1.3.9`, CLI `1.0.96` and the exact frontend package versions below.

### Fixed

- Recover deduplicated file uploads by content hash without returning a deleted logical file record, including concurrent save and upload-session paths.
- Prevent database-dependent Flowable metadata, Resource handlers and runtime workers from starting before the Bootstrap-owned migration and reconciliation phases complete.
- Make CLI generation, module formatting, backend-gate dependency installation, BSQL validation and executable Boot JAR checks independent of workspace links and incidental local registry state.
- Keep repository and CI source-mode backend installs in one Maven reactor with both `:mango-bom` and the selected backend module. Maven `-am` does not automatically add an imported BOM, so the repository manifest checker now rejects an incomplete selector before startup.
- Make Resource declaration identity deterministic across non-Web Bootstrap and Web Runtime processes by isolating canonical fingerprint serialization from host Jackson customizations, including `Long`-as-string HTTP serializers.
- Keep delegated PMD, Checkstyle and SpotBugs Maven invocations on the outer build's resolved local repository, settings, profiles and CI-friendly version so isolated or custom-registry business builds do not fall back to a different repository context.
- Keep generated Gitea PMO checks valid when a merged or closed PR body is edited, without manufacturing an invalid base/head diff.

### Versions

| Component                                                    |              Previous |                                                                                                                                                                     Release | Compatibility                                                                                                                                                   |
| ------------------------------------------------------------ | --------------------: | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------: | --------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Mango Maven non-app backend and `io.mango:mango-docs-bundle` |              `1.0.30` |                                                                                                                                                                    `1.0.31` | Patch release; all `io.mango` dependencies must move together through `mango-parent` or `mango-bom`.                                                            |
| `@mango/pmo`                                                 |               `1.3.8` |                                                                                                                                                                     `1.3.9` | Current rules, contracts, tools, Agents, Skills and generated business baseline are one package; unchanged pinned `1.3.8` lifecycle documents remain supported. |
| `@mango/cli`                                                 |              `1.0.95` |                                                                                                                                                                    `1.0.96` | Depends exactly on PMO `1.3.9` and generates Maven/frontend locks from this batch.                                                                              |
| Direct frontend changes                                      |       previous matrix | `@mango/common@1.0.24`, `@mango/auth@1.0.24`, `@mango/admin-pages@1.0.31`, `@mango/admin-shell@1.0.56`, `@mango/cms@1.0.21`, `@mango/notice@1.0.36`, `@mango/system@1.0.30` | Public package contracts remain patch-compatible; identity/profile and personal-settings behavior is added through existing extension points.                   |
| Aggregate frontend                                           | `@mango/admin@1.0.60` |                                                                                                                                                       `@mango/admin@1.0.61` | Exact dependency closure for the frontend packages in this batch.                                                                                               |
| Dependency-propagated frontend packages                      |       previous matrix |                                                                                                                                                        exact versions below | Patch republish prevents fixed workspace dependencies from mixing old and new package tuples.                                                                   |

### Published Packages

| Order | Target                                                                                                                                                                                                                         | Version                                                                                                                | Status                   |
| ----: | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ---------------------------------------------------------------------------------------------------------------------- | ------------------------ |
|     1 | Complete non-app `io.mango` Maven Reactor and `io.mango:mango-docs-bundle`                                                                                                                                                     | `1.0.31`                                                                                                               | `PUBLISHED_AND_VERIFIED` |
|     2 | `@mango/pmo`                                                                                                                                                                                                                   | `1.3.9`                                                                                                                | `PUBLISHED_AND_VERIFIED` |
|     3 | `@mango/common`, `@mango/grid-layout`, `@mango/grid-widgets`, `@mango/rbac`, `@mango/auth`, `@mango/system`, `@mango/admin-pages`, `@mango/file`                                                                               | `1.0.24`, `1.0.15`, `1.0.21`, `1.0.22`, `1.0.24`, `1.0.30`, `1.0.31`, `1.0.32`                                         | `PUBLISHED_AND_VERIFIED` |
|     4 | `@mango/calendar`, `@mango/cms`, `@mango/home`, `@mango/job`, `@mango/link`, `@mango/notice`, `@mango/numgen`, `@mango/payment`, `@mango/site-shell`, `@mango/template`, `@mango/workflow`, `@mango/workflow-business-example` | `1.0.32`, `1.0.21`, `1.0.13`, `1.0.24`, `1.0.18`, `1.0.36`, `1.0.32`, `1.0.24`, `1.0.11`, `1.0.32`, `1.0.38`, `1.0.37` | `PUBLISHED_AND_VERIFIED` |
|     5 | `@mango/admin-shell`, `@mango/admin`                                                                                                                                                                                           | `1.0.56`, `1.0.61`                                                                                                     | `PUBLISHED_AND_VERIFIED` |
|     6 | `@mango/cli`                                                                                                                                                                                                                   | `1.0.96`                                                                                                               | `PUBLISHED_AND_VERIFIED` |
|     7 | Git tag, GitHub Release, Latest docs and versioned docs snapshot                                                                                                                                                               | `v2026.08.02-maven-1.0.31-pmo-1.3.9-cli-1.0.96-platform-identity-bootstrap-release`                                    | `CREATED_AND_VERIFIED`   |

Unchanged npm coordinates are `@mango/api-schema@1.0.3`, `@mango/app-runtime@1.0.6`, `@mango/http-client@1.0.0`, `@mango/link-openapi@1.0.4` and `@mango/link-page@1.0.7`; they are not republished.

### Upgrade Notes

1. Treat this release as one tuple. Do not combine Maven `1.0.30` or any other `1.0.3x` backend with CLI `1.0.96`, PMO `1.3.9` or only part of the frontend matrix.
2. Parent consumers set the shared `mango.version` to `1.0.31`; projects with another parent import `io.mango:mango-bom:1.0.31` and omit versions from BOM-managed Mango dependencies. Existing databases upgrade in place and must not be rebuilt.
3. Upgrade the frontend to the exact versions in `Published Packages`. Aggregate consumers use `@mango/admin@1.0.61`; direct consumers update every installed affected package rather than relying on transitive version mixing.
4. Install `@mango/pmo@1.3.9` before `@mango/cli@1.0.96`. Then run `mango pmo upgrade --project-dir . --to 1.3.9 --sync-shell`, review the PMO/workflow diff, and run `mango pmo check --project-dir . --locked`.
5. Re-run `mango workspace init`, then use the project-local CLI for `mango dev doctor` and the normal startup flow. Mango source-repository or derived CI manifests that install a selected backend with Maven `-pl ... -am` must include both `:mango-bom` and the backend module. Preserve `.mango`, the Bootstrap audit tables and application logs before upgrading an existing `1.0.30`/`1.0.3x` project.
6. Modules with an old monolithic `resource-manifest.json` migrate to typed `META-INF/mango/resources/*-common-*.json|yml|yaml` declarations. Keep formal built-in resources `BOOTSTRAP_REQUIRED`; use `RUNTIME_EVENTUAL` only for explicitly non-blocking reconciliation. Resource fingerprints in `1.0.31` are stable across Bootstrap/Runtime Jackson profiles; an older `BOOTSTRAP_FINGERPRINT_MISMATCH` is recovered by upgrading the complete tuple and planning a new generation, not by deleting the database or editing Bootstrap audit tables.
7. Projects with custom identity providers, login pages, personal settings, Notice routes or Shell composition must re-check provider secrets, callback URLs, permissions, tenant boundaries, page registration and package style imports after the tuple upgrade.

### Verification

- `pnpm -C mango-ui release:impact --base=4a959d2ac3906f1cfa14359eb3abf2cd652733b1 --head=HEAD` passes and identifies the exact 24-package npm publication closure.
- `node mango-pmo/tools/workspace-layout-check.mjs --root .` passes in the isolated release worktree.
- PRs #696 through #700 passed all required checks; final protected `main` Frontend Quality run `30769520118`, including the real-backend browser P0 job, and Pages run `30769520109` passed before publication.
- All 188 Maven coordinates resolve from publish and consume registries with matching checksums; `mango-bom:1.0.31` has SHA-1 `a7f81e02970485c6a9ee5d0f69942ff09dde1fc9` and `mango-docs-bundle:1.0.31` has SHA-1 `88b35c275647d28b9a435987c795d292e72eed9c`.
- All 24 npm coordinates resolve from publish and consume registries with matching versions, integrity and shasum. Publication timestamps span `2026-08-02T22:31:25.874Z` through `2026-08-02T22:34:51.163Z`.
- A clean consume-registry-only project installed `@mango/cli@1.0.96`, generated the Maven `1.0.31`/PMO `1.3.9` full monolith preset, passed locked PMO validation, frontend install/typecheck/production build and backend Maven `verify` with an isolated local repository.
- The final read-only manifest is `.runtime/releases-1.0.31-final-verify-3/1.0.31/manifest.json`; its durable release summary is `mango-docs/evidence/governance/release-v2026.08.02-maven-1.0.31-pmo-1.3.9-cli-1.0.96-platform-identity-bootstrap-release.json`.

## v2026.08.01-maven-1.0.30-cli-1.0.95-flyway-startup-order-release - 2026-08-01

Status: `PUBLISHED_AND_VERIFIED`. This mixed patch release was published from source commit `4a959d2ac3906f1cfa14359eb3abf2cd652733b1` and tree `adecfa0f1befd2aafb2a517e3e33285573a0bbb9`; the exact-source bundle SHA-256 is `29f2407b9927958c8ef37a264d0dcad83ca4aa45afde507f1dc7618dfb071783`. The complete non-app `io.mango` Maven Reactor, matching `io.mango:mango-docs-bundle:1.0.30`, and `@mango/cli@1.0.95` resolve from both publish and consume registries. The tag and GitHub Release are `CREATED_AND_VERIFIED` and remain attached to the release source commit. The completed exact-source read-only manifest has SHA-256 `bb156cb7e52867885af4985acbbb2e444e3238710b13191abf9c95a0a3499b9f` and records all 17 release states as passed. `@mango/pmo` remains `1.3.8`; frontend runtime packages are unchanged and were not republished. The durable release summary is `mango-docs/evidence/governance/release-v2026.08.01-maven-1.0.30-cli-1.0.95-flyway-startup-order-release.json`.

### Fixed

- Restore module EXPAND migration before database-dependent Workflow/Flowable metadata initialization for legacy business applications that call `SpringApplication.run` without configuring `mango.bootstrap.mode`.
- Exclude the Bootstrap lifecycle-owned schema from Persistence module discovery so compatibility startup does not claim or migrate Bootstrap control tables.
- Preserve the explicit lifecycle boundary: `bootstrap` performs migration and `runtime` does not execute Flyway.

### Versions

| Component                                                    |               Previous |   Release | Compatibility                                                                                                                                     |
| ------------------------------------------------------------ | ---------------------: | --------: | ------------------------------------------------------------------------------------------------------------------------------------------------- |
| Mango Maven non-app backend and `io.mango:mango-docs-bundle` |               `1.0.29` |  `1.0.30` | Patch fix for direct-start database initialization ordering; public Java/HTTP contracts and explicit Bootstrap lifecycle semantics are unchanged. |
| `@mango/cli`                                                 |               `1.0.94` |  `1.0.95` | Locks generated and upgraded backends to Maven `1.0.30`; continues to depend exactly on `@mango/pmo@1.3.8`.                                       |
| `@mango/pmo`                                                 |                `1.3.8` | unchanged | No PMO source changed; the package is not republished.                                                                                            |
| Frontend runtime packages                                    | current release matrix | unchanged | No frontend package source or lock changed; packages are not republished.                                                                         |

### Published Packages

| Order | Target                                       | Version                                                            | Status                   |
| ----: | -------------------------------------------- | ------------------------------------------------------------------ | ------------------------ |
|     1 | Maven non-app Reactor including `io.mango:*` | `1.0.30`                                                           | `PUBLISHED_AND_VERIFIED` |
|     2 | `io.mango:mango-docs-bundle`                 | `1.0.30`                                                           | `PUBLISHED_AND_VERIFIED` |
|     3 | `@mango/cli`                                 | `1.0.95`                                                           | `PUBLISHED_AND_VERIFIED` |
|     4 | Git tag and GitHub Release                   | `v2026.08.01-maven-1.0.30-cli-1.0.95-flyway-startup-order-release` | `CREATED_AND_VERIFIED`   |

### Upgrade Notes

1. Use the published Maven `1.0.30` non-app Reactor, `io.mango:mango-docs-bundle:1.0.30`, and `@mango/cli@1.0.95` as one verified compatibility batch.
2. Existing business projects inheriting `mango-parent` update their shared `mango.version` to `1.0.30`; projects with another parent import `io.mango:mango-bom:1.0.30` and omit versions from BOM-managed Mango dependencies.
3. Install `@mango/cli@1.0.95` for newly generated or upgraded projects. Keep `@mango/pmo@1.3.8` and the current frontend runtime package matrix.
4. Existing databases upgrade in place. Do not rebuild or manually pre-create Flowable tables. Direct-start applications leave `mango.bootstrap.mode` unset; applications using the governed lifecycle continue to run `bootstrap apply` before `runtime`.

### Verification

- PR #675 passed all required checks and merged as `f3088aeb046d7936d5170cb3737828084c24831b` before release preparation.
- Persistence starter targeted tests and module `verify` cover compatible direct startup, explicit bootstrap/runtime modes, module discovery and reserved Bootstrap schema exclusion.
- A real MySQL empty-database Workflow consumer created the module and Flowable schema in the governed order before ProcessEngine creation.
- PR #676 prepared and locked Maven `1.0.30` and CLI `1.0.95`; PR #678 published the matching versioned documentation snapshot. Their required checks passed before the corresponding release step.
- All 188 Maven `1.0.30` coordinates resolve from the publish and consume repositories. Each main artifact has the same SHA-1 on both sides; the complete checksum matrix SHA-256 is `10932fa711a2519a6bf2d00b405f743553ad8b9b1455a2fd0d7da1eb43e75c5d`.
- `@mango/cli@1.0.95` resolves from both npm registries with integrity `sha512-kPf9yAYzVSVvRdiMqVq8NoZYuHPBxvBSnXDUXkA7tgh/V4vZAiAyV0JOe2yEvSy6EieAaCIsg/GP4trj41Qdsg==`; it was published at `2026-08-01T11:51:44.438Z`.
- A clean consumer installed CLI `1.0.95` from the consume registry without an explicit `--mango-version`, generated Maven `1.0.30` with PMO `1.3.8` and 23 matrix-aligned `@mango/*` dependencies, passed `mango pmo check --locked`, frontend typecheck, and production build. An isolated Maven local repository also consumed `io.mango:mango-bom:1.0.30` from the consume registry.
- Latest documentation and the tag-addressed snapshot at `https://hardydou.github.io/mango/versions/v2026.08.01-maven-1.0.30-cli-1.0.95-flyway-startup-order-release/` both return HTTP 200.
- The completed exact-source read-only manifest records all 17 release states as passed. Earlier failed manifests are preserved as audit evidence: the first captures Maven publication output-buffer exhaustion followed by verify-existing recovery and an over-strict optional CLI package assertion; the second captures the correct source guard after `main` advanced during the release. No passed immutable artifact was republished.

## v2026.08.01-pmo-1.3.8-cli-1.0.94-document-version-compat-release - 2026-08-01

Status: `PUBLISHED_AND_VERIFIED`. This npm-only release was published from merge commit `cbe184378344b3502058259c40a87fd41949b9c4` and tree `dc2fe69f27cb27b64d3164e0b1b069cf1f375ff6`. Both `@mango/pmo@1.3.8` and `@mango/cli@1.0.94` resolve from the configured publish and consume registries with matching integrity. The tag and GitHub Release are `CREATED_AND_VERIFIED` and point to that commit. The completed manifest has SHA-256 `d6276af0bfe1f73abd78abbc37db67f9658901062894f7aab8c97c0a04cf2db9` and records all applicable states as passed; Maven and the versioned Maven documentation snapshot were correctly not applicable. The durable release summary is `mango-docs/evidence/governance/release-v2026.08.01-pmo-1.3.8-cli-1.0.94-document-version-compat-release.json`.

### Fixed

- Preserve unchanged lifecycle documents created under PMO `1.3.6` or `1.3.7` when their current contracts remain schema-compatible, without allowing new documents to select an obsolete version.
- Make `mango pmo upgrade` create a path, SHA-256 and version baseline for eligible historical documents, so the documented upgrade path resolves the collection gate failure.

### Changed

- Require new or modified management list pages to use `MangoListPage`, `MangoSearchPanel`, `MangoListPanel` and `Pagination`; require independent detail and form pages to use their current Mango page shells, and standard dialogs to use `MangoDialog`.
- Add the incremental `check-frontend-page-baseline.mjs` checker to the PMO bundle and generated business-project baseline.
- Add the frontend page-baseline job to generated GitHub and Gitea `pmo-doc-check` workflows and include its result in the stable required-check aggregate.

### Versions

| Component    | Previous |  Release | Compatibility                                                                                                         |
| ------------ | -------: | -------: | --------------------------------------------------------------------------------------------------------------------- |
| `@mango/pmo` |  `1.3.7` |  `1.3.8` | Keeps schema revision `1`; contracts explicitly accept locked `1.3.6` and `1.3.7` historical documents.               |
| `@mango/cli` | `1.0.93` | `1.0.94` | Depends exactly on `@mango/pmo@1.3.8` and runs the controlled historical-document baseline step during `pmo upgrade`. |

### Published Packages

| Order | Target                     | Version                                                            | Status                   |
| ----: | -------------------------- | ------------------------------------------------------------------ | ------------------------ |
|     1 | `@mango/pmo`               | `1.3.8`                                                            | `PUBLISHED_AND_VERIFIED` |
|     2 | `@mango/cli`               | `1.0.94`                                                           | `PUBLISHED_AND_VERIFIED` |
|     3 | Git tag and GitHub Release | `v2026.08.01-pmo-1.3.8-cli-1.0.94-document-version-compat-release` | `CREATED_AND_VERIFIED`   |

### PMO Required Checks

- `check-frontend-page-baseline.mjs`
  - Migration: Before upgrading, inspect changed `views/**/*.vue` files and migrate management lists to the Mango list-page components, independent detail/form pages to their page shells, and standard dialogs to `MangoDialog`.
  - Exception: For a non-management table or a native component dependency that cannot use the standard shell, add a reviewable typed comment such as `<!-- mango-page-baseline-exception list: embedded comparison table is not a management list -->`; supported kinds are `list`, `detail`, `form` and `dialog`.
  - Verify: `node business-pmo/mango-baseline/tools/check-frontend-page-baseline.mjs --base <base-sha> --head <head-sha> --frontend-root <frontend-root>`.

### Upgrade Notes

1. Publish and install `@mango/pmo@1.3.8` before `@mango/cli@1.0.94`.
2. Before syncing the new PMO baseline, inspect open and planned frontend changes for the page patterns above; migrate affected pages or record a typed, reviewable exception reason.
3. In each existing business repository, run `mango pmo upgrade --project-dir . --to 1.3.8 --sync-shell`, review the planned or written `.mango-pmo-legacy-documents.json`, then run `mango pmo check --project-dir . --locked`.
4. Run the frontend page-baseline checker against the intended PR base/head before relying on the generated `pmo-doc-check` required check.
5. The generated historical-document baseline is accepted only for unchanged documents whose version is explicitly supported by the current contract. New or migrated lifecycle documents must use `1.3.8`.

### Verification

- `node --test mango-pmo/tests/document-contract/document-contract.test.mjs`
- `node --test mango-pmo/tests/frontend-page-baseline.test.mjs`
- `node mango-ui/packages/mango-pmo/scripts/build-package.mjs && node mango-ui/packages/mango-pmo/scripts/check-package.mjs`
- `node mango-ui/packages/mango-cli/scripts/check-cli.mjs`
- `node mango-business-starter/scripts/sync-pmo-baseline.mjs --check`

## v2026.08.01-maven-1.0.29-pmo-1.3.7-cli-1.0.93-platform-bootstrap-file-release - 2026-08-01

Status: `PUBLISHED_AND_VERIFIED`. This mixed release was published from source commit `840bd4de116de53d89de208146aef8de5d0cd2c9` and tree `8093ccc6d31ac10bc52cfb02cf570a0968619d4b`. The exact-source bundle SHA-256 is `d9e11790fcf1b66c771bc01f100d731660a7bd37c46b7bf9146da8b2d82ce11c`. All 188 Maven coordinates at `1.0.29` and all 24 npm packages below resolve from the configured publish and consume registries. The tag and GitHub Release are `CREATED_AND_VERIFIED` and point to the reviewed source commit; the versioned documentation snapshot is published at the same tag path. The completed read-only manifest at `.runtime/releases-final-verify/1.0.29/manifest.json` has SHA-256 `37c54aad85dc8ac2708892b7ade2e3c72ccbeb67a7a67e53fe82f41a0394f27a` and records all 17 release states as passed. The original and recovery manifests are preserved with SHA-256 values `c71d762d71b4bba6218b954525d791e608085b9b85fb3e63e389e42e0a9ee829`, `e863fd840cb7f7220fd0afec4f6e2df191f92b55f6c6ce652b541ed77136a774` and `c475dfe44e013d8fc768e3fd816dac5c42ac6e4fb5c5721c7c7f69c960cc7cde`; they retain the malformed initial tag adapter, Maven output-buffer/docs-bundle recovery, and the post-publication verifier that incorrectly required optional `home` and `site-shell` packages as direct full-preset dependencies. No passed immutable artifact was republished during recovery.

### Added

- Add structured Notice presentation across message details and realtime popups: the title is the user-facing message type, the body keeps only message type, content and time as `label: value`, and the footer keeps `关闭` plus one context-aware primary action.
- Add safe rich-text rendering for Notice content with an allowlist sanitizer, and remove scripts, event attributes, inline styles and unsafe link protocols before `v-html` or programmatic `innerHTML` rendering.
- Add exact unread Notice category statistics and paging filters for approval, system and business messages; the top bell keeps individual messages through 10 unread items and switches to non-empty category groups above 10.
- Add the public `MangoDialogExpose.bringToFront()` contract and automatic pointer-based dialog promotion across the header, content and footer.
- Add the optional `FilePreviewPanel.fitContainer` mode and make image preview use the embedded Element Plus viewer directly inside the preview stage.
- Add the Bootstrap lifecycle that separates initialization from Runtime with generation fencing, apply/finalize/abort phases, Flyway expand/finalize handling, Resource reconciliation and build-time cold baseline artifacts.
- Add File ZIP package size control with automatic proportional allocation or per-entry manual targets, preserving a single archive and returning achieved-size details when a target cannot be reached.

### Fixed

- Route Notice primary actions through the registered Shell target, preserve safe fallback navigation, and derive Workflow read-only targets from `customConfig.viewPath` when available.
- Keep Workflow completion, rejection and ended notifications navigable when a custom view path is missing or invalid by falling back to the corresponding generic task or application page.
- Keep managed File asset content and storage locations stable across bootstrap reentry, and fail closed when packaged resource content changes unexpectedly.

### Changed

- Advance the generated-project compatibility locks to Maven `1.0.29`, PMO `1.3.7`, CLI `1.0.93` and the exact frontend package matrix below.
- Isolate mutable Maven project outputs between worktrees by assigning each Mango workspace a stable revision qualifier while continuing to share immutable third-party dependencies.
- Tighten PMO engineering rules for rewrite semantics, current-rule precedence, Lombok boundaries and valid test ownership, and ship the synchronized business baseline in `@mango/pmo@1.3.7`.

### Versions

| Component                                   |                Previous |              Release | Compatibility                                                                                                                   |
| ------------------------------------------- | ----------------------: | -------------------: | ------------------------------------------------------------------------------------------------------------------------------- |
| Mango Maven non-app backend and docs bundle |                `1.0.28` |             `1.0.29` | Patch release adding Bootstrap lifecycle, cold baseline and File package controls; Parent and BOM consumers upgrade as one set. |
| `@mango/common`                             |                `1.0.22` |             `1.0.23` | Adds a typed dialog instance method; existing props and default behavior remain compatible.                                     |
| `@mango/file`                               |                `1.0.30` |             `1.0.31` | Adds opt-in container filling; embedded image viewing becomes the default preview interaction.                                  |
| `@mango/notice`                             |                `1.0.34` |             `1.0.35` | Adds structured/sanitized presentation, category grouping and unified navigation.                                               |
| `@mango/admin-shell`                        |                `1.0.54` |             `1.0.55` | Handles Notice category and primary-action navigation without changing menu contracts.                                          |
| `@mango/workflow`                           |                `1.0.36` |             `1.0.37` | Aligns the frontend dependency matrix with Workflow/Notice target metadata from Maven `1.0.29`.                                 |
| `@mango/pmo`                                |                 `1.3.6` |              `1.3.7` | Packages the current engineering rules, scope checks and synchronized generated-project baseline.                               |
| `@mango/cli`                                |                `1.0.92` |             `1.0.93` | Locks this batch and isolates each workspace's mutable Maven project revision.                                                  |
| Other affected frontend packages            | previous release matrix | exact versions below | Patch republish keeps fixed inter-package dependencies aligned.                                                                 |

### Published Packages

| Order | Target                                                                                                                                                                                                                                                                                                       | Version                                                                                                                                                        | Status                   |
| ----: | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------ |
|     1 | Maven non-app Reactor including `io.mango:*` and `io.mango:mango-docs-bundle`                                                                                                                                                                                                                                | `1.0.29`                                                                                                                                                       | `PUBLISHED_AND_VERIFIED` |
|     2 | `@mango/pmo`                                                                                                                                                                                                                                                                                                 | `1.3.7`                                                                                                                                                        | `PUBLISHED_AND_VERIFIED` |
|     3 | `@mango/common`, `@mango/file`, `@mango/notice`, `@mango/workflow`                                                                                                                                                                                                                                           | `1.0.23`, `1.0.31`, `1.0.35`, `1.0.37`                                                                                                                         | `PUBLISHED_AND_VERIFIED` |
|     4 | `@mango/admin-pages`, `@mango/auth`, `@mango/calendar`, `@mango/cms`, `@mango/grid-layout`, `@mango/grid-widgets`, `@mango/home`, `@mango/job`, `@mango/link`, `@mango/numgen`, `@mango/payment`, `@mango/rbac`, `@mango/site-shell`, `@mango/system`, `@mango/template`, `@mango/workflow-business-example` | `1.0.30`, `1.0.23`, `1.0.31`, `1.0.20`, `1.0.14`, `1.0.20`, `1.0.12`, `1.0.23`, `1.0.17`, `1.0.31`, `1.0.23`, `1.0.21`, `1.0.10`, `1.0.29`, `1.0.31`, `1.0.36` | `PUBLISHED_AND_VERIFIED` |
|     5 | `@mango/admin-shell`, `@mango/admin`                                                                                                                                                                                                                                                                         | `1.0.55`, `1.0.60`                                                                                                                                             | `PUBLISHED_AND_VERIFIED` |
|     6 | `@mango/cli`                                                                                                                                                                                                                                                                                                 | `1.0.93`                                                                                                                                                       | `PUBLISHED_AND_VERIFIED` |
|     7 | Git tag and GitHub Release                                                                                                                                                                                                                                                                                   | `v2026.08.01-maven-1.0.29-pmo-1.3.7-cli-1.0.93-platform-bootstrap-file-release`                                                                                | `CREATED_AND_VERIFIED`   |

### Upgrade Notes

1. Upgrade all Mango backend dependencies together. Parent consumers set `mango.version` to `1.0.29`; projects with another parent import `io.mango:mango-bom:1.0.29` and omit versions from BOM-managed Mango dependencies.
2. Upgrade the frontend packages to the exact versions in this release. Aggregate consumers use `@mango/admin@1.0.60`; direct consumers align their imported packages explicitly.
3. Publish and upgrade `@mango/pmo@1.3.7` before installing `@mango/cli@1.0.93`, then run `mango pmo upgrade --project-dir . --to 1.3.7 --sync-shell` and verify the locked baseline.
4. Existing databases upgrade in place. New installations and controlled upgrades use the Bootstrap plan/apply/finalize lifecycle; review module order, cold baseline availability, Resource modes and finalize/abort procedures before enabling it in an existing deployment.
5. File package size targets are best-effort results rather than implicit errors. Callers that adopt `packageFilesWithSizeControl` must inspect `packageTargetAchieved`, actual archive bytes and per-entry results; existing `packageFiles` callers are unchanged.
6. Notice categories are derived from existing business-type groups and require no schema migration. Verify the intended `bizGroup`, registered target route and Workflow `customConfig.viewPath` for business notifications.
7. `FilePreviewPanel.fitContainer` is opt-in, but image preview now opens as an embedded viewer by default; verify any custom viewer CSS after upgrading Element Plus. Existing `MangoDialog` callers are unchanged unless they use the new `bringToFront()` instance method.
8. Run `mango workspace init` in every existing worktree before the next local Maven install or backend start. The CLI preserves third-party cache reuse but assigns each workspace a distinct project revision; generated backends that still use fixed project versions must be upgraded to the CI-friendly `${revision}` template first.

### Verification

- Release preparation PR #665 passed `frontend-pr-quality`, `pmo-doc-check` and `pr-contract-check` on the exact source tree before publication.
- The complete 216-module Maven Reactor, Architecture Verification, static analysis with zero new issues, `pnpm -C mango-ui check:full`, package exports, release-note checks and registry doctor passed before publication.
- The completed read-only manifest verifies all 188 Maven coordinates and all 24 npm coordinates from both publish and consume repositories, plus the CLI release lock, tag and GitHub Release.
- A clean consumer installed `@mango/cli@1.0.93` from the consume registry, generated the Maven `1.0.29` / PMO `1.3.7` / frontend compatibility matrix, passed `mango pmo check --locked`, installed frontend dependencies from Nexus, and passed typecheck and production build.
- Documentation snapshot PR #666 passed all required checks; GitHub Pages deployed the tag-addressed snapshot and both Latest and versioned URLs return HTTP 200.
- The canonical final verification manifest at `.runtime/releases-final-verify/1.0.29/manifest.json` records all 17 release states as passed with no pending or failed required state.

## v2026.07.29-maven-1.0.28-cli-1.0.92-dialog-workflow-job-release - 2026-07-29

Status: `PUBLISHED_AND_VERIFIED`. This mixed release was published from source commit `7bfa481a4f769b2b348ed1786656d02961933708` and tree `e91b789edb66e3b246d85edf49419292db32ea16`. The exact-source bundle SHA-256 is `96f18067dfa63f84b254955d986a96c3859a2ef4a21f1beca2cd0ab127e0d562`. Maven `1.0.28`, all 23 npm packages and CLI `1.0.92` resolve from the configured publish and consume registries; `@mango/pmo` remains `1.3.6` and was not republished. The tag and GitHub Release are `CREATED_AND_VERIFIED` and point to the same source commit. The completed read-only recovery manifest at `.runtime/release-audit/1.0.28/read-only-v1/1.0.28/manifest.json` has SHA-256 `a426a00afb53f903cab7d70a7b2d88b20c0f3dd45b48b311c555878c2f62b035` and records all 17 release states as passed. The original publication manifest at `.runtime/releases/1.0.28/manifest.json` is preserved with SHA-256 `77db4972477244806987a239631b83f2ff635727aa26b20708d427f03a4616e5`; its only failure was a post-publication verifier that incorrectly required optional `home` and `site-shell` packages as direct full-preset dependencies, and no immutable artifact was republished during recovery.

### Added

- Add optional drag, eight-direction resize, maximize/restore, viewport constraints and resize-time boundary convergence to the public `MangoDialog` component while preserving its default behavior.

### Fixed

- Return the deployed runtime Workflow designer snapshot from process and task detail APIs so historical instances render the version that actually ran without requiring definition-management permission.
- Reduce native Job worker heartbeat log noise without changing registration, dispatch or execution behavior.

### Changed

- Advance the generated-project compatibility locks to Maven `1.0.28`, CLI `1.0.92` and the exact frontend package matrix below; `@mango/pmo` remains `1.3.6` and is not republished.

### Versions

| Component                                   |                Previous |              Release | Compatibility                                                                |
| ------------------------------------------- | ----------------------: | -------------------: | ---------------------------------------------------------------------------- |
| Mango Maven non-app backend and docs bundle |                `1.0.27` |             `1.0.28` | Patch release; Parent and BOM consumers upgrade as one set.                  |
| `@mango/common`                             |                `1.0.21` |             `1.0.22` | Adds opt-in window interactions; existing dialog defaults remain compatible. |
| `@mango/workflow`                           |                `1.0.35` |             `1.0.36` | Uses the runtime designer snapshot returned by Maven `1.0.28`.               |
| `@mango/cli`                                |                `1.0.91` |             `1.0.92` | Locks Maven `1.0.28` and all affected frontend packages in this batch.       |
| `@mango/pmo`                                |                 `1.3.6` |            unchanged | No PMO source changed; the package is not republished.                       |
| Other affected frontend packages            | previous release matrix | exact versions below | Patch republish keeps fixed inter-package dependencies aligned.              |

### Published Packages

| Order | Target                                                                                                                                                                                                                                                                                                                                       | Version                                                                                                                                                                           |
| ----: | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
|     1 | Maven non-app Reactor including `io.mango:*` and `io.mango:mango-docs-bundle`                                                                                                                                                                                                                                                                | `1.0.28`                                                                                                                                                                          |
|     2 | `@mango/common`, `@mango/workflow`                                                                                                                                                                                                                                                                                                           | `1.0.22`, `1.0.36`                                                                                                                                                                |
|     3 | `@mango/admin-pages`, `@mango/auth`, `@mango/calendar`, `@mango/cms`, `@mango/file`, `@mango/grid-layout`, `@mango/grid-widgets`, `@mango/home`, `@mango/job`, `@mango/link`, `@mango/notice`, `@mango/numgen`, `@mango/payment`, `@mango/rbac`, `@mango/site-shell`, `@mango/system`, `@mango/template`, `@mango/workflow-business-example` | `1.0.29`, `1.0.22`, `1.0.30`, `1.0.19`, `1.0.30`, `1.0.13`, `1.0.19`, `1.0.11`, `1.0.22`, `1.0.16`, `1.0.34`, `1.0.30`, `1.0.22`, `1.0.20`, `1.0.9`, `1.0.28`, `1.0.30`, `1.0.35` |
|     4 | `@mango/admin-shell`, `@mango/admin`                                                                                                                                                                                                                                                                                                         | `1.0.54`, `1.0.59`                                                                                                                                                                |
|     5 | `@mango/cli`                                                                                                                                                                                                                                                                                                                                 | `1.0.92`                                                                                                                                                                          |
|     6 | Git tag and GitHub Release                                                                                                                                                                                                                                                                                                                   | `v2026.07.29-maven-1.0.28-cli-1.0.92-dialog-workflow-job-release`                                                                                                                 |

### Upgrade Notes

1. Upgrade all Mango backend dependencies together. Parent consumers set `mango.version` to `1.0.28`; projects with another parent import `io.mango:mango-bom:1.0.28` and omit versions from BOM-managed Mango dependencies.
2. Upgrade the frontend packages to the exact versions in this release. Aggregate consumers use `@mango/admin@1.0.59`; direct consumers align their imported packages explicitly.
3. Install `@mango/cli@1.0.92`. Keep `@mango/pmo@1.3.6`; no PMO baseline migration is required.
4. Existing databases upgrade in place. Verify a historical Workflow instance renders its deployed diagram, and enable `MangoDialog` window interactions only where the host wants draggable, resizable or maximizable dialogs.

### Verification

- `pnpm -C mango-ui release:impact --base=v2026.07.26-maven-1.0.27-pmo-1.3.6-cli-1.0.91-file-notice-release --head=HEAD`
- `node mango-ui/packages/mango-cli/scripts/check-release-versions.mjs`
- `MANGO_BACKEND_GATE_VERSION=1.0.28 node mango-ui/packages/mango-cli/scripts/check-generated-backend-gate.mjs`
- `pnpm -C mango-ui admin:styles:check && pnpm -C mango-ui admin:module-styles:check`
- The MangoDialog component suite, Workflow API/integration suites, Job quality gate, full Maven Reactor and affected frontend builds passed before publication.
- Release preparation PR #653 passed all required checks on the exact source tree; live `main` branch protection matched the checked-in `single-owner` policy before immutable publication.
- The Maven non-app Reactor and docs bundle passed publish- and consume-repository HTTP verification. All 23 npm packages passed hosted and group registry tarball verification; `@mango/cli@1.0.92` was published at `2026-07-29T03:19:00.483Z` with integrity `sha512-gHRSAq7AL0aOjMoWWOlM545UhuSqjSNjk/0WZXj4htW1Pts/ThPYUPDXg7tMRTZuJHQsglwzxxEWJ1KQbt07FA==`.
- A clean consumer installed `@mango/cli@1.0.92` from the consume registry, generated a full monolith project, verified Maven `1.0.28`, PMO `1.3.6`, the complete frontend release lock and generated direct dependencies, passed locked PMO checks, installed dependencies, typechecked and completed a production build.
- The completed read-only recovery manifest verified all 17 states, including both registry sides, tag, GitHub Release, Latest docs and the versioned documentation snapshot without republishing immutable artifacts.

## v2026.07.26-maven-1.0.27-pmo-1.3.6-cli-1.0.91-file-notice-release - 2026-07-26

Status: `PUBLISHED_AND_VERIFIED`. This mixed release was published from source commit `34835c1a8091950689f766f4e8c4f4d786bca7e0` and tree `2457334c8e093261c68479882cdeab051bf25c23`. The exact-source bundle SHA-256 is `9c9d9876fd2343642f93713a8323bdbaae9395ff6a043aa5b2fc396b1982bbf5`. Maven `1.0.27`, PMO `1.3.6`, the affected frontend matrix and CLI `1.0.91` resolve from the configured publish and consume registries. The tag and GitHub Release are `CREATED_AND_VERIFIED` and point to the same source commit. The completed release manifest at `.runtime/releases/1.0.27/manifest.json` has SHA-256 `9c230734ce553e163537846bf36b1eb17f629e3293f9af36cdf6963702bd6b11` and records all 17 release states as passed.

### Added

- Add File HTTP multipart upload support with the corresponding backend and reusable frontend integration paths.
- Add Notice multi-mailbox delivery configuration, route selection, managed credentials and real attachment delivery through the configured mailbox.
- Add `Require.nonNull` as the canonical null-validation API so business validation remains consistent while SpotBugs receives an explicit non-null return value.

### Fixed

- Resolve Issues 641 and 642 by keeping mailbox selection, encrypted client authorization credentials, attachment resolution and delivery records aligned across Notice configuration and dispatch.
- Eliminate the `NP_NULL_PARAM_DEREF` false-positive pattern without disabling SpotBugs or replacing required `Require` validation with tool-driven control flow.

### Changed

- Document the `Require.nonNull` convention in PMO and project templates, and advance the generated-project compatibility locks to Maven `1.0.27`, PMO `1.3.6`, CLI `1.0.91` and the exact frontend package matrix below.

### Versions

| Component                                   |                Previous |        Release | Compatibility                                                                  |
| ------------------------------------------- | ----------------------: | -------------: | ------------------------------------------------------------------------------ |
| Mango Maven non-app backend and docs bundle |                `1.0.26` |       `1.0.27` | Patch release; Parent and BOM consumers upgrade as one set.                    |
| `@mango/pmo`                                |                 `1.3.5` |        `1.3.6` | Adds the current `Require`/SpotBugs governance and generated-project baseline. |
| `@mango/cli`                                |                `1.0.90` |       `1.0.91` | Locks Maven, PMO and all affected frontend packages in this batch.             |
| Frontend runtime packages                   | previous release matrix | versions below | Patch updates; public package identities and entry points remain compatible.   |

### Published Packages

| Order | Target                                                                                                                                                                                                                                           | Version                                                                                                                          | Release status           |
| ----: | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | -------------------------------------------------------------------------------------------------------------------------------- | ------------------------ |
|     1 | Maven non-app Reactor including `io.mango:*` and `io.mango:mango-docs-bundle`                                                                                                                                                                    | `1.0.27`                                                                                                                         | `PUBLISHED_AND_VERIFIED` |
|     2 | `@mango/pmo`                                                                                                                                                                                                                                     | `1.3.6`                                                                                                                          | `PUBLISHED_AND_VERIFIED` |
|     3 | `@mango/admin-pages`, `@mango/file`, `@mango/system`, `@mango/notice`, `@mango/calendar`, `@mango/cms`, `@mango/job`, `@mango/link`, `@mango/numgen`, `@mango/payment`, `@mango/template`, `@mango/workflow`, `@mango/workflow-business-example` | `1.0.28`, `1.0.29`, `1.0.27`, `1.0.33`, `1.0.29`, `1.0.18`, `1.0.21`, `1.0.15`, `1.0.29`, `1.0.21`, `1.0.29`, `1.0.35`, `1.0.34` | `PUBLISHED_AND_VERIFIED` |
|     4 | `@mango/admin-shell`, `@mango/admin`                                                                                                                                                                                                             | `1.0.53`, `1.0.58`                                                                                                               | `PUBLISHED_AND_VERIFIED` |
|     5 | `@mango/cli`                                                                                                                                                                                                                                     | `1.0.91`                                                                                                                         | `PUBLISHED_AND_VERIFIED` |
|     6 | Git tag and GitHub Release                                                                                                                                                                                                                       | `v2026.07.26-maven-1.0.27-pmo-1.3.6-cli-1.0.91-file-notice-release`                                                              | `CREATED_AND_VERIFIED`   |

### Upgrade Notes

1. Upgrade all Mango backend dependencies together. Parent consumers set `mango.version` to `1.0.27`; projects with another parent import `io.mango:mango-bom:1.0.27` and omit versions from BOM-managed Mango dependencies.
2. Upgrade the frontend packages to the exact versions in this release. Aggregate consumers use `@mango/admin@1.0.58`; direct consumers align their imported packages explicitly.
3. Install `@mango/cli@1.0.91`, then run `mango pmo upgrade --project-dir . --to 1.3.6 --sync-shell` and `mango pmo check --project-dir . --locked`.
4. Existing databases upgrade in place. Configure each Notice mailbox with its own client authorization credential, verify route selection, and send a real attachment through the intended mailbox before production use.

### Verification

- `pnpm -C mango-ui release:impact --base=v2026.07.23-maven-1.0.26-pmo-1.3.5-cli-1.0.90-platform-runtime-release --head=HEAD`
- `pnpm -C mango-ui --filter @mango/pmo build && pnpm -C mango-ui --filter @mango/pmo check`
- `node mango-business-starter/scripts/sync-pmo-baseline.mjs --check`
- `node mango-ui/packages/mango-cli/scripts/check-release-versions.mjs`
- `MANGO_BACKEND_GATE_VERSION=1.0.27 node mango-ui/packages/mango-cli/scripts/check-generated-backend-gate.mjs`
- `pnpm -C mango-ui admin:styles:check && pnpm -C mango-ui admin:module-styles:check`
- The File and Notice feature suites, full Maven Reactor quality gates, clean package consumers and the real attachment-mail path passed before closeout.
- Release preparation PR #646 passed all required checks on the exact source tree before immutable publication.
- The completed release state machine records Nexus publish/consume back-checks, clean published consumers, tag, GitHub Release and documentation evidence; an independent `release verify` run also passed all 17 states.

## v2026.07.23-maven-1.0.26-pmo-1.3.5-cli-1.0.90-platform-runtime-release - 2026-07-23

Status: `PUBLISHED_AND_VERIFIED`. This mixed release was published from source commit `e269b726a34440170555010c72e80f0c0c66e524` and tree `54225448d36961a15a473eee2d7f619ed51b9425`. The exact-source bundle SHA-256 is `e811a68934c41ea9594aef0c97ed7ae1d9c36d14e3d162d9731b97ef1f577af5`. Maven `1.0.26`, PMO `1.3.5`, the frontend runtime matrix and CLI `1.0.90` resolve from the configured publish and consume registries. The tag and GitHub Release point to the same source commit. The completed read-only recovery manifest at `.runtime/release-audit/1.0.26/read-only-v3/1.0.26/manifest.json` has SHA-256 `4bbdbc835ffd54264449d116cbd1d4b94de495697f1e331dcfc04d31307d6600` and records all 17 release states as passed; the original publication manifest is preserved with its post-publication harness failure and was not used to republish immutable artifacts.

### Added

- Add fail-closed module runtime diagnostics and controlled onboarding for legacy modules, with explicit architecture-debt and service-registration checks.
- Add managed rich-text asset upload, cleanup and rendering support across reusable frontend packages and the platform runtime.

### Fixed

- Initialize Workflow definition administrator data scope so clean databases expose the definition list to authorized administrators.
- Harden startup resource synchronization and preserve dependency-only Reactor jars required by published Maven consumers.
- Route Notice message cards to the canonical destination, display member nicknames consistently, and handle asynchronous web lifecycle failures without leaking framework warnings into business handling.
- Expose workspace database status in the CLI and move AI notifications to the realtime delivery API.

### Changed

- Rename platform capability management surfaces consistently without changing route identities or permission semantics.
- Require the frontend PR quality check and build affected frontend packages before consumer type checking.
- Advance the generated-project compatibility locks to Maven `1.0.26`, PMO `1.3.5`, CLI `1.0.90` and the exact frontend package matrix below.

### Versions

| Component                                   |                Previous |        Release | Compatibility                                                                |
| ------------------------------------------- | ----------------------: | -------------: | ---------------------------------------------------------------------------- |
| Mango Maven non-app backend and docs bundle |                `1.0.25` |       `1.0.26` | Patch release; Parent and BOM consumers upgrade as one set.                  |
| `@mango/pmo`                                |                 `1.3.4` |        `1.3.5` | Adds the current governance, onboarding and release baseline.                |
| `@mango/cli`                                |                `1.0.89` |       `1.0.90` | Locks Maven, PMO and all frontend packages in this batch.                    |
| Frontend runtime packages                   | previous release matrix | versions below | Patch updates; public package identities and entry points remain compatible. |

### Published Packages

| Order | Target                                                                                                                                                                                                                                                                                                                                                                           | Version                                                                                                                                                                                               | Release status           |
| ----: | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------ |
|     1 | Maven non-app Reactor including `io.mango:*` and `io.mango:mango-docs-bundle`                                                                                                                                                                                                                                                                                                    | `1.0.26`                                                                                                                                                                                              | `PUBLISHED_AND_VERIFIED` |
|     2 | `@mango/pmo`                                                                                                                                                                                                                                                                                                                                                                     | `1.3.5`                                                                                                                                                                                               | `PUBLISHED_AND_VERIFIED` |
|     3 | `@mango/admin-pages`, `@mango/auth`, `@mango/calendar`, `@mango/cms`, `@mango/common`, `@mango/file`, `@mango/grid-layout`, `@mango/grid-widgets`, `@mango/home`, `@mango/job`, `@mango/link`, `@mango/notice`, `@mango/numgen`, `@mango/payment`, `@mango/rbac`, `@mango/site-shell`, `@mango/system`, `@mango/template`, `@mango/workflow`, `@mango/workflow-business-example` | `1.0.27`, `1.0.21`, `1.0.28`, `1.0.17`, `1.0.21`, `1.0.28`, `1.0.12`, `1.0.18`, `1.0.10`, `1.0.20`, `1.0.14`, `1.0.32`, `1.0.28`, `1.0.20`, `1.0.19`, `1.0.8`, `1.0.26`, `1.0.28`, `1.0.34`, `1.0.33` | `PUBLISHED_AND_VERIFIED` |
|     4 | `@mango/admin-shell`, `@mango/admin`                                                                                                                                                                                                                                                                                                                                             | `1.0.52`, `1.0.57`                                                                                                                                                                                    | `PUBLISHED_AND_VERIFIED` |
|     5 | `@mango/cli`                                                                                                                                                                                                                                                                                                                                                                     | `1.0.90`                                                                                                                                                                                              | `PUBLISHED_AND_VERIFIED` |
|     6 | Git tag and GitHub Release                                                                                                                                                                                                                                                                                                                                                       | `v2026.07.23-maven-1.0.26-pmo-1.3.5-cli-1.0.90-platform-runtime-release`                                                                                                                              | `CREATED_AND_VERIFIED`   |

### Upgrade Notes

1. Upgrade all Mango backend dependencies together. Parent consumers set `mango.version` to `1.0.26`; projects with another parent import `io.mango:mango-bom:1.0.26` and omit versions from BOM-managed Mango dependencies.
2. Upgrade the frontend packages to the exact versions in this release. Aggregate consumers use `@mango/admin@1.0.57`; direct consumers align their imported packages explicitly.
3. Install `@mango/cli@1.0.90`, then run `mango pmo upgrade --project-dir . --to 1.3.5 --sync-shell` and `mango pmo check --project-dir . --locked`.
4. Existing databases upgrade in place. After startup resource reconciliation, verify Workflow definition visibility, renamed platform management labels, message-card navigation and managed rich-text assets with the intended tenant and administrator account.

### Verification

- `pnpm -C mango-ui release:impact --base=v2026.07.21-maven-1.0.25-cli-1.0.89-branding-workflow-bom-release --head=HEAD`
- `pnpm -C mango-ui --filter @mango/pmo build && pnpm -C mango-ui --filter @mango/pmo check`
- `node mango-business-starter/scripts/sync-pmo-baseline.mjs --check`
- `node mango-ui/packages/mango-cli/scripts/check-release-versions.mjs`
- `MANGO_BACKEND_GATE_VERSION=1.0.26 node mango-ui/packages/mango-cli/scripts/check-generated-backend-gate.mjs`
- `pnpm -C mango-ui admin:styles:check && pnpm -C mango-ui admin:module-styles:check`
- The release preparation PR must pass all required checks on the exact source tree before immutable publication.
- The release state machine will record Nexus publish/consume back-checks, clean published consumers, tag, GitHub Release, documentation and closeout evidence.

## v2026.07.21-maven-1.0.25-cli-1.0.89-branding-workflow-bom-release - 2026-07-21

Status: `PUBLISHED_AND_VERIFIED`. This mixed release was published from source commit `d77f5c1961edce33c8bf049105494b5f92fe6b9c` and tree `311affe083f05e9121bfc67209dbfbdeb37e79d1`. Maven `1.0.25`, the frontend patch matrix and `@mango/cli@1.0.89` resolve from their configured publish and consume registries; `@mango/pmo` remains `1.3.4` and was not republished. The immutable tag and GitHub Release point to the same source commit; the versioned documentation snapshot is included in this closeout and Pages verification remains recorded by the canonical release manifest.

### Added

- Add the independently importable `io.mango:mango-bom`, covering all published non-app Mango JARs and the verified third-party dependency versions used by the Reactor.

### Changed

- Make `mango-parent` import only the same-version `mango-bom` for dependency management while retaining Java and Maven plugin defaults in the parent.
- Extend Admin branding with separate expanded and collapsed logo assets and keep the runtime branding state consistent across the navigation shell.
- Advance the CLI compatibility lock to Maven `1.0.25` and the exact frontend patch matrix in this batch; CLI commands and PMO `1.3.4` remain compatible.

### Fixed

- Send Workflow completion notices to the original applicant, expand shared candidate recipients consistently, and preserve tenant, application and realm context through local and remote Notice delivery.
- Keep assigned parallel and multi-instance Workflow tasks mapped to their actual runtime assignees and skip notice dispatch when no valid recipient exists.

### Versions

| Component                                   |             Previous |              Release | Compatibility                                                                                                    |
| ------------------------------------------- | -------------------: | -------------------: | ---------------------------------------------------------------------------------------------------------------- |
| Mango Maven non-app backend and docs bundle |             `1.0.24` |             `1.0.25` | Adds the BOM consumption option; Parent consumers keep the same inheritance model and update one shared version. |
| `@mango/admin`                              |             `1.0.53` |             `1.0.55` | Branding aggregate update; existing public entry points remain compatible.                                       |
| `@mango/admin-shell`                        |             `1.0.48` |             `1.0.50` | Adds expanded/collapsed branding asset support without changing route contracts.                                 |
| `@mango/admin-pages`                        |             `1.0.25` |             `1.0.26` | Exact dependency-matrix alignment.                                                                               |
| `@mango/auth`                               |             `1.0.19` |             `1.0.20` | Aligns login branding behavior and exact dependencies.                                                           |
| `@mango/notice`                             |             `1.0.29` |             `1.0.30` | Aligns the Workflow/Notice patch matrix; public Notice APIs remain compatible.                                   |
| `@mango/system`                             |             `1.0.24` |             `1.0.25` | Adds collapsed-logo branding fields while preserving existing branding settings.                                 |
| `@mango/workflow`                           |             `1.0.32` |             `1.0.33` | Workflow recipient and context fixes; routes and approval APIs remain compatible.                                |
| Other republished frontend packages         | prior `1.0.x` matrix | exact versions below | Patch republish keeps exact inter-package dependency locks consistent.                                           |
| `@mango/cli`                                |             `1.0.88` |             `1.0.89` | Locks Maven `1.0.25` and this frontend matrix; command behavior remains compatible.                              |
| `@mango/pmo`                                |              `1.3.4` |            unchanged | Not republished.                                                                                                 |

### Published Packages

| Order | Target                                | Version                                                             | Release status           |
| ----: | ------------------------------------- | ------------------------------------------------------------------- | ------------------------ |
|     1 | Maven non-app backend and docs bundle | `io.mango:*:1.0.25`                                                 | `PUBLISHED_AND_VERIFIED` |
|     2 | npm Admin Pages                       | `@mango/admin-pages@1.0.26`                                         | `PUBLISHED_AND_VERIFIED` |
|     3 | npm Auth                              | `@mango/auth@1.0.20`                                                | `PUBLISHED_AND_VERIFIED` |
|     4 | npm Calendar                          | `@mango/calendar@1.0.27`                                            | `PUBLISHED_AND_VERIFIED` |
|     5 | npm CMS                               | `@mango/cms@1.0.16`                                                 | `PUBLISHED_AND_VERIFIED` |
|     6 | npm File                              | `@mango/file@1.0.27`                                                | `PUBLISHED_AND_VERIFIED` |
|     7 | npm Job                               | `@mango/job@1.0.19`                                                 | `PUBLISHED_AND_VERIFIED` |
|     8 | npm Link                              | `@mango/link@1.0.13`                                                | `PUBLISHED_AND_VERIFIED` |
|     9 | npm Notice                            | `@mango/notice@1.0.30`                                              | `PUBLISHED_AND_VERIFIED` |
|    10 | npm Numgen                            | `@mango/numgen@1.0.27`                                              | `PUBLISHED_AND_VERIFIED` |
|    11 | npm Payment                           | `@mango/payment@1.0.19`                                             | `PUBLISHED_AND_VERIFIED` |
|    12 | npm System                            | `@mango/system@1.0.25`                                              | `PUBLISHED_AND_VERIFIED` |
|    13 | npm Template                          | `@mango/template@1.0.27`                                            | `PUBLISHED_AND_VERIFIED` |
|    14 | npm Workflow                          | `@mango/workflow@1.0.33`                                            | `PUBLISHED_AND_VERIFIED` |
|    15 | npm Workflow Business Example         | `@mango/workflow-business-example@1.0.32`                           | `PUBLISHED_AND_VERIFIED` |
|    16 | npm Admin Shell                       | `@mango/admin-shell@1.0.50`                                         | `PUBLISHED_AND_VERIFIED` |
|    17 | npm Admin aggregate                   | `@mango/admin@1.0.55`                                               | `PUBLISHED_AND_VERIFIED` |
|    18 | npm CLI                               | `@mango/cli@1.0.89`                                                 | `PUBLISHED_AND_VERIFIED` |
|    19 | GitHub Release                        | `v2026.07.21-maven-1.0.25-cli-1.0.89-branding-workflow-bom-release` | `CREATED_AND_VERIFIED`   |

### Upgrade Notes

1. Upgrade all backend Mango dependencies to `1.0.25` together. Projects inheriting `mango-parent` update their shared `mango.version`; projects retaining another parent import `io.mango:mango-bom:1.0.25` and omit versions from BOM-managed dependencies.
2. Do not import another Spring Boot or Spring Cloud BOM and then silently override individual Mango-tested versions. Any intentional override requires a dependency-tree review and startup regression.
3. Upgrade the 16 frontend runtime packages to the exact versions above as one matrix. Aggregate consumers can install `@mango/admin@1.0.55`; direct consumers must keep exact package versions aligned.
4. Install `@mango/cli@1.0.89` only after Maven `1.0.25` and the frontend matrix resolve from the consume registries. Existing generated projects are not automatically converted between Parent inheritance and direct BOM import.
5. Existing databases upgrade in place. The Workflow and Notice changes preserve routes, permissions and stored preferences; verify process-completion and shared-candidate notifications in the target tenant.

### Verification

- Local BOM coverage tests, the 212-module Maven Reactor, exact-version local installation and an independent Spring Boot consumer passed before release preparation.
- Before publication, rerun the full Maven Reactor from the merged release source and run CLI tests, generated backend gates, release impact, package exports, Admin style checks, package builds, capability documentation audits and release-notes checks.
- The canonical `mango release` state machine must record the clean merged source, required PR checks, registry doctor, target-version absence, Maven/npm publication, publish/consume back-checks, docs snapshot, tag, GitHub Release and clean consumer evidence before this section is closed out.

## v2026.07.21-maven-1.0.24-pmo-1.3.4-cli-1.0.88-platform-notice-fixes-release - 2026-07-21

Status: `PUBLISHED_AND_VERIFIED`. This mixed Mango release was published from source commit `6bef98bab0bbe5ae50fe7d1ac35e858cac24a8af` and tree `905150b5de2db658cb339a01d3fdea150d97e968`. The exact-source bundle SHA-256 is `e8557ef5c2b645e9a85d60c4afe0cdcd26f088e8e07129e1a4fd89a3d91ebb23`. The completed read-only recovery manifest at `.runtime/releases/1.0.24/manifest.json` has SHA-256 `fe1cb55be3af6c0a2c16318fdf3e0a989984329dfb2314a4507fd6665644e776` and records all 17 release states as passed.

### Fixed

- Align Flyway 11.20.3 across Mango parent POMs and generated projects, remove MySQL integer display widths and UTF8MB3 defaults from fresh migrations, and exclude explicitly managed third-party schemas from Mango schema ownership checks.
- Move Notice receive settings into the user message center, keep personal Notice resources on the authenticated-user grant path, and remove the duplicate administration-menu placement.
- Preserve the current tenant when System operation logs are written so tenant-scoped audit queries return the expected records.
- Stabilize Workflow notice task routing and the matching menu/resource contracts while preserving existing runtime route identities.
- Add the canonical business pull-request template to the PMO delivery-assurance contract and fail closed on missing, outdated or duplicated managed Risk / Verification blocks.

### Changed

- `mango pmo init/sync/upgrade/check/rollback` now manages only the canonical PR template block and preserves project-owned PR description content.
- The CLI generated-project lock advances to the Maven `1.0.24`, PMO `1.3.4`, Notice `1.0.29`, Admin Shell `1.0.48` and Admin `1.0.53` compatibility matrix.

### Versions

| Component                                   |       Previous |   Release | Compatibility                                                                                                     |
| ------------------------------------------- | -------------: | --------: | ----------------------------------------------------------------------------------------------------------------- |
| Mango Maven non-app backend and docs bundle |       `1.0.23` |  `1.0.24` | Patch fixes; existing databases upgrade in place and fresh MySQL 8.4 schemas avoid the corrected warnings.        |
| `@mango/pmo`                                |        `1.3.3` |   `1.3.4` | Adds schema revision 5 and canonical PR template governance; existing project-owned template content is retained. |
| `@mango/notice`                             |       `1.0.28` |  `1.0.29` | Moves receive settings into the message center; public Notice APIs remain compatible.                             |
| `@mango/admin-shell`                        |       `1.0.47` |  `1.0.48` | Aligns the Notice dependency and verified route contracts; Shell public APIs remain compatible.                   |
| `@mango/admin`                              |       `1.0.52` |  `1.0.53` | Aggregate dependency alignment only; entries, exports and styles remain compatible.                               |
| `@mango/cli`                                |       `1.0.87` |  `1.0.88` | Adds Flyway alignment and PMO PR-template lifecycle support while preserving command compatibility.               |
| Other frontend runtime packages             | current matrix | unchanged | No other npm coordinate is republished in this batch.                                                             |

### Published Packages

| Order | Target                                | Version                                                                       | Release status           |
| ----: | ------------------------------------- | ----------------------------------------------------------------------------- | ------------------------ |
|     1 | Maven non-app backend and docs bundle | `io.mango:*:1.0.24`                                                           | `PUBLISHED_AND_VERIFIED` |
|     2 | npm PMO bundle and Skills             | `@mango/pmo@1.3.4`                                                            | `PUBLISHED_AND_VERIFIED` |
|     3 | npm Notice                            | `@mango/notice@1.0.29`                                                        | `PUBLISHED_AND_VERIFIED` |
|     4 | npm Admin Shell                       | `@mango/admin-shell@1.0.48`                                                   | `PUBLISHED_AND_VERIFIED` |
|     5 | npm Admin aggregate                   | `@mango/admin@1.0.53`                                                         | `PUBLISHED_AND_VERIFIED` |
|     6 | npm CLI                               | `@mango/cli@1.0.88`                                                           | `PUBLISHED_AND_VERIFIED` |
|     7 | GitHub Release                        | `v2026.07.21-maven-1.0.24-pmo-1.3.4-cli-1.0.88-platform-notice-fixes-release` | `CREATED_AND_VERIFIED`   |

### Upgrade Notes

1. Upgrade Mango backend dependencies as one Maven `1.0.24` set. Do not mix platform modules from `1.0.23` and `1.0.24`.
2. Existing databases do not require a reset. Workflow migration compatibility remains fail closed for unknown historical checksums, while fresh MySQL 8.4 databases use the corrected charset and type definitions.
3. Publish and verify `@mango/pmo@1.3.4` before installing `@mango/cli@1.0.88`. Business repositories should run `mango pmo upgrade --project-dir . --to 1.3.4 --sync-shell`, review the managed PR template block, and retain their project-owned text outside that block.
4. Frontend consumers using the aggregate admin package should upgrade to `@mango/admin@1.0.53`. Direct consumers should align `@mango/notice@1.0.29` and `@mango/admin-shell@1.0.48` together.
5. After backend resource reconciliation, Notice receive settings appear under the user message center rather than the administration menu. Existing Notice APIs, tenant data and user preferences remain in place.

### Verification

- `pnpm -C mango-ui release:impact --base=v2026.07.20-frontend-ui-fixes-npm-release --head=HEAD`
- `pnpm -C mango-ui --filter @mango/pmo build && pnpm -C mango-ui --filter @mango/pmo check`
- `node mango-business-starter/scripts/sync-pmo-baseline.mjs --check`
- `node mango-ui/packages/mango-cli/scripts/check-release-versions.mjs`
- `MANGO_BACKEND_GATE_VERSION=1.0.24 node mango-ui/packages/mango-cli/scripts/check-generated-backend-gate.mjs`
- `pnpm -C mango-ui admin:styles:check && pnpm -C mango-ui admin:module-styles:check`
- PR #609 and recovery PR #610 passed required PMO, frontend quality and P0 E2E checks before immutable publication.
- Maven `io.mango:*:1.0.24` and all five npm coordinates resolve from both Nexus publish and consume repositories with exact versions and package integrity evidence.
- A clean published `@mango/cli@1.0.88` consumer generated the Maven `1.0.24` / PMO `1.3.4` / Notice `1.0.29` / Admin Shell `1.0.48` / Admin `1.0.53` matrix, passed `mango pmo check --locked`, the nine-invocation generated backend gate, frontend typecheck and production build.
- The immutable tag points to source commit `6bef98bab0bbe5ae50fe7d1ac35e858cac24a8af`; the matching [GitHub Release](https://github.com/HardyDou/mango/releases/tag/v2026.07.21-maven-1.0.24-pmo-1.3.4-cli-1.0.88-platform-notice-fixes-release), documentation Latest and version snapshot were verified.
- Earlier failed manifests were retained as audit evidence. They stopped before remote mutation or failed only in local verification harness assumptions; no published Maven/npm/tag/Release state was replayed.

## v2026.07.20-frontend-ui-fixes-npm-release - 2026-07-20

Status: `PUBLISHED_AND_VERIFIED`. This npm-only Mango package batch was published from source commit `bd9e81db2683787456eb0260a04100efb08e4096`. All 24 npm coordinates resolve from both Nexus npm hosted and group, and the GitHub Release is published at the matching immutable tag. Mango Maven remains `1.0.23`, `@mango/cli` updates to `1.0.87`, and `@mango/pmo` updates to `1.3.3`.

### Fixed

- Make the admin theme settings panel apply the configured top-bar text color through the Shell theme tokens.
- Keep `MangoSearchPanel`'s bottom expand/collapse action row at a stable fixed height when no expansion is needed, while hiding only the expand/collapse buttons.
- Let PDF previews fill the file preview dialog content height and leave scrolling to the PDF surface.
- Always render the file preview "open in new window" action and disable it only when no usable preview URL exists.

### Added

- Add `Editor.toolbarKeys` so consumers can provide a compact WangEditor toolbar, such as bold, text color, ordered list, unordered list, and image upload only.
- Add `Editor.imageValueType` so uploaded rich-text images can write URL, file ID, or `mango-file:<id>` tokens into saved HTML.

### Versions

| Component                   |             Previous |      Release | Compatibility                                                                                                                                   |
| --------------------------- | -------------------: | -----------: | ----------------------------------------------------------------------------------------------------------------------------------------------- |
| `@mango/common`             |             `1.0.19` |     `1.0.20` | Additive Editor props plus search-panel layout fix; existing props and events remain compatible.                                                |
| `@mango/file`               |             `1.0.25` |     `1.0.26` | Preview dialog layout and button visibility fix; upload, download, file ID persistence and APIs remain compatible.                              |
| `@mango/admin-shell`        |             `1.0.46` |     `1.0.47` | Theme token behavior fix and dependency matrix alignment; route, menu and login contracts remain compatible.                                    |
| `@mango/admin`              |             `1.0.51` |     `1.0.52` | Aggregate package alignment for the affected frontend matrix.                                                                                   |
| `@mango/pmo`                |              `1.3.2` |      `1.3.3` | PMO package-check compatibility fix for Windows release validation; PMO rules and baseline semantics remain compatible.                         |
| `@mango/cli`                |             `1.0.85` |     `1.0.87` | Business module template, release-version lock and Windows generated build-script compatibility alignment; command semantics remain compatible. |
| Downstream runtime packages | `v2026.07.19` matrix | patch bumped | Version-only republish to keep exact workspace dependency locks consistent with the new `@mango/common` and `@mango/file` releases.             |

### Published Packages

| Order | Target                        | Version                                     | Release status           |
| ----- | ----------------------------- | ------------------------------------------- | ------------------------ |
| 1     | npm PMO bundle and Skills     | `@mango/pmo@1.3.3`                          | `PUBLISHED_AND_VERIFIED` |
| 2     | npm common                    | `@mango/common@1.0.20`                      | `PUBLISHED_AND_VERIFIED` |
| 3     | npm admin pages               | `@mango/admin-pages@1.0.25`                 | `PUBLISHED_AND_VERIFIED` |
| 4     | npm auth                      | `@mango/auth@1.0.19`                        | `PUBLISHED_AND_VERIFIED` |
| 5     | npm grid layout               | `@mango/grid-layout@1.0.11`                 | `PUBLISHED_AND_VERIFIED` |
| 6     | npm grid widgets              | `@mango/grid-widgets@1.0.17`                | `PUBLISHED_AND_VERIFIED` |
| 7     | npm home                      | `@mango/home@1.0.9`                         | `PUBLISHED_AND_VERIFIED` |
| 8     | npm RBAC                      | `@mango/rbac@1.0.18`                        | `PUBLISHED_AND_VERIFIED` |
| 9     | npm site shell                | `@mango/site-shell@1.0.7`                   | `PUBLISHED_AND_VERIFIED` |
| 10    | npm job                       | `@mango/job@1.0.18`                         | `PUBLISHED_AND_VERIFIED` |
| 11    | npm link                      | `@mango/link@1.0.12`                        | `PUBLISHED_AND_VERIFIED` |
| 12    | npm file                      | `@mango/file@1.0.26`                        | `PUBLISHED_AND_VERIFIED` |
| 13    | npm notice                    | `@mango/notice@1.0.28`                      | `PUBLISHED_AND_VERIFIED` |
| 14    | npm calendar                  | `@mango/calendar@1.0.26`                    | `PUBLISHED_AND_VERIFIED` |
| 15    | npm numgen                    | `@mango/numgen@1.0.26`                      | `PUBLISHED_AND_VERIFIED` |
| 16    | npm payment                   | `@mango/payment@1.0.18`                     | `PUBLISHED_AND_VERIFIED` |
| 17    | npm template                  | `@mango/template@1.0.26`                    | `PUBLISHED_AND_VERIFIED` |
| 18    | npm workflow                  | `@mango/workflow@1.0.32`                    | `PUBLISHED_AND_VERIFIED` |
| 19    | npm workflow business example | `@mango/workflow-business-example@1.0.31`   | `PUBLISHED_AND_VERIFIED` |
| 20    | npm CMS                       | `@mango/cms@1.0.15`                         | `PUBLISHED_AND_VERIFIED` |
| 21    | npm system                    | `@mango/system@1.0.24`                      | `PUBLISHED_AND_VERIFIED` |
| 22    | npm admin shell               | `@mango/admin-shell@1.0.47`                 | `PUBLISHED_AND_VERIFIED` |
| 23    | npm admin aggregate           | `@mango/admin@1.0.52`                       | `PUBLISHED_AND_VERIFIED` |
| 24    | npm CLI                       | `@mango/cli@1.0.87`                         | `PUBLISHED_AND_VERIFIED` |
| 25    | GitHub Release                | `v2026.07.20-frontend-ui-fixes-npm-release` | `CREATED_AND_VERIFIED`   |

### Upgrade Notes

1. Upgrade the affected frontend runtime matrix together; do not mix `@mango/common@1.0.20` with packages still locked to the previous `@mango/common@1.0.19` matrix.
2. Consumption projects that use only the aggregate admin package should upgrade `@mango/admin` to `1.0.52` and refresh the lockfile.
3. Projects that install individual Mango frontend packages should upgrade the affected packages listed in `Published Packages` to the exact versions in this release.
4. Rich-text consumers can keep the default Editor behavior. Only pages that pass `toolbarKeys` or `imageValueType` opt into the new compact toolbar or file-ID/token image storage behavior.
5. File preview consumers no longer need a local override to show the new-window preview action; the action is rendered by default and disabled when no preview address is available.
6. Projects that use Mango CLI to generate business modules should upgrade the local CLI to `@mango/cli@1.0.87` after this npm batch is published.

### Verification

- `pnpm -C mango-ui admin:styles:check`
- `pnpm -C mango-ui admin:module-styles:check`
- `node mango-pmo/tools/workspace-layout-check.mjs --root .`
- `pnpm -C mango-ui release:impact --base=v2026.07.19-frontend-standards-npm-release --head=HEAD`
- `node mango-ui/packages/mango-cli/scripts/check-release-versions.mjs`
- Target package builds before publish for the 24 affected npm packages.
- Full post-publication back-check on 2026-07-21 confirmed every listed coordinate from both `npm-hosted` and `npm-group`; the GitHub Release is published and points to tag commit `bd9e81db2683787456eb0260a04100efb08e4096`.

## v2026.07.20-maven-1.0.23-cli-1.0.85-platform-fixes-release - 2026-07-20

Status: `PUBLISHED_AND_VERIFIED`. Maven `1.0.23` and CLI `1.0.85` were published from source commit `f91cf7d327dde373ae657a8bbbb3ba9749eec712`, with PMO `1.3.2` and the frontend matrix from CLI `1.0.84` unchanged. Private publication/consumer read-back, clean generated-business-project verification, GitHub Release, and documentation checks passed.

### Added

- Complete the Payment remote starter with typed OpenFeign adapters for all 27 public Payment API contracts, covering 127 methods and registering the adapters through Spring Boot auto-configuration.
- Add explicit Resource Registry synchronization lifecycle events and status so tenant provisioning reconciliation waits for required resource synchronization and can retry after an initial failure.

### Fixed

- Safely upgrade Workflow databases created by Maven `1.0.20` by repairing only the known historical V1 checksum and adding the seven missing audit columns through an idempotent V2 migration.
- Coordinate Resource Registry and System startup without depending on incidental runner order, while preserving retry behavior after synchronization failures.
- Generate stable project-relative quality fingerprints so the same `mango:check` baseline works across worktrees without normalizing paths or weakening rules.
- Keep Mango Checkstyle defaults aligned between the Maven plugin and generated business template, including the intended ternary-expression, line-length and complexity policies.
- Correct the File Preview application flow assertion so the API filename and engine-generated preview filename are validated independently.

### Versions

| Component                                   |                    Previous |   Release | Compatibility                                                                                         |
| ------------------------------------------- | --------------------------: | --------: | ----------------------------------------------------------------------------------------------------- |
| Mango Maven non-app backend and docs bundle |                    `1.0.22` |  `1.0.23` | Additive fixes; Workflow V2 is idempotent and narrowly repairs the known `1.0.20` checksum.           |
| `@mango/cli`                                |                    `1.0.84` |  `1.0.85` | Locks generated backends to Maven `1.0.23`; keeps current commands and frontend generation contracts. |
| `@mango/pmo`                                |                     `1.3.2` |   `1.3.2` | Unchanged.                                                                                            |
| Runtime frontend packages                   | CLI `1.0.84` release matrix | unchanged | No runtime frontend package is republished in this batch.                                             |

### Published Packages

| Order | Target                                | Version                                                      | Release status           |
| ----- | ------------------------------------- | ------------------------------------------------------------ | ------------------------ |
| 1     | Maven non-app backend and docs bundle | `io.mango:*:1.0.23`                                          | `PUBLISHED_AND_VERIFIED` |
| 2     | npm CLI                               | `@mango/cli@1.0.85`                                          | `PUBLISHED_AND_VERIFIED` |
| 3     | GitHub Release                        | `v2026.07.20-maven-1.0.23-cli-1.0.85-platform-fixes-release` | `CREATED_AND_VERIFIED`   |

### Upgrade Notes

1. Upgrade business backends from Mango Maven `1.0.22` to `1.0.23` as one consistent dependency set.
2. Keep `@mango/pmo@1.3.2` and the runtime frontend versions published with CLI `1.0.84`; this batch does not republish them.
3. Workflow databases initialized by Maven `1.0.20` receive the one known V1 checksum repair followed by the idempotent audit-column V2 migration. Unknown V1 checksums remain fail-closed.
4. Payment microservice consumers may replace hand-written Feign adapters with `mango-payment-starter-remote`; monolith consumers and existing Payment APIs require no source migration.
5. Upgrade the project-local CLI to `@mango/cli@1.0.85` only after Maven `1.0.23` is published and verified. No database reset or frontend runtime migration is required.

### Verification

- Required release PR checks passed on the exact source commit before tagging or publishing immutable artifacts.
- `pnpm -C mango-ui release:impact --base=v2026.07.19-frontend-standards-npm-release --head=HEAD`
- `pnpm -C mango-ui --filter @mango/cli test`
- `MANGO_BACKEND_GATE_VERSION=1.0.23 node mango-ui/packages/mango-cli/scripts/check-generated-backend-gate.mjs`
- `mvn -f mango/pom.xml -pl mango-app/microservice/mango-file-preview-app -am -Dtest=MangoFilePreviewAppFlowTest -Dsurefire.failIfNoSpecifiedTests=false test`
- The completed `1.0.23` release manifest records all 17 states as passed. It includes private publication and consumer read-back, a clean generated backend gate in 9 Maven invocations, installation and execution of the published CLI, generated project lock verification, GitHub Release verification, and docs Latest/snapshot verification.

## v2026.07.19-frontend-standards-npm-release - 2026-07-19

Status: `PUBLISHED_AND_VERIFIED`. The complete frontend standards npm matrix was published from source commit `13166d9910836c59e9eb9a4b635828bd58a0a931`. Private hosted/group resolution, clean business consumption, Vue type checking, Vite production build, GitHub Release, and docs Latest verification passed. Mango Maven remains unchanged at `1.0.22`.

### Published Packages

| Order | Target                        | Version                                      | Release status           |
| ----- | ----------------------------- | -------------------------------------------- | ------------------------ |
| 1     | npm API schema                | `@mango/api-schema@1.0.3`                    | `PUBLISHED_AND_VERIFIED` |
| 2     | npm Link OpenAPI              | `@mango/link-openapi@1.0.4`                  | `PUBLISHED_AND_VERIFIED` |
| 3     | npm PMO bundle and Skills     | `@mango/pmo@1.3.2`                           | `PUBLISHED_AND_VERIFIED` |
| 4     | npm application runtime       | `@mango/app-runtime@1.0.6`                   | `PUBLISHED_AND_VERIFIED` |
| 5     | npm HTTP client Axios adapter | `@mango/http-client@1.0.0`                   | `PUBLISHED_AND_VERIFIED` |
| 6     | npm Link page                 | `@mango/link-page@1.0.7`                     | `PUBLISHED_AND_VERIFIED` |
| 7     | npm common                    | `@mango/common@1.0.19`                       | `PUBLISHED_AND_VERIFIED` |
| 8     | npm auth                      | `@mango/auth@1.0.18`                         | `PUBLISHED_AND_VERIFIED` |
| 9     | npm grid layout               | `@mango/grid-layout@1.0.10`                  | `PUBLISHED_AND_VERIFIED` |
| 10    | npm home                      | `@mango/home@1.0.8`                          | `PUBLISHED_AND_VERIFIED` |
| 11    | npm RBAC                      | `@mango/rbac@1.0.17`                         | `PUBLISHED_AND_VERIFIED` |
| 12    | npm site shell                | `@mango/site-shell@1.0.6`                    | `PUBLISHED_AND_VERIFIED` |
| 13    | npm grid widgets              | `@mango/grid-widgets@1.0.16`                 | `PUBLISHED_AND_VERIFIED` |
| 14    | npm system                    | `@mango/system@1.0.23`                       | `PUBLISHED_AND_VERIFIED` |
| 15    | npm admin pages               | `@mango/admin-pages@1.0.24`                  | `PUBLISHED_AND_VERIFIED` |
| 16    | npm calendar                  | `@mango/calendar@1.0.25`                     | `PUBLISHED_AND_VERIFIED` |
| 17    | npm file                      | `@mango/file@1.0.25`                         | `PUBLISHED_AND_VERIFIED` |
| 18    | npm job                       | `@mango/job@1.0.17`                          | `PUBLISHED_AND_VERIFIED` |
| 19    | npm link                      | `@mango/link@1.0.11`                         | `PUBLISHED_AND_VERIFIED` |
| 20    | npm notice                    | `@mango/notice@1.0.27`                       | `PUBLISHED_AND_VERIFIED` |
| 21    | npm numgen                    | `@mango/numgen@1.0.25`                       | `PUBLISHED_AND_VERIFIED` |
| 22    | npm CMS                       | `@mango/cms@1.0.14`                          | `PUBLISHED_AND_VERIFIED` |
| 23    | npm payment                   | `@mango/payment@1.0.17`                      | `PUBLISHED_AND_VERIFIED` |
| 24    | npm template                  | `@mango/template@1.0.25`                     | `PUBLISHED_AND_VERIFIED` |
| 25    | npm workflow                  | `@mango/workflow@1.0.31`                     | `PUBLISHED_AND_VERIFIED` |
| 26    | npm admin shell               | `@mango/admin-shell@1.0.46`                  | `PUBLISHED_AND_VERIFIED` |
| 27    | npm workflow business example | `@mango/workflow-business-example@1.0.30`    | `PUBLISHED_AND_VERIFIED` |
| 28    | npm admin aggregate           | `@mango/admin@1.0.51`                        | `PUBLISHED_AND_VERIFIED` |
| 29    | npm CLI                       | `@mango/cli@1.0.84`                          | `PUBLISHED_AND_VERIFIED` |
| 30    | GitHub Release                | `v2026.07.19-frontend-standards-npm-release` | `CREATED_AND_VERIFIED`   |

### Upgrade Notes

1. Upgrade the complete npm matrix together; do not mix this release with older fixed Mango package versions.
2. New business APIs belong in `frontend/packages/<module>-api` and accept the vendor-neutral `HttpClient`. The host creates and provides one `@mango/http-client` instance per runtime context before mount; page registration remains client-free. Vue pages do not import Axios, create transports, or own base URLs.
3. Mango CMS pages now consume that injected client in both Shell local and Wujie modes. Custom runtime configs may set a stable `instanceId`; duplicate explicit identities fail validation. The historical `cmsApi` export remains deprecated compatibility only.
4. Business package CSS remains in its package style entry; page-private styles stay scoped in the page. Hosts import package style exports explicitly.
5. Existing `@mango/pmo@1.3.2` remains the governance baseline; publish the affected runtime packages before `@mango/cli@1.0.84`, which carries their exact locks.
6. Standards adoption uses `pilot`, `affected`, and `repository` stages. `mango-ui/frontend-standards-adoption.json` keeps the exact stable package matrix; the new HTTP client is removed when restoring a pre-client dependency batch.
7. The repository-local `mango-release` Skill now triggers only for actual immutable artifact/tag/GitHub Release work. Frontend standards adoption, static quality governance, and application traffic rollout remain separate; single-owner governance does not add a separate approving-review ceremony.
8. Playwright business specs use semantic locators through a centralized Element Plus adapter. Direct `.el-*`, positional `nth()`, fixed `waitForTimeout()`, and `force: true` usage is blocked; static-debt baselines cannot be raised by later commits on the task branch.

### Verification

- Vendor-neutral HTTP contracts, Axios adapter lifecycle/refresh/retry/abort behavior, generated business API factories, CLI module generation, release-version impact, and standards adoption coverage are machine checked.
- `frontend-standards-adoption.json` binds every one of the 29 release npm packages to its exact `origin/main` dependency recovery target; it does not represent a production traffic rollout.
- Release state `frontend-standards-npm-2026.07.19` completed all required states. Private hosted/group repositories resolve every exact package version, and the clean published consumer installed all 29 packages, typechecked 27 library packages, and completed a Vite production build.
- Full fixed-toolchain, sealed Business Lab, clean tarball consumer, browser/runtime, final quality, and sanitized publication results are recorded in `mango-docs/evidence/2026-07-19-frontend-production-candidate-evidence.md` and `mango-docs/evidence/governance/release-v2026.07.19-frontend-standards-npm-release.json`.

## v2026.07.18-pmo-1.3.1-cli-1.0.82-release-governance - 2026-07-18

### Changed

- Make the repository-local `mango-pmo/skills/mango-release` the exclusive Mango release workflow; user-level, plugin-level, bundled, and generic external release skills must not supplement or replace it.
- Add release readiness checks for GitHub Release headings and semantic adapter assertions, auditable recovery for failures before remote mutation, read-only verification recovery after a published artifact, mandatory CHANGELOG status backfill, and service/worktree/branch/database cleanup.
- Route Mango release tasks from the repository `AGENTS.md` directly to the governed local Skill and synchronize the same Skill into PMO and business baseline projections.

### Upgrade Notes

1. Publish `@mango/pmo@1.3.1` first, then publish `@mango/cli@1.0.82`, which locks the new PMO bundle.
2. Business projects run `mango pmo upgrade --project-dir . --to 1.3.1`, then update their project-local CLI to `@mango/cli@1.0.82`.
3. This governance-only release does not change Mango Maven `1.0.22`, runtime frontend packages, backend APIs, databases, menus, permissions, tenants, routes, or business behavior.

### Published Packages

| Order | Target                    | Version / destination                                 | Release status           |
| ----- | ------------------------- | ----------------------------------------------------- | ------------------------ |
| 1     | npm PMO bundle and Skills | `@mango/pmo@1.3.1` -> Nexus npm hosted                | `PUBLISHED_AND_VERIFIED` |
| 2     | npm CLI                   | `@mango/cli@1.0.82` -> Nexus npm hosted               | `PUBLISHED_AND_VERIFIED` |
| 3     | GitHub Release            | `v2026.07.18-pmo-1.3.1-cli-1.0.82-release-governance` | `CREATED_AND_VERIFIED`   |

### Verification

- Validate the Skill with the skill-creator quick validator and Mango Skill eval suite, including local-only routing, missing Release headings, immutable pre-write recovery, post-publish verification recovery, and closeout requirements.
- Build and check `@mango/pmo@1.3.1`, mechanically synchronize the business PMO baseline, and run CLI PMO install/upgrade/rollback/package contracts.
- Release state `pmo-1.3.1-cli-1.0.82` completed every required state. Nexus hosted/group resolve both exact packages with matching integrity; a clean consumer installed CLI 1.0.82, generated a full project, verified PMO lock 1.3.1 and the repository-local exclusive `mango-release` Skill, passed locked PMO check, and passed frontend typecheck.

## v2026.07.18-cli-1.0.81-pnpm11-generated-install-hotfix - 2026-07-18

### Fixed

- Generate `frontend/pnpm-workspace.yaml` with the pnpm 11 `allowBuilds` policy required by Mango frontend dependencies, so a newly generated business project can complete its first `pnpm install` without `ERR_PNPM_IGNORED_BUILDS`.
- Make the packed-package consumer regression require the generated install policy instead of injecting a replacement file that could hide a broken template.

### Upgrade Notes

1. Install `@mango/cli@1.0.81` before generating a new business project. Mango Maven remains `1.0.22`, PMO remains `1.3.0`, and every runtime frontend package lock remains unchanged from the preceding release.
2. Existing projects generated by an earlier CLI should add the same `allowBuilds` map from the current `frontend/pnpm-workspace.yaml` template before installing with pnpm 11; this patch does not overwrite business-owned frontend workspace configuration.
3. No backend API, database, menu, permission, tenant, route or runtime behavior changes in this npm-only hotfix.

### Published Packages

| Order | Target         | Version / destination                                    | Release status           |
| ----- | -------------- | -------------------------------------------------------- | ------------------------ |
| 1     | npm CLI        | `@mango/cli@1.0.81` -> Nexus npm hosted                  | `PUBLISHED_AND_VERIFIED` |
| 2     | GitHub Release | `v2026.07.18-cli-1.0.81-pnpm11-generated-install-hotfix` | `CREATED_AND_VERIFIED`   |

### Verification

- `pnpm -C mango-ui --filter @mango/cli test`
- `pnpm -C mango-ui package-consumer:typecheck -- --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- Fresh generated-project install with pnpm 11, without a verification-harness workspace-policy injection, followed by `pnpm run typecheck`.
- Nexus npm hosted and npm group resolve `@mango/cli@1.0.81` with matching integrity; read-only release manifest `cli-1.0.81-verified` completed every required state after installing the published package, generating a full project, completing pnpm 11 install, and passing frontend typecheck.

## v2026.07.18-maven-1.0.22-pmo-1.3.0-cli-1.0.80-regression-release - 2026-07-18

### Breaking Changes

- Mango Maven `1.0.22` removes `io.mango.resource.api.ResourceRegistryApi` and replaces the resource declaration contract with `ResourceDeclarationApi`. Business code that imports, injects, implements or references the old API (including Feign declarations) must migrate to `ResourceDeclarationApi`; this release intentionally does not retain a compatibility alias.
- Resource synchronization now uses `mango-resource-sync-starter`. Business applications with source-level references to the former resource target topology must switch to the sync starter and its current declaration contract before upgrading.
- Mango Maven `1.0.22` also removes or relocates public Java types from Identity, Access, Authorization, Calendar, CMS, Job, Org, System and Template. In particular, `IdentityUserInfo` becomes `IdentityUserInfoVO`, the monolithic `CmsAdminApi` is split by capability, and Job/Resource in-process extension points move from API artifacts to support artifacts. See the [complete 1.0.21 to 1.0.22 Java API upgrade guide](mango-docs/guides/operations/maven-1.0.21-to-1.0.22-java-api-upgrade.md) before changing the Maven version.
- Workflow consumers upgrading directly from Maven 1.0.20 can remove the Issue #511 `MethodValidationExcludeFilter` workaround after aligning all `mango-workflow-*` artifacts to 1.0.21 or 1.0.22; both versions contain the API-owned validation constraint fix and its metadata regression test.

### Added

- Add PMO `1.3.0` risk-based delivery modes (`SIMPLE`, `STANDARD` and `FULL`) and synchronize the same governed baseline into the business starter and CLI templates.
- Establish the post-refactor full-regression baseline: 189/189 browser scenarios passed with zero skips after rebuilding a clean database and loading required/demo data.

### Fixed

- Complete the cross-module technical-debt refactor while preserving menu ownership, permissions, routes, tenant boundaries and business behavior verified by the full browser regression.
- Fix file preview URL selection consistently across file types: directly preview browser-supported files and route complex formats through the preview service, while preserving the requesting frontend host through the proxy path.
- Restore required file storage configuration during clean-database initialization and change the default file access mode to proxy delivery.
- Correct Notice login/message-center flows, Payment public cross-tenant and cashier-preview flows, CMS remote adapter behavior, and the remaining admin regression gaps.

### Upgrade Notes

1. Publish and verify Mango Maven `1.0.22` first. Before changing a business application's Maven version, scan and migrate the deleted Java APIs using the [complete upgrade guide](mango-docs/guides/operations/maven-1.0.21-to-1.0.22-java-api-upgrade.md).
2. Migrate every `ResourceRegistryApi` reference to `ResourceDeclarationApi`, move local Resource extension points to `mango-resource-support`, and replace former resource-target deployment dependencies with `mango-resource-sync-starter` where applicable.
3. Compile and verify the complete business backend on one consistent Mango `1.0.22` dependency set before upgrading the PMO, frontend or CLI.
   The published `mango-maven-plugin:1.0.22` can misclassify absolute-path baselines from another worktree; until a later Maven version includes Issue #588, keep any temporary path normalization under the ignored `.runtime/` directory and never commit or relax the baseline.
4. Upgrade the PMO bundle with `mango pmo upgrade --project-dir . --to 1.3.0`; this synchronizes the new delivery-mode contracts and governed baseline.
5. Upgrade frontend consumers to the package versions below. Aggregate admin consumers should use `@mango/admin@1.0.49`.
6. Upgrade the project-local CLI to `@mango/cli@1.0.80` last so generated and upgraded projects receive the exact Maven, PMO and frontend locks from this batch.
7. Existing databases run `V2__default_file_access_mode_to_proxy.sql`, changing the default file access mode to proxy delivery. Review deployments that intentionally require direct-access URLs and keep an explicit configuration for that behavior.

### Published Packages

| Order | Target                                | Version / destination                                              | Release status           |
| ----- | ------------------------------------- | ------------------------------------------------------------------ | ------------------------ |
| 1     | Maven non-app backend and docs bundle | `io.mango:*:1.0.22` -> Nexus Maven hosted                          | `PUBLISHED_AND_VERIFIED` |
| 2     | npm common                            | `@mango/common@1.0.18` -> Nexus npm hosted                         | `PUBLISHED_AND_VERIFIED` |
| 3     | npm grid layout                       | `@mango/grid-layout@1.0.9` -> Nexus npm hosted                     | `PUBLISHED_AND_VERIFIED` |
| 4     | npm grid widgets                      | `@mango/grid-widgets@1.0.15` -> Nexus npm hosted                   | `PUBLISHED_AND_VERIFIED` |
| 5     | npm home                              | `@mango/home@1.0.7` -> Nexus npm hosted                            | `PUBLISHED_AND_VERIFIED` |
| 6     | npm link OpenAPI                      | `@mango/link-openapi@1.0.3` -> Nexus npm hosted                    | `PUBLISHED_AND_VERIFIED` |
| 7     | npm link page                         | `@mango/link-page@1.0.6` -> Nexus npm hosted                       | `PUBLISHED_AND_VERIFIED` |
| 8     | npm PMO bundle                        | `@mango/pmo@1.3.0` -> Nexus npm hosted                             | `PUBLISHED_AND_VERIFIED` |
| 9     | npm RBAC                              | `@mango/rbac@1.0.15` -> Nexus npm hosted                           | `PUBLISHED_AND_VERIFIED` |
| 10    | npm site shell                        | `@mango/site-shell@1.0.5` -> Nexus npm hosted                      | `PUBLISHED_AND_VERIFIED` |
| 11    | npm system                            | `@mango/system@1.0.21` -> Nexus npm hosted                         | `PUBLISHED_AND_VERIFIED` |
| 12    | npm auth                              | `@mango/auth@1.0.17` -> Nexus npm hosted                           | `PUBLISHED_AND_VERIFIED` |
| 13    | npm admin pages                       | `@mango/admin-pages@1.0.22` -> Nexus npm hosted                    | `PUBLISHED_AND_VERIFIED` |
| 14    | npm calendar                          | `@mango/calendar@1.0.23` -> Nexus npm hosted                       | `PUBLISHED_AND_VERIFIED` |
| 15    | npm file                              | `@mango/file@1.0.23` -> Nexus npm hosted                           | `PUBLISHED_AND_VERIFIED` |
| 16    | npm job                               | `@mango/job@1.0.15` -> Nexus npm hosted                            | `PUBLISHED_AND_VERIFIED` |
| 17    | npm link                              | `@mango/link@1.0.9` -> Nexus npm hosted                            | `PUBLISHED_AND_VERIFIED` |
| 18    | npm notice                            | `@mango/notice@1.0.25` -> Nexus npm hosted                         | `PUBLISHED_AND_VERIFIED` |
| 19    | npm numgen                            | `@mango/numgen@1.0.23` -> Nexus npm hosted                         | `PUBLISHED_AND_VERIFIED` |
| 20    | npm payment                           | `@mango/payment@1.0.15` -> Nexus npm hosted                        | `PUBLISHED_AND_VERIFIED` |
| 21    | npm template                          | `@mango/template@1.0.23` -> Nexus npm hosted                       | `PUBLISHED_AND_VERIFIED` |
| 22    | npm workflow                          | `@mango/workflow@1.0.29` -> Nexus npm hosted                       | `PUBLISHED_AND_VERIFIED` |
| 23    | npm workflow example                  | `@mango/workflow-business-example@1.0.28` -> Nexus npm hosted      | `PUBLISHED_AND_VERIFIED` |
| 24    | npm admin shell                       | `@mango/admin-shell@1.0.44` -> Nexus npm hosted                    | `PUBLISHED_AND_VERIFIED` |
| 25    | npm CMS                               | `@mango/cms@1.0.12` -> Nexus npm hosted                            | `PUBLISHED_AND_VERIFIED` |
| 26    | npm admin aggregate                   | `@mango/admin@1.0.49` -> Nexus npm hosted                          | `PUBLISHED_AND_VERIFIED` |
| 27    | npm CLI                               | `@mango/cli@1.0.80` -> Nexus npm hosted                            | `PUBLISHED_AND_VERIFIED` |
| 28    | GitHub Release                        | `v2026.07.18-maven-1.0.22-pmo-1.3.0-cli-1.0.80-regression-release` | `CREATED_AND_VERIFIED`   |

### Verification

- PR #581 required checks passed on the merged refactor, including the Java quality gate, frontend contract checks and targeted module suites.
- Release PR #582 required checks passed and merged before the tag and immutable artifacts were created.
- Clean-database browser regression: 189/189 passed, zero failed and zero skipped; Payment core regression: 262/262 passed.
- `node mango-pmo/tools/workspace-layout-check.mjs --root .`
- `node mango-business-starter/scripts/sync-pmo-baseline.mjs --check`
- `pnpm -C mango-ui release:impact --base=v2026.07.16-theme-search-file-npm-release --head=HEAD`
- `pnpm -C mango-ui --filter @mango/cli run check:release-versions`
- `MANGO_BACKEND_GATE_VERSION=1.0.22 node mango-ui/packages/mango-cli/scripts/check-generated-backend-gate.mjs`
- Release state `1.0.22` completed all 16 states; exact Maven/npm coordinates, GitHub Release, docs Latest/snapshot and clean-cache generated consumers were verified through Nexus public/group repositories.

## v2026.07.16-theme-search-file-npm-release - 2026-07-16

### Fixed

- Publish the merged admin theme color token fixes so the top-bar text color, shell layout surfaces and micro-frontend runtime theme propagation use the configured theme variables consistently.
- Publish the `MangoSearchPanel` bottom expand-row fix so panels that do not need expansion keep the fixed bottom row height while hiding only the expand/collapse button.
- Publish the file preview dialog fix so PDF preview fills the available dialog height and the new-window preview action is always rendered, disabled only when no preview URL is available.

### Upgrade Notes

1. Upgrade generated or existing business frontends to `@mango/cli@1.0.79` so the project release lock points at this npm batch.
2. Consumers using the Mango admin aggregate should upgrade to `@mango/admin@1.0.48`; independent consumers should upgrade the directly used packages listed below.
3. Continue importing package styles through the public `style.css` entries, for example `@mango/common/style.css`, `@mango/file/style.css` and `@mango/admin/style.css`.
4. No backend Maven, database, API, route, permission, tenant or storage migration is required for this frontend-only release batch.

### Published Packages

| Order | Target               | Version / destination                                         | Pre-release status |
| ----- | -------------------- | ------------------------------------------------------------- | ------------------ |
| 1     | npm common           | `@mango/common@1.0.17` -> Nexus npm hosted                    | `PENDING`          |
| 2     | npm app runtime      | `@mango/app-runtime@1.0.4` -> Nexus npm hosted                | `PENDING`          |
| 3     | npm admin pages      | `@mango/admin-pages@1.0.21` -> Nexus npm hosted               | `PENDING`          |
| 4     | npm auth             | `@mango/auth@1.0.16` -> Nexus npm hosted                      | `PENDING`          |
| 5     | npm grid layout      | `@mango/grid-layout@1.0.8` -> Nexus npm hosted                | `PENDING`          |
| 6     | npm grid widgets     | `@mango/grid-widgets@1.0.14` -> Nexus npm hosted              | `PENDING`          |
| 7     | npm home             | `@mango/home@1.0.6` -> Nexus npm hosted                       | `PENDING`          |
| 8     | npm rbac             | `@mango/rbac@1.0.14` -> Nexus npm hosted                      | `PENDING`          |
| 9     | npm system           | `@mango/system@1.0.20` -> Nexus npm hosted                    | `PENDING`          |
| 10    | npm file             | `@mango/file@1.0.22` -> Nexus npm hosted                      | `PENDING`          |
| 11    | npm job              | `@mango/job@1.0.14` -> Nexus npm hosted                       | `PENDING`          |
| 12    | npm link             | `@mango/link@1.0.8` -> Nexus npm hosted                       | `PENDING`          |
| 13    | npm cms              | `@mango/cms@1.0.11` -> Nexus npm hosted                       | `PENDING`          |
| 14    | npm calendar         | `@mango/calendar@1.0.22` -> Nexus npm hosted                  | `PENDING`          |
| 15    | npm notice           | `@mango/notice@1.0.24` -> Nexus npm hosted                    | `PENDING`          |
| 16    | npm numgen           | `@mango/numgen@1.0.22` -> Nexus npm hosted                    | `PENDING`          |
| 17    | npm payment          | `@mango/payment@1.0.14` -> Nexus npm hosted                   | `PENDING`          |
| 18    | npm template         | `@mango/template@1.0.22` -> Nexus npm hosted                  | `PENDING`          |
| 19    | npm workflow         | `@mango/workflow@1.0.28` -> Nexus npm hosted                  | `PENDING`          |
| 20    | npm workflow example | `@mango/workflow-business-example@1.0.27` -> Nexus npm hosted | `PENDING`          |
| 21    | npm site shell       | `@mango/site-shell@1.0.4` -> Nexus npm hosted                 | `PENDING`          |
| 22    | npm admin shell      | `@mango/admin-shell@1.0.43` -> Nexus npm hosted               | `PENDING`          |
| 23    | npm admin aggregate  | `@mango/admin@1.0.48` -> Nexus npm hosted                     | `PENDING`          |
| 24    | npm CLI              | `@mango/cli@1.0.79` -> Nexus npm hosted                       | `PENDING`          |
| 25    | GitHub Release       | `v2026.07.16-theme-search-file-npm-release`                   | `PENDING`          |

### Verification

- `pnpm -C mango-ui --filter @mango/common exec vitest run components/MangoListPage/__tests__/MangoPageLayout.spec.ts`
- `pnpm -C mango-ui --filter @mango/file test`
- `pnpm -C mango-ui --filter @mango/common build`
- `pnpm -C mango-ui --filter @mango/file build`
- `pnpm -C mango-ui admin:styles:check`
- `pnpm -C mango-ui admin:module-styles:check`
- `pnpm -C mango-ui release:impact --base=936c4b846 --head=HEAD`
- `pnpm -C mango-ui -r --filter ./packages/* --filter !@mango/cli --if-present run build`
- `pnpm -C mango-ui package-exports:check`
- Manual split of `package-consumer:typecheck` using packed tarballs under `.runtime/pct/mrndqy35`: generated consumer `pnpm install --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/` and `pnpm run typecheck` both passed. The wrapper command itself timed out on Windows after reaching the generated consumer install step and is recorded as a local script execution issue, not a consumer type failure.
- `pnpm -C mango-ui --filter @mango/cli run check:release-versions`
- After publishing: verify every package from `npm-hosted` and `npm-group`, then run `pnpm -C mango-ui release:verify-npm <package> --version=<version> --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`.

## v2026.07.14-maven-1.0.21-platform-debt-release - 2026-07-14

### Fixed

- Fix [Issue #507](https://github.com/HardyDou/mango/issues/507): initialize `.mango/m2/repository` as a directory link to `~/.m2/repository` during `mango workspace init`, so fresh worktrees reuse the user's Maven dependency cache instead of downloading everything again.
- Preserve a pre-existing real directory or link, keeping explicitly isolated Maven repositories opt-in and preventing destructive initialization.
- Complete the Payment, CMS, Workflow, and Notice historical-debt corrections from PR #502, including clean-database initialization, API validation ownership, notification integration, Payment demo resources, and current management-page contracts.
- Make the Java architecture gate recognize external API and Service interface stubs in partial Reactor scans while retaining full interface and method parity checks when the interface bytecode is available.
- Include the previously merged Notice architecture cleanup and PMO delivery-assurance update in the first unpublished package versions after the prior release batch.

### Upgrade Notes

1. Publish and verify Mango Maven `1.0.21`, then publish `@mango/pmo@1.2.6`, `@mango/notice@1.0.23`, `@mango/payment@1.0.13`, `@mango/admin-shell@1.0.41`, `@mango/admin@1.0.46`, and `@mango/cli@1.0.78` in dependency order.
2. Upgrade existing business backends to Mango Maven `1.0.21`; new databases receive the corrected V1 schemas and module resources automatically. Existing databases do not replay V1 and require no destructive migration for this fresh-database correction batch.
3. Upgrade frontend packages through `@mango/admin@1.0.46`, or update Notice and Payment packages directly when consumed independently. Run `mango pmo upgrade --project-dir . --to 1.2.6` for the current delivery-assurance baseline.
4. Upgrade the project-local CLI to `@mango/cli@1.0.78` and run `mango workspace init` once in every active worktree; no business `mango.dev.json` edit or manual filesystem workaround is required.

### Published Packages

| Order | Target                                | Version / destination                            | Pre-release status |
| ----- | ------------------------------------- | ------------------------------------------------ | ------------------ |
| 1     | Maven non-app backend and docs bundle | `io.mango:*:1.0.21` -> Nexus Maven hosted        | `PENDING`          |
| 2     | npm PMO bundle                        | `@mango/pmo@1.2.6` -> Nexus npm hosted           | `PENDING`          |
| 3     | npm Notice                            | `@mango/notice@1.0.23` -> Nexus npm hosted       | `PENDING`          |
| 4     | npm Payment                           | `@mango/payment@1.0.13` -> Nexus npm hosted      | `PENDING`          |
| 5     | npm Admin Shell                       | `@mango/admin-shell@1.0.41` -> Nexus npm hosted  | `PENDING`          |
| 6     | npm Admin                             | `@mango/admin@1.0.46` -> Nexus npm hosted        | `PENDING`          |
| 7     | npm CLI                               | `@mango/cli@1.0.78` -> Nexus npm hosted          | `PENDING`          |
| 8     | GitHub Release                        | `v2026.07.14-maven-1.0.21-platform-debt-release` | `PENDING`          |

### Verification

- PR #502: Payment 36/36 and Workflow 14/14 browser E2E, focused Payment/CMS/Workflow/Notice API and persistence checks, and the exact partial-Reactor Java gate all passed.
- `pnpm -C mango-ui release:impact --base=v2026.07.14-maven-1.0.20-cli-1.0.77-path-binding-release --head=HEAD`
- `pnpm -C mango-ui admin:styles:check && pnpm -C mango-ui admin:module-styles:check`
- `node mango-business-starter/scripts/sync-pmo-baseline.mjs --check`
- `node mango-ui/packages/mango-cli/scripts/check-release-versions.mjs`
- `MANGO_BACKEND_GATE_VERSION=1.0.21 node mango-ui/packages/mango-cli/scripts/check-generated-backend-gate.mjs`
- Internal Nexus publication is complete only after hosted/group repository back-check and clean consumer verification.
- `node mango-pmo/tools/workspace-layout-check.mjs --root .`

## v2026.07.14-maven-1.0.20-cli-1.0.77-path-binding-release - 2026-07-14

### Fixed

- Fix [Issue #496](https://github.com/HardyDou/mango/issues/496): change all configurable `architecture` goal path parameters from the non-instantiable `java.nio.file.Path` interface to Maven/Plexus-bindable `java.io.File`, converting to `Path` only inside the plugin.
- Cover `reportFile`, `rootDirectory`, `debtBaselineFile`, and `globalEntityManifest`; the latter is fixed proactively because it used the same unsupported descriptor type.
- Add a Maven plugin harness regression that loads a real plugin POM and binds all four parameters through Maven's component configurator.

### Upgrade Notes

1. Publish and verify Mango Maven `1.0.20`, then publish `@mango/cli@1.0.77`.
2. Business repositories blocked by `Cannot create instance of interface java.nio.file.Path` should upgrade their backend Mango version to `1.0.20` and rerun only the failed current-SHA required check once.
3. No PMO baseline, source-code, database, API, menu, permission, tenant, or runtime configuration migration is required.

### Published Packages

| Order | Target | Version / destination | Pre-release status |
|---|---|---|
| 1 | Maven non-app backend and docs bundle | `io.mango:*:1.0.20` -> Nexus Maven hosted | `PENDING` |
| 2 | npm CLI | `@mango/cli@1.0.77` -> Nexus npm hosted | `PENDING` |
| 3 | GitHub Release | `v2026.07.14-maven-1.0.20-cli-1.0.77-path-binding-release` | `PENDING` |

### Verification

- `mvn -pl mango-tools/mango-maven-plugin -am -DskipTests=false -Dtest=ArchitectureMojoTest,ArchitectureMojoBindingTest -Dsurefire.failIfNoSpecifiedTests=false test`
- Generated plugin descriptor declares all four architecture path parameters as `java.io.File`.
- `pnpm --filter @mango/cli run check:release-versions`
- `node mango-pmo/tools/test-quality-check.mjs --base origin/main`

## v2026.07.14-link-page-1.0.5-cli-1.0.76-release - 2026-07-14

### Changed

- Publish `@mango/link-page@1.0.5` with the merged public link page visual polish from PR #487.
- Keep the existing component API and data contract unchanged while shipping the updated background, spacing, tag, and card styles through the package `style.css` entry.
- Publish `@mango/cli@1.0.76` so generated and upgraded business projects lock `@mango/link-page` to `1.0.5`.
- Add an npm release contract for `@mango/link-page` so future tarball verification checks the JavaScript entry, type entry, style entry, and link-page style marker.
- Normalize local tarball paths in the generated package-consumer typecheck so the shared npm publish gate works on Windows release worktrees.

### Upgrade Notes

1. Upgrade business projects that consume the public link page package to `@mango/link-page@1.0.5`.
2. Continue importing the package style through `@mango/link-page/style.css`; no prop, event, API, route, permission, or data migration is required.
3. Install `@mango/cli@1.0.76` before generating or upgrading projects that should receive the `@mango/link-page@1.0.5` release lock.

### Published Packages

| Order | Target                | Version / destination                            | Status                   |
| ----- | --------------------- | ------------------------------------------------ | ------------------------ |
| 1     | npm link page package | `@mango/link-page@1.0.5` -> Nexus npm hosted     | `PUBLISHED_AND_VERIFIED` |
| 2     | npm CLI package       | `@mango/cli@1.0.76` -> Nexus npm hosted          | `PUBLISHED_AND_VERIFIED` |
| 3     | GitHub Release        | `v2026.07.14-link-page-1.0.5-cli-1.0.76-release` | `PUBLISHED`              |

### Verification

- `pnpm admin:styles:check`
- `pnpm admin:module-styles:check`
- `pnpm --filter @mango/link-page build`
- `pnpm --filter @mango/cli run check:release-versions`
- `pnpm release:impact --base=origin/main --head=HEAD`
- `pnpm package-consumer:typecheck -- --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/ --keep-temp`
- `MANGO_SHARED_PUBLISH_GATES_PASSED=1 pnpm publish:pkg @mango/link-page --dry-run --skip-shared-gates --publish-registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/ --consume-registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `MANGO_SHARED_PUBLISH_GATES_PASSED=1 pnpm publish:pkg @mango/cli --dry-run --skip-shared-gates --publish-registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/ --consume-registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- After publishing: verify `@mango/link-page@1.0.5` and `@mango/cli@1.0.76` from both `npm-hosted` and `npm-group`, then run `pnpm release:verify-npm` for both packages against `npm-group`.

## v2026.07.14-maven-1.0.19-pmo-1.2.5-cli-1.0.75-gate-baseline-release - 2026-07-14

### Fixed

- Fix [Issue #491](https://github.com/HardyDou/mango/issues/491): aggregated PMD and Checkstyle now produce complete reports before Mango applies `no-new-violations`, so historical findings remain visible without terminating the changed-file gate before classification.
- Keep static-analysis execution errors blocking under `staticFailurePolicy=block`; the fix does not skip PMD, Checkstyle, SpotBugs, or downgrade the required gate.
- Add `.mango-pmo-legacy-documents.json` for lifecycle documents created before PMO contracts. Every exception is pinned to a repository-relative path and SHA-256; changed, stale, duplicate, or out-of-root entries fail closed, and new lifecycle documents cannot use the baseline.

### Upgrade Notes

1. Publish and verify Mango Maven `1.0.19` and `@mango/pmo@1.2.5` before installing `@mango/cli@1.0.75`.
2. Run `mango pmo upgrade --project-dir . --to 1.2.5`, upgrade the business backend's `<mango.version>` to `1.0.19`, and register only approved pre-contract documents in the hash baseline.
3. Run one final required check for the upgraded business commit; do not retry unchanged runs based on older artifacts.

### Published Packages

| Order | Target                                | Version / destination                                                 | Pre-release status |
| ----- | ------------------------------------- | --------------------------------------------------------------------- | ------------------ |
| 1     | Maven non-app backend and docs bundle | `io.mango:*:1.0.19` -> Nexus Maven hosted                             | `PENDING`          |
| 2     | npm PMO bundle                        | `@mango/pmo@1.2.5` -> Nexus npm hosted                                | `PENDING`          |
| 3     | npm CLI                               | `@mango/cli@1.0.75` -> Nexus npm hosted                               | `PENDING`          |
| 4     | GitHub Release                        | `v2026.07.14-maven-1.0.19-pmo-1.2.5-cli-1.0.75-gate-baseline-release` | `PENDING`          |

### Verification

- `mvn -f mango/pom.xml -pl mango-tools/mango-maven-plugin -Dtest=CheckMojoTest test`
- `node --test mango-pmo/tests/document-contract/document-contract.test.mjs`
- PMO package build/check, business baseline projection, CLI release lock, capability documentation, README source facts, and workspace layout all passed.

## v2026.07.14-pmo-1.2.4-cli-1.0.74-ci-fast-gates-release - 2026-07-14

### Changed

- Split the required PR gate into parallel PMO, CLI/JavaScript, Java, and documentation jobs behind the stable `pmo-doc-check` result.
- Add a trusted, two-minute `pr-contract-check` for PR-body risk and capability contracts; editing the PR body no longer starts Maven, Java, pnpm, or the heavy code gate.
- Cancel obsolete code-SHA runs, cache pnpm and Maven inputs, and classify generated-backend behavior independently so version, changelog, README, release-lock, and PMO-contract-only changes skip generated backend acceptance.
- Reduce generated-backend acceptance from 19 Maven invocations to 9 and remove all 13 `clean` executions while retaining positive, negative, fail-closed, static-analysis, architecture, schema, metadata, and affected-module coverage.
- Ship the same dependency-build separation and precise partial quality scope through the generated GitHub and Gitea workflows. No full Reactor PR gate and no human approval are introduced.
- Keep the Jenkins release workspace Git object database between builds, stop fetching unrelated tags, and bootstrap Maven from a fast mirror with the Apache official SHA-512 and official-source fallback.
- Force Jenkins Maven invocations to read the persisted `${JENKINS_HOME}/.m2/settings.xml`, matching the release credential contract when the container runs as root.

### Upgrade Notes

1. Install `@mango/cli@1.0.74` only after both it and `@mango/pmo@1.2.4` resolve from `npm-group`; Mango Maven remains `1.0.18`.
2. Run `mango pmo upgrade --project-dir . --to 1.2.4`, then synchronize the repository-host workflow.
3. On GitHub, require `pr-contract-check` and `pmo-doc-check`; a green result merges automatically without human Review.

### Published Packages

| Order | Target         | Version / destination                                    | Pre-release status       |
| ----- | -------------- | -------------------------------------------------------- | ------------------------ |
| 1     | npm PMO bundle | `@mango/pmo@1.2.4` -> Nexus npm hosted                   | `PUBLISHED_AND_VERIFIED` |
| 2     | npm CLI        | `@mango/cli@1.0.74` -> Nexus npm hosted                  | `PUBLISHED_AND_VERIFIED` |
| 3     | GitHub Release | `v2026.07.14-pmo-1.2.4-cli-1.0.74-ci-fast-gates-release` | `PUBLISHED`              |

### Verification

- `node --test mango-pmo/tests/pmo-check-scope.test.mjs mango-pmo/tests/branch-protection-policy.test.mjs`
- `node --test mango-ui/packages/mango-cli/tests/generated-backend-gate-contract.test.mjs`
- `MANGO_BACKEND_GATE_VERSION=1.0.18 node mango-ui/packages/mango-cli/scripts/check-generated-backend-gate.mjs`
- `node mango-ui/packages/mango-cli/scripts/check-cli.mjs`
- Workflow YAML parsing, PMO package build/check, baseline sync, governance intent, and live branch-protection read-back.
- PR contract checks completed in 6-7 seconds; release-pipeline-only PR #488 completed the aggregate code gate in about 42 seconds while unrelated Java and PMO jobs were skipped.
- `@mango/pmo@1.2.4` and `@mango/cli@1.0.74` were verified from both `npm-hosted` and `npm-group`, followed by a clean joint install from `npm-group`.

## v2026.07.14-maven-1.0.18-pmo-1.2.3-cli-1.0.73-release - 2026-07-14

### Fixed

- Fix [Issue #480](https://github.com/HardyDou/mango/issues/480): a clean PR runner now installs the directly changed Maven modules' upstream SNAPSHOT prerequisites before the partial quality gate. The quality gate itself remains limited to directly changed modules and does not use `-am` or `-amd`.
- Fix [Issue #481](https://github.com/HardyDou/mango/issues/481): nested PMD, Checkstyle, and SpotBugs invocations from `mango:check` exclude the architecture-verification aggregator while the outer architecture gate remains enabled.
- Publish the matching scope classifier, governance guard, generated GitHub/Gitea workflow baseline, PMO bundle, and CLI release lock together so business repositories do not need local workarounds.

### Upgrade Notes

1. Publish and verify the non-app Mango Maven `1.0.18` batch first.
2. Install `@mango/cli@1.0.73` only after `@mango/pmo@1.2.3` and the CLI both resolve from `npm-group`.
3. Run `mango pmo upgrade --project-dir . --to 1.2.3`, synchronize the repository-host workflow, and upgrade the business backend's `<mango.version>` to `1.0.18`.
4. Existing PRs blocked by #480 or #481 should update to this release batch and rerun the required check once; unchanged failed runs must not be repeatedly retried.

### Published Packages

| Order | Target                                | Version / destination                                   | Pre-release status       |
| ----- | ------------------------------------- | ------------------------------------------------------- | ------------------------ |
| 1     | Maven non-app backend and docs bundle | `io.mango:*:1.0.18` -> Nexus Maven hosted               | `PUBLISHED_AND_VERIFIED` |
| 2     | npm PMO bundle                        | `@mango/pmo@1.2.3` -> Nexus npm hosted                  | `PUBLISHED_AND_VERIFIED` |
| 3     | npm CLI                               | `@mango/cli@1.0.73` -> Nexus npm hosted                 | `PUBLISHED_AND_VERIFIED` |
| 4     | GitHub Release                        | `v2026.07.14-maven-1.0.18-pmo-1.2.3-cli-1.0.73-release` | `PUBLISHED`              |

### Verification

- `node --test mango-pmo/tests/pmo-check-scope.test.mjs`
- `mvn -q -f mango/pom.xml -pl mango-tools/mango-maven-plugin verify`
- Clean local Maven repository: prerequisite `-am install` followed by a direct-module partial quality gate completed with `BUILD SUCCESS`.
- GitHub implementation PR [#483](https://github.com/HardyDou/mango/pull/483) passed `PMO Documentation Checks / pmo-doc-check` before merge.
- GitHub Maven release run `29306733668` completed through Jenkins #13 in 2m47s; `mango-parent` and the 121 MB `mango-docs-bundle` resolve from `maven-public`.
- `@mango/pmo@1.2.3` and `@mango/cli@1.0.73` were verified from both `npm-hosted` and `npm-group`, followed by a clean joint install from `npm-group`.

## v2026.07.14-pmo-1.2.2-cli-1.0.72-release - 2026-07-14

### Changed

- Fix [Issue #470](https://github.com/HardyDou/mango/issues/470): standard `pmo-doc-check` now reads repository-relative backend, frontend, and business-document roots from `mango.config.json.paths` instead of assuming `backend/`, `frontend/`, and `business-docs/`.
- Resolve the configured backend POM and directly changed Maven modules from the same path configuration; an invalid configured backend path now fails closed instead of producing a green check that skipped Java.
- Publish equivalent GitHub and Gitea workflow templates with the stable `PMO Documentation Checks / pmo-doc-check` identity. Partial backend checks remain limited to directly modified modules without `-am` or `-amd` and use the no-new-violations gate against the PR base.
- Reuse the existing explicit architecture-prerequisite build for distribution-only and governance checks so a clean GitHub runner has `mango-common` and the current gate plugin before generated-backend acceptance; no new workflow step or Reactor expansion is added.
- Make `scripts/publish-maven-batch.sh --all-non-app` publish the committed `mango-docs/**` tree as `io.mango:mango-docs-bundle:<version>` in the same Maven batch. The release no longer depends on a separate manual `deploy:deploy-file` step.

### Upgrade Notes

1. Install `@mango/cli@1.0.72` after both it and `@mango/pmo@1.2.2` resolve from `npm-group`; Mango Maven remains `1.0.17`.
2. In a historical business repository, set the real roots once, for example `"paths": { "backend": "business-backend", "frontend": "frontend", "businessDocs": "business-docs" }`.
3. Run `mango pmo upgrade --project-dir . --to 1.2.2`, then synchronize the standard `.gitea/workflows/pmo-doc-check.yml` or `.github/workflows/pmo-doc-check.yml` for the hosting platform.
4. Configure `PMO Documentation Checks / pmo-doc-check` as a required check in the business repository. This is repository-host configuration, not part of the Mango package release.

### Published Packages

| Order | Target         | Version / destination                                                                | Status                   |
| ----- | -------------- | ------------------------------------------------------------------------------------ | ------------------------ |
| 1     | npm PMO bundle | `@mango/pmo@1.2.2` -> `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`  | `PUBLISHED_AND_VERIFIED` |
| 2     | npm CLI        | `@mango/cli@1.0.72` -> `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/` | `PUBLISHED_AND_VERIFIED` |
| 3     | GitHub Release | `v2026.07.14-pmo-1.2.2-cli-1.0.72-release`                                           | `PUBLISHED`              |

### Verification

- `node --test mango-pmo/tests/pmo-check-scope.test.mjs mango-pmo/tests/publish-maven-batch.test.mjs`
- `pnpm -C mango-ui --filter @mango/pmo build && pnpm -C mango-ui --filter @mango/pmo check`
- `node mango-ui/packages/mango-cli/scripts/check-release-versions.mjs`
- `node mango-ui/packages/mango-cli/scripts/check-cli.mjs`
- `node --test mango-ui/packages/mango-cli/tests/*.test.mjs`
- `node mango-business-starter/scripts/sync-pmo-baseline.mjs --check`
- Required implementation PR check `pmo-doc-check` passed in 7m07s; the release-record check passed in 1m00s.
- The release state manifest completed all 17 fixed states at `2026-07-14T02:41:08.818Z`; Maven and the versioned docs snapshot were explicitly not applicable for this npm-only release.
- Fresh `npm-group` reads and a clean install verified `@mango/pmo@1.2.2` and `@mango/cli@1.0.72`; immutable coordinates and checksums are recorded in `mango-docs/evidence/governance/release-v2026.07.14-pmo-1.2.2-cli-1.0.72-release.json`.

## v2026.07.14-pmo-1.2.1-cli-1.0.71-release - 2026-07-14

### Fixed

- Fix [Issue #464](https://github.com/HardyDou/mango/issues/464): `pnpm publish` normalized three PMO tool files to `0644` while the bundle manifest declared `0755`, causing business-project PMO upgrades to fail integrity verification.
- Declare every manifest-owned executable through `publishConfig.executableFiles` so the PMO tarball preserves executable modes without weakening the bundle contract.
- Run a real `pnpm pack` before publication and verify each packed baseline/plugin file's hash, size, and mode against the generated manifest.
- Extend post-publication verification to reject a downloaded PMO tarball whose file mode differs from its manifest, with a regression test covering the exact `0755` to `0644` failure.

### Upgrade Notes

1. Install `@mango/cli@1.0.71` from `npm-group` only after `@mango/pmo@1.2.1` and the CLI both resolve at their exact versions.
2. Run `mango pmo upgrade --project-dir . --to 1.2.1 --dry-run`, review the plan, then run the upgrade and `mango pmo check --project-dir . --locked`.
3. Do not use `@mango/pmo@1.2.0` / `@mango/cli@1.0.70` for business upgrades. Those immutable artifacts remain historical evidence of the packaging defect.
4. Mango Maven remains `1.0.17`; this patch does not require a backend dependency upgrade.

### Published Packages

| Order | Target         | Version / destination                                                                | Status                   |
| ----- | -------------- | ------------------------------------------------------------------------------------ | ------------------------ |
| 1     | npm PMO bundle | `@mango/pmo@1.2.1` -> `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`  | `PUBLISHED_AND_VERIFIED` |
| 2     | npm CLI        | `@mango/cli@1.0.71` -> `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/` | `PUBLISHED_AND_VERIFIED` |
| 3     | GitHub Release | `v2026.07.14-pmo-1.2.1-cli-1.0.71-release`                                           | `PUBLISHED`              |

### Verification

- `pnpm -C mango-ui --filter @mango/pmo build`
- `pnpm -C mango-ui --filter @mango/pmo check`
- `node --test mango-ui/packages/mango-cli/tests/pmo-bundle.test.mjs`
- `node mango-ui/scripts/publish-package.mjs --verify-pmo-package-root=<extracted-package-root>` rejects the historical `@mango/pmo@1.2.0` tarball because its executable mode differs from the manifest.
- Business consumer dry-run against `/Users/hardy/Work/Yunxin/business-system-mango-pmo-1.2.0`: local `@mango/cli@1.0.71` / `@mango/pmo@1.2.1` tarballs produced `add: 99, update: 36, delete: 0, skip: 30, warn: 0`; the business worktree remained unchanged.
- Required PR check `pmo-doc-check` passed in 7m08s; the release state manifest completed all 17 fixed states at `2026-07-14T00:47:54.581Z`.
- A fresh `npm-group` download preserved `0755` for all three governed tools and passed package-root verification; a clean registry install repeated the business dry-run with `warn: 0` and no worktree changes.
- Immutable coordinates, checksums, recovery facts, and consumer evidence are recorded in `mango-docs/evidence/governance/release-v2026.07.14-pmo-1.2.1-cli-1.0.71-release.json`.

## v2026.07.13-maven-1.0.17-pmo-1.2.0-cli-1.0.70-release - 2026-07-13

### Changed

- Replace keyword/line-count risk grading with two explicit assessments: requirement impact and solution risk. The final L0-L3 level is their maximum; BRD/SRS hold impact pre-assessments, TDD fixes the final level, and Plan inherits it without downgrade.
- Add a required PR contract for the selected `STATIC/UNIT/API/UI` set, why it proves the acceptance outcome, and concrete reasons for every skipped type. A behavior-neutral button-position change can remain L0 with static review and a targeted screenshot; backend L3 work without a browser entry is not forced to add UI.
- Add machine gates and regression cases for risk maximum calculation, lifecycle risk escalation/no-downgrade, same requirement with different solution risks, one-line tenant changes, backend-only L3, and real transaction/tenant evidence.
- Keep `PMO Documentation Checks / pmo-doc-check` stable while classifying its internal work by changed paths. Frontend/docs/PMO-only changes skip Java; ordinary backend quality gates select only directly changed Maven modules and do not use `-am` or `-amd`. Dependency builds and consumer compatibility remain separate verification concerns.
- Keep architecture-tool build preparation separate from the quality gate: a clean runner explicitly installs the `mango-parent`, `mango-common`, and `mango-tools` prerequisite projects before testing the two gate modules, without expanding either build or quality scope through `-am` or `-amd`.
- Move the 212-module historical architecture inventory exclusively to the scheduled/manual `Mango Architecture Debt Inventory` workflow. Root/parent POM, architecture rule/plugin, debt baseline, or gate workflow changes use governance mode in PRs: current gate unit tests, baseline-only anti-increase validation, POM validation, and generated-business-backend acceptance replace a repeated full Reactor scan.
- Make generated business projects default to the HTTPS Nexus endpoint, while GitHub generated-backend acceptance uses only explicitly built local Mango artifacts and never connects to the internal Nexus.
- Adopt the PMO 1.2.0 / Mango Maven 1.0.17 rule expansion's 9,182 detected findings as an explicitly approved historical budget from a complete 212-module report. The schema-v4 budget records every module independently; subsequent budgets may only decrease and cannot move debt between modules. The base-bound acceptance remains inert audit evidence after merge and cannot authorize a later increase.
- Remove hidden `-am` expansion from the Maven quality plugin's delegated PMD, Checkstyle, and SpotBugs commands, and ship the same direct-module behavior through Mango Maven `1.0.17`, `@mango/pmo@1.2.0`, and `@mango/cli@1.0.70`.

### Upgrade Notes

1. Publish and verify the non-app Mango Maven `1.0.17` batch before publishing the npm packages; then install `@mango/cli@1.0.70` from `npm-group` after all target packages are visible.
2. Run `mango pmo upgrade --project-dir . --to 1.2.0`, then `mango pmo check --project-dir . --locked` in each business repository.
3. Fill the generated PR template's requirement impact, solution risk, final maximum, selected verification, sufficiency, and skipped-type reasons. Editing the PR body retriggers the required check.
4. Upgrade business backends to Mango Maven `1.0.17`; `1.0.16` still expands delegated static-analysis commands with `-am` and cannot provide the direct-module quality-gate contract.
5. Existing historical debt remains non-blocking for unrelated changes. Use the full inventory workflow before writing a global or per-module reduced debt budget.

### Published Packages

The release state machine completed the following target batch. Its 2026-07-13 verifier checked content hashes and sizes but omitted file modes; Issue #464 later invalidated the PMO/CLI upgrade pair, which is superseded by `@mango/pmo@1.2.1` / `@mango/cli@1.0.71`.

| Order | Target                      | Version / destination                                                                | Status                            |
| ----- | --------------------------- | ------------------------------------------------------------------------------------ | --------------------------------- |
| 1     | Maven non-app backend batch | `io.mango:*:1.0.17` -> Nexus Maven hosted                                            | `PUBLISHED_AND_VERIFIED`          |
| 2     | npm PMO bundle              | `@mango/pmo@1.2.0` -> `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`  | `PUBLISHED; SUPERSEDED_BY_1.2.1`  |
| 3     | npm CLI                     | `@mango/cli@1.0.70` -> `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/` | `PUBLISHED; SUPERSEDED_BY_1.0.71` |
| 4     | GitHub Release              | `v2026.07.13-maven-1.0.17-pmo-1.2.0-cli-1.0.70-release`                              | `PUBLISHED`                       |

### Verification

- `node --test mango-pmo/tests/document-contract/document-contract.test.mjs mango-pmo/tests/pmo-check-scope.test.mjs mango-pmo/tests/risk-verification.test.mjs`
- `node mango-pmo/tests/skills/check-skill-evals.mjs`
- `node mango-pmo/tools/check-governance-intent.mjs`
- Direct-module Maven gate verification passed without `-am` or `-amd`: the Reactor contained only `mango-system-core` and `mango-architecture-verification`, completed in 18.286s, and delegated PMD, Checkstyle, and SpotBugs commands contained neither expansion flag.
- `node mango-ui/packages/mango-pmo/scripts/build-package.mjs`
- `node mango-ui/packages/mango-pmo/scripts/check-package.mjs`
- `node mango-ui/packages/mango-cli/scripts/check-release-versions.mjs`
- `node mango-ui/packages/mango-cli/scripts/check-cli.mjs`
- `node --test mango-ui/packages/mango-cli/tests/*.test.mjs`
- `node mango-business-starter/scripts/sync-pmo-baseline.mjs --check`
- Unified release manifest completed all 17 fixed states. The private Maven consume repository resolved 122 published coordinates, and the private npm consume repository resolved both exact package versions.
- Generated backend acceptance passed against Mango Maven `1.0.17`; a clean install of `@mango/cli@1.0.70` from `npm-group` exposed Mango Maven `1.0.17` as its default.
- Latest and versioned documentation endpoints returned HTTP 200. Detailed immutable-attempt and consumer evidence is recorded in `mango-docs/evidence/governance/release-v2026.07.13-maven-1.0.17-pmo-1.2.0-cli-1.0.70-release.json`.

## v2026.07.13-pmo-1.1.1-cli-1.0.69-release - 2026-07-13

### Changed

- Fix `mango release repair` so a pending immutable state with no prior attempt executes its first reviewed publish adapter instead of verify-only.
- Preserve immutable safety after an attempt: Maven, npm, tag, GitHub Release, and documentation snapshot recovery still requires `{ "kind": "verify-existing" }` and cannot republish an already attempted artifact.
- Fix `scripts/publish-maven-batch.sh --all-non-app` so `mango-architecture-verification` is flattened and deployed as a POM without running its full-Reactor verify phase inside the app-excluded release Reactor.
- Fix the architecture-debt base-ref reader so committed budgets larger than Node's default child-process buffer remain comparable in CI; the current 1.4 MiB, 9,038-item baseline now completes without `ENOBUFS`.
- Publish the matching PMO rule, Release Skill, boundary eval, CLI test, Maven dry-run test, README instructions, and release evidence together.

### Upgrade Notes

1. Install `@mango/cli@1.0.69` from `npm-group`.
2. Run `mango pmo upgrade --project-dir . --to 1.1.1`, then `mango pmo check --project-dir . --locked` in each business repository.
3. Keep the backend on Mango Maven `1.0.16`; this patch does not change Java runtime artifacts.
4. For an existing release manifest, use `repair` only after inspecting the failed state's `attempts`, `immutableAttempted`, evidence, and registry facts.

### Published Packages

The following repair batch was published once and re-resolved through the consume repository by the completed release manifest.

| Order | Target         | Version / destination                                                                | Status      |
| ----- | -------------- | ------------------------------------------------------------------------------------ | ----------- |
| 1     | npm PMO bundle | `@mango/pmo@1.1.1` -> `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`  | `PUBLISHED` |
| 2     | npm CLI        | `@mango/cli@1.0.69` -> `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/` | `PUBLISHED` |
| 3     | GitHub Release | `v2026.07.13-pmo-1.1.1-cli-1.0.69-release`                                           | `PUBLISHED` |

### Verification

- `node --test mango-ui/packages/mango-cli/tests/release-command.test.mjs`
- `node --test mango-pmo/tests/publish-maven-batch.test.mjs`
- `node --test mango-pmo/tests/architecture-debt-budget.test.mjs`
- `node mango-pmo/tools/check-architecture-debt-budget.mjs --base-ref fb7473ea2b93d49073a9a43cf3118558d9ae358d`
- `node mango-pmo/tests/skills/check-skill-evals.mjs`
- `node mango-business-starter/scripts/sync-pmo-baseline.mjs --check`
- `node mango-ui/packages/mango-cli/scripts/check-release-versions.mjs`
- `pnpm -C mango-ui release:impact --base=origin/main --head=HEAD`
- Required PR check `pmo-doc-check`: PASS in 24m40s.
- Release manifest: complete at `2026-07-13T08:52:50.165Z`; all 17 states are `passed` or reasoned `not_applicable`.
- PMO/CLI hosted and consume-registry tarball verification: PASS; published integrities are recorded in `mango-docs/evidence/governance/release-v2026.07.13-pmo-1.1.1-cli-1.0.69-release.json`.

## v2026.07.13-maven-1.0.16-pmo-cli-release - 2026-07-13

### Changed

- Published the Java/Spring architecture enforcement and `MangoTypedCrudService` first as the complete non-app Mango Maven backend batch `1.0.16`; `1.0.15` already resolves from Nexus but cannot parse the new global Entity manifest contract and must not be reused.
- Published `@mango/pmo@1.1.0` second with the reproducible PMO bundle, document contracts, lifecycle checkers, dedicated agents, project Skills, and package-root Codex plugin projection.
- Published `@mango/cli@1.0.68` last, with exact dependencies on `@mango/pmo@1.1.0` and Mango Maven backend `1.0.16` so generated business modules never reference an incompatible Java contract.
- Use the new `mango release publish/status/verify/repair/registry doctor` state machine as the batch owner; registry roles are explicit, verification can run without republishing, and every state persists a non-empty auditable reason.
- Require schema-v2 release evidence for every applicable terminal state, revalidate required-state applicability, and restrict immutable repair to `{kind: verify-existing}` backed by the existing verify adapter; `not_applicable` records a reason and decision time without fabricating a command.
- Enforce Spring Service registration: business `XxxService implements IXxxService` uses `@Service`, replaceable framework defaults use starter `@Bean + @ConditionalOnMissingBean`, and direct construction or mutable static Service Locator patterns are rejected.
- Track the 9,038-item full-Reactor architecture inventory with schema-v2 module-aware reports and a schema-v4 budget across 212 Maven modules; Maven subtracts only base-SHA identities while CI compares base, PR, current and per-module aggregates so unchanged debt does not block new work, replacements and cross-module moves still fail, and each module can only ratchet downward.
- Support an executable `single-owner` branch-protection mode for repositories where the sole Owner authors PRs: zero impossible self-approval requirements, unchanged strict `pmo-doc-check`, resolved conversations, administrator enforcement, and force-push/deletion protection; retain `multi-maintainer` for independent Code Owner approval.
- Published the package, template, checker, workflow, capability documentation, Maven/npm artifacts, GitHub Release, Latest docs, and versioned snapshot as one verified batch.

### Upgrade Notes

1. Upgrade an existing business backend to `<mango.version>1.0.16</mango.version>` only after the complete Maven batch is available from `maven-releases` and a clean consumer can resolve it; do not use the already-published incompatible `1.0.15` plugin with this template batch.
2. Install or upgrade the CLI with `npm install -g @mango/cli@1.0.68 --registry http://nexus.inner.yunxinbaokeji.com/repository/npm-group/` only after both npm packages are visible through `npm-group`.
3. In each business repository, run `mango pmo upgrade --project-dir . --to 1.1.0`, then `mango pmo check --project-dir . --locked` and review the project-owned Skills under `.agents/skills`.
4. Migrate CRUD services to `MangoTypedCrudService<Entity, CreateCommand, UpdateCommand, PageQuery, VO, Long>` and keep the implementation on `MangoCrudServiceImpl<Mapper, Entity>`; migrate Controllers to explicit `XxxApi` adapters before running Maven `verify`.
5. `mango pmo sync` repairs the version recorded in `business-pmo/pmo-lock.json`; it does not select a newer PMO version. `rollback` only restores a verified local backup.
6. Project Skill synchronization does not install or modify a user-level Codex plugin. User-profile plugin installation remains a separate explicit operation against the published `@mango/pmo` package.
7. For historical architecture cleanup, run one complete Reactor scan, query with `check-architecture-debt-budget.mjs --module <moduleKey|artifactId>`, write only verified reductions with `--module ... --write`, then run the global `--base-ref` check before submission.

### Published Packages

The following targets were published and re-resolved through their consume repositories by the completed release manifest.

| Order | Target                                       | Version / destination                                                                | Status      |
| ----- | -------------------------------------------- | ------------------------------------------------------------------------------------ | ----------- |
| 1     | Complete Mango backend non-app Maven reactor | `1.0.16` -> `http://nexus.inner.yunxinbaokeji.com/repository/maven-releases/`        | `PUBLISHED` |
| 2     | npm PMO bundle                               | `@mango/pmo@1.1.0` -> `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`  | `PUBLISHED` |
| 3     | npm CLI                                      | `@mango/cli@1.0.68` -> `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/` | `PUBLISHED` |
| 4     | Versioned Mango Docs snapshot                | `v2026.07.13-maven-1.0.16-pmo-cli-release` -> GitHub Pages                           | `PUBLISHED` |
| 5     | GitHub Release                               | release notes containing this dependency order and upgrade procedure                 | `PUBLISHED` |

### Verification

Release-candidate checks and final repository/consumer verification completed:

- `node mango-ui/packages/mango-pmo/scripts/build-package.mjs`
- `node mango-ui/packages/mango-pmo/scripts/check-package.mjs`
- `node --test mango-ui/packages/mango-cli/tests/pmo-bundle.test.mjs`
- `node mango-ui/scripts/check-release-impact.mjs --self-test`
- `node --test mango-ui/packages/mango-cli/tests/release-command.test.mjs`
- `node --test mango-pmo/tests/architecture-debt-budget.test.mjs`
- `node mango-pmo/tools/check-architecture-debt-budget.mjs --base-ref "$(git merge-base HEAD origin/main)"`
- `node mango-pmo/tools/check-architecture-debt-budget.mjs --module mango-platform/mango-system`
- `node mango-pmo/tools/check-architecture-debt-budget.mjs --module mango-system-core`
- `node --test mango-pmo/tests/branch-protection-policy.test.mjs`
- `node mango-pmo/tools/check-governance-intent.mjs`
- `mvn -f mango/pom.xml -pl :mango-maven-plugin -am test -DskipTests=false`
- `MANGO_BACKEND_GATE_VERSION=1.0.0-SNAPSHOT node mango-ui/packages/mango-cli/scripts/check-generated-backend-gate.mjs`
- `npm pack --dry-run --json` from `mango-ui/packages/mango-pmo`
- `npm --prefix mango-docs run docs:snapshot -- v2026.07.13-maven-1.0.16-pmo-cli-release`
- `npm --prefix mango-docs run docs:build`

The completed release manifest records all 17 states as `passed`, including the complete Maven architecture suite, PMO lifecycle/document checks, template projection checks, package export and release-impact gates, Maven/npm consume-repository lookups, clean generated backend verification, GitHub Release, Latest docs, and the versioned documentation snapshot.

## v2026.07.11-maven-1.0.14-cli-release - 2026-07-11

### Changed

- Published the current `main` backend implementation forward as the complete non-app Maven reactor batch `1.0.14`.
- Published `@mango/cli@1.0.67` with `maven.mangoBackend` locked to `1.0.14`; the certified frontend npm package lock remains unchanged.
- No backend or frontend runtime source was reverted or replaced with an older implementation.

### Upgrade Notes

- Business backends should set `<mango.version>1.0.14</mango.version>` and refresh Maven dependencies as one platform batch.
- Install or upgrade the CLI with `npm install -g @mango/cli@1.0.67 --registry http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`.
- Frontend packages remain on the versions published by `v2026.07.11-npm-readme-forward-release`; no frontend package downgrade is required.

### Published Packages

- Maven: complete Mango backend non-app reactor artifacts at `1.0.14` to `http://nexus.inner.yunxinbaokeji.com/repository/maven-releases/`.
- npm: `@mango/cli@1.0.67` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- GitHub Release: `v2026.07.11-maven-1.0.14-cli-release`.

### Verification

- `scripts/publish-maven-batch.sh --all-non-app --release-version 1.0.14 --dry-run`
- `scripts/publish-maven-batch.sh --all-non-app --release-version 1.0.14`
- `pnpm -C mango-ui --filter @mango/cli test`
- `pnpm -C mango-ui publish:pkg cli --dry-run --release-tag=v2026.07.11-maven-1.0.14-cli-release`
- `pnpm -C mango-ui --filter @mango/cli run check:release-versions -- --check-registry --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`

## v2026.07.11-npm-readme-forward-release - 2026-07-11

### Changed

- Published a forward-only npm patch batch from the current `main` implementation. No runtime source was reverted.
- Included the corrected package READMEs for the development-center search panel entry, custom Admin Shell login route,
  file access baseline, responsive preview dialog, and `FilePreviewPanel.downloadPermission` migration.
- Advanced exact internal dependencies from `@mango/admin-pages@1.0.20` and `@mango/file@1.0.21` through the affected
  system, feature, Shell, admin aggregate, starter, and CLI release locks.

### Upgrade Notes

- Upgrade this batch together; do not mix the new `@mango/admin-pages` or `@mango/file` versions with aggregate packages
  from `v2026.07.11-npm-lock-sync-release`.
- Consumers of `FilePreviewPanel` must remove `downloadPermission`. Runtime behavior remains the current login-level file
  access model; file list, archive, delete, directory, storage, and settings management permissions remain unchanged.
- Install or upgrade the CLI with
  `npm install -g @mango/cli@1.0.66 --registry http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`.
- Generated backend projects remain on Mango Maven backend `1.0.13`.

### Published Packages

- npm: `@mango/admin-pages@1.0.20`
- npm: `@mango/file@1.0.21`
- npm: `@mango/system@1.0.19`
- npm: `@mango/calendar@1.0.21`
- npm: `@mango/cms@1.0.10`
- npm: `@mango/job@1.0.13`
- npm: `@mango/link@1.0.7`
- npm: `@mango/notice@1.0.22`
- npm: `@mango/numgen@1.0.21`
- npm: `@mango/payment@1.0.12`
- npm: `@mango/template@1.0.21`
- npm: `@mango/workflow@1.0.27`
- npm: `@mango/workflow-business-example@1.0.26`
- npm: `@mango/admin-shell@1.0.40`
- npm: `@mango/admin@1.0.45`
- npm: `@mango/cli@1.0.66`
- Registry: `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`
- GitHub Release: `v2026.07.11-npm-readme-forward-release`

### Verification

- `git diff --check`
- `pnpm -C mango-ui --filter @mango/cli run check:release-versions`
- `pnpm -C mango-ui release:impact --base=origin/main --head=HEAD`
- `pnpm -C mango-ui admin:styles:check`
- `pnpm -C mango-ui admin:module-styles:check`
- `node mango-pmo/tools/audit-module-readmes.mjs`
- `node mango-pmo/tools/audit-readme-source-facts.mjs`
- `pnpm -C mango-ui run package-consumer:typecheck -- --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`

## v2026.07.11-npm-lock-sync-release - 2026-07-11

### Changed

- Synchronized the Mango frontend npm release lock to the latest certified package batch, so new generated business
  projects and package consumers resolve a coherent set of `@mango/*` versions.
- `@mango/admin-shell@1.0.39` adds `login.component` so a business application can replace the default `/login` route
  while reusing Mango login flow configuration, and registers a development-center search panel example route.
- `@mango/admin-pages@1.0.19` registers the `demo/components/SearchPanelView` development-center page descriptor used
  by the Shell example route.
- `@mango/file@1.0.20` aligns the file management UI with the login-level file access baseline: upload, preview, and
  download actions no longer use the removed `file:files:upload`, `file:files:query`, or `file:files:download` UI
  permission gates. It also makes the file preview dialog responsive and removes the public
  `FilePreviewPanel.downloadPermission` prop.
- Updated starter frontend package templates to consume `@mango/admin@1.0.44`, `@mango/admin-pages@1.0.19`, and
  `@mango/common@1.0.16`.
- Hardened the packed consumer type gate for pnpm 11 by writing supported workspace overrides for local tarballs and
  carrying the approved dependency build-script allowlist into the temporary consumer workspace.

### Upgrade Notes

- Business frontends should upgrade Mango frontend packages as a batch. Do not mix the new aggregate packages with
  older `@mango/auth`, `@mango/admin-pages`, `@mango/file`, `@mango/system`, or workflow package versions.
- Install or upgrade the CLI with
  `npm install -g @mango/cli@1.0.65 --registry http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`.
- New generated business projects continue to use Mango Maven backend `1.0.13` and receive the npm lock batch below.
- Consumers of `FilePreviewPanel` must remove `downloadPermission`; download visibility and access are now determined
  by the component state and backend file access checks. File list, archive, delete, directory, storage, and settings
  management permissions remain unchanged.

### Published Packages

- npm: `@mango/admin@1.0.44`
- npm: `@mango/admin-pages@1.0.19`
- npm: `@mango/admin-shell@1.0.39`
- npm: `@mango/auth@1.0.15`
- npm: `@mango/calendar@1.0.20`
- npm: `@mango/cms@1.0.9`
- npm: `@mango/file@1.0.20`
- npm: `@mango/grid-layout@1.0.7`
- npm: `@mango/grid-widgets@1.0.13`
- npm: `@mango/home@1.0.5`
- npm: `@mango/job@1.0.12`
- npm: `@mango/link@1.0.6`
- npm: `@mango/notice@1.0.21`
- npm: `@mango/numgen@1.0.20`
- npm: `@mango/payment@1.0.11`
- npm: `@mango/rbac@1.0.13`
- npm: `@mango/site-shell@1.0.3`
- npm: `@mango/system@1.0.18`
- npm: `@mango/template@1.0.20`
- npm: `@mango/workflow@1.0.26`
- npm: `@mango/workflow-business-example@1.0.25`
- npm: `@mango/cli@1.0.65`
- Registry: `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`
- GitHub Release: `v2026.07.11-npm-lock-sync-release`

### Verification

- `git diff --check`
- `pnpm -C mango-ui --filter @mango/cli run check:release-versions`
- `pnpm -C mango-ui release:impact --base=origin/main --head=HEAD`
- `pnpm -C mango-ui admin:styles:check`
- `pnpm -C mango-ui admin:module-styles:check`
- `pnpm -C mango-ui --filter @mango/cli test`
- `pnpm -C mango-ui --filter @mango/file test`
- `pnpm -C mango-ui --filter @mango/workflow test`
- `pnpm -C mango-ui --filter @mango/admin-shell test`
- `pnpm -C mango-ui --filter @mango/workflow-business-example test`
- `pnpm -C mango-ui run package-consumer:typecheck -- --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`

## v2026.07.09-common-search-panel-form-layout-release - 2026-07-09

### Changed

- Released `@mango/common@1.0.16` with configurable `MangoSearchPanel` form layout defaults, including four columns per
  row, two collapsed rows, configurable label suffix, label alignment, form size, and bottom-centered icon-only expand
  or collapse control.
- Kept `MangoSearchPanel` shellless so business pages can place it inside their own card or page containers without
  duplicated background, border, shadow, or padding.

### Upgrade Notes

- Business frontends that use `MangoSearchPanel` should upgrade to `@mango/common@1.0.16`.
- Continue importing the component from `@mango/common` or `@mango/common/components/MangoSearchPanel/index.vue`.
- Continue importing styles through `@mango/common/style.css`.
- This is a single-package release for the common component package. It does not change backend API, database, menu,
  permission, tenant, Maven version, CLI templates, or admin package runtime behavior.

### Published Packages

- npm: `@mango/common@1.0.16` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- GitHub Release: `v2026.07.09-common-search-panel-form-layout-release`.

### Verification

- `git diff --check`
- `pnpm -C mango-ui admin:styles:check`
- `pnpm -C mango-ui admin:module-styles:check`
- `pnpm -C mango-ui --filter @mango/common build`
- `pnpm -C mango-ui --filter @mango/common exec vitest run components/MangoListPage/__tests__/MangoPageLayout.spec.ts`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/common --version=1.0.16 --tag=v2026.07.09-common-search-panel-form-layout-release`
- `pnpm -C mango-ui publish:pkg @mango/common --release-tag=v2026.07.09-common-search-panel-form-layout-release`
- `pnpm -C mango-ui release:verify-npm @mango/common --version=1.0.16`

## v2026.07.09-common-search-panel-shellless-release - 2026-07-09

### Changed

- Released `@mango/common@1.0.15` with the shellless `MangoSearchPanel` style so business pages can place the
  component inside their own card or page containers without duplicated background, border, shadow, or padding.
- Kept the fixed-column search layout, collapsed-field behavior, and bottom expand button from the current main branch.

### Upgrade Notes

- Business frontends that use `MangoSearchPanel` should upgrade to `@mango/common@1.0.15`.
- Continue importing the component from `@mango/common` or `@mango/common/components/MangoSearchPanel/index.vue`.
- Continue importing styles through `@mango/common/style.css`.
- This is a single-package release for the common component package. It does not change backend API, database, menu,
  permission, tenant, Maven version, CLI templates, or admin package runtime behavior.

### Published Packages

- npm: `@mango/common@1.0.15` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- GitHub Release: `v2026.07.09-common-search-panel-shellless-release`.

### Verification

- `git diff --check`
- `pnpm -C mango-ui admin:styles:check`
- `pnpm -C mango-ui admin:module-styles:check`
- `pnpm -C mango-ui --filter @mango/common build`
- `pnpm -C mango-ui --filter @mango/common exec vitest run components/MangoListPage/__tests__/MangoPageLayout.spec.ts`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/common --version=1.0.15 --tag=v2026.07.09-common-search-panel-shellless-release`
- `pnpm -C mango-ui publish:pkg @mango/common --release-tag=v2026.07.09-common-search-panel-shellless-release --skip-shared-gates`
- `pnpm -C mango-ui release:verify-npm @mango/common --version=1.0.15`

## v2026.07.09-auth-login-flow-1.0.14-release - 2026-07-09

### Changed

- 基于已合并的 `main` 分支发布 `@mango/auth@1.0.14`，方便业务系统从 Nexus 获取包含
  `useMangoLoginFlow` 的最新登录 Hook 包版本。

### Upgrade Notes

- 需要登录 Hook 的业务前端升级到 `@mango/auth@1.0.14`。
- Hook 引入方式保持为：`import { useMangoLoginFlow } from '@mango/auth';`。
- 使用包内登录页面时，样式仍通过 `@mango/auth/style.css` 引入。
- 本次为基于已合并主干的 auth 单包发布，不调整后端接口、数据库、菜单、权限、租户、Maven 版本、CLI 模板或 admin 包运行时行为。

### Published Packages

- npm: `@mango/auth@1.0.14` 发布到 `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`。
- GitHub Release: `v2026.07.09-auth-login-flow-1.0.14-release`。

### Verification

- `git diff --check`
- `pnpm -C mango-ui admin:styles:check`
- `pnpm -C mango-ui admin:module-styles:check`
- `pnpm -C mango-ui --filter @mango/auth build`
- `pnpm -C mango-ui package-consumer:typecheck -- --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/auth --version=1.0.14 --tag=v2026.07.09-auth-login-flow-1.0.14-release`
- `pnpm -C mango-ui publish:pkg @mango/auth --release-tag=v2026.07.09-auth-login-flow-1.0.14-release --skip-shared-gates`
- `pnpm -C mango-ui release:verify-npm @mango/auth --version=1.0.14`

## v2026.07.10-link-page-business-home-release - 2026-07-10

### Changed

- Published `@mango/link-page@1.0.4` with the business-home navigation page changes from the merged link-page work.
- Updated the generated project release lock so business frontends resolve `@mango/link-page@1.0.4` instead of the older
  `1.0.3` package.

### Upgrade Notes

- Business frontends that use `MangoLinkPage` should upgrade to `@mango/link-page@1.0.4`.
- Continue importing the page styles through `@mango/link-page/style.css`.
- This is a single-package frontend release. It does not change backend API, database, menu, permission, tenant,
  Maven version, or the workbench link-navigation widget.

### Published Packages

- npm: `@mango/link-page@1.0.4` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- GitHub Release: `v2026.07.10-link-page-business-home-release`.

### Verification

- `git diff --check`
- `pnpm -C mango-ui release:impact --base=origin/main --head=HEAD`
- `pnpm -C mango-ui --filter @mango/link-page build`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/link-page --version=1.0.4 --tag=v2026.07.10-link-page-business-home-release`
- `MANGO_SHARED_PUBLISH_GATES_PASSED=1 pnpm -C mango-ui publish:pkg @mango/link-page --release-tag=v2026.07.10-link-page-business-home-release --skip-shared-gates`
- `pnpm -C mango-ui release:verify-npm @mango/link-page --version=1.0.4`

## v2026.07.09-auth-login-flow-release - 2026-07-09

### New

- Published `@mango/auth@1.0.13` with the reusable `useMangoLoginFlow` hook for business systems that need to build
  custom login pages while reusing Mango login, tenant, WeCom login, forced password reset, token storage, user context,
  and safe redirect behavior.

### Changed

- Updated release tooling so npm and pnpm commands resolve correctly on Windows release machines.
- Added an npm tarball contract for `@mango/auth` to verify the published package exposes `useMangoLoginFlow`.

### Upgrade Notes

- Business frontends that need the login hook should upgrade to `@mango/auth@1.0.13`.
- Import the hook from `@mango/auth`: `import { useMangoLoginFlow } from '@mango/auth';`.
- Continue importing auth styles through `@mango/auth/style.css` when using package-provided pages.
- This is a single-package auth release. It does not change backend API, database, menu, permission, tenant, Maven
  version, CLI templates, or admin package runtime behavior.

### Published Packages

- npm: `@mango/auth@1.0.13` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- GitHub Release: `v2026.07.09-auth-login-flow-release`.

### Verification

- `git diff --check`
- `pnpm -C mango-ui admin:styles:check`
- `pnpm -C mango-ui admin:module-styles:check`
- `pnpm -C mango-ui --filter @mango/auth build`
- `pnpm -C mango-ui package-consumer:typecheck -- --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `node --check mango-ui/scripts/release-guard-utils.mjs`
- `node --check mango-ui/scripts/publish-package.mjs`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/auth --version=1.0.13 --tag=v2026.07.09-auth-login-flow-release`
- `pnpm -C mango-ui publish:pkg @mango/auth --release-tag=v2026.07.09-auth-login-flow-release --skip-shared-gates`
- `pnpm -C mango-ui release:verify-npm @mango/auth --version=1.0.13`

## v2026.07.08-admin-page-layout-release - 2026-07-08

### New

- Added `@mango/common` admin page skeleton components for business backend pages:
  `MangoListPage`, `MangoSearchPanel`, `MangoListPanel`, `MangoDetailPage`, `MangoFormPage`, and `MangoPageSection`.
- Added standard and compact admin page theme entries through `@mango/common/theme/admin-standard.css` and
  `@mango/common/theme/admin-compact.css`, so business projects can keep multiple admin page styles side by side.
- Added collapsible search panel behavior for generated list pages, including common-condition folding and right-aligned
  query/reset actions in the lower-right corner.

### Changed

- Updated generated business module list templates in `@mango/cli` and `mango-business-starter` to use the shared page
  skeleton instead of page-local custom layout classes.
- Updated frontend PMO rules so new list, detail, form, and search layouts are governed by shared framework components
  instead of business-specific page CSS.
- Advanced the certified frontend npm batch through `@mango/cli@1.0.64` while keeping the generated backend Maven lock
  on Mango Maven `1.0.13`.

### Upgrade Notes

- Business frontends should upgrade Mango npm packages as one batch using the versions listed below. Do not mix
  `@mango/common@1.0.13` with older admin packages that still depend on `@mango/common@1.0.12`.
- Generated or upgraded business projects should use `@mango/cli@1.0.64`; its release lock points to Mango Maven
  `1.0.13` and this npm package batch.
- Existing business pages can migrate incrementally by replacing custom page wrappers with `MangoListPage`,
  `MangoSearchPanel`, `MangoListPanel`, `MangoDetailPage`, and `MangoFormPage`. No backend API, database, menu,
  permission, tenant, or Maven dependency change is required for this release.

### Published Packages

- npm: `@mango/admin@1.0.43`, `@mango/admin-pages@1.0.18`, `@mango/admin-shell@1.0.38`,
  `@mango/auth@1.0.12`, `@mango/calendar@1.0.19`, `@mango/cms@1.0.8`, `@mango/common@1.0.13`,
  `@mango/file@1.0.19`, `@mango/grid-layout@1.0.6`, `@mango/grid-widgets@1.0.12`,
  `@mango/home@1.0.4`, `@mango/job@1.0.11`, `@mango/link@1.0.5`, `@mango/notice@1.0.20`,
  `@mango/numgen@1.0.19`, `@mango/payment@1.0.10`, `@mango/rbac@1.0.12`,
  `@mango/site-shell@1.0.2`, `@mango/system@1.0.17`, `@mango/template@1.0.19`,
  `@mango/workflow@1.0.25`, `@mango/workflow-business-example@1.0.24`, and `@mango/cli@1.0.64`
  to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- GitHub Release: `v2026.07.08-admin-page-layout-release`.

### Verification

- `git diff --check`
- `node mango-ui/scripts/check-release-impact.mjs --base=v2026.07.07-maven-1.0.13-menu-api-codes-release --head=HEAD`
- `cd mango-ui/packages/common && ../../node_modules/.bin/vite build && node ../../scripts/generate-package-types.mjs`
- `cd mango-ui/packages/common && ../../node_modules/.bin/vitest run components/MangoListPage/__tests__/MangoPageLayout.spec.ts`
- `node mango-ui/packages/mango-cli/scripts/check-cli.mjs`
- `node mango-ui/packages/mango-cli/scripts/check-release-versions.mjs`
- `node mango-ui/scripts/generate-package-styles.mjs --root mango-ui --manifest mango-ui/packages/admin/admin-modules.json --package mango-ui/packages/admin/package.json --out mango-ui/packages/admin/generated-package-styles.css --admin-manifest-out mango-ui/packages/admin/admin-packages.json --full-style-out mango-ui/packages/admin/style-full.css --full-entry-out mango-ui/packages/admin/src/full.ts --full-types-out mango-ui/packages/admin/src/full.d.ts --build-deps-script-out mango-ui/packages/admin/build-style-deps.mjs --check`
- `node mango-ui/scripts/check-admin-module-style-governance.mjs`
- `node mango-pmo/tools/audit-module-readmes.mjs`
- `node mango-pmo/tools/audit-readme-source-facts.mjs`
- `PR_BODY_FILE=.runtime/release-admin-page-layout-pr-body.md node mango-pmo/tools/check-capability-docs.mjs --base=v2026.07.07-maven-1.0.13-menu-api-codes-release --head=HEAD`
- `MANGO_SHARED_PUBLISH_GATES_PASSED=1 pnpm -C mango-ui publish:pkg <package> --release-tag=v2026.07.08-admin-page-layout-release --skip-shared-gates`
- `pnpm -C mango-ui release:verify-npm <package> --version=<version>`
- `gh release view v2026.07.08-admin-page-layout-release`

## v2026.07.07-maven-1.0.13-menu-api-codes-release - 2026-07-07

### Fixed

- Fixed menu/API permission coupling in Authorization. `menuCode` now controls menu visibility, while menu `apiCodes`
  provide the API permission codes granted with that menu.
- Fixed business approval authorization where workflow API permissions could expose workflow/risk menus to non-risk
  roles. Business menus can now carry required `workflow:*` API permissions without showing workflow parent menus.
- Fixed hidden baseline API permission grants for anonymous and logged-in users. File upload/preview/download and notice
  site-message baseline permissions are now injected through hidden `ROLE_ANONYMOUS` / `ROLE_LOGIN` menus without adding
  visible navigation.
- Fixed home/workflow widget permission states from the previous unreleased main changes so missing workflow page entries
  or API permissions show an inline access state instead of leading users into unavailable pages.

### Changed

- Added `authorization_menu.api_codes` and migration `V107__menu_api_codes.sql` to fold legacy menu/button permission
  nodes into parent menu API permissions and remove old button-menu role bindings.
- Updated `AUTH_MENU` resource usage: modules declare page-owned API permissions with `menus[].apiCodes` and no longer
  declare `permissions`, `permissionItems`, or `permissionCode` menu nodes.
- Updated RBAC menu management so operators edit menu API codes on the menu itself and role assignment only grants real
  menu nodes.
- Advanced generated business backend Maven lock to `1.0.13` through `@mango/cli@1.0.63`.

### Upgrade Notes

- Business backends should set `<mango.version>1.0.13</mango.version>` to consume the menu/API permission split and
  migration.
- Business modules should move any menu-owned API permissions from legacy `permissionItems`/button nodes to the owning
  menu `apiCodes` field.
- If a business page needs workflow, notice, file, or other platform API permissions without exposing that platform
  menu, put those API permission codes on the business menu's `apiCodes`.
- Anonymous and logged-in baseline APIs should be injected through hidden menus bound to `ROLE_ANONYMOUS` or
  `ROLE_LOGIN`; hidden menus do not render in the user menu tree.
- Generated or upgraded business projects should use `@mango/cli@1.0.63`; its release lock points to Mango Maven
  `1.0.13` and this npm package batch.

### Published Packages

- Maven: Mango backend platform non-app artifacts at `1.0.13` to
  `http://nexus.inner.yunxinbaokeji.com/repository/maven-releases/`.
- npm: `@mango/admin@1.0.42`, `@mango/admin-pages@1.0.17`, `@mango/admin-shell@1.0.37`,
  `@mango/calendar@1.0.18`, `@mango/cms@1.0.7`, `@mango/file@1.0.18`, `@mango/grid-widgets@1.0.11`,
  `@mango/home@1.0.3`, `@mango/job@1.0.10`, `@mango/link@1.0.4`, `@mango/link-openapi@1.0.2`,
  `@mango/link-page@1.0.3`, `@mango/notice@1.0.19`, `@mango/numgen@1.0.18`, `@mango/payment@1.0.9`,
  `@mango/rbac@1.0.11`, `@mango/system@1.0.16`, `@mango/template@1.0.18`, `@mango/workflow@1.0.24`,
  `@mango/workflow-business-example@1.0.23`, and `@mango/cli@1.0.63` to
  `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- GitHub Release: `v2026.07.07-maven-1.0.13-menu-api-codes-release`.

### Verification

- `git diff --check`
- `node mango-ui/scripts/check-release-impact.mjs --base=v2026.07.07-maven-1.0.12-flyway-bootstrap-release --head=HEAD`
- `mvn -pl mango-platform/mango-authorization/mango-authorization-core,mango-platform/mango-authorization/mango-authorization-starter,mango-platform/mango-authorization/mango-authorization-resource-access-starter,mango-platform/mango-file/mango-file-starter,mango-platform/mango-file-preview/mango-file-preview-starter,mango-platform/mango-notice/mango-notice-starter -am test -Dtest=AppModuleServiceImplIntegrationTest,SubjectAuthorityServiceImplIntegrationTest,MenuServiceImplIntegrationTest,MenuApiCodesBusinessScenarioIntegrationTest,RoleDataScopeServiceImplIntegrationTest,RoleServiceImplIntegrationTest,TenantMenuPackageBindingHandlerIntegrationTest,MenuBaselineTest,AuthMenuResourceHandlerTest,RolePermissionAuthorityContributorTest,ApiResourceAuthorizationManagerTest,FileControllerAccessModeTest,FilePreviewControllerAccessModeTest,NoticeControllerAccessModeTest -DfailIfNoTests=false -Dsurefire.failIfNoSpecifiedTests=false`
- `cd mango-ui/packages/common && ../../node_modules/.bin/vite build && node ../../scripts/generate-package-types.mjs`
- `cd mango-ui/packages/rbac && ../../node_modules/.bin/vite build && node ../../scripts/generate-package-types.mjs`
- `node mango-pmo/tools/audit-module-readmes.mjs`
- `node mango-pmo/tools/audit-readme-source-facts.mjs`
- `pnpm -C mango-ui --filter @mango/cli test`
- `pnpm -C mango-ui --filter @mango/cli run check:release-versions`
- `pnpm -C mango-ui -r --filter './packages/*' --filter '!@mango/cli' --if-present run build`
- `pnpm -C mango-ui package-exports:check`
- `scripts/publish-maven-batch.sh --all-non-app --release-version 1.0.13`
- `MANGO_SHARED_PUBLISH_GATES_PASSED=1 pnpm -C mango-ui publish:pkg <package> --release-tag=v2026.07.07-maven-1.0.13-menu-api-codes-release --skip-shared-gates`
- `pnpm -C mango-ui release:verify-npm <package> --version=<version>`
- `gh release view v2026.07.07-maven-1.0.13-menu-api-codes-release`
- `git diff --check`

## v2026.07.07-maven-1.0.12-flyway-bootstrap-release - 2026-07-07

### Fixed

- Fixed workflow clean-database bootstrap when `workflow_business_apply_current_task.claim_status`,
  `candidate_users`, and `candidate_groups` already exist from V1 and V4 is replayed by a new database.
- Fixed `mango-cms` Flyway migration V4 so standalone CMS migration no longer fails when authorization or resource
  tables are not present in the same schema.
- Fixed `mango-cms` demo media seed migrations so they skip file-backed cover/banner/ad delivery rows when
  `file_record` is absent, while still seeding CMS-owned site, category, navigation, and content records.
- Fixed generated full-preset business backend Flyway module declarations by adding the built-in modules included by
  `mango-admin-starter`: `resource`, `home`, `payment`, `link`, `grid-layout`, and `mango-cms`.

### Changed

- Advanced generated business backend Maven lock to `1.0.12` through `@mango/cli@1.0.62`.
- Kept Maven default release scope on non-app platform artifacts; `mango-app/**`, `app-*`, and `*-capability-app`
  deployment jars remain excluded unless explicitly requested with `--include-apps`.

### Upgrade Notes

- Business backends should set `<mango.version>1.0.12</mango.version>` to consume the workflow and CMS Flyway bootstrap
  fixes.
- Generated or upgraded business projects should use `@mango/cli@1.0.62`; its release lock points to Mango Maven
  `1.0.12`.
- Existing generated projects can update only `<mango.version>` to `1.0.12` if their frontend Mango package versions
  already match the current certified frontend batch.
- Existing databases with incomplete Flyway history still require environment-specific Flyway `repair`/baseline
  handling. This release fixes code-level clean bootstrap and cross-module optional table guards; it does not mutate
  historical `flyway_schema_history` state automatically.

### Published Packages

- Maven: Mango backend platform non-app artifacts at `1.0.12` to
  `http://nexus.inner.yunxinbaokeji.com/repository/maven-releases/`.
- npm: `@mango/cli@1.0.62` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- GitHub Release: `v2026.07.07-maven-1.0.12-flyway-bootstrap-release`.

### Verification

- MySQL clean `mango-cms` migrations V1-V10 without authorization, resource, or file tables.
- MySQL `mango-cms` V4 with minimal authorization/resource tables removes and disables only `cms:banner` menu entries.
- MySQL `mango-cms` V8/V9 with minimal `file_record` table seeds cover, `NEWS_HERO`, and about ad delivery rows.
- MySQL clean workflow migrations V1-V4.
- `mvn -f mango/pom.xml -pl mango-platform/mango-cms/mango-cms-core -am -DskipTests compile`
- `mvn -f mango/pom.xml -pl mango-platform/mango-workflow/mango-workflow-core -am -DskipTests compile`
- `pnpm -C mango-ui --filter @mango/cli test`
- `pnpm -C mango-ui --filter @mango/cli run check:release-versions`
- `scripts/publish-maven-batch.sh --all-non-app --release-version 1.0.12`
- `MANGO_SHARED_PUBLISH_GATES_PASSED=1 pnpm -C mango-ui publish:pkg @mango/cli --release-tag=v2026.07.07-maven-1.0.12-flyway-bootstrap-release --skip-shared-gates`
- `pnpm -C mango-ui release:verify-npm @mango/cli --version=1.0.62`
- `gh release view v2026.07.07-maven-1.0.12-flyway-bootstrap-release`
- `git diff --check`

## v2026.07.07-maven-1.0.10-resource-sync-release - 2026-07-07

### Fixed

- Fixed Resource Registry dependent-resource replay for AUTO declarations. When a resource type changes, handlers that
  depend on that type are replayed in the same sync round, so unchanged menu, subject-role, data-scope, org binding, and
  workflow declarations can reconcile against newly created dependencies.
- Fixed business menu role binding when `AUTH_MENU` declarations are processed before newly created `AUTH_ROLE`
  declarations in the same sync round. `AUTH_MENU` now declares its `AUTH_ROLE` dependency and participates in dependent
  replay.
- Fixed same-batch `ORG_UNIT` parent/child ordering for AUTO declarations, so child org units no longer run before a
  parent org unit declared in the same resource batch.

### Changed

- Updated Maven publishing scripts so the standard backend platform release uses a non-app reactor scope and blocks
  `mango-app/**` fat jar deployment artifacts unless `--include-apps` is explicitly requested.
- Documented the backend Maven release gate: use `scripts/publish-maven-batch.sh --all-non-app --release-version <version>`
  for full platform releases instead of raw full-reactor `mvn deploy`.

### Upgrade Notes

- Business backends should set `<mango.version>1.0.10</mango.version>` to consume the Resource Registry replay fix.
- Generated or upgraded business projects should use `@mango/cli@1.0.61`; its release lock points to Mango Maven
  `1.0.10` while keeping the certified frontend package batch from the `1.0.9` release.
- Existing environments that already bootstrapped with the old ordering bug may need one Resource Registry sync replay
  after upgrading if both the role and menu declarations are unchanged.
- Backend release operators must use `scripts/publish-maven-batch.sh --all-non-app --release-version 1.0.10` for the
  standard platform release. Do not run a raw full-reactor `mvn deploy`, because it publishes `app-*` fat jars.
- Bug-fix publishing should follow a release train by default. Only framework defects that block business bootstrap,
  permissions, data correctness, or production operation should be promoted as immediate hotfix releases.

### Published Packages

- Maven: Mango backend platform non-app artifacts at `1.0.10` to
  `http://nexus.inner.yunxinbaokeji.com/repository/maven-releases/`.
- npm: `@mango/cli@1.0.61` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- Docs: Mango Docs snapshot `v2026.07.07-maven-1.0.10-resource-sync-release` for GitHub Pages and Maven docs bundle
  `io.mango:mango-docs-bundle:1.0.10`.
- GitHub Release: `v2026.07.07-maven-1.0.10-resource-sync-release`.

### Verification

- `mvn -pl mango-platform/mango-resource/mango-resource-core,mango-platform/mango-authorization/mango-authorization-starter,mango-platform/mango-org/mango-org-starter -am -Dtest=ResourceRegistrySyncServiceIntegrationTest,AuthMenuResourceHandlerTest,OrgUnitResourceHandlerTest -Dsurefire.failIfNoSpecifiedTests=false test`
- `node mango-pmo/tools/audit-module-readmes.mjs`
- `node mango-pmo/tools/audit-readme-source-facts.mjs`
- `bash -n scripts/publish-maven-batch.sh && bash -n scripts/publish-maven-module.sh`
- `scripts/publish-maven-batch.sh --all-non-app --release-version 1.0.10 --skip-verify --dry-run`
- `scripts/publish-maven-batch.sh :mango-platform-app --release-version 1.0.10 --skip-verify --dry-run`
- `scripts/publish-maven-module.sh :mango-platform-app --release-version 1.0.10 --skip-verify --dry-run`
- `mvn -f mango/pom.xml -Drevision=1.0.10-SNAPSHOT -DskipTests -pl <all-non-app-module-paths> validate`
- `node mango-pmo/tools/check-pmo-preflight.mjs`
- `PR_BODY_FILE=/tmp/pr403-body.md node mango-pmo/tools/check-capability-docs.mjs --base origin/main --head HEAD`
- `pnpm -C mango-ui --filter @mango/cli test`
- `pnpm -C mango-ui --filter @mango/cli run check:release-versions`
- `npm --prefix mango-docs run docs:snapshot -- v2026.07.07-maven-1.0.10-resource-sync-release`
- `npm --prefix mango-docs run docs:build`
- `jar cf .runtime/mango-docs-bundle-1.0.10.jar -C .runtime/docs-bundle-1.0.10 .`
- `shasum -a 256 .runtime/mango-docs-bundle-1.0.10.jar`
- `scripts/publish-maven-batch.sh --all-non-app --release-version 1.0.10`
- `mvn deploy:deploy-file -DgroupId=io.mango -DartifactId=mango-docs-bundle -Dversion=1.0.10 -Dpackaging=jar -Dfile=.runtime/mango-docs-bundle-1.0.10.jar -Durl=http://nexus.inner.yunxinbaokeji.com/repository/maven-releases/ -DrepositoryId=maven-releases`
- `MANGO_SHARED_PUBLISH_GATES_PASSED=1 pnpm -C mango-ui publish:pkg @mango/cli --release-tag=v2026.07.07-maven-1.0.10-resource-sync-release --skip-shared-gates`
- `pnpm -C mango-ui release:verify-npm @mango/cli --version=1.0.61`
- `gh release view v2026.07.07-maven-1.0.10-resource-sync-release`
- `git diff --check`

## v2026.07.07-maven-1.0.9-api-contract-release - 2026-07-07

### New

- Exposed workflow business start, progress, task action, and event payload contracts through `mango-workflow-api`, so
  business modules can integrate workflow by depending on API beans instead of `mango-workflow-core` services.
- Added workflow task runtime API adapters for claim, complete, approve, reject, and current task/progress operations.
- Added workflow event API types and payload value objects so business code can subscribe to workflow events through the
  published API boundary.

### Changed

- Aligned platform controller and adapter dependencies across Auth, Authorization, Captcha, CMS, Payment, System, and
  Workflow so business-facing access goes through starter/API contracts rather than direct core service usage.
- Updated workflow frontend API typings and package metadata to match the new workflow business API contract batch.

### Upgrade Notes

- Business backends should set `<mango.version>1.0.9</mango.version>` to consume the API-boundary contract updates.
- Business workflow integrations must inject `WorkflowProcessApi` and `WorkflowTaskRuntimeApi`, and must stop depending
  on `io.mango.workflow.core.service.*` from business code.
- Workflow event consumers should use `WorkflowEventTypes` and `WorkflowEventPayloadVO` from `mango-workflow-api` rather
  than core event classes.
- Business frontends should upgrade Mango npm packages as one batch using the versions listed below. Do not mix
  `@mango/admin-shell`, `@mango/admin`, `@mango/workflow`, or `@mango/workflow-business-example` from this release with
  older admin packages.
- Generated or upgraded business projects should use `@mango/cli@1.0.60`; its release lock points to Mango Maven
  `1.0.9` and this npm package batch.
- Business developers can read version-matched docs from GitHub Pages at
  `/mango/versions/v2026.07.07-maven-1.0.9-api-contract-release/`, or run `mango docs pull` in a generated project to
  download `io.mango:mango-docs-bundle:1.0.9` into `.mango/docs/1.0.9`.

### Published Packages

- Maven: Mango backend platform artifacts at `1.0.9` to `http://nexus.inner.yunxinbaokeji.com/repository/maven-releases/`.
- npm: `@mango/admin-shell@1.0.36`, `@mango/admin@1.0.41`,
  `@mango/workflow-business-example@1.0.22`, `@mango/workflow@1.0.23`, and `@mango/cli@1.0.60` to
  `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- Docs: Mango Docs snapshot `v2026.07.07-maven-1.0.9-api-contract-release` for GitHub Pages and Maven docs bundle
  `io.mango:mango-docs-bundle:1.0.9`.
- GitHub Release: `v2026.07.07-maven-1.0.9-api-contract-release`.

### Verification

- `node mango-pmo/tools/pmo-preflight.mjs --role dev --phase release --task "发布最新版本 mango" --paths "mango,mango-ui,mango-pmo,mango-docs"`
- `pnpm -C mango-ui release:impact --base=v2026.07.04-maven-1.0.8-platform-release --head=HEAD`
- `mvn -f mango/pom.xml -pl mango-platform/mango-auth/mango-auth-starter,mango-platform/mango-authorization/mango-authorization-starter,mango-platform/mango-captcha/mango-captcha-starter,mango-platform/mango-cms/mango-cms-starter,mango-platform/mango-payment/mango-payment-starter,mango-platform/mango-system/mango-system-starter,mango-platform/mango-workflow/mango-workflow-starter -am -Dtest=AuthApiContractTest,AuthorizationApiContractTest,CaptchaControllerIntegrationTest,CmsControllerContractTest,PaymentDomainControllerContractTest,SystemApiContractTest,WorkflowApiControllerContractTest,WorkflowEventPublisherTest,WorkflowProcessServiceImplIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`
- `mvn -f mango/pom.xml -pl mango-platform/mango-workflow/mango-workflow-api,mango-platform/mango-workflow/mango-workflow-core,mango-platform/mango-workflow/mango-workflow-starter,mango-platform/mango-workflow/mango-workflow-starter-remote -am -DskipTests compile`
- `pnpm -C mango-ui --filter @mango/workflow test`
- `pnpm -C mango-ui --filter @mango/workflow build`
- `pnpm -C mango-ui --filter @mango/workflow-business-example test`
- `pnpm -C mango-ui --filter @mango/workflow-business-example build`
- `pnpm -C mango-ui --filter @mango/admin-shell build`
- `pnpm -C mango-ui --filter @mango/admin build`
- `pnpm -C mango-ui --filter @mango/cli test`
- `pnpm -C mango-ui --filter @mango/cli run check:release-versions`
- `pnpm -C mango-ui package-exports:check`
- `pnpm -C mango-ui admin:styles:check`
- `pnpm -C mango-ui package-consumer:typecheck -- --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `npm --prefix mango-docs run docs:snapshot -- v2026.07.07-maven-1.0.9-api-contract-release`
- `npm --prefix mango-docs run docs:build`
- `jar cf .runtime/mango-docs-bundle-1.0.9.jar -C .runtime/docs-bundle-1.0.9 .`
- `shasum -a 256 .runtime/mango-docs-bundle-1.0.9.jar`
- `PR_BODY_FILE=.runtime/release-pr-body.md node mango-pmo/tools/check-capability-docs.mjs --base v2026.07.04-maven-1.0.8-platform-release --head HEAD`
- `node mango-pmo/tools/check-business-guides.mjs`
- `node mango-pmo/tools/audit-module-readmes.mjs`
- `node mango-pmo/tools/audit-readme-source-facts.mjs`
- `mvn -f mango/pom.xml -Drevision=1.0.9 -DskipTests deploy`
- `mvn deploy:deploy-file -DgroupId=io.mango -DartifactId=mango-docs-bundle -Dversion=1.0.9 -Dpackaging=jar -Dfile=.runtime/mango-docs-bundle-1.0.9.jar -Durl=http://nexus.inner.yunxinbaokeji.com/repository/maven-releases/ -DrepositoryId=maven-releases`
- `MANGO_SHARED_PUBLISH_GATES_PASSED=1 pnpm -C mango-ui publish:pkg <package> --release-tag=v2026.07.07-maven-1.0.9-api-contract-release --skip-shared-gates`
- `pnpm -C mango-ui release:verify-npm <package> --version=<version>`
- `gh release view v2026.07.07-maven-1.0.9-api-contract-release`
- `git diff --check`

## v2026.07.04-maven-1.0.8-platform-release - 2026-07-04

### New

- Added file service PDF merge support for Issue #382. Backends can call `FileApi.mergeToPdf(...)` or
  `POST /file/files/merge-pdf` to combine existing file IDs into a new PDF file record in entry order.
- Added an ImageIO/PDFBox PNG/JPEG to PDF converter in `mango-infra-fileproc`, so mobile photo upload scenarios can
  generate mergeable PDF pages without depending on Aspose.Imaging reflection behavior on Java 21.
- Added structured site-message actions for Notice. Senders can attach domain action targets, the message center can
  execute or complete actions, and action requests are tracked through the Notice API and persistence model.
- Added homepage management follow-up APIs and admin UI support for batch selection, preview, edit, delete, user
  selector filtering, and editing published pages without changing the currently effective version until republished.

### Changed

- Simplified file upload/query `FileRecordVO` JSON responses. Business callers now use `previewUrl` for original file
  preview and `downloadUrl` for download; storage object fields, `url`, and storage public-access details are hidden
  from these record responses.
- Simplified frontend `@mango/file` `FileRecord` typing and file list UI. Storage type, bucket/object path, `url`, and
  `direct*` access fields are no longer part of the public file record contract.
- Updated Notice frontend message detail and message-center rendering to use structured action metadata instead of
  free-form action assumptions.
- Updated home management screens to use page-level editing and list operations instead of dialog-only editing for
  complex homepage content.

### Upgrade Notes

- Business backends should set `<mango.version>1.0.8</mango.version>` to consume the file PDF merge, Notice action, and
  homepage management follow-up APIs.
- Business frontends should upgrade Mango npm packages as one batch using the versions listed below. Do not mix
  `@mango/admin-shell`, `@mango/home`, `@mango/notice`, or `@mango/file` from this release with older admin packages.
- Generated or upgraded business projects should use `@mango/cli@1.0.59`; its release lock points to Mango Maven
  `1.0.8` and this npm package batch.
- The first PDF merge version only accepts `targetFormat=PDF`; Word output is intentionally out of scope.
- PDF merge source files must be current-tenant visible and completed. Supported source formats are PDF, JPG/JPEG, PNG,
  TIFF, DOC, and DOCX.
- `mango.fileproc.convert.image-to-pdf-enabled=true` is enabled by default. Set it to `false` only when a project
  intentionally wants image-to-PDF conversion to fall through to another custom provider.
- Business code should persist only file IDs. Do not depend on `url`, `directPreviewUrl`, `directDownloadUrl`, bucket,
  or object name fields from upload/page/detail responses. Office/document preview components should load preview
  metadata by file ID and use `documentPreviewUrl` instead of treating `FileRecordVO.previewUrl` as a document-preview
  service URL.
- Frontend callers using `FileRecord` should read `previewUrl` for preview actions and `downloadUrl` for download
  actions. Storage-layer diagnostics belong to storage configuration/admin APIs, not the business file record.
- Notice senders that need message-center actions should populate structured `actions`, `subjects`, and `targets` on
  `SendNoticeCommand` instead of encoding domain operations in display text.
- Homepage edits on published pages are draft changes until the page is published again. The currently effective page
  remains unchanged until republish.
- Business developers can read version-matched docs from GitHub Pages at
  `/mango/versions/v2026.07.04-maven-1.0.8-platform-release/`, or run `mango docs pull` in a generated project to
  download `io.mango:mango-docs-bundle:1.0.8` into `.mango/docs/1.0.8`.

### Published Packages

- Maven: Mango backend platform artifacts at `1.0.8` to `http://nexus.inner.yunxinbaokeji.com/repository/maven-releases/`.
- npm: `@mango/admin-pages@1.0.16`, `@mango/admin-shell@1.0.35`, `@mango/admin@1.0.40`,
  `@mango/calendar@1.0.17`, `@mango/cms@1.0.6`, `@mango/file@1.0.17`, `@mango/home@1.0.2`,
  `@mango/job@1.0.9`, `@mango/link@1.0.3`, `@mango/notice@1.0.18`, `@mango/numgen@1.0.17`,
  `@mango/payment@1.0.8`, `@mango/system@1.0.15`, `@mango/template@1.0.17`,
  `@mango/workflow-business-example@1.0.21`, `@mango/workflow@1.0.22`, and `@mango/cli@1.0.59` to
  `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- Docs: Mango Docs snapshot `v2026.07.04-maven-1.0.8-platform-release` for GitHub Pages and Maven docs bundle
  `io.mango:mango-docs-bundle:1.0.8`.
- GitHub Release: `v2026.07.04-maven-1.0.8-platform-release`.

### Verification

- `node mango-pmo/tools/pmo-preflight.mjs --role dev --phase release --task "发布当前 main 中已合并的短信/首页/通知变更" --paths "mango,mango-ui,mango-business-starter,mango-docs"`
- `pnpm -C mango-ui release:impact --base=v2026.07.03-maven-1.0.7-platform-release --head=HEAD`
- `mvn -f mango/pom.xml -pl mango-infra/mango-infra-fileproc/mango-infra-fileproc-core,mango-infra/mango-infra-fileproc/mango-infra-fileproc-starter,mango-platform/mango-file/mango-file-core,mango-platform/mango-file/mango-file-starter -am -Dtest=ImageToPdfConvertProviderTest,ConvertAutoConfigurationTest,FileServiceMergeToPdfTest,FileControllerMergeToPdfTest,FileControllerRecordSerializationTest,FileControllerDownloadResponseTest,FileControllerAccessModeTest,FileAccessUrlAssemblerTest -Dsurefire.failIfNoSpecifiedTests=false test`
- `mvn -f mango/pom.xml -pl mango-platform/mango-file/mango-file-api,mango-platform/mango-file/mango-file-core,mango-platform/mango-file/mango-file-starter -am -DskipTests checkstyle:check`
- `mvn -f mango/pom.xml -pl mango-platform/mango-home/mango-home-core,mango-platform/mango-home/mango-home-starter,mango-platform/mango-notice/mango-notice-core,mango-platform/mango-notice/mango-notice-starter,mango-platform/mango-notice/mango-notice-channel-site,mango-platform/mango-notice/mango-notice-channel-sms,mango-platform/mango-notice/mango-notice-channel-email,mango-platform/mango-notice/mango-notice-channel-dingtalk,mango-platform/mango-notice/mango-notice-channel-wechat-official,mango-platform/mango-notice/mango-notice-channel-wecom -am -Dtest=HomePageServiceTest,NoticeOutboxDispatcherTest,NoticeChannelResourceHandlerIntegrationTest,NoticeMessageTemplateResourceHandlerIntegrationTest,NoticeAnnouncementServiceIntegrationTest,NoticeServiceIntegrationTest,NoticeAutoConfigurationTest,NoticeControllerAccessModeTest,NoticeControllerTest,SiteNoticeChannelSenderTest,SmsNoticeChannelSenderTest,EmailNoticeChannelSenderTest,DingtalkNoticeChannelSenderTest,WechatOfficialNoticeChannelSenderTest,WecomNoticeChannelSenderTest -Dsurefire.failIfNoSpecifiedTests=false test`
- `pnpm -C mango-ui -F @mango/file test`
- `pnpm -C mango-ui -F @mango/file build`
- `pnpm -C mango-ui -F @mango/notice test`
- `pnpm -C mango-ui -F @mango/admin-shell build`
- `pnpm -C mango-ui -F @mango/admin build`
- `pnpm -C mango-ui --filter @mango/cli run check:release-versions`
- `pnpm -C mango-ui release:verify-npm <package> --version=<version>`
- `npm --prefix mango-docs run docs:snapshot -- v2026.07.04-maven-1.0.8-platform-release`
- `npm --prefix mango-docs run docs:build`
- `mvn -f mango/pom.xml -Drevision=1.0.8 -DskipTests deploy`
- `mvn deploy:deploy-file -DgroupId=io.mango -DartifactId=mango-docs-bundle -Dversion=1.0.8 -Dpackaging=jar -Dfile=.runtime/mango-docs-bundle-1.0.8.jar -Durl=http://nexus.inner.yunxinbaokeji.com/repository/maven-releases/ -DrepositoryId=maven-releases`
- `gh release view v2026.07.04-maven-1.0.8-platform-release`
- `git diff --check`

## v2026.07.03-maven-1.0.7-platform-release - 2026-07-03

### New

- Added Resource Registry resource-type dependency ordering for Issue #354. Resource handlers can now declare
  `dependsOnResourceTypes()`, and active resource sync batches are topologically ordered before target handlers run.
- Added the `mango-home` backend capability and `@mango/home` frontend package for user home pages, homepage templates,
  template authorization, final user homepage views, and homepage management pages.
- Added home management E2E coverage and evidence for template list, user view, and end-to-end homepage management flows.
- Added Aliyun SMS and Tencent Cloud SMS gateways for `mango-notice-channel-sms`, including provider-specific channel
  configuration fields, SMS template Code support, variable mapping, and sender tests.
- Added notice SMS setup documentation for backend and frontend business configuration pages.

### Fixed

- Fixed clean database Resource Registry bootstrap ordering for cross-type declarations such as `IDENTITY_USER` before
  `ORG_MEMBER_BINDING`, `AUTH_ROLE` before `AUTH_SUBJECT_ROLE`, and workflow categories/nodes before
  `WORKFLOW_DEFINITION`. Cyclic type dependencies now fail before any target handler is called.
- Isolated KV outbox worker claims by topic so notice, realtime, and domain-event workers no longer compete for each
  other's messages. Historical topic-less `notice.send` messages are inferred as notice messages.
- Added Flyway module diagnostics for undeclared classpath migration modules so startup fails with actionable module
  guidance instead of silently skipping migrations.
- Relaxed Mango frontend peer dependency ranges within the currently certified major versions and documented the
  unsupported cross-major ranges.
- Scoped the Maven `module-menu` check to changed files when `mango.check.changedOnly` is enabled, reporting historical
  out-of-scope findings as excluded issues.
- Preserved same-origin admin deep-link targets through login by carrying the `redirect` query from route guards to the
  auth login page and rejecting external redirect values.

### Upgrade Notes

- Business projects can keep Resource Registry declarations split across files and modules; file scan order is no longer
  the ordering contract for resource types that declare handler dependencies.
- Business backends should set `<mango.version>1.0.7</mango.version>` to consume the home, notice SMS, outbox topic,
  Resource Registry ordering, Flyway diagnostics, and Maven checker fixes.
- Business frontends should upgrade Mango npm packages as a single batch using the versions listed below. Do not mix the
  new `@mango/home` package and admin shell homepage pages with older `@mango/admin` or `@mango/admin-shell` versions.
- Generated or upgraded business projects should use `@mango/cli@1.0.58`; its release lock points to Mango Maven
  `1.0.7` and this npm package batch.
- To use homepage management, enable `mango-home-starter`, run the home Flyway migrations, synchronize the
  `home-common-menu.json` resources, and make sure admin frontends register the `@mango/home` pages through the current
  admin package batch.
- To use SMS delivery, include `mango-notice-channel-sms`, configure channel provider credentials in Notice channel
  management, and set the SMS template Code plus variable mapping in Notice business configuration.
- Business developers can read version-matched docs from GitHub Pages at
  `/mango/versions/v2026.07.03-maven-1.0.7-platform-release/`, or run `mango docs pull` in a generated project to
  download `io.mango:mango-docs-bundle:1.0.7` into `.mango/docs/1.0.7`.

### Published Packages

- Maven: Mango backend platform artifacts at `1.0.7` to `http://nexus.inner.yunxinbaokeji.com/repository/maven-releases/`.
- npm: `@mango/admin-pages@1.0.15`, `@mango/admin-shell@1.0.33`, `@mango/admin@1.0.38`,
  `@mango/app-runtime@1.0.3`, `@mango/auth@1.0.11`, `@mango/calendar@1.0.16`, `@mango/cms@1.0.5`,
  `@mango/common@1.0.12`, `@mango/file@1.0.16`, `@mango/grid-layout@1.0.5`,
  `@mango/grid-widgets@1.0.10`, `@mango/home@1.0.0`, `@mango/job@1.0.8`, `@mango/link-page@1.0.2`,
  `@mango/link@1.0.2`, `@mango/notice@1.0.17`, `@mango/numgen@1.0.16`, `@mango/payment@1.0.7`,
  `@mango/rbac@1.0.10`, `@mango/site-shell@1.0.1`, `@mango/system@1.0.14`, `@mango/template@1.0.16`,
  `@mango/workflow-business-example@1.0.20`, `@mango/workflow@1.0.21`, and `@mango/cli@1.0.58` to
  `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- Docs: Mango Docs snapshot `v2026.07.03-maven-1.0.7-platform-release` for GitHub Pages and Maven docs bundle
  `io.mango:mango-docs-bundle:1.0.7`.
- GitHub Release: `v2026.07.03-maven-1.0.7-platform-release`.

### Verification

- `node mango-pmo/tools/pmo-preflight.mjs --role dev --phase release --task "发布最新版本" --paths "CHANGELOG.md,mango/pom.xml,mango-ui/packages/mango-cli,mango-ui/packages/*/package.json,mango-docs"`
- `mvn -f mango/pom.xml -pl mango-platform/mango-resource/mango-resource-core -am -Dtest=ResourceRegistrySyncServiceIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`
- `mvn -f mango/pom.xml -pl mango-platform/mango-home/mango-home-core -am test`
- `mvn -f mango/pom.xml -pl mango-platform/mango-notice/mango-notice-channel-sms -am -DskipTests=false test`
- `mvn -f mango/pom.xml -pl mango-tools/mango-maven-plugin -am test`
- `mvn -f mango/pom.xml -pl mango-platform/mango-identity/mango-identity-starter,mango-platform/mango-authorization/mango-authorization-starter,mango-platform/mango-workflow/mango-workflow-core -am -DskipTests compile`
- `node mango-pmo/tools/audit-backend-test-mocks.mjs --report-only --changed-only --base origin/main`
- `node mango-pmo/tools/audit-module-readmes.mjs`
- `node mango-pmo/tools/audit-readme-source-facts.mjs`
- `node mango-pmo/tools/check-business-guides.mjs`
- `PR_BODY_FILE=.runtime/release-pr-body.md node mango-pmo/tools/check-capability-docs.mjs --base v2026.07.02-maven-1.0.6-home-widgets-cli-release --head HEAD`
- `pnpm -C mango-ui release:impact --base=v2026.07.02-maven-1.0.6-home-widgets-cli-release --head=HEAD`
- `pnpm -C mango-ui --filter @mango/cli test`
- `pnpm -C mango-ui --filter @mango/cli run check:release-versions`
- `pnpm -C mango-ui admin:styles:check`
- `pnpm -C mango-ui admin:module-styles:check`
- `pnpm -C mango-ui package-consumer:typecheck -- --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `npm --prefix mango-docs run docs:snapshot -- v2026.07.03-maven-1.0.7-platform-release`
- `npm --prefix mango-docs run docs:build`
- `mvn -f mango/pom.xml -Drevision=1.0.7 -DskipTests deploy`
- `mvn deploy:deploy-file -DgroupId=io.mango -DartifactId=mango-docs-bundle -Dversion=1.0.7 -Dpackaging=jar -Dfile=.runtime/mango-docs-bundle-1.0.7.jar -Durl=http://nexus.inner.yunxinbaokeji.com/repository/maven-releases/ -DrepositoryId=maven-releases`
- `mvn -U org.apache.maven.plugins:maven-dependency-plugin:3.8.1:get -Dmaven.repo.local=.runtime/maven-publish-verify-1.0.7 -Dartifact=io.mango:mango-admin-starter:1.0.7 -Dtransitive=false`
- `mvn -U org.apache.maven.plugins:maven-dependency-plugin:3.8.1:get -Dmaven.repo.local=.runtime/maven-publish-verify-1.0.7 -Dartifact=io.mango.platform.home:mango-home-starter:1.0.7 -Dtransitive=false`
- `mvn -U org.apache.maven.plugins:maven-dependency-plugin:3.8.1:get -Dmaven.repo.local=.runtime/maven-publish-verify-1.0.7 -Dartifact=io.mango:mango-docs-bundle:1.0.7 -Dtransitive=false`
- `MANGO_SHARED_PUBLISH_GATES_PASSED=1 pnpm -C mango-ui publish:pkg <package> --release-tag=v2026.07.03-maven-1.0.7-platform-release --skip-shared-gates`
- `pnpm -C mango-ui release:verify-npm <package> --version=<version>`
- `gh release view v2026.07.03-maven-1.0.7-platform-release`
- `git diff --check`

## v2026.07.02-maven-1.0.6-home-widgets-cli-release - 2026-07-02

### New

- Modularized home workbench widgets so concrete widgets now live in their owning business UI packages: `@mango/link`, `@mango/system`, `@mango/calendar`, `@mango/notice`, and `@mango/workflow`.
- Updated the admin home workbench UI by removing the welcome header, floating the round layout action at the bottom-right corner, and refining the widget library panel.
- Added the Link navigation home widget under `@mango/link`, including its package-owned styles and admin registrar integration.

### Changed

- Reduced `@mango/grid-widgets` to the shared widget registry/runtime/types boundary and moved business widget styles out to their owning packages.
- Updated the CLI generated project release lock to Mango backend `1.0.6` and the home-widget package batch.
- Removed the deleted `@mango/link-panel` compatibility package from generated project release locks.

### Fixed

- Added `mango-notice-starter` to custom generated backend baseline dependencies so `custom --modules none` projects that include `mango-auth-starter` can provide the required `NoticeApi` bean during Spring Boot startup.
- Added explicit `MangoAdminFeatureRegistrar[]` types to generated admin frontend feature registrar arrays so custom projects pass strict `vue-tsc` when no business modules have been added yet.

### Upgrade Notes

- Business backends should set `<mango.version>1.0.6</mango.version>` to consume this backend and generated-project baseline batch.
- Business frontends should stop depending on `@mango/link-panel`; use `@mango/link` for Link admin pages and the Link navigation home widget.
- Custom admin integrations must include the business UI packages that own the widgets they want to expose. `@mango/grid-widgets` no longer provides concrete business widget implementations.
- Admin package consumers should keep package styles synchronized through the generated admin style aggregation; do not rely on `@mango/grid-widgets/style.css` to carry Link, System, Calendar, Notice, or Workflow widget styles.
- Existing generated projects should upgrade to `@mango/cli@1.0.57` and run `mango pmo sync --project-dir . --sync-shell` or `mango pmo upgrade --project-dir . --sync-shell` when they need the refreshed PMO shell baseline.
- Business developers can read version-matched docs from GitHub Pages at `/mango/versions/v2026.07.02-maven-1.0.6-home-widgets-cli-release/`, or run `mango docs pull` in a generated project to download `io.mango:mango-docs-bundle:1.0.6` into `.mango/docs/1.0.6`.

### Published Packages

- Maven: Mango backend platform artifacts at `1.0.6` to `http://nexus.inner.yunxinbaokeji.com/repository/maven-releases/`.
- npm: `@mango/admin-shell@1.0.32`, `@mango/admin@1.0.37`, `@mango/calendar@1.0.15`, `@mango/grid-layout@1.0.4`, `@mango/grid-widgets@1.0.9`, `@mango/link-openapi@1.0.1`, `@mango/link-page@1.0.1`, `@mango/link@1.0.1`, `@mango/cli@1.0.57`, `@mango/notice@1.0.16`, `@mango/system@1.0.13`, `@mango/workflow@1.0.20`, `@mango/admin-pages@1.0.14`, `@mango/cms@1.0.4`, `@mango/file@1.0.15`, `@mango/job@1.0.7`, `@mango/numgen@1.0.15`, `@mango/payment@1.0.6`, `@mango/template@1.0.15`, and `@mango/workflow-business-example@1.0.19` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- Docs: Mango Docs snapshot `v2026.07.02-maven-1.0.6-home-widgets-cli-release` for GitHub Pages and Maven docs bundle `io.mango:mango-docs-bundle:1.0.6`.
- GitHub Release: `v2026.07.02-maven-1.0.6-home-widgets-cli-release`.

### Verification

- `node mango-pmo/tools/pmo-preflight.mjs --role dev --phase release --task "发布 PR 365 和 PR 367 合并后的最新版本" --paths "CHANGELOG.md,mango/pom.xml,mango-ui/packages/mango-cli/package.json,mango-docs,mango-ui/packages/*/package.json"`
- `node mango-pmo/tools/check-business-guides.mjs`
- `node mango-pmo/tools/audit-module-readmes.mjs`
- `node mango-pmo/tools/audit-readme-source-facts.mjs`
- `PR_BODY_FILE=.runtime/release-pr-body.md node mango-pmo/tools/check-capability-docs.mjs --base v2026.07.01-maven-1.0.5-data-governance-release --head HEAD`
- `pnpm -C mango-ui release:impact --base=v2026.07.01-maven-1.0.5-data-governance-release --head=HEAD`
- `pnpm -C mango-ui --filter @mango/cli run check:release-versions`
- `pnpm -C mango-ui --filter @mango/cli test`
- `pnpm -C mango-ui admin:styles:check`
- `pnpm -C mango-ui admin:module-styles:check`
- `pnpm -C mango-ui package-consumer:typecheck -- --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `npm --prefix mango-docs run docs:snapshot -- v2026.07.02-maven-1.0.6-home-widgets-cli-release`
- `npm --prefix mango-docs run docs:build`
- `mvn -f mango/pom.xml -Drevision=1.0.6 -DskipTests deploy`
- `mvn -U org.apache.maven.plugins:maven-dependency-plugin:3.8.1:get -Dmaven.repo.local=.runtime/maven-publish-verify-1.0.6 -Dartifact=io.mango:mango-admin-starter:1.0.6 -Dtransitive=false`
- `mvn -U org.apache.maven.plugins:maven-dependency-plugin:3.8.1:get -Dmaven.repo.local=.runtime/maven-publish-verify-1.0.6 -Dartifact=io.mango.platform.link:mango-link-starter:1.0.6 -Dtransitive=false`
- `mvn -U org.apache.maven.plugins:maven-dependency-plugin:3.8.1:get -Dmaven.repo.local=.runtime/maven-publish-verify-1.0.6 -Dartifact=io.mango:mango-docs-bundle:1.0.6 -Dtransitive=false`
- `MANGO_SHARED_PUBLISH_GATES_PASSED=1 pnpm -C mango-ui publish:pkg <package> --release-tag=v2026.07.02-maven-1.0.6-home-widgets-cli-release --skip-shared-gates`
- `pnpm -C mango-ui release:verify-npm <package> --version=<version>`
- `gh release view v2026.07.02-maven-1.0.6-home-widgets-cli-release`
- `git diff --check`

## v2026.07.01-maven-1.0.5-data-governance-release - 2026-07-01

### New

- Published Issue #184 data initialization governance. Resource Registry demo declarations are now isolated behind explicit demo resource locations instead of loading through the default runtime path.
- Added `INIT_ONLY` Resource Registry sync mode so built-in initialization data can create missing records without overwriting operator-maintained records.
- Added external Flyway module locations for persistence migrations, allowing controlled schema baseline and comparison packs outside the default classpath migration path.
- Published PMO governance that forbids default runtime seeds for sample/demo/test data and documents where explicit release materials should live.
- Published a versioned Mango Docs snapshot for this release, including the Resource Registry and persistence README updates plus the shortened docs version labels.

### Fixed

- Fixed `@mango/link-panel` so its package entry imports the package-owned `style.css` export instead of relying on the `@mango/link-page` style entry.

### Upgrade Notes

- Business backends should set `<mango.version>1.0.5</mango.version>` to consume the Resource Registry and persistence initialization governance changes.
- Demo/sample Resource Registry declarations are no longer part of the default production declaration path. Enable demo material only through explicit demo resource locations or test resources.
- Use `ResourceSyncMode.INIT_ONLY` for idempotent initial data that must not overwrite operator changes. Use the existing sync modes only when the target data is intentionally owned by Mango declarations.
- Persistence Flyway modules can now declare external `file:` or `classpath:` locations for controlled release or comparison packs; default runtime migrations should remain module-owned and production-safe.
- Existing business projects should upgrade to `@mango/cli@1.0.56` and run `mango pmo sync --project-dir . --sync-shell` or `mango pmo upgrade --project-dir . --sync-shell` to receive `@mango/pmo@1.0.6`.
- Frontend projects that consume the compatibility URL navigation package should upgrade `@mango/link-panel` to `1.0.1`.

### Published Packages

- Maven: full Mango backend platform reactor at `1.0.5` to `http://nexus.inner.yunxinbaokeji.com/repository/maven-releases/`.
- npm: `@mango/pmo@1.0.6`, `@mango/link-panel@1.0.1`, and `@mango/cli@1.0.56` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- Docs: Mango Docs snapshot `v2026.07.01-maven-1.0.5-data-governance-release` for GitHub Pages.
- GitHub Release: `v2026.07.01-maven-1.0.5-data-governance-release`.

### Verification

- `node mango-pmo/tools/pmo-preflight.mjs --role dev --phase release --task "发布 PR 363 合并后的最新版本" --paths "CHANGELOG.md,mango/pom.xml,mango-ui/packages/mango-cli/package.json,mango-docs,mango-business-starter"`
- `node mango-pmo/tools/check-business-guides.mjs`
- `node mango-pmo/tools/audit-module-readmes.mjs`
- `node mango-pmo/tools/audit-readme-source-facts.mjs`
- `PR_BODY_FILE=.runtime/release-pr-body.md node mango-pmo/tools/check-capability-docs.mjs --base v2026.07.01-maven-1.0.4-link-cli-docs-release --head HEAD`
- `mvn -f mango/pom.xml -pl mango-platform/mango-resource/mango-resource-api,mango-platform/mango-resource/mango-resource-core -am test`
- `mvn -f mango/pom.xml -pl mango-infra/mango-infra-persistence/mango-infra-persistence-starter -am test`
- `pnpm -C mango-ui release:impact --base=v2026.07.01-maven-1.0.4-link-cli-docs-release --head=HEAD`
- `pnpm -C mango-ui --filter @mango/pmo build`
- `pnpm -C mango-ui --filter @mango/pmo check`
- `pnpm -C mango-ui --filter @mango/cli run check:release-versions`
- `pnpm -C mango-ui admin:styles:check`
- `pnpm -C mango-ui admin:module-styles:check`
- `pnpm -C mango-ui package-consumer:typecheck -- --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `npm --prefix mango-docs run docs:snapshot -- v2026.07.01-maven-1.0.5-data-governance-release`
- `npm --prefix mango-docs run docs:build`
- `mvn -f mango/pom.xml -Drevision=1.0.5 -DskipTests deploy`
- `mvn -U org.apache.maven.plugins:maven-dependency-plugin:3.8.1:get -Dmaven.repo.local=.runtime/maven-publish-verify-1.0.5 -Dartifact=io.mango:mango-admin-starter:1.0.5 -Dtransitive=false`
- `mvn -U org.apache.maven.plugins:maven-dependency-plugin:3.8.1:get -Dmaven.repo.local=.runtime/maven-publish-verify-1.0.5 -Dartifact=io.mango.platform.resource:mango-resource-starter:1.0.5 -Dtransitive=false`
- `mvn -U org.apache.maven.plugins:maven-dependency-plugin:3.8.1:get -Dmaven.repo.local=.runtime/maven-publish-verify-1.0.5 -Dartifact=io.mango.infra:mango-infra-persistence-starter:1.0.5 -Dtransitive=false`
- `MANGO_SHARED_PUBLISH_GATES_PASSED=1 pnpm -C mango-ui publish:pkg <package> --release-tag=v2026.07.01-maven-1.0.5-data-governance-release --skip-shared-gates`
- `pnpm -C mango-ui release:verify-npm <package> --version=<version>`
- `gh release view v2026.07.01-maven-1.0.5-data-governance-release`
- `git diff --check`

## v2026.07.01-maven-1.0.4-link-cli-docs-release - 2026-07-01

### New

- Published the `mango-link` URL navigation capability. The backend adds link category, company link, personal link, favorites, jump tracking, menu resources, and Flyway migrations under `mango-link`.
- Published the Link frontend package set: `@mango/link@1.0.0`, `@mango/link-openapi@1.0.0`, `@mango/link-page@1.0.0`, and `@mango/link-panel@1.0.0`.
- Added Link module integration to the full admin package and CLI release lock through `@mango/admin@1.0.36`.
- Published `@mango/cli@1.0.55` with `mango dev restart`, which runs the existing stop and start flow for a selected app or group.
- Added a versioned Mango Docs snapshot for this release tag so business developers can read docs that match the Maven and npm artifacts.

### Upgrade Notes

- Business backends should set `<mango.version>1.0.4</mango.version>` to consume the new `mango-link` backend artifacts.
- Monolith deployments that need URL navigation should add `mango-link-starter`; remote or split deployments should use the matching `mango-link-starter-remote` dependency pattern.
- Business admin frontends should consume the npm package versions listed in this release as a batch. Do not mix `@mango/admin@1.0.36` with older CLI release locks when enabling Link pages.
- For standalone URL navigation pages, install `@mango/link-page@1.0.0` and import `@mango/link-page/style.css`; existing consumers of the compatibility package can use `@mango/link-panel@1.0.0`.
- Developers should install `@mango/cli@1.0.55` from the company npm group registry before relying on `mango dev restart`.
- Do not consume Mango Maven `1.0.3`; that attempted release was superseded before completion after verification found an invalid `mango-file-preview-engine` jar.

### Published Packages

- Maven: full Mango backend platform reactor at `1.0.4` to `http://nexus.inner.yunxinbaokeji.com/repository/maven-releases/`.
- npm: `@mango/link-openapi@1.0.0`, `@mango/link-page@1.0.0`, `@mango/link-panel@1.0.0`, `@mango/link@1.0.0`, `@mango/admin@1.0.36`, and `@mango/cli@1.0.55` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- Docs: Mango Docs snapshot `v2026.07.01-maven-1.0.4-link-cli-docs-release` for GitHub Pages.
- GitHub Release: `v2026.07.01-maven-1.0.4-link-cli-docs-release`.

### Verification

- `pnpm -C mango-ui release:impact --base=v2026.07.01-maven-1.0.2-workflow-runtime-release --head=HEAD`
- `pnpm --filter @mango/cli run check:release-versions`
- `pnpm admin:styles:check`
- `pnpm admin:module-styles:check`
- `npm --prefix mango-docs run docs:snapshot -- v2026.07.01-maven-1.0.4-link-cli-docs-release`
- `npm --prefix mango-docs run docs:build`
- `mvn -f mango/pom.xml -Drevision=1.0.4 -DskipTests deploy`
- `mvn -U org.apache.maven.plugins:maven-dependency-plugin:3.8.1:get -Dmaven.repo.local=.runtime/maven-publish-verify-1.0.4 -Dartifact=io.mango:mango-admin-starter:1.0.4 -Dtransitive=false`
- `mvn -U org.apache.maven.plugins:maven-dependency-plugin:3.8.1:get -Dmaven.repo.local=.runtime/maven-publish-verify-1.0.4 -Dartifact=io.mango.platform.link:mango-link-starter:1.0.4 -Dtransitive=false`
- `MANGO_SHARED_PUBLISH_GATES_PASSED=1 pnpm -C mango-ui publish:pkg <package> --release-tag=v2026.07.01-maven-1.0.4-link-cli-docs-release --skip-shared-gates`
- `pnpm -C mango-ui release:verify-npm <package> --version=<version>`
- `gh release view v2026.07.01-maven-1.0.4-link-cli-docs-release`
- `git diff --check`

## v2026.07.01-maven-1.0.2-workflow-runtime-release - 2026-07-01

### New

- Added `WORKFLOW_DEFINITION` Resource Registry support for Issue #344. Workflow declarations can now be consumed by `mango-workflow` through a target `ResourceHandler`, create or update definitions by `tenantId + definitionKey`, load inline or classpath JSON, and publish deployable Flowable process definitions.
- Added `WorkflowTaskRuntimeApi` for Issue #345 so business modules can call workflow task runtime operations through `mango-workflow-api` instead of depending on `mango-workflow-core`.
- Hardened Maven release tooling so backend publishes must pass an explicit `--release-version`/`--revision`; implicit `1.0.0-SNAPSHOT` publishes are blocked, and intentional snapshots require `--allow-snapshot`.

### Fixed

- Updated workflow definition ensure-publish behavior so changed built-in declarations update the existing ensured definition and create a new published version instead of being skipped when an older published definition exists.

### Upgrade Notes

- Business backends should set `<mango.version>1.0.2</mango.version>` when consuming the new workflow runtime API or workflow definition Resource Registry handler.
- Backend consumers that bootstrap workflow definitions through Resource Registry should refresh Mango workflow dependencies and declare `WORKFLOW_DEFINITION` resources under `META-INF/mango/resources`.
- Business modules should depend on `mango-workflow-api` for task runtime operations. Only the host application that provides the workflow runtime should include `mango-workflow-starter`.
- No database migration or frontend package change is required by this PR.

### Published Packages

- Maven: full Mango backend platform reactor at `1.0.2` to `http://nexus.inner.yunxinbaokeji.com/repository/maven-releases/`.
- GitHub Release: `v2026.07.01-maven-1.0.2-workflow-runtime-release`.

### Verification

- `mvn -f mango/pom.xml -pl mango-platform/mango-workflow/mango-workflow-core,mango-platform/mango-workflow/mango-workflow-starter -am test -DskipTests=false`
- `mvn -f mango/pom.xml -pl mango-platform/mango-workflow/mango-workflow-core,mango-platform/mango-workflow/mango-workflow-starter -am checkstyle:check`
- `mvn -f mango/pom.xml -pl mango-platform/mango-workflow/mango-workflow-core,mango-platform/mango-workflow/mango-workflow-starter -am pmd:check`
- `mvn -f mango/pom.xml -pl mango-platform/mango-workflow/mango-workflow-core,mango-platform/mango-workflow/mango-workflow-starter -am mango:check -Drule=api-contract` failed on existing repository-wide API contract debt; the current-task `WorkflowTaskController -> WorkflowTaskRuntimeApi` violation was removed.
- `mvn -f mango/pom.xml -pl mango-platform/mango-workflow/mango-workflow-core,mango-platform/mango-workflow/mango-workflow-starter -am mango:check -Drule=all` failed on existing repository-wide rule debt unrelated to the new workflow handler/API files.
- Real E2E smoke: monolith backend on isolated MySQL database, mango-admin frontend, workflow definition page, workflow todo page, `/resource/handler-specs`, and workflow definition/task APIs returned `200` with no browser console errors.
- `pnpm --filter @mango/cli run check:release-versions`
- `pnpm admin:styles:check`
- `pnpm admin:module-styles:check`
- `node mango-pmo/tools/audit-module-readmes.mjs`
- `node mango-pmo/tools/audit-readme-source-facts.mjs`
- `node mango-pmo/tools/check-business-guides.mjs`
- `PR_BODY_FILE=/tmp/release-maven-1.0.2-pr-body.md node mango-pmo/tools/check-capability-docs.mjs --base origin/main --head HEAD`
- `mvn -f mango/pom.xml -Drevision=1.0.2 -DskipTests deploy`
- `mvn -q dependency:get -Dartifact=io.mango:mango-admin-starter:1.0.2 -Dtransitive=false -DremoteRepositories=mango-public::default::http://nexus.inner.yunxinbaokeji.com/repository/maven-public/`
- `git diff --check`

## v2026.06.30-maven-1.0.1-admin-branding-cli-release - 2026-06-30

### New

- Started fixed backend Maven jar version management for business projects. Generated projects now lock Mango backend dependencies through `<mango.version>1.0.1</mango.version>` and `dependencyManagement` instead of defaulting to `1.0.0-SNAPSHOT`.
- Added admin branding configuration in the System module. The backend exposes branding configuration contracts and controller support, while the admin shell, login page, footer, and logo rendering can consume file-center-backed branding images and text.
- Polished workspace grid widgets and grid layout styling in the admin home page batch.

### Fixed

- Updated the File upload component image回显 behavior used by admin branding so file-center IDs can be resolved back to previewable image data instead of relying on persisted access URLs.
- Split file preview and download URL handling so preview panels no longer fall back to download endpoints for inline rendering.

### Published Packages

- Maven: full Mango backend platform reactor at `1.0.1` to `http://nexus.inner.yunxinbaokeji.com/repository/maven-releases/`.
- npm: `@mango/admin@1.0.35`, `@mango/admin-pages@1.0.13`, `@mango/admin-shell@1.0.31`, `@mango/auth@1.0.10`, `@mango/calendar@1.0.14`, `@mango/cms@1.0.3`, `@mango/file@1.0.14`, `@mango/grid-layout@1.0.3`, `@mango/grid-widgets@1.0.8`, `@mango/job@1.0.6`, `@mango/notice@1.0.15`, `@mango/numgen@1.0.14`, `@mango/payment@1.0.5`, `@mango/system@1.0.12`, `@mango/template@1.0.14`, `@mango/workflow@1.0.19`, `@mango/workflow-business-example@1.0.18`, and `@mango/cli@1.0.54` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- GitHub Release: `v2026.06.30-maven-1.0.1-admin-branding-cli-release`.

### Upgrade Notes

- Business backends should set `<mango.version>1.0.1</mango.version>` in the generated backend parent POM, or regenerate/upgrade with `@mango/cli@1.0.54` so the CLI writes the same Maven lock.
- Business frontend projects should consume the npm versions listed above as a batch. Do not mix the new admin shell/system/file branding packages with older `@mango/admin` or CLI release locks.
- After upgrading backend artifacts, start the application with the normal Resource Registry and configuration initialization path so the new System admin branding menu and default configuration resources are synchronized before assigning permissions.
- No manual database DDL is required by this release beyond normal Flyway execution.

### Verification

- `mvn -f mango/pom.xml -pl mango-platform/mango-system/mango-system-core -am -Drevision=1.0.1 -Dtest=AdminBrandingServiceTest -Dsurefire.failIfNoSpecifiedTests=false test`
- `pnpm --filter @mango/cli test`
- `pnpm --filter @mango/file test`
- `pnpm --filter @mango/cli run check:release-versions`
- `pnpm admin:styles:check`
- `pnpm admin:module-styles:check`
- `pnpm -C mango-ui release:impact --base=v2026.06.30-file-download-cli-pmo-release --head=HEAD`
- `node mango-pmo/tools/audit-module-readmes.mjs`
- `node mango-pmo/tools/audit-readme-source-facts.mjs`
- `node mango-pmo/tools/check-business-guides.mjs`
- `PR_BODY_FILE=/tmp/release-maven-1.0.1-pr-body.md node mango-pmo/tools/check-capability-docs.mjs --base origin/main --head HEAD`
- `mvn -f mango/pom.xml -Drevision=1.0.1 -DskipTests deploy`
- `MANGO_SHARED_PUBLISH_GATES_PASSED=1 pnpm -C mango-ui publish:pkg <package> --release-tag=v2026.06.30-maven-1.0.1-admin-branding-cli-release --skip-shared-gates`
- `pnpm -C mango-ui release:verify-npm <package> --version=<version>`
- `mvn -q dependency:get -Dartifact=io.mango:mango-admin-starter:1.0.1 -Dtransitive=false -DremoteRepositories=mango-public::default::http://nexus.inner.yunxinbaokeji.com/repository/maven-public/`
- `git diff --check`

## v2026.06.30-file-download-cli-pmo-release - 2026-06-30

### Fixed

- Published the file download filename fix from Issue #332 / PR #333. `Content-Disposition` filenames are no longer double-encoded, so Chinese names and `+` characters are presented correctly by browser downloads.
- Published the Mango CLI dev-workspace cleanup from PR #331. Generated and root compatibility scripts no longer keep the legacy `init` shim as an owning entry point; business projects should use Mango CLI workspace commands.

### New

- Published the PMO test case automation governance flow from PR #334. Mango delivery rules, templates, and checkers now require test case registration, automation layer decisions, result baselines, and business-developer-facing handoff output.

### Published Packages

- Maven: File backend batch `io.mango.platform.file:mango-file-api`, `mango-file-core`, `mango-file-starter`, and `mango-file-starter-remote` at `1.0.0-SNAPSHOT` to `http://nexus.inner.yunxinbaokeji.com/repository/maven-snapshots/`.
- npm: `@mango/pmo@1.0.5` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/cli@1.0.53` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- GitHub Release: `v2026.06.30-file-download-cli-pmo-release`.

### Upgrade Notes

- Backend consumers should refresh Mango `1.0.0-SNAPSHOT` file dependencies before relying on corrected browser download filenames for non-ASCII file names.
- Business developers should install `@mango/cli@1.0.53` with `npm install -g @mango/cli@1.0.53 --registry http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`.
- Existing business projects should run `mango pmo sync --project-dir . --sync-shell` or `mango pmo upgrade --project-dir . --sync-shell` to receive `@mango/pmo@1.0.5`, updated PMO governance, and aligned compatibility scripts.
- No database migration, menu resource, button permission, tenant binding, frontend runtime package, or route change is required for this release.

### Verification

- `mvn -pl mango-platform/mango-file/mango-file-starter -am -Dtest=FileControllerDownloadResponseTest -Dsurefire.failIfNoSpecifiedTests=false test`
- `mvn -pl mango-platform/mango-file/mango-file-starter -am test`
- `pnpm --filter @mango/pmo build`
- `pnpm --filter @mango/pmo check`
- `pnpm --filter @mango/cli test`
- `pnpm --filter @mango/cli run check:release-versions`
- `pnpm admin:styles:check`
- `pnpm admin:module-styles:check`
- `pnpm run package-consumer:typecheck -- --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `node mango-pmo/tools/check-pmo-preflight.mjs`
- `node mango-pmo/tools/check-governance-intent.mjs`
- `node mango-pmo/tools/audit-module-readmes.mjs`
- `node mango-pmo/tools/audit-readme-source-facts.mjs`
- `node mango-pmo/tools/check-business-guides.mjs`
- `PR_BODY_FILE=/tmp/release-pr-body.md node mango-pmo/tools/check-capability-docs.mjs --base origin/main --head HEAD`
- `scripts/publish-maven-batch.sh :mango-file-api :mango-file-core :mango-file-starter :mango-file-starter-remote --revision 1.0.0-SNAPSHOT`
- `MANGO_SHARED_PUBLISH_GATES_PASSED=1 pnpm -C mango-ui publish:pkg pmo --release-tag=v2026.06.30-file-download-cli-pmo-release --skip-shared-gates`
- `MANGO_SHARED_PUBLISH_GATES_PASSED=1 pnpm -C mango-ui publish:pkg cli --release-tag=v2026.06.30-file-download-cli-pmo-release --skip-shared-gates`
- `pnpm -C mango-ui release:verify-npm pmo --version=1.0.5`
- `pnpm -C mango-ui release:verify-npm cli --version=1.0.53`
- `git diff --check`

## v2026.06.29-file-compression-release - 2026-06-29

### New

- Published compressed file downloads from PR #329. `mango-infra-fileproc` now exposes `FileCompressApi` with image and rasterized PDF compression providers, and `mango-file` can apply compression to single downloads and ZIP package entries.
- `FileApi.packageFiles(FilePackageCommand)` and `POST /file/files/package` now support package-level `compression` / `perFileTargetSizeBytes` and entry-level `compression` / `targetSizeBytes`; unsupported file types remain unchanged in the ZIP.

### Published Packages

- Maven: Fileproc backend batch `io.mango.infra.fileproc:mango-infra-fileproc-api`, `mango-infra-fileproc-core`, and `mango-infra-fileproc-starter` at `1.0.0-SNAPSHOT` to `http://nexus.inner.yunxinbaokeji.com/repository/maven-snapshots/`.
- Maven: File backend batch `io.mango.platform.file:mango-file-api`, `mango-file-core`, `mango-file-starter`, and `mango-file-starter-remote` at `1.0.0-SNAPSHOT` to `http://nexus.inner.yunxinbaokeji.com/repository/maven-snapshots/`.
- GitHub Release: `v2026.06.29-file-compression-release`.

### Upgrade Notes

- Backend consumers should refresh Mango `1.0.0-SNAPSHOT` fileproc and file dependencies before using compressed file downloads or ZIP entry compression.
- `perFileTargetSizeBytes` and entry-level `targetSizeBytes` are single-file targets, not ZIP total-size targets.
- Office original-format image recompression is not implemented in this release. Word, PPT, and Excel entries remain original unless business code converts them before download.
- No database migration, menu resource, button permission, tenant binding, frontend package, or route change is required for this release.

### Verification

- `mvn -pl mango-infra/mango-infra-fileproc/mango-infra-fileproc-core -am -Dtest=FileCompressApiTest -Dsurefire.failIfNoSpecifiedTests=false test`
- `mvn -pl mango-infra/mango-infra-fileproc/mango-infra-fileproc-core,mango-infra/mango-infra-fileproc/mango-infra-fileproc-starter,mango-platform/mango-file/mango-file-core,mango-platform/mango-file/mango-file-starter -am test`
- `node mango-pmo/tools/audit-backend-test-mocks.mjs --report-only --changed-only --base origin/main`
- `node mango-pmo/tools/audit-module-readmes.mjs`
- `node mango-pmo/tools/audit-readme-source-facts.mjs`
- `node mango-pmo/tools/check-business-guides.mjs`
- `PR_BODY_FILE=.release-pr-body.md node mango-pmo/tools/check-capability-docs.mjs --base origin/main --head HEAD`
- `scripts/publish-maven-batch.sh :mango-infra-fileproc-api :mango-infra-fileproc-core :mango-infra-fileproc-starter :mango-file-api :mango-file-core :mango-file-starter :mango-file-starter-remote --revision 1.0.0-SNAPSHOT`
- `git diff --check`

## v2026.06.29-auth-subject-role-release - 2026-06-29

### New

- Published the authorization Resource Registry `AUTH_SUBJECT_ROLE` stable subject binding support from PR #327. Member role baseline declarations can now resolve tenant members by `subjectId`, `subjectCode`, `memberNo`, or `username`, while keeping direct `subjectId` compatibility and ignoring members that have left the tenant.

### Published Packages

- Maven: Authorization backend batch `io.mango.platform.authorization:mango-authorization-api`, `mango-authorization-core`, `mango-authorization-support`, `mango-authorization-starter`, `mango-authorization-resource-sync-starter`, `mango-authorization-resource-access-starter`, and `mango-authorization-starter-remote` at `1.0.0-SNAPSHOT` to `http://nexus.inner.yunxinbaokeji.com/repository/maven-snapshots/`.
- GitHub Release: `v2026.06.29-auth-subject-role-release`.

### Upgrade Notes

- Backend consumers should refresh Mango `1.0.0-SNAPSHOT` authorization dependencies before using stable keys in `AUTH_SUBJECT_ROLE` declarations.
- Existing `subjectId` declarations remain compatible. New `subjectCode` and `memberNo` declarations resolve against active `tenant_member.member_no`; `username` declarations resolve `identity_user.username` and then the active tenant member for the target tenant.
- Environments that initialize roles through Resource Registry should rerun resource synchronization after upgrading so member-role binding baselines are applied with the new stable subject keys.
- No npm package version change, database migration, menu resource, button permission, tenant binding, or frontend route change is required for this release.

### Verification

- `mvn -f mango/pom.xml -pl mango-platform/mango-authorization/mango-authorization-starter -am -Dtest=AuthSubjectRoleResourceHandlerIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`
- `node mango-pmo/tools/audit-module-readmes.mjs`
- `node mango-pmo/tools/audit-readme-source-facts.mjs`
- `scripts/publish-maven-batch.sh :mango-authorization-api :mango-authorization-core :mango-authorization-support :mango-authorization-starter :mango-authorization-resource-sync-starter :mango-authorization-resource-access-starter :mango-authorization-starter-remote --revision 1.0.0-SNAPSHOT`
- `git diff --check`

## v2026.06.29-file-package-cli-release - 2026-06-29

### New

- Published File ZIP packaging from Issue #316. `FileApi.packageFiles(FilePackageCommand)` and `POST /file/files/package` can create a ZIP from existing completed file records, preserve nested relative paths, replace `${fileName}` from source file records, save the generated ZIP through the existing file storage flow, and return a new `FileRecordVO`.

### Fixed

- Published the business project generator dependency management fix from Issue #315. Generated backend parent POMs now manage Mango public API artifacts consistently, so business core modules can depend on API artifacts such as `mango-file-api` without declaring versions or depending on runtime starters.

### Published Packages

- Maven: File backend batch `io.mango.platform.file:mango-file-api`, `mango-file-core`, `mango-file-starter`, and `mango-file-starter-remote` at `1.0.0-SNAPSHOT` to `http://nexus.inner.yunxinbaokeji.com/repository/maven-snapshots/`.
- npm: `@mango/cli@1.0.52` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- GitHub Release: `v2026.06.29-file-package-cli-release`.

### Upgrade Notes

- Backend consumers should refresh Mango `1.0.0-SNAPSHOT` dependencies before using `FileApi.packageFiles` or `POST /file/files/package`.
- File ZIP packaging does not require a database migration, new menu resource, frontend package, or tenant configuration change. Existing file visibility, download, and save rules still apply to source files and generated ZIP records.
- Business code should pass safe ZIP-relative `entries.path` values. The file service rejects empty paths, directory entries, absolute paths, path traversal, and duplicate ZIP paths.
- New or regenerated business projects should use `@mango/cli@1.0.52` so generated backend parent POMs include the current Mango API dependency management. Existing projects can manually align parent POM dependency management if needed.

### Verification

- `mvn -f mango/pom.xml -pl mango-platform/mango-file/mango-file-core -am -Dtest=FileServicePackageFilesTest -Dsurefire.failIfNoSpecifiedTests=false test`
- `mvn -f mango/pom.xml -pl mango-platform/mango-file/mango-file-api,mango-platform/mango-file/mango-file-core,mango-platform/mango-file/mango-file-starter,mango-platform/mango-file/mango-file-starter-remote -am test -DskipITs`
- `pnpm -C mango-ui --filter @mango/cli test`
- `pnpm -C mango-ui release:impact --base=v2026.06.29-payment-admin-check-release --head=HEAD`
- `node mango-pmo/tools/audit-module-readmes.mjs`
- `node mango-pmo/tools/audit-readme-source-facts.mjs`
- `node mango-pmo/tools/check-business-guides.mjs`
- `PR_BODY_FILE=.runtime/pr-320-body.md node mango-pmo/tools/check-capability-docs.mjs --base origin/main --head HEAD`
- `scripts/publish-maven-batch.sh :mango-file-api :mango-file-core :mango-file-starter :mango-file-starter-remote --revision 1.0.0-SNAPSHOT`
- `MANGO_SHARED_PUBLISH_GATES_PASSED=1 pnpm -C mango-ui publish:pkg cli --release-tag=v2026.06.29-file-package-cli-release --skip-shared-gates`
- `pnpm -C mango-ui release:verify-npm cli --version=1.0.52`
- `git diff --check`

## v2026.06.29-payment-admin-check-release - 2026-06-29

### Fixed

- Published the payment administration menu and refund workflow initialization from PR #310. `支付管理` is now included in the platform admin package under `平台能力`, and monolith startup enables the payment refund approval workflow resource.
- Published the authorization permission snapshot fix from PR #310. Subject permission aggregation now includes page-level menu permissions together with button permissions, while excluding directory menu permissions.
- Published the `mango:check` persistence schema migration folding fix from PR #309. The Maven plugin can now fold module-scoped persistence migrations into the schema checks without requiring developers to duplicate migration paths.
- Published the stale public documentation staging fix from PR #308 so deleted/deprecated `mango-seed` documentation entries no longer break GitHub Pages publishing.

### Published Packages

- Maven: `io.mango.tools.maven.plugin:mango-maven-plugin:1.0.0-SNAPSHOT` to `http://nexus.inner.yunxinbaokeji.com/repository/maven-snapshots/`.
- Maven: Authorization backend batch `io.mango.platform.authorization:mango-authorization-api`, `mango-authorization-core`, `mango-authorization-support`, `mango-authorization-starter`, `mango-authorization-resource-sync-starter`, `mango-authorization-resource-access-starter`, and `mango-authorization-starter-remote` at `1.0.0-SNAPSHOT` to `http://nexus.inner.yunxinbaokeji.com/repository/maven-snapshots/`.
- Maven: Payment backend batch `io.mango.platform.payment:mango-payment-api`, `mango-payment-core`, `mango-payment-starter`, and `mango-payment-starter-remote` at `1.0.0-SNAPSHOT` to `http://nexus.inner.yunxinbaokeji.com/repository/maven-snapshots/`.
- Docs: GitHub Pages Documentation run `28332162284` published the current developer docs for commit `cb2046cfa`.
- GitHub Release: `v2026.06.29-payment-admin-check-release`.

### Upgrade Notes

- Backend consumers should refresh Mango `1.0.0-SNAPSHOT` dependencies before using the payment management menu, refund workflow defaults, subject permission snapshots, or the updated `mango:check` persistence schema folding logic.
- Environments that use payment refund approval must rerun resource initialization/synchronization after upgrading so the payment menu resources and refund workflow resource are present.
- Admin roles must be granted the updated payment menu resources before users can see `平台能力 / 支付管理`.
- Projects using `mvn mango:check` should refresh `mango-maven-plugin:1.0.0-SNAPSHOT` so migration folding checks use the current persistence schema behavior.
- No npm package version change is required for this release.

### Verification

- `mvn -f mango/pom.xml -pl mango-platform/mango-authorization/mango-authorization-core -Dtest=SubjectAuthorityServiceImplIntegrationTest test`
- `mvn -f mango/pom.xml -pl mango-tools/mango-maven-plugin -Dtest=CheckMojoTest test`
- `node mango-pmo/tools/audit-module-readmes.mjs`
- `node mango-pmo/tools/audit-readme-source-facts.mjs`
- Payment menu JSON validation for `payment-common-menu.json`: valid JSON, 25 menu nodes and 68 button permissions are assigned to `platform_admin`; root `支付管理` remains under `data`.
- GitHub Pages Documentation run `28332162284` succeeded for commit `cb2046cfa`.
- `scripts/publish-maven-batch.sh :mango-maven-plugin :mango-authorization-api :mango-authorization-core :mango-authorization-support :mango-authorization-starter :mango-authorization-resource-sync-starter :mango-authorization-resource-access-starter :mango-authorization-starter-remote :mango-payment-api :mango-payment-core :mango-payment-starter :mango-payment-starter-remote --revision 1.0.0-SNAPSHOT`
- `git diff --check`

## v2026.06.29-workflow-return-cli-db-release - 2026-06-29

### New

- Published Mango Workflow task return support from Issue #296. `POST /workflow/tasks/return` can move an active approval task back to a historical user task, emit refreshed current task snapshots, record RETURN audit history, and expose the `workflow:task:return` permission.
- Published the matching `@mango/workflow@1.0.18` frontend action, task detail handling, designer action configuration, and business approval integration guidance for return-to-node flows.

### Fixed

- Published the Mango CLI local database auto-create fix from Issue #297. `mango dev start` now creates local `mango_dev_*` workspace databases before starting Spring Boot Maven apps when `MANGO_DB_AUTO_CREATE=true`, while Flyway remains responsible for schema and seed data.
- Published the CLI development workspace runtime ownership and manifest discovery updates accumulated since the previous release so generated and upgraded business projects use the current Mango CLI workspace/dev/frontend entry points.

### Breaking / Required Actions

- Mango local development is now CLI-owned. Mango source developers and business project developers should use `mango workspace init` and `mango dev start`; `scripts/dev-workspace.sh` remains a compatibility shim and should not be treated as the owner of workspace allocation, ports, frontend preparation, or process lifecycle.
- Existing business projects must upgrade to `@mango/cli@1.0.51`, sync the versioned PMO baseline with `mango pmo upgrade --project-dir . --sync-shell` or `mango pmo sync --project-dir . --sync-shell`, and then run `mango workspace init` in each active worktree so `.mango/workspace.json`, `.mango/dev-workspace.env`, and `mango.dev.json` follow the current runtime model.
- Local database names are workspace-owned and must stay under the `mango_dev_*` prefix when `MANGO_DB_AUTO_CREATE=true`. The CLI refuses to auto-create arbitrary database names; teams using custom local databases must create them manually or turn off auto-create.
- Workflow return actions add the `workflow:task:return` permission. Environments must rerun resource synchronization and grant this permission explicitly before users can return approval tasks.

### Published Packages

- Maven: Workflow backend batch `io.mango.platform.workflow:mango-workflow-api`, `mango-workflow-core`, `mango-workflow-starter`, and `mango-workflow-starter-remote` at `1.0.0-SNAPSHOT` to `http://nexus.inner.yunxinbaokeji.com/repository/maven-snapshots/`.
- npm: `@mango/pmo@1.0.4`, `@mango/workflow@1.0.18`, `@mango/grid-widgets@1.0.7`, `@mango/workflow-business-example@1.0.17`, `@mango/admin-shell@1.0.30`, `@mango/admin@1.0.34`, and `@mango/cli@1.0.51` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- GitHub Release: `v2026.06.29-workflow-return-cli-db-release`.

### Upgrade Notes

- Backend consumers should refresh Mango `1.0.0-SNAPSHOT` dependencies before using workflow task return. Existing databases do not need a new workflow schema migration for this release, but resource synchronization must run so `workflow:task:return` is available to roles.
- Workflow frontends should upgrade `@mango/workflow` to `1.0.18`. Dashboard/widget consumers should upgrade `@mango/grid-widgets@1.0.7`. Projects consuming the aggregate admin package should upgrade `@mango/admin@1.0.34`; shell consumers should upgrade `@mango/admin-shell@1.0.30`.
- New or regenerated business projects should upgrade `@mango/cli` to `1.0.51`, then run `mango pmo sync --project-dir . --sync-shell` or `mango pmo upgrade --project-dir . --sync-shell` and `mango workspace init` in active worktrees.
- Complex workflow definitions with parallel, multi-instance, or repeated user task nodes should configure `targetTaskDefinitionKey` explicitly for return actions instead of relying on the nearest-history default.

### Adoption Verification Plan

- Mango source developer path: install the released CLI, run `mango workspace init`, `mango dev plan`, and `mango dev start` in a clean Mango worktree, then confirm the allocated ports, `.mango/workspace.json`, `.mango/dev-workspace.env`, and source-mode frontend aliases match `mango-pmo/rules/02-dev-environment.md`.
- Existing business project path: upgrade to `@mango/cli@1.0.51`, run `mango pmo upgrade --project-dir . --sync-shell`, verify `mango pmo status --project-dir .` reports `@mango/pmo@1.0.4`, rerun `mango workspace init`, and confirm `mango dev plan` shows the discovered backend/frontend apps and a `mango_dev_*` database.
- Fresh business project path: generate a new project with `@mango/cli@1.0.51`, verify generated `README.md`, `AGENTS.md`, `business-pmo/mango-baseline`, `release-versions.json`, and `mango.dev.json` all reference the CLI-owned workflow, then run `mango workspace init` and `mango dev plan`.
- Permission/resource path: after syncing resources, verify roles can see or grant `workflow:task:return`; without that permission, return actions must remain inaccessible.

### Verification

- `pnpm -C mango-ui --filter @mango/pmo build`
- `pnpm -C mango-ui --filter @mango/pmo check`
- `mvn -q -f mango/pom.xml -pl mango-platform/mango-workflow/mango-workflow-core -am -Dtest=WorkflowNodeActionConfigResolverTest,WorkflowTaskRuntimeServiceIntegrationTest,WorkflowTaskRuntimeServiceImplIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`
- `mvn -q -f mango/pom.xml -pl mango-platform/mango-workflow/mango-workflow-starter -am -DskipTests compile`
- `pnpm -C mango-ui --filter @mango/workflow build`
- `pnpm -C mango-ui --filter @mango/grid-widgets build`
- `pnpm -C mango-ui --filter @mango/workflow-business-example build`
- `pnpm -C mango-ui --filter @mango/admin-shell build`
- `pnpm -C mango-ui --filter @mango/admin build`
- `pnpm -C mango-ui --filter @mango/cli test`
- `pnpm -C mango-ui release:impact --base=v2026.06.27-notice-check-release --head=HEAD`
- `pnpm -C mango-ui package-consumer:typecheck -- --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `pnpm -C mango-ui admin:styles:check`
- `pnpm -C mango-ui admin:module-styles:check`
- `node mango-pmo/tools/audit-module-readmes.mjs`
- `node mango-pmo/tools/audit-readme-source-facts.mjs`
- `node mango-pmo/tools/check-business-guides.mjs`
- `scripts/publish-maven-batch.sh :mango-workflow-api :mango-workflow-core :mango-workflow-starter :mango-workflow-starter-remote --revision 1.0.0-SNAPSHOT`
- `MANGO_SHARED_PUBLISH_GATES_PASSED=1 pnpm -C mango-ui publish:pkg pmo --release-tag=v2026.06.29-workflow-return-cli-db-release --skip-shared-gates`
- `MANGO_SHARED_PUBLISH_GATES_PASSED=1 pnpm -C mango-ui publish:pkg workflow --release-tag=v2026.06.29-workflow-return-cli-db-release --skip-shared-gates`
- `MANGO_SHARED_PUBLISH_GATES_PASSED=1 pnpm -C mango-ui publish:pkg grid-widgets --release-tag=v2026.06.29-workflow-return-cli-db-release --skip-shared-gates`
- `MANGO_SHARED_PUBLISH_GATES_PASSED=1 pnpm -C mango-ui publish:pkg workflow-business-example --release-tag=v2026.06.29-workflow-return-cli-db-release --skip-shared-gates`
- `MANGO_SHARED_PUBLISH_GATES_PASSED=1 pnpm -C mango-ui publish:pkg admin-shell --release-tag=v2026.06.29-workflow-return-cli-db-release --skip-shared-gates`
- `MANGO_SHARED_PUBLISH_GATES_PASSED=1 pnpm -C mango-ui publish:pkg admin --release-tag=v2026.06.29-workflow-return-cli-db-release --skip-shared-gates`
- `MANGO_SHARED_PUBLISH_GATES_PASSED=1 pnpm -C mango-ui publish:pkg cli --release-tag=v2026.06.29-workflow-return-cli-db-release --skip-shared-gates`
- `git diff --check`

## v2026.06.28-cli-dev-manifest-discovery - 2026-06-28

### Fixed

- Published `@mango/cli@1.0.49` with development workspace manifest discovery for existing business projects. `mango pmo sync --sync-shell` and `mango init-dev` can now generate `mango.dev.json` from discovered Spring Boot Maven app POMs and Vite apps instead of assuming fixed `backend` and `frontend` folders.
- Skipped Maven aggregator POMs during CLI manifest generation and emitted confirmation warnings for skipped aggregators or multiple detected backend/frontend apps.
- Documented the discovery rules and troubleshooting path in the `@mango/cli` README.

### Published Packages

- npm: `@mango/cli@1.0.49` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- GitHub Release: `v2026.06.28-cli-dev-manifest-discovery`.

### Upgrade Notes

- Existing business projects with renamed backend or frontend folders should upgrade to `@mango/cli@1.0.49`, then run `mango pmo sync --project-dir . --sync-shell` or `mango init-dev` when no project-owned `mango.dev.json` exists.
- Projects with custom Spring Boot or frontend commands can keep their committed `mango.dev.json` or override local paths through `.mango/dev-workspace.local.json`.
- No backend Maven dependency, database migration, menu data, permission code, tenant configuration, or frontend runtime page change is required for this release.

### Verification

- `node --check mango-ui/packages/mango-cli/src/index.mjs`
- `node --check mango-ui/packages/mango-cli/scripts/check-cli.mjs`
- `pnpm -C mango-ui --filter @mango/cli test`
- `pnpm -C mango-ui release:impact --base=origin/main --head=HEAD`
- `pnpm -C mango-ui admin:styles:check`
- `pnpm -C mango-ui admin:module-styles:check`
- `node mango-pmo/tools/audit-module-readmes.mjs`
- `node mango-pmo/tools/audit-readme-source-facts.mjs`
- `PR_BODY_FILE=.runtime/pr/pr-294-body.md node mango-pmo/tools/check-capability-docs.mjs --base origin/main --head HEAD`
- `git diff --check`

## v2026.06.27-notice-check-release - 2026-06-27

### Fixed

- Published the `mango:check` no-new-violations baseline gate support from PR #287. The Maven plugin can now compare current findings against a JSON baseline and fail only on findings outside that baseline.
- Published the Notice announcement cleanup from PR #288. Announcement query/entity/service code now aligns with the low-risk check cleanup, and upgraded databases receive missing announcement organization/audit fields through `V16__notice_announcement_audit_fields.sql` without rewriting the released V15 migration.
- Updated the versioned PMO baseline and CLI release lock so business projects can sync the current Mango PMO rules, mango-check baseline, and generated release metadata from published npm packages.

### Published Packages

- Maven: `io.mango.tools.maven.plugin:mango-maven-plugin:1.0.0-SNAPSHOT` to `http://nexus.inner.yunxinbaokeji.com/repository/maven-snapshots/`.
- Maven: Notice backend batch `io.mango.platform.notice:mango-notice-api`, `mango-notice-core`, `mango-notice-starter`, and `mango-notice-starter-remote` at `1.0.0-SNAPSHOT` to `http://nexus.inner.yunxinbaokeji.com/repository/maven-snapshots/`.
- npm: `@mango/pmo@1.0.3` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/cli@1.0.48` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- GitHub Release: `v2026.06.27-notice-check-release`.

### Upgrade Notes

- Backend consumers should refresh Mango `1.0.0-SNAPSHOT` dependencies before using the Notice announcement cleanup. Existing databases must run Flyway so `V16__notice_announcement_audit_fields.sql` adds the missing organization and audit fields.
- Projects or CI jobs that use `mvn mango:check -Dmango.check.gate=no-new-violations` can now provide `-Dmango.check.baselineFile=<baseline.json>` to gate only newly introduced findings.
- Existing business projects should upgrade to `@mango/cli@1.0.48` and rerun `mango pmo sync --project-dir .` or `mango pmo upgrade --project-dir .` to receive `@mango/pmo@1.0.3` baseline content.
- No frontend runtime page, menu data, button permission, tenant binding, or business guide behavior changes are required for this release.

### Verification

- `mvn -pl mango-tools/mango-maven-plugin,mango-platform/mango-notice/mango-notice-core,mango-platform/mango-notice/mango-notice-api -am test -DskipTests=false`
- `mvn mango:check -Dmango.check.gate=no-new-violations -Dmango.check.baselineFile=../mango-pmo/baselines/mango-check/no-new-violations-baseline.json -Dmango.check.codeLevelExcludedModules=mango-platform/mango-file-preview -DreportFile=target/mango-check-report.json`
- `pnpm -C mango-ui --filter @mango/pmo build`
- `pnpm -C mango-ui --filter @mango/pmo check`
- `pnpm -C mango-ui --filter @mango/cli test`
- `pnpm -C mango-ui --filter @mango/cli run check:release-versions -- --check-registry --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/ --ignore-registry-package=@mango/pmo --ignore-registry-package=@mango/cli`
- `pnpm -C mango-ui package-consumer:typecheck -- --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `pnpm -C mango-ui admin:styles:check`
- `pnpm -C mango-ui admin:module-styles:check`
- `node mango-pmo/tools/audit-module-readmes.mjs`
- `node mango-pmo/tools/audit-readme-source-facts.mjs`
- `node mango-pmo/tools/check-business-guides.mjs`
- `PR_BODY_FILE=.release-pr-body.md node mango-pmo/tools/check-capability-docs.mjs --base origin/main --head HEAD`
- `scripts/publish-maven-batch.sh :mango-maven-plugin :mango-notice-api :mango-notice-core :mango-notice-starter :mango-notice-starter-remote --revision 1.0.0-SNAPSHOT`
- `MANGO_SHARED_PUBLISH_GATES_PASSED=1 pnpm -C mango-ui publish:pkg pmo --release-tag=v2026.06.27-notice-check-release --skip-shared-gates`
- `MANGO_SHARED_PUBLISH_GATES_PASSED=1 pnpm -C mango-ui publish:pkg cli --release-tag=v2026.06.27-notice-check-release --skip-shared-gates`
- `pnpm -C mango-ui release:verify-npm pmo --version=1.0.3`
- `pnpm -C mango-ui release:verify-npm cli --version=1.0.48`
- `git diff --check`

## v2026.06.27-pmo-cli-baseline-release - 2026-06-27

### Fixed

- Published the PMO baseline EOF blank-line fix from PR #285 so business projects consuming `@mango/pmo` or `@mango/cli` can sync a baseline without trailing blank lines.
- Fixed `publish:pkg cli` so CLI self-publish checks can validate all already-published release locks while excluding the CLI package version that is currently being published.

### Published Packages

- npm: `@mango/pmo@1.0.2` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/cli@1.0.47` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- GitHub Release: `v2026.06.27-pmo-cli-baseline-release`.

### Upgrade Notes

- Existing business projects that synced PMO baseline with an earlier CLI should upgrade to `@mango/cli@1.0.47` and rerun `mango pmo sync --project-dir .` or `mango pmo upgrade --project-dir .`.
- Business projects that consume `@mango/pmo` directly should upgrade to `@mango/pmo@1.0.2`.
- No backend Maven dependency, database migration, menu data, permission code, tenant configuration, or frontend runtime page change is required for this release.

### Verification

- `pnpm -C mango-ui --filter @mango/pmo build`
- `pnpm -C mango-ui --filter @mango/pmo check`
- `pnpm -C mango-ui --filter @mango/cli test`
- `pnpm -C mango-ui --filter @mango/cli run check:release-versions -- --check-registry --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/ --ignore-registry-package=@mango/pmo --ignore-registry-package=@mango/cli`
- `pnpm -C mango-ui publish:pkg cli --release-tag=v2026.06.27-pmo-cli-baseline-release --dry-run`
- `pnpm -C mango-ui package-consumer:typecheck -- --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `pnpm -C mango-ui admin:styles:check`
- `pnpm -C mango-ui admin:module-styles:check`
- `node mango-pmo/tools/audit-module-readmes.mjs`
- `node mango-pmo/tools/audit-readme-source-facts.mjs`
- `node mango-pmo/tools/check-business-guides.mjs`
- `PR_BODY_FILE=.release-pr-body.md node mango-pmo/tools/check-capability-docs.mjs --base origin/main --head HEAD`
- `pnpm -C mango-ui release:verify-npm pmo --version=1.0.2`
- `pnpm -C mango-ui release:verify-npm cli --version=1.0.47`
- `git diff --check`

## v2026.06.27-workflow-history-dialog-release - 2026-06-27

### Fixed

- Published the workflow history dialog title fix from PR #281. Business approval history dialogs now avoid showing a duplicate inner title when opened from the reusable workflow UI components.
- Updated the workflow package release batch and dependent aggregate packages so direct package consumers, admin shell consumers, grid widget consumers, workflow business examples, aggregate admin consumers, and newly generated business projects resolve the same workflow UI fix.

### Published Packages

- npm: `@mango/workflow@1.0.17` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/admin-shell@1.0.29`, `@mango/grid-widgets@1.0.6`, and `@mango/workflow-business-example@1.0.16` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/admin@1.0.33` and `@mango/cli@1.0.46` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- GitHub Release: `v2026.06.27-workflow-history-dialog-release`.

### Upgrade Notes

- Business frontends that consume workflow UI components directly should upgrade to `@mango/workflow@1.0.17`.
- Business frontends that consume admin shell, grid widgets, workflow business example, or the aggregate admin package should upgrade this release batch together: `@mango/admin-shell@1.0.29`, `@mango/grid-widgets@1.0.6`, `@mango/workflow-business-example@1.0.16`, and `@mango/admin@1.0.33`.
- New or regenerated business projects must use `@mango/cli@1.0.46` so generated frontend dependency locks include the same workflow UI release batch.
- No backend Maven dependency, database migration, menu data, permission code, or tenant configuration change is required for this release.

### Verification

- `pnpm -C mango-ui release:impact --base=c97c79be17a7cd9ecefff64e6c7dbbbdcc05b509 --head=HEAD`
- `pnpm -C mango-ui admin:styles:check`
- `pnpm -C mango-ui admin:module-styles:check`
- `pnpm -C mango-ui --filter @mango/workflow build`
- `pnpm -C mango-ui --filter @mango/admin-shell build`
- `pnpm -C mango-ui --filter @mango/grid-widgets build`
- `pnpm -C mango-ui --filter @mango/workflow-business-example build`
- `pnpm -C mango-ui --filter @mango/admin build`
- `pnpm -C mango-ui --filter @mango/cli test`
- `pnpm -C mango-ui --filter @mango/cli run check:release-versions`
- `pnpm -C mango-ui package-consumer:typecheck -- --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `pnpm -C mango-ui release:verify-npm workflow --version=1.0.17`
- `pnpm -C mango-ui release:verify-npm admin-shell --version=1.0.29`
- `pnpm -C mango-ui release:verify-npm grid-widgets --version=1.0.6`
- `pnpm -C mango-ui release:verify-npm workflow-business-example --version=1.0.16`
- `pnpm -C mango-ui release:verify-npm admin --version=1.0.33`
- `pnpm -C mango-ui release:verify-npm cli --version=1.0.46`
- `git diff --check`

## v2026.06.27-admin-shell-menu-redirect-release - 2026-06-27

### Fixed

- Published the Admin Shell directory menu redirect fix from issue #274. Directory menu redirects now only take effect when the target page is visible and runnable for the current user; otherwise Admin Shell falls back to the first accessible child page in the visible menu tree.
- Updated the aggregate admin package and CLI release locks so direct consumers, aggregate consumers, and newly generated business projects can receive the same Admin Shell fix.

### Published Packages

- npm: `@mango/admin-shell@1.0.28` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/admin@1.0.32` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/cli@1.0.45` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- GitHub Release: `v2026.06.27-admin-shell-menu-redirect-release`.

### Upgrade Notes

- Business frontends that consume the admin shell directly should upgrade to `@mango/admin-shell@1.0.28`.
- Business frontends that consume the aggregate admin package should upgrade to `@mango/admin@1.0.32`.
- New or regenerated business projects must use `@mango/cli@1.0.45` so generated frontend dependency locks include `@mango/admin-shell@1.0.28` and `@mango/admin@1.0.32`.
- No backend Maven dependency, database migration, menu data, permission code, or tenant configuration change is required for this release.

### Verification

- `pnpm install --lockfile-only`
- `pnpm --filter @mango/admin-shell test`
- `pnpm --filter @mango/admin-shell build`
- `pnpm --filter @mango/admin build`
- `pnpm --filter @mango/cli test`
- `pnpm --filter @mango/cli run check:release-versions`
- `pnpm admin:styles:check`
- `pnpm admin:module-styles:check`
- `pnpm package-exports:check`
- `pnpm package-consumer:typecheck -- --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `node mango-pmo/tools/audit-module-readmes.mjs`
- `node mango-pmo/tools/audit-readme-source-facts.mjs`
- `node mango-pmo/tools/check-business-guides.mjs`
- `PR_BODY_FILE=.release-pr-body.md node mango-pmo/tools/check-capability-docs.mjs --base origin/main --head HEAD`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/admin-shell --version=1.0.28 --tag=v2026.06.27-admin-shell-menu-redirect-release --check-github-release`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/admin --version=1.0.32 --tag=v2026.06.27-admin-shell-menu-redirect-release --check-github-release`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/cli --version=1.0.45 --tag=v2026.06.27-admin-shell-menu-redirect-release --check-github-release`
- `git diff --check`

## v2026.06.27-system-component-release - 2026-06-27

### Fixed

- Published the updated `@mango/system` component package so business frontends can consume the latest system UI build through npm-hosted.
- Updated the direct frontend packages that depend on `@mango/system`, plus the aggregate `@mango/admin` package and `@mango/cli` release lock, so new, regenerated, and upgraded business projects resolve a consistent system component version.

### Published Packages

- npm: `@mango/system@1.0.11` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/admin-pages@1.0.12`, `@mango/admin-shell@1.0.27`, `@mango/calendar@1.0.13`, `@mango/cms@1.0.2`, `@mango/file@1.0.13`, `@mango/grid-widgets@1.0.5`, `@mango/job@1.0.5`, `@mango/notice@1.0.14`, `@mango/numgen@1.0.13`, `@mango/payment@1.0.4`, `@mango/template@1.0.13`, `@mango/workflow@1.0.16`, and `@mango/workflow-business-example@1.0.15` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/admin@1.0.31` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/cli@1.0.44` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- GitHub Release: `v2026.06.27-system-component-release`.

### Upgrade Notes

- Business frontends that consume system pages directly should upgrade to `@mango/system@1.0.11`.
- Business frontends that consume the aggregate admin package should upgrade to `@mango/admin@1.0.31`.
- Business frontends that consume optional modules directly should upgrade this frontend package batch together, including `@mango/admin-pages@1.0.12`, `@mango/admin-shell@1.0.27`, `@mango/calendar@1.0.13`, `@mango/cms@1.0.2`, `@mango/file@1.0.13`, `@mango/grid-widgets@1.0.5`, `@mango/job@1.0.5`, `@mango/notice@1.0.14`, `@mango/numgen@1.0.13`, `@mango/payment@1.0.4`, `@mango/template@1.0.13`, `@mango/workflow@1.0.16`, and `@mango/workflow-business-example@1.0.15`.
- New or regenerated business projects must use `@mango/cli@1.0.44` so generated frontend dependency locks include this release batch.

### Verification

- `pnpm install --lockfile-only`
- `pnpm --filter @mango/system build`
- `pnpm --filter @mango/admin-pages build`
- `pnpm --filter @mango/admin-shell build`
- `pnpm --filter @mango/calendar build`
- `pnpm --filter @mango/cms build`
- `pnpm --filter @mango/file build`
- `pnpm --filter @mango/grid-widgets build`
- `pnpm --filter @mango/job build`
- `pnpm --filter @mango/notice build`
- `pnpm --filter @mango/numgen build`
- `pnpm --filter @mango/payment build`
- `pnpm --filter @mango/template build`
- `pnpm --filter @mango/workflow build`
- `pnpm --filter @mango/workflow-business-example build`
- `pnpm --filter @mango/admin build`
- `pnpm --filter @mango/cli test`
- `pnpm --filter @mango/cli run check:release-versions`
- `pnpm admin:styles:check`
- `pnpm admin:module-styles:check`
- `pnpm package-consumer:typecheck -- --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `node mango-pmo/tools/audit-module-readmes.mjs`
- `node mango-pmo/tools/audit-readme-source-facts.mjs`
- `node mango-pmo/tools/check-business-guides.mjs`
- `PR_BODY_FILE=.release-pr-body.md node mango-pmo/tools/check-capability-docs.mjs --base origin/main --head HEAD`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/system --version=1.0.11 --tag=v2026.06.27-system-component-release --check-github-release`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/admin-pages --version=1.0.12 --tag=v2026.06.27-system-component-release --check-github-release`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/admin-shell --version=1.0.27 --tag=v2026.06.27-system-component-release --check-github-release`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/calendar --version=1.0.13 --tag=v2026.06.27-system-component-release --check-github-release`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/cms --version=1.0.2 --tag=v2026.06.27-system-component-release --check-github-release`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/file --version=1.0.13 --tag=v2026.06.27-system-component-release --check-github-release`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/grid-widgets --version=1.0.5 --tag=v2026.06.27-system-component-release --check-github-release`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/job --version=1.0.5 --tag=v2026.06.27-system-component-release --check-github-release`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/notice --version=1.0.14 --tag=v2026.06.27-system-component-release --check-github-release`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/numgen --version=1.0.13 --tag=v2026.06.27-system-component-release --check-github-release`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/payment --version=1.0.4 --tag=v2026.06.27-system-component-release --check-github-release`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/template --version=1.0.13 --tag=v2026.06.27-system-component-release --check-github-release`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/workflow --version=1.0.16 --tag=v2026.06.27-system-component-release --check-github-release`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/workflow-business-example --version=1.0.15 --tag=v2026.06.27-system-component-release --check-github-release`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/admin --version=1.0.31 --tag=v2026.06.27-system-component-release --check-github-release`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/cli --version=1.0.44 --tag=v2026.06.27-system-component-release --check-github-release`
- `git diff --check`

## v2026.06.26-notice-workflow-release - 2026-06-26

### New

- Added Notice announcement management for admin publishing and user-side announcement reading/confirmation. Announcement targets support all users, organizations, roles, and selected users, with recipient snapshots scoped by tenant.
- Added reusable `@mango/workflow` business approval detail UI components: `WorkflowLayout`, `WorkflowSidebar`, instance summary/progress, definition graph dialog, and business application history dialog.

### Fixed

- Kept the workflow "My Applications" page compatible with both business application records and directly started process instances. Status-filtered views still use business application records, while the default list also includes direct process instances and deduplicates rows by process instance ID.
- Scoped the workflow task detail approval action bar to the left content column. The buttons are centered under the approval content and stay sticky at the bottom of that column when the content scrolls, without extending below the right workflow sidebar.
- Synchronized the previously published frontend package release lock from `v2026.06.26-frontend-release-missing-widgets-system` back into `main` before this release so source package versions no longer lag npm-hosted.

### Published Packages

- npm: `@mango/notice@1.0.13` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/workflow@1.0.15` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/workflow-business-example@1.0.14` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/grid-widgets@1.0.4`, `@mango/admin-shell@1.0.26`, `@mango/admin@1.0.30`, and `@mango/cli@1.0.43` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- Maven: `mango-notice-api`, `mango-notice-core`, and `mango-notice-starter` on the `1.0.0-SNAPSHOT` line to `http://nexus.inner.yunxinbaokeji.com/repository/maven-snapshots/`.
- GitHub Release: `v2026.06.26-notice-workflow-release`.

### Upgrade Notes

- Backend consumers should refresh Mango `1.0.0-SNAPSHOT` dependencies and rerun Flyway migrations to receive Notice announcement tables and starter endpoints.
- Business frontends that consume the aggregate admin package should upgrade to `@mango/admin@1.0.30`.
- Business frontends that consume the admin shell directly should upgrade to `@mango/admin-shell@1.0.26`.
- Business frontends that embed Notice, Workflow, Workflow Business Example, or Grid Widgets directly should upgrade to `@mango/notice@1.0.13`, `@mango/workflow@1.0.15`, `@mango/workflow-business-example@1.0.14`, and `@mango/grid-widgets@1.0.4` together.
- New or regenerated business projects must use `@mango/cli@1.0.43` so generated frontend dependency locks include this release batch.

### Verification

- `pnpm install --lockfile-only`
- `pnpm --filter @mango/notice build`
- `pnpm --filter @mango/workflow build`
- `pnpm --filter @mango/workflow-business-example build`
- `pnpm --filter @mango/grid-widgets build`
- `pnpm --filter @mango/admin-shell build`
- `pnpm --filter @mango/admin build`
- `pnpm --filter @mango/cli test`
- `pnpm --filter @mango/cli run check:release-versions`
- `pnpm admin:styles:check`
- `pnpm admin:module-styles:check`
- `pnpm package-consumer:typecheck -- --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `mvn -f mango/pom.xml -pl :mango-notice-starter -am test`
- `scripts/publish-maven-batch.sh :mango-notice-api :mango-notice-core :mango-notice-starter --revision 1.0.0-SNAPSHOT`
- `node mango-pmo/tools/audit-module-readmes.mjs`
- `node mango-pmo/tools/audit-readme-source-facts.mjs`
- `node mango-pmo/tools/check-business-guides.mjs`
- `PR_BODY_FILE=.release-pr-body.md node mango-pmo/tools/check-capability-docs.mjs --base origin/main --head HEAD`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/notice --version=1.0.13 --tag=v2026.06.26-notice-workflow-release --check-github-release`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/workflow --version=1.0.15 --tag=v2026.06.26-notice-workflow-release --check-github-release`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/workflow-business-example --version=1.0.14 --tag=v2026.06.26-notice-workflow-release --check-github-release`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/grid-widgets --version=1.0.4 --tag=v2026.06.26-notice-workflow-release --check-github-release`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/admin-shell --version=1.0.26 --tag=v2026.06.26-notice-workflow-release --check-github-release`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/admin --version=1.0.30 --tag=v2026.06.26-notice-workflow-release --check-github-release`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/cli --version=1.0.43 --tag=v2026.06.26-notice-workflow-release --check-github-release`
- `git diff --check`

## v2026.06.26-frontend-release-missing-widgets-system - 2026-06-26

### Fixed

- Published the already-implemented workbench calendar widget in `@mango/grid-widgets@1.0.3`; the previous `@mango/grid-widgets@1.0.2` tarball did not contain `dist/calendar.js` or `dist/system/calendar/**`.
- Published the updated system configuration page and `SystemConfigPanel` in `@mango/system@1.0.10`; the previous `@mango/system@1.0.9` tarball did not contain the panel component.
- Updated the dependent frontend release batch, `@mango/cli@1.0.42`, and the business starter lock so generated and upgraded business projects resolve the fixed frontend package set.

### Published Packages

- npm: `@mango/grid-widgets@1.0.3` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/system@1.0.10` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/admin-pages@1.0.11` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/admin-shell@1.0.25` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/admin@1.0.29` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/calendar@1.0.12`, `@mango/cms@1.0.1`, `@mango/file@1.0.12`, `@mango/job@1.0.4`, `@mango/notice@1.0.12`, `@mango/numgen@1.0.12`, `@mango/payment@1.0.3`, `@mango/template@1.0.12`, `@mango/workflow@1.0.14`, and `@mango/workflow-business-example@1.0.13` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/cli@1.0.42` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- GitHub Release: `v2026.06.26-frontend-release-missing-widgets-system`.

### Upgrade Notes

- Business frontends that consume the aggregate admin package should upgrade to `@mango/admin@1.0.29`.
- Business frontends that consume the admin shell directly should upgrade to `@mango/admin-shell@1.0.25`.
- Business frontends that consume grid widgets directly should upgrade to `@mango/grid-widgets@1.0.3` and keep importing `@mango/grid-widgets/style.css`.
- Business frontends that consume system pages directly should upgrade to `@mango/system@1.0.10`.
- Business frontends that consume optional admin feature packages should upgrade the dependent package set together: `@mango/calendar@1.0.12`, `@mango/cms@1.0.1`, `@mango/file@1.0.12`, `@mango/job@1.0.4`, `@mango/notice@1.0.12`, `@mango/numgen@1.0.12`, `@mango/payment@1.0.3`, `@mango/template@1.0.12`, `@mango/workflow@1.0.14`, and `@mango/workflow-business-example@1.0.13`.
- New or regenerated business projects must use `@mango/cli@1.0.42` so generated frontend dependency locks include this release batch.

### Verification

- `gh issue create --repo HardyDou/mango ...` created Issue #264.
- `pnpm install --lockfile-only`
- `pnpm --filter @mango/grid-widgets build`
- `pnpm --filter @mango/system build`
- `pnpm --filter @mango/admin-pages build`
- `pnpm --filter @mango/admin-shell build`
- `pnpm --filter @mango/admin build`
- `pnpm --filter @mango/cli test`
- `pnpm --filter @mango/cli run check:release-versions`
- `pnpm admin:styles:check`
- `pnpm admin:module-styles:check`
- `npm pack @mango/grid-widgets@1.0.3 --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `npm pack @mango/system@1.0.10 --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`

## v2026.06.26-cms-demo-identity-security - 2026-06-26

### New

- Added identity security policy baseline for first-login forced password change, password complexity hints and validation, login-failure lockout, timed unlock behavior, and admin-side user unlock/reset actions.
- Added default workbench layout data so clean environments can show the expected admin home widgets without manual layout setup.
- Added CMS demo data for the help, enterprise, and demo public sites, including site settings, domains, categories, navigation, articles, publish relations, and advertisements.
- Registered local frontend app ports in workspace configuration so each worktree can run its own admin shell, CMS admin app, and public site apps through environment-driven ports.

### Fixed

- Aligned failed-login lockout handling with the identity security policy, including persisted locking for existing users and KV-backed tracking for nonexistent usernames.
- Fixed CMS demo seed ownership so the default admin data scope can see seeded site and category records.

### Published Packages

- npm: `@mango/common@1.0.11` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/auth@1.0.9` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/rbac@1.0.9` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/workflow@1.0.13` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/admin-shell@1.0.24` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/admin@1.0.28` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/cli@1.0.41` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- Maven: backend artifacts remain on the existing `1.0.0-SNAPSHOT` line.
- GitHub Release: `v2026.06.26-cms-demo-identity-security`.

### Upgrade Notes

- Backend consumers should refresh Mango `1.0.0-SNAPSHOT` dependencies and rerun Flyway migrations to receive identity security policy columns and CMS demo seed data.
- Business frontends that consume the aggregate admin package should upgrade to `@mango/admin@1.0.28`.
- Business frontends that consume the admin shell directly should upgrade to `@mango/admin-shell@1.0.24`.
- Business frontends that embed auth, RBAC, workflow, or common UI packages directly should upgrade to `@mango/auth@1.0.9`, `@mango/rbac@1.0.9`, `@mango/workflow@1.0.13`, and `@mango/common@1.0.11` together.
- New projects should use `@mango/cli@1.0.41` so generated dependency locks include this release batch.
- Business projects using local worktrees should rerun `scripts/dev-workspace.sh init` only when a workspace has no existing `.mango/dev-workspace.env`; existing workspaces keep their current port assignments.
- Public CMS demo apps now rely on seeded CMS domains for `127.0.0.1:5191`, `127.0.0.1:5192`, and `127.0.0.1:5193` when using the default main-workspace port set.

### Verification

- `git diff --check`
- `PR_BODY_FILE=/tmp/pr-261-body-current.md node mango-pmo/tools/check-capability-docs.mjs --base origin/main^1 --head origin/main`
- `node mango-ui/packages/mango-cli/src/index.mjs validate`
- `bash -n scripts/dev-workspace.sh`
- `mvn -f mango/pom.xml -pl :mango-auth-starter -am test`
- `mvn -f mango/pom.xml -pl :mango-identity-core -am test`
- `pnpm admin:styles:check`
- `pnpm admin:module-styles:check`
- `pnpm package-consumer:typecheck -- --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `node scripts/check-release-notes.mjs --package=@mango/common --version=1.0.11 --tag=v2026.06.26-cms-demo-identity-security --check-github-release`
- `node scripts/check-release-notes.mjs --package=@mango/auth --version=1.0.9 --tag=v2026.06.26-cms-demo-identity-security --check-github-release`
- `node scripts/check-release-notes.mjs --package=@mango/rbac --version=1.0.9 --tag=v2026.06.26-cms-demo-identity-security --check-github-release`
- `node scripts/check-release-notes.mjs --package=@mango/workflow --version=1.0.13 --tag=v2026.06.26-cms-demo-identity-security --check-github-release`
- `node scripts/check-release-notes.mjs --package=@mango/admin-shell --version=1.0.24 --tag=v2026.06.26-cms-demo-identity-security --check-github-release`
- `node scripts/check-release-notes.mjs --package=@mango/admin --version=1.0.28 --tag=v2026.06.26-cms-demo-identity-security --check-github-release`
- `node scripts/check-release-notes.mjs --package=@mango/cli --version=1.0.41 --tag=v2026.06.26-cms-demo-identity-security --check-github-release`
- CMS V10 Flyway seed SQL was executed repeatably against the local main-workspace database during PR verification.

## v2026.06.26-resource-identity-auth-domain - 2026-06-26

### New

- Added Resource Registry baseline declarations for authorization roles, role data scopes, subject-role bindings, organization units, posts, identity users, and member org/post bindings. This lets clean deployments or demo/bootstrap projects initialize RBAC, organization, post, and demo account baseline data through resource declarations instead of manual SQL. User password security policy enforcement remains out of scope and is tracked separately by Issue #250.
- Added a workbench calendar widget to `@mango/grid-widgets@1.0.2` and registered it in the admin shell home view.
- Improved the workbench user profile widget layout while keeping the existing `@mango/grid-widgets@1.0.2` package line.
- Added Workflow start entry visibility for business-embedded processes. Workflow definitions can now be marked as hidden from the approval center start-process list while remaining startable through business-context Workflow APIs.

### Fixed

- Injected the `AUTH` business domain from `mango-auth-starter` resource declarations so notification business configuration can group and filter authentication events.
- Updated `@mango/notice@1.0.11` business-domain selectors and notice pages to load enabled domains, filter message definitions by domain, and keep receive settings compatible with the existing business-type API.

### Published Packages

- No npm package version bump in this release. Source changes remain on the existing package versions: `@mango/grid-widgets@1.0.2` and `@mango/notice@1.0.11`.
- Maven: backend artifacts remain on the existing `1.0.0-SNAPSHOT` line.
- GitHub Release: `v2026.06.26-resource-identity-auth-domain`.

### Upgrade Notes

- Backend consumers should refresh Mango `1.0.0-SNAPSHOT` dependencies to receive Resource Registry handlers for authorization, organization, identity, and the AUTH business domain resource.
- Business projects that consume the existing admin source line should rebuild with `@mango/grid-widgets@1.0.2` and `@mango/notice@1.0.11`; no npm package version upgrade is required for this source release.
- Resource baseline deployments can now declare roles, role data scopes, subject-role bindings, org units, posts, identity users, and member org/post bindings through Resource Registry YAML.
- AUTH notification business types can be grouped under the `AUTH` domain after the resource sync writes `biz_domain.domain_code=AUTH`.

### Fixed

- Added identity security policy baseline for first-login forced password change, password complexity hints, login-failure lockout, and timed unlock behavior.
- Extended the user management backend with password reset, forced password reset, and unlock actions for locked users.
- Updated auth and identity validation so weak password changes do not consume forced-change tickets before validation succeeds.

### Verification

- `mvn -f mango/pom.xml -pl mango-platform/mango-workflow/mango-workflow-api -am -DskipTests install`
- `mvn -f mango/pom.xml -pl mango-platform/mango-workflow/mango-workflow-core -Dtest=WorkflowDefinitionServiceImplTest test`
- `pnpm -F @mango/workflow build`
- `mvn -pl :mango-resource-api,:mango-authorization-api,:mango-authorization-starter,:mango-org-starter,:mango-identity-starter -am test`
- `mvn -f mango/pom.xml -pl :mango-auth-starter -am test`
- `pnpm --filter @mango/grid-widgets build`
- `pnpm --filter @mango/notice build`
- `pnpm admin:styles:check`
- `pnpm admin:module-styles:check`
- `git diff --check`
- `PR_BODY_FILE=.pr-body.md node mango-pmo/tools/check-capability-docs.mjs --base origin/main --head HEAD`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/grid-widgets --version=1.0.2`
- `node mango-ui/scripts/check-release-notes.mjs --package=@mango/notice --version=1.0.11`

## v2026.06.26-pmo-batch-release-rules - 2026-06-26

### Fixed

- Added a PMO multi-package release gate requiring shared batch checks to run once before per-package publish actions.
- Added guarded `--skip-shared-gates` support to `pnpm publish:pkg` for releases that already completed shared package-consumer validation.
- Updated the published PMO baseline lock used by `@mango/cli`.

### Published Packages

- npm: `@mango/pmo@1.0.1` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/cli@1.0.40` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- GitHub Release: `v2026.06.26-pmo-batch-release-rules`.

### Upgrade Notes

- Existing business projects should upgrade to `@mango/cli@1.0.40` and run `mango pmo sync --project-dir .` to receive the multi-package release gate.
- Mango release agents must run shared release gates once per release batch, then publish each package with per-package build, registry verification, and tarball verification.

### Verification

- `git diff --check`
- `pnpm --filter @mango/pmo build`
- `pnpm --filter @mango/pmo check`
- `pnpm --filter @mango/cli test`
- `pnpm admin:styles:check`
- `pnpm admin:module-styles:check`
- `node scripts/check-release-notes.mjs --package=@mango/pmo --version=1.0.1`
- `node scripts/check-release-notes.mjs --package=@mango/cli --version=1.0.40`
- `pnpm package-consumer:typecheck -- --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `MANGO_SHARED_PUBLISH_GATES_PASSED=1 pnpm publish:pkg pmo --release-tag=v2026.06.26-pmo-batch-release-rules --skip-shared-gates`
- `MANGO_SHARED_PUBLISH_GATES_PASSED=1 pnpm publish:pkg cli --release-tag=v2026.06.26-pmo-batch-release-rules --skip-shared-gates`
- `npm view @mango/pmo@1.0.1 version --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `npm view @mango/cli@1.0.40 version --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`

## v2026.06.26-grid-widgets-style-main-release - 2026-06-26

### Fixed

- Published `@mango/grid-widgets@1.0.2` from main so the `./style.css` export ships the real widget CSS artifact.
- Kept npm publish validation for exported `style.css` content so empty JavaScript placeholder style artifacts fail publication.
- Updated `@mango/admin-shell@1.0.23`, `@mango/admin@1.0.27`, and `@mango/cli@1.0.39` locks so business projects resolve `@mango/grid-widgets@1.0.2`.

### Published Packages

- npm: `@mango/grid-widgets@1.0.2` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/admin-shell@1.0.23` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/admin@1.0.27` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/cli@1.0.39` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- GitHub Release: `v2026.06.26-grid-widgets-style-main-release`.

### Upgrade Notes

- Business frontends that depend on `@mango/admin` should upgrade to `@mango/admin@1.0.27`.
- Business frontends that depend on `@mango/admin-shell` directly should upgrade to `@mango/admin-shell@1.0.23`.
- Business frontends that depend on `@mango/grid-widgets` directly should upgrade to `@mango/grid-widgets@1.0.2` and keep importing `@mango/grid-widgets/style.css`.
- New projects should use `@mango/cli@1.0.39` so generated dependency locks include the fixed widget package.

### Verification

- `git diff --check`
- `pnpm --filter @mango/grid-widgets build`
- `pnpm admin:styles:check`
- `pnpm admin:module-styles:check`
- `pnpm --filter @mango/admin-shell build`
- `pnpm --filter @mango/admin build`
- `pnpm --filter @mango/cli test`
- `node scripts/check-release-notes.mjs --package=@mango/grid-widgets --version=1.0.2`
- `node scripts/check-release-notes.mjs --package=@mango/admin-shell --version=1.0.23`
- `node scripts/check-release-notes.mjs --package=@mango/admin --version=1.0.27`
- `node scripts/check-release-notes.mjs --package=@mango/cli --version=1.0.39`
- `pnpm publish:pkg grid-widgets --release-tag=v2026.06.26-grid-widgets-style-main-release`
- `pnpm publish:pkg admin-shell --release-tag=v2026.06.26-grid-widgets-style-main-release`
- `pnpm publish:pkg admin --release-tag=v2026.06.26-grid-widgets-style-main-release`
- `pnpm publish:pkg cli --release-tag=v2026.06.26-grid-widgets-style-main-release`
- `npm view @mango/grid-widgets@1.0.2 version --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `npm view @mango/admin-shell@1.0.23 version --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `npm view @mango/admin@1.0.27 version --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `npm view @mango/cli@1.0.39 version --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`

## v2026.06.25-cms-platform - 2026-06-25

### New

- Released the Mango CMS platform module with backend API/core/starter artifacts, Flyway migrations, tenant-aware admin APIs, public site APIs, CMS menu resources, and file-center based media handling.
- Added the `@mango/cms` admin package with site, category, content, publishing, navigation, advertisement, and delivery management pages, plus the `@mango/cms/admin-pages` and `@mango/cms/style.css` public entries.
- Added the `@mango/site-shell` frontend package for public CMS site rendering, including site resolution, navigation, category, advertisement, content listing, content detail, SEO, and public media URL helpers.
- Integrated CMS into the aggregate admin package, the admin shell micro-frontend runtime configuration, and the CLI full/custom module metadata so generated business projects can include CMS by default.

### Fixed

- Aligned CMS frontend package publication metadata so `@mango/cms` and `@mango/site-shell` publish `dist` artifacts without leaking repository `src` files.
- Bumped the aggregate admin package and CLI release lock so business consumers can resolve the newly published CMS package set from Nexus.

### Published Packages

- npm: `@mango/cms@1.0.0` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/site-shell@1.0.0` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/admin@1.0.26` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/cli@1.0.38` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- Maven: Mango backend artifacts remain on `1.0.0-SNAPSHOT`; CMS artifacts are published under `io.mango.platform.cms` to `http://nexus.inner.yunxinbaokeji.com/repository/maven-snapshots/`.
- GitHub Release: `v2026.06.25-cms-platform`.

### Upgrade Notes

- Backend consumers should refresh Mango `1.0.0-SNAPSHOT` dependencies and add `io.mango.platform.cms:mango-cms-starter` for local CMS deployment or `io.mango.platform.cms:mango-cms-starter-remote` for remote deployment.
- New or regenerated business projects should use `@mango/cli@1.0.38` so generated backend module metadata, admin module metadata, and release locks include CMS.
- Business frontends that consume the aggregate admin package should upgrade to `@mango/admin@1.0.26`; this resolves `@mango/cms@1.0.0` and keeps the generated admin style aggregation aligned.
- Business frontends that embed CMS admin pages directly should install `@mango/cms@1.0.0` and import `@mango/cms/style.css`.
- Public site frontends should install `@mango/site-shell@1.0.0` and call the CMS public APIs through the site shell helpers instead of hardcoding open CMS endpoints.

### Verification

- `git diff --check`
- `pnpm admin:styles:check`
- `pnpm admin:module-styles:check`
- `pnpm package-exports:check`
- `pnpm --filter @mango/cms build`
- `pnpm --filter @mango/site-shell build`
- `pnpm --filter @mango/admin build`
- `pnpm --filter @mango/cli test`
- `mvn -f mango/pom.xml -pl :mango-cms-core,:mango-cms-starter -am test`
- `node scripts/check-release-notes.mjs --package=@mango/cms --version=1.0.0`
- `node scripts/check-release-notes.mjs --package=@mango/site-shell --version=1.0.0`
- `node scripts/check-release-notes.mjs --package=@mango/admin --version=1.0.26`
- `node scripts/check-release-notes.mjs --package=@mango/cli --version=1.0.38`
- `scripts/publish-maven-module.sh mango-platform/mango-cms --also-make`
- `pnpm publish:pkg cms --release-tag=v2026.06.25-cms-platform`
- `pnpm publish:pkg site-shell --release-tag=v2026.06.25-cms-platform`
- `pnpm publish:pkg admin --release-tag=v2026.06.25-cms-platform`
- `pnpm publish:pkg cli --release-tag=v2026.06.25-cms-platform`
- `npm view @mango/cms@1.0.0 version --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `npm view @mango/site-shell@1.0.0 version --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `npm view @mango/admin@1.0.26 version --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `npm view @mango/cli@1.0.38 version --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`

## v2026.06.25-grid-widgets-style-artifact - 2026-06-25

### Fixed

- Fixed `@mango/grid-widgets@1.0.1` so the published `./style.css` export contains the real grid widget CSS instead of the invalid 11-byte `export {};` artifact.
- Added npm publish tarball validation for exported `style.css` content so empty or JavaScript placeholder style artifacts fail publication.
- Updated `@mango/admin-shell@1.0.22`, `@mango/admin@1.0.25`, and `@mango/cli@1.0.37` locks so business projects resolve `@mango/grid-widgets@1.0.1`.

### Published Packages

- npm: `@mango/grid-widgets@1.0.1` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/admin-shell@1.0.22` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/admin@1.0.25` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/cli@1.0.37` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- GitHub Release: `v2026.06.25-grid-widgets-style-artifact`.

### Upgrade Notes

- Business frontends that depend on `@mango/admin` should upgrade to `@mango/admin@1.0.25`.
- Business frontends that depend on `@mango/admin-shell` directly should upgrade to `@mango/admin-shell@1.0.22`.
- Business frontends that depend on `@mango/grid-widgets` directly should upgrade to `@mango/grid-widgets@1.0.1` and keep importing `@mango/grid-widgets/style.css`.
- New projects should use `@mango/cli@1.0.37` so generated dependency locks include the fixed widget package.

### Verification

- `pnpm --filter @mango/grid-widgets build`
- `pnpm admin:styles:check`
- `pnpm admin:module-styles:check`
- `pnpm --filter @mango/admin-shell build`
- `pnpm --filter @mango/admin build`
- `pnpm --filter @mango/cli test`
- `node scripts/check-release-notes.mjs --package=@mango/grid-widgets --version=1.0.1`
- `node scripts/check-release-notes.mjs --package=@mango/admin-shell --version=1.0.22`
- `node scripts/check-release-notes.mjs --package=@mango/admin --version=1.0.25`
- `node scripts/check-release-notes.mjs --package=@mango/cli --version=1.0.37`
- `npm pack @mango/grid-widgets@1.0.1 --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`

## v2026.06.25-workflow-return-path - 2026-06-25

### Fixed

- Added safe business return-path support to the Workflow standard task detail page. Business modules can pass `returnPath=/business/risk/reviews` and optional `returnQuery=scope%3DTODO` so the top-level return button goes back to the originating business workspace.
- Reused the same safe business return target after task actions complete, so approve/reject/claim/unclaim no longer force business users into Workflow todo/done lists when a valid `returnPath` is present.
- Hardened `returnPath` validation to allow only same-site absolute paths and reject external URLs, protocol-relative URLs, empty values, query/hash-in-path values, backslashes, and control characters.
- Updated task-detail unit coverage for business return paths, unsafe URL fallback, legacy `from=initiated/done/todo` fallback, and post-action navigation.

### Published Packages

- npm: `@mango/workflow@1.0.12` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/workflow-business-example@1.0.12` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/grid-widgets@1.0.1` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/admin-shell@1.0.22` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/admin@1.0.25` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/cli@1.0.37` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- Maven: no backend artifact changes. Mango backend artifacts remain on the existing `1.0.0-SNAPSHOT` line.
- GitHub Release: `v2026.06.25-workflow-return-path`.

### Upgrade Notes

- Business frontends that enter Workflow task detail from a business workspace should pass a same-site `returnPath`, for example `/business/risk/reviews`, and optional `returnQuery` for business tab state.
- Business frontends that consume Workflow directly should upgrade to `@mango/workflow@1.0.12`.
- Business frontends that consume the Workflow business example package should upgrade to `@mango/workflow-business-example@1.0.12`.
- Business frontends that consume grid widgets should upgrade to `@mango/grid-widgets@1.0.1` so widget dependencies resolve the updated Workflow package.
- Business frontends that consume the aggregate admin package should upgrade to `@mango/admin@1.0.25` so its dependency lock resolves `@mango/admin-shell@1.0.22` and `@mango/workflow@1.0.12`.
- New or regenerated business projects should use `@mango/cli@1.0.37` so the generated release locks include the updated Workflow/Admin package set.
- No backend dependency or database migration changes are required for this release.

### Verification

- `git diff --check`
- `node_modules/.pnpm/node_modules/.bin/vitest run packages/workflow/src/views/task-detail/__tests__/taskDetail.spec.ts --config .runtime/vitest-workflow-task-detail.config.ts`
- `pnpm -F @mango/workflow build`
- `pnpm -F @mango/workflow-business-example build`
- `pnpm -F @mango/grid-widgets build`
- `pnpm -F @mango/admin-shell build`
- `pnpm -F @mango/admin build`
- `pnpm --filter @mango/cli test`
- `node scripts/check-release-notes.mjs --package=@mango/workflow --version=1.0.12`
- `node scripts/check-release-notes.mjs --package=@mango/workflow-business-example --version=1.0.12`
- `node scripts/check-release-notes.mjs --package=@mango/grid-widgets --version=1.0.1`
- `node scripts/check-release-notes.mjs --package=@mango/admin-shell --version=1.0.22`
- `node scripts/check-release-notes.mjs --package=@mango/admin --version=1.0.25`
- `node scripts/check-release-notes.mjs --package=@mango/cli --version=1.0.37`
- `pnpm publish:pkg workflow --release-tag=v2026.06.25-workflow-return-path`
- `pnpm publish:pkg workflow-business-example --release-tag=v2026.06.25-workflow-return-path`
- `pnpm publish:pkg grid-widgets --release-tag=v2026.06.25-workflow-return-path`
- `pnpm publish:pkg admin-shell --release-tag=v2026.06.25-workflow-return-path`
- `pnpm publish:pkg admin --release-tag=v2026.06.25-workflow-return-path`
- `pnpm publish:pkg cli --release-tag=v2026.06.25-workflow-return-path`
- `npm view @mango/workflow@1.0.12 version --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `npm view @mango/workflow-business-example@1.0.12 version --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `npm view @mango/grid-widgets@1.0.1 version --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `npm view @mango/admin-shell@1.0.22 version --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `npm view @mango/admin@1.0.25 version --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `npm view @mango/cli@1.0.37 version --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`

## v2026.06.25-cli-pmo-resolution - 2026-06-25

### Fixed

- Published `@mango/cli@1.0.36` to fix PMO baseline package resolution in pnpm business projects. CLI PMO commands now resolve `@mango/pmo` through Node package resolution before falling back to the bundled CLI template baseline.
- Added CLI regression coverage for the published pnpm layout where `@mango/pmo` is installed beside `@mango/cli` under `.pnpm/.../node_modules/@mango`.

### Published Packages

- npm: `@mango/cli@1.0.36` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- GitHub Release: `v2026.06.25-cli-pmo-resolution`.

### Upgrade Notes

- New machines should install the CLI globally with `npm install -g @mango/cli@1.0.36 --registry http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`.
- Existing business projects that synced PMO baseline with `@mango/cli@1.0.35` should upgrade the CLI and rerun `mango pmo sync --project-dir .` so `business-pmo/mango-baseline` is compared against `@mango/pmo@1.0.0`.
- If `mango pmo check` reports only baseline README drift after this upgrade, rerun `mango pmo sync --project-dir .` to rewrite the baseline snapshot from `@mango/pmo`.

### Verification

- `pnpm --filter @mango/cli test`
- `pnpm --filter @mango/pmo check`
- `pnpm admin:styles:check`
- `pnpm admin:module-styles:check`
- `node scripts/check-release-notes.mjs --package=@mango/cli --version=1.0.36`
- `node mango-ui/packages/mango-cli/src/index.mjs pmo status --project-dir <business-project-root>`
- `pnpm publish:pkg cli --dry-run`

## v2026.06.24-admin-shell-footer-layout - 2026-06-24

### Fixed

- Fixed the Mango admin shell footer layout so edge footer modes align with shell layouts and the main content keeps the correct safe bottom spacing.
- Updated the Mango admin aggregate package dependency lock so business projects that consume `@mango/admin` receive the new admin shell package version.

### Published Packages

- npm: `@mango/admin-shell@1.0.21` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/admin@1.0.24` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- Maven: no backend artifact changes. Mango backend artifacts remain on the existing `1.0.0-SNAPSHOT` line.
- GitHub Release: `v2026.06.24-admin-shell-footer-layout`.

### Upgrade Notes

- Business frontends that depend on `@mango/admin-shell` directly should upgrade to `@mango/admin-shell@1.0.21`.
- Business frontends that consume the aggregate admin package should upgrade to `@mango/admin@1.0.24` so its dependency lock resolves `@mango/admin-shell@1.0.21`.
- No backend dependency or database migration changes are required for this release.

### Verification

- `pnpm admin:styles:check`
- `pnpm admin:module-styles:check`
- `pnpm --filter @mango/admin-shell build`
- `pnpm --filter @mango/admin build`
- `node scripts/check-release-notes.mjs --package=@mango/admin-shell --version=1.0.21`
- `node scripts/check-release-notes.mjs --package=@mango/admin --version=1.0.24`
- `npm view @mango/admin-shell@1.0.21 version --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `npm view @mango/admin@1.0.24 version --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`

## v2026.06.24-mango-governance-local-repo - 2026-06-24

### New

- Published the Mango governance baseline as `@mango/pmo@1.0.0` so business projects can consume PMO rules, agents, templates, and preflight tools from the internal npm registry.
- Published `@mango/cli@1.0.35` so project creation, historical project upgrades, and PMO baseline synchronization use the versioned `@mango/pmo` package.
- Published `@mango/grid-widgets@1.0.0` to complete the CLI release lock for business frontend project installation.
- Added release notes for the local repository publication flow that maps npm, Maven, and GitHub Release records to the same release tag.

### Published Packages

- npm: `@mango/pmo@1.0.0` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/cli@1.0.35` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- npm: `@mango/grid-widgets@1.0.0` to `http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/`.
- Maven: Mango backend artifacts remain on `1.0.0-SNAPSHOT` and are published to `http://nexus.inner.yunxinbaokeji.com/repository/maven-snapshots/`.
- GitHub Release: `v2026.06.24-mango-governance-local-repo`.

### Upgrade Notes

- New machines should install the CLI globally with `npm install -g @mango/cli@1.0.35 --registry http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`.
- Existing business projects should run `mango pmo upgrade --project-dir .` with the upgraded CLI, then run `cd frontend && pnpm install` so the project-local CLI and `@mango/pmo` dependency are locked.
- Daily business development should continue to use `scripts/dev-workspace.sh`; that script prefers the project-local CLI and only falls back to the global `mango` command before dependencies are installed.
- Backend consumers should refresh Mango `1.0.0-SNAPSHOT` dependencies from the internal Maven group repository after the Maven publication completes.

### Verification

- `pnpm admin:styles:check`
- `pnpm admin:module-styles:check`
- `pnpm --filter @mango/pmo build`
- `pnpm --filter @mango/pmo check`
- `pnpm --filter @mango/cli test`
- `node scripts/check-release-notes.mjs --package=@mango/pmo --version=1.0.0`
- `node scripts/check-release-notes.mjs --package=@mango/grid-widgets --version=1.0.0`
- `node scripts/check-release-notes.mjs --package=@mango/cli --version=1.0.35`
- `mvn -f mango/pom.xml -Drevision=1.0.0-SNAPSHOT -DskipTests deploy`
- `npm view @mango/pmo@1.0.0 version --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `npm view @mango/grid-widgets@1.0.0 version --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`
- `npm view @mango/cli@1.0.35 version --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/`

## Unreleased

## v2026.06.23-business-docs-export - 2026-06-23

### New

- Added public documentation site entry points for business-facing product document output,
  including the PRD template, detailed design template, delivery contract template, PRD template
  rules, detailed design template rules, and Sprint rules.
- Added a dedicated docs sidebar group for product document output so business developers can find
  PRD, design, and delivery contract assets without browsing internal PMO folders.
- Added the business docs export release plan and delivery ledger for this release.

### Fixed

- Exposed frontend runtime resource type constants from `mango-resource-api` via
  `ResourceTypes.FRONTEND_APP_REGISTRY` and
  `ResourceTypes.FRONTEND_MODULE_RUNTIME_STRATEGY`, and kept authorization
  resource type aliases aligned with the shared Resource Registry API constants.
- Fixed Mango frontend npm package boundaries so non-CLI `@mango/*` packages publish `dist`
  declarations and runtime artifacts instead of repository `src` or other source directories.
- Added package export and generated business consumer typecheck gates to prevent published
  frontend packages from leaking source files or missing exported declaration files.
- Aligned `@form-create/element-ui` usage in the workflow and system packages to `3.2.42`
  so workflow package consumption does not resolve conflicting form-create type versions.
- Exposed the detailed design template and detailed design template rules in the public docs staging
  whitelist so the docs build can publish both PRD and design assets together.

### Documentation

- Added AI-ready PRD and detailed design templates for business requirements, menu/page prototypes,
  business rules, PRD traceability, implementation mapping, interface/data/permission design, and
  acceptance mapping.
- Updated product documentation rules so PRD remains business-facing while detailed design carries
  technical decisions, interface contracts, data changes, permissions, state machines, and
  verification mapping.

### Published Packages

- No Maven artifact version changes. Backend artifacts remain on the Mango `1.0.0-SNAPSHOT` line.
- No npm package version changes. Frontend package versions remain unchanged.
- Published release object: Mango docs site source, platform changelog, annotated Git tag, and
  GitHub Release notes for `v2026.06.23-business-docs-export`.

### Upgrade Notes

- Business developers should use the Mango docs site “产品文档输出” entry to copy or reference:
  - `mango-pmo/templates/prd.md`
  - `mango-pmo/templates/detailed-design.md`
  - `mango-pmo/templates/delivery-contract.md`
  - `mango-pmo/rules/product/01-prd-template.md`
  - `mango-pmo/rules/product/03-detailed-design-template.md`
- Existing Mango runtime consumers do not need to change dependencies for this release.
- Existing published npm versions are immutable. Before publishing this fix, bump the affected
  `@mango/*` frontend package versions and publish new versions through `pnpm publish:pkg`.
- Business frontends should upgrade to the newly published Mango frontend package set after
  publication, then rerun their project typecheck.

### Verification

- `git diff --check`
- `npm --prefix mango-docs run docs:stage`
- `npm --prefix mango-docs run docs:build`
- `node mango-pmo/tools/delivery-contract-check.mjs --design mango-docs/plans/2026-06-23-business-docs-export-release-plan.md --ledger mango-docs/plans/2026-06-23-business-docs-export-release-ledger.md --mode verify`
- `pnpm admin:styles:check`
- `pnpm admin:module-styles:check`
- `pnpm -r --filter './packages/*' --filter '!@mango/cli' --if-present run build`
- `pnpm package-exports:check`
- `pnpm package-consumer:typecheck -- --registry=http://nexus.inner.yunxinbaokeji.com/repository/npm-group/ --keep-temp`
- `mvn -f mango/pom.xml -pl :mango-authorization-api,:mango-authorization-starter mango:check -Drule=dependency`
- `mvn -f mango/pom.xml -pl :mango-resource-api,:mango-authorization-api,:mango-authorization-starter -am test`
- `mvn -f mango/pom.xml -pl :mango-resource-api,:mango-authorization-api,:mango-authorization-starter -am -DskipTests package`

## v2026.06.21-frontend-runtime-resource-registry - 2026-06-21

### New

- Added Resource Registry handlers for authorization frontend runtime declarations:
  `FRONTEND_APP_REGISTRY` writes frontend runtime units to
  `authorization_frontend_app_registry`, and `FRONTEND_MODULE_RUNTIME_STRATEGY`
  writes module runtime routing rules to `authorization_frontend_module_runtime_strategy`.
- Added runtime descriptor support so authorization can return the current deploy profile,
  accessible frontend runtime units, and active module runtime strategies for the requesting
  subject.
- Added integration coverage for the full declaration flow from Resource Registry sync through
  authorization runtime tables and `runtimeDescriptor`.

### Fixed

- Rebased the pre-release authorization frontend runtime table names into the
  `authorization_*` namespace and marked the affected Flyway SQL files with
  `REBASE_REQUIRED(issue-204)`.
- Split authorization app metadata from frontend runtime configuration so `authorization_app`
  keeps authorization-domain fields while frontend runtime fields are read from the dedicated
  frontend runtime registry table.

### Upgrade Notes

- This is a breaking pre-1.0 database rebase. Development and test databases that already applied
  the previous local frontend runtime migrations must be rebuilt from a clean schema; do not use
  Flyway repair as a substitute for rebuilding those local databases.
- Frontend runtime declarations should use `FRONTEND_APP_REGISTRY` and
  `FRONTEND_MODULE_RUNTIME_STRATEGY` resources instead of seeding these runtime rows manually.

### Published Packages

- Backend Maven artifacts remain on the Mango `1.0.0-SNAPSHOT` line. Consumers should refresh the
  authorization API/core/starter artifacts and their required upstream SNAPSHOT dependencies after
  publication.

### Verification

- `git diff --check`
- `mvn -f mango/pom.xml -pl :mango-authorization-starter -am -Dtest=FrontendRuntimeResourceSyncIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`
- `mvn -f mango/pom.xml -pl :mango-authorization-starter -am test -DskipITs`
- `mvn -f mango/pom.xml -pl :mango-authorization-core -am test -DskipITs`
- `mvn -f mango/pom.xml -pl :mango-resource-core -am test -DskipITs`
- `mvn -f mango/pom.xml -pl :mango-resource-sync-starter -am test -DskipITs`

## v2026.06.21-resource-registry-runtime-baseline - 2026-06-21

### New

- Added the Issue #186 runtime validation baseline for Resource Registry, including monolith
  startup, capability-app Nacos configuration, Docker/Nacos helper assets, and admin E2E coverage
  for menus, permissions, notifications, workflow, tenant, system, template, realtime, and platform
  metadata isolation.
- Added Nacos-ready `application-nacos.yml` entries for microservice and platform capability apps so
  independent deployment can resolve service registration and remote Resource Registry wiring from
  environment variables.
- Added runtime evidence for Resource Registry synchronization, `AUTH_MENU` consumption, `API_RESOURCE`
  injection, clean-database rebuild, and menu/permission E2E acceptance.

### Fixed

- Fixed dynamic Feign target preservation so remote Resource Registry and module-based internal
  calls keep runtime target service resolution instead of losing the module target URI.
- Fixed `system:area:*` menu permission package inheritance by removing explicit empty
  `packageCodes`, allowing the permissions to inherit their parent menu package as documented.
- Fixed template preview failure handling so backend render errors are surfaced as a failed render
  result instead of leaving the page without an actionable error state.
- Aligned admin E2E tests with the Resource Registry menu baseline, current realtime protocol,
  current tenant provisioning contract, notification center flow, and platform metadata isolation.

### Published Packages

- Backend Maven artifacts remain on the Mango `1.0.0-SNAPSHOT` line. Business backends should
  refresh the SNAPSHOT dependencies for the updated Resource Registry runtime, authorization
  resource sync, gateway resource sync, infra Feign, admin starter, platform capability apps, and
  affected platform starters.
- No frontend npm package version was changed in this release. Consumers can keep the package set
  from `v2026.06.19-resource-registry` while applying the backend/runtime upgrade notes below.

### Upgrade Notes

- This is a breaking pre-1.0 upgrade for menu and default resource initialization. Development and
  test databases that contain Flyway-seeded menus must be backed up and rebuilt from a clean schema;
  do not repair menus, role-menu bindings, menu package items, or frontend menu runtime config with
  ad hoc SQL.
- Functional modules must publish menus and button permissions through
  `META-INF/mango/resources/{module}-common-menu.{json,yml,yaml}` as `AUTH_MENU` declarations.
  Flyway migration files may keep DDL and immutable base records, but must not seed menus, button
  permissions, menu package items, role-menu bindings, or frontend menu runtime config.
- Business monolith deployments should use `mango-admin-starter`, which includes the local Resource
  Registry runtime. Custom monolith aggregations must include `mango-resource-starter` and
  `mango-resource-sync-starter`.
- Microservice or capability-app deployments that only report declarations must include
  `mango-resource-starter-remote` and `mango-resource-sync-starter`; the Resource capability app
  hosts the registry and target dispatch.
- Menu resources are idempotent by `appCode + moduleCode + menuCode`. `packageCodes` and `roleCodes`
  inherit from the parent menu or declaration when omitted; an explicit empty array means no package
  or role binding.
- `DEPRECATED` resources remain readable and only update registry state; `DISABLED` disables target
  resources; `REMOVED` deletes when the target handler supports physical deletion.

### Verification

- `git diff --check`
- `pnpm admin:styles:check`
- `pnpm admin:module-styles:check`
- `pnpm -F @mango/template build`
- `PLAYWRIGHT_USE_EXTERNAL_WEBSERVER=false PLAYWRIGHT_BASE_URL=http://127.0.0.1:8510 PLAYWRIGHT_API_BASE_URL=http://127.0.0.1:18820 pnpm exec playwright test ... --project=chromium --workers=1 --reporter=line --timeout=240000` (`26 passed`)
- `GET http://127.0.0.1:18820/actuator/health` returned `UP`
- Anonymous `GET /authorization/menus/user?fmt=tree&appCode=internal-admin` returned `401`
- Authenticated `/auth/info` included `system:area:add`, `system:area:delete`,
  `system:area:edit`, and `system:area:query`

## v2026.06.19-resource-registry - 2026-06-19

### New

- Added the Mango resource registry backend capability on the `1.0.0-SNAPSHOT` line, including
  resource API, support, core, starter, remote starter, sync starter, admin query endpoints,
  change logs, sync logs, file-based declaration loading, content hashing, force sync, and
  physical delete support.
- Migrated platform seed data to resource declarations for system dictionaries and config,
  domains, file storage settings, job definitions, notice channels and message templates, numgen
  sequence rules, payment rules, auth/identity/payment/job message templates, i18n messages, and
  API access resources.
- Added resource-backed notice and i18n registration so starters can publish reusable default
  platform resources through `META-INF/mango/resources`.
- Added button display rule support across backend authorization/auth contracts and frontend RBAC
  pages, including authorization snapshot output and RBAC role/menu UI integration (by
  @chengkuankuan).
- Added a frontend package consumer type gate with `pnpm package-consumer:typecheck` so published
  `@mango/*` packages are checked in a generated business consumer before npm publish.

### Fixed

- Fixed Mango Flyway upgrade compatibility for legacy business databases that already contain
  later-versioned module migrations.
- Tightened RBAC button display rule evaluation so hidden buttons are consistently filtered by the
  shared frontend authorization utility.
- Synchronized `@mango/cli` release locks with the current admin package set so newly generated
  projects consume the released frontend package versions.

### Documentation

- Added the resource registry design, delivery contract, module README coverage, capability map
  entry, and business integration impact notes.
- Updated business integration guides for permission button display rules, file upload forms,
  RBAC troubleshooting, tenant dict/config initialization, and workflow approval impacts.

### Published Packages

- Backend Maven artifacts remain on the Mango `1.0.0-SNAPSHOT` line, including the new resource
  modules and updated platform starters:
  - `io.mango.platform.resource:mango-resource-api`
  - `io.mango.platform.resource:mango-resource-support`
  - `io.mango.platform.resource:mango-resource-core`
  - `io.mango.platform.resource:mango-resource-starter`
  - `io.mango.platform.resource:mango-resource-starter-remote`
  - `io.mango.platform.resource:mango-resource-sync-starter`
  - `io.mango.platform.authorization:mango-authorization-resource-sync-starter`
  - Updated auth, authorization, system, domain, file, job, notice, numgen, payment, identity,
    workflow, template, and persistence modules on the same SNAPSHOT line.
- Frontend npm packages:
  - `@mango/admin@1.0.23`
  - `@mango/admin-pages@1.0.10`
  - `@mango/admin-shell@1.0.20`
  - `@mango/auth@1.0.8`
  - `@mango/calendar@1.0.11`
  - `@mango/common@1.0.10`
  - `@mango/file@1.0.11`
  - `@mango/grid-layout@1.0.2`
  - `@mango/job@1.0.3`
  - `@mango/notice@1.0.11`
  - `@mango/numgen@1.0.11`
  - `@mango/payment@1.0.2`
  - `@mango/rbac@1.0.8`
  - `@mango/system@1.0.9`
  - `@mango/template@1.0.11`
  - `@mango/workflow@1.0.11`
  - `@mango/workflow-business-example@1.0.11`
  - `@mango/cli@1.0.34`

### Upgrade Notes

- Business backends should refresh Mango backend `1.0.0-SNAPSHOT` dependencies and run the new
  Flyway migrations before starting applications that consume resource-backed default data.
- Applications that rely on platform default dictionaries, domains, file storage, jobs, notices,
  numgen, payment, auth templates, or i18n resources should keep the corresponding starters enabled
  so `META-INF/mango/resources` declarations can be synced.
- Existing databases keep their historical records; resource declarations become the managed
  source for default data and support sync/change logging through the resource registry tables.
- Frontend consumers should upgrade the published `@mango/*` package set together, especially
  `@mango/admin`, `@mango/admin-shell`, `@mango/common`, `@mango/auth`, and `@mango/rbac`.
- Upgrade `@mango/cli` to `1.0.34` before generating new business projects so generated dependency
  locks and backend resource sync configuration match this release.

### Verification

- `git diff --check`
- `node mango-pmo/tools/audit-module-readmes.mjs`
- `PR_BODY_FILE=.runtime/pr-193-body.md node mango-pmo/tools/check-capability-docs.mjs --base origin/main --head HEAD`
- `mvn -pl mango-platform/mango-resource/... -am test`
- `mvn -pl mango-platform/mango-system/mango-system-core,...,mango-workflow-core -am test`
- `mvn -f mango/pom.xml -pl :mango-infra-persistence-starter -am test`
- `pnpm admin:styles:check`
- `pnpm admin:module-styles:check`
- `pnpm package-consumer:typecheck`
- `pnpm --filter @mango/cli test`

## v2026.06.19-datascope-provider-autoconfig - 2026-06-19

### Fixed

- Fixed the authorization data-scope provider registration so `DataScopeProvider` is declared by
  `AuthorizationAutoConfiguration` as an explicit auto-configuration bean instead of relying on
  component scanning.
- Fixed the business startup failure where `mango-infra-persistence-starter` could evaluate
  `@ConditionalOnBean(DataScopeProvider.class)` before the authorization provider bean definition
  was visible, preventing `DataScopeApplier` from being created.
- Confirmed this is not caused by business MyBatis-Plus usage and does not require a business-side
  fallback `DataScopeApplier` bean.

### Published Packages

- Backend Maven artifacts remain on the Mango `1.0.0-SNAPSHOT` line, including:
  - `io.mango.platform.authorization:mango-authorization-core`
  - `io.mango.platform.authorization:mango-authorization-starter`
- No npm package publish is required for this backend-only hotfix.

### Upgrade Notes

- Business backends should refresh Mango backend `1.0.0-SNAPSHOT` dependencies after the release,
  especially `mango-authorization-starter`.
- No database migration, HTTP API change, frontend package upgrade, or business code workaround is
  required.

### Verification

- `mvn -f mango/pom.xml -pl :mango-authorization-starter -am test checkstyle:check`
- `mvn -f mango/pom.xml -pl :mango-infra-persistence-starter -am test checkstyle:check`

## v2026.06.18-data-scope-applier - 2026-06-18

### Fixed

- Fixed the startup failure where business applications that import both Mango persistence and authorization starters could not inject `DataScopeApplier`.
- Ordered persistence auto-configuration after the authorization starter without adding a direct module dependency, so authorization-provided `DataScopeProvider` beans are visible when the persistence starter creates `DataScopeApplier`.
- Kept `DataScopeApplier` conditional on an available `DataScopeProvider`, preserving applications that do not enable data-scope integration.
- Fixed the authorization app service generic CRUD contract so the authorization starter aggregation compiles with the typed Mango persistence API.

### Documentation

- Added the Issue 178 delivery contract, verification ledger, and business integration impact notes for permission button and RBAC menu troubleshooting guides.

### Published Packages

- Backend Maven artifacts remain on the Mango `1.0.0-SNAPSHOT` line, including:
  - `io.mango.infra.persistence:mango-infra-persistence-starter`
  - `io.mango.platform.authorization:mango-authorization-core`
  - `io.mango.platform.authorization:mango-authorization-starter`

### Upgrade Notes

- Refresh Mango backend `1.0.0-SNAPSHOT` dependencies after the release before starting business applications that combine persistence data-scope and authorization modules.
- No database migration, HTTP API, frontend package, menu, or permission-code change is required for this fix.

### Verification

- `node mango-pmo/tools/delivery-contract-check.mjs --design mango-docs/plans/2026-06-18-issue-178-data-scope-applier.md --ledger mango-docs/plans/2026-06-18-issue-178-data-scope-applier.md --mode verify`
- `git diff --check origin/main...HEAD`
- `mvn -f mango/pom.xml -pl :mango-infra-persistence-starter -am test checkstyle:check`
- `mvn -f mango/pom.xml -pl :mango-authorization-starter -am test`

## v2026.06.18-persistence-baseline-docs - 2026-06-18

### Fixed

- Enforced the Mango persistence baseline for generated business modules: generated services now extend typed `MangoCrudService<SealEntity>` and `MangoCrudServiceImpl<SealMapper, SealEntity>` instead of falling back to raw or MyBatis-Plus service contracts.
- Added Mango check coverage for common business persistence violations, including direct JDBC access, annotation SQL, raw MyBatis-Plus pagination, manual tenant assignment, and ad hoc data-scope conditions.
- Fixed the public `MangoCrudService` API contract to be entity-generic so generated business services compile against the published persistence API.

### Documentation

- Added the Persistence README examples for tenant isolation, data permission, standard pagination, and Mapper XML join queries.
- Added business module README templates that point developers to Mango capability docs, module README files, PMO baseline rules, and troubleshooting entries.
- Clarified that Maven runtime jars do not carry module README documentation; business teams should use the Mango docs site or a version-matched documentation snapshot. npm packages continue to include package-root README files.
- Updated Mango docs staging so package README files can be exposed through the documentation site.
- Tightened the capability documentation governance rule so PR authors must align template README links, PMO rule index updates, business integration impact notes, and PR body evidence before publishing a PR.

### Published Packages

- Backend Maven artifacts remain on the Mango `1.0.0-SNAPSHOT` line, including:
  - `io.mango.infra.persistence:mango-infra-persistence-api`
  - `io.mango.infra.persistence:mango-infra-persistence-starter`
  - `io.mango.infra.persistence:mango-infra-persistence-web-starter`
  - `io.mango.tools.maven.plugin:mango-maven-plugin`
- Frontend package metadata was prepared so published npm packages include `README.md`, including `@mango/admin`, `@mango/admin-pages`, `@mango/api-schema`, `@mango/app-runtime`, and existing module packages.
- `@mango/cli` templates were updated for generated business module README and persistence baseline checks.

### Upgrade Notes

- Refresh Mango backend `1.0.0-SNAPSHOT` dependencies before generating or compiling new business CRUD modules that use typed `MangoCrudService<E>`.
- Upgrade business starter or `@mango/cli` before creating new modules so generated migrations contain `tenant_id`, `org_id`, and audit fields, and generated services stay on the Mango CRUD baseline.
- Business developers should read the Mango capability map and module README before using persistence, authorization, admin pages, or frontend package capabilities. For offline development, distribute a documentation snapshot that matches the dependency version.

### Verification

- `mvn -f backend/pom.xml -pl modules/contract/contract-core -am -Dtest=ContractPersistenceRuntimeAcceptanceTest -Dsurefire.failIfNoSpecifiedTests=false test`
- `mvn -f mango/pom.xml -pl mango-tools/mango-maven-plugin -Dtest=GenCrudMojoTest,CheckMojoTest test`
- `mvn -f mango/pom.xml -pl mango-infra/mango-infra-persistence/mango-infra-persistence-starter,mango-infra/mango-infra-persistence/mango-infra-persistence-web-starter -am test`
- `node mango-business-starter/scripts/check-template.mjs`
- `node mango-ui/packages/mango-cli/scripts/check-cli.mjs`

## v2026.06.18-admin-style-config-fix - 2026-06-18

### Fixed

- Fixed the `@mango/admin@1.0.21` regression where `@mango/payment/style.css` was pulled into the default `@mango/admin/style.css` aggregation and compressed non-payment search/select controls.
- Moved admin module style aggregation to `admin-modules.json` as the single source for default packages, full packages, registrars, and CLI governance checks.
- Regenerated `admin-packages.json`, `generated-package-styles.css`, `style-full.css`, and `@mango/admin/full` from the same module manifest.
- Scoped `@mango/payment/style.css` selectors so payment toolbar/table/form rules do not leak into unrelated admin pages.

### Published Packages

- `@mango/admin@1.0.22`

### Upgrade Notes

- Do not use `@mango/admin@1.0.21`; upgrade to `@mango/admin@1.0.22`.
- Consumers using the default admin preset should keep `import '@mango/admin/style.css'`; payment styles are no longer loaded unless using `@mango/admin/style-full.css` or importing `@mango/payment/style.css` explicitly.
- Full preset consumers should keep installing the optional full packages they enable, including `@mango/payment` when payment pages are registered.

### Verification

- `pnpm admin:styles:check`
- `pnpm admin:module-styles:check`
- `pnpm -F @mango/admin build`
- `pnpm -F @mango/payment build`
- `pnpm -F mango-admin build`
- Mango Admin browser verification on `http://127.0.0.1:7795/`

## v2026.06.18-admin-style-dependency-fix - 2026-06-18

### Fixed

- Fixed `@mango/admin/style.css` package consumption by moving the packages it imports by default from optional peers to direct dependencies.
- Prevented Vite/PostCSS failures where consumers without optional admin modules installed saw unresolved `@mango/grid-layout/style.css`, `@mango/job/style.css`, or `@mango/payment/style.css` imports.
- Superseded by `@mango/admin@1.0.22`; `1.0.21` must not be used because it loaded payment styles in the default admin preset and caused admin UI regressions.

### Published Packages

- `@mango/admin@1.0.21`

### Upgrade Notes

- Frontend consumers affected by `@mango/admin/style.css` resolution errors should upgrade `@mango/admin` to `1.0.21`.
- No API or import-path migration is required; continue using `import '@mango/admin/style.css'`.

### Verification

- `pnpm admin:styles:check`
- `pnpm admin:module-styles:check`
- `pnpm -F @mango/admin build`
- `.runtime/admin-style-consumer: pnpm install --lockfile=false --registry http://nexus.inner.yunxinbaokeji.com/repository/npm-group/ && pnpm build`
- `pnpm publish:pkg admin --dry-run --release-tag=v2026.06.18-admin-style-dependency-fix`
- `npm pack @mango/admin@1.0.20 --registry http://nexus.inner.yunxinbaokeji.com/repository/npm-hosted/ --pack-destination .runtime/npm-pack-check`

## v2026.06.18-role-data-scope - 2026-06-18

### New

- Added role data scope support across Authorization, Persistence, RBAC, and Workflow, including role data scope APIs, persistence `DataScopeApplier`, Flyway migrations, role-page configuration, and workflow definition list integration.
- Added role authorization button-node visibility in the RBAC authorization dialog so operators can verify assignable button permissions from the role page.
- Added the shared `MangoDialog` component in `@mango/common` and migrated the app management dialog to the shared shell.
- Updated business integration guides and capability docs with role data scope impact notes and acceptance evidence.

### Fixed

- Compacted the role data scope selector interaction on the RBAC role page.
- Tightened worktree reuse guidance for PR gate and CI rework.

### Published Packages

- `@mango/common@1.0.9`
- `@mango/rbac@1.0.7`
- `@mango/admin-shell@1.0.19`
- `@mango/admin@1.0.20`
- `@mango/admin-pages@1.0.9`
- `@mango/auth@1.0.7`
- `@mango/calendar@1.0.10`
- `@mango/file@1.0.10`
- `@mango/grid-layout@1.0.1`
- `@mango/job@1.0.2`
- `@mango/notice@1.0.10`
- `@mango/numgen@1.0.10`
- `@mango/payment@1.0.1`
- `@mango/system@1.0.8`
- `@mango/template@1.0.10`
- `@mango/workflow@1.0.10`
- `@mango/workflow-business-example@1.0.10`
- `@mango/cli@1.0.33`
- Backend Maven artifacts remain on the Mango `1.0.0-SNAPSHOT` line, including:
  - `io.mango.infra.persistence:mango-infra-persistence-api`
  - `io.mango.infra.persistence:mango-infra-persistence-starter`
  - `io.mango.platform.authorization:mango-authorization-api`
  - `io.mango.platform.authorization:mango-authorization-core`
  - `io.mango.platform.authorization:mango-authorization-starter`
  - `io.mango.platform.workflow:mango-workflow-core`

### Upgrade Notes

- Existing business projects should refresh backend Mango `1.0.0-SNAPSHOT` dependencies from the Maven repository and run the new authorization, domain, and job Flyway migrations before enabling role data scope.
- Frontend consumers should upgrade `@mango/admin@1.0.20`, `@mango/admin-shell@1.0.19`, `@mango/common@1.0.9`, `@mango/rbac@1.0.7`, and the dependent `@mango/*` packages listed in Published Packages together.
- Upgrade `@mango/cli` to `1.0.33` before creating new business projects so generated dependency locks include the role data scope package set.
- Business queries only receive data scope filtering after they explicitly integrate `DataScopeApplier`; XML, JOIN, and statistical SQL paths should pass alias-aware field mappings and keep fail-fast validation.

### Verification

- `node mango-pmo/tools/acceptance-evidence-check.mjs --evidence mango-docs/evidence/2026-06-17-role-data-scope/acceptance-evidence.md`
- `node mango-pmo/tools/audit-module-readmes.mjs`
- `node mango-pmo/tools/audit-readme-source-facts.mjs`
- `node mango-pmo/tools/check-capability-docs.mjs --base origin/main --head HEAD`
- `mvn -pl mango-platform/mango-authorization/mango-authorization-api,mango-platform/mango-authorization/mango-authorization-core,mango-platform/mango-authorization/mango-authorization-starter -am -Dtest=RoleDataScopeServiceImplTest,AuthorizationDataScopeProviderTest -Dsurefire.failIfNoSpecifiedTests=false test`
- `mvn -pl mango-infra/mango-infra-persistence/mango-infra-persistence-starter -Dtest=MybatisPlusDataScopeApplierTest test`
- `mvn -pl mango-platform/mango-workflow/mango-workflow-core -Dtest=WorkflowDefinitionServiceImplTest test`
- `pnpm -F @mango/common exec vitest run components/MangoDialog/__tests__/MangoDialog.spec.ts`
- `pnpm -F @mango/common build`
- `pnpm -F @mango/rbac build`
- `pnpm -F @mango/admin-shell build`
- `pnpm -F @mango/admin build`
- `pnpm -F @mango/cli test`
- `PLAYWRIGHT_USE_EXTERNAL_WEBSERVER=true pnpm -F mango-admin exec playwright test --config playwright.config.ts e2e/specs/role-data-scope.spec.ts --project=chromium --reporter=list`

## v2026.06.17-grid-layout-workbench - 2026-06-17

### New

- Added custom Workbench grid layout support, including edit mode, widget removal, save, reset to default, refresh persistence, and per-user layout APIs.
- Added the `@mango/grid-layout@1.0.0` frontend package with reusable grid layout components, designer APIs, styles, and usage documentation.
- Added backend Grid Layout Maven modules on the Mango `1.0.0-SNAPSHOT` line for personal layout persistence.
- Updated generated admin projects to lock and install `@mango/grid-layout@1.0.0` with the refreshed admin package set.

### Fixed

- Completed `@mango/admin-shell` public README contract coverage for feature registrars, runtime modules, menu contract, theme, i18n, directives, migration guidance, and compatibility.
- Bumped admin package versions so the new workbench layout dependency can be published without overwriting existing npm versions.

### Published Packages

- `@mango/grid-layout@1.0.0`
- `@mango/admin-shell@1.0.18`
- `@mango/admin@1.0.19`
- `@mango/cli@1.0.32`
- Backend Maven artifacts remain on the Mango `1.0.0-SNAPSHOT` line, including:
  - `io.mango.platform.gridlayout:mango-grid-layout`
  - `io.mango.platform.gridlayout:mango-grid-layout-api`
  - `io.mango.platform.gridlayout:mango-grid-layout-core`
  - `io.mango.platform.gridlayout:mango-grid-layout-starter`

### Upgrade Notes

- Existing business projects should refresh backend Mango `1.0.0-SNAPSHOT` dependencies from the Maven repository.
- Frontend consumers using Mango Admin should upgrade to `@mango/admin@1.0.19` and `@mango/admin-shell@1.0.18`.
- Generated or manually maintained admin projects should include `@mango/grid-layout@1.0.0` and import the admin style entry that includes grid layout styles.
- Upgrade `@mango/cli` to `1.0.32` before creating new business projects so generated frontend dependencies include the grid layout package lock.

### Verification

- `pnpm -F @mango/grid-layout build`
- `pnpm -F @mango/admin-shell test`
- `pnpm -F @mango/admin-shell build`
- `pnpm -F @mango/admin build`
- `pnpm -F @mango/cli test`
- `mvn -f mango/pom.xml -pl mango-platform/mango-grid-layout/mango-grid-layout-core -am test`
- `node mango-pmo/tools/delivery-contract-check.mjs --design mango-docs/designs/mango-grid-layout-workbench-design.md --ledger mango-docs/plans/2026-06-15-grid-layout-workbench-delivery-ledger.md --mode verify`

## v2026.06.13-payment-platform - 2026-06-13

### New

- Added the Payment platform module on the backend `1.0.0-SNAPSHOT` line, including payment applications, cashier configuration, payment orders, refunds, refund approvals, reconciliations, differences, settlement summaries, operation audit, notifications, offline collections/refunds, and channel contract management.
- Added Fuiou payment channel support, including scan-pay/gateway flow, callback handling, refund query, channel bill fetching, and test callback development host support.
- Added the `@mango/payment@1.0.0` frontend package with payment admin pages, cashier UI, payment APIs, package styles, and admin feature registration.
- Added payment authorization menus, permissions, numgen seeds, workflow integration, and delivery evidence for the payment sprint.

### Fixed

- Closed PR #149 payment review blockers around channel callback consistency, transaction boundaries, Flyway migration ordering, refund workflow startup compensation, synchronous workflow completion, and fixed `bizRefundNo` recovery after workflow startup failure.
- Kept payment callback `allowedHosts` support for test callback scenarios.
- Kept backend Maven artifacts on the Mango `1.0.0-SNAPSHOT` line and added payment modules to the reactor.

### Published Packages

- `@mango/payment@1.0.0`
- Backend Maven artifacts remain on the Mango `1.0.0-SNAPSHOT` line, including:
  - `io.mango.platform.payment:mango-payment`
  - `io.mango.platform.payment:mango-payment-api`
  - `io.mango.platform.payment:mango-payment-core`
  - `io.mango.platform.payment:mango-payment-starter`
  - `io.mango.platform.payment:mango-payment-starter-remote`

### Upgrade Notes

- Existing business projects should refresh backend Mango `1.0.0-SNAPSHOT` dependencies from the Maven repository.
- Frontend consumers that need the payment center should install `@mango/payment@1.0.0` and import `@mango/payment/style.css`.
- Admin applications should register `registerMangoPaymentAdminPages` from `@mango/payment/admin-pages` when enabling the payment center.
- Run payment Flyway migrations in order before enabling payment menus or payment APIs.
- Configure real payment channel credentials, callback domains, and sensitive values per environment; the included Fuiou values are for confirmed test callback scenarios.

### Verification

- `git diff --check origin/main...HEAD`
- Payment and authorization Flyway duplicate version check
- `node mango-pmo/tools/delivery-contract-check.mjs --design mango-docs/plans/2026-05-25-payment-sprint-01.md --ledger mango-docs/plans/2026-05-25-payment-delivery-ledger.md --mode verify`
- `node mango-pmo/tools/delivery-contract-check.mjs --design mango-docs/plans/2026-05-25-payment-sprint-01.md --ledger mango-docs/plans/2026-05-25-payment-app-cashier-boundary-ledger.md --mode verify`
- `mvn -f mango/pom.xml -pl mango-platform/mango-payment/mango-payment-core -am -Dtest=PaymentRefundApprovalServiceTest,PaymentRefundApprovalMapperContractTest,PaymentTenantIsolationContractTest -Dsurefire.failIfNoSpecifiedTests=false test`
- `mvn -f mango/pom.xml -pl mango-platform/mango-payment/mango-payment-core,mango-platform/mango-payment/mango-payment-starter -am test -DskipTests=false`
- `mvn -f mango/pom.xml -pl mango-platform/mango-payment/mango-payment-core -am checkstyle:check -DskipTests`
- `mvn -f mango/pom.xml -pl mango-platform/mango-payment/mango-payment-core -am pmd:check -DskipTests`

## v2026.06.12-mango-platform-release - 2026-06-12

### New

- Added System Event management to generated admin projects through:
  - `@mango/system@1.0.7`
  - `@mango/admin-pages@1.0.8`
  - `@mango/admin@1.0.18`
- Added reliable transparent domain event delivery in the backend `1.0.0-SNAPSHOT` line, including Redis Stream transport, pending message recovery, restart recovery, and Outbox reconsume support.
- Added `mango.dev.json` based development workspace commands in `@mango/cli@1.0.31`:
  - `mango init-dev`
  - `mango validate`
  - `mango doctor`
  - `mango plan [group|app...]`
  - `mango start [group|app...]`
  - `mango stop [app...]`
  - `mango status`
  - `mango logs <app>`
- New generated projects include `mango.dev.json` as the committed app startup manifest.
- `scripts/dev-workspace.sh` is now a compatibility shim; the real startup runner lives in Mango CLI.
- `mango pmo sync --sync-shell` now installs `mango.dev.json` when missing and does not overwrite a business-owned manifest.

### Fixed

- Backend development startup now uses the explicit Spring Boot Maven plugin coordinate from `mango.dev.json`, avoiding Maven prefix resolution failures.
- App stop, status and logs now use `.mango/run/pids` and `.mango/run/logs` instead of killing by port.
- Published package verification now checks exported `style.css` paths.
- Business PMO now requires Mango framework issues found during business development to be filed back to Mango instead of being silently patched in the business project.
- Business persistence checks now reject direct JDBC, mapper annotation SQL, and non-standard business persistence styles.

### Published Packages

- `@mango/admin@1.0.18`
- `@mango/admin-pages@1.0.8`
- `@mango/admin-shell@1.0.17`
- `@mango/app-runtime@1.0.2`
- `@mango/auth@1.0.6`
- `@mango/calendar@1.0.9`
- `@mango/common@1.0.8`
- `@mango/file@1.0.9`
- `@mango/job@1.0.1`
- `@mango/notice@1.0.9`
- `@mango/numgen@1.0.9`
- `@mango/rbac@1.0.6`
- `@mango/system@1.0.7`
- `@mango/template@1.0.9`
- `@mango/workflow@1.0.9`
- `@mango/workflow-business-example@1.0.9`
- `@mango/cli@1.0.31`
- Backend Maven artifacts remain on the Mango `1.0.0-SNAPSHOT` line.

### Upgrade Notes

- Upgrade `@mango/cli` first, then run `mango changelog` to view CLI-level new features and verification steps.
- Existing business projects should upgrade frontend `@mango/*` packages to the versions listed above.
- Existing business projects should refresh backend Mango `1.0.0-SNAPSHOT` dependencies from the Maven repository.
- Existing business projects should run `mango pmo sync --project-dir <project> --sync-shell`.
- Keep project-specific app names, folders, groups and extra apps in `mango.dev.json`.
- Keep local ports, database settings and secrets in `.mango/dev-workspace.env`.

### Verification

- `mango validate`
- `mango plan`
- `mango pmo sync --project-dir <dir> --sync-shell --dry-run`
- `pnpm --filter @mango/cli test`
- `scripts/check-business-persistence-style.sh`
- `mvn -pl mango-infra/mango-infra-test -am -Dtest=DomainEventOutboxAutoConfigurationTest,OutboxAutoConfigurationTest -Dsurefire.failIfNoSpecifiedTests=false test`
- `mvn -pl mango-infra/mango-infra-test -am -Dtest=RedisStreamDomainEventTransportIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`
