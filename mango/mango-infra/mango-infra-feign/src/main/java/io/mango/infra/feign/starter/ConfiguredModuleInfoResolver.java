package io.mango.infra.feign.starter;

import io.mango.infra.module.api.ModuleInfo;
import io.mango.infra.module.api.ModuleInfoResolver;
import io.mango.infra.module.api.ModuleInventory;
import io.mango.infra.module.api.ModulePathProvider;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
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
public class ConfiguredModuleInfoResolver implements ModuleInfoResolver, ModulePathProvider, ModuleInventory {

    /**
     * 模块名 → 承载该模块的服务名。
     */
    private Map<String, String> modules = new LinkedHashMap<>();

    /**
     * 模块名 → 模块自身的 path 前缀（例如 {@code mango-file: /file}），网关据此生成路由；
     * 客户端路径已经包含它，所以不参与 Feign 拼接。
     */
    private Map<String, String> modulePaths = new LinkedHashMap<>();

    /**
     * 模块名 → 部署上下文（`server.servlet.context-path`），默认空表示部署在根路径。
     */
    private Map<String, String> contextPaths = new LinkedHashMap<>();

    @Override
    public Optional<ModuleInfo> resolve(String moduleName) {
        if (moduleName == null || moduleName.isBlank()) {
            return Optional.empty();
        }
        String serviceName = modules.get(moduleName.trim());
        if (serviceName == null || serviceName.isBlank()) {
            return Optional.empty();
        }
        String contextPath = contextPaths.getOrDefault(moduleName.trim(), "");
        return Optional.of(new ModuleInfo(moduleName.trim(), serviceName.trim(), contextPath, "/",
                "configured"));
    }

    public Map<String, String> getModules() {
        return modules;
    }

    public void setModules(Map<String, String> modules) {
        this.modules = modules == null ? new LinkedHashMap<>() : modules;
    }

    @Override
    public Set<String> moduleNames() {
        return modules.keySet();
    }

    @Override
    public Map<String, String> modulePaths() {
        return modulePaths;
    }

    @Override
    public Map<String, String> contextPaths() {
        return contextPaths;
    }

    public Map<String, String> getContextPaths() {
        return contextPaths;
    }

    public void setContextPaths(Map<String, String> contextPaths) {
        this.contextPaths = contextPaths == null ? new LinkedHashMap<>() : contextPaths;
    }

    public Map<String, String> getModulePaths() {
        return modulePaths;
    }

    public void setModulePaths(Map<String, String> modulePaths) {
        this.modulePaths = modulePaths == null ? new LinkedHashMap<>() : modulePaths;
    }
}
