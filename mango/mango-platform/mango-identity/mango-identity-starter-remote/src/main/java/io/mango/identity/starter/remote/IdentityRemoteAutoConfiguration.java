package io.mango.identity.starter.remote;

import io.mango.common.result.R;
import io.mango.identity.api.AuthIdentitySecurityProvider;
import io.mango.identity.api.AuthUserProvider;
import io.mango.identity.api.IdentityUserApi;
import io.mango.identity.api.TenantMemberProvider;
import io.mango.identity.api.command.AddTenantMemberOrgCommand;
import io.mango.identity.api.command.ChangeRequiredPasswordCommand;
import io.mango.identity.api.command.CreateTenantMemberInOrgCommand;
import io.mango.identity.api.command.UpdateTenantMemberOrgCommand;
import io.mango.identity.api.query.AuthUsernameQuery;
import io.mango.identity.api.query.TenantMemberOrgExistsQuery;
import io.mango.identity.api.query.TenantMemberOrgOtherCountQuery;
import io.mango.identity.api.request.ListTenantMembersByOrgRequest;
import io.mango.identity.api.request.ListTenantMembersRequest;
import io.mango.identity.api.vo.AuthUserVO;
import io.mango.identity.api.vo.TenantMemberVO;
import io.mango.identity.api.vo.TenantMemberOrgRelationVO;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Bean;

import java.util.Collection;
import java.util.List;

/**
 * 身份模块远程自动配置。
 */
