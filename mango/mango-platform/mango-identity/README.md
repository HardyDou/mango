# Mango Identity

2026-10-02 能力更新：成员组织关系新增按用户和租户查询全部组织关系的接口 `/identity/tenant-members/user-org-relations`，认证信息会返回 `departmentNames`，供管理端独立展示当前用户所属部门列表；查询继续执行启用成员、租户和组织关系边界。

## 1. 概览

`mango-identity` 是 Mango 的身份事实模块，负责全局账号、租户成员、成员组织关系、认证用户事实和第三方登录身份绑定。它回答“这个账号是谁、在哪个机构下是什么成员、账号状态如何”，不负责 token，也不负责菜单权限。

登录链路中，`mango-auth` 会从 identity 读取账号、密码哈希、状态和成员信息；`mango-authorization` 使用登录得到的 `memberId` 做角色和菜单授权。

## 2. 功能清单

| 能力 | 说明 |
|------|------|
| 全局账号 | 保存 username、password hash、昵称、手机号、邮箱、头像、状态、登录域和主体信息 |
| 租户成员 | 保存账号在某个租户下的 `memberId`，登录和授权都依赖这个成员身份 |
| 成员组织关系 | 维护成员和组织、岗位关系，支持按 USER、ORG、POST、ROLE 解析接收人，并可按用户和租户读取全部所属组织 |
| 认证事实查询 | 为 `mango-auth` 提供 `AuthUserProvider`，以及按用户名和用户 ID 查询认证事实的内部接口 |
| 第三方身份绑定 | 保存企业微信等外部身份和 Mango 用户的绑定关系 |
| 当前用户资料 | 读取和维护昵称、头像、姓名、证件类型、证件号码、认证状态和来源；证件号码只脱敏返回 |
| 当前用户修改密码 | 校验当前密码和统一密码策略后更新当前登录账号，并清理强制改密与临时锁定状态 |
| 联系方式安全变更 | 当前用户使用当前密码和新手机号/邮箱验证码修改联系方式 |
| 当前用户授权管理 | 按当前租户、应用和用户查看绑定，并在密码校验后解绑 |
| 租户初始化 | 新建租户时为创建者补建管理员成员，并尝试绑定 `ROLE_ADMIN` |
| 用户管理接口 | 提供用户分页、详情、新增、编辑、状态、重置密码、批量移除等接口；分页支持按多个组织范围查询、关键词 OR 搜索和排除目标组织已有成员 |
| 组织内原子开户 | 受信 `TenantMemberProvider.createMemberInOrg` 在单事务内创建全局账号、租户成员和成员组织关系，任一步失败整体回滚 |
| 成员生命周期 | 移出租户时保留 `identity_user`、`tenant_member` 和原标识，撤销当前租户角色及全部部门关系；账号可用性查询可识别本特性移出的原成员，并通过受信恢复入口只建立本次选择的部门关系 |
| Workflow 办理人身份批量查询 | `POST /identity/user/info/batch` 按当前租户和有效成员关系批量解析 `userIds`/`usernames`，最多 200 个去重标识；未命中不返回记录 |
| 资源声明 | 通过 Resource Registry 的 `IDENTITY_USER` 和 `ORG_MEMBER_BINDING` 注入 demo/bootstrap 用户和组织成员绑定 |

内部管理用户使用 `actorType=INTERNAL_USER`、`partyType=INTERNAL_ORG` 时，`identity_user.party_id` 表示当前数值租户 ID。部门归属保存在 `tenant_member.primary_org_id` 和 `tenant_member_org`，不能用部门 ID 替代授权主体 ID。

## 3. 后端接入

业务模块只使用身份契约时依赖 API 包：

```xml
<dependency>
    <groupId>io.mango.platform.identity</groupId>
    <artifactId>mango-identity-api</artifactId>
</dependency>
```

部署身份服务或单体启用身份接口时依赖 starter：

```xml
<dependency>
    <groupId>io.mango.platform.identity</groupId>
    <artifactId>mango-identity-starter</artifactId>
</dependency>
```

微服务远程调用身份服务时依赖 remote starter：

```xml
<dependency>
    <groupId>io.mango.platform.identity</groupId>
    <artifactId>mango-identity-starter-remote</artifactId>
</dependency>
```

本地服务需要这些基础能力：

