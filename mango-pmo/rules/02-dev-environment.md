# 开发环境规范

## 1. 定位

- 本文件约束 Mango 本地开发环境、工作区配置和前后端启动方式。
- 本地开发环境的长期规则只放在 `mango-pmo`。
- 配套脚本放在仓库根目录 `scripts/`。

## 2. 工作区配置

- 每个工作区必须使用 `mango workspace init` 初始化本地配置。
- `scripts/dev-workspace.sh` 只保留为历史兼容入口，正式开发、验证和交付命令必须使用 Mango CLI。
- 任何受版本控制文件改动都触发 M01 工作区策略；主工作区自动 `CREATE`，同一任务非 main worktree 自动 `REUSE`，不逐次询问。
- `M01=CREATE` 时，任务 worktree 从最新 `main` 新建并使用独立任务分支。
- 一个任务或一个 PR 在本地只能对应一个开发 worktree。
- 当前已位于非 `main` 分支或非主工作区时，用户明确要求解决的问题必须在当前工作区处理，禁止为该问题再次创建 worktree。
- 验收返工、Review 修改、CI 修复和 PR 门禁修复必须复用该任务或 PR 的既有 worktree。
- 新建 worktree 前，Agent 必须先执行 `git worktree list`，确认是否已有同一任务分支或 PR 分支对应的 worktree。
- 当前位于主工作区、属于新独立任务且没有可复用任务 worktree时，preflight 自动决定创建新的 worktree。
- 用户表达无法确定为“当前解决”还是“登记 Issue”时，必须先询问，不得用新 worktree 代替确认。
- 原 worktree 丢失或损坏时，必须基于原任务分支重建 worktree，不得另起无关联分支。
- `M01=CREATE` 时，主工作区只用于拉取 `main`、创建 worktree、查看状态和执行清理；`M01=REUSE` 时继续使用同一任务工作区。
- 只有用户明确要求并在风险提示后确认 `M01=MAIN_EXCEPTION`，才允许在 `main` 或主 worktree 修改；必须记录污染、并行冲突和误提交风险。
- 本地工作区配置文件固定为 `.mango/workspace.json` 和 `.mango/dev-workspace.env`。
- `.mango/workspace.json` 记录当前 worktree 的稳定 slot、端口、数据库名和 workspace id，禁止提交到 Git。
- `.mango/dev-workspace.env` 只属于当前工作区，禁止提交到 Git。
- Mango CLI 应维护本机工作区注册表，避免同一台机器上不同 worktree 分配到相同端口或数据库名。
- Mango CLI 首次初始化时按稳定工作区号 `NNN` 分配端口和数据库名。
- 工作区号 `NNN` 必须同时体现在后端端口、前端端口、子前端端口和数据库名中。
- 后端端口固定为 `18NNN`，前端主端口固定为 `30NNN`，子前端端口固定为 `31NNN`、`32NNN`、`33NNN` 递增表达子应用类型。
- 数据库名固定为 `mango_dev_<projectSlug>_<NNN>`。
- Mango CLI 分配工作区号时必须跳过本机已监听端口、注册表已占用端口、注册表已占用数据库名，以及本机 MySQL 中已存在的目标 `MANGO_DB_NAME`。
- 已存在 `.mango/dev-workspace.env` 时，脚本禁止覆盖本机数据库连接、插件开关等人工配置；但 `MANGO_WORKSPACE_ID`、`MANGO_BACKEND_PORT`、`MANGO_FRONTEND_PORT`、子前端端口和 `MANGO_DB_NAME` 必须同步为 `.mango/workspace.json` 的当前值。
- 同一个工作区必须复用同一组端口和数据库名。
- 不同工作区应使用不同的端口和数据库名。
- 新工作区首次生成 `.mango/dev-workspace.env` 时，禁止选择本机已存在的 `MANGO_DB_NAME`，避免误复用旧库数据。
- 新建 Git worktree 后必须执行 `mango workspace init`。

### 2.1 Worktree 项目产出隔离

