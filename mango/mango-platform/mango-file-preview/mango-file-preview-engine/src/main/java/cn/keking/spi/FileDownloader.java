package cn.keking.spi;

import cn.keking.model.FileAttribute;
import cn.keking.model.ReturnResponse;

/**
 * 可扩展的文件下载器。
 *
 * <p>引擎默认的下载实现（HTTP / file 协议等）保持不变；需要接入自有存储时，注册一个
 * {@code supports} 返回 true 的实现，由它负责把源文件落到 {@code fileAttribute} 指定的路径。</p>
 */
public interface FileDownloader {

    /**
     * 是否能处理该文件属性。
     *
     * @param fileAttribute 文件属性
     * @return true 表示由本实现下载
     */
    boolean supports(FileAttribute fileAttribute);

    /**
     * 下载文件到 {@link FileAttribute#getOutFilePath()} 约定的路径。
     *
     * @param fileAttribute 文件属性
     * @param fileName      引擎侧文件名
     * @return 与引擎内置下载一致的返回结构：{@code code=0} 且 {@code content=落盘路径}
     */
    ReturnResponse<String> download(FileAttribute fileAttribute, String fileName);

    /**
     * 校验取源标识当前是否可用（票据存在且未过期）。
     *
     * <p>信任门在放行前调用，只读校验：不取流、不消费票据。默认 {@code false}，即未实现校验的
     * 下载器不会被信任门放行。</p>
     *
     * @param sourceId 取源标识
     * @return true 表示该标识当前可用
     */
    default boolean verify(String sourceId) {
        return false;
    }

    /**
     * 预览失败页可用的下载地址（相对站点根路径）。默认不提供下载入口。
     *
     * @param fileAttribute 文件属性
     * @return 下载地址；返回 {@code null} 表示不提供
     */
    default String downloadUrl(FileAttribute fileAttribute) {
        return null;
    }

}
