package io.mango.infra.fileproc.aspose.starter;

import com.aspose.words.FontSettings;
import io.mango.infra.fileproc.aspose.AsposeFontAvailability;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Aspose 字体替换初始化器：默认配置生效、配置为空不改变行为。
 *
 * <p>用独立的 {@link FontSettings} 实例断言，不改进程级字体设置。</p>
 */
class AsposeFontSubstitutionInitializerTest {

    private final AsposeProperties asposeProperties = new AsposeProperties();

    private final FontSettings settings = new FontSettings();

    @Test
    void afterPropertiesSet_appliesDefaultSubstitutesToFontsThatExist() {
        initializer(Set.of("Noto Sans CJK SC", "Noto Serif CJK SC")).afterPropertiesSet();

        assertThat(substitutes("微软雅黑")).containsExactly("Noto Sans CJK SC");
        assertThat(substitutes("宋体")).containsExactly("Noto Serif CJK SC");
    }

    @Test
    void afterPropertiesSet_leavesSettingsUntouchedWhenSubstitutionsCleared() {
        asposeProperties.setFontSubstitutions(Map.of());
        asposeProperties.setDefaultFontName(null);
        String currentDefault = settings.getSubstitutionSettings().getDefaultFontSubstitution().getDefaultFontName();

        initializer(Set.of("Noto Sans CJK SC")).afterPropertiesSet();

        assertThat(substitutes("微软雅黑")).isEmpty();
        assertThat(settings.getSubstitutionSettings().getDefaultFontSubstitution().getDefaultFontName())
                .isEqualTo(currentDefault);
    }

    @Test
    void afterPropertiesSet_doesNotThrowWhenNoConfiguredFontExists() {
        asposeProperties.setDefaultFontName("Noto Sans CJK SC");

        assertThatCode(() -> initializer(Set.of()).afterPropertiesSet()).doesNotThrowAnyException();
        assertThat(substitutes("宋体")).containsExactly("Noto Serif CJK SC", "Source Han Serif SC", "AR PL UMing CN");
    }

    private AsposeFontSubstitutionInitializer initializer(Set<String> availableFonts) {
        AsposeFontAvailability availability = () -> availableFonts;
        return new AsposeFontSubstitutionInitializer(asposeProperties, availability, settings);
    }

    private List<String> substitutes(String fontName) {
        Set<String> names = new LinkedHashSet<>();
        Iterable<String> configured = settings.getSubstitutionSettings().getTableSubstitution().getSubstitutes(fontName);
        if (configured != null) {
            configured.forEach(names::add);
        }
        return new ArrayList<>(names);
    }
}
