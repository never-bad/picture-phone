"""平板端接口测试：注册/拉配置/回报/媒体下载与目录穿越。"""
import re


def test_register_idempotent(client):
    resp = client.post("/api/device/register", json={"name": "老家平板"})
    assert resp.status_code == 200
    device_id = resp.json()["data"]["deviceId"]
    assert re.fullmatch(r"[0-9a-f]{64}", device_id)

    # 同名片幂等
    resp = client.post("/api/device/register", json={"name": "老家平板"})
    assert resp.json()["data"]["deviceId"] == device_id


def _prepare(client, auth_headers, sample_jpg):
    """准备联系人 + 电话照片（上墙第 1 页），返回 (device_id, contact_id, photo_id)。"""
    resp = client.post("/api/admin/save_contact", headers=auth_headers,
                       json={"name": "大孙子", "isFamily": True})
    contact_id = resp.json()["data"]["contactId"]
    resp = client.post("/api/admin/upload_photo", headers=auth_headers,
                       files={"file": ("p.jpg", sample_jpg, "image/jpeg")},
                       data={"kind": "dial", "contactId": str(contact_id)})
    photo_id = resp.json()["data"]["photoId"]
    # 上墙第 1 页
    client.post("/api/admin/save_layout", headers=auth_headers,
                json={"items": [{"photoId": photo_id, "area": "grid", "page": 0, "sort": 0, "big": False}]})
    resp = client.post("/api/device/register", json={"name": "老家平板"})
    device_id = resp.json()["data"]["deviceId"]
    return device_id, contact_id, photo_id


def test_pull_config_flow(client, auth_headers, sample_jpg):
    device_id, contact_id, photo_id = _prepare(client, auth_headers, sample_jpg)

    # 版本 0 < latest → 全量配置
    resp = client.post("/api/device/pull_config", json={"deviceId": device_id, "version": 0})
    data = resp.json()["data"]
    assert data["latestVersion"] > 0
    assert data["whitelistNames"] == ["大孙子"]
    assert data["photoLayout"]["grid"][0]["photoId"] == photo_id
    assert data["photoLayout"]["album"] == []
    assert data["settings"]["autoAnswer"] is True
    assert "dndStart" in data["settings"]

    # 版本相同 → 只回 latestVersion
    resp = client.post("/api/device/pull_config", json={"deviceId": device_id, "version": data["latestVersion"]})
    assert resp.json()["data"] == {"latestVersion": data["latestVersion"]}

    # 设备不存在 → 404
    resp = client.post("/api/device/pull_config", json={"deviceId": "no-such", "version": 0})
    assert resp.status_code == 404


def test_pull_config_pending_commands(client, auth_headers, sample_jpg):
    device_id, _, _ = _prepare(client, auth_headers, sample_jpg)
    client.post("/api/admin/send_command", headers=auth_headers, json={"action": "exit_lock"})
    resp = client.post("/api/device/pull_config", json={"deviceId": device_id, "version": 0})
    cmds = resp.json()["data"]["pendingCommands"]
    assert len(cmds) == 1 and cmds[0]["action"] == "exit_lock"

    # 回报执行结果 + 心跳 + 同步版本
    resp = client.post("/api/device/report", json={
        "deviceId": device_id, "syncedVersion": 5,
        "executedCommands": [{"commandId": cmds[0]["commandId"], "status": "executed", "result": "ok"}],
        "callEvents": [{"event": "answer", "contactName": "大孙子", "ts": "2026-12-21T10:00:00Z"}],
    })
    assert resp.status_code == 200

    # 空回报 → 400
    resp = client.post("/api/device/report", json={"deviceId": device_id})
    assert resp.status_code == 400

    # admin_0009 看到在线、版本与通话事件
    resp = client.post("/api/admin/query_device", headers=auth_headers, json={})
    data = resp.json()["data"]
    assert data["online"] is True
    assert data["syncedVersion"] == 5
    assert data["recentCallEvents"][0]["event"] == "answer"


def test_media_download_and_traversal(client, auth_headers, sample_jpg):
    resp = client.post("/api/admin/upload_photo", headers=auth_headers,
                       files={"file": ("p.jpg", sample_jpg, "image/jpeg")},
                       data={"kind": "album"})
    file_name = resp.json()["data"]["fileName"]

    # 正常下载
    resp = client.get(f"/media/{file_name}")
    assert resp.status_code == 200
    assert resp.headers["etag"]

    # ETag 命中 → 304
    resp = client.get(f"/media/{file_name}", headers={"if-none-match": resp.headers["etag"]})
    assert resp.status_code == 304

    # 目录穿越 → 404
    resp = client.get("/media/..%2Fvtel.db")
    assert resp.status_code == 404
    resp = client.get("/media/illegal-name.txt")
    assert resp.status_code == 404
