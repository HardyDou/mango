# @mango/cli

## 1. 概览

`@mango/cli` 是 Mango 面向业务项目的命令行入口，用来生成业务项目、追加 Mango 可选能力、生成业务模块骨架、同步 PMO baseline，并编排本地后端和前端开发进程。

代码入口和发布事实：

| 项目          | 值                                                                                                                                        |
| ------------- | ----------------------------------------------------------------------------------------------------------------------------------------- |
| NPM 包        | `@mango/cli`                                                                                                                              |
| 当前发布版本  | `1.5.10`                                                                                                                                  |
| bin 命令      | `mango`、`mango-cli`                                                                                                                      |
| 命令入口      | `src/index.mjs`                                                                                                                           |
| 发布 registry | 由发布配置或 `MANGO_RELEASE_NPM_PUBLISH_REGISTRY` 注入                                                                                    |
| 使用 registry | 由项目配置或 `MANGO_NPM_REGISTRY` 注入                                                                                                    |
| 随包发布文件  | `src`、`templates`、`admin-modules.json`、`module-projections.json`、`release-versions.json`、`CHANGELOG.md`、`README.md`、`package.json` |

## 2. 功能清单

| 能力                           | 命令入口                                                                                                          | 改动范围                                                                      |
| ------------------------------ | ----------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------- |
| 新建 Mango 业务项目            | `mango init <project> --preset full`、`mango init <project> --preset custom`                                      | 新项目目录                                                                    |
| custom 项目追加 Mango 可选能力 | `mango add file workflow --project-dir <dir>`                                                                     | 前端依赖、页面注册、runtime config、后端 POM、`mango.config.json`             |
| 生成业务模块骨架               | `mango module add order --aggregate sales-order --project-dir <dir>`                                              | `backend/modules`、`frontend/packages`、POM、Flyway 模块开关、业务配置        |
| 生成独立业务应用               | `mango app add order-service --module order --port 5561 --project-dir <dir>`                                      | `backend/apps`、`backend/pom.xml`、`mango.dev.json`、模块 `module-service`    |
| 检查和同步业务 PMO bundle      | `mango pmo status`、`mango pmo check`、`mango pmo sync`、`mango pmo upgrade`、`mango pmo rollback`                | `business-pmo`、`.agents/skills`、部分 `business-docs`、`AGENTS.md`、兼容脚本 |
| 初始化和启动本地开发工作区     | `mango workspace init`、`mango workspace status`、`mango workspace doctor`、`mango dev doctor`、`mango dev start` | `.mango/workspace.json`、`.mango/dev-workspace.env`、`.mango/run`             |
| 拉取当前 Mango 版本文档包      | `mango docs pull`、`mango docs status`、`mango docs path`                                                         | `.mango/docs/<mango.version>`                                                 |
| 编排本地优先发布批次           | `mango release plan`、`prepare`、`publish`、`status`、`repair` 与 `mango release registry doctor`                 | `.changeset/release-plan.json`、`.runtime/mango-release/<planDigest>`         |
| 聚合模块真实运行态             | `mango module doctor mango-link`                                                                                  | loopback Actuator、Admin Shell、项目 Playwright                               |
| 查看发布说明                   | `mango changelog`                                                                                                 | 不改文件                                                                      |

## 3. 能力边界

- 不作为业务前端运行时依赖安装到 `dependencies`；业务前端使用 `@mango/admin`、`@mango/file` 等运行时包。
- 不替代 Maven、NPM、Vite、数据库迁移和浏览器验收；CLI 只做模板生成、静态契约校验和本地进程编排。
- 不在 full preset 项目里追加 Mango 可选能力；full preset 已包含全部可选能力，`mango add` 会拒绝执行。
- 不负责生产部署。`mango dev start` 面向本地开发，生产运行应使用业务项目自己的部署脚本、镜像或进程管理。
- 不自动覆盖业务已经接管的 PMO 文档、`AGENTS.md`、`mango.dev.json` 和业务代码。
- `mango release` 只允许在 Mango 主仓内编排 Mango 平台组件发布，不用于 Mango 普通 PR、业务 PR、业务应用打包、部署或发布；业务项目安装 CLI 后也不会获得项目级 `mango-release` Skill。

## 4. 模块入口

CLI 负责：

- 从 `templates/full` 渲染业务项目。
- 根据 `release-versions.json` 锁定 Mango 后端 Maven 版本和 NPM 包版本。
- 根据 Catalog 生成并随包发布的 `module-projections.json`、preset 和 module code 生成前端依赖、页面注册、样式入口、运行时模块配置、默认配置和后端 Maven 依赖；`admin-modules.json` 是同一 Catalog 的 Admin 兼容投影，不再由 CLI 人工维护。
- 为生成项目写入最后执行的 `backend/architecture-verification` 模块和后端 CI；`mvn verify` 在完整 Reactor、完整代码范围内同时执行 Mango 架构规则、P3C/PMD、Checkstyle 和 SpotBugs，并拒绝缩小检查范围的命令行覆盖。
- 生成的业务 `backend/config/quality/checkstyle.xml` 与 `mango-maven-plugin` canonical 规则逐字节一致（CLI 测试断言两者相同，规则变更必须同步模板投影）：只保留能定位真实缺陷的检查，缩进、空白、换行、括号位置、魔法数字、声明顺序与静态变量命名等格式规则不在门禁内，交由 IDE 或格式化器在提交前完成。方法级圈复杂度超过 20 时才报告，默认不启用 NPath 和布尔表达式复杂度门禁；需要更严格规则的项目可以维护这份文件。
- 生成项目的 `backend/config/quality/pmd-mango.xml` 与 `mango-maven-plugin` canonical 规则保持一致（PMD 7 高价值规则集：缺陷、资源泄漏、并发正确性和基础安全；不检查类级总圈复杂度，方法级复杂度由 Checkstyle `max=20` 约束）。
- 业务项目可用 `mango.check.reportOnlyRules` 把指定规则降为只报告不阻断，用 `mango.check.checkstyle.cyclomaticComplexityMax` 和 `mango.check.checkstyle.fileLengthMax` 覆盖阈值，不必复制整份规则文件。
- 读取 `mango.dev.json`、`.mango/workspace.json`、`.mango/dev-workspace.env`、`.mango/dev-workspace.local.json`，启动本地开发应用。
- 维护受 `mango-cli` marker 保护的代码块，例如 `backend/pom.xml`、`backend/app/pom.xml`、`frontend/src/main.ts`、`application.yml` 中的 managed block。
- 同步业务 PMO baseline、项目级 Skill、兼容脚本和 Agent 入口。
- 通过精确依赖的 `@mango/pmo` 安装版本化 PMO bundle，并用 `baseline.json`、`pmo-lock.json` 和逐文件 hash 校验业务仓是否漂移。
- 原子升级或回滚 baseline、项目锁和 bundle-owned Skill；项目级 Skill 同步不修改用户级 Codex plugin 配置。
- 按业务项目锁定的 Mango 后端版本，从 Maven 仓库拉取 `io.mango:mango-docs-bundle:<version>`，解包到 `.mango/docs/<version>`，供业务开发和 AI 优先读取同版本 README、能力文档、规则和示例。

CLI 不负责：

- 业务模块内部领域设计。
- Mango 平台模块的运行时逻辑。
- 数据库表结构设计和迁移执行本身。
- 业务项目已有文件的语义合并；没有 managed block 的文件不会被 CLI 猜测修改。

## 5. 接入方式

全局安装只用于创建项目、历史项目升级和跨仓库临时诊断：

通过企业 npm group 安装；公开文档不登记公司内部仓库地址：

```bash
npm view @mango/pmo@1.3.8 version --registry "$MANGO_NPM_REGISTRY"
npm view @mango/cli@1.5.10 version --registry "$MANGO_NPM_REGISTRY"
npm install -g @mango/cli@1.5.10 --registry "$MANGO_NPM_REGISTRY"
```

两个查询都返回精确版本后，该批次才可供业务项目安装。PMO 升级会整体同步 baseline、Agent 入口和 `.agents/skills`，不需要逐个安装 Skill。

生成 full 项目：

```bash
mango init demo-admin --preset full --topology monolith
cd demo-admin/frontend
pnpm install
pnpm exec mango workspace init
pnpm exec mango workspace status
pnpm exec mango dev doctor
pnpm exec mango dev start
```

业务仓日常开发以项目内锁定的 `@mango/cli` 为准。进入生成项目的 `frontend` 后先安装依赖，再用 `pnpm exec mango workspace ...`、`pnpm exec mango dev ...` 和 `pnpm exec mango frontend ...` 执行本地开发命令。系统 `PATH` 上的 `mango` 可能是旧全局入口，不能作为业务项目 CLI 版本依据。

生成项目中的 `scripts/dev-workspace.sh` 只保留为历史兼容 shim，会把旧命令转发到 Mango CLI。历史项目升级时，先用全局 CLI 执行 `mango pmo upgrade --project-dir . --to 1.3.8 --sync-shell`；该升级会锁定升级前已有、且当前合同明确支持的生命周期文档版本。已经锁定到该 bundle 的项目只需用 `mango pmo sync --project-dir . --sync-shell` 修复当前锁。随后进入 `frontend` 安装项目内依赖，并在每个 active worktree 执行 `pnpm exec mango workspace init` 生成 `.mango/workspace.json` 并补齐 `.mango/dev-workspace.env`。

生成 custom 项目：

```bash
mango init demo-custom --preset custom --modules workflow,template --topology monolith
```

追加 Mango 可选能力到 custom 项目：

```bash
mango add file notice --project-dir demo-custom
```

生成业务模块骨架：

```bash
mango module add order --aggregate sales-order --aggregate-name 销售订单 --module-name 订单模块 --project-dir demo-custom
```

生成独立业务应用（把一个业务模块拆成单独进程）：

```bash
mango app add order-service --module order --port 5561 --project-dir demo-custom
```

生成 `backend/apps/order-service`（pom、`OrderServiceApplication`、`application.yml`），把 `apps/order-service` 挂进 `backend/pom.xml` 的 `mango-cli:business-apps` 标记块，在 `mango.dev.json` 追加同名 app（复用已有 Spring Boot app 的 `lifecycleKey`、`goal`、`bootstrapReceiptDirectory`，端口写在 `MANGO_<APP>_PORT`），并给模块的 `module.properties` 写 `module-service=<app>`。未传 `--db` 时与已有后端共用工作区库；传 `--db` 时该 app 独占该库。名字与已有模块子模块（如 `order-api`）冲突、端口被占用都会直接失败且不留下半生成应用。拆分后跨进程调用还需要把调用方换成 `-starter-remote` 并配置模块地址解析（见 issue #1539）。

显式传入的 `--module-name` 和 `--aggregate-name` 是中文展示名，至少包含一个中文字符。CLI 在创建目录或修改 POM、配置、入口和 lockfile 前完成校验；纯英文显示名会直接失败且不留下半生成模块。未传 `--module-name` 时继续使用带“模块”的默认显示名，未传 `--aggregate-name` 时保持现有聚合 Pascal 名兼容行为。

同步 PMO baseline：

```bash
mango pmo status --project-dir demo-custom
mango pmo check --project-dir demo-custom
mango pmo check --project-dir demo-custom --locked
mango pmo sync --project-dir demo-custom --dry-run
mango pmo sync --project-dir demo-custom
mango pmo upgrade --project-dir demo-custom --to 1.3.8
mango pmo rollback --project-dir demo-custom --dry-run
```

拉取当前项目对应版本的 Mango 文档包：

```bash
mango docs status --project-dir demo-custom
mango docs pull --project-dir demo-custom
mango docs path --project-dir demo-custom
```

`mango docs pull` 默认从项目 `mango.config.json.mavenRepository` 拉取 `io.mango:mango-docs-bundle:<mangoBackendVersion>:jar`。业务仓没有 Mango 源码时，AI 和开发者应先读取 `mango docs path` 输出目录下的同版本文档，再参考在线文档或历史上下文。需要临时验证其它版本或仓库时使用：

```bash
mango docs pull --project-dir demo-custom --version 1.0.1 --maven-repository "$MANGO_MAVEN_REPOSITORY" --force
```

## 6. 配置说明

### 6.1 init 命令参数

| 参数                 | 默认值                                          | 含义                                                   | 影响行为                                           | 源码入口                                       |
| -------------------- | ----------------------------------------------- | ------------------------------------------------------ | -------------------------------------------------- | ---------------------------------------------- |
| `<project>`          | 无                                              | 目标项目名                                             | 会转成 kebab case 作为目录名和默认 project code    | `parseArgs`                                    |
| `--preset`           | `full`                                          | 项目预设，支持 `full`、`custom`                        | full 使用聚合 starter；custom 按模块选择依赖       | `validateOptions`、`renderBackendDependencies` |
| `--modules`          | 空                                              | custom 项目的可选模块列表；支持逗号列表、`all`、`none` | 决定前端包、页面注册、后端 starter、运行时模块配置 | `resolveModuleCodes`                           |
| `--topology`         | `monolith`                                      | 拓扑，支持 `monolith`、`microservice`                  | 决定生成拓扑文档和 runtime config 的微前端入口     | `validateOptions`、`renderRuntimeModulesJson`  |
| `--package`          | `com.example.mango`                             | Java base package                                      | 渲染后端包名和源码路径                             | `buildVariables`                               |
| `--group-id`         | 同 `--package`                                  | Maven groupId                                          | 渲染生成项目 Maven 坐标                            | `parseArgs`                                    |
| `--version`          | `1.0.0-SNAPSHOT`                                | 生成项目版本                                           | 渲染 Maven 和前端业务包版本                        | `buildVariables`                               |
| `--mango-version`    | `release-versions.json` 的 `maven.mangoBackend` | Mango 后端 Maven 版本                                  | 写入生成项目 Maven 依赖版本                        | `defaultVersions`                              |
| `--npm-registry`     | CLI 内置企业默认值；可显式传入                  | 生成项目 `.npmrc` registry                             | 前端安装 Mango NPM 包时使用                        | `parseArgs`                                    |
| `--maven-repository` | CLI 内置企业默认值；可显式传入                  | 生成项目 Maven 仓库                                    | 后端拉取 Mango Maven 包时使用                      | `parseArgs`                                    |
| `--force`            | `false`                                         | 目标目录已存在时是否覆盖                               | 为 true 时先删除目标目录再生成                     | `main`                                         |
| `dev:micro` / `build:micro` | 微前端开发与构建 | `pnpm dev:micro`、`pnpm build:micro` | 脚本清单决定同时启动或构建哪些微应用 |

