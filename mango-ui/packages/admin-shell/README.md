# @mango/admin-shell

顶部用户区将当前部门列表与头像/昵称个人菜单拆分为两个独立交互区域；部门数据读取登录态的 `departmentNames`，个人菜单继续提供个人中心、修改密码、主题设置和退出登录。

`@mango/admin-shell` 是 Mango 管理后台壳。它负责创建 Vue 应用、安装基础插件、加载登录态、拉取菜单、按菜单挂载本地页面或微前端页面。

## 1. 概览

这个包属于 `admin-shell`。业务后台项目如果要使用 Mango 管理端布局、菜单、登录态、主题和运行时页面加载能力，入口推荐使用 `bootstrapMangoAdminApp()`；`createMangoAdminApp()` 继续作为兼容的底层创建入口。

它不是纯组件库，也不适合官网、营销站点直接复用。

## 2. 功能清单

| 能力             | 入口                                                                                                             |
| ---------------- | ---------------------------------------------------------------------------------------------------------------- |
| 创建管理后台应用 | `createMangoAdminApp()`                                                                                          |
| 安全启动管理后台 | `bootstrapMangoAdminApp()`；诊断 challenge 模式不挂载登录 UI，普通模式创建并挂载应用                             |
| 配置 Shell       | `configureMangoAdminShell()`                                                                                     |
| 读取 Shell 配置  | `getMangoAdminShellOptions()`                                                                                    |
| 创建路由         | `createMangoAdminRouter()`                                                                                       |
| 安装 Shell 插件  | `installShellApp()`                                                                                              |
| 确认取消分类     | `isElementPlusMessageBoxCancellation()`；Shell 创建的外层和运行时内层 App 均将 MessageBox 取消视为正常交互       |
| 运行时兼容       | 配置或安装 Shell 时自动补齐安全的 Web Crypto `randomUUID`，业务入口无需 polyfill                                 |
| 菜单运行时       | `useMenuHost()`                                                                                                  |
| 页面运行时       | `useRuntimeHost()`                                                                                               |
| 运行时配置       | `loadShellRuntimeConfig()`                                                                                       |
| 用户多首页工作台 | 默认首页路由、带 `homeId` 参数的首页路由、授权首页复制、`@mango/home`                                            |
| 首页管理页面     | 平台级首页模板、首页列表和用户首页页面，注册 key 为 `home/templates/index`、`home/list/index`、`home/user/index` |
| store 导出       | `stores` 子入口                                                                                                  |
| 开发中心页面     | `dev-pages`、`dev-base-pages` 等子入口                                                                           |

## 3. 接入方式

安装依赖：

```bash
pnpm add @mango/admin-shell
```

创建管理后台：

```ts
import { createMangoAdminApp } from '@mango/admin-shell';
import '@mango/admin-shell/style.css';

const admin = createMangoAdminApp({
  apiBaseUrl: '/api',
  title: 'Mango Admin',
  features: 'core',
});

admin.mount('#app');
```

注册额外能力页面：

```ts
import { createMangoAdminApp } from '@mango/admin-shell';
import { registerMangoWorkflowAdminPages } from '@mango/workflow/admin-pages';

const admin = createMangoAdminApp({
  featureRegistrars: [registerMangoWorkflowAdminPages],
  features: ['workflow'],
});

admin.mount();
```

## 4. 配置说明

`MangoAdminShellOptions`：

