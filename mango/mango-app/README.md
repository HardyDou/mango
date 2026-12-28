# Mango App

本仓两个内置应用（`mango-platform-app`、`mango-business-app`）已内置 `mango-authorization-data-grant-starter`，
数据权限 Grant 默认 `optional`，无需额外配置即具备列表签发与详情校验能力。

## 1. 概览
`mango-app` 定义 Mango 后端可部署 Spring Boot 启动入口。它不实现业务能力，只负责把 `mango-platform`、`mango-infra` 和业务 starter 装配成可运行进程。

业务开发者主要在这里决定：本地开发用单体还是微服务、业务 starter 加到哪个 app、运行时配置写在哪里、启动后从哪里确认菜单和接口可用。

## 2. 功能清单

| 能力 | 常用入口 |
|------|----------|
| 本地启动完整 Mango 后端 | Maven 依赖 / HTTP API / Java API |
| 选择单体拓扑做业务开发和联调 | Maven 依赖 / HTTP API / Java API |
| 选择微服务拓扑拆分网关、平台服务、业务服务和文件预览服务 | Maven 依赖 / HTTP API / Java API |
| 为新增业务模块提供部署宿主 | Maven 依赖 / HTTP API / Java API |


## 3. 能力边界
- 不在 app 模块写业务 Controller、Service、Mapper、Entity 或 migration。
- 不在 app 模块放长期领域规则。
- 不把微服务调用方依赖本地 `core` 实现；调用方应使用 `starter-remote`。

## 4. 模块入口
| 模块 | 默认端口 | 职责 |
|------|----------|------|
| `monolith/mango-monolith-app` | `5555` | 单进程装配完整管理后台能力。 |
| `microservice/mango-gateway-app` | `8080` | 网关、路由、边界鉴权和网关资源同步。 |
| `microservice/mango-platform-app` | `8081` | 平台能力提供方，装配 auth、identity、authorization、system、file、workflow、payment 等本地 starter。 |
| `microservice/mango-business-app` | `8082` | 业务服务宿主，默认依赖平台能力 remote starter。 |
| `microservice/mango-file-app` | `8085` | 文件服务独立部署入口（上传/下载/存储），预览仍由 `mango-file-preview-app` 提供。 |
| `microservice/mango-file-preview-app` | `8083` | 文件预览独立部署入口。 |
| `microservice/mango-information-app` | `8084` | 信息采集独立部署入口；字典经 `mango-system-starter-remote` 读平台，见[独立部署指南](../../mango-docs/guides/operations/information-standalone-deployment.md)。 |

app 只控制进程边界和依赖装配。能力的配置、API、migration、菜单和权限仍看各模块 README。

## 5. 接入方式
本地单体启动：

```bash
mvn -f mango/pom.xml -pl :mango-monolith-app -am spring-boot:run
```

本地统一环境脚本：

```bash
scripts/dev-env.sh .env.development backend
scripts/dev-env.sh .env.development all
```

微服务分别启动：

```bash
mvn -f mango/pom.xml -pl :mango-gateway-app -am spring-boot:run
mvn -f mango/pom.xml -pl :mango-platform-app -am spring-boot:run
mvn -f mango/pom.xml -pl :mango-business-app -am spring-boot:run
```

新增业务 starter：

- 单体：加入 `mango-monolith-app` 或业务自己的单体 app。
- 微服务提供方：加入 `mango-business-app`，使用本地 `*-starter`。
- 微服务调用方：加入调用服务，使用 `*-starter-remote`。

