# 数据库兼容性约束（大模型 Prompt 规则）

> 用途：生成兼容 PostgreSQL 15+ 和 MySQL 8.0 的代码时作为上下文注入。

## 一、核心原则

目标：一套代码兼容双库。策略：95% 靠 MyBatis-Flex 方言自动适配，5% 手写 SQL 需人工约束。

## 二、数据库隔离架构

### PostgreSQL
采用"一个 PG 实例 + 一个固定 Database + 多个 Schema"：

```
PostgreSQL Instance
  └── Database: maindb（固定连接入口）
        ├── Schema: gate_gateway（网关核心）
        ├── Schema: gate_auth（认证）
        └── Schema: {服务短码}（各微服务）
```

连接配置：`jdbc:postgresql://host:5432/maindb?currentSchema={schema_name}`

### MySQL
各微服务独立 Database：`jdbc:mysql://host:3306/{database_name}?useSSL=false`

### SQL 引用
PG：`schema_name.table_name`；MySQL：`database_name.table_name`。写法一致，迁移只需替换前缀。

## 三、DDL 类型映射

| 概念 | 兼容写法 |
|------|----------|
| 主键（低并发） | `id BIGINT PRIMARY KEY`（MyBatis-Flex 自动适配自增） |
| 主键（高并发） | `id VARCHAR(32) PRIMARY KEY` |
| 布尔值 | `SMALLINT DEFAULT 0` |
| 时间 | `TIMESTAMP` |
| 大文本 | `TEXT` |

## 四、DDL 统一写法

```sql
CREATE TABLE {prefix}.t_{shortcode}_{table_name} (
    id              VARCHAR(32)    PRIMARY KEY,
    enabled         SMALLINT       DEFAULT 1,
    create_time     TIMESTAMP,
    update_time     TIMESTAMP,
    del_flag        SMALLINT       DEFAULT 0,
    creator         VARCHAR(100)   DEFAULT '',
    creator_id      VARCHAR(32)    DEFAULT '',
    modifier        VARCHAR(100)   DEFAULT '',
    modifier_id     VARCHAR(32)    DEFAULT ''
);

COMMENT ON TABLE  {prefix}.t_{shortcode}_{table_name}            IS '表注释';
COMMENT ON COLUMN {prefix}.t_{shortcode}_{table_name}.enabled     IS '启用状态：1=启用 0=停用';
```

注释统一用 `COMMENT ON TABLE/COLUMN` 语法（PG 原生，MySQL 8.0+ 支持）。

## 五、SQL 语法兼容性

### 禁止（MySQL 独有）
反引号 `` ` ``、`INSERT IGNORE`、`REPLACE INTO`、`ON DUPLICATE KEY UPDATE`、`GROUP_CONCAT()`、`FIND_IN_SET()`、`IFNULL()`、`IF()`、`AUTO_INCREMENT`、`TINYINT(1)`、`ENGINE=InnoDB`、`CHARSET utf8mb4`、行内 `COMMENT 'xxx'`

### 推荐（双库兼容）
`COALESCE()`、`CONCAT()`、`CASE WHEN`、`CAST(x AS type)`、`LIMIT ? OFFSET ?`、`NOW()`/`CURRENT_TIMESTAMP`、`DISTINCT`、`JOIN`、`UNION ALL`、`EXISTS`

## 六、数据迁移约束

- 变更脚本：`xxx.sql`（兼容双库）或使用 Flyway/Liquibase
- 禁止在代码中直接修改表结构
- 连接配置通过环境变量注入，禁止硬编码

## 七、实体类映射

- 字段名驼峰映射数据库下划线，使用 `@Column`
- 主键用 `@Id`
- 逻辑删除用 `@Column(isLogicDelete = true)`

