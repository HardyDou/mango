# 标准交付记录

## 1. 元数据

- 任务 ID：Issue #1532（压缩包内 docx 无法预览 / 失败页缺下载入口 / 错误文案未区分）
- 交付模式：STANDARD
- 需求影响：L2 - 修复压缩包内 Office 文件预览失败页与降级链路，不改变业务调用契约
- 方案风险：L2 - 引擎新增 Office 转 PDF 回退 SPI 与公开下载端点，需要验证内嵌/独立引擎与回滚
- 最终风险：L2 - 回退只在 kk Office 插件不可用且平台 ConvertApi 可用时触发，默认关闭时保留原提示；不改变数据与权限模型
- 工作区决策：REUSE - 复用于 `/data/work/mango/mango-1532-zip-docx-verify`（分支 `fix/1532-zip-docx-verify`，preflight M01=REUSE）

## 2. 目标与范围

- 目标：压缩包内 `doc`/`docx`/`ppt`/`pptx`/`odt`/`ods`/`odp` 条目与单独上传的 Office 文件同等预览；所有预览失败页保留原文件下载入口，并区分「未启用转换」「取不到源文件」「类型不支持」。
- 成功条件：真实启动单体服务后上传含 docx 的 zip，压缩包页目录树正常，点击 docx 在浏览器内通过 PDF.js 实际渲染 PDF 分页；不支持类型失败页点击「下载文件」返回 `attachment` 原文；模块测试与门禁全绿。
- 处理范围：`mango-file-preview-engine`（Office 预览回退 SPI、失败页下载地址、`/compressed-file` 附件参数、模板）与 `mango-file-preview-starter`（平台 `ConvertApi` 适配器、`preview-source` 附件下载端点、资源与白名单注册）。
- 不处理范围：不改 `mango-file` 上传/下载 API、不改权限码与租户隔离、不改变 `fileId`/`fileIds` 契约、不改变独立引擎远程直取协议。

## 3. 可观察系统要求

| ID | 参与者或入口 | 输入或前置条件 | 预期行为 | 失败语义 | 验收标准 |
|---|---|---|---|---|---|
| R1 | 压缩包预览页 `compress.ftl` | `office.plugin.enabled=false` 且平台 `ConvertApi` 可用，压缩包含 `合同样例.docx` | 点击包内 docx 由引擎回退平台转换产出 PDF 并渲染 PDF.js 页面 | 无可转 PDF 能力时仍返回「暂未启用 Office 转换能力」并带下载入口 | 真实服务 18017：`onlinePreview?url=base64(compressed-file...)` 返回 PDF 预览页，PDF 头 `%PDF-1.7` |
| R2 | 失败页 `fileNotSupported.ftl` / `GET /file-preview/files/preview-source?token=...` | 用户预览 `未知格式.xyz1`（无转换能力） | 失败页渲染下载链接，点击下载返回原文件且 `Content-Disposition: attachment` | token 无效/过期返回 404 JSON，不泄露内容 | 真实服务 18017：GET `preview-source` 返回 200、`application/octet-stream`、`filename*=UTF-8''未知格式.xyz1`、正文 `hello-not-supported-file` |
| R3 | 引擎 `OfficeFilePreviewImpl` 回退 | `!isOfficeManagerAvailable()` 且 `OfficePdfConverters` 有匹配后缀实现 | 走 `convertToPdfAtomically` 平台转换；平台转换失败提示转换失败而非「版本不兼容」 | 实现抛 `OfficePdfConvertException` → `notSupportedFile(具体原因)` | 单元测试 `OfficePdfConvertersTest`、`OtherFilePreviewImplDownloadUrlTest`、`FilePreviewEngineOfficePdfConverterTest` 通过 |
| R4 | 压缩包条目下载 `/compressed-file?download=true` | 条目预览失败页的条目下载 | 响应头为 `attachment`，文件名取 `fullfilename` 或条目路径末段 | 路径非法仍按原 400/403 拒绝 | `FileController` 测试与真实压缩包下载链路通过 |
| R5 | 压缩包内非 Office 条目（PDF/SVG/TIFF）与 `CommonPreviewImpl` 页面 | zip 含 `样例.pdf`、`样例.svg`、`样例.tiff` | 各条目在浏览器内直接渲染，无 401/控制台错误；`currentUrl`/`pdfUrl` 均落在 `/preview-file/**` | 路径不可用时保持原有 notSupported 文案与下载入口 | 真实浏览器多条目测试通过，单元测试 `EnginePreviewPublicPathTest`、`FileHandlerServicePublicPathTest` 通过 |