| 字段                        | 默认值           | 含义                                                                                  |
| --------------------------- | ---------------- | ------------------------------------------------------------------------------------- |
| `mountTarget`               | `#app`           | 默认挂载节点。                                                                        |
| `apiBaseUrl`                | `/api`           | `@mango/common` request 基础地址。                                                    |
| `title`                     | `Mango Admin`    | 页面标题。                                                                            |
| `contentMode`               | `runtime-outlet` | 内容渲染方式，支持 `router-view`、`runtime-outlet`。                                  |
| `devCenter.visible`         | 空               | 是否显示开发中心。                                                                    |
| `devCenter.deployEnv`       | 空               | 开发中心运行环境标识。                                                                |
| `devCenter.registrars`      | 空               | 开发中心页面注册函数。                                                                |
| `devCenter.pages`           | 空               | 开发中心页面列表函数。                                                                |
| `login`                     | 空               | 登录页配置；默认传给 `@mango/auth`，也可用 `login.component` 替换 `/login` 页面组件。 |
| `modules`                   | 空               | 模块运行时配置，结构来自 `@mango/app-runtime`。                                       |
| `localApps`                 | 空               | 本地应用配置。                                                                        |
| `features`                  | `core`           | 内置能力开关。                                                                        |
| `featureRegistrars`         | 空               | 额外能力注册函数，可注册页面并返回首页小组件。                                        |
| `widgets`                   | 空               | 宿主直接传入的首页业务小组件定义。                                                    |
| `runtimeConfigUrl`          | 空               | 运行时配置地址。                                                                      |
| `runtimeConfigLoadOptions`  | 空               | 运行时配置加载选项。                                                                  |
| `moduleDiagnostics.enabled` | `false`          | 是否接受一次性 loopback 模块诊断 challenge；仅用于 CLI 本地诊断。                     |

自定义登录页：

```ts
import { createMangoAdminApp } from '@mango/admin-shell';
import BusinessLoginView from './views/BusinessLoginView.vue';

const admin = createMangoAdminApp({
  login: {
    component: BusinessLoginView,
    defaults: {
      appCode: 'internal-admin',
      redirectPath: '/home',
    },
  },
});
```

未配置 `login.component` 时，`/login` 继续使用 `@mango/auth` 的默认 `LoginView`。业务登录组件需要复用 Mango 登录协议时，直接调用 `@mango/auth` 的 `useMangoLoginFlow()`；页面结构、样式、表单校验和按钮状态由业务组件自行处理。

`features` 支持：

| 值         | 含义                                                              |
| ---------- | ----------------------------------------------------------------- |
| `core`     | authorization、system。                                           |
| `full`     | core 加 workflow、file、template、notice、numgen、calendar、job。 |
| 字符串数组 | core 永远启用，数组中的能力额外启用。                             |
| 对象       | core 永远启用，值为 `true` 的能力额外启用。                       |

## 5. API 与扩展

主入口导出：

| 导出                                         | 作用                                                      |
| -------------------------------------------- | --------------------------------------------------------- |
| `createMangoAdminApp(options)`               | 创建 Vue app、router，并返回 `mount()`。                  |
| `MangoAdminShellApp`                         | Shell 根组件。                                            |
| `MangoAdminShellView`                        | Shell 内容视图。                                          |
| `MangoAdminLayout`                           | 管理后台布局组件。                                        |
| `MangoAdminParentView`                       | 父级路由占位组件。                                        |
| `createMangoAdminRouter()`                   | 创建 Shell 路由。                                         |
| `getShellPinia()`                            | 获取 Shell Pinia。                                        |
| `getMangoAdminAuthProfileSlots()`            | 获取个人中心所需的 Shell 内置页面插槽。                   |
| `installShellApp(app, options)`              | 安装 Shell 依赖和配置。                                   |
| `isElementPlusMessageBoxCancellation(error)` | 判断 Element Plus MessageBox 的 `cancel` / `close` 结果。 |
| `configureMangoAdminShell(options)`          | 合并 Shell 配置。                                         |
| `getMangoAdminShellOptions()`                | 读取当前 Shell 配置。                                     |

Shell 默认把 `MangoThemeSettings` 注入 `@mango/auth` 的个人中心“主题设置”子页。顶栏不再单独显示设置齿轮，用户可从头像下拉菜单进入 `/profile?tab=theme`；主题、布局和界面偏好仍实时应用并保存在当前浏览器。

Shell 主应用和 runtime outlet 统一通过 `installShellApp()` 安装同一错误边界；runtime outlet 的本地页面由单一 Vue 宿主和按 `tabKey` 管理的 `KeepAlive` 缓存承载。Element Plus MessageBox 的取消和关闭属于正常交互，不写错误日志、不显示“系统错误，请刷新页面”；其它异常继续进入原有全局兜底。自定义全局 Promise 拒绝处理器时，可复用 `isElementPlusMessageBoxCancellation(error)`，避免在业务入口维护第二份判断。

子入口：

