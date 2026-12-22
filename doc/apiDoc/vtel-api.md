# API 接口文档 · 亲情视频电话（vtel）

> 状态：已实现（backend-feature 交付，见 `backend/src/api/vtel/`）｜ 数据库：[doc/sql/vtel.sql](../sql/vtel.sql) ｜ 详设：[doc/详细设计文档/20261221162112-亲情视频电话-详细设计.md](../详细设计文档/20261221162112-亲情视频电话-详细设计.md)

## 模块概述

两组 API 共存于一个 FastAPI 服务：**admin**（子女管理页，口令登录）与 **device**（平板 App，device_id 区分、无口令）；另有 1 个图片下载端点。

## 通用说明

- **请求方法**：统一 POST，JSON 请求/响应；仅 2 类例外（已登记）：`media_0001` 图片下载用 GET（浏览器 `<img>` 标签必需）、`admin_0003`/`admin_0014` 文件上传用 multipart（文件传输必需）。
- **认证**：admin 组全部接口（除 admin_0001）请求头 `token: {tokenValue}`，对应 `t_vtel_admin_token`，有效期 7 天；device 组与 media 无需认证。
- **响应壳**：`{"code": 200, "message": "Success", "data": {}}`；JSON 字段 camelCase。
- **配置版本**：任何 admin 保存类接口成功后，服务端在同一事务内将 `t_vtel_app_setting.config_version` 自增 1（admin_0013 改口令除外）。
- **错误码**：200 成功；400 参数错误（重名、缺关联、文件过大等）；401 未认证/口令错误；404 不存在；429 口令连续错误锁定；500 服务异常。

## 接口列表

| 接口ID | 接口名称 | URL | 说明 |
| :--- | :--- | :--- | :--- |
| `admin_0001` | 管理页登录 | `/api/admin/login` | 口令登录，颁发 token |
| `admin_0002` | 照片列表 | `/api/admin/query_photos` | 素材库（含布局标记），供虚拟平板渲染 |
| `admin_0003` | 上传图片 | `/api/admin/upload_photo` | multipart；dial/album 入照片墙，avatar 只存文件 |
| `admin_0004` | 删除照片 | `/api/admin/delete_photo` | enabled=0，文件延迟清理 |
| `admin_0005` | 保存排列 | `/api/admin/save_layout` | 保存虚拟平板编排（grid/album/sort/big） |
| `admin_0006` | 联系人列表 | `/api/admin/query_contacts` | 含头像、白名单、启用状态 |
| `admin_0007` | 保存联系人 | `/api/admin/save_contact` | 新增/编辑；重名拒存 |
| `admin_0008` | 停用联系人 | `/api/admin/delete_contact` | enabled=0，关联照片同批不上墙 |
| `admin_0009` | 设备状态 | `/api/admin/query_device` | 在线、最后在线时间、已同步版本 |
| `admin_0010` | 下发远程指令 | `/api/admin/send_command` | 重启程序/退出锁定/恢复锁定 |
| `admin_0011` | 查询设置 | `/api/admin/query_settings` | 开关、主题、口令模块是否唤出无关（前端本地判断） |
| `admin_0012` | 保存设置 | `/api/admin/save_settings` | 自动接听/自动免提/界面主题 |
| `admin_0013` | 修改口令 | `/api/admin/change_passcode` | 隐藏模块（Ctrl+Shift+A / 长按标题 3s 唤出） |
| `admin_0014` | 更换照片 | `/api/admin/replace_photo` | multipart；只换图，位置/大小/关联保留（一人一照的修改图片通道） |
| `device_0001` | 设备注册 | `/api/device/register` | 首次启动注册，颁发 device_id |
| `device_0002` | 拉取配置 | `/api/device/pull_config` | 按版本增量，含照片清单、布局、开关、指令 |
| `device_0003` | 心跳与回报 | `/api/device/report` | 在线心跳、指令执行结果、通话事件 |
| `media_0001` | 图片下载 | GET `/media/{file_name}` | 管理页与平板共用的图片流 |

---

## admin_0001 管理页登录

- **URL**：POST `/api/admin/login`
- **鉴权**：无

