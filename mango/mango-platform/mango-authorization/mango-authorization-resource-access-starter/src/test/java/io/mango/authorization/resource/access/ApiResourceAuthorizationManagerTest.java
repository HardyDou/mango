package io.mango.authorization.resource.access;

import io.mango.authorization.api.ApiResourceApi;
import io.mango.authorization.api.AuthorizationQuery;
import io.mango.authorization.api.vo.AuthorizationSnapshotVO;
import io.mango.authorization.api.IAuthorizationProvider;
import io.mango.authorization.api.vo.ApiResourceAccessDecisionVO;
import io.mango.authorization.api.command.ApiResourceRegisterCommand;
import io.mango.authorization.api.command.ApiResourceRegisterRequest;
import io.mango.authorization.api.vo.ApiResourceRegisterResultVO;
import io.mango.authorization.api.enums.ApiResourceAccessMode;
import io.mango.authorization.api.enums.ApiResourceSource;
import io.mango.authorization.api.query.ApiResourceAccessDecisionQuery;
import io.mango.common.result.R;
import io.mango.infra.web.support.InternalCallAttributes;
import io.mango.authorization.api.vo.SecurityPrincipalVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("API resource authorization manager tests")
class ApiResourceAuthorizationManagerTest {

    @Test
    @DisplayName("public resource should allow anonymous access")
    void publicResourceShouldAllowAnonymousAccess() {
        ApiResourceAuthorizationManager manager = manager(ApiResourceAccessMode.PUBLIC, null, List.of());

        assertTrue(manager.check(() -> null, context("GET", "/public")).isGranted());
    }

    @Test
    @DisplayName("login resource should require authenticated request")
    void loginResourceShouldRequireAuthenticatedRequest() {
        ApiResourceAuthorizationManager manager = manager(ApiResourceAccessMode.LOGIN, null, List.of());

        assertFalse(manager.check(() -> null, context("GET", "/secure")).isGranted());
        assertTrue(manager.check(this::authentication, context("GET", "/secure")).isGranted());
    }

    @Test
    @DisplayName("permission resource should require matching permission")
    void permissionResourceShouldRequireMatchingPermission() {
        ApiResourceAuthorizationManager denied = manager(ApiResourceAccessMode.PERMISSION, "demo:read", List.of("demo:write"));
        ApiResourceAuthorizationManager granted = manager(ApiResourceAccessMode.PERMISSION, "demo:read", List.of("demo:read"));

        assertFalse(denied.check(this::authentication, context("GET", "/demo")).isGranted());
        assertTrue(granted.check(this::authentication, context("GET", "/demo")).isGranted());
    }

    @Test
    @DisplayName("permission resource should allow anonymous default role permission")
    void permissionResourceShouldAllowAnonymousDefaultRolePermission() {
        CapturingAuthorizationProvider authorizationProvider =
                new CapturingAuthorizationProvider(List.of("file:files:upload"));
        ApiResourceAuthorizationManager manager = new ApiResourceAuthorizationManager(
                new TestApi(ApiResourceAccessMode.PERMISSION, "file:files:upload"),
                authorizationProvider);

        assertTrue(manager.check(() -> null, context("POST", "/file/files/upload")).isGranted());
        assertEquals(AuthorizationQuery.SUBJECT_TYPE_ANONYMOUS, authorizationProvider.query.subjectType());
    }

    @Test
    @DisplayName("permission resource should deny anonymous without matching permission")
    void permissionResourceShouldDenyAnonymousWithoutMatchingPermission() {
        ApiResourceAuthorizationManager manager = manager(
                ApiResourceAccessMode.PERMISSION,
                "file:files:download",
                List.of("file:files:upload"));

        assertFalse(manager.check(() -> null, context("GET", "/file/files/download")).isGranted());
    }

    @Test
    @DisplayName("permission resource should ignore request permissionCode parameter")
    void permissionResourceShouldIgnorePermissionCodeParameter() {
        ApiResourceAuthorizationManager manager = manager(ApiResourceAccessMode.PERMISSION, "demo:write", List.of("demo:read"));
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/demo");
        request.setParameter("permissionCode", "demo:read");

        assertFalse(manager.check(this::authentication, new RequestAuthorizationContext(request)).isGranted());
    }