| 子入口            | 内容                                 |
| ----------------- | ------------------------------------ |
| `runtime`         | 运行时页面挂载。                     |
| `menu`            | 菜单加载和菜单路由转换。             |
| `stores`          | 用户、布局、主题、偏好等 store。     |
| `router`          | Shell 路由。                         |
| `home`            | 首页组件。                           |
| `home-management` | 首页管理兼容页面组件。               |
| `home-templates`  | 首页模板页面组件。                   |
| `home-list`       | 首页列表页面组件。                   |
| `home-user`       | 用户首页视图页面组件。               |
| `dev-pages`       | 开发中心页面注册。                   |
| `dev-base-pages`  | 基础能力开发页注册。                 |
| `dev-demo-layout` | 组件示例文档布局，提供右侧页面导航。 |
| `dev-code-block`  | 组件示例代码展示、复制和折叠区域。   |

组件示例页应复用 `@mango/admin-shell/dev-demo-layout` 和 `@mango/admin-shell/dev-code-block`：页面按示例纵向排列，`toc-items` 提供右侧导航；每个示例同时渲染真实组件、显示结果和可展开代码。示例页自身只负责文档排版，不承载被展示组件的运行样式。

### Feature Registrars

`featureRegistrars` 用于把能力包的页面、首页小组件和个人中心扩展 section 注册到 Shell。推荐由业务入口集中传入，例如 `registerMangoWorkflowAdminPages`、`registerMangoFileAdminPages`。注册函数负责声明前端页面，也可以返回 `widgets` 和 `profileSections`；不负责创建后端菜单，菜单仍以授权中心返回的数据为准。

业务 UI 包的小组件应放在自己的包内，随模块注册函数一起暴露：

```ts
export function registerMangoRiskControlAdminPages() {
  registerModulePages({
    moduleCode: 'risk-control',
    pages: {
      'risk-control/workbench/index': () => import('./index').then((m) => m.RiskControlWorkbenchView),
    },
  });
  return {
    businessDomainCode: 'RISK_CONTROL',
    businessDomainName: '风控',
    groupName: '工作台',
    widgets: riskControlWidgets,
    profileSections: riskControlProfileSections,
  };
}
```

宿主集成该 UI 包后只需要传入模块注册函数：

```ts
createMangoAdminApp({
  featureRegistrars: [registerMangoRiskControlAdminPages],
});
```

Shell 首页会自动把模块返回的 `widgets` 合并进组件库，个人中心会把 `profileSections` 按 `group` 合并到页内导航。`businessDomainCode` 必须使用系统中已经存在的业务域编码或本业务模块约定的稳定业务域编码，不能用 UI 包名临时造一个编码；`businessDomainName` 只用于展示业务域名称；`groupName` 是该业务域下的可选组件分组；组件名称来自每个 widget 的 `title`。没有集成对应 UI 包时，该包的小组件和个人中心 section 都不会注册。若用户历史布局中保存了已移除业务包的小组件，查看态会隐藏该布局项；编辑布局时会显示“组件已失效，可删除后保存布局”。

### Runtime Modules

运行时配置的 `modules` 还可以声明业务模块的独立微应用，例如信息采集：

```json
{
  "modules": {
    "mango-information": {
      "mode": "micro",
      "runtimeCode": "mango-admin-information-app",
      "entry": "http://f.mango.io:5185/"
    }
  }
}
```

`mode` 为 `micro` 时按上面描述的 Wujie 实例规则挂载，`entry` 指向该应用开发或构建后的地址；未声明的模块继续按本地页面加载，因此新增一项配置不改变既有模块的加载方式。


`modules` 用于声明运行时模块加载方式，结构来自 `@mango/app-runtime`。本地页面优先使用已注册的 page loader；微前端页面需要在运行时配置中声明 entry、activeRule 和隔离策略。

同一微应用可由多个模块或路由槽位挂载。Shell 使用模块的 `instanceId` 精确选择 Wujie 实例；未显式配置且同一 `runtimeCode` 出现多次时，运行时按 `runtimeCode:moduleCode` 生成稳定标识。重复的显式 `instanceId` 会作为配置错误阻断，避免请求上下文和定向销毁串到相邻实例。

