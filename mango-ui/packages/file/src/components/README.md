# @mango/file Components

本入口说明 `@mango/file` 的公共组件：`MUpload`、`MangoAttachmentUploadGrid`、`FilePreviewPanel` 和 `MangoPdfStampLocator`。它们用于业务表单上传文件、按资料分类上传、详情页预览文件、工作流运行时表单上传附件，以及在 PDF 页面拖拽定位签章。

## 1. 概览

这里的能力属于 `business-component`。管理页面注册请使用包根目录 README 中的 `admin-pages` 入口。

## 2. 功能清单

| 能力         | 导出                                                                                     |
| ------------ | ---------------------------------------------------------------------------------------- |
| 普通文件上传 | `MUpload`                                                                                |
| 分类卡片上传 | `MangoAttachmentUploadGrid`                                                              |
| 预览文件     | `FilePreviewPanel`                                                                       |
| PDF 签章定位 | `MangoPdfStampLocator`                                                                   |
| 上传组件类型 | `UploadColumn`、`UploadColumnKey`、`UploadDisplay`、`UploadSizeRules`、`UploadValueType` |

### 分类卡片上传

`MangoAttachmentUploadGrid` 用于“按资料分类上传文件”的卡片场景。它保持每个分类独立的文件规则，支持点击或拖拽上传、单文件替换、多文件限制、格式/大小校验、预览、删除和必填校验。上传底层复用 `fileApi.upload()`，因此沿用 Mango 文件 API 的普通上传、分片上传和秒传策略。

组件只负责分类卡片交互和附件值回写，不负责保存业务表单，也不删除文件中心中的物理文件。业务方通过 `purpose`、`access-level`、`biz-type`、`biz-id`、`biz-meta` 和 `directory-id` 传递文件归属信息。

```vue
<script setup lang="ts">
import { ref } from 'vue';
import {
  MangoAttachmentUploadGrid,
  type MangoAttachmentUploadCategory,
  type MangoAttachmentUploadFile,
  type MangoAttachmentUploadGridExpose,
} from '@mango/file';

const files = ref<MangoAttachmentUploadFile[]>([]);
const gridRef = ref<MangoAttachmentUploadGridExpose>();
const categories: MangoAttachmentUploadCategory[] = [
  { key: 'license', name: '营业执照', required: true, minFileCount: 1, maxFileCount: 1, formats: ['pdf'] },
];
</script>

<template>
  <MangoAttachmentUploadGrid
    ref="gridRef"
    v-model="files"
    :categories="categories"
    purpose="contract-material"
    access-level="PRIVATE"
  />
</template>
```

公开 API 与原分类卡片上传能力保持一致：`v-model` 使用 `MangoAttachmentUploadFile[]`，事件包括 `change`、`uploading-change`、`success`、`error` 和 `remove`，插槽包括 `file-status` 与 `file-note`，实例方法为 `validate()`。布局通过 `layout="grid" | "stacked"` 控制，默认使用 `grid`。

组件选型边界：

| 场景                                           | 使用组件             | 说明                                                                                                                                                               |
| ---------------------------------------------- | -------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 业务表单上传、附件列表、图片缩略图回显         | `MUpload`            | 负责选择、上传、回写和上传列表展示。点击上传列表文件时，组件内部按文件记录打开可用预览地址，不渲染 `FilePreviewPanel`。                                            |
| 业务详情页、只读附件区、后台文件管理预览内容区 | `FilePreviewPanel`   | 负责按文件 ID 或预览元数据展示图片、PDF、音视频和文档预览，并提供下载、新窗口预览能力。图片默认直接显示无蒙层的内嵌 Image Viewer。它是内容面板，不是完整弹框组件。 |
| 后端在线预览服务                               | `mango-file-preview` | 提供 `/file-preview/files/preview-link` 和 `/file-preview/files/preview`，不是前端 Vue 组件。前端组件通过 `fileApi.previewLink()` 或预览元数据消费它。             |

