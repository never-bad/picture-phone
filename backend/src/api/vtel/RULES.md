# 模块级地图 · vtel（亲情视频电话服务端）

> 本文件是模块代码导航与例外登记，不重复全局规范（见 `rule/python_rule.md`）与术语表（见 `doc/领域术语.md`）。

## 关键文件

| 文件 | 职责 |
|---|---|
| `src/main.py` | 应用入口：路由注册、异常→响应壳、静态托管 `/admin`、启动建库、延迟清理任务 |
| `src/core/config.py` | 配置（环境变量优先，`backend/.env`；初始口令仅建库时读取） |
| `src/core/database.py` | SQLite 引擎（惰性创建）、Session、建库种子、config_version 自增 |
| `src/core/passcode.py` | 口令 PBKDF2 哈希/校验（独立模块避免与 database 循环导入） |
| `src/core/security.py` | 登录限速（内存计数）+ token 鉴权依赖 |
| `src/api/vtel/models.py` | 6 张表 ORM，与 `doc/sql/vtel.sql` DDL 一致 |
| `src/api/vtel/schemas.py` | 请求体模型（内部 snake_case，别名 camelCase 对齐契约） |
| `src/api/vtel/service.py` | 全部业务逻辑（路由层只接转参数） |
| `src/api/vtel/router.py` | 17 接口路由 + GET `/media` |
| `static/admin/` | 管理页 5 屏（原生 HTML/JS，无构建链），登录入口 `index.html` |
| `tests/` | pytest（TestClient，每用例独立临时库） |

## 例外与约定（必读）

1. **GET 例外**：`media_0001` 图片下载是唯一 GET 端点（`<img>`/Coil 必需），已登记在 apiDoc。
2. **`photo.sort=-1` 约定**：photo 表无独立"上墙"字段，`sort=-1` 表示"在素材库但未上墙"；上墙照片 `sort>=0`。上传 dial/album 一律先落素材库不上墙，由「保存排列」决定上墙页码（`page`，0 起，grid/album 各自按页渲染，老人翻页）。
3. **改关联通道**：照片关联联系人随 `admin_0005 save_layout` 的 `items[].contactId`（可选）一并保存，无独立接口（api-design 阶段的契约扩展，已回写 apiDoc）。
4. **通话事件落 JSONL**：`device_0003` 的 callEvents 追加写 `data/call_events.jsonl`，`admin_0009` 读最后 20 条；SQLite 不建表（详设"落日志"口径）。
5. **无迁移工具**：启动 `create_all` + 种子；结构变更直接改 DDL 删库重建（见 `doc/sql/index.md` 迁移策略）。
6. **`send_command` 自增版本**：指令下发也自增 config_version，否则版本相同平板拉不到 pendingCommands。
7. **单设备假设**：`admin_0009/send_command` 取最新注册设备；无 device 时 404。
8. **依赖管理**：用 `requirements.txt` + pip（`backend/README.md` 既定口径），未用 Poetry（原型简化，与 `rule/python_rule.md` §10 偏差已登记）。

## 文档入口

- API 契约：`doc/apiDoc/vtel-api.md`
- 数据库：`doc/sql/vtel.sql` + `doc/sql/index.md`
- 详设：`doc/详细设计文档/20261221162112-亲情视频电话-详细设计.md`

## 依赖关系

- 仅依赖标准库 + FastAPI/SQLAlchemy/pydantic-settings，无其他业务模块。
- 平板 App（`tablet-app/`）与 `backend/static/admin/` 都是本服务端的下游消费方。
