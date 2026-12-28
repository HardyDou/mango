# 标准交付记录

## 1. 元数据

- 任务：`mango` 仓 issue `#1588` 微服务拓扑配置错误没有启动期把关，症状全落在运行时
- 分支：`fix/1588-topology-self-check`（worktree `/data/work/mango/mango-topology-self-check`）
- 交付模式：STANDARD
- 需求影响：L2 - 把「运行时 500」提前为「启动失败」，直接改变存量应用的启动结果
- 方案风险：L2 - 校验误判会让本可运行的应用起不来，需保留提示级与逃生口
- 最终风险：L2 - 取 max(需求影响, 方案风险)
- 工作区决策：CREATE - 独立 worktree 与分支
- Assurance baseline：RESOLVED - `mango-pmo/contracts/delivery-assurance.json`，`L2 -> STANDARD`
- Assurance selections：`M01=CREATE; M02=DO_NOT_REBUILD; M03=ENABLE; M04=DISABLE; M05=DISABLE; M06=DISABLE; M07=DISABLE; M08=DISABLE; M09=ENABLE; M10=DISABLE; M11=DISABLE; M12=DISABLE; M13=DISABLE; M14=DISABLE; M15=DISABLE; M16=DISABLE`

## 2. 目标与范围

2026-12-12 用真实业务仓验证微服务拆分时，同一份配置的三种写法分别在启动后几秒炸在三个与配置无关的地方：
`FILE_ASSET storage config is unavailable`、`Resource 模块依赖缺失: file -> system`、
`渠道担保确认函 V3 文件不存在`。三者的根因都能在启动期判定：拓扑键写错、内部令牌缺失、
`mango.resource.sync.modules` 把依赖模块一起排除而没人提供它们。

范围：

- `MicroserviceTopologyValidator` 分级：4 类配置错误启动失败，2 类保持提示，`mango.microservice.strict=true` 全部升级；
- `ResourceBootstrapStepContributor` 依赖归属检查：本应用提供的模块依赖了「本应用不提供、拓扑也没有归属」的模块时启动失败；
- `ResourceSyncAutoConfiguration` 从 `mango.microservice.modules` 推导「由其它服务提供的模块」，供上一条判定；
- 两个 README 同步（`mango-infra-module` §13.1、`mango-resource` §19）。

不包含：app 生成器（#1564）、一应用一库自动推导、`mango-ops` 部署侧校验、`resource_module_receipt` 多归属仲裁。

## 3. 可观察系统要求

| ID | 参与者或入口 | 可观察要求 |
|----|--------------|-----------|
| R1 | 服务地址漏协议（`127.0.0.1:8084`） | 启动失败，消息点名该键与缺失协议 |
| R2 | `modules.<m>` 指向未声明服务 | 显式声明了 `services` 时启动失败；未声明地址时只提示 |
| R3 | 声明拓扑但无内部令牌 | 本进程打包了模块 → 启动失败；无模块进程（网关）→ 只提示 |
| R4 | `sync.modules` 模式匹配不到任何打包模块 | 启动失败，消息列出本应用打包的模块名 |
| R5 | 模块依赖无人提供 | 启动失败：`Mango resource sync mismatch: Packaged module information depends on [system] …` |
| R6 | 依赖已在拓扑中声明归属 | 通过校验，继续启动 |
| R7 | 依赖已手工初始化 | `mango.resource.sync.allow-missing-dependencies=true` 时只 WARN |
| R8 | 模块无归属但配置正确 | 提示，`strict=true` 时失败 |

## 4. 技术决定

- D1：校验分级而不是一律失败。理由：网关等无模块进程本就不需要内部令牌，把它调整成失败会误伤；
  模块无归属在共享模块场景下可能是有意为之。
- D2：`sync.modules` 的短模块码与模块名都参与匹配。理由：模块名是 `mango-information`、资源清单里的模块码是
  `information`，业务配置两种写法都在用；只认一种会让正确配置被误判（真实运行时复现过）。