Issue #411 的布局优化目标是 `FilePreviewPanel` 及文件管理页承载它的预览弹框；如果业务页面看到的是 `MUpload` 上传列表点击后的新窗口预览，需要按 `MUpload` 的预览行为另行评估，与 `FilePreviewPanel` 布局无关。

正确用法：

| 需求             | 推荐方式                                                                                                                                        | 边界                                                                                                  |
| ---------------- | ----------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------- |
| 在详情页内嵌预览 | 直接使用 `<FilePreviewPanel :file-id="fileId" />`                                                                                               | 页面负责外围标题和布局，组件负责预览内容、下载和新窗口预览。                                          |
| 在弹框中预览文件 | 使用统一的文件预览弹框入口；当前缺少公共 `FilePreviewDialog` 时，业务外层 `el-dialog` 只做标题、尺寸和确认动作包装，内部放置 `FilePreviewPanel` | 不要在业务页重新实现 PDF/iframe/img 预览逻辑，不要复制 `FilePreviewPanel` 内部能力。                  |
| 上传列表点击文件 | 使用 `MUpload` 自带预览行为                                                                                                                     | 这是上传组件交互，不等同于详情预览弹框。需要弹框式预览时，应在业务详情区另行接入 `FilePreviewPanel`。 |

弹框包装约定：

- 外层弹框负责业务标题、文件名、版本、确认/取消等业务动作。
- `FilePreviewPanel` 负责文件展示、下载和新窗口预览；元数据、受保护内容和文档预览地址加载期间使用 Element Plus 默认 loading，加载失败时在预览区域展示失败状态。
- 外层弹框如果隐藏 `FilePreviewPanel` 自带操作区，需接管并透传下载、新窗口预览能力，避免只保留部分按钮；没有可用预览地址时，新窗口预览按钮保持渲染但处于禁用态。
- 固定高度容器或弹框正文使用 `fit-container`，父容器负责提供可计算高度，组件负责填满剩余区域并随父容器缩放。
- `--mango-file-preview-*` CSS 变量继续作为特殊场景的兼容覆盖入口；启用 `fit-container` 不要求手工设置这些变量。
- 图片直接展示 Element Plus Image Viewer，不需要点击图片再次打开覆盖层；Viewer 只占用预览内容区，不显示遮罩和关闭按钮。
- 业务页面把可展示预览地址传入预览内容区；`/file/files/download` 用于下载动作。

## 3. 接入方式

引入组件和样式：

```ts
import '@mango/file/style.css';
import { FilePreviewPanel, MUpload } from '@mango/file';
```

上传并保存文件 ID：

```vue
<script setup lang="ts">
import { ref } from 'vue';
import { MUpload } from '@mango/file';

const fileIds = ref<string[]>([]);
</script>

<template>
  <MUpload v-model="fileIds" value-type="id" :count="5" />
</template>
```

完整上传用法：

```vue
<MUpload
  v-model="attachments"
  value-type="record"
  display="table"
  :count="10"
  fmt="pdf,doc,docx,png,jpg"
  size="50MB"
  purpose="contract"
  access-level="PRIVATE"
  biz-type="contract"
  :biz-id="contractId"
  :biz-meta="{ source: 'contract-form' }"
  :directory-id="directoryId"
  @success="handleUploadSuccess"
  @error="handleUploadError"
/>
```

预览文件：

```vue
<FilePreviewPanel :file-id="fileId" />
```

填满固定尺寸容器：

```vue
<div class="preview-container">
  <FilePreviewPanel :file-id="fileId" fit-container />
</div>

<style scoped>
.preview-container {
  display: flex;
  width: 60vw;
  height: 65vh;
  min-width: 0;
  min-height: 0;
}
</style>
```

## 4. 参数与事件

### `MangoAttachmentUploadGrid`

组件只维护“资料分类 -> 文件记录”的前端值，不提交业务表单，也不删除文件中心中的物理文件。业务提交时应从 `fileId` 或附件关系字段组装自己的 Command。

#### Props

