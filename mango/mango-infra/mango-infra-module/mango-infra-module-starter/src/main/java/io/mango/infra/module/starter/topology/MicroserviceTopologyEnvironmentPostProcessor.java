package io.mango.infra.module.starter.topology;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import lombok.Getter;
import lombok.Setter;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * 把一段简化的 {@code mango.microservice} 拓扑配置展开成框架需要的低层键，避免每个进程手写
 * {@code spring.cloud.discovery.client.simple.instances.*}、{@code mango.module.module-service.modules.*}、
 * {@code mango.gateway.routes[i].*} 与内部调用令牌。
 *
 * <pre>
 * mango:
 *   microservice:
 *     token: dev-internal-token                 # 可选：内部调用令牌
 *     services:                                 # 服务名 -&gt; 基地址
 *       mango-platform-app: http://127.0.0.1:18081
 *       baohan-risk-backend: http://127.0.0.1:5555
 *     modules:                                  # 模块 -&gt; 提供它的服务
 *       mango-authorization: mango-platform-app
 *       baohan-riskcontrol: baohan-risk-backend
 *     routes:                                   # 网关：路径前缀 -&gt; 服务
 *       - paths: ["/baohan/riskcontrol/**"]
 *         service: baohan-risk-backend
 * </pre>
 *
 * 同一进程里若已显式配置了展开后的键，则以显式配置为准，此处不覆盖。
 */
public class MicroserviceTopologyEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    public static final String PREFIX = "mango.microservice";

    public static final String PROPERTY_SOURCE_NAME = "mangoMicroserviceTopology";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        Topology topology = Binder.get(environment)
                .bind(PREFIX, Bindable.of(Topology.class))
                .orElse(null);
        if (topology == null) {
            return;
        }
        Map<String, Object> expanded = new LinkedHashMap<>();
        if (hasText(topology.getToken())) {
            expanded.put("mango.web.inner.token", topology.getToken().trim());
        }
        topology.getServices().forEach((service, address) -> {
            if (hasText(service) && hasText(address)) {
                expanded.put("spring.cloud.discovery.client.simple.instances." + service.trim() + "[0].uri",
                        address.trim());
            }
        });
        topology.getModules().forEach((module, service) -> {
            if (hasText(module) && hasText(service)) {
                expanded.put("mango.module.module-service.modules." + module.trim() + ".service-name", service.trim());
            }
        });
        int index = 0;
        for (Route route : topology.getRoutes()) {
            if (route == null || !hasText(route.getService()) || route.getPaths().isEmpty()) {
                continue;
            }
            String service = route.getService().trim();
            String address = topology.getServices().get(service);
            expanded.put("mango.gateway.routes[" + index + "].id", "topology-" + index);
            expanded.put("mango.gateway.routes[" + index + "].uri",
                    hasText(address) ? address.trim() : "http://" + service);
            int pathIndex = 0;
            for (String path : route.getPaths()) {
                if (hasText(path)) {
                    expanded.put("mango.gateway.routes[" + index + "].paths[" + pathIndex + "]", path.trim());
                    pathIndex++;
                }
            }
            if (pathIndex == 0) {
                index--;
            }
            index++;
        }
        expanded.keySet().removeIf(environment::containsProperty);
        if (!expanded.isEmpty()) {
            environment.getPropertySources().addLast(new MapPropertySource(PROPERTY_SOURCE_NAME, expanded));
        }
    }

    @Override
    public int getOrder() {
        // 必须在所有配置数据源（application.yml、命令行、环境变量）加载之后执行。
        return Ordered.LOWEST_PRECEDENCE;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    @Getter
    @Setter
    public static class Topology {

        private String token;

        private Map<String, String> services = new LinkedHashMap<>();

        private Map<String, String> modules = new LinkedHashMap<>();

        private List<Route> routes = new ArrayList<>();
    }

    @Getter
    @Setter
    public static class Route {

        private List<String> paths = new ArrayList<>();

        private String service;
    }
}
