# 标准交付记录

## 1. 元数据

- 任务：`mango` 仓 issue `#1579` 清单以 classpath 为准 + 启动期点名不一致
- 分支：`feat/module-manifest-derivation`（worktree `/data/work/mango/mango-manifest-derivation`）
- 交付模式：STANDARD
- 需求影响：L2 - 三处手写模块清单在漏写时从「静默不生效」改为「按 classpath 执行并 WARN」，并把拓扑不一致提前到启动期，影响 1.17.x 起所有微服务形态部署的启动行为
- 方案风险：L2 - 改的是 Flyway 解析顺序与资源声明归属推导，错误实现会让模块迁移漏跑或让业务应用继续冒认平台模块
- 最终风险：L2 - 取了 max(需求影响, 方案风险)，并因涉及鉴权链路（网关模块解析、登录 503）保留 non-downgradable facts 校验
- 工作区决策：CREATE - preflight 判定 `M01 decision: CREATE; source=policy`，新建独立 worktree 与分支
- Assurance baseline：RESOLVED - `mango-pmo/contracts/delivery-assurance.json`，`L2 -> STANDARD`
- Assurance selections：`M01=CREATE; M02=DO_NOT_REBUILD; M03-M07=DISABLE; M08=ENABLE; M09=ENABLE; M10-M16=DISABLE`

## 2. 目标与范围

三处手写模块清单（`mango.persistence.flyway.modules`、`mango.resource.sync.modules`、`mango.microservice.modules`）在「随包引入的模块」与「清单写的内容」不一致时，故障离配置很远：

| 清单 | 漏写的症状 |
|------|-----------|
| `mango.persistence.flyway.modules` | 运行期 `Table 'xxx' doesn't exist` |
| `mango.resource.sync.modules` | 业务应用把随包带入的平台模块全部认领，网关把 `mango-authorization` 解析到业务进程，`/auth/login` 503 |
| `mango.microservice.modules` | `Load balancer does not contain an instance for the service xxx` |

范围：框架侧推导与校验 + 启动期告警 + CLI 模板收敛。不包含：真实三进程端到端回归、`mode: ALL` 场景的归属改造。

## 3. 可观察系统要求

| ID | 参与者或入口 | 可观察要求 |
|----|--------------|-----------|
| R1 | 应用启动（Flyway） | `modules` 未声明的 classpath 模块仍执行迁移，并打一条 WARN 列出模块名 |
| R2 | 应用启动（Flyway，严格模式） | `mango.persistence.flyway.allow-undeclared-modules=false` 时维持启动失败与原报错文案 |
| R3 | 应用启动（资源声明） | `mango.resource.sync.modules` 留空时，只认领 `mango.microservice.modules` 中指向本应用的模块 |
| R4 | 应用启动（拓扑校验） | 模块指向未声明服务 / 随包模块无归属时 WARN；`mango.microservice.strict=true` 时启动失败并点名模块与服务 |
| R5 | 资源收执写入 | 同一模块已由其它应用 FINALIZED 登记时，写入前 WARN 并点名冲突应用 |
| R6 | CLI `mango app add` | 生成的应用配置不再抄写 kv/resource 迁移清单，只保留 `authorization` 与业务模块 |

## 4. 技术决定

| 编号 | 决策 | 理由 |
|------|------|------|
| D1 | Flyway 清单反转：`modules` 只写需要覆盖的模块，其余按 classpath 自动执行 | 新增模块不该因为漏写一行配置而静默不迁移；`PersistenceFlywayAutoConfiguration` 本来就能扫 classpath |
| D2 | 新增 `mango.persistence.flyway.allow-undeclared-modules`（默认 `true`） | 保留旧行为开关，老环境可显式回到严格模式 |
| D3 | `mango.resource.sync.modules` 未显式配置时按 `mango.microservice.modules` 推导 | 拓扑已是「模块 -> 服务」的唯一真值，不再要求业务仓抄第二份 |
| D4 | 新增 `mango.microservice.strict`（默认 `false`）做启动期一致性校验 | 新环境可让配置错误直接失败，老环境不因历史脏数据起不来 |
| D5 | 收执表同模块被多应用占用时写入前 WARN | 这是「登录 503」根因，必须在写入那一刻可观测 |
| D6 | CLI 模板不再抄 kv/resource 迁移清单 | 与 D1 配套，模板只留需要覆盖的模块 |