| Prop                 | 类型                                | 默认值    | 说明                                           |
| -------------------- | ----------------------------------- | --------- | ---------------------------------------------- |
| `modelValue`         | `MangoAttachmentUploadFile[]`       | `[]`      | 当前分类附件值，支持 `v-model`。               |
| `categories`         | `MangoAttachmentUploadCategory[]`   | `[]`      | 资料分类及每类上传规则。空数组显示空态。       |
| `purpose`            | `string`                            | 未设置    | 文件用途，透传给文件中心。                     |
| `accessLevel`        | `string`                            | `PRIVATE` | 文件访问级别。                                 |
| `bizType`            | `string`                            | 未设置    | 文件归属业务类型。                             |
| `bizId`              | `string \| number`                  | 未设置    | 文件归属业务 ID。                              |
| `bizMeta`            | `Record<string, unknown> \| string` | 未设置    | 文件归属扩展元数据。                           |
| `directoryId`        | `string \| number`                  | 未设置    | 文件中心逻辑目录 ID。                          |
| `showPreviewActions` | `boolean`                           | `true`    | 是否显示预览弹框的下载/新窗口操作。            |
| `disabled`           | `boolean`                           | `false`   | 不执行上传、替换和删除操作，但仍展示已有文件。 |
| `layout`             | `'grid' \| 'stacked'`               | `'grid'`  | 卡片排列方式。                                 |

#### `MangoAttachmentUploadCategory`

| 字段                         | 类型       | 默认值  | 说明                                         |
| ---------------------------- | ---------- | ------- | -------------------------------------------- |
| `key`                        | `string`   | 必填    | 分类稳定标识，不能与其它分类重复。           |
| `name`                       | `string`   | 必填    | 分类展示名称。                               |
| `required`                   | `boolean`  | `false` | 是否参与 `validate()` 必填校验。             |
| `minFileCount`               | `number`   | `1`     | 最少文件数；仅在 `required` 时参与必填校验。 |
| `maxFileCount`               | `number`   | `1`     | 最大文件数；超出时拒绝继续添加。             |
| `formats`                    | `string[]` | `[]`    | 扩展名白名单，例如 `['pdf', 'docx']`。       |
| `accept`                     | `string`   | 未设置  | 原生文件选择器的 MIME/扩展名限制。           |
| `maxFileSizeMb`              | `number`   | 未设置  | 单文件大小上限，单位 MiB。                   |
| `allowSingleFileReplacement` | `boolean`  | `true`  | 单文件分类再次上传时是否允许替换。           |
| `requirementLabel`           | `string`   | 未设置  | 分类规则提示文案。                           |
| `description`                | `string`   | 未设置  | 分类说明文案。                               |
| `selectionHint`              | `string`   | 已废弃  | 兼容字段；卡片不再渲染，改用 `description`。 |

#### `MangoAttachmentUploadFile`

| 字段          | 类型     | 说明                                                           |
| ------------- | -------- | -------------------------------------------------------------- |
| `categoryKey` | `string` | 所属分类 `key`。                                               |
| `fileId`      | `string` | 文件中心记录 ID；业务持久化应使用该字段或附件关系。            |
| `fileName`    | `string` | 原始文件名。                                                   |
| `fileExt`     | `string` | 文件扩展名，可选。                                             |
| `fileSize`    | `number` | 文件大小，单位字节，可选。                                     |
| `previewUrl`  | `string` | 当前页面临时预览地址，可选；业务持久化使用文件字段或附件关系。 |
| `downloadUrl` | `string` | 当前页面临时下载地址，可选；业务持久化使用文件字段或附件关系。 |

#### Events、slots 和 expose

