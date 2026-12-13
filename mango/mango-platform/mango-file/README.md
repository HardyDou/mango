# Mango File 使用说明

> **场景 / 路径：** `上传 -> fileId -> 业务表保存 -> File API/Preview 按 fileId 读取`。
>
> **边界 / 源码：** 业务表不保存 `previewUrl`、`downloadUrl` 或对象存储地址；权限、租户和转换失败先查文件状态。入口为 [`FileRecordEntity.java`](mango-file-core/src/main/java/io/mango/file/core/entity/FileRecordEntity.java)。先看“3.0”，再看“4. 前端接入”和“13. 问题排查”。

`mango-file` 是 Mango 的文件中心。业务系统用它统一处理上传、文件记录、下载、预览、逻辑目录、存储配置、上传策略、秒传和分片上传。

业务模块只保存 `fileId` 或自己的附件关联关系，不保存 bucket、objectName、对象存储地址、预签名 URL、下载 URL 或预览 URL。访问地址由文件中心按当前配置实时生成。

## 1. 概览

`mango-file` 对业务开发者提供一个黑盒文件能力：

- 前端上传文件，拿到 `fileId`。
- 业务表保存 `fileId` 或附件关系。
- 详情页按 `fileId` 回显文件名、大小、预览和下载入口。
- 后端生成文件时，通过 `FileApi.save()` 写入文件中心。
- 管理员在文件中心配置存储、大小限制、扩展名、秒传、直传、预览和归档策略。

不属于 `mango-file` 的能力：Office/PDF 转换、OCR、在线编辑、模板渲染。文档预览和文件加工分别看 `mango-file-preview`、`mango-infra-fileproc`。

文件服务为文档预览提供底层文件能力：文件设置中的 `previewMaxSize`（默认 200 MiB）由管理后台维护并供
`mango-file-preview` 查询，预览产物使用新的文件记录保存，源文件记录保持不可变。业务代码仍通过 `fileId`
读取源文件，不直接下载或持久化 URL；预览入口、任务状态和 PDF.js 页面由 `mango-file-preview` 负责。

## 2. 功能清单

| 能力 | 用途 | 常用入口 |
|------|------|----------|
| 单文件上传 | 上传附件、图片、合同、凭证等文件 | `POST /file/files` |
| 批量上传 | 一次上传多个小文件 | `POST /file/files/batch` |
| 文件记录 | 查询文件列表、详情、业务标记和状态 | `GET /file/files/page`、`GET /file/files/detail` |
| 编辑文件信息 | 修改文件名、用途、访问级别、业务标记和逻辑目录，不改变文件内容 | `PUT /file/files` |
| 替换文件内容 | 保留 `fileId` 和业务引用，用新上传内容替换当前物理文件并同步文件信息 | `POST /file/files/replace` |
| 下载 | 按 `fileId` 下载当前账号有权访问的文件 | `GET /file/files/download`、`FileApi.download()` |
| 跨系统匿名下载 | 把文件信息返回的 `publicUrl` 交给外部系统直接下载 | `GET /file/files/public-download` |
| 预览元数据 | 获取原始内容预览地址、下载地址和存储公开访问元数据 | `GET /file/files/preview` |
| 后端保存文件 | 后端生成 PDF、Excel、归档包后写入文件中心 | `FileApi.save(SaveFileCommand)` |
| 后端打包文件 | 按目录结构清单把多个已存在文件打成 ZIP，并保存为新文件记录 | `POST /file/files/package`、`FileApi.packageFiles(FilePackageCommand)` |
| 后端合并 PDF | 把多个已存在图片、PDF、Word 文件按顺序合并为一个 PDF，并保存为新文件记录 | `POST /file/files/merge-pdf`、`FileApi.mergeToPdf(FileMergePdfCommand)` |
| 秒传 | 相同文件命中后不再上传文件内容 | `POST /file/files/uploads` |
| 分片上传 | 大文件按会话和分片上传 | `/file/files/uploads/**` |
| 逻辑目录 | 管理文件中心目录树 | `/file/directories/**` |
| 存储配置 | 配置本地、MinIO、S3、OSS、COS、七牛等存储 | `/file/storage-configs/**` |
| 文件配置 | 配置大小、扩展名、MIME、秒传、直传、访问、预览、归档策略 | `GET/PUT /file/settings` |
| 预置文件资产 | 在 Bootstrap 中把业务 Jar 内或外部资产根目录中的二进制写入当前环境文件存储，并生成稳定 `fileId` | `FILE_ASSET` Resource |

下载入口支持图片/PDF 下载副本压缩。压缩只影响本次下载或 ZIP 内条目内容，不覆盖原始文件记录。

## 3. 后端接入

### 3.0 权限边界

文件中心把基础文件访问入口和文件管理动作分开处理：

| 场景 | 访问模式 | 是否需要为角色/用户单独配置 |
|------|----------|------------------------------|
| 文件详情、预览元数据、下载、上传、批量、秒传、分片、打包、合并 | `LOGIN` | 不需要。所有已登录用户默认可调用。 |
| 查询返回的预览/下载链接 | 存储安全签名 | `previewUrl`、`downloadUrl` 可直接使用并支持跨域，默认有效期 24 小时。 |
| 跨系统匿名下载 | `PUBLIC` + 票据 | 不需要配置权限码或角色。链接由文件信息查询签发，票据自带有效期，见 3.3。 |
| 文件运行时配置读取 | `LOGIN` | 不需要。上传/预览组件可读取当前租户限制和策略。 |
| 文件列表、归档、删除 | `PERMISSION` | 需要。按菜单、按钮和角色授权。 |
| 编辑文件信息、替换文件内容 | `PERMISSION` | 需要。分别使用 `file:files:edit` 和 `file:files:replace`。 |
| 存储配置、文件配置保存、目录维护 | `PERMISSION` | 需要。只给文件管理员或平台管理员。 |

`LOGIN` 只表示登录用户可以进入文件基础接口，不表示可以读取任意文件。`mango-file` 在 `FileApi.get()`、`preview()`、`download()` 和预览链路中继续按当前 `tenantId` 查询可见文件，归档、删除或跨租户文件不会返回。

`file:files:edit` 和 `file:files:replace` 随文件管理菜单的 `apiCodes` 声明，平台管理员角色默认获得；已有环境升级后需要通过资源声明同步（菜单版本 3）刷新权限码，未授予该菜单的角色仍不会看到编辑入口。

业务使用时不需要给每个角色、每个用户配置 `file:files:query`、`file:files:upload`、`file:files:download` 或 `file:settings:query`。文件分页、详情、上传结果和预览查询都会直接返回可使用的 `previewUrl`、`downloadUrl`；DIRECT 模式沿用存储适配器的跨域安全签名策略，默认有效期 86400 秒，过期后重新查询即可获得新链接。归档、删除文件以及管理配置仍需要对应权限码。

### 3.1 开发依赖

只保存前端返回的 `fileId` 时，业务后端可以不依赖 `mango-file`，业务表保存自己的附件关系即可：

```text
business_id / file_id / purpose / sort
```

业务后端需要查询、下载或保存后端生成文件时，依赖 API 契约：

```xml
<dependency>
    <groupId>io.mango.platform.file</groupId>
    <artifactId>mango-file-api</artifactId>
</dependency>
```

常用 Java API：

文件模块业务码统一从 `io.mango.file.api.enums.FileCode` 导入。项目按新版本整体发布，不保留旧的 `io.mango.file.api.FileCode` 包路径；错误码常量、数值和消息未改变。

