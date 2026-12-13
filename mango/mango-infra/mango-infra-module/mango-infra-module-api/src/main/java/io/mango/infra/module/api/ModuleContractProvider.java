package io.mango.infra.module.api;

import java.util.Map;

/**
 * 提供运行期可用的模块对外契约版本。
 * <p>
 * 版本由提供方在自己的 {@code META-INF/mango/module.properties} 里以 {@code contract-version} 声明，
 * 随实例注册到注册中心；消费者用 {@code META-INF/mango/module-contracts.properties} 声明自己编译时
 * 针对的版本，启动期比对，避免跨仓升级时静默错配。
 */
@FunctionalInterface
public interface ModuleContractProvider {

    /**
     * 模块名到提供方契约版本的映射。
     *
     * @return 模块契约版本，未知时为空映射
     */
    Map<String, String> contractVersions();
}