| 类型    | 名称                | 参数                          | 说明                                                                   |
| ------- | ------------------- | ----------------------------- | ---------------------------------------------------------------------- |
| v-model | `update:modelValue` | `MangoAttachmentUploadFile[]` | 附件值变化。                                                           |
| event   | `change`            | `MangoAttachmentUploadFile[]` | 上传成功或删除后返回完整附件值。                                       |
| event   | `uploading-change`  | `boolean`                     | 是否存在上传中的分类。                                                 |
| event   | `success`           | `(file, category)`            | 单个文件上传成功。                                                     |
| event   | `error`             | `(error, category)`           | 单个文件上传失败；组件保留其它已成功文件。                             |
| event   | `remove`            | `file`                        | 从当前附件值移除文件；不删除物理文件。                                 |
| slot    | `file-status`       | `{ file, category }`          | 覆盖分类卡片或文件行的状态区域。                                       |
| slot    | `file-note`         | `{ file, category }`          | 覆盖分类卡片或文件行的说明区域。                                       |
| expose  | `validate()`        | `boolean`                     | 所有必填分类满足最小数量返回 `true`，否则返回 `false` 并提示缺失分类。 |

格式、大小、数量校验失败时不会调用上传接口；后端 `GET /file/settings` 的限制仍是最终限制。`previewUrl`、`downloadUrl` 只用于当前页面展示或操作，不能作为业务数据长期保存。

`MUpload` props：

| Prop          | 类型                                                       | 默认值       | 含义                                    |
| ------------- | ---------------------------------------------------------- | ------------ | --------------------------------------- |
| `modelValue`  | `string \| string[] \| FileRecord \| FileRecord[] \| null` | 空           | 表单值。                                |
| `fmt`         | `string \| string[]`                                       | 空           | 前端扩展名限制，例如 `pdf,docx,png`。   |
| `count`       | `number`                                                   | `1`          | 最大文件数；大于 1 时允许多选。         |
| `size`        | `string \| number`                                         | 空           | 前端通用大小限制，支持字节数或 `20MB`。 |
| `sizes`       | `UploadSizeRules`                                          | 空           | 按文件类型设置大小限制。                |
| `display`     | `list \| thumbnail \| table \| drag`                       | `list`       | 展示样式。                              |
| `columns`     | `UploadColumn[] \| UploadColumnKey[]`                      | 默认列       | `display="table"` 时的列配置。          |
| `valueType`   | `id \| token \| record`                                    | `token`      | 回写值格式。                            |
| `auto`        | `boolean`                                                  | `true`       | 是否选择文件后立即上传。                |
| `readonly`    | `boolean`                                                  | `false`      | 只读展示。                              |
| `purpose`     | `string`                                                   | `attachment` | 上传用途。                              |
| `accessLevel` | `string`                                                   | `PRIVATE`    | 文件访问级别。                          |
| `bizType`     | `string`                                                   | 空           | 业务类型。                              |
| `bizId`       | `string \| number`                                         | 空           | 业务 ID。                               |
| `bizMeta`     | `object \| string`                                         | 空           | 业务元数据。                            |
| `directoryId` | `string \| number`                                         | 空           | 文件中心逻辑目录 ID。                   |
| `buttonText`  | `string`                                                   | `上传文件`   | 默认按钮文字。                          |

`valueType`：

| 值       | 回写内容            |
| -------- | ------------------- |
| `id`     | 文件记录 ID。       |
| `token`  | `mango-file:<id>`。 |
| `record` | 完整 `FileRecord`。 |

`MUpload` events：

| 事件                | 参数             | 含义               |
| ------------------- | ---------------- | ------------------ |
| `update:modelValue` | `value`          | v-model 更新。     |
| `change`            | `value, records` | 文件列表变化。     |
| `success`           | `record`         | 单个文件上传成功。 |
| `error`             | `error`          | 上传失败。         |

`MUpload` slots：

| Slot                | 含义               |
| ------------------- | ------------------ |
| `trigger`           | 默认上传触发器。   |
| `thumbnail-trigger` | 缩略图模式触发器。 |
| `drag-trigger`      | 拖拽模式触发器。   |

上传策略：