| API | 用途 |
|-----|------|
| `FileApi.page(FileRecordPageQuery)` | 分页查询文件记录。 |
| `FileApi.get(Long id)` | 查询文件详情。 |
| `FileApi.preview(Long id)` | 获取预览元数据。 |
| `FileApi.download(Long id)` | 读取文件流。 |
| `FileApi.download(Long id, String compression, Long perFileTargetSizeBytes)` | 读取文件流，可对图片/PDF 返回压缩后的下载副本。 |
| `FileApi.downloadTo(Long id, Path directory)` | 下载文件到指定目录。 |
| `FileApi.save(SaveFileCommand)` | 保存后端生成的文件。 |
| `FileApi.packageFiles(FilePackageCommand)` | 按目录结构清单生成 ZIP 并保存为新文件记录。 |
| `FileApi.packageFilesWithSizeControl(FilePackageSizeControlCommand)` | 生成单个 ZIP，按自动或手动模式控制 PDF/图片大小并返回实际结果。 |
| `FileApi.mergeToPdf(FileMergePdfCommand)` | 按文件清单顺序生成 PDF 并保存为新文件记录。 |
| `FileApi.archive(FileArchiveCommand)` | 归档文件记录。 |

保存后端生成文件：

```java
SaveFileCommand command = new SaveFileCommand();
command.setInputStream(inputStream);
command.setFileName("invoice.pdf");
command.setFileSize(fileSize);
command.setContentType("application/pdf");
command.setPurpose("invoice");
command.setAccessLevel("PRIVATE");
command.setBizType("INVOICE");
command.setBizId(invoiceId.toString());

FileRecordVO file = fileApi.save(command).getData();
Long fileId = file.getId();
```

按目录结构打包已存在文件：

```java
FilePackageCommand command = new FilePackageCommand();
command.setFileName("contract-materials.zip");
command.setPurpose("contract-material-package");
command.setAccessLevel("PRIVATE");
command.setBizType("CONTRACT_MATERIAL_PACKAGE");
command.setBizId(contractId.toString());
command.setEntries(List.of(
        new FilePackageEntryCommand(fileId1, "01_签约资料/${fileName}"),
        new FilePackageEntryCommand(fileId2, "01_签约资料/企业资料/${fileName}"),
        new FilePackageEntryCommand(fileId3, "02_资料清单/配置的资料清单.xlsx")
));

FileRecordVO zipFile = fileApi.packageFiles(command).getData();
Long zipFileId = zipFile.getId();
```

打包入口会复用文件中心的可见性、下载和保存规则。`entries.path` 是 ZIP 内部相对路径，禁止空路径、目录项、绝对路径、`..` 路径穿越和重复路径；生成的 ZIP 会写入当前存储层，并返回新的 `FileRecordVO`。

按清单顺序合并生成 PDF：

```java
FileMergePdfCommand command = new FileMergePdfCommand();
command.setFileName("contract-materials.pdf");
command.setPurpose("contract-material-pdf");
command.setAccessLevel("PRIVATE");
command.setBizType("CONTRACT_MATERIAL_PDF");
command.setBizId(contractId.toString());
command.setTargetFormat("PDF");
command.setEntries(List.of(
        new FileMergePdfEntryCommand(photoFileId, "现场照片"),
        new FileMergePdfEntryCommand(contractPdfFileId, "合同正文"),
        new FileMergePdfEntryCommand(wordFileId, "补充说明")
));

FileRecordVO pdfFile = fileApi.mergeToPdf(command).getData();
Long pdfFileId = pdfFile.getId();
```

PDF 合并入口会复用文件中心的可见性、下载和保存规则。源文件必须是当前租户可见且已完成的文件，首期支持 PDF、JPG/JPEG、PNG、TIFF、DOC、DOCX，输出目标格式仅支持 `PDF`。图片和 Word 会先通过 `mango-infra-fileproc` 转为 PDF，再与原 PDF 按 `entries` 顺序合并；不支持格式、转换失败或合并失败时不会生成半成品文件记录。

打包入口支持对 ZIP 内图片/PDF 条目做下载压缩。顶层参数作为默认值，entry 参数可覆盖当前文件：

| 参数 | 位置 | 含义 |
|------|------|------|
| `compression` | 顶层或 entry | 压缩档位：`NONE`、`LOW`、`MEDIUM`、`HIGH`。entry 为空时使用顶层默认值。 |
| `perFileTargetSizeBytes` | 顶层 | ZIP 内每个可压缩文件的默认目标大小，单位字节，不表示 ZIP 总大小。 |
| `targetSizeBytes` | entry | 当前文件的目标大小，覆盖顶层 `perFileTargetSizeBytes`。 |

示例：

```java
command.setCompression("MEDIUM");
command.setPerFileTargetSizeBytes(5_000_000L);

FilePackageEntryCommand image = new FilePackageEntryCommand(imageFileId, "图片/${fileName}");
image.setCompression("HIGH");
image.setTargetSizeBytes(2_000_000L);

FilePackageEntryCommand original = new FilePackageEntryCommand(wordFileId, "原件/${fileName}");
original.setCompression("NONE");
```

当前仅图片和 PDF 会被压缩；Word、PPT、Excel 等其它文件会按原内容写入 ZIP。需要 Office 转 PDF 后再压缩时，应先使用 `mango-infra-fileproc` 转换能力生成 PDF，再通过文件中心保存或下载。

需要控制最终 ZIP 大小时，使用独立的大小控制入口。该入口始终只生成一个 ZIP，不拆包；无法达到目标时仍保存当前结果，并通过 `FilePackageResultVO` 返回实际大小和原因。

自动模式由服务端按可压缩文件的当前大小比例分配目标。大文件承担更多绝对压缩量；某个文件无法继续缩小时，它未完成的额度会按比例重新分配给其它可压缩文件。每轮都以真实 ZIP 字节数重新判断：

```java
FilePackageSizeControlCommand command = new FilePackageSizeControlCommand();
command.setFileName("contract-materials.zip");
command.setSizeControlMode(FilePackageSizeControlMode.AUTO);
command.setMaxPackageSizeBytes(5L * 1024 * 1024);
command.setCompression("MEDIUM");
command.setEntries(List.of(
        new FilePackageEntryCommand(pdfFileId, "PDF/${fileName}"),
        new FilePackageEntryCommand(imageFileId, "图片/${fileName}"),
        new FilePackageEntryCommand(excelFileId, "表格/${fileName}")
));

FilePackageResultVO result = fileApi.packageFilesWithSizeControl(command).getData();
boolean reached = Boolean.TRUE.equals(result.getPackageTargetAchieved());
long actualSize = result.getActualPackageSizeBytes();
```

手动模式只执行每个 entry 自己声明的目标，不会为了满足可选的 ZIP 总目标而补压缩其它文件：

```java
FilePackageEntryCommand pdf = new FilePackageEntryCommand(pdfFileId, "PDF/${fileName}");
pdf.setTargetSizeBytes(2L * 1024 * 1024);

FilePackageEntryCommand image = new FilePackageEntryCommand(imageFileId, "图片/${fileName}");
image.setTargetSizeBytes(1L * 1024 * 1024);

FilePackageSizeControlCommand command = new FilePackageSizeControlCommand();
command.setFileName("contract-materials.zip");
command.setSizeControlMode(FilePackageSizeControlMode.MANUAL);
command.setMaxPackageSizeBytes(5L * 1024 * 1024); // 可选，仅用于结果判断
command.setCompression("MEDIUM");
command.setEntries(List.of(pdf, image));

FilePackageResultVO result = fileApi.packageFilesWithSizeControl(command).getData();
```

