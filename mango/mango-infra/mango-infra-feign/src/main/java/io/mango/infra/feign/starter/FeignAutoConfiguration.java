package io.mango.infra.feign.starter;

import feign.Client;
import feign.Logger;
import feign.Retryer;
import feign.codec.ErrorDecoder;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.mango.infra.module.api.ModuleInfoResolver;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.cloud.client.loadbalancer.LoadBalancerClient;
import java.util.List;

import org.springframework.core.env.Environment;

/**
 * Feign auto configuration
 * <p>
 * Provides OpenFeign infrastructure: timeout, retry, logging, and request interception.
 *
 * @author Mango
 */
@AutoConfiguration
@EnableConfigurationProperties(FeignProperties.class)
@ConditionalOnClass(feign.Feign.class)
@ConditionalOnProperty(prefix = "mango.feign", name = "enabled", havingValue = "true", matchIfMissing = true)
public class FeignAutoConfiguration {

    /**
     * Configure Feign retryer based on properties
     */
    @Bean
    @ConditionalOnMissingBean(Client.class)
    @ConditionalOnProperty(prefix = "mango.feign", name = "discovery-instance-enabled", havingValue = "true",
            matchIfMissing = true)
    public Client discoveryInstanceFeignClient(ObjectProvider<DiscoveryClient> discoveryClients,
                                               ObjectProvider<LoadBalancerClient> loadBalancerClients) {
        DiscoveryClient discoveryClient = discoveryClients.getIfAvailable();
        return discoveryClient == null ? new Client.Default(null, null)
                : new DiscoveryInstanceFeignClient(discoveryClient, loadBalancerClients.getIfAvailable());
    }

    @Bean
    @ConditionalOnMissingBean
    public Retryer feignRetryer(FeignProperties properties) {
        return new Retryer.Default(properties.getConnectTimeout(),
                properties.getReadTimeout(),
                properties.getRetry());
    }

    @Bean
    @ConditionalOnMissingBean
    public ErrorDecoder feignErrorDecoder(ObjectProvider<ObjectMapper> objectMapperProvider) {
        return new MangoFeignErrorDecoder(objectMapperProvider.getIfAvailable(ObjectMapper::new));
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    public MangoFeignExceptionHandler mangoFeignExceptionHandler() {
        return new MangoFeignExceptionHandler();
    }

    /**
     * Configure Feign logger level
     */
    @Bean
    @ConditionalOnMissingBean
    public Logger.Level feignLoggerLevel(FeignProperties properties) {
        return properties.getLoggerLevel();
    }

    /**
     * Configure Feign request interceptor for context propagation
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "mango.feign", name = "interceptor-enabled", havingValue = "true", matchIfMissing = true)
    public FeignRequestInterceptor feignRequestInterceptor() {
        return new FeignRequestInterceptor();
    }

    /**
     * 配置驱动的模块寻址：注册中心不可用、资源中心不可达时，仍能把模块名解析到服务名。
     * 远程解析器（{@code RemoteModuleInfoResolver}）存在时优先使用它。
     */
    @Bean
    public ConfiguredModuleInfoResolver configuredModuleInfoResolver(Environment environment) {
        return Binder.get(environment)
                .bind("mango.microservice", Bindable.of(ConfiguredModuleInfoResolver.class))
                .orElseGet(ConfiguredModuleInfoResolver::new);
    }

    /**
     * 从注册中心 metadata 反查模块归属；没有注册中心时自然返回空，由配置兜底。
     */
    @Bean
    @ConditionalOnProperty(prefix = "mango.feign", name = "module-discovery-enabled", havingValue = "true",
            matchIfMissing = true)
    public DiscoveryModuleInfoResolver discoveryModuleInfoResolver(
            ObjectProvider<DiscoveryClient> discoveryClients,
            @Value("${mango.feign.module-discovery-cache-seconds:30}") long cacheSeconds) {
        return new DiscoveryModuleInfoResolver(discoveryClients, cacheSeconds);
    }

    /**
     * 合并动态解析（注册中心/资源中心）与部署配置，动态来源优先。标注 primary 供拦截器取用。
     */
    @Bean
    public CompositeModuleInfoResolver compositeModuleInfoResolver(ObjectProvider<ModuleInfoResolver> resolvers,
                                                                   ConfiguredModuleInfoResolver configured,
                                                                   @Value("${mango.microservice.strict:false}")
                                                                   boolean strict) {
        List<ModuleInfoResolver> delegates = resolvers.orderedStream()
                .filter(resolver -> !(resolver instanceof CompositeModuleInfoResolver))
                .filter(resolver -> !(resolver instanceof ConfiguredModuleInfoResolver))
                .toList();
        return new CompositeModuleInfoResolver(delegates, configured, strict);
    }

    /**
     * Configure Feign module target interceptor.
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "mango.feign", name = "module-target-enabled", havingValue = "true", matchIfMissing = true)
    public ModuleTargetFeignInterceptor moduleTargetFeignInterceptor(
            ObjectProvider<CompositeModuleInfoResolver> compositeProvider,
            ObjectProvider<ModuleInfoResolver> resolverProvider) {
        return new ModuleTargetFeignInterceptor(compositeProvider, resolverProvider);
    }

    /**
     * Configure Feign module target resolver.
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "mango.feign", name = "module-target-enabled", havingValue = "true", matchIfMissing = true)
    public ModuleTargetResolver moduleTargetResolver(ObjectProvider<CompositeModuleInfoResolver> compositeProvider,
                                                       ObjectProvider<ModuleInfoResolver> resolverProvider) {
        return new ModuleTargetResolver(compositeProvider.getIfAvailable() != null
                ? () -> compositeProvider.getIfAvailable()
                : resolverProvider::getIfAvailable);
    }

    /**
     * Configure Feign request interceptor for internal call HMAC signature
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "mango.feign", name = "internal-call-enabled", havingValue = "true", matchIfMissing = true)
    public InternalCallFeignInterceptor internalCallFeignInterceptor() {
        return new InternalCallFeignInterceptor();
    }

}
