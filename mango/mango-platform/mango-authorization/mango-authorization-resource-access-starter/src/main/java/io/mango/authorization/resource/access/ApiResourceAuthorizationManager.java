package io.mango.authorization.resource.access;

import io.mango.authorization.api.ApiResourceApi;
import io.mango.authorization.api.AuthorizationQuery;
import io.mango.authorization.api.IAuthorizationProvider;
import io.mango.authorization.api.vo.ApiResourceAccessDecisionVO;
import io.mango.authorization.api.enums.ApiResourceAccessMode;
import io.mango.authorization.api.enums.ApiResourceSource;
import io.mango.authorization.api.query.ApiResourceAccessDecisionQuery;
import io.mango.common.result.R;
import io.mango.infra.web.support.InternalCallAttributes;
import io.mango.authorization.api.vo.SecurityPrincipalVO;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.util.StringUtils;

import java.util.function.Supplier;

/**
 * 基于已注册 API 资源的 URL 级授权管理器。
 *
 * @author hardy
 */
public class ApiResourceAuthorizationManager implements AuthorizationManager<RequestAuthorizationContext> {

    private final ApiResourceApi apiResourceApi;
    private final IAuthorizationProvider authorizationProvider;
    private final ApiResourceAccessProperties accessProperties;

    public ApiResourceAuthorizationManager(ApiResourceApi apiResourceApi, IAuthorizationProvider authorizationProvider) {
        this(apiResourceApi, authorizationProvider, new ApiResourceAccessProperties());
    }

    public ApiResourceAuthorizationManager(ApiResourceApi apiResourceApi,
                                           IAuthorizationProvider authorizationProvider,
                                           ApiResourceAccessProperties accessProperties) {
        this.apiResourceApi = apiResourceApi;
        this.authorizationProvider = authorizationProvider;
        this.accessProperties = accessProperties == null ? new ApiResourceAccessProperties() : accessProperties;
    }

    @Override
    public AuthorizationDecision check(
            Supplier<Authentication> authenticationSupplier,
            RequestAuthorizationContext context) {
        HttpServletRequest request = context.getRequest();
        ApiResourceAccessDecisionVO decision = resolveAccessDecision(request.getMethod(), resolveApplicationPath(request));
        ApiResourceAccessMode accessMode = resolveAccessMode(decision);
        boolean granted = switch (accessMode) {
            case PUBLIC -> true;
            case LOGIN -> isAuthenticated(authenticationSupplier.get());
            // 服务间调用以内部令牌作为服务身份：微服务拆分后业务服务在启动/后台任务里没有用户身份，
            // 平台侧的管理类接口只能对集群内已验签的服务放行。
            case PERMISSION -> isVerifiedInternalCall(request)
                    || hasPermission(authenticationSupplier.get(), resolveRequiredPermission(decision.permissionCode()));
            case INTERNAL -> isVerifiedInternalCall(request);
        };
        return new AuthorizationDecision(granted);
    }

    /**
     * 内部调用（服务间登记声明、回源查询等）已在 InternalCallFilter 完成验签，
     * 只有带着验签标记的请求才允许通过 INTERNAL 模式的资源。
     */
    private boolean isVerifiedInternalCall(HttpServletRequest request) {
        return Boolean.TRUE.equals(request.getAttribute(InternalCallAttributes.VERIFIED));
    }

    private ApiResourceAccessMode resolveAccessMode(ApiResourceAccessDecisionVO decision) {
        if (decision.matched() && decision.accessMode() != null) {
            return decision.accessMode();
        }
        return accessProperties.isDenyUnmatched() ? ApiResourceAccessMode.INTERNAL : ApiResourceAccessMode.LOGIN;
    }

    private ApiResourceAccessDecisionVO resolveAccessDecision(String httpMethod, String path) {
        String applicationPath = stripExternalApiPrefix(path);
        ApiResourceAccessDecisionVO applicationDecision = applicationPath == null
                ? ApiResourceAccessDecisionVO.unmatched(ApiResourceAccessMode.LOGIN)
                : resolveAccessDecisionOnce(httpMethod, applicationPath);
        if (isManualDecision(applicationDecision)) {
            return applicationDecision;
        }

        // Controller 的应用路径是业务访问声明；Gateway 外部路径用于兜底，或发现更高优先级的人工接管。
        ApiResourceAccessDecisionVO gatewayDecision = resolveAccessDecisionOnce(httpMethod, path);
        if (isManualDecision(gatewayDecision)) {
            return gatewayDecision;
        }
        return applicationDecision.matched() ? applicationDecision : gatewayDecision;
    }

