package io.mango.authorization.starter.remote;

import io.mango.authorization.api.AuthorizationQuery;
import io.mango.authorization.api.DataScopeApi;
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
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * 授权远程自动配置，启用 Feign 客户端。
 *
 * <p>数据权限（{@code DataScopeApi}）与安全上下文（{@code ISecurityContextProvider}）
 * 的本地实现不在本模块：前者依赖持久化扩展点、后者依赖运行时上下文，
 * 由接入方应用自行提供。</p>
 *
 * @author Mango
 */
@AutoConfiguration
@EnableFeignClients(basePackages = "io.mango.authorization.starter.remote")
public class AuthorizationRemoteAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(DataScopeApi.class)
    public DataScopeApi dataScopeApi(DataScopeFeignClient dataScopeFeignClient) {
        return dataScopeFeignClient;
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

}
