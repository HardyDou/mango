package io.mango.infra.module.starter.topology;

import io.mango.infra.module.starter.ModuleMetadataLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 把本进程打包的模块清单写进服务注册的 metadata，供其它进程反查「模块住在哪个服务」。
 * <p>
 * 只在运行时生效，不需要各应用手写配置：进程里有哪些模块由 classpath 上的
 * {@code META-INF/mango/module.properties} 决定。显式配置来源优先（属性源追加在最后）。
 */
public class ModuleSelfDeclarationEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    private static final Logger LOG = LoggerFactory.getLogger(ModuleSelfDeclarationEnvironmentPostProcessor.class);

    /**
     * 注册中心实例 metadata 的键名，值为逗号分隔的模块名。
     */
    public static final String METADATA_KEY = "spring.cloud.nacos.discovery.metadata.mango-modules";

    /**
     * 注册中心实例 metadata 的键名，值为 {@code 模块名=contextPath} 逗号分隔，供网关按模块生成路由。
     */
    public static final String PATHS_METADATA_KEY = "spring.cloud.nacos.discovery.metadata.mango-module-paths";

    /**
     * 注册中心实例 metadata 的键名，值为本服务部署的 contextPath（例如网关把平台挂在 {@code /plt} 下时是 {@code /plt}）。
     * 取 {@code server.servlet.context-path}，是部署属性而不是模块属性。
     */
    public static final String CONTEXT_PATH_METADATA_KEY = "spring.cloud.nacos.discovery.metadata.mango-context-path";

    /**
     * 注册中心实例 metadata 的键名，值为 {@code 模块名=契约版本} 逗号分隔，供消费者启动期比对。
     */
    public static final String CONTRACTS_METADATA_KEY = "spring.cloud.nacos.discovery.metadata.mango-module-contracts";

    static final String PROPERTY_SOURCE_NAME = "mangoModuleSelfDeclaration";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        List<ModuleMetadataLoader.ModuleMetadata> modules = new ModuleMetadataLoader().load();
        if (modules.isEmpty()) {
            return;
        }
        Map<String, String> declared = new LinkedHashMap<>();
        for (ModuleMetadataLoader.ModuleMetadata module : modules) {
            declared.putIfAbsent(module.moduleName(), module.modulePath());
        }
        if (declared.isEmpty()) {
            return;
        }
        String moduleNames = joinModuleNames(declared.keySet());
        String modulePaths = joinModulePaths(declared);
        Map<String, String> contracts = new LinkedHashMap<>();
        for (ModuleMetadataLoader.ModuleMetadata module : modules) {
            contracts.putIfAbsent(module.moduleName(), Integer.toString(module.contractVersion()));
        }
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put(METADATA_KEY, moduleNames);
        if (!contracts.isEmpty()) {
            properties.put(CONTRACTS_METADATA_KEY, joinModuleContracts(contracts));
        }
        if (!modulePaths.isEmpty()) {
            properties.put(PATHS_METADATA_KEY, modulePaths);
        }
        String contextPath = normalizeContextPath(environment.getProperty("server.servlet.context-path", ""));
        if (!contextPath.isEmpty()) {
            properties.put(CONTEXT_PATH_METADATA_KEY, contextPath);
        }
        environment.getPropertySources().addLast(new MapPropertySource(PROPERTY_SOURCE_NAME, properties));
        LOG.info("Mango module self declaration: mango-modules={}, mango-module-paths={}", moduleNames, modulePaths);
    }

    /**
     * 注册 metadata 里的模块契约格式：{@code 模块名=契约版本}，逗号分隔。
     */
    static String joinModuleContracts(Map<String, String> contracts) {
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<String, String> entry : contracts.entrySet()) {
            if (entry.getKey() == null || entry.getKey().isBlank()) {
                continue;
            }
            if (!builder.isEmpty()) {
                builder.append(',');
            }
            builder.append(entry.getKey().trim()).append('=').append(entry.getValue());
        }
        return builder.toString();
    }

    /**
     * 注册 metadata 里的模块清单格式：逗号分隔、去重、保持 classpath 顺序。
     */
    static String joinModuleNames(Iterable<String> moduleNames) {
        Map<String, String> unique = new LinkedHashMap<>();
        for (String name : moduleNames) {
            if (name != null && !name.isBlank()) {
                unique.putIfAbsent(name.trim(), name);
            }
        }
        return String.join(",", unique.keySet());
    }

    /**
     * 注册 metadata 里的模块路径格式：{@code 模块名=contextPath}，逗号分隔；没有 contextPath 的模块不登记。
     */
    static String joinModulePaths(Map<String, String> declared) {
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<String, String> entry : declared.entrySet()) {
            String path = entry.getValue();
            if (path == null || path.isBlank()) {
                continue;
            }
            if (!builder.isEmpty()) {
                builder.append(',');
            }
            builder.append(entry.getKey().trim()).append('=').append(path.trim());
        }
        return builder.toString();
    }

    /**
     * 服务部署的 contextPath：去掉尾部斜杠，根路径归一成空串。
     */
    static String normalizeContextPath(String contextPath) {
        if (contextPath == null || contextPath.isBlank() || "/".equals(contextPath.trim())) {
            return "";
        }
        String trimmed = contextPath.trim();
        if (!trimmed.startsWith("/")) {
            trimmed = "/" + trimmed;
        }
        while (trimmed.length() > 1 && trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
