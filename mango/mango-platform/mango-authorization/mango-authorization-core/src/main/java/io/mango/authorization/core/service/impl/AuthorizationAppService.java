package io.mango.authorization.core.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.mango.authorization.api.enums.AuthorizationCode;
import io.mango.authorization.api.AuthorizationQuery;
import io.mango.authorization.api.command.AppCommand;
import io.mango.authorization.api.command.AppLoginContextCommand;
import io.mango.authorization.api.vo.AppRuntimeDescriptorVO;
import io.mango.authorization.api.vo.AppLoginContextVO;
import io.mango.authorization.api.vo.AppVO;
import io.mango.authorization.core.entity.AuthorizationAppEntity;
import io.mango.authorization.core.entity.AuthorizationAppLoginContextEntity;
import io.mango.authorization.core.mapper.AuthorizationAppLoginContextMapper;
import io.mango.authorization.core.mapper.AuthorizationAppMapper;
import io.mango.authorization.core.service.IAuthorizationAppService;
import io.mango.authorization.core.service.ISubjectAuthorityService;
import io.mango.authorization.core.service.ITenantAppBindingService;
import io.mango.common.result.Require;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 授权应用服务实现。
 * <p>
 * 授权应用基础信息写入 authorization_app。
 */
@Service
@RequiredArgsConstructor(onConstructor_ = @SuppressFBWarnings(
        value = "EI_EXPOSE_REP2",
        justification = "Spring injects managed mapper and service collaborators; copying them is not valid"))
public class AuthorizationAppService implements IAuthorizationAppService {

    private static final String PLATFORM_TENANT_ID = "default";
    private static final int MAX_APP_CODE_LENGTH = 64;

    private final AuthorizationAppMapper authorizationAppMapper;
    private final AuthorizationAppLoginContextMapper loginContextMapper;
    private final ITenantAppBindingService tenantAppBindingService;
    private final ISubjectAuthorityService subjectAuthorityService;

    @Override
    public List<AppVO> listByQuery(Object query) {
        QueryWrapper<AuthorizationAppEntity> wrapper = new QueryWrapper<>();
        wrapper.eq("status", 1)
                .orderByAsc("sort");
        List<AuthorizationAppEntity> apps = authorizationAppMapper.selectList(wrapper);
        Map<String, List<AppLoginContextVO>> contextsByAppCode = listContexts(apps.stream()
                .map(AuthorizationAppEntity::getAppCode)
                .filter(StringUtils::hasText)
                .toList());
        return apps.stream().map(app -> toVO(app, contextsByAppCode.get(app.getAppCode()))).toList();
    }

    @Override
    public List<AppVO> listRuntimeApps(AuthorizationQuery query) {
        if (query == null) {
            return List.of();
        }
        List<AppVO> logicalApps = listByQuery(null).stream()
                .filter(app -> isTenantOpened(query, app))
                .filter(app -> matchesLoginContext(query, app))
                .filter(app -> hasRuntimeAuthority(query, app))
                .toList();
        return logicalApps;
    }

    @Override
    public AppRuntimeDescriptorVO runtimeDescriptor(AuthorizationQuery query, String appCode) {
        AppRuntimeDescriptorVO descriptor = new AppRuntimeDescriptorVO();
        descriptor.setApps(listRuntimeApps(query));
        return descriptor;
    }

    @Override
    public AppVO get(Long appId) {
        Require.notNull(appId, AuthorizationCode.AUTHORIZATION_BUSINESS_ERROR, "应用ID不能为空");
        AuthorizationAppEntity app = authorizationAppMapper.selectById(appId);
        Require.notNull(app, AuthorizationCode.AUTHORIZATION_NOT_FOUND, "应用不存在");
        return toVO(app, listContexts(app.getAppCode()));
    }

