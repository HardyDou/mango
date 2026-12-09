package io.mango.resource.starter.remote;

import io.mango.infra.feign.starter.ModuleTargetResolver;
import io.mango.infra.module.api.ModuleInfoRegistry;
import io.mango.infra.module.api.ModuleInfoResolver;
import io.mango.resource.support.ResourceTargetDispatcher;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cloud.client.loadbalancer.LoadBalancerClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

/**
 * 资源注册中心远程自动配置。
 */
@Configuration
public class ResourceRemoteAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public ModuleDeploymentClient moduleDeploymentClient(
            ModuleTargetResolver moduleTargetResolver,
            ObjectProvider<LoadBalancerClient> loadBalancerClientProvider,
            @Value("${mango.module.remote-resolution.service-name:mango-resource}") String serviceName,
            @Value("${mango.web.inner.token:}") String sharedSecret) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(2));
        requestFactory.setReadTimeout(Duration.ofSeconds(3));
        return new ModuleDeploymentHttpClient(RestClient.builder().requestFactory(requestFactory).build(),
                moduleTargetResolver, loadBalancerClientProvider.getIfAvailable(), serviceName, sharedSecret);
    }

    @Bean
    @Primary
    @ConditionalOnBean(ModuleInfoRegistry.class)
    @ConditionalOnProperty(prefix = "mango.module.remote-resolution", name = "enabled",
            havingValue = "true", matchIfMissing = true)
    public ModuleInfoResolver remoteModuleInfoResolver(
            ModuleInfoRegistry localRegistry,
            ModuleDeploymentClient moduleDeploymentClient,
            @Value("${mango.module.remote-resolution.ttl:60s}") Duration ttl) {
        return new RemoteModuleInfoResolver(localRegistry::resolve, moduleDeploymentClient, ttl);
    }

    @Bean
    @ConditionalOnMissingBean
    public ResourceTargetDispatcher resourceTargetDispatcher(ModuleTargetResolver moduleTargetResolver,
                                                             ResourceTargetClient targetClient,
                                                             com.fasterxml.jackson.databind.ObjectMapper objectMapper) {
        return new RemoteResourceTargetDispatcher(moduleTargetResolver, targetClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public ResourceTargetClient resourceTargetHttpClient(
            RestClient.Builder restClientBuilder,
            ObjectProvider<LoadBalancerClient> loadBalancerClientProvider,
            @Value("${mango.web.inner.token:}") String sharedSecret) {
        return new ResourceTargetHttpClient(restClientBuilder.build(),
                loadBalancerClientProvider.getIfAvailable(), sharedSecret);
    }
}
