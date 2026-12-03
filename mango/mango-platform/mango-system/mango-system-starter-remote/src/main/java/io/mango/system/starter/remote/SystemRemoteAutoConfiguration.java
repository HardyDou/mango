package io.mango.system.starter.remote;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.cloud.openfeign.EnableFeignClients;

/**
 * 系统模块远程自动配置。
 */
@AutoConfiguration
@EnableFeignClients(basePackages = "io.mango.system.starter.remote")
public class SystemRemoteAutoConfiguration {
}
