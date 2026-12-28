# shiwu-mall-backend

拾物商城-后端

## 当前实现

- Java 17 + Spring Boot 4.2.0 + Spring MVC，使用 Maven 构建。
- 已提供首次前后端联调的 Hello 接口。
- 公共基础能力包含统一响应、通用错误码、业务异常、全局异常处理、参数校验、请求编号和统一请求响应日志。
- 本阶段使用现有 Java 17，原设计方案中的 Java 21 留待后续升级。
- 已接入 MySQL、MyBatis-Plus、Redis、Spring Security 与两端独立 Session 登录和 RBAC。

## 启动

QQ统一发件使用 `dev,qq-mail` 配置组合，账号与SMTP授权码写入忽略的 `application-local.yml` 或 `SHIWU_SMTP_USERNAME`、`SHIWU_SMTP_PASSWORD` 环境变量，收件邮箱不限QQ/163/Gmail等服务商。完整操作见[QQ统一发件接入说明](../shiwu-mall-docs/运营营销模块/QQ统一发件接入说明.md)

先准备 MySQL 8 数据库和 Redis。[db 目录](src/main/resources/db/) 只保留建表脚本 `*_schema.sql` 和初始化脚本 `*_init.sql`。新库先初始化登录鉴权，再按模块依赖执行各模块的建表与初始化脚本。

1. [authentication_schema.sql](src/main/resources/db/authentication_schema.sql)：创建会员及后台登录鉴权相关表
2. [authentication_init.sql](src/main/resources/db/authentication_init.sql)：初始化三个角色、权限、菜单及角色权限关系，SQL 不写密码

已有数据库先核对表结构与数据，再按需手动执行 [scripts/upgrade/](scripts/upgrade/) 中对应的升级或菜单分组脚本。部分脚本只能执行一次。新库无需执行该目录中的脚本。应用使用 `spring.sql.init.mode=never`，启动时不自动执行 SQL。

表名统一为 `shiwu_模块_具体用途`。主键 `id` 非空，其他字段允许 NULL 并设置默认值；不创建外键，关联校验由业务负责，保留唯一索引和必要查询索引。所有表包含 `create_time`、`update_time`、`create_by`、`update_by`，时间默认当前时间，更新由业务显式维护。管理员初始化审计人为 SYSTEM，会员注册审计人为会员 ID，账号状态变更记录实际操作人。菜单 `parent_id=0` 表示根节点。

索引名统一使用 `类型_字段名`：唯一索引如 `uk_username`、`uk_user_id_role_id`，普通索引如 `idx_role_id`；联合索引按列顺序连接字段名，不添加系统、模块或表名前缀，主键保持 `PRIMARY KEY`。

字符字段容量统一使用 2 的幂：用户名 `VARCHAR(32)`，昵称、展示名称与审计人等 `VARCHAR(64)`，密码摘要、权限编码 `VARCHAR(128)`，描述与路由路径 `VARCHAR(256)`。整数使用 `BIGINT`、`INT`、`TINYINT`，不填写显示宽度；业务校验和密码算法的字节限制按各自规则执行。

MySQL 允许不同表使用相同索引名；H2 要求索引名在 schema 内唯一，因此测试类路径中的初始化器会在内存中为索引名添加表名前缀。测试仍读取正式脚本，适配仅改变测试库中的索引名，正式 SQL、索引字段和唯一性约束保持原定义。

业务新增数据时统一使用 `com.shiwu.mall.common.util.IdGenerator.nextId()` 生成 `Long` 主键，内部复用 MyBatis-Plus 的共享雪花生成器，数据库使用 `BIGINT`，不使用自增；接口对外 ID 仍转换为字符串。内置角色、权限和菜单的初始化 SQL 保留固定 ID，维持关联数据一致。多实例部署前需统一分配互不冲突的雪花节点编号，不能仅依赖默认节点识别。

```java
Long id = IdGenerator.nextId();
user.setId(id);
```

Redis 账号需要会话读写、发布订阅及 `CONFIG GET/SET notify-keyspace-events` 权限，以支持两套仓库的过期事件及索引清理。

在后端工作目录创建已经被 Git 忽略的 `application-local.yml`，配置模板如下，实际凭据仅填写本地文件：

```yaml
spring:
  datasource:
    url: jdbc:mysql://127.0.0.1:3306/你的数据库?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true
    username: 你的数据库账号
    password: 你的数据库密码
  data:
    redis:
      host: 127.0.0.1
      port: 6379
      password: ""
app:
  auth:
    bootstrap:
      username: 你的初始超级管理员名
      password: 你的强密码
    demo:
      enabled: false
      password: ""
```