| 依赖 | 用途 |
|------|------|
| `PasswordEncoder` | 创建用户、重置密码和登录校验使用同一密码编码器 |
| `MangoContextHolder` | 管理接口按当前租户和当前用户上下文处理成员数据 |
| `RoleBindingApi` | 移出租户成员前撤销当前租户下的成员角色绑定；业务失败时终止移出 |

## 4. 前端接入

identity 没有独立前端包。用户管理页面通常由 RBAC/系统管理页面调用 identity 后端接口。

前端需要关注两类关系：

| 场景 | 说明 |
|------|------|
| 用户管理页面 | 调用 `/identity/users/**`，按钮权限使用 `system:user:*` |
| 登录页 | 登录前机构来自 `mango-auth` 调用的 `LoginTenantProvider`，底层依赖 `tenant_member` |
| 企业微信登录 | 先通过 identity 外部身份接口绑定 `WECOM + corpId + externalUserId`，再走 `mango-auth` 企微登录 |

## 5. 快速开始

创建一个可登录管理后台用户：

1. 使用 `/identity/users` 创建账号，传入 `username`、密码、昵称、手机号或邮箱，并明确 `actorType`、`partyType`。
2. 确认当前租户生成了启用状态的 `tenant_member`，并拿到 `memberId`。
3. 在 authorization 中给该 `memberId` 绑定角色。
4. 调用 `/auth/login-institutions`，确认能返回该租户。
5. 调用 `/auth/login`，请求体传 `tenantId` 或 `tenantCode`。
6. 调用 `/auth/info`，确认返回的 `memberId`、roles 和 permissions 正确。

Resource Registry 基线注入可用于 demo、样例租户和初始化数据：

| 资源类型 | 关键字段 |
|----------|----------|
| `IDENTITY_USER` | `tenantId`、`username`、`memberId`、`initializedAt`，可声明 `encodedPassword`、`password`、`memberNo`、`displayName`、联系方式和状态。`memberId` 是稳定成员身份；`initializedAt` 是固定初始化时间，同时用于用户、成员加入和 `CREATED` 生命周期事件；该事件 ID 由租户、成员和事件类型稳定派生。正式可移植基线使用已由 `PasswordEncoder` 编码的 `encodedPassword`，确保 BSQL 可重复生成；`password` 仅用于 demo 或运行时初始化并由 handler 编码。两个密码字段不能同时声明。 |
| `ORG_MEMBER_BINDING` | `tenantId`、`orgCode`，并通过 `memberId`、`memberNo` 或 `username` 解析成员；可声明 `targetId`、`postCode`、`primaryOrg`、`leader`。新建关系优先使用正数 `targetId`，未声明时按租户、成员和组织编码稳定派生；已存在的同业务键关系保留数据库中的真实 ID。 |

首次登录改密、密码复杂度、登录失败锁定和锁定时长不在资源声明 handler 中处理，统一由独立身份安全策略能力承接。

绑定企业微信登录身份：

1. 在 auth 中配置当前租户和应用的企业微信登录方式。
2. 调用 `/identity/users/external-identities` 绑定 `provider=WECOM`、`corpId`、`externalUserId` 和 Mango `userId`。
3. 前端调用 `/auth/wecom/login-config` 获取企微扫码配置。
4. 前端拿到企微 code 后调用 `/auth/wecom/login`。

外部身份的 `displayName` 只保存第三方平台实际返回的完整显示名称，不使用 Mango 用户昵称或用户名补值。
可选的 `avatarFileId` 只保存已经导入 Mango 文件中心的头像文件 ID，不保存第三方头像 URL；同步方需要显式
设置 `replaceAvatarFile=true` 才能用本次快照替换或清空已有头像。第三方未返回显示名称时保持为空，当前用户
查询接口返回掩码后的 `externalUserId`，前端只能将它显示为账号尾号辅助信息，不能将其作为账号名称。

Auth 的企业微信自助绑定会按需查询当前成员昵称头像，个人中心也可手动刷新当前登录人的单条 WECOM 绑定。该路径只更新 `displayName` 和 `avatarFileId`，不启动通讯录同步，不修改部门、组织、岗位或角色。成功覆盖快照，失败保留旧快照。

## 6. 配置说明

