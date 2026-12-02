package io.mango.infra.fileproc.aspose;

import com.aspose.words.FontSettings;
import com.aspose.words.TableSubstitutionRule;
import io.mango.common.result.Require;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 把「文档引用的字体 → 本机相近字体」替换表写入 Aspose.Words 的字体替换设置。
 *
 * <p>文档引用的商业中文字体（宋体、仿宋、黑体、微软雅黑等）在本机不存在时，Aspose.Words
 * 找不到任何字形，输出是整页空白。替换表让渲染改用本机已有的相近字体，由
 * {@link TableSubstitutionRule} 承担；{@code DefaultFontSubstitutionRule} 只在替换表也没命中时兜底。</p>
 *
 * <p>与字体目录注册一致：只写替换设置，不动 {@code FontSettings#setFontsSources}，系统字体来源语义不变。
 * 替换表为空且没有默认字体时完全不触碰进程级 {@code FontSettings}，行为与未配置时一致。</p>
 */
public final class AsposeFontSubstitutionRegistrar {

    private static final List<String> CJK_SERIF = List.of("Noto Serif CJK SC", "Source Han Serif SC", "AR PL UMing CN");

    private static final List<String> CJK_SANS = List.of("Noto Sans CJK SC", "Source Han Sans SC", "WenQuanYi Micro Hei");

    private static final List<String> CJK_KAI = List.of("AR PL UKai CN", "Noto Serif CJK SC", "Source Han Serif SC");

    private static final Logger LOGGER = LoggerFactory.getLogger(AsposeFontSubstitutionRegistrar.class);

    private AsposeFontSubstitutionRegistrar() {
    }

    /**
     * 默认替换表：中文字体族名与拉丁名都登记，避免调用方漏配其一。
     *
     * @return 缺失字体 → 候选字体（按优先级）的可变副本
     */
    public static Map<String, List<String>> defaultSubstitutes() {
        Map<String, List<String>> substitutes = new LinkedHashMap<>();
        putFontFamily(substitutes, CJK_SERIF, "宋体", "SimSun", "新宋体", "NSimSun", "仿宋", "FangSong");
        putFontFamily(substitutes, CJK_KAI, "楷体", "KaiTi");
        putFontFamily(substitutes, CJK_SANS, "黑体", "SimHei", "微软雅黑", "Microsoft YaHei");
        return substitutes;
    }

    /**
     * 应用替换表与默认字体。
     *
     * @param substitutes     缺失字体 → 候选字体（按优先级）；为空表示不配置
     * @param defaultFontName 替换表也没命中时的默认字体；空表示不设置
     * @param availableFonts  本机可用字体名；无法枚举时传空集合，此时按配置原样注册，由 Aspose 自己择一
     * @param settings        目标字体设置
     * @return 实际写入的替换映射数量
     */
    public static int apply(Map<String, List<String>> substitutes, String defaultFontName,
                            Set<String> availableFonts, FontSettings settings) {
        Require.notNull(settings, "Aspose 字体设置不能为空");
        int applied = applySubstitutes(substitutes, availableFonts, settings);
        boolean defaultApplied = applyDefaultFont(defaultFontName, availableFonts, settings);
        if (applied > 0 || defaultApplied) {
            LOGGER.info("Aspose 字体替换已生效：替换映射 {} 条，默认字体 {}", applied,
                    defaultApplied ? defaultFontName : "未设置");
        }
        return applied;
    }

    private static int applySubstitutes(Map<String, List<String>> substitutes, Set<String> availableFonts,
                                        FontSettings settings) {
        if (substitutes == null || substitutes.isEmpty()) {
            return 0;
        }
        int applied = 0;
        for (Map.Entry<String, List<String>> entry : substitutes.entrySet()) {
            String original = entry.getKey();
            if (original == null || original.isBlank()) {
                continue;
            }
            List<String> candidates = usableCandidates(original, entry.getValue(), availableFonts);
            if (candidates.isEmpty()) {
                LOGGER.warn("Aspose 字体替换：{} 的候选字体 {} 都不可用，跳过该映射；缺失字形仍会按默认字体或空页渲染。"
                                + "请安装候选字体，或用 mango.fileproc.aspose.font-substitutions 指定本机已有字体。",
                        original, entry.getValue());
                continue;
            }
            settings.getSubstitutionSettings().getTableSubstitution()
                    .setSubstitutes(original, candidates.toArray(String[]::new));
            applied++;
        }
        return applied;
    }

    private static List<String> usableCandidates(String original, List<String> candidates, Set<String> availableFonts) {
        List<String> usable = new ArrayList<>();
        if (candidates == null) {
            return usable;
        }
        for (String candidate : candidates) {
            if (candidate == null || candidate.isBlank() || candidate.equalsIgnoreCase(original)) {
                continue;
            }
            // 枚举不到任何字体时无法判断可用性，原样交给 Aspose 自己挑，避免把有效配置整体丢掉。
            if (availableFonts != null && !availableFonts.isEmpty() && !availableFonts.contains(candidate)) {
                continue;
            }
            usable.add(candidate);
        }
        return usable;
    }

    private static boolean applyDefaultFont(String defaultFontName, Set<String> availableFonts, FontSettings settings) {
        if (defaultFontName == null || defaultFontName.isBlank()) {
            return false;
        }
        if (availableFonts != null && !availableFonts.isEmpty() && !availableFonts.contains(defaultFontName)) {
            LOGGER.warn("Aspose 默认字体 {} 不可用，已跳过设置；缺失字形仍可能渲染为空白。", defaultFontName);
            return false;
        }
        settings.getSubstitutionSettings().getDefaultFontSubstitution().setDefaultFontName(defaultFontName);
        return true;
    }

    private static void putFontFamily(Map<String, List<String>> substitutes, List<String> candidates, String... names) {
        for (String name : names) {
            substitutes.put(name, candidates);
        }
    }
}
