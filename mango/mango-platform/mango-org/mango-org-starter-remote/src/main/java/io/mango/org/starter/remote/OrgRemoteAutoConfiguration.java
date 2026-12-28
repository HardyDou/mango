package io.mango.org.starter.remote;

import io.mango.org.api.SysOrgApi;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Org remote auto configuration
 *
 * @author Mango
 */
@Configuration
@EnableFeignClients(basePackages = "io.mango.org.starter.remote")
public class OrgRemoteAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public SysOrgApi sysOrgApi(SysOrgFeignClient sysOrgFeignClient) {
        return sysOrgFeignClient;
    }
}
