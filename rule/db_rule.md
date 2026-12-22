**生成数据库 table - ddl 语句的规则：**

1. 数据库选型由架构设计阶段确认并在 `AGENTS.md` 注明；本规则默认以 MySQL 8.0 为示例；如项目使用 SQLite，则按兼容规则降级处理；如项目使用 PostgreSQL，遵循 [microservice_rule.md](./microservice_rule.md) 第 6 节
2. MySQL 默认 ENGINE: InnoDB；SQLite 忽略该项
3. MySQL 默认 CHARSET: utf8mb4；SQLite 忽略该项
4. MySQL 默认 COLLATE: utf8mb4_general_ci；SQLite 按项目实际需要设置或忽略
5. 固定库名：按具体项目命名；SQLite 建表语句不使用库名前缀
6. 一般高并发或者数据量较大的主键默认使用"id"，varchar(32)，使用uuid生成；低并发的主键默认使用"id"，int(11)，自增
7. 树状结构表主键默认使用"id"，int(11)，自增;子节点默认使用"parent_id"，int(11)记录其父节点id，若本身为超级根则使用：-1为父节点；子节点默认使用"p_tree"，varchar(500)，记录当前节点到根节点的路径，逗号分隔，逗号结尾，且使用此字段创建索引
8. 固有字段(如果用户未指定则默认添加)：
    > - del_flag，tinyint(1)     default 0      comment '删除标志（0代表存在 1代表删除）',
    > - creator，varchar(100)    default ''     comment '创建者',
    > - creator_id，varchar(32)  default ''     comment '创建者id',
    > - create_time，datetime    default null   comment '创建时间',
    > - modifier，varchar(100)   default ''     comment '更新者',
    > - modifier_id，varchar(32) default ''     comment '更新者id',
    > - modify_time，datetime    default null   comment '更新时间',
9. 当表A与表B之间的关联关系为 1:N 时
    > - 在表B中添加字段：a_id，varchar(32)
10. sql文件保存在 /doc/sql/ 文件夹下（中型项目）或 `domains/<domain>/doc/sql/`（大型项目），按模块分类保存，文件名格式为：`{服务短码}.sql`。大型项目按子域拆分为多个文件：
    ```
    domains/{domain}/doc/sql/
    ├── index.md                    # 表清单索引 + 开发状态
    ├── {subdomain-1}.sql           # 子域 1 表结构
    ├── {subdomain-2}.sql           # 子域 2 表结构
    └── ...
    ```
    拆分原则：与后端代码子域边界一致，一个文件不超过 20 张表，每个子域文件保持完整的 DDL 格式。
11. 表名统一使用 t_{服务短码}_{表名小写} 前缀，例如：t_sys_dept
12. 表字段名统一使用下划线命名法
13. 表字段名统一使用小写字母
14. 表字段名避免使用保留字
15. SQLite 兼容规则：
    > - 忽略 `ENGINE`、`CHARSET`、`COLLATE`、库名前缀等 MySQL 专属语法
    > - 不使用字段级 `comment`，字段说明通过 SQL 注释或文档维护
    > - `varchar(n)` 可降级为 `text`，`int(11)` 可降级为 `integer`
    > - `datetime` 可降级为 `text`（ISO8601 字符串）或 `integer`（Unix 时间戳），按项目统一约定
    > - UUID 主键可使用 `text` 存储
    > - SQLite 不支持或语义不同的约束、索引、默认值，按项目实际能力降级处理
16. 当新增或删除表时，需要在文件头部维护表清单，方便快速了解整个模块的表结构。清单格式如下：
```sql
-- =============================================
-- 模块：模块名称（模块编码）
-- 表清单：
-- 表中文名 | 表名（英文） | 说明描述
-- =============================================
-- 示例主表 | t_mod_entity | 存储示例主体信息
-- 示例明细表 | t_mod_entity_detail | 存储示例主体明细信息
-- =============================================
```
大型项目中使用 `index.md` 替代 DDL 文件头部的表清单，并增加开发状态跟踪：
```markdown
# {微服务名称} - 数据库设计索引

## 表清单

| 子域 | 文件 | 表数 | 开发状态 | 说明 |
|:---|:---|:---|:---|:---|
| 设备核心 | device-core.sql | 3 | 已完成 | device、device_type、device_group |
| 设备监控 | device-monitor.sql | 5 | 开发中 | 监控指标、阈值、历史数据 |
| 设备告警 | device-alarm.sql | 4 | 待开发 | 告警规则、告警记录、通知 |

## 表变更记录

| 日期 | 表名 | 变更类型 | 说明 |
|:---|:---|:---|:---|
| 2026-07-01 | t_dev_alarm_rule | 新增 | 告警规则表 |
| 2026-06-28 | t_dev_device | 修改 | 增加 firmware_version 字段 |
```

### 开发状态标记规则

由 AI 代理在开发过程中自动维护：

- **新增表** → 更新对应子域 sql 文件 + index.md 表数 + 变更记录
- **修改表**（增/删/改字段） → 标记开发状态为"已变更"，在变更记录中说明
- **废弃表** → 保留 DDL 并注释标记废弃，不从文件删除
17. 使用空格把sql语句中每列字段隔开对齐；当表存在关联其他表的字段时，不允许使用外键约束，应在表创建语句后面使用 SQL 注释的方式说明关联关系，例如：
```sql
drop table if exists project_db.t_mod_entity;
create table project_db.t_mod_entity (
  id                varchar(32)     not null                  comment '主键id',
  category_id       varchar(32)     default  ''                comment '分类ID',
  owner_id          varchar(32)     default  ''                comment '负责人ID',
  parent_id         varchar(32)     default  ''                comment '父级ID',
  ...
);

-- ======关联字段======
-- t_mod_entity.category_id 分类ID对应于t_mod_category.id
-- t_mod_entity.owner_id 负责人ID对应于t_mod_owner.id
-- t_mod_entity.parent_id 父级ID对应于t_mod_entity.id
-- ====================
```
18. 表 / 字段命名须与 `doc/领域术语.md` **同源**——表中文名、字段中文名与术语条目同概念同名，英文名以术语表英文名为基准派生（**术语表是命名 SSOT**；不一致时以术语表为准修正 DDL / 代码）。落点靠同名互查定位，不逐条登记字段清单。
19. **字段字典（枚举取值）**统一维护在各域 `doc/sql/index.md` 的「字段字典」章节，作为**唯一事实源**；术语表、业务方案卡与详细设计**不重复列举取值**。格式：

    | 表 | 字段 | 取值 | 含义 |
    |:---|:---|:---|:---|

    取值废弃**不删除**（标注废弃，保留追溯）；新增 / 变更枚举值 → 同步更新本表 + `index.md` 变更记录。
