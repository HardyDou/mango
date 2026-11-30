# 跨应用令牌方案（B）：令牌带可用应用列表 + 请求头声明当前应用

- 状态：APPROVED（owner 2026-11-30 决策「那就按照 B 进行吧」）
- 归属变更：`mango-docs/designs/2026-11-27-terminal-app-access-requirements.md` 的令牌结构与准入章节（本文为增量设计，冲突时以本文为准）
- 影响模块：mango-auth（签发）、mango-access（校验）、mango-authorization（应用与登录上下文）、mango-ui（前端传参）

## 1. 结论

| 项 | 决策 |
|---|---|
| 令牌是否绑定单个应用 | 否。令牌声明**可用应用列表** `apps`，一个令牌可跨应用使用 |
| 请求如何表达"我当前在哪个应用" | 请求头 `X-Mango-App-Code` |
| 服务端如何信任该头 | 只在 `appCode ∈ token.apps` 时信任，否则 403；不查库 |
| 登录是否仍要 `appCode` | 要，且必填。只用于**准入**（该应用是否允许该账户类型），不写入 `appCode` claim |
| 缺头/空值 | 403 fail closed，**不再兜底 `internal-admin`** |

## 2. 令牌结构

Access token / refresh token 的 claim 统一为：

| claim | 来源 | 说明 |
|---|---|---|
| `sub` | 用户名 | 保持现状 |
| `userId` / `memberId` / `tenantId` / `partyType` / `partyId` / `actorType` | 库值 | 与现状一致 |
| `apps` | 计算得出（见 §4） | **新增**，字符串数组 |
| `appCode` | — | **删除**（原为单值，是跨应用阻塞点） |

`JjwtTokenProvider.generateAccessToken(userId, username, extraClaims)` 的签名不变，`extraClaims` 由 `AuthService` 组装（`mango/mango-platform/mango-authorization/mango-authorization-support/src/main/java/io/mango/authorization/support/token/JjwtTokenProvider.java:75,95`）。

refresh 时用旧令牌 claim 重新计算 `apps`（不信任任何入参），保证应用停用/类型调整在续期时生效。

## 3. 请求契约

### 3.1 请求头

```
X-Mango-App-Code: internal-admin
```

常量已存在：`mango/mango-infra/mango-infra-context/mango-infra-context-api/src/main/java/io/mango/infra/context/api/MangoContextHeaders.java:23`（`APP_CODE = "X-Mango-App-Code"`），无需新增。

### 3.2 校验链

现状：`MangoContextWebFilter` 从**请求头**读 `X-Mango-App-Code` 写入上下文（`mango/mango-infra/mango-infra-web/mango-infra-web-starter/src/main/java/io/mango/infra/web/filter/MangoContextWebFilter.java:44-50`），随后 `AuthFilter` 用**令牌 claim** 重建可信上下文（`mango/mango-platform/mango-access/mango-access-web-starter/src/main/java/io/mango/access/starter/web/filter/AuthFilter.java:95-105,166-178`）。

改造后顺序不变，只把 `/auth/login` 之外的可信上下文来源换成"头 + 令牌"的**交集校验**：

```
1) 解析令牌 → 得到 apps 列表（无令牌/无效 → 401，现状不变）
2) 读 X-Mango-App-Code
3) 头为空 → 403 AUTH_APP_NOT_ALLOWED
4) 头 ∉ apps → 403 AUTH_APP_NOT_ALLOWED（不区分"应用不存在"与"无权访问"）
5) 以头值写入可信上下文 appCode
```

落点：`AuthFilter` 中 `writeSecurityContext(principal)` 之前新增一次断言；`AccessPrincipalVO.appCode` 取头值而非 claim。

### 3.3 例外路径

| 路径 | 处理 |
|---|---|
| `/auth/login`、`/auth/register`、`/auth/refresh`、`/auth/login-institutions` 等 PUBLIC 端点 | 不做头校验（此时还没有令牌，`appCode` 在请求体） |
| 内部服务调用（`InternalCallFilter` 的 HMAC 通道） | 不做该校验，保持现状 |
| 匿名可访问的 PUBLIC 接口 | 不做该校验（无 `apps` 可比对） |

判定方式复用现有 `ApiResourceAccessMode`（`PUBLIC` 跳过、`LOGIN`/`PERMISSION` 强制）。

## 4. `apps` 的计算规则

```
apps = { a.appCode | a.status = 1
                   ∧ ∃ ctx ∈ a.loginContexts: ctx.status = 1 ∧ ctx.actorType = 用户.actorType
                   ∧ (平台级业务跳过租户绑定校验) }
```

实现落点：`mango/mango-platform/mango-authorization/mango-authorization-core/src/main/java/io/mango/authorization/core/service/impl/AuthorizationAppService.java` 新增 `List<String> listAccessibleAppCodes(String actorType)`（内部走 `AppApi.getByCode` 同一套查询，按 `authorization_app` + `authorization_app_login_context` 联查，`login_context` 只有 `actorType` 一列，`realm` 已删除）。

- 无机构主体的账号（`CUSTOMER_USER`）同样适用，不依赖 `tenant_member`。
- 结果排序稳定（`sort asc, appCode asc`），便于测试断言与前端展示。
- 不设数量上限（截断会静默让用户失去某个应用，属缺陷来源；正常账号应用数量在个位数）。

## 5. 错误码

| 码 | 值 | 语义 | 暴露信息 |
|---|---|---|---|
| `AUTH_APP_NOT_ALLOWED` | 1426 | 未声明应用，或该应用不在令牌可用列表内 | 不区分原因，不泄露应用是否存在 |

登录准入沿用 M1 的四个码（1422/1423/1424/1425），不新增。