请求体：

| 参数名 | 类型 | 必填 | 说明 |
| :--- | :--- | :--- | :--- |
| `passcode` | String | 是 | 访问口令 |

```json
{ "passcode": "123456" }
```

响应 `data`：

| 参数名 | 类型 | 必填 | 说明 |
| :--- | :--- | :--- | :--- |
| `token` | String | 是 | 登录令牌，有效期 7 天 |

```json
{ "code": 200, "message": "Success", "data": { "token": "a3f8..." } }
```

注意：连续错误 5 次锁 10 分钟（429）；服务端内存计数，重启清零（原型简化）。

## admin_0002 照片列表

- **URL**：POST `/api/admin/query_photos` ｜ **鉴权**：token

请求体：`{}`（无参数）。

响应 `data`：

| 参数名 | 类型 | 必填 | 说明 |
| :--- | :--- | :--- | :--- |
| `photos` | List | 是 | 全部 enabled=1 的照片 |
| `photos[].photoId` | Integer | 是 | 照片 ID |
| `photos[].fileName` | String | 是 | 文件名（拼 `/media/{fileName}` 取图） |
| `photos[].kind` | String | 是 | dial / album |
| `photos[].contactId` | Integer | 否 | 关联联系人（album 为 null） |
| `photos[].contactName` | String | 否 | 冗余联系人名，供虚拟平板角标显示 |
| `photos[].page` | Integer | 是 | 照片墙页码（0 起）；未上墙照片为 0 且 sort=-1 |
| `photos[].sort` | Integer | 是 | 页内顺序；-1 = 未上墙（仅素材库） |
| `photos[].big` | Boolean | 是 | 是否拉伸大图 |

```json
{ "code": 200, "message": "Success", "data": { "photos": [
  { "photoId": 12, "fileName": "p_12.webp", "kind": "dial", "contactId": 3,
    "contactName": "大孙子", "sort": 0, "big": false } ] } }
```

## admin_0003 上传图片

- **URL**：POST `/api/admin/upload_photo` ｜ **鉴权**：token
- **Content-Type**：multipart/form-data（例外登记）

请求体（form 字段）：

| 参数名 | 类型 | 必填 | 说明 |
| :--- | :--- | :--- | :--- |
| `file` | File | 是 | jpg/png/webp，≤10MB，服务端转存并生成 file_name 与 etag |
| `kind` | String | 否 | dial / album（缺省 = avatar 头像） |
| `contactId` | Integer | 否 | kind=dial 时选填（存联系人关联）；上传后一律先落素材库，不自动上墙 |

响应 `data`：

| 参数名 | 类型 | 必填 | 说明 |
| :--- | :--- | :--- | :--- |
| `photoId` | Integer | 否 | dial/album 时返回（photo 表新记录）；avatar 为 null |
| `fileName` | String | 是 | 存储文件名（avatar 也返回，供 save_contact 使用） |

注意：上传本身不触发 config_version 自增；生效以保存排列/保存联系人为准。

## admin_0004 删除照片

- **URL**：POST `/api/admin/delete_photo` ｜ **鉴权**：token

请求体：

| 参数名 | 类型 | 必填 | 说明 |
| :--- | :--- | :--- | :--- |
| `photoId` | Integer | 是 | |

响应：`data: null`。config_version 自增；文件延迟清理（24h 后台任务）。

## admin_0005 保存排列

- **URL**：POST `/api/admin/save_layout` ｜ **鉴权**：token

请求体：

| 参数名 | 类型 | 必填 | 说明 |
| :--- | :--- | :--- | :--- |
| `items` | List | 是 | 本次上墙的全部照片（未列出的视为从平板移除，仍在素材库） |
| `items[].photoId` | Integer | 是 | |
| `items[].area` | String | 是 | grid（拨打网格）/ album（相册带） |
| `items[].page` | Integer | 否 | 照片墙页码（0 起，缺省 0）；未列入 items 的照片置 sort=-1（移出平板、仍在素材库） |
| `items[].sort` | Integer | 是 | 页内升序 |
| `items[].big` | Boolean | 是 | 大图标记（仅 grid 有效） |
| `items[].contactId` | Integer | 否 | 仅 grid 生效（改关联）；grid 照片必须已有关联（缺省取照片现有关联，均无 → 400） |