### 6.2 mango.config.json

`mango init` 会在项目根目录生成 `mango.config.json`，`mango add` 和 `mango module add` 都依赖它判断项目状态。

| 字段                             | 示例                                            | 含义                                               | 写入 / 更新入口                        |
| -------------------------------- | ----------------------------------------------- | -------------------------------------------------- | -------------------------------------- |
| `project`                        | `demo-admin`                                    | 项目 code                                          | `writeMangoConfig`                     |
| `preset`                         | `custom`                                        | 当前项目预设                                       | `writeMangoConfig`                     |
| `topology`                       | `monolith`                                      | 当前拓扑                                           | `writeMangoConfig`                     |
| `basePackage`                    | `com.example.mango`                             | Java 根包名                                        | `writeMangoConfig`                     |
| `groupId`                        | `com.example.mango`                             | Maven groupId                                      | `writeMangoConfig`                     |
| `projectVersion`                 | `1.0.0-SNAPSHOT`                                | 业务项目版本                                       | `writeMangoConfig`                     |
| `mangoBackendVersion`            | `release-versions.json` 的 `maven.mangoBackend` | Mango 后端固定 Maven 版本                          | `writeMangoConfig`                     |
| `paths.backend`                  | `backend`                                       | 后端 Maven 根目录；历史仓可设为 `business-backend` | `writeMangoConfig`，历史仓人工配置一次 |
| `paths.frontend`                 | `frontend`                                      | 前端根目录                                         | `writeMangoConfig`，历史仓人工配置一次 |
| `paths.businessDocs`             | `business-docs`                                 | PMO 生命周期文档根目录                             | `writeMangoConfig`，历史仓人工配置一次 |
| `pmoChecks.frontendPageBaseline` | `true`                                          | 是否执行前端页面骨架基线；仅布尔 `false` 关闭      | `writeMangoConfig`、`pmo sync/upgrade` |
| `modules.required`               | `authorization`、`system`                       | 必选 Mango 平台能力                                | `writeMangoConfig`                     |
| `modules.optional`               | `workflow`、`template`                          | 已启用的 Mango 可选能力                            | `writeMangoConfig`、`addModules`       |
| `mangoFrontendVersions`          | `@mango/admin` 等                               | 前端 Mango 包版本锁                                | `writeMangoConfig`                     |
| `npmRegistry`                    | NPM group URL                                   | 项目 NPM registry                                  | `writeMangoConfig`                     |
| `mavenRepository`                | Maven public URL                                | 项目 Maven 仓库                                    | `writeMangoConfig`                     |
| `businessModules`                | 业务模块列表                                    | `mango module add` 追加的业务模块登记              | `updateBusinessConfig`                 |

`pmoChecks.frontendPageBaseline` 缺失时按 `true` 处理，保证旧项目行为不变。`mango pmo sync/upgrade` 会为已有 `mango.config.json` 补齐默认值并保留显式 `false`，`mango pmo check --locked` 会拒绝字符串、数字、数组、空值和错误 JSON。关闭时 GitHub/Gitea 只跳过页面基线，稳定 `pmo-doc-check` 及其它 PMO 门禁继续执行。

生成项目的后端 Mango jar 版本由 `backend/pom.xml` 中的 `<mango.version>` 统一锁定。默认值来自当前 CLI 随包发布的 `release-versions.json.maven.mangoBackend`，业务项目选择版本时优先固定 `@mango/cli` 版本；需要验证其它后端平台版本时，再通过 `mango init --mango-version <version>` 或项目内 `mango.config.json` 的 `mangoBackendVersion` 明确覆盖。

当前源码生成的 `backend/pom.xml` 还会显式管理 `flyway-core` 与 `flyway-mysql` 11.20.3，避免回落到 Spring Boot 3.5.14 BOM 中只测试到 MySQL 8.1 的 Flyway 11.7.2。两个 Flyway artifact 必须保持完全相同的版本；该基线覆盖 MySQL 8.4。

当前源码生成的 `backend/app/src/main/resources/application.yml` 默认把 `spring.servlet.multipart.max-file-size` 和 `spring.servlet.multipart.max-request-size` 设为 `10GB`，与文件中心默认单文件上限一致；超过 20MiB 的上传仍走文件中心分片链路。业务项目按实际部署磁盘和网关/反向代理容量覆盖这两个值。

### 6.3 docs bundle

`mango docs` 解决业务仓不下载 Mango 源码时的文档可达性问题。版本解析顺序为：命令参数 `--version`、`mango.config.json.mangoBackendVersion`、`backend/pom.xml` 或 `pom.xml` 中的 `<mango.version>`、CLI 随包 `release-versions.json.maven.mangoBackend`。

文档包 Maven 坐标固定为 `io.mango:mango-docs-bundle:<version>:jar`，推荐包内目录为 `META-INF/mango-docs`。CLI 会把 jar 解包到 `.mango/docs/<version>`，并写入 `.mango/docs/current.json` 记录版本、坐标、来源 URL、SHA-256 和本地路径。

| 命令                | 作用                                          | 关键参数                                                      | 修改范围                                            |
| ------------------- | --------------------------------------------- | ------------------------------------------------------------- | --------------------------------------------------- |
| `mango docs pull`   | 下载并解包同版本文档包                        | `--project-dir`、`--version`、`--maven-repository`、`--force` | `.mango/docs/<version>`、`.mango/docs/current.json` |
| `mango docs status` | 查看项目 Mango 版本、文档包坐标和本地安装状态 | `--project-dir`                                               | 不改文件                                            |
| `mango docs path`   | 输出当前项目版本的本地文档目录                | `--project-dir`                                               | 不改文件                                            |

### 6.4 本地开发工作区

CLI 从当前目录向上查找 `mango.dev.json`。本地工作区分配事实来自 `.mango/workspace.json`，本地私有运行配置来自 `.mango/dev-workspace.env`，局部覆盖来自 `.mango/dev-workspace.local.json`。本机全局注册表为 `~/.mango/workspaces.json`。

`mango workspace init` 还会在路径不存在时创建 .mango/m2/repository，并把它链接到用户公共仓库 ~/.m2/repository。第三方依赖和 Maven 插件因此不会在各 worktree 重复下载；若该路径已经是真实目录或指向其它位置的链接，CLI 只提示并保留现状，继续支持完整 repository 隔离。

开发 Spring Boot app 使用当前 Maven reactor 直接启动：CLI 从 reactor 根 POM 读取基础 `<revision>` 和 app artifactId，并执行 `-pl :<app-artifactId> -am -DskipTests clean compile org.springframework.boot:spring-boot-maven-plugin:<version>:run`，同时注入 workspace 限定的 `-Drevision`。每次后端启动或重启先清理当前 Reactor 的构建输出，避免已删除的 class、Mapper XML 或其它资源残留在 `target/classes`；开发启动不执行 `install`、`package` 或 fat JAR 安装，`.m2` 仅缓存第三方依赖、插件和正式发布的外部制品。新生成项目的根版本、子模块 parent 和内部模块依赖统一使用 `${revision}`。旧项目 POM 尚未采用 CI-friendly `${revision}` 或 Boot skip 契约时，`mango dev plan/start` 会明确失败并提示升级，不会回退到可能覆盖其它 worktree 的固定 GAV。发布命令不经过该开发注入链。

新项目模板会生成固定的 `backend`、`frontend` 开发清单。历史业务项目执行 `mango pmo sync --sync-shell` 或缺少清单时执行 `mango workspace init`，CLI 会先扫描项目结构再生成 `mango.dev.json`：

点名的 app 如果已经由当前工作区启动（pid 文件指向活进程），CLI 跳过启动但会补一句该 app 的健康检查地址与重启命令，例如 `backend is already running: pid=4321, health check is http://127.0.0.1:20001/actuator/health. If it is not responding, run mango dev restart backend`；通过 `dependsOn` 被带进来的 app 保持原有单行提示，不追加这类建议。

- 后端扫描 `pom.xml`，只把包含 Spring Boot app 特征的 POM 生成为 `spring-boot-maven` app；`<packaging>pom</packaging>` 且带 `<modules>` 的 aggregator POM 会被跳过并在计划中提示。
- 前端扫描 `package.json`，带 `scripts.dev` 且依赖 Vite 或存在 `vite.config.*` 的目录会生成为 `vite` app；包管理器按项目根的 `pnpm-lock.yaml`、`yarn.lock` 自动选择，默认 `npm`。
- 检测到多个后端或前端 app 时，`groups.backend`、`groups.frontend` 会包含全部 app，`groups.default` 只取第一个后端和第一个前端，并在计划中提示人工确认。
- 已存在业务自有 `mango.dev.json` 时不会覆盖；需要本机临时改路径时使用 `.mango/dev-workspace.local.json`。

新模板和自动生成的 Spring Boot 清单通过 `processMode` 声明 `runtime`。`mango dev start` 发现后端源码使用 `MangoApplication.run`（或 app 显式配置 `mangoLifecycle: true`）时，会在 worktree 独立的 `mango_dev_*` 数据库上编排本地生命周期：空库先执行 generation 1 的 `bootstrap apply --mango.bootstrap.strategy=cold`；已有稳定 generation 先执行 `bootstrap verify`，fingerprint 未变化时直接复用，发生 `BOOTSTRAP_FINGERPRINT_MISMATCH` 时使用下一 generation 执行 `bootstrap apply --mango.bootstrap.strategy=rolling`，再执行 `bootstrap finalize --mango.bootstrap.strategy=rolling`，最后以相同 environment、release、revision 和 generation 启动 `runtime`。finalize 会检查旧 Runtime lease，旧实例未排空时启动失败而不切换候选 generation。直接在 IDEA 运行 `MangoApplication.run(App.class)` 的无参数 `main()` 复用同一托管生命周期、数据库边界和 identity 合同，不需要手工填写 lifecycle、release、generation 或 fingerprint 参数；已有 stable generation 且 fingerprint 变化时同样执行 rolling apply + finalize。多后端项目按 `workspaceId + appName` 隔离 lifecycle key，避免共享数据库时串用回执。自动 bootstrap 前还会校验已解析的 MySQL datasource 必须明确指向当前 `mango_dev_*` 数据库，缺失或不一致时直接拒绝，避免误操作其它数据库。

旧 workspace 可能在 `MANGO_BACKEND_ADDITIONAL_ARGS` 的同一参数字符串开头重复写入与 `processMode` 一致的 `runtime`。CLI 会兼容移除这一个旧前缀并保留后续实际参数；独立的 `runtime`、冲突的 `bootstrap`、参数中其它位置或多次出现的模式仍会失败。新配置只通过 `processMode` 声明模式，不应在 `app.args` 或额外参数中重复填写。

存量业务自有 `mango.dev.json` 不需要被 CLI 覆盖，源码识别仍会生效。仍使用 `SpringApplication.run` 的兼容项目不会自动执行 bootstrap，只按原清单启动；迁移到正式生命周期时应先确保聚合 starter 包含 bootstrap starter，再把应用入口改为 `MangoApplication.run`。这套自动编排只属于本地 `mango dev`，生产部署仍必须显式执行发布批准的 bootstrap/runtime 流程。

`mango dev start <app|group>` 会按 `dependsOn` 展开启动集合，但端口冲突时区分「被点名的目标」和「被依赖带进来的 app」：目标 app 的端口被占用仍然直接失败，避免你以为在跑的是另一个进程；由 `dependsOn` 带入的依赖 app 若端口已有服务、且本 workspace 没有指向活进程的 pid 文件（裸 `java`/`mvn` 启动，或上次 `dev start` 中断留下僵死 pid 文件），CLI 打印一行 `skipped, port <port> is already served (pid=… command=…) … treated as already running` 后继续启动其余 app。因此「后端已经在跑、只想重启前端」可以直接 `mango dev start frontend`。pid 文件仍优先：文件存在且进程存活时输出 `<app> is already running: pid=<pid>` 并跳过；若该 app 是本次点名的目标，还会补上 CLI 本来要等待的健康检查地址与重启命令（`… health check is <url>. If it is not responding, run mango dev restart <app>`，app 未配置 `health` 时只有后半句）。pid 文件存在但描述的进程已经不在（正常退出、僵死未被回收，或 pid 被其它进程复用）时，CLI **自动删除该文件并打印`pid file is stale (<原因>), cleaned up and starting again`**，随后正常启动；删除只发生在这种「文件已不描述当前进程」的情形，正常运行的 pid 文件不会被清掉。`mango dev restart`与`mango dev start`接受同样的`<app|group>` 参数，组名与 app 名都可直接用。`mango dev stop` 语义不变，只按 pid 文件和进程组停止当前 workspace 启动的进程，不会接管外部进程；需要停掉裸进程请手工执行。

