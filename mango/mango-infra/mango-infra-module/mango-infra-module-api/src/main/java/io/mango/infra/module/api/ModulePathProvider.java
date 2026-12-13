package io.mango.infra.module.api;

import java.util.Map;

/**
 * 提供「模块名 → 模块自身 path 前缀」的映射。
 * <p>
 * 模块 path 是模块身份的一部分（例如 {@code mango-file} 的 {@code /file}），随 jar 固定；
 * 运行时部署的 base（如 {@code /plt}）不在这里，见 {@link ModuleInfo#contextPath()}。
 */
@FunctionalInterface
public interface ModulePathProvider {

    /**
     * 模块名到 path 前缀的映射，没有信息的模块可以省略。
     *
     * @return 模块 path 映射
     */
    Map<String, String> modulePaths();

    /**
     * 模块名到部署上下文（{@code server.servlet.context-path}）的映射，默认部署在根路径时为空。
     * <p>
     * 部署 base 是运行期属性，注册中心收执里没有，因此由声明方（实例 metadata 或部署配置）给出。
     *
     * @return 模块 contextPath 映射
     */
    default Map<String, String> contextPaths() {
        return Map.of();
    }
}
