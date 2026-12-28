package io.mango.infra.module.api;

import java.util.Set;

import io.mango.common.contract.LocalCapabilityContract;

/**
 * 已知模块清单。
 *
 * <p>实例 metadata 有 1024 字节上限，模块路径只上报「与默认路径不同」的例外；
 * 网关需要知道全部模块才能为默认路径生成路由，因此解析器额外暴露模块名清单。</p>
 *
 * @author hardy
 */
@LocalCapabilityContract
public interface ModuleInventory {

    /**
     * 已知模块名。
     *
     * @return 模块名集合，未知时返回空集合
     */
    Set<String> moduleNames();
}