两种模式都遵守以下边界：

- entry 的 `compression=NONE` 是硬约束，文件始终保持原样。
- 只有 `FileCompressApi.supports()` 支持的 PDF、JPG/JPEG、PNG 等格式参与压缩。
- DOC、DOCX、XLS、XLSX、PPT、PPTX、ZIP 等不受支持格式保持原样。
- `packageTargetAchieved=false` 或条目 `targetAchieved=false` 是正常结果，不表示接口失败。
- `FilePackageResultVO.entries` 返回每个文件的原始大小、输出大小、目标、是否实际压缩和处理说明。

AUTO 模式要求 `maxPackageSizeBytes`；AUTO 中 entry 的 `targetSizeBytes` 不参与比例分配。MANUAL 模式使用 entry 的 `targetSizeBytes`，未设置目标的 entry 保持原样。顶层或 entry 的压缩档位仍按 entry 覆盖顶层解析；有效档位为 `NONE` 时不调用压缩组件。

`entries.path` 支持变量，业务不需要为了拼 ZIP 路径额外查询文件名；文件服务在读取源文件记录时会替换变量，然后再做路径安全校验。当前支持的变量：

| 变量 | 含义 | 示例 |
|------|------|------|
| `${fileName}` | 源文件记录里的文件名，也就是文件上传或保存时进入文件中心的 `fileName` | `01_签约资料/${fileName}` |

未在上表登记的变量不会被替换，业务不要传 `${fileId}`、`${fileExt}`、`${bizId}` 等未定义变量。

`entries.path` 支持多级嵌套目录，不需要单独传目录项；ZIP 会按路径自动形成目录结构。例如：

```text
项目名称+被保人名称+业务金额.zip
├── 01_签约资料
│   ├── 业务申请书.pdf
│   └── 企业资料
│       └── 营业执照.pdf
├── 02_资料清单
│   └── 配置的资料清单.xlsx
└── 04_反合作资料
    └── 合同
        └── 反合作合同.pdf
```

下载文件到工作目录：

```java
Path localFile = fileApi.downloadTo(fileId, workDirectory);
```

HTTP 单文件下载压缩：

```http
GET /file/files/download?id=123&compression=MEDIUM&perFileTargetSizeBytes=5000000
```

`perFileTargetSizeBytes` 在单文件下载中表示当前文件目标大小；在打包下载中表示 ZIP 内每个可压缩文件的默认目标大小。

### 3.2 部署依赖

提供文件服务的应用引入 `mango-file-starter`：

```xml
<dependency>
    <groupId>io.mango.platform.file</groupId>
    <artifactId>mango-file-starter</artifactId>
</dependency>
```

远程调用独立文件服务的应用引入 `mango-file-starter-remote`：

富文本远程图片导入使用 `POST /file/files/import-image`。服务端固定按 `purpose=image`、`accessLevel=PRIVATE` 复用现有文件保存链路，不新增数据表，也不保存请求 URL。导入仅允许 HTTP/HTTPS，默认端口 80/443；每次跳转重新做 DNS/IP 地址校验并禁止 loopback、link-local、site-local、multicast、metadata、保留网段和 IP literal，禁止转发 Cookie、Authorization、Referer 等调用方凭据。响应需同时满足图片 MIME 与 PNG/JPEG/GIF/WebP magic 校验，默认最大 10 MiB、最多 3 次跳转。

```xml
<dependency>
    <groupId>io.mango.platform.file</groupId>
    <artifactId>mango-file-starter-remote</artifactId>
</dependency>
```

`mango-file-starter-remote` 提供 `FileFeignClient`，服务名 `mango-file`，路径 `/file/files`。它覆盖文件记录、上传、详情、预览、下载和归档能力；存储配置、文件配置、目录管理是文件服务侧管理能力。

### 3.3 跨系统匿名下载

文件分页、详情、上传结果返回的每个 `FileRecordVO` 都带 `publicUrl`，用于把文件交给没有 Mango 登录态的第三方系统下载。地址形如：

```
{public-base-url}/file/files/public-download?token={票据}
```

票据是服务端用 `mango.file.public-url.secret` 派生的 AES-256-GCM 密文，载荷包含 `fileId`、`tenantId`、过期时间毫秒值与随机数。默认有效期 900 秒，可通过 `expire-seconds` 调整，上限 86400 秒；每次查询文件信息重新签发，因此链接会刷新，也不需要落库或清理。

| 事实 | 说明 |
|------|------|
| 匿名访问 | 端点声明 `PUBLIC`，不需要登录态、权限码或 API Key。 |
| 票据即凭据 | 票据不绑定用户，任何持有者在有效期内都能下载；因此地址等同于短期访问授权，只应下发给可信系统，不要贴到公开页面或日志里。 |
| 不可篡改 | 密文中的 `fileId` 受认证标签保护，改一个字节即失效，无法把链接改成别的文件。 |
| 不可读 | 外部系统拿到地址也读不出 `fileId` 与租户，不能据此枚举其它文件。 |
| 失效统一 404 | 票据缺失、格式错误、版本或密钥标识不符、认证失败、过期、文件已归档/删除、租户不符，一律返回 `404` 与 `file.not.found`，不区分具体原因。 |
| 可重放 | 有效期内可重复下载；需要一次性下载不属于本期范围。 |
| 密钥管理 | `secret` 为 Base64 编码的 32 字节密钥，按环境独立配置；轮换后此前签发的链接立即失效。未配置 `secret` 时不签发地址（`publicUrl` 为 `null`），端点一律返回 404。 |
| 日志 | 服务端不记录票据明文；出问题时用文件 `id` 和签发时间排查。 |
| 限流 | 端点可被无凭据访问，应在网关按来源 IP 限流。 |
| 响应头 | 下载响应带 `Content-Disposition: attachment` 与 `Cache-Control: no-store`。 |

## 4. 前端接入

前端包是 `@mango/file`。它有两类入口：

| 入口 | 适用范围 | 说明 |
|------|----------|------|
| `@mango/file/admin-pages` | Admin Pages | Mango 管理后台配套页面：文件管理、存储配置、文件配置。 |
| `MUpload`、`FilePreviewPanel` | 业务可复用组件 | 可放在业务表单、详情页、工作流表单里。 |

### 4.1 注册文件管理页面

后台应用需要文件中心管理页时注册：

```ts
import { registerMangoFileAdminPages } from '@mango/file/admin-pages';

registerMangoFileAdminPages();
```

页面 key：

| 管理页 | 页面 key | 用途 |
|--------|----------|------|
| 文件管理 | `file/files/index` | 文件列表、上传、下载、归档、删除、目录树。 |
| 存储配置 | `file/storage-configs/index` | 存储分页、详情、新增、编辑、测试、设为默认。 |
| 文件配置 | `file/settings/index` | 上传限制、秒传、直传、访问、预览、归档策略。 |

这些页面是 Admin Shell / Admin Pages 配套插件，不是官网、营销站或 C 端页面组件。

### 4.2 业务表单上传

```vue
<script setup lang="ts">
import { ref } from 'vue';
import '@mango/file/style.css';
import { MUpload } from '@mango/file';

const attachmentIds = ref<string[]>([]);
</script>

<template>
  <MUpload
    v-model="attachmentIds"
    value-type="id"
    :count="5"
    fmt="pdf,doc,docx,png,jpg"
    size="20MB"
    purpose="attachment"
    access-level="PRIVATE"
    biz-type="contract"
    :biz-id="contractId"
  />
</template>
```

`value-type` 决定业务表单拿到什么：

