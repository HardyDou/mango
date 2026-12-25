package io.mango.authorization.core.service.impl;

import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import io.mango.authorization.api.AuthorizationQuery;
import io.mango.authorization.api.command.AssignSubjectRolesCommand;
import io.mango.authorization.api.command.BatchRoleAssignmentCommand;
import io.mango.authorization.api.enums.BatchRoleTargetScope;
import io.mango.authorization.api.vo.BatchRoleAssignmentResultVO;
import io.mango.authorization.api.command.RoleCommand;
import io.mango.authorization.api.vo.ButtonDisplayRuleVO;
import io.mango.authorization.api.vo.MenuVO;
import io.mango.authorization.core.entity.MenuEntity;
import io.mango.authorization.core.entity.RoleEntity;
import io.mango.authorization.core.mapper.RoleMapper;
import io.mango.authorization.core.service.IMenuService;
import io.mango.authorization.core.service.ISubjectAuthorityService;
import io.mango.common.exception.BizException;
import io.mango.infra.context.api.MangoContextHolder;
import io.mango.infra.context.api.MangoContextSnapshot;
import io.mango.identity.api.TenantMemberProvider;
import io.mango.identity.api.vo.TenantMemberVO;
import io.mango.infra.persistence.starter.PersistenceMybatisPlusAutoConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

