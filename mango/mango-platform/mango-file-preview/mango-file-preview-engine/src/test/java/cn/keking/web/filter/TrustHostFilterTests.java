package cn.keking.web.filter;

import cn.keking.config.ConfigConstants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class TrustHostFilterTests {

    private final TrustHostFilter trustHostFilter = new TrustHostFilter();

    @AfterEach
    void tearDown() {
        ConfigConstants.setTrustHostValue("default");
        ConfigConstants.setNotTrustHostValue("default");
    }

    @Test
    void shouldBlockWildcardNotTrustHostPattern() {
        ConfigConstants.setTrustHostValue("*");
        ConfigConstants.setNotTrustHostValue("192.168.*");

        assertTrue(trustHostFilter.isNotTrustHost("192.168.1.10"));
        assertFalse(trustHostFilter.isNotTrustHost("8.8.8.8"));
        assertFalse(trustHostFilter.isNotTrustHost("192.168.evil.com"));
    }

    @Test
    void shouldBlockCidrNotTrustHostPattern() {
        ConfigConstants.setTrustHostValue("*");
        ConfigConstants.setNotTrustHostValue("10.0.0.0/8");

        assertTrue(trustHostFilter.isNotTrustHost("10.1.2.3"));
        assertFalse(trustHostFilter.isNotTrustHost("11.1.2.3"));
        // Ensure hostnames are not matched by CIDR-based not-trust rules (no DNS resolution)
        assertFalse(trustHostFilter.isNotTrustHost("localhost"));
    }

    @Test
    void shouldSupportHighBitIpv4InCidrMatching() {
        ConfigConstants.setTrustHostValue("*");
        ConfigConstants.setNotTrustHostValue("200.0.0.0/8");

        assertTrue(trustHostFilter.isNotTrustHost("200.1.2.3"));
        assertFalse(trustHostFilter.isNotTrustHost("199.1.2.3"));
    }

    @Test
    void shouldSupportIpv4UpperBoundaryCidrMatching() {
        ConfigConstants.setTrustHostValue("*");
        ConfigConstants.setNotTrustHostValue("255.255.255.255/32");

        assertTrue(trustHostFilter.isNotTrustHost("255.255.255.255"));
        assertFalse(trustHostFilter.isNotTrustHost("255.255.255.254"));
    }

    @Test
    void shouldDenyWhenHostIsBlankOrNull() {
        ConfigConstants.setTrustHostValue("*");
        ConfigConstants.setNotTrustHostValue("default");

        assertTrue(trustHostFilter.isNotTrustHost(null));
        assertTrue(trustHostFilter.isNotTrustHost(" "));
    }

    @Test
    void shouldAllowWildcardTrustHostPattern() {
        ConfigConstants.setTrustHostValue("*.trusted.com");
        ConfigConstants.setNotTrustHostValue("default");

        assertFalse(trustHostFilter.isNotTrustHost("api.trusted.com"));
        assertTrue(trustHostFilter.isNotTrustHost("api.evil.com"));
    }

    @Test
    void shouldKeepBlacklistHigherPriorityThanWhitelist() {
        ConfigConstants.setTrustHostValue("*");
        ConfigConstants.setNotTrustHostValue("127.0.0.1,10.*");

        assertTrue(trustHostFilter.isNotTrustHost("127.0.0.1"));
        assertTrue(trustHostFilter.isNotTrustHost("10.1.2.3"));
        assertFalse(trustHostFilter.isNotTrustHost("8.8.8.8"));
    }

    @Test
    void shouldStillEnforceWhitelistWhenBlacklistConfigured() {
        ConfigConstants.setTrustHostValue("internal.example.com");
        ConfigConstants.setNotTrustHostValue("127.0.0.1");

        assertFalse(trustHostFilter.isNotTrustHost("internal.example.com"));
        assertTrue(trustHostFilter.isNotTrustHost("8.8.8.8"));
    }

    @Test
    void shouldAllowInternalCompressEntryUrl() {
        String url = "http://127.0.0.1:5173/api/mango-preview-e2e.zip_/mango-preview-zip-entry.txt"
                + "?kkCompressfileKey=mango-preview-e2e.zip_"
                + "&kkCompressfilepath=mango-preview-e2e.zip_%2Fmango-preview-zip-entry.txt"
                + "&fullfilename=mango-preview-zip-entry.txt";

        assertTrue(trustHostFilter.isInternalCompressEntryUrl(url));
    }

    @Test
    void shouldAllowInternalCompressedFileEndpointUrl() {
        String url = "http://127.0.0.1:5173/api/compressed-file"
                + "?kkCompressfileKey=mango-preview-e2e.zip_"
                + "&kkCompressfilepath=mango-preview-e2e.zip_%2Fsample.pdf"
                + "&fullfilename=sample.pdf";

        assertTrue(trustHostFilter.isInternalCompressEntryUrl(url));
    }

    @Test
    void shouldAllowInternalCompressedFileEndpointUrlWithEncodedChineseZipName() {
        String url = "http://127.0.0.1:5581/api/compressed-file"
                + "?kkCompressfileKey=%E5%BD%92%E6%A1%A3.zip_"
                + "&kkCompressfilepath=%E5%BD%92%E6%A1%A3.zip_%2FwKgoC2C5dB6AYzBLAA0nUxSwXjw727.pdf"
                + "&fullfilename=wKgoC2C5dB6AYzBLAA0nUxSwXjw727.pdf";

        assertTrue(trustHostFilter.isInternalCompressEntryUrl(url));
    }

    @Test
    void shouldAllowInternalCompressedFileEndpointUrlWithoutFullfilename() {
        // 压缩包内图片/PDF 的子资源请求不一定带 fullfilename，白名单不能因此把条目当外部站点拦下。
        String url = "http://127.0.0.1:20680/api/compressed-file"
                + "?kkCompressfileKey=mango-preview-e2e.zip_"
                + "&kkCompressfilepath=mango-preview-e2e.zip_%2Fdocs%2Fpic.png";

        assertTrue(trustHostFilter.isInternalCompressEntryUrl(url));
    }

    @Test
    void shouldStillRejectNonEntryUrlWhenCompressParamsAreInconsistent() {
        String url = "http://evil.example.com/api/compressed-file"
                + "?kkCompressfileKey=mango-preview-e2e.zip_"
                + "&kkCompressfilepath=other.zip_%2Fdocs%2Fpic.png";

        assertFalse(trustHostFilter.isInternalCompressEntryUrl(url));
    }

    @Test
    void shouldRejectNonEntryUrlFromUntrustedHostAtFilter() throws Exception {
        ConfigConstants.setTrustHostValue("preview.internal");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/getCorsFile");
        request.setParameter("url", Base64.getEncoder().encodeToString(
                "http://untrusted.example.com/api/file/files/download?id=1".getBytes(StandardCharsets.UTF_8)));
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean chainInvoked = new AtomicBoolean();

        TrustHostFilter filter = new TrustHostFilter();
        filter.init(null);
        filter.doFilter(request, response, (servletRequest, servletResponse) -> chainInvoked.set(true));

        assertFalse(chainInvoked.get(), "非条目地址且站点未授信时必须拒绝");
        assertEquals(403, response.getStatus());
        assertTrue(response.getContentAsString(StandardCharsets.UTF_8).contains("未授信"));
    }

    @Test
    void shouldPassCompressEntryUrlWithoutFullfilenameAtFilter() throws Exception {
        ConfigConstants.setTrustHostValue("preview.internal");
        String entryUrl = "http://untrusted.example.com/api/compressed-file"
                + "?kkCompressfileKey=mango-preview-e2e.zip_"
                + "&kkCompressfilepath=mango-preview-e2e.zip_%2Fdocs%2Fpic.png";
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/getCorsFile");
        request.setParameter("url", Base64.getEncoder().encodeToString(entryUrl.getBytes(StandardCharsets.UTF_8)));
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean chainInvoked = new AtomicBoolean();

        TrustHostFilter filter = new TrustHostFilter();
        filter.init(null);
        filter.doFilter(request, response, (servletRequest, servletResponse) -> chainInvoked.set(true));

        assertTrue(chainInvoked.get(), "压缩包条目地址走内部豁免，不校验站点");
        assertEquals(200, response.getStatus());
    }

    @Test
    void shouldRejectEntryUrlContainingParentTraversalEvenForTrustedHost() throws Exception {
        // 带 .. 的条目路径不享受内部豁免：合法条目永远位于 <解包键>/ 之下，不需要 ..，
        // 因此即便站点不可信，也必须按普通外部 URL 走白名单判定（此处被拒）。
        ConfigConstants.setTrustHostValue("preview.internal");
        String entryUrl = "http://untrusted.example.com/api/compressed-file"
                + "?kkCompressfileKey=bundle.zip_"
                + "&kkCompressfilepath=bundle.zip_%2F..%2F..%2Fetc%2Fpasswd";
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/getCorsFile");
        request.setParameter("url", Base64.getEncoder().encodeToString(entryUrl.getBytes(StandardCharsets.UTF_8)));
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean chainInvoked = new AtomicBoolean();

        TrustHostFilter filter = new TrustHostFilter();
        filter.init(null);
        filter.doFilter(request, response, (servletRequest, servletResponse) -> chainInvoked.set(true));

        assertFalse(chainInvoked.get(), "带 .. 的条目路径必须在过滤器阶段拦截");
        assertEquals(403, response.getStatus());
    }

    @Test
    void shouldRejectEntryUrlWhosePathEscapesItsCompressFileKeyAtFilter() throws Exception {
        // kkCompressfileKey 与 kkCompressfilepath 不一致时不能因为「带了 kk 参数」就绕过站点校验，
        // 否则任意 host 只要拼一对不匹配的参数就能让引擎代取文件。
        ConfigConstants.setTrustHostValue("preview.internal");
        String forgedUrl = "http://evil.example.com/api/compressed-file"
                + "?kkCompressfileKey=mango-preview-e2e.zip_"
                + "&kkCompressfilepath=other-archive.zip_%2Fdocs%2Fsecret.pdf";
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/getCorsFile");
        request.setParameter("url", Base64.getEncoder().encodeToString(forgedUrl.getBytes(StandardCharsets.UTF_8)));
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean chainInvoked = new AtomicBoolean();

        TrustHostFilter filter = new TrustHostFilter();
        filter.init(null);
        filter.doFilter(request, response, (servletRequest, servletResponse) -> chainInvoked.set(true));

        assertFalse(chainInvoked.get(), "条目路径不属于该 key 时必须按外部站点处理并拒绝");
        assertEquals(403, response.getStatus());
        assertTrue(response.getContentAsString(StandardCharsets.UTF_8).contains("未授信"));
    }

    @Test
    void shouldRejectPlainLocalhostUrlAsInternalCompressEntryUrl() {
        String url = "http://127.0.0.1:5173/api/file-preview/files/download/1";

        assertFalse(trustHostFilter.isInternalCompressEntryUrl(url));
    }
}
