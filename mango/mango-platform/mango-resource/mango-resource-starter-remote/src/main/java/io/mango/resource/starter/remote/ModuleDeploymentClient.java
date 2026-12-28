package io.mango.resource.starter.remote;

import io.mango.resource.api.vo.ModuleDeploymentVO;

import java.util.Collection;
import java.util.List;

/**
 * 从资源注册中心读取模块部署位置。
 */
public interface ModuleDeploymentClient {

    /**
     * 查询模块当前所在的服务。
     *
     * @param moduleCodes 模块编码
     * @return 中心有记录的模块
     */
    List<ModuleDeploymentVO> findDeployments(Collection<String> moduleCodes);
}