## 6. 前端改动

| 位置 | 改动 |
|---|---|
| `mango-ui/packages/auth/src/api/*` 的请求封装 | 统一注入 `X-Mango-App-Code`，值取运行时应用配置（`mango-ui/apps/mango-admin-shell/public/runtime-config.json` → `appCode`） |
| `mango-ui/packages/rbac` 等后台应用 | 无感（同上，由封装注入） |
| `mango-ui/apps/mango-site-demo-app` 客户门户 | 注入 `customer-portal` |
| 登录/注册请求体 | 保持带 `appCode`（必填） |

失败处理：`1426` 视为"无权访问该应用"，直接跳登录页或展示无权限页，不重试。

## 7. 兼容与迁移

| 场景 | 处理 |
|---|---|
| 存量令牌（含 `appCode`，无 `apps`） | 视为无 `apps` → 403，用户重新登录即可。上线窗口选择低峰，不做令牌兼容层（仓库规则：不留 fallback） |
| 存量前端（不传 `X-Mango-App-Code`） | 403。**必须与后端同批发布**，否则全站不可用；发布顺序：先发前端（带新头）→ 再发后端 |
| 资源清单 | `customer-portal` 应用与登录上下文改为资源声明（`AUTH_APP` + `loginContexts` requiredField），避免重建库丢失 |
| 数据库 | 本方案不需要新列；`apps` 是运行时计算，不落库 |

## 8. 与方案 C 的关系

C（OIDC 式换票）是在本方案之上的增量：`apps` 保留在"SSO 会话令牌"里，业务令牌由 `appCode` 换得（`aud` 单值）。届时：

- 令牌结构不需要再改（`apps` 依然只表达"能用哪些应用"）
- 只需在签发处多一步"以 `appCode` 过滤成单应用令牌"

因此先做 B 不会返工。

## 9. 安全边界

| 风险 | 缓解 |
|---|---|
| 令牌泄露 | 影响面 = `apps` 内的应用，不是"全部应用" |
| 客户端伪造头 | 头只做"缩小范围"，必须命中 `apps`，无法越权 |
| 权限变更延迟 | 最长一个 access token TTL（现状 30 分钟）后生效；停用应用可等 refresh |
| 存在性探测 | 403 统一码，不区分"应用不存在 / 无权" |
| 头与 token 冲突 | 以头为"当前应用"，但必须在 `apps` 内；`appCode` 不再从 claim 读 |

## 10. 改动清单

| # | 文件 | 改动 |
|---|---|---|
| 1 | `mango/mango-platform/mango-auth/mango-auth-core/src/main/java/io/mango/auth/core/service/impl/AuthService.java` | claim 组装去掉 `appCode`，改放 `apps`（登录、refresh、企微、ticket 五条路径统一走一个 `buildTokenClaims(...)`） |
| 2 | `mango/mango-platform/mango-auth/mango-auth-api/src/main/java/io/mango/auth/api/enums/AuthCode.java` | 新增 `AUTH_APP_NOT_ALLOWED(1426)` |
| 3 | `mango/mango-platform/mango-authorization/mango-authorization-core/src/main/java/io/mango/authorization/core/service/impl/AuthorizationAppService.java` | 新增 `listAccessibleAppCodes(String actorType)` |
| 4 | `mango/mango-platform/mango-authorization/mango-authorization-api/src/main/java/io/mango/authorization/api/AppApi.java` | 暴露上述方法（**只做本地实现**；远程 Feign 形态本期不做，见 §12） |
| 5 | `mango/mango-platform/mango-access/mango-access-web-starter/src/main/java/io/mango/access/starter/web/filter/AuthFilter.java` | `apps` 断言 + `appCode` 取头值；`AccessPrincipalVO.appCode` 来源调整 |
| 6 | `mango/mango-platform/mango-access/mango-access-core/src/main/java/io/mango/access/core/auth/AccessEvaluator.java` | PUBLIC 端点跳过断言（避免匿名接口被 403） |
| 7 | 前端请求封装 | 注入 `X-Mango-App-Code` |
| 8 | 本文 + 需求文档 §3.2/§4/§13 | 同步令牌结构与决策记录 |

## 11. 验收

| # | 用例 | 期望 |
|---|---|---|
| V1 | 同一令牌访问 `apps` 内两个应用（各带对应头） | 均 200 |
| V2 | 令牌访问 `apps` 外应用（头填其它 appCode） | 403 `AUTH_APP_NOT_ALLOWED` |
| V3 | 不带头 | 403 |
| V4 | 头为空串 / 空格 | 403 |
| V5 | 客户令牌（`apps=["customer-portal"]`）访问 `internal-admin` | 403 |
| V6 | 应用停用后，旧令牌带该应用头 | 403（`apps` 计算已排除；未续期时最长延迟一个 TTL） |
| V7 | 账号新增可访问应用，refresh 后 | 新令牌 `apps` 含该应用 |
| V8 | PUBLIC 端点（如 `/auth/login`）不带令牌不带头 | 正常 200 |
| V9 | 存量令牌（无 `apps`） | 403，重新登录可恢复 |

## 12. 明确不做

- 不做令牌兼容层（旧令牌直接失效）
- 不做 header 到 claim 的双写
- 不做"一个请求多个应用"
- 不做跨域会话共享（那是方案 C 的 SSO 部分）
- 不做远程（微服务）形态的 `apps` 计算：`/auth/login` 只由 `mango-platform-app` 托管（`mango-business-app` 用 remote starter 且不托管登录），收益为零
- 不做 `apps` 数量上限与截断保护（截断是静默故障源）
- 不做每请求查库校验替代（那是"不加 `apps`"的另一种实现，成本更高）