`mango-identity` 当前没有独立 `@ConfigurationProperties` 前缀。数据库、Flyway、Web、安全和租户上下文配置来自 Mango 通用基础设施。

代码内默认值：

| 项 | 默认值 | 影响 |
|----|--------|------|
| 操作者类型 | `INTERNAL_USER` | 创建用户未传 `actorType` 时使用 |
| 归属主体类型 | `INTERNAL_ORG` | 创建用户未传 `partyType` 时使用 |
| 初始密码 | `Mango@123456` | 创建用户未传 `password` 时会被编码保存 |
| 外部身份默认绑定来源 | `SYNC` | `BindExternalIdentityCommand.bindSource` 为空时使用 |
| 外部身份绑定状态 | `BOUND` | 绑定成功后写入 `bind_status` |
| 租户初始化角色 | `ROLE_ADMIN` | 新建租户时尝试给创建者成员绑定该角色 |
| 租户初始化 appCode | `internal-admin` | 创建者默认授权上下文 |

## 7. 接口/API 使用

HTTP 接口前缀是 `/identity`。

| 方法 | 路径 | 权限 | 用途 |
|------|------|------|------|
| GET | `/identity/me/profile` | LOGIN | 读取当前用户资料，联系方式和证件号码脱敏 |
| PUT | `/identity/me/profile` | LOGIN | 更新当前用户基础资料和实名信息；认证状态、来源只读 |
| PUT | `/identity/me/password` | LOGIN | 校验旧密码和新密码策略后修改当前登录用户密码 |
| POST | `/identity/me/contact-captcha` | LOGIN | 向新手机号或邮箱发送验证码 |
| PUT | `/identity/me/contact` | LOGIN | 使用当前密码和新值验证码修改联系方式 |
| GET | `/identity/me/external-identities` | LOGIN | 查询当前用户在当前应用的第三方授权 |
| DELETE | `/identity/me/external-identities` | LOGIN | 使用当前密码解绑本人授权 |
| GET | `/identity/users/page` | `system:user:list` | 分页查询当前租户可管理成员；`orgIds` 匹配任一组织，`excludeOrgId` 排除目标组织已有成员，`keyword` 对用户名、昵称、手机号和邮箱执行 OR 搜索 |
| GET | `/identity/users/detail` | `system:user:query` | 查询成员详情 |
| POST | `/identity/users` | `system:user:add` | 新增当前租户成员账号 |
| GET | `/identity/users/account-availability` | `system:user:add` | 按 `actorType + username` 返回 `AVAILABLE`、当前租户 `RECOVERABLE` 或通用 `UNAVAILABLE`；恢复候选资料仅返回脱敏联系方式 |
| PUT | `/identity/users` | `system:user:edit` | 修改成员资料和成员状态 |
| DELETE | `/identity/users` | `system:user:delete` | 软移出当前租户成员，保留账号和成员标识，撤销角色及全部部门关系 |
| POST | `/identity/users/delete-batch` | `system:user:delete` | 按相同语义批量软移出当前租户成员；当前用户会被排除 |
| PUT | `/identity/users/status` | `system:user:status` | 启用或禁用当前租户成员身份 |
| PUT | `/identity/users/password/reset` | `system:user:reset-password` | 重置成员账号密码 |
| PUT | `/identity/users/unlock` | `system:user:unlock` | 解锁被临时锁定的成员账号 |
| POST | `/identity/users/external-identities` | `system:user:edit` | 绑定第三方登录身份 |
| DELETE | `/identity/users/external-identities` | `system:user:edit` | 解绑第三方登录身份 |
| GET | `/identity/users/external-identity` | `system:user:query` | 按 provider、corpId、externalUserId 或 userId 查询绑定 |
| GET | `/identity/users/external-identities` | `system:user:query` | 查询用户已绑定外部身份 |
| GET | `/identity/auth/username` | INTERNAL | 认证链路按用户名查询认证事实 |
| GET | `/identity/auth/id` | INTERNAL | 认证链路按用户 ID 查询认证事实 |
| GET | `/identity/user/info/username` | 内部调用 | 按用户名查询身份资料 |
| GET | `/identity/user/info/id` | 内部调用 | 按用户 ID 查询身份资料 |
| POST | `/identity/user/info/batch` | 登录用户 | 按用户 ID 和用户名批量查询当前租户成员身份资料，标识总数最多 200 个 |
| GET | `/identity/user/info/targets` | 内部调用 | 按 USER、ORG、POST、ROLE 解析接收人 |

