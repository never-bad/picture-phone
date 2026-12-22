"""登录限速与 token 鉴权依赖；口令哈希在 passcode.py。"""
import secrets
import time

from fastapi import Depends, Header
from sqlalchemy.orm import Session

from src.api.vtel.models import AdminToken
from src.core.database import get_db
from src.core.passcode import hash_passcode, verify_passcode  # noqa: F401 供 service 复用
from src.utils.exceptions import AppException
from src.utils.time_util import utc_now_str


class LoginLimiter:
    """登录口令连续错误限速（服务端内存计数，重启清零，原型简化）。"""

    def __init__(self, max_fail: int, lock_minutes: int):
        self.max_fail = max_fail
        self.lock_minutes = lock_minutes
        self.fail_count = 0
        self.lock_until = 0.0  # epoch 秒

    def check_locked(self) -> None:
        """处于锁定期则抛 429。"""
        if time.time() < self.lock_until:
            raise AppException("错误次数过多，请 10 分钟后再试", code=429)

    def record_fail(self) -> None:
        """记录一次失败，达到上限则锁定。"""
        self.fail_count += 1
        if self.fail_count >= self.max_fail:
            self.lock_until = time.time() + self.lock_minutes * 60
            self.fail_count = 0

    def reset(self) -> None:
        """登录成功后清零。"""
        self.fail_count = 0
        self.lock_until = 0.0


login_limiter = LoginLimiter(max_fail=5, lock_minutes=10)


def require_token(token: str = Header(default=None), db: Session = Depends(get_db)) -> str:
    """管理端鉴权依赖：校验请求头 token 有效且未过期，缺失或无效抛 401。"""
    if not token:
        raise AppException("未认证或登录已过期", code=401)
    row = db.get(AdminToken, token)
    if row is None:
        raise AppException("未认证或登录已过期", code=401)
    if row.expires_at < utc_now_str():
        raise AppException("未认证或登录已过期", code=401)
    return token