## 6. 配置说明
| 配置位置 | 字段 | 含义 |
|----------|------|------|
| `.env.development` | `MANGO_BACKEND_PORT` | 单体本地端口。 |
| `.env.development` | `MANGO_DB_URL`、`MANGO_DB_USERNAME`、`MANGO_DB_PASSWORD` | 单体本地数据库。 |
| `.env.development` | `MANGO_FILE_ROOT` | 本地文件存储根目录。 |
| `.env.development` | `MANGO_CRYPTO_SM4_SECRET_KEY` | SM4 密钥，`mango workspace init` 会写入本地工作区环境。 |
| `mango-monolith-app/application.yml` | `mango.persistence.flyway.modules.*.enabled` | 控制单体各能力模块 migration。 |
| `mango-monolith-app/application.yml`、`mango-platform-app/application.yml` | `spring.servlet.multipart.max-file-size`、`spring.servlet.multipart.max-request-size` | 默认 `10GB`，与文件中心默认单文件上限一致；超过 20MiB 的上传走文件中心分片链路。 |
| `mango-gateway-app/application.yml`、业务配置 | `mango.gateway.routes` | 网关路由：平台默认前缀在代码里，业务只追加自己的前缀，见 §6.3。 |
| `mango-platform-app/application.yml` | YAML 中 `mango` -> `flyway` -> `enabled` | 当前微服务示例默认关闭 Flyway。 |
| `mango-business-app/application.yml` | YAML 中 `mango` -> `flyway` -> `enabled` | 当前业务服务示例默认关闭 Flyway。 |

微服务示例默认使用 H2 内存库并关闭 Flyway，更适合拓扑验证。真实部署需要改为 MySQL、打开目标模块 migration，并补齐注册发现、配置中心、网关路由和安全配置。

**每个应用一个库时的收执库**：`mango_bootstrap_control` 是权威账本，平台侧在处理
`POST /resource/declarations/register` 时会读它校验 `release id`/`generation`/`fingerprint`。
应用使用独立库时账本会分裂，必须把控制行指向平台库，否则登记返回 500 `BOOTSTRAP_RECEIPT_MISSING`：

```yaml
mango:
  bootstrap:
    control:
      url: ${MANGO_BOOTSTRAP_CONTROL_URL:jdbc:mysql://127.0.0.1:3306/mango_platform}
      username: ${MANGO_DB_USERNAME:}
      password: ${MANGO_DB_PASSWORD:}
```

应用自己的表结构与 Flyway 迁移仍留在自己的库；未配置 `mango.bootstrap.control.url` 时行为不变。
`mango-file-app` 已透出 `MANGO_BOOTSTRAP_CONTROL_URL`，其余 app 按同一段配置即可。
新环境请先让平台应用完成 bootstrap（控制表由它创建），再启动业务应用。

### 6.1 Nacos 部署配置

微服务和平台能力 app 提供 `application-nacos.yml`，用于真实注册发现和配置中心部署。Nacos 地址通过环境变量注入：

| 环境变量 | 默认值 | 说明 |
|----------|--------|------|
| `NACOS_SERVER_ADDR` | `127.0.0.1:8848` | Nacos 服务地址。 |
| `NACOS_NAMESPACE` | 空 | Nacos 命名空间。 |
| `NACOS_GROUP` | `DEFAULT_GROUP` | Nacos 配置分组。 |
| `SPRING_PROFILES_ACTIVE` | 当前 app 默认 profile | 启用 `nacos` profile 后加载 Nacos 配置。 |

本仓库提供 `scripts/docker/nacos-compose.yml` 作为本地 Nacos 验证物料，应用容器可使用 `scripts/docker/mango-app.Dockerfile` 构建。部署时仍以具体 app 的 `spring.application.name` 作为服务名，远程 Resource Registry 和 Feign 动态目标会按模块注册信息解析目标服务。

### 6.3 网关路由：平台默认 + 业务扩展

平台默认路由**由模块解析结果生成**，不再写死服务地址与路径：网关启动时向 `ModuleInfoResolver` 查「模块 → 服务」，路径取模块自报的 `module-path`（如 `/file`）加部署 base（`mango-context-path`，如 `/plt`），目标统一是 `lb://<服务名>`。因此：

- 模块新增、搬家、拆到独立服务，网关不需要改配置，重启即生效；
- 实例由注册中心与 LoadBalancer 处理（多实例分摊、下线自动摘除），路由层不再出现 `http://host:port` 直连地址；
- 免登录路径是安全策略，显式列在 `mango.gateway.public-paths`（默认 `/captcha/**`、`/information/open/**`）。

