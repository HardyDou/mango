package io.mango.infra.feign.starter;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.util.StringUtils;

/**
 * Feign interceptor for internal calls.
 *
 * <p>Adds a single header {@code X-Internal-Call: <token>} so the callee can tell a
 * service-to-service call apart from a user request. The token comes from
 * {@code mango.web.inner.token} — the same key the server side filter reads.
 *
 * <p>There is no signature, timestamp or nonce: the premise is a trusted internal network
 * with internal ports not exposed to the outside.
 *
 * @author Mango
 */
public class InternalCallFeignInterceptor implements RequestInterceptor, Ordered {

    public static final int ORDER = ModuleTargetFeignInterceptor.ORDER + 100;

    private static final Logger LOGGER = LoggerFactory.getLogger(InternalCallFeignInterceptor.class);

    private static final String INTERNAL_CALL_HEADER = "X-Internal-Call";

    /**
     * 内部调用令牌，与服务端 {@code mango.web.inner.token} 同一个键。
     */
    @Value("${mango.web.inner.token:}")
    private String token;

    @Override
    public void apply(RequestTemplate template) {
        if (!StringUtils.hasText(token)) {
            LOGGER.debug("No internal call token configured (mango.web.inner.token), skipping header");
            return;
        }
        template.header(INTERNAL_CALL_HEADER, token);
    }

    @Override
    public int getOrder() {
        return ORDER;
    }
}
