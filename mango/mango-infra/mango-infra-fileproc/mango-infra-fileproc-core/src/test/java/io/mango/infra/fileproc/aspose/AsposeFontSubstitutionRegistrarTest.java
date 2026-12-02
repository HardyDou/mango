package io.mango.infra.fileproc.aspose;

import com.aspose.words.FontSettings;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Aspose 字体替换表注册。
 *
 * <p>用独立的 {@link FontSettings} 实例断言，不改进程级字体设置，也不依赖真实字体和真实转换。</p>
 */
class AsposeFontSubstitutionRegistrarTest {

    private final FontSettings settings = new FontSettings();

    @Test
    void apply_registersSubstituteWhenCandidateIsAvailable() {
        int applied = AsposeFontSubstitutionRegistrar.apply(
                Map.of("宋体", List.of("Noto Serif CJK SC"), "SimSun", List.of("Noto Serif CJK SC")),
                null, Set.of("Noto Serif CJK SC"), settings);

        assertThat(applied).isEqualTo(2);
        assertThat(substitutes("宋体")).containsExactly("Noto Serif CJK SC");
        assertThat(substitutes("SimSun")).containsExactly("Noto Serif CJK SC");
    }

    @Test
    void apply_picksOnlyFontsThatActuallyExist() {
        AsposeFontSubstitutionRegistrar.apply(
                Map.of("微软雅黑", List.of("Missing Sans", "Noto Sans CJK SC", "Source Han Sans SC")),
                null, Set.of("Noto Sans CJK SC"), settings);

        assertThat(substitutes("微软雅黑")).containsExactly("Noto Sans CJK SC");
    }

    @Test
    void apply_keepsAllCandidatesWhenAvailabilityCannotBeEnumerated() {
        AsposeFontSubstitutionRegistrar.apply(
                Map.of("黑体", List.of("Noto Sans CJK SC", "Source Han Sans SC")), null, Set.of(), settings);

        assertThat(substitutes("黑体")).containsExactly("Noto Sans CJK SC", "Source Han Sans SC");
    }

    @Test
    void apply_warnsButKeepsGoingWhenNoCandidateIsAvailable() {
        assertThatCode(() -> AsposeFontSubstitutionRegistrar.apply(
                Map.of("仿宋", List.of("Missing Serif")), "Noto Sans CJK SC", Set.of("Noto Sans CJK SC"), settings))
                .doesNotThrowAnyException();

        assertThat(substitutes("仿宋")).isEmpty();
        assertThat(defaultFontName()).isEqualTo("Noto Sans CJK SC");
    }

    @Test
    void apply_skipsUnavailableDefaultFontInsteadOfThrowing() {
        String currentDefault = defaultFontName();

        assertThatCode(() -> AsposeFontSubstitutionRegistrar.apply(
                Map.of(), "Missing Font", Set.of("Noto Sans CJK SC"), settings)).doesNotThrowAnyException();

        assertThat(defaultFontName()).isEqualTo(currentDefault);
    }

    @Test
    void apply_leavesSettingsUntouchedWhenNothingIsConfigured() {
        int applied = AsposeFontSubstitutionRegistrar.apply(Map.of(), null, Set.of("Noto Sans CJK SC"), settings);

        assertThat(applied).isZero();
        assertThat(substitutes("宋体")).isEmpty();
    }

    @Test
    void defaultSubstitutes_coverCommonChineseFontsWithExistingCandidateLists() {
        Map<String, List<String>> defaults = AsposeFontSubstitutionRegistrar.defaultSubstitutes();

        assertThat(defaults).containsKeys("宋体", "SimSun", "仿宋", "FangSong", "楷体", "KaiTi",
                "黑体", "SimHei", "微软雅黑", "Microsoft YaHei");
        assertThat(defaults.get("宋体")).isNotEmpty();
    }

    private List<String> substitutes(String fontName) {
        Set<String> names = new LinkedHashSet<>();
        Iterable<String> configured = settings.getSubstitutionSettings().getTableSubstitution().getSubstitutes(fontName);
        if (configured != null) {
            configured.forEach(names::add);
        }
        return new ArrayList<>(names);
    }

    private String defaultFontName() {
        String name = settings.getSubstitutionSettings().getDefaultFontSubstitution().getDefaultFontName();
        return name == null ? "" : name;
    }
}
