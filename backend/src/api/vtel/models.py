"""ORM 模型：与 doc/sql/vtel.sql DDL 一致（SQLite 无迁移工具，启动建表）。"""
from typing import Optional

from sqlalchemy import Integer, String, Text
from sqlalchemy.orm import DeclarativeBase, Mapped, mapped_column


class Base(DeclarativeBase):
    """声明式基类。"""


class Contact(Base):
    """联系人：可视频通话的家人，含白名单与启用状态。"""

    __tablename__ = "t_vtel_contact"

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    name: Mapped[str] = mapped_column(String, nullable=False, unique=True)  # 微信备注名，唯一
    avatar_file: Mapped[str] = mapped_column(String, default="")  # 头像文件名（media/ 目录）
    is_family: Mapped[int] = mapped_column(Integer, nullable=False, default=0)  # 家人白名单 0/1
    enabled: Mapped[int] = mapped_column(Integer, nullable=False, default=1)  # 启用 0/1
    sort: Mapped[int] = mapped_column(Integer, nullable=False, default=0)  # 展示顺序（备用）
    create_time: Mapped[Optional[str]] = mapped_column(String, default=None)  # ISO8601 UTC
    modify_time: Mapped[Optional[str]] = mapped_column(String, default=None)


class Photo(Base):
    """照片：电话照片/相册照片，含布局字段。

    约定：sort=-1 表示「在素材库但未上墙」（见模块 RULES.md），上墙照片 sort>=0；
    page 为照片墙页码（0 起），grid/album 各自按页渲染（老人翻页）。
    """

    __tablename__ = "t_vtel_photo"

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    file_name: Mapped[str] = mapped_column(String, nullable=False)  # 图片文件名（media/ 目录）
    kind: Mapped[str] = mapped_column(String, nullable=False)  # dial / album
    contact_id: Mapped[Optional[int]] = mapped_column(Integer, default=None)  # dial 必填关联联系人
    page: Mapped[int] = mapped_column(Integer, nullable=False, default=0)  # 照片墙页码（0 起）
    sort: Mapped[int] = mapped_column(Integer, nullable=False, default=0)  # 页内顺序，-1=未上墙
    big: Mapped[int] = mapped_column(Integer, nullable=False, default=0)  # 大图标记 0/1，仅 dial 有效
    enabled: Mapped[int] = mapped_column(Integer, nullable=False, default=1)  # 0 已删除，文件延迟清理
    etag: Mapped[str] = mapped_column(String, default="")  # 内容指纹（平板增量下载依据）
    create_time: Mapped[Optional[str]] = mapped_column(String, default=None)
    modify_time: Mapped[Optional[str]] = mapped_column(String, default=None)


class Device(Base):
    """设备：老家平板，最后在线时间与已同步版本；online 由服务端按 last_seen_at+90s 计算。"""

    __tablename__ = "t_vtel_device"

    id: Mapped[str] = mapped_column(String, primary_key=True)  # device_id（32 字节 hex）
    name: Mapped[str] = mapped_column(String, nullable=False)  # 设备名称
    last_seen_at: Mapped[Optional[str]] = mapped_column(String, default=None)  # 心跳时间，ISO8601 UTC
    synced_version: Mapped[int] = mapped_column(Integer, nullable=False, default=0)
    create_time: Mapped[Optional[str]] = mapped_column(String, default=None)


class RemoteCommand(Base):
    """远程指令：管理端下发、平板领取执行。"""

    __tablename__ = "t_vtel_remote_command"

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    device_id: Mapped[str] = mapped_column(String, nullable=False, index=True)
    action: Mapped[str] = mapped_column(String, nullable=False)  # restart_app / exit_lock / enter_lock
    status: Mapped[str] = mapped_column(String, nullable=False, default="pending")  # pending/executed/failed
    result: Mapped[str] = mapped_column(String, default="")  # 执行回报内容
    create_time: Mapped[Optional[str]] = mapped_column(String, default=None)
    executed_at: Mapped[Optional[str]] = mapped_column(String, default=None)


class AppSetting(Base):
    """应用设置：键值对，取值见 doc/sql/index.md 字段字典。"""

    __tablename__ = "t_vtel_app_setting"

    key: Mapped[str] = mapped_column(String, primary_key=True)
    value: Mapped[str] = mapped_column(Text, nullable=False)  # 口令存 PBKDF2 哈希
    modify_time: Mapped[Optional[str]] = mapped_column(String, default=None)


class AdminToken(Base):
    """管理页登录 token（有效期 7 天）。"""

    __tablename__ = "t_vtel_admin_token"

    token: Mapped[str] = mapped_column(String, primary_key=True)
    create_time: Mapped[Optional[str]] = mapped_column(String, default=None)
    expires_at: Mapped[str] = mapped_column(String, nullable=False)
