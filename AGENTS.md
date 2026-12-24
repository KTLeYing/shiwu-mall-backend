# 拾物商城后端开发规范

本文件是后端工程的统一编码约束。新增模块、接口、数据库脚本和测试都应遵循本文件；已有代码与本规范不一致时，修改相关代码时一并收敛，避免一次性大范围重写。

## 开发与技术基线

- 直接在当前 `main` 分支开发，不创建其他分支、worktree 或临时提交
- 使用 Java 17 和项目 Maven Wrapper 3.9.11，未经明确任务要求不得升级基础版本
- 后端模块使用 Spring Boot、Spring Security、Spring Session Redis、MyBatis-Plus、MySQL 和 Redis
- 编码、源码文件、SQL 文件和日志统一使用 UTF-8
- 不在源码、提交、日志或回复中暴露本地数据库密码、Redis 密码、初始化密码和 Cookie

## 包结构与职责

业务模块统一使用以下分层，按实际职责创建目录：

```text
com.shiwu.mall
├── common
│   ├── config       公共配置
│   ├── constant     公共常量
│   ├── controller   全局 Web 边界
│   ├── dto          共用请求和响应对象
│   ├── exception    ErrorCode、公共异常和全局异常处理
│   ├── response     ApiResponse 基础响应容器
│   ├── security     公共认证、会话和安全策略
│   ├── util         IdGenerator、RedisUtil 等通用工具
│   └── web          请求编号、统一访问日志和脱敏
├── admin
│   ├── controller/admin
│   ├── service
│   ├── dto/request
│   ├── dto/vo
│   ├── entity
│   ├── mapper
│   ├── enums
│   ├── exception
│   ├── constant
│   └── config
└── member
    └── 使用与 admin 相同的业务分层
```

- `controller` 只负责协议转换、参数校验、调用 Service 和组装 `ApiResponse`
- `controller` 下按端划分 `h5`、`admin`，接口路径分别使用 `/api/h5/模块名/` 和 `/api/admin/模块名/`
- Controller 类名按端统一命名：H5 使用 `H5xxxController`，管理后台使用 `AdminxxxController`
- `service` 直接使用具体业务类，不额外创建无实际价值的 `interface` 和 `impl`
- `dto/request` 放接口请求对象，`dto/vo` 放业务响应对象，数据库实体不直接作为接口响应
- `mapper` 负责全部业务数据库访问，复杂事务和业务规则放在 Service
- 业务 Service 禁止直接注入或调用 `JdbcTemplate`，统一通过 MyBatis-Plus Mapper 或模块 Mapper 访问数据库
- Mapper 统一放置 SQL、结果映射和分页查询；Service 不拼接 SQL、不处理 `ResultSet`
- `JdbcTemplate` 仅允许用于测试夹具、数据库基础设施或确有必要的启动期数据库检查，并应在代码中说明原因
- `enums` 只放业务枚举，错误码及其实现放对应模块的 `exception`
- 业务枚举统一维护大写 `code` 和简短中文 `desc`，例如 `WORKBENCH("WORKBENCH", "工作台")`
- 前端下拉选项由后端枚举提供，禁止在多个页面重复维护同一组选项
- 公共组件不得依赖具体业务模块，跨模块能力下沉到 `common`

## 类、字段和 Lombok

