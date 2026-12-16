package cn.keking.spi;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OfficePdfConvertersTest {

    @TempDir
    Path tempDir;

    private OfficePdfConverter converter;

    @AfterEach
    void unregister() {
        OfficePdfConverters.unregister(converter);
        converter = null;
    }

    @Test
    void find_按注册顺序取第一个支持该后缀的实现() {
        StubConverter first = new StubConverter("docx", null);
        StubConverter second = new StubConverter("docx", null);
        converter = first;
        OfficePdfConverters.register(first);
        OfficePdfConverters.register(second);
        try {
            assertThat(OfficePdfConverters.find("docx")).isSameAs(first);
            assertThat(OfficePdfConverters.find("xlsx")).isNull();
        } finally {
            OfficePdfConverters.unregister(second);
        }
    }

    @Test
    void convert_无实现时抛出未启用文案() {
        assertThatThrownBy(() -> OfficePdfConverters.convert("docx", "合同.docx", tempDir.resolve("in"), tempDir.resolve("out")))
                .isInstanceOf(OfficePdfConvertException.class)
                .hasMessage("当前环境未启用该类型的 Office 转换能力");
    }

    @Test
    void convert_委托实现并传递后缀文件名路径() throws Exception {
        Path source = Files.writeString(tempDir.resolve("合同.docx"), "src");
        Path target = tempDir.resolve("out.pdf");
        AtomicReference<String> seen = new AtomicReference<>();
        converter = new StubConverter("docx", (suffix, fileName, sourcePath, targetPath) -> {
            seen.set(suffix + "|" + fileName + "|" + sourcePath + "|" + targetPath);
            Files.writeString(targetPath, "pdf");
        });
        OfficePdfConverters.register(converter);

        OfficePdfConverters.convert("docx", "合同.docx", source, target);

        assertThat(seen.get()).isEqualTo("docx|合同.docx|" + source + "|" + target);
        assertThat(Files.readString(target)).isEqualTo("pdf");
    }

    @Test
    void convert_实现失败时统一抛出可读文案并保留原因() {
        converter = new StubConverter("docx", (suffix, fileName, sourcePath, targetPath) -> {
            throw new IOException("底层失败");
        });
        OfficePdfConverters.register(converter);

        assertThatThrownBy(() -> OfficePdfConverters.convert("docx", "合同.docx", tempDir.resolve("in"), tempDir.resolve("out")))
                .isInstanceOf(OfficePdfConvertException.class)
                .hasMessage("文件转换失败，请稍后重试或下载文件查看")
                .hasCauseInstanceOf(IOException.class);
    }

    @Test
    void unregister_之后不再命中() {
        converter = new StubConverter("docx", null);
        OfficePdfConverters.register(converter);
        OfficePdfConverters.unregister(converter);

        assertThat(OfficePdfConverters.find("docx")).isNull();
    }

    @FunctionalInterface
    private interface ConvertAction {
        void run(String suffix, String fileName, Path sourcePath, Path targetPath) throws IOException;
    }

    private static final class StubConverter implements OfficePdfConverter {

        private final String suffix;
        private final ConvertAction action;

        private StubConverter(String suffix, ConvertAction action) {
            this.suffix = suffix;
            this.action = action;
        }

        @Override
        public boolean supports(String candidate) {
            return suffix.equals(candidate);
        }

        @Override
        public void convert(String suffix, String fileName, Path sourcePath, Path targetPath) throws IOException {
            if (action != null) {
                action.run(suffix, fileName, sourcePath, targetPath);
            }
        }
    }
}
