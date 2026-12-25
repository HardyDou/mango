package io.mango.workflow.core.support;

import io.mango.authorization.api.AuthorizationQuery;
import io.mango.authorization.api.IAuthorizationProvider;
import io.mango.authorization.api.vo.AuthorizationSnapshotVO;
import io.mango.infra.context.api.MangoContextHolder;
import io.mango.infra.context.api.MangoContextSnapshot;
import io.mango.workflow.core.engine.WorkflowAssigneeResolver;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.util.StringUtils;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * 工作流任务管理员判定规则。
 */
public final class WorkflowTaskAdministratorSupport {

    private static final String PLATFORM_ADMIN_ROLE = "ROLE_ADMIN";

    private WorkflowTaskAdministratorSupport() {
    }

    public static boolean isAdministrator(ObjectProvider<IAuthorizationProvider> authorizationProvider,
                                          List<String> definitionAdminUsers) {
        return isAdminUser() || isPlatformAdministrator(authorizationProvider)
                || (definitionAdminUsers != null && definitionAdminUsers.stream()
                .anyMatch(WorkflowTaskAdministratorSupport::isCurrentUserIdentifier));
    }

    public static List<String> adminUsers(Object value) {
        if (value == null) {
            return List.of();
        }
        if (value instanceof List<?> list) {
            return list.stream().map(String::valueOf).filter(StringUtils::hasText).toList();
        }
        return Arrays.stream(String.valueOf(value).split("\\s*,\\s*"))
                .filter(StringUtils::hasText)
                .toList();
    }

    public static void mergeVariables(Map<String, Object> variables, Map<String, Object> submitted) {
        Object definitionAdminUsers = variables.get(WorkflowAssigneeResolver.DEFINITION_ADMIN_USERS_VAR);
        if (submitted != null) {
            variables.putAll(submitted);
        }
        if (definitionAdminUsers == null) {
            variables.remove(WorkflowAssigneeResolver.DEFINITION_ADMIN_USERS_VAR);
        } else {
            variables.put(WorkflowAssigneeResolver.DEFINITION_ADMIN_USERS_VAR, definitionAdminUsers);
        }
    }

    private static String currentUser() {
        if (StringUtils.hasText(MangoContextHolder.principalName())) {
            return MangoContextHolder.principalName();
        }
        Long userId = MangoContextHolder.userId();
        return userId == null ? "anonymous" : String.valueOf(userId);
    }

    private static boolean isAdminUser() {
        return "admin".equals(currentUser());
    }

    private static boolean isCurrentUserIdentifier(String targetUser) {
        if (!StringUtils.hasText(targetUser)) {
            return false;
        }
        String target = targetUser.trim();
        if (target.equals(currentUser())) {
            return true;
        }
        Long currentUserId = MangoContextHolder.userId();
        return currentUserId != null && target.equals(String.valueOf(currentUserId));
    }

    private static boolean isPlatformAdministrator(ObjectProvider<IAuthorizationProvider> authorizationProvider) {
        IAuthorizationProvider provider = authorizationProvider.getIfAvailable();
        MangoContextSnapshot context = MangoContextHolder.get();
        if (provider == null || context == null || context.memberId() == null) {
            return false;
        }
        AuthorizationSnapshotVO snapshot = provider.load(AuthorizationQuery.member(context.memberId())
                .withTenantId(context.tenantId())
                .withSystemCode(context.appCode())
                .withActorType(context.actorType())
                .withParty(context.partyType(), context.partyId()));
        return snapshot != null && snapshot.roleCodes().contains(PLATFORM_ADMIN_ROLE);
    }
}
