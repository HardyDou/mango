package io.mango.file.starter.controller;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.mango.authorization.api.annotation.ApiAccess;
import io.mango.authorization.api.enums.ApiResourceAccessMode;
import io.mango.file.api.vo.FileDownloadVO;
import io.mango.file.core.service.IFileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/**
 * 文件公开下载端点。
 * <p>
 * 单独成类而不是并入 {@link FileBinaryController}：该端点面向没有 Mango 登录态的第三方系统，安全姿态与登录端点不同，
 * 且把公开端点与登录端点放在同一个控制器里会让访问模式边界难以核对。
 */
@RestController
@RequestMapping("/file/files")
@RequiredArgsConstructor
@Validated
@Tag(name = "文件公开下载", description = "面向无登录态第三方的文件公开下载接口")
public class FilePublicDownloadController {

    private final IFileService fileService;

    @GetMapping("/public-download")
    @ApiAccess(mode = ApiResourceAccessMode.PUBLIC, desc = "文件公开下载票据")
    @Operation(summary = "按公开票据下载文件",
            description = "公开接口。校验文件信息返回的 publicUrl 中的加密票据后流式下载；票据不合法、过期或文件不可见统一返回文件不存在")
    @SuppressFBWarnings(value = "EI_EXPOSE_REP2",
            justification = "Binary response streams the file content by design")
    public ResponseEntity<InputStreamResource> publicDownload(
            @Parameter(description = "公开下载票据", required = true) @RequestParam("token") String token) {
        FileDownloadVO download = fileService.downloadByPublicUrl(token);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(download.fileName(), StandardCharsets.UTF_8)
                .build();
        MediaType mediaType = download.contentType() == null || download.contentType().isBlank()
                ? MediaType.APPLICATION_OCTET_STREAM
                : MediaType.parseMediaType(download.contentType());
        return ResponseEntity.ok()
                .contentLength(download.contentLength())
                .contentType(mediaType)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(new InputStreamResource(download.inputStream()));
    }
}