业务只声明自己新增的前缀或做显式覆盖：

```yaml
mango:
  gateway:
    include-defaults: true          # 默认 true，false 表示完全自管路由
    routes:
      - id: business-claim                      # 新 id = 追加
        uri: lb://baohan-claim
        paths: [/claim/**]
      - id: mango-module-mango-system           # 与模块生成的路由同 id = 覆盖
        uri: lb://mango-system-app
        paths: [/system/**]
      - id: mango-module-mango-file             # 关闭某条自动生成的路由
        enabled: false
```

规则只有三条：同 `id` 覆盖自动生成的路由；`enabled: false` 关闭它；其余按声明顺序追加在后面。自动生成的路由 id 为 `mango-module-<模块名>`，免登录路由 id 为 `mango-public-<序号>`。缺 `id`、缺 `uri`、缺 `paths` 会在启动时直接失败，不会静默忽略。

`accessMode: PUBLIC` 会写成路由 metadata `apiAccessMode`，供 API 资源同步登记为免登录接口（默认只有 `/captcha/**` 与 `/information/open/**`）。

验证方式（本地已实测）：模块实例 metadata 不带 `mango-modules` 时网关启动日志给出 `Mango gateway routes skipped: no module path declared by instances`；带清单与 `mango-module-paths` 后路由数量随模块数变化，`GET /authorization/roles`、`GET /system/dict/type/list` 经网关 200。

### 6.2 应用镜像中文字体

`scripts/docker/mango-app.Dockerfile` 在 root 阶段内置完整的中文字体覆盖，应用容器不再需要、也不允许在运行期安装字体：

- 字体包：`fonts-noto-cjk`、`fonts-noto-cjk-extra`、`fonts-noto-color-emoji`、`fonts-liberation`、`fonts-crosextra-carlito`、`fonts-crosextra-caladea`、`fonts-arphic-ukai`（提供真实楷体 AR PL UKai CN，Noto 没有楷体等价字形）、`fonts-arphic-uming`、`fonts-wqy-microhei`，全部来自 Ubuntu jammy 官方仓库，安装后清理 `/var/lib/apt/lists/*`。后两组是 fileproc Aspose 字体替换的次选候选：Aspose 直接读字体文件、不经过 fontconfig，候选字体缺失会让 docx 转 PDF 回退成空白页。
- 族名映射：`scripts/docker/fonts/office-font-aliases.conf` 安装为 `/etc/fonts/conf.d/65-mango-office-font-aliases.conf`。宋体/仿宋/明体/思源宋体映射到 `Noto Serif CJK SC`；楷体映射到 `AR PL UKai CN`；黑体/微软雅黑/等线/苹方/思源黑体/文泉驿等族名映射到 `Noto Sans CJK SC`（不安装文泉驿本体：质量低于 Noto，永远排在 Noto 之后不会被选中）；小标宋系族名映射到 `Noto Serif CJK SC` 并强制 `weight=bold`；`Arial`/`Helvetica`/`Times New Roman`/`Courier New`/`Calibri`/`Cambria` 映射到 `Liberation`/`Carlito`/`Caladea`；无开源等价字体的华文艺术字显式降级到 `Noto Sans CJK SC`；未登记族名弱追加 Noto CJK 与 `Noto Color Emoji` 兜底。所有映射必须写成 `<match target="pattern">` + `mode="assign" binding="strong"`：`fc-match` 认 alias/prefer，LibreOffice 不认，alias 版会在导出 PDF 时静默回退到别的字体。
- 构建期校验：`scripts/docker/fonts/verify-office-fonts.sh` 在 `USER mango` 之前执行，除断言 Aspose 替换候选（`Noto Sans CJK SC`、`Noto Serif CJK SC`、`AR PL UKai CN`、`AR PL UMing CN`、`WenQuanYi Micro Hei`）必须存在外，逐条断言登记族名的 `fc-match` 结果、字体文件可读性、族名 + `charset=9e64`（鹤）的汉字覆盖、小标宋字重大于常规字重、`AR PL UKai CN` 覆盖 U+6977（楷）。任一断言失败即镜像构建失败，避免交付 `fc-list :lang=zh` 为 0 的镜像。
- 运行期验证：`docker run --rm --entrypoint sh <image> -c 'fc-match 宋体 && fc-list :lang=zh | wc -l'` 可直接复查字体覆盖。

