# 文件上传表单接入

> 模块契约版本（`mango-file=1`）只是跨进程兼容性声明：上传、下载、预览的接口路径、参数与返回结构不变，
> 本指南描述的接入方式无需调整；升级时若看到 `Mango module contract mismatch`，说明消费方 `-starter-remote`
> 与提供方版本不一致，按提示对齐依赖版本即可。

> Infra 边界清理影响说明：本次只调整 `mango-infra-*` 模块边界、测试归属与模块注册元数据，文件上传、下载、预览接口和表单接入方式不变。

## 1. 适用场景

业务表单需要上传合同、图片、附件或导入文件，并在详情页回显、下载或预览。

> Issue #983 兼容说明：现有上传调用无需修改；新调用可传入实例级 `HttpClient` 使用独立上传超时。该调整不改变后端接口、文件 ID 语义或业务表单提交规则。

## 2. 阅读顺序

| 顺序 | 文档                                                                               | 关注点                                   |
| ---- | ---------------------------------------------------------------------------------- | ---------------------------------------- |
| 1    | [File 后端 README](../../../mango/mango-platform/mango-file/README.md)             | 存储配置、文件记录、下载接口、数据库资源 |
| 2    | [Fileproc README](../../../mango/mango-infra/mango-infra-fileproc/README.md)       | 文件渲染、转换、Aspose 配置              |
| 3    | [File Preview README](../../../mango/mango-platform/mango-file-preview/README.md)  | 预览 token、预览页面、下载边界           |
| 4    | [@mango/file README](../../../mango-ui/packages/file/README.md)                    | 前端组件、API 封装、页面 key             |
| 5    | [File Components README](../../../mango-ui/packages/file/src/components/README.md) | 上传、分类卡片、文件列表与预览组件用法   |
| 6    | [能力地图：文件上传到预览闭环](../../capabilities/README.md#3-组合接入入口)        | 组合验证入口                             |

## 3. 接入检查点

| 环节     | 检查点                                                                                                                                                 |
| -------- | ------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 后端依赖 | 业务后端引入 file 相关 starter，确认存储配置可用                                                                                                       |
| 业务表   | 业务表保存 fileId、fileIds 或业务附件关联表，不直接保存临时 URL                                                                                        |
| 上传接口 | 前端上传后拿到文件 ID，再随业务 Command/Request 一起提交                                                                                               |
| 回显     | 登录用户按文件 ID 查询元数据；业务页面仍自行控制附件入口，图片缩略图由 `MUpload` 按原始内容预览地址、存储公开访问地址或鉴权下载的临时 `blob:` 地址回显 |
| 预览     | 需要在线预览时确认 file-preview 能拿到源文件并生成预览 token                                                                                           |
| 删除     | 删除业务单据时区分业务解绑和物理文件清理                                                                                                               |

## 4. 最小业务样例

前端表单字段：

```vue
<script setup lang="ts">
import { ref } from "vue";
import { MUpload, FilePreviewPanel } from "@mango/file";
import "@mango/file/style.css";

const contractId = ref<string>();
const attachmentIds = ref<string[]>([]);
const previewFileId = ref<string>();
</script>

<template>
  <MUpload
    v-model="attachmentIds"
    :count="5"
    value-type="id"
    biz-type="contract"
    :biz-id="contractId"
  />
  <FilePreviewPanel v-if="previewFileId" :file-id="previewFileId" />
</template>
```

业务接口字段示例：

```java
public class CreateContractCommand {
    private String name;
    private List<String> attachmentIds;
}
```

业务表字段示例：

```sql
create table biz_contract_attachment (
  id bigint primary key,
  contract_id bigint not null,
  file_id bigint not null,
  purpose varchar(64),
  sort_no int
);
```

### 4.1 按资料分类上传

业务表单需要按资料类型分别展示卡片，并为每类资料配置必填、数量、格式或大小规则时，使用 `MangoAttachmentUploadGrid`。组件的 `v-model` 回写附件记录及 `categoryKey`，业务提交时仍按自身 Command 转换并保存文件 ID 或附件关联，不保存预览和下载地址。

组件的完整 Props、默认值、事件、插槽和 `validate()` 约定见 [`@mango/file` 组件 API](../../../mango-ui/packages/file/src/components/README.md)；详情页文件列表/预览弹框见 [`@mango/file` README](../../../mango-ui/packages/file/README.md)。本文只保留业务接入和验收口径，避免复制公共 API 表。

```vue
<script setup lang="ts">
import { ref } from "vue";
import {
  MangoAttachmentUploadGrid,
  type MangoAttachmentUploadCategory,
  type MangoAttachmentUploadFile,
} from "@mango/file";
import "@mango/file/style.css";

const files = ref<MangoAttachmentUploadFile[]>([]);
const categories: MangoAttachmentUploadCategory[] = [
  {
    key: "license",
    name: "营业执照",
    required: true,
    minFileCount: 1,
    maxFileCount: 1,
    formats: ["pdf"],
  },
];
</script>

<template>
  <MangoAttachmentUploadGrid
    v-model="files"
    :categories="categories"
    purpose="contract-material"
    access-level="PRIVATE"
  />
</template>
```

删除卡片中的文件只会解除当前 `v-model` 关系，不会删除文件中心中的物理文件。业务保存、解绑和物理清理由消费系统按自身生命周期处理。

## 5. 业务场景验收点

| 类别     | 检查项                                                                                                                                                                                 |
| -------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 存储配置 | 目标环境已配置可用存储，上传接口能写入文件记录；多个独立前端共用后端时优先使用 `PROXY`，每个前端通过同源 `/api` 访问文件接口                                                           |
| 权限基线 | 测试用户已登录；上传、回显、预览和下载无需额外角色权限，文件列表、归档、删除和管理配置仍按细粒度权限授权                                                                               |
| 租户数据 | 文件记录、业务单据和当前登录用户处于同一租户上下文                                                                                                                                     |
| 前端组件 | `MUpload` 返回 `fileId`、`fileIds` 或 token，详情页按文件 ID 回显；不要把 `previewUrl`、`downloadUrl` 或临时 `blob:` 地址提交给业务接口；`FilePreviewPanel` 不会把下载地址当作预览地址 |
| 菜单页面 | 使用文件中心管理页时，页面 key 和菜单 component 对齐                                                                                                                                   |
| 预览链路 | 直接预览只需 file-preview 与文件读取能力；Office 转换另需 fileproc 转换能力；压缩包（zip/rar/7z）、表格、图片、文本和媒体由预览引擎直接渲染，不经过 PDF 转换 |
| 业务语义 | 编辑、删除业务单据时，附件解绑或物理清理策略清晰                                                                                                                                       |

预览宿主同时启用 KV `token-store` 和 `locker` 能力。缺少 `FileSettingsApi` 时，Office 大小限制使用 200 MiB 默认值；缺少 `ConvertApi` 时，直接预览仍可用，Office 转换任务返回 `FAILED` 和下载原文件提示。这不改变上传、下载 API、菜单、权限或租户边界，配置入口见 [File Preview README](../../../mango/mango-platform/mango-file-preview/README.md)。

Office 转 PDF 的字体回退由 fileproc 的 Aspose 字体替换配置决定（`mango.fileproc.aspose.font-substitutions`、`default-font-name`）：缺字体时按相近字体替换而不是整页空白。该改动只影响转换产物外观，不改变上传、下载、预览 API、菜单、权限或租户边界，业务接入无需调整；部署机需安装替换候选字体，见 [File Preview README](../../../mango/mango-platform/mango-file-preview/README.md)。

文件预览按扩展名选择渲染方式：PDF 和 Office 文档使用平台 PDF.js 页面，其中 `doc`、`docx`、`ppt`、`pptx` 先转换为 PDF 产物；压缩包、表格、图片、文本、媒体等其余格式直接交给预览引擎按类型渲染。iframe 内嵌预览依赖 `/file-preview/files/preview-artifact` 和 `/file-preview/files/preview-content` 保持 PUBLIC，二者只接受短期 token。

### 5.1 大文件和 HTTP IP 环境

文件管理员在“文件配置”页面维护当前租户的大文件策略：

| 配置                 | 说明                                                             |
| -------------------- | ---------------------------------------------------------------- |
| `multipartEnabled`   | 是否启用分片上传；关闭后文件走普通上传。                         |
| `multipartThreshold` | 进入分片上传的临界值，单位字节，默认 `20971520`（20 MiB）。      |
| `maxSize`            | 文件中心单文件上限，默认 `10737418240`（10GB）；`MUpload` 与组件自身限制同时存在时取较小值。 |

Mango 各层默认单文件上限已统一为 10GB：Spring `spring.servlet.multipart.max-file-size`/`max-request-size`、文件中心 `maxSize`、`@mango/file` 组件默认值、Nginx `client_max_body_size` 和 CLI full 模板默认值。超过 20MiB 的上传仍进入分片链路；升级到旧默认 100MB 的存量配置由迁移统一提升到 10GB，显式设置过的其它值保持不变。

业务页面不需要为 HTTP IP 单独配置 `MUpload`。浏览器没有 Web Crypto 时，组件会省略客户端 SHA-256，后端使用 `SERVER_CHUNK` 接收并在合并后计算哈希。本次上传不能在上传前命中秒传，完成后生成的哈希映射可供后续相同文件使用；HTTPS 或 localhost 环境仍保留客户端哈希、秒传和存储支持时的 `S3_MULTIPART`。

`@mango/file` 依赖全局单例 `@mango/admin-extension`（`peerDependencies`），升级时要与其余 Mango 包保持同一发布批次（见 [前端组件开发与发布防漏规范](../../../mango-pmo/rules/frontend/03-component-development.md)）；否则页面注册表会劈裂，全站模块菜单 404。

业务项目升级后至少验证：

1. HTTP IP 页面上传达到临界值的文件，不再出现 `crypto.subtle.digest` 异常。
2. 开启分片时上传会话按环境返回 `SERVER_CHUNK` 或 `S3_MULTIPART`，关闭分片时改走普通上传。
3. 临界值和 `maxSize` 修改后，新上传请求读取当前租户最新配置。
4. Spring/Tomcat、网关和反向代理的请求大小及超时足以承载普通上传或单个分片；默认值已按 10GB 单文件、20MiB 分片阈值对齐。

### 5.2 编辑文件信息与替换内容

文件管理列表新增“编辑”入口，对业务接入的影响如下：

- 业务表继续只保存 `fileId`；替换内容不改变 `fileId` 和业务引用，业务侧不需要新增字段或迁移。
- 只修改文件信息时调用 `PUT /file/files`，权限码 `file:files:edit`；替换内容时调用 `POST /file/files/replace`，权限码 `file:files:replace`，大文件自动走 `replaceFileId` 分片会话。
- 替换要求新文件扩展名与原记录一致；替换后文件大小、哈希、内容类型和更新时间同步变化，预览按内容版本自动重新生成。
- 旧物理对象默认只递减引用计数，是否删除由文件配置的 `physicalDeleteEnabled` 决定；开启后旧内容不再可恢复。

本场景的业务表单、详情页回显、菜单和租户边界不变，业务方仍按 `fileId` 读取文件。

### 5.3 外部系统下载：`publicUrl`

业务方把文件交给**没有 Mango 登录态**的第三方（对账单回传、外部存档、嵌入式页面）时，用文件记录里的 `publicUrl`：

- `publicUrl` 是短期（默认 900 秒）、无状态、只读地址，形如 `{base-url}/file/files/public-download?token=...`；令牌内已含文件标识，**URL 里不要再拼 `fileId`**。
- 只有部署方开启 `mango.file.public-url.enabled` 并配置 `secret` 时才生成，否则该字段为 `null`；业务侧需要按「可能为空」处理，为空时走原有登录态下载。
- 令牌过期、被篡改、文件不存在统一返回 `3404`，业务侧不要把 3404 当成「文件已删除」以外的语义使用。
- `publicUrl` 只用于即时渲染/下载，**不要落库或长期缓存**；每次需要时重新调用文件查询接口获取。
- 文件替换内容后旧令牌仍指向同一个 `fileId`，无需为业务表新增字段或迁移。

## 6. 最小闭环


1. 打开业务新增页。
2. 上传一个文件并保存业务单据。
3. 重新打开详情页，文件名称、大小、下载入口可见。
4. 点击预览或下载，直接使用文件查询返回的 `previewUrl`、`downloadUrl`。`PROXY` 模式下验证地址包含当前前端同源 `/api` 前缀，Nginx 转发时去掉该前缀；`DIRECT` 模式下验证 MinIO `publicEndpoint` 生成的跨域安全签名 URL 可访问，并在 24 小时过期后通过重新查询获得新链接。
5. 删除或编辑业务单据后，附件关系符合业务预期。

## 7. 后端打包附件

业务需要把表单附件、合同材料或归档材料按目录结构导出为一个 ZIP 时，业务后端依赖 `mango-file-api`，调用 `FileApi.packageFiles(FilePackageCommand)`，或通过文件服务 HTTP 入口 `POST /file/files/package` 发起打包。打包完成后文件中心会生成新的 ZIP 文件记录，业务表只保存返回的 ZIP `fileId` 或自己的归档记录。

`entries.path` 表示 ZIP 内部相对路径，可以使用 `${fileName}` 引用源文件记录的文件名，避免业务侧为了拼目录额外查询文件名。路径按安全相对文件路径填写，不传绝对路径、`..`、目录项、空路径或重复路径。

最小后端调用：

```java
FilePackageCommand command = new FilePackageCommand();
command.setFileName("contract-materials.zip");
command.setPurpose("contract-material-package");
command.setAccessLevel("PRIVATE");
command.setBizType("CONTRACT_MATERIAL_PACKAGE");
command.setBizId(contractId.toString());
command.setEntries(List.of(
        new FilePackageEntryCommand(fileId1, "01_签约资料/${fileName}"),
        new FilePackageEntryCommand(fileId2, "02_资料清单/配置的资料清单.xlsx")
));

FileRecordVO zipFile = fileApi.packageFiles(command).getData();
```

验收时除上传、回显、下载闭环外，还应确认 ZIP 中的目录结构、文件名、租户可见性和下载权限符合业务预期。

## 8. 后端合并 PDF 归档

业务需要把手机拍照上传的多张图片，或图片、PDF、Word 材料按顺序归档为一个 PDF 时，业务后端依赖 `mango-file-api`，调用 `FileApi.mergeToPdf(FileMergePdfCommand)`，或通过文件服务 HTTP 入口 `POST /file/files/merge-pdf` 发起合并。合并完成后文件中心会生成新的 PDF 文件记录，业务表只保存返回的 PDF `fileId` 或自己的归档记录。

首期输出目标格式固定为 `PDF`。文件服务会校验源文件属于当前租户可见且已完成状态；当前支持 PDF、JPG/JPEG、PNG、TIFF、DOC、DOCX，图片和 Word 会先转换为 PDF，再按 `entries` 顺序合并。

最小后端调用：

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
```

验收时除上传、回显、下载闭环外，还应确认 PDF 页面顺序、源文件租户可见性、生成 PDF 的预览/下载权限、以及不支持格式失败时不会生成半成品文件记录。

文件记录返回的 `previewUrl` 是原始文件内容预览地址，`downloadUrl` 是下载地址。文档预览服务返回的 `previewUrl`（`/file-preview/files/preview-link` 的返回值）是**浏览器侧相对地址**，默认带 `/api` 前缀，由 `mango.file-preview.entry-path` 决定；它不是后端可以自己拉取的绝对地址，服务端脚本或移动端不要拿它去请求。

> Issue #1433 影响说明：入口地址从硬编码 `/api/file-preview/files/preview-entry` 改为可配置项 `mango.file-preview.entry-path`，默认值不变；直连后端或前端代理前缀不是 `/api` 的部署需要显式覆盖。
前端文档预览组件、Office 转换和在线预览服务是另一条链路，业务页面需要时按文件 ID 使用 `FilePreviewPanel` 获取预览元数据，并由组件读取 `documentPreviewUrl`，不要把文档预览服务地址当作业务表字段保存。

## 9. 常见失败

| 现象                         | 优先检查                                                                                                                                                                |
| ---------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 上传成功但业务保存后文件丢失 | 表单提交是否带 fileId，后端 Command/Request 是否接收并持久化                                                                                                            |
| 下载 404                     | fileId 是否存在，存储配置是否指向正确 bucket、目录或本地路径                                                                                                            |
| 预览失败                     | file-preview 依赖、转换配置、预览 token 和源文件读取权限                                                                                                                |
| 外部系统下载 3404            | `publicUrl` 是否已过期（默认 900 秒）、部署是否开启 `mango.file.public-url.enabled` 并配置 `secret`，以及 `base-url` 是否指向外部可达域名 |
| 多租户下看不到文件           | 文件记录 tenantId、业务数据 tenantId、当前登录上下文是否一致                                                                                                            |
| 图片能下载但缩略图裂图       | 是否把受保护的 `previewUrl` 或 `downloadUrl` 直接交给 `<img>`；应升级并使用 `MUpload`，由组件按文件 ID 获取预览元数据或通过鉴权下载生成临时 `blob:` 地址                |
| 图片能下载但不能在线预览     | 前端是否使用预览入口，后端 MIME 类型和预览类型是否匹配                                                                                                                  |
| 点击预览触发下载             | 是否把 `/api/file/files/download` 或 `/file/files/download` 写入了 `previewUrl`；详情预览应使用有效 `previewUrl` 或文档预览服务链接，没有可用预览地址时展示下载查看提示 |
| ZIP 打包失败                 | `entries.path` 是否为空、重复、包含绝对路径或 `..`，源文件是否处于可下载的已完成状态                                                                                    |
| PDF 合并失败                 | `targetFormat` 是否为 `PDF`，源文件是否为 PDF、JPG/JPEG、PNG、TIFF、DOC、DOCX，fileproc 转换和 PDF 合并能力是否已配置，源文件是否处于可下载的已完成状态                 |
| POI 5 解析 xlsx/docx 抛 `NoSuchFieldError ... DocumentFactory Factory` | 应用依赖树是否包含 `org.apache.poi:ooxml-schemas`；升级 `mango-file-preview-engine` 到包含 Issue #1171 修复的版本后删除应用 POM 中手工添加的 `ooxml-schemas` 排除，见 [File Preview README](../../../mango/mango-platform/mango-file-preview/README.md) |

## 10. 验证命令

```bash
mvn -f mango/pom.xml -pl mango-platform/mango-file -am test
mvn -f mango/pom.xml -pl mango-platform/mango-file-preview -am test
pnpm -F @mango/file build
pnpm -F @mango/file test
```

模块验证入口：

- [File 验证方式](../../../mango/mango-platform/mango-file/README.md)
- [File Preview 验证方式](../../../mango/mango-platform/mango-file-preview/README.md)
- [Frontend File 验证方式](../../../mango-ui/packages/file/README.md)
- [File Components 验证方式](../../../mango-ui/packages/file/src/components/README.md)

## 11. 关联规则

- [能力说明维护规范](../../../mango-pmo/rules/08-capability-docs.md)
- [AI 交付质量规则](../../../mango-pmo/rules/05-ai-delivery-quality.md)
- [后端代码文件引用规则](../../../mango-pmo/rules/backend/01-code.md#51-文件引用规则)
- [后端 API 文件字段规则](../../../mango-pmo/rules/backend/03-api.md#22-文件字段规则)
- [前端文件上传与回显规则](../../../mango-pmo/rules/frontend/01-vue-code.md#41-文件上传与回显规则)

## 12. 历史变更

详细版本影响见[文件上传表单历史变更索引](../../changelog/business-integration/file-upload-form.md)。

> Issue #1207 影响说明：文件中心新增按 `fileId` 编辑文件信息和替换内容能力，业务方仍只保存 `fileId`，既有上传、回显、预览、下载契约不变；替换需要 `file:files:replace` 权限。

> Issue #1098 影响说明：资源声明的 `sync-mode` 收敛为 `SYNC_ALWAYS` / `SYNC_ONCE`（旧值 `AUTO`、`INIT_ONLY`、`MANUAL`、`LOCKED` 仍可读取并映射）。本场景涉及的数据初始化、租户边界、权限判定与页面行为不变。
> Issue #1361 影响说明：预览取源的信任门改为按通道分工——`fileId` 形态只校验票据是否仍可用（只读、不取流、不消费），票据无效或过期在门处直接 403，不再进入引擎解包、转换与落盘；`url` 形态的 host/目录校验不变。本场景（业务只保存 `fileId`、上传/回显/预览/下载）的调用契约不变。
> Issue #1363 影响说明：前端预览组件契约收敛到 `fileId`——`FilePreviewPanel` / `MangoFilePreviewDialog` 只需传 `file-id`，组件按后端 `preview-link` 返回的 `renderMode`（`PDF`/`IMAGE`/`VIDEO`/`AUDIO`/`PAGE`/`CONVERTING`/`NOT_SUPPORTED`）选择渲染器，不再让业务判断该给哪个地址字段；`previewUrl`/`documentPreviewUrl`/`directPreviewUrl` 等地址类 props 进入弃用路径（保留一个 major 周期，每次挂载提示一次）。本场景的调用契约不变：业务仍只保存和透传 `fileId`。
> Issue #1362 影响说明：`fileId` 成为取源的唯一主路径，独立部署的预览引擎可装载 `mango-file-preview-starter-remote` 并按票据远程直取源文件，不再需要回退成 `url` 形态；`url` 通道保留为兼容兜底，启用时需显式配置 `mango.file-preview.source-base-url`，缺失时签发直接返回业务码 `180004`，不再静默推断请求地址。本场景的调用契约不变：业务仍只保存和透传 `fileId`。
> Issue #1369 影响说明：预览页内的子资源地址统一收敛到单一前缀 `/preview-file/**`（引擎落盘文件），图片与音视频不再把取源票据当图片地址，`fileId` 通道下的 `xlsx`/`csv` 改由平台转换为 PDF 后用 PDF.js 展示（`renderMode` 为 `CONVERTING`）。无影响：本场景的调用契约不变，业务仍只保存和透传 `fileId`，不需要自行拼 `previewUrl` 或 `/preview-file/**` 地址；`renderMode` 取值集合不变。
> Issue #1369 影响说明（转换任务）：`fileId` 通道下表格的转换任务与渲染分派共用同一份格式判定，`renderMode` 为 `CONVERTING` 时必定产出 `preview-artifact`，不会出现「任务成功但没有产物、页面又回落引擎表格页」的中间态。无影响：调用契约与 `renderMode` 取值集合不变。

预览取源：内嵌引擎（同进程装配 `mango-file-preview-starter` 与 `file-preview-engine`）下预览地址用 `fileId` + 短期票据，这类请求没有网络地址可供站点校验，因此不需要把 Mango 对外域名加进 `trust.host`；票据无效或过期时取源失败返回 `180002`。独立部署引擎装载 `mango-file-preview-starter-remote` 并开启 `mango.file-preview.remote.enabled`（配 `mango.file-preview.remote.base-url`）后同样是 `fileId` 形态，按票据远程直取；只有既不装取源实现又关掉 `internal-source-enabled` 时才回退 `url` 形态，此时需配置 `mango.file-preview.source-base-url`。业务侧只透传 `fileId`，不要自行拼预览地址。

## 预览取源的信任门（fileId 通道）

本场景的表单上传与预览地址拼装规则**本次无变化**，仅记录新增的校验口径，便于排障：

- `fileId` 形态的预览请求在引擎信任门只校验**取票是否仍然可用**（存在且未过期），只读、不取流、不消费令牌；票据无效或过期在门处直接 `403`，不会进入引擎的解包、转换与落盘环节。
- `url` 形态不变，仍按 `trust.host` 与信任目录校验；该形态仅作兼容兜底，启用时需显式配置 `mango.file-preview.source-base-url`（缺失报 `180004`）。
- 独立部署引擎的远程直取通过 `GET /file-preview/sources?token=…` 流式取源（票据有效性由该接口在取流时校验，不额外提供有效性探测端点）；该路径不经登录态鉴权，凭据是短期一次性票据本身，业务侧不感知。
- 业务侧无需改动：一如既往通过 `GET /file-preview/page?fileId=…` 拿到预览页，票据由平台签发与续期。

> Issue #1363 影响说明（文案与告警）：预览组件的弃用提示与 `renderMode` 文档表述按「业务只给 `fileId`」收敛——`MangoFilePreviewDialog` 自身也会对地址类 props 输出弃用提示，`renderMode` 表不再暗示业务需提供预览地址。无影响：组件入参、`renderMode` 取值与后端契约均不变，业务只需继续传 `fileId`。
> Office 转换开关归属说明（无影响）：kk 预览引擎的 Office 插件由 `KK_OFFICE_PLUGIN_ENABLED`（`office.plugin.enabled`，缺省 `true`）控制，平台 fileproc/JODConverter 由 `MANGO_FILEPROC_CONVERT_OFFICE_TO_PDF_ENABLED` 控制，两族变量不再串用；CLI 模板固定写成 `office.plugin.enabled: ${KK_OFFICE_PLUGIN_ENABLED:false}`（默认关闭；该键缺失时引擎按 `matchIfMissing` 视为启用），脚手架生成的 dev manifest 也用 `KK_OFFICE_PLUGIN_ENABLED`。本场景的上传接口、`fileId` 契约、预览页地址与验收点均不变，仅排障时按上述归属定位开关。

> 预览基地址与表格渲染变化说明：引擎页面里的脚本、样式与 `/preview-file/**` 子资源按代理转发头（`X-Forwarded-Host`/`X-Forwarded-Proto`/`X-Forwarded-Prefix`）解析出的基地址拼装，经前端 dev server 或 Nginx 代理访问时不再指向代理自身地址；同时 `fileId` 通道下的 `xlsx`/`csv` 恢复引擎表格页面，`renderMode` 由 `CONVERTING` 改为 `PAGE`。业务影响：调用契约不变，业务仍只保存和透传 `fileId`；若前端按 `renderMode` 分派渲染器，`PAGE` 走内嵌页面（iframe）分支即可，无需新增判断。代理部署需要把上述转发头透传给应用与引擎，否则压缩包目录、图片与视频子资源会在浏览器侧 404。
> Issue #1380 影响说明：独立部署（应用与预览引擎分进程）时，图片/音视频/压缩包等由引擎出页，预览跳转带 `mango.file-preview.engine-public-base-url` 配置的引擎 origin；PDF 与 Office 转换产物仍由应用出页（`preview-artifact`），引擎不参与。内嵌部署（不配置该 key）行为不变。

> 压缩包内文件预览说明（业务契约不变）：压缩包条目由预览引擎按自身解包目录读取，不再回源业务站点，因此业务无需把自身域名加入 `trust.host`，也无需为包内文件另建下载端点；条目取不到时提示「预览服务取不到该文件（可能已被清理），请重新打开压缩包或下载原文件」，转换未启用提示「未启用 Office 转换，可下载查看」，类型不支持提示「该类型暂不支持在线预览，可下载查看」——三类不再统一兜底成「文件不存在或已被删除」。上传接口、`fileId` 契约、预览页地址与验收点均不变；反代需透传 `X-Forwarded-*` 并把 `/api/*` 转给预览应用。
> 压缩包条目参数非法时的失败形态（无影响）：条目地址里的 `kkCompressfileKey`/`kkCompressfilepath` 若带 `..` 段，过滤器直接 403；即便被已授信站点放行，解析失败也按上面的「取不到该文件」提示返回，不再出现 500。业务侧无需改动。

> Office 转换来源（无影响）：预览的 docx/xlsx/pptx → PDF 由 fileproc 的 Aspose 转换器完成（`office.plugin.enabled` 默认 false，镜像无需安装 LibreOffice），转换产物仍由应用出页；上传接口、`fileId` 契约与权限边界均不变。中文字体缺失由 Aspose 字体替换表映射到 Noto/文泉驿，不改变渲染入口。

> Issue #1532 影响说明（业务契约不变）：压缩包内 `doc`/`docx`/`ppt`/`pptx`/`odt`/`ods`/`odp` 条目预览与单独上传的 Office 文件一致——引擎 Office 插件未启用时回退平台 `ConvertApi` 转 PDF 展示（`OfficePdfConverters`），不再出现「Mango 文件预览暂未启用 Office 转换能力」而包内同类型文件单独却可预览的差异；仅在没有任何可用转换实现时才提示未启用转换。失败页（未启用转换 / 引擎回源失败 / 类型不支持）均提供「下载文件」入口，走 `GET /file-preview/files/preview-source?token=...`（源文件 token 鉴权、附件下载），压缩包条目下载为 `/compressed-file?...&download=true`。上传接口、`fileId`/`fileIds` 契约、权限与租户边界不变。

> PDF 签章拖拽定位组件影响说明（上传与预览契约不变）：`@mango/file` 新增 `MangoPdfStampLocator` 公共组件与 `previewContentByToken`、`previewProgress`、`previewArtifact` 预览令牌接口封装。业务表单仍只保存 `fileId`，上传、回显、预览、下载接口和权限、租户边界不变；需要在 PDF 页面上放置或调整签章位置时，将 `fileId`、签章模板与回显位置通过 props 传入组件，组件按预览令牌契约读取文件后由 `confirm` 回调返回页码与毫米坐标，坐标随业务表单自行保存。
