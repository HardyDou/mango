package io.mango.access.core.auth;

import io.mango.access.api.auth.AccessContextValidator;
import io.mango.access.api.vo.AccessContextValidationResultVO;
import io.mango.access.api.vo.AccessPrincipalVO;
import io.mango.access.api.vo.AccessResultVO;
import io.mango.access.core.config.AccessProperties;
import io.mango.authorization.api.ApiResourceApi;
import io.mango.authorization.api.AuthorizationQuery;
import io.mango.authorization.api.IAuthorizationProvider;
import io.mango.authorization.api.ITokenProvider;
import io.mango.authorization.api.enums.ApiResourceAccessMode;
import io.mango.authorization.api.enums.ApiResourceSource;
import io.mango.authorization.api.query.ApiResourceAccessDecisionQuery;
import io.mango.authorization.api.vo.ApiResourceAccessDecisionVO;
import io.mango.authorization.api.vo.AuthorizationSnapshotVO;
import io.mango.common.result.R;
import lombok.extern.slf4j.Slf4j;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/** 边界入口访问决策器。 */
@Slf4j
public class AccessEvaluator {

    private static final String POLICY_UNAVAILABLE = "访问策略服务暂不可用";
    private static final String AUTHORIZATION_UNAVAILABLE = "权限服务暂不可用";

    private final AccessProperties properties;
    private final ITokenProvider tokenProvider;
    private final ApiResourceApi apiResourceApi;
    private final IAuthorizationProvider authorizationProvider;
    private final List<AccessContextValidator> contextValidators;
    private final IpWhitelistMatcher ipWhitelistMatcher = new IpWhitelistMatcher();

    public AccessEvaluator(AccessProperties properties,
                           ITokenProvider tokenProvider,
                           ApiResourceApi apiResourceApi,
                           IAuthorizationProvider authorizationProvider) {
        this(properties, tokenProvider, apiResourceApi, authorizationProvider, List.of());
    }

    public AccessEvaluator(AccessProperties properties,
                           ITokenProvider tokenProvider,
                           ApiResourceApi apiResourceApi,
                           IAuthorizationProvider authorizationProvider,
                           List<AccessContextValidator> contextValidators) {
        this.properties = properties;
        this.tokenProvider = tokenProvider;
        this.apiResourceApi = apiResourceApi;
        this.authorizationProvider = authorizationProvider;
        this.contextValidators = contextValidators == null ? List.of() : List.copyOf(contextValidators);
    }

    public AccessResultVO check(String httpMethod, String path, String credential, String clientIp) {
        return check(httpMethod, path, credential, clientIp, null);
    }

    /**
     * 校验访问策略。
     *
     * @param requestedAppCode 请求头声明的当前应用；为空时沿用令牌内的登录应用
     */
    public AccessResultVO check(String httpMethod, String path, String credential, String clientIp,
                                String requestedAppCode) {
        if (!properties.isAuthEnabled()) {
            return AccessResultVO.disabled();
        }
        if (ipWhitelistMatcher.matches(properties.getIpWhitelist(), httpMethod, path, clientIp)) {
            return AccessResultVO.allowAnonymous();
        }

        DecisionLookup lookup = resolveDecision(httpMethod, path);
        if (!lookup.available) {
            return AccessResultVO.unavailable(POLICY_UNAVAILABLE);
        }
        ApiResourceAccessDecisionVO decision = lookup.decision;
        ApiResourceAccessMode accessMode = decision.accessMode() == null
                ? ApiResourceAccessMode.LOGIN : decision.accessMode();
        if (accessMode == ApiResourceAccessMode.INTERNAL) {
            return AccessResultVO.forbidden("内部接口不允许外部访问");
        }
        if (accessMode == ApiResourceAccessMode.PUBLIC) {
            return AccessResultVO.allowAnonymous();
        }
        if (credential == null || !credential.startsWith(ITokenProvider.BEARER_PREFIX)) {
            return AccessResultVO.unauthorized("缺少或非法的 Authorization 请求头");
        }
        return authorizeAuthenticated(new AccessCheck(httpMethod, path, credential, accessMode, decision,
                normalizeAppCode(requestedAppCode)));
    }

