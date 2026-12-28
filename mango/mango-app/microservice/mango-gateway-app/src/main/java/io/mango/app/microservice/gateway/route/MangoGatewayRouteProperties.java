package io.mango.app.microservice.gateway.route;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * 业务可配置的网关路由。
 *
 * <p>平台默认路由由模块解析结果生成（见 {@link MangoModuleRoutes}），业务只需要声明自己新增的前缀：
 * <pre>
 * mango:
 *   gateway:
 *     routes:
 *       - id: baohan-claim
 *         uri: lb://baohan-claim
 *         paths: [/claim/**]
 * </pre>
 * 与默认路由同 id 的配置覆盖默认值，{@code enabled: false} 关闭默认路由。</p>
 *
 * @author hardy
 */
@ConfigurationProperties(prefix = "mango.gateway")
public class MangoGatewayRouteProperties {

    /**
     * 是否包含平台默认路由，默认包含。
     */
    private boolean includeDefaults = true;

    /**
     * 免登录路径，形如 {@code /captcha/**}。平台默认只放行验证码与信息采集的公开接口，
     * 其余路径一律要求登录；访问模式属于安全策略，必须显式声明。
     */
    private List<String> publicPaths = new ArrayList<>(List.of("/captcha/**", "/information/open/**"));

    /**
     * 业务追加或覆盖的路由。
     */
    private List<Route> routes = new ArrayList<>();

    public List<String> getPublicPaths() {
        return publicPaths;
    }

    public void setPublicPaths(List<String> publicPaths) {
        this.publicPaths = publicPaths == null ? new ArrayList<>() : new ArrayList<>(publicPaths);
    }

    public boolean isIncludeDefaults() {
        return includeDefaults;
    }

    public void setIncludeDefaults(boolean includeDefaults) {
        this.includeDefaults = includeDefaults;
    }

    public List<Route> getRoutes() {
        return routes;
    }

    public void setRoutes(List<Route> routes) {
        this.routes = routes;
    }

    /**
     * 单条路由声明。
     */
    public static class Route {

        /**
         * 路由标识，与默认路由同 id 时覆盖默认值。
         */
        private String id;

        /**
         * 目标地址，支持 http(s) 与环境变量占位符。
         */
        private String uri;

        /**
         * 匹配前缀，如 {@code /claim/**}。
         */
        private List<String> paths = new ArrayList<>();

        /**
         * 访问模式，{@code PUBLIC} 表示无需登录即可访问；为空时由资源声明决定。
         */
        private String accessMode;

        /**
         * 是否启用；{@code false} 用于关闭同 id 的默认路由。
         */
        private boolean enabled = true;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getUri() {
            return uri;
        }

        public void setUri(String uri) {
            this.uri = uri;
        }

        public List<String> getPaths() {
            return paths;
        }

        public void setPaths(List<String> paths) {
            this.paths = paths;
        }

        public String getAccessMode() {
            return accessMode;
        }

        public void setAccessMode(String accessMode) {
            this.accessMode = accessMode;
        }

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }
}