| 配置入口                          | 字段 / Key                       | 默认值                                        | 含义                        | 影响行为                                                                                  | 源码入口                                               |
| --------------------------------- | -------------------------------- | --------------------------------------------- | --------------------------- | ----------------------------------------------------------------------------------------- | ------------------------------------------------------ |
| `mango.dev.json`                  | `version`                        | `1`                                           | manifest 版本               | 非 1 时 `validate` 失败                                                                   | `validateDevWorkspace`                                 |
| `mango.dev.json`                  | `groups`                         | `default`、`backend`、`frontend`              | 启动分组                    | `plan`、`start`、`stop` 展开目标                                                          | `resolveDevWorkspaceTargets`                           |
| `mango.dev.json`                  | `apps.<name>.type`               | `spring-boot-maven`、`vite`                   | 应用类型                    | 决定命令解析方式                                                                          | `validateDevWorkspace`、`resolveDevApp`                |
| `mango.dev.json`                  | `apps.<name>.cwd`                | 模板内路径                                    | 应用工作目录                | 不存在时校验失败                                                                          | `validateDevWorkspace`                                 |
| `mango.dev.json`                  | `apps.<name>.dependsOn`          | 前端依赖后端                                  | 启动顺序                    | 先启动依赖应用                                                                            | `resolveDevWorkspaceTargets`                           |
| `mango.dev.json`                  | `apps.<name>.health`             | `/actuator/health`                            | 健康检查路径                | `start` 等待后端 ready                                                                    | `waitForDevApp`                                        |
| `mango.dev.json`                  | `apps.<name>.mangoLifecycle`     | 按源码入口自动识别                            | 显式启用 Mango 生命周期     | `true` 时本地启动先准备 bootstrap 回执，再启动 runtime                                    | `resolveDevCommand`、`prepareManagedMangoLifecycle`    |
| `mango.dev.json`                  | `apps.<name>.waitPollIntervalMs` | `500`                                         | 健康检查轮询间隔            | 最小 100ms；只改变 ready 被 CLI 观察到的粒度，不改变 120 秒总超时                         | `waitForDevApp`                                        |
| `mango.dev.json`                  | `apps.<name>.portEnv`            | `MANGO_BACKEND_PORT` 或 `MANGO_FRONTEND_PORT` | 端口环境变量名              | 覆盖默认端口                                                                              | `resolveDevApp`                                        |
| `.mango/workspace.json`           | `workspaceId`                    | `mango_<slot>`                                | 当前 worktree 标识          | 进程归属和诊断                                                                            | `ensureWorkspaceConfig`                                |
| `.mango/workspace.json`           | `mavenRevisionQualifier`         | `mango-<slot>`                                | 本项目 Maven 版本限定符     | 为各 worktree 形成不同 SNAPSHOT GAV                                                       | `ensureWorkspaceConfig`                                |
| `.mango/workspace.json`           | `slot`                           | `1..200` 稳定工作区号 `NNN`                   | 本机工作区分配号            | 推导端口和数据库名                                                                        | `buildWorkspaceConfig`                                 |
| `.mango/workspace.json`           | `backendPort`                    | `18NNN`                                       | 后端端口                    | 写入 `MANGO_BACKEND_PORT`                                                                 | `workspacePorts`                                       |
| `.mango/workspace.json`           | `frontendPort`                   | `30NNN`                                       | 前端主端口                  | 写入 `MANGO_FRONTEND_PORT`                                                                | `workspacePorts`                                       |
| `.mango/workspace.json`           | `frontendApps`                   | `31NNN`、`32NNN`、`33NNN`...                  | 前端子应用端口              | 写入 `MANGO_ADMIN_*_PORT`                                                                 | `buildFrontendAppPorts`                                |
| `.mango/workspace.json`           | `dbName`                         | `mango_dev_<projectSlug>_<NNN>`               | 本地数据库名                | 写入 `MANGO_DB_NAME`                                                                      | `buildWorkspaceConfig`                                 |
| .mango/m2/repository              | 目录链接                         | ~/.m2/repository                              | worktree Maven 本地仓库入口 | 默认复用用户公共 Maven 缓存；已有路径不覆盖                                               | `ensureWorkspaceMavenRepository`                       |
| `.mango/dev-workspace.env`        | `MANGO_CRYPTO_SM4_SECRET_KEY`    | 随机 16 字节 hex                              | Mango 加密密钥              | 注入后端环境变量；缺失时自动补写                                                          | `defaultDevWorkspaceEnv`、`ensureDevWorkspaceEnv`      |
| `.mango/dev-workspace.env`        | `MANGO_WORKSPACE_ID`             | 来自 `.mango/workspace.json`                  | 当前本地 worktree 标识      | 用于区分同机多业务工作区                                                                  | `ensureDevWorkspaceEnv`                                |
| `.mango/dev-workspace.env`        | `MANGO_MAVEN_REVISION_QUALIFIER` | 来自 `.mango/workspace.json`                  | Maven 版本限定符            | 与 workspace ownership 同步；CLI 据此派生每个 reactor 的最终 revision                     | `ensureDevWorkspaceEnv`、`applyWorkspaceMavenRevision` |
| `.mango/dev-workspace.env`        | `MANGO_BACKEND_PORT`             | 来自 `.mango/workspace.json`                  | 后端端口                    | 后端 `server.port` 和前端代理目标；同机 registry 分配避免冲突                             | `ensureDevWorkspaceEnv`                                |
| `.mango/dev-workspace.env`        | `MANGO_FRONTEND_PORT`            | 来自 `.mango/workspace.json`                  | 前端端口                    | Vite dev server 端口；同机 registry 分配避免冲突                                          | `ensureDevWorkspaceEnv`                                |
| `.mango/dev-workspace.env`        | `MANGO_FRONTEND_MODE`            | `source`                                      | 前端运行模式                | `source` 运行源码；`package` 要求已构建包产物                                             | `prepareFrontendWorkspace`                             |
| `.mango/dev-workspace.env`        | `MANGO_FRONTEND_HOST`            | `127.0.0.1`                                   | 前端监听 host               | Vite host；默认只监听回环，`0.0.0.0` 才允许其它机器或容器访问，见 6.4.1                   | `defaultDevWorkspaceEnv`                               |
| `.mango/dev-workspace.env`        | `MANGO_FRONTEND_OPEN`            | `false`                                       | 是否自动打开浏览器          | 写入 `VITE_OPEN`                                                                          | `defaultDevWorkspaceEnv`                               |
| `.mango/dev-workspace.env`        | `MANGO_FRONTEND_AUTO_INSTALL`    | `true`                                        | 预留前端自动安装开关        | 供生成脚本和后续扩展读取                                                                  | `defaultDevWorkspaceEnv`                               |
| `.mango/dev-workspace.env`        | （已移除）                       |                                               | 后端自动 install 开关       | Spring Boot 开发始终从当前 Maven reactor 编译运行，不再安装 app 制品                      | `dev-maven-reactor.mjs`                                |
| `.mango/dev-workspace.env`        | `MANGO_DB_NAME`                  | 来自 `.mango/workspace.json`                  | 数据库名                    | 拼接 Spring datasource URL；同机 registry 分配避免跨 worktree 共用库                      | `ensureDevWorkspaceEnv`                                |
| `.mango/dev-workspace.env`        | `MANGO_DB_HOST`                  | `127.0.0.1`                                   | 数据库 host                 | 拼接 Spring datasource URL                                                                | `defaultDevWorkspaceEnv`                               |
| `.mango/dev-workspace.env`        | `MANGO_DB_PORT`                  | `3306`                                        | 数据库端口                  | 拼接 Spring datasource URL                                                                | `defaultDevWorkspaceEnv`                               |
| `.mango/dev-workspace.env`        | `MANGO_DB_USERNAME`              | `root`                                        | 数据库用户名                | 注入 Spring datasource                                                                    | `defaultDevWorkspaceEnv`                               |
| `.mango/dev-workspace.env`        | `MANGO_DB_PASSWORD`              | 空字符串                                      | 数据库密码                  | 注入 Spring datasource                                                                    | `defaultDevWorkspaceEnv`                               |
| `.mango/dev-workspace.env`        | `MANGO_DB_AUTO_CREATE`           | `true`                                        | 数据库自动创建开关          | `mango dev start` 启动 Spring Boot app 前调用本机 `mysql` 创建 `mango_dev_*` 工作区数据库 | `defaultDevWorkspaceEnv`、`ensureWorkspaceDatabase`    |
| `.mango/dev-workspace.env`        | `KK_OFFICE_PLUGIN_ENABLED`       | `false`                                       | kk 引擎 Office 插件开关     | 注入 `office.plugin.enabled`；fileproc 转换不受此项控制，改用 `MANGO_FILEPROC_CONVERT_*`  | `defaultDevWorkspaceEnv`                               |
| `.mango/dev-workspace.env`        | `MANGO_BACKEND_ADDITIONAL_ARGS`  | 空字符串                                      | 后端额外启动参数            | 追加到 Spring Boot args                                                                   | `defaultDevWorkspaceEnv`                               |
| `.mango/dev-workspace.local.json` | `groups`、`apps`                 | 空                                            | 本机覆盖 manifest           | 与 `mango.dev.json` 深合并                                                                | `mergeDevWorkspaceManifest`                            |

> 升级提示：早期工作区把 kk 引擎的 Office 插件开关写成 `MANGO_OFFICE_PLUGIN_ENABLED`。该键已改名，CLI 在 `mango dev start` / `mango workspace init` 时**自动迁移**：把值写到 `KK_OFFICE_PLUGIN_ENABLED` 并删除旧行（两个键同时存在时以新键为准），同时在 stdout 打印 `Migrated local env keys: ...`。无需手工改名；若环境文件不可写，CLI 会在 stderr 提示旧键不再生效、请手动改名为 `KK_OFFICE_PLUGIN_ENABLED`（值的语义不变：`true`/`false`）。

示例：项目目录名为 `business-system` 且分配到 `slot=7` 时，后端端口为 `18007`，前端主端口为 `30007`，子前端按 `31007`、`32007`、`33007` 递增，数据库名为 `mango_dev_business_system_007`。

本地运行文件：

| 路径                                      | 内容                                     | 生成时机          | 排查用途                          |
| ----------------------------------------- | ---------------------------------------- | ----------------- | --------------------------------- |
| `.mango` 下的 `run`、`pids`、`<app>.json` | pid、pgid、启动命令、端口、URL、日志路径 | `mango dev start` | `status`、`stop` 判断进程         |
| `.mango` 下的 `run`、`logs`、`<app>.log`  | 安装和启动输出                           | `mango dev start` | `mango dev logs <app>` 和失败诊断 |
| `.mango/run/state.json`                   | 预留状态文件路径                         | context 初始化    | 后续状态扩展                      |

`mango dev start` 执行前置安装命令时会把 stdout/stderr 直接追加到对应 app 日志，不在 CLI 进程内缓存完整输出。生命周期失败识别和 `mango dev logs <app>` 只读取日志末尾最多 1 MiB，不会把数 GB 历史日志整体载入内存；大型 Maven Reactor 日志不会因此拖垮启动检查。完整历史日志仍保留在对应 app 日志文件中。

`mango dev status`、`mango dev stop` 和 `mango dev restart` 先通过内核 PID 探测判断进程是否存在，再把 `ps` 作为可选的僵尸进程补充检查。因此业务开发镜像或精简容器没有安装 `ps` 时，本地进程状态、停止和重启仍可使用；安装了 `ps` 的环境继续保留僵尸进程识别。

`mango workspace status` 会直接显示 `.mango/workspace.json` 分配的数据库名、数据库是否存在、workspace init 到 `.mango/dev-workspace.env` 的配置来源，以及 workspace 与 env 中数据库名是否一致。MySQL 客户端缺失或连接不可用时，数据库存在性显示为 `UNKNOWN`，不把本机工具或连接问题误报成数据库不存在。

`mango dev status` 在上述 workspace 数据库摘要之外，还会从运行中后端的已解析启动记录读取 datasource database，并输出 `dbMatch=PASS|FAIL|UNKNOWN`。运行中后端明确连接到其它数据库时命令失败；输出不会展示数据库密码或完整 datasource 参数。

Unix 停服按整个进程组等待，而不是只观察 Maven leader。默认先发送 `SIGTERM` 并等待 60 秒，可在 `mango.dev.json` 的 app 上用 `stopTimeoutMs` 调整；超时后发送 `SIGKILL`，再按 `stopKillWaitMs`（默认 5 秒）确认进程组消失。仍有进程存活时命令失败并保留 pid 文件，不会误报 stopped；Windows 保持按单进程控制。

#### 6.4.1 监听地址：前端默认只监听回环

`mango workspace init` 生成的 `.mango/dev-workspace.env` 把 `MANGO_FRONTEND_HOST` 固定为 `127.0.0.1`（写入 Vite `VITE_HOST` 和 `--host`），而后端 Spring Boot 不指定 `server.address` 时绑定全部网卡。两者不一致会表现为「后端能从容器或同事机器访问，前端 `30NNN` 打不开」：这不意味着前端没启动。

`mango dev start` 每个 app 启动后打印一行实际监听地址：

```text
frontend: started pid=12345 log=.mango/logs/frontend.log
frontend: listening http://127.0.0.1:30012 (loopback only; set MANGO_FRONTEND_HOST=0.0.0.0 in .mango/dev-workspace.env and restart this app to expose it to other machines)
```

