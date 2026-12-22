"""服务配置：环境变量优先（backend/.env），仅覆盖有必要的项。"""
from pathlib import Path

from pydantic_settings import BaseSettings, SettingsConfigDict

# backend 目录（src/core/config.py 向上三级）
BACKEND_DIR = Path(__file__).resolve().parents[2]


class Settings(BaseSettings):
    """应用配置项，初始口令仅在首次建库时读取，之后以库内哈希为准。"""

    admin_passcode: str = "123456"  # 初始管理口令（环境变量 ADMIN_PASSCODE）
    db_path: Path = BACKEND_DIR / "data" / "vtel.db"  # SQLite 单文件
    media_dir: Path = BACKEND_DIR / "data" / "media"  # 照片/头像存储目录
    call_event_log: Path = BACKEND_DIR / "data" / "call_events.jsonl"  # 通话事件日志（JSONL）
    token_ttl_days: int = 7  # 管理端登录令牌有效期（天）
    login_max_fail: int = 5  # 口令连续错误上限
    login_lock_minutes: int = 10  # 触发上限后的锁定时长（分钟）
    device_online_seconds: int = 90  # 心跳超过该秒数判定离线

    model_config = SettingsConfigDict(env_file=BACKEND_DIR / ".env", extra="ignore")


settings = Settings()
