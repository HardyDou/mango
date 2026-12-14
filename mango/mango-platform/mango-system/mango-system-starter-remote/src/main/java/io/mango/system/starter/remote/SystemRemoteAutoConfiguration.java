package io.mango.system.starter.remote;

import io.mango.system.api.AdminBrandingApi;
import io.mango.system.api.DictApi;
import io.mango.system.api.SysConfigApi;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Bean;

/**
 * 系统模块远程自动配置。
 */
@AutoConfiguration
@EnableFeignClients(basePackages = "io.mango.system.starter.remote")
public class SystemRemoteAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public DictApi dictApi(SysDictFeignClient sysDictFeignClient) {
        return new RemoteDictApi(sysDictFeignClient);
    }

    @Bean
    @ConditionalOnMissingBean
    public SysConfigApi sysConfigApi(SysConfigFeignClient sysConfigFeignClient) {
        return sysConfigFeignClient;
    }

    @Bean
    @ConditionalOnMissingBean
    public AdminBrandingApi adminBrandingApi(AdminBrandingFeignClient adminBrandingFeignClient) {
        return adminBrandingFeignClient;
    }
}
