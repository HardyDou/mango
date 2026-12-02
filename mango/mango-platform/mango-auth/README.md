# Mango Auth

2026-10-02 能力更新：`/auth/info`、登录和刷新结果中的 `LoginVO` 增加 `departmentNames`，由 Identity 真实组织关系解析当前用户在当前租户所属的全部部门，供管理端部门独立下拉展示。

本次个人中心修改密码 404 修复只新增并启用 Identity 的 `PUT /identity/me/password` 当前用户接口；认证登录、强制改密票据和其它 Auth API 行为不变。前端调用及接口验证记录见 [`@mango/auth` README](../../../mango-ui/packages/auth/README.md) 与 [交付记录](../../../mango-docs/evidence/profile-password-404/standard-delivery-record.md)。

## 1. 概览

`mango-auth` 是 Mango 的认证模块，提供用户名密码登录、登录前机构选择、access token / refresh token 签发、刷新、注销、校验、当前登录用户信息、验证码发送，以及企业微信、钉钉第三方登录编排。

它只生成和校验认证事实，不保存用户主数据，不维护菜单和权限。账号、密码哈希、成员和外部身份绑定来自 `mango-identity`；角色、菜单、权限和授权快照来自 `mango-authorization`；边界入口拦截通常由 `mango-access` 执行。

## 2. 功能清单

| 能力 | 说明 |
|------|------|
| 用户名密码登录 | 校验账号密码、机构成员、用户状态，签发 access token 和 refresh token |
| 登录前机构选择 | 校验用户名密码后返回当前账号可登录的启用机构列表 |
| token 刷新 | 使用 refresh token 换发新的 access token 和 refresh token，并撤销旧 refresh token |
| 退出登录 | 注销当前 token，清理 `MANGO_TOKEN` Cookie |
| token 校验 | 校验 access token 是否有效、未撤销 |
| 当前用户信息 | 返回用户、机构、角色和权限列表 |
| 强制首次改密 | 使用一次性密码重置票据完成首次登录改密并签发正式 token |
| 企业微信登录 | 用企业微信 code 换取外部用户，按已绑定 Mango 用户签发 token |
| 统一第三方登录 | 按 `tenant + app + provider` 管理企业微信、钉钉配置，支持登录、绑定当前账号和绑定已有账号 |
| 企业微信单账号资料刷新 | 自助绑定后按需读取当前成员昵称头像；登录用户可在个人中心手动刷新自己的当前绑定，不启动通讯录同步 |
| 第三方配置安全 | Secret 加密保存、查询只返回 `secretConfigured`，留空更新时保留已有密钥 |
| 验证码入口 | 通过 `CaptchaApi` 发送短信或邮件验证码，登录请求可按路径要求验证码头 |
| 防重放能力 | 支持时间戳、nonce、幂等键和可选签名校验 |
| 远程调用契约 | 微服务可通过 `mango-auth-starter-remote` 使用 `AuthApi` Feign Client |
| 模块诊断专用授权 | `/actuator/mangoModules` 在 permit/internal/IP/通用资源规则前独立校验 header Bearer 和 `diagnostic:read` |

## 3. 后端接入

业务模块只需要使用认证契约时依赖 API 包：

```xml
<dependency>
    <groupId>io.mango.platform.auth</groupId>
    <artifactId>mango-auth-api</artifactId>
</dependency>
```

部署认证服务或单体应用内启用认证 HTTP 接口时依赖 starter：

```xml
<dependency>
    <groupId>io.mango.platform.auth</groupId>
    <artifactId>mango-auth-starter</artifactId>
</dependency>
```

微服务中远程调用认证服务时依赖 remote starter：

```xml
<dependency>
    <groupId>io.mango.platform.auth</groupId>
    <artifactId>mango-auth-starter-remote</artifactId>
</dependency>
```

`mango-auth-starter-remote` 注册的 Feign Client 服务名是 `mango-auth`，路径是 `/auth`。

部署 `mango-auth-starter` 的应用需要具备这些依赖能力：