主要命令对象：

| 对象 | 关键字段 |
|------|----------|
| `CreateIdentityUserCommand` | `username` 必填；可传 `password`、`nickname`、`actorType`、`partyType`、`partyId`、`email`、`phone`、`avatar`、`status`、`remark` |
| `UpdateIdentityUserCommand` | `userId` 必填；可改昵称、归属主体、邮箱、手机号、头像、状态和备注 |
| `UpdateIdentityUserStatusCommand` | `userId`、`status` 必填；不能修改当前登录用户自己的成员状态 |
| `ResetIdentityUserPasswordCommand` | `userId`、`password` 必填，密码长度 6 到 200 |
| `ChangeCurrentUserPasswordCommand` | `oldPassword`、`newPassword` 必填；只作用于当前登录用户，新密码按统一密码策略校验 |
| `BindExternalIdentityCommand` | `userId`、`provider`、`corpId`、`externalUserId` 必填 |
| `IdentityUserPageQuery` | 支持 `username`、`keyword`、`nickname`、`phone`、`email`、`status`、`actorType`、`partyType`、`partyId`、`orgId`、最多 500 个 `orgIds` 和 `excludeOrgId` |
| `CreateTenantMemberInOrgCommand` | 受信组织开户命令；`tenantId`、`orgId`、`username`、主组织/主管标识和操作用户必填，可传岗位、密码、姓名、联系方式、状态和备注 |
| `RestoreTenantMemberInOrgCommand` | 受信恢复命令；按当前租户、`username` 恢复本特性移出的原成员，并只创建指定组织和岗位关系 |

Java API：

| API | 用途 |
|-----|------|
| `IdentityUserApi` | 用户管理、身份资料、接收人解析和外部身份绑定 |
| `AuthIdentityApi` | 认证链路内部身份事实查询 |
| `AuthUserProvider` | 给 `mango-auth` 使用的认证事实 Provider |
| `TenantMemberProvider` | 按用户和租户查询启用成员事实，并为受信 Org 调用提供组织内原子开户和原成员恢复 |

### 7.1 从 Maven 1.0.21 升级到 1.0.22

1.0.22 将身份 API 返回模型统一为 VO。旧业务源码需要做以下替换：

| 1.0.21 | 1.0.22 |
|---|---|
| `IdentityUserInfo` | `IdentityUserInfoVO` |
| `AuthUserInfo` | `AuthUserVO` |
| `TenantMemberInfo` | `TenantMemberVO` |
| `TenantMemberOrgRelationInfo` | `TenantMemberOrgRelationVO` |

`IdentityUserApi.getUserInfo`、`getUserInfoById` 和 `listUserInfosByTarget` 的方法名与业务语义不变，返回泛型改为 `IdentityUserInfoVO`。实现 API、Feign 适配器或测试桩的业务代码需要同步覆盖方法签名。1.0.22 的参数校验约束由 API 接口声明，实现类不要重复或改变约束配置。

完整的依赖、其它模块 API、数据库、验证和部署步骤见 [Mango Maven 1.0.21 到 1.0.22 Java API 升级](../../../mango-docs/guides/operations/maven-1.0.21-to-1.0.22-java-api-upgrade.md)。

## 8. 返回字段

`AuthUserVO` 是登录校验使用的认证事实，包含 userId、username、password hash、nickname、actorType、partyType、partyId、status。

`IdentityUserVO` 是用户管理页面使用的成员视图，包含用户资料、成员状态、租户成员信息、组织岗位关系和外部身份信息。

`LoginTenantProvider` 返回的 `LoginTenantVO` 会被 `mango-auth` 用于登录机构选择，关键字段是 `tenantId`、`tenantCode`、`tenantName`、`memberId`、`memberName`、`memberType`。

`ExternalIdentityBindingVO` 用于第三方登录绑定，关键字段是 `userId`、`appCode`、`provider`、`corpId`、`externalUserId`、`bindStatus`、`bindSource`；当前用户查询会掩码厂商租户标识和外部用户标识。

`CurrentUserProfileVO` 返回姓名、证件类型、脱敏证件号码、认证状态和来源。新用户认证状态默认 `UNVERIFIED`，来源为空；本次不包含认证审核或资料锁定流程。

