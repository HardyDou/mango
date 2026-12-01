package cn.keking.service;

import cn.keking.config.ConfigConstants;
import cn.keking.utils.KkFileUtils;
import cn.keking.utils.WebUtils;
import org.springframework.util.StringUtils;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 压缩包条目在解包目录（{@link ConfigConstants#getDecompressDir()}）中的路径解析。
 *
 * <p>解包目录位于 file-dir 之外，因此条目既不能按 file-dir 拼本地路径，也不允许走静态映射兜底：
 * 预览页与 {@code /compressed-file} 端点都必须经过本类解析。解析规则只有这一份实现，
 * 保证「校验通过」与「实际读盘」落在同一个路径上。</p>
 *
 * @author mango
 */
public final class CompressFileEntryService {

    /**
     * 条目路径被拒绝时下发的占位文件名。
     *
     * <p>占位路径固定落在解包根目录下，而真实条目总是位于 {@code <解包键>/} 子目录内，
     * 因此占位路径不可能命中任何真实条目：后续读盘必然失败，从而走「取不到该文件」的分级文案，
     * 而不是把越界输入暴露成 500。</p>
     */
    public static final String REJECTED_ENTRY_FILE_NAME = "__rejected_entry__";

    private CompressFileEntryService() {
    }

    /**
     * 越界或非法条目的占位路径。
     *
     * <p>该路径永远不是真实条目，也不是「拒绝目录」，唯一用途是把「路径非法」的失败统一到既有的
     * 「预览服务取不到该文件」文案上，避免在预览实现里再分支一次。</p>
     *
     * @return 解包根目录下的占位路径，保证不存在
     */
    public static String rejectedEntryPlaceholderPath() {
        return Paths.get(ConfigConstants.getDecompressDir()).resolve(REJECTED_ENTRY_FILE_NAME).toString();
    }

    /**
     * 解析压缩包条目的绝对路径，只做参数与越界校验，不断言文件存在。
     *
     * @param compressFileKey  解包键，形如 {@code bundle.zip_}，必须是条目的上级目录
     * @param compressFilePath 条目相对路径，形如 {@code bundle.zip_/docs/a.png}
     * @return 解包目录下的绝对路径
     * @throws IllegalArgumentException 参数为空
     * @throws SecurityException        条目不属于该压缩包或路径越界
     */
    public static Path resolveEntryFilePath(String compressFileKey, String compressFilePath) {
        if (!StringUtils.hasText(compressFileKey) || !StringUtils.hasText(compressFilePath)) {
            throw new IllegalArgumentException("压缩包文件参数为空");
        }
        String normalizedKey = normalizeRelativePath(compressFileKey);
        String normalizedPath = normalizeRelativePath(compressFilePath);
        if (KkFileUtils.isIllegalFileName(normalizedKey) || KkFileUtils.isIllegalFileName(normalizedPath)) {
            throw new SecurityException("压缩包文件路径不合法");
        }
        if (!normalizedPath.startsWith(normalizedKey + "/")) {
            throw new SecurityException("压缩包文件路径不属于当前压缩包");
        }

        Path decompressDir = Paths.get(ConfigConstants.getDecompressDir()).toAbsolutePath().normalize();
        Path entryRoot = decompressDir.resolve(normalizedKey).normalize();
        Path entryPath = decompressDir.resolve(normalizedPath).normalize();
        if (!entryRoot.startsWith(decompressDir) || !entryPath.startsWith(entryRoot)) {
            throw new SecurityException("压缩包文件路径越界");
        }
        return entryPath;
    }

    /**
     * 解析压缩包条目的绝对路径，并要求条目是解包目录中的真实文件。
     *
     * @param compressFileKey  解包键
     * @param compressFilePath 条目相对路径
     * @return 条目文件路径
     * @throws IOException 条目不存在或不是普通文件
     */
    public static Path resolveEntryPath(String compressFileKey, String compressFilePath) throws IOException {
        Path entryPath = resolveEntryFilePath(compressFileKey, compressFilePath);
        if (!Files.isRegularFile(entryPath)) {
            throw new FileNotFoundException("压缩包内文件不存在");
        }
        return entryPath;
    }

    /**
     * 按条目文件名推断响应内容类型。
     *
     * @param fullFileName     条目文件名，为空时回退到条目路径
     * @param compressFilePath 条目相对路径
     * @return 内容类型，无法推断时返回 {@code null}
     */
    public static String contentType(String fullFileName, String compressFilePath) {
        String filename = StringUtils.hasText(fullFileName) ? fullFileName : compressFilePath;
        if (!StringUtils.hasText(filename) || !filename.contains(".")) {
            return null;
        }
        return WebUtils.getContentTypeByFilename(filename);
    }

    private static String normalizeRelativePath(String path) {
        return path.replace('\\', '/').replaceFirst("^/+", "");
    }
}