| `value-type` | 返回值 | 适用场景 |
|--------------|--------|----------|
| `id` | 文件记录 ID | 业务表保存附件关系，最常用。 |
| `token` | `mango-file:<id>` | 一个字段需要区分文件来源时使用。 |
| `record` | `FileRecordEntity` | 上传后立刻展示文件名、大小、URL 等信息。 |

`fmt`、`size`、`sizes` 是前端提前拦截。最终限制以 `GET /file/settings` 返回的 `maxSize`、扩展名和 MIME 配置为准。

### 4.3 详情页预览

```vue
<script setup lang="ts">
import '@mango/file/style.css';
import { FilePreviewPanel } from '@mango/file';
</script>

<template>
  <FilePreviewPanel :file-id="fileId" />
</template>
```

常用 props：

| Prop | 说明 |
|------|------|
| `fileId` | 文件 ID 或 `mango-file:<id>`。 |
| `file` | 已加载的文件引用。 |
| `preview` | 已加载的预览对象；传入后不再请求 `fileApi.preview()`。 |
| `previewProviderUrl` | 文档预览服务地址。 |
| `showActions` | 是否显示下载和新窗口预览操作。 |

### 4.4 编辑文件信息与替换内容

文件管理列表的操作列提供“编辑”入口，权限码为 `file:files:edit`；替换文件内容区域额外使用 `file:files:replace`。

- 只修改文件信息时调用 `PUT /file/files`，文件名扩展名必须与原文件一致，业务参数必须为合法 JSON。
- 选择新文件时调用 `POST /file/files/replace`；前端按文件大小自动选择单请求或分片会话，分片会话通过 `replaceFileId` 指定替换目标。
- 替换语义：`fileId`、业务引用不变；新内容写入新物理对象，旧对象按 `physicalDeleteEnabled` 和引用计数清理；新内容哈希和大小与当前一致时幂等，不产生新对象。
- 替换成功后文件大小、哈希、内容类型、存储定位和修改时间同步更新，`mango-file-preview` 按内容版本自动重新生成预览。

## 5. 快速开始

### 5.1 上传附件并保存业务关系

1. 业务表增加附件关系字段或附件关系表。
2. 前端表单使用 `MUpload value-type="id"`。
3. 保存业务单据时把 `fileId` 一起提交给业务接口。
4. 业务详情页按 `fileId` 使用 `FilePreviewPanel` 或调用文件详情接口回显。

业务表建议保存：

```text
business_id / file_id / purpose / sort
```

不建议保存：

```text
bucket / object_name / preview_url / download_url / presigned_url
```

### 5.2 限制上传大小

默认限制写在应用 YAML，默认单文件上限为 10GB：

```yaml
mango:
  file:
    upload:
      max-size: 10737418240
```

运行时限制在管理端“文件配置”页面设置 `maxSize`，或调用：

```http
PUT /file/settings
```

`maxSize` 单位是字节。普通上传 `POST /file/files` 和分片初始化 `POST /file/files/uploads` 都会校验它。

### 5.3 开启秒传

默认开关写在应用 YAML：

```yaml
mango:
  file:
    upload:
      instant-upload-enabled: true
```

运行时开关在管理端“文件配置”页面设置：

| 字段 | 含义 |
|------|------|
| `instantUploadEnabled` | 是否开启秒传。 |
| `instantUploadScope` | 秒传匹配范围：`TENANT` 当前租户，`GLOBAL` 全局。 |

客户端初始化分片上传时通常传 `fileHash` 和 `fileSize`。命中后 `FileUploadInitVO.instant=true`，并直接返回 `fileRecord`，前端不再上传分片。HTTP IP 等非安全上下文可能没有 Web Crypto，此时 `fileHash` 可以不传：本次上传不能在上传前命中秒传，服务端完成分片合并后会计算 SHA-256，后续相同文件仍可命中秒传。

### 5.4 大文件分片上传

管理端“文件配置”页面提供以下运行时配置：

| 字段 | 含义 |
|------|------|
| `multipartEnabled` | 是否启用大文件分片上传，默认启用。 |
| `multipartThreshold` | 分片临界值，单位字节，默认 `20971520`（20 MiB）。 |

`@mango/file` 每次上传都会读取当前租户配置。关闭分片后所有文件走普通上传；开启时，文件大小达到临界值后进入上传会话链路。

初始化：

```http
POST /file/files/uploads
```

常用入参：

| 字段 | 说明 |
|------|------|
| `fileName` | 原始文件名。 |
| `fileSize` | 文件大小，必须小于等于当前 `maxSize`。 |
| `fileHash` | 可选 SHA-256，用于上传前秒传。HTTP IP 等无法使用 Web Crypto 的环境可以不传。 |
| `contentType` | MIME 类型。 |
| `chunkSize` | 分片大小；不传时服务端按默认值处理。 |
| `totalParts` | 总分片数；最大 10000。 |
| `purpose` / `accessLevel` / `bizType` / `bizId` / `bizMeta` / `directoryId` | 与普通上传一致。 |

返回 `FileUploadInitVO`：

| 字段 | 说明 |
|------|------|
| `instant` | 是否命中秒传。 |
| `fileRecord` | 秒传命中时返回的文件记录。 |
| `sessionId` | 未命中秒传时返回上传会话 ID。 |
| `uploadMode` | `SERVER_CHUNK` 或 `S3_MULTIPART`。 |
| `storageUploadId` | 对象存储原生 multipart uploadId。 |
| `chunkSize` / `totalParts` | 后续上传分片使用。 |
| `expiresAt` | 会话过期时间。 |

上传模式：

| 模式 | 后续步骤 |
|------|----------|
| `SERVER_CHUNK` | `POST /file/files/uploads/{sessionId}/parts` 上传分片，再 `POST /file/files/uploads/{sessionId}/complete` 完成。 |
| `S3_MULTIPART` | `POST /file/files/uploads/{sessionId}/parts/sign` 获取直传地址，浏览器直传对象存储，再 `PUT /file/files/uploads/{sessionId}/parts` 登记分片，最后 complete。 |

浏览器不能计算 SHA-256 时，服务端固定返回 `SERVER_CHUNK`，在合并分片时流式计算哈希并写入文件对象、文件记录和秒传映射。该降级不要求 HTTPS，因此通过 HTTP IP 访问也能完成大文件上传。

取消上传：

```http
DELETE /file/files/uploads/{sessionId}
```

### 5.5 配置预览

默认预览服务地址：

```yaml
mango:
  file:
    preview:
      provider-url: /file-preview/files/preview
      expire-seconds: 86400
```

运行时在管理端“文件配置”页面设置：

| 字段 | 含义 |
|------|------|
| `previewProviderUrl` | 文档预览服务地址。 |
| `previewExpireSeconds` | 预览地址有效期，单位秒。 |
| `previewExternalExtensions` | 交给预览服务处理的扩展名。 |

图片、PDF、视频、音频可以由前端组件内联展示。Office、压缩包等文件通常需要接入 `mango-file-preview`。

## 6. 配置说明

配置分两层：

| 配置来源 | 在哪里改 | 什么时候用 |
|----------|----------|------------|
| YAML 默认值 | 应用配置文件 `mango.file.*` | 应用启动默认值；当前租户没有保存运行时配置时使用。 |
| 运行时配置 | 管理端“文件配置”页或 `PUT /file/settings` | 保存到 `file_settings`，当前租户优先使用。 |

`GET /file/settings` 返回 `defaultConfig=true` 表示当前租户还没有保存运行时配置，当前值来自 YAML 默认值和代码默认值。

