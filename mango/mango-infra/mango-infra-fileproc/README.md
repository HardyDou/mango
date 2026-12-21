# Mango Infra Fileproc

## 1. 概览
`mango-infra-fileproc` 是 Mango 的文件渲染、格式转换、PDF 处理和 Aspose license 装载基础能力。它只处理输入流或本地路径，不保存文件、不判断业务权限、不管理租户。

核心能力：

- 模板渲染：TEXT、HTML、DOCX、XLSX 等输入渲染为目标格式。
- 格式转换：HTML/TEXT、Office/PDF、图片/PDF、PDF/图片、TIFF/PDF、PDF/OFD、DOCX/OFD、同格式透传。
- 文件压缩：图片按档位压缩；PDF 用 Ghostscript 重写结构并降采样图像，支持档位或目标大小，纯文字页保持矢量文字。
- PDF 操作：合并、加水印、结构压缩、压缩到目标大小。
- Aspose license 装载：Words、Cells、Slides、PDF、Imaging。
- LibreOffice/JODConverter Office 转 PDF。
- OFDRW 2.4.0 PDF 转 OFD，以及复用现有 Word 转 PDF 能力的 DOCX 转 OFD。

## 2. 功能清单

| 能力 | 常用入口 |
|------|----------|
| 模板模块需要把模板和变量渲染为文档 | Maven 依赖 / starter / Java API |
| 文件预览需要把 Office、PDF、图片等转换成预览引擎可处理的格式 | Maven 依赖 / starter / Java API |
| 业务后台需要压缩图片/PDF、合并 PDF、加水印或导出文档 | Maven 依赖 / starter / Java API |
| 平台模块需要统一 Aspose license 装载方式 | Maven 依赖 / starter / Java API |


## 3. 能力边界
- 不提供 HTTP 上传、下载、预览入口。
- 不保存转换结果到 `mango-file`。
- 不校验文件归属、租户、菜单、按钮或接口权限。
- 不替业务模块决定转换后的文件生命周期和清理策略。
- 不提供 PDF/OFD 数字签名、验签、证书、电子印章或密钥托管能力；数字签章由独立的 [`mango-infra-docsign`](../mango-infra-docsign/README.md) 提供，`mango-infra-crypto` 的 `ISignService` 是数据签名接口，不等同于文档签章。

## 4. 模块入口
子模块：

- `mango-infra-fileproc-api`：`FileCompressApi`、`RenderApi`、`ConvertApi`、`AsposeLicenseApi`、命令、枚举和 VO。
- `mango-infra-fileproc-core`：压缩器、渲染器、转换器、注册表、Ghostscript、Aspose 和 LibreOffice 适配。
- `mango-infra-fileproc-starter`：自动配置和配置属性。

命令边界：

- `ConvertCommand` 只描述 `sourceFormat`、`targetFormat`、输入流或源路径、目标路径、文件名和 options。
- `RenderCommand` 只描述渲染输入、变量、变量定义、目标格式和目标路径。
- `CompressFileCommand` 只描述文件名、内容类型、输入流、压缩档位和单文件目标大小。
- 这些命令都不包含文件中心 ID、存储位置、权限或租户信息。调用方必须先完成业务鉴权，再把输入交给 fileproc。

## 5. 接入方式
启用渲染、转换和 Aspose：

```xml
<dependency>
    <groupId>io.mango.infra.fileproc</groupId>
    <artifactId>mango-infra-fileproc-starter</artifactId>
</dependency>
```

只使用契约：

```xml
<dependency>
    <groupId>io.mango.infra.fileproc</groupId>
    <artifactId>mango-infra-fileproc-api</artifactId>
</dependency>
```

调用示例：

```java
ConvertResultVO result = convertApi.convert(ConvertCommand.builder()
        .sourceFormat(ConvertFormat.DOCX)
        .targetFormat(ConvertFormat.PDF)
        .sourcePath("/tmp/input.docx")
        .fileName("input.docx")
        .build());
```

```java
RenderResultVO result = renderApi.render(RenderCommand.builder()
        .sourceFormat(RenderFormat.HTML)
        .targetFormat(RenderFormat.PDF)
        .inputStream(templateStream)
        .fileName("contract.html")
        .variable("customerName", "Acme")
        .build());
```

```java
CompressFileResultVO result = fileCompressApi.compress(new CompressFileCommand(
        "scan.pdf",
        "application/pdf",
        inputStream,
        FileCompression.MEDIUM,
        5_000_000L));
```

## 6. 配置说明
### 6.1 文件压缩

