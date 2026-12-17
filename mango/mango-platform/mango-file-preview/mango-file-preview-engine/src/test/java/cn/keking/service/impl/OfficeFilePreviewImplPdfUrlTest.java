package cn.keking.service.impl;

import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.ui.Model;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 引擎页面里的转换产物必须落在安全放行的 {@code /preview-file/**} 路径下，浏览器里的 pdf.js 才能取到 PDF。
 */
class OfficeFilePreviewImplPdfUrlTest {

    @Test
    void servesConvertedPdfUnderPublicPreviewFilePrefix() {
        Model model = new ExtendedModelMap();
        String view = OfficeFilePreviewImpl.renderRegularPreview(model, "_decompressionfile-2133379456913551361-d338f5eccd3bb0ce.zip_/合同样例docx.pdf", false);

        assertThat(view).isEqualTo("pdf");
        assertThat((String) model.getAttribute("pdfUrl"))
                .isEqualTo("/preview-file/_decompressionfile-2133379456913551361-d338f5eccd3bb0ce.zip_/%E5%90%88%E5%90%8C%E6%A0%B7%E4%BE%8Bdocx.pdf");
    }

    @Test
    void usesHtmlViewForHtmlMode() {
        Model model = new ExtendedModelMap();
        assertThat(OfficeFilePreviewImpl.renderRegularPreview(model, "file-1-x.pdf", true)).isEqualTo("html");
    }
}
