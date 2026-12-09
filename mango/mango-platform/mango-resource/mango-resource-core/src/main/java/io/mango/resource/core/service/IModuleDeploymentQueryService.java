package io.mango.resource.core.service;

import io.mango.resource.api.vo.ModuleDeploymentVO;

import java.util.Collection;
import java.util.List;

/**
 * 模块部署位置查询。
 */
public interface IModuleDeploymentQueryService {

    /**
     * 查询模块当前所在的服务。中心没有记录的模块不会出现在结果里。
     *
     * @param moduleCodes 模块编码
     * @return 模块到服务的映射
     */
    List<ModuleDeploymentVO> findDeployments(Collection<String> moduleCodes);
}