## 4. 技术决定

| ID | 对应要求 | 接口/数据/权限/兼容性决定 | 影响路径 | 回滚方式 |
|---|---|---|---|---|
| D1 | R1 | 引擎新增 `cn.keking.spi.OfficePdfConverter(s)`：有实现时可转 PDF 则 `OfficeFilePreviewImpl` 不再因无 LibreOffice 插件早退，`convertToPdfAtomically` 走平台转换并保留原子落盘 | `mango-file-preview-engine` 的 `OfficeFilePreviewImpl`、`spi/*` | 回滚 `OfficeFilePreviewImpl` 与新增 `spi/*` 文件即恢复原行为 |
| D2 | R1 | starter 新增 `FilePreviewEngineOfficePdfConverter` 适配 `ConvertApi`（`ConvertFormat.parse` + `canConvert(PDF)` + `convert` 写 targetPath），存在 `ConvertApi` 时注册、销毁时注销 | `FilePreviewAutoConfiguration`、`FilePreviewEngineOfficePdfConverter` | 移除 bean 与适配器类，引擎回退无实现时返回原「暂未启用 Office 转换能力」 |
| D3 | R2、R4 | 新增 `FileDownloader.downloadUrl` 默认方法；`OtherFilePreviewImpl` 生成下载地址（压缩包条目走 `/compressed-file?...&download=true`，其余经 `FileDownloaders.downloadUrl` 走 `preview-source`）；`/file-preview/files/preview-source` 作为 PUBLIC 端点使用源文件 token 并强制 `attachment` | `spi/FileDownloader(s)`、`OtherFilePreviewImpl`、`FileController`、`fileNotSupported.ftl`、starter controller/registrar/permit | 回退时可保留旧模板不带下载按钮，删除 `preview-source` 映射与白名单项 |
| D4 | R2 | 下载端点复用 `IFilePreviewService.openSource(sourceToken)`，不新增令牌、不绕过权限与租户（源 token 本身即短期凭据）；自动配置中 `FilePreviewEngineOfficePdfConverter` 使用 `ObjectProvider<ConvertApi>` 可空 | 安全与权限、资源注册 | 移除端点与注册，恢复旧失败页 |
| D5 | R1 | `OfficeFilePreviewImpl#renderRegularPreview` 的 `pdfUrl` 改为 `FileHandlerService.toPublicPath(...)`，让引擎落盘 PDF 走安全放行的 `/preview-file/**`（修复浏览器 PDF.js 取根级转换产物返回 401） | `mango-file-preview-engine` 的 `OfficeFilePreviewImpl`、`README.md` | 回滚该行即回到根级路径（浏览器 401） |
| D6 | R5 | 同类根级路径统一走公共前缀：`toPublicPath` 对已带 `/preview-file` 前缀的路径幂等；`PdfFilePreviewImpl`、`TiffFilePreviewImpl`、`CadFilePreviewImpl` 的 `pdfUrl`/`currentUrl` 改 `toPublicPath`/`getPublicPath`，`CommonPreviewImpl` 的 `currentUrl` 改 `toPublicPath`，`FileHandlerService#getPdf2jpgUrl` 与 `TifToPdfService` 分页图 URL 改 `toPublicPath` | `FileHandlerService`、`TifToPdfService`、`CommonPreviewImpl`、`PdfFilePreviewImpl`、`TiffFilePreviewImpl`、`CadFilePreviewImpl` | 回滚各调用点为根级路径即复现 401 |