要先在容器外、同事机器或 IDE 远端访问 dev server，把该行变量改成 `0.0.0.0` 后重启前端；已改成 `0.0.0.0` 时打印 `listening http://0.0.0.0:30012 (all interfaces; reach it as http://<this-machine-ip>:30012)`，绑定到具体局域网地址时打印该地址。`MANGO_FRONTEND_HOST` 对**所有**前端 app 生效，不是只管主前端：`workspace init` 生成的工作区里主前端与 8 个附属前端（`30012`–`38003` 段）共用这一个变量，改一次等于改全部；改完需要重启受影响的 app 才生效。同时 `MANGO_FRONTEND_OPEN=false`（默认值）表示不自动打开浏览器，容器内启动时不需要改成 `true` 也能正常访问。

默认值不改成 `0.0.0.0`：Vite 的 `/@fs/` 能读工程目录，默认监听回环能避免共享开发机、CI 机把源码目录暴露给整个网段。

### 6.5 可审计发布状态机

`mango release` 仅在 Mango 主仓中使用 Changesets 表达 Mango 平台组件的直接发布意图，再由 Catalog、Git 影响检查、固定运行时依赖图和 CLI 版本矩阵补齐完整批次。普通 Mango PR 携带 Changeset 不会自动进入发布状态机；业务项目 PR 和业务应用发布不使用该命令。状态固定为 `VALIDATED`、`PREPARED`、`READY`、`PUBLISHING`、`PARTIAL`、`AMBIGUOUS`、`REPAIR`、`COMPLETED`。

```bash
mango release plan --tag v2026.08.15-example-release
mango release prepare --consume-registry https://nexus.example/repository/npm-group/
pnpm -C mango-ui release:local-check -- --base=origin/main --head=HEAD
mango release registry doctor \
  --publish-registry https://nexus.example/repository/npm-hosted/ \
  --consume-registry https://nexus.example/repository/npm-group/ \
  --maven-publish-registry https://nexus.example/repository/maven-releases/ \
  --maven-consume-registry https://nexus.example/repository/maven-public/ \
  --maven-publish-server-id mango-releases \
  --maven-consume-server-id mango-public
mango release status \
  --publish-registry https://nexus.example/repository/npm-hosted/ \
  --consume-registry https://nexus.example/repository/npm-group/ \
  --maven-publish-registry https://nexus.example/repository/maven-releases/ \
  --maven-consume-registry https://nexus.example/repository/maven-public/
mango release publish \
  --publish-registry https://nexus.example/repository/npm-hosted/ \
  --consume-registry https://nexus.example/repository/npm-group/ \
  --authorize
mango release repair \
  --publish-registry https://nexus.example/repository/npm-hosted/ \
  --consume-registry https://nexus.example/repository/npm-group/ \
  --authorize
```

`plan` 汇总上次成功发布以来的全部未发布 Changesets，生成版本、依赖顺序、CLI 矩阵和 Release Notes 摘要，并把用于影响计算的源码 commit、Git tree 与完整文件清单写入计划摘要；Release PR 不允许人工维护包列表。最终 Release-only HEAD 校验会从成功发布 baseline 到该源码快照重算影响，只允许源码快照之后追加机器版本投影，并继续核对最终包版本、依赖、CLI 矩阵、Release Notes 与 lockfile；源码快照漂移、文件清单不一致或混入新的普通源码都会停止。本地 `release:local-check` 使用与 Runner 相同的 Release-only 分类：机器投影执行 `release:pr-check`，不会把版本闭包重复当作普通源码 Changeset；混入源码时仍执行普通 Changeset 和计划检查。发布人仍必须按 `.changeset/release-notes-template.md` 补齐完整 PR 到分类/制品/业务适配映射、业务影响、升级估价、升级步骤、验证和回退；`prepare` 会拒绝空章节、占位符和缺失估价字段。首次接入 Changesets 时，只允许使用仓库登记的一次性 `legacy-reconciliation.json` 对账，首次发布收尾后删除该入口。

npm-only 批次生成 completed baseline 时会完整继承上一成功批次的 Maven 坐标、文件大小和 SHA-256，下一次 `plan` 继续把这些 Maven 事实纳入完整 tuple。`release-plan.json` 或 `release-baseline.json` 的任何 PR 改动都会触发独立 plan gate，避免收尾 PR 因其它代码门禁未命中而跳过校验。

`mango release plan/prepare/publish/status/repair` 和 `registry doctor` 启动后首先读取 `mango-ui/package.json` 的 Node engine。当前运行时不满足该范围时，命令会在读取 release plan、获取本地锁、创建子进程或访问 npm/Maven registry 前失败，并显示期望范围和当前 Node 版本。

Git 影响命中 `mango/**` 生产源码时，`plan` 还要求显式 `--maven-version <version>`，固定选择 all-non-app reactor 和同版本 `mango-docs-bundle`，并自动把 CLI 纳入版本矩阵；没有 Maven 源码影响时传入 Maven 版本会失败，当前 npm-only 批次不会误发 Maven。

`prepare` 要求 clean worktree，执行一次构建并封存精确 tarball 和源码 archive，记录 Git commit/tree、计划摘要和 SHA-256；随后用“封存 tarball + 消费仓未变坐标”运行一次混合消费者并进入 `READY`。Release PR 最终 HEAD 变化时，同一计划下从未远端写入的旧 `READY` 目录会以 `superseded` 后缀保留审计证据，再重建 canonical 候选；已发生远端写入的批次绝不自动换代。Release PR 合并后，`publish` 只接受与 `origin/main` 相同的 prepared tree，按拓扑发布这些文件，不再构建。

Maven 批次的 `prepare` 调用同一个 batch 入口，把 non-app reactor 只 deploy 一次到 `.runtime` 内的 file repository，并封存每个 POM/JAR 的 SHA-256。`publish/repair` 通过 `--maven-publish-registry`、`--maven-consume-registry` 和 Maven settings server ID 发布这些文件；坐标部分存在、内容不同或仓库状态未知都会停止。

`registry doctor` 不使用 Maven 仓库根目录是否允许浏览作为可达性结论。它优先读取当前 release plan 的 Maven `sourceVersion`，没有进行中的计划时回退到 CLI 版本矩阵，并在 publish/consume 两个角色读取同一个已发布 `io.mango:mango-bom:<sourceVersion>` POM。这样 Nexus hosted 根目录返回 404 时不会误报仓库不可用，同时精确历史坐标缺失、版本无法解析或任一角色读取失败仍会停止发布。

发布后只运行一次纯消费仓消费者。通过后才创建 Tag 和 GitHub Release。publish 仓已有同 SHA-256 制品而 consume 仓暂不可见时进入 `PARTIAL`，`repair` 只读等待并跳过 journal 已归属的坐标；请求可能已发出但远端仍 absent 时进入 `AMBIGUOUS`，不自动重发。任一 registry 状态未知、内容 hash 不同、远端坐标无 journal 归属或 prepared tree 漂移都会停止。`publish` 和 `repair` 的授权只能来自当前回合 `--authorize` 或 `MANGO_RELEASE_AUTHORIZED=1`，不能写入仓库或用户配置。

## 7. API 与扩展

### 7.1 命令面

| 命令                             | 作用                                                                                                                          | 关键参数                                                                                     | 主要修改范围                                                                                           |
| -------------------------------- | ----------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------ |
| `mango init <project>`           | 生成业务项目                                                                                                                  | `--preset`、`--modules`、`--topology`、`--package`                                           | 新项目目录                                                                                             |
| `mango add <module...>`          | custom 项目追加 Mango 可选能力                                                                                                | `--project-dir`                                                                              | `frontend/package.json`、`frontend/src/main.ts`、runtime config、后端 POM、`mango.config.json`         |
| `mango module add <module>`      | 生成业务模块骨架                                                                                                              | `--aggregate`、`--aggregate-name`、`--module-name`、`--project-dir`、`--force`               | `backend/modules`、`frontend/packages`、POM、前端入口、Flyway 模块配置、`mango.config.json`            |
| `mango app add <app>`            | 生成独立业务应用（微服务拆分），登记到后端 reactor、`mango.dev.json` 与模块 `module-service`                                         | `--module`、`--port`、`--db`、`--project-dir`、`--force`                                     | `backend/apps`、`backend/pom.xml`、`mango.dev.json`、模块 `module.properties`                          |
| `mango module doctor mango-link` | 聚合安装、Flyway、Resource、Authorization 和真实浏览器页面证据                                                                | `--app`、`--backend-url`、`--frontend-url`、`--project-dir`、`--json`、`--strict`            | 不改项目文件；启动临时 loopback callback 和隔离浏览器上下文                                            |
| `mango docs pull`                | 拉取当前 Mango 版本文档包                                                                                                     | `--project-dir`、`--version`、`--maven-repository`、`--force`                                | `.mango/docs/<version>`、`.mango/docs/current.json`                                                    |
| `mango docs status`              | 查看当前 Mango 版本文档包状态                                                                                                 | `--project-dir`                                                                              | 不改文件                                                                                               |
| `mango docs path`                | 输出本地文档包目录                                                                                                            | `--project-dir`                                                                              | 不改文件                                                                                               |
| `mango pmo sync`                 | 按 `pmo-lock.json` 修复 PMO baseline、项目 Skill 和治理 workflow                                                              | `--project-dir`、`--dry-run`、`--write-agents`、`--sync-shell`、`--adopt-governance`         | `business-pmo`、`.agents/skills`、GitHub/Gitea workflow、部分 `business-docs`、`AGENTS.md`、兼容脚本   |
| `mango pmo status`               | 查看当前可用包或项目锁对应的 PMO 状态                                                                                         | `--project-dir`、`--locked`                                                                  | 不改文件                                                                                               |
| `mango pmo check`                | 校验当前可用包或项目锁对应的 PMO baseline、manifest 和项目 Skill                                                              | `--project-dir`、`--locked`                                                                  | 不改文件                                                                                               |
| `mango pmo upgrade`              | 原子升级到 CLI 精确依赖的 `@mango/pmo` bundle，并锁定升级前已有的受支持历史生命周期文档版本                                   | `--project-dir`、`--to`、`--dry-run`、`--write-agents`、`--sync-shell`、`--adopt-governance` | PMO bundle、项目 Skill、GitHub/Gitea workflow、历史文档版本基线、兼容资产和 `.mango` 备份目录          |
| `mango pmo rollback`             | 原子恢复已校验的本地 PMO 备份                                                                                                 | `--project-dir`、`--to`、`--dry-run`                                                         | PMO bundle、项目 Skill、PR 模板、GitHub/Gitea workflow 和 `.mango` 备份目录；不覆盖项目预算            |
| `mango release plan`             | 汇总 Changesets、Git 影响、依赖闭包和 CLI 矩阵，生成 Release PR 计划                                                          | `--tag`、`--title`                                                                           | 版本/依赖投影、release plan、release notes                                                             |
| `mango release prepare`          | 一次构建并封存精确制品，运行混合候选消费者                                                                                    | `--consume-registry`、`--runtime-dir`                                                        | `.runtime/mango-release/<planDigest>`                                                                  |
| `mango release publish`          | 发布封存制品，双仓回查，运行纯消费仓消费者，通过后创建 Tag/Release                                                            | `--publish-registry`、`--consume-registry`、`--authorize`                                    | registry、Tag、GitHub Release、batch manifest                                                          |
| `mango release status`           | 校验 sealed candidate 并只读回读双仓，展示 journal 与远端精确差异                                                             | `--plan`、`--runtime-dir`、npm/Maven publish/consume registry                                | 不改文件                                                                                               |
| `mango release repair`           | 只用原 candidate 恢复 `PARTIAL/AMBIGUOUS`；不重建，可能已发请求但远端 absent 时停止                                           | publish/consume registry、`--authorize`                                                      | batch manifest、确定未执行的精确发布动作                                                               |
| `mango release registry doctor`  | 校验 npm/Maven publish/consume registry 地址、npm 发布身份、Maven settings server ID，并从双角色读取同一已发布 Maven 基线 POM | npm/Maven 双角色 registry、Maven publish/consume server ID、`--json`                         | 不改文件                                                                                               |
| `pnpm release:local-check`       | 在最终候选提交本地一次执行 Release PR 所需 PMO、CLI、前端、计划、投影、文档和 workspace 重型门禁                              | `--base`、`--head`                                                                           | `.runtime/mango-release/local-checks.json`；不 Push、不创建 PR                                         |
| `mango workspace init`           | 初始化本地开发工作区                                                                                                          | 无                                                                                           | `.mango/workspace.json`、`.mango/dev-workspace.env`、.mango/m2/repository，缺失时创建 `mango.dev.json` |
| `mango workspace status`         | 打印 workspace、数据库、初始化来源、应用和端口                                                                                | 无                                                                                           | 不改文件                                                                                               |
| `mango workspace list`           | 查看本机 workspace registry                                                                                                   | 无                                                                                           | 不改文件                                                                                               |
| `mango workspace release`        | 释放 workspace registry 并默认删除该 workspace 本地开发库                                                                     | `--workspace <path>`、`--keep-db`                                                            | `~/.mango/workspaces.json`、本机 MySQL                                                                 |
| `mango workspace doctor`         | 校验 workspace manifest                                                                                                       | 无                                                                                           | 不改文件                                                                                               |
| `mango dev doctor`               | 校验工具链、POM、端口                                                                                                         | 无                                                                                           | 不改文件                                                                                               |
| `mango dev start`                | 启动本地开发应用                                                                                                              | group 或 app                                                                                 | `.mango/run`                                                                                           |
| `mango dev start backend`        | 启动后端分组                                                                                                                  | 无                                                                                           | `.mango/run`                                                                                           |
| `mango dev start frontend`       | 启动前端分组                                                                                                                  | 无                                                                                           | `.mango/run`                                                                                           |
| `mango dev restart`              | 按 stop + start 重启本地开发应用                                                                                              | group 或 app                                                                                 | `.mango/run`                                                                                           |
| `mango dev status`               | 查看进程、数据库和运行中后端 datasource 一致性                                                                                | 无                                                                                           | 不改文件                                                                                               |
| `mango dev logs <app>`           | 查看最近 200 行日志                                                                                                           | app name                                                                                     | 不改文件                                                                                               |
| `mango dev stop`                 | 停止本地开发应用                                                                                                              | group 或 app                                                                                 | 成功确认目标进程组退出后删除 pid file；失败时保留                                                      |
| `mango frontend prepare`         | 准备前端 source 模式必要文件                                                                                                  | 无                                                                                           | `packages/admin/generated-package-styles.css`、`packages/admin/style-full.css`                         |