    @Override
    public List<String> listAccessibleAppCodes(String actorType) {
        if (!StringUtils.hasText(actorType)) {
            return List.of();
        }
        String normalizedActorType = actorType.trim().toLowerCase(Locale.ROOT);
        List<AuthorizationAppLoginContextEntity> contexts = loginContextMapper.selectList(
                new LambdaQueryWrapper<AuthorizationAppLoginContextEntity>()
                        .eq(AuthorizationAppLoginContextEntity::getStatus, 1)
                        .apply("lower(actor_type) = {0}", normalizedActorType));
        List<Long> appIds = contexts.stream()
                .map(AuthorizationAppLoginContextEntity::getAppId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (appIds.isEmpty()) {
            return List.of();
        }
        return authorizationAppMapper.selectList(new LambdaQueryWrapper<AuthorizationAppEntity>()
                        .in(AuthorizationAppEntity::getId, appIds)
                        .eq(AuthorizationAppEntity::getStatus, 1)
                        .orderByAsc(AuthorizationAppEntity::getSort)
                        .orderByAsc(AuthorizationAppEntity::getAppCode))
                .stream()
                .map(AuthorizationAppEntity::getAppCode)
                .filter(StringUtils::hasText)
                .toList();
    }

    @Override
    public AppVO getByAppCode(String appCode) {
        if (!StringUtils.hasText(appCode)) {
            return null;
        }
        AuthorizationAppEntity app = authorizationAppMapper.selectOne(new LambdaQueryWrapper<AuthorizationAppEntity>()
                .eq(AuthorizationAppEntity::getAppCode, appCode)
                .last("limit 1"));
        if (app == null) {
            return null;
        }
        return toVO(app, listContexts(app.getAppCode()));
    }

    @Override
    public AppVO getRuntimeApp(AuthorizationQuery query, String appCode) {
        AppVO app = getByAppCode(appCode);
        boolean visible = app != null && listRuntimeApps(query).stream()
                .anyMatch(item -> appCode.equals(item.getAppCode()));
        Require.isTrue(visible, AuthorizationCode.AUTHORIZATION_NOT_FOUND,
                "应用运行配置不存在");
        return app;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long upsertBaseline(AppCommand command) {
        Require.notNull(command, AuthorizationCode.AUTHORIZATION_BUSINESS_ERROR, "应用命令不能为空");
        Require.notBlank(command.getAppCode(), AuthorizationCode.AUTHORIZATION_BUSINESS_ERROR, "应用编码不能为空");
        AuthorizationAppEntity app = authorizationAppMapper.selectOne(new LambdaQueryWrapper<AuthorizationAppEntity>()
                .eq(AuthorizationAppEntity::getAppCode, command.getAppCode())
                .last("LIMIT 1"));
        if (app == null) {
            app = toEntity(command);
            beforeCreate(command, app);
            authorizationAppMapper.insert(app);
        } else {
            applyLogicalAppFields(command, app);
            beforeUpdate(command, app);
            authorizationAppMapper.updateById(app);
        }
        saveLoginContexts(app, command.getLoginContexts());
        return app.getAppId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long create(AppCommand command) {
        Require.notNull(command, AuthorizationCode.AUTHORIZATION_BUSINESS_ERROR, "应用命令不能为空");
        AuthorizationAppEntity app = toEntity(command);
        beforeCreate(command, app);
        authorizationAppMapper.insert(app);
        saveLoginContexts(app, command.getLoginContexts());
        return app.getAppId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean update(AppCommand command) {
        Require.notNull(command, AuthorizationCode.AUTHORIZATION_BUSINESS_ERROR, "应用命令不能为空");
        Require.notNull(command.getAppId(), AuthorizationCode.AUTHORIZATION_BUSINESS_ERROR, "应用ID不能为空");
        AuthorizationAppEntity existing = authorizationAppMapper.selectById(command.getAppId());
        Require.notNull(existing, AuthorizationCode.AUTHORIZATION_NOT_FOUND, "应用不存在");
        applyLogicalAppFields(command, existing);
        beforeUpdate(command, existing);
        boolean updated = authorizationAppMapper.updateById(existing) > 0;
        Require.isTrue(updated, AuthorizationCode.AUTHORIZATION_NOT_FOUND, "应用不存在");
        saveLoginContexts(existing, command.getLoginContexts());
        return true;
    }

    private void applyLogicalAppFields(AppCommand command, AuthorizationAppEntity app) {
        app.setAppCode(command.getAppCode());
        app.setAppName(command.getAppName());
        app.setIcon(command.getIcon());
        app.setSort(command.getSort() == null ? Integer.valueOf(0) : command.getSort());
        app.setStatus(command.getStatus() == null ? Integer.valueOf(1) : command.getStatus());
        app.setRemark(command.getRemark());
        app.setLoginMethods(joinValues(command.getLoginMethods()));
        app.setAccessTokenTtl(command.getAccessTokenTtl());
        app.setRefreshTokenTtl(command.getRefreshTokenTtl());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean delete(Long appId) {
        Require.notNull(appId, AuthorizationCode.AUTHORIZATION_BUSINESS_ERROR, "应用ID不能为空");
        Require.isTrue(appId > 0, AuthorizationCode.AUTHORIZATION_BUSINESS_ERROR, "应用ID必须为正数");
        AuthorizationAppEntity app = authorizationAppMapper.selectById(appId);
        Require.notNull(app, AuthorizationCode.AUTHORIZATION_NOT_FOUND, "应用不存在");
        loginContextMapper.delete(new LambdaQueryWrapper<AuthorizationAppLoginContextEntity>()
                .eq(AuthorizationAppLoginContextEntity::getAppId, appId));
        boolean deleted = authorizationAppMapper.deleteById(appId) > 0;
        Require.isTrue(deleted, AuthorizationCode.AUTHORIZATION_NOT_FOUND, "应用不存在");
        return true;
    }
    private AuthorizationAppEntity toEntity(AppCommand source) {
        AuthorizationAppEntity app = new AuthorizationAppEntity();
        app.setAppId(source.getAppId());
        applyLogicalAppFields(source, app);
        if (app.getSort() == null) {
            app.setSort(0);
        }
        if (app.getStatus() == null) {
            app.setStatus(1);
        }
        return app;
    }

    private AppVO toVO(AuthorizationAppEntity app, List<AppLoginContextVO> loginContexts) {
        AppVO vo = new AppVO();
        vo.setAppId(app.getAppId());
        vo.setAppCode(app.getAppCode());
        vo.setAppName(app.getAppName());
        vo.setLoginContexts(loginContexts == null ? new ArrayList<>() : loginContexts);
        vo.setIcon(app.getIcon());
        vo.setSort(app.getSort());
        vo.setStatus(app.getStatus());
        vo.setRemark(app.getRemark());
        vo.setLoginMethods(splitValues(app.getLoginMethods()));
        vo.setAccessTokenTtl(app.getAccessTokenTtl());
        vo.setRefreshTokenTtl(app.getRefreshTokenTtl());
        vo.setCreateTime(app.getCreateTime());
        vo.setUpdateTime(app.getUpdateTime());
        return vo;
    }

    private String joinValues(List<String> values) {
        if (values == null) {
            return null;
        }
        String joined = values.stream()
                .filter(StringUtils::hasText)
                .map(String::trim)
                .distinct()
                .collect(Collectors.joining(","));
        return joined.isEmpty() ? null : joined;
    }

    private List<String> splitValues(String value) {
        if (!StringUtils.hasText(value)) {
            return new ArrayList<>();
        }
        return Arrays.stream(value.split(","))
                .map(String::trim)
                .filter(StringUtils::hasText)
                .collect(Collectors.toCollection(ArrayList::new));
    }

    private String defaultString(String value, String defaultValue) {
        return StringUtils.hasText(value) ? value : defaultValue;
    }

    private boolean isTenantOpened(AuthorizationQuery query, AppVO app) {
        Long tenantId = parseTenantId(query.tenantId());
        if (tenantId == null) {
            // 机构无关账号（如客户账号）没有租户上下文，应用可见性由登录上下文收敛。
            return true;
        }
        if (tenantId == 1L) {
            return true;
        }
        return tenantAppBindingService.isEnabled(tenantId, app.getAppCode());
    }

    private boolean matchesLoginContext(AuthorizationQuery query, AppVO app) {
        if (!StringUtils.hasText(query.actorType())) {
            return true;
        }
        return app.getLoginContexts().stream()
                .filter(context -> Integer.valueOf(1).equals(context.getStatus()))
                .anyMatch(context -> equalsCode(query.actorType(), context.getActorType()));
    }

    private boolean hasRuntimeAuthority(AuthorizationQuery query, AppVO app) {
        if (!StringUtils.hasText(query.tenantId())) {
            // 机构无关账号不参与租户内角色与权限，运行时可见性已在登录上下文与账户类型上收敛。
            return true;
        }
        AuthorizationQuery scopedQuery = query.withSystemCode(app.getAppCode());
        return !subjectAuthorityService.listSubjectRoles(scopedQuery).isEmpty()
                || !subjectAuthorityService.listSubjectPermissions(scopedQuery).isEmpty();
    }

    private boolean equalsCode(String left, String right) {
        if (!StringUtils.hasText(left)) {
            return true;
        }
        return left.equalsIgnoreCase(defaultString(right, ""));
    }

    private Long parseTenantId(String tenantId) {
        if (!StringUtils.hasText(tenantId)) {
            return null;
        }
        try {
            return Long.parseLong(tenantId);
        } catch (NumberFormatException ex) {
            return null;
        }
    }
    private void saveLoginContexts(AuthorizationAppEntity app, List<AppLoginContextCommand> commands) {
        List<AppLoginContextCommand> normalized = normalizeLoginContexts(commands);
        Require.notEmpty(normalized, AuthorizationCode.AUTHORIZATION_BUSINESS_ERROR,
                "应用至少需要一个登录上下文");
        Map<String, AuthorizationAppLoginContextEntity> existingContexts = loginContextMapper.selectList(
                        new LambdaQueryWrapper<AuthorizationAppLoginContextEntity>()
                                .eq(AuthorizationAppLoginContextEntity::getAppId, app.getAppId()))
                .stream()
                .collect(Collectors.toMap(
                        context -> contextKey(context.getActorType()),
                        context -> context,
                        (left, right) -> left));
        List<Long> retainedIds = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();
        for (int i = 0; i < normalized.size(); i++) {
            AppLoginContextCommand command = normalized.get(i);
            AuthorizationAppLoginContextEntity context = existingContexts.get(
                    contextKey(command.getActorType()));
            boolean creating = context == null;
            if (creating) {
                context = new AuthorizationAppLoginContextEntity();
                context.setContextId(command.getContextId());
                context.setTenantId(PLATFORM_TENANT_ID);
                context.setAppId(app.getAppId());
                context.setAppCode(app.getAppCode());
                context.setCreateTime(now);
            }
            context.setActorType(command.getActorType());
            context.setDefaultFlag(command.getDefaultFlag());
            context.setStatus(command.getStatus());
            context.setSort(command.getSort() == null ? Integer.valueOf(i) : command.getSort());
            context.setUpdateTime(now);
            if (creating) {
                loginContextMapper.insert(context);
            } else {
                loginContextMapper.updateById(context);
            }
            retainedIds.add(context.getContextId());
        }
        loginContextMapper.delete(new LambdaQueryWrapper<AuthorizationAppLoginContextEntity>()
                .eq(AuthorizationAppLoginContextEntity::getAppId, app.getAppId())
                .notIn(AuthorizationAppLoginContextEntity::getId, retainedIds));
    }

    private String contextKey(String actorType) {
        return normalizeCode(actorType);
    }

    private List<AppLoginContextCommand> normalizeLoginContexts(List<AppLoginContextCommand> commands) {
        if (commands == null) {
            return new ArrayList<>();
        }
        List<AppLoginContextCommand> normalized = commands.stream()
                .filter(Objects::nonNull)
                .filter(item -> StringUtils.hasText(item.getActorType()))
                .collect(Collectors.collectingAndThen(
                        Collectors.toMap(
                                item -> normalizeCode(item.getActorType()),
                                item -> item,
                                (left, right) -> left),
                        map -> new ArrayList<>(map.values())));
        if (normalized.isEmpty()) {
            return normalized;
        }
        boolean hasDefault = normalized.stream().anyMatch(item -> Integer.valueOf(1).equals(item.getDefaultFlag()));
        for (int i = 0; i < normalized.size(); i++) {
            AppLoginContextCommand item = normalized.get(i);
            item.setActorType(normalizeCode(item.getActorType()));
            item.setStatus(item.getStatus() == null ? Integer.valueOf(1) : item.getStatus());
            item.setSort(item.getSort() == null ? Integer.valueOf(i) : item.getSort());
            item.setDefaultFlag(hasDefault
                    ? (Integer.valueOf(1).equals(item.getDefaultFlag()) ? Integer.valueOf(1) : Integer.valueOf(0))
                    : (i == 0 ? Integer.valueOf(1) : Integer.valueOf(0)));
            if (item.getDefaultFlag() == 1) {
                hasDefault = true;
            }
        }
        boolean defaultAssigned = false;
        for (AppLoginContextCommand item : normalized) {
            if (item.getDefaultFlag() == 1 && !defaultAssigned) {
                defaultAssigned = true;
                continue;
            }
            item.setDefaultFlag(0);
        }
        return normalized;
    }

    private String normalizeCode(String value) {
        return value == null ? null : value.trim().toUpperCase(Locale.ROOT);
    }

    private Map<String, List<AppLoginContextVO>> listContexts(List<String> appCodes) {
        if (appCodes == null || appCodes.isEmpty()) {
            return Map.of();
        }
        List<AuthorizationAppLoginContextEntity> contexts = loginContextMapper.selectList(
                new LambdaQueryWrapper<AuthorizationAppLoginContextEntity>()
                        .in(AuthorizationAppLoginContextEntity::getAppCode, appCodes)
                        .orderByAsc(AuthorizationAppLoginContextEntity::getSort));
        return contexts.stream()
                .map(this::toContextVO)
                .collect(Collectors.groupingBy(AppLoginContextVO::getAppCode));
    }

    private List<AppLoginContextVO> listContexts(String appCode) {
        if (!StringUtils.hasText(appCode)) {
            return new ArrayList<>();
        }
        return loginContextMapper.selectList(new LambdaQueryWrapper<AuthorizationAppLoginContextEntity>()
                        .eq(AuthorizationAppLoginContextEntity::getAppCode, appCode)
                        .orderByAsc(AuthorizationAppLoginContextEntity::getSort))
                .stream()
                .map(this::toContextVO)
                .toList();
    }

    private AppLoginContextVO toContextVO(AuthorizationAppLoginContextEntity context) {
        AppLoginContextVO vo = new AppLoginContextVO();
        vo.setContextId(context.getContextId());
        vo.setAppId(context.getAppId());
        vo.setAppCode(context.getAppCode());
        vo.setActorType(context.getActorType());
        vo.setDefaultFlag(context.getDefaultFlag());
        vo.setStatus(context.getStatus());
        vo.setSort(context.getSort());
        vo.setCreateTime(context.getCreateTime());
        vo.setUpdateTime(context.getUpdateTime());
        return vo;
    }

    private void beforeCreate(AppCommand command, AuthorizationAppEntity entity) {
        LocalDateTime now = LocalDateTime.now();
        entity.setTenantId(PLATFORM_TENANT_ID);
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
    }

    private void beforeUpdate(AppCommand command, AuthorizationAppEntity entity) {
        entity.setUpdateTime(LocalDateTime.now());
    }
}
