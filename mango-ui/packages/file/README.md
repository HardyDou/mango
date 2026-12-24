# @mango/file

> **场景 / 路径：** `MUpload -> fileId -> 业务表单 -> FilePreviewPanel`。
>
> **边界 / 源码：** 组件只处理文件交互；租户、权限、归属和地址安全由后端负责。入口为 [`MUpload.vue`](./src/components/MUpload.vue)。先看“3. 集成形态”和“4. 接入方式”。

`@mango/file` 是 Mango 文件能力的前端接入包，提供文件管理页面、存储配置页面、文件设置页面、上传组件、预览组件和 API 封装。

## 1. 概览

这个包有三种集成形态：

| 标识                 | 内容                                                                                                                            |
| -------------------- | ------------------------------------------------------------------------------------------------------------------------------- |
| `admin-pages`        | 文件管理、存储配置、文件设置页面。                                                                                              |
| `business-component` | `MUpload`、`MangoAttachmentUploadGrid`、`MangoFileList`、`MangoFilePreviewDialog`、`FilePreviewPanel`、`MangoPdfStampLocator`。 |
| `api-client`         | 文件、存储配置、文件设置接口封装。                                                                                              |

`admin-pages` 面向 Mango 管理后台；官网、营销站或独立前台项目通常不应直接复用这些管理页面。业务页面需要上传或预览文件时，优先使用 `MUpload` 和 `FilePreviewPanel`。

## 2. 功能清单

| 能力                                                           | 使用入口                                                             |
| -------------------------------------------------------------- | -------------------------------------------------------------------- |
| 文件记录分页、详情、上传、下载、编辑信息、替换内容、归档、删除 | `FileView`、`useFileApi` / `createFileApi`。                         |
| 存储配置分页、详情、新增、编辑、删除、测试、设为默认           | `FileStorageView`、`useFileStorageApi` / `createFileStorageApi`。    |
| 上传限制、秒传、直传、访问、预览、归档策略                     | `FileSettingsView`、`useFileSettingsApi` / `createFileSettingsApi`。 |
| 业务表单上传附件或图片                                         | `MUpload`。                                                          |
| 详情页预览图片、PDF、音视频或文档                              | `FilePreviewPanel`。                                                 |
| 工作流运行时表单上传字段                                       | `MUpload`。                                                          |
| 按资料分类进行卡片式上传                                       | `MangoAttachmentUploadGrid`。                                        |
| 在 PDF 页面上拖拽定位签章                                      | `MangoPdfStampLocator`。                                             |

## 3. 集成形态

`admin-pages`：

- 从 `@mango/file` 的 `admin-pages` 子入口导入 `registerMangoFileAdminPages()`。
- 包内 registrar 通过 FE1 `@mango/admin-extension/core` 写入共享页面注册表；公开调用方式不变。
- 注册模块码是 `mango-file`。
- 页面 key 是 `file/files/index`、`file/storage-configs/index`、`file/settings/index`。

`business-component`：

- `MUpload` 负责选择文件、前端预检查、调用文件上传接口并回写文件 ID、token 或完整记录。
- `MUpload` 上传和回显只要求文件 ID、`previewUrl`、`downloadUrl` 这些业务字段；需要图片缩略图时，组件会按文件 ID 获取预览元数据，或通过鉴权下载生成临时 `blob:` 地址，不会把预览地址写入业务表单值。
- `FilePreviewPanel` 只要求传 `fileId`（或带 `id` 的文件记录）：组件调用一次 `GET /file-preview/files/preview-link`，按响应新增的 `renderMode`（`PDF`/`IMAGE`/`VIDEO`/`AUDIO`/`PAGE`/`CONVERTING`/`NOT_SUPPORTED`）选择渲染器，不再解析预览地址、也不按扩展名判断格式；同一 `fileId` 重复打开复用该响应。`previewUrl`/`documentPreviewUrl`/`directPreviewUrl` 等地址类 props 已弃用（仅在没有 `fileId` 时作为兜底，下一个 major 移除）。其余职责：元数据、受保护内容和文档预览地址加载期间使用 Element Plus 默认 loading，加载失败时在预览区域展示失败状态。图片默认直接使用无蒙层的内嵌 Element Plus Image Viewer，进入预览区即可缩放、旋转、切换适应模式和拖拽，不会要求用户再次点击图片打开覆盖层。预览区域只使用有效直连预览地址、鉴权 Blob 临时地址或文档预览服务地址；`preview-content`、`local-objects` 等需鉴权内容地址不会被当作原生 `src` 使用，`downloadUrl` 和 `fileApi.downloadUrl(id)` 只用于下载动作。

