package io.mango.app.microservice.gateway;

import org.springframework.boot.autoconfigure.http.HttpMessageConverters;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/**
 * 网关为 WebFlux 应用，Feign 解码器仍需要 servlet 侧的 {@link HttpMessageConverters}，此处补齐。
 *
 * @author hardy
 */
@Configuration(proxyBeanMethods = false)
public class GatewayFeignSupportConfiguration {

    @Bean
    public HttpMessageConverters gatewayHttpMessageConverters() {
        return new HttpMessageConverters();
    }

    /** WebFlux 不自动装配 RestClient.Builder，而资源同步的远端调用需要它。 */
    @Bean
    public RestClient.Builder gatewayRestClientBuilder() {
        return RestClient.builder();
    }
}
