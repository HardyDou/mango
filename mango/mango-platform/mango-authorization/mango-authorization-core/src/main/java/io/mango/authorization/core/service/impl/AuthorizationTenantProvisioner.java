package io.mango.authorization.core.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.mango.authorization.core.entity.MenuEntity;
import io.mango.authorization.core.entity.RoleEntity;
import io.mango.authorization.core.entity.RoleMenuEntity;
import io.mango.authorization.core.mapper.MenuMapper;
import io.mango.authorization.core.mapper.RoleMapper;
import io.mango.authorization.core.mapper.RoleMenuMapper;
import io.mango.authorization.core.service.ITenantAppBindingService;
import io.mango.infra.context.api.MangoContextHolder;
import io.mango.infra.context.api.MangoContextSnapshot;
import io.mango.system.api.tenant.TenantDependencyChecker;
import io.mango.system.api.tenant.TenantProvisionCommand;
import io.mango.system.api.tenant.TenantProvisioner;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * 授权模块租户初始化。
 */
@Component
@Order(200)
@RequiredArgsConstructor
public class AuthorizationTenantProvisioner implements TenantProvisioner, TenantDependencyChecker {

    public static final String DEFAULT_APP_CODE = "internal-admin";
    public static final String DEFAULT_REALM = "INTERNAL";
    public static final String DEFAULT_ACTOR_TYPE = "INTERNAL_USER";
    public static final String TENANT_ADMIN_ROLE = "ROLE_ADMIN";
    public static final String LOGIN_ROLE = "ROLE_LOGIN";
    public static final String ANONYMOUS_ROLE = "ROLE_ANONYMOUS";
    private static final Long PLATFORM_TENANT_ID = 1L;
    private static final int LOGIN_ROLE_SORT = 2;
    private static final int ANONYMOUS_ROLE_SORT = 3;
    private static final Set<Long> TENANT_ADMIN_DEFAULT_MENU_IDS = Set.of(
            1L, 2L, 3L, 8L, 9L, 10L, 15L, 17L, 18L, 20L,
            1500L, 1501L, 1502L, 1503L, 1504L,
            1700L, 1701L, 1702L, 1703L, 1704L,
            2000L, 2001L, 2002L, 2003L, 2004L, 2005L, 2006L, 2007L,
            3000L, 3001L, 3002L, 3003L, 3004L, 3005L,
            9002L, 9003L, 9004L, 10002L, 10003L, 10004L
    );

    private final RoleMapper roleMapper;
    private final MenuMapper menuMapper;
    private final RoleMenuMapper roleMenuMapper;
    private final ITenantAppBindingService tenantAppBindingService;

    @Override
    public void provision(TenantProvisionCommand context) {
        tenantAppBindingService.ensureEnabled(context.getTenantId(), DEFAULT_APP_CODE);
        RoleEntity adminRole = ensureAdminRole(context);
        RoleEntity loginRole = ensureBuiltInRole(context, LOGIN_ROLE, "登录用户", LOGIN_ROLE_SORT,
                "所有已登录用户自动获得的内置默认角色");
        RoleEntity anonymousRole = ensureBuiltInRole(context, ANONYMOUS_ROLE, "匿名用户", ANONYMOUS_ROLE_SORT,
                "未登录访问主体自动获得的内置默认角色");
        grantTemplateRoleMenus(context.getTenantId(), adminRole);
        grantTemplateRoleMenus(context.getTenantId(), loginRole);
        grantTemplateRoleMenus(context.getTenantId(), anonymousRole);
    }

    @Override
    public Optional<String> check(Long tenantId) {
        Long roleCount = roleMapper.selectCount(new LambdaQueryWrapper<RoleEntity>()
                .eq(RoleEntity::getTenantId, tenantId));
        if (roleCount != null && roleCount > 0) {
            return Optional.of("机构已有关联角色/权限数据，不能直接删除");
        }
        Long roleMenuCount = roleMenuMapper.selectCount(new LambdaQueryWrapper<RoleMenuEntity>()
                .eq(RoleMenuEntity::getTenantId, tenantId));
        if (roleMenuCount != null && roleMenuCount > 0) {
            return Optional.of("机构已有关联角色菜单数据，不能直接删除");
        }
        return Optional.empty();
    }