`api-client`：

- API 均通过注入的 `HttpClient` 创建，不再依赖全局 Axios 请求实例。
- Vue 组件使用 `useFileApi`、`useFileStorageApi` 和 `useFileSettingsApi`；非 Vue 代码使用对应的 `create*Api(httpClient)` 工厂。
- 宿主应用需要用 `MANGO_HTTP_CLIENT_KEY` 提供实例；上传请求默认使用 10 分钟总超时和 60 秒无进度超时，普通请求仍保持 HTTP 客户端的 30 秒默认值。
- `FileHttpError` / `MangoHttpError` 提供 `kind: 'timeout' | 'network' | 'protocol' | ...`，调用方可据此区分超时和业务失败。
- `fileApi`、`fileSettingsApi`、`fileStorageApi` 旧入口继续保留；存量业务未传入 `HttpClient` 时继续使用原有默认请求逻辑，无需修改代码。新代码可传入注入式 `HttpClient`。

URL 字段职责：

- `FileRecord.previewUrl` 是文件原始内容预览地址，适合图片、PDF、音视频等浏览器可直接内联展示的文件。
- `FileRecord.downloadUrl` 是文件下载地址，只用于下载动作。
- `FileRecord` 是业务可见文件记录，不包含 `storageType`、`bucketName`、`objectName`、`url`、`directPreviewUrl`、`directDownloadUrl` 等存储层或直连细节。
- 后端 `PROXY` 模式下，预览和下载是两个不同接口；后端 `DIRECT` 模式下，两个字段来自存储公开访问地址，可能相同。
- `FilePreviewPanel` 需要 Office 转换或文档预览服务时，会按文件 ID 获取预览元数据，并使用 `documentPreviewUrl`；这条链路不要求业务保存或理解存储公开访问字段。
- `fileSettingsApi` 封装文件中心运行时配置。

文档预览约定：`FilePreviewPanel` 对 PDF、Office 和其它文档统一使用
`/api/file-preview/files/preview-entry?token=...` 入口；入口内部负责 PDF.js 展示、异步转换状态和已生成产物复用。
图片、音视频、文本、HTML、表格及 CAD/STL 等直接支持的格式不经过 Office PDF 转换。文件配置页的
`previewMaxSize`（默认 200 MiB）只限制 DOC/DOCX/PPT/PPTX 的自动转换；超过限制时先提示下载或继续等待预览。
业务表单和业务表仍只保存 `fileId`，不保存预览 URL。

## 4. 接入方式

安装依赖：

```bash
pnpm add @mango/file
```

`@mango/admin-extension` 是本包的 `peerDependencies`，由宿主应用提供唯一版本；它与其余 Mango 包必须整套升级到同一发布批次，禁止只升单包。

注册管理页面：

```ts
import { registerMangoFileAdminPages } from '@mango/file/admin-pages';
import '@mango/file/style.css';

registerMangoFileAdminPages();
```

业务表单使用上传组件：

```vue
<script setup lang="ts">
import { ref } from 'vue';
import { MUpload } from '@mango/file';
import '@mango/file/style.css';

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
    :timeout-ms="10 * 60 * 1000"
    :inactivity-timeout-ms="60 * 1000"
  />
</template>
```

按资料分类使用卡片上传组件：

