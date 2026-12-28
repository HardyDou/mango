# 标准交付记录

> Issue [#1560](https://github.com/HardyDou/mango/issues/1560)：多数据源配置写错时静默回落主库，改为启动期可见。

## 1. 元数据

- 任务 ID：#1560
- 交付模式：STANDARD
- 需求影响：L2 - 影响多数据源配置的可诊断性，不改变路由语义
- 方案风险：L2 - 新增一个启动期校验 bean，读既有配置与模块元数据，不注册数据源
- 最终风险：L2
- 工作区决策：CREATE（分支 `fix/1560-datasource-guard`，worktree `/data/work/mango/mango-1560-datasource-guard`）

## 2. 目标与范围

- 目标：把「配了但没生效」从静默回落变成启动期日志。
- 成功条件：引用未声明数据源、primary 与 `spring.datasource.url` 不一致、模块数据源被关闭，三类情况各有明确 WARN；既有回落契约不破坏。
- 处理范围：`mango/mango-infra/mango-infra-persistence/mango-infra-persistence-starter`（新增校验 bean、装配、单测）与模块 README。
- 不处理范围：把回落改成硬失败（`mango-job` 依赖按需缺省语义）；真实 MySQL 多库栈的端到端告警验证。

## 3. 可观察系统要求

| ID | 参与者或入口 | 输入或前置条件 | 预期行为 | 失败语义 | 验收标准 |
|---|---|---|---|---|---|
| R1 | 应用启动 | `mango.persistence.modules.x.datasource` 指向未声明的数据源 | WARN 列出 `来源 -> 数据源名` 与已声明集合 | 静默回落主库（旧行为） | 单测 `reportsModuleDatasourceThatIsNotDeclared` |
| R2 | 应用启动 | `module.properties` 的 `persistence-datasource` 未声明 | 同上 | 同上 | 单测 `reportsModulePropertiesDatasourceThatIsNotDeclared` |
| R3 | 应用启动 | 声明集合与引用一致 | 不产生未声明告警 | — | 单测 `acceptsDeclaredReferences` |
| R4 | 应用启动 | 无额外数据源（`mango-job` 场景） | 不报未声明 | — | 单测 `acceptsApplicationWithoutExtraDatasources` |
| R5 | 应用启动 | `datasources.primary.url` ≠ `spring.datasource.url` | WARN 提示两者分叉 | — | 代码评审（纯配置比较） |

## 4. 技术决定

| ID | 对应要求 | 接口/数据/权限/兼容性决定 | 影响路径 | 回滚方式 |
|---|---|---|---|---|
| D1 | R1–R4 | 校验器只做判断与告警，不注册/替换数据源 | `PersistenceDataSourceConfigurationValidator` | 删除 bean |
| D2 | R3、R4 | 保留既有「模块数据源不存在时回落主库」契约（测试固化） | `PersistenceDataSourceAutoConfigurationTest` | 不适用 |
| D3 | R5 | 主库与 `spring.datasource` 不一致只 WARN，因为 bootstrap 与路由确实使用不同键 | `PersistenceDataSourceConfigurationValidator` | 同上 |

## 5. 实施清单

| ID | 对应决定 | 顺序 | 改动路径 | 完成条件 |
|---|---|---|---|---|
| I1 | D1 | 1 | `.../datasource/PersistenceDataSourceConfigurationValidator.java` | 三类检查 + `undefinedReferences()` 诊断入口 |
| I2 | D1 | 2 | `.../datasource/PersistenceDataSourceAutoConfiguration.java` | 注册 bean，`@ConditionalOnMissingBean` |
| I3 | R1–R4 | 3 | `.../datasource/PersistenceDataSourceConfigurationValidatorTest.java` | 4 例通过 |
| I4 | — | 4 | `mango-infra-persistence/README.md` | 新增「#1560 启动期校验」小节 |

## 6. 验收映射与结果

| 要求 ID | 验证方式 | 结果 |
|---|---|---|
| R1 | `mvn -o -pl mango-infra/mango-infra-persistence/mango-infra-persistence-starter test` | PASS |
| R2 | 同上 | PASS |
| R3 | 同上 | PASS |
| R4 | 同上 | PASS |
| R5 | 代码评审 + 单测构造环境属性 | PASS（实现为 WARN，未单独断言日志） |

## 7. 例外与剩余风险

- 真实 MySQL 多库栈的告警文本未逐条验证（逻辑为纯配置比较）。
- 保持回落语义：校验只 WARN，部署时若忽略日志仍会静默落主库。
