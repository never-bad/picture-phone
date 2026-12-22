"""口令 PBKDF2 哈希与校验（独立模块，避免 security 与 database 循环导入）。"""
import hashlib
import secrets

PBKDF2_ITERATIONS = 100000  # 与 doc/sql/index.md 字段字典约定一致


def hash_passcode(plain: str) -> str:
    """生成 PBKDF2 哈希，格式 pbkdf2$100000$<salt hex>$<hash hex>。"""
    salt = secrets.token_hex(16)
    digest = hashlib.pbkdf2_hmac("sha256", plain.encode("utf-8"), bytes.fromhex(salt), PBKDF2_ITERATIONS)
    return f"pbkdf2${PBKDF2_ITERATIONS}${salt}${digest.hex()}"


def verify_passcode(plain: str, stored: str) -> bool:
    """校验口令与库内哈希是否匹配。"""
    try:
        _, iterations, salt, digest = stored.split("$")
        computed = hashlib.pbkdf2_hmac("sha256", plain.encode("utf-8"), bytes.fromhex(salt), int(iterations))
        return secrets.compare_digest(computed.hex(), digest)
    except (ValueError, TypeError):
        return False