    private AccessResultVO authorizeAuthenticated(AccessCheck check) {
        try {
            String token = check.credential().substring(ITokenProvider.BEARER_PREFIX.length());
            if (!tokenProvider.validateToken(token)) {
                return AccessResultVO.unauthorized("Token 无效或已过期");
            }
            if (!ITokenProvider.TOKEN_TYPE_ACCESS.equals(tokenProvider.getTokenType(token))) {
                return AccessResultVO.unauthorized("Token 类型非法，访问入口只接受 access token");
            }
            AccessPrincipalVO principal = resolvePrincipal(token, check.requestedAppCode());
            if (principal == null) {
                return AccessResultVO.forbidden("当前令牌无权访问该应用");
            }
            AccessResultVO contextResult = validateContext(principal);
            if (contextResult != null) {
                return contextResult;
            }
            AccessResultVO permissionResult = validatePermission(principal, check);
            return permissionResult != null ? permissionResult : AccessResultVO.allowAuthenticated(principal);
        } catch (RuntimeException exception) {
            log.warn("访问凭证服务调用失败，拒绝本次访问: method={}, path={}, reason={}",
                    check.httpMethod(), check.path(), exception.getMessage());
            return AccessResultVO.unavailable("认证服务暂不可用");
        }
    }

    private AccessResultVO validatePermission(AccessPrincipalVO principal, AccessCheck check) {
        String permissionCode = normalizePermission(check.decision().permissionCode());
        boolean permissionMode = check.accessMode() == ApiResourceAccessMode.PERMISSION;
        if (properties.isRequirePermissionCode() && permissionMode && permissionCode == null) {
            return AccessResultVO.forbidden("接口未声明权限码");
        }
        if (!permissionMode) {
            return null;
        }
        PermissionLookup permissionLookup = hasPermission(principal, permissionCode);
        if (!permissionLookup.available) {
            return AccessResultVO.unavailable(AUTHORIZATION_UNAVAILABLE);
        }
        return permissionLookup.granted ? null : AccessResultVO.forbidden("权限不足");
    }

    private record AccessCheck(String httpMethod,
                               String path,
                               String credential,
                               ApiResourceAccessMode accessMode,
                               ApiResourceAccessDecisionVO decision,
                               String requestedAppCode) {
    }

    private AccessResultVO validateContext(AccessPrincipalVO principal) {
        for (AccessContextValidator validator : contextValidators) {
            try {
                AccessContextValidationResultVO result = validator.validate(principal);
                if (result != null && !result.allowed()) {
                    return AccessResultVO.unauthorized(result.message());
                }
            } catch (RuntimeException exception) {
                log.warn("登录上下文校验失败，拒绝本次访问: userId={}, tenantId={}, reason={}",
                        principal == null ? null : principal.userId(),
                        principal == null ? null : principal.tenantId(), exception.getMessage());
                return AccessResultVO.unauthorized("登录上下文校验失败，请重新登录");
            }
        }
        return null;
    }

    private DecisionLookup resolveDecision(String httpMethod, String path) {
        String applicationPath = stripExternalApiPrefix(path);
        DecisionLookup application = applicationPath == null
                ? DecisionLookup.available(ApiResourceAccessDecisionVO.unmatched(ApiResourceAccessMode.LOGIN))
                : resolveDecisionOnce(httpMethod, applicationPath);
        if (!application.available || isManual(application.decision)) {
            return application;
        }
        DecisionLookup external = resolveDecisionOnce(httpMethod, path);
        if (!external.available || isManual(external.decision)) {
            return external;
        }
        return isMatched(application.decision) ? application : external;
    }

    private boolean isManual(ApiResourceAccessDecisionVO decision) {
        return isMatched(decision) && ApiResourceSource.MANUAL.equals(decision.source());
    }

    private DecisionLookup resolveDecisionOnce(String httpMethod, String path) {
        try {
            ApiResourceAccessDecisionQuery query = new ApiResourceAccessDecisionQuery();
            query.setHttpMethod(httpMethod);
            query.setPath(path);
            R<ApiResourceAccessDecisionVO> response = apiResourceApi.resolveAccessDecision(query);
            if (response == null || !response.isSuccess() || response.getData() == null) {
                log.warn("解析 API 访问策略失败: method={}, path={}", httpMethod, path);
                return DecisionLookup.unavailable();
            }
            return DecisionLookup.available(response.getData());
        } catch (RuntimeException exception) {
            log.warn("解析 API 访问策略异常: method={}, path={}, reason={}",
                    httpMethod, path, exception.getMessage());
            return DecisionLookup.unavailable();
        }
    }

    private boolean isMatched(ApiResourceAccessDecisionVO decision) {
        return decision != null && decision.matched();
    }

    private String stripExternalApiPrefix(String path) {
        if (path == null || path.isBlank() || properties.getExternalApiPrefixes() == null) {
            return null;
        }
        for (String prefix : properties.getExternalApiPrefixes()) {
            String normalized = normalizePrefix(prefix);
            if (normalized != null && path.startsWith(normalized + "/")) {
                return path.substring(normalized.length());
            }
        }
        return null;
    }