@AutoConfiguration
@EnableFeignClients(basePackages = "io.mango.identity.starter.remote")
public class IdentityRemoteAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public AuthUserProvider authUserProvider(ObjectProvider<AuthIdentityFeignClient> authIdentityFeignClient) {
        return new RemoteAuthUserProvider(authIdentityFeignClient);
    }

    @Bean
    @ConditionalOnMissingBean
    public AuthIdentitySecurityProvider authIdentitySecurityProvider(
            ObjectProvider<AuthIdentityFeignClient> authIdentityFeignClient) {
        return new RemoteAuthIdentitySecurityProvider(authIdentityFeignClient);
    }

    @Bean
    @ConditionalOnMissingBean
    public IdentityUserApi identityUserApi(IdentityUserFeignClient identityUserFeignClient) {
        return identityUserFeignClient;
    }

    @Bean
    @ConditionalOnMissingBean
    public TenantMemberProvider tenantMemberProvider(ObjectProvider<TenantMemberFeignClient> tenantMemberFeignClient) {
        return new RemoteTenantMemberProvider(tenantMemberFeignClient);
    }

    private static class RemoteAuthIdentitySecurityProvider implements AuthIdentitySecurityProvider {

        private final ObjectProvider<AuthIdentityFeignClient> authIdentityFeignClient;

        RemoteAuthIdentitySecurityProvider(ObjectProvider<AuthIdentityFeignClient> authIdentityFeignClient) {
            this.authIdentityFeignClient = authIdentityFeignClient;
        }

        @Override
        public void assertLoginAllowed(AuthUserVO user) {
            if (user == null || user.getLockedUntil() == null
                    || !user.getLockedUntil().isAfter(java.time.LocalDateTime.now())) {
                return;
            }
            throw new io.mango.common.exception.BizException(1429, "账号已被临时锁定，请稍后再试或联系管理员");
        }

        @Override
        public void recordLoginFailure(Long userId) {
            requireSuccess(authIdentityFeignClient.getObject().recordLoginFailure(userId));
        }

        @Override
        public void recordLoginSuccess(Long userId) {
            requireSuccess(authIdentityFeignClient.getObject().recordLoginSuccess(userId));
        }

        @Override
        public void changeRequiredPassword(ChangeRequiredPasswordCommand command) {
            requireSuccess(authIdentityFeignClient.getObject().changeRequiredPassword(command));
        }

        private void requireSuccess(R<Boolean> response) {
            if (response == null || !response.isSuccess() || !Boolean.TRUE.equals(response.getData())) {
                String message = response == null ? "Remote identity security operation failed" : response.getMsg();
                throw new IllegalStateException(message);
            }
        }
    }

    private static class RemoteAuthUserProvider implements AuthUserProvider {

        private final ObjectProvider<AuthIdentityFeignClient> authIdentityFeignClient;

        RemoteAuthUserProvider(ObjectProvider<AuthIdentityFeignClient> authIdentityFeignClient) {
            this.authIdentityFeignClient = authIdentityFeignClient;
        }

        @Override
        public AuthUserVO getByUsernameForAuth(String username) {
            AuthUsernameQuery query = new AuthUsernameQuery();
            query.setUsername(username);
            return unwrap(authIdentityFeignClient.getObject().getByUsernameForAuth(query));
        }

        @Override
        public AuthUserVO getByUsernameForAuth(String username, String actorType) {
            AuthUsernameQuery query = new AuthUsernameQuery();
            query.setUsername(username);
            query.setActorType(actorType);
            return unwrap(authIdentityFeignClient.getObject().getByUsernameForAuth(query));
        }

        @Override
        public AuthUserVO getByIdForAuth(Long userId) {
            return unwrap(authIdentityFeignClient.getObject().getByIdForAuth(userId));
        }

        private AuthUserVO unwrap(R<AuthUserVO> response) {
            return response != null && response.isSuccess() ? response.getData() : null;
        }
    }

    private static class RemoteTenantMemberProvider implements TenantMemberProvider {

        private final ObjectProvider<TenantMemberFeignClient> tenantMemberFeignClient;

        RemoteTenantMemberProvider(ObjectProvider<TenantMemberFeignClient> tenantMemberFeignClient) {
            this.tenantMemberFeignClient = tenantMemberFeignClient;
        }

        @Override
        public Long createMemberInOrg(CreateTenantMemberInOrgCommand command) {
            return requireData(tenantMemberFeignClient.getObject().createMemberInOrg(command));
        }

        @Override
        public Long restoreMemberInOrg(io.mango.identity.api.command.RestoreTenantMemberInOrgCommand command) {
            return requireData(tenantMemberFeignClient.getObject().restoreMemberInOrg(command));
        }

        @Override
        public TenantMemberVO getEnabledMember(Long userId, Long tenantId) {
            return unwrap(tenantMemberFeignClient.getObject().getEnabledMember(userId, tenantId));
        }

        @Override
        public List<TenantMemberVO> listEnabledMembers(Long userId) {
            return unwrapList(tenantMemberFeignClient.getObject().listEnabledMembers(userId));
        }

        @Override
        public List<TenantMemberVO> listEnabledMembersByTenant(Long tenantId) {
            return unwrapList(tenantMemberFeignClient.getObject().listEnabledMembersByTenant(tenantId));
        }

        @Override
        public List<TenantMemberVO> listEnabledMembersByOrg(Long tenantId, Long orgId,
                                                              boolean includeDescendants) {
            ListTenantMembersByOrgRequest request = new ListTenantMembersByOrgRequest();
            request.setTenantId(tenantId);
            request.setOrgId(orgId);
            request.setIncludeDescendants(includeDescendants);
            return unwrapList(tenantMemberFeignClient.getObject().listEnabledMembersByOrg(request));
        }

        @Override
        public TenantMemberVO getMember(Long memberId) {
            return unwrap(tenantMemberFeignClient.getObject().getMember(memberId));
        }

        @Override
        public List<TenantMemberOrgRelationVO> listOrgRelations(Long tenantId, Long orgId) {
            return unwrapList(tenantMemberFeignClient.getObject().listOrgRelations(tenantId, orgId));
        }

        @Override
        public List<TenantMemberOrgRelationVO> listUserOrgRelations(Long tenantId, Long userId) {
            return unwrapList(tenantMemberFeignClient.getObject().listUserOrgRelations(tenantId, userId));
        }

        @Override
        public TenantMemberOrgRelationVO getOrgRelation(Long relationId) {
            return unwrap(tenantMemberFeignClient.getObject().getOrgRelation(relationId));
        }

        @Override
        public boolean existsOrgRelation(Long tenantId, Long memberId, Long orgId) {
            TenantMemberOrgExistsQuery query = new TenantMemberOrgExistsQuery();
            query.setTenantId(tenantId);
            query.setMemberId(memberId);
            query.setOrgId(orgId);
            Boolean result = unwrap(tenantMemberFeignClient.getObject().existsOrgRelation(query));
            return Boolean.TRUE.equals(result);
        }

        @Override
        public void addOrgRelation(AddTenantMemberOrgCommand command) {
            requireSuccess(tenantMemberFeignClient.getObject().addOrgRelation(command));
        }

        @Override
        public void updateOrgRelation(UpdateTenantMemberOrgCommand command) {
            requireSuccess(tenantMemberFeignClient.getObject().updateOrgRelation(command));
        }

        @Override
        public void removeOrgRelation(Long relationId) {
            requireSuccess(tenantMemberFeignClient.getObject().removeOrgRelation(relationId));
        }

        @Override
        public long countOtherOrgRelations(Long tenantId, Long memberId, Long excludedRelationId) {
            TenantMemberOrgOtherCountQuery query = new TenantMemberOrgOtherCountQuery();
            query.setTenantId(tenantId);
            query.setMemberId(memberId);
            query.setExcludedRelationId(excludedRelationId);
            Long count = unwrap(tenantMemberFeignClient.getObject().countOtherOrgRelations(query));
            return count == null ? 0L : count;
        }

        @Override
        public List<TenantMemberVO> listMembers(Collection<Long> memberIds) {
            List<Long> ids = memberIds == null ? List.of() : List.copyOf(memberIds);
            ListTenantMembersRequest request = new ListTenantMembersRequest();
            request.setMemberIds(ids);
            return unwrapList(tenantMemberFeignClient.getObject().listMembers(request));
        }

        private <T> T unwrap(R<T> response) {
            return response != null && response.isSuccess() ? response.getData() : null;
        }

        private <T> T requireData(R<T> response) {
            T data = unwrap(response);
            if (data == null) {
                String message = response == null ? "Remote tenant member operation failed" : response.getMsg();
                throw new IllegalStateException(message);
            }
            return data;
        }

        private <T> List<T> unwrapList(R<List<T>> response) {
            List<T> data = unwrap(response);
            return data == null ? List.of() : data;
        }

        private void requireSuccess(R<Boolean> response) {
            if (response == null || !response.isSuccess() || !Boolean.TRUE.equals(response.getData())) {
                String message = response == null ? "Remote tenant member operation failed" : response.getMsg();
                throw new IllegalStateException(message);
            }
        }
    }
}
