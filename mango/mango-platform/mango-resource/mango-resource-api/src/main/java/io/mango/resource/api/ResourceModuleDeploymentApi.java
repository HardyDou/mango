package io.mango.resource.api;

import io.mango.common.result.R;
import io.mango.infra.web.api.Inner;
import io.mango.resource.api.query.ModuleDeploymentQuery;
import jakarta.validation.Valid;
import io.mango.resource.api.vo.ModuleDeploymentVO;
import org.springframework.validation.annotation.Validated;

import java.util.List;

/**
 * 模块部署位置查询 API 契约。
 */
@Validated
public interface ResourceModuleDeploymentApi {

    /**
     * 查询模块当前所在的服务。
     *
     * @param query 模块部署位置查询条件。
     * @return 中心有记录的模块到服务的映射。
     */
    @Inner
    R<List<ModuleDeploymentVO>> findDeployments(@Valid ModuleDeploymentQuery query);
}
