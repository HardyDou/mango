# 标准交付记录

> Issue [#1540](https://github.com/HardyDou/mango/issues/1540)：`mango dev start microservice` 能同时拉起网关，且网关不再因废弃配置键告警。

## 1. 元数据

- 任务 ID：#1540
- 交付模式：STANDARD
- 需求影响：L2 - 影响本地微服务拓扑的启动方式与网关配置键
- 方案风险：L2 - 删除废弃空键并补一条本地服务发现实例，默认路由与令牌校验逻辑未改
- 最终风险：L2
- 工作区决策：CREATE（分支 `fix/1540-gateway-local`，worktree `/data/work/mango/mango-1540-gateway-local`）

## 2. 目标与范围

- 目标：`mango dev start microservice` 一条命令拉起 `mango-platform`、`mango-information`、`mango-gateway`；不在 `mango.dev.json` 的 `app.args` 里写 `runtime`；启动日志不再出现 `spring.cloud.gateway.*` 废弃迁移告警。
- 成功条件：三进程 `ready`；经网关匿名登录 200、匿名未声明接口 401、带令牌业务接口 200；`resource_module_receipt` 中 `information` 为 `FINALIZED`。
- 处理范围：`mango/mango-app/microservice/mango-gateway-app/src/main/resources/application.yml`、`mango.dev.json`、`mango/mango-app/README.md`、`mango/mango-app/microservice/README.md`。
- 不处理范围：nacos 注册中心形态的同一拓扑验证（本地只用 `spring.cloud.discovery.client.simple`）；`java -jar` 裸跑（不执行 bootstrap，按设计退出）。

## 3. 可观察系统要求

| ID | 参与者或入口 | 输入或前置条件 | 预期行为 | 失败语义 | 验收标准 |
|---|---|---|---|---|---|
| R1 | 开发者 | `mango dev start microservice` | 三进程全部 ready | 打印哪个端口被占用 | 三行 `ready` |
| R2 | 网关启动 | 默认配置 | 无 `spring.cloud.gateway` 废弃键告警 | 出现 `no longer supported` 即失败 | 日志 grep 计数为 0 |
| R3 | 匿名用户 | 经网关 `POST /auth/login` | 200 并签发令牌 | 503 表示策略服务不可用 | curl 状态码 |
| R4 | 匿名用户 | 经网关访问未登记的 `/information/**` | 401 | 200 表示越权 | curl 状态码 |
| R5 | 已登录用户 | 经网关访问 `/system/dict/type/list`、`/information/forms/page` | 200 | 401/403 | curl 状态码 |
| R6 | 信息采集应用 | 启动并登记模块声明 | `resource_module_receipt` 中 `information` = `FINALIZED` | 启动失败或 0 行 | SQL 查询 |

## 4. 技术决定

| ID | 对应要求 | 接口/数据/权限/兼容性决定 | 影响路径 | 回滚方式 |
|---|---|---|---|---|
| D1 | R2 | 删除空的 `spring.cloud.gateway:` 键，注释迁移到 `mango.gateway:` 下 | `mango-gateway-app/src/main/resources/application.yml` | 回退提交 |
| D2 | R1、R6 | `mango.dev.json` 的信息采集应用补 `simple.instances.mango-platform-app[0].uri`（`#1539` 后 Feign 目标为服务名） | `mango.dev.json` | 回退提交 |
| D3 | R3–R5 | 不改鉴权与路由逻辑，只更新文档说明实测结论 | `mango-app/README.md`、`microservice/README.md` | 回退提交 |

## 5. 实施清单

| ID | 对应决定 | 顺序 | 改动路径 | 完成条件 |
|---|---|---|---|---|
| I1 | D1 | 1 | `mango-gateway-app/src/main/resources/application.yml` | 启动无迁移告警 |
| I2 | D2 | 2 | `mango.dev.json` | 信息采集能解析到平台服务名 |
| I3 | D3 | 3 | `mango-app/README.md`、`microservice/README.md` | 文档与实测一致 |

## 6. 验收映射与结果

| 要求 ID | 验证方式 | 结果 |
|---|---|---|
| R1 | `node mango-ui/packages/mango-cli/src/index.mjs dev start microservice` | PASS（18081 / 18084 / 18080 全 ready） |
| R2 | `grep -c "no longer supported" .mango/run/logs/mango-gateway.log` | PASS（0） |
| R3 | `curl -X POST http://127.0.0.1:18080/auth/login` | PASS（200） |
| R4 | `curl http://127.0.0.1:18080/information/open/forms/nonexistent` | PASS（401） |
| R5 | 带令牌 `curl /system/dict/type/list`、`/information/forms/page` | PASS（均 200） |
| R6 | `select module_code,state from resource_module_receipt where module_code='information'` | PASS（`FINALIZED`） |

## 7. 例外与剩余风险

- nacos 注册中心形态未验证，本地只用简单服务发现。
- 本地拓扑要求 `mango.web.inner.token` 在两个应用一致；生产由部署清单注入，漏配则信息采集无法登记声明（表现为 `/information/**` 接口资源为 0 行、匿名公开接口 401）。
