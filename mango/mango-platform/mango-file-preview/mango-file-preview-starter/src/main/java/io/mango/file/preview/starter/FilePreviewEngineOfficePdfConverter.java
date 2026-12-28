package io.mango.file.preview.starter;

import cn.keking.spi.OfficePdfConverter;
import cn.keking.spi.OfficePdfConverters;
import io.mango.infra.fileproc.convert.ConvertApi;
import io.mango.infra.fileproc.convert.command.ConvertCommand;
import io.mango.infra.fileproc.convert.enums.ConvertFormat;
import io.mango.infra.fileproc.convert.vo.ConvertResultVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.ObjectProvider;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;

/**
 * 把平台 fileproc 的 PDF 转换能力注册给 kk 预览引擎。
 *
 * <p>引擎 Office 插件未启用时（部署默认），引擎内的 Office 预览（含压缩包内条目）由本实现回退到平台转换，
 * 与单文件预览走同一条转换链路。</p>
 */
public class FilePreviewEngineOfficePdfConverter implements OfficePdfConverter, InitializingBean, DisposableBean {

    private static final Logger LOGGER = LoggerFactory.getLogger(FilePreviewEngineOfficePdfConverter.class);

    private final ObjectProvider<ConvertApi> convertApiProvider;

    public FilePreviewEngineOfficePdfConverter(ObjectProvider<ConvertApi> convertApiProvider) {
        this.convertApiProvider = convertApiProvider;
    }

    @Override
    public boolean supports(String suffix) {
        ConvertApi convertApi = convertApiProvider.getIfAvailable();
        return convertApi != null && sourceFormat(suffix)
                .map(format -> convertApi.canConvert(format, ConvertFormat.PDF))
                .orElse(false);
    }

    @Override
    public void convert(String suffix, String fileName, Path sourcePath, Path targetPath) throws IOException {
        ConvertApi convertApi = convertApiProvider.getIfAvailable();
        ConvertFormat source = sourceFormat(suffix).orElse(null);
        if (convertApi == null || source == null || !convertApi.canConvert(source, ConvertFormat.PDF)) {
            throw new IOException("当前环境未启用该类型的 Office 转换能力");
        }
        ConvertResultVO result;
        try (InputStream inputStream = Files.newInputStream(sourcePath)) {
            result = convertApi.convert(ConvertCommand.builder()
                    .sourceFormat(source)
                    .targetFormat(ConvertFormat.PDF)
                    .inputStream(inputStream)
                    .fileName(fileName)
                    .build());
        } catch (RuntimeException exception) {
            LOGGER.error("平台 Office 预览转换失败，格式：{}", suffix, exception);
            throw new IOException("文件转换失败，请稍后重试或下载文件查看", exception);
        }
        writeResult(result, targetPath);
    }

    private static void writeResult(ConvertResultVO result, Path targetPath) throws IOException {
        if (result == null) {
            throw new IOException("文件转换失败，请稍后重试或下载文件查看");
        }
        if (targetPath.getParent() != null) {
            Files.createDirectories(targetPath.getParent());
        }
        if (result.hasOutputPath()) {
            Files.copy(result.outputPath(), targetPath, StandardCopyOption.REPLACE_EXISTING);
            return;
        }
        Files.write(targetPath, result.content());
    }

    private static Optional<ConvertFormat> sourceFormat(String suffix) {
        if (suffix == null || suffix.isBlank()) {
            return Optional.empty();
        }
        return ConvertFormat.parse(suffix).filter(format -> format != ConvertFormat.PDF);
    }

    @Override
    public void afterPropertiesSet() {
        OfficePdfConverters.register(this);
    }

    @Override
    public void destroy() {
        OfficePdfConverters.unregister(this);
    }
}
