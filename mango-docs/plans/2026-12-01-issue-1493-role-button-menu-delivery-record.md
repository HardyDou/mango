# 标准交付记录

> Issue [#1493](https://github.com/HardyDou/mango/issues/1493)：角色管理「分配权限」保存会清空按钮级菜单行。

## 1. 元数据

- 任务 ID：#1493
- 交付模式：STANDARD
- 需求影响：L2 - 授权保存链路会静默删除按钮级授权行，影响角色权限边界
- 方案风险：L2 - 只收窄 `assignMenus` 的删除范围并补前端失败提示，不改变接口契约
- 最终风险：L2
- 工作区决策：CREATE（分支 `fix/1493-role-button-menu`，worktree `/data/work/mango/mango-1493-role-button-menu`）

## 2. 目标与范围

- 目标：保存角色菜单授权时不再删除角色既有的按钮级（`menu_type = 3`）授权行。
- 成功条件：保存后按钮行原样保留；失败（越权/租户隔离）以前端可见提示呈现，不再静默。
- 处理范围：`RoleService.assignMenus` 的删除范围、`role/index.vue` 分配权限失败提示、对应模块集成测试。
- 不处理范围：不把按钮节点纳入可分配集合（会破坏前端「只回显叶子节点」的勾选回显语义），不改 REST 契约、表结构、迁移和菜单声明格式。

## 3. 可观察系统要求

| ID | 参与者或入口 | 输入或前置条件 | 预期行为 | 失败语义 | 验收标准 |
|---|---|---|---|---|---|
| R1 | 管理员，`POST /authorization/roles/menus` | 角色既有目录/页面行与按钮行，请求只带页面 id | 页面行按请求重写，按钮行保留 | 无 | 保存后 `authorization_role_menu` 同时存在请求页面与既有按钮行 |
| R2 | 管理员，同上 | 同上，请求 `menuIds` 为空 | 目录/页面行与按钮行一并清空 | 无 | 保存后 `authorization_role_menu` 无该角色行 |
| R3 | 管理员，同上 | 请求包含不可分配菜单 id | 返回 403「无权分配该菜单权限」，数据不变 | 业务错误可读 | 服务返回 `false`，行数据不变 |
| R4 | 管理员，角色管理页 | 保存失败（403 等） | 页面弹出错误提示，不再只写控制台 | 提示文案取错误消息，缺省「分配角色权限失败」 | 页面 catch 分支调用 `ElMessage.error` |
| R5 | 管理员，`POST /authorization/roles/menus` | 角色既有按钮行，请求不含其父页面 | 该页面下的按钮行随之删除，不产生孤儿授权 | 无 | 保存后该按钮行消失 |

## 4. 技术决定

| ID | 对应要求 | 接口/数据/权限/兼容性决定 | 影响路径 | 回滚方式 |
|---|---|---|---|---|
| D1 | R1、R2、R5 | 只保留父页面仍在本次授权范围内的按钮行（`notIn` 排除）；不改「可分配集合只含目录/页面」的既有口径，避免按钮成为叶子节点后页面回显丢失。仅保留父页面已授权的按钮，避免“取消页面授权后按钮权限仍生效”的只增不减问题 | `RoleService.assignMenus`、新增私有方法 `RoleService.listRetainedButtonMenuIds` | 回退该提交 |
| D2 | R3 | 保持 `assignMenus` 返回 `false`、由 `assignMenusRequired` 转 403 的既有语义，不改错误码 | `RoleService.assignMenusRequired`（未改） | 无需回滚 |
| D3 | R4 | 提示放在页面层，API factory 不展示 UI 消息 | `mango-ui/packages/rbac/src/views/role/index.vue` | 回退该提交 |
| D4 | 全部 | 不新增 Flyway migration（菜单/按钮授权数据不由 migration 维护），不改 `RoleApi` 契约，避免 API 指纹门禁翻新 | 无 | 无需回滚 |

## 5. 实施清单

| ID | 对应决定 | 顺序 | 改动路径 | 完成条件 |
|---|---|---|---|---|
| I1 | D1、D2 | 1 | `mango/mango-platform/mango-authorization/mango-authorization-core/src/main/java/io/mango/authorization/core/service/impl/RoleService.java` | 删除范围排除父页面仍授权的按钮行；按钮菜单查询限定在该角色已授权的菜单 id 内 |
| I2 | D3 | 2 | `mango-ui/packages/rbac/src/views/role/index.vue` | 失败分支弹出 `ElMessage.error` |
| I3 | D1、D2 | 3 | `mango/mango-platform/mango-authorization/mango-authorization-core/src/test/java/io/mango/authorization/core/service/impl/RoleServiceImplIntegrationTest.java` | 新增「保存页面保留按钮行」「撤销父页面删除按钮行」「空集合连按钮行一并清空」三个集成用例 |

## 6. 验收映射与结果

| 要求 ID | 验证方式 | 命令或步骤 | 结果 | 证据 |
|---|---|---|---|---|
| R1、R2、R3、R5 | 模块集成测试（H2 + MyBatis-Plus） | `mvn -B -pl mango-platform/mango-authorization/mango-authorization-core -am test -Dtest='io.mango.authorization.core.**' -Dsurefire.failIfNoSpecifiedTests=false` | PASS（74 tests, 0 failures） | 本地 Maven 输出；`RoleServiceImplIntegrationTest` 新增 3 个用例 |
| R1 | 本地全栈实测（MySQL 8 + 冷启动实例） | 登录 `admin`，`POST /authorization/roles/menus` 传 `ROLE_ADMIN` 的 126 个可分配菜单 id | PASS：保存后 `authorization_role_menu` 仍为 131 行、按钮行 5 条 | 本地实例 `127.0.0.1:18001`，库 `mango_dev_mango_1493_role_button_menu_001` |
| R2 | 本地全栈实测 | 临时角色挂 1 条按钮行 + 其父页面，`POST .../menus` 传 `menuIds: []` | PASS：返回成功，该角色行清空 | 同上（测试角色已清理） |
| R5 | 本地全栈实测 | 临时角色挂父页面与其按钮行，`POST .../menus` 只传另一个页面 id | PASS：父页面与按钮行均被删除 | 同上（测试角色已清理） |
| R3 | 本地全栈实测 | `POST .../menus` 传按钮 id | PASS：`{"code":403,"success":false,"msg":"无权分配该菜单权限"}`，数据不变 | 同上 |
| R1、R2 | 静态检查 | `mvn -B -pl mango-platform/mango-authorization/mango-authorization-core -DskipTests checkstyle:check` | PASS（0 violations） | 本地 Maven 输出 |
| R4 | 前端静态门禁 | `corepack pnpm lint`（mango-ui） | PASS（eslint ratchet） | 本地输出 `eslint PASS {"fatal":0,"errors":158,"warnings":745}` |
| R4 | 前端单测 | `corepack pnpm -F @mango/rbac test` | PASS（4 files, 13 tests） | 本地 vitest 输出 |

## 7. 例外与剩余风险

- 按钮授权仍只能由菜单声明/初始化写入，界面不可勾选（代码中已留 `shortcut:` 注释）。支持界面授予需同时改造前端勾选回显逻辑，另行开 Issue。
- 既有缺口（本次未改，建议另行处理）：前端 `authorizedLeafMenuIds` 只回显叶子，本身有子节点的页面若只有自身被授权，会被下一次保存删掉；删除菜单不级联清理 `authorization_role_menu`；`AppModuleService` 模块解绑只按传入 menuIds 删，不展开其下按钮行。
- 本机为冷 Maven 仓库（无 `1.0.0-SNAPSHOT` 兄弟模块制品），模块级测试必须用 `-am` 在 reactor 内解析依赖；`mvn pmd:check`（需要依赖解析）与 `mvn mango:check`（插件前缀只在完整 reactor 可用）未能本地执行，交由 CI Java gates 覆盖。
- 前端 `corepack pnpm typecheck` 在冷 checkout（workspace 包未 build）下产生 937 条既有诊断、35 个 workspace 失败，与本改动无关；PR 门禁按 affected 范围执行 lint + test，已通过。
- `RoleServiceImplIntegrationTest.assignMenusRejectsButtonPermissionMenu` 保留原断言：按钮 id 直接提交仍被拒绝，符合本次「不扩大可分配集合」的决定。
