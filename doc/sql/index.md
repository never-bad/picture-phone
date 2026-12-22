# 亲情视频电话（vtel）- 数据库设计索引

> SQLite 单文件（`backend/data/vtel.db`），DDL 见 [vtel.sql](./vtel.sql)。中型项目，单文件不分域。
> 命名同源：表/字段命名以 [doc/领域术语.md](../领域术语.md) 为 SSOT。

## 表清单

| 表中文名 | 表名 | 说明 | 开发状态 |
|:---|:---|:---|:---|
| 联系人 | t_vtel_contact | 家人联系人，白名单与启用状态 | 已实现（backend/src/api/vtel/models.py） |
| 照片 | t_vtel_photo | 电话/相册照片，含布局字段 | 已实现（backend/src/api/vtel/models.py） |
| 设备 | t_vtel_device | 平板设备与在线状态 | 已实现（backend/src/api/vtel/models.py） |
| 远程指令 | t_vtel_remote_command | 指令下发与执行回报 | 已实现（backend/src/api/vtel/models.py） |
| 应用设置 | t_vtel_app_setting | 版本号、口令、开关、主题 | 已实现（backend/src/api/vtel/models.py） |
| 管理令牌 | t_vtel_admin_token | 管理页登录 token | 已实现（backend/src/api/vtel/models.py） |

## 字段字典（枚举取值 · 唯一事实源）

| 表 | 字段 | 取值 | 含义 |
|:---|:---|:---|:---|
| t_vtel_photo | kind | dial | 电话照片（带绿色电话角标，点即拨） |
| t_vtel_photo | kind | album | 相册照片（相册带，点开翻看） |
| t_vtel_photo | big | 0 / 1 | 标准大小 / 拉伸大图占满上半区 |
| t_vtel_contact.is_family | 0 / 1 | 非家人 / 家人白名单（同 is_family） |
| t_vtel_contact | enabled | 0 / 1 | 停用 / 启用（t_vtel_photo.enabled 同义） |
| t_vtel_remote_command | action | restart_app | 重启照片墙程序 |
| t_vtel_remote_command | action | exit_lock | 退出专用机锁定（临时，重启或 enter_lock 恢复） |
| t_vtel_remote_command | action | enter_lock | 恢复专用机锁定 |
| t_vtel_remote_command | status | pending | 待平板领取执行 |
| t_vtel_remote_command | status | executed | 已执行成功 |
| t_vtel_remote_command | status | failed | 执行失败（result 记原因） |
| t_vtel_app_setting | key | config_version | 配置版本号，管理端保存时事务自增 |
| t_vtel_app_setting | key | access_passcode | 管理端口令 PBKDF2 哈希 |
| t_vtel_app_setting | key | auto_answer | 自动接听开关（1 开 0 关） |
| t_vtel_app_setting | key | auto_speakerphone | 自动免提开关（1 开 0 关） |
| t_vtel_app_setting | key | dnd_enabled | 免打扰时段开关（1 开 0 关，默认关） |
| t_vtel_app_setting | key | dnd_start | 免打扰开始时间 HH:mm（默认 21:00） |
| t_vtel_app_setting | key | dnd_end | 免打扰结束时间 HH:mm（默认 07:00，可跨天） |
| t_vtel_app_setting | key | ui_theme | 界面主题：dark 暖色暗底（默认）/ light 清新白 |

## 约定与说明

- **迁移策略**：SQLite 无迁移工具，服务端启动时执行 `CREATE TABLE IF NOT EXISTS` + 种子数据；结构变更（原型期预期极少）直接改 DDL 并删除 db 文件重建（配置真相可全量重拉，照片需重新上传）。
- **审计字段降级**：原型单管理口令、无多账号，不设 creator/creator_id/del_flag；删除语义用 enabled=0（photo/contact），文件延迟清理。
- **photo_layout 不建表**：由 photo 表按 `kind + sort + big` 投影组装（见详设 §7.5），避免布局与照片双源漂移。
- **上墙标记（实现约定）**：photo 表无独立"上墙"字段，`sort=-1` 表示"在素材库但未上墙"，上墙照片 `sort>=0`；`page` 为照片墙页码（0 起，grid/album 各自按页渲染，老人翻页）。见 `backend/src/api/vtel/RULES.md`。
- **通话事件不建表**：`device_0003` 的 callEvents 落 `backend/data/call_events.jsonl` JSONL 日志，`admin_0009` 读最近 20 条。
- **与详设偏差**：联系人头像从 `avatar_photo_id`（详设 §5）改为 `avatar_file`（media/ 目录独立文件），头像不占照片墙、不进 photo 表；详设已在 api-design 阶段同步修正。

## 表变更记录

| 日期 | 表名 | 变更类型 | 说明 |
|:---|:---|:---|:---|
| 2026-12-21 | 全部 6 张 | 新增 | 首版建库（含 t_vtel_admin_token，承接详设登录 token 存储） |
| 2026-12-21 | 全部 6 张 | 状态 | backend-feature 落地实现，DDL 与 ORM 模型一致，无结构变更 |
| 2026-12-21 | t_vtel_photo | 加字段 | 新增 `page`（照片墙页码，0 起）：家人多照片多，照片墙按页渲染、老人翻页；删库重建生效 |
