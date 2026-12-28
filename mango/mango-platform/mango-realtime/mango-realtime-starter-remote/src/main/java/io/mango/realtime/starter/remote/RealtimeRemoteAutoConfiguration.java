package io.mango.realtime.starter.remote;

import io.mango.realtime.api.RealtimeApi;
import io.mango.realtime.api.RealtimeInboundApi;
import io.mango.realtime.api.RealtimeInboundReceiverApi;
import io.mango.realtime.api.dto.RealtimeInboundReceiverRegistration;
import io.mango.realtime.support.inbound.IRealtimeInboundService;
import io.mango.realtime.support.inbound.RealtimeInboundService;
import io.mango.realtime.support.inbound.RealtimeInboundUnknownTypePolicy;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

/**
 * Auto-configuration for remote realtime publishing.
 */
@AutoConfiguration(afterName = "io.mango.realtime.starter.MangoRealtimeAutoConfiguration")
@ConditionalOnProperty(prefix = "mango.infra.realtime.server", name = "enabled", havingValue = "false", matchIfMissing = true)
@ConditionalOnMissingBean(RealtimeApi.class)
@EnableFeignClients(basePackageClasses = RealtimeFeignClient.class)
@EnableConfigurationProperties(RealtimeRemoteProperties.class)
public class RealtimeRemoteAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public RealtimeApi realtimeApi(RealtimeFeignClient realtimeFeignClient) {
        return realtimeFeignClient::publish;
    }

    @Bean
    @ConditionalOnMissingBean
    public RealtimeInboundReceiverApi realtimeInboundReceiverApi(
            RealtimeInboundReceiverFeignClient realtimeInboundReceiverFeignClient) {
        return new RealtimeInboundReceiverApi() {
            @Override
            public void register(RealtimeInboundReceiverRegistration registration) {
                realtimeInboundReceiverFeignClient.register(registration);
            }

            @Override
            public void unregister(RealtimeInboundReceiverRegistration registration) {
                realtimeInboundReceiverFeignClient.unregister(registration);
            }
        };
    }

    @Bean
    @ConditionalOnMissingBean
    public IRealtimeInboundService realtimeInboundService(ListableBeanFactory beanFactory,
                                                          RealtimeRemoteProperties properties) {
        return new RealtimeInboundService(
                beanFactory,
                properties.getInbound().isFailFast(),
                unknownTypePolicy(properties.getInbound().getUnknownTypePolicy()));
    }

    @Bean
    @ConditionalOnMissingBean
    public RealtimeInboundApi realtimeInboundApi(
            IRealtimeInboundService realtimeInboundService) {
        return realtimeInboundService::dispatch;
    }

    @Bean
    @ConditionalOnExpression("'${mango.infra.realtime.inbound.enabled:false}' == 'true' "
            + "&& '${mango.infra.realtime.inbound.remote.endpoint-enabled:true}' == 'true'")
    public RealtimeInboundRemoteController realtimeInboundRemoteController(
            IRealtimeInboundService realtimeInboundService) {
        return new RealtimeInboundRemoteController(realtimeInboundService);
    }

    @Bean
    @ConditionalOnProperty(prefix = "mango.infra.realtime.inbound", name = "enabled", havingValue = "true")
    public RealtimeInboundReceiverAutoRegistrar realtimeInboundReceiverAutoRegistrar(
            RealtimeInboundReceiverFeignClient realtimeInboundReceiverApi,
            IRealtimeInboundService realtimeInboundService,
            RealtimeRemoteProperties properties,
            Environment environment) {
        return new RealtimeInboundReceiverAutoRegistrar(
                realtimeInboundReceiverApi, realtimeInboundService, properties, environment);
    }

    private RealtimeInboundUnknownTypePolicy unknownTypePolicy(String value) {
        return RealtimeInboundUnknownTypePolicy.valueOf(value.trim().toUpperCase());
    }
}