```vue
<script setup lang="ts">
import { ref } from 'vue';
import {
  MangoAttachmentUploadGrid,
  type MangoAttachmentUploadCategory,
  type MangoAttachmentUploadFile,
} from '@mango/file';
import '@mango/file/style.css';

const files = ref<MangoAttachmentUploadFile[]>([]);
const categories: MangoAttachmentUploadCategory[] = [
  { key: 'license', name: '营业执照', required: true, minFileCount: 1, maxFileCount: 1, formats: ['pdf'] },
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

组件支持 `grid` 和 `stacked` 两种布局，保留 `file-status`、`file-note` 插槽，以及 `validate()` 实例方法。它只回写附件关系，不会因为点击删除而删除文件中心中的物理文件。

详情页使用预览组件：

```vue
<script setup lang="ts">
import { FilePreviewPanel } from '@mango/file';
</script>

<template>
  <FilePreviewPanel :file-id="attachmentId" />
</template>
```

固定高度容器或弹框正文需要占满可用区域时，启用 `fit-container`：

```vue
<FilePreviewPanel :file-id="attachmentId" fit-container />
```

`fit-container` 默认关闭，不影响普通流式页面的自然高度。启用后，父容器需要提供可计算的高度；组件会占满可用宽高，
并让 PDF、Office iframe、图片和音视频随容器尺寸变化。现有
`--mango-file-preview-*` CSS 变量继续作为特殊场景的兼容覆盖入口，但启用该 prop 不要求手工设置变量。

图片预览不需要额外 prop：`FilePreviewPanel` 默认直接展示 Element Plus Image Viewer 的缩放、旋转、适应窗口、原始尺寸和
拖拽能力。Viewer 被限制在预览区域内，不 Teleport 到 `body`，不显示遮罩和关闭按钮，也不会在业务弹框上再次打开一层图片弹窗。

### 详情文件列表与预览弹框

`MangoFileList` 用于详情页的资料清单。它支持文本列、文件列、自定义列、多文件、选择、预览、下载和相邻资料分组合并：

```vue
<script setup lang="ts">
import { MangoFileList, type MangoFileListColumn } from '@mango/file';
import '@mango/file/style.css';

const columns: MangoFileListColumn[] = [
  { key: 'group', label: '资料分组', prop: 'group', mergeAdjacent: true, mergeBy: ['group'] },
  { key: 'name', label: '资料名称', prop: 'name' },
  { key: 'files', label: '文件', prop: 'files', type: 'files', fileMeta: ['version', 'uploadedAt'] },
];
const rows = [
  { key: '1', group: '申请资料', name: '营业执照', files: [{ fileId: '101', fileName: '营业执照.pdf' }] },
  { key: '2', group: '申请资料', name: '法人证件', files: [] },
];
</script>

<template>
  <MangoFileList :rows="rows" :columns="columns" selectable @selection-change="handleSelection" />