也可以使用 `SHIWU_DB_URL`、`SHIWU_DB_USERNAME`、`SHIWU_DB_PASSWORD`、`SHIWU_REDIS_HOST`、`SHIWU_REDIS_PORT`、`SHIWU_REDIS_PASSWORD`、`SHIWU_BOOTSTRAP_USERNAME`、`SHIWU_BOOTSTRAP_PASSWORD` 环境变量。密码须为 6—64 个字符且 UTF-8 不超过 72 字节，使用带算法标识的 BCrypt 成本 12 保存。账号规范化为 4—32 位小写 ASCII 字母、数字、点、下划线或连字符。

首次启动仅在没有管理员时创建配置的初始超级管理员，后续启动不会改动既有密码或角色。演示账号仅在 `local`、`dev`、`test` profile 可用，显式开启 `app.auth.demo.enabled=true` 并提供 `app.auth.demo.password` 后创建 `operator`、`admin`、`super_admin` 三个账号；生产不要开启演示初始化。

在本目录打开 PowerShell：

```powershell
java -version
.\mvnw.cmd spring-boot:run
```

已有 8080 进程时使用其他端口启动本次代码，不停止现有进程：

```powershell
.\mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=local' '-Dspring-boot.run.arguments=--server.port=8081'
```

缺少 MySQL 凭据时，可用仅包含在测试 classpath 的配置临时进行页面和 Redis 会话验收：

```powershell
.\mvnw.cmd spring-boot:run '-Dspring-boot.run.testClasspath=all' '-Dspring-boot.run.profiles=test' '-Dspring-boot.run.arguments=--server.port=8081'
```

该模式通过 Spring SQL 初始化器自动加载同一套普通 SQL，采用独立 H2 内存库和 Redis 15 号库的随机隔离键，重启数据库内容丢失，只用于测试，不能作为生产启动方式或 MySQL 已通过的证据。测试账号与测试密码见 `src/test/resources/application-test.yml`，不会打包进生产 JAR。

## 登录鉴权接口

两端先 GET `/api/admin/auth/csrf` 或 `/api/h5/auth/csrf`，读取 `data.headerName`、`data.token` 并原样放入写请求头。Token 保持 Spring Security 默认 XOR 掩码；登录、注册、退出及写操作均验证 CSRF。登录和退出后重新读取 Token，旧 Token 失效，写请求不会自动重放。

| 方法 | Admin 路径                                   | 说明                                                                     |
| ---- | -------------------------------------------- | ------------------------------------------------------------------------ |
| GET  | `/api/admin/auth/csrf`                       | 匿名获取当前端 CSRF                                                      |
| POST | `/api/admin/auth/login`                      | `{username,password}`，成功返回管理员身份                                |
| POST | `/api/admin/auth/logout`                     | 仅退出当前端当前会话                                                     |
| GET  | `/api/admin/auth/me`                         | `{id,username,displayName,roleCodes,permissionCodes}`                    |
| GET  | `/api/admin/auth/menus`                      | 菜单数组，路由白名单 `workbench /`、`accounts /accounts`、`roles /roles` |
| GET  | `/api/admin/workbench/summary`               | `workbench:read`，返回管理员总数、启用数与角色数                         |
| GET  | `/api/admin/account/page?page=1&pageSize=20` | `admin:user:read`，返回 `{records,total,page,pageSize}`                  |
| POST | `/api/admin/account/change-status`           | `admin:user:status`，`{userId:string,status:0或1}`                       |
| GET  | `/api/admin/role/list`                       | `admin:role:read`，角色与权限数组                                        |

H5 提供同类 `/api/h5/auth/csrf`、`login`、`logout`、`me`，并增加 POST `/api/h5/auth/register`，正文 `{username,password,nickname?}`，注册后主动登录；`me` 返回 `{id,username,nickname}`。所有对外账号、角色、菜单 ID 均为字符串。账号状态变更的 userId 须为不带前导零的正整数，且不能超过 Java Long 最大值。

`OPERATOR` 仅有 `workbench:read`，`ADMIN` 额外有 `admin:user:read`，`SUPER_ADMIN` 获得当前全部四项权限。接口路径登记与方法权限均独立校验，菜单和按钮不构成后端授权。管理员必须至少拥有一个启用角色才能登录和保持会话有效，未传 pageSize 时默认返回每页 20 条。菜单读取真实 parent_id 构树，过滤无权限叶子、禁用父链和循环分支，保留有可见孩子的目录。内置 SUPER_ADMIN 的权限关系不可通过撤权服务移除，普通业务保护错误码为 30005。