前缀：`mango.fileproc.compress`。

| 配置项 | 默认值 | 含义 |
|--------|--------|------|
| `enabled` | `true` | 是否启用文件压缩自动配置。 |
| `ghostscript-path` | `gs` | Ghostscript 可执行文件路径；未配置时使用系统 PATH 中的 `gs`。 |
| `timeout-seconds` | `900` | 单次 Ghostscript 压缩超时时间，单位秒。 |

自动注册的压缩能力：

- `ImageFileCompressProvider`：支持 JPG、JPEG 和 PNG 图片压缩。
- `GhostscriptPdfFileCompressProvider`：调用 Ghostscript 重写 PDF 结构并降采样图像，适合扫描件 PDF；输入以流方式写入临时文件，纯文字页保持矢量文字，输出不变小时保留原文件。未安装 Ghostscript 时明确失败。

压缩档位（强度递增，强度越高体积越小、清晰度越低）：

| 档位 | 语义 |
|------|------|
| `NONE` | 不压缩。 |
| `LOW` | 轻度压缩，优先清晰度。 |
| `STANDARD` | 标准压缩。 |
| `MEDIUM` | 中度压缩，平衡清晰度与体积。 |
| `HIGH` | 强压缩，优先体积。 |
| `EXTREME` | 极限压缩，体积最小、清晰度最低。 |

`targetSizeBytes` 表示单个输入文件的目标大小，不表示批量任务或 ZIP 总大小。若文件已经小于等于目标大小，压缩器直接返回原内容。

### 6.2 渲染

前缀：`mango.fileproc.render`。

| 配置项 | 默认值 | 含义 |
|--------|--------|------|
| `enabled` | `true` | 是否启用渲染自动配置。 |
| `pdf-operations-enabled` | `true` | 是否启用 PDF 合并、水印、压缩等操作；关闭或缺少 `AsposeLicenseApi` 时使用 `UnsupportedRenderService`。 |

自动注册的渲染能力：

- `SameFormatRenderProvider`
- `HtmlToTextRenderProvider`
- `TextRenderProvider`
- `HtmlRenderProvider`
- `DocxRenderProvider`
- `OoxmlRenderProvider` for XLSX
- `AsposePdfRenderApi` for PDF 操作

### 6.3 转换

前缀：`mango.fileproc.convert`。

```yaml
mango:
  fileproc:
    convert:
      enabled: true
      html-to-text-enabled: true
      office-to-pdf-enabled: true
      aspose-word-to-pdf-enabled: true
      aspose-excel-to-pdf-enabled: true
      aspose-slide-to-pdf-enabled: true
      aspose-pdf-to-image-enabled: true
      aspose-imaging-enabled: true
      image-to-pdf-enabled: true
      pdf-to-image-enabled: true
      tiff-to-pdf-enabled: true
      pdf-to-ofd-enabled: true
      docx-to-ofd-enabled: true
      office-home:
      office-ports: [2001, 2002]
      office-task-execution-timeout: 300000
```

| 配置项 | 默认值 | 含义 |
|--------|--------|------|
| `enabled` | `true` | 是否启用转换自动配置。 |
| `html-to-text-enabled` | `true` | 注册 HTML 转文本转换器。 |
| `office-to-pdf-enabled` | `true` | 注册 LibreOffice/JODConverter Office 转 PDF，作为兜底引擎；仅在对应的 `aspose-*-to-pdf-enabled=false` 时被选中。 |
| `aspose-word-to-pdf-enabled` | `true` | 注册 Aspose Word 转 PDF，默认引擎（DOC/DOCX）。 |
| `aspose-excel-to-pdf-enabled` | `true` | 注册 Aspose Excel 转 PDF，默认引擎（XLS/XLSX）。 |
| `aspose-slide-to-pdf-enabled` | `true` | 注册 Aspose PPT 转 PDF，默认引擎（PPT/PPTX）。 |
| `aspose-font-check-enabled` | `true` | Aspose 字体与授权启动自检；至少启用一个 Aspose 转换器时才校验，全部关闭时跳过。字体缺失默认只告警，见 `mango.fileproc.aspose.font-check-fatal`。 |
| `aspose-pdf-to-image-enabled` | `true` | 注册 Aspose PDF 转图片。 |
| `aspose-imaging-enabled` | `true` | 注册 Aspose 图片格式转换。 |
| `image-to-pdf-enabled` | `true` | 注册 ImageIO/PDFBox 图片转 PDF 转换器，支持 PNG、JPG/JPEG，默认优先用于手机照片等图片合 PDF 场景。 |
| `pdf-to-image-enabled` | `true` | 注册 PDF 转图片转换器。 |
| `tiff-to-pdf-enabled` | `true` | 注册 TIFF 转 PDF 转换器。 |
| `pdf-to-ofd-enabled` | `true` | 注册基于 OFDRW Graphics2D 和 PDFBox 3 的 PDF 转 OFD 转换器。 |
| `docx-to-ofd-enabled` | `true` | 注册 DOCX 转 OFD 转换器；优先复用 Aspose Words 转 PDF，Aspose 未启用时复用 LibreOffice/JODConverter。 |
| `office-home` | 空 | Office 安装目录；为空时由 `LocalOfficeHomeResolver` 和 JODConverter 查找。 |
| `office-ports` | `[2001, 2002]` | LibreOffice 服务端口。 |
| `office-task-execution-timeout` | `300000` | Office 单任务超时时间，单位毫秒。 |