- `auto=true` 时，选择文件后调用 `fileApi.upload()`。
- `auto=false` 时，点击“上传到服务器”后提交。
- 小文件批量上传调用 `fileApi.uploadBatch()`。
- 单个文件或存在大文件时逐个上传，便于走分片链路。
- 分片开关和临界值读取 `GET /file/settings` 的 `multipartEnabled`、`multipartThreshold`；读取失败时默认启用并使用 `20MiB` 临界值。
- HTTP IP 等非安全上下文不能使用 Web Crypto 时，大文件自动省略客户端哈希并降级为服务端分片，不会因 `crypto.subtle` 不可用中断。
- 秒传命中时，后端返回 `instant=true` 和 `fileRecord`，组件直接回写。
- `fmt`、`size`、`sizes` 是组件预检查；`MUpload` 还会读取 `GET /file/settings` 的 `maxSize`（默认 10GB），存在两类限制时取较小值，后端仍做最终校验。

`FilePreviewPanel` props：

| Prop           | 类型                               | 默认值  | 含义                                           |
| -------------- | ---------------------------------- | ------- | ---------------------------------------------- |
| `fileId`       | `ApiId \| mango-file:<id> \| null` | 空      | 文件 ID 或 token，主入口。                     |
| `textContent`  | `string`                           | 空      | 未入库的纯文本内容，与 `fileId` 互斥。         |
| `file`         | `FileReference`                    | 空      | 仅用于展示文件名、大小，不参与渲染分派。       |
| `title`        | `string`                           | 空      | 面板标题，缺省取文件名。                       |
| `showActions`  | `boolean`                          | `true`  | 是否显示下载和新窗口预览操作。                 |
| `fitContainer` | `boolean`                          | `false` | 是否占满父容器可用宽高并让预览内容随容器缩放。 |

已弃用的地址类 props（`preview`、`previewUrl`、`documentPreviewUrl`、`directPreviewUrl`、
`previewProviderUrl`、`previewExternalExtensions`）：保留可用，仅在未传 `fileId` 时作为兜底展示，
每次渲染输出一次 `console.warn` 弃用提示（`MangoFilePreviewDialog` 每次打开都会重挂内部 panel，因此每次打开都会提示一次），**下一个 major 移除**。新代码只需传 `fileId`。

`FilePreviewPanel` events 和 expose：

| 名称                       | 参数                                  | 含义                 |
| -------------------------- | ------------------------------------- | -------------------- |
| `actions-change`           | `{ canDownload, canOpenInNewWindow }` | 操作可用状态变化。   |
| `openDownload()`           | 无                                    | 暴露方法，触发下载。 |
| `openPreviewInNewWindow()` | 无                                    | 暴露方法，打开预览。 |

预览规则：给 `fileId` 即可，渲染类型由后端决定。

组件只调用一次 `GET /file-preview/files/preview-link`，按响应中的 `renderMode` 选择渲染器，
不解析预览地址、不按扩展名自行判断格式。同一 `fileId` 重复打开预览会复用该响应（按
`expireSeconds` 提前 30 秒失效），不会重复请求。

| `renderMode`    | 渲染器                                             | 适用格式                                                                          |
| --------------- | -------------------------------------------------- | --------------------------------------------------------------------------------- |
| `PDF`           | iframe 加载组件内部预览地址的 PDF 阅读器页         | `pdf`                                                                             |
| `IMAGE`         | 内嵌 Element Plus Image Viewer（鉴权取流）         | `jpg`、`jpeg`、`png`、`gif`、`bmp`、`ico`、`jfif`、`webp`、`heic`、`avif`、`heif` |
| `VIDEO`         | 原生 `<video>`                                     | `mp4`、`flv`                                                                      |
| `AUDIO`         | 原生 `<audio>`                                     | `mp3`、`wav`                                                                      |
| `CONVERTING`    | iframe 加载组件内部转换页 + “文件正在转换”等待提示 | `doc`、`docx`、`ppt`、`pptx`、`odt`、`ods`、`odp`                                 |
| `PAGE`          | iframe 加载组件内部预览地址的引擎页面              | 压缩包、文本、表格及其它引擎支持的格式（如 `zip`、`txt`、`xlsx`）                 |
| `NOT_SUPPORTED` | 下载提示 + 下载按钮，不自动触发下载                | 无法解析扩展名（无法判定渲染类型）                                                |

