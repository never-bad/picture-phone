"""pytest 公共夹具：临时库/媒体目录 + TestClient（每个测试模块独立建库）。"""
import os
import shutil
import sys
from pathlib import Path

import pytest

# backend 目录加入 sys.path，便于直接运行 pytest
BACKEND_DIR = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(BACKEND_DIR))

os.environ["ADMIN_PASSCODE"] = "123456"  # 测试初始口令

PROJECT_DIR = Path(__file__).resolve().parents[2]
FIXTURE_DIR = PROJECT_DIR / "test" / "fixtures" / "files"


@pytest.fixture()
def client(tmp_path, monkeypatch):
    """独立临时数据目录的测试客户端；登录限速器与引擎每个用例重置。"""
    from src.core import config, database
    from src.core.security import login_limiter

    # 在导入 app 前把存储路径指向临时目录，并重置惰性引擎确保各用例独立建库
    monkeypatch.setattr(config.settings, "db_path", tmp_path / "vtel.db")
    monkeypatch.setattr(config.settings, "media_dir", tmp_path / "media")
    monkeypatch.setattr(config.settings, "call_event_log", tmp_path / "call_events.jsonl")
    monkeypatch.setattr(database, "_engine", None)

    from src.main import app
    from fastapi.testclient import TestClient

    login_limiter.reset()
    with TestClient(app) as c:
        yield c
    shutil.rmtree(tmp_path, ignore_errors=True)


@pytest.fixture()
def token(client):
    """登录后的有效 token。"""
    resp = client.post("/api/admin/login", json={"passcode": "123456"})
    assert resp.status_code == 200, resp.text
    return resp.json()["data"]["token"]


@pytest.fixture()
def auth_headers(token):
    """带 token 的请求头。"""
    return {"token": token}


@pytest.fixture()
def sample_jpg():
    """测试图片字节（fixtures 的 sample-photo.jpg）。"""
    return FIXTURE_DIR.joinpath("sample-photo.jpg").read_bytes()