## 9. 管理入口

identity 的用户管理接口使用这些权限码：

| 权限码 | 用途 |
|--------|------|
| `system:user:list` | 用户列表 |
| `system:user:query` | 用户详情和外部身份查询 |
| `system:user:add` | 新增用户 |
| `system:user:edit` | 编辑用户和外部身份绑定 |
| `system:user:delete` | 删除或批量删除当前租户成员 |
| `system:user:status` | 启停用户成员状态 |
| `system:user:reset-password` | 重置密码 |
| `system:user:unlock` | 解锁被锁定账号 |

菜单和角色授权由 `mango-authorization` 初始化和维护。用户管理页面能否看到、按钮能否点击，取决于当前角色是否拥有这些权限码。

## 10. 数据与初始化

Flyway 路径：

```text
mango-identity-core/src/main/resources/db/migration/identity
```

核心表：

| 表 | 作用 | 关键约束 |
|----|------|----------|
| `identity_user` | 全局账号和认证资料 | `uk_identity_user_actor_username(actor_type, username)` |
| `tenant_member` | 账号在租户下的成员身份 | `uk_tenant_member_tenant_user(tenant_id, user_id)`、`uk_tenant_member_tenant_no(tenant_id, member_no)` |
| `tenant_member_org` | 成员组织岗位关系 | `uk_tenant_member_org_member_org(tenant_id, member_id, org_id)` |
| `tenant_member_lifecycle_log` | 今天起由本特性写入的成员创建、移出和恢复事件 | 按租户、成员和发生时间索引；恢复资格要求存在本特性 `REMOVED` 事件 |
| `identity_external_binding` | 第三方登录身份绑定 | `uk_external_binding_external(tenant_id, app_code, provider, corp_id, external_user_id)` |

初始化入口：

| 入口 | 内容 |
|------|------|
| `V1__init_identity.sql` | 新环境一次性创建 identity 最终态表、索引和约束，只包含 DDL |
| `V2__add_real_name_and_binding_app.sql` | 存量环境增加实名字段和绑定 `app_code`，存量绑定默认回填 `internal-admin` |
| `V3__clear_legacy_wecom_display_name_fallback.sql` | 清理历史自助企微绑定中等于账号昵称的显示名回退值 |
| `V4__add_external_identity_avatar_file.sql` | 为第三方身份绑定增加 Mango 文件头像 ID |
| `V5__tenant_member_lifecycle.sql` | 创建成员生命周期事件表；不回填特性上线前已物理删除或已退出的历史成员 |
| `V6__normalize_internal_org_party_to_tenant.sql` | 将正数值租户下 `INTERNAL_ORG` 用户的错误 `party_id` 归一化为 `tenant_id`；非数值、溢出和其它主体不改动 |
| `V8__user_attendance.sql` | 创建按租户维护成员出勤状态与生效时间窗的 `user_attendance` 表，支持工作流候选人过滤和用户管理页维护 |
| `META-INF/mango/resources/identity-common-domain.yml` | 注册 `IDENTITY`（身份管理）业务域 |
| `META-INF/mango/resources/identity-common-bootstrap.yml` | 默认加载必需的 `admin` 全局账号、租户 1 成员及使用固定关系 ID 的根组织绑定 |
| `IdentityTenantProvisioner` | 新建租户时，如果当前上下文有创建者用户，则补建成员号 `ADMIN-<tenantId>-<userId>` 的机构管理员成员 |

`IdentityTenantProvisioner` 还会查找当前租户 `internal-admin + ROLE_ADMIN` 角色。角色存在时，会把创建者成员绑定到该角色，授权上下文为 `INTERNAL / INTERNAL_USER / INTERNAL_ORG / partyId=tenantId`。

资源注入：

| 资源类型 | 目标模块 | 声明入口 | 内容 |
|----------|----------|----------|------|
| `IDENTITY_USER` | `identity` | `identity-common-bootstrap.yml` | 默认租户的必需管理员账号与成员 |
| `BUSINESS_DOMAIN` | `domain` | `identity-common-domain.yml` | 身份管理业务域 |
| `MESSAGE_TEMPLATE` | `notice` | `IdentityMessageTemplateResourceProvider` | `identity.user.created`、`identity.password.reset`、`auth.wecom.login.bound`、`auth.wecom.login.unbound` |