| 依赖能力 | 用途 |
|----------|------|
| `AuthUserProvider` | 按 `actorType + username` 或 userId 读取认证用户、密码哈希、状态和主体信息 |
| `LoginTenantProvider` | 返回用户可登录机构，登录时解析 `memberId`、`tenantId`、`tenantCode`、`tenantName` |
| `IdentityUserApi` | `/auth/info`、企业微信登录和单账号资料刷新读取用户资料、外部身份绑定 |
| `FileImportApi` / `FileApi` | 将企业微信头像导入 Mango 文件中心，快照更新失败时清理新文件，成功替换后清理旧文件 |
| `ITokenProvider` | 生成、刷新、校验 token，读取 token claim |
| `IAuthorizationProvider` | 加载角色编码和权限编码，写入 `LoginVO` |
| `NoticeApi` | 可选，用于账号登录锁定安全通知；不发送登录成功通知，也不作为第三方登录配置来源 |
| `CaptchaApi` | 验证码发送和登录验证码校验 |
| `SysLoginLogApi` | 可选，记录登录日志 |
| `IpLocationResolver` | 可选，登录日志解析 IP 位置 |
| `IKvStore` | 用于登录失败计数、refresh token replay、防重放 nonce、幂等键，以及第三方 OAuth state/绑定票据的原子一次性消费 |

## 4. 前端接入

管理后台登录页来自 `@mango/auth`，通常由 `@mango/admin-shell` 路由到 `/login`：

```ts
import { LoginView, ProfileView, PasswordView, installMangoAuth } from '@mango/auth';
import '@mango/auth/style.css';
```

前端登录默认值通过 Admin Shell 的 `login` 配置传入，常用字段包括：

| 字段 | 默认行为 |
|------|----------|
| `actorType` | 登录页默认使用 `INTERNAL_USER` |
| `partyType` | 登录页默认使用 `INTERNAL_ORG` |
| `appCode` | 登录页默认使用 `internal-admin` |
| `tenantCode` | 登录页会优先选中匹配机构，常见默认值是 `default` |
| `redirectPath` | 登录成功后跳转路径，未配置时跳转 `/home` |

登录成功后，前端应使用 `Authorization: Bearer <accessToken>` 调用后端接口。后端登录接口也会写入 `MANGO_TOKEN` HttpOnly Cookie，供同域场景使用。Admin Shell 的“退出登录”会先调用 `POST /auth/logout` 完成服务端 token 撤销和 Cookie 清理，再离开当前页面并清理前端会话；不能只清浏览器存储。

## 5. 快速开始

1. 准备 identity 用户，确认 `actorType + username` 可读取到密码哈希、状态和主体信息。
2. 准备用户机构成员，确认 `LoginTenantProvider` 能返回启用的 `tenantId`、`tenantCode` 和 `memberId`。
3. 准备 authorization 应用、角色、菜单权限和成员角色绑定。
4. 部署认证服务时接入 `mango-auth-starter`，并配置 `mango.security.jwt.secret`。
5. 前端先调 `/auth/login-institutions` 获取可登录机构，再调 `/auth/login`。
6. 登录成功后保存 `accessToken`，后续请求带 `Authorization: Bearer <accessToken>`。
7. 调 `/auth/info` 确认返回的用户、角色和权限与授权配置一致。

## 6. 配置说明

最小 JWT 配置：

```yaml
mango:
  security:
    jwt:
      secret: "replace-with-at-least-32-byte-secret"
      access-token-validity: 7200
      refresh-token-validity: 604800
```

Spring Security 放行路径示例：

```yaml
mango:
  auth:
    security:
      permit-paths:
        - /auth/login
        - /auth/login-institutions
        - /auth/refresh
        - /auth/captcha/send
```

验证码和防重放示例：

```yaml
mango:
  captcha:
    required-paths:
      - /auth/login
    ttl: 300
  auth:
    anti-replay:
      app-secrets:
        admin-web: "replace-with-md5-secret-or-base64-public-key"
      allow-fallback: false
```