```json
{ "items": [
  { "photoId": 12, "area": "grid", "sort": 0, "big": false },
  { "photoId": 21, "area": "album", "sort": 0, "big": false } ] }
```

响应：`data: { "configVersion": 42 }`。事务内更新 photo 的 kind/contact 联动（area 决定 kind：grid→dial 需有 contactId、album→album），自增 config_version。**约束：同一家人只能有一张电话照片上墙**（grid 中同 contactId 重复 → 400，提示用 admin_0014 换图）。

## admin_0014 更换照片

- **URL**：POST `/api/admin/replace_photo` ｜ **鉴权**：token
- **Content-Type**：multipart/form-data（例外登记）
- **用途**：「一人一照」约束下的修改图片通道：只换图片文件，照片墙位置/页码/大小/关联全保留。

请求体（form 字段）：

| 参数名 | 类型 | 必填 | 说明 |
| :--- | :--- | :--- | :--- |
| `file` | File | 是 | jpg/png/webp，≤10MB |
| `photoId` | Integer | 是 | 要换图的照片 ID |

响应 `data`：

| 参数名 | 类型 | 必填 | 说明 |
| :--- | :--- | :--- | :--- |
| `photoId` | Integer | 是 | |
| `fileName` | String | 是 | 新文件名（旧文件即时清理） |

注意：触发 config_version 自增（平板按新 etag 增量下载新图）。

## admin_0006 联系人列表

- **URL**：POST `/api/admin/query_contacts` ｜ **鉴权**：token

请求体：`{}`。

响应 `data`：

| 参数名 | 类型 | 必填 | 说明 |
| :--- | :--- | :--- | :--- |
| `contacts` | List | 是 | 含 enabled=0 的停用项（前端灰显） |
| `contacts[].contactId` | Integer | 是 | |
| `contacts[].name` | String | 是 | 微信备注名，唯一 |
| `contacts[].avatarFile` | String | 否 | 头像文件名 |
| `contacts[].isFamily` | Boolean | 是 | 家人白名单 |
| `contacts[].enabled` | Boolean | 是 | 启用状态 |

## admin_0007 保存联系人

- **URL**：POST `/api/admin/save_contact` ｜ **鉴权**：token

请求体：

| 参数名 | 类型 | 必填 | 说明 |
| :--- | :--- | :--- | :--- |
| `contactId` | Integer | 否 | 缺省 = 新增 |
| `name` | String | 是 | 微信备注名；与已有重名 → 400 |
| `avatarFile` | String | 否 | admin_0003 avatar 返回的文件名 |
| `isFamily` | Boolean | 是 | |

响应：`data: { "contactId": 5, "configVersion": 43 }`。

## admin_0008 停用联系人

- **URL**：POST `/api/admin/delete_contact` ｜ **鉴权**：token

请求体：`{ "contactId": 5 }`。响应：`data: null`。enabled=0，其关联 dial 照片同批不上墙；config_version 自增。

## admin_0009 设备状态

- **URL**：POST `/api/admin/query_device` ｜ **鉴权**：token

请求体：`{}`。

响应 `data`：

| 参数名 | 类型 | 必填 | 说明 |
| :--- | :--- | :--- | :--- |
| `deviceId` | String | 是 | |
| `name` | String | 是 | |
| `online` | Boolean | 是 | 服务端按 lastSeenAt + 90s 计算 |
| `lastSeenAt` | String | 否 | ISO8601；从未上线为 null |
| `syncedVersion` | Integer | 是 | |
| `latestVersion` | Integer | 是 | 当前最新 config_version，可判断是否落后 |
| `recentCallEvents` | List | 否 | 最近 20 条通话/拨打失败事件（排查用） |

## admin_0010 下发远程指令

- **URL**：POST `/api/admin/send_command` ｜ **鉴权**：token

请求体：

| 参数名 | 类型 | 必填 | 说明 |
| :--- | :--- | :--- | :--- |
| `action` | String | 是 | restart_app / exit_lock / enter_lock |

