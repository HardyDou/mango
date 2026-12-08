package io.mango.infra.web.support;

import io.mango.infra.web.api.IInternalPathProvider;
import io.mango.infra.web.starter.MangoWebProperties;

import java.util.List;

/**
 * 暴露 {@code mango.web.inner.additional-paths} 配置的内部路径。
 *
 * <p>用于没有 {@code @InternalAccess} 注解可用（如低层模块）但必须接受内部签名的端点。</p>
 */
public class ConfiguredInternalPathProvider implements IInternalPathProvider {

    private final MangoWebProperties properties;

    public ConfiguredInternalPathProvider(MangoWebProperties properties) {
        this.properties = properties;
    }

    @Override
    public List<String> getInternalPaths() {
        List<String> paths = properties.getInner().getAdditionalPaths();
        return paths == null ? List.of() : paths;
    }
}