上表「组件内部预览地址」指 `FilePreviewPanel` 自行从 `preview-link` 取得的地址，由组件统一取得与管理，业务只需传 `fileId`。

补充约定：

- 图片、视频、音频内容通过 `fileApi.previewContent(id)`（带 `Authorization` 头）取流后渲染为 Blob
  对象地址，不依赖 `MANGO_TOKEN` cookie，也不使用下载接口地址。
- 转换中的文件由后端预览页自行轮询，前端只展示等待提示，不重复提交转换任务。
- 未入库文本用 `textContent` 渲染；`file` 只用于展示文件名和大小。
- 没有可预览内容时展示空态，不会自动下载。

### PDF 签章拖拽定位

`MangoPdfStampLocator` 是弹框形态的 PDF 页面签章定位器：按 `fileId` 走 Mango 文件预览令牌契约加载 PDF（`PDF` 直接读取预览内容，`CONVERTING` 轮询转换进度后读取已生成的 PDF 产物），在页面上点选签章放下并拖动调整位置，输出页码与毫米坐标。组件不绑定业务签章枚举、图标、默认尺寸或表单字段，全部由宿主通过 props 传入，组件只负责渲染与交互。

```vue
<script setup lang="ts">
import { ref } from 'vue';
import { MangoPdfStampLocator, type MangoPdfStampPosition, type MangoPdfStampTemplate } from '@mango/file';
import '@mango/file/style.css';

const visible = ref(true);
const templates: MangoPdfStampTemplate[] = [
  {
    code: 1,
    label: '企业公章',
    icon: '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 120 120" />',
    widthMm: 38,
    heightMm: 38,
  },
];
const positions = ref<MangoPdfStampPosition[]>([{ code: 1, page: 1, x: 60, y: 240 }]);

function handleConfirm(next: MangoPdfStampPosition[]) {
  positions.value = next;
}
</script>

<template>
  <MangoPdfStampLocator
    v-model:visible="visible"
    :file-id="fileId"
    :templates="templates"
    :positions="positions"
    multi
    @confirm="handleConfirm"
  />
</template>
```

Props：

| Prop        | 类型                       | 默认值             | 说明                                                            |
| ----------- | -------------------------- | ------------------ | --------------------------------------------------------------- |
| `visible`   | `boolean`                  | 必填               | 弹框显隐，支持 `v-model:visible`。                              |
| `fileId`    | `string \| number \| null` | `null`             | 文件 ID 或 `mango-file:<id>` token，按 Mango 预览契约读取 PDF。 |
| `templates` | `MangoPdfStampTemplate[]`  | `[]`               | 可选签章定义列表，决定工具栏中的签章项。                        |
| `positions` | `MangoPdfStampPosition[]`  | `[]`               | 回显位置；`x`/`y` 为页面内章中心毫米坐标（PDF 原点在左下角）。  |
| `title`     | `string`                   | `PDF 签章位置设置` | 弹框标题。                                                      |
| `multi`     | `boolean`                  | `false`            | 是否允许一次定位多个签章。                                      |

类型：

| 类型                    | 字段                                                                                                                                   |
| ----------------------- | -------------------------------------------------------------------------------------------------------------------------------------- |
| `MangoPdfStampTemplate` | `code: string \| number`、`label: string`、`icon: string \| Component`（SVG 字符串或 Vue 组件）、`widthMm: number`、`heightMm: number` |
| `MangoPdfStampPosition` | `code: string \| number`、`page: number`（从 1 开始）、`x: number`、`y: number`（毫米）                                                |

Events：

| 事件             | 参数                      | 说明                                                             |
| ---------------- | ------------------------- | ---------------------------------------------------------------- |
| `update:visible` | `boolean`                 | 弹框关闭、取消或确定后同步显隐。                                 |
| `confirm`        | `MangoPdfStampPosition[]` | 点击确定时回传当前全部签章位置，宿主据此映射业务字段并写回表单。 |
| `cancel`         | 无                        | 点击取消或关闭弹框时触发，不改变位置数据。                       |

