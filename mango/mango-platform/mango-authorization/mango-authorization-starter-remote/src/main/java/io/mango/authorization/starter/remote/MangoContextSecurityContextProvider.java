package io.mango.authorization.starter.remote;

import io.mango.authorization.api.ISecurityContextProvider;
import io.mango.authorization.api.vo.SecurityContextVO;
import io.mango.infra.context.api.MangoContextHolder;
import io.mango.infra.context.api.MangoContextSnapshot;

/**
 * 基于 Mango 运行时上下文的安全上下文提供器。
 *
 * <p>微服务拆分后业务应用不启用本地安全链，主体信息由网关注入的
 * {@code X-Mango-*} 请求头还原到 {@link MangoContextHolder}。
 */
public class MangoContextSecurityContextProvider implements ISecurityContextProvider {

    @Override
    public SecurityContextVO currentContext() {
        MangoContextSnapshot context = MangoContextHolder.get();
        if (context == null || context.userId() == null) {
            return SecurityContextVO.anonymous();
        }
        return new SecurityContextVO(
                context.userId(),
                context.memberId(),
                context.tenantId(),
                true,
                context.principalName(),
                context.actorType(),
                context.partyType(),
                context.partyId(),
                context.appCode());
    }
}
