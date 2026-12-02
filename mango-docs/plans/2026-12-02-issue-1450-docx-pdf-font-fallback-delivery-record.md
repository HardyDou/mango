# 标准交付记录

> **写作与决定门禁：** 遵循 [`Agent 文本输出规范`](../../mango-pmo/rules/13-agent-text-output.md)。先写结论、影响和下一步，明确事实、失败语义与证据。交付决定另按 [`决策复核规范`](../../mango-pmo/rules/14-decision-expert-review.md)记录三视角分析、方案整理，并询问、记录是否需要外部同行评审。

## 0. 使用合同与最小填写方式

结论：docx→pdf 整页空白的根因是 Aspose.Words 渲染时找不到文档引用的中文商业字体，且此前没有任何字体替换表；本次用 Aspose 自带 `TableSubstitutionRule` 建立「缺失字体 → 本机相近可用字体」映射（默认覆盖宋体/仿宋/楷体/黑体/微软雅黑及其英文名），映射可配置、找不到候选只 WARN 并继续转换。影响面仅在 Aspose 渲染路径，配置为空时行为与改动前完全一致。

| 区域 | 用途 | 填写人/事实来源 | 下游用途/使用方 | 校验方式 |
|---|---|---|---|---|
| 元数据 | 标识任务、风险和 worktree 决策 | 交付负责人；任务与 PMO 记录 | 选择门禁和审计 | STANDARD checker |
| 可观察系统要求 | 把目标写成可验证输入、行为、失败语义和验收标准 | Dev/QA；Issue #1450 | Review、测试和验收 | 必须至少有一行 |
| 技术决定 | 记录接口、数据、权限、兼容性和回滚 | Tech Lead/Dev；本记录 §4 | 实施和 Review | 每个决定有影响路径 |
| 实施清单 | 记录改动路径和完成条件 | Dev；git diff | Review、发布 | 每项可回读 |
| 验收映射 | 关联要求、命令、结果和证据 | QA；测试输出 | 发布和复盘 | 每个要求都有验证或明确例外 |
| 例外与风险 | 保留未完成项、限制和下一步 | Owner/Approver | 发布决策 | 不得用 `None` 隐藏未关闭风险 |

## 1. 元数据

- 任务 ID：Issue #1450（GitHub HardyDou/mango）
- 交付模式：STANDARD
- 需求影响：L2 - 文件预览的 docx→pdf 结果从「整页空白」变为「相近字体渲染」，用户可见输出变化
- 方案风险：L2 - 改动 Aspose.Words 进程级 `FontSettings` 的替换表与默认字体，影响所有经 Aspose 渲染的 Word/PDF 输出
- 最终风险：L2
- 工作区决策：CREATE - `pmo-preflight.mjs` 输出 `Workspace: worktree-required`、`M01 decision: CREATE`，worktree 为 `/data/work/mango/mango-1450-docx-pdf-font-fallback`，分支 `fix/1450-docx-pdf-font-fallback`

## 2. 目标与范围

- 目标：docx 转 pdf 时，文档引用了本机不存在的字体（宋体/仿宋/黑体/微软雅黑等），Aspose 不再输出空白页，而是自动替换为相近的可用字体。
- 成功条件：默认配置下上述字体族存在替换映射；候选字体全部不可用时只打 WARN 并继续转换；`mango.fileproc.aspose.font-substitutions` 清空且未配 `default-font-name` 时，进程级 `FontSettings` 不被触碰。
- 处理范围：`mango-infra-fileproc-core` 的 Aspose 字体替换注册器、`mango-infra-fileproc-starter` 的配置属性与初始化器，以及模块 README 的能力说明。
- 不处理范围：不打包或分发字体；不安装系统字体、不改 fontconfig；不改动 `SystemFontSource`/`FontSourceBase` 顺序语义；不改 LibreOffice/JODConverter（kk 引擎）路径；不合并 PR、不发布。

处理路径判断依据（Issue 描述对应哪条链）：平台预览链 `mango-platform/mango-file-preview/mango-file-preview-core/src/main/java/io/mango/file/preview/core/task/FilePreviewTaskServiceImpl.java:230-263` 调 `ConvertApi.convert(...)`，`ConvertRegistry` 默认命中 `OfficeToPdfConvertProvider` 中的 `AsposeWordToPdfConvertProvider`（`@Order(5)`），LibreOffice 实现 `@Order(30)` 仅兜底；kk 引擎的 `office.plugin.enabled` 走本地 LibreOffice，缺字体通常渲染成方块字而非整页空白。两者行为差异与 Issue「直接显示空白」一致，故定位为 Aspose 路径。