`fileId` 读取链路：`fileApi.previewLink(fileId)` 取得 `renderMode` 与 `previewToken`；`PDF` 调用 `fileApi.previewContentByToken(token, { signal })`，`CONVERTING` 先 `previewProgress` 轮询，完成后 `previewArtifact` 读取 PDF 产物；其它模式提示“该文件暂不支持在 PDF 页面上定位”。签章边界按 PDF 当前页实际毫米尺寸限制，不假设固定 A4 页面。

宿主 Vite 开发态请将 `@mango/file` 加入 `optimizeDeps.exclude`，避免依赖预构建把 `dist/assets` 内的 pdf.js worker 相对地址搬到 `.vite/deps` 下导致 404：

```ts
// vite.config.ts
export default defineConfig({
  optimizeDeps: { exclude: ['pdfjs-dist', '@mango/file'] },
});
```

## 5. 后端依赖

| 能力                             | 后端依赖                                                                                                |
| -------------------------------- | ------------------------------------------------------------------------------------------------------- |
| 上传、批量上传、下载、预览元数据 | `mango-file`。                                                                                          |
| 分片上传和秒传                   | `/file/files/uploads` 上传会话接口。                                                                    |
| 文档预览链接                     | `mango-file-preview` 的 `/file-preview/files/preview-link`。                                            |
| 预览内容、转换进度与产物令牌接口 | `mango-file-preview` 的 `/file-preview/files/preview-content`、`preview-progress`、`preview-artifact`。 |
| PDF 渲染与 worker 资源           | `pdfjs-dist`，worker 由构建产出到 `dist/assets` 并随包发布。                                            |
| Office/PDF 等文件处理            | `mango-infra-fileproc`。                                                                                |

## 6. 权限与数据边界

访问基线：

| 操作                         | 访问模式                                               |
| ---------------------------- | ------------------------------------------------------ |
| 上传、秒传、分片、预览、下载 | `LOGIN`，不依赖角色权限码                              |
| 跨域预览、下载               | 直接使用文件查询返回的安全签名链接，默认有效期 24 小时 |
| 列表、归档、删除、管理配置   | 后端细粒度权限                                         |

租户、目录、文件状态、访问级别和业务归属由后端校验。组件不会绕过后端权限。

## 7. 快速开始

1. 在业务前端包引入 `@mango/file/style.css`。
2. 上传字段使用 `MUpload v-model="fileIds" value-type="id"`，业务接口保存文件 ID。
3. 详情页使用 `FilePreviewPanel :file-id="fileId"` 回显预览和下载入口。
4. 上传大小、扩展名、秒传和预览地址以后端 `GET /file/settings` 返回值为准。
5. 需要在 PDF 上拖拽定位签章时使用 `MangoPdfStampLocator`，传入 `fileId`、`templates`、`positions` 并监听 `confirm`。

## 8. 问题排查

**组件限制了大小但接口仍拒绝**

检查后端 `GET /file/settings` 返回的 `maxSize`。

**秒传没有命中**

检查后端是否开启 `instantUploadEnabled`，以及上传会话是否提交了 `fileHash`。

**文档只能下载不能预览**

检查 `mango-file-preview` 和 `/file-preview/files/preview-link`。

**点击预览触发下载**

检查 `preview-link` 返回的 `renderMode`。`NOT_SUPPORTED` 只展示下载提示，不会自动下载；
不要再用地址字段或扩展名让组件猜测渲染方式。

**签章定位弹框提示“该文件暂不支持在 PDF 页面上定位”**

检查 `preview-link` 返回的 `renderMode`；当前仅 `PDF` 与 `CONVERTING`（可转换为 PDF 的 Office 文件）支持页面拖拽定位。

**非 PDF 文件长时间停在“文件转换中”**

检查 `mango-file-preview` 转换引擎以及 `/file-preview/files/preview-progress`、`preview-artifact` 的返回状态。

## 9. 相关文档