    @Test
    @DisplayName("resource decision should use application path without context path")
    void resourceDecisionShouldUseApplicationPathWithoutContextPath() {
        CapturingApi api = new CapturingApi(ApiResourceAccessMode.PUBLIC);
        IAuthorizationProvider authorizationProvider =
                query -> AuthorizationSnapshotVO.of(List.of(), List.of(), List.of());
        ApiResourceAuthorizationManager manager = new ApiResourceAuthorizationManager(api, authorizationProvider);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/openapi/pay/orders");
        request.setContextPath("/api");
        request.setServletPath("/openapi/pay/orders");

        assertTrue(manager.check(() -> null, new RequestAuthorizationContext(request)).isGranted());
        assertEquals("/openapi/pay/orders", api.path);
    }

    @Test
    @DisplayName("external path decision matrix covers controller priority, manual override and gateway fallback")
    void externalPathDecisionMatrixCoversAllResolutionRules() {
        IAuthorizationProvider authorizationProvider =
                query -> AuthorizationSnapshotVO.of(List.of(), List.of(), List.of());
        PathDecisionApi api = new PathDecisionApi(Map.of(
                "POST /api/controller-wins", new ApiResourceAccessDecisionVO(
                        true, ApiResourceAccessMode.LOGIN, null),
                "POST /controller-wins", new ApiResourceAccessDecisionVO(
                        true, ApiResourceAccessMode.PUBLIC, null),
                "POST /api/manual-wins", new ApiResourceAccessDecisionVO(
                        true, ApiResourceAccessMode.INTERNAL, null, ApiResourceSource.MANUAL),
                "POST /manual-wins", new ApiResourceAccessDecisionVO(
                        true, ApiResourceAccessMode.PUBLIC, null),
                "POST /api/gateway-only", new ApiResourceAccessDecisionVO(
                        true, ApiResourceAccessMode.PUBLIC, null),
                "POST /gateway-only", ApiResourceAccessDecisionVO.unmatched(ApiResourceAccessMode.LOGIN)
        ));
        ApiResourceAuthorizationManager manager = new ApiResourceAuthorizationManager(api, authorizationProvider);

        assertTrue(manager.check(() -> null, context("POST", "/api/controller-wins")).isGranted(),
                "controller application path must win over gateway LOGIN");
        assertFalse(manager.check(() -> null, context("POST", "/api/manual-wins")).isGranted(),
                "manual takeover on the gateway path must win over controller PUBLIC");
        assertTrue(manager.check(() -> null, context("POST", "/api/gateway-only")).isGranted(),
                "gateway path must stay usable when no application path is registered");
        assertEquals(6, api.resolveCount);
    }

    @Test
    @DisplayName("verified internal call should bypass external login and permission checks")
    void verifiedInternalCallShouldBypassExternalAccessChecks() {
        ApiResourceAuthorizationManager deniedPermission = manager(ApiResourceAccessMode.PERMISSION, "demo:read", List.of());
        ApiResourceAuthorizationManager login = manager(ApiResourceAccessMode.LOGIN, null, List.of());
        MockHttpServletRequest verified = new MockHttpServletRequest("GET", "/system/dict/data/options");
        verified.setAttribute(InternalCallAttributes.VERIFIED, Boolean.TRUE);

        assertTrue(login.check(() -> null, new RequestAuthorizationContext(verified)).isGranted());
        assertTrue(deniedPermission.check(() -> null, new RequestAuthorizationContext(verified)).isGranted());
    }

    @Test
    @DisplayName("internal resource should pass only verified internal calls")
    void internalResourceShouldPassOnlyVerifiedInternalCalls() {
        ApiResourceAuthorizationManager manager =
                new ApiResourceAuthorizationManager(new TestApi(ApiResourceAccessMode.INTERNAL, null),
                        authorizationProvider());
        assertFalse(manager.check(this::authentication,
                        context("POST", "/resource/declarations/register")).isGranted(),
                "authenticated user must not pass an INTERNAL resource");
        MockHttpServletRequest verified = new MockHttpServletRequest("POST", "/resource/declarations/register");
        verified.setAttribute(InternalCallAttributes.VERIFIED, Boolean.TRUE);
        assertTrue(manager.check(() -> null, new RequestAuthorizationContext(verified)).isGranted(),
                "verified internal call must pass");
    }

    @Test
    @DisplayName("unmatched request should require login by default and deny when strict mode is on")
    void unmatchedRequestShouldFollowConfiguredDefault() {
        ApiResourceAuthorizationManager lenient = unmatchedManager(false);
        assertTrue(lenient.check(this::authentication, context("GET", "/unregistered")).isGranted());
        assertFalse(lenient.check(() -> null, context("GET", "/unregistered")).isGranted());

        ApiResourceAuthorizationManager strict = unmatchedManager(true);
        assertFalse(strict.check(this::authentication, context("GET", "/unregistered")).isGranted());
        assertFalse(strict.check(() -> null, context("GET", "/unregistered")).isGranted());
    }