## 3. 可观察系统要求

| ID | 参与者或入口 | 输入或前置条件 | 预期行为 | 失败语义 | 验收标准 |
|---|---|---|---|---|---|
| R1 | 文件预览 / `ConvertApi` docx→pdf | 默认配置；文档引用「宋体」或「SimSun」，本机无该字体 | 渲染使用替换映射中第一个实际可用的中文衬线体 | 不抛异常 | 单测断言 `getSubstitutes("宋体")` 含可用候选 |
| R2 | 同上 | 候选字体在本机一个都不存在 | 打 WARN 日志并继续转换，不抛异常 | 该条映射被跳过 | 单测断言不抛且映射为空 |
| R3 | 同上 | `font-substitutions` 为空 Map 且未配 `default-font-name` | 完全不触碰进程级 `FontSettings`，行为与改动前一致 | 无 | 单测断言 `apply` 返回 0 且替换表为空 |
| R4 | 应用启动 | `mango.fileproc.aspose.font-substitutions` / `default-font-name` 有值 | 启动时写入 Aspose `TableSubstitutionRule` 与 `DefaultFontSubstitutionRule` | 字体不可用只 WARN，不中断启动 | starter 单测断言替换表与默认字体值 |

## 4. 技术决定

| ID | 对应要求 | 接口/数据/权限/兼容性决定 | 影响路径 | 回滚方式 |
|---|---|---|---|---|
| D1 | R1,R2 | 用 Aspose 自带 `FontSettings#getSubstitutionSettings().getTableSubstitution().setSubstitutes(original, candidates...)` 做字体替换，不打包字体 | 仅 Aspose 渲染输出 | 配置置空即恢复原行为 |
| D2 | R1,R3,R4 | 映射走既有 `AsposeProperties`，前缀 `mango.fileproc.aspose.*`，新增 `font-substitutions`（默认 `defaultSubstitutes()`）与 `default-font-name`（默认空） | `AsposeProperties` → `AsposeFontSubstitutionInitializer` → `FontSettings` | 删除两个配置项即回到无替换 |
| D3 | R2 | 候选按 `AsposeFontAvailability.availableFontNames()` 过滤；该方法返回空集合视为「无法枚举」，此时保留全部候选而不误删映射 | 替换表内容 | 无需回滚，纯运行期判断 |
| D4 | R1,R3 | 初始化器独立于 `aspose-font-check-enabled`：关掉自检止血时替换仍生效；沿用现有 `AsposeFontFolderRegistrar` 的「留空不触碰进程级 FontSettings」约定 | 启动初始化顺序 | 移除 Bean |
| D5 | R1 | 不改 `FontSourceBase` 数组与 `SystemFontSource` 顺序，只改替换规则，避免影响宿主应用其他 Aspose 用法 | 无 | 无需回滚 |

### 4.1 三视角复核（`rules/14-decision-expert-review.md`）

- 事实与用户：Issue #1450 的现象是整页空白，用户期望「自动使用相近字体」。空白比「字体不对但能读」更差，因此替换默认开启符合用户预期。
- 技术与风险：Aspose 20.3 官方能力即 `TableSubstitutionRule` + `DefaultFontSubstitutionRule`，无需引入依赖或字体包；风险是替换后版式可能位移，这属于可接受退化，且通过配置可关闭。备选方案「容器内装字体」被否：需要改部署镜像与 fontconfig，跨环境不可控，且不解决用户自带字体文档的普遍问题。
- 验证与交付：真实 docx→pdf 转换依赖 license 与字体环境，CI 不可靠，故用可注入的 `FontSettings` 实例断言表内容与失败语义；真实渲染回归列为未验证项。
- 评审选择：AGENT_ONLY（用户未指定外部同行评审；改动为单模块配置+映射，无跨服务契约）。

## 5. 实施清单

