package cn.keking.spi;

import java.io.IOException;
import java.nio.file.Path;

/**
 * 引擎 Office 预览的 PDF 转换扩展。
 *
 * <p>引擎未启用 Office 插件（{@code office.plugin.enabled=false}）时，注册本接口的实现可复用平台的
 * 格式转换能力生成 PDF，使包内 Office 文件与单文件预览走同一转换链路。</p>
 */
public interface OfficePdfConverter {

    /**
     * 是否能转换该扩展名。
     *
     * @param suffix 文件扩展名（不带点）
     * @return true 表示可转换为 PDF
     */
    boolean supports(String suffix);

    /**
     * 将源文件转换为 PDF 写入 {@code targetPath}。
     *
     * @param suffix     文件扩展名（不带点）
     * @param fileName   文件名
     * @param sourcePath 源文件路径
     * @param targetPath 目标 PDF 路径
     * @throws IOException 转换失败
     */
    void convert(String suffix, String fileName, Path sourcePath, Path targetPath) throws IOException;
}
