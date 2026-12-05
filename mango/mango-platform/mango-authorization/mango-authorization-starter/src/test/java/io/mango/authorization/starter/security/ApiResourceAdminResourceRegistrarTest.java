package io.mango.authorization.starter.security;

import io.mango.authorization.api.ApiResourceApi;
import io.mango.authorization.api.command.ApiResourceRegisterCommand;
import io.mango.authorization.api.command.ApiResourceRegisterRequest;
import io.mango.authorization.api.enums.ApiResourceAccessMode;
import io.mango.authorization.api.enums.ApiResourceSource;
import io.mango.authorization.api.query.ApiResourceAccessDecisionQuery;
import io.mango.authorization.api.vo.ApiResourceAccessDecisionVO;
import io.mango.authorization.api.vo.ApiResourceRegisterResultVO;
import io.mango.common.result.R;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApiResourceAdminResourceRegistrarTest {

    @Test
    @DisplayName("启动时把四个管理端点登记为 PERMISSION")
    void registersManagementEndpointsAsPermission() {
        CapturingApiResourceApi api = new CapturingApiResourceApi();
        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
        beanFactory.registerSingleton("apiResourceApi", api);

        new ApiResourceAdminResourceRegistrar(beanFactory.getBeanProvider(ApiResourceApi.class)).run(null);

        Map<String, ApiResourceRegisterCommand> byKey = api.captured.stream()
                .collect(java.util.stream.Collectors.toMap(
                        command -> command.getHttpMethod() + " " + command.getPathPattern(),
                        command -> command));

        assertEquals(4, byKey.size());
        assertPermission(byKey.get("GET /authorization/api-resources/page"),
                "system:api-resource:list", "pageApiResources");
        assertPermission(byKey.get("GET /authorization/api-resources/filter-options"),
                "system:api-resource:list", "listApiResourceFilterOptions");
        assertPermission(byKey.get("POST /authorization/api-resources/manual"),
                "system:api-resource:manual", "saveManualApiResource");
        assertPermission(byKey.get("PUT /authorization/api-resources/manual/release"),
                "system:api-resource:manual", "releaseManualApiResource");
    }

    @Test
    @DisplayName("没有 ApiResourceApi 时静默跳过")
    void skipsWithoutApiResourceApi() {
        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();

        new ApiResourceAdminResourceRegistrar(beanFactory.getBeanProvider(ApiResourceApi.class)).run(null);
    }

    private static void assertPermission(ApiResourceRegisterCommand command, String permissionCode,
                                         String handlerMethod) {
        assertEquals(ApiResourceAccessMode.PERMISSION, command.getAccessMode());
        assertEquals(ApiResourceSource.FIXED_DECLARATION, command.getSource());
        assertEquals(permissionCode, command.getPermissionCode());
        assertEquals(permissionCode, command.getResourceCode());
        assertEquals("mango-authorization", command.getModuleName());
        assertEquals(handlerMethod, command.getHandlerMethod());
        assertTrue(command.getHandlerClass().endsWith("ApiResourceAdminController"));
    }

    private static final class CapturingApiResourceApi implements ApiResourceApi {

        private List<ApiResourceRegisterCommand> captured = List.of();

        @Override
        public R<ApiResourceRegisterResultVO> registerApiResources(ApiResourceRegisterRequest request) {
            captured = request.getResources();
            return R.ok(ApiResourceRegisterResultVO.empty());
        }

        @Override
        public R<ApiResourceAccessDecisionVO> resolveAccessDecision(ApiResourceAccessDecisionQuery query) {
            return R.ok(ApiResourceAccessDecisionVO.unmatched(ApiResourceAccessMode.LOGIN));
        }

        @Override
        public R<Void> refreshApiResourceCache() {
            return R.ok();
        }
    }
}
