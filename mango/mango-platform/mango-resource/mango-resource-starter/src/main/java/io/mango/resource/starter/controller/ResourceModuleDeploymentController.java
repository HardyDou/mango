package io.mango.resource.starter.controller;

import io.mango.common.result.R;
import io.mango.resource.api.ResourceModuleDeploymentApi;
import io.mango.resource.api.query.ModuleDeploymentQuery;
import io.mango.resource.api.vo.ModuleDeploymentVO;
import io.mango.resource.core.service.IModuleDeploymentQueryService;
import io.swagger.v3.oas.annotations.Operation;
import org.springdoc.core.annotations.ParameterObject;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 模块部署位置查询入口。
 */
@RestController
@RequestMapping("/resource")
@RequiredArgsConstructor
@Validated
@Tag(name = "模块部署位置", description = "内部服务按模块编码解析承载它的服务")
public class ResourceModuleDeploymentController implements ResourceModuleDeploymentApi {

    private final IModuleDeploymentQueryService moduleDeploymentQueryService;

    @Override
    @Operation(summary = "查询模块所在服务", description = "按模块编码批量返回承载该模块的服务编码，中心没有记录的模块不返回")
    @GetMapping("/module-deployments")
    public R<List<ModuleDeploymentVO>> findDeployments(@ParameterObject ModuleDeploymentQuery query) {
        return R.ok(moduleDeploymentQueryService.findDeployments(query.getModuleCodes()));
    }
}