- 同一项目的多个 worktree 必须隔离项目自产出的可变内容，包括构建结果、生成代码、本地安装制品、测试过程数据和运行态文件；产出目录及其路径必须归属于当前 worktree。
- 允许跨 worktree 共享从远端下载且内容不可变的第三方或平台依赖缓存，避免重复下载；共享前必须能证明缓存键唯一标识不可变内容。
- 相同 GAV 的 SNAPSHOT、本项目执行 `install` 产生的 Maven 制品、来源不明的本地制品以及其它可能被当前构建覆盖的缓存，禁止跨 worktree 共享。
- Mango CLI 默认共享用户 Maven repository 仅用于第三方依赖、插件和正式发布的外部制品；开发 Spring Boot app 必须直接使用当前 Maven reactor，不得为了启动执行 `install`、`package` 或安装 app fat JAR。
- Maven reactor 根 POM 必须使用 CI-friendly `${revision}` 作为项目版本，reactor 内 parent 和本项目模块依赖必须引用 `${revision}`；基础 `revision` 由项目 POM 维护，workspace qualifier 不得写回受版本控制文件。
- 旧项目缺少 CI-friendly `${revision}` 时，Mango CLI 必须在执行 Maven 前明确失败并提示升级，禁止静默使用未隔离的固定 SNAPSHOT；旧公共仓库内容不得由迁移过程自动删除。
- 构建工具或 CLI 无法区分“不可变外部依赖”与“本项目可变产出”时，必须选择隔离并明确失败原因，禁止退回共享本地仓库后继续构建。
- 隔离只覆盖项目产出及无法证明不可变的缓存，不要求复制操作系统工具、只读 SDK 或已证明不可变的外部依赖缓存。

## 3. 必需配置项

`.mango/workspace.json` 至少包含：

- `workspaceId`：当前 worktree 标识。
- `mavenRevisionQualifier`：由 workspace id 派生的稳定 Maven 版本限定符。
- `slot`：当前 worktree 的稳定端口槽位。
- `backendPort`：后端端口。
- `frontendPort`：前端主端口。
- `frontendApps`：前端子应用端口映射。
- `dbName`：当前工作区本地数据库名。

`.mango/dev-workspace.env` 至少包含：

- `MANGO_BACKEND_PORT`：后端本地端口。
- `MANGO_MAVEN_REVISION_QUALIFIER`：与 `.mango/workspace.json` 同步的 Maven 版本限定符。
- `MANGO_FRONTEND_PORT`：前端本地端口。
- `MANGO_DB_NAME`：当前工作区本地数据库名。
- `MANGO_DB_HOST`：数据库主机。
- `MANGO_DB_PORT`：数据库端口。
- `MANGO_DB_USERNAME`：数据库用户名。
- `MANGO_DB_PASSWORD`：数据库密码。
- `KK_OFFICE_PLUGIN_ENABLED`：kk 预览引擎 Office 插件开关，开发默认 `false`；只注入引擎的 `office.plugin.enabled`，不控制平台 fileproc 转换。

Office 转换有两条独立链路，环境变量不得串用：kk 预览引擎用 `KK_*`（`KK_OFFICE_PLUGIN_ENABLED`、`KK_OFFICE_HOME`），平台 fileproc/JODConverter 用 `MANGO_FILEPROC_CONVERT_*`（如 `MANGO_FILEPROC_CONVERT_OFFICE_TO_PDF_ENABLED`）。两条链路默认都占用 2001/2002 端口，同时启用会互抢端口。full 模板必须把该项固定成 `office.plugin.enabled: ${KK_OFFICE_PLUGIN_ENABLED:false}`：键缺失会让引擎按 `matchIfMissing = true` 默认启用并可能启动失败，默认 `true` 又会与 fileproc 抢端口；该属性只能引用 `KK_*`。旧工作区里的 `MANGO_OFFICE_PLUGIN_ENABLED` 是改名前的写法，由 Mango CLI 在 `dev start` / `workspace init` 时自动迁移成 `KK_OFFICE_PLUGIN_ENABLED`，不保留读取旧键的分支。

## 4. 启动规则