`LocalOfficeHomeResolver` 会尝试常见安装目录，包括项目目录下的 `LibreOfficePortable`、Linux 的 LibreOffice 目录和 OpenOffice 目录。

#### 转换引擎选型

同一份 `履约保函模板(3).docx`（379 段、9 张表）实测：

| 引擎 | 页数 | 与 WPS 版式一致性 | 单文档耗时 |
|------|------|------------------|-----------|
| WPS（业务基准） | 12 页、31 行、行高 23.23pt | — | — |
| Aspose 20.3 | 12 页、31 行、行高 23.23pt | 一致 | 86ms |
| LibreOffice 24.2 | 11 页、39 行、行高 18.37pt | 明显偏移 | 632ms |
| LibreOffice 26.2 | 13 页 | 偏移 | — |

因此默认引擎是 Aspose：`doc/docx` 走 `AsposeWordToPdfConvertProvider`（`@Order(5)`）、`xls/xlsx` 走 `AsposeExcelToPdfConvertProvider`（`@Order(6)`）、`ppt/pptx` 走 `AsposeSlideToPdfConvertProvider`（`@Order(7)`）。LibreOffice（`OfficeToPdfConvertProvider`，`@Order(30)`）排在全部 Aspose 转换器之后，是兜底引擎：只有对应的 `aspose-*-to-pdf-enabled=false`（无授权、字体环境不满足、或需要 LO 的特定格式）时才会被选中。

每次转换会打一行引擎日志（如 `使用 aspose-words 引擎转换文件 xxx.docx：DOCX -> PDF`），排查「实际用了哪个引擎」看这一行即可。

中文字体依赖：Aspose 需要 `SimSun`、`SimHei`、`KaiTi`、`FangSong`、`Microsoft YaHei` 才能正确渲染中文；缺字体会静默输出方块字，所以启动期做自检（见 §6.4）。授权方面，仓内 `aspose/license.xml` 为 `SubscriptionExpiry 20200403` 的 20.3 授权，升级 Aspose 版本必须重新授权，因此 `mango-infra-fileproc-core/pom.xml` 锁定 20.3。

OFD 转换使用 Apache-2.0 的 OFDRW 2.4.0。Mango 直接使用 `ofdrw-graphics2d`，并用仓内 PDFBox 3 渲染页面，避免 OFDRW `ofdrw-converter` 2.4.0 所依赖 PDFBox 2 与 Mango PDFBox 3 的二进制冲突。

PDF/DOCX 中的表格、图片、可见印章和已有签名外观会作为页面视觉内容进入 OFD。PDF 交互式表单、PDF 数字签名、证书链和签名有效性不会转换为 OFD 原生表单或 OFD 签章对象；需要可验签的 OFD 电子印章时，应由独立文档签章能力在转换后生成，不能把视觉印章当作数字签名。

### 6.4 Aspose

前缀：`mango.fileproc.aspose`。

| 配置项 | 默认值 | 含义 |
|--------|--------|------|
| `enabled` | `true` | 是否启用 Aspose 自动配置。 |
| `license-location` | `classpath:/aspose/license.xml` | 通用 license 位置，支持 classpath、文件路径或目录。 |
| `words-license-location` | 空 | Aspose.Words license，空时回退到通用位置。 |
| `cells-license-location` | 空 | Aspose.Cells license，空时回退到通用位置。 |
| `slides-license-location` | 空 | Aspose.Slides license，空时回退到通用位置。 |
| `pdf-license-location` | 空 | Aspose.PDF license，空时回退到通用位置。 |
| `imaging-license-location` | 空 | Aspose.Imaging license，空时回退到通用位置。 |
| `fonts-folders` | 空 | 额外字体目录，追加到 Aspose.Words 现有字体来源之后（不替换系统字体来源）；注册不依赖自检开关。 |
| `font-substitutions` | 中文常见字体映射 | 缺失字体 → 本机相近可用字体（按优先级）；候选按本机实际可用字体择一，全部不可用时只打 WARN 并继续转换。置为空 Map 即关闭替换。 |
| `default-font-name` | 空 | 替换表也没命中时使用的默认字体；空表示不设置。配置的字体不可用时跳过并打 WARN。 |
| `font-check-fatal` | `false` | 字体缺失时是否中断启动。默认 `false`（只打 ERROR），置 `true` 才 fail-fast。 |

