package io.mango.infra.feign.starter;

import io.mango.infra.module.api.ModuleInfo;
import io.mango.infra.module.api.ModuleInfoResolver;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * 按配置解析模块的部署服务，供没有注册中心、也访问不到资源中心的进程使用。
 * <p>
 * 配置形态与微服务拓扑一致：
 * <pre>
 * mango:
 *   microservice:
 *     modules:
 *       mango-authorization: mango-platform-app
 *     module-paths:
 *       guarantee: /guarantee
 * </pre>
 * 模块搬家时只改部署配置，Feign 客户端里的模块名不用动。
 */
@ConfigurationProperties(prefix = "mango.microservice")
public class ConfiguredModuleInfoResolver implements ModuleInfoResolver {

    /**
     * 模块名 → 承载该模块的服务名。
     */
    private Map<String, String> modules = new LinkedHashMap<>();

    /**
     * 模块名 → 该模块在服务中的上下文路径前缀（客户端路径已包含模块路径时留空）。
     */
    private Map<String, String> modulePaths = new LinkedHashMap<>();

    @Override
    public Optional<ModuleInfo> resolve(String moduleName) {
        if (moduleName == null || moduleName.isBlank()) {
            return Optional.empty();
        }
        String serviceName = modules.get(moduleName.trim());
        if (serviceName == null || serviceName.isBlank()) {
            return Optional.empty();
        }
        String contextPath = modulePaths.getOrDefault(moduleName.trim(), "");
        return Optional.of(new ModuleInfo(moduleName.trim(), serviceName.trim(), contextPath, "/",
                "configured"));
    }

    public Map<String, String> getModules() {
        return modules;
    }

    public void setModules(Map<String, String> modules) {
        this.modules = modules == null ? new LinkedHashMap<>() : modules;
    }

    public Map<String, String> getModulePaths() {
        return modulePaths;
    }

    public void setModulePaths(Map<String, String> modulePaths) {
        this.modulePaths = modulePaths == null ? new LinkedHashMap<>() : modulePaths;
    }
}