- 默认使用 `mango dev start` 启动本地前后端。
- 只启动后端使用 `mango dev start backend`。
- 只启动前端使用 `mango dev start frontend`。
- 停止当前工作区服务使用 `mango dev stop`。
- 查看当前工作区配置使用 `mango workspace status`。
- 诊断当前工作区使用 `mango dev doctor`。
- 前端 source 模式准备使用 `mango frontend prepare`。
- Mango CLI 必须从 `.mango/workspace.json` 和 `.mango/dev-workspace.env` 读取端口、数据库名和数据库连接信息。
- Mango CLI 解析每个 `spring-boot-maven` app 时，必须从对应 reactor 根 POM 读取基础 revision 和唯一 artifactId，使用根 POM 执行 `-pl :<app-artifactId> -am -DskipTests clean compile org.springframework.boot:spring-boot-maven-plugin:<version>:run`，并注入 workspace qualifier 形成的最终 `-Drevision`；每次后端启动或重启先清理 Reactor 构建输出，防止已删除的 class 和资源残留，同一 workspace 重复初始化必须保持限定符不变。
- Reactor 根或 parent 的 Spring Boot Maven Plugin 默认必须配置 `<skip>true</skip>`，目标 app 显式配置 `<skip>false</skip>`；非目标模块不得在 `-am` 编译期间执行 Boot goal。
- CLI 不得手工展开或拼接运行时 classpath；classpath 由 Spring Boot Maven Plugin 管理。只有复现真实平台命令长度失败后，才可单独引入 Java `@argfile` 兜底。
- 开发环境默认关闭 kk 预览引擎的 Office 插件；需要本地调试引擎侧 Office 预览时，显式将 `KK_OFFICE_PLUGIN_ENABLED=true` 并配置本机 Office 组件（`KK_OFFICE_HOME`）。平台 fileproc 转换走 `MANGO_FILEPROC_CONVERT_*`，与前者互不影响。
- Mango CLI 必须在启动前检查端口占用和工作区归属。
- 端口冲突时必须失败并提示占用进程或 owner worktree，禁止静默随机换端口。
- 前端 Vite 端口必须由 Mango CLI 注入；前端 app 不得在 `dev` 脚本中写死本地端口。

## 4.1 CLI 版本来源

- 全局安装的 `@mango/cli` 只用于创建项目、历史项目升级和跨仓库临时诊断。
- 业务项目日常开发、验证和交付命令必须优先使用项目内锁定的 `@mango/cli`。
- 业务项目存在 `frontend/package.json` 且声明 `@mango/cli` 时，进入 `frontend` 后使用 `pnpm exec mango ...` 执行 `mango workspace`、`mango dev` 和 `mango frontend` 命令。
- 系统 `PATH` 上的 `mango` 不能作为业务项目 CLI 版本依据，也不能用来判断项目依赖批次是否已升级。
- 历史项目缺少项目内 `@mango/cli` 或兼容脚本时，才允许先用全局 `mango pmo upgrade --project-dir . --sync-shell` 补齐项目入口，再执行项目内依赖安装和 `mango workspace init`。

## 4.2 Worktree 删除规则

- 原生 `git worktree remove` 不负责停止服务，也不负责删除数据库。
- 删除开发 worktree 必须先使用 `mango dev stop` 停止服务，再使用 `mango workspace release --workspace <path>` 释放本机注册。
- 任务 PR 合并前禁止删除对应 worktree，除非用户明确取消该任务或要求重建 worktree。
- PR 合并后必须清理对应 worktree；需要保留本地开发数据库时显式追加 `--keep-db`。
- 删除 worktree 前必须按目标 worktree 的 `.mango/workspace.json` 和 `.mango/dev-workspace.env` 停止对应端口上的前后端服务。
- `mango workspace release --workspace <path>` 默认删除当前 workspace 拥有的本地开发数据库。
- 只有显式传入 `--keep-db` 时才允许保留数据库。
- 脚本只允许删除 `.mango/workspace.json` 或本机 workspace 注册表记录中归属于目标 worktree 且名称匹配 `mango_dev_*` 的本地工作区数据库。
- 需要强制移除 dirty worktree 时，必须显式传入 `--force`。