## 7. YAML 配置字段

| 配置项 | 默认值 | 含义 |
|--------|--------|------|
| `mango.security.jwt.secret` | 无 | JWT HMAC 密钥，`JjwtTokenServiceImpl` 要求 UTF-8 字节长度至少 32 |
| `mango.jwt.secret` | 无 | 历史兼容密钥，仅在 `mango.security.jwt.secret` 为空时使用 |
| `mango.security.jwt.access-token-validity` | `7200` | access token 有效期，单位秒 |
| `mango.security.jwt.refresh-token-validity` | `604800` | refresh token 有效期，单位秒 |
| `mango.auth.security.permit-paths` | 空列表 | Spring Security 层直接匿名放行的 Ant 路径 |
| `mango.captcha.required-paths` | `/login,/register` | `CaptchaConfigService` 判断哪些路径需要验证码 |
| `mango.captcha.ttl` | `300` | 默认验证码有效期，单位秒 |
| `mango.auth.anti-replay.app-secrets` | 空 map | appKey 到 secret 的映射 |
| `mango.auth.anti-replay.default-secret` | 空 | 兜底签名密钥 |
| `mango.auth.anti-replay.allow-fallback` | `false` | 未找到 appKey 时是否允许使用默认密钥 |

## 8. 接口/API 使用

HTTP 接口前缀是 `/auth`。

| 方法 | 路径 | 访问模式 | 用途 |
|------|------|----------|------|
| POST | `/auth/login` | PUBLIC | 用户名密码登录，成功后返回 `LoginVO` 并写入 `MANGO_TOKEN` Cookie |
| POST | `/auth/login-institutions` | PUBLIC | 查询账号可登录机构 |
| POST | `/auth/wecom/login` | PUBLIC | 企业微信 code 登录 |
| GET | `/auth/wecom/login-config?tenantId=...` | PUBLIC | 查询企业微信扫码登录公开配置 |
| GET | `/auth/providers?tenantId=...&appCode=...` | PUBLIC | 查询当前租户应用可用的企业微信、钉钉登录方式 |
| POST | `/auth/providers/authorize` | PUBLIC/LOGIN | 发起登录或绑定当前账号授权，返回厂商授权地址 |
| POST | `/auth/providers/complete` | PUBLIC | 原子消费 state、解析厂商身份，返回登录成功、绑定成功或需要绑定已有账号 |
| POST | `/auth/providers/bind-existing` | PUBLIC | 用一次性绑定票据和已有账号密码完成绑定并登录 |
| GET | `/auth/provider-configs?appCode=...` | `auth:provider-config:view` | 查询当前租户应用 Provider 配置，不返回 Secret |
| POST | `/auth/provider-configs` | `auth:provider-config:edit` | 新建 Provider 配置 |
| PUT | `/auth/provider-configs` | `auth:provider-config:edit` | 更新 Provider 配置；Secret 留空表示保留 |
| POST | `/auth/password/change-required` | PUBLIC | 使用登录返回的一次性票据完成强制改密 |
| POST | `/auth/refresh` | PUBLIC | 使用 refresh token 换发 token |
| POST | `/auth/logout` | LOGIN | 注销 token，清理 Cookie |
| POST | `/auth/validate` | LOGIN | 校验 access token 是否有效 |
| GET | `/auth/info` | LOGIN | 返回当前用户、角色和权限 |
| POST | `/auth/captcha/send` | PUBLIC | 发送短信或邮件验证码 |

`LoginCommand`：

| 字段 | 必填 | 含义 |
|------|------|------|
| `username` | 是 | 用户名 |
| `password` | 是 | 密码 |
| `tenantId` | 与 `tenantCode` 二选一 | 机构 ID |
| `tenantCode` | 与 `tenantId` 二选一 | 机构编码 |
| `actorType` | 否 | 操作者类型，例如 `INTERNAL_USER` |
| `partyType` | 否 | 归属主体类型，例如 `INTERNAL_ORG` |
| `partyId` | 否 | 归属主体 ID |
| `appCode` | 否 | 应用编码，后端默认 `internal-admin` |
| `captchaCode` | 否 | 验证码。当前登录验证码拦截器主要读取请求头 |
| `captchaKey` | 否 | 验证码键。当前登录验证码拦截器主要读取请求头 |