## 7. YAML 配置字段

配置前缀：`mango.file`。

```yaml
mango:
  file:
    enabled: true
    storage-type: LOCAL
    default-bucket: local
    public-base-url:
    local:
      root-path: ./data/files
      public-path: /file/local-objects
    upload:
      max-size: 10737418240
      allowed-extensions: []
      blocked-extensions: [exe, bat, cmd, sh, jar]
      instant-upload-enabled: true
      multipart-enabled: true
      multipart-threshold: 20971520
      direct-upload-enabled: false
      direct-upload-expire-seconds: 900
    access:
      mode: PROXY
      token-enabled: false
      token-expire-seconds: 86400
    public-url:
      enabled: true
      secret:
      expire-seconds: 900
    preview:
      provider-url: /file-preview/files/preview
      expire-seconds: 86400
      external-extensions: [doc, docx, xls, xlsx, xlsm, ppt, pptx, odt, ods, odp, ofd, wps, et, dps, csv, txt, zip, rar, 7z, eml, msg]
```

| 配置项 | 默认值 | 含义 |
|--------|--------|------|
| `enabled` | `true` | 是否启用文件服务自动配置。 |
| `storage-type` | `LOCAL` | 默认存储类型。 |
| `default-bucket` | `local` | 默认 bucket。 |
| `public-base-url` | 空 | 对外访问基准地址，例如网关地址。 |
| `local.root-path` | `./data/files` | 本地文件落盘目录。 |
| `local.public-path` | `/file/local-objects` | 本地对象读取路径。 |
| `upload.max-size` | `10737418240` | 单文件最大字节数，默认 10GB。 |
| `upload.allowed-extensions` | `[]` | 扩展名白名单，空表示不限制。 |
| `upload.blocked-extensions` | `exe,bat,cmd,sh,jar` | 扩展名黑名单。 |
| `upload.instant-upload-enabled` | `true` | 是否默认开启秒传。 |
| `upload.multipart-enabled` | `true` | 是否默认开启大文件分片上传。 |
| `upload.multipart-threshold` | `20971520` | 默认分片临界值，单位字节（20 MiB）。 |
| `upload.direct-upload-enabled` | `false` | 是否默认允许浏览器直传对象存储。 |
| `upload.direct-upload-expire-seconds` | `900` | 直传分片签名有效期，单位秒。 |
| `access.mode` | `DIRECT` | YAML/代码兼容默认值；多前端部署推荐显式使用 `PROXY`。新平台资源会将首次运行时配置初始化为 `PROXY`。 |
| `access.token-enabled` | `false` | 是否默认启用访问令牌。 |
| `access.token-expire-seconds` | `86400` | 下载/访问签名有效期，默认 24 小时。 |
| `public-url.enabled` | `true` | 是否签发文件信息的 `publicUrl`。 |
| `public-url.secret` | 空 | 票据密钥，Base64 编码的 32 字节；为空时不签发地址。 |
| `public-url.expire-seconds` | `900` | `publicUrl` 有效期，单位秒，最大 86400。 |
| `preview.provider-url` | `/file-preview/files/preview` | 文档预览服务地址，支持相对地址、绝对地址和占位符。 |
| `preview.expire-seconds` | `86400` | 预览地址有效期，默认 24 小时。 |
| `preview.external-extensions` | 文档和压缩包扩展名 | 交给预览服务处理的扩展名。 |

### 7.1 多前端文件访问

本节只适用于 8081、8082、8083 三个前端共用后端、各自通过同源 `/api/` 代理的部署。前端原样使用接口返回的 `previewUrl` 和 `downloadUrl`，不拼接或删除 `/api`。

`PROXY` 模式下：

- `mango.file.public-base-url` 留空，租户配置使用 `accessMode=PROXY`。
- Nginx 转发 `Host`、`X-Forwarded-Host`、`X-Forwarded-Port`、`X-Forwarded-Proto`，并设置 `X-Forwarded-Prefix: /api`。
- `/api/` 的 `proxy_pass` 保留末尾 `/`，后端据此返回当前端口的同源地址，例如 `http://host:8082/api/file/files/preview-content?id=...`。
- 完整配置见 `mango-ui/deploy/nginx/mango-independent-apps.conf`。固定 `public-base-url` 或丢失转发头会导致地址缺少 `/api` 或指向其它端口。

`DIRECT` 模式下，签名 URL 的 host、port、path 和 query 不可改写；配置浏览器可达的 `publicEndpoint`，并为 8081、8082、8083 配置 MinIO CORS。预览/下载允许 `GET`、`HEAD`，直传另加 `PUT`。



如果该部署使用 `DIRECT` 模式，后端返回的是 MinIO/S3 预签名 URL。URL 的 host、port、path 和 query 参与签名，添加 `/api` 或改写成某个前端端口会导致签名失效。

处理方式是为存储配置填写浏览器可达且稳定的 `publicEndpoint`，前端原样使用返回的签名 URL，并为实际访问文件的前端 Origin 配置 MinIO bucket CORS。预览和下载通常需要允许 `GET`、`HEAD`；启用浏览器直传时还需允许 `PUT` 及实际上传流程使用的方法。示例策略：

```json
{
  "CORSRules": [
    {
      "AllowedOrigins": [
        "http://192.168.5.114:8081",
        "http://192.168.5.114:8082",
        "http://192.168.5.114:8083"
      ],
      "AllowedMethods": ["GET", "HEAD", "PUT"],
      "AllowedHeaders": ["*"],
      "ExposeHeaders": ["ETag", "Content-Length", "Content-Type", "Content-Disposition"],
      "MaxAgeSeconds": 3600
    }
  ]
}
```

如果该部署使用 `PROXY` 模式，浏览器只访问自身同源 `/api`，不直连 MinIO，因此文件预览和下载不需要配置 MinIO CORS。

已经保存到 `file_settings` 的租户运行时配置优先于 YAML。`FILE_SETTINGS` 使用 `INIT_ONLY`，升级不会覆盖已有租户的 PROXY/DIRECT 选择。

## 8. 资源注入

文件中心默认存储配置和默认运行时配置通过 `mango-resource` 注入，不在 Flyway 中写业务配置数据。资源文件放在：

```text
mango-file-starter/src/main/resources/META-INF/mango/resources/file-common-storage.yml
```

### 8.1 FILE_STORAGE_CONFIG

`FILE_STORAGE_CONFIG` 落库到 `file_storage_config`，按 `configName` 合并更新。

| 字段 | 类型 | 必填 | 含义 |
|------|------|------|------|
| `id` | `STRING` | 是 | 资源稳定 ID，使用雪花 ID 字符串。 |
| `version` | `INT` | 是 | 资源版本，声明内容升级时递增。 |
| `biz-key` | `STRING` | 是 | 资源业务键，例如 `file.storage.local-default`。 |
| `target-module` | `STRING` | 是 | 固定为 `file`。 |
| `storageConfigId` | `LONG` | 否 | 存储配置稳定 ID，不填时使用资源 ID。 |
| `tenantId` | `LONG` | 否 | 租户 ID，默认 `1`。 |
| `configName` | `STRING` | 是 | 存储配置名称，全局唯一。 |
| `storageType` | `STRING` | 是 | `LOCAL`、`MINIO`、`AWS_S3`、`ALIYUN_OSS`、`TENCENT_COS`、`QINIU_KODO`。 |
| `endpoint` | `STRING` | 否 | 接入地址。 |
| `publicEndpoint` | `STRING` | 否 | 公开访问地址。 |
| `region` | `STRING` | 否 | 区域。 |
| `bucketName` | `STRING` | 是 | 存储桶名称。 |
| `storagePath` | `STRING` | 否 | 存储路径前缀，默认空字符串。 |
| `accessKey` | `STRING` | 否 | 访问密钥 AccessKey。 |
| `secretKey` | `STRING` | 否 | 访问密钥 SecretKey。 |
| `pathStyleAccess` | `INT` | 否 | 是否使用 Path Style 访问，默认 `0`。 |
| `sslEnabled` | `INT` | 否 | 是否启用 HTTPS，默认 `0`。 |
| `active` | `INT` | 否 | 是否默认启用，默认 `0`。 |
| `status` | `INT` | 否 | `1` 启用，`0` 停用，默认 `1`。 |
| `remark` | `STRING` | 否 | 备注。 |

