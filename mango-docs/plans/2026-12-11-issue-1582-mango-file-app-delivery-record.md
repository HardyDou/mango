# 标准交付记录

## 1. 元数据

- 任务：`mango` 仓 issue `#1582` 新增 `mango-file-app`（文件服务独立部署入口）
- 分支：`feat/file-app`（worktree `/data/work/mango/mango-file-app`）
- 交付模式：STANDARD
- 需求影响：L2 - 新增一个可独立部署的服务入口，并把 `mango.resource.sync.modules` 的模块名推导补齐为「模块名 + 短模块码」，影响所有按拓扑推导资源归属的应用
- 方案风险：L2 - 若推导只认模块名，`mango-file`/`mango-information` 这类应用会把自己随包的资源声明整体跳过，声明不进平台即等于无鉴权登记
- 最终风险：L2 - 取 max(需求影响, 方案风险)，保留 `AUTHORIZATION` 与 `TENANT` 两个 non-downgradable facts
- 工作区决策：CREATE - 独立 worktree 与分支，主工作区只保留 `.pi/settings.json`
- Assurance baseline：RESOLVED - `mango-pmo/contracts/delivery-assurance.json`，`L2 -> STANDARD`
- Assurance selections：`M01=CREATE; M02=DO_NOT_REBUILD; M03-M07=DISABLE; M08=ENABLE; M09=ENABLE; M10-M16=DISABLE`

## 2. 目标与范围

平台侧 `mango-file` 是唯一还没有独立 app 的模块：只有 `mango-file-starter` 与 `mango-file-preview-app`（预览，无持久化）。拆分到微服务后，文件上传/下载被绑在平台进程里，无法单独扩容、单独升级存储配置。

范围：

- 新增 `mango/mango-app/microservice/mango-file-app`（端口 8085，独立库，Flyway 只跑 `authorization`/`file`/`kv`）。
- 修复 `mango.resource.sync.modules` 按拓扑推导时只返回模块名（`mango-file`）的问题：资源清单里的模块码是短名（`file`），两种写法都要能匹配。
- 文档：`mango-app/README.md`、`mango-app/microservice/README.md` 的 app 表与启动命令。

不包含：文件存储后端（minio/OSS）的真机联调、预览链路迁移、独立库场景的资源登记（见 §7）。

## 3. 可观察系统要求

| ID | 参与者或入口 | 可观察要求 |
|----|--------------|-----------|
| R1 | `mvn -pl :mango-file-app -am package` | 产出可执行 jar，`spring-boot-maven-plugin` 不跳过 repackage |
| R2 | 应用启动（`bootstrap apply`） | 独立库上只建 `file_*` 与 `infra_kv_entry` 等自身表，`state=FINALIZED` |
| R3 | 应用启动（`runtime`） | `/actuator/health` 返回 200 |
| R4 | 资源声明登记 | 平台 `authorization_api_resource` 出现 `/file/%` 声明行，`resource_module_receipt` 中 `module_code=file`、`app_code=mango-file-app` 为 `FINALIZED` |
| R5 | 模块名推导 | `mango.microservice.modules.mango-file=mango-file-app` 时，服务端认领集合包含 `file` 与 `mango-file` |
| R6 | 未配置拓扑的应用 | `mango.resource.sync.modules` 留空且无拓扑时，认领集合为空（维持登记全部的历史行为由空集合表示） |

## 4. 技术决定

| 编号 | 决策 | 理由 |
|------|------|------|
| D1 | 文件 app 端口用 `8085`，不复用 8083 | 8083 是 `mango-file-preview-app`，预览与存储在部署上要能分开扩容 |
| D2 | 依赖集按 `mango-information-app` 裁剪，不含 identity/system remote | `mango-file-core` 只依赖 `mango-file-api`/`mango-resource-api`/`resource-support`/`infra-persistence-api`/`infra-context-api`/`infra-fileproc`，无跨模块服务调用 |
| D3 | 保留 `mango-infra-bootstrap-starter` 之外的最小组装，Flyway 只声明 `authorization`/`file`/`kv` | 与 `mango-information-app` 一致；`kv` 用于 JDBC KV（`mango.kv.store.type=jdbc`），不引入 Redis |
| D4 | 推导结果同时产出 `mango-` 前缀短名 | 资源清单的 `moduleCode` 是 `file`（`db/migration/file` 同源），拓扑键是模块名 `mango-file`，只认一种会让应用跳过自己的声明 |
| D5 | 未改成「业务 app 强制指定 servedModules」 | 显式配置优先的语义已存在，推导只是默认值；强配置会让 `mango app add` 的产物多一处必填 |