运行时页签会在模块实例标识后追加当前页签 `tabKey` 的稳定后缀，因此同一路径打开不同业务数据时保持独立的微应用实例。明确配置 `keepAlive: 1` 的本地页面由统一 Vue `KeepAlive` 宿主管理，页签切换触发 `deactivated/activated`，关闭页签才移除对应缓存实例；未配置缓存的页面仍按普通路由重新挂载。右键“刷新”会显式销毁当前页签实例并重新进入页面，不依赖重复导航触发刷新。`MangoAdminParentView` 的 `KeepAlive` 宿主常驻挂载，切换到未开启缓存的页面不会清空其它页签的缓存；从顶部系统分组切走后返回，已缓存页签的搜索条件和表单状态仍然保留。

### Module Runtime Diagnostics

模块诊断默认关闭。示例应用只在 `VITE_MANGO_MODULE_DIAGNOSTICS_ENABLED=true` 时传入 `moduleDiagnostics.enabled=true`。启用后，Shell 仅接受 CLI 通过 URL fragment 注入的短 TTL、128-bit nonce、一次性 challenge；Shell 和 callback 都必须是 `127.0.0.1` 或 `[::1]` 的精确 origin。fragment 会在 hash router 初始化前从地址栏清除，不进入 redirect 或持久历史。

bridge 等待 feature registrars 后，只 probe challenge 明确列出的 page key，以无凭据、`no-referrer`、禁止 redirect 的 bounded JSON 回传。它不读取或接收后端 Bearer token，不复用现有浏览器用户目录，不批量加载其它模块页面；CLI 浏览器上下文还会阻断第三方网络和 Service Worker。

完整启用顺序是：后端开启 `mango.module.diagnostics.endpoint.enabled=true` 并 exposure `mangoModules`；通过正常权限治理分配 `diagnostic:read`；前端设置 `VITE_MANGO_MODULE_DIAGNOSTICS_ENABLED=true` 后重建；在 CLI 的 `--project-dir` 显式安装 Playwright 和 Chromium；最后注入短期 `MANGO_DIAGNOSTIC_TOKEN` 执行诊断。CLI 不会自动安装或下载任何浏览器依赖。

### Home Widget Runtime

Shell 首页通过 `@mango/home` 接入用户多首页能力。默认首页路由会解析当前用户默认首页；带 `homeId` 参数的首页路由会打开当前用户拥有的指定首页或授权模板首页。用户可在首页宿主中创建、重命名、复制、排序、删除个人首页，设置默认首页，并把工作台布局 JSON 保存到后端 `mango-home`。授权模板首页只读，但可复制为个人首页副本。

Shell 同时注册 `home/templates/index`、`home/list/index` 和 `home/user/index` 页面，供后端菜单资源 `平台能力 / 首页管理` 挂载。`首页模板` 使用页面式所见即所得编辑，已发布模板的修改先保存为草稿，再次发布后生效；`首页列表` 支持按用户选择、预览、编辑以及单条或批量删除用户自定义首页；`用户首页` 用于按用户渲染最终可见首页并切换不同首页。两个用户选择器分别调用 `homeOptionApi.listPageUsers()` 和 `homeOptionApi.listVisibleUsers()`，由 Home 后端使用页面自身权限返回当前租户最小候选字段，不依赖 Identity 成员管理权限。

Shell 首页会为工作台小组件注入当前用户、租户、菜单树和 `navigate` 跳转函数。小组件可通过 `navigate({ path, raw: { query } })` 交给 Shell 跳转，Shell 只透传 `raw.query` 到 Vue Router，不会把业务小组件的路由细节写入布局组件或持久化布局 JSON。业务小组件通过模块注册函数返回或通过 `widgets` 选项传入，Shell 只做聚合和运行时注入，不承载业务组件实现。

### Home Default Widgets

Shell 首页默认布局会接入 `@mango/grid-widgets` 的系统预制小组件和已注册的业务小组件。

`系统预制小组件` 当前包含用户信息、快捷入口、我的申请、我的待办、我的任务、消息中心和日历；`system.link-navigation` 由 `@mango/link` 的 `registerMangoLinkAdminPages()` 在返回的 feature 注册信息中提供，不依赖 `@mango/link-page` 或历史 link-panel，也不改变菜单、角色、按钮权限和页面注册协议。

### Notice Entry

