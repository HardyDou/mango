package io.mango.auth.core.service;

import io.mango.authorization.api.AppApi;
import io.mango.authorization.api.vo.AppLoginContextVO;
import io.mango.authorization.api.vo.AppVO;
import io.mango.auth.api.enums.AuthCode;
import io.mango.common.result.R;
import io.mango.common.result.Require;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * 登录准入：终端应用只允许其已配置、且处于启用状态的账户类型登录。
 * <p>
 * 判定只读数据库：应用状态与登录上下文来自授权模块，不接受请求入参覆盖。
 * 应用不存在、已停用、未配置任一登录上下文时一律拒绝，不做兜底。
 *
 * @author Mango
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LoginAdmissionService implements ILoginAdmissionService {

    private static final int ENABLED = 1;

    private final ObjectProvider<AppApi> appApiProvider;

    /**
     * 解析应用允许登录的上下文集合。
     *
     * @param appCode 应用编码，必填
     * @return 启用状态的登录上下文；授权模块未随当前应用部署时返回空集合
     */
    @Override
    public List<AppLoginContextVO> resolveContexts(String appCode) {
        Require.notBlank(appCode, AuthCode.AUTH_REQUEST_INVALID, "应用编码不能为空");
        AppApi appApi = appApiProvider.getIfAvailable();
        if (appApi == null) {
            log.warn("授权模块不可用，跳过登录准入校验: appCode={}", appCode);
            return List.of();
        }
        R<AppVO> response = appApi.getByCode(appCode);
        AppVO app = response != null && response.isSuccess() ? response.getData() : null;
        Require.notNull(app, AuthCode.AUTH_APP_NOT_FOUND);
        Require.isTrue(Objects.equals(app.getStatus(), ENABLED), AuthCode.AUTH_APP_DISABLED);
        List<AppLoginContextVO> contexts = enabledContexts(app.getLoginContexts());
        Require.isFalse(contexts.isEmpty(), AuthCode.AUTH_APP_NOT_CONFIGURED);
        return contexts;
    }

    /**
     * 校验账号自身的账户类型是否在应用允许范围内。
     */
    @Override
    public void assertAllowed(List<AppLoginContextVO> contexts, String actorType) {
        if (contexts.isEmpty()) {
            return;
        }
        boolean allowed = contexts.stream()
                .anyMatch(context -> equalsCode(context.getActorType(), actorType));
        Require.isTrue(allowed, AuthCode.AUTH_SUBJECT_TYPE_NOT_ALLOWED);
    }

    /**
     * 应用允许的操作者类型，按上下文排序号排列。
     */
    @Override
    public List<String> accessibleAppCodes(String actorType) {
        if (actorType == null || actorType.isBlank()) {
            return List.of();
        }
        AppApi appApi = appApiProvider.getIfAvailable();
        if (appApi == null) {
            log.warn("授权模块不可用，无法计算可用应用: actorType={}", actorType);
            return List.of();
        }
        R<List<String>> response = appApi.listAccessibleAppCodes(actorType.trim());
        if (response == null || !response.isSuccess() || response.getData() == null) {
            return List.of();
        }
        return response.getData().stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .distinct()
                .toList();
    }

    @Override
    public List<String> allowedActorTypes(List<AppLoginContextVO> contexts) {
        LinkedHashSet<String> actorTypes = new LinkedHashSet<>();
        contexts.forEach(context -> {
            if (context.getActorType() != null && !context.getActorType().isBlank()) {
                actorTypes.add(context.getActorType());
            }
        });
        return new ArrayList<>(actorTypes);
    }

    /**
     * 请求显式指定的操作者类型是否在应用允许范围内。
     */
    @Override
    public boolean permitsActorType(List<AppLoginContextVO> contexts, String actorType) {
        if (contexts.isEmpty()) {
            return true;
        }
        return contexts.stream().anyMatch(context -> equalsCode(context.getActorType(), actorType));
    }

    /**
     * 校验应用允许的登录方式。
     */
    @Override
    public void assertLoginMethod(String appCode, String method) {
        List<String> allowed = valuesOf(requireAppIfDeployed(appCode).getLoginMethods());
        if (allowed.isEmpty()) {
            return;
        }
        Require.isTrue(allowed.stream().anyMatch(value -> value.equalsIgnoreCase(method)),
                AuthCode.AUTH_LOGIN_METHOD_NOT_ALLOWED);
    }

    @Override
    public Long accessTokenTtlSeconds(String appCode) {
        Integer minutes = requireAppIfDeployed(appCode).getAccessTokenTtl();
        return minutes == null ? null : minutes * 60L;
    }

    @Override
    public Long refreshTokenTtlSeconds(String appCode) {
        Integer minutes = requireAppIfDeployed(appCode).getRefreshTokenTtl();
        return minutes == null ? null : minutes * 60L;
    }

    private AppVO requireAppIfDeployed(String appCode) {
        AppApi appApi = appApiProvider.getIfAvailable();
        if (appApi == null || appCode == null || appCode.isBlank()) {
            return new AppVO();
        }
        R<AppVO> response = appApi.getByCode(appCode);
        AppVO app = response != null && response.isSuccess() ? response.getData() : null;
        return app == null ? new AppVO() : app;
    }

    private List<String> valuesOf(List<String> values) {
        if (values == null) {
            return List.of();
        }
        return values.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(item -> !item.isEmpty())
                .toList();
    }

    private List<AppLoginContextVO> enabledContexts(List<AppLoginContextVO> contexts) {
        if (contexts == null) {
            return List.of();
        }
        return contexts.stream()
                .filter(context -> Objects.equals(context.getStatus(), ENABLED))
                .sorted((left, right) -> Integer.compare(sortValue(left), sortValue(right)))
                .toList();
    }

    private int sortValue(AppLoginContextVO context) {
        return context.getSort() == null ? 0 : context.getSort();
    }

    private boolean equalsCode(String expected, String actual) {
        return expected != null && expected.equalsIgnoreCase(actual);
    }
}