    private boolean isManualDecision(ApiResourceAccessDecisionVO decision) {
        return decision != null && decision.matched()
                && ApiResourceSource.MANUAL.equals(decision.source());
    }

    private ApiResourceAccessDecisionVO resolveAccessDecisionOnce(String httpMethod, String path) {
        ApiResourceAccessDecisionQuery query = new ApiResourceAccessDecisionQuery();
        query.setHttpMethod(httpMethod);
        query.setPath(path);
        R<ApiResourceAccessDecisionVO> response = apiResourceApi.resolveAccessDecision(query);
        return response != null && response.isSuccess() && response.getData() != null
                ? response.getData()
                : ApiResourceAccessDecisionVO.unmatched(ApiResourceAccessMode.LOGIN);
    }

    private boolean isAuthenticated(Authentication authentication) {
        return authentication != null
                && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken);
    }

    private String resolveApplicationPath(HttpServletRequest request) {
        String servletPath = request.getServletPath();
        String pathInfo = request.getPathInfo();
        String path = firstText(servletPath);
        if (StringUtils.hasText(pathInfo)) {
            path = (path == null ? "" : path) + pathInfo;
        }
        if (StringUtils.hasText(path)) {
            return path;
        }
        String requestUri = firstText(request.getRequestURI());
        String contextPath = firstText(request.getContextPath());
        if (requestUri != null && contextPath != null && requestUri.startsWith(contextPath)) {
            String strippedPath = requestUri.substring(contextPath.length());
            return StringUtils.hasText(strippedPath) ? strippedPath : "/";
        }
        return requestUri == null ? "/" : requestUri;
    }

    private String firstText(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }

    private String stripExternalApiPrefix(String path) {
        if (!StringUtils.hasText(path) || accessProperties.getExternalApiPrefixes() == null) {
            return null;
        }
        for (String prefix : accessProperties.getExternalApiPrefixes()) {
            String normalizedPrefix = normalizePrefix(prefix);
            if (normalizedPrefix == null || !path.startsWith(normalizedPrefix + "/")) {
                continue;
            }
            String stripped = path.substring(normalizedPrefix.length());
            return StringUtils.hasText(stripped) ? stripped : null;
        }
        return null;
    }

    private String normalizePrefix(String prefix) {
        if (!StringUtils.hasText(prefix)) {
            return null;
        }
        String normalized = prefix.trim();
        if (!normalized.startsWith("/")) {
            normalized = "/" + normalized;
        }
        while (normalized.length() > 1 && normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return "/".equals(normalized) ? null : normalized;
    }

    private boolean hasPermission(Authentication authentication, String permissionCode) {
        if (!StringUtils.hasText(permissionCode)) {
            return false;
        }
        if (!isAuthenticated(authentication)) {
            return authorizationProvider.load(AuthorizationQuery.anonymous()).permissionCodes().stream()
                    .anyMatch(permission -> permissionMatches(permission, permissionCode));
        }
        SecurityPrincipalVO principal = resolvePrincipal(authentication);
        if (principal == null || principal.memberId() == null) {
            return false;
        }
        AuthorizationQuery query = AuthorizationQuery.member(principal.memberId())
                .withTenantId(principal.tenantId())
                .withSystemCode(principal.appCode())
                .withActorType(principal.actorType())
                .withParty(principal.partyType(), principal.partyId());
        return authorizationProvider.load(query).permissionCodes().stream()
                .anyMatch(permission -> permissionMatches(permission, permissionCode));
    }

    private SecurityPrincipalVO resolvePrincipal(Authentication authentication) {
        Object principal = authentication.getPrincipal();
        if (principal instanceof SecurityPrincipalVO securityPrincipal) {
            return securityPrincipal;
        }
        if (principal instanceof Number number) {
            return new SecurityPrincipalVO(number.longValue(), null, null);
        }
        return null;
    }

    private String resolveRequiredPermission(String resourcePermissionCode) {
        if (StringUtils.hasText(resourcePermissionCode)) {
            return resourcePermissionCode.trim();
        }
        return null;
    }

    private boolean permissionMatches(String grantedPermission, String requiredPermission) {
        return "*:*".equals(grantedPermission) || requiredPermission.equals(grantedPermission);
    }
}
