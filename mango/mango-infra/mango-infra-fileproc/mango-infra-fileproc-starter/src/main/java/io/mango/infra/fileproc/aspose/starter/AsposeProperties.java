package io.mango.infra.fileproc.aspose.starter;

import io.mango.infra.fileproc.aspose.AsposeFontSubstitutionRegistrar;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Aspose 工具配置。
 */
@ConfigurationProperties(prefix = "mango.fileproc.aspose")
public class AsposeProperties {

    /**
     * 是否启用 Aspose 工具自动配置。
     */
    private boolean enabled = true;

    /**
     * Aspose License 通用位置。支持 classpath 路径、文件路径或目录路径。
     */
    private String licenseLocation = "classpath:/aspose/license.xml";

    /**
     * Aspose.Words License 位置。
     */
    private String wordsLicenseLocation;

    /**
     * Aspose.Cells License 位置。
     */
    private String cellsLicenseLocation;

    /**
     * Aspose.Slides License 位置。
     */
    private String slidesLicenseLocation;

    /**
     * Aspose.PDF License 位置。
     */
    private String pdfLicenseLocation;

    /**
     * Aspose.Imaging License 位置。
     */
    private String imagingLicenseLocation;

    /**
     * 额外字体目录，追加到 Aspose.Words 现有字体来源之后。
     *
     * <p>只追加不替换：系统字体来源仍然生效，缺失的中文字体从这些目录补齐。
     * 为空时完全不触碰 Aspose 的全局字体设置。</p>
     */
    private List<String> fontsFolders = new ArrayList<>();

    /**
     * 字体缺失是否中断启动。默认 {@code false}：缺字体属于渲染质量问题，不应让应用起不来；
     * 只有显式置为 {@code true} 时，自检发现缺字体才抛异常。
     */
    private boolean fontCheckFatal;

    /**
     * 缺失字体 → 相近可用字体（按优先级）。
     *
     * <p>默认值覆盖中文文档常见字体（宋体、仿宋、楷体、黑体、微软雅黑及其拉丁名）。
     * 候选字体按本机实际可用字体择一，全部不可用时只告警并继续转换。置为空 Map 表示不做替换。</p>
     */
    private Map<String, List<String>> fontSubstitutions = AsposeFontSubstitutionRegistrar.defaultSubstitutes();

    /**
     * 替换表也没命中时使用的默认字体。默认空：不设置，行为与未接入替换表时一致。
     */
    private String defaultFontName;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getLicenseLocation() {
        return licenseLocation;
    }

    public void setLicenseLocation(String licenseLocation) {
        this.licenseLocation = licenseLocation;
    }

    public String getWordsLicenseLocation() {
        return wordsLicenseLocation;
    }

    public void setWordsLicenseLocation(String wordsLicenseLocation) {
        this.wordsLicenseLocation = wordsLicenseLocation;
    }

    public String getCellsLicenseLocation() {
        return cellsLicenseLocation;
    }

    public void setCellsLicenseLocation(String cellsLicenseLocation) {
        this.cellsLicenseLocation = cellsLicenseLocation;
    }

    public String getSlidesLicenseLocation() {
        return slidesLicenseLocation;
    }

    public void setSlidesLicenseLocation(String slidesLicenseLocation) {
        this.slidesLicenseLocation = slidesLicenseLocation;
    }

    public String getPdfLicenseLocation() {
        return pdfLicenseLocation;
    }

    public void setPdfLicenseLocation(String pdfLicenseLocation) {
        this.pdfLicenseLocation = pdfLicenseLocation;
    }

    public String getImagingLicenseLocation() {
        return imagingLicenseLocation;
    }

    public void setImagingLicenseLocation(String imagingLicenseLocation) {
        this.imagingLicenseLocation = imagingLicenseLocation;
    }

    public List<String> getFontsFolders() {
        return fontsFolders;
    }

    public void setFontsFolders(List<String> fontsFolders) {
        this.fontsFolders = fontsFolders;
    }

    public boolean isFontCheckFatal() {
        return fontCheckFatal;
    }

    public void setFontCheckFatal(boolean fontCheckFatal) {
        this.fontCheckFatal = fontCheckFatal;
    }

    public Map<String, List<String>> getFontSubstitutions() {
        return fontSubstitutions;
    }

    public void setFontSubstitutions(Map<String, List<String>> fontSubstitutions) {
        this.fontSubstitutions = fontSubstitutions == null ? new LinkedHashMap<>() : fontSubstitutions;
    }

    public String getDefaultFontName() {
        return defaultFontName;
    }

    public void setDefaultFontName(String defaultFontName) {
        this.defaultFontName = defaultFontName;
    }

}