`mango validate`、`mango dev plan`、`mango dev backend` 和 `mango dev frontend` 仍作为历史兼容入口保留，新文档和交付命令应使用上表公开入口。
| `mango frontend doctor` | 检查前端 source 模式准备状态 | 无 | 不改文件 |
| `mango changelog` | 打印 CLI changelog | 无 | 不改文件 |

### 7.2 模块运行态诊断

首版只支持 `mango-link`、单 JVM、默认同端口 `/actuator/mangoModules`、loopback Admin Shell。按以下顺序准备，任何一步缺失都应保留为 UNKNOWN，不应绕过检查：

1. 后端设置 `mango.module.diagnostics.endpoint.enabled=true`，并把 `mangoModules` 加入 `management.endpoints.web.exposure.include` 后重启。
2. 通过正常角色/权限治理给临时诊断主体分配 `diagnostic:read`，不要使用 permit path、IP 白名单或 internal-call 绕过。
3. 前端设置 `VITE_MANGO_MODULE_DIAGNOSTICS_ENABLED=true`，重新构建或重启 Admin Shell。
4. 在 `--project-dir` 指向的前端项目显式安装 Playwright，例如 `pnpm add --save-dev @playwright/test`。
5. 在同一项目显式安装 Chromium，例如 `pnpm exec playwright install chromium`。
6. 获取具有 `diagnostic:read` 的短期 token，只通过当前 CLI 进程的 `MANGO_DIAGNOSTIC_TOKEN` 注入。
7. 使用后端和前端的 loopback IP literal origin 执行命令：

```bash
export MANGO_DIAGNOSTIC_TOKEN='<具有 diagnostic:read 的短期 access token>'
mango module doctor mango-link \
  --app internal-admin \
  --backend-url http://127.0.0.1:18081 \
  --frontend-url http://127.0.0.1:30001 \
  --project-dir ./frontend \
  --json
```

URL 只接受 `http://127.0.0.1` 或 `http://[::1]` base origin；拒绝 `localhost`、远程主机、userinfo、path、query、fragment 和 redirect。token 只从 `MANGO_DIAGNOSTIC_TOKEN` 读取并仅发给后端，既不进入浏览器，也不会出现在 challenge 或 callback 中。Chromium 子进程只继承运行所需的白名单环境变量，不继承任意业务、云平台或诊断秘密。

CLI 绝不自动安装 Playwright、下载 Chromium或修改项目。缺少依赖时会在 `frontend.pageRuntime.evidence.hint` 和文本输出中给出显式安装提示，由操作者审核并执行。

退出码：`0` 表示 required evidence 全部通过；`1` 表示确定性失败或 required WARN；`2` 表示参数/本地配置错误；`3` 表示权限、网络、协议、超时、过载、required UNKNOWN/stale 或浏览器不可用。JSON 模式 stdout 只输出一个对象。

### 7.3 可选模块矩阵

| code               | 能力     | 前端包                             | 后端 starter                                       | 页面注册 / runtime 说明                                                                                              |
| ------------------ | -------- | ---------------------------------- | -------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------- |
| `file`             | 文件管理 | `@mango/file`                      | `mango-file-starter`、`mango-file-preview-starter` | 注册文件管理页面，不生成 runtime module                                                                              |
| `template`         | 模板管理 | `@mango/template`                  | `mango-template-starter`                           | runtime module 为 `mango-template`                                                                                   |
| `cms`              | 内容运营 | `@mango/cms`                       | `mango-cms-starter`                                | runtime module 为 `mango-cms`                                                                                        |
| `notice`           | 通知管理 | `@mango/notice`                    | `mango-notice-starter`                             | custom 后端基础依赖已包含 `mango-notice-starter` 以满足认证通知接口；选择本模块时额外注册 admin pages 和 admin shell |
| `numgen`           | 编号管理 | `@mango/numgen`                    | `mango-numgen-starter`                             | 注册编号管理页面                                                                                                     |
| `calendar`         | 工作日历 | `@mango/calendar`                  | `mango-calendar-starter`                           | 注册工作日历页面                                                                                                     |
| `workflow`         | 审批管理 | `@mango/workflow`                  | `mango-workflow-starter`                           | runtime module 为 `mango-workflow`                                                                                   |
| `workflow-example` | 审批示例 | `@mango/workflow-business-example` | 无独立后端 starter                                 | 自动依赖 `workflow`                                                                                                  |

必选 runtime module：

| moduleCode            | monolith / local             | microservice                                                |
| --------------------- | ---------------------------- | ----------------------------------------------------------- |
| `mango-authorization` | `mango-admin-rbac-local`     | `mango-admin-rbac-app`，entry `http://b.mango.io:5181/`     |
| `mango-system`        | `mango-admin-system-local`   | `mango-admin-system-local`                                  |
| `mango-workflow`      | `mango-admin-workflow-local` | `mango-admin-workflow-app`，entry `http://c.mango.io:5182/` |
| `mango-template`      | `mango-admin-template-local` | `mango-admin-template-app`，entry `http://d.mango.io:5183/` |
| `mango-cms`           | `mango-admin-cms-local`      | `mango-admin-cms-app`，entry `http://e.mango.io:5184/`      |

### 7.4 模板和版本扩展点

| 入口                                         | 用途                                            | 注意事项                                                                                                                   |
| -------------------------------------------- | ----------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------- |
| `templates/full`                             | `mango init` 的项目模板                         | 发布包包含该目录                                                                                                           |
| `templates/full/mango.dev.json`              | 新项目开发工作区 manifest 模板                  | 历史业务项目执行 `pmo sync --sync-shell` 时优先按真实目录探测生成；业务项目可用 `.mango/dev-workspace.local.json` 本机覆盖 |
| `release-versions.json`                      | 锁定 Mango 后端固定 Maven 版本和前端 NPM 包版本 | 修改发布版本后必须跑 release version 检查                                                                                  |
| `scripts/check-cli.mjs`                      | CLI 生成契约自测                                | 会生成 full 和 custom 项目并校验关键文件                                                                                   |
| `scripts/check-business-module-template.mjs` | canonical 业务模块投影检查                      | 比较路径、大小、SHA-256 和执行位，阻断 CLI 镜像漂移                                                                        |
| `scripts/check-generated-backend-gate.mjs`   | 生成后端门禁验收                                | 生成四层业务模块，正向执行 Maven verify，并反向验证 PathVariable、通用 Java 违规和 skip 绕过均被阻断                       |
| `scripts/check-release-versions.mjs`         | 版本锁自测                                      | 可加 registry 检查已发布包                                                                                                 |
| `templates/business-module`                  | 随 CLI 发布的业务模块模板                       | 后端目录必须与 `mango-business-starter` canonical 模板完全一致                                                             |

已发布 CLI 直接从包内 `templates/business-module` 执行 `mango module add`，不依赖 Mango 源仓路径。后端镜像以 `mango-business-starter` 为 canonical 源，发布和测试前执行 `pnpm --filter @mango/cli run check:business-module-template`；路径集合或任一文件 hash 不一致时必须先同步模板。模板源码中的 `module.properties.template` 会生成真实的 `module.properties`，避免源码占位符被仓库架构扫描误判；生成项目的模块发现、菜单、权限、租户和运行时行为不变。

生成项目的 `frontend/package.json` 会显式声明单一 `@mango/admin-extension`，业务模块模板只把它作为 `peerDependencies`。`@mango/admin-extension` 是全局页面注册表单例：`mango create`/`mango module add` 生成的项目必须与其他 Mango 包整套升级到同一发布批次，禁止只升单个包，否则会出现两份注册表并导致全站模块菜单 404。

## 8. 数据与初始化

`@mango/cli` 自身不包含数据库 migration，也不会直接连接数据库。数据库结构和初始化数据来自生成项目引用的后端模块。

CLI 生成或更新的数据库相关入口：

| 类型                 | 位置                                                                                                    | 初始化内容                                                                           | 幂等键 / 唯一键             | 生效时机                                | 排查入口                                                                                |
| -------------------- | ------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------ | --------------------------- | --------------------------------------- | --------------------------------------------------------------------------------------- |
| 业务模块 Flyway 模板 | `backend/modules/<module>/<module>-core/src/main/resources/db/migration/<module>/V1__init_<module>.sql` | 业务模块示例表结构                                                                   | 由模板 SQL 定义             | 生成业务模块后，后端 Flyway 执行        | 检查后端启动日志和业务表                                                                |
| 业务 API 模板        | `frontend/packages/<module>-api/src/api.ts`                                                             | `createXxxApi(HttpClient)` 的类型化 CRUD 端口                                        | host 注入的 client instance | 注册业务页面前创建                      | 禁止 Vue、Axios、环境变量和绝对 endpoint                                                |
| 业务聚合列表页模板   | `frontend/packages/<module>/src/views/<module>/<aggregate>/index.vue`                                   | 基于 `@mango/common` 列表四件套和 `MangoDialog` 的 CRUD 起点，默认启用常用搜索项折叠 | component key               | `mango module add` 后写入前端页面包     | 检查列表四件套、`MangoDialog`、语义锚点和前端页面增量门禁；特殊页面支持按类型或整页例外 |
| Flyway 模块开关      | `backend/app/src/main/resources/application.yml` 的 `business-flyway-modules` managed block             | `<module>.enabled: true`                                                             | module code                 | `mango module add` 后写入，应用启动读取 | 检查 application.yml 中模块已登记                                                       |
| 迁移清单来源          | `mango app add` 生成的 `application.yml` 的 `mango.persistence.flyway.modules`                          | 只生成需要覆盖的模块（`authorization` 的 `out-of-order`、业务模块），其余按 classpath 自动执行 | module code                 | `mango app add` 生成后由应用启动读取 | 需要严格清单时设 `mango.persistence.flyway.allow-undeclared-modules: false`                  |
| 平台模块 migration   | 生成项目后端依赖中的 Mango starter                                                                      | 平台模块表、菜单、权限、字典或默认数据                                               | 各平台模块定义              | 应用启动 Flyway 执行                    | 查模块 README 和 Flyway history                                                         |
| 本地数据库连接       | `.mango/dev-workspace.env`                                                                              | DB host、port、name、username、password                                              | 无                          | `mango dev start` 注入后端启动参数      | `mango workspace status` 查看端口和数据库，`mango dev logs <backend>` 查 datasource     |

`MANGO_DB_AUTO_CREATE=true` 的前置条件是本机 `mysql` 命令可用，且 `.mango/dev-workspace.env` 中的 MySQL host、port、username、password 能连接到目标实例。CLI 只会创建名称匹配 `mango_dev_*` 的工作区数据库；创建失败时应直接输出 `failed to auto-create database ...`，并把 MySQL 错误写入对应 app 的 `mango dev logs` 日志。

## 9. 管理入口

CLI 不在运行时管理菜单、权限和租户，但会生成让业务模块接入菜单权限体系的模板文件。

| 菜单 / 页面    | component key                         | 权限码                                    | 入库来源                                                                                                          | 默认角色         | 后端校验入口                                  |
| -------------- | ------------------------------------- | ----------------------------------------- | ----------------------------------------------------------------------------------------------------------------- | ---------------- | --------------------------------------------- |
| 业务聚合列表页 | 由业务模块模板 typed declaration 渲染 | 由业务模块模板按 module 和 aggregate 渲染 | `backend/modules/<module>/<module>-starter/src/main/resources/META-INF/mango/resources/<module>-common-menu.json` | 模板资源声明定义 | `<module>-starter` Controller 和 core Service |
| Mango 平台页面 | 各 `@mango/*` 包的 admin pages        | 各平台模块 README 登记                    | 平台模块 migration 或 resource manifest                                                                           | 各平台模块定义   | 各平台模块 Controller / Service               |

业务模块生成后需要检查：

- typed declaration 中 `moduleCode`、菜单 code、component key 与前端页面路径一致，且文件位于 `META-INF/mango/resources/`。
- `frontend/src/main.ts` 已写入 `register<Module>Pages()`。
- 后端 app POM 已加入 `<module>-starter` 依赖。
- 后端生成 `Api`、实现该契约的 Controller 和 Feign，并使用 `MangoTypedCrudService`、`Require` 与模块 `BizCode`。
- API 契约不携带 Spring MVC 传输注解，Controller 和 Feign 不生成 `PathVariable` 或 URI 模板参数。
- 如果业务有租户隔离要求，应在生成模板基础上补充租户字段、查询条件和权限校验，CLI 不会替业务自动推断数据边界。

## 10. 快速开始

新业务项目：

