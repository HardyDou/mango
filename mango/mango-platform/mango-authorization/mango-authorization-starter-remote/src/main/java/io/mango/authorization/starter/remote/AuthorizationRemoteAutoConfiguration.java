package io.mango.authorization.starter.remote;

import io.mango.authorization.api.AuthorizationQuery;
import io.mango.authorization.api.ISecurityContextProvider;
import io.mango.authorization.api.RoleApi;
import io.mango.authorization.api.RoleBindingApi;
import io.mango.authorization.api.vo.AuthorizationSnapshotVO;
import io.mango.authorization.api.IAuthorizationProvider;
import io.mango.authorization.api.ITokenProvider;
import io.mango.authorization.api.query.LoadUserAuthorizationQuery;
import io.mango.authorization.support.token.JjwtTokenProvider;
import io.mango.common.result.R;
import io.mango.infra.kv.api.IKvStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 授权远程自动配置，启用 Feign 客户端。
 *
 * @author Mango
 */
@AutoConfiguration(beforeName = "io.mango.infra.persistence.starter.PersistenceAutoConfiguration")
@EnableFeignClients(basePackages = "io.mango.authorization.starter.remote")
public class AuthorizationRemoteAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(ISecurityContextProvider.class)
    public ISecurityContextProvider securityContextProvider() {
        return new MangoContextSecurityContextProvider();
    }

    @Bean
    @ConditionalOnMissingBean(RoleApi.class)
    public RoleApi roleApi(RoleFeignClient roleFeignClient) {
        return roleFeignClient;
    }

    @Bean
    @ConditionalOnMissingBean(RoleBindingApi.class)
    public RoleBindingApi roleBindingApi(RoleBindingFeignClient roleBindingFeignClient) {
        return roleBindingFeignClient;
    }

    @Bean
    @ConditionalOnMissingBean(ITokenProvider.class)
    public ITokenProvider tokenProvider(ObjectProvider<IKvStore> kvStoreProvider) {
        return new JjwtTokenProvider(kvStoreProvider.getIfAvailable());
    }

    @Bean
    @ConditionalOnMissingBean(IAuthorizationProvider.class)
    public IAuthorizationProvider authorizationProvider(
            ObjectProvider<AuthorizationFeignClient> authorizationFeignClient) {
        return query -> {
            if (!AuthorizationQuery.SUBJECT_TYPE_TENANT_MEMBER.equals(query.subjectType())) {
                return AuthorizationSnapshotVO.empty();
            }
            LoadUserAuthorizationQuery remoteQuery = new LoadUserAuthorizationQuery();
            remoteQuery.setSubjectId(query.subjectId());
            remoteQuery.setTenantId(query.tenantId());
            remoteQuery.setSystemCode(query.systemCode());
            remoteQuery.setActorType(query.actorType());
            remoteQuery.setPartyType(query.partyType());
            remoteQuery.setPartyId(query.partyId());
            R<AuthorizationSnapshotVO> response = authorizationFeignClient.getObject().loadUserAuthorization(remoteQuery);
            return response != null && response.isSuccess() && response.getData() != null
                    ? response.getData() : AuthorizationSnapshotVO.empty();
        };
    }


    /**
     * 数据权限远程实现：只在接入方存在持久化数据权限扩展点时启用。
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "io.mango.infra.persistence.api.scope.DataScopeProvider")
    static class DataScopeConfiguration {

        @Bean
        @ConditionalOnMissingBean(type = "io.mango.infra.persistence.api.scope.DataScopeProvider")
        public RemoteDataScopeProvider remoteDataScopeProvider(
                ObjectProvider<AuthorizationFeignClient> authorizationFeignClient) {
            return new RemoteDataScopeProvider(authorizationFeignClient);
        }
    }

}