## 5. 实施清单

| ID | 对应决定 | 顺序 | 改动路径 | 完成条件 |
|---|---|---|---|---|
| W1 | D1 | 1 | `mango/mango-platform/mango-file-preview/mango-file-preview-engine/src/main/java/cn/keking/spi/OfficePdfConverter.java`、`OfficePdfConverters.java`、`OfficePdfConvertException.java`、`service/impl/OfficeFilePreviewImpl.java` | 编译通过，回退与无实现分支单测通过 |
| W2 | D2 | 2 | `mango/mango-platform/mango-file-preview/mango-file-preview-starter/src/main/java/io/mango/file/preview/starter/FilePreviewEngineOfficePdfConverter.java`、`FilePreviewAutoConfiguration.java` | 存在 `ConvertApi` 注册、销毁注销，单测通过 |
| W3 | D3、D4 | 3 | `spi/FileDownloader.java`、`spi/FileDownloaders.java`、`service/impl/OtherFilePreviewImpl.java`、`web/controller/FileController.java`、`resources/web/fileNotSupported.ftl`、starter `FilePreviewEngineDownloader.java`、`controller/FilePreviewPageController.java`、`FilePreviewEngineResourceRegistrar.java`、`FilePreviewPermitPathBeanPostProcessor.java` | 下载地址生成、附件响应头、资源与 permit 白名单单测通过 |
| W4 | D3 | 4 | `mango/mango-platform/mango-file-preview/README.md`、`mango-docs/guides/business-integration/file-upload-form.md`、`mango-docs/changelog/business-integration/file-upload-form.md`、本记录 | 文档门禁通过 |
| W5 | D1-D4 | 5 | 引擎与 starter 测试类（`FilePreviewMessageTests`、`FilePreviewEngineDownloaderTest`、`FilePreviewPageControllerTest`、新增测试类） | `mvn test` 全绿 |
| W6 | D5 | 6 | `OfficeFilePreviewImpl#renderRegularPreview`、`OfficeFilePreviewImplPdfUrlTest`、`README.md` | 单测通过，浏览器 PDF.js 渲染出页面 |
| W7 | D6 | 7 | `FileHandlerService`（幂等 `toPublicPath`、`getPdf2jpgUrl`）、`TifToPdfService`、`CommonPreviewImpl`、`PdfFilePreviewImpl`、`TiffFilePreviewImpl`、`CadFilePreviewImpl`、`EnginePreviewPublicPathTest`、`PictureFilePreviewImplTest`、`FileHandlerServicePublicPathTest`、`README.md` | 单测通过，浏览器验证 zip 内 docx/pdf/svg/tiff 全部正常渲染 |

## 6. 验收映射与结果