1. 安装 CLI。
2. 用 `mango init` 生成项目，优先按业务需要选择 `custom` 和明确模块列表；需要一次性体验全部平台能力时才使用 `full`。
3. 进入项目后执行 `mango workspace init`。端口和 `MANGO_DB_NAME` 由 `.mango/workspace.json` 派生，不手工改；只按需修改 `.mango/dev-workspace.env` 中数据库连接、文件目录和本机开关。
4. 执行 `mango workspace status`、`mango workspace doctor`、`mango dev doctor`，确认 manifest、工具链和端口。
5. 执行 `mango dev start`，或用 `mango dev start <group|app>` 启动指定分组 / 应用；需要重启时执行 `mango dev restart [group|app...]`；通过 `mango dev status`、`mango dev logs <app>` 查看状态。
6. 需要新增业务能力时执行 `mango module add`，然后补充业务领域代码、菜单权限、租户字段、测试和 README。

Windows PowerShell 下无需在 `mango.dev.json` 手工覆盖 Maven 命令。CLI 会让 doctor、install、managed bootstrap 和 runtime 共用平台命令解析：标准 Maven 的 `mvn` 自动通过 `mvn.cmd` 执行，npm/pnpm/yarn 等命令也使用对应的 Windows shim；macOS/Linux 保持原命令名和参数不变。

Windows 后台启动会由 CLI 随包提供的 Node runner 托管 `.cmd`，让应用 stdout/stderr 持续写入 `.mango` 下的 `run/logs/<app>.log`；`mango dev restart` 和 `mango dev stop` 按 runner PID 停止完整子进程树。命令参数中的空格和 `&` 等 shell 元字符会作为单个参数传递，业务项目不需要增加引号、重定向或额外 wrapper。若 Windows `taskkill` 明确无法非强制终止包含 Java、Maven 或 Node 子进程的树，CLI 会立即升级为强制停止，不消耗应用配置的完整优雅等待时间。

已有业务项目同步：

1. 在项目根目录确认有 `mango.config.json` 和 `mango.dev.json`。
2. 首次迁移或升版先执行 `mango pmo upgrade --project-dir . --to 1.3.8 --dry-run` 查看计划；计划会列出将写入的历史生命周期文档版本基线。
3. 确认后执行相同 upgrade 命令，并用 `mango pmo check --project-dir . --locked` 校验项目锁、baseline、项目 Skill 和两套治理 workflow。自定义 workflow 默认不覆盖；只有确认整文件改由 Mango 托管时才加 `--adopt-governance`。
4. 老项目没有 `business-pmo/architecture-debt-budget.json` 时，先单独合并上述 PMO/workflow 升级 PR，再在只新增预算文件的 PR 中用完整 Reactor 报告执行 checker `--write`；任何业务代码都不能进入这两个 PR。已有预算禁止删除或替换。
5. 已锁定项目发生文件漂移时执行 `mango pmo sync --project-dir .` 修复当前锁，不用 sync 隐式升版；重复执行应全部显示 workflow `skip`。
6. 需要恢复时先执行 `mango pmo rollback --project-dir . --dry-run`；rollback 恢复 workflow 和 PR 模板，但不回滚项目预算。只有明确要同步兼容启动脚本时才加 `--sync-shell`。
7. 如果 `AGENTS.md` 仍引用外部 `mango-pmo`，先人工确认，再用 `--write-agents` 迁移。

## 11. 问题排查

| 问题                                                                          | 原因                                                                                               | 处理方式                                                                                                                                                                                             |
| ----------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `mango.dev.json not found`                                                    | 当前目录不在 Mango workspace 内                                                                    | 进入项目根目录，或先执行 `mango workspace init`                                                                                                                                                      |
| `mango.dev.json` 生成后仍缺 app                                               | 项目目录没有可识别的 Spring Boot app POM 或 Vite app                                               | 查看 `pmo sync --sync-shell --dry-run` 的 `warn` 行，人工补充 `apps` 或 `.mango/dev-workspace.local.json`                                                                                            |
| 生成计划提示 `skipped aggregator POM`                                         | CLI 发现 Maven 聚合 POM，但不会把它作为 Spring Boot app 启动                                       | 确认生成的 app 指向真实服务 POM，例如 `apps/xxx-api/pom.xml`                                                                                                                                         |
| `target already exists`                                                       | init 目标目录已存在                                                                                | 换目录名，或确认可删除后加 `--force`                                                                                                                                                                 |
| `full preset already includes all optional modules`                           | 对 full 项目执行了 `mango add`                                                                     | full 不需要追加平台可选模块；新增业务模块请用 `mango module add`                                                                                                                                     |
| `unknown module`                                                              | module code 不在可选模块矩阵                                                                       | 使用 `file`、`template`、`notice`、`numgen`、`calendar`、`workflow`、`workflow-example`                                                                                                              |
| `managed block not found`                                                     | 业务项目删除了 `mango-cli` marker                                                                  | 按模板恢复 marker，或人工合并依赖和入口                                                                                                                                                              |
| `use explicit Spring Boot Maven plugin coordinate instead of spring-boot:run` | `mango.dev.json` 使用了简写 goal                                                                   | 改成 `org.springframework.boot:spring-boot-maven-plugin:<version>:run`                                                                                                                               |
| Windows 下 `mango dev doctor` 报 `missing mvn`                                | Maven 未安装，或 Maven `bin` 未加入当前 PowerShell 的 `PATH`                                       | 先在同一终端执行 `mvn.cmd --version`；成功后重新执行项目内 `pnpm exec mango dev doctor`。不需要把 manifest 的 Maven 命令改成 `mvn.cmd`                                                               |
| Windows 下应用已健康但 `mango dev logs <app>` 没有 runtime 输出               | 使用的 CLI 版本没有通过随包 Node runner 托管后台 `.cmd`，或应用不是由当前 workspace 启动           | 先用 `pnpm exec mango --version` 确认项目锁定的 CLI，升级到包含 Windows 后台 runner 的版本后执行 `pnpm exec mango dev restart <app>`；不要在 manifest 中手工追加 `>>` 重定向                         |
| 端口被占用                                                                    | 当前 worktree 分配的端口已被其他进程占用                                                           | 先用 `mango dev status` 查看 owner，停止对应 worktree 或执行 `mango workspace release --workspace <path>` 后重试                                                                                     |
| 后端启动卡在 health，且数据库 `mango_dev_*` 不存在                            | 自动建库前置条件不满足，或 CLI 未按预期执行建库                                                    | 先查 `command -v mysql`、`MANGO_DB_AUTO_CREATE=true`、MySQL 连接配置和 `mango dev logs <backend>`；如果没有 `ensured database` 或 `failed to auto-create database` 输出，按 Mango issue runbook 登记 |
| Vite app 启动后立即退出并提示 `vite: command not found`                       | 当前 worktree 前端依赖未安装，或 manifest 绕过了 package script 直接执行二进制                     | 先执行 `pnpm -C <frontend-root> install --frozen-lockfile`；manifest 中 Vite app 优先使用 `dev -- --host <host> --port <port>`                                                                       |
| 业务模块投影检查失败                                                          | CLI 镜像与 canonical starter 的路径或 hash 不一致                                                  | 从 canonical 目录完整同步后重跑 `check:business-module-template`                                                                                                                                     |
| `release registry doctor` 提示 mode 或 registry 缺失                          | 发布模式没有显式选择，或只配置 publish/consume 中的一侧                                            | 补齐 Maven/npm mode 和四类 registry 角色；禁止依赖默认地址                                                                                                                                           |
| `release registry doctor` 的 Maven baseline probe 失败                        | 当前计划或 CLI 矩阵无法解析已发布 Maven 源版本，或同一 BOM POM 没有同时出现在 publish/consume 仓库 | 先核对 `.changeset/release-plan.json` 的 `maven.sourceVersion` 和 `release-versions.json`；再按输出中的精确 `io.mango:mango-bom:<version>` 路径检查两个仓库，禁止用仓库根目录 404 代替制品结论       |
| `repair adapter required after an immutable publish attempt`                  | Maven/npm/tag/Release/快照执行过但结果失败，工具无法证明重发安全                                   | 先查 manifest 与 registry 实际状态；确认制品存在后配置精确的 `{ "kind": "verify-existing" }` 并复用该状态的 verify adapter，禁止重发                                                                 |
| `mango dev logs <app>` 找不到日志                                             | 应用未通过 `mango dev start` 启动                                                                  | 先执行 `mango dev start <app>`                                                                                                                                                                       |
| pnpm 11 首次安装报 `ERR_PNPM_IGNORED_BUILDS`                                  | 旧版 CLI 生成的前端缺少 `pnpm-workspace.yaml` 构建白名单                                           | 使用 `@mango/cli@1.0.81` 生成新项目；既有项目把当前 full 模板的 `allowBuilds` 映射合并到业务自有 workspace 配置                                                                                      |

## 12. 相关文档

### Issue #690：1.0.3x 业务升级与回归修复

Issue #690 覆盖 CLI、Maven plugin、Bootstrap/runtime、Resource、BSQL、Boot JAR、前端生成物和真实业务链路的联合回归。Maven `1.0.30`、`@mango/cli@1.0.95`、`@mango/pmo@1.3.8` 及其 `1.0.3x` 混合组合属于受影响历史版本；修复版本是 Maven `1.0.31`、`@mango/pmo@1.3.9`、`@mango/cli@1.0.96` 和根 `CHANGELOG.md` 所列 24 个 npm 包组成的完整 tuple。

不要只升级一个坐标。CLI、PMO、Maven 后端和前端包必须使用同一 release tuple 中的精确版本；不要把 `1.0.30` 与新 CLI 或任意 SNAPSHOT 混用。

#### 已使用 1.0.3x 的业务仓升级步骤

1. 建立升级分支并备份 `mango.config.json`、`backend/pom.xml`、`frontend/package.json`、`frontend/pnpm-lock.yaml`、`.mango/` 和数据库备份。升级不会删除业务表或重建业务库。
2. 安装发布说明指定的精确 CLI，并在业务仓根目录升级 PMO：

   ```bash
   npm install -g @mango/cli@1.0.96 --registry "$MANGO_NPM_REGISTRY"
   mango pmo upgrade --project-dir . --to 1.3.9 --sync-shell
   ```

3. 把后端统一更新到 `1.0.31`：继承 `mango-parent` 的项目修改 `<mango.version>`；自有 Parent 的项目导入 `io.mango:mango-bom:1.0.31`。同步 `mango.config.json.mangoBackendVersion`，不要只改某个模块 POM。
4. 在 `frontend` 冻结安装并确认所有 `@mango/*` 包来自同一矩阵：

   ```bash
   pnpm install --frozen-lockfile
   pnpm exec mango pmo check --project-dir .. --locked
   ```

5. 逐 worktree 初始化并验证开发合同：

   ```bash
   pnpm exec mango workspace init
   pnpm exec mango workspace doctor
   pnpm exec mango dev doctor
   mvn -f ../backend/pom.xml verify
   mvn -f ../backend/pom.xml install
   pnpm check
   pnpm exec mango dev start
   ```

6. 对既有库按 `bootstrap plan -> apply --mango.bootstrap.strategy=rolling -> verify -> runtime -> finalize --mango.bootstrap.strategy=rolling` 执行；首次空库才使用 `--mango.bootstrap.strategy=cold`。确认 receipt 的 environment、generation、revision、fingerprint 全部匹配，确认旧 Runtime lease 已排空后再 finalize。
7. 业务验收至少覆盖登录、菜单/权限、一个真实 CRUD、API 未登录返回 401、前端生产构建、Boot JAR `java -jar` 启动、独立 Maven consumer 和 BSQL baseline。任何一步失败，停止候选 generation，按 Bootstrap README 的 `abort`/回滚流程处理，不要手工删表或覆盖旧回执。

#### #690 修复特性清单

- `mango dev start` 的进程模式、worktree revision 和 workspace 端口/数据库隔离可审计。
- `verify/install` 使用完整 Reactor，架构、质量和 `${revision}` 独立消费契约不再误报。
- Bootstrap 的 plan/apply/verify/finalize/abort、stable/candidate generation、receipt、fingerprint、fencing 和 runtime lease 形成明确边界；Runtime 不代做 Flyway 或必需 Resource 初始化。
- Resource 使用 typed declarations、依赖拓扑和 eventual reconciliation；空库菜单、租户和模块资源由 Bootstrap 明确同步。
- Maven plugin 的 BSQL 结构化比较、确定性回放、制品路径和 Boot JAR manifest 校验 fail closed。
- 生成模板、模块 lockfile、Notice E2E、页面/API 路由和 Playwright reporter 纳入真实业务回归。

若升级后出现 `BOOTSTRAP_RECEIPT_MISSING`、`BOOTSTRAP_FINGERPRINT_MISMATCH`、`OLD_RUNTIME_INSTANCES_ACTIVE`、固定 Maven 版本 POM 或 typed resource declaration 解析错误，先保留 `.mango`、Bootstrap 审计表和构建日志，再按对应模块 README 排障；不要降级单个组件掩盖 tuple 不一致。

### AI 平台批次待发布影响

本批次把 `ai` 加入 CLI 官方可选模块、Admin 模块投影和发布版本矩阵。新生成的 full 项目会聚合 AI 页面、样式与对应后端 starter；custom 项目只有显式选择 `ai` 才生成这些依赖。已有业务项目升级时应使用本次正式发布后的 CLI 重新生成或同步模块选择，并按 Release plan 的完整 npm/Maven tuple 更新，不能手工复制 `admin-modules.json` 或只安装 `@mango/ai`。

### Issue #722 待发布影响

业务项目不需要修改生成模板或在 `main.ts` 添加 `crypto.randomUUID` polyfill。修复由 `@mango/common` 和 Admin Shell 启动链提供；CLI 后续发布时必须把 `common -> admin-shell -> admin` 的匹配版本写入同一 `release-versions.json` 前端矩阵，业务项目整体升级该矩阵即可。该修复不改变 CLI 命令、模板结构、后端 Maven、菜单、权限或租户配置。