    private ApiResourceAuthorizationManager unmatchedManager(boolean denyUnmatched) {
        ApiResourceAccessProperties properties = new ApiResourceAccessProperties();
        properties.setDenyUnmatched(denyUnmatched);
        return new ApiResourceAuthorizationManager(unmatchedApi(), authorizationProvider(), properties);
    }

    private ApiResourceApi unmatchedApi() {
        return new PathDecisionApi(Map.of());
    }

    private IAuthorizationProvider authorizationProvider() {
        return query -> AuthorizationSnapshotVO.of(List.of(), List.of(), List.of());
    }

    private ApiResourceAuthorizationManager manager(
            ApiResourceAccessMode accessMode,
            String permissionCode,
            List<String> permissions) {
        ApiResourceApi api = new TestApi(accessMode, permissionCode);
        IAuthorizationProvider authorizationProvider =
                query -> AuthorizationSnapshotVO.of(List.of(), permissions, permissions);
        return new ApiResourceAuthorizationManager(api, authorizationProvider);
    }

    private RequestAuthorizationContext context(String method, String path) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        return new RequestAuthorizationContext(request);
    }

    private UsernamePasswordAuthenticationToken authentication() {
        return UsernamePasswordAuthenticationToken.authenticated(
                new SecurityPrincipalVO(1L, 1001L, null, "tester", null, null, null, null),
                "token",
                AuthorityUtils.NO_AUTHORITIES);
    }

    private record TestApi(ApiResourceAccessMode accessMode, String permissionCode) implements ApiResourceApi {

        @Override
        public R<ApiResourceRegisterResultVO> registerApiResources(ApiResourceRegisterRequest request) {
            return R.ok(ApiResourceRegisterResultVO.empty());
        }

        @Override
        public R<ApiResourceAccessDecisionVO> resolveAccessDecision(ApiResourceAccessDecisionQuery query) {
            return R.ok(new ApiResourceAccessDecisionVO(true, accessMode, permissionCode));
        }

        @Override
        public R<Void> refreshApiResourceCache() {
            return R.ok();
        }
    }

    private static class CapturingApi implements ApiResourceApi {

        private final ApiResourceAccessMode accessMode;
        private String path;

        CapturingApi(ApiResourceAccessMode accessMode) {
            this.accessMode = accessMode;
        }

        @Override
        public R<ApiResourceRegisterResultVO> registerApiResources(ApiResourceRegisterRequest request) {
            return R.ok(ApiResourceRegisterResultVO.empty());
        }

        @Override
        public R<ApiResourceAccessDecisionVO> resolveAccessDecision(ApiResourceAccessDecisionQuery query) {
            this.path = query.getPath();
            return R.ok(new ApiResourceAccessDecisionVO(true, accessMode, null));
        }

        @Override
        public R<Void> refreshApiResourceCache() {
            return R.ok();
        }
    }

    private static class PathDecisionApi implements ApiResourceApi {

        private final Map<String, ApiResourceAccessDecisionVO> decisions;
        private int resolveCount;

        PathDecisionApi(Map<String, ApiResourceAccessDecisionVO> decisions) {
            this.decisions = decisions;
        }

        @Override
        public R<ApiResourceRegisterResultVO> registerApiResources(ApiResourceRegisterRequest request) {
            return R.ok(ApiResourceRegisterResultVO.empty());
        }

        @Override
        public R<ApiResourceAccessDecisionVO> resolveAccessDecision(ApiResourceAccessDecisionQuery query) {
            resolveCount++;
            return R.ok(decisions.getOrDefault(
                    query.getHttpMethod() + " " + query.getPath(),
                    ApiResourceAccessDecisionVO.unmatched(ApiResourceAccessMode.LOGIN)));
        }

        @Override
        public R<Void> refreshApiResourceCache() {
            return R.ok();
        }
    }

    private static class CapturingAuthorizationProvider implements IAuthorizationProvider {

        private final List<String> permissions;
        private AuthorizationQuery query;

        private CapturingAuthorizationProvider(List<String> permissions) {
            this.permissions = permissions;
        }

        @Override
        public AuthorizationSnapshotVO load(AuthorizationQuery query) {
            this.query = query;
            return AuthorizationSnapshotVO.of(List.of(), permissions, permissions);
        }
    }
}
