"""SQLite 连接与建库初始化（无迁移工具：create_all + 种子数据）。"""
from sqlalchemy import create_engine, select
from sqlalchemy.orm import Session, sessionmaker

from src.api.vtel.models import AppSetting, Base
from src.core.config import settings
from src.core.passcode import hash_passcode
from src.utils.time_util import utc_now_str

_engine = None
SessionLocal = sessionmaker(expire_on_commit=False, autoflush=False)


def get_engine():
    """惰性创建引擎（首次调用时读取 settings.db_path，便于测试替换临时目录）。"""
    global _engine
    if _engine is None:
        _engine = create_engine(
            f"sqlite:///{settings.db_path.as_posix()}",
            connect_args={"check_same_thread": False},
        )
        SessionLocal.configure(bind=_engine)
    return _engine

# 首次建库种子（与 doc/sql/vtel.sql 初始化数据一致；口令由 .env 初始口令生成哈希）
DEFAULT_SETTINGS = {
    "config_version": "0",
    "auto_answer": "1",
    "auto_speakerphone": "1",
    "ui_theme": "dark",
    "dnd_enabled": "0",
    "dnd_start": "21:00",
    "dnd_end": "07:00",
}


def get_db():
    """FastAPI 依赖：每请求一个 Session。"""
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()


def init_db() -> None:
    """建目录、建表、写种子数据；已存在的库与设置不会被覆盖。"""
    settings.db_path.parent.mkdir(parents=True, exist_ok=True)
    settings.media_dir.mkdir(parents=True, exist_ok=True)
    engine = get_engine()
    Base.metadata.create_all(engine)

    with SessionLocal() as db:
        existing = {key for (key,) in db.execute(select(AppSetting.key))}
        for key, value in DEFAULT_SETTINGS.items():
            if key not in existing:
                db.add(AppSetting(key=key, value=value, modify_time=utc_now_str()))
        # 初始口令：仅库中还没有 access_passcode 时用 .env 口令生成哈希
        if "access_passcode" not in existing:
            db.add(AppSetting(key="access_passcode", value=hash_passcode(settings.admin_passcode)))
        db.commit()


def get_setting(db: Session, key: str) -> str:
    """读取单个设置值；键不存在视为空串。"""
    row = db.get(AppSetting, key)
    return row.value if row else ""


def get_config_version(db: Session) -> int:
    """当前配置版本号。"""
    return int(get_setting(db, "config_version") or "0")


def bump_config_version(db: Session) -> int:
    """配置版本自增 1（须在业务变更同一事务内调用），返回新版本号。"""
    new_version = get_config_version(db) + 1
    row = db.get(AppSetting, "config_version")
    row.value = str(new_version)
    row.modify_time = utc_now_str()
    return new_version
