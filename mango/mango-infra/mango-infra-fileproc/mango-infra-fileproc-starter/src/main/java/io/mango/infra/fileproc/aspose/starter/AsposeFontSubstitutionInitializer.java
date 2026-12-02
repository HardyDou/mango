package io.mango.infra.fileproc.aspose.starter;

import com.aspose.words.FontSettings;
import io.mango.infra.fileproc.aspose.AsposeFontAvailability;
import io.mango.infra.fileproc.aspose.AsposeFontSubstitutionRegistrar;
import org.springframework.beans.factory.InitializingBean;

/**
 * 把 {@code mango.fileproc.aspose.font-substitutions} 与 {@code default-font-name} 注册到 Aspose.Words。
 *
 * <p>与字体目录注册同理，不受 {@code mango.fileproc.convert.aspose-font-check-enabled} 影响：
 * 关掉自检止血不该连带丢掉「缺字体时换相近字体」的兜底。替换表为空且未配置默认字体时
 * 不触碰进程级 {@code FontSettings}，行为与未接入本类时一致。</p>
 */
public class AsposeFontSubstitutionInitializer implements InitializingBean {

    private final AsposeProperties asposeProperties;

    private final AsposeFontAvailability fontAvailability;

    private final FontSettings fontSettings;

    public AsposeFontSubstitutionInitializer(AsposeProperties asposeProperties, AsposeFontAvailability fontAvailability) {
        this(asposeProperties, fontAvailability, FontSettings.getDefaultInstance());
    }

    AsposeFontSubstitutionInitializer(AsposeProperties asposeProperties, AsposeFontAvailability fontAvailability,
                                      FontSettings fontSettings) {
        this.asposeProperties = asposeProperties;
        this.fontAvailability = fontAvailability;
        this.fontSettings = fontSettings;
    }

    @Override
    public void afterPropertiesSet() {
        AsposeFontSubstitutionRegistrar.apply(asposeProperties.getFontSubstitutions(),
                asposeProperties.getDefaultFontName(), fontAvailability.availableFontNames(), fontSettings);
    }
}
