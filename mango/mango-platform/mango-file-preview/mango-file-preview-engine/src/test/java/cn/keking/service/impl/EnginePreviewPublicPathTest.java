package cn.keking.service.impl;

import cn.keking.config.ConfigConstants;
import cn.keking.model.FileAttribute;
import cn.keking.service.CadToPdfService;
import cn.keking.service.FileHandlerService;
import cn.keking.service.FilePreview;
import cn.keking.service.PdfToJpgService;
import cn.keking.service.TifToPdfService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.ui.Model;

import java.lang.reflect.Method;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 引擎页面里的文件地址必须落在安全放行的 {@code /preview-file/**} 下，否则浏览器直取会 401。
 */
class EnginePreviewPublicPathTest {

    private String originalFileDir;
    private Boolean originalCacheEnabled;
    private FileHandlerService fileHandlerService;

    @BeforeEach
    void setUp() {
        originalFileDir = ConfigConstants.getFileDir();
        originalCacheEnabled = ConfigConstants.isCacheEnabled();
        ConfigConstants.setFileDirValue("/tmp/engine-preview-test");
        ConfigConstants.setCacheEnabledValueValue(Boolean.TRUE);
        fileHandlerService = mock(FileHandlerService.class);
        when(fileHandlerService.listConvertedFiles()).thenReturn(Map.of());
    }

    @AfterEach
    void tearDown() {
        ConfigConstants.setCacheEnabledValueValue(originalCacheEnabled);
        ConfigConstants.setFileDirValue(originalFileDir);
    }

    @Test
    void commonPreviewReturnsPublicCurrentUrl() {
        Model model = new ExtendedModelMap();
        when(fileHandlerService.listConvertedFiles()).thenReturn(Map.of("demo.svg", "demo.svg"));
        when(fileHandlerService.getConvertedFile("demo.svg")).thenReturn("demo.svg");

        new CommonPreviewImpl(fileHandlerService, mock(OtherFilePreviewImpl.class))
                .filePreviewHandle("ticket", model, attribute("demo.svg"));

        assertThat(model.getAttribute("currentUrl")).isEqualTo("/preview-file/demo.svg");
    }

    @Test
    void pdfRegularPreviewReturnsPublicPdfUrl() throws Exception {
        Model model = new ExtendedModelMap();
        when(fileHandlerService.listConvertedFiles()).thenReturn(Map.of("a.pdf", "a.pdf"));
        PdfFilePreviewImpl preview = new PdfFilePreviewImpl(fileHandlerService,
                mock(OtherFilePreviewImpl.class), mock(OfficeFilePreviewImpl.class), mock(PdfToJpgService.class));

        Object view = invoke(preview, "handleRegularPdfPreview", "ticket", model, attribute("a.pdf"),
                "a.pdf", false, "/tmp/out/a.pdf");

        assertThat(view).isEqualTo(FilePreview.PDF_FILE_PREVIEW_PAGE);
        assertThat(model.getAttribute("pdfUrl")).isEqualTo("/preview-file/a.pdf");
    }

    @Test
    void tiffRegularPreviewReturnsPublicCurrentUrl() throws Exception {
        Model model = new ExtendedModelMap();
        when(fileHandlerService.listConvertedFiles()).thenReturn(Map.of("a.tif", "a.tif"));
        TiffFilePreviewImpl preview = new TiffFilePreviewImpl(fileHandlerService,
                mock(OtherFilePreviewImpl.class), mock(TifToPdfService.class), mock(OfficeFilePreviewImpl.class));

        Object view = invoke(preview, "handleRegularTiffPreview", "ticket", model, attribute("a.tif"),
                "a.tif", false, "/tmp/out/a.pdf");

        assertThat(view).isEqualTo(FilePreview.TIFF_FILE_PREVIEW_PAGE);
        assertThat(model.getAttribute("currentUrl")).isEqualTo("/preview-file/a.tif");
    }

    @Test
    void cadRenderPreviewReturnsPublicUrls() throws Exception {
        CadFilePreviewImpl preview = new CadFilePreviewImpl(fileHandlerService,
                mock(OtherFilePreviewImpl.class), mock(CadToPdfService.class), mock(OfficeFilePreviewImpl.class));
        Model pdfModel = new ExtendedModelMap();
        Model tifModel = new ExtendedModelMap();

        Object pdfView = invoke(preview, "renderPreview", pdfModel, "nested/drawing.pdf", "/tmp/out/drawing.pdf",
                "pdf", "pdf", attribute("drawing.dwg"));
        Object tifView = invoke(preview, "renderPreview", tifModel, "nested/drawing.tif", "/tmp/out/drawing.pdf",
                "pdf", "tif", attribute("drawing.dwg"));

        assertThat(pdfView).isEqualTo(FilePreview.PDF_FILE_PREVIEW_PAGE);
        assertThat(pdfModel.getAttribute("pdfUrl")).isEqualTo("/preview-file/nested/drawing.pdf");
        assertThat(tifView).isEqualTo(FilePreview.TIFF_FILE_PREVIEW_PAGE);
        assertThat(tifModel.getAttribute("currentUrl")).isEqualTo("/preview-file/nested/drawing.tif");
    }

    @Test
    void pdfToJpgCacheUrlUsesPublicPrefix() {
        fileHandlerService = new FileHandlerService(mock(cn.keking.service.cache.CacheService.class));

        assertThat(fileHandlerService.getPdf2jpgUrl("/tmp/engine-preview-test/demo.pdf", 0))
                .isEqualTo("/preview-file/demo/0.jpg");
    }

    private static Object invoke(Object target, String name, Object... args) throws Exception {
        for (Method method : target.getClass().getDeclaredMethods()) {
            if (method.getName().equals(name) && method.getParameterCount() == args.length) {
                method.setAccessible(true);
                return method.invoke(target, args);
            }
        }
        throw new NoSuchMethodException(name);
    }

    private static FileAttribute attribute(String name) {
        FileAttribute fileAttribute = new FileAttribute();
        fileAttribute.setName(name);
        fileAttribute.setSuffix(name.substring(name.lastIndexOf('.') + 1));
        return fileAttribute;
    }
}
