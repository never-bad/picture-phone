# Java 微服务编码规范

## 1. 技术栈

| 项 | 版本 |
|---|---|
| JDK | 21 LTS |
| 框架 | Spring Boot 3.4+ |
| JSON | Jackson |
| 数据访问 | JdbcTemplate / MyBatis-Flex / MyBatis |
| DB 连接池 | HikariCP |
| Redis | Spring Data Redis + Lettuce |
| 消息队列 | RabbitMQ (Spring AMQP) |
| API 文档 | springdoc-openapi (WebMVC/WebFlux) |
| 可观测 | Micrometer + OpenTelemetry |
| 日志 | Logback + Logstash Encoder |
| 测试 | JUnit 5 + Mockito + Testcontainers |
| 构建 | Maven 3.9+ |
| 容器 | Docker (JDK 21 基础镜像) |
| 数据库 | PostgreSQL 15+ |

- 禁止依赖：Fastjson 1.x / JUnit 3/4

## 2. 项目结构

```
{service-name}/
├── src/main/java/com/union/{module}/
│   ├── {Module}Application.java
│   ├── config/          # Spring 配置类
│   ├── controller/      # REST 控制器
│   ├── service/         # 业务逻辑
│   ├── dao/             # 数据访问（JdbcTemplate / MyBatis Mapper）
│   ├── entity/          # 数据实体 / DO
│   ├── dto/             # 数据传输对象（请求/响应）
│   ├── mq/              # RabbitMQ 消息监听/发送
│   └── util/            # 工具类
├── src/main/resources/
│   ├── application.yml  # 启动时由网关 SDK 注入的配置
│   └── logback-spring.xml
├── Dockerfile
└── pom.xml
```

## 3. 网关集成

- 依赖：引入 `gateway-config-client-starter`
- 配置：`gateway.config-url=http://nginx/gateway` + `gateway.app-name={service-name}`
- 禁止在各微服务配置文件中硬编码 DB/Redis/MQ 地址，这些由网关 SDK 启动时自动拉取
- 密码类配置（critical 级别）通过环境变量注入，不走配置中心网络传输

## 4. API 规范

遵循 [api_rule.md](./api_rule.md)，Java 微服务特有约定：

- 使用网关统一入口，所有外部请求通过网关转发
- 认证信息从请求 Header 中读取，网关统一注入身份 Header（`X-User-Id`、`X-User-Name`、`X-Tenant-Id`、`X-Roles`）
- 微服务不自行实现认证逻辑，信任网关注入的 Header

## 5. DDL 规则

遵循 [db_rule.md](./db_rule.md) 和 [microservice_rule.md](./microservice_rule.md) 第 6 节，支持 PostgreSQL 和 MySQL 双数据库兼容：

- 主键：低并发场景用 `id` BIGINT 自增；高并发/大数据用 `id` VARCHAR(32) UUID
- 禁用外键约束，关联关系通过 COMMENT ON COLUMN 说明
- 表级注释使用 `COMMENT ON TABLE`，字段级注释使用 `COMMENT ON COLUMN`
- DDL 完整约束遵循 [prompt-db-compatibility.md](./prompt-db-compatibility.md) 第三至七节

## 5a. 数据库兼容性

微服务数据访问层需兼容 PostgreSQL 和 MySQL：

- 使用 MyBatis-Flex 的 `BaseMapper` 和 `QueryWrapper`，禁止手写 SQL
- 禁止使用反引号 `` ` ``、`INSERT IGNORE`、`REPLACE INTO`、`ON DUPLICATE KEY UPDATE`
- 禁止使用 `GROUP_CONCAT()`、`FIND_IN_SET()`、`IFNULL()`、`IF()` 等 MySQL 独有函数
- 布尔字段统一用 `SMALLINT`（0/1），时间字段统一用 `TIMESTAMP`
- 字符串拼接使用 `CONCAT()`，条件判断使用 `CASE WHEN`，空值处理使用 `COALESCE()`
- PostgreSQL 使用 Schema 隔离（`service_shortcode.table_name`），MySQL 使用 Database 隔离
- 分页查询使用 MyBatis-Flex 的 `Page` + `paginate()`，禁止手写 `LIMIT/OFFSET`
- 实体类字段名驼峰映射到数据库下划线，使用 `@Column` 注解
- 逻辑删除字段使用 `@Column(isLogicDelete = true)`

## 6. 数据访问

- 禁止在 Controller 中直接使用 DAO
- Service 层事务使用 `@Transactional(rollbackFor = Exception.class)`
- 批量操作使用 batch，禁止循环单条执行
- SQL 参数使用具名参数（NamedParameterJdbcTemplate 或 MyBatis @Param），禁止拼接 SQL
- 分页查询统一传入 PageNum/PageSize，返回 total + list 结构

## 7. MQ 消息

- 生产者：消息体为 JSON，必须包含 `traceId` 字段用于链路追踪
- 消费者：使用 `@RabbitListener`，异常处理使用 `RetryInterceptor` 或死信队列
- 禁止在 MQ 监听器中直接抛出未捕获异常导致消息无限重试

## 8. 可观测性

- 每个微服务暴露 Actuator + Prometheus 端点
- 日志统一 JSON 格式（Logstash Encoder），包含 traceId
- 关键业务路径必须打日志（入参、出参、异常），禁止吞异常
- 链路追踪透传：网关注入的 X-Trace-Id 在服务间通过 RestTemplate/WebClient 传递

## 9. 安全

- 信任网关注入的身份 Header，但必须验证 Header 签名（如果网关启用签名）
- 服务内部禁止暴露端口到外网
- 配置文件（application.yml）中禁止明文密码
- 敏感数据脱敏后输出日志

## 10. 测试

- 单元测试使用 JUnit 5 + Mockito，覆盖 Service 层核心逻辑
- 集成测试使用 Testcontainers（PostgreSQL/Redis/RabbitMQ）
- 测试数据使用测试数据库，禁止操作生产数据