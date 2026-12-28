package io.mango.infra.web.filter;

import io.mango.infra.web.api.IInternalPathProvider;
import io.mango.infra.web.starter.MangoWebProperties;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.Ordered;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InternalCallFilterTest {

    private static final String TOKEN = "internal-call-token";

    @Test
    @DisplayName("non-internal path should pass through filter")
    void nonInternalPathShouldPassThrough() throws Exception {
        InternalCallFilter filter = newFilter(List.of("/internal/**"), TOKEN);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/profile");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean invoked = new AtomicBoolean(false);

        filter.doFilter(request, response, chain(invoked));

        assertTrue(invoked.get());
        assertEquals(200, response.getStatus());
        assertFalse(Boolean.TRUE.equals(request.getAttribute("io.mango.infra.web.support.InternalCallAttributes.VERIFIED")));
    }

    @Test
    @DisplayName("non-internal path with configured token should be verified as internal call")
    void nonInternalPathWithConfiguredTokenShouldBeVerified() throws Exception {
        InternalCallFilter filter = newFilter(List.of("/internal/**"), TOKEN);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/system/dict/data/options");
        request.addHeader("X-Internal-Call", TOKEN);
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean invoked = new AtomicBoolean(false);

        filter.doFilter(request, response, chain(invoked));

        assertTrue(invoked.get());
        assertEquals(200, response.getStatus());
        assertTrue(Boolean.TRUE.equals(request.getAttribute("io.mango.infra.web.support.InternalCallAttributes.VERIFIED")));
    }

    @Test
    @DisplayName("non-internal path with wrong token should be rejected")
    void nonInternalPathWithWrongTokenShouldBeRejected() throws Exception {
        InternalCallFilter filter = newFilter(List.of("/internal/**"), TOKEN);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/system/dict/data/options");
        request.addHeader("X-Internal-Call", "nope");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean invoked = new AtomicBoolean(false);

        filter.doFilter(request, response, chain(invoked));

        assertFalse(invoked.get());
        assertEquals(403, response.getStatus());
    }

    @Test
    @DisplayName("internal path without token header should be rejected")
    void internalPathWithoutHeaderShouldBeRejected() throws Exception {
        InternalCallFilter filter = newFilter(List.of("/internal/**"), TOKEN);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/internal/config");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean invoked = new AtomicBoolean(false);

        filter.doFilter(request, response, chain(invoked));

        assertFalse(invoked.get());
        assertEquals(403, response.getStatus());
        assertTrue(response.getContentAsString().contains("Invalid internal call token"));
    }

    @Test
    @DisplayName("internal path with wrong token should be rejected")
    void internalPathWithWrongTokenShouldBeRejected() throws Exception {
        InternalCallFilter filter = newFilter(List.of("/internal/**"), TOKEN);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/internal/config");
        request.addHeader("X-Internal-Call", "nope");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean invoked = new AtomicBoolean(false);

        filter.doFilter(request, response, chain(invoked));

        assertFalse(invoked.get());
        assertEquals(403, response.getStatus());
    }

    @Test
    @DisplayName("internal path with the configured token should pass")
    void internalPathWithConfiguredTokenShouldPass() throws Exception {
        InternalCallFilter filter = newFilter(List.of("/internal/**"), TOKEN);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/internal/config");
        request.addHeader("X-Internal-Call", TOKEN);
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean invoked = new AtomicBoolean(false);

        filter.doFilter(request, response, chain(invoked));

        assertTrue(invoked.get());
        assertEquals(200, response.getStatus());
    }

    @Test
    @DisplayName("token rotation: every token in the comma separated list is accepted")
    void rotationTokenListShouldAllBeAccepted() throws Exception {
        InternalCallFilter filter = newFilter(List.of("/internal/**"), "new-token, old-token");

        for (String token : List.of("new-token", "old-token")) {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/internal/config");
            request.addHeader("X-Internal-Call", token);
            MockHttpServletResponse response = new MockHttpServletResponse();
            AtomicBoolean invoked = new AtomicBoolean(false);

            filter.doFilter(request, response, chain(invoked));

            assertTrue(invoked.get(), "token should be accepted: " + token);
        }
    }

    @Test
    @DisplayName("configured additional path is treated as internal")
    void additionalPathShouldBeProtected() throws Exception {
        InternalCallFilter filter = newFilter(List.of("/internal/**", "/resource/declarations/register"), TOKEN);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/resource/declarations/register");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean invoked = new AtomicBoolean(false);

        filter.doFilter(request, response, chain(invoked));

        assertFalse(invoked.get());
        assertEquals(403, response.getStatus());
    }

    @Test
    @DisplayName("empty token configuration rejects every internal request")
    void missingTokenConfigurationShouldReject() throws Exception {
        InternalCallFilter filter = newFilter(List.of("/internal/**"), "");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/internal/config");
        request.addHeader("X-Internal-Call", "true");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean invoked = new AtomicBoolean(false);

        filter.doFilter(request, response, chain(invoked));

        assertFalse(invoked.get());
        assertEquals(403, response.getStatus());
        assertTrue(response.getContentAsString().contains("not configured"));
    }

    @Test
    @DisplayName("filter runs before most other servlet filters")
    void orderShouldBeEarly() {
        assertEquals(Ordered.HIGHEST_PRECEDENCE + 20, newFilter(List.of("/internal/**"), TOKEN).getOrder());
    }

    private InternalCallFilter newFilter(List<String> paths, String token) {
        MangoWebProperties properties = new MangoWebProperties();
        properties.getInner().setToken(token);
        IInternalPathProvider provider = () -> paths;
        InternalCallFilter filter = new InternalCallFilter(provider, properties);
        filter.onApplicationStarted();
        return filter;
    }

    private FilterChain chain(AtomicBoolean invoked) {
        return (request, response) -> invoked.set(true);
    }
}
