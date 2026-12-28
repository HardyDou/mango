package io.mango.infra.web.filter;

import io.mango.infra.context.api.MangoContextHeaders;
import io.mango.infra.web.api.IInternalPathProvider;
import io.mango.infra.web.starter.MangoWebProperties;
import io.mango.infra.web.support.InternalCallAttributes;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationStartedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.Ordered;
import org.springframework.http.server.PathContainer;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.util.StringUtils;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

/**
 * 内部调用过滤器，拦截对内部 API 的直接访问。
 *
 * <p>流量架构：
 * <ul>
 *   <li>外部请求 → 必须经过 Gateway</li>
 *   <li>微服务间调用 → Feign 携带 {@code X-Internal-Call: <token>}</li>
 *   <li>直接访问微服务 → 本过滤器拦截并拒绝</li>
 * </ul>
 *
 * <p>安全机制：静态令牌比对（{@code mango.web.inner.token}，支持逗号分隔的多把以便轮换）。
 * 不校验签名、时间戳与 nonce —— 前提是内网可信、内部端口不对外暴露。
 *
 * @author Mango
 */
@Slf4j
public class InternalCallFilter implements Filter, Ordered {

    private static final String INTERNAL_CALL_HEADER = MangoContextHeaders.INTERNAL_CALL;
    private static final String TOKEN_SEPARATOR = ",";
    private static final PathPatternParser PATH_PATTERN_PARSER = new PathPatternParser();

    private final IInternalPathProvider internalPathProvider;
    private final MangoWebProperties properties;

    /**
     * 从内部路径提供器加载的内部路径集合。
     */
    private volatile List<PathPattern> internalPathPatterns = List.of();

    /**
     * 标记内部路径是否已成功加载。
     */
    private volatile boolean pathsLoaded = false;

    public InternalCallFilter(IInternalPathProvider internalPathProvider, MangoWebProperties properties) {
        this.internalPathProvider = internalPathProvider;
        this.properties = properties;
    }

    /**
     * 应用就绪后加载内部路径，启动加载失败时进入安全拒绝模式。
     */
    @EventListener(ApplicationStartedEvent.class)
    public void onApplicationStarted() {
        try {
            loadInternalPaths();
            this.pathsLoaded = true;
            log.info("Internal paths loaded successfully: count={}", internalPathPatterns.size());
        } catch (RuntimeException e) {
            this.pathsLoaded = false;
            log.error("Failed to load internal paths at startup, rejecting all requests", e);
        }
    }

    /**
     * 定时刷新内部路径；刷新失败时保留上一次可用结果。
     */
    @Scheduled(
            fixedRateString = "${mango.web.inner.path-refresh-interval-seconds:300}000",
            initialDelayString = "${mango.web.inner.path-refresh-interval-seconds:300}000")
    public void refreshInternalPaths() {
        try {
            loadInternalPaths();
            this.pathsLoaded = true;
            log.info("Internal paths refreshed: count={}", internalPathPatterns.size());
        } catch (RuntimeException e) {
            log.warn("Failed to refresh internal paths, keeping last known paths", e);
        }
    }

    /**
     * 从提供器加载内部路径。
     */
    private void loadInternalPaths() {
        List<String> paths = internalPathProvider.getInternalPaths();
        if (paths == null) {
            throw new IllegalStateException("Internal path provider returned null");
        }
        this.internalPathPatterns = paths.stream()
                .map(PATH_PATTERN_PARSER::parse)
                .toList();
    }

    @Override
    public void doFilter(ServletRequest servletRequest, ServletResponse servletResponse, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) servletRequest;
        HttpServletResponse response = (HttpServletResponse) servletResponse;

        if (!properties.getInner().isEnabled()) {
            chain.doFilter(request, response);
            return;
        }

        // 安全拒绝：无法识别内部路径时拒绝所有请求，避免内部接口被误放行。
        if (!pathsLoaded) {
            sendForbidden(response, "Internal paths not loaded");
            return;
        }

        String path = request.getRequestURI();
        boolean internalPath = isInternalPath(path);
        String provided = request.getHeader(INTERNAL_CALL_HEADER);

        // 非内部路径且未声明内部调用：按外部请求继续走用户鉴权。
        if (!internalPath && !StringUtils.hasText(provided)) {
            chain.doFilter(request, response);
            return;
        }

        String configured = properties.getInner().getToken();
        if (!StringUtils.hasText(configured)) {
            log.error("Internal call token is not configured (mango.web.inner.token), rejecting internal request");
            sendForbidden(response, "Internal call token is not configured");
            return;
        }

        if (!matchesToken(provided, configured)) {
            sendForbidden(response, "Invalid internal call token");
            return;
        }

        // 令牌是内部调用的唯一凭据：校验通过后打标记，内部调用不再套用外部用户登录/权限校验。
        request.setAttribute(InternalCallAttributes.VERIFIED, Boolean.TRUE);
        chain.doFilter(request, response);
    }

    /**
     * 比对请求头与配置的令牌，支持逗号分隔的多把（轮换期新旧并存），常量时间比较。
     */
    private boolean matchesToken(String provided, String configured) {
        if (!StringUtils.hasText(provided)) {
            return false;
        }
        byte[] providedBytes = provided.trim().getBytes(StandardCharsets.UTF_8);
        boolean matched = false;
        for (String candidate : configured.split(TOKEN_SEPARATOR)) {
            String trimmed = candidate.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            // 不提前返回，避免通过响应时间判断命中的是第几把。
            matched |= MessageDigest.isEqual(providedBytes, trimmed.getBytes(StandardCharsets.UTF_8));
        }
        return matched;
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 20;
    }

    /**
     * 判断路径是否为内部路径。
     */
    private boolean isInternalPath(String path) {
        PathContainer pathContainer = PathContainer.parsePath(path);
        for (PathPattern pattern : internalPathPatterns) {
            if (pattern.matches(pathContainer)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 返回 403 Forbidden 响应。
     */
    private void sendForbidden(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("application/json");
        response.getWriter().write("{\"code\":403,\"message\":\"" + message + "\"}");
    }
}