    private RoleEntity ensureAdminRole(TenantProvisionCommand context) {
        RoleEntity role = roleMapper.selectOne(new LambdaQueryWrapper<RoleEntity>()
                .eq(RoleEntity::getTenantId, context.getTenantId())
                .eq(RoleEntity::getAppCode, DEFAULT_APP_CODE)
                .eq(RoleEntity::getRoleCode, TENANT_ADMIN_ROLE)
                .last("LIMIT 1"));
        if (role != null) {
            return role;
        }
        role = new RoleEntity();
        role.setTenantId(context.getTenantId());
        role.setAppCode(DEFAULT_APP_CODE);
        role.setRealm(DEFAULT_REALM);
        role.setActorType(DEFAULT_ACTOR_TYPE);
        role.setRoleCode(TENANT_ADMIN_ROLE);
        role.setRoleName("机构管理员");
        role.setRoleType(1);
        role.setStatus(1);
        role.setSort(1);
        role.setRemark(context.getTenantName() + " 默认机构管理员角色");
        role.setCreateTime(LocalDateTime.now());
        role.setUpdateTime(LocalDateTime.now());
        roleMapper.insert(role);
        return role;
    }

    private RoleEntity ensureBuiltInRole(TenantProvisionCommand context, String roleCode,
                                         String roleName, int sort, String remark) {
        RoleEntity role = roleMapper.selectOne(new LambdaQueryWrapper<RoleEntity>()
                .eq(RoleEntity::getTenantId, context.getTenantId())
                .eq(RoleEntity::getAppCode, DEFAULT_APP_CODE)
                .eq(RoleEntity::getRoleCode, roleCode)
                .last("LIMIT 1"));
        if (role != null) {
            return role;
        }
        role = new RoleEntity();
        role.setTenantId(context.getTenantId());
        role.setAppCode(DEFAULT_APP_CODE);
        role.setRealm(DEFAULT_REALM);
        role.setActorType(DEFAULT_ACTOR_TYPE);
        role.setRoleCode(roleCode);
        role.setRoleName(roleName);
        role.setRoleType(1);
        role.setStatus(1);
        role.setSort(sort);
        role.setRemark(context.getTenantName() + " " + remark);
        role.setCreateTime(LocalDateTime.now());
        role.setUpdateTime(LocalDateTime.now());
        roleMapper.insert(role);
        return role;
    }

    private void grantTemplateRoleMenus(Long tenantId, RoleEntity role) {
        if (PLATFORM_TENANT_ID.equals(tenantId)) {
            return;
        }
        Set<Long> menuIds = templateRoleMenuIds(role.getRoleCode());
        if (menuIds.isEmpty() && TENANT_ADMIN_ROLE.equals(role.getRoleCode())) {
            grantTenantAdminDefaultMenus(tenantId, role.getRoleId());
            return;
        }
        menuIds.forEach(menuId -> ensureRoleMenu(tenantId, role.getRoleId(), menuId));
    }

    private Set<Long> templateRoleMenuIds(String roleCode) {
        MangoContextSnapshot original = MangoContextHolder.get();
        MangoContextHolder.set(original.withTenantId(String.valueOf(PLATFORM_TENANT_ID)));
        try {
            RoleEntity templateRole = roleMapper.selectOne(new LambdaQueryWrapper<RoleEntity>()
                    .eq(RoleEntity::getTenantId, PLATFORM_TENANT_ID)
                    .eq(RoleEntity::getAppCode, DEFAULT_APP_CODE)
                    .eq(RoleEntity::getRoleCode, roleCode)
                    .last("LIMIT 1"));
            if (templateRole == null) {
                return Set.of();
            }
            List<RoleMenuEntity> bindings = roleMenuMapper.selectList(new LambdaQueryWrapper<RoleMenuEntity>()
                    .eq(RoleMenuEntity::getTenantId, PLATFORM_TENANT_ID)
                    .eq(RoleMenuEntity::getRoleId, templateRole.getRoleId()));
            return bindings.stream()
                    .map(RoleMenuEntity::getMenuId)
                    .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        } finally {
            MangoContextHolder.set(original);
        }
    }

    private void grantTenantAdminDefaultMenus(Long tenantId, Long roleId) {
        menuMapper.selectList(new LambdaQueryWrapper<MenuEntity>()
                        .eq(MenuEntity::getAppCode, DEFAULT_APP_CODE)
                        .eq(MenuEntity::getStatus, 1)
                        .eq(MenuEntity::getDelFlag, 0)
                        .in(MenuEntity::getId, TENANT_ADMIN_DEFAULT_MENU_IDS))
                .forEach(menu -> ensureRoleMenu(tenantId, roleId, menu.getMenuId()));
    }

    private void ensureRoleMenu(Long tenantId, Long roleId, Long menuId) {
        Long count = roleMenuMapper.selectCount(new LambdaQueryWrapper<RoleMenuEntity>()
                .eq(RoleMenuEntity::getTenantId, tenantId)
                .eq(RoleMenuEntity::getRoleId, roleId)
                .eq(RoleMenuEntity::getMenuId, menuId));
        if (count != null && count > 0) {
            return;
        }
        RoleMenuEntity roleMenu = new RoleMenuEntity();
        roleMenu.setTenantId(tenantId);
        roleMenu.setRoleId(roleId);
        roleMenu.setMenuId(menuId);
        roleMenuMapper.insert(roleMenu);
    }
}