- Java 类型统一通过文件顶部的显式 `import` 导入，正文使用简短类名；字段、泛型、方法签名、注解、静态方法调用和测试代码均遵循此规则，不在正文直接书写 `com.shiwu.mall.product.dto.vo.ProductVO` 等全限定类型名
- import 按 JDK 类型、项目类型、第三方类型和静态导入分组，组内按名称排序并去重；同名类型确实冲突时才保留必要的全限定名，配置字符串或反射所需的完整类名保持原协议
- 可变 DTO、VO、Entity 使用普通字段和 Lombok `@Data`，不使用 `record`
- Lombok 注解必须通过显式 import 使用，例如 `import lombok.extern.slf4j.Slf4j;` 后写 `@Slf4j`，禁止写 `@lombok.extern.slf4j.Slf4j`、`@lombok.Data` 等全限定注解
- 纯依赖注入类使用 `@RequiredArgsConstructor` 和 `final` 字段，不手写重复构造方法
- 带初始化、校验、父类调用、`@Value` 参数或特殊装配逻辑的构造方法保留显式实现，并添加中文 JavaDoc 说明原因；例如认证服务需要生成 dummy 密码摘要时不得为了套用注解破坏初始化逻辑
- 枚举和值对象优先使用 `@Getter`，不为不可变对象生成无意义的 setter
- 使用 `@Qualifier` 时将注解放在字段上，由 `lombok.config` 复制到生成的构造参数
- 使用完整、明确的职责名称，例如 `loginFlow`、`adminPermissionService`、`adminDataMapper`、`passwordEncoder`、`adminSessionRepository`
- 避免使用 `flow`、`permissions`、`accounts`、`jdbc`、`encoder`、`sessions` 等含义不清的短名称
- VO 局部变量按类型或职责命名，例如 `csrfVO`、`summaryVO`、`pageVO`、`adminMeVO`，不使用 `response` 或 `XxxResponse`
- 集合变量使用复数或类型对应名称，例如 `menuVOs`、`fieldViolationVOs`
- 类体开头空一行，字段和方法之间按职责分组并留空行
- `if`、`else`、循环、`try` 等控制语句始终使用大括号

## 注释与 JavaDoc

- 类、接口、构造方法和公共方法添加简短中文多行 JavaDoc
- DTO、VO、Entity 和基础响应类的每个关键字段添加中文多行 JavaDoc
- 注释说明字段含义、状态值、ID 表示方式、密码约束和重要业务边界
- 字段注释放在字段注解之前
- 注释最后不加句号，不写无实际信息的“设置属性”类注释
- 文档注释必须使用多行格式，不写成单行注释

```java
/**
 * 返回管理员当前可用的菜单信息
 */
public class MenuVO {

    /**
     * 菜单 ID，以字符串返回
     */
    private String id;
}
```

## 接口、响应与错误处理

- 基础响应容器统一使用 `common.response.ApiResponse`，不命名为 `ApiVO`
- 业务数据对象统一命名为 `XxxVO`，请求对象统一命名为 `XxxRequest`
- `ApiResponse.code` 使用 `int`：`0` 表示成功，非零表示失败，`-1` 表示服务端异常
- 公共错误码使用 `10000—19999`，测试模块使用 `20000—29999`，各业务模块独立维护不重叠区间
- 错误枚举只维护整数 `code` 和中文 `message`，例如 `VALIDATION_ERROR(10000, "请求参数校验失败")`
- `BusinessException` 只携带业务 `ErrorCode`，不在业务异常中维护 HTTP 状态映射
- 业务失败默认返回 HTTP 200，由前端判断 JSON 中的 `code`
- 数据库唯一键冲突必须转换为明确的业务错误码，例如角色编码重复、权限编码重复、菜单路由重复，不得让重复键异常直接变成系统异常
- 业务错误码和 `-1` 系统异常码统一通过 JSON 响应返回，默认 HTTP 状态为 200；鉴权边界仍按安全链策略处理
- 认证失败、权限不足、CSRF 失败、参数错误和 404 等框架边界保留对应 HTTP 状态；依赖故障归类为 `-1` 系统异常并返回 HTTP 200
- 全局异常处理统一返回安全提示；未知异常对外返回 `-1`，详细堆栈只写服务端日志
- 业务提示使用中文，禁止把 SQL、堆栈、内部类名、Redis 键名和请求编号拼进用户消息
- `requestId` 保留在响应协议、错误对象和日志中供排查，但 H5 和 Admin 页面不得展示
- 参数校验使用 Bean Validation，字段错误统一转换为字段名和中文提示

## 日志规范

- 业务关键逻辑使用 SLF4J 参数占位符，格式统一为：`[业务名称处理]描述, key1={}, key2={}`
- 例：`log.info("[账号状态处理]账号状态变更, operatorId={}, targetId={}, status={}", operatorId, targetId, status)`
- 请求和响应由 `common.web` 的统一入口记录，Controller 不重复打印同一请求
- 请求和响应日志统一使用 `[接口请求处理]` 前缀，分别描述“接收请求”和“请求处理完成”
- 日志应包含方法、路径、状态、耗时和必要业务标识，避免打印完整敏感对象
- 密码、Token、Cookie、Authorization、手机号等敏感字段必须脱敏或不记录
- 请求正文和响应正文遵循大小上限，超限记录省略说明，不改变真实接口数据
- 认证、权限、会话、数据变更等关键操作记录业务日志，日志内容不能依赖单机内存状态
- 不使用 `System.out.println`，不在循环中无条件打印大量日志，不把异常静默吞掉