| 要求 ID | 验证方式 | 命令或步骤 | 结果 | 证据 |
|---|---|---|---|---|
| R1 | 模块单测 | `mvn -o -pl mango-platform/mango-file-preview/mango-file-preview-api,mango-platform/mango-file-preview/mango-file-preview-core,mango-platform/mango-file-preview/mango-file-preview-engine,mango-platform/mango-file-preview/mango-file-preview-starter test` | PASS：engine 121 tests、starter 66 tests，0 failures/errors | surefire 报告（构建目录） |
| R1 | 真实服务复测 | 18017 上传含 `合同样例.docx` 的 zip（fileId 2133071702890094594）→ `/file-preview/files/preview-link` → `preview-entry` → `onlinePreview` → `/directory?urls=base64(http://fileTree)` → docx 条目 `onlinePreview?url=` | PASS：目录树含 docx，docx 返回 5494 字符 PDF.js 预览页，产物 `合同样例docx.pdf` 7416 字节 `%PDF-1.7` | 本记录与命令日志 `/tmp` 临时输出 |
| R1 | 真实浏览器渲染 | 后端 18017 + 前端 vite 30017，Playwright 打开压缩包预览页并点击 `合同样例.docx`（脚本 `/tmp/verify1532-browser.mjs`） | PASS：PDF.js 帧 `of 1`，`canvas=2`，控制台错误 0（修复前 401、`of 0`、canvas=0） | `/tmp/1532-browser-zip.png` |
| R2 | 真实服务复测 | 上传 `未知格式.xyz1`（fileId 2133073444063113217）→ `preview-link` → `preview-entry` → `onlinePreview` → 跟随下载链接 | PASS：失败页含下载链接，GET `preview-source` 200，`Content-Disposition: attachment; filename*=UTF-8''%E6%9C%AA%E7%9F%A5%E6%A0%BC%E5%BC%8F.xyz1`，正文 `hello-not-supported-file` | 本记录 |
| R2 | 真实浏览器渲染 | Playwright 打开未知类型失败页，点击 `a.download-link`（`/tmp/verify1532-browser.mjs`） | PASS：真实下载事件，`未知格式(3).xyz1` 24 字节 `hello-not-supported-file`，控制台错误 0 | `/tmp/1532-browser-bad.png` |
| R3 | 单元测试 | `mvn test -Dtest=OfficePdfConvertersTest,OtherFilePreviewImplDownloadUrlTest,FilePreviewEngineOfficePdfConverterTest,OfficeFilePreviewImplPdfUrlTest`、`FilePreviewMessageTests` | PASS：覆盖无实现/实现/异常包装、下载地址、模板下载链接断言、转换产物 `/preview-file/` 路径 | surefire 报告 |
| R4 | 单元测试 | `FilePreviewPageControllerTest`、`FileController` 相关测试 | PASS：`preview-source` 200/404 与 `compressed-file?download=true` attachment 断言 | surefire 报告 |
| R5 | 真实浏览器多条目渲染 | 后端 18017 + 前端 vite 30017，Playwright 上传 `多样包1532.zip`（fileId 2133387143445364738）并依次点击 `合同样例.docx`/`样例.pdf`/`样例.svg`/`样例.tiff`（脚本 `/tmp/verify1532-browser2.mjs`） | PASS：docx 与 pdf 的 PDF.js 帧 `of 1`、`canvas=2`；svg 帧正常渲染无错误；tiff 帧 `1/1页`、`img=1`；四者控制台/HTTP 错误均为 0 | `/tmp/1532-browser-multi.png`、控制台日志 |

## 7. 例外与剩余风险

- 压缩包条目下载 `?download=true` 已在控制器单测断言响应头；真实服务端到端只验证了失败页 `preview-source` 下载，未单独 curl `compressed-file?...&download=true`，发布验收如需可补测。
- "取不到源文件"（`DownloadUtils` / `CompressFileEntryService`）分支在本次只做了代码路径复用，未在真实服务构造删除文件场景；失败文案分级不变。
- 平台 `ConvertApi` 缺失时回到「暂未启用 Office 转换能力」提示并保留下载入口；该场景未真实关闭转换器复测。
- 未在独立引擎部署（starter-remote）下复测回退，仅验证单体/同进程形态（与用户要求的真实启动服务一致）。
- 本轮浏览器测试暴露了引擎转换产物未走 `/preview-file/**` 导致的 401（D5），随后按同一根因补齐 `PdfFilePreviewImpl`/`TiffFilePreviewImpl`/`CadFilePreviewImpl`/`CommonPreviewImpl`/`TifToPdfService`/`getPdf2jpgUrl` 的同类根级地址（D6），并已用真实浏览器验证 zip 内 docx/pdf/svg/tiff 均正常渲染。
