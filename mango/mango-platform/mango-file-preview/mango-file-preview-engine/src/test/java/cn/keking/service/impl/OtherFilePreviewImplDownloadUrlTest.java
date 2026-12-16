package cn.keking.service.impl;

import cn.keking.model.FileAttribute;
import cn.keking.model.FileType;
import cn.keking.spi.FileDownloader;
import cn.keking.spi.FileDownloaders;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;

import static org.assertj.core.api.Assertions.assertThat;

class OtherFilePreviewImplDownloadUrlTest {

    private final OtherFilePreviewImpl preview = new OtherFilePreviewImpl();

    private FileDownloader downloader;

    @AfterEach
    void unregister() {
        FileDownloaders.unregister(downloader);
        downloader = null;
    }

    @Test
    void 压缩包条目失败页带附件下载链接() {
        FileAttribute attribute = new FileAttribute(FileType.COMPRESS, "docx", "合同 样例.docx", "http://x");
        attribute.setCompressFile(true);
        attribute.setCompressFileKey("tree key");
        ExtendedModelMap model = new ExtendedModelMap();

        String view = preview.notSupportedFile(model, attribute, "该类型暂不支持在线预览");

        assertThat(view).isEqualTo("fileNotSupported");
        assertThat(model.get("downloadUrl")).isEqualTo(
                "compressed-file?kkCompressfileKey=tree%20key&kkCompressfilepath=%E5%90%88%E5%90%8C%20%E6%A0%B7%E4%BE%8B.docx"
                        + "&fullfilename=%E5%90%88%E5%90%8C%20%E6%A0%B7%E4%BE%8B.docx&download=true");
    }

    @Test
    void 下载器提供下载地址时写入相对地址() {
        downloader = new FileDownloader() {
            @Override
            public boolean supports(FileAttribute fileAttribute) {
                return true;
            }

            @Override
            public cn.keking.model.ReturnResponse<String> download(FileAttribute fileAttribute, String fileName) {
                return null;
            }

            @Override
            public String downloadUrl(FileAttribute fileAttribute) {
                return "file-preview/files/preview-source?token=t1";
            }
        };
        FileDownloaders.register(downloader);
        FileAttribute attribute = new FileAttribute(FileType.SIMTEXT, "txt", "demo.txt", "http://x");
        ExtendedModelMap model = new ExtendedModelMap();

        preview.notSupportedFile(model, attribute, "失败");

        assertThat(model.get("downloadUrl")).isEqualTo("file-preview/files/preview-source?token=t1");
    }

    @Test
    void 没有下载来源时不渲染下载入口() {
        FileAttribute attribute = new FileAttribute(FileType.SIMTEXT, "txt", "demo.txt", "http://x");
        ExtendedModelMap model = new ExtendedModelMap();

        preview.notSupportedFile(model, attribute, "失败");

        assertThat(model.get("downloadUrl")).isNull();
    }

    @Test
    void 下载器生成地址异常时按无入口处理() {
        downloader = new FileDownloader() {
            @Override
            public boolean supports(FileAttribute fileAttribute) {
                return true;
            }

            @Override
            public cn.keking.model.ReturnResponse<String> download(FileAttribute fileAttribute, String fileName) {
                return null;
            }

            @Override
            public String downloadUrl(FileAttribute fileAttribute) {
                throw new IllegalStateException("boom");
            }
        };
        FileDownloaders.register(downloader);
        FileAttribute attribute = new FileAttribute(FileType.SIMTEXT, "txt", "demo.txt", "http://x");

        assertThat(FileDownloaders.downloadUrl(attribute)).isNull();
    }
}