`actorType=INTERNAL_USER`、`partyType=INTERNAL_ORG` 的登录上下文以当前数值 `tenantId` 作为有效 `partyId`，并据此精确匹配主体角色。用户主部门属于 Identity/Org 成员关系，不作为 Auth 的主体 ID；历史账号缺少显式 `partyId` 时 Auth 仍按当前租户回退解析。

需要验证码时，请求头使用：

| 请求头 | 含义 |
|--------|------|
| `X-Captcha-Key` | 验证码 key |
| `X-Captcha-Code` | 用户输入的验证码 |
| `X-Captcha-Type` | 验证码类型，未传时按 `ARITHMETIC` |

防重放请求头：

| 请求头 | 行为 |
|--------|------|
| `X-Request-Timestamp` | 可选；毫秒时间戳，和服务端时间差不能超过 5 分钟 |
| `X-Replay-Nonce` | 可选；存在时不能重复 |
| `X-Idempotency-Key` | 可选；POST、PUT、DELETE 请求存在时做幂等控制 |
| `X-Sign-Algorithm` | 和 `X-App-Key`、`X-Sign` 同时存在时触发签名校验 |
| `X-App-Key` | 签名应用标识 |
| `X-Sign` | 请求签名 |

防重放由 Servlet Filter 在进入 Controller 前处理，并使用可重复读取的请求包装器，因此签名校验读取 JSON 后不会破坏 Controller 的请求体。携带 `X-Idempotency-Key` 时，首次成功的 2xx 响应会被缓存，重复成功请求返回同一响应；正在处理的重复请求返回 409；失败请求会释放处理中标记，允许调用方修正后重试。

Java API 使用 `AuthApi`，本地 starter 由 `AuthController` 实现，remote starter 会注册 Feign Client：

```java
R<LoginVO> response = authApi.login(command);
```

## 9. 返回字段

`LoginVO`：

| 字段 | 含义 |
|------|------|
| `accessToken` | 访问令牌 |
| `tokenType` | 固定为 `Bearer` |
| `expiresIn` | access token 有效期，单位秒 |
| `refreshToken` | 刷新令牌 |
| `userId` | 用户 ID |
| `memberId` | 当前机构成员 ID |
| `username` | 用户名 |
| `nickname` | 昵称 |
| `actorType` | 操作者类型 |
| `partyType` | 归属主体类型 |
| `partyId` | 归属主体 ID |
| `tenantId` | 当前机构 ID |
| `tenantCode` | 当前机构编码 |
| `tenantName` | 当前机构名称 |
| `departmentName` | 当前成员主部门名称；未装配组织能力或未设置主部门时为空 |
| `companyName` | 当前公司名称；默认使用当前机构名称 |
| `appCode` | 应用编码 |
| `roles` | 角色编码列表 |
| `permissions` | 权限编码列表 |

`LoginTenantVO`：

| 字段 | 含义 |
|------|------|
| `tenantId` | 机构 ID |
| `tenantCode` | 机构编码 |
| `tenantName` | 机构名称 |
| `memberId` | 当前账号在机构下的成员 ID |
| `memberName` | 成员显示名称 |
| `memberType` | 成员类型 |

`WecomLoginConfigVO`：

| 字段 | 含义 |
|------|------|
| `channelConfigId` | 通知渠道配置 ID |
| `corpId` | 企业微信 CorpId |
| `agentId` | 企业微信 AgentId |
| `redirectUri` | 扫码登录回调地址 |

## 10. 管理入口

`mango-auth` 声明“系统管理 / 第三方登录”菜单，查看和编辑分别使用 `auth:provider-config:view`、`auth:provider-config:edit`。