默认 license 文件位置是 `mango-infra-fileproc-core/src/main/resources/aspose/license.xml`。资源目录下还有单独 README 说明 license 资产。

启动自检（`mango.fileproc.convert.aspose-font-check-enabled=true` 且至少启用一个 Aspose 转换器时执行）：

- 字体：期望 `SimSun`、`SimHei`、`KaiTi`、`FangSong`、`Microsoft YaHei` 可见。缺失时**默认只打 ERROR**（列出缺失清单与补救方式）并继续启动——缺字体是渲染质量问题，不该把「字体不好看」升级成「应用起不来」；需要启动期拦住时设 `mango.fileproc.aspose.font-check-fatal=true`。断言只用拉丁名：中文族名（如「宋体」）Aspose 本身不可见，由内置映射表解析到 `SimSun`，所以不要把中文族名写进配置或断言。
- 字体目录：`fonts-folders` 只做追加（内部取现有 `FontSourceBase` 数组后加 `FolderFontSource` 再写回），不会调用 `setFontsFolders` 替换全部来源；按绝对路径去重，重复调用不会重复追加；留空时完全不触碰进程级 `FontSettings`，避免影响宿主应用里其他 Aspose 用法。注册由 `AsposeFontFolderRegistrar` 独立完成，**不受** `aspose-font-check-enabled` 影响——关掉自检止血时字体目录仍然生效。
- 字体替换：`font-substitutions` 默认覆盖 `宋体/SimSun`、`新宋体/NSimSun`、`仿宋/FangSong`、`楷体/KaiTi`、`黑体/SimHei`、`微软雅黑/Microsoft YaHei`，候选是 Noto/Source Han/文泉驿系列的中文衬线与无衬线体；写入的是 `FontSettings#getSubstitutionSettings()` 的 `TableSubstitutionRule`，`default-font-name` 只作为替换表未命中时的兜底。候选全部不可用时打 WARN 并继续转换（不再输出整页空白，但缺少字形的字体仍可能退化）；`font-substitutions` 为空且未配 `default-font-name` 时完全不触碰进程级 `FontSettings`，行为与未接入替换时一致。注册由 `AsposeFontSubstitutionInitializer` 完成，同样**不受** `aspose-font-check-enabled` 影响。替换只影响渲染，不改变 `FontSourceBase` 顺序与系统字体来源语义。
- 授权：对每个已启用的产品应用 License 并确认可加载，失败即启动失败（这是配置错误），信息里带产品名。「订阅期过期但在该版本发布日之后仍可用」的情况 Aspose 不抛异常，自检覆盖不到，因此依赖 20.3 版本锁定。
- 只装配 license bean 而没有启用任何 Aspose 转换器的应用不会被校验；需要显式跳过时设 `mango.fileproc.convert.aspose-font-check-enabled=false`（字体目录注册不受影响）。

## 7. API 与扩展
公开 API：

- `RenderApi`：`render()`、`supportedFormats()`、`mergePdf()`、`addPdfWatermark()`、`compressPdf()`、`compressPdfToTarget()`。
- `ConvertApi`：`canConvert()`、`convert()`、`supportedConversions()`。
- `FileCompressApi`：`supports()`、`compress()`。
- `AsposeLicenseApi`：按 Aspose 产品装载 license。

格式枚举：

- `ConvertFormat`：TEXT、HTML、DOC、DOCX、XLS、XLSX、PPT、PPTX、PDF、OFD、PNG、JPEG、TIFF、ZIP。
- `RenderFormat`：TEXT、HTML、DOCX、XLSX、PDF、OFD、PNG、JPEG、ZIP。

扩展方式：

