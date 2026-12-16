package io.mango.file.preview.starter.controller;

import io.mango.file.preview.api.enums.FilePreviewTaskStatus;
import io.mango.file.preview.api.vo.FilePreviewLinkVO;
import io.mango.file.preview.api.vo.FilePreviewTaskVO;
import io.mango.file.preview.core.config.FilePreviewProperties;
import io.mango.file.preview.core.service.IFilePreviewService;
import io.mango.file.preview.core.service.model.FilePreviewMode;
import io.mango.file.preview.core.service.model.FilePreviewSource;
import io.mango.file.preview.core.task.IFilePreviewTaskService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.ModelAndView;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FilePreviewPageControllerTest {

    private static final String TOKEN = "entry-token";
    private static final String ENGINE_URL = "/api/onlinePreview?url=encoded-source";

    private final IFilePreviewService filePreviewService = mock(IFilePreviewService.class);
    private final IFilePreviewTaskService previewTaskService = mock(IFilePreviewTaskService.class);
    private final FilePreviewProperties properties = new FilePreviewProperties();
    private final FilePreviewPageController controller =
            new FilePreviewPageController(filePreviewService, previewTaskService, properties);

    @Test
    void archiveSkipsConversionAndRedirectsToEngine() throws Exception {
        when(filePreviewService.previewMode(TOKEN)).thenReturn(FilePreviewMode.ENGINE);
        when(filePreviewService.createEnginePreviewByToken(TOKEN)).thenReturn(link(ENGINE_URL));

        RenderedPage page = render(controller.redirectPreviewEntry(TOKEN, false, false));

        assertThat(page.status()).isEqualTo(302);
        assertThat(page.location()).isEqualTo(ENGINE_URL);
        verify(previewTaskService, never()).submit(anyLong(), anyBoolean());
        verify(filePreviewService, never()).previewTaskByToken(anyString(), anyBoolean());
    }

    @Test
    void nativePdfUsesPlatformPdfViewerWithOriginalContent() throws Exception {
        when(filePreviewService.previewMode(TOKEN)).thenReturn(FilePreviewMode.NATIVE_PDF);

        RenderedPage page = render(controller.redirectPreviewEntry(TOKEN, false, false));

        assertThat(page.body()).contains("/pdfjs/web/viewer.html?file=")
                .contains("preview-content?token=" + TOKEN);
        verify(filePreviewService, never()).previewTaskByToken(anyString(), anyBoolean());
    }

    @Test
    void convertibleOfficeDocumentStaysOnConversionProgressUntilArtifactIsReady() throws Exception {
        when(filePreviewService.previewMode(TOKEN)).thenReturn(FilePreviewMode.PDF_CONVERSION);
        when(filePreviewService.previewTaskByToken(TOKEN, false)).thenReturn(task(FilePreviewTaskStatus.QUEUED, null));

        RenderedPage page = render(controller.redirectPreviewEntry(TOKEN, false, false));

        assertThat(page.status()).isEqualTo(200);
        assertThat(page.body()).contains("文件正在转换").contains("preview-progress?token=");
        verify(filePreviewService, never()).createEnginePreviewByToken(anyString());
    }

    @Test
    void configuredEngineOriginKeepsConversionOnPlatformPage() throws Exception {
        when(filePreviewService.previewMode(TOKEN)).thenReturn(FilePreviewMode.PDF_CONVERSION);
        when(filePreviewService.previewTaskByToken(TOKEN, false)).thenReturn(task(FilePreviewTaskStatus.QUEUED, null));

        RenderedPage page = render(controller.redirectPreviewEntry(TOKEN, false, false));

        assertThat(page.status()).isEqualTo(200);
        assertThat(page.body()).contains("文件正在转换");
        // 独立部署配置了引擎对外地址时，转换页仍由应用出，不得跳到引擎 origin。
        verify(filePreviewService, never()).createEnginePreviewByToken(anyString());
    }

    @Test
    void enginePublicBaseUrlPathPrefixIsUsedForPdfViewer() throws Exception {
        properties.setEnginePublicBaseUrl("http://preview.example.com/preview");
        when(filePreviewService.previewMode(TOKEN)).thenReturn(FilePreviewMode.NATIVE_PDF);

        RenderedPage page = render(controller.redirectPreviewEntry(TOKEN, false, false));

        assertThat(page.body()).contains("/preview/pdfjs/web/viewer.html?file=");
    }

    @Test
    void configuredEngineOriginKeepsNativePdfOnPlatformPage() throws Exception {
        when(filePreviewService.previewMode(TOKEN)).thenReturn(FilePreviewMode.NATIVE_PDF);

        RenderedPage page = render(controller.redirectPreviewEntry(TOKEN, false, false));

        assertThat(page.status()).isEqualTo(200);
        assertThat(page.body()).contains("/pdfjs/web/viewer.html?file=");
        verify(filePreviewService, never()).createEnginePreviewByToken(anyString());
    }

    @Test
    void convertedOfficeDocumentUsesTokenProtectedArtifactInPdfViewer() throws Exception {
        when(filePreviewService.previewMode(TOKEN)).thenReturn(FilePreviewMode.PDF_CONVERSION);
        when(filePreviewService.previewTaskByToken(TOKEN, true)).thenReturn(task(FilePreviewTaskStatus.SUCCEEDED, 99L));

        RenderedPage page = render(controller.redirectPreviewEntry(TOKEN, true, true));

        assertThat(page.body()).contains("preview-artifact?token=" + TOKEN);
        verify(filePreviewService, never()).createEnginePreviewByToken(anyString());
    }

    @Test
    void conversionWithoutArtifactFallsBackToEngineRendering() throws Exception {
        when(filePreviewService.previewMode(TOKEN)).thenReturn(FilePreviewMode.PDF_CONVERSION);
        when(filePreviewService.previewTaskByToken(TOKEN, true)).thenReturn(task(FilePreviewTaskStatus.SUCCEEDED, null));
        when(filePreviewService.createEnginePreviewByToken(TOKEN)).thenReturn(link(ENGINE_URL));

        RenderedPage page = render(controller.redirectPreviewEntry(TOKEN, true, true));

        assertThat(page.status()).isEqualTo(302);
        assertThat(page.location()).isEqualTo(ENGINE_URL);
    }

    @Test
    void unsupportedFormatShowsDownloadHintInsteadOfConversionError() throws Exception {
        when(filePreviewService.previewMode(TOKEN)).thenReturn(FilePreviewMode.PDF_CONVERSION);
        FilePreviewTaskVO notSupported = task(FilePreviewTaskStatus.NOT_SUPPORTED, null);
        notSupported.setMessage("该类型暂不支持在线预览，可下载查看");
        when(filePreviewService.previewTaskByToken(TOKEN, false)).thenReturn(notSupported);

        RenderedPage page = render(controller.redirectPreviewEntry(TOKEN, false, false));

        assertThat(page.status()).isEqualTo(200);
        assertThat(page.body()).contains("不支持预览")
                .contains("该类型暂不支持在线预览，可下载查看")
                .contains("NOT_SUPPORTED")
                .doesNotContain("转换为 PDF");
        verify(filePreviewService, never()).createEnginePreviewByToken(anyString());
    }

    @Test
    void previewSourceStreamsSourceAsAttachment() throws Exception {
        when(filePreviewService.openSource("source-token")).thenReturn(new FilePreviewSource(
                new ByteArrayInputStream("hello".getBytes(StandardCharsets.UTF_8)), "合同 1.txt", "text/plain", 5L));
        MockHttpServletResponse response = new MockHttpServletResponse();

        controller.previewSource("source-token", response);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentAsString()).isEqualTo("hello");
        assertThat(response.getContentType()).isEqualTo("text/plain");
        assertThat(response.getContentLength()).isEqualTo(5);
        assertThat(response.getHeader("Content-Disposition"))
                .isEqualTo("attachment; filename*=UTF-8''%E5%90%88%E5%90%8C%201.txt");
    }

    @Test
    void previewSourceReturns404WhenSourceTokenInvalid() throws Exception {
        when(filePreviewService.openSource("bad-token")).thenThrow(new IllegalArgumentException("bad"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        controller.previewSource("bad-token", response);

        assertThat(response.getStatus()).isEqualTo(404);
    }

    private RenderedPage render(ModelAndView modelAndView) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        modelAndView.getView().render(modelAndView.getModel(), request, response);
        return new RenderedPage(response.getStatus(), response.getRedirectedUrl(),
                response.getContentAsString());
    }

    private FilePreviewLinkVO link(String previewUrl) {
        FilePreviewLinkVO link = new FilePreviewLinkVO();
        link.setPreviewUrl(previewUrl);
        return link;
    }

    private FilePreviewTaskVO task(FilePreviewTaskStatus status, Long previewFileId) {
        FilePreviewTaskVO task = new FilePreviewTaskVO();
        task.setStatus(status);
        task.setPreviewFileId(previewFileId);
        task.setMessage("任务消息");
        return task;
    }

    private record RenderedPage(int status, String location, String body) {
    }
}
