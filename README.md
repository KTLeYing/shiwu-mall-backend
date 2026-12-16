# shiwu-mall-backend
拾物商城-后端

## 当前实现

- Java 17 + Spring Boot 4.2.0 + Spring MVC，使用 Maven 构建。
- 已提供首次前后端联调的 Hello 接口。
- 公共基础能力包含统一响应、通用错误码、业务异常、全局异常处理、参数校验、请求编号和统一请求响应日志。
- 本阶段使用现有 Java 17，原设计方案中的 Java 21 留待后续升级。
- MySQL、Redis、登录认证及业务模块随后续功能加入；当前启动不依赖数据库。

## 启动

在本目录打开 PowerShell：

```powershell
java -version
.\mvnw.cmd spring-boot:run
```

Maven Wrapper 固定使用 Maven 3.9.11，首次运行会下载 Maven 和项目依赖，需要网络。`mvnw.cmd` 对 Windows 中普通 `.m2` 目录的空符号链接目标做了兼容处理。

IDEA 中进入 `Settings → Build, Execution, Deployment → Build Tools → Maven`，将 `Maven home path` 设为项目的 Maven Wrapper，`JDK for importer` 使用 JDK 17，再执行 Reload。IDEA 2025.1.7 的 Maven 导入器在本机加载原先的 Maven 3.10.2 时出现 `ArtifactHandlerManager` 注入错误，因此项目固定到 3.9.11。

也可以在 IDEA 中打开本目录的 `pom.xml`，选择 JDK 17，等待 Maven 导入后运行 `com.shiwu.mall.ShiwuMallBackendApplication`。

默认端口为 8080，配置位于 `src/main/resources/application.yaml`。停止终端里的应用可按 `Ctrl + C`。

## Hello 接口

```http
GET http://127.0.0.1:8080/api/v1/store/hello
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
Invoke-RestMethod -Uri 'http://127.0.0.1:8080/api/v1/store/hello'
```

## 与 H5 商城联调

1. 启动本后端应用。
2. 在 `shiwu-mall-front-h5-vue` 目录执行 `pnpm.cmd dev`。
3. 确认前端的 `API_PROXY_TARGET` 是 `http://127.0.0.1:8080`；若修改环境文件，需要重启 Vite。
4. 打开 <http://localhost:5174>，点击“测试后端接口”。
5. 页面应展示“接口调用成功”和后端返回的消息。

请求链路：页面 → Axios → Vite `/api` 代理 → `HelloController` → JSON → 页面。

浏览器请求的是前端域名下的 `/api`，开发代理再转发到 8080，因此当前联调无需额外配置后端 CORS。

## 代码位置

```text
src/main/java/com/shiwu/mall/
├── ShiwuMallBackendApplication.java   # 启动类，扫描下级包中的组件
├── common/
│   ├── response/                      # ApiResponse、字段校验错误结构
│   ├── exception/                     # ErrorCode、通用错误码、BusinessException、全局处理
│   └── web/                           # 请求编号、统一接口日志、脱敏、Servlet 错误兜底
└── test/
    ├── controller/HelloController.java # 请求路径映射与接口实现
    ├── dto/HelloResponse.java          # 返回给前端的数据结构
    └── exception/TestErrorCode.java    # 由 test 模块独立维护的错误码示例
src/main/resources/application.yaml    # 应用名与服务端口
src/test/java/com/shiwu/mall/test/HelloEndpointTests.java
```

`@RestController` 让返回对象序列化为 JSON；类上的 `/api/v1/store` 与方法上的 `/hello` 组合成完整路径。`HelloResponse` 是业务数据，放在统一 `ApiResponse<HelloResponse>` 的 `data` 内。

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

登录功能尚未接入。后续 Spring Security 过滤器中的认证、授权异常，需要在其 `AuthenticationEntryPoint` 和 `AccessDeniedHandler` 中输出同一协议，不能只依赖 Controller Advice。

## 请求编号

`RequestIdFilter` 为每个请求生成 UUID，写入响应头 `X-Request-Id`、响应 JSON 的 `requestId` 和 SLF4J MDC。日志格式已经包含该编号，方便把页面错误与服务端日志关联。

调用方可以传入 `X-Request-Id`：仅接收 1—64 位字母、数字、点、下划线和连字符，且首位必须为字母或数字；其他值会重新生成。请求结束时清理或恢复 MDC，避免线程复用时串号。异步线程、消息队列的上下文传播在引入对应功能时处理。

## 统一请求响应日志

`WebFilterConfiguration` 先注册请求编号过滤器，再注册 `HttpAccessLogFilter`。普通同步接口在统一入口打印请求与最终响应，不需要各个 Controller 重复打印：

```text
[接口请求处理]接收请求, method=GET, path=/api/v1/store/hello, query=[无查询参数], body=[空正文], requestId=...
[接口请求处理]请求处理完成, method=GET, path=/api/v1/store/hello, status=200, costMs=3, body={"code":0,...}, requestId=...
```

请求日志在业务处理后输出，以便读取业务已经消费的正文，不会额外预读请求体。响应日志记录状态、耗时及正文，Servlet 错误转发会记录最终错误响应。日志使用 UTF-8 编码，MDC 中也带有同一个请求编号。

`HttpLogSanitizer` 递归脱敏 JSON 和查询参数中的密码、令牌、手机号等常见敏感字段。不记录认证头和 Cookie；非 JSON、无效 JSON、超过上限的正文只记录省略说明。字段脱敏基于名称，新增敏感字段时应同步维护规则。

`app.http-log.max-body-bytes` 默认 `4096`，允许范围为 `1—65536` 字节。请求与响应仅保留有限的日志副本，不截断实际接口数据或下载内容。当前异步请求只在初次分派返回时记录状态与耗时，省略异步正文；后续接入异步接口、SSE 时再补充完成事件日志与上下文传播。

业务关键日志统一使用 `[业务名称处理]描述, key1={}, key2={}` 格式；全局异常处理已有 `[业务异常处理]`、`[参数校验处理]`、`[系统异常处理]` 等前缀。

## 代码规范

DTO 使用普通字段和 Lombok `@Data`，不使用 `record`。类和方法添加简单的中文多行 JavaDoc，注释末尾不加句号；类体开头留空行，字段之间留空行。`if`、循环等代码块始终添加 `{}`。后续维护约定见本目录的 `AGENTS.md`。

## 验证与打包

```powershell
.\mvnw.cmd verify
java -jar .\target\shiwu-mall-backend-1.0.0-SNAPSHOT.jar
```

测试会启动随机端口的真实 Spring Boot 服务，验证成功响应、模块业务异常、字段校验、无效 JSON、HTTP 错误、系统异常脱敏、Servlet 错误兜底和请求编号；还会验证 MDC 的清理与恢复。异常演示端点只存在于 `src/test/java/contract/fixture`，不会打包为生产接口。测试不占用本地 8080，也不依赖外部服务。