## 数据库表设计

- MySQL 表名使用 `shiwu_模块_具体表名`，例如 `shiwu_admin_role`
- 表注释使用中文，格式为“拾物商城系统-模块-具体表”，字段注释使用中文
- 建表脚本放在 `src/main/resources/db`，使用 `authentication_schema.sql`、`authentication_init.sql` 等普通文件名
- 不使用 Flyway、`migration` 目录或 `V1__`、`V2__` 版本前缀，按项目约定手动初始化
- 建表语句使用反引号，每条 SQL 语句之间留一个空行
- 仅主键 `id` 使用 `NOT NULL`，其他字段允许为空并配置默认值，由业务逻辑控制必填性
- 不设置外键，使用主键、唯一索引和普通索引保障必要约束，关联有效性由业务校验
- 所有业务表包含 `create_time`、`update_time`、`create_by`、`update_by`
- 时间字段默认 `CURRENT_TIMESTAMP`，不设置数据库自动更新时间，更新时由业务显式维护审计字段
- 主键不使用数据库自增，业务代码使用 `IdGenerator.nextId()` 生成 Long 雪花 ID
- 对外返回的 Long ID 使用字符串，避免 JavaScript 精度丢失；初始化字典数据可以保留固定 ID
- 后台业务列表统一返回数据库 UTC 时间 `createTime`、`updateTime`，使用 `yyyy-MM-dd HH:mm:ss` 格式，前端统一转换为北京时间后展示“创建时间”“更新时间”，历史空值显示“—”
- 编辑记录保留创建时间，更新时间由实际写操作维护，不在查询接口中用当前时间补齐或伪造历史时间
- 字符字段长度按业务容量选择 2 的幂，优先使用 `VARCHAR(16)`、`VARCHAR(32)`、`VARCHAR(64)`、`VARCHAR(128)`、`VARCHAR(256)`
- 不将密码的 BCrypt 72 字节边界、手机号长度等业务规则机械改成 2 的幂
- 整数使用 `BIGINT`、`INT`、`TINYINT` 等类型，不添加 MySQL 整数显示宽度
- 状态字段明确注释取值，例如 `1：启用，0：禁用`

标准建表示例：

```sql
CREATE TABLE `shiwu_demo_item` (
  `id` bigint NOT NULL COMMENT '主键ID',
  `name` varchar(128) DEFAULT '' COMMENT '名称',
  `status` tinyint DEFAULT 1 COMMENT '状态，1：启用，0：禁用',
  `create_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` varchar(64) DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) DEFAULT '' COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_name` (`name`),
  KEY `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拾物商城系统-示例模块-示例表';
```

## 索引与 SQL

- 唯一索引命名为 `uk_字段名`，普通索引命名为 `idx_字段名`
- 联合索引按列顺序连接字段名，例如 `uk_user_id_role_id`、`idx_role_id_status`
- 索引名称不包含系统名、模块名或表名前缀，主键保持 `PRIMARY KEY`
- 查询只选择需要字段，列表接口必须有稳定排序和分页上限
- 写操作使用事务，检查并发更新、唯一冲突、幂等和回滚边界
- 数据库异常向上抛出，不把连接失败伪装成“账号不存在”或普通业务失败
- 从可空数据库字段读取时避免直接拆箱，认证数据不完整时拒绝认证

## 认证、权限与会话

- 侧边栏保留后端菜单树，父目录按可见子菜单决定是否展示，不在前端硬编码补齐业务菜单
- 目录菜单使用空路由路径，页面菜单使用已登记的站内路由；父级只能选择目录，后端必须校验祖先链避免自环和间接循环
- 菜单调整同步提供新环境初始化数据和已有环境升级 SQL，保留已有页面路由与权限编码

