## 1.5.10

- 随 Mango 1.18.2 发布：Maven 版本矩阵锁定到 Maven `1.18.2` 与同批次 209 个发布坐标；同步管理端 `@mango/admin-shell@1.2.6` 与 `@mango/admin@2.0.22` 版本矩阵。

## 1.5.9

- 随 Mango 1.18.1 发布：Maven 版本矩阵锁定到 Maven `1.18.1` 与同批次 209 个发布坐标；`@mango/pmo` 保持 `1.7.4`。

## 1.5.8

- 随 Mango 1.18.0 发布：CLI 应用模板补充微服务拓扑、内部调用与收执库配置，并同步实时/事件平台 split 与模块路径 metadata 校验。
- Maven 版本矩阵锁定到 Maven `1.18.0` 与同批次 206 个发布坐标；`@mango/pmo` 升级并锁定 `1.7.4`。

### PMO Required Checks

- `check-module-metadata-paths.mjs`
  - Migration: 随 `@mango/pmo@1.7.4` 同步到业务项目 baseline，并接入现有 `check-pom-inheritance`、PMO gate 与生成工作流校验。
  - Exception: 无静默例外；历史模块路径超过配置预算时需在网关或对应运行时配置显式声明。
  - Verify: 执行 `node mango-pmo/tools/check-module-metadata-paths.mjs` 或 `mango pmo check --locked`，确认模块路径元数据无重复、无未声明路径。

## 1.5.7

- 随 Mango 1.17.7 发布：同步工作流出勤过滤、运行时派单开关与用户出勤维护，并包含模块路径 metadata 解析修复后的 Maven 版本矩阵。
- Maven 版本矩阵锁定到 Maven `1.17.7` 与同批次 206 个发布坐标；`@mango/pmo` 保持 `1.7.3`。

## 1.5.6

- 随 Mango 1.17.6 发布：CLI 生成与检查使用的 Maven 依赖坐标同步为 `io.mango.platform.realtime:mango-realtime-*`，并更新事件与授权 OpenAPI 文档模块路径。
- Maven 版本矩阵锁定到 Maven `1.17.6` 与同批次 205 个发布坐标；`@mango/pmo` 升级到 `1.7.3`。

## 1.5.5

- 随 Mango 1.17.5 发布：内部调用统一鉴权、bootstrap finalize 运行时资源保护、Feign 异常统一返回、工作流访问降级、主题 light-5 修复与文件预览引擎修复。
- Maven 版本矩阵锁定到 Maven `1.17.5` 与同批次发布坐标；`@mango/pmo` 无本批变更。

## 1.5.4

- 随 Mango 1.17.4 发布：文件预览链路修复（统一预览前缀、远程预览产物 multipart 上传、文件服务 10GB multipart 上限）。
- Maven 版本矩阵锁定到 Maven `1.17.4` 与同批次发布坐标；`@mango/pmo` 无本批变更。

## 1.5.3

- 随 Mango 1.17.3 发布：参与方资源登记与远程资源派发、模块寻址自报与网关路由刷新、远程 starter 补齐。
- Maven 版本矩阵锁定到 Maven `1.17.3` 与同批次发布坐标；`@mango/pmo` 无本批变更。

## 1.5.2

- 随 Mango 1.17.2 发布：迁移/资源/拓扑清单改以 classpath 与拓扑推导为准，启动期点名配置与实际不一致。
- Maven 版本矩阵锁定到 Maven `1.17.2` 与同批次发布坐标；`@mango/pmo` 无本批变更。

## 1.5.1

- 随 Mango 1.17.1 发布：微服务拓扑配置收敛（`mango.microservice`）与壳的微应用加载占位。
## 1.4.23 - 2026-12-02

### Changed

- 把 CLI 的 Maven 版本矩阵锁定到 Maven `1.16.4` 与同批次的 204 个 Maven/docs 发布坐标（含运行时声明误回收修复与默认关闭的严格拒绝开关）。
- `@mango/pmo` 保持 `1.7.1`（本批次无 PMO 变更）。

## 1.4.22 - 2026-12-02

### Changed

- 把 CLI 的 Maven 版本矩阵锁定到 Maven `1.16.3` 与同批次的 204 个 Maven/docs 发布坐标（含老库 Registry 纳管修复与 Office 预览字体回退）。
- 把 `@mango/pmo` 锁定到 `1.7.1`。

## 1.4.21 - 2026-12-02

### Changed

- 把 CLI 的 Maven 版本矩阵锁定到 Maven `1.16.2` 与同批次的 203 个 Maven/docs 发布坐标（含角色分配权限保留按钮级授权、终端应用登录准入与文件预览修复）。
- 把 `@mango/pmo` 锁定到 `1.7.0`，生成的项目带上收尾 Skill 与更新后的多参数服务方法规则。
- `dev start` 打印实际监听地址；依赖 app 端口被外部进程占用不再导致整组失败；生成的模板不再覆盖 `office.plugin.enabled`。

## 1.4.20 - 2026-11-24

### Changed

- 把 CLI 的 Maven 版本矩阵锁定到 Maven `1.16.1` 与同批次的 203 个 Maven/docs 发布坐标（含引擎页面基地址、表格渲染与内建管理员角色修复）。

## 1.4.19 - 2026-11-23

### Changed

- 把 CLI 的 Maven 版本矩阵锁定到 Maven `1.16.0` 与同批次的 203 个 Maven/docs 发布坐标。
- 生成的业务项目升级到带任务状态细分、数据范围部门档与全新库结构校验收敛的平台制品。

## 1.4.18 - 2026-11-21

### Changed

- 把 CLI 的 Maven 版本矩阵锁定到 Maven `1.15.0` 与同批次的 203 个 Maven/docs 发布坐标（含新增 `mango-file-preview-support` 与 `mango-file-preview-starter-remote`）。
- 生成的业务项目升级到带 `fileId` 预览契约、解包目录隔离与质量门禁收敛的平台制品。

## 1.4.17 - 2026-11-19

### Changed

- 把 CLI 的 Maven 版本矩阵锁定到 Maven `1.14.2` 与同批次的 201 个 Maven/docs 发布坐标。
- 生成的业务项目升级到携带模块启停资源过滤与探针白名单语义的平台制品。

## 1.4.16 - 2026-11-19

### Changed

- 把 CLI 的 Maven 版本矩阵锁定到 Maven `1.14.1` 与同批次的 201 个 Maven/docs 发布坐标。
- 依赖 `@mango/pmo@1.6.3`，生成的业务项目基线带有工作流契约指纹工具与发布说明门禁。