    private String normalizePrefix(String prefix) {
        if (prefix == null || prefix.isBlank()) {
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

    /**
     * 解析登录主体。
     * <p>请求头声明了应用时，令牌的可用应用列表必须包含该应用；未声明时沿用令牌内的登录应用。</p>
     *
     * @return 主体；请求声明的应用不在可用应用列表内时返回 null
     */
    private AccessPrincipalVO resolvePrincipal(String token, String requestedAppCode) {
        List<String> accessibleAppCodes = accessibleAppCodes(token);
        String appCode;
        if (requestedAppCode == null || accessibleAppCodes.isEmpty()) {
            // 未声明应用，或令牌未携带可用应用列表（存量令牌）：一律沿用令牌内的登录应用。
            appCode = tokenProvider.getClaim(token, "appCode");
        } else if (accessibleAppCodes.contains(requestedAppCode)) {
            appCode = requestedAppCode;
        } else {
            return null;
        }
        return new AccessPrincipalVO(
                tokenProvider.getUserId(token),
                parseLong(tokenProvider.getClaim(token, "memberId")),
                tokenProvider.getUsername(token),
                tokenProvider.getClaim(token, "tenantId"),
                tokenProvider.getClaim(token, "actorType"),
                tokenProvider.getClaim(token, "partyType"),
                parseLong(tokenProvider.getClaim(token, "partyId")),
                appCode);
    }

    private List<String> accessibleAppCodes(String token) {
        Object value = tokenProvider.getClaim(token, "apps");
        if (value instanceof Collection<?> collection) {
            return collection.stream()
                    .filter(Objects::nonNull)
                    .map(String::valueOf)
                    .toList();
        }
        if (value instanceof String text && !text.isBlank()) {
            // 令牌声明以字符串透出时可能是 "[a, b]" 形式，逐项去掉括号与引号。
            String normalized = text.trim();
            if (normalized.startsWith("[") && normalized.endsWith("]")) {
                normalized = normalized.substring(1, normalized.length() - 1);
            }
            return Arrays.stream(normalized.split(","))
                    .map(String::trim)
                    .map(item -> item.replace("\"", "").replace("'", "").trim())
                    .filter(item -> !item.isEmpty())
                    .toList();
        }
        return List.of();
    }

    private String normalizeAppCode(String appCode) {
        return appCode == null || appCode.isBlank() ? null : appCode.trim();
    }

    private Long parseLong(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private String normalizePermission(String permissionCode) {
        return permissionCode == null || permissionCode.isBlank() ? null : permissionCode.trim();
    }

    private PermissionLookup hasPermission(AccessPrincipalVO principal, String permissionCode) {
        if (principal == null || principal.memberId() == null || permissionCode == null) {
            return PermissionLookup.denied();
        }
        try {
            AuthorizationQuery query = AuthorizationQuery.member(principal.memberId())
                    .withTenantId(principal.tenantId())
                    .withSystemCode(principal.appCode())
                    .withActorType(principal.actorType())
                    .withParty(principal.partyType(), principal.partyId());
            AuthorizationSnapshotVO snapshot = authorizationProvider.load(query);
            if (snapshot == null || snapshot.permissionCodes() == null) {
                return PermissionLookup.unavailable();
            }
            boolean granted = snapshot.permissionCodes().stream()
                    .anyMatch(value -> "*:*".equals(value) || permissionCode.equals(value));
            return granted ? PermissionLookup.granted() : PermissionLookup.denied();
        } catch (RuntimeException exception) {
            log.warn("加载授权快照失败: memberId={}, permissionCode={}, reason={}",
                    principal.memberId(), permissionCode, exception.getMessage());
            return PermissionLookup.unavailable();
        }
    }

    private static final class DecisionLookup {
        private final boolean available;
        private final ApiResourceAccessDecisionVO decision;

        private DecisionLookup(boolean available, ApiResourceAccessDecisionVO decision) {
            this.available = available;
            this.decision = decision;
        }

        private static DecisionLookup available(ApiResourceAccessDecisionVO decision) {
            return new DecisionLookup(true, decision);
        }

        private static DecisionLookup unavailable() {
            return new DecisionLookup(false, null);
        }
    }

    private static final class PermissionLookup {
        private final boolean available;
        private final boolean granted;

        private PermissionLookup(boolean available, boolean granted) {
            this.available = available;
            this.granted = granted;
        }

        private static PermissionLookup granted() {
            return new PermissionLookup(true, true);
        }

        private static PermissionLookup denied() {
            return new PermissionLookup(true, false);
        }

        private static PermissionLookup unavailable() {
            return new PermissionLookup(false, false);
        }
    }
}