默认管理端 Cookie 为 `SHIWU_ADMIN_SESSION`、Path `/api/admin`，会员端为 `SHIWU_H5_SESSION`、Path `/api/h5`；均 HttpOnly、SameSite=Lax、浏览器会话 Cookie。生产 HTTPS 设置 `SHIWU_SECURE_COOKIE=true`。仓库命名空间为 `shiwu-mall:common:session:admin`、`shiwu-mall:common:session:h5`，索引主体为 `ADMIN:ID`、`H5:ID`。两个限域会话过滤器在 Security 之前执行，没有默认全局会话过滤器。兜底链禁用请求缓存、表单登录、Basic 和默认退出，采用无状态策略，不创建第三套 JSESSIONID 容器会话，仍允许 ERROR 分派输出真实框架 JSON。

空闲/绝对期限分别为 Admin 1 天/3 天，H5 2 天/7 天，可通过 `app.auth.admin-idle`、`admin-absolute`、`h5-idle`、`h5-absolute` 调整。登录执行认证策略、轮换 ID、显式保存安全上下文；禁用、撤权事务递增 `auth_version`，提交后清理索引，清理失败仍在下次请求通过版本检查失效。最后超管检查锁定 SUPER_ADMIN 角色并使用当前读，禁止自禁用。

安全错误为 HTTP 401/code `10002`、HTTP 403/code `10003`、CSRF HTTP 403/code `10010`。普通 Admin/Member 业务错误为 HTTP 200、`30000`/`40000` 段数字码；登录频率超限为 HTTP 429、`30002`/`40002`。Redis 或认证数据依赖不可用返回 HTTP 503/code `-1`，不降级放行。账号与来源组合 15 分钟内失败 5 次后暂缓 15 分钟，同一来源每分钟最多 30 次；来源仅使用直接连接 IP，不信任任意转发头。

Maven Wrapper 固定使用 Maven 3.9.11，首次运行会下载 Maven 和项目依赖，需要网络。`mvnw.cmd` 对 Windows 中普通 `.m2` 目录的空符号链接目标做了兼容处理。

IDEA 中进入 `Settings → Build, Execution, Deployment → Build Tools → Maven`，将 `Maven home path` 设为项目的 Maven Wrapper，`JDK for importer` 使用 JDK 17，再执行 Reload。IDEA 2025.1.7 的 Maven 导入器在本机加载原先的 Maven 3.10.2 时出现 `ArtifactHandlerManager` 注入错误，因此项目固定到 3.9.11。

也可以在 IDEA 中打开本目录的 `pom.xml`，选择 JDK 17，等待 Maven 导入后运行 `com.shiwu.mall.ShiwuMallBackendApplication`。

默认端口为 8080，配置位于 `src/main/resources/application.yml`。停止终端里的应用可按 `Ctrl + C`。

## Hello 接口

```http
GET http://127.0.0.1:8080/api/h5/test/hello
Accept: application/json
```

无需登录，不需要查询参数或请求体。成功返回 HTTP 200、`Content-Type: application/json`：

```json
{
  "code": 0,
  "message": "成功",
  "data": {
    "message": "你好，拾物商城后端！"
  },
  "requestId": "服务端生成的请求编号"
}
```

PowerShell 验证：

```powershell
Invoke-RestMethod -Uri 'http://127.0.0.1:8080/api/h5/test/hello'
```

## 与 H5 商城联调

1. 启动本后端应用。
2. 在 `shiwu-mall-front-h5-vue` 目录执行 `pnpm.cmd dev`。
3. 确认前端的 `API_PROXY_TARGET` 是 `http://127.0.0.1:8080`；若修改环境文件，需要重启 Vite。
4. 打开 <http://localhost:5174> 查看商城首页，注册、登录与个人中心通过代理调用后端。
5. 如需单独验证 Hello，访问 <http://localhost:5174/api/h5/test/hello>，检查成功 JSON；首页不再提供接口测试区。

请求链路：页面 → Axios → Vite `/api` 代理 → 对应 Controller → JSON → 页面。

浏览器请求的是前端域名下的 `/api`，开发代理再转发到 8080，因此当前联调无需额外配置后端 CORS。

## 代码位置

