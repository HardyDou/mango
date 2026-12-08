package io.mango.infra.feign.starter;

import feign.RequestTemplate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class InternalCallFeignInterceptorTest {

    @Test
    @DisplayName("configured token is sent as the internal call header")
    void configuredTokenShouldBeSent() {
        InternalCallFeignInterceptor interceptor = new InternalCallFeignInterceptor();
        ReflectionTestUtils.setField(interceptor, "token", "internal-call-token");
        RequestTemplate template = new RequestTemplate().method(feign.Request.HttpMethod.POST);
        template.uri("/resource/declarations/register");

        interceptor.apply(template);

        Collection<String> values = template.headers().get("X-Internal-Call");
        assertEquals("internal-call-token", first(values));
        // 不再发送签名/时间戳/nonce
        assertNull(template.headers().get("X-Internal-Signature"));
        assertNull(template.headers().get("X-Internal-Timestamp"));
        assertNull(template.headers().get("X-Internal-Nonce"));
    }

    @Test
    @DisplayName("no token configured means no header is added")
    void missingTokenShouldSkipHeader() {
        InternalCallFeignInterceptor interceptor = new InternalCallFeignInterceptor();
        ReflectionTestUtils.setField(interceptor, "token", "");
        RequestTemplate template = new RequestTemplate().method(feign.Request.HttpMethod.GET);
        template.uri("/resource/declarations/register");

        interceptor.apply(template);

        assertNull(template.headers().get("X-Internal-Call"));
    }

    private String first(Collection<String> values) {
        return values == null || values.isEmpty() ? null : values.iterator().next();
    }
}
