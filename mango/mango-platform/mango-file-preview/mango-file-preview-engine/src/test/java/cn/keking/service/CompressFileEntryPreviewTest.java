package cn.keking.service;

import cn.keking.config.ConfigConstants;
import cn.keking.model.FileAttribute;
import cn.keking.service.cache.impl.CacheServiceJDKImpl;
import cn.keking.service.impl.OtherFilePreviewImpl;
import cn.keking.service.impl.SimTextFilePreviewImpl;
import org.apache.commons.codec.binary.Base64;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.ui.ExtendedModelMap;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Issue #1477：压缩包条目的本地路径必须按解包目录解析，取不到内容时必须给分级文案。
 *
 * <p>覆盖三点事实：</p>
 * <ul>
 *   <li>{@link FileHandlerService#getFileAttribute} 对压缩包条目下发的 {@code originFilePath}
 *       指向 {@link ConfigConstants#getDecompressDir()}，而不是 file-dir；</li>
 *   <li>文本条目能读到解包目录中的真实内容；</li>
 *   <li>条目已不存在时不再回落到「文件不存在或者已经被删除」的统一文案。</li>
 * </ul>
 */
class CompressFileEntryPreviewTest {

    private static final String ARCHIVE_KEY = "bundle.zip_";
    private static final String TEXT_ENTRY = ARCHIVE_KEY + "/docs/secret.txt";
    private static final String SECRET_CONTENT = "compress-entry-secret-1477";

    private static Path fileDir;
    private static Path decompressDir;
    /**
     * {@link ConfigConstants} 的目录与开关都是 JVM 级静态字段，{@code getDecompressDir()} 未配置时返回
     * 由 file-dir 推导出的默认值。若按 getter 取快照再写回，会把「未配置」变成「显式配置」，污染后续用例，
     * 因此这里按字段原值快照/还原。
     */
    private static final List<String> TOUCHED_FIELDS = List.of(
            "fileDir", "decompressDir", "key", "cacheEnabled", "prohibit", "trustHostSet", "notTrustHostSet");
    private static final Map<String, Object> ORIGINAL_STATE = new LinkedHashMap<>();
    private static FileHandlerService fileHandlerService;
    private static SimTextFilePreviewImpl textPreview;

    @BeforeAll
    static void prepare() throws IOException {
        fileDir = Files.createTempDirectory("mango-entry-file-dir-");
        decompressDir = Files.createTempDirectory("mango-entry-decompress-dir-");
        Path entry = decompressDir.resolve(TEXT_ENTRY);
        Files.createDirectories(entry.getParent());
        Files.writeString(entry, SECRET_CONTENT, StandardCharsets.UTF_8);

        TOUCHED_FIELDS.forEach(field -> ORIGINAL_STATE.put(field, ReflectionTestUtils.getField(ConfigConstants.class, field)));
        ConfigConstants.setFileDirValue(fileDir.toString());
        ConfigConstants.setDecompressDirValue(decompressDir.toString());

        ConfigConstants.setKeyValue("false");
        ConfigConstants.setCacheEnabledValueValue(Boolean.FALSE);
        ConfigConstants.setProhibitValue(new String[] {"exe", "dll"});
        ConfigConstants.setTrustHostValue("default");
        ConfigConstants.setNotTrustHostValue("default");

        CacheServiceJDKImpl cacheService = new CacheServiceJDKImpl();
        cacheService.initCache();
        fileHandlerService = new FileHandlerService(cacheService);
        ReflectionTestUtils.setField(fileHandlerService, "uriEncoding", "UTF-8");
        textPreview = new SimTextFilePreviewImpl(fileHandlerService, new OtherFilePreviewImpl());
    }

    @AfterAll
    static void restore() throws IOException {
        ORIGINAL_STATE.forEach((field, value) -> ReflectionTestUtils.setField(ConfigConstants.class, field, value));
        deleteRecursively(fileDir);
        deleteRecursively(decompressDir);
    }

    @Test
    void getFileAttribute_whenCompressEntry_resolvesOriginFileUnderDecompressDir() {
        FileAttribute attribute = fileHandlerService.getFileAttribute(entryUrl(TEXT_ENTRY), entryRequest(TEXT_ENTRY));

        assertThat(attribute.isCompressFile()).isTrue();
        assertThat(attribute.getCompressFileKey()).isEqualTo(ARCHIVE_KEY);
        assertThat(attribute.getSkipDownLoad()).isTrue();
        assertThat(attribute.getOriginFilePath())
                .isEqualTo(decompressDir.resolve(TEXT_ENTRY).toAbsolutePath().normalize().toString());
        assertThat(attribute.getCacheName()).startsWith("_decompression");
    }

    @Test
    void textPreview_whenEntryExists_readsContentFromDecompressDir() {
        FileAttribute attribute = fileHandlerService.getFileAttribute(entryUrl(TEXT_ENTRY), entryRequest(TEXT_ENTRY));
        ExtendedModelMap model = new ExtendedModelMap();

        String view = textPreview.filePreviewHandle(attribute.getUrl(), model, attribute);

        assertThat(view).isEqualTo(FilePreview.TXT_FILE_PREVIEW_PAGE);
        String textData = (String) model.getAttribute("textData");
        assertThat(new String(Base64.decodeBase64(textData), StandardCharsets.UTF_8))
                .isEqualTo(SECRET_CONTENT + "\r\n");
    }

    @Test
    void textPreview_whenEntryMissing_reportsGradedMessageInsteadOfUnifiedNotFound() {
        String missingEntry = ARCHIVE_KEY + "/docs/missing.txt";
        FileAttribute attribute = fileHandlerService.getFileAttribute(entryUrl(missingEntry), entryRequest(missingEntry));
        ExtendedModelMap model = new ExtendedModelMap();

        String view = textPreview.filePreviewHandle(attribute.getUrl(), model, attribute);

        assertThat(view).isEqualTo(FilePreview.NOT_SUPPORTED_FILE_PAGE);
        String message = (String) model.getAttribute("msg");
        assertThat(message).contains("预览服务取不到该文件");
        assertThat(message).doesNotContain("文件不存在或者已经被删除");
    }

    @Test
    void getFileAttribute_whenEntryPathEscapesItsCompressFileKey_degradesInsteadOfThrowing() {
        // 条目参数来自请求：别的压缩包的路径必须被拒绝，但不能把校验异常抛成 500。
        String foreignEntry = "other-archive.zip_/docs/secret.txt";
        FileAttribute attribute = fileHandlerService.getFileAttribute(entryUrl(foreignEntry), entryRequest(foreignEntry));

        assertThat(attribute.getOriginFilePath())
                .isEqualTo(CompressFileEntryService.rejectedEntryPlaceholderPath());
        assertThat(attribute.isCompressFile()).isTrue();

        ExtendedModelMap model = new ExtendedModelMap();
        String view = textPreview.filePreviewHandle(attribute.getUrl(), model, attribute);

        assertThat(view).isEqualTo(FilePreview.NOT_SUPPORTED_FILE_PAGE);
        assertThat((String) model.getAttribute("msg")).contains("预览服务取不到该文件");
    }

    private static MockHttpServletRequest entryRequest(String compressFilePath) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setParameter("kkCompressfileKey", ARCHIVE_KEY);
        request.setParameter("kkCompressfilepath", compressFilePath);
        request.setParameter("fullfilename", compressFilePath.substring(compressFilePath.lastIndexOf('/') + 1));
        return request;
    }

    private static String entryUrl(String compressFilePath) {
        String fileName = compressFilePath.substring(compressFilePath.lastIndexOf('/') + 1);
        return "http://127.0.0.1:20680/compressed-file?kkCompressfileKey=" + ARCHIVE_KEY
                + "&kkCompressfilepath=" + URLEncoder.encode(compressFilePath, StandardCharsets.UTF_8)
                + "&fullfilename=" + fileName;
    }

    private static void deleteRecursively(Path root) throws IOException {
        if (root == null || !Files.exists(root)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(root)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
        }
    }
}
