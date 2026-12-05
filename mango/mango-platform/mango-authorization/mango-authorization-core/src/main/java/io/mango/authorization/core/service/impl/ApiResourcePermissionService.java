package io.mango.authorization.core.service.impl;

import io.mango.authorization.api.AuthorizationQuery;
import io.mango.authorization.api.IAuthorizationProvider;
import io.mango.authorization.api.enums.AuthorizationCode;
import io.mango.authorization.core.service.IApiResourcePermissionService;
import io.mango.common.result.Require;
import io.mango.infra.context.api.MangoContextHolder;
import io.mango.infra.context.api.MangoContextSnapshot;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * 权限标识管理端点的权限校验实现。
 *
 * @author Mango
 */
@Service
@RequiredArgsConstructor
public class ApiResourcePermissionService implements IApiResourcePermissionService {

    /** 查询权限标识所需权限码。 */
    public static final String LIST_PERMISSION = "system:api-resource:list";

    /** 人工接管 / 释放接管所需权限码。 */
    public static final String MANUAL_PERMISSION = "system:api-resource:manual";

    private static final String WILDCARD_PERMISSION = "*:*";

    private final IAuthorizationProvider authorizationProvider;

    @Override
    public void requireListPermission() {
        requirePermission(LIST_PERMISSION);
    }

    @Override
    public void requireManualPermission() {
        requirePermission(MANUAL_PERMISSION);
    }

    private void requirePermission(String permissionCode) {
        Require.isTrue(hasPermission(permissionCode), AuthorizationCode.AUTHORIZATION_FORBIDDEN,
                "权限不足: " + permissionCode);
    }

    private boolean hasPermission(String permissionCode) {
        AuthorizationQuery query = resolveQuery();
        if (query == null) {
            return false;
        }
        return authorizationProvider.load(query).permissionCodes().stream()
                .anyMatch(granted -> WILDCARD_PERMISSION.equals(granted) || permissionCode.equals(granted));
    }

    private AuthorizationQuery resolveQuery() {
        MangoContextSnapshot context = MangoContextHolder.get();
        if (context == null || context.memberId() == null) {
            return null;
        }
        AuthorizationQuery query = AuthorizationQuery.member(context.memberId());
        if (StringUtils.hasText(context.tenantId())) {
            query = query.withTenantId(context.tenantId());
        }
        if (StringUtils.hasText(context.appCode())) {
            query = query.withSystemCode(context.appCode());
        }
        if (StringUtils.hasText(context.actorType())) {
            query = query.withActorType(context.actorType());
        }
        if (StringUtils.hasText(context.partyType()) && context.partyId() != null) {
            query = query.withParty(context.partyType(), context.partyId());
        }
        return query;
    }
}
