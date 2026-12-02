package io.mango.authorization.resource.access;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/** API 资源鉴权所需的入口路径配置。 */
@ConfigurationProperties(prefix = "mango.access")
public class ApiResourceAccessProperties {

    /** 外部网关或前端代理暴露的 API 前缀。 */
    private List<String> externalApiPrefixes = new ArrayList<>(List.of("/api"));

    /**
     * 未命中任何已登记 API 资源时是否拒绝访问。
     *
     * <p>默认 {@code false} 保持既有语义（仅要求登录），避免升级瞬间把未登记接口全部拒绝；
     * 置为 {@code true} 后未登记接口一律按 INTERNAL 拒绝，用于收紧敞口。</p>
     */
    private boolean denyUnmatched;

    public List<String> getExternalApiPrefixes() {
        return externalApiPrefixes;
    }

    public void setExternalApiPrefixes(List<String> externalApiPrefixes) {
        this.externalApiPrefixes = externalApiPrefixes;
    }

    public boolean isDenyUnmatched() {
        return denyUnmatched;
    }

    public void setDenyUnmatched(boolean denyUnmatched) {
        this.denyUnmatched = denyUnmatched;
    }
}