### Issue #805 待发布影响

full preset 会在生成的后端中显式引入 `mango-platform-event-starter`、`mango-realtime-starter`，并在 `application.yml` 中启用 `mango.event.outbox.enabled=true`、`mango.infra.realtime.server.enabled=true`，使默认可见的系统事件菜单、`/system/events` Controller 与 `/realtime/**` 传输端点装配状态一致；同时生成真实 `favicon.ico`，并将 CLI README、生成 README 与 `release-versions.json` 的 CLI/PMO tuple 纳入自检。新建 full 项目不需额外启动参数。

已有项目不会被 `mango init` 自动改写；若展示系统事件菜单，需在已有配置中显式启用该开关并确认 KV Outbox 存储可用。最终升级应使用发布计划解析的完整精确 tuple，不要把当前 `1.0.107` 与未发布候选源码混用。发布候选门禁会在安装前检查 Admin full 是否保留 CMS registrar external import，发布后还需用纯消费仓和全新缓存完成 full + monolith 运行验收。

### 1.0.107 发布影响

`@mango/cli@1.0.107` 将前端矩阵更新为 `@mango/admin-shell@1.0.60`、`@mango/admin@1.0.66` 与不变的 `@mango/common@1.0.26`，修复旧矩阵在 Admin 生产构建时导入 Common 不存在导出的错误。Mango Maven 保持 `1.0.36`，`@mango/pmo` 升级到 `1.3.15`，其它 npm 坐标不变。

升级时安装 CLI `1.0.107` 并应用随包完整 `release-versions.json`，不要只替换 Admin Shell，也不要覆盖或重发 Common 1.0.26。该修复不改变 CLI 命令、模板结构、公开前端 API、数据库、菜单、权限、租户和运行时配置。

### 1.0.106 发布影响

`@mango/cli@1.0.106` 精确依赖 `@mango/pmo@1.3.14`，修复 PMO 1.3.10 至 1.3.12 已锁定 TDD/Plan 被当前合同误拒绝的问题。只有业务文档根目录历史基线中路径、SHA-256 和 `pmoVersion` 全部匹配的文件，才会按对应历史合同接受“参考资料与代码基线”章节；当前文档、被修改文档、未知章节、错误表头和未锁定文档仍然失败。

业务项目安装 `@mango/cli@1.0.106` 后，先执行 `mango pmo upgrade --project-dir . --to 1.3.14 --dry-run`，确认 PMO baseline 升级范围，再执行正式升级和 `mango pmo check --project-dir . --locked`。不要删除历史章节、改写已审批文档或修改 `.mango-pmo-legacy-documents.json` 中的 SHA-256。Mango Maven 保持 `1.0.36`，其它 npm 坐标保持当前矩阵。

### 1.0.105 发布影响

`@mango/cli@1.0.105` 修复从 `@mango/pmo@1.3.11` 升级到 `1.3.13` 时的历史 manifest 兼容问题。PMO schema v2 曾使用 `code-template` 文件类型；新 PMO bundle 不再携带这些文件时，CLI 会先完整校验旧 bundle 的路径、hash、size、mode 和总摘要，再通过原子事务安装目标 manifest 并删除目标不再声明的文件。业务项目不需要也不应手工补回 `code-templates/README.md`。

升级时先安装 `@mango/cli@1.0.105`，执行 `mango pmo upgrade --project-dir . --to 1.3.13 --dry-run` 查看删除项，再执行正式升级和 `mango pmo check --project-dir . --locked`。Mango Maven 保持 `1.0.36`，`@mango/pmo` 保持 `1.3.13`，其它 npm 坐标保持 CLI 随包 `release-versions.json` 的当前矩阵。

### 1.0.104 发布影响

`@mango/cli@1.0.104` 锁定 Notice 入站消息能力发布矩阵：Mango Maven `1.0.36`、`@mango/notice@1.0.39`、`@mango/admin-shell@1.0.59`、`@mango/admin@1.0.65` 和 `@mango/pmo@1.3.13`。邮件支持定时拉取与接口推送，企业微信支持匿名回调验签与消息接收；附件由 File 服务保存。业务项目升级时必须按该完整矩阵更新，不要只升级 CLI 或单个前端包。

### 1.0.103 发布影响

`@mango/cli@1.0.103` 精确依赖 `@mango/pmo@1.3.13`，撤回 PMO 1.3.10 至 1.3.12 的治理升级，并恢复 CLI 包内 `templates/business-module` 作为 `mango module add` 的生成来源。模板源码以 `module.properties.template` 保存占位符，生成项目仍得到真实的 `module.properties`。已发布旧版本保持不可变，Mango Maven `1.0.35` 与其它业务 npm 坐标不降级。

业务项目先执行 `mango pmo upgrade --project-dir . --to 1.3.13 --dry-run`，确认 code baseline、精简文档、批量选择器和 worktree 门禁投影将被移除，再执行实际升级与 locked check。已有业务代码不会被自动重写。

### 1.0.99 发布影响

`@mango/cli@1.0.99` 精确依赖 `@mango/pmo@1.3.10`，并通过 PMO bundle 的 canonical `business-module` code baseline 生成新业务模块。baseline 同时定义后端 API/core/starter/starter-remote、前端 API/page package、`moduleKebab` 等输入与派生变量、Mango Checkstyle/架构质量配置，以及 `XxxCode`、`Require`、typed CRUD、tenant、Mapper、资源、migration、页面注册和测试等规范证据。

业务项目先执行 `mango pmo upgrade --project-dir . --to 1.3.10 --dry-run` 并审阅 baseline/template/Skill 变化，再执行实际升级和 `mango pmo check --project-dir . --locked`。`mango module add` 生成的新模块以发布 baseline 为准，不复制周边旧代码的非标准写法；已有模块不会自动改写。Mango Maven 保持 `1.0.35`，其它前端包保持随包 `release-versions.json` 的现有矩阵。

### 1.0.98 发布影响

`@mango/cli@1.0.98` 锁定 Mango Maven `1.0.35`、`@mango/pmo@1.3.9`，以及包含 `@mango/numgen@1.0.34`、`@mango/admin@1.0.63` 的完整前端矩阵。该批次发布编号管理页面日期格式配置能力；CLI 命令、模板结构、PMO 合同和数据库 migration 不变。

业务项目安装 `1.0.98` 后按随包 `release-versions.json` 成组更新 Maven 和前端依赖；已有数据库原地升级，不重建数据库。发布影响检查会把 `release-versions.json` 变化视为 CLI 制品变化，后续矩阵更新不能再复用未升版的 CLI 坐标。

### 1.0.96 发布影响

`@mango/cli@1.0.96` 精确依赖 `@mango/pmo@1.3.9`，并把生成和升级项目锁定到 Mango Maven `1.0.31` 与根 `CHANGELOG.md` 的完整前端版本矩阵。该批次包含 Identity provider/个人设置、消息中心入口、Bootstrap receipt 与 Resource typed declaration、文件 hash 恢复、Gitea PMO 终态事件和生成项目全链路修复。

已使用 `1.0.30`/`1.0.3x` 的业务仓必须成组升级：先发布并回查全部制品，再升级 PMO/CLI、Maven BOM/Parent 和直接安装的 npm 包，最后执行 locked PMO、完整 Maven 验证、前端 typecheck/build、Bootstrap rolling 验证和真实业务回归。不要只替换 Bootstrap jar、CLI 或 `@mango/admin`。

### 1.0.95 发布影响

`@mango/cli@1.0.95` 把生成和升级项目的后端锁更新到 Mango Maven `1.0.30`，并继续精确依赖 `@mango/pmo@1.3.8`。Maven `1.0.30` 修复未配置 `mango.bootstrap.mode`、直接使用 `SpringApplication.run` 的业务应用在空库启动时，Workflow/Flowable 元数据先于模块 Flyway migration 初始化的问题；正式 `bootstrap` / `runtime` lifecycle 的职责边界不变。

业务项目升级时，继承 `mango-parent` 的项目把统一 `mango.version` 更新为 `1.0.30`；使用其它 Parent 的项目导入 `io.mango:mango-bom:1.0.30`。随后安装 `@mango/cli@1.0.95`。本批次不升级 PMO、前端运行时包，不要求数据库重建，也不修改公开 Java API、HTTP API、菜单、权限或租户契约。

### 1.0.94 发布影响

`@mango/cli@1.0.94` 锁定 `@mango/pmo@1.3.8`。升级时，CLI 只为升级前已有、合同显式允许且内容 SHA-256 未变化的历史生命周期文档写入版本基线；它不改写文档正文、审批证据或上游摘要。新建或迁移后的文档仍必须使用 `1.3.8`。

### 1.0.93 发布影响

`@mango/cli@1.0.93` 把生成和升级项目锁定到 Mango Maven `1.0.29`、`@mango/pmo@1.3.7` 和本批完整前端版本矩阵。该批次发布结构化且安全清洗的 Notice 展示与分类聚合、Workflow 查看目标元数据、`FilePreviewPanel` 容器填充/内嵌图片查看和 `MangoDialogExpose.bringToFront()`；CLI 命令和现有生成项目入口保持兼容。

### 1.0.92 发布影响

`@mango/cli@1.0.92` 把生成和升级项目锁定到 Mango Maven `1.0.28`、`@mango/pmo@1.3.6` 和本批完整前端版本矩阵。该批次修复 Workflow 运行时流程图快照，降低 Job worker 心跳日志噪声，并为公共 `MangoDialog` 增加可选拖动、缩放、最大化与视口边界交互；CLI 命令和现有生成项目入口保持兼容。

### 1.0.91 发布影响

`@mango/cli@1.0.91` 把生成和升级项目锁定到 Mango Maven `1.0.27`、`@mango/pmo@1.3.6` 和本批完整前端版本矩阵。该批次新增 File HTTP multipart 上传能力，完善 Notice 多邮箱配置、路由与密钥管理及带附件邮件发送，并统一 `Require.nonNull` 与 SpotBugs 空值检查约定；业务项目应按本批精确版本整体升级，现有公共入口保持兼容。

### 1.0.90 发布影响

`@mango/cli@1.0.90` 把生成和升级项目锁定到 Mango Maven `1.0.26`、`@mango/pmo@1.3.5` 和本批完整前端版本矩阵。该批次包含模块运行诊断、受控存量模块纳管、资源同步、Workflow 管理员数据范围、消息路由与富文本资源能力；继承 `mango-parent` 的项目更新统一 `mango.version`，保留自有 Parent 的项目导入 `io.mango:mango-bom:1.0.26`。CLI 命令和现有项目运行时配置保持兼容。

### 1.0.89 发布影响

`@mango/cli@1.0.89` 把生成和升级项目锁定到 Mango Maven `1.0.25`，并锁定本批 Admin 品牌配置与 Workflow/Notice 修复的完整前端版本矩阵。Maven `1.0.25` 首次发布可独立导入的 `io.mango:mango-bom`，同时让 `mango-parent` 只导入同版本 BOM；继承 Parent 的项目只需更新统一 `mango.version`，保留自有 Parent 的项目可以直接导入 BOM。CLI 不会自动把既有项目从 Parent 继承改为 BOM 导入，命令、PMO `1.3.4` 和既有业务运行时配置保持兼容。

### 1.0.88 发布影响

`@mango/cli@1.0.88` 生成的后端父 POM 显式对齐 `flyway-core` 与 `flyway-mysql` 11.20.3，覆盖 MySQL 8.4，并避免 Spring Boot 3.5.14 默认 Flyway 基线产生数据库版本支持告警。该版本同时提供 delivery-assurance schema revision 5 的 canonical 业务 PR 模板同步、检查和回滚能力，锁定 Mango Maven `1.0.24`、`@mango/pmo@1.3.4`、`@mango/notice@1.0.29`、`@mango/admin-shell@1.0.48` 与 `@mango/admin@1.0.53`；CLI 命令和现有项目业务运行时语义保持兼容。

### 1.0.87 发布影响

`@mango/cli@1.0.87` 继续发布本次前端 UI 修复 npm 矩阵，并纳入 Windows 发布脚本兼容修复：生成项目前端构建脚本、CLI 自检脚本和 PMO 包检查脚本在 Windows 下可以正确执行 `pnpm.cmd`。CLI 命令、参数、后端 Maven `1.0.23` 锁和业务模块生成语义不变；随包 PMO 锁更新为 `@mango/pmo@1.3.3`。

### 1.0.86 发布影响

`@mango/cli@1.0.86` 对齐本次前端 UI 修复 npm 矩阵：业务模块模板中的 `@mango/admin-pages`、`@mango/common` 版本，以及随包 `release-versions.json` 均更新到本批已发布目标。CLI 命令、参数、后端 Maven `1.0.23` 锁、PMO `1.3.2` 锁和业务模块生成语义不变。

### 1.0.85 发布影响

`@mango/cli@1.0.85` 将生成和升级锁更新到 Mango Maven `1.0.23`，并继续锁定 `@mango/pmo@1.3.2` 与 CLI `1.0.84` 已发布的完整前端矩阵。Maven `1.0.23` 包含 Workflow `1.0.20` 已知数据库 checksum 兼容和幂等 V2 审计列迁移、跨 worktree 质量基线修复、Resource Registry 与 System 启动协调，以及 Payment remote starter 补齐；Maven、CLI、文档快照和干净业务消费者验证均已完成。

### 1.0.84 发布影响

