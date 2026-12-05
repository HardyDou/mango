package io.mango.authorization.starter.security;

import io.mango.authorization.api.ApiResourceApi;
import io.mango.authorization.api.command.ApiResourceRegisterCommand;
import io.mango.authorization.api.command.ApiResourceRegisterRequest;
import io.mango.authorization.api.enums.ApiResourceAccessMode;
import io.mango.authorization.api.enums.ApiResourceSource;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 登记权限标识管理端点自身。
 *
 * <p>这四个端点此前不在注册表里，未命中即按 {@code LOGIN} 放行，等于任意登录用户都能改任意接口的
 * 访问模式。启动时把它们登记为 {@code PERMISSION}，让运行时闸门生效；控制器内的显式校验见
 * {@link ApiResourceAdminGuard}，两者互为兜底。
 *
 * @author Mango
 */
@Component
@RequiredArgsConstructor
public class ApiResourceAdminResourceRegistrar implements ApplicationRunner, Ordered {

    private static final String LIST_PERMISSION = "system:api-resource:list";

    private static final String MANUAL_PERMISSION = "system:api-resource:manual";

    private static final String MODULE_NAME = "mango-authorization";
    private static final String HANDLER_CLASS =
            "io.mango.authorization.starter.controller.ApiResourceAdminController";
    private static final String ROOT_PATH = "/authorization/api-resources";
    private static final int REGISTRATION_ORDER_OFFSET = 90;

    private final ObjectProvider<ApiResourceApi> apiResourceApiProvider;

    @Override
    public void run(ApplicationArguments args) {
        ApiResourceApi apiResourceApi = apiResourceApiProvider.getIfAvailable();
        if (apiResourceApi == null) {
            return;
        }
        apiResourceApi.registerApiResources(new ApiResourceRegisterRequest(List.of(
                permission("GET", ROOT_PATH + "/page", "pageApiResources",
                        LIST_PERMISSION, "分页查询权限标识"),
                permission("GET", ROOT_PATH + "/filter-options", "listApiResourceFilterOptions",
                        LIST_PERMISSION, "查询权限标识筛选维度"),
                permission("POST", ROOT_PATH + "/manual", "saveManualApiResource",
                        MANUAL_PERMISSION, "人工接管接口资源"),
                permission("PUT", ROOT_PATH + "/manual/release", "releaseManualApiResource",
                        MANUAL_PERMISSION, "释放接口资源人工接管")
        )));
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE - REGISTRATION_ORDER_OFFSET;
    }

    private static ApiResourceRegisterCommand permission(String httpMethod, String pathPattern,
                                                         String handlerMethod, String permissionCode,
                                                         String description) {
        ApiResourceRegisterCommand command = new ApiResourceRegisterCommand();
        command.setSource(ApiResourceSource.FIXED_DECLARATION);
        command.setModuleName(MODULE_NAME);
        command.setHttpMethod(httpMethod);
        command.setPathPattern(pathPattern);
        command.setResourceCode(permissionCode);
        command.setPermissionCode(permissionCode);
        command.setAccessMode(ApiResourceAccessMode.PERMISSION);
        command.setHandlerClass(HANDLER_CLASS);
        command.setHandlerMethod(handlerMethod);
        command.setDescription(description);
        return command;
    }
}