Shell 顶部通知铃铛只负责展示站内消息入口和跳转，不定义通知业务菜单。公告类消息的详情跳转目标为用户端 `消息中心 / 系统公告`，路由是 `/message-center/announcement?id=公告ID`；普通站内消息列表入口是 `/message-center/site-message`。管理端公告维护入口由 `@mango/notice` 的后端菜单资源声明提供，不应写在 Shell 内部。

铃铛的“查看全部”和“接收配置”会从 Shell 当前菜单树按 `menuCode` 解析真实路径，再交给通配 `ShellMenu` 路由挂载页面；动态菜单编码不是 Vue Router 命名路由。接收配置由 Notice 页面注册表声明，规范路由为 `/message-center/receive-setting`，旧 `/notice/receive-setting` 只保留为隐藏兼容路由。目标菜单或页面不存在时，Shell 显示不可访问提示，不向 Vue 错误处理器抛出未匹配命名路由异常。

`@mango/admin-shell@1.0.55` 承接 Notice 的统一交互载荷：未读超过 10 条时，铃铛分类项进入消息中心对应的 `category + unreadOnly=true` 筛选；单条消息和详情主操作优先使用已注册的安全目标路径或命名目标，失败时再尝试 `fallbackTargetKey`。Shell 通过 Notice navigation provider 使用当前动态菜单树和页面运行配置解析目标，不把通知数据当作任意外部 URL，也不改变菜单、页面 key 或权限契约。业务自定义弹窗和页面局部调整仍由 `interaction` 事件消费者处理。

### Menu Contract

Shell 只消费后端授权菜单。菜单 `component` 会归一化后匹配 `@mango/admin-pages` 注册的页面 key；匹配失败时显示 404，不会自动推断业务包路径。后端菜单、前端注册 key、能力开关必须保持一致。

后端页面菜单的 `visible=0` 表示只隐藏导航，不表示路由不可用。用户菜单接口返回已授权且配置了可运行页面的隐藏菜单，Shell 会保留该菜单用于当前路径匹配和页面挂载，并通过 `meta.isHide` 从顶部和侧边导航中过滤。页面可以使用 Vue Router 直接跳转到该路径；如果隐藏路由不在导航树中高亮，Shell 会按菜单父子关系将最近的可见祖先菜单设为当前高亮，不要求路由路径必须是父菜单路径的字符串前缀。没有 `path` 和页面运行配置的隐藏菜单仍作为基础权限资源处理，不作为页面路由。

### Theme

主题状态由 Shell store 管理，当前包含布局偏好、主题色和侧边栏状态。Shell 启动时会读取 `/system/admin-branding/public`，将 `logoFile` 解析为展开态 Logo，将 `logoIconFile` 解析为折叠态 Logo；未配置折叠 Logo 时回退使用展开态 Logo。业务项目应通过 Shell 暴露的 store、网站配置或配置入口调整主题，不应直接依赖 Shell 内部组件路径。

### Layout Footer

Shell footer 属于布局框架行，不属于业务内容卡片。`defaults`、`classic`、`columns` 三种布局下，footer 与工作区 tab 导航一样贴合主内容区左右边缘和底部；业务内容滚动区由 Shell 预留底部安全距离，页面不需要为 footer 额外写占位。

### I18n

Shell 安装 `vue-i18n` 并提供基础文案。能力包可以在自身注册流程中补充本地文案；业务应用需要复用同一个 i18n 实例，避免重复安装多个互不相通的实例。

### Directives

Shell 会安装管理端基础指令和权限相关运行时。业务包新增指令时应在自身入口显式安装，避免把业务私有指令写入 Shell。

### Migration From App-Local Shell Code

从应用内 Shell 代码迁移时，先把入口替换为 `createMangoAdminApp()`，再把本地路由迁移为 `@mango/admin-pages` 注册项，把菜单来源切回后端授权菜单。迁移期间不要继续引用 `apps/*` 私有路径。

### Compatibility Matrix