`@mango/cli@1.0.84` 继续生成 `createXxxApi(HttpClient)` 业务 API，并锁定已打通真实 CMS 页面实例客户端与 Wujie 多实例身份的前端矩阵；该版本精确锁定 `@mango/pmo@1.3.2`，已完成私仓回读和干净业务消费者验证。

### 1.0.83 候选影响

`@mango/cli@1.0.83` 首次生成 `createXxxApi(HttpClient)` 业务 API，host 通过 `@mango/http-client@1.0.0` 创建实例并注入业务页面注册器；页面不再依赖全局 request 或 Axios。该版本仅形成历史本地候选，未发布。

### 1.0.82 发布影响

`@mango/cli@1.0.82` 精确锁定 `@mango/pmo@1.3.1`，把仓库内 `mango-release` 设为 Mango 唯一发布 Skill，并补齐 Release 正文预检、不可变制品恢复、语义化验证、CHANGELOG 状态回填和环境清理。该版本不改变 Mango Maven、运行时前端包、API、数据库、菜单、权限、租户、路由或业务行为。

### 1.0.81 发布影响

`@mango/cli@1.0.81` 为新生成项目补齐 `frontend/pnpm-workspace.yaml`，显式允许 Mango 前端依赖使用的 pnpm 11 安装构建脚本，避免首次安装以 `ERR_PNPM_IGNORED_BUILDS` 退出。消费者回归现在直接校验生成文件，不再由测试脚本注入独立白名单。Mango Maven `1.0.22`、`@mango/pmo@1.3.0`、其它前端包锁、API、数据库、菜单、权限、租户、路由和运行时行为均不变。

### 1.0.80 发布影响

`@mango/cli@1.0.80` 将生成和升级锁更新到 Mango Maven `1.0.22`、`@mango/pmo@1.3.0` 与 `@mango/admin@1.0.49` 对应批次。Maven `1.0.22` 以 `ResourceDeclarationApi` 替换 `ResourceRegistryApi`，不保留兼容别名；业务项目必须先迁移 import、注入、实现和 Feign 引用，并将旧资源 target 依赖改为 `mango-resource-sync-starter`。已有数据库会执行 File V2 迁移，将文件访问默认值改为代理模式。

### 1.0.78 发布影响

`@mango/cli@1.0.78` 修复 [Issue #507](https://github.com/HardyDou/mango/issues/507)：`mango workspace init` 会把缺失的 .mango/m2/repository 初始化为指向 ~/.m2/repository 的目录链接，使业务清单在保留 worktree 本地路径写法的同时复用公共 Maven 缓存。已有真实目录或其它链接不会被覆盖；端口、数据库、进程和显式独立 Maven 仓库的隔离行为不变。该版本精确依赖 `@mango/pmo@1.2.6`，并将 Mango Maven 锁升级为 `1.0.21`，同时锁定本批次发布的 Notice、Payment、Admin Shell 和 Admin 包版本。

### 1.0.77 发布影响

`@mango/cli@1.0.77` 将后端 Mango Maven 锁升级为 `1.0.20`，修复 Maven 3 无法为 `architecture` goal 绑定 `java.nio.file.Path` 参数的问题。已有业务项目可直接把后端 Mango 版本升级到 `1.0.20`；本次不改变 PMO 版本、CLI 命令、模板结构、API、数据库、菜单、权限、租户或运行时配置。

### 1.0.76 发布影响

`@mango/cli@1.0.76` 继续精确依赖 `@mango/pmo@1.2.5`，后端 Mango Maven 锁仍为 `1.0.19`。本次 `release-versions.json` 同步锁定 `@mango/link-page@1.0.5`，使新生成或升级后的业务前端消费公共链接首页时拿到已发布的样式优化版本。该锁定不改变 CLI 命令、模板结构、后端 Maven 版本、页面注册方式或运行时配置；业务项目仍按 `@mango/link-page` README 引入组件和 `@mango/link-page/style.css`。

发布验证脚本同时规范 Windows release worktree 下的本地 tarball 路径写法，避免反斜杠进入临时消费者 `package.json` 后被 YAML/包管理器解析错误。该修复只影响 `package-consumer:typecheck` 使用本地 pack 产物做消费方类型检查的流程，不改变业务项目安装已发布 npm 包的方式。

### 1.0.75 发布影响

`@mango/cli@1.0.75` 精确依赖 `@mango/pmo@1.2.5`，并将业务后端锁升级为 Mango Maven `1.0.19`。该批次修复 `no-new-violations` 在 Mango 聚合前被历史 PMD/Checkstyle 直接阻断的问题，并为 PMO 合同启用前的历史生命周期文档提供逐路径、逐 SHA-256 的显式存量基线；历史文档内容变化和所有新文档仍会失败。

业务仓安装新 CLI 后执行 `mango pmo upgrade --project-dir . --to 1.2.5`，将后端 `<mango.version>` 升到 `1.0.19`，对既有历史文档登记哈希基线后只运行一次最终 required check。

### 1.0.74 发布影响

`@mango/cli@1.0.74` 精确依赖 `@mango/pmo@1.2.4`，把 PR 描述合同拆为秒级 `pr-contract-check`，并将代码 SHA 门禁拆为 PMO、文档、CLI 和 Java 并行任务。新 SHA 会取消旧代码检查；纯版本、README 和发布锁变更不再运行生成后端验收，生成后端门禁的 Maven 启动次数从 19 次降为 9 次且不再执行 `clean`。Mango Maven 继续使用 `1.0.18`。

业务仓安装新 CLI 后执行 `mango pmo upgrade --project-dir . --to 1.2.4` 并同步对应 GitHub/Gitea workflow。GitHub 仓将 `pr-contract-check` 与稳定汇总 `pmo-doc-check` 设为 required checks；无需人工 Review。

### 1.0.73 发布影响

`@mango/cli@1.0.73` 精确依赖 `@mango/pmo@1.2.3`，并把业务后端锁升级为 Mango Maven `1.0.18`。该批次修复 clean runner 缺少上游 SNAPSHOT 导致 partial 门禁失败，以及 `mango:check` 嵌套静态分析错误进入架构聚合模块的问题；质量门禁仍只扫描直接修改模块。

业务仓安装新 CLI 后执行 `mango pmo upgrade --project-dir . --to 1.2.3`，将后端 `<mango.version>` 升到 `1.0.18`，再只重跑一次 required check。无需继续重试基于旧制品的相同失败运行。

### 1.0.72 发布影响

`@mango/cli@1.0.72` 精确依赖 `@mango/pmo@1.2.2`。标准 scope classifier 从 `mango.config.json` 的 `paths` 对象读取业务仓目录；例如设置 `"backend": "business-backend"` 后，后端改动会进入直接模块 Maven 门禁，不会因目录名不是 `backend/` 而被误判为无后端改动。full template 同时提供 GitHub 和 Gitea 的 `pmo-doc-check`，两者使用同一 classifier 输出和稳定 check 名称。

该补丁不改变 Mango Java 运行时，业务后端继续使用 Mango Maven `1.0.17`。Mango 的正式 Maven `--all-non-app` 发布步骤已明确包含同版本 `io.mango:mango-docs-bundle`，不再依赖批次外人工补发。业务仓安装 `@mango/cli@1.0.72` 后，执行 `mango pmo upgrade --project-dir . --to 1.2.2`，再同步适用平台的标准 workflow。

### 1.0.71 发布影响

`@mango/cli@1.0.71` 精确依赖 `@mango/pmo@1.2.1`，修复 Issue #464。PMO 包在发布前使用真实 `pnpm pack` 校验 manifest 中每个文件的 hash、size 和 mode，发布后再对消费仓库下载的 tarball 执行相同权限校验，避免可执行工具被打包为 `0644` 后仍误判发布成功。`@mango/pmo@1.2.0` 与 `@mango/cli@1.0.70` 保留为历史制品，不再用于业务升级。

该补丁不改变 Mango Java 运行时，业务后端继续使用 Mango Maven `1.0.17`。升级业务仓时安装 `@mango/cli@1.0.71`，先执行 `mango pmo upgrade --project-dir . --to 1.2.1 --dry-run`，确认计划后再正式升级并运行 `mango pmo check --project-dir . --locked`。

### 1.0.70 发布影响

`@mango/cli@1.0.70` 精确依赖 `@mango/pmo@1.2.0`。新生成或升级后的业务项目使用需求影响与解决方案风险的最大值作为最终等级，PR 只从 `STATIC`、`UNIT`、`API`、`UI` 中选择能够证明验收结果的最小充分集合。`pmo-doc-check` 的稳定名称不变；普通后端质量门禁通过 Git 路径只选择直接修改的 Maven 模块，不使用 `-am` 或 `-amd` 扩大扫描范围。依赖构建和消费者兼容性由独立验证承担；PMO 同步、文档或前端局部改动不启动后端 Reactor。Mango Maven 锁定 `1.0.17`，该版本移除了插件委托静态分析时的隐藏 Reactor 扩展。

升级后先填写 `.github/pull_request_template.md` 的 `Risk / Verification`，再用 `mango pmo check --project-dir . --locked` 校验 baseline、项目 Skill 和锁。仅移动按钮位置且行为不变时可以记录 L0、选择 `STATIC, UI`，以定向截图证明位置，并说明跳过 UNIT/API 的理由。

### 1.0.69 发布影响

`@mango/cli@1.0.69` 精确依赖 `@mango/pmo@1.1.1`，修复统一发布状态机在前置状态失败后恢复时把尚未尝试的 npm/Maven 状态错误执行为 verify-only 的问题。`repair` 现在只对已经尝试过的不可变状态使用 `verify-existing`；`attempts=0` 的 pending 状态会执行首次 publish。Mango Maven 仍锁定 `1.0.16`，业务项目无需调整后端版本。

### 1.0.68 发布影响

`@mango/cli@1.0.68` 精确依赖 `@mango/pmo@1.1.0`，并把新项目的 Mango Maven 后端锁升级为 `1.0.16`。Maven `1.0.16` 必须先发布，它提供 typed CRUD 契约、global Entity manifest 新契约和生成项目默认启用的架构门禁；已存在的 Maven `1.0.15` 不能解析该 manifest，禁止与本批次模板混用。PMO baseline、文档契约、专用 Agent、项目 Skill 和 Codex plugin 投影纳入同一可复现 bundle。业务项目通过 `pmo-lock.json` 锁定 bundle；`sync` 只修复当前锁，`upgrade --to` 显式升版，`rollback` 只恢复已校验备份。项目 Skill 写入 `.agents/skills`，不会安装或修改用户级 Codex plugin。

### 1.0.67 发布影响

`@mango/cli@1.0.67` 将新生成业务项目的 Mango Maven 后端锁向前更新为 `1.0.14`，前端 npm 锁保持 `v2026.07.11-npm-readme-forward-release` 批次不变。本次不改变 CLI 命令、模板结构、workspace 管理或运行时源码；已有业务项目升级时将 `<mango.version>` 更新为 `1.0.14`。

### 1.0.66 发布影响

`@mango/cli@1.0.66` 是不回退运行时代码的前向文档发布：同步新的前端 npm 版本锁和业务 starter 依赖，使已更正的 package README 进入实际发布包。本次 CLI 不改变命令行参数、workspace 端口分配、模板生成逻辑或后端 Maven `1.0.13` 基线。业务项目应按本批次版本锁成组升级，不要混用上一批次的精确 `@mango/*` 依赖。

### Issue #1167 full 模板冷基线开关

full 模板的后端父 POM 声明 `mango.baseline.enabled=false`，最终 API 应用预置 `mango:baseline-generate` execution，不再要求业务 POM 维护 `includedModules`、`moduleOrder`、`moduleGroups` 或 `copy-resources`。CI 或 `mango-build` 传 `-Dmango.baseline.enabled=true` 并在构建节点提供一次性 `MANGO_BASELINE_JDBC_URL` 时生成 BSQL；关闭时插件清理旧 generated BSQL 和 manifest。

生成项目的 `application.yml` 通过 `MANGO_COLD_BASELINE_ENABLED`（默认 `false`）控制运行时是否使用制品内 BSQL；`bootstrap apply`、`bootstrap finalize` 和 `runtime` 必须使用同一开关值。模板同时补齐了 `ai`、`mango-information` 的 Flyway 模块声明，移除了没有 migration 的 `captcha`、`notification` 声明，并启用 KV `cache`、`rate-limiter` 能力和单一安全过滤链。`mango init`、`mango add`、`mango module add`、`mango dev` 的命令参数不变。

### Issue #1055 目录与版本矩阵影响

`@mango/cli` 的打包目录清单与版本矩阵新增 `information` 模块：`admin-modules.json` 与 `module-projections.json` 由 `pnpm catalog -- --write` 生成，`release-versions.json` 锁定 `@mango/information@1.0.0`。`mango init`、`mango add`、`mango workspace`、`mango dev` 与 `mango pmo` 的命令语义、模板结构和参数均不变；生成项目会按默认 preset 装配信息采集模块及其前端包。

- [PMO 总流程](../../../mango-pmo/rules/00-dev-flow.md)
- [AI 编码红线](../../../mango-pmo/rules/03-ai-coding-redlines.md)
- [交付质量门禁](../../../mango-pmo/rules/05-ai-delivery-quality.md)
- [文档资产边界](../../../mango-pmo/rules/06-document-assets.md)
- [能力说明维护](../../../mango-pmo/rules/08-capability-docs.md)

- [CLI CHANGELOG](./CHANGELOG.md)
- [full 模板 README](./templates/full/README.md)
- [Business Starter](../../../mango-business-starter/README.md)
- [Mango 能力地图](../../../mango-docs/capabilities/README.md)