- H5 和 Admin 使用独立会话、Cookie 名称、路径和 Redis 命名空间，不允许跨端互认
- 当前采用 Session + Redis，登录会话由 Spring Session 管理，不自行把 Session 替换成 JWT
- 写请求必须校验 CSRF，认证、授权和会话版本由后端最终判断
- 前端隐藏菜单和按钮只用于界面体验，不能代替后端接口鉴权
- 每个管理接口明确声明所需权限；角色、权限、菜单写操作由后端再次校验超级管理员身份
- 后台管理员新增和角色授权由超级管理员专属执行；对应接口即使通过登录校验，也必须由业务层返回 `SUPER_ADMIN_REQUIRED` 业务错误码
- 角色或权限发生影响权限快照的变更时，递增受影响账号的 `auth_version` 并清理旧会话
- 密码长度为 6 至 64 个 Unicode 码点，UTF-8 编码不超过 BCrypt 的 72 字节边界
- 初始账号凭证只从本地忽略配置读取，不写入 SQL、源码、测试固定值或提交历史

## Redis 与多 Pod

- 通用 Redis 操作统一注入 `common.util.RedisUtil`
- Redis Key 统一使用 `{项目名}:{模块名}:{具体功能}` 格式，当前项目标准前缀为 `shiwu-mall:{module}:{feature}`，名称使用小写和冒号分隔
- 每个业务模块独立维护自己的 `constant.RedisKeyConstant`，公共键维护在 `common.constant.RedisKeyConstant`；业务代码禁止散落 Redis 字符串字面量
- 需要账号、租户、环境或随机标识时，只能追加在模块和功能前缀之后，例如 `shiwu-mall:admin:account:{accountId}`、`shiwu-mall:common:login:ADMIN:ip:{digest}`
- Redis 键由常量类统一拼接，测试键也遵循相同格式并使用独立测试功能段，不得使用无项目名前缀的临时键
- Redis 键包含环境、模块和业务前缀，写入必须显式设置有效期
- `RedisUtil` 异常向上抛出，不把 Redis 故障静默转换成缓存未命中
- `setIfAbsent` 是原子占位写入，不等同于完整分布式锁；复杂锁按业务另行设计
- 计数、限流、幂等和会话状态必须使用 Redis 原子命令或 Lua，不能依赖进程内 Map
- 默认按多个 Pod 部署设计：关键状态放共享 MySQL、Redis 或对象存储
- 并发修改明确事务、唯一约束、原子操作、幂等键和一致性边界
- 多实例部署还需验证 Redis 高可用、会话命名空间、序列化、可信代理、雪花节点编号和滚动发布

## 测试与验证

- 修改后端协议、鉴权、数据库或公共组件，至少执行 `./mvnw.cmd verify`
- 只修改源码并需要快速检查时可执行 `./mvnw.cmd -DskipTests compile`
- 新增业务逻辑测试成功、失败、边界、并发和权限拒绝场景，不写只重复实现细节的测试
- 数据库脚本测试应检查表名、字段、默认值、索引、注释和初始化数据
- Redis 测试使用独占随机键，只清理测试创建的数据，不执行 `flushDB`
- 涉及前端响应协议时同步运行 H5 和 Admin 的 `pnpm.cmd test`、`pnpm.cmd lint`、`pnpm.cmd build`
- 完成前检查 `git diff --check`，确认没有敏感配置、构建产物和临时诊断文件进入提交

## 后台审计日志

- 后台业务变更使用 `admin.audit.annotation.AuditOperation` 标记，通过 AOP 统一采集审计信息
- 审计范围包括后台用户、角色、权限和菜单等业务变更，不记录登录成功、登录失败和退出登录
- 审计表使用 `shiwu_admin_audit_log`，记录操作人、模块、动作、`target_type`、`target_id`、摘要、脱敏后的 `request_data`、结果码、请求编号和客户端 IP
- `target_type` 表示业务对象类型，例如 `ADMIN_USER`、`ROLE`、`PERMISSION`、`MENU`；`target_id` 表示被操作对象的业务 ID，批量操作时可为空
- 成功审计在业务事务提交后异步落库，业务异常和系统异常也记录结果码；审计写入失败只记录服务端错误，不影响主业务
- 审计请求数据必须复用日志脱敏规则，禁止保存密码、Token、Cookie、Authorization、手机号和其他敏感信息
- 审计查询只允许超级管理员访问，查询接口和写入接口均由后端再次校验身份

## 商品与图片

