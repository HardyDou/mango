package io.mango.infra.feign.starter;

import io.mango.infra.module.api.ModuleInfo;
import io.mango.infra.module.api.ModuleInfoResolver;
import io.mango.infra.module.api.ModuleContractProvider;
import io.mango.infra.module.api.ModuleInventory;
import io.mango.infra.module.api.ModulePathProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.core.Ordered;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * 从服务注册中心的实例 metadata 反查「模块住在哪个服务」。
 * <p>
 * 服务启动时把自己的模块清单写进注册 metadata（见 {@code ModuleSelfDeclarationEnvironmentPostProcessor}），
 * 这里读回并按模块名建索引：同一服务承载多个模块、迁移期两个服务同时声明同一模块都能表达。
 * 实例下线后 metadata 一起消失，不会留下僵尸地址。
 */
public class DiscoveryModuleInfoResolver
        implements ModuleInfoResolver, ModulePathProvider, ModuleContractProvider, ModuleInventory, Ordered {

    /**
     * 注册中心自报是首选来源，排在资源中心与部署配置之前。
     */
    public static final int ORDER = Ordered.HIGHEST_PRECEDENCE + 100;

    /**
     * 注册中心实例 metadata 的键名，值为逗号分隔的模块名。
     */
    public static final String CONTRACTS_METADATA_KEY = "mango-module-contracts";

    public static final String MODULES_METADATA_KEY = "mango-modules";

    /**
     * 实例 metadata 里模块的 contextPath：{@code 模块名=contextPath}，逗号分隔。
     */
    public static final String MODULE_PATHS_METADATA_KEY = "mango-module-paths";

    /**
     * 实例 metadata 里服务部署的 contextPath（例如 {@code /plt}），模块调用时拼在路径前。
     */
    public static final String CONTEXT_PATH_METADATA_KEY = "mango-context-path";

    private static final Logger LOG = LoggerFactory.getLogger(DiscoveryModuleInfoResolver.class);

    private final ObjectProvider<DiscoveryClient> discoveryClients;

    private final long cacheMillis;

    private volatile Map<String, ModuleInfo> cachedIndex = Map.of();

    /**
     * 模块声明的 contextPath 快照，供网关按模块生成路由；不参与 Feign 路径拼接，避免重复前缀。
     */
    private volatile Map<String, String> cachedModulePaths = Map.of();

    private volatile Map<String, String> cachedContractVersions = Map.of();

    private volatile long cacheExpiresAt;

    public DiscoveryModuleInfoResolver(ObjectProvider<DiscoveryClient> discoveryClients, long cacheSeconds) {
        this.discoveryClients = discoveryClients;
        this.cacheMillis = TimeUnit.SECONDS.toMillis(Math.max(cacheSeconds, 0));
    }

    @Override
    public Optional<ModuleInfo> resolve(String moduleName) {
        if (moduleName == null || moduleName.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(index().get(moduleName.trim()));
    }

    @Override
    public int getOrder() {
        return ORDER;
    }

    /**
     * 清空缓存，配置刷新或实例变化后可主动调用。
     */
    public void invalidate() {
        this.cacheExpiresAt = 0;
    }

    private Map<String, ModuleInfo> index() {
        long now = System.currentTimeMillis();
        if (now < cacheExpiresAt) {
            return cachedIndex;
        }
        Map<String, String> paths = new LinkedHashMap<>();
        Map<String, String> contracts = new LinkedHashMap<>();
        Map<String, ModuleInfo> built = build(paths, contracts);
        cachedIndex = built;
        cachedModulePaths = paths;
        cachedContractVersions = contracts;
        cacheExpiresAt = now + cacheMillis;
        return built;
    }

    /**
     * 模块名到模块 path 的映射（来自实例 metadata），网关用它把模块路径变成路由。
     */
    @Override
    public Map<String, String> modulePaths() {
        index();
        return cachedModulePaths;
    }

    /**
     * 本次发现到的模块清单，网关据此为未上报例外的模块推导默认路径。
     */
    @Override
    public Set<String> moduleNames() {
        return index().keySet();
    }

    /**
     * 模块名到提供方契约版本的映射（来自实例 metadata）。
     */
    @Override
    public Map<String, String> contractVersions() {
        index();
        return cachedContractVersions;
    }

    private Map<String, ModuleInfo> build(Map<String, String> collectedPaths, Map<String, String> collectedContracts) {
        Map<String, ModuleInfo> index = new LinkedHashMap<>();
        List<DiscoveryClient> clients = discoveryClients.orderedStream().toList();
        if (clients.isEmpty()) {
            return index;
        }
        for (DiscoveryClient client : clients) {
            for (String serviceId : safeServices(client)) {
                for (ServiceInstance instance : safeInstances(client, serviceId)) {
                    String declared = instance.getMetadata().get(MODULES_METADATA_KEY);
                    if (declared == null || declared.isBlank()) {
                        continue;
                    }
                    String serviceName = instance.getServiceId() == null || instance.getServiceId().isBlank()
                            ? serviceId : instance.getServiceId();
                    Map<String, String> paths = parsePaths(instance.getMetadata().get(MODULE_PATHS_METADATA_KEY));
                    String contextPath = instance.getMetadata().getOrDefault(CONTEXT_PATH_METADATA_KEY, "");
                    paths.forEach(collectedPaths::putIfAbsent);
                    parseContracts(instance.getMetadata().get(CONTRACTS_METADATA_KEY))
                            .forEach(collectedContracts::putIfAbsent);
                    for (String moduleName : declared.split(",")) {
                        String trimmed = moduleName.trim();
                        if (trimmed.isEmpty()) {
                            continue;
                        }
                        ModuleInfo candidate = new ModuleInfo(trimmed, serviceName, contextPath, "/", "discovery");
                        ModuleInfo existing = index.putIfAbsent(trimmed, candidate);
                        if (existing != null && !existing.serviceName().equals(serviceName)) {
                            if (serviceName.compareTo(existing.serviceName()) < 0) {
                                index.put(trimmed, candidate);
                            }
                            String winner = serviceName.compareTo(existing.serviceName()) < 0
                                    ? serviceName : existing.serviceName();
                            LOG.warn("Mango module {} is declared by both {} and {}; deterministically using {}",
                                    trimmed, existing.serviceName(), serviceName, winner);
                        }
                    }
                }
            }
        }
        LOG.debug("Mango module discovery index built: modules={}", index.keySet());
        return index;
    }

    private static Map<String, String> parseContracts(String declared) {
        Map<String, String> contracts = new LinkedHashMap<>();
        if (declared == null || declared.isBlank()) {
            return contracts;
        }
        for (String entry : declared.split(",")) {
            int separator = entry.indexOf('=');
            if (separator <= 0 || separator == entry.length() - 1) {
                continue;
            }
            contracts.putIfAbsent(entry.substring(0, separator).trim(), entry.substring(separator + 1).trim());
        }
        return contracts;
    }

    private static Map<String, String> parsePaths(String declared) {
        if (declared == null || declared.isBlank()) {
            return Map.of();
        }
        Map<String, String> paths = new LinkedHashMap<>();
        for (String entry : declared.split(",(?=[^,=/\\s]+=)")) {
            int split = entry.indexOf('=');
            if (split <= 0) {
                continue;
            }
            String module = entry.substring(0, split).trim();
            String path = entry.substring(split + 1).trim();
            if (!module.isEmpty() && !path.isEmpty()) {
                paths.put(module, path);
            }
        }
        return paths;
    }

    private List<String> safeServices(DiscoveryClient client) {
        try {
            List<String> services = client.getServices();
            return services == null ? List.of() : services;
        } catch (RuntimeException e) {
            LOG.debug("Mango module discovery skipped: client={}, reason={}",
                    client.getClass().getSimpleName(), e.toString());
            return List.of();
        }
    }

    private List<ServiceInstance> safeInstances(DiscoveryClient client, String serviceId) {
        try {
            List<ServiceInstance> instances = client.getInstances(serviceId);
            return instances == null ? List.of() : instances;
        } catch (RuntimeException e) {
            LOG.debug("Mango module discovery skipped: client={}, service={}, reason={}",
                    client.getClass().getSimpleName(), serviceId, e.toString());
            return List.of();
        }
    }
}