## 5. 实施清单

| 编号 | 变更 | 位置 |
|------|------|------|
| I1 | 新增 app 模块与主类 | `mango/mango-app/microservice/mango-file-app/pom.xml`、`src/main/java/io/mango/app/microservice/file/MangoFileAppApplication.java` |
| I2 | 应用配置（端口/库/拓扑/Flyway/KV） | `mango/mango-app/microservice/mango-file-app/src/main/resources/application.yml` |
| I3 | 注册子模块 | `mango/mango-app/microservice/pom.xml` |
| I4 | 推导补短名 | `mango/mango-platform/mango-resource/mango-resource-sync-starter/src/main/java/io/mango/resource/sync/starter/ResourceSyncAutoConfiguration.java` |
| I5 | 推导测试 | `.../src/test/java/io/mango/resource/sync/starter/ServedModulesDerivationTest.java` |
| I6 | 文档 | `mango/mango-app/README.md`、`mango/mango-app/microservice/README.md` |

## 6. 验收映射与结果

| 要求 ID | 验证方式 |
|---------|----------|
| R1 | `mvn -o -q -pl mango-app/microservice/mango-file-app -DskipTests -Dcheckstyle.skip=true -Dpmd.skip=true package`，产出 `mango-file-app-1.0.0-SNAPSHOT.jar`（128 MB） |
| R2 | `java -jar mango-file-app-1.0.0-SNAPSHOT.jar bootstrap apply --mango.bootstrap.strategy=cold --mango.bootstrap.environment-key=local-mango_001-mango-file ...`，日志 `state=FINALIZED, executedSteps=4`；库内 `file_*` 7 张表 + `infra_kv_entry` |
| R3 | `java -jar ... runtime ...` 后 `curl /actuator/health` = 200 |
| R4 | `SELECT COUNT(*) FROM authorization_api_resource WHERE path_pattern LIKE '/file/%'` = 37；`resource_module_receipt` 中 `file / mango-file-app / FINALIZED` |
| R5 | `mvn -o -pl mango-platform/mango-resource/mango-resource-sync-starter test` → `ServedModulesDerivationTest` 4/4（含新增 `derivesShortModuleCodeForMangoPrefixedModuleName`），模块 36/36 通过 |
| R6 | 同测试类 `returnsEmptyWhenTopologyDoesNotMapThisApplication` |

补充门禁：架构门禁 `gateStatus=PASS`（0 违规）、`check-capability-docs` 8 文件通过、`audit-readme-source-facts` 全 OK、`check-admin-aggregate` 0 ERROR。

## 7. 例外与剩余风险

- **独立库无法登记资源声明**：平台 `JdbcBootstrapRepository.assertAuthoritative` 读的是平台自身库的 `mango_bootstrap_control`，应用用自己的库 bootstrap 时该行在应用库里 → 平台返回 500 `BOOTSTRAP_RECEIPT_MISSING`。本次验证因此把文件 app 指向平台库（`mango_dev_mango_001`）。要么允许「收执库」集中，要么把权威校验改成平台侧持有登记表，属框架级改造，另开 issue。
- 文件 app 自身没有安全链（只有 `mango-authorization-resource-access-starter`），直连 8085 时 `/file/files/page` 等返回 200，边界鉴权必须由网关提供——与 `mango-information-app` 现状一致。
- 未验证：网关 `/file/**` 路由（需在 `mango.microservice.routes` 配一条并重启）、minio/OSS 存储真机、预览链路。
- 平台 app 同时打包 `mango-file-starter`，因此 `resource_module_receipt` 中 `file` 模块同时存在 `mango-platform-app` 与 `mango-file-app` 两行（多提供方），部署时应二选一，否则网关按 `mango.microservice.modules` 解析。
