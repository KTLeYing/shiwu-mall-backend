# 后端开发约定

- 直接在当前 main 分支开发，不创建其他分支或 worktree
- 业务模块统一分层：controller 下按 h5、admin 区分端，service 直接使用具体类，不额外建立接口及 impl；dto 下分 request、vo，数据库实体放 entity，Mapper 放 mapper；ErrorCode 契约及实现归入对应模块的 exception 包，enums 仅放业务枚举，constant、config 按实际职责和需要建立
- 请求体使用 XxxRequest，业务响应数据类使用 XxxVO；基础响应容器单独使用 common.response.ApiResponse，不按业务 VO 命名或放入 dto.vo，业务专属 DTO 放所属业务模块，共用 DTO 放 common.dto；数据库实体不直接作为接口响应
- 数据库脚本放在 src/main/resources/db，使用普通业务文件名，如 authentication_schema.sql、authentication_init.sql；不使用 Flyway、migration 目录或 V1 等版本前缀，正常环境手动初始化
- 表名使用 shiwu_模块_具体用途；MySQL 建表使用反引号、中文字段与表注释，每条 SQL 之间留空行
- 仅主键 id 设置 NOT NULL，其他字段允许 NULL 且配置默认值；不设置外键，保留必要的主键、唯一及普通索引，业务校验关联有效性和必填字段
- 业务新增主键统一使用 common.util.IdGenerator.nextId()，返回 Long，内部复用 MyBatis-Plus 雪花生成器；业务代码不直接调用 IdWorker，不使用数据库自增，对外 ID 使用字符串，初始化字典保留固定 ID
- 所有表包含 create_time、update_time、create_by、update_by，时间默认 CURRENT_TIMESTAMP，不设置自动更新时间，业务显式维护更新审计信息；可空字段读取时避免拆箱空指针，认证数据不完整时拒绝认证

- 保持 Java 17 与 Maven Wrapper 3.9.11，未经任务要求不升级基础版本。
- 统一响应的 code 使用 int：0 成功，非零失败，-1 服务端异常。
- 公共错误码使用 10000—19999；测试模块使用 20000—29999。新增业务模块独立维护 ErrorCode 枚举并分配不重叠区间，不将业务错误集中塞入公共枚举。
- 错误枚举仅维护整数 code 和中文 message，例如 VALIDATION_ERROR(10000, "请求参数校验失败")。BusinessException 只携带 ErrorCode，不指定 HTTP 状态，不维护 HTTP 状态到业务错误码的逐项映射。
- DTO 使用普通类、独立字段和 Lombok @Data，避免 record。枚举、异常等按职责使用 @Getter，不为不可变对象生成无意义的 setter。
- 仅执行依赖赋值的构造方法使用 @RequiredArgsConstructor 和 final 字段；带初始化、校验、父类调用或 @Value 参数的构造方法保留必要逻辑。使用 @Qualifier 的依赖将注解放在字段上，由项目 lombok.config 复制到生成的构造参数
- 依赖字段与参数使用明确名称，例如 loginFlow、adminPermissionService、memberAccountService、jdbcTemplate、passwordEncoder、adminSessionRepository，避免 flow、permissions、accounts、jdbc、encoder、sessions 等泛称或缩写
- VO 局部变量按类型或职责命名，例如 csrfVO、summaryVO、pageVO、adminMeVO，简单上下文可使用 vo，不使用 response 或 XxxResponse 命名 VO 变量；集合使用 menuVOs、fieldViolationVOs 等名称，HTTP 响应对象按其传输职责命名
- DTO、实体及基础响应类的字段使用中文多行 JavaDoc，说明字段含义，状态值、ID 表示方式及关键约束按需补充；注释放在字段注解之前，末尾不加句号
- 类、接口、构造方法和方法使用简单的中文多行 JavaDoc，禁止把文档注释写在一行，注释末尾不加句号
- 类体开头留一个空行，字段间合理留空行；if、else、循环等控制语句始终使用大括号。
- 业务关键日志使用 SLF4J 参数占位符，格式为 [业务名称处理]描述, key1={}, key2={}。
- 请求与响应日志由 common.web 统一入口维护，统一使用 [接口请求处理] 前缀，以“接收请求”和“请求处理完成”区分，Controller 不重复打印。敏感字段脱敏，不打印认证头、Cookie；正文保留大小限制，不改变真实请求响应内容。
- 公共组件不得依赖具体业务模块。中文提示面向用户，未知异常只向前端返回安全提示。
- 业务失败按 JSON code 判断，业务异常默认 HTTP 200。框架错误原样保留默认 HTTP 状态和必要响应头；框架请求错误统一返回 REQUEST_ERROR，服务端异常统一返回 -1，不为各个 HTTP 状态定义单独的业务错误码。
- 修改协议时同步 H5 响应解析和文档；通过 Maven verify 验证后端，涉及前端协议时运行 H5 test、lint、build。