| 依赖                 | 兼容版本                                            |
| -------------------- | --------------------------------------------------- |
| Vue                  | `>=3.5.13 <4`                                       |
| Vue Router           | `>=4.1.6 <5`                                        |
| Pinia                | `>=2.0.32 <3`                                       |
| Element Plus         | `>=2.14.1 <3`                                       |
| vue-i18n             | `>=9.2.2 <10`                                       |
| `@mango/common`      | 与 `@mango/cli` 的 `release-versions.json` 保持一致 |
| `@mango/home`        | `1.0.0`                                             |
| `@mango/grid-layout` | `1.0.0`                                             |

运行时菜单请求：

| 接口                            | 用途                                     |
| ------------------------------- | ---------------------------------------- |
| `GET /authorization/menus/user` | 按当前用户读取 `internal-admin` 菜单树。 |
| `GET /home/pages/resolve`       | 解析当前用户默认或指定首页。             |

## 6. 数据与初始化

这个包不写数据库数据。运行时依赖后端已经初始化菜单和权限。

| 数据           | 来源                                                            |
| -------------- | --------------------------------------------------------------- |
| 菜单树         | `/authorization/menus/user?fmt=tree&appCode=internal-admin`。   |
| 页面 loader    | `@mango/admin-pages` 注册表。                                   |
| runtime config | `@mango/app-runtime` 加载的 `/runtime-config.json` 或默认配置。 |
| runtime preferences | `runtime-config.json` 的 `theme`/`layout` 在启动时写入壳的 theme/layout store，并向已挂载微应用广播 `theme-change`。 |
| 登录态         | `@mango/auth` 和 `@mango/common` session。                      |
| 主题和布局     | Shell stores。                                                  |

## 7. 管理入口

Shell 自带首页、登录页、账户页和错误页。业务菜单来自后端授权菜单，页面由 `@mango/admin-pages` 注册。

菜单能否打开取决于三件事：

- 后端返回菜单，且当前用户有权限。
- 菜单 `component` 能匹配已注册页面 key。
- 模块运行时配置允许以本地或微前端方式加载。

## 8. 快速开始

1. 安装 `@mango/admin-shell` 和 peer 依赖。
2. 在入口文件调用 `createMangoAdminApp()`。
3. 设置 `apiBaseUrl` 指向后端网关或后端服务。
4. 注册业务模块的 admin-pages 子入口。
5. 确认后端 `/authorization/menus/user` 能返回当前用户菜单。
6. 调用 `mount()` 挂载应用。

## 9. 问题排查

**登录接口或菜单接口请求错地址**

检查 `apiBaseUrl`。`createMangoAdminApp()` 会把它传给 `@mango/common` 的 request。

**菜单有数据但页面 404**

检查业务包是否执行页面注册函数，菜单 `component` 归一化后是否能匹配注册 key。

**可选能力菜单不显示**

检查 `features` 是否启用对应能力，且对应 `featureRegistrars` 是否注册了页面。

**微前端页面加载失败**

检查 `runtimeConfigUrl`、`modules`、微前端 entry、白名单和 `@mango/app-runtime` 的运行时日志。

**401 后没有回到登录页**

Shell 会注册 unauthorized handler 并清理 session 后跳转 `/login`。检查 request 是否使用 `@mango/common` 的请求工具。

**`window.crypto.randomUUID is not a function`**

升级到包含 Issue #722 修复的匹配 `@mango/common`、`@mango/admin-shell`、`@mango/admin` 与 CLI 版本矩阵。Shell 会在 `configureMangoAdminShell()`、`createMangoAdminApp()` 或 `installShellApp()` 启动链内幂等安装基于 `getRandomValues` 的安全 fallback；业务不要在私有 `main.ts` 重复实现。完全缺少 `getRandomValues` 的环境需要升级浏览器/WebView 或改用安全上下文。

**模块诊断一直是 UNKNOWN**

确认 Shell 构建时显式启用了诊断、URL 使用 loopback IP literal、项目已安装 Playwright 和 Chromium。缺浏览器时 CLI 会明确返回 UNKNOWN/退出 3，且不会自动下载。

## 10. 相关文档

- [Admin Pages README](../admin-pages/README.md)
- [App Runtime README](../app-runtime/README.md)
- [能力说明维护规范](../../../mango-pmo/rules/08-capability-docs.md)

## 11. 变更影响记录