</template>
```

`mergeAdjacent` 只合并相邻行。默认按当前列 `prop` 比较；需要组合判断时配置 `mergeBy`。设置
`mergeAdjacentRows="false"` 会关闭整张表的合并。表头颜色使用 `--mango-table-header-bg` 和
`--mango-table-header-text`，会跟随消费系统的 Mango 主题。

`MangoFilePreviewDialog` 是可独立使用的文件预览弹框，接受 `fileId`、`file` 或 `preview`；文本文件也可以通过
`textContent` 直接展示。`MangoFileList` 已内置该弹框，普通列表消费方无需重复引入。

### 4.1 详情文件组件 API

`MangoAttachmentUploadGrid` 的完整字段、事件、插槽和 `validate()` 契约见[组件 API 文档](./src/components/README.md)。该组件只回写 `MangoAttachmentUploadFile[]` 附件关系；删除操作不会删除文件中心物理文件，`previewUrl`/`downloadUrl` 仅为运行时地址，不应持久化。

`MangoFileList` Props：

| 属性                    | 默认值      | 说明                                                                                                            |
| ----------------------- | ----------- | --------------------------------------------------------------------------------------------------------------- |
| `rows` / `columns`      | 必填        | 行数据和列配置。每行必须有唯一 `key`。                                                                          |
| `emptyText`             | `暂无文件`  | 空列表文案。                                                                                                    |
| `selectable`            | `false`     | 是否显示选择框。                                                                                                |
| `selectableWithoutFile` | `false`     | 无文件行是否也允许选择。                                                                                        |
| `mergeAdjacentRows`     | `true`      | 是否启用相邻行合并。                                                                                            |
| `tableStyle`            | `undefined` | `headerCellStyle`、`bodyCellStyle`、`borderRadius`、`contentMinHeight`、`contentPadding`、`contentLineHeight`。 |

列 `MangoFileListColumn` 字段：`key`、`label`、`prop`、`type`（`text | files | custom`）、`width`、`minWidth`、`align`、`fixed`、`showOverflowTooltip`、`emptyText`、`mergeAdjacent`、`mergeBy`、`slot`、`fileActionsSlot`、`fileMeta`（`fileSize | version | uploadedAt`）、`showPreview`、`showDownload`。文件对象字段为 `key?`、`fileId?`、`fileName?`、`fileUrl?`、`fileSize?`、`version?`、`uploadedAt?`；文件列应至少提供 `fileId` 或可解析的文件记录。

`mergeAdjacent` 只比较相邻行；未配置 `mergeBy` 时按当前列 `prop` 比较，配置后按指定字段组合比较。`mergeAdjacentRows=false` 会关闭整表合并，不改变原始 `rows`。

事件只有 `selection-change(rows: MangoFileListRow[])`。插槽 `cell-${column.slot}` 收到 `{ row, rowIndex, column, value, displayValue }`；`file-actions-${column.fileActionsSlot}` 收到 `{ row, rowIndex, column, file, fileIndex, hasFile }`。插槽只负责展示或操作扩展，预览/下载仍受列上的 `showPreview`、`showDownload` 和文件权限控制。

`MangoFilePreviewDialog` Props：

| 属性               | 默认值           | 说明                                                     |
| ------------------ | ---------------- | -------------------------------------------------------- |
| `modelValue`       | 必填             | 弹框显示状态，使用 `v-model`。                           |
| `title`            | `文件预览`       | 标题。                                                   |
| `fileId`           | `''`             | 文件 ID；组件据此加载预览。                              |
| `file` / `preview` | `null`           | 已加载的 `FileRecord` 或 `FilePreview`，可避免重复请求。 |
| `textContent`      | `''`             | 直接展示的文本内容。                                     |
| `showActions`      | `true`           | 是否显示下载等操作。                                     |
| `loading`          | `false`          | 外部加载态。                                             |
| `emptyText`        | `暂无可预览内容` | 无有效输入时的空状态。                                   |

输入优先级为 `fileId` / `file` / `preview`（任一有效文件输入）> `textContent`（仅在没有文件输入时展示）> `emptyText` 空状态；组件不会把临时预览地址写回业务对象。事件为 `update:modelValue(boolean)` 和弹框关闭后的 `closed`（无参数）。

适用边界：详情资料清单使用 `MangoFileList`，独立弹框使用 `MangoFilePreviewDialog`，分类资料表单使用 `MangoAttachmentUploadGrid`；通用表单上传仍使用 `MUpload`，固定区域的预览仍使用 `FilePreviewPanel`。这些组件都依赖文件中心后端的鉴权、租户隔离和预览接口，前端只负责展示与触发请求，不能绕过服务端权限。

## 5. 快速开始

1. 后端应用启用 `mango-file`，需要文档预览时同时启用 `mango-file-preview`。
2. 管理后台调用 `registerMangoFileAdminPages()`。
3. 打开“文件配置”页面设置 `maxSize`、扩展名黑白名单、秒传、直传、预览和归档策略。
4. 业务表单使用 `MUpload`，业务接口保存文件 ID 或业务自己的附件关系。
5. 详情页使用 `FilePreviewPanel` 回显文件预览和下载入口。

## 6. 配置说明

前端包没有独立配置文件。配置来自三个地方：

| 配置来源                                                                  | 用途                                                                       |
| ------------------------------------------------------------------------- | -------------------------------------------------------------------------- |
| `registerMangoFileAdminPages()`                                           | 注册文件模块管理页面。                                                     |
| `GET /file/settings`                                                      | 后端文件运行时配置，控制大小限制、分片、秒传、直传、访问、预览和归档策略。 |
| `FilePreviewPanel.previewProviderUrl` 或 `VITE_FILE_PREVIEW_PROVIDER_URL` | 文档预览服务地址兜底。                                                     |

限制上传大小：

- 管理端在“文件配置”页面保存 `maxSize`。
- 后端可配置 `mango.file.upload.max-size`。
- `MUpload.size`、`MUpload.sizes` 只是前端提前拦截，默认文件中心单文件上限为 10GB，最终以后端 `maxSize` 为准。

配置分片上传：

- 管理端在“文件配置”页面设置 `multipartEnabled` 和 `multipartThreshold`。
- 默认启用分片，默认临界值为 `20 * 1024 * 1024` 字节（20 MiB）。
- `fileApi.upload()` 和 `MUpload` 会读取当前租户运行时配置；关闭分片时改走普通上传。
- HTTP IP 等非安全上下文没有 Web Crypto 时，前端不再因 SHA-256 计算失败中断，而是省略客户端哈希并走 `SERVER_CHUNK`。本次上传不能预先秒传，服务端合并后会补算哈希，后续上传可继续秒传。

开启秒传：

- 管理端在“文件配置”页面打开 `instantUploadEnabled`，并设置 `instantUploadScope`。
- 后端可配置 `mango.file.upload.instant-upload-enabled`。
- 前端上传会话会提交 `fileHash`，后端命中后返回 `instant=true` 和 `fileRecord`。

开启直传：

- 管理端在“文件配置”页面打开 `directUploadEnabled`。
- 对象存储支持 multipart 时，前端会使用分片签名链路；否则走服务端分片接收。

## 7. API 与扩展

页面导出：

| 导出               | 标识          | 页面 key                     |
| ------------------ | ------------- | ---------------------------- |
| `FileView`         | `admin-pages` | `file/files/index`           |
| `FileStorageView`  | `admin-pages` | `file/storage-configs/index` |
| `FileSettingsView` | `admin-pages` | `file/settings/index`        |

组件导出：

| 导出                        | 标识                 | 用途                                           |
| --------------------------- | -------------------- | ---------------------------------------------- |
| `MangoFileList`             | `business-component` | 配置化详情文件列表、相邻分组合并、预览和下载。 |
| `MangoFilePreviewDialog`    | `business-component` | 文件或文本内容预览弹框。                       |
| `MangoAttachmentUploadGrid` | `business-component` | 按资料分类的卡片式点击/拖拽上传。              |
| `MangoPdfStampLocator`      | `business-component` | PDF 页面签章拖拽定位、回显与坐标回传。         |
| `MUpload`                   | `business-component` | 上传文件并回写 ID、token 或记录。              |
| `FilePreviewPanel`          | `business-component` | 预览、下载和打开文件。                         |

`fileApi`：

| 方法                                                       | 接口                                              | 用途                                                                                                                         |
| ---------------------------------------------------------- | ------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------- |
| `page(params)`                                             | `GET /file/files/page`                            | 文件分页。                                                                                                                   |
| `detail(id)`                                               | `GET /file/files/detail`                          | 文件详情。                                                                                                                   |
| `preview(id)`                                              | `GET /file/files/preview`                         | 文件预览元数据。                                                                                                             |
| `previewLink(id)`                                          | `GET /file-preview/files/preview-link`            | 文档预览链接。                                                                                                               |
| `previewContentByToken(token, options?)`                   | `GET /file-preview/files/preview-content`         | 用预览令牌读取无需转换的原始预览内容，支持 `AbortSignal`。                                                                   |
| `previewProgress(token, options?)`                         | `GET /file-preview/files/preview-progress`        | 用预览令牌查询转换任务状态，支持 `AbortSignal`。                                                                             |
| `previewArtifact(token, options?)`                         | `GET /file-preview/files/preview-artifact`        | 用预览令牌读取已生成的 PDF 产物，支持 `AbortSignal`。                                                                        |
| `upload(file, params, options)`                            | `POST /file/files` 或上传会话链路                 | 上传单文件。                                                                                                                 |
| `uploadPolicy()`                                           | `GET /file/settings`                              | 读取当前租户分片策略。                                                                                                       |
| `uploadBatch(files, params, options)`                      | `POST /file/files/batch`                          | 批量上传小文件。                                                                                                             |
| `archive(id, reason)`                                      | `DELETE /file/files`                              | 归档。                                                                                                                       |
| `delete(ids)`                                              | `POST /file/files/delete`                         | 删除记录。                                                                                                                   |
| `updateRecord(command)`                                    | `PUT /file/files`                                 | 更新文件名、用途、访问级别、业务标记和目录，不改变内容。                                                                     |
| `replaceContent(file, params, options)`                    | `POST /file/files/replace` 或分片替换链路         | 保留文件 ID 替换内容；大文件自动走 `replaceFileId` 分片会话。                                                                |
| `createUploadSession(command)`                             | `POST /file/files/uploads`                        | 初始化分片上传和秒传。                                                                                                       |
| `createUploadPartSign(sessionId, partNumber, partSize)`    | `POST /file/files/uploads/{sessionId}/parts/sign` | 获取直传签名。                                                                                                               |
| `uploadServerPart(sessionId, partNumber, chunk, fileName)` | `POST /file/files/uploads/{sessionId}/parts`      | 服务端接收分片。                                                                                                             |
| `completeUploadPart(sessionId, command)`                   | `PUT /file/files/uploads/{sessionId}/parts`       | 确认直传分片。                                                                                                               |
| `completeUploadSession(sessionId)`                         | `POST /file/files/uploads/{sessionId}/complete`   | 完成上传。                                                                                                                   |
| `abortUploadSession(sessionId)`                            | `DELETE /file/files/uploads/{sessionId}`          | 取消上传。                                                                                                                   |
| `downloadUrl(id, options?)`                                | `/api/file/files/download?id=...`                 | 拼接下载地址；`options` 支持 `compression`（`none`/`low`/`standard`/`medium`/`high`/`extreme`）与 `perFileTargetSizeBytes`。 |
| `download(id, options?)`                                   | `GET /file/files/download`                        | 下载二进制；`options` 同上，由文件服务直接返回压缩后的内容。                                                                 |

`fileStorageApi`：

| 方法            | 接口                               |
| --------------- | ---------------------------------- |
| `page(params)`  | `GET /file/storage-configs/page`   |
| `detail(id)`    | `GET /file/storage-configs/detail` |
| `create(data)`  | `POST /file/storage-configs`       |
| `update(data)`  | `PUT /file/storage-configs`        |
| `delete(id)`    | `DELETE /file/storage-configs`     |
| `activate(id)`  | `PUT /file/storage-configs/active` |
| `test(command)` | `POST /file/storage-configs/test`  |

`fileSettingsApi`：

| 方法         | 接口                 |
| ------------ | -------------------- |
| `get()`      | `GET /file/settings` |
| `save(data)` | `PUT /file/settings` |

前端分片开关和临界值来自 `GET /file/settings`；接口失败时回退为启用分片、临界值 `20 * 1024 * 1024`。

## 8. 数据与初始化

这个前端包不包含数据库 migration。菜单、权限、存储默认配置和文件设置由后端 `mango-file` 初始化。

| 数据                               | 来源                                       |
| ---------------------------------- | ------------------------------------------ |
| 文件记录、目录、存储配置、文件设置 | 后端 `mango-file`。                        |
| 文档预览链接                       | 后端 `mango-file-preview`。                |
| 菜单和权限                         | 后端 migration 写入 `authorization_menu`。 |

菜单 component 和前端页面 key：

| 后端菜单 component                       | 前端页面 key                 |
| ---------------------------------------- | ---------------------------- |
| `@/views/file/files/index.vue`           | `file/files/index`           |
| `@/views/file/storage-configs/index.vue` | `file/storage-configs/index` |
| `@/views/file/settings/index.vue`        | `file/settings/index`        |

## 9. 管理入口

文件模块访问基线：

| 范围                                                                 | 访问要求                                                                                                                                                                                                      |
| -------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 详情、上传、批量、秒传、分片、预览、下载、打包、合并、运行时设置读取 | 登录即可，不要求角色权限码                                                                                                                                                                                    |
| 跨域预览、下载                                                       | 直接使用查询返回的存储安全签名 URL，默认有效期 24 小时                                                                                                                                                        |
| 文件管理                                                             | `file:files:list`、`file:files:archive`、`file:files:delete`、`file:files:edit`、`file:files:replace`                                                                                                         |
| 目录                                                                 | `file:directories:list`、`file:directories:add`、`file:directories:edit`、`file:directories:delete`                                                                                                           |
| 存储配置                                                             | `file:storage-configs:list`、`file:storage-configs:query`、`file:storage-configs:add`、`file:storage-configs:edit`、`file:storage-configs:delete`、`file:storage-configs:active`、`file:storage-configs:test` |
| 设置管理                                                             | `file:settings:edit`                                                                                                                                                                                          |

前端只负责页面注册、按钮显隐和交互展示。租户、目录、文件状态、访问级别、业务归属和下载权限由后端校验。

## 10. 问题排查

**上传大小被拒**

以后端 `GET /file/settings` 返回的 `maxSize` 为准。组件 `size` 只是提前拦截。

**秒传没有命中**

检查后端是否开启 `instantUploadEnabled`，以及上传会话是否提交了 `fileHash`。

**页面空白或 404**

确认业务 admin app 调用了 `registerMangoFileAdminPages()`，再检查菜单 component 和页面 key 映射。

**上传、预览或下载接口返回 401/403**

确认当前用户已登录，并检查文件状态、访问级别、租户和业务归属。基础文件接口不再依赖 `file:files:upload`、`file:files:query` 或 `file:files:download` 角色权限；跨域预览和下载直接使用查询返回的安全签名 URL，过期后重新查询文件记录。

**编辑弹窗保存失败**

先确认文件名扩展名未变化，业务参数是合法 JSON。选择新文件时，替换接口要求扩展名与原记录一致，并受 `maxSize` 限制；大文件会走分片替换，失败时检查上传会话是否携带 `replaceFileId`。

**文档预览打不开**

检查 `mango-file-preview`、`previewProviderUrl` 和 `/file-preview/files/preview-link`。

**点击预览却触发浏览器下载**

先看 `preview-link` 返回的 `renderMode`：`NOT_SUPPORTED` 表示后端无法判定渲染类型，组件展示下载提示属预期；若业务仍在用已弃用的地址类 props，检查是否把 `/api/file/files/download` 或 `/file/files/download` 写进了 `previewUrl`（`FilePreviewPanel` 会拒绝把下载接口当预览地址）。迁移到 `fileId` 后不再需要关心地址形态。

## 11. 相关文档

- [文件组件 README](./src/components/README.md)
- [Mango File 后端 README](../../../mango/mango-platform/mango-file/README.md)
- [Mango File Preview README](../../../mango/mango-platform/mango-file-preview/README.md)
- [能力说明维护规范](../../../mango-pmo/rules/08-capability-docs.md)

## 12. 变更影响记录

| 版本 / 事项                     | 保持不变或新增                                                                                                                                              |
| ------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Issue #805                      | registrar 改用 FE1 `@mango/admin-extension/core`；页面 key、API、权限和组件用法不变。                                                                       |
| `@mango/file@1.0.31`            | 新增 `FilePreviewPanel.fitContainer`；图片预览改为内嵌 Viewer；文件 ID、权限、下载和转换 API 不变。                                                         |
| `@mango/file@1.0.21` / `1.0.26` | 预览弹框支持自有滚动和新窗口预览；移除 `downloadPermission`，访问仍由后端校验。                                                                             |
| npm lock-sync release           | 上传、预览、下载采用登录级访问基线；管理、归档、删除、目录和配置继续使用细粒度权限。                                                                        |
| Issue #1207                     | 文件列表新增“编辑”：可修改文件信息并通过上传替换同一 `fileId` 的内容；新增 `file:files:edit`、`file:files:replace`，上传、预览、下载和既有管理权限不变。    |
| 2026-12-24 PDF 签章定位         | 新增 `MangoPdfStampLocator` 组件与 `previewContentByToken` / `previewProgress` / `previewArtifact` API；签章类型与回显位置由 props 传入，通过回调回传坐标。 |