### 8.2 FILE_SETTINGS

`FILE_SETTINGS` 首次落库到 `file_settings`，按 `tenantId` 初始化。资源使用 `INIT_ONLY`，升级默认配置时不会覆盖租户已保存的 PROXY/DIRECT 选择。

| 字段 | 类型 | 必填 | 含义 |
|------|------|------|------|
| `settingsId` | `LONG` | 否 | 文件中心配置稳定 ID，不填时使用资源 ID。 |
| `tenantId` | `LONG` | 否 | 租户 ID，默认 `1`。 |
| `maxSize` | `LONG` | 否 | 单文件最大大小，默认 `10737418240`（10GB）。 |
| `allowedExtensions` | `STRING` | 否 | 允许上传扩展名，逗号分隔；为空表示不限制。 |
| `blockedExtensions` | `STRING` | 否 | 禁止上传扩展名，默认 `exe,bat,cmd,sh,jar`。 |
| `defaultAccessLevel` | `STRING` | 否 | 默认访问级别，默认 `PRIVATE`。 |
| `duplicateNameStrategy` | `STRING` | 否 | 重名处理策略，默认 `AUTO_RENAME`。 |
| `duplicateCheckDirectoryScoped` | `INT` | 否 | 是否按目录隔离重名，默认 `1`。 |
| `objectNameStrategy` | `STRING` | 否 | 对象命名策略，默认 `DATE_UUID`。 |
| `instantUploadEnabled` | `INT` | 否 | 是否启用秒传，默认 `1`。 |
| `multipartEnabled` | `INT` | 否 | 是否启用大文件分片上传，默认 `1`。 |
| `multipartThreshold` | `LONG` | 否 | 分片临界值，单位字节，默认 `20971520`。 |
| `instantUploadScope` | `STRING` | 否 | 秒传匹配范围，默认 `TENANT`。 |
| `contentTypeCheckEnabled` | `INT` | 否 | 是否校验 MIME 类型，默认 `1`。 |
| `allowedContentTypes` | `STRING` | 否 | 允许上传 MIME，逗号分隔；为空表示不限制。 |
| `blockedContentTypes` | `STRING` | 否 | 禁止上传 MIME。 |
| `directUploadEnabled` | `INT` | 否 | 是否启用客户端直传，默认 `0`。 |
| `directUploadExpireSeconds` | `LONG` | 否 | 直传签名有效期，默认 `900`。 |
| `accessTokenEnabled` | `INT` | 否 | 是否启用限时访问令牌，默认 `1`。 |
| `publicReadRequiresToken` | `INT` | 否 | 公开读取是否仍要求签名访问，默认 `1`。 |
| `accessMode` | `STRING` | 否 | 文件访问模式，默认 `PROXY`。 |
| `accessTokenExpireSeconds` | `LONG` | 否 | 访问签名有效期，默认 `86400`（24 小时）。 |
| `previewProviderUrl` | `STRING` | 否 | 外部预览服务地址。 |
| `previewExpireSeconds` | `LONG` | 否 | 预览访问有效期，默认 `86400`（24 小时）。 |
| `previewExternalExtensions` | `STRING` | 否 | 外部预览扩展名，逗号分隔。 |
| `archiveRetainEnabled` | `INT` | 否 | 是否保留归档记录，默认 `1`。 |
| `archiveRetainDays` | `INT` | 否 | 归档记录保留天数，默认 `180`。 |
| `archiveRestoreEnabled` | `INT` | 否 | 是否允许恢复归档，默认 `0`。 |
| `physicalDeleteEnabled` | `INT` | 否 | 是否删除物理对象，默认 `0`。 |

### 8.3 FILE_ASSET

业务模块需要预置工作流附件、打印模板或其它二进制时，使用 `FILE_ASSET` 声明稳定 `fileId`、目标对象位置、内容位置和 SHA-256。小型资产可以放在业务 Jar 的 `META-INF/mango/assets/<module>/` 并使用 `classpath:`；不适合打入 Jar 的 ZIP、DOCX、PDF 等资产使用环境无关的 `asset:<relative-path>`，再由部署环境通过 `mango.file.asset-root` 提供外部根目录。不要在 Runtime 启动代码中读取文件后调用普通上传 API。

```yaml
mango:
  resource:
    schema-version: 1
    module-code: business
    module-name: 业务
    declarations:
      FILE_ASSET:
        - id: "840000000000000001"
          version: 1
          biz-key: business.workflow.payment-voucher
          name: 付款凭证示例
          target-module: file
          sync-mode: INIT_ONLY
          fields:
            tenantId: { type: LONG, value: 1 }
            fileId: { type: LONG, value: 840000000000000101 }
            storageConfigId: { type: LONG, value: 1 }
            objectName: { type: STRING, value: mango-assets/business/payment-voucher.pdf }
            fileName: { type: STRING, value: payment-voucher.pdf }
            sha256: { type: STRING, value: "<64 位小写 SHA-256>" }
            content:
              type: FILE
              location: classpath:META-INF/mango/assets/business/payment-voucher.pdf
              mediaType: application/pdf
            purpose: { type: STRING, value: workflow-attachment-template }
            bizType: { type: STRING, value: WORKFLOW_DEFINITION }
            bizId: { type: STRING, value: BUSINESS_PAYMENT }
```

| 字段 | 必填 | 约束 |
|------|------|------|
| `fileId` | 是 | 业务长期引用的稳定 `file_record.id`。 |
| `storageConfigId` | 是 | 必须先由 `FILE_STORAGE_CONFIG` 创建且启用。 |
| `objectName` | 是 | 固定在 `mango-assets/` 前缀下，不允许 `..` 或反斜杠。 |
| `fileName` | 是 | 业务展示名，最长 255。 |
| `sha256` | 是 | `classpath:` 或 `asset:` 内容的 64 位小写 SHA-256。 |
| `content` | 是 | `FILE` 类型；支持 `classpath:META-INF/mango/assets/` 或 `asset:<relative-path>`。 |

Handler 流式校验内容后先写 `.mango-staging/resources/`，再发布到固定 `objectName`，支持 LOCAL、S3/MinIO、OSS、COS 和七牛实现。对象已存在但数据库事务未提交时，重入会按 `objectName + sha256` 补齐记录；数据库记录存在但对象丢失时会重新发布。相同 `fileId` 不允许改变 tenant、存储配置或对象位置；缺失声明只归档记录，默认不物理删除可能被历史业务引用的对象。

外部资产声明只保存相对路径：