业务代码使用 `Font("宋体")`、`Font("微软雅黑")`、`Font("方正小标宋简体")` 等族名即可，无需在应用侧判断字体是否存在。

## 7. API 与扩展
app 层对外暴露的是 Spring Boot 进程和路由，不暴露复用 Java API。

常见验证入口：

- `/actuator/health`：健康检查。
- `/v3/api-docs`、`/swagger-ui.html`：平台 app 和单体的 OpenAPI 文档入口。
- `/auth/**`、`/identity/**`、`/authorization/**`、`/system/**`：平台能力接口。
- `/biz/**`、`/business/**`：微服务业务路由示例。

## 8. 数据与初始化
app 层不拥有业务表。数据库和初始化来自被装配的 starter：

- 单体 `mango-monolith-app` 默认打开 system、authorization、identity、org、captcha、file、template、workflow、job、kv、notice、calendar、numgen、payment、domain 等模块 migration。
- 微服务示例 app 当前默认关闭 Flyway，需要真实联调时按服务边界打开对应模块 migration。
- 菜单和权限初始化来自 authorization 及各业务模块 migration 或初始化器。

新增业务模块时，必须确认业务 starter 被 app 引入，否则 migration、Runner、Initializer、Controller 和 Service 都不会进入运行时。

## 9. 管理入口
app 层只装配权限能力。菜单、权限和租户数据由 `mango-authorization`、`mango-system` 和业务模块初始化。

拓扑选择对权限的影响：

- 单体：本地 starter 直接提供权限、菜单和业务接口；显式启用 realtime server 和 platform event 服务端接口。
- 微服务平台 app：提供 auth、identity、authorization、system、platform event 以及 realtime server 接口。
- 微服务业务 app：通过 remote starter 调用平台能力，并同步自己的业务资源；不提供 `/system/events` 或 realtime server endpoint。
- 网关：通过 `mango-access-gateway-starter` 做边界鉴权和路由。
- Resource Registry：单体在本进程消费资源声明；微服务中普通能力 app 远程上报声明，Resource 能力 app 负责注册中心和目标分发。

### 9.1 本地拓扑分组（`mango.dev.json`）

仓库根的 `mango.dev.json` 把「部署形态」表达成应用分组，二选一启动，不要混着起：

| 分组 | 应用 | 端口 | 说明 |
|------|------|------|------|
| `monolith` | `mango-backend`、`mango-admin` | 18080 / 30001 | 单体：一个后端进程装配全部平台 starter，自带 Web 侧鉴权与资源登记 |
| `microservice` | `mango-platform`、`mango-information`、`mango-gateway` | 18081 / 18084 / 18080 | 微服务：平台应用 + 业务应用（信息采集）+ 网关，鉴权边界在网关 |

```bash
mango dev start monolith       # 单体形态
mango dev start microservice   # 微服务形态（当前受限，见下）
```

约束：

- **服务拓扑只在一处声明**：“`mango.microservice`”。每个进程（网关、平台、业务应用）写同一段：

  ```yaml
  mango:
    microservice:
      token: ${MANGO_INTERNAL_CALL_TOKEN:}        # 内部调用令牌，所有进程共用
      services:                                    # 服务名 -> 地址
        mango-platform-app: ${MANGO_PLATFORM_APP_URI:http://127.0.0.1:8081}
        business-app: ${BUSINESS_APP_URI:http://127.0.0.1:8082}
      modules:                                     # 模块 -> 谁提供
        mango-resource: mango-platform-app
        demo-order: business-app
      routes:                                      # 网关：路径前缀 -> 服务
        - paths: ["/demo/order/**"]
          service: business-app
  ```

  由 `mango-infra-module-starter` 的 `MicroserviceTopologyEnvironmentPostProcessor` 展开成
  `spring.cloud.discovery.client.simple.instances.*`、`mango.module.module-service.modules.*`、
  `mango.gateway.routes[i].*` 与 `mango.web.inner.token`（显式写的低层键优先）。
  `modules` 同时决定网关把某个模块解析到哪个服务，因此不再依赖
  `resource_module_receipt` 里“谁打包过就登记成我提供”的偶然结果。