## 5. 数据库规则

- 本地开发数据库名必须来自 `MANGO_DB_NAME`。
- `MANGO_DB_AUTO_CREATE=true` 只表示允许 Mango CLI 在启动 Spring Boot app 前创建本地工作区数据库，不表示绕过本机 MySQL 连接前置条件。
- 自动创建数据库依赖本机 `mysql` 命令可用，并且 `MANGO_DB_HOST`、`MANGO_DB_PORT`、`MANGO_DB_USERNAME`、`MANGO_DB_PASSWORD` 能连接到目标 MySQL。
- Mango CLI 只能自动创建名称匹配 `mango_dev_*` 的工作区数据库；数据库名不匹配时必须拒绝启动。
- 自动建库失败必须在 CLI 输出和应用日志中暴露具体失败原因，禁止继续静默等待 health 超时。
- 释放 workspace 时默认删除当前 workspace 拥有的本地开发数据库；保留数据库必须显式传入 `--keep-db`。
- 删除数据库必须执行受控清理命令，且只能删除目标 worktree 记录的、名称匹配 `mango_dev_*` 的本地工作区数据库。
- 数据库结构和初始数据仍由 Flyway migration 管理。
- 禁止用本地启动脚本替代正式 migration。
- 禁止把本地数据库名写死到应用配置或代码中。

## 6. 运行时临时目录

- 仓库内运行时临时文件统一放到 `<repo>/.runtime/`。
- Git worktree 必须位于仓库目录之外的同级受控目录；禁止放入 `.runtime/worktrees/`、`.mango/worktrees/`、`.claude/worktrees/` 或仓库内其它目录。
- `.mango/` 只保存当前工作区配置和本机 registry；`.claude/` 及其它 Agent 配置目录不得作为 Mango 运行时目录。
- `.runtime/` 必须被 Git 忽略，禁止提交。
- 测试 `mango-cli` 生成的新项目必须放到 `.runtime/projects/`。
- 临时包缓存必须放到 `.runtime/package-store/`。
- 临时启动日志、浏览器脚本中间产物、下载文件和非证据截图必须放到 `.runtime/` 下的子目录。
- `mango-docs/evidence/` 只保存最终验收截图、报告和可复核脚本，禁止放生成项目、依赖缓存、构建产物和运行日志。
- 任务结束后应清理 `.runtime/` 中与本次任务相关且不再需要的内容。

## 7. Agent 执行要求

- 需要启动本地服务时，Agent 必须使用 `mango dev start`、`mango dev start backend` 或 `mango dev start frontend`。
- 需要修复验收、Review、CI 或 PR 门禁发现的问题时，Agent 必须先复用当前任务或 PR 的既有 worktree。
- 已在非 `main` 任务工作区收到用户解决指令时，Agent 必须原地解决并禁止创建第二个 worktree。
- 需要删除本地开发 worktree 时，Agent 必须先停止服务并释放 workspace 注册。
- 启动前必须说明本次使用的后端端口、前端端口和数据库名。
- 启动失败时必须先检查 `.mango/workspace.json`、`.mango/dev-workspace.env`、端口归属、数据库连接和启动日志。
- 只有调试脚本本身或用户明确要求时，才允许绕过该脚本手写启动命令。

## 8. 破坏性升级说明

- 从本规范生效起，正式本地开发入口从 `scripts/dev-workspace.sh` 切换为 Mango CLI。
- 旧脚本只作为兼容 shim，不再维护端口分配、数据库分配、前端准备或进程归属逻辑。
- 业务项目升级后必须执行 `mango workspace init` 生成 `.mango/workspace.json`；旧 `.mango/dev-workspace.env` 会被 CLI 补齐缺失字段。
- 旧的 `~/.mango/workspaces.tsv` 注册表不再作为正式数据源；Mango CLI 使用 `~/.mango/workspaces.json`。
- 如果旧 worktree 已占用端口，新的 CLI 启动会失败并提示 owner，开发者必须停止旧 worktree 或释放注册后重试。