```yaml
mango:
  file:
    asset-root: ${MANGO_FILE_ASSET_ROOT:./bootstrap-assets}
  resource:
    declarations:
      FILE_ASSET:
        - id: "840000000000000002"
          version: 1
          biz-key: business.document.application
          name: 业务申请书模板
          target-module: file
          sync-mode: INIT_ONLY
          fields:
            tenantId: { type: LONG, value: 1 }
            fileId: { type: LONG, value: 840000000000000102 }
            storageConfigId: { type: LONG, value: 1 }
            objectName: { type: STRING, value: mango-assets/business/application.docx }
            fileName: { type: STRING, value: application.docx }
            sha256: { type: STRING, value: "<64 位小写 SHA-256>" }
            content:
              type: FILE
              location: asset:business/application.docx
              mediaType: application/vnd.openxmlformats-officedocument.wordprocessingml.document
```

开发环境可以把 `MANGO_FILE_ASSET_ROOT` 指向项目外或模块内未打包的资产目录；声明中的 `asset:business/application.docx` 不随环境变化。Docker 镜像可以把同一目录复制到镜像内固定目录，并把该目录注入 `MANGO_FILE_ASSET_ROOT`：

```dockerfile
ARG FILE_ASSET_ROOT
COPY bootstrap-assets/ ${FILE_ASSET_ROOT}/
ENV MANGO_FILE_ASSET_ROOT=${FILE_ASSET_ROOT}
```

`asset:` 后必须是非空相对路径。绝对路径、反斜杠、任意 `..` 路径段、目录、不可读文件和解析后越过根目录的符号链接都会在 Bootstrap 上传前失败；未配置 `mango.file.asset-root` 时，只有 `asset:` 声明失败，现有 `classpath:` 声明不受影响。迁移时只需把原 `content.location` 改成 `asset:<relative-path>`、把二进制移到对应根目录并配置环境变量；`fileId`、`objectName`、SHA-256 和目标存储配置保持不变。

外部资产根目录属于 starter 配置，不写入 Resource Declaration：

| 配置项 | 默认值 | 含义 |
|---|---|---|
| `mango.file.asset-root` | 未配置 | `asset:` 声明解析的外部根目录；未配置时使用 `asset:` 的 FILE_ASSET 会明确失败。 |

## 9. 运行时配置字段

接口：

| 接口 | 权限 | 用途 |
|------|------|------|
| `GET /file/settings` | `LOGIN` | 读取当前租户文件配置，上传组件也通过此接口读取运行时策略。 |
| `PUT /file/settings` | `file:settings:edit` | 保存当前租户文件配置。 |

字段：

| 字段 | 默认值来源 | 含义 |
|------|------------|------|
| `maxSize` | `mango.file.upload.max-size` | 单文件大小上限，普通上传和分片初始化都会校验。 |
| `allowedExtensions` | `mango.file.upload.allowed-extensions` | 允许扩展名，空表示不限制。 |
| `blockedExtensions` | `mango.file.upload.blocked-extensions` | 禁止扩展名。 |
| `defaultAccessLevel` | `PRIVATE` | 上传未传 `accessLevel` 时使用。 |
| `duplicateNameStrategy` | `AUTO_RENAME` | 同目录重名处理：`REJECT`、`AUTO_RENAME`、`ALLOW`。 |
| `duplicateCheckDirectoryScoped` | `true` | 是否只在同一逻辑目录内检查重名。 |
| `objectNameStrategy` | `DATE_UUID` | 底层对象命名：`DATE_UUID`、`HASH`、`ORIGINAL`。 |
| `instantUploadEnabled` | `mango.file.upload.instant-upload-enabled` | 是否开启秒传。 |
| `multipartEnabled` | `mango.file.upload.multipart-enabled` | 是否开启大文件分片上传。 |
| `multipartThreshold` | `mango.file.upload.multipart-threshold` | 分片临界值，单位字节。 |
| `instantUploadScope` | `TENANT` | 秒传范围：`TENANT` 当前租户，`GLOBAL` 全局。 |
| `contentTypeCheckEnabled` | `true` | 是否校验 MIME 类型。 |
| `allowedContentTypes` | `[]` | MIME 白名单，空表示不限制。 |
| `blockedContentTypes` | `application/x-msdownload, application/x-sh` | MIME 黑名单。 |
| `directUploadEnabled` | `mango.file.upload.direct-upload-enabled` | 是否允许对象存储直传。 |
| `directUploadExpireSeconds` | `mango.file.upload.direct-upload-expire-seconds` | 分片直传签名有效期。 |
| `accessTokenEnabled` | `mango.file.access.token-enabled` | 是否启用访问令牌。 |
| `publicReadRequiresToken` | `false` | `PUBLIC_READ` 文件是否仍要求签名访问。 |
| `accessMode` | `mango.file.access.mode` | 文件访问模式：`PROXY` 或 `DIRECT`。 |
| `accessTokenExpireSeconds` | `mango.file.access.token-expire-seconds` | 下载/访问令牌有效期。 |
| `previewProviderUrl` | `mango.file.preview.provider-url` | 文档预览服务地址。 |
| `previewExpireSeconds` | `mango.file.preview.expire-seconds` | 预览地址有效期。 |
| `previewExternalExtensions` | `mango.file.preview.external-extensions` | 交给预览服务处理的扩展名。 |
| `archiveRetainEnabled` | `true` | 是否保留归档记录。 |
| `archiveRetainDays` | `180` | 归档保留天数。 |
| `archiveRestoreEnabled` | `false` | 是否允许恢复归档记录。 |
| `physicalDeleteEnabled` | `false` | 归档/删除且引用数为 0 时是否删除物理对象。 |

## 10. 返回字段

README 只列业务常用字段，完整接口字段以 OpenAPI 为准。

### 10.1 `FileRecordVO`

| 字段 | 含义 | 业务是否应入库 |
|------|------|----------------|
| `id` | 文件记录 ID，也就是业务保存的 `fileId`。 | 是 |
| `bizType` / `bizId` / `purpose` / `bizMeta` | 上传时传入的业务标记。 | 按业务需要 |
| `fileName` / `fileExt` / `fileSize` / `contentType` | 展示用文件信息。 | 可冗余展示 |
| `status` / `archived` | 文件状态。 | 通常不需要 |
| `previewUrl` | 当前文件可用的预览地址。 | 不要入库 |
| `downloadUrl` | 当前文件可用的下载地址。 | 不要入库 |

`FileRecordVO` 面向上传、分页、详情、打包和合并 PDF 等业务接口，只暴露业务可理解字段。
存储对象 ID、存储类型、bucket、objectName、`url`、`directAccess`、`directPreviewUrl`、`directDownloadUrl`
及公开访问有效期不在 JSON 中返回。业务系统只保存 `id`，即时展示使用 `previewUrl`，下载使用 `downloadUrl`。

字段职责边界：

- `previewUrl`：文件原始内容预览地址，用于图片、PDF、音视频等可直接内联展示的文件。
- `downloadUrl`：文件下载地址，用于浏览器下载动作。
- `PROXY` 模式下，`previewUrl` 指向 `/file/files/preview-content?id=...`，响应头是 `inline`；`downloadUrl` 指向 `/file/files/download?id=...`，响应头是 `attachment`。
- `DIRECT` 模式下，两个字段来自存储配置的公开访问地址。本地磁盘可由 Nginx 或 `LocalFileObjectController` 公开访问，MinIO/S3 可由 public endpoint 公开访问；如果存储层不区分预览和下载，两个字段可以相同。
- 前端文档预览组件、Office 转换和 `mango-file-preview` 是另一条链路，需要时按 `fileId` 获取预览元数据，并读取 `FilePreviewVO.documentPreviewUrl`，不属于 `FileRecordVO` 字段职责。

### 10.2 `FilePreviewVO`