- `mango-gateway` 声明了 `dependsOn: [mango-platform, mango-information]`，并由 `mango.dev.json` 注入
  `MANGO_PLATFORM_APP_URI` / `MANGO_INFORMATION_APP_URI`。跨进程 Feign 的模块地址由
  `mango-resource-starter-remote` 装配的 `RemoteModuleInfoResolver` 自动解析：本进程清单未命中时向
  注册中心的 `GET /resource/module-deployments` 查询（`resource_module_receipt` 的 `FINALIZED` 行），
  中心不可用时回落本进程清单；`mango.microservice.modules` 里显式声明的模块优先于注册中心结果。
- 三个应用都要连一个 MySQL 库：`mango-platform` / `mango-gateway` 的 `pom.xml` 已带
  `mango-infra-persistence-starter`，`mango.dev.json` 给它们传 `--spring.datasource.*`（本地
  bootstrap 控制表 `mango_bootstrap_control` 与结构校验都依赖它，网关也不例外）。
- 匿名请求（如 `POST /auth/login`）要查访问策略，策略端点
  `GET /authorization/api-resources/access-decision` 自 `#1546` 起为 `PUBLIC`（匿名只返回
  `matched` 与 `accessMode`），因此网关匿名登录不再 503。
- 跨进程的模块声明登记依赖内部调用令牌：`mango-platform` 与 `mango-information` 必须配置同一个
  `mango.web.inner.token`（本地写在 `mango.dev.json` 的 args 里），否则信息采集启动时会报
  `403 Internal call token is not configured`，`/information/**` 的接口资源一条也不会登记，匿名公开接口退回 401。
- `mango dev` 只运行 `runtime` 模式（`processMode` 只能写在应用定义里、不能写进 `args`）；
  `java -jar` 裸跑不会执行 bootstrap，会以 `BOOTSTRAP_RECEIPT_MISSING` 退出，请用
  `mango dev start microservice` 或 `java -jar mango-gateway-app.jar runtime …`。

## 10. 快速开始
1. 本地开发优先选择单体，减少服务间调用和配置复杂度。
2. 业务模块完成 `api/core/starter` 拆分后，把本地 starter 加入单体或业务服务。
3. 如果业务服务需要调用平台能力，加入对应 `starter-remote`。
4. 在 app 配置中打开业务模块 migration 和必要能力开关。
5. 启动 app，验证数据库表、菜单、权限、接口和前端页面。
6. 再根据部署需要拆成网关、平台服务、业务服务和文件预览服务。

## 11. 问题排查
- 业务接口 404：检查 starter 是否加到当前启动 app。
- 表没创建：检查 migration 是否随 starter 进入 classpath，Flyway 模块开关是否打开。
- 单体能用、微服务不能用：检查调用方是否使用 remote starter、网关路由是否覆盖目标路径。
- 菜单初始化了但页面打不开：检查前端页面 key 和菜单 component 是否一致。
- 菜单或接口资源未注入：检查部署入口是否装配本地 Resource Registry runtime，微服务能力 app 是否装配 `mango-resource-starter-remote` 和 `mango-resource-sync-starter`。
- 微服务示例没有真实数据：示例默认 H2 和关闭 Flyway，真实联调要改配置。

## 12. 相关文档
- [后端模块规范](../../mango-pmo/rules/backend/05-module.md)
- [后端测试规范](../../mango-pmo/rules/backend/08-test.md)
- [能力说明维护规范](../../mango-pmo/rules/08-capability-docs.md)

