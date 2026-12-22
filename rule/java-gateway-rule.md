# Java 网关编码规范

## 1. 技术栈

基础技术栈遵循 [java-service-rule.md](./java-service-rule.md) 第 1 节，网关专属技术栈：

| 项 | 版本 |
|---|---|
| 框架 | Spring Boot 3.4+ / Spring Cloud 2024+ |
| 网关 | Spring Cloud Gateway (WebFlux) |
| Redis | Spring Data Redis Reactive + Lettuce（响应式） |
| 限流 | Bucket4j |
| 熔断 | Resilience4j |
| 分布式锁 | ShedLock (Redis) |
| API 文档 | springdoc-openapi (WebFlux) |
| MCP | Spring AI MCP Starter |
| 测试 | JUnit 5 + Mockito + WireMock + Testcontainers |

- 禁止依赖：Nacos / XXL-Job / Fastjson 1.x / JUnit 3/4

## 2. 项目结构

```
gate-gateway/
├── gateway-core                  # 核心启动、公共配置、统一异常、上下文
├── gateway-route                 # 路由管理 + LoadBalancer 实例管理
├── gateway-auth                  # 统一认证鉴权插件体系 (AuthProvider SPI)
├── gateway-security              # Header 清洗、签名、防重放、IP 白名单
├── gateway-observability         # Trace、Metrics、AccessLog、审计日志
├── gateway-traffic               # 限流、熔断、重试
├── gateway-delivery              # License、健康检查、配置中心、注册接口
├── gateway-mcp                   # MCP Server / MCP Client 接入
└── gateway-admin-api             # 网关控制台 API
```

## 3. 认证鉴权

- 所有认证方式实现 `AuthProvider` SPI 接口
- `AuthProvider` 方法：`supports(exchange)` / `authenticate(exchange)` / `buildPrincipal(result)` / `name()`
- 认证通过后统一返回 `GatewayPrincipal` 对象，包含 userId、userName、tenantId、roles、sourceAuthType 等
- 认证结果通过 `PrincipalHeaderWriter` 统一注入 Header，禁止各 Provider 自行拼接
- `UnifiedAuthGatewayFilterFactory` 作为唯一入口调度，路由配置中通过 `providers` 指定
- 身份 Header 注入前，必须先由 `SecurityHeaderFilter` 清洗所有 `X-User-*`、`X-Org-*`、`X-Cust-*` 等内部 Header
- 认证失败使用 `AuthErrorResponse` 统一响应，禁止各自返回不同格式的错误

## 4. 路由与实例

- 路由定义表 `t_gtw_route_config`，每个服务一行
- 实例表 `t_gtw_service_instance`，每个节点一行，支持 weight / version_tag / region
- `DbRouteDefinitionLocator` 从数据库读取路由，`DbServiceInstanceListSupplier` 从数据库读取实例
- 路由缓存支持按需刷新（收到 Redis Pub/Sub 后清除缓存）

## 5. 配置中心

- 网关内嵌 ConfigController，暴露 `/_config/register` / `/_config/fetch` / `/_config/refresh`
- 各微服务通过 `gateway-config-client` SDK 自动注册并拉取配置
- SDK 内置 bootstrap-key，启动时完成 RSA 密钥对生成 → 注册交换 token → 签名拉取，全程透明
- 配置表增加 `secret_level` 字段（normal / sensitive / critical），critical 级别的配置（密码等）不经过网络传输
- Nginx 层配置 `/_config` 内网 IP 白名单

## 5a. 数据库兼容性

网关核心表（`t_gtw_route_config`、`t_gtw_service_instance`）需兼容 PostgreSQL 和 MySQL：

- 使用 MyBatis-Flex 的 `BaseMapper` 和 `QueryWrapper`，禁止手写 SQL
- DDL 遵循 [prompt-db-compatibility.md](./prompt-db-compatibility.md) 第三至七节
- PostgreSQL 使用 Schema 隔离：`gate_gateway.t_gtw_route_config`，MySQL 使用 Database 隔离
- 禁止使用反引号、`INSERT IGNORE`、`REPLACE INTO`、`GROUP_CONCAT` 等 MySQL 独有语法
- 布尔字段统一用 `SMALLINT`，时间字段统一用 `TIMESTAMP`
- 注释统一用 `COMMENT ON TABLE/COLUMN` 语法

## 6. MCP Tool 开发

### 6.1 方法命名

- 方法名 = 动词 + 业务对象，禁止加 Tool 后缀
- 示例：`getDeviceStatus()` / `batchUpdateDeviceConfig()`，禁止 `getDeviceStatusTool()`

### 6.2 @McpTool description 规则

