# 标准交付记录

> Issue [#1515](https://github.com/HardyDou/mango/issues/1515)：API 资源管理端点缺权限校验，任意登录用户可把已登记接口改成匿名访问。

## 1. 元数据

- 任务 ID：#1515
- 交付模式：STANDARD
- 需求影响：L2 - 平台安全缺陷修复，影响面是四个管理端点与全部已登记接口的访问模式
- 方案风险：L1 - 只增加登记声明与一次权限校验，不改接口契约、不加表字段
- 最终风险：L2
- 工作区决策：CREATE（分支 `fix/1515-api-resource-guard`，worktree `/data/work/mango/mango-1515-guard`）

## 2. 目标与范围

- 目标：四个管理端点回到模块 README 已声明的权限语义（`system:api-resource:list` / `system:api-resource:manual`）。
- 成功条件：未登录 401；有权限码的管理员行为不变；缺权限码 403 且不进入服务层；启动后注册表出现 4 行 `PERMISSION` / `FIXED_DECLARATION`。
- 处理范围：`mango-platform/mango-authorization/mango-authorization-starter` 的控制器、登记器、守卫与测试。
- 不处理范围：`ApiResourceController` 的 `register` / `cache/refresh` / `access-decision` 三个内部契约端点（见 §7）；前端按钮可见性；租户级限制。

## 3. 可观察系统要求

| ID | 参与者或入口 | 输入或前置条件 | 预期行为 | 失败语义 | 验收标准 |
|---|---|---|---|---|---|
| R1 | 未登录调用方 | 无 token 调用四个管理端点 | 401 | 返回未认证 | 真机 curl 401 |
| R2 | 有 `system:api-resource:list` 的管理员 | 有效 token 调 `GET /page`、`/filter-options` | 200 且返回数据 | — | 真机 curl 200 |
| R3 | 已登录但缺权限码 | 调用任一管理端点 | 403 `权限不足: <权限码>` | 抛 `BizException` | `ApiResourceAdminGuardTest` |
| R4 | 平台启动 | 应用启动完成 | `authorization_api_resource` 出现 4 行 `PERMISSION` / `FIXED_DECLARATION` | 无 `ApiResourceApi` 时静默跳过 | 真机 SQL |
| R5 | 缺权限的请求 | 命中控制器方法 | 不进入服务层、无副作用 | 403 | `ApiResourceAdminControllerGuardTest` |
| R6 | 运维定位 | 查询注册表来源列 | `source = FIXED_DECLARATION`、`module_name = mango-authorization` | — | 真机 SQL |

## 4. 技术决定

| ID | 对应要求 | 接口/数据/权限/兼容性决定 | 影响路径 | 回滚方式 |
|---|---|---|---|---|
| D1 | R2、R3、R5 | 控制器四个方法首行调用权限校验服务，服务按 `MangoContextHolder` 组装 `AuthorizationQuery` 后向 `IAuthorizationProvider` 询问权限码；失败用 `Require.isTrue(AUTHORIZATION_FORBIDDEN)`；不加租户限制 | `mango-authorization-core/.../service/impl/ApiResourcePermissionService.java`、`mango-authorization-starter/.../controller/ApiResourceAdminController.java` | 回退提交 |
| D2 | R4、R6 | 启动时把四个路径登记为 `PERMISSION` + `FIXED_DECLARATION`（固定声明优先级高于 Controller 扫描），注册表是主闸门，控制器校验是兜底 | `mango-authorization-starter/.../security/ApiResourceAdminResourceRegistrar.java` | 回退提交 |
| D3 | R2 | 权限码复用菜单 `system:api-resource` 的 `apiCodes`（`authorization-common-menu.json:100-101`），不新增权限、不改模板角色 | `authorization-common-menu.json`（未改动） | 不涉及 |
| D4 | R1 | 不新增表字段、不改 Flyway、不改接口路径与出入参；前端调用方式不变 | — | 不涉及 |

## 5. 实施清单

| 编号 | 实施项 | 落点 |
|------|--------|------|
| I1 | 新增权限校验服务（放行 / `*:*` 通配 / 缺码 403 / 无上下文拒绝 / 查询带租户与应用） | `mango-authorization-core/.../service/IApiResourcePermissionService.java`、`.../service/impl/ApiResourcePermissionService.java` |
| I2 | 新增启动登记器，四条 `PERMISSION` 资源 | `security/ApiResourceAdminResourceRegistrar.java` |
| I3 | 控制器四个方法首行接入守卫 | `controller/ApiResourceAdminController.java` |
| I4 | 单测：权限服务 5 例、登记 2 例、控制器不落服务层 1 例 | `mango-authorization-core/src/test/.../service/impl`、`mango-authorization-starter/src/test/...` |

## 6. 验收映射与结果

| 要求 ID | 验证方式 | 结果 |
|---------|----------|------|
| R1 | 真机 `curl -o /dev/null -w %{http_code} http://127.0.0.1:8091/authorization/api-resources/page` | 401 |
| R2 | 真机带 admin token 调 `/authorization/api-resources/page?pageNum=1&pageSize=3` | 200 且返回列表 |
| R3 | `mvn -o -pl mango-platform/mango-authorization/mango-authorization-core test -Dtest=ApiResourcePermissionServiceTest` | 5 例通过 |
| R4 | 真机 SQL：`select http_method,path_pattern,access_mode,permission_code,source from authorization_api_resource where path_pattern like '/authorization/api-resources%'` | 4 行 `PERMISSION` / `system:api-resource:*` / `FIXED_DECLARATION` |
| R5 | `-Dtest=ApiResourceAdminControllerGuardTest` | 1 例通过，`verify(service, never())` |
| R6 | 同上 SQL 的 `source`、`module_name` 列 | `FIXED_DECLARATION`、`mango-authorization` |

模块全量回归：`mvn -o -pl mango-platform/mango-authorization/mango-authorization-core,mango-platform/mango-authorization/mango-authorization-starter test` 全通过；架构门禁 `mango:architecture`（`mode=changed`、`blocking=0`）通过；`checkstyle:check` 0 违规、`pmd:check` 0 违规（config 用 `mango-tools/mango-maven-plugin/src/main/resources/rulesets/java/checkstyle.xml`）。

## 7. 例外与剩余风险

- 无「登录但缺 `system:api-resource:manual`」的真机账号，R3 的拒绝分支以单元测试为证，真机只证明了 401 与管理员 200。
- 同类风险未在本单处理：`ApiResourceController` 的 `POST /authorization/api-resources/register`、`POST /cache/refresh`、`GET /access-decision` 目前是 `CONTROLLER_SCAN` + `LOGIN`，其中 `register` 可提交任意访问模式；建议按 `@InternalAccess` 收紧，并核对 `ApiResourceFeignClient` 与 `InternalCallFeignInterceptor`（`X-Internal-Call` 签名头）的配套。
- `operator_id` 仍恒 0（#1512 已登记为不修），本次不加审计字段，因此「谁改过访问模式」依旧无法追溯。