```text
src/main/java/com/shiwu/mall/
├── ShiwuMallBackendApplication.java
├── common/
│   ├── config/                        # 公共 Web、认证链、双 Session 配置
│   ├── controller/                    # 全局 Servlet 错误入口
│   ├── dto/request/                   # 共用登录请求
│   ├── dto/vo/                        # CsrfVO、校验错误 VO
│   ├── exception/                     # ErrorCode、CommonErrorCode、公共异常及全局处理
│   ├── response/                      # ApiResponse 基础响应容器
│   ├── security/                      # 公共会话与认证流程
│   ├── util/                          # IdGenerator、RedisUtil
│   └── web/                           # 请求编号、访问日志与脱敏
├── admin/
│   ├── controller/admin/              # 管理端登录、账号及角色接口
│   ├── service/                       # 管理员认证、账号新增授权及角色权限菜单服务
│   ├── dto/request/                   # ChangeStatusRequest
│   ├── dto/vo/                        # AdminMeVO、AccountVO、PageVO 等
│   ├── entity/                        # AdminUser
│   ├── mapper/                        # AdminUserMapper
│   ├── exception/                     # AdminErrorCode
│   ├── config/                        # 管理员初始化
│   └── security/                      # AdminPrincipal
├── member/
│   ├── controller/h5/                 # 会员注册登录接口
│   ├── service/                       # 会员认证与注册服务
│   ├── dto/request/                   # RegisterRequest
│   ├── dto/vo/                        # MemberMeVO
│   ├── entity/                        # MemberUser
│   ├── mapper/                        # MemberUserMapper
│   ├── exception/                     # MemberErrorCode
│   └── security/                      # MemberPrincipal
└── test/
    ├── controller/h5/HelloController.java
    ├── dto/vo/HelloVO.java
    └── exception/TestErrorCode.java
```

`@RestController` 让返回对象序列化为 JSON；类上的 `/api/h5/test` 与方法上的 `/hello` 组合成完整路径。`HelloVO` 是业务数据，放在统一 `ApiResponse<HelloVO>` 的 `data` 内。

业务模块按职责分层：`controller.h5`、`controller.admin`、`service`、`dto.request`、`dto.vo`、`entity`、`mapper`、`exception`，以及按需创建的 `enums`、`constant`、`config`。ErrorCode 契约及实现属于异常体系，归入对应模块的 `exception` 包；`enums` 只放业务枚举。Service 直接使用具体类，不额外建立接口和 impl；公共认证策略契约 `RealmAccountService` 保留，供独立身份域接入。业务响应及嵌套响应数据使用 `XxxVO`，请求体使用 `XxxRequest`，基础响应容器单独使用 `common.response.ApiResponse<T>`，数据库实体不直接返回前端

## 公共响应与模块错误码

统一 JSON 包含 `code`、`message`、`data`、`requestId`。`code` 使用 Java `int`，JSON 中也是数字：`0` 表示成功，非零表示失败，`-1` 表示服务端异常。前端使用 `code === 0` 判断成功，按错误码处理业务问题，不按中文提示判断。

- `common.exception.ErrorCode` 只规定整数错误码和默认提示，不关联 HTTP 状态。
- `CommonErrorCode` 仅维护校验、通用请求错误、认证授权和系统异常，不逐项映射 HTTP 状态。
- 每个业务模块维护自己的枚举，例如 `test.exception.TestErrorCode`；后续增加 `product.exception.ProductErrorCode`、`order.exception.OrderErrorCode`。
- 错误码按模块分配区间：公共错误使用 `10000—19999`，测试模块使用 `20000—29999`；商品、订单等后续模块各自分配新的区间。模块间保持唯一，发布后不随意修改或复用。
- 公共包不导入具体业务模块；新增业务错误码不需要修改全局异常处理器。

模块枚举实现 `ErrorCode`，使用 Lombok 生成构造方法和 getter，只维护数字与提示：

```java
/**
 * 维护测试模块错误码
 */
@Getter
@AllArgsConstructor
public enum TestErrorCode implements ErrorCode {

    RESOURCE_NOT_FOUND(20000, "测试资源不存在"),
    STATE_CONFLICT(20001, "测试资源状态不允许此操作");

    private final int code;

    private final String message;
}
```

业务代码直接抛出：

```java
throw new BusinessException(TestErrorCode.STATE_CONFLICT);
```

`BusinessException` 跨模块复用，只携带模块的 `ErrorCode`，不维护 HTTP 状态字段或相关构造方法。业务失败默认返回 HTTP 200，前端按 `code` 判断；上例的响应为：