- D3：依赖归属的「有人管」判定来自 `mango.microservice.modules` 中归属其它服务的模块，而不是服务发现。
  理由：启动期服务发现可能尚未就绪，声明是唯一可靠来源。
- D4：保留 `allow-missing-dependencies` 逃生口。理由：存储配置等手工种子的存量部署不能因为新增校验而起不来。

## 5. 实施清单

- I1：`MicroserviceTopologyValidator` 改为 `errors` / `hints` 两段收集，`report()` 统一抛出；
- I2：`localModuleKeys()` 让短模块码参与模式匹配；
- I3：`ResourceBootstrapStepContributor` 新增 `unownedDependencies(...)` 与 `modulesServedElsewhere` / `allowMissingDependencies`；
- I4：`ResourceSyncAutoConfiguration.resolveModulesServedElsewhere(...)` 与 `allow-missing-dependencies` 属性；
- I5：测试 `MicroserviceTopologyValidatorTest`（11 例）、`UnownedDependenciesTest`（4 例）、`ResourceBootstrapStepContributorTest` 失败与放行各 1 例；
- I6：README 两处、本记录。

## 6. 验证

| ID | 命令或操作 | 结果 |
|----|-----------|------|
| V1 | `mvn -o -pl mango-infra/mango-infra-module/mango-infra-module-starter test` | 34 tests，全绿 |
| V2 | `mvn -o -pl mango-platform/mango-resource/mango-resource-sync-starter test` | 42 tests，全绿 |
| V3 | `mvn ... checkstyle:check` | 0 违规 |
| V4 | `node mango-pmo/tools/check-capability-docs.mjs --base origin/main --head HEAD` | 通过，8 个文件 |
| V5 | `node mango-pmo/tools/audit-readme-source-facts.mjs` | 0 处不匹配 |
| V6 | 真实 `mango-information-app` + `--mango.resource.sync.modules=information` | 启动失败并点名 `information depends on [system]` |
| V7 | 同上 + `--mango.microservice.modules.mango-system=mango-platform-app` | 通过校验（后续仅因本机无平台实例而失败） |
| V8 | 同上 + 模块归属指向未声明服务且无令牌 | 启动失败，一次列出 3 条原因 |

## 6. 验收映射与结果

| 要求 ID | 验证方式 | 结果 |
|---------|----------|------|
| R1 | V1（`failsWhenServiceAddressIsNotAnAbsoluteHttpUri`） | 通过 |
| R2 | V1（`strictModeFailsWhenModulePointsToUndeclaredService`、`nonStrictModeOnlyWarnsAboutUndeclaredServiceWhenNoAddressIsExplicit`） | 通过 |
| R3 | V1（`failsWhenTopologyIsDeclaredWithoutInternalCallToken`、`acceptsTopologyWithoutTokenWhenNoModuleIsPackagedInThisProcess`） | 通过 |
| R4 | V1（`failsWhenServedModulePatternMatchesNoPackagedModule`、`acceptsServedModulePatternWrittenAsShortModuleCode`） | 通过 |
| R5 | V2 + V6 | 通过，真实应用启动失败并点名依赖 |
| R6 | V2 + V7 | 通过 |
| R7 | V2（`acceptsDependencyOwnedByTopology`、`unownedDependencies` 用例） | 通过 |
| R8 | V1（`strictModeFailsWhenPackagedModuleHasNoOwner`） | 通过 |

## 7. 例外与剩余风险

- 未在完整多服务拓扑（平台 + file + information 同时运行）下回归；
- `strict=true` 在存量多模块应用上的表现未实测，文档已说明用途；
- 依赖归属只校验「本应用提供的模块」的直接依赖，不递归；
- `mango-ops` 部署侧没有对应前置校验，配置错误仍需等应用启动才暴露。