- [@mango/file README](../../README.md)
- [Mango File 后端 README](../../../../../mango/mango-platform/mango-file/README.md)
- [Mango File Preview README](../../../../../mango/mango-platform/mango-file-preview/README.md)
- [能力说明维护规范](../../../../../mango-pmo/rules/08-capability-docs.md)

## 10. 变更影响记录

- 2026-12-24：新增 `MangoPdfStampLocator` PDF 签章拖拽定位组件，以及 `fileApi.previewContentByToken`、
  `previewProgress`、`previewArtifact` 三个预览令牌接口封装。组件只接收 `fileId`、宿主注入的签章
  `templates` / `positions` 与 `confirm` / `cancel` 回调，签章枚举、图标与尺寸不再内置；边界限制改为按当前页
  实际尺寸计算。`pdfjs-dist` 作为包依赖，worker 资源随 `dist/assets` 发布（库构建 `base: './'`）。本记录不代表
  npm 版本已经发布。

- 2026-11-20：`FilePreviewPanel` 与 `MangoFilePreviewDialog` 的预览契约收敛为「给 `fileId` 即可」。
  渲染类型取自 `/file-preview/files/preview-link` 新增的 `renderMode` 字段，渲染分派收拢到一处，前端不再解析
  预览地址、不再复刻格式判断；`utils/previewUrl.ts` 的三个地址判断函数已删除。`preview`、`previewUrl`、
  `documentPreviewUrl`、`directPreviewUrl`、`previewProviderUrl`、`previewExternalExtensions` 进入弃用路径，
  仍可用但每次挂载提示一次，下一个 major 移除。本记录不代表 npm 版本已经发布。

- 2026-07-30：图片预览默认从可点击的 `ElImage` 改为直接展示内嵌 Element Plus Image Viewer。Viewer 不 Teleport、
  不显示遮罩和关闭按钮，原生缩放、旋转、适应模式、原始尺寸和拖拽工具栏直接可用；在 `fit-container` 下随
  `preview-stage` 和外层弹框同步缩放。没有新增图片模式 prop，所有 `FilePreviewPanel` 图片消费者采用新默认交互；
  文件 API、权限、下载、文件 ID 和文档转换接口不变。本记录不代表 npm 版本已经发布。

- 2026-07-30：`FilePreviewPanel` 源码新增默认关闭的 `fit-container` 模式。该模式适用于固定高度容器、
  `ElDialog` 和 `MangoDialog` 正文；PDF 与 Office iframe 在预览区内填充并自行滚动，图片保持 `contain`，
  空状态和下载查看状态在可用区域居中。使用该模式时由父容器提供可计算高度；现有自然高度模式和 CSS 变量入口保持兼容。
  本记录不代表 npm 版本已经发布。

- `@mango/file@1.0.22` 让弹框场景下的 `FilePreviewPanel` 高度跟随外层内容区，PDF 内容由预览自身滚动；
  新窗口预览操作不再由 `v-if` 移除，缺少预览地址时保持禁用态，便于消费项目获得稳定操作区布局。
- `@mango/file@1.0.21` 保持 `1.0.20` 的公共组件实现并向前发布完整迁移说明；不会重新引入
  `downloadPermission`。业务页面继续按本节说明移除该 prop，并依赖后端文件访问校验。
- v2026.07.11-npm-lock-sync-release 删除 `FilePreviewPanel.downloadPermission` prop。已有业务页面应移除该 prop；
  下载按钮不再由前端角色权限码决定是否显示，组件只在存在可下载文件时显示操作，后端继续校验登录态、文件状态、
  访问级别、租户和业务归属。
- `FilePreviewPanel` 可通过 `--mango-file-preview-panel-height`、
  `--mango-file-preview-stage-min-height`、`--mango-file-preview-content-height` 和
  `--mango-file-preview-content-min-height` 适配外层弹框高度。文件管理页
  使用响应式预览弹框；业务详情页仍可直接按原有方式使用 `<FilePreviewPanel :file-id="fileId" />`。