```json
{
  "code": 20001,
  "message": "测试资源状态不允许此操作",
  "data": null,
  "requestId": "对应日志中的请求编号"
}
```

框架错误保留框架默认的 HTTP 状态和必要响应头，例如参数错误 400、未知路由 404、不支持的方法 405 及其 `Allow` 响应头。框架请求错误统一使用 `REQUEST_ERROR(10001, "请求不符合接口要求")`，不再把 404、405、415 等分别转换成不同的业务错误码。字段校验失败返回 `10000`，服务端异常返回 `-1` 和 HTTP 500。

`GlobalExceptionHandler` 中的 `HttpStatusCode` 参数来自 Spring 的重写方法签名，仅用于保留框架传入的状态及区分服务端异常；业务枚举、业务异常和业务调用方均不依赖它。

## 参数校验与异常边界

已引入 `spring-boot-starter-validation`。请求 DTO 可以使用 Jakarta Validation 注解，并在 Controller 参数上启用 `@Valid`，例如：

```java
/**
 * 接收创建资源的请求参数
 */
@Data
public class CreateRequest {

    @NotBlank(message = "名称不能为空")
    private String name;
}
```

Controller 方法参数使用 `@Valid @RequestBody CreateRequest request`。字段错误返回 `VALIDATION_ERROR(10000, "请求参数校验失败")`，详情位于 `data.errors`：

```json
{
  "code": 10000,
  "message": "请求参数校验失败",
  "data": {
    "errors": [{ "field": "name", "message": "名称不能为空" }]
  },
  "requestId": "对应日志中的请求编号"
}
```

错误详情不返回被拒绝的原始值。无效 JSON、缺少参数、类型转换失败等统一返回通用请求错误 `10001`。返回值校验失败属于服务端错误，返回 `-1`。

`GlobalExceptionHandler` 使用 `@RestControllerAdvice` 处理 MVC 异常；`GlobalErrorController` 处理 Servlet `/error` 转发作为兜底。未知异常在服务端记录完整堆栈，前端只收到安全提示，不包含数据库信息、堆栈或异常类名。

Spring Security 的认证、授权和 CSRF 边界通过独立处理器输出同一 JSON 协议；方法授权错误也保留 HTTP 403，认证依赖故障返回安全的 HTTP 503、code -1。ERROR 分派允许错误兜底保留真实框架状态。

## 请求编号

`RequestIdFilter` 为每个请求生成 UUID，写入响应头 `X-Request-Id`、响应 JSON 的 `requestId` 和 SLF4J MDC。日志格式已经包含该编号，方便把页面错误与服务端日志关联。

调用方可以传入 `X-Request-Id`：仅接收 1—64 位字母、数字、点、下划线和连字符，且首位必须为字母或数字；其他值会重新生成。请求结束时清理或恢复 MDC，避免线程复用时串号。异步线程、消息队列的上下文传播在引入对应功能时处理。

## 统一请求响应日志

`WebFilterConfiguration` 先注册请求编号过滤器，再注册 `HttpAccessLogFilter`。普通同步接口在统一入口打印请求与最终响应，不需要各个 Controller 重复打印：

```text
[接口请求处理]接收请求, method=GET, path=/api/h5/test/hello, query=[无查询参数], body=[空正文], requestId=...
[接口请求处理]请求处理完成, method=GET, path=/api/h5/test/hello, status=200, costMs=3, body={"code":0,...}, requestId=...
```

请求日志在业务处理后输出，以便读取业务已经消费的正文，不会额外预读请求体。响应日志记录状态、耗时及正文，Servlet 错误转发会记录最终错误响应。日志使用 UTF-8 编码，MDC 中也带有同一个请求编号。

`HttpLogSanitizer` 递归脱敏 JSON 和查询参数中的密码、令牌、手机号等常见敏感字段。不记录认证头和 Cookie；非 JSON、无效 JSON、超过上限的正文只记录省略说明。字段脱敏基于名称，新增敏感字段时应同步维护规则。

`app.http-log.max-body-bytes` 默认 `4096`，允许范围为 `1—65536` 字节。请求与响应仅保留有限的日志副本，不截断实际接口数据或下载内容。当前异步请求只在初次分派返回时记录状态与耗时，省略异步正文；后续接入异步接口、SSE 时再补充完成事件日志与上下文传播。