相关前端页面来自 `@mango/auth`：

| 页面 | 页面 key 或路由 | 说明 |
|------|-----------------|------|
| 登录页 | `/login`，组件 `LoginView` | 账号密码、机构选择、企业微信登录 |
| 个人中心 | `profile/index`，组件 `ProfileView` | 当前用户资料 |
| 修改密码 | `password/index`，组件 `PasswordView` | 当前用户修改密码 |
| 第三方登录配置 | `auth/provider-config/index`，组件 `ProviderConfigView` | 按租户应用配置企业微信、钉钉 |
| 第三方授权回调 | `/provider-callback`，组件 `ProviderCallbackView` | 处理 OAuth 回调和未绑定账号确认 |

登录日志如果启用了 `SysLoginLogApi`，管理入口在 `mango-system` 的登录日志页面。

## 11. 数据与初始化

`mango-auth-core` 的 `db/migration/auth/V1__init_auth.sql` 创建 `auth_provider_config`，唯一范围是 `tenant_id + app_code + provider`，Secret 只保存加密密文。认证链路还需要这些数据先存在：

| 数据 | 来源模块 | 用途 |
|------|----------|------|
| 用户、密码哈希、用户状态 | `mango-identity` | 登录校验 |
| 可登录机构、成员 ID | `mango-org` / `mango-identity` 提供的 `LoginTenantProvider` | 解析登录机构上下文 |
| 外部身份绑定 | `mango-identity` | 企业微信账号映射到 Mango 用户 |
| 企业微信、钉钉配置 | `mango-auth.auth_provider_config` | 生成授权地址、交换外部身份；与 Notice 配置隔离 |
| 应用、角色、菜单、权限、成员角色绑定 | `mango-authorization` | 登录响应返回 roles 和 permissions |
| 登录日志 | `mango-system` | 可选，记录登录成功或失败 |
| KV 数据 | `mango-infra-kv` | 可选，登录失败计数、token 撤销、防重放和幂等 |

token claim 会写入 `username`、`actorType`、`partyType`、`partyId`、`memberId`、`tenantId`、`tenantCode`、`tenantName`、`appCode`。后续 `mango-access` 和业务服务依赖这些 claim 建立请求上下文。

资源注入：

| 资源类型 | 目标模块 | 声明入口 | 内容 |
|----------|----------|----------|------|
| `MESSAGE_TEMPLATE` | `notice` | `AuthMessageTemplateResourceProvider` | `auth.login.locked` |
| `SYSTEM_DICT` | `system` | `META-INF/mango/resources/auth-common-dict.yml` | `auth_actor_type`（账户类型） |

`auth_actor_type` 预置两组：`INTERNAL_USER`（内部用户）、`CUSTOMER_USER`（客户用户），对应终端应用「允许哪些账户类型登录」的可选值。该声明使用 `sync-mode: SYNC_ONCE`：清单只保证字典存在，之后不再覆盖既有数据，因此业务可以按需通过界面增补账户类型而不会被下次 bootstrap 关掉；从清单移除条目也不会自动清理历史行，需要单独的数据迁移（见 `mango-system` 的 `V6__purge_deprecated_account_type_dicts.sql`）。

通知模板通过 Java `ResourceProvider` 声明，字段契约以 `mango-notice` 的 `MESSAGE_TEMPLATE` 说明为准。密码登录成功不发布通知；失败次数达到限制时仍发布 `auth.login.locked` 安全通知。该事件由 notice 本地或远程 starter 在事务提交后发送，通知失败只记录日志，不阻断认证主流程。

## 12. 问题排查

