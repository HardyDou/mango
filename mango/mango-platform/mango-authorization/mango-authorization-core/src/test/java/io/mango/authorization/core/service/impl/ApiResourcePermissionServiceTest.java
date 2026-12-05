package io.mango.authorization.core.service.impl;

import io.mango.authorization.api.AuthorizationQuery;
import io.mango.authorization.api.IAuthorizationProvider;
import io.mango.authorization.api.vo.AuthorizationSnapshotVO;
import io.mango.common.exception.BizException;
import io.mango.common.result.CommonCode;
import io.mango.infra.context.api.MangoContextHolder;
import io.mango.infra.context.api.MangoContextSnapshot;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApiResourcePermissionServiceTest {

    @AfterEach
    void clearContext() {
        MangoContextHolder.clear();
    }

    @Test
    @DisplayName("拥有权限码时放行")
    void allowsWhenPermissionGranted() {
        MangoContextHolder.set(context());
        ApiResourcePermissionService guard = new ApiResourcePermissionService(
                query -> AuthorizationSnapshotVO.of(Set.of(), Set.of("system:api-resource:manual"), Set.of(), List.of()));

        assertDoesNotThrow(guard::requireManualPermission);
    }

    @Test
    @DisplayName("通配权限码放行")
    void allowsWhenWildcardGranted() {
        MangoContextHolder.set(context());
        ApiResourcePermissionService guard = new ApiResourcePermissionService(
                query -> AuthorizationSnapshotVO.of(Set.of(), Set.of("*:*"), Set.of(), List.of()));

        assertDoesNotThrow(guard::requireListPermission);
    }

    @Test
    @DisplayName("缺少权限码时拒绝并抛出 403")
    void rejectsWhenPermissionMissing() {
        MangoContextHolder.set(context());
        ApiResourcePermissionService guard = new ApiResourcePermissionService(
                query -> AuthorizationSnapshotVO.of(Set.of(), Set.of("system:api-resource:list"), Set.of(), List.of()));

        BizException exception = assertThrows(BizException.class, guard::requireManualPermission);
        assertEquals(403, exception.getCode());
        assertTrue(exception.getMessage().contains("system:api-resource:manual"));
    }

    @Test
    @DisplayName("没有登录上下文时拒绝")
    void rejectsWithoutContext() {
        ApiResourcePermissionService guard = new ApiResourcePermissionService(
                query -> AuthorizationSnapshotVO.of(Set.of(), Set.of("*:*"), Set.of(), List.of()));

        assertThrows(BizException.class, guard::requireListPermission);
    }

    @Test
    @DisplayName("授权查询带上租户、应用与归属主体")
    void carriesTenantAndParty() {
        MangoContextHolder.set(context());
        AtomicReference<AuthorizationQuery> captured = new AtomicReference<>();
        IAuthorizationProvider provider = query -> {
            captured.set(query);
            return AuthorizationSnapshotVO.empty();
        };

        assertThrows(BizException.class, () -> new ApiResourcePermissionService(provider).requireListPermission());

        AuthorizationQuery query = captured.get();
        assertEquals(11L, query.subjectId());
        assertEquals("1000", query.tenantId());
        assertEquals("internal-admin", query.systemCode());
        assertEquals("STAFF", query.actorType());
        assertEquals("ORG", query.partyType());
        assertEquals(22L, query.partyId());
    }

    private static MangoContextSnapshot context() {
        return MangoContextSnapshot.empty()
                .withRequest("req-1", "trace-1", "1000", "internal-admin", "127.0.0.1")
                .withSecurity(11L, 11L, "1000", "admin", "STAFF", "ORG", 22L, "internal-admin");
    }
}
