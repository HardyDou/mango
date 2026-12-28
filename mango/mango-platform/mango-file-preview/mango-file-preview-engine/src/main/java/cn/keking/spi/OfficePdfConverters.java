package cn.keking.spi;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * {@link OfficePdfConverter} 注册表：按注册顺序取第一个 {@code supports} 的实现。
 */
public final class OfficePdfConverters {

    private static final List<OfficePdfConverter> CONVERTERS = new CopyOnWriteArrayList<>();

    private OfficePdfConverters() {
    }

    public static void register(OfficePdfConverter converter) {
        if (converter != null) {
            CONVERTERS.add(converter);
        }
    }

    public static void unregister(OfficePdfConverter converter) {
        if (converter != null) {
            CONVERTERS.remove(converter);
        }
    }

    /**
     * @param suffix 文件扩展名（不带点）
     * @return 没有实现支持时返回 {@code null}
     */
    public static OfficePdfConverter find(String suffix) {
        for (OfficePdfConverter converter : CONVERTERS) {
            if (converter.supports(suffix)) {
                return converter;
            }
        }
        return null;
    }

    /**
     * 调用已注册实现把源文件转换为 PDF，失败统一抛出带用户可读文案的异常。
     */
    public static void convert(String suffix, String fileName, Path sourcePath, Path targetPath)
            throws OfficePdfConvertException {
        OfficePdfConverter converter = find(suffix);
        if (converter == null) {
            throw new OfficePdfConvertException("当前环境未启用该类型的 Office 转换能力", null);
        }
        try {
            converter.convert(suffix, fileName, sourcePath, targetPath);
        } catch (IOException | RuntimeException exception) {
            throw new OfficePdfConvertException("文件转换失败，请稍后重试或下载文件查看", exception);
        }
    }
}