@SpringBootTest(classes = {
        DataSourceAutoConfiguration.class,
        JdbcTemplateAutoConfiguration.class,
        TransactionAutoConfiguration.class,
        MybatisPlusAutoConfiguration.class,
        PersistenceMybatisPlusAutoConfiguration.class,
        RoleServiceImplIntegrationTest.TestConfig.class
})
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:role_service;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.flyway.enabled=false",
        "mango.persistence.mybatis-plus.tenant.enabled=false"
})
@DisplayName("RoleService 集成测试")
class RoleServiceImplIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private RoleMapper roleMapper;

    @Autowired
    private RoleService service;

    @Autowired
    private TenantMemberProvider tenantMemberProvider;

    @BeforeEach
    void setUp() {
        resetSchema();
        reset(tenantMemberProvider);
        MangoContextHolder.set(MangoContextSnapshot.empty().withSecurity(
                1L,
                1001L,
                "1",
                "admin",
                "INTERNAL_USER",
                "INTERNAL_ORG",
                1L,
                "internal-admin"));
    }

    @AfterEach
    void tearDown() {
        MangoContextHolder.clear();
    }

    @Test
    @DisplayName("create should persist role without manually setting tenant id")
    void createPersistsRoleWithoutManuallySettingTenantId() {
        Long roleId = service.create(roleCommand(null, "ROLE_TEST", "Test RoleEntity", 1));
        RoleEntity created = roleMapper.selectById(roleId);

        assertThat(roleId).isNotNull();
        assertThat(created.getRoleCode()).isEqualTo("ROLE_TEST");
        assertThat(created.getTenantId()).isNull();
    }

    @Test
    @DisplayName("update should persist current tenant role through real mapper")
    void updatePersistsCurrentTenantRoleThroughRealMapper() {
        seedRole(10L, 1L, "ROLE_TEST");

        RoleCommand update = roleCommand(10L, "ROLE_TEST_UPDATED", "Updated RoleEntity", 0);
        Boolean updated = service.update(update);
        RoleEntity persisted = roleMapper.selectById(10L);

        assertThat(updated).isTrue();
        assertThat(persisted.getRoleCode()).isEqualTo("ROLE_TEST_UPDATED");
        assertThat(persisted.getRoleName()).isEqualTo("Updated RoleEntity");
        assertThat(persisted.getStatus()).isZero();
    }

    @Test
    @DisplayName("delete should remove role and owned relationships through real mappers")
    void deleteRemovesRoleAndRelationshipsThroughRealMappers() {
        seedRole(10L, 1L, "ROLE_DELETE");
        seedRoleMenu(1L, 1L, 10L, 100L);
        seedSubjectRole(1L, 1L, 1001L, 10L);

        Boolean deleted = service.delete(10L);

        assertThat(deleted).isTrue();
        assertThat(roleMapper.selectById(10L)).isNull();
        assertThat(countRows("authorization_role_menu")).isZero();
        assertThat(countRows("authorization_subject_role")).isZero();
    }

    @Test
    @DisplayName("assignRoles should replace subject role bindings through real mapper")
    void assignRolesReplacesSubjectRoleBindingsThroughRealMapper() {
        seedRole(10L, 1L, "ROLE_OLD");
        seedRole(20L, 1L, "ROLE_NEW_A");
        seedRole(30L, 1L, "ROLE_NEW_B");
        seedSubjectRole(1L, 1L, 1001L, 10L);

        Boolean assigned = service.assignRoles(assignSubjectRolesCommand(1001L, List.of(20L, 30L)));

        assertThat(assigned).isTrue();
        assertThat(subjectRoleIds()).containsExactlyInAnyOrder(20L, 30L);
    }

    @Test
    @DisplayName("批量角色绑定应按租户和成员状态幂等执行并支持解除")
    void batchRoleAssignmentIsTenantScopedIdempotentAndReversible() {
        seedRole(50L, 1L, "internal-admin", "ROLE_BATCH", 1);
        TenantMemberVO enabled = member(1001L, 1L, 1);
        TenantMemberVO disabled = member(1002L, 1L, 0);
        TenantMemberVO otherTenant = member(1003L, 2L, 1);
        when(tenantMemberProvider.listEnabledMembersByTenant(1L))
                .thenReturn(List.of(enabled, disabled, otherTenant));

        BatchRoleAssignmentCommand command = new BatchRoleAssignmentCommand();
        command.setRoleCode("ROLE_BATCH");
        command.setTargetScope(BatchRoleTargetScope.ALL_ENABLED_MEMBERS);

        assertThat(service.previewBatchRoleAssignment(command).getTargetCount()).isEqualTo(1);
        BatchRoleAssignmentResultVO first = service.assignBatchRole(command);
        BatchRoleAssignmentResultVO second = service.assignBatchRole(command);
        BatchRoleAssignmentResultVO rollback = service.unassignBatchRole(command);

        assertThat(first.getCreatedCount()).isEqualTo(1);
        assertThat(first.getExistingCount()).isZero();
        assertThat(second.getCreatedCount()).isZero();
        assertThat(second.getExistingCount()).isEqualTo(1);
        assertThat(rollback.getRemovedCount()).isEqualTo(1);
        assertThat(subjectRoleIds()).isEmpty();
    }

    @Test
    @DisplayName("assignMenus should reject non assignable menu and persist assignable menu")
    void assignMenusRejectsEscalationAndPersistsAssignableMenu() {
        seedRole(10L, 1L, "ROLE_MENU");
        seedMenu(100L, 0L, "system:allowed");
        seedMenu(200L, 999L, "system:orphan");
        seedRoleMenu(1L, 1L, 10L, 999L);

        Boolean rejected = service.assignMenus(10L, List.of(200L));
        Boolean assigned = service.assignMenus(10L, List.of(100L));

        assertThat(rejected).isFalse();
        assertThat(assigned).isTrue();
        assertThat(roleMenuIds()).containsExactly(100L);
    }

    @Test
    @DisplayName("assignMenus should reject button permission menu")
    void assignMenusRejectsButtonPermissionMenu() {
        seedRole(10L, 1L, "ROLE_MENU");
        seedMenu(100L, 0L, "system:allowed", 2);
        seedMenu(101L, 100L, "system:allowed:create", 3);

        Boolean rejected = service.assignMenus(10L, List.of(101L));

        assertThat(rejected).isFalse();
        assertThat(roleMenuIds()).isEmpty();
    }

    @Test
    @DisplayName("assignMenus should keep existing button permission rows")
    void assignMenusKeepsExistingButtonPermissionRows() {
        seedRole(10L, 1L, "ROLE_MENU");
        seedMenu(100L, 0L, "system:allowed", 2);
        seedMenu(101L, 100L, "system:allowed:create", 3);
        seedRoleMenu(1L, 1L, 10L, 100L);
        seedRoleMenu(2L, 1L, 10L, 101L);

        Boolean assigned = service.assignMenus(10L, List.of(100L));

        assertThat(assigned).isTrue();
        assertThat(roleMenuIds()).containsExactly(100L, 101L);
    }

    @Test
    @DisplayName("assignMenus should grant button permission together with its parent page")
    void assignMenusGrantsButtonWithParentPage() {
        seedRole(10L, 1L, "ROLE_MENU");
        seedMenu(100L, 0L, "system:allowed", 2);
        seedMenu(101L, 100L, "system:allowed:create", 3);

        Boolean assigned = service.assignMenus(10L, List.of(100L, 101L));

        assertThat(assigned).isTrue();
        assertThat(roleMenuIds()).containsExactly(100L, 101L);
    }

    @Test
    @DisplayName("assignMenus should keep the already granted parent page when only the button is submitted")
    void assignMenusKeepsGrantedParentPageForButtonOnlyRequest() {
        seedRole(10L, 1L, "ROLE_MENU");
        seedMenu(100L, 0L, "system:allowed", 2);
        seedMenu(101L, 100L, "system:allowed:create", 3);
        seedRoleMenu(1L, 1L, 10L, 100L);

        Boolean assigned = service.assignMenus(10L, List.of(101L));

        assertThat(assigned).isTrue();
        assertThat(roleMenuIds()).containsExactly(100L, 101L);
    }

    @Test
    @DisplayName("assignMenusRequired should reject a button whose parent page is not granted")
    void assignMenusRequiredRejectsButtonWithoutGrantedParentPage() {
        seedRole(10L, 1L, "ROLE_MENU");
        seedMenu(100L, 0L, "system:allowed", 2);
        seedMenu(101L, 100L, "system:allowed:create", 3);

        assertThatThrownBy(() -> service.assignMenusRequired(10L, List.of(101L)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("无权分配该菜单权限");
        assertThat(roleMenuIds()).isEmpty();
    }

    @Test
    @DisplayName("assignMenus should drop button rows whose parent page is revoked")
    void assignMenusDropsButtonRowsOfRevokedParent() {
        seedRole(10L, 1L, "ROLE_MENU");
        seedMenu(100L, 0L, "system:allowed", 2);
        seedMenu(101L, 100L, "system:allowed:create", 3);
        seedMenu(200L, 0L, "system:other", 2);
        seedRoleMenu(1L, 1L, 10L, 100L);
        seedRoleMenu(2L, 1L, 10L, 101L);

        Boolean assigned = service.assignMenus(10L, List.of(200L));

        assertThat(assigned).isTrue();
        assertThat(roleMenuIds()).containsExactly(200L);
    }

    @Test
    @DisplayName("assignMenus with empty menuIds should clear button rows too")
    void assignMenusWithEmptyMenuIdsClearsButtonRows() {
        seedRole(10L, 1L, "ROLE_MENU");
        seedMenu(100L, 0L, "system:allowed", 2);
        seedMenu(101L, 100L, "system:allowed:create", 3);
        seedRoleMenu(1L, 1L, 10L, 100L);
        seedRoleMenu(2L, 1L, 10L, 101L);

        Boolean assigned = service.assignMenus(10L, List.of());

        assertThat(assigned).isTrue();
        assertThat(roleMenuIds()).isEmpty();
    }

    @Test
    @DisplayName("批量角色摘要只返回当前租户当前应用的启用直接角色")
    void getSubjectRolesBatchShouldIsolateTenantAppStatusAndSubjectType() {
        seedRole(10L, 1L, "internal-admin", "ROLE_ALLOWED", 1);
        seedRole(20L, 1L, "other-app", "ROLE_OTHER_APP", 1);
        seedRole(30L, 2L, "internal-admin", "ROLE_OTHER_TENANT", 1);
        seedRole(40L, 1L, "internal-admin", "ROLE_DISABLED", 0);
        seedSubjectRole(1L, 1L, 1001L, "TENANT_MEMBER", "internal-admin", 10L);
        seedSubjectRole(2L, 1L, 1001L, "TENANT_MEMBER", "other-app", 20L);
        seedSubjectRole(3L, 2L, 1001L, "TENANT_MEMBER", "internal-admin", 30L);
        seedSubjectRole(4L, 1L, 1001L, "TENANT_MEMBER", "internal-admin", 40L);
        seedSubjectRole(5L, 1L, 1002L, "IDENTITY_USER", "internal-admin", 10L);

        var summaries = service.getSubjectRolesBatch(List.of(1001L, 1002L));

        assertThat(summaries).hasSize(2);
        assertThat(summaries.get(0).getSubjectId()).isEqualTo(1001L);
        assertThat(summaries.get(0).getRoles()).singleElement()
                .satisfies(role -> assertThat(role.getRoleCode()).isEqualTo("ROLE_ALLOWED"));
        assertThat(summaries.get(1).getSubjectId()).isEqualTo(1002L);
        assertThat(summaries.get(1).getRoles()).isEmpty();
    }

    @Test
    @DisplayName("成员角色查询只返回当前上下文的绑定与启用角色")
    void subjectRoleQueriesShouldMatchCurrentBindingContext() {
        seedRole(10L, 1L, "internal-admin", "ROLE_ALLOWED", 1);
        seedRole(11L, 1L, "internal-admin", "ROLE_DISABLED", 0);
        seedRole(12L, 1L, "internal-admin", "ROLE_OTHER_ACTOR", 1);
        seedRole(13L, 1L, "internal-admin", "ROLE_OTHER_PARTY", 1);
        seedSubjectRole(1L, 1L, 1001L, "TENANT_MEMBER", "internal-admin", 10L);
        seedSubjectRole(2L, 1L, 1001L, "TENANT_MEMBER", "internal-admin", 11L);
        seedSubjectRoleWithContext(3L, 1L, 1001L, "internal-admin", "OTHER_ACTOR", "INTERNAL_ORG", 1L, 12L);
        seedSubjectRoleWithContext(4L, 1L, 1001L, "internal-admin", "INTERNAL_USER", "INTERNAL_ORG", 2L, 13L);

        assertThat(service.getSubjectRoles(1001L)).extracting(role -> role.getRoleCode())
                .containsExactly("ROLE_ALLOWED");
        var summaries = service.getSubjectRolesBatch(List.of(1001L));
        assertThat(summaries).singleElement().satisfies(summary ->
                assertThat(summary.getRoles()).extracting(role -> role.getRoleCode())
                        .containsExactly("ROLE_ALLOWED"));
    }

    private void resetSchema() {
        jdbcTemplate.execute("drop table if exists authorization_subject_role");
        jdbcTemplate.execute("drop table if exists authorization_role_menu");
        jdbcTemplate.execute("drop table if exists authorization_menu");
        jdbcTemplate.execute("drop table if exists authorization_role");
        jdbcTemplate.execute("""
                create table authorization_role (
                    id bigint primary key,
                    tenant_id bigint,
                    app_code varchar(64) not null default 'internal-admin',
                    realm varchar(32) not null default 'INTERNAL',
                    actor_type varchar(32),
                    role_code varchar(100) not null,
                    role_name varchar(50) not null,
                    role_type tinyint not null default 1,
                    status tinyint not null default 1,
                    sort int not null default 0,
                    create_time timestamp not null default current_timestamp,
                    update_time timestamp not null default current_timestamp,
                    remark varchar(500)
                )
                """);
        jdbcTemplate.execute("""
                create table authorization_subject_role (
                    id bigint primary key,
                    tenant_id bigint,
                    subject_id bigint not null,
                    subject_type varchar(32) not null default 'TENANT_MEMBER',
                    app_code varchar(64),
                    realm varchar(32),
                    actor_type varchar(32),
                    party_type varchar(64),
                    party_id bigint,
                    role_id bigint not null
                )
                """);
        jdbcTemplate.execute("""
                create table authorization_role_menu (
                    id bigint primary key,
                    tenant_id bigint,
                    role_id bigint not null,
                    menu_id bigint not null
                )
                """);
        jdbcTemplate.execute("""
                create table authorization_menu (
                    id bigint primary key,
                    tenant_id bigint not null default 1,
                    app_code varchar(64) not null default 'internal-admin',
                    module_code varchar(64),
                    parent_id bigint not null default 0,
                    menu_type tinyint not null default 2,
                    menu_name varchar(100) not null,
                    menu_code varchar(128),
                    path varchar(255),
                    icon varchar(64),
                    sort int not null default 0,
                    status tinyint not null default 1,
                    visible tinyint not null default 1,
                    component varchar(255),
                    keep_alive tinyint not null default 0,
                    embedded tinyint not null default 0,
                    redirect varchar(255),
                    permissions varchar(512),
                    api_codes varchar(2000),
                    button_type varchar(32),
                    button_display_rule varchar(512),
                    create_by varchar(64),
                    update_by varchar(64),
                    create_time timestamp default current_timestamp,
                    update_time timestamp default current_timestamp,
                    remark varchar(500),
                    del_flag tinyint not null default 0
                )
                """);
        AuthorizationTestSchema.ensureCanonicalColumns(jdbcTemplate);
    }

    private RoleCommand roleCommand(Long roleId, String roleCode, String roleName, Integer status) {
        RoleCommand command = new RoleCommand();
        command.setRoleId(roleId);
        command.setAppCode("internal-admin");
        command.setActorType("INTERNAL_USER");
        command.setRoleCode(roleCode);
        command.setRoleName(roleName);
        command.setRoleType(1);
        command.setStatus(status);
        command.setSort(1);
        return command;
    }

    private AssignSubjectRolesCommand assignSubjectRolesCommand(Long subjectId, List<Long> roleIds) {
        AssignSubjectRolesCommand command = new AssignSubjectRolesCommand();
        command.setSubjectId(subjectId);
        command.setAppCode("internal-admin");
        command.setActorType("INTERNAL_USER");
        command.setPartyType("INTERNAL_ORG");
        command.setPartyId(1L);
        command.setRoleIds(roleIds);
        return command;
    }

    private void seedRole(Long roleId, Long tenantId, String roleCode) {
        seedRole(roleId, tenantId, "internal-admin", roleCode, 1);
    }

    private void seedRole(Long roleId, Long tenantId, String appCode, String roleCode, Integer status) {
        jdbcTemplate.update("""
                        insert into authorization_role
                        (id, tenant_id, app_code, realm, actor_type, role_code, role_name, status)
                        values (?, ?, ?, 'INTERNAL', 'INTERNAL_USER', ?, ?, ?)
                        """,
                roleId, tenantId, appCode, roleCode, roleCode, status);
    }

    private void seedSubjectRole(Long id, Long tenantId, Long subjectId, Long roleId) {
        seedSubjectRole(id, tenantId, subjectId, "TENANT_MEMBER", "internal-admin", roleId);
    }

    private void seedSubjectRole(Long id, Long tenantId, Long subjectId, String subjectType,
                                 String appCode, Long roleId) {
        jdbcTemplate.update("""
                        insert into authorization_subject_role
                        (id, tenant_id, subject_id, subject_type, app_code, realm, actor_type, party_type, party_id, role_id)
                        values (?, ?, ?, ?, ?, 'INTERNAL', 'INTERNAL_USER', 'INTERNAL_ORG', 1, ?)
                        """,
                id, tenantId, subjectId, subjectType, appCode, roleId);
    }

    private void seedSubjectRoleWithContext(Long id, Long tenantId, Long subjectId, String appCode,
                                             String actorType, String partyType, Long partyId, Long roleId) {
        jdbcTemplate.update("""
                        insert into authorization_subject_role
                        (id, tenant_id, subject_id, subject_type, app_code, realm, actor_type, party_type, party_id, role_id)
                        values (?, ?, ?, 'TENANT_MEMBER', ?, 'INTERNAL', ?, ?, ?, ?)
                        """,
                id, tenantId, subjectId, appCode, actorType, partyType, partyId, roleId);
    }

    private void seedRoleMenu(Long id, Long tenantId, Long roleId, Long menuId) {
        jdbcTemplate.update("""
                        insert into authorization_role_menu (id, tenant_id, role_id, menu_id)
                        values (?, ?, ?, ?)
                        """,
                id, tenantId, roleId, menuId);
    }

    private void seedMenu(Long menuId, Long parentId, String menuCode) {
        seedMenu(menuId, parentId, menuCode, 2);
    }

    private void seedMenu(Long menuId, Long parentId, String menuCode, Integer menuType) {
        jdbcTemplate.update("""
                        insert into authorization_menu
                        (id, tenant_id, app_code, parent_id, menu_type, menu_name, menu_code, status, sort, del_flag)
                        values (?, 1, 'internal-admin', ?, ?, ?, ?, 1, 1, 0)
                        """,
                menuId, parentId, menuType, menuCode, menuCode);
    }

    private List<Long> subjectRoleIds() {
        return jdbcTemplate.queryForList(
                "select role_id from authorization_subject_role order by role_id",
                Long.class);
    }

    private List<Long> roleMenuIds() {
        return jdbcTemplate.queryForList(
                "select menu_id from authorization_role_menu order by menu_id",
                Long.class);
    }

    private Long countRows(String tableName) {
        return jdbcTemplate.queryForObject("select count(*) from " + tableName, Long.class);
    }

    @Configuration
    @MapperScan(basePackageClasses = RoleMapper.class)
    @Import(RoleService.class)
    static class TestConfig {

        @Bean
        IMenuService menuService() {
            return new TreeOnlyMenuService();
        }

        @Bean
        TenantMemberProvider tenantMemberProvider() {
            return mock(TenantMemberProvider.class);
        }

        @Bean
        ISubjectAuthorityService subjectAuthorityService() {
            return new AllPermissionSubjectAuthorityService();
        }
    }

    private TenantMemberVO member(Long memberId, Long tenantId, Integer status) {
        TenantMemberVO member = new TenantMemberVO();
        member.setMemberId(memberId);
        member.setTenantId(tenantId);
        member.setStatus(status);
        member.setMemberNo("IT-1001-" + memberId);
        member.setDisplayName("Issue 1001 member " + memberId);
        return member;
    }

    static class TreeOnlyMenuService implements IMenuService {

        @Override
        public List<MenuVO> listMenus(io.mango.authorization.api.query.MenuTreeQuery query) {
            return List.of();
        }

        @Override
        public List<MenuVO> listUserMenus(io.mango.authorization.api.query.MenuTreeQuery menuQuery,
                                          AuthorizationQuery query) {
            return List.of();
        }

        @Override
        public MenuVO getMenu(Long menuId) {
            return null;
        }

        @Override
        public Void createMenu(io.mango.authorization.api.command.MenuCommand command) {
            return null;
        }

        @Override
        public Void updateMenu(io.mango.authorization.api.command.MenuCommand command) {
            return null;
        }

        @Override
        public Void removeMenu(Long menuId) {
            return null;
        }

        @Override
        public MenuEntity getById(Long menuId) {
            return null;
        }

        @Override
        public List<MenuEntity> listByParentId(Long parentId) {
            return List.of();
        }

        @Override
        public List<MenuVO> buildMenuTree(List<MenuEntity> menus) {
            return List.of();
        }

        @Override
        public Set<String> listAllPermissionCodes() {
            return Set.of();
        }

        @Override
        public boolean addMenu(MenuEntity menu) {
            return false;
        }

        @Override
        public boolean updateMenu(Long menuId, MenuEntity menu) {
            return false;
        }

        @Override
        public boolean deleteMenu(Long menuId) {
            return false;
        }
    }

    static class AllPermissionSubjectAuthorityService implements ISubjectAuthorityService {

        @Override
        public List<String> listSubjectRoles(Long subjectId) {
            return List.of();
        }

        @Override
        public List<String> listSubjectRoles(Long subjectId, String appCode) {
            return List.of();
        }

        @Override
        public List<String> listSubjectRoles(AuthorizationQuery query) {
            return List.of();
        }

        @Override
        public List<String> listSubjectPermissions(Long subjectId) {
            return List.of("*:*");
        }

        @Override
        public List<String> listSubjectPermissions(Long subjectId, String appCode) {
            return List.of("*:*");
        }

        @Override
        public List<String> listSubjectPermissions(AuthorizationQuery query) {
            return List.of("*:*");
        }

        @Override
        public List<ButtonDisplayRuleVO> listSubjectButtonRules(AuthorizationQuery query) {
            return List.of();
        }
    }
}