| 现象 | 排查点 |
|------|--------|
| 启动失败或 token 无法签发 | 检查 `mango.security.jwt.secret` 是否配置，长度是否满足 JJWT 要求 |
| 登录提示机构必选 | `/auth/login` 请求体必须传 `tenantId` 或 `tenantCode` |
| 登录提示机构不可用或无成员 | 检查 `LoginTenantProvider` 是否能返回该用户的启用机构和 `memberId` |
| 登录成功但权限为空 | 检查 authorization 的应用编码、角色、菜单权限和成员角色绑定；默认 `appCode` 是 `internal-admin` |
| `/auth/info` 失败 | 检查 Authorization 请求头是否是 `Bearer <accessToken>`，且 token claim 中有 `memberId` |
| refresh token 重复刷新失败 | 刷新成功后旧 refresh token 会被撤销，客户端必须保存新的 refresh token |
| 企微登录提示未绑定 | 检查 identity 外部身份绑定是否存在 `WECOM + corpId + externalUserId` |
| 企微配置为空 | 检查 notice 中当前机构是否有启用的企业微信登录渠道配置 |
| 登录被验证码拦截返回 428 | 按 `X-Captcha-Key`、`X-Captcha-Code`、`X-Captcha-Type` 补齐请求头，或检查 `mango.captcha.required-paths` |
| 启用验证码后登录页拿不到验证码（`/captcha/graphic` 返回 401） | 该接口没有 `authorization_api_resource` 登记行，未登录时按 `unmatched → LOGIN` 判定被拒。启用 `mango.captcha.required-paths` 前先为它补齐登记行 |
| 防重放返回 401/409 | 检查客户端时间、nonce 是否重复、幂等键是否复用、签名密钥和算法是否匹配 |
| 页面退出后 Cookie 仍存在 | 确认使用 Admin Shell 当前退出入口并实际调用了 `POST /auth/logout`；JavaScript 无法删除 HttpOnly Cookie |
| 探针路径返回 401 | `/actuator/**` 不参与 API 资源声明同步，未放行的探针按 LOGIN 判定；把 `/actuator/health/**` 加入 `mango.auth.security.permit-paths` 或 `mango.access.ip-whitelist`，CIDR 写完整四段（见 [Mango Access](../mango-access/README.md) §7.1） |
| 模块诊断端点一直 401/403 | 只接受精确 GET 和 header `Authorization: Bearer`；token subject 必须含 member/tenant/app，且授权快照含 `diagnostic:read`。query token、`MANGO_TOKEN` cookie、internal call、IP 白名单和 broad permit path 都不能绕过。 |

## 13. 相关文档

- [Mango Access](../mango-access/README.md)
- [Mango Authorization](../mango-authorization/README.md)
- [Mango Identity](../mango-identity/README.md)
- [Mango Captcha](../mango-captcha/README.md)
- [@mango/auth](../../../mango-ui/packages/auth/README.md)
- [能力说明维护规范](../../../mango-pmo/rules/08-capability-docs.md)

## 14. 变更影响记录

- 登录成功通知已移除，密码登录成功只保留登录日志和 token/session 行为；账号因连续失败被临时锁定时仍发送 `auth.login.locked` 安全通知。公开认证 API、返回字段、Cookie 和第三方登录配置不变。
- Auth 历史债务治理将 `AuthApi`、Controller 和 Feign 收敛为同一 10 方法契约，Controller 只负责 HTTP 绑定和请求上下文补充，认证、审计、通知、验证码和企微逻辑归入 Auth Service；生产依赖不再隐式携带 Access Core 或 Authorization Starter。防重放从会破坏请求体的 Interceptor 改为可重复读取的 Filter，并补齐成功缓存、处理中冲突和失败可重试语义。HTTP 路径、合法请求返回结构、token claim、Cookie 名称和既有认证特性保持不变；已证明的签名 JSON 失败、页面假退出和审计成功文案漂移已修复。
- 本次为登录链路新增首次改密票据、密码复杂度校验和失败次数锁定增强。`POST /auth/login` 现在可能返回 `passwordResetRequired=true`、`loginAction=CHANGE_PASSWORD` 和 `passwordResetTicket`，前端据此切换到强制改密弹窗；`POST /auth/password/change-required` 只有在密码校验成功后才会消费 ticket。该变更不改变登录、登出、刷新、企微登录和验证码接口路径。