- 新增转换器实现 `IConvertProvider`，注册为 Spring Bean 后进入 `ConvertRegistry`。
- 新增渲染器实现 `IRenderProvider`，注册为 Spring Bean 后进入 `RenderRegistry`。
- 新增压缩器实现 `IFileCompressProvider`，注册为 Spring Bean 后进入 `FileCompressApi`。
- 替换默认能力时提供同名或同类型 Bean，自动配置使用 `@ConditionalOnMissingBean`。

## 8. 数据与初始化
本模块无独立数据库、migration、菜单和默认业务数据。

初始化来自 Spring Boot 自动配置：

- `AsposeAutoConfiguration`
- `FileCompressAutoConfiguration`
- `ConvertAutoConfiguration`
- `RenderAutoConfiguration`

启动时另有两个初始化器实现 `InitializingBean`，都在 `AsposeAutoConfiguration` 装配后执行，无数据库写入、无外部副作用（详见 §6.4）：

- `AsposeFontInitializer`：字体与授权启动自检，字体缺失默认只告警，授权不可用即中断启动。
- `AsposeFontFolderRegistrar`：把 `mango.fileproc.aspose.fonts-folders` 追加到现有字体来源，留空时不触碰进程级 `FontSettings`。
- `AsposeFontSubstitutionInitializer`：把 `mango.fileproc.aspose.font-substitutions` 与 `default-font-name` 写入字体替换表，同样留空时不触碰进程级 `FontSettings`。

fileproc 是纯 infra 依赖库，不在自身声明 `META-INF/mango/module.properties`；`/fileproc` 等访问路径由实际提供 HTTP 入口的平台或业务模块注册。

## 9. 管理入口
本模块没有菜单和权限码。

调用方必须在调用前完成：

- 文件或模板归属校验。
- 租户隔离校验。
- 下载、预览、导出或生成文件的业务权限校验。
- 输出文件是否写回 `mango-file` 的生命周期决策。

## 10. 快速开始
1. 业务模块先按自己的权限和租户规则读取源文件或模板。
2. 根据文件类型选择 `RenderApi` 或 `ConvertApi`。
3. 传入 `InputStream` 或本地 `sourcePath`，并设置 `sourceFormat`、`targetFormat`、`fileName`。
4. 验证返回的 `contentType`、文件名、输出流或目标路径。
5. 如果需要进入文件中心，再调用 `mango-file` 保存转换结果并建立业务关系。

## 11. 问题排查
- Office 转 PDF 失败：检查 `office-home`、`office-ports`、LibreOffice 安装路径和进程权限。
- Aspose 输出有水印或限制：检查 `mango.fileproc.aspose.*-license-location` 和 license 是否匹配产品。
- docx 转 PDF 出现整页空白：文档引用了本机没有的中文商业字体。看启动日志的 `Aspose 字体替换已生效` 与 `Aspose 字体替换：xxx 的候选字体 ... 都不可用` 两条：前者说明替换表已挂上，后者说明本机连候选字体都没有，需要安装候选字体或把 `mango.fileproc.aspose.font-substitutions` 指到本机实际安装的字体。
- PDF/OFD 或 DOCX/OFD 失败：检查 `pdf-to-ofd-enabled`、`docx-to-ofd-enabled`，以及 DOCX 转 PDF 所需的 Aspose 或 LibreOffice 能力。
- OFD 中印章可见但无法验签：当前转换只保留页面外观，不生成 OFD 数字签章。
- PDF 操作提示不支持：检查 `mango.fileproc.render.pdf-operations-enabled` 和 `AsposeLicenseApi` 是否存在。
- 转换结果未写入文件中心：这是调用方职责，需要用 `mango-file` 另行保存。
- 多租户文件被串用：fileproc 不识别租户，调用前必须由业务模块校验。

## 12. 相关文档
- [后端模块规范](../../../mango-pmo/rules/backend/05-module.md)
- [能力说明维护规范](../../../mango-pmo/rules/08-capability-docs.md)
- [AI 编码红线](../../../mango-pmo/rules/03-ai-coding-redlines.md)

## 13. 补充资料
- [能力地图](../../../mango-docs/capabilities/README.md)
- [Aspose license 说明](./mango-infra-fileproc-core/src/main/resources/aspose/README.md)
- [Mango File Preview](../../mango-platform/mango-file-preview/README.md)

### 字体自检与替换表的判定边界

启动自检只把「替换表也覆盖不到」的缺失字体判为问题（ERROR）；被 `mango.fileproc.aspose.font-substitutions` 映射到本机可用字体的缺失字体（如 SimSun/SimHei/KaiTi/FangSong → Noto/文泉驿）按已覆盖处理，日志为 INFO。`font-check-fatal=true` 时仅对未覆盖的字体中止启动。
