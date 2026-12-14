package io.mango.resource.sync.starter;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.mango.infra.bootstrap.api.BootstrapRuntimeAuthorityProvider;
import io.mango.infra.persistence.api.module.PersistenceModuleEnablement;
import io.mango.resource.sync.starter.controller.ResourceTargetController;
import io.mango.resource.support.ResourceHandler;
import io.mango.resource.support.ResourceProvider;
import io.mango.resource.api.ResourceDeclarationApi;
import io.mango.resource.support.config.ResourceRegistryProperties;
import io.mango.resource.support.declaration.FileResourceProvider;
import io.mango.resource.support.declaration.ResourceDeclarationCollector;
import io.mango.resource.support.declaration.ResourceDeclarationCanonicalizer;
import io.mango.resource.support.declaration.ResourceDeclarationLoader;
import io.mango.resource.support.execution.DefaultResourceTargetExecutor;
import io.mango.resource.support.execution.ResourceTargetExecutor;
import io.mango.resource.support.sync.StartupReadinessStatus;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.availability.ApplicationAvailability;
import org.springframework.boot.availability.ApplicationAvailabilityBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.util.StringUtils;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ResourceLoader;

/**
 * 资源声明扫描同步自动配置。
 */
@AutoConfiguration
@AutoConfigureAfter(name = "io.mango.resource.starter.ResourceRegistryAutoConfiguration")
@EnableConfigurationProperties(ResourceRegistryProperties.class)
@Import(ResourceTargetController.class)
public class ResourceSyncAutoConfiguration {

    private static final String MICROSERVICE_MODULES_PREFIX = "mango.microservice.modules";

    @Bean
    @ConditionalOnMissingBean
    public ResourceTargetExecutor resourceTargetExecutor(ObjectMapper objectMapper,
                                                         ObjectProvider<ResourceHandler> handlers) {
        return new DefaultResourceTargetExecutor(objectMapper, () -> handlers.orderedStream().toList());
    }

