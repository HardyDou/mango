# 标准交付记录

## 1. 元数据

- 任务：`mango` 仓 issue `#1584` 应用独立库时无法登记资源声明（`BOOTSTRAP_RECEIPT_MISSING`）
- 分支：`fix/1584-bootstrap-control-db`（worktree `/data/work/mango/mango-bootstrap-control-db`）
- 交付模式：STANDARD
- 需求影响：L2 - 新增 `mango.bootstrap.control.*` 配置，让 `mango_bootstrap_control` 可以落在独立库，直接决定「每个应用一个库」能否部署
- 方案风险：L2 - 权威账本位置变化会影响 `release id`/`generation`/`fingerprint` 的校验来源，配错会让 bootstrap 或资源登记静默失败
- 最终风险：L2 - 取 max(需求影响, 方案风险)，保留 `AUTHORIZATION` 与 `TENANT` 两个 non-downgradable facts
- 工作区决策：CREATE - 独立 worktree 与分支，主工作区只保留 `.pi/settings.json`
- Assurance baseline：RESOLVED - `mango-pmo/contracts/delivery-assurance.json`，`L2 -> STANDARD`
- Assurance selections：`M01=CREATE; M02=DO_NOT_REBUILD; M03=DISABLE; M04=DISABLE; M05=DISABLE; M06=DISABLE; M07=DISABLE; M08=ENABLE; M09=ENABLE; M10=DISABLE; M11=DISABLE; M12=DISABLE; M13=DISABLE; M14=DISABLE; M15=DISABLE; M16=DISABLE`

## 2. 目标与范围

`mango_bootstrap_control` 是权威账本：应用 bootstrap 时写它，平台侧 `JdbcBootstrapRepository.assertAuthoritative`
在 `POST /resource/declarations/register` 时读它。默认两者同一个库，所以单体与共库形态没问题；一旦每个应用一个库，
账本分裂 → 平台读不到控制行 → 500 `BOOTSTRAP_RECEIPT_MISSING` → 应用接口没有访问模式登记。

范围：

- 新增 `mango.bootstrap.control.{url,username,password,driver-class-name}`，配置后控制行写入该库；
- `mango-file-app` 的配置补该段（`MANGO_BOOTSTRAP_CONTROL_URL` 环境变量）；
- 文档 `mango-infra-bootstrap/README.md` 新增 §6.2「收执库」。

不包含：控制表在收执库的自动建表（仍由平台应用 bootstrap 建）、`mango-ops` 部署参数、登记请求的收执携带改造（备选方案 B）。

## 3. 可观察系统要求

| ID | 参与者或入口 | 可观察要求 |
|----|--------------|-----------|
| R1 | 未配置收执库 | `mango.bootstrap.control.url` 为空时行为不变，控制行仍写应用自己的库 |
| R2 | 配置收执库 | 启动日志打印 `Mango bootstrap control store uses a dedicated database: url=…` |
| R3 | 独立库 + 收执库 | 应用 bootstrap 后，控制行只出现在收执库（平台库），应用库的 `mango_bootstrap_control` 无该环境行 |
| R4 | 独立库 + 收执库 | 资源声明登记成功，`resource_module_receipt` 出现该应用对自身模块的 `FINALIZED` 收执 |
| R5 | 应用库结构 | 迁移仍落在应用自己的库（`file_*` 8 张表在应用库） |
| R6 | 运行时 | `runtime` 启动后 `/actuator/health` 200，业务接口可用 |

## 4. 技术决定

| 编号 | 决策 | 理由 |
|------|------|------|
| D1 | 只换 `JdbcBootstrapRepository` 的数据源，不动平台侧校验逻辑 | 权威校验语义不变，风险最小；备选方案（登记携带收执 + 验签）要改内部令牌语义，留作后续 |
| D2 | 用 `DriverManagerDataSource` 而不是新建 Hikari 连接池 | bootstrap 阶段只做几次短事务，无池化必要，也避免与持久化 starter 的池配置纠缠 |
| D3 | 未配置时不改变任何行为 | 单体/共库形态零影响，升级安全 |
| D4 | 收执库的 `mango_bootstrap_control` 不自动建表 | 平台应用 bootstrap 时已建；自动在收执库建表会让「应用自己的库」缺少 runtime 表，语义更乱。文档写明「先起平台」 |
| D5 | 配置键挂在 `mango.bootstrap.control.*` 而不是复用 `mango.persistence.datasources` | bootstrap 在持久化初始化之前发生，不应依赖模块数据源配置 |

