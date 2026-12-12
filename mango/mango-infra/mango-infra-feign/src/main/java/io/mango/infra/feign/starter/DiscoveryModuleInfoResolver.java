package io.mango.infra.feign.starter;

import io.mango.infra.module.api.ModuleInfo;
import io.mango.infra.module.api.ModuleInfoResolver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.core.Ordered;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * 从服务注册中心的实例 metadata 反查「模块住在哪个服务」。
 * <p>
 * 服务启动时把自己的模块清单写进注册 metadata（见 {@code ModuleSelfDeclarationEnvironmentPostProcessor}），
 * 这里读回并按模块名建索引：同一服务承载多个模块、迁移期两个服务同时声明同一模块都能表达。
 * 实例下线后 metadata 一起消失，不会留下僵尸地址。
 */
public class DiscoveryModuleInfoResolver implements ModuleInfoResolver, Ordered {

    /**
     * 注册中心自报是首选来源，排在资源中心与部署配置之前。
     */
    public static final int ORDER = Ordered.HIGHEST_PRECEDENCE + 100;

    /**
     * 注册中心实例 metadata 的键名，值为逗号分隔的模块名。
     */
    public static final String MODULES_METADATA_KEY = "mango-modules";

    private static final Logger LOG = LoggerFactory.getLogger(DiscoveryModuleInfoResolver.class);

    private final ObjectProvider<DiscoveryClient> discoveryClients;

    private final long cacheMillis;

    private volatile Map<String, ModuleInfo> cachedIndex = Map.of();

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
        Map<String, ModuleInfo> built = build();
        cachedIndex = built;
        cacheExpiresAt = now + cacheMillis;
        return built;
    }

    private Map<String, ModuleInfo> build() {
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
                    for (String moduleName : declared.split(",")) {
                        String trimmed = moduleName.trim();
                        if (trimmed.isEmpty()) {
                            continue;
                        }
                        ModuleInfo existing = index.putIfAbsent(trimmed,
                                new ModuleInfo(trimmed, serviceName, "", "/", "discovery"));
                        if (existing != null && !existing.serviceName().equals(serviceName)) {
                            LOG.warn("Mango module {} is served by both {} and {}; keep {}",
                                    trimmed, existing.serviceName(), serviceName, existing.serviceName());
                        }
                    }
                }
            }
        }
        LOG.debug("Mango module discovery index built: modules={}", index.keySet());
        return index;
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
