package io.mango.app.microservice.gateway.route;

import java.util.List;

/**
 * 平台默认路由。
 *
 * <p>与业务声明合并后生效，见 {@link MangoGatewayRoutes#resolve}。这里的地址保留环境变量占位符，
 * 由 {@link org.springframework.core.env.Environment} 在启动时解析。</p>
 *
 * @author hardy
 */
public final class MangoGatewayRouteDefaults {

    private static final String PLATFORM_URI = "${MANGO_PLATFORM_APP_URI:http://localhost:8081}";

    private static final String INFORMATION_URI = "${MANGO_INFORMATION_APP_URI:http://localhost:8084}";

    private static final String BUSINESS_URI = "${MANGO_BUSINESS_APP_URI:http://localhost:8082}";

    private MangoGatewayRouteDefaults() {
    }

    /**
     * 平台默认路由列表。
     *
     * @return 默认路由，顺序即匹配顺序
     */
    public static List<MangoGatewayRoutes.ResolvedRoute> routes() {
        return List.of(
                new MangoGatewayRoutes.ResolvedRoute("mango-captcha-public", PLATFORM_URI,
                        List.of("/captcha/**"), "PUBLIC"),
                new MangoGatewayRoutes.ResolvedRoute("mango-information-public", INFORMATION_URI,
                        List.of("/information/open/**"), "PUBLIC"),
                new MangoGatewayRoutes.ResolvedRoute("mango-information-app", INFORMATION_URI,
                        List.of("/information/**"), null),
                new MangoGatewayRoutes.ResolvedRoute("mango-platform-app", PLATFORM_URI, List.of(
                        "/auth/**", "/identity/**", "/authorization/**", "/org/**", "/system/**", "/ai/**",
                        "/domain/**", "/payment/**", "/cms/**", "/workflow/**", "/file/**", "/file-preview/**",
                        "/numgen/**", "/integration/**", "/resource/**", "/link/**", "/home/**", "/template/**",
                        "/notice/**", "/calendar/**", "/job/**", "/post/**", "/grid-layout/**", "/openapi/**",
                        "/realtime/**"), null),
                new MangoGatewayRoutes.ResolvedRoute("mango-business-app", BUSINESS_URI,
                        List.of("/biz/**", "/business/**"), null));
    }
}
