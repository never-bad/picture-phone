-- =============================================
-- 模块：亲情视频电话（vtel）
-- 数据库：SQLite 单文件（backend/data/vtel.db），时间统一 ISO8601 文本（UTC）
-- 表清单：
-- 联系人 | t_vtel_contact | 可视频通话的家人，含白名单与启用状态
-- 照片 | t_vtel_photo | 电话照片/相册照片，含布局字段 sort/big/kind
-- 设备 | t_vtel_device | 老家平板，最后在线时间与已同步版本
-- 远程指令 | t_vtel_remote_command | 管理端下发、平板领取执行的指令
-- 应用设置 | t_vtel_app_setting | config_version、口令哈希、开关、主题
-- 管理令牌 | t_vtel_admin_token | 管理页登录 token（有效期 7 天）
-- =============================================

drop table if exists t_vtel_contact;
create table t_vtel_contact (
  id                integer         primary key autoincrement,
  name              text            not null                  ,-- 微信备注名，管理端唯一校验（重名拒存）
  avatar_file       text            default ''                ,-- 头像文件名（media/ 目录，独立上传，不占照片墙）
  is_family         integer         not null default 0        ,-- 家人白名单（0 否 1 是），白名单来电才自动接
  enabled           integer         not null default 1        ,-- 启用状态（0 停用 1 启用），停用则关联照片不上墙
  sort              integer         not null default 0        ,-- 联系人展示顺序（备用，照片墙排序以 photo.sort 为准）
  create_time       text            default (strftime('%Y-%m-%dT%H:%M:%SZ','now')),
  modify_time       text            default null
);
create unique index uk_vtel_contact_name on t_vtel_contact(name);

drop table if exists t_vtel_photo;
create table t_vtel_photo (
  id                integer         primary key autoincrement,
  file_name         text            not null                  ,-- 图片文件名（media/ 目录，服务端生成，防穿越白名单）
  kind              text            not null                  ,-- 照片类型：dial=电话照片 / album=相册照片
  contact_id        integer         default null              ,-- dial 必填关联联系人，album 置 null
  page              integer         not null default 0        ,-- 照片墙页码（0 起），grid/album 各自按页渲染，老人左右滑动翻页
  sort              integer         not null default 0        ,-- 照片墙页内的排列顺序（grid/album 各自升序）；-1=未上墙（仅素材库）
  big               integer         not null default 0        ,-- 大图标记（0 标准 1 拉伸占满上半区），仅 dial 有效
  enabled           integer         not null default 1        ,-- 启用状态（0 已删除/下墙，文件延迟清理）
  etag              text            default ''                ,-- 图片内容指纹（平板增量下载依据）
  create_time       text            default (strftime('%Y-%m-%dT%H:%M:%SZ','now')),
  modify_time       text            default null
);
create index idx_vtel_photo_kind on t_vtel_photo(kind, enabled, sort);

drop table if exists t_vtel_device;
create table t_vtel_device (
  id                text            primary key               ,-- 设备标识 device_id，平板首次注册时随机生成
  name              text            not null                  ,-- 设备名称（如"老家平板"）
  last_seen_at      text            default null              ,-- 最后在线时间（report 心跳更新）；online 由服务端按 last_seen_at+90s 计算，不落库
  synced_version    integer         not null default 0        ,-- 平板已同步到的配置版本
  create_time       text            default (strftime('%Y-%m-%dT%H:%M:%SZ','now'))
);

drop table if exists t_vtel_remote_command;
create table t_vtel_remote_command (
  id                integer         primary key autoincrement,
  device_id         text            not null                  ,-- 目标设备
  action            text            not null                  ,-- 指令动作：restart_app / exit_lock / enter_lock
  status            text            not null default 'pending',-- 指令状态：pending 待领 / executed 已执行 / failed 失败
  result            text            default ''                ,-- 平板执行回报内容（失败原因等）
  create_time       text            default (strftime('%Y-%m-%dT%H:%M:%SZ','now')),
  executed_at       text            default null
);
create index idx_vtel_cmd_dev on t_vtel_remote_command(device_id, status);

drop table if exists t_vtel_app_setting;
create table t_vtel_app_setting (
  key               text            primary key               ,-- 设置键，取值见 doc/sql/index.md 字段字典
  value             text            not null                  ,-- 设置值（口令存 PBKDF2 哈希）
  modify_time       text            default null
);

drop table if exists t_vtel_admin_token;
create table t_vtel_admin_token (
  token             text            primary key               ,-- 登录令牌（随机 32 字节 hex）
  create_time       text            default (strftime('%Y-%m-%dT%H:%M:%SZ','now')),
  expires_at        text            not null                  -- 过期时间（7 天）
);

-- ======关联字段（SQLite 不使用外键约束）======
-- t_vtel_photo.contact_id 对应于 t_vtel_contact.id
-- t_vtel_remote_command.device_id 对应于 t_vtel_device.id
-- ====================

-- ======初始化数据（首次建库执行）======
insert into t_vtel_app_setting(key, value) values
  ('config_version',    '0'),
  ('access_passcode',   'pbkdf2$100000$<首次启动由服务端从 .env 初始口令生成写入>'),
  ('auto_answer',       '1'),
  ('auto_speakerphone', '1'),
  ('ui_theme',          'dark'),
  ('dnd_enabled',       '0'),
  ('dnd_start',         '21:00'),
  ('dnd_end',           '07:00');
