package io.mango.authorization.starter.remote;

import io.mango.authorization.api.enums.DataScopeMode;
import io.mango.authorization.api.query.EffectiveDataScopeQuery;
import io.mango.authorization.api.vo.EffectiveDataScopeVO;
import io.mango.common.result.R;
import io.mango.infra.context.api.MangoContextHolder;
import io.mango.infra.context.api.MangoContextSnapshot;
import io.mango.infra.persistence.api.scope.DataScopeProvider;
import io.mango.infra.persistence.api.scope.DataScopeRule;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.util.StringUtils;

import java.util.LinkedHashSet;
import java.util.Optional;

/**
 * 远程数据权限提供者：数据权限配置在平台，业务服务按资源编码向平台查询生效范围。
 *
 * <p>适用于业务服务自带数据库、只装配 {@code -starter-remote} 的微服务形态；
 * 单体形态由平台内的本地实现承担，无需启用本实现。</p>
 */
public class RemoteDataScopeProvider implements DataScopeProvider {

    private static final Logger LOG = LoggerFactory.getLogger(RemoteDataScopeProvider.class);

    private final ObjectProvider<AuthorizationFeignClient> clientProvider;

    public RemoteDataScopeProvider(ObjectProvider<AuthorizationFeignClient> clientProvider) {
        this.clientProvider = clientProvider;
    }

    @Override
    public Optional<DataScopeRule> resolve(String resourceCode) {
        AuthorizationFeignClient client = clientProvider.getIfAvailable();
        if (client == null) {
            throw new IllegalStateException(
                    "Data scope resolution requires the platform authorization client; "
                            + "add mango-authorization-starter-remote or configure the data scope explicitly.");
        }
        MangoContextSnapshot context = MangoContextHolder.get();
        EffectiveDataScopeQuery query = new EffectiveDataScopeQuery();
        query.setResourceCode(resourceCode);
        if (context != null && StringUtils.hasText(context.appCode())) {
            query.setAppCode(context.appCode());
        }
        R<EffectiveDataScopeVO> response = client.effective(query);
        if (response == null || !response.isSuccess()) {
            String message = response == null ? "no response" : response.getMsg();
            throw new IllegalStateException("Data scope resolution failed for resource " + resourceCode
                    + ": " + message);
        }
        EffectiveDataScopeVO scope = response.getData();
        if (scope == null || scope.getScopeMode() == null) {
            return Optional.empty();
        }
        return Optional.of(toRule(scope));
    }

    private DataScopeRule toRule(EffectiveDataScopeVO scope) {
        LinkedHashSet<String> values = new LinkedHashSet<>();
        if (scope.getScopeValues() != null) {
            scope.getScopeValues().stream()
                    .filter(StringUtils::hasText)
                    .map(String::trim)
                    .forEach(values::add);
        }
        DataScopeMode scopeMode = scope.getScopeMode();
        boolean selfIncluded = scopeMode == DataScopeMode.SELF || Boolean.TRUE.equals(scope.getSelfIncluded());
        DataScopeRule.Mode mode = switch (scopeMode) {
            case ALL -> DataScopeRule.Mode.ALL;
            case SELF -> DataScopeRule.Mode.SELF;
            case ORG -> DataScopeRule.Mode.ORG;
            case SELF_ORG, SELF_ORG_AND_CHILDREN -> DataScopeRule.Mode.ORG;
        };
        if (mode == DataScopeRule.Mode.ORG && values.isEmpty()) {
            // 平台侧会把「本人组织」展开成具体组织 ID；远程实现拿不到展开结果时明确失败，
            // 不允许静默放行（那会让本人组织范围退化为全量可见）。
            LOG.warn("Data scope {} requires expanded organization ids from the platform, "
                    + "but none were returned; refusing to resolve an empty organization scope.",
                    scope.getResourceCode());
            throw new IllegalStateException("Data scope mode " + scopeMode
                    + " requires organization ids expanded by the platform, none returned for resource "
                    + scope.getResourceCode());
        }
        return new DataScopeRule(mode, values, selfIncluded);
    }
}