- 本批次开发中心 Chat 示例改为通过必填 `stream` provider 注入流式实现，并展示 `ChatStreamProvider` 的宿主接入方式。该示例不在 Shell 内创建 AI 请求或 Realtime 连接；业务宿主升级匹配版本的 `@mango/common` 后，也必须显式传入 provider。

- `@mango/admin-shell@1.0.60` 修复与已发布 `@mango/common@1.0.26` 的制品兼容：详情或编辑路由的父菜单高亮解析保留在 Shell 私有实现中，不再导入 Common 1.0.26 不存在的导出。菜单接口、页面 key、权限、租户、配置和公开 API 不变；应与 `@mango/admin@1.0.66`、`@mango/cli@1.0.107` 成组升级。

- `@mango/admin-shell@1.0.58` 在执行 feature registrars 后把返回的 `profileSections` 注册到 Auth 个人中心。与 Auth `1.0.26`、Notice `1.0.38`、System `1.0.32` 组合时，个人中心自动显示“我的消息、系统公告、通知设置、登录日志”；未集成对应能力包时不注入入口。菜单、权限和租户契约不变。

- Issue #722 将 Web Crypto UUID 兼容收口到 Shell 启动链：原生实现保持不变，旧环境由 `@mango/common` 安全补齐；不改变菜单、页面注册、登录态、权限、租户或后端接口合同。正式消费需要按 `common -> admin-shell -> admin -> CLI` 发布矩阵整体升级。

- `@mango/admin-shell@1.0.55` 对齐 `@mango/notice@1.0.35`，承接未读分类筛选、结构化详情主操作和安全 fallback 导航。菜单加载、页面注册、登录态、权限、租户和其它运行时路由语义保持不变。

- `@mango/admin-shell@1.0.51` 对齐 `@mango/notice@1.0.31`，使默认工作台消息卡进入当前消息中心路由，
  同时保留旧站内信路径兼容入口。Shell 菜单加载、权限、租户和其它运行时路由语义保持不变。

- `@mango/admin-shell@1.0.48` aligns the Shell dependency matrix with `@mango/notice@1.0.29` and preserves the verified Workflow runtime-route contract. Menu loading, page registration, login state, permissions, tenant handling and runtime routing semantics remain compatible.

- `@mango/admin-shell@1.0.47` publishes the theme settings top-bar text color fix and aligns this frontend npm impact matrix. Menu loading, page registration, login state, permissions, tenant handling and runtime routing semantics stay compatible.

- `@mango/admin-shell@1.0.43` 发布主题设置面板颜色 token 修复，顶部栏文案颜色和 Shell 布局相关 CSS
  变量会按当前主题配置生效；菜单加载、页面注册、登录态、权限、租户和运行时路由语义不变。
- `@mango/admin-shell@1.0.41` 对齐 `@mango/notice@1.0.23`，用于发布 Payment、CMS、Workflow、Notice 历史债务修复后的兼容批次；Shell 公共 API、菜单加载、页面注册、登录态和运行时路由语义不变。

- `@mango/admin-shell@1.0.40` 向前发布当前 Shell 实现和完整 README，不回退自定义登录组件或开发中心搜索
  面板入口；运行时行为与 `1.0.39` 一致，并将内部精确依赖对齐到本发布批次。
- v2026.07.11-npm-lock-sync-release 支持在 `MangoAdminShellOptions.login.component` 中提供业务登录组件，以替换
  `/login` 的默认 `@mango/auth` 登录页；未设置时仍使用 `LoginView`。业务组件需要自行负责页面结构、样式和表单
  交互，并可复用 `useMangoLoginFlow()`。本次还新增 `/components/search-panel` 开发中心示例路由，不改变业务菜单
  `component` key、菜单树接口、角色授权、租户绑定或运行时业务页面加载协议。

- PR #267 调整顶部通知铃铛的公告详情跳转目标到用户端 `消息中心 / 公告`，即 `/message-center/announcement?id=公告ID`；不改变 Shell 菜单加载接口、菜单 `component` key 归一化、页面注册协议、角色授权、按钮权限、租户绑定、登录态装配和运行时页面加载协议。公告管理、用户公告列表和菜单拆分由 `@mango/notice` 负责。