`META-INF/mango/resources/` 默认加载必需资源，`META-INF/mango/demo/` 仅在 `mango.resource.registry.demo-enabled=true` 时加载演示资源。通知模板通过 Java `ResourceProvider` 声明，字段契约以 `mango-notice` 的 `MESSAGE_TEMPLATE` 说明为准。创建账号、重置密码和企业微信绑定变更只发布 `NoticeSendEvent`，由 notice 本地或远程 starter 在事务提交后发送，通知失败只记录日志，不阻断 identity 主流程。

## 11. 租户边界

| 操作 | 租户行为 |
|------|----------|
| 用户分页和详情 | 按当前 `MangoContextHolder.tenantId()` 查询 `tenant_member` |
| 新增用户 | 写入全局 `identity_user`，同时在当前租户创建 `tenant_member`，成员号为 `USER-<userId>` |
| 删除用户 | 删除当前租户成员、成员组织关系和当前租户成员角色绑定，不删除全局账号 |
| 外部身份绑定 | 按当前租户隔离 |
| 登录 | `mango-auth` 必须把用户解析到启用的 `tenant_member`，后续权限主体使用 `memberId` |

## 12. 问题排查

| 现象 | 排查点 |
|------|--------|
| 登录找不到用户 | 检查 `identity_user` 的 `actor_type + username` |
| 登录提示机构缺失 | 检查该用户在 `tenant_member` 中是否有启用成员 |
| 创建用户后无权限 | identity 只创建账号和成员，还需要 authorization 绑定角色和菜单权限 |
| 删除用户后账号还在 | 删除的是当前租户成员身份，不删除全局 `identity_user` |
| 企微登录提示未绑定 | 检查 `identity_external_binding` 的 `tenant_id`、`provider`、`corp_id`、`external_user_id` |
| 新租户创建者没有管理员权限 | 检查当前租户是否已存在 `internal-admin + ROLE_ADMIN` 角色 |

## 13. 相关文档

- [Mango Auth](../mango-auth/README.md)
- [Mango Authorization](../mango-authorization/README.md)
- [能力说明维护规范](../../../mango-pmo/rules/08-capability-docs.md)
- [Mango 能力地图](../../../mango-docs/capabilities/README.md)

## 资源声明同步模式（#1098）

资源声明的 `sync-mode` 已收敛为 `SYNC_ALWAYS` 和 `SYNC_ONCE`：`AUTO` 映射为 `SYNC_ALWAYS`，`INIT_ONLY`、`MANUAL`、`LOCKED` 映射为 `SYNC_ONCE`。旧值仍可读取并会在启动时输出弃用告警，新声明只写新值。语义与迁移规则见 `mango-resource` README 的 `sync-mode` 章节。

## 用户出勤状态

`/identity/user-attendances/**` 按当前租户成员维护出勤状态（在岗、请假、休假、出差等）和生效时间窗；无有效记录时按在岗处理。工作流节点可通过出勤过滤配置在候选解析、自动派单和亲和匹配时跳过不在岗成员，并可在亲和候选不可用时按节点兜底策略处理。

个人中心提供自助上岗/下岗入口，对应 `POST /identity/user-attendances/clock-in`、`POST /identity/user-attendances/clock-out`、`GET /identity/user-attendances/my-current`、`GET /identity/user-attendances/my-daily`，均为 `LOGIN` 访问模式，只能操作当前登录用户自己的出勤记录。自助操作在 `ON_DUTY` 与 `OFF_DUTY` 之间切换并关闭上一状态区间；请假、休假、出差仍由管理员维护，不能通过自助覆盖。

管理端 `GET /identity/user-attendances/daily` 返回指定日期的全员每日上岗日志，按日期裁剪跨天状态区间并计算时长；管理端接口沿用 `system:user:query` / `system:user:edit` 权限。`my-daily` / `daily` 返回无记录只表示未维护出勤区间，不代表该成员不在岗；前端和调用方不得将加载中、无权限或请求失败渲染为默认正常上班。

保存和更新出勤记录时，服务会在事务内锁定成员行并校验同一成员的时间区间不得重叠，重叠请求返回校验错误；`V9__user_attendance_open_unique.sql` 通过生成列唯一索引保证同一成员最多只有一条未结束记录。