- 商品金额在数据库与接口中统一使用整数分，前端负责元与分的输入展示转换
- 商品与 SKU 分开建模，当前阶段使用一个默认 SKU，后续扩展多规格时调整唯一约束和库存规则
- 每件商品图片限制为 1 至 10 张，前后端均执行数量校验，图片关联列表第一张为封面
- 图片上传只接受 JPG、PNG，单张不超过 5 MB，按真实内容校验并重新编码，不能信任文件名和客户端 MIME
- 图片通过共享 MySQL 或对象存储访问，不保存在单个 Pod 的临时本地目录
- 后台图片访问需要权限，H5 图片访问必须校验存在有效公开引用
- 多人编辑采用数据库版本条件更新，商品、SKU、图片关联使用同一事务，不能用单进程锁保证多 Pod 的一致性
- 合并新增和修改的保存接口使用 `resolveSaveAction` 标记，让审计按请求 ID 判断新增或修改，并从新增返回值补齐目标 ID

## 交易与库存

- 购物车与地址按 Session 会员隔离，购物车同 SKU 合并、地址默认切换等写操作使用共享会员行锁，不使用单进程锁
- 购物车不预占库存，订单创建、快照、库存预占与购物车消费必须在同一事务完成
- 下单幂等键按会员隔离，同键重试先返回已有订单；语义请求摘要包括商品数量、购物车行、地址版本、金额和备注，同键不同内容拒绝
- 创建订单的商品状态、价格和库存必须使用锁后的当前读，不能被先前 MyBatis 缓存或 MySQL RR 快照中的旧商品信息否决或覆盖
- 商品、SKU 按 ID 稳定顺序锁定，预占行锁放在商品与 SKU 锁之后，避免 MySQL next-key 范围锁与新单预占形成反向依赖
- `stock` 为可用库存，`reserved_stock` 为预占库存；商品编辑、库存调整及释放都维护非负与总库存整数上界
- 支付、取消、关闭、发货和收货先锁订单行，状态、库存、时间及操作记录在同一事务维护，重复请求不能重复扣减或释放
- 超时订单到期时间持久化为 UTC，多个实例可重复扫描，每单独立事务，单单失败不得阻断后续扫描
- 模拟支付默认关闭，仅明确 dev/test 且配置开启时允许，prod/production 无条件拒绝，金额始终取自订单
- 前端在成功进入指定订单页后才清理原属主的提交凭据，网络错误或路由取消期间保留幂等键与成功订单编号

## 运营、退款与优惠券

- 看板按北京时间自然日生成UTC半开查询区间，日期补零；下单量按创建时间、支付金额按支付时间，支付/退款/净额分开定义，日期筛选字段建立对应索引
- 会员管理只返回专用投影字段，不返回密码摘要或认证版本；启停持有会员行锁，实际状态改变才递增认证版本
- 退款仅处理已支付未发货整单，申请、发货、审核统一先锁订单，售后状态独立于原订单履约状态
- 拒绝后重申请使用递增申请轮次版本，审核先校验轮次再判断幂等，防止旧审核请求处理新申请；保留每轮完整原因、审核说明、操作人和时间
- MySQL首次创建关联记录时避免先对不存在的唯一键执行FOR UPDATE，防止不同业务对象的间隙锁互相阻塞；已有父订单锁可用于串行化同订单申请
- 退款库存由CONFIRMED转为REFUNDED并只回补一次，不能调用取消订单释放HOLD的逻辑；库存上界、售后状态、金额和流水同事务
- 优惠券按会员与模板唯一，领取总量使用数据库事务和条件更新；订单优惠由服务端重算并保存快照，幂等摘要包含优惠券标识
- 下单锁券、支付核销、取消/超时释放与订单事务一致；模板停用不影响已创建订单付款；退款金额取原实付，已核销券不退还
- 模拟退款沿用模拟支付环境策略，dev/test且显式开关允许才执行，prod/production禁止；统计和页面明确模拟资金性质

## 提交前检查

```powershell
./mvnw.cmd verify
git diff --check
```

提交前确认：包结构清晰、DTO 和实体字段有中文说明、日志已脱敏、接口鉴权完整、SQL 符合命名规范、业务失败码和 HTTP 状态边界正确，且没有修改用户本地真实凭据。