响应：`data: { "commandId": 7 }`。平板离线也接受（pending 待领）；取值字典见 [doc/sql/index.md](../sql/index.md) 字段字典。注意：下发指令会自增 config_version（否则版本相同平板拉不到 pendingCommands）。

## admin_0011 查询设置

- **URL**：POST `/api/admin/query_settings` ｜ **鉴权**：token

请求体：`{}`。

响应 `data`：

| 参数名 | 类型 | 必填 | 说明 |
| :--- | :--- | :--- | :--- |
| `autoAnswer` | Boolean | 是 | 自动接听开关 |
| `autoSpeakerphone` | Boolean | 是 | 自动免提开关 |
| `dndEnabled` | Boolean | 是 | 免打扰时段开关（默认关） |
| `dndStart` | String | 是 | 免打扰开始时间 HH:mm（默认 21:00） |
| `dndEnd` | String | 是 | 免打扰结束时间 HH:mm（默认 07:00，可跨天） |
| `uiTheme` | String | 是 | dark（暖色暗底，默认）/ light（清新白） |

注意：不返回口令；修改口令模块的显示/隐藏由管理页前端本地实现（快捷键唤出），与服务端无关。

## admin_0012 保存设置

- **URL**：POST `/api/admin/save_settings` ｜ **鉴权**：token

请求体：三个字段均可选，只传变更项：

| 参数名 | 类型 | 必填 | 说明 |
| :--- | :--- | :--- | :--- |
| `autoAnswer` | Boolean | 否 | |
| `autoSpeakerphone` | Boolean | 否 | |
| `dndEnabled` | Boolean | 否 | 免打扰时段开关 |
| `dndStart` | String | 否 | HH:mm，dndEnabled=true 时必传 |
| `dndEnd` | String | 否 | HH:mm，可跨天（如 21:00–07:00） |
| `uiTheme` | String | 否 | dark / light |

响应：`data: { "configVersion": 44 }`。

## admin_0013 修改口令

- **URL**：POST `/api/admin/change_passcode` ｜ **鉴权**：token

请求体：

| 参数名 | 类型 | 必填 | 说明 |
| :--- | :--- | :--- | :--- |
| `oldPasscode` | String | 是 | 校验旧口令（错 → 401） |
| `newPasscode` | String | 是 | ≥6 位 |

响应：`data: null`。**不触发 config_version 自增**；已登录的其他设备 token 不失效（原型简化，见详设 §6.1）。

## device_0001 设备注册

- **URL**：POST `/api/device/register` ｜ **鉴权**：无

请求体：

| 参数名 | 类型 | 必填 | 说明 |
| :--- | :--- | :--- | :--- |
| `name` | String | 是 | 设备名（如"老家平板"） |

响应 `data`：

| 参数名 | 类型 | 必填 | 说明 |
| :--- | :--- | :--- | :--- |
| `deviceId` | String | 是 | 随机生成（32 字节 hex），平板持久化后永不重生成 |

注意：已存在同名片时直接返回已有记录（幂等）；上云后此接口改为预置密钥校验（详设风险 §10.5）。

## device_0002 拉取配置

- **URL**：POST `/api/device/pull_config` ｜ **鉴权**：无（device_id 区分）

请求体：

| 参数名 | 类型 | 必填 | 说明 |
| :--- | :--- | :--- | :--- |
| `deviceId` | String | 是 | |
| `version` | Integer | 是 | 平板当前已同步版本 |

响应：版本相同 → `data: { "latestVersion": N }`（无其余字段）；有更新 → `data`：

| 参数名 | 类型 | 必填 | 说明 |
| :--- | :--- | :--- | :--- |
| `latestVersion` | Integer | 是 | |
| `contacts` | List | 是 | enabled=1 联系人：contactId/name/avatarFile/isFamily |
| `photos` | List | 是 | 上墙照片清单：photoId/fileName/etag/kind |
| `photoLayout` | Object | 是 | `{ "grid": [{photoId, file, contactId, big, page, sort}], "album": [{photoId, file, page, sort}] }`；page 为页码（0 起），平板按页渲染、老人左右滑动翻页，schema 见详设 §7.5 |
| `whitelistNames` | List | 是 | isFamily=1 的备注名列表（自动接听比对用） |
| `settings` | Object | 是 | autoAnswer / autoSpeakerphone / dndEnabled / dndStart / dndEnd / uiTheme（免打扰时段随配置下发，平板按本地时间判断） |
| `pendingCommands` | List | 是 | status=pending 的指令：commandId / action；下发即保持 pending，平板经 report 回报后才置 executed/failed |