## 5. 实施清单

| 编号 | 文件 | 改动 |
|------|------|------|
| I1 | `mango/mango-infra/mango-infra-persistence/mango-infra-persistence-starter/src/main/java/io/mango/infra/persistence/starter/PersistenceFlywayProperties.java` | 新增 `allowUndeclaredModules`（默认 `true`） |
| I2 | `.../starter/PersistenceFlywayAutoConfiguration.java` | `validateConfiguredClasspathModules` 返回未声明模块；允许时 WARN 并追加 `ModuleMigration`；严格模式保留原异常 |
| I3 | `mango/mango-platform/mango-resource/mango-resource-sync-starter/src/main/java/io/mango/resource/sync/starter/ResourceSyncAutoConfiguration.java` | 修 `servedModules` 未传入构造器的遗留缺陷；新增 `resolveServedModules` |
| I4 | `mango/mango-infra/mango-infra-module/mango-infra-module-starter/src/main/java/io/mango/infra/module/starter/topology/MicroserviceTopologyValidator.java` | 新增启动期校验器 |
| I5 | `.../starter/ModuleAutoConfiguration.java` | 注册校验器 bean |
| I6 | `mango/mango-platform/mango-resource/mango-resource-core/src/main/java/io/mango/resource/core/sync/ResourceModuleReceiptRepository.java` | `recordSuccess` 前 `warnOnConflictingProvider` |
| I7 | `mango-ui/packages/mango-cli/templates/business-app/src/main/resources/application.yml.template` | 迁移清单只留 `authorization` 与业务模块 |
| I8 | 三个 README（persistence / module / resource） | 同步配置项与语义 |

## 6. 验收映射与结果

| 要求 ID | 验证方式 | 结果 |
|---------|----------|------|
| R1 | `mvn -o -pl mango-infra/mango-infra-persistence/mango-infra-persistence-starter -Dtest=PersistenceFlywayAutoConfigurationTest test` 的 `undeclaredClasspathModules_shouldRunWithDefaultsWhenAllowed` | PASS（28/28，未声明模块建表成功） |
| R2 | 同测试类 `configuredModules_shouldFailWhenClasspathModuleIsNotDeclared`（加 `allow-undeclared-modules=false`） | PASS（仍抛 `Mango Flyway classpath migration modules are not fully declared`） |
| R3 | `mango/mango-platform/mango-resource/mango-resource-sync-starter/src/test/java/io/mango/resource/sync/starter/ServedModulesDerivationTest.java` | PASS（35/35，推导 / 显式优先 / 空场景） |
| R4 | `mango/mango-infra/mango-infra-module/mango-infra-module-starter/src/test/java/io/mango/infra/module/starter/topology/MicroserviceTopologyValidatorTest.java` | PASS（5 例：通过 / 未归属失败 / 未声明服务失败 / 非严格只 WARN / 未配置跳过） |
| R5 | `mvn -o -pl mango-platform/mango-resource/mango-resource-core test` | PASS（107/107，编译期与既有回归通过；冲突告警需真实多应用数据触发） |
| R6 | `node --test mango-ui/packages/mango-cli/tests/app-add.test.mjs` | PASS（3/3） |
| 全局 | `mvn checkstyle:check`、`node mango-pmo/tools/check-capability-docs.mjs --base origin/main --head HEAD`、`PR_BODY_FILE=.pr-body.md node mango-pmo/tools/risk-verification.mjs` | PASS（0 违规 / `13 changed files inspected` / `Risk verification contract passed: L2.`） |

## 7. 例外与剩余风险

- 未在真实微服务拓扑（网关 + 平台 + 业务应用三进程、共享库）上跑端到端；`mango.microservice.strict` 只做了单元级验证。
- `allow-undeclared-modules=true` 把「漏写清单」从启动失败改为默认执行 + WARN：若某模块默认 `locations` 与实际脚本目录不一致，问题会推迟到运行期暴露。
- 收执冲突检测只覆盖已 `FINALIZED` 的其它应用，同一次启动内的先写后写竞争仍可能留下两条收执。
- `mango.resource.sync.mode: ALL` 场景下 `servedModules` 不生效（该模式本就登记全部模块，归属由网关侧拓扑决定），本次不改造。