业务关键日志统一使用 `[业务名称处理]描述, key1={}, key2={}` 格式；全局异常处理已有 `[业务异常处理]`、`[参数校验处理]`、`[系统异常处理]` 等前缀。

## 多实例部署约定

后续业务默认支持多 Pod：关键状态使用共享 MySQL、Redis 或对象存储，并发操作考虑事务、唯一约束、原子命令和幂等。当前基础会话、限流及版本校验支持共享状态，多实例的雪花节点分配、可信代理、Redis 高可用及滚动发布兼容仍需随部署方案验证。

## Redis 公共工具

`common.util.RedisUtil` 使用 `@RequiredArgsConstructor` 注入 `StringRedisTemplate` 和统一的 JSON `ObjectMapper`，通过 Spring 注入后使用：

```java
redisUtil.set("shiwu-mall:common:demo:message", "你好，拾物", Duration.ofMinutes(5));
String message = redisUtil.get("shiwu-mall:common:demo:message");
long count = redisUtil.increment("shiwu-mall:common:demo:counter", 1, Duration.ofMinutes(1));
```

- `set`、`get`：字符串读写，未命中返回 null，写入显式设置有效期
- `setJson`、`getJson`：对象及 TypeReference 泛型 JSON 读写，格式错误向上抛出
- `exists`、`delete`、`expire`：键检查、明确键列表删除及有效期调整
- `getExpire`：剩余秒数，-1 表示永久键，-2 表示不存在
- `setIfAbsent`：原子占位写入与设置有效期
- `increment`：Lua 原子递增并设置初始过期窗口，后续调用不延长已有窗口

Redis 键统一使用 `shiwu-mall:{模块名}:{具体功能}` 格式，每个模块在自己的 `constant.RedisKeyConstant` 中维护前缀和功能键，公共键使用 `common.constant.RedisKeyConstant`。工具不吞掉 Redis 异常，同步返回值接口不用于事务排队或管道回调；复杂分布式锁采用独立方案，登录 Session 仍由 Spring Session 管理。测试使用 Redis 15 号库的随机独占键，覆盖两个工具实例并发调用，仅清理本次测试键。

## 后台操作审计

后台用户、角色、权限和菜单等变更通过 `@AuditOperation` 横向切面记录到 `shiwu_admin_audit_log`。审计写入异步执行，不记录登录和退出；审计请求数据已脱敏，查询页面只对超级管理员开放。业务成功在事务提交后记录，业务异常和系统异常记录对应结果码，审计写入失败不会影响主流程。

## 代码规范

DTO 使用普通字段和 Lombok `@Data`，不使用 `record`。类和方法添加简单的中文多行 JavaDoc，注释末尾不加句号；类体开头留空行，字段之间留空行。`if`、循环等代码块始终添加 `{}`。后续维护约定见本目录的 `AGENTS.md`。

纯依赖注入使用 `@RequiredArgsConstructor` 和 `final` 字段，字段使用明确名称，例如 `LoginFlow loginFlow`、`AdminPermissionService adminPermissionService`、`JdbcTemplate jdbcTemplate`、`PasswordEncoder passwordEncoder`。带初始化、校验、父类调用或 `@Value` 参数的构造方法保留必要逻辑。两端会话仓库的字段保留 `@Qualifier`，由 `lombok.config` 将其复制到生成的构造参数，确保分别注入正确仓库。

VO 局部变量使用对应类型名，例如 `CsrfVO csrfVO`、`SummaryVO summaryVO`、`PageVO pageVO`，简单上下文也可使用 `vo`；VO 集合使用 `menuVOs` 等名称。DTO、实体及基础响应类的字段添加中文多行 JavaDoc，按需说明状态值、ID 表示方式及关键约束，注释放在字段注解之前，末尾不加句号。

## 验证与打包

```powershell
.\mvnw.cmd verify
java -jar .\target\shiwu-mall-backend-1.0.0-SNAPSHOT.jar
```

测试会启动随机端口的真实 Spring Boot 服务，验证成功响应、模块业务异常、字段校验、无效 JSON、HTTP 错误、系统异常脱敏、Servlet 错误兜底和请求编号；还会验证 MDC 的清理与恢复。异常演示端点只存在于 `src/test/java/contract/fixture`，不会打包为生产接口。测试不占用本地 8080，使用 H2 MySQL 模式与真实 Redis 6379 的 15 号库。测试会话和限流键有随机独立前缀，逐项清理自己创建的会话，不执行 flushDB。H2 验证不能代替实际 MySQL 约束和事务验收。
