package io.mango.file.preview.starter;

import cn.keking.spi.OfficePdfConverters;
import io.mango.infra.fileproc.convert.ConvertApi;
import io.mango.infra.fileproc.convert.command.ConvertCommand;
import io.mango.infra.fileproc.convert.enums.ConvertFormat;
import io.mango.infra.fileproc.convert.vo.ConvertResultVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.ObjectProvider;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FilePreviewEngineOfficePdfConverterTest {

    @TempDir
    Path tempDir;

    private FilePreviewEngineOfficePdfConverter converter;

    @AfterEach
    void tearDown() {
        if (converter != null) {
            converter.destroy();
        }
    }

    @Test
    void supports_按平台可转换能力判断并把PDF排除在Office之外() {
        ConvertApi convertApi = mock(ConvertApi.class);
        when(convertApi.canConvert(ConvertFormat.DOCX, ConvertFormat.PDF)).thenReturn(true);
        when(convertApi.canConvert(ConvertFormat.XLSX, ConvertFormat.PDF)).thenReturn(false);
        converter = new FilePreviewEngineOfficePdfConverter(provider(convertApi));
        converter.afterPropertiesSet();

        assertThat(converter.supports("docx")).isTrue();
        assertThat(converter.supports("xlsx")).isFalse();
        assertThat(converter.supports("pdf")).isFalse();
        assertThat(converter.supports(null)).isFalse();
        assertThat(OfficePdfConverters.find("docx")).isSameAs(converter);
    }

    @Test
    void supports_平台转换服务缺失时不接管且转换抛出未启用文案() {
        converter = new FilePreviewEngineOfficePdfConverter(provider(null));
        converter.afterPropertiesSet();

        assertThat(converter.supports("docx")).isFalse();
        assertThatThrownBy(() -> converter.convert("docx", "合同.docx",
                tempDir.resolve("in.docx"), tempDir.resolve("out.pdf")))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("未启用");
    }

    @Test
    void convert_用源文件流调用平台转换并写出内容结果() throws Exception {
        ConvertApi convertApi = mock(ConvertApi.class);
        when(convertApi.canConvert(ConvertFormat.DOCX, ConvertFormat.PDF)).thenReturn(true);
        AtomicReference<String> seen = new AtomicReference<>();
        when(convertApi.convert(any(ConvertCommand.class))).thenAnswer(invocation -> {
            ConvertCommand command = invocation.getArgument(0);
            try (InputStream inputStream = command.inputStream()) {
                seen.set(command.sourceFormat() + "|" + command.targetFormat() + "|"
                        + command.fileName() + "|" + new String(inputStream.readAllBytes(), StandardCharsets.UTF_8));
            }
            return ConvertResultVO.builder().format(ConvertFormat.PDF).fileName("合同.pdf")
                    .contentType("application/pdf").content("pdf-bytes".getBytes(StandardCharsets.UTF_8)).build();
        });
        converter = new FilePreviewEngineOfficePdfConverter(provider(convertApi));
        converter.afterPropertiesSet();
        Path source = Files.writeString(tempDir.resolve("in.docx"), "docx-src");
        Path target = tempDir.resolve("nested/dir/out.pdf");

        converter.convert("docx", "合同.docx", source, target);

        assertThat(seen.get()).isEqualTo("DOCX|PDF|合同.docx|docx-src");
        assertThat(Files.readString(target)).isEqualTo("pdf-bytes");
    }

    @Test
    void convert_平台返回产物路径时复制到引擎目标路径() throws Exception {
        ConvertApi convertApi = mock(ConvertApi.class);
        when(convertApi.canConvert(ConvertFormat.DOCX, ConvertFormat.PDF)).thenReturn(true);
        Path produced = Files.writeString(tempDir.resolve("platform.pdf"), "path-bytes");
        when(convertApi.convert(any(ConvertCommand.class))).thenReturn(ConvertResultVO.builder()
                .format(ConvertFormat.PDF).fileName("合同.pdf").outputPath(produced).build());
        converter = new FilePreviewEngineOfficePdfConverter(provider(convertApi));
        converter.afterPropertiesSet();
        Path target = tempDir.resolve("out.pdf");

        converter.convert("docx", "合同.docx", Files.writeString(tempDir.resolve("in.docx"), "x"), target);

        assertThat(Files.readString(target)).isEqualTo("path-bytes");
    }

    @Test
    void convert_平台转换异常时抛出可读文案() throws Exception {
        ConvertApi convertApi = mock(ConvertApi.class);
        when(convertApi.canConvert(ConvertFormat.DOCX, ConvertFormat.PDF)).thenReturn(true);
        when(convertApi.convert(any(ConvertCommand.class))).thenThrow(new IllegalStateException("convert boom"));
        converter = new FilePreviewEngineOfficePdfConverter(provider(convertApi));
        converter.afterPropertiesSet();

        assertThatThrownBy(() -> converter.convert("docx", "合同.docx",
                Files.writeString(tempDir.resolve("in.docx"), "x"), tempDir.resolve("out.pdf")))
                .isInstanceOf(IOException.class)
                .hasMessage("文件转换失败，请稍后重试或下载文件查看");
    }

    @Test
    void destroy_注销后不再命中() {
        ConvertApi convertApi = mock(ConvertApi.class);
        when(convertApi.canConvert(ConvertFormat.DOCX, ConvertFormat.PDF)).thenReturn(true);
        converter = new FilePreviewEngineOfficePdfConverter(provider(convertApi));
        converter.afterPropertiesSet();
        converter.destroy();

        assertThat(OfficePdfConverters.find("docx")).isNull();
        converter = null;
    }

    @SuppressWarnings("unchecked")
    private ObjectProvider<ConvertApi> provider(ConvertApi convertApi) {
        ObjectProvider<ConvertApi> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(convertApi);
        return provider;
    }
}