- 功能描述：一句话说清"做什么"
- 返回值说明：返回什么数据
- 副作用说明：写操作必须注明（如"会真实下发指令到硬件，不可撤回"）
- 权限提示：如"需要设备管理权限"

### 6.3 DTO + @Schema（内部自研 API，参数复杂时强制使用）

- 每个字段必须包含：description（含单位/范围/格式）、example
- 枚举字段必须标注 allowableValues
- 数值字段标注 minimum / maximum
- 集合字段标注 minItems / maxItems
- DTO 嵌套不超过 3 层
- 参数 ≥ 3 个或有嵌套结构时禁止平铺参数

### 6.4 @McpToolParam（简单 API，≤3 个基本类型）

- description 必须写清楚：枚举值列表 + 含义、格式模板 + 示例、单位 + 范围、true/false 含义、不传时的默认行为

### 6.5 返回值

- 简单返回在 description 中说明结构
- 复杂返回使用 DTO + @Schema
- 写操作的错误码在 description 中说明

### 6.6 禁止项

- 禁止 description 复制字段名（如 `name` → 描述写"name"）
- 禁止参数超过 5 个时不用 DTO
- 禁止写操作不注明风险

## 7. 运行时调用链顺序

```
SecurityFilter → TraceIdFilter → RateLimitFilter → 
AuthFilter → RouteFilter → CircuitBreakerFilter → AuditFilter → 转发
```

- SecurityFilter 最先执行（order = HIGHEST_PRECEDENCE + 10）
- 所有 GlobalFilter 实现 Ordered 接口，显示指定 order
- 禁止在 Filter 中做阻塞调用，使用 WebClient

## 8. 日志与可观测

- 审计日志默认不缓存 body，按规则采样
- body 缓存上限 64KB，仅限 JSON 类型
- 日志通过 Reactor 上下文异步发送到 RabbitMQ，不阻塞主链路
- 日志中敏感字段（密码、Token、手机号）正则脱敏
- Prometheus 指标：`gateway_requests_total` / `gateway_request_duration_seconds` / `gateway_auth_failures_total` / `gateway_rate_limited_total`
- 链路追踪使用 Micrometer Tracing + OpenTelemetry，traceId 通过 `X-Trace-Id` Header 透传
- 日志输出 JSON 格式（Logstash Encoder）

## 9. 安全

- 请求进入网关后立即清洗内部 Header（`X-User-*`、`X-Org-*`、`X-Cust-*`、`X-Root-*`、`X-Access-*`、`X-Role-*`）
- 身份 Header 由 `PrincipalHeaderWriter` 统一注入，不得自行拼接
- OpenAPI 和设备接口校验 timestamp（±5min）+ nonce 唯一性防重放
- CORS 统一配置，禁止输出 `*`
- Actuator 端点隔离到单独端口或防火墙
- 请求体大小限制：16MB

## 10. 前端微前端静态资源路由

网关需为 Qiankun 微前端架构提供静态资源路由支持。

### 10.1 路由规则

网关应配置以下路由规则，将前端请求转发到对应的静态资源服务：

| 路由前缀 | 目标 | 说明 |
|----------|------|------|
| `/main/*` | 主框架静态资源 | app-main 前端构建产物（入口 HTML、JS、CSS） |
| `/{子应用短码}/*` | 子应用静态资源 | 各业务域前端的构建产物，如 `/dev/*` → mid-device 前端 |
| `/api/{子应用短码}/*` | 子应用后端 API | 如 `/api/device/*` → mid-device 后端服务 |

### 10.2 路由配置示例

路由配置表 `t_gtw_route_config` 中应包含以下典型条目：

| 路由 ID | 前缀 | 目标服务 | 路由类型 | 说明 |
|---------|------|----------|----------|------|
| route-main-fe | /main | app-main | STATIC | 主框架静态资源 |
| route-dev-fe | /dev | mid-device-fe | STATIC | 设备管理子应用前端 |
| route-dev-api | /api/device | mid-device | API | 设备管理后端 API |
| route-auth-api | /api/auth | base-auth | API | 认证中心 API |

### 10.3 静态资源缓存

- 主框架入口 HTML：禁止缓存（`Cache-Control: no-cache`）
- 子应用入口 HTML：禁止缓存
- JS/CSS 等带 hash 的资源：长期缓存（`Cache-Control: public, max-age=31536000, immutable`）

### 10.4 跨域配置

- 主框架与子应用部署在不同域名或端口时，网关需统一处理跨域
- 子应用的静态资源请求通过网关转发，不直接暴露子应用部署地址
- 子应用 API 请求也经网关转发，CORS 策略在网关层统一配置