- 本次 PR 扩展 Shell 能力注册机制，业务 UI 包的 `featureRegistrar` 可以返回首页 `widgets`，Shell 首页自动聚合这些业务小组件；未集成的 UI 包不会注册对应小组件。历史布局中的失效小组件查看态隐藏，编辑态提示“组件已失效，可删除后保存布局”。

- `system.link-navigation` 由 `@mango/link` 通过 `registerMangoLinkAdminPages()` 返回首页小组件注册信息，并在工作台默认布局首行展示；不改变 Shell 菜单 `component` key、菜单树接口、页面注册方式、角色授权、按钮权限、租户绑定、登录态装配和运行时页面加载协议。网址导航小组件默认消费 link 模块接口，并提供百度、谷歌外部搜索入口。

- 本次 PR 新增 `@mango/grid-widgets` 我的申请系统小组件，并在工作台默认布局中展示；不改变 Shell 菜单 `component` key、菜单树接口、页面注册方式、角色授权、按钮权限、租户绑定、登录态装配和运行时页面加载协议。我的申请小组件仅消费 `@mango/workflow` 的申请统计接口和已有工作流页面跳转能力。

- 本次 PR 仅调整后台首页接入 `@mango/grid-widgets` 后的小组件标题展示和工作台卡片观感；不改变 Shell 菜单加载接口、动态路由匹配、页面注册方式、角色授权、按钮权限、租户绑定、登录态装配、启动方式和运行时页面加载协议。
- 本次 PR 修复切换账号后 TagsView 仍保留上一账号标签的问题：进入登录页或退出登录时，Shell 会清空当前打开标签并保留首页固定标签；不改变登录接口、菜单加载接口、动态路由匹配、页面注册方式、角色授权、按钮权限、租户绑定、启动方式和运行时页面加载协议。
- Auth 历史债务治理修复页面假退出：用户确认退出后，Shell 先调用 `@mango/auth` 的 `logout()` 撤销服务端会话，再清持久化 token、完成登录页路由切换，最后清理响应式用户与标签状态。服务端撤销失败时保留当前登录态并显示错误，避免 HttpOnly Cookie 仍有效但页面已伪装退出；状态清理顺序同时避免首页组件在 token 撤销后竞态发起 401 请求。

- 本次 PR 将后台首页的 `mango-home` 列表和解析接口按可选能力处理：当 `/home/pages` 或 `/home/pages/resolve` 返回 404 时，Shell 静默回退到内置系统工作台，不弹出“资源不存在”或“首页工作台加载失败”；其他错误仍显示原有首页加载失败提示。不改变 Shell 菜单加载接口、动态路由匹配、页面注册方式、角色授权、按钮权限、租户绑定、登录态装配、启动方式和运行时页面加载协议。

- 本次 PR 仅在开发中心 Editor 示例中展示 `@mango/common` 富文本工具栏精简配置和图片值写入类型；不改变 Shell 菜单加载接口、动态路由匹配、页面注册方式、角色授权、按钮权限、租户绑定、登录态装配、启动方式和运行时页面加载协议。
- Issue #1134 仅更新 Shell 内验证码演示页面对统一 captcha API 的调用和文案；不改变 Shell 菜单加载、页面注册、权限、租户、登录态或运行时路由契约。

## 消息交互与目标兜底

顶部铃铛和站内信详情复用 `@mango/notice` 的 `openNoticeTarget()`：先解析消息 `targetKey`（静态平台目标、当前用户运行时菜单、已注册页面路由），再尝试参数里的 `fallbackTargetKey`，最后退回消息中心（`notice:site-message` → `/profile?tab=notice-site-message`）。兜底到消息中心时提示「消息目标未注册，已打开消息中心」；只有连消息中心都不可用时才提示「目标未注册或当前无权访问」。Shell 不解析业务页面权限，菜单授权仍由宿主菜单决定。

## 微应用加载占位

`runtimeHost.mountMicroMenu` 在调用 `adapter.mount` 之前，会先往容器写入一个带 `data-mango-runtime-loading="true"` 的占位元素（文案「正在加载应用…」），挂载成功后移除；挂载失败时占位保留，页面不会出现空白。占位只影响首屏渲染，不改变微应用加载协议（`__WUJIE_MOUNT`/`__WUJIE_UNMOUNT`）、菜单解析、鉴权或租户上下文。

