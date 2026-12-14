package io.mango.infra.module.starter.topology;

import io.mango.infra.module.api.ModuleCodes;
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

    /**
     * Nacos 对实例 metadata 的总长度有限制（服务端校验 1024 字符），超出后注册直接 400。
     * 这里按保守预算裁剪：先丢模块路径（可由资源中心或部署配置提供），再丢契约版本；模块清单本身必须保留。
     */
    static final int METADATA_BUDGET = 900;

    private static final String INFRA_MODULE_PREFIX = "mango-infra-";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        List<ModuleMetadataLoader.ModuleMetadata> modules = new ModuleMetadataLoader().load();
        if (modules.isEmpty()) {
            return;
        }
        String contextPath = normalizeContextPath(environment.getProperty("server.servlet.context-path", ""));
        Map<String, Object> properties = declaredMetadata(modules, contextPath);
        if (properties.isEmpty()) {
            return;
        }
        environment.getPropertySources().addLast(new MapPropertySource(PROPERTY_SOURCE_NAME, properties));
        LOG.info("Mango module self declaration: {}", properties);
    }

    /**
     * 生成本进程要写进注册中心 metadata 的键值。
     *
     * <p>Nacos 对实例 metadata 总长度有上限（服务端 1024 字符），超出后注册直接被拒。模块清单是寻址的
     * 必需品，必须保留；模块路径与契约版本按预算裁剪：先丢路径（资源中心或部署配置仍能提供），
     * 再丢契约版本（退化为按 classpath 声明校验）。</p>
     */
    /**
     * 业务模块优先：平台基础设施模块（{@code mango-infra-*}）本身没有对外 HTTP 前缀，
     * metadata 预算不足时先裁剪它们，避免真正对外的路径被整段丢弃。
     */
    private static Map<String, String> prioritizeBusinessModules(Map<String, String> paths) {
        Map<String, String> ordered = new LinkedHashMap<>();
        paths.forEach((module, path) -> {
            if (!module.startsWith(INFRA_MODULE_PREFIX)) {
                ordered.put(module, path);
            }
        });
        paths.forEach((module, path) -> {
            if (module.startsWith(INFRA_MODULE_PREFIX)) {
                ordered.put(module, path);
            }
        });
        return ordered;
    }

    static Map<String, Object> declaredMetadata(List<ModuleMetadataLoader.ModuleMetadata> modules, String contextPath) {
        Map<String, String> allModules = new LinkedHashMap<>();
        Map<String, String> pathExceptions = new LinkedHashMap<>();
        Map<String, String> contracts = new LinkedHashMap<>();
        for (ModuleMetadataLoader.ModuleMetadata module : modules) {
            if (allModules.putIfAbsent(module.moduleName(), module.modulePath()) != null) {
                continue;
            }
            // metadata 只有 1024 字节：路径与模块短码一致的模块不上报，网关按短码推导
            String defaultPath = "/" + ModuleCodes.normalize(module.moduleName());
            if (!defaultPath.equals(module.modulePath())) {
                pathExceptions.put(module.moduleName(), module.modulePath());
            }
            contracts.putIfAbsent(module.moduleName(), Integer.toString(module.contractVersion()));
        }
        if (allModules.isEmpty()) {
            return Map.of();
        }
        Map<String, String> declared = pathExceptions;
        String moduleNames = joinModuleNames(allModules.keySet());
        String modulePaths = joinModulePaths(pathExceptions);
        String contractText = joinModuleContracts(contracts);
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put(METADATA_KEY, moduleNames);
        int used = moduleNames.length();
        if (!contractText.isEmpty() && used + contractText.length() <= METADATA_BUDGET) {
            properties.put(CONTRACTS_METADATA_KEY, contractText);
            used += contractText.length();
        } else if (!contractText.isEmpty()) {
            LOG.warn("Mango module self declaration omits contract versions: metadata budget {} exceeded "
                    + "(modules={}, contracts={})", METADATA_BUDGET, moduleNames.length(), contractText.length());
        }
        if (!modulePaths.isEmpty()) {
            int pathsUsed = used;
            Map<String, String> fittedPaths = new LinkedHashMap<>();
            for (Map.Entry<String, String> entry : prioritizeBusinessModules(declared).entrySet()) {
                int candidateLength = fittedPaths.isEmpty()
                        ? entry.getKey().length() + entry.getValue().length() + 1
                        : entry.getKey().length() + entry.getValue().length() + 2;
                if (pathsUsed + candidateLength > METADATA_BUDGET) {
                    continue;
                }
                fittedPaths.put(entry.getKey(), entry.getValue());
                pathsUsed += candidateLength;
            }
            if (fittedPaths.isEmpty()) {
                LOG.warn("Mango module self declaration omits module paths: metadata budget {} exceeded "
                        + "(modules={}, paths={}); declare them in mango.microservice.module-paths or let the "
                        + "resource center provide them", METADATA_BUDGET, moduleNames.length(), modulePaths.length());
            } else {
                properties.put(PATHS_METADATA_KEY, joinModulePaths(fittedPaths));
                if (fittedPaths.size() < declared.size()) {
                    LOG.warn("Mango module self declaration ships partial module paths: kept {}/{} (business first), "
                            + "dropped infra-only prefixes; declare the rest in mango.microservice.module-paths",
                            fittedPaths.size(), declared.size());
                }
            }
        }
        if (!contextPath.isEmpty()) {
            properties.put(CONTEXT_PATH_METADATA_KEY, contextPath);
        }
        return properties;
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
