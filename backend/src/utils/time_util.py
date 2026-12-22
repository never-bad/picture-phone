"""时间工具：统一 ISO8601 UTC 文本（与 doc/sql/vtel.sql 约定一致）。"""
from datetime import datetime, timedelta, timezone


def utc_now() -> datetime:
    """当前 UTC 时间（带时区）。"""
    return datetime.now(timezone.utc)


def utc_now_str() -> str:
    """当前 UTC 时间，格式 2026-12-21T16:00:00Z。"""
    return utc_now().strftime("%Y-%m-%dT%H:%M:%SZ")


def utc_after_str(days: int = 0, minutes: int = 0, seconds: int = 0) -> str:
    """当前 UTC 时间加上偏移量后的 ISO8601 文本。"""
    delta = timedelta(days=days, minutes=minutes, seconds=seconds)
    return (utc_now() + delta).strftime("%Y-%m-%dT%H:%M:%SZ")


def parse_utc(text: str) -> datetime:
    """解析 ISO8601 文本（带 Z 后缀）为带时区 datetime；解析失败返回 None。"""
    try:
        return datetime.strptime(text, "%Y-%m-%dT%H:%M:%SZ").replace(tzinfo=timezone.utc)
    except (ValueError, TypeError):
        return None