| ID | 对应决定 | 顺序 | 改动路径 | 完成条件 |
|---|---|---|---|---|
| I1 | D1,D2,D3 | 1 | `mango/mango-infra/mango-infra-fileproc/mango-infra-fileproc-core/src/main/java/io/mango/infra/fileproc/aspose/AsposeFontSubstitutionRegistrar.java` | 默认映射、可用性过滤、WARN 继续、返回生效条数 |
| I2 | D2,D4 | 2 | `mango/mango-infra/mango-infra-fileproc/mango-infra-fileproc-starter/src/main/java/io/mango/infra/fileproc/aspose/starter/AsposeFontSubstitutionInitializer.java` | `InitializingBean` 启动写入，可注入 `FontSettings` |
| I3 | D2 | 3 | `.../aspose/starter/AsposeProperties.java` | 新增 `font-substitutions`、`default-font-name` 及语义 Javadoc |
| I4 | D2,D4 | 4 | `.../aspose/starter/AsposeAutoConfiguration.java` | 注册 `asposeFontSubstitutionInitializer` Bean |
| I5 | R1,R2,R3 | 5 | `.../core/src/test/java/io/mango/infra/fileproc/aspose/AsposeFontSubstitutionRegistrarTest.java` | 7 个用例覆盖映射/过滤/不可枚举/WARN/空配置 |
| I6 | R4 | 6 | `.../starter/src/test/java/io/mango/infra/fileproc/aspose/starter/AsposeFontSubstitutionInitializerTest.java` | 3 个用例覆盖默认生效/清空不生效/不可用不抛 |
| I7 | D2,D4 | 7 | `mango/mango-infra/mango-infra-fileproc/README.md` | §6.4 配置表、§6.4 说明、§8 初始化器、§11 排障同步 |

## 6. 验收映射与结果

| 要求 ID | 验证方式 | 命令或步骤 | 结果 | 证据 |
|---|---|---|---|---|
| R1 | 单元测试 | `cd mango && mvn -B -pl mango-infra/mango-infra-fileproc/mango-infra-fileproc-core,mango-infra/mango-infra-fileproc/mango-infra-fileproc-starter -am test -Dtest="io.mango.infra.fileproc.**" -Dsurefire.failIfNoSpecifiedTests=false` | PASS：core 74 tests（3 skipped 既有 IT）、starter 35 tests，Failures 0 / Errors 0；BUILD SUCCESS | `AsposeFontSubstitutionRegistrarTest.apply_registersSubstituteWhenCandidateIsAvailable`、`apply_picksOnlyFontsThatActuallyExist` |
| R2 | 单元测试 | 同上 | PASS | `apply_warnsButKeepsGoingWhenNoCandidateIsAvailable`、`apply_skipsUnavailableDefaultFontInsteadOfThrowing` |
| R3 | 单元测试 | 同上 | PASS | `apply_leavesSettingsUntouchedWhenNothingIsConfigured`、`AsposeFontSubstitutionInitializerTest.afterPropertiesSet_leavesSettingsUntouchedWhenSubstitutionsCleared` |
| R4 | 单元测试 + 代码检查 | 同上；`mvn -B -pl <两模块> checkstyle:check` | PASS：两个模块均 `You have 0 Checkstyle violations`，BUILD SUCCESS | 命令输出；`AsposeFontSubstitutionInitializerTest.afterPropertiesSet_appliesDefaultSubstitutesToFontsThatExist` |

环境：Node `22.23.1`（nvm），JDK 17，Aspose.Words 20.3，Maven reactor 根 `mango/pom.xml`。

## 7. 例外与剩余风险

- 未验证：没有跑真实 docx→pdf 转换回归（需要 Aspose license 与目标字体环境）；替换后版式位移（换行、字宽）未做像素级比对。
- 剩余风险：候选字体列表假设部署环境装有 Noto/Source Han/文泉驿中文字体之一；若一个都没有，则只打 WARN，文档仍可能缺字形——此时需要部署侧安装字体或通过 `mango.fileproc.aspose.font-substitutions` 指向本机实际字体。
- 剩余风险：`FontSettings.getDefaultInstance()` 是进程级单例，替换表对同 JVM 内其他 Aspose 用法同样生效；这是既定约定（与 `AsposeFontFolderRegistrar` 一致），回滚方式是把两个配置项置空。
- LibreOffice / kk 引擎路径未改动，其缺字体表现（方块字）与本次修复无关。
