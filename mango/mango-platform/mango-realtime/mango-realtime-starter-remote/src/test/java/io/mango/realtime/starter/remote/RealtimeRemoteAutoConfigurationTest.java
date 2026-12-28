package io.mango.realtime.starter.remote;

import static org.assertj.core.api.Assertions.assertThat;

import io.mango.realtime.api.RealtimeApi;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

class RealtimeRemoteAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(RealtimeRemoteAutoConfiguration.class));

    @Test
    void backsOffWhenServerRealtimeApiIsAlreadyRegistered() {
        runner.withUserConfiguration(ExistingRealtimeApiConfiguration.class)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(RealtimeApi.class);
                    assertThat(context.getBean(RealtimeApi.class))
                            .isSameAs(ExistingRealtimeApiConfiguration.API);
                });
    }

    @Test
    void backsOffWhenThisHostIsRealtimeServerEvenWithoutRealtimeApiBean() {
        runner.withPropertyValues("mango.infra.realtime.server.enabled=true")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(RealtimeApi.class);
                });
    }

    @Configuration(proxyBeanMethods = false)
    static class ExistingRealtimeApiConfiguration {

        static final RealtimeApi API = message -> {
        };

        @Bean
        RealtimeApi existingRealtimeApi() {
            return API;
        }
    }
}