```json
{ "code": 200, "message": "Success", "data": {
  "latestVersion": 42,
  "contacts": [ { "contactId": 3, "name": "大孙子", "avatarFile": "a_3.webp", "isFamily": true } ],
  "photos": [ { "photoId": 12, "fileName": "p_12.webp", "etag": "ab12", "kind": "dial" } ],
  "photoLayout": { "grid": [ { "photoId": 12, "file": "p_12.webp", "contactId": 3, "big": false, "sort": 0 } ],
                   "album": [ { "photoId": 21, "file": "p_21.webp", "sort": 0 } ] },
  "whitelistNames": ["大孙子", "大儿子"],
  "settings": { "autoAnswer": true, "autoSpeakerphone": true, "dndEnabled": false, "dndStart": "21:00", "dndEnd": "07:00", "uiTheme": "dark" },
  "pendingCommands": [] } }
```

注意：照片正文不在此接口，平板按 etag 比对后另经 `media_0001` 增量下载（详设 §7.3 全量清单、增量下载）。

## device_0003 心跳与回报

- **URL**：POST `/api/device/report` ｜ **鉴权**：无

请求体（三组字段均可选，至少传一项）：

| 参数名 | 类型 | 必填 | 说明 |
| :--- | :--- | :--- | :--- |
| `deviceId` | String | 是 | |
| `syncedVersion` | Integer | 否 | 本轮同步完成后回写 device.synced_version |
| `executedCommands` | List | 否 | `[{commandId, status: executed/failed, result}]` |
| `callEvents` | List | 否 | `[{event: dial_fail/dial_timeout/answer/unknown_caller, contactName, ts}]`，服务端落日志供 admin_0009 展示 |

响应：`data: null`。更新 device.last_seen_at（即心跳）。

## media_0001 图片下载

- **URL**：GET `/media/{file_name}` ｜ **鉴权**：无
- **例外登记**：唯一 GET 端点，供管理页 `<img>` 与平板 Coil 加载；HTTP 缓存头 `ETag: {etag}` / `Cache-Control`。

| 参数 | 说明 |
| :--- | :--- |
| `file_name` | 路径参数；服务端按 `[A-Za-z0-9_]+\.(jpg|png|webp)` 白名单校验，防目录穿越；不存在的文件名 → 404 |

---

## 错误说明（汇总）

> `message 示例` 为服务端实际返回文案；管理页前端会把登录接口的 401 包装为「口令不正确，请重新输入」展示。

| 场景 | code | message 示例（服务端实际值） |
| :--- | :--- | :--- |
| 口令错误 | 401 | 口令错误 |
| 口令连续错 5 次 | 429 | 错误次数过多，请 10 分钟后再试 |
| token 缺失/过期 | 401 | 未认证或登录已过期 |
| 联系人重名 | 400 | 联系人重名 |
| dial 照片未关联家人 | 400 | 照片 {id} 未关联家人，不能放入拨打网格 |
| 电话照片关联非白名单联系人 | 400 | 电话照片只能关联家人白名单里的联系人 |
| 旧口令错误 | 401 | 旧口令错误 |
| 文件过大/格式不符 | 400 | 仅支持 jpg/png/webp 且不超过 10MB |
| 设备不存在 | 404 | 设备尚未注册 |
| 照片不存在或已删除 | 404 | 照片不存在 |
| 图片文件名非法 | 404 | 404（FastAPI 默认响应体） |

## 开发状态

以上 18 个端点（17 接口 + 图片下载）均已由 `backend-feature` 实现并经页面验收（2026-12-22 模式 B）验证，无待实现接口；平板端 `device_*` 接口待平板 App 开发后联调。