| 字段 | 含义 |
|------|------|
| `id` | 文件 ID。 |
| `fileName` / `fileExt` / `fileSize` / `contentType` | 展示信息。 |
| `previewable` | 是否可预览。 |
| `previewUrl` | 文件原始内容预览地址。 |
| `downloadUrl` | 当前配置下可用的下载地址。 |
| `documentPreviewUrl` | 文档预览服务地址，供前端预览组件使用。 |
| `directAccess` | 是否使用存储公开访问。 |
| `directPreviewUrl` / `directDownloadUrl` | 存储公开访问地址。 |
| `directPreviewExpireSeconds` / `directDownloadExpireSeconds` | 存储公开访问地址有效期。 |

## 11. 管理入口

| 管理能力 | 菜单 component | 入口权限 |
|----------|----------------|----------|
| 文件管理 | `file/files/index` | `file:files:list` |
| 存储配置 | `file/storage-configs/index` | `file:storage-configs:list` |
| 文件配置 | `file/settings/index` | `file:settings:query` |

主要权限码：

| 能力 | 权限码 |
|------|--------|
| 文件 | `file:files:list`、`file:files:query`、`file:files:upload`、`file:files:download`、`file:files:archive`、`file:files:delete`、`file:files:edit`、`file:files:replace` |
| 目录 | `file:directories:list`、`file:directories:add`、`file:directories:edit`、`file:directories:delete` |
| 存储配置 | `file:storage-configs:list`、`file:storage-configs:query`、`file:storage-configs:add`、`file:storage-configs:edit`、`file:storage-configs:delete`、`file:storage-configs:active`、`file:storage-configs:test` |
| 文件配置 | `file:settings:query`、`file:settings:edit` |

## 12. 数据与初始化

Flyway 路径：`mango-file-core/src/main/resources/db/migration/file`。

| Migration | 初始化内容 | 幂等键 / 唯一键 |
|-----------|------------|-----------------|
| `V1__init_file.sql` | `file_record`、`file_storage_config`、`file_settings`、`file_directory`、`file_object`、`file_hash_mapping`、`file_upload_session`、`file_upload_part` | 表级 `CREATE TABLE IF NOT EXISTS`、`file_storage_config.config_name`、`file_settings.tenant_id` |
| `V3__multipart_upload_settings.sql` | 增加分片开关、临界值，并允许上传会话暂缺客户端哈希 | `multipart_enabled`、`multipart_threshold`、可空 `file_hash` |
| `V4__stable_managed_file_object_location.sql` | 为托管文件对象建立稳定对象位置唯一性 | `storage_config_id + object_name` |

默认本地存储、MinIO 本地联调配置和默认文件中心运行时配置通过 `mango-resource` 注入，资源文件是 `file-common-storage.yml`。运行时文件配置写入 `file_settings`，按 `tenant_id` 唯一；当前租户没有配置时，`GET /file/settings` 会返回 YAML 默认值和 `defaultConfig=true`。

文件菜单和权限由 `mango-file-starter/src/main/resources/META-INF/mango/resources/file-common-menu.json` 的 `AUTH_MENU` 资源注入。

## 13. 问题排查

- 上传被拒绝：先查 `GET /file/settings` 返回的 `maxSize`、扩展名和 MIME 黑白名单，再查前端 `MUpload` 的 `fmt`、`size`、`sizes`。
- 秒传没有命中：确认运行时配置 `instantUploadEnabled=true`，客户端初始化分片上传时传了 `fileHash`，并确认 `instantUploadScope` 是否按租户或全局匹配。HTTP IP 首次上传没有客户端哈希时不能预先秒传，完成后服务端会补建映射。
- 大文件分片失败：先检查 `multipartEnabled`、`multipartThreshold`，再检查 `POST /file/files/uploads` 返回的 `uploadMode`。`S3_MULTIPART` 需要存储配置支持直传签名；HTTP IP 等无 Web Crypto 环境应返回 `SERVER_CHUNK`，Java 服务必须能接收分片。
- 预览只能下载不能打开：检查 `previewProviderUrl`、`previewExternalExtensions`，Office 类文件还需要 `mango-file-preview` 和 `mango-infra-fileproc`。
- 页面空白或按钮不可见：检查 authorization 菜单 component 是否是 `file/files/index`、`file/storage-configs/index`、`file/settings/index`，并确认账号拥有对应 `file:*` 权限码。
- 替换文件内容失败：确认新文件扩展名与原记录一致（不一致返回 `FILE_REPLACE_EXTENSION_MISMATCH`）、记录未归档且状态为完成、新文件不超过 `maxSize`；大文件替换失败时检查 `multipartEnabled` 和 `replaceFileId` 是否传给上传会话。
- 替换后磁盘仍保留旧文件：`physicalDeleteEnabled=false` 时只递减引用计数，不删除物理对象；需要回收时先开启该开关。
- 替换后预览仍是旧内容：确认替换真正更新了 `fileHash`、`fileSize` 和 `updatedTime`；预览任务按 `id|hash|size|updatedTime` 判定版本。
- 业务表里出现对象存储地址：应改为保存 `fileId` 或业务附件关系；`previewUrl`、`downloadUrl` 只用于当前页面即时展示。
- 预置文件只有数据库记录没有物理对象：检查 `FILE_ASSET` 的 `storageConfigId`、`classpath:` / `asset:` 路径和 SHA-256；使用 `asset:` 时同时检查 `mango.file.asset-root` 是否映射到当前环境的可读目录。修正声明或部署配置后用相同 generation/fingerprint 重入 Bootstrap，不要手工伪造 `file_record`。

## 14. 相关文档

- [@mango/file 前端包](../../../mango-ui/packages/file/README.md)
- [@mango/file 组件](../../../mango-ui/packages/file/src/components/README.md)
- [File Preview](../mango-file-preview/README.md)
- [Fileproc](../../mango-infra/mango-infra-fileproc/README.md)
- [Mango 能力地图](../../../mango-docs/capabilities/README.md)

## 资源声明同步模式（#1098）

资源声明的 `sync-mode` 已收敛为 `SYNC_ALWAYS` 和 `SYNC_ONCE`：`AUTO` 映射为 `SYNC_ALWAYS`，`INIT_ONLY`、`MANUAL`、`LOCKED` 映射为 `SYNC_ONCE`。旧值仍可读取并会在启动时输出弃用告警，新声明只写新值。语义与迁移规则见 `mango-resource` README 的 `sync-mode` 章节。

## 15. 升级与兼容

- 下一批次（Issue #1207）：新增 `PUT /file/files` 文件信息编辑、`POST /file/files/replace` 内容替换、分片会话 `replaceFileId`、菜单权限码 `file:files:edit` 和 `file:files:replace`，以及 `file_upload_session.replace_file_id` 迁移。文件 ID、业务引用和既有上传、预览、下载接口保持兼容；平台管理员角色默认获得新权限码，其它角色需要升级后授权。升级后执行资源声明同步刷新菜单版本 3 和 Flyway `V7`，验证小文件替换、大文件分片替换和预览重新生成；回滚时恢复上一版本应用，`V7` 新增列可由旧版本忽略。

## 20. 模块契约版本

`mango-file-starter` 的 `META-INF/mango/module.properties` 以 `contract-version=1` 声明对外契约版本
（`FileApi` 方法集合与 DTO 语义）；`mango-file-starter-remote` 在 `META-INF/mango/module-contracts.properties`
声明 `mango-file=1`。改变 `FileApi` 的对外方法或 DTO 语义时两处一起递增，消费者升级前会收到启动期
`Mango module contract mismatch` 提示（`mango.microservice.strict=true` 时直接失败）。