## 13. 补充资料
- [单体部署入口](./monolith/mango-monolith-app/README.md)
- [微服务部署入口](./microservice/README.md)
- [Mango 后端根 README](../README.md)
- [Mango 能力地图](../../mango-docs/capabilities/README.md)

### Issue #661 文件打包大小控制影响

`mango-file` 新增可选的 `packageFilesWithSizeControl` Java/HTTP/Feign 入口，文件预览 app 的测试替身仅同步公共 `FileApi` 方法以保持编译兼容。现有 app 装配、服务路由、启动配置、文件上传、预览和下载入口均不变；需要控制单个 ZIP 最终大小的业务调用方应直接使用文件模块的新入口。

### Issue #1055 信息采集模块迁移开关

单体 `application.yml` 的 `mango.persistence.flyway.modules.mango-information.enabled=true` 声明信息采集模块迁移。未声明而 classpath 存在该模块迁移时启动会失败并提示补声明；既有模块迁移开关、Flyway 顺序和单体启动入口不变。

### Issue #14 探针路径白名单

单体 `application.yml` 的 IP 白名单规则由 `/actuator/health` 改为 `/actuator/health/**`，同一规则同时覆盖 `/actuator/health` 与 readiness、liveness 分组。`/actuator/**` 不参与 API 资源声明同步，探针只靠这条白名单或 `mango.auth.security.permit-paths` 放行；白名单 CIDR 需写完整四段。单体启动入口、既有业务接口鉴权与已有白名单规则语义不变。

### Issue #1167 单体 Flyway 模块声明与冷基线

单体 `application.yml` 不再声明没有 migration 的 `notification` 模块；`mango.persistence.flyway.modules` 只列真实拥有 `db/migration/<module>` 的模块。启用构建期冷基线时，声明了空模块会在空库 fail closed。单体启动、模块顺序、已有库增量迁移和现有配置项均不变。

### 6.4 网关路由的来源

网关启动时按模块解析结果生成路由，不再手写前缀表：

- 「模块 → 服务」来自注册中心实例 metadata（`mango-modules`）或部署配置 `mango.microservice.modules`；
- 「模块 → 路径前缀」来自 metadata（`mango-module-paths`）与部署配置 `mango.microservice.module-paths` 的并集
  （聚合型应用 metadata 放不下全部前缀，需要用配置补齐，否则日志出现
  `Mango gateway routes skipped module …`）；
- 目标统一是 `lb://<服务名>`，实例由注册中心给出；服务实例下线时对应模块路由立即 503，其它模块不受影响；
- 部署基准目录看 `spec` 中的 `base`（如文件服务放在 `/plt` 下则前缀为 `/plt/file/**`）。

前缀拼接（部署基准 + 模块路径）与模块编号归一化的实现在 `mango-infra-module-api` 的
`ModulePaths.join` 与 `ModuleCodes.normalize`，网关与 Feign 共用同一份，不再各写一套。

鉴权仍走 `/authorization/api-resources/access-decision`：网关是 WebFlux 应用，Feign 客户端由
`DiscoveryInstanceFeignClient` 按注册中心实例寻址（见 `mango-infra-feign` README §7.3）。

### 6.6 预览服务的 Office 转换来源

`mango-file-preview-app` 默认走 fileproc 的 Aspose 转换（`office.plugin.enabled: ${KK_OFFICE_PLUGIN_ENABLED:false}`），镜像不需要安装 LibreOffice；已有 LibreOffice 的部署把 `KK_OFFICE_PLUGIN_ENABLED` 设为 `true` 即可切回引擎插件。

### 6.7 路由刷新

模块路由由 `MangoModuleRouteDefinitionLocator` 持有快照，默认每 30 秒重建并发布 `RefreshRoutesEvent`（`mango.gateway.route-refresh-seconds`，0 表示只在启动期计算一次）。滚动发布时新实例上线、老实例下线都会改变「模块 → 服务」的答案，启动期只算一次会让新服务必须重启网关才可达；解析失败时保留上一份快照并告警。