## 5. 实施清单

| 编号 | 变更 | 位置 |
|------|------|------|
| I1 | 新增 `Control` 配置段 | `mango/mango-infra/mango-infra-bootstrap/mango-infra-bootstrap-starter/src/main/java/io/mango/infra/bootstrap/starter/BootstrapProperties.java` |
| I2 | 新增收执库数据源解析 | `.../starter/BootstrapControlStore.java` |
| I3 | 注入收执库数据源并打印生效日志 | `.../starter/BootstrapAutoConfiguration.java` |
| I4 | 单测 | `.../src/test/java/io/mango/infra/bootstrap/starter/BootstrapControlStoreTest.java` |
| I5 | 文件应用配置透出 | `mango/mango-app/microservice/mango-file-app/src/main/resources/application.yml` |
| I6 | 文档 | `mango/mango-infra/mango-infra-bootstrap/README.md` §6.2 |

## 6. 验收映射与结果

| 要求 ID | 验证方式 |
|---------|----------|
| R1 | `BootstrapControlStoreTest.returnsNullWhenControlDatabaseIsNotConfigured`、`ignoresBlankControlUrl`；`mango-infra-bootstrap-starter` 23 例通过 |
| R2 | 实测日志 `Mango bootstrap control store uses a dedicated database: url=jdbc:mysql://127.0.0.1:3306/mango_dev_mango_001` |
| R3 | 应用库 `mango_dev_file_app2` 中 `SELECT COUNT(*) FROM mango_bootstrap_control WHERE environment_key='ctl-test-1584'` = 0；平台库同查询 = 1（`state=FINALIZED, authoritative_generation=1`） |
| R4 | 平台库 `resource_module_receipt` 出现 `mango-file-app / mango-file-app / file / FINALIZED`；`authorization_api_resource` 中 `/file/%` 37 行 |
| R5 | 应用库 `mango_dev_file_app2` 中 `file_*` 表 8 张 |
| R6 | `runtime` 启动后 `/actuator/health` = 200、`/file/settings` = 200，日志无 ERROR |

补充：`mvn -o -pl mango-infra/mango-infra-bootstrap/mango-infra-bootstrap-starter test` → `Tests run: 23, Failures: 0`；
`check-capability-docs` 6 文件通过；实测环境为 MySQL `127.0.0.1:3306`，应用库 `mango_dev_file_app2`、收执库 `mango_dev_mango_001`。

## 7. 例外与剩余风险

- 收执库必须先有 `mango_bootstrap_control`（平台应用 bootstrap 时建）；顺序颠倒会报 `BOOTSTRAP_SCHEMA_UNAVAILABLE`。文档已写明，未做自动建表。
- 换收执库后，原有控制行仍留在旧库；迁移已有环境需要把 `mango_bootstrap_control` 对应行搬到收执库，否则同一 `environment-key` 会因 fingerprint 不同而报 `BOOTSTRAP_FINGERPRINT_MISMATCH`（本次实测即遇到：先用共库跑过一次、环境键相同，改用收执库后换新环境键才通过）。
- `resource_module_receipt` 里 `file` 模块同时存在 `mango-platform-app` 与 `mango-file-app` 两条 FINALIZED（平台应用仍打包 `mango-file-starter`）；按用户口径框架只提供一个全套平台应用，拆分由业务自行决定，因此本次不做摘除，部署时二选一并由 `mango.microservice.modules` 决定网关解析。
- 未覆盖：`mango-ops` 部署参数（`MANGO_BOOTSTRAP_CONTROL_URL` 写入 registry/compose）、备选方案 B（登记携带收执 + 验签）。
