package io.mango.authorization.starter.controller;

import io.mango.authorization.api.ApiResourceApi;
import io.mango.authorization.api.annotation.ApiAccess;
import io.mango.authorization.api.command.ApiResourceRegisterRequest;
import io.mango.authorization.api.enums.ApiResourceAccessMode;
import io.mango.authorization.api.query.ApiResourceAccessDecisionQuery;
import io.mango.authorization.api.vo.ApiResourceAccessDecisionVO;
import io.mango.authorization.api.vo.ApiResourceRegisterResultVO;
import io.mango.authorization.core.service.IApiResourceService;
import io.mango.common.result.R;
import io.mango.infra.context.api.MangoContextHolder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * API 资源远程端点。
 *
 * @author hardy
 */
@RestController
@RequestMapping("/authorization")
@RequiredArgsConstructor
@Validated
@Tag(name = "接口资源", description = "接口资源注册与访问决策接口")
public class ApiResourceController implements ApiResourceApi {

    private final IApiResourceService apiResourceService;

    @PostMapping("/api-resources/register")
    @Operation(summary = "注册 API 资源", description = "注册服务启动时扫描到的 API 资源定义")
    @Override
    public R<ApiResourceRegisterResultVO> registerApiResources(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(description = "API 资源注册命令列表")
            @RequestBody ApiResourceRegisterRequest request) {
        return R.ok(apiResourceService.registerApiResources(request.getResources()));
    }

    @GetMapping("/api-resources/access-decision")
    @ApiAccess(mode = ApiResourceAccessMode.PUBLIC)
    @Operation(summary = "解析 API 访问决策", description = "根据 HTTP 方法和请求路径解析访问模式与权限码")
    @Override
    public R<ApiResourceAccessDecisionVO> resolveAccessDecision(@ParameterObject ApiResourceAccessDecisionQuery query) {
        ApiResourceAccessDecisionVO decision =
                apiResourceService.resolveAccessDecision(query.getHttpMethod(), query.getPath());
        // 匿名调用（网关代未登录用户查策略）只告诉「是否命中、要什么访问模式」，不下发权限码。
        if (MangoContextHolder.get() == null && decision != null) {
            return R.ok(new ApiResourceAccessDecisionVO(decision.matched(), decision.accessMode(), null));
        }
        return R.ok(decision);
    }

    @PostMapping("/api-resources/cache/refresh")
    @Operation(summary = "刷新 API 资源缓存", description = "清理运行时 API 资源访问决策缓存")
    @Override
    public R<Void> refreshApiResourceCache() {
        apiResourceService.refreshRuntimeCache();
        return R.ok();
    }
}
