package io.mango.file.preview.starter;

import io.mango.file.preview.core.service.model.FilePreviewMode;
import io.mango.infra.fileproc.convert.ConvertApi;
import io.mango.infra.fileproc.convert.enums.ConvertFormat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.env.Environment;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Office 转换链路启动自检。
 *
 * <p>{@link FilePreviewMode#PDF_CONVERSION} 扩展名有两条互不替代的转换链路：kk 预览引擎的 Office 插件
 * （{@code office.plugin.enabled}，由 {@code KK_OFFICE_PLUGIN_ENABLED} 驱动）和平台 fileproc 转换
 * （{@code mango.fileproc.convert.*}）。两条链路都未启用时，用户点开 Office 文件才会失败，
 * 且失败原因被前端折叠成笼统提示；因此启动期一次性点名仍不可转换的扩展名与对应开关。</p>
 *
 * <p>属性键沿用引擎的 {@code office.plugin.enabled}，不新增配置项：新增开关只会让两条链路之外多出第三种事实来源。</p>
 *
 * <p>full 模板固定写成 {@code office.plugin.enabled: ${KK_OFFICE_PLUGIN_ENABLED:false}}，模板部署默认关闭；
 * 键缺失时引擎按 {@code matchIfMissing = true} 视为启用。自检按同一套语义取值，不会因为模板与本类的默认值不一致而误报。</p>
 */
public class FilePreviewOfficeConversionSelfCheck implements SmartInitializingSingleton {

    /**
     * kk 预览引擎 Office 插件开关属性。
     */
    public static final String ENGINE_OFFICE_PLUGIN_ENABLED_PROPERTY = "office.plugin.enabled";

    private static final Logger LOGGER = LoggerFactory.getLogger(FilePreviewOfficeConversionSelfCheck.class);

    private final Environment environment;

    private final ObjectProvider<ConvertApi> convertApiProvider;

    public FilePreviewOfficeConversionSelfCheck(Environment environment, ObjectProvider<ConvertApi> convertApiProvider) {
        this.environment = environment;
        this.convertApiProvider = convertApiProvider;
    }

    @Override
    public void afterSingletonsInstantiated() {
        check();
    }

    /**
     * 执行自检并输出一次结论。
     *
     * @return 两条链路都无法转换为 PDF 的扩展名，按字母序；全部可转换时返回空列表
     */
    public List<String> check() {
        if (engineOfficePluginEnabled()) {
            LOGGER.info("Office 预览可用：kk 预览引擎 Office 插件已启用（{} = true）",
                    ENGINE_OFFICE_PLUGIN_ENABLED_PROPERTY);
            return List.of();
        }
        ConvertApi convertApi = convertApiProvider.getIfAvailable();
        List<String> unconvertible = new ArrayList<>();
        for (String extension : FilePreviewMode.pdfConversionExtensions()) {
            if (!canConvert(convertApi, extension)) {
                unconvertible.add(extension);
            }
        }
        if (unconvertible.isEmpty()) {
            LOGGER.info("Office 预览可用：kk 引擎 Office 插件未启用，平台 fileproc 转换已覆盖 {}",
                    String.join(",", FilePreviewMode.pdfConversionExtensions()));
            return List.of();
        }
        unconvertible.sort(Comparator.naturalOrder());
        String extensions = String.join(",", unconvertible);
        LOGGER.warn("Office 文档无法在线预览：扩展名 {} 既没有 kk 引擎 Office 插件，也没有平台 fileproc 转换器。"
                        + "两条链路按需任选其一启用——kk 引擎：KK_OFFICE_PLUGIN_ENABLED=true 且配置 KK_OFFICE_HOME"
                        + "（或设置 office.plugin.enabled=true）；平台转换：MANGO_FILEPROC_CONVERT_OFFICE_TO_PDF_ENABLED=true"
                        + "（LibreOffice/JODConverter），或 Aspose 开关 MANGO_FILEPROC_CONVERT_ASPOSE_WORD_TO_PDF_ENABLED、"
                        + "MANGO_FILEPROC_CONVERT_ASPOSE_SLIDE_TO_PDF_ENABLED、MANGO_FILEPROC_CONVERT_ASPOSE_EXCEL_TO_PDF_ENABLED。"
                        + "两条链路默认都占用 2001/2002 端口，不要同时开启。",
                extensions);
        return List.copyOf(unconvertible);
    }

    private boolean engineOfficePluginEnabled() {
        return Boolean.TRUE.equals(
                environment.getProperty(ENGINE_OFFICE_PLUGIN_ENABLED_PROPERTY, Boolean.class, Boolean.TRUE));
    }

    private boolean canConvert(ConvertApi convertApi, String extension) {
        if (convertApi == null) {
            return false;
        }
        try {
            return ConvertFormat.parse(extension)
                    .map(format -> convertApi.canConvert(format, ConvertFormat.PDF))
                    .orElse(false);
        } catch (RuntimeException e) {
            // 自检只做提示，任何转换器异常都不能阻断应用启动
            LOGGER.debug("Office 转换能力自检无法判定扩展名 {}，按不可转换处理", extension, e);
            return false;
        }
    }
}