    @Bean
    @ConditionalOnMissingBean
    public ResourceDeclarationCanonicalizer resourceDeclarationCanonicalizer(ObjectMapper objectMapper) {
        return new ResourceDeclarationCanonicalizer(objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public ResourceDeclarationLoader resourceDeclarationLoader(
            ObjectMapper objectMapper,
            ResourceRegistryProperties properties,
            ObjectProvider<PersistenceModuleEnablement> moduleEnablement) {
        return new ResourceDeclarationLoader(objectMapper, properties, moduleEnablement.getIfAvailable());
    }

    @Bean
    @ConditionalOnMissingBean
    public FileResourceProvider fileResourceProvider(ResourceDeclarationLoader loader) {
        return new FileResourceProvider(loader);
    }

    @Bean
    @ConditionalOnMissingBean
    public ResourceDeclarationCollector resourceDeclarationCollector(ObjectProvider<ResourceProvider> providers) {
        return new ResourceDeclarationCollector(providers);
    }

    @Bean
    @ConditionalOnMissingBean
    public ResourceManifestSerializer resourceManifestSerializer() {
        return new ResourceManifestSerializer();
    }

    @Bean
    @ConditionalOnMissingBean
    public ResourceManifestArtifactLoader resourceManifestArtifactLoader(ObjectMapper objectMapper,
                                                                         ResourceLoader resourceLoader) {
        return new ResourceManifestArtifactLoader(objectMapper, resourceLoader);
    }

    @Bean
    // 参与方应用自己不做声明上报（平台在运行期调度回本服务执行），只在自己的库里迁移。
    @ConditionalOnProperty(prefix = "mango.resource.sync", name = "bootstrap-enabled",
            havingValue = "true", matchIfMissing = true)
    @ConditionalOnBean(ResourceDeclarationApi.class)
    @ConditionalOnMissingBean
    public ResourceBootstrapStepContributor resourceBootstrapStepContributor(
            ResourceRegistryProperties properties,
            ResourceDeclarationCollector collector,
            ResourceDeclarationApi resourceDeclarationApi,
            ResourceManifestSerializer manifestSerializer,
            ResourceDeclarationCanonicalizer canonicalizer,
            ResourceManifestArtifactLoader artifactLoader,
            ObjectProvider<PersistenceModuleEnablement> moduleEnablement,
            @Value("${spring.application.name:}") String applicationName,
            @Value("${mango.resource.sync.modules:}") List<String> servedModules,
            @Value("${mango.resource.sync.allow-missing-dependencies:false}") boolean allowMissingDependencies,
            Environment environment) {
        return new ResourceBootstrapStepContributor(
                properties, collector, resourceDeclarationApi, manifestSerializer,
                canonicalizer, artifactLoader, moduleEnablement.getIfAvailable(), applicationName,
                resolveServedModules(environment, applicationName, servedModules),
                resolveModulesServedElsewhere(environment, applicationName), allowMissingDependencies);
    }

    /**
     * 拓扑里归属其它服务的模块编码：本应用若把它们从 {@code mango.resource.sync.modules} 排除，
     * 它们的存储配置初始化和依赖排序由那个服务负责，不算漏配。
     */
    static Set<String> resolveModulesServedElsewhere(Environment environment, String applicationName) {
        Map<String, String> topologyModules = Binder.get(environment)
                .bind(MICROSERVICE_MODULES_PREFIX, Bindable.mapOf(String.class, String.class))
                .orElse(Map.of());
        return topologyModules.entrySet().stream()
                .filter(entry -> !applicationName.equals(entry.getValue()))
                .flatMap(entry -> Stream.of(entry.getKey(), stripModulePrefix(entry.getKey())))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /**
     * 本应用对外提供哪些模块的资源：显式配置优先，否则按 {@code mango.microservice.modules}
     * 中映射到本应用服务名的模块推导，避免业务应用把随包引入的平台模块全部认领。
     */
    static List<String> resolveServedModules(Environment environment, String applicationName,
                                                     List<String> configured) {
        if (configured != null && !configured.isEmpty()) {
            return configured;
        }
        if (!StringUtils.hasText(applicationName)) {
            return List.of();
        }
        Map<String, String> topologyModules = Binder.get(environment)
                .bind(MICROSERVICE_MODULES_PREFIX, Bindable.mapOf(String.class, String.class))
                .orElse(Map.of());
        // 拓扑里的键是模块名（mango-file），资源清单里的模块码是短名（file），两种写法都要能匹配
        return topologyModules.entrySet().stream()
                .filter(entry -> applicationName.equals(entry.getValue()))
                .flatMap(entry -> Stream.of(entry.getKey(), stripModulePrefix(entry.getKey())))
                .distinct()
                .sorted()
                .toList();
    }

    private static String stripModulePrefix(String moduleName) {
        return moduleName.startsWith("mango-") ? moduleName.substring("mango-".length()) : moduleName;
    }

    /**
     * 没有 Bootstrap 写权限的应用（例如无库的独立服务）用内部调用令牌向平台登记自己的声明。
     */
    @Bean(destroyMethod = "close")
    @ConditionalOnBean(ResourceDeclarationApi.class)
    // 只在显式声明「本应用是参与方」时创建：参与方没有平台的写授权（收执），
    // 因此即使容器里存在 BootstrapRuntimeAuthorityProvider（例如它只是被关闭了租约），也不参与上报。
    @ConditionalOnProperty(prefix = "mango.resource.sync", name = "participant-enabled", havingValue = "true")
    public ResourceParticipantRegistrar resourceParticipantRegistrar(
            ResourceRegistryProperties properties,
            ResourceDeclarationCollector collector,
            ResourceDeclarationApi resourceDeclarationApi,
            ResourceManifestSerializer manifestSerializer,
            @Value("${spring.application.name:}") String applicationName,
            @Value("${mango.resource.sync.modules:}") List<String> servedModules) {
        return new ResourceParticipantRegistrar(properties, collector, resourceDeclarationApi,
                manifestSerializer, applicationName, servedModules);
    }

    @Bean
    @ConditionalOnBean({ResourceDeclarationApi.class, BootstrapRuntimeAuthorityProvider.class})
    @ConditionalOnMissingBean
    public ResourceEventualReconciliationWorker resourceEventualReconciliationWorker(
            ResourceRegistryProperties properties,
            ResourceDeclarationCollector collector,
            ResourceDeclarationApi resourceDeclarationApi,
            ResourceManifestSerializer manifestSerializer,
            ResourceDeclarationCanonicalizer canonicalizer,
            BootstrapRuntimeAuthorityProvider authorityProvider,
            @Value("${spring.application.name:}") String applicationName,
            @Value("${mango.resource.sync.modules:}") List<String> servedModules) {
        return new ResourceEventualReconciliationWorker(properties, collector, resourceDeclarationApi,
                manifestSerializer, canonicalizer, authorityProvider, applicationName);
    }

    @Bean
    @ConditionalOnMissingBean
    public ResourceStartupReadinessCoordinator resourceStartupReadinessCoordinator(
            ObjectProvider<StartupReadinessStatus> statuses,
            ApplicationContext applicationContext,
            ObjectProvider<ApplicationAvailability> applicationAvailability) {
        return new ResourceStartupReadinessCoordinator(statuses, applicationContext,
                applicationAvailability.getIfAvailable(ApplicationAvailabilityBean::new));
    }

    /** Actuator integration remains optional for applications that do not expose management endpoints. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(HealthIndicator.class)
    static class ResourceStartupHealthConfiguration {

        @Bean("resourceStartupHealthIndicator")
        @ConditionalOnMissingBean(name = "resourceStartupHealthIndicator")
        HealthIndicator resourceStartupHealthIndicator(ObjectProvider<StartupReadinessStatus> statuses) {
            return new ResourceStartupHealthIndicator(statuses);
        }
    }
}
