# 模块级独立数据源：方案对比

## 1. 需求

- 新模块：**声明数据源即可用**，不改业务代码。
- 旧模块：允许一次性改造后享受同样能力。
- 前提：不做跨库表连接（无跨库 join / 外键 / 同事务跨库写强一致）。

## 2. 五个候选方案

### 方案 1：`AbstractRoutingDataSource` + ThreadLocal（当前实现）

- 机制：唯一 `DataSource` Bean 是路由数据源，`determineCurrentLookupKey()` 读 `PersistenceDataSourceContext`，空则 primary；事务开始即绑定连接。
- 现状代码：`MangoRoutingDataSource.java:37-45`；模块→数据源解析器只被 Flyway 使用（`PersistenceFlywayAutoConfiguration.java:980`），运行时无人调用。
- 满足度：**不满足**（需要注解/编程式上下文，等于改模块代码）。
- 硬限制：一个事务一条连接；跨模块访问抛 `Cannot switch Mango datasource inside one transaction`（`:110-115`）。

### 方案 2：`dynamic-datasource-spring-boot-starter`（baomidou；pig / pigx 采用）

- 机制：`DynamicRoutingDataSource` + `DynamicDataSourceContextHolder`；`@DS` 由 Advisor 在 mapper 接口/方法/类上切入；`@DSTransactional` 做"本地多源事务"（逐库提交，非 XA）。
- 优点：生态成熟，支持 SpEL / header / 分组、懒加载、多级注解；迁移成本低（加依赖 + 注解）。
- 限制：
  - 路由入口仍是**注解**——"新模块零代码"要靠脚手架模板预置注解；
  - 一个 `@Transactional` 内仍是一条连接，跨模块访问同样失败；`@DSTransactional` 是另一套手动边界；
  - 与本仓已有 `MangoRoutingDataSource` 功能重叠，两个路由层并存需要废弃其一。
- 满足度：部分（零代码需要模板约定）。

### 方案 3：多 `SqlSessionFactory` + 多 `DataSource` + 多事务管理器

- 机制：每个数据源一套 `DataSource` / `SqlSessionFactory` / `SqlSessionTemplate` / `DataSourceTransactionManager`；mapper 按**包**绑定 factory（`MapperScannerConfigurer#setSqlSessionFactoryRef`）；模块内 `@Transactional` 绑到该模块的事务管理器。
- 优点：
  - 连接归属由 mapper 所属 factory **静态**决定 → 模块 SQL 天然落自己的库，无需注解；
  - 跨模块调用走另一 factory 的另一条连接 → **事务内跨模块访问不再抛异常**（读天然成立；写失去跨库原子性，可 WARN）；
  - 模块业务代码零改动（只要 mapper 包可推断）。
- 代价：
  - 事务管理器必须按模块选择，否则默认管理器只覆盖 primary，模块写入**静默自动提交**——这是本方案唯一的严重陷阱；
  - MyBatis 插件（租户、分页）要在每个 factory 复制，必须抽统一 builder；
  - `@MapperScan` 需绑定 `sqlSessionFactoryRef`（仓库内 91 处，可框架化 + 脚手架模板）；
  - 启动时间与连接池数量随数据源数增长。

### 方案 4：进程隔离（pigx 生产形态 / 本仓 `-starter-remote`）

- 机制：模块独立应用 + 独立库，跨模块走 HTTP。
- 优点：零代码、事务天然隔离，最彻底。
- 代价：单体部署形态不再成立；运维与发布复杂度上升。

### 方案 5：路由数据源 + 模块感知的事务边界（方案 1 的增强）

- 机制：保留单 factory；框架 aspect 在 `@Transactional` 入口按**入口 Bean 的包名**推断模块并设上下文，语句级再按 mapper 包推断。
- 优点：改动小（一个 aspect + 语句级 resolver），不引入多 factory。
- 限制：事务内跨模块访问仍冲突（同一连接），要解决只能加"跨库只读独立连接"的旁路（复杂）或让模块把跨模块调用移出事务（违反零代码）。
- 满足度：对"模块内自洽"的模块成立；对信息采集这类事务内读字典的模块不成立。

## 3. 对比

| 维度 | 1 现状 | 2 dynamic-datasource | 3 多 factory | 4 进程隔离 | 5 路由+包名推断 |
|---|---|---|---|---|---|
| 新模块零代码 | ❌ | ⚠️ 取决于模板 | ✅ | ✅ | ✅ |
| 旧模块改造量 | 每方法加注解 | 加依赖 + 注解 | `@MapperScan` 绑定 factory（1 行/模块） | 拆服务 | 无 |
| 事务内跨模块读 | ❌ 抛异常 | ❌ 抛异常 | ✅ 独立连接 | ✅ | ❌ 抛异常 |
| 事务内跨库写原子性 | 不存在 | `@DSTransactional` 逐库提交 | 无（可 WARN） | 天然无 | 不存在 |
| 引入新依赖 | — | 是（重复路由层） | 否 | — | 否 |
| 主要风险 | 需改代码 | 双路由层并存 | 事务管理器选错→静默自动提交 | 部署复杂度 | 跨模块事务内访问 |
| 实施量 | — | 小 | 中（框架 builder + 扫描 + 事务选择 + 迁移 2 个样板模块） | 大 | 小 |

## 4. 推荐：方案 3

理由：只有方案 3 同时满足"新模块零代码"和"事务内跨模块访问可用（读）"，并且不引入第二套路由机制。

落地要点（实施时细化）：

1. **模块元数据是唯一事实来源**：模块名、mapper 包前缀、数据源名统一从 `META-INF/mango/module.properties` + `mango.persistence.modules` 读取，不新增第二套约定。
2. **统一 factory builder**：`MangoMybatisFactoryBuilder` 复制租户插件、分页插件、类型处理器，禁止各模块自行装配。
3. **事务管理器按模块选择**：注册 `<datasource>TransactionManager`；框架提供入口 aspect（按 Bean 包名→模块→管理器）或用限定名；**必须在文档与测试里钉住"未绑定时不得静默提交"**（可用断言式检查：事务外写模块表时打 WARN）。
4. **跨库写检测**：事务活跃且目标 factory 与事务所属不一致时，读放行、写 WARN（不阻断）。
5. **迁移路径**：`mango-job` 已用 router，可作为第一个收敛样板；`mango-information` 作为第二个；其余模块按需迁移。
6. **验证**：H2 双库集成测试（路由 + 跨模块读 + 事务回滚）+ 真实 MySQL 双库 E2E。

## 5. 待决

- 是否接受"跨库写无原子性（WARN）"，还是要求直接禁止。
- 事务管理器自动选择用 aspect 还是显式限定名（前者零代码、后者可见性更强）。
- 是否保留现有 `@PersistenceDataSource` / `PersistenceDataSourceContext` 作为覆盖手段（建议保留，作为 escape hatch）。
