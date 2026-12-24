"""管理端接口测试：登录/鉴权/照片/排列/联系人/设备/指令/设置/口令。"""
from src.core.security import login_limiter


def test_login_ok_and_auth(client):
    resp = client.post("/api/admin/login", json={"passcode": "123456"})
    assert resp.status_code == 200
    assert resp.json()["data"]["token"]

    # 错误口令 → 401
    resp = client.post("/api/admin/login", json={"passcode": "wrong"})
    assert resp.status_code == 401


def test_login_lockout(client):
    # 连续错 5 次 → 429
    for _ in range(5):
        client.post("/api/admin/login", json={"passcode": "bad"})
    resp = client.post("/api/admin/login", json={"passcode": "123456"})
    assert resp.status_code == 429
    login_limiter.reset()


def test_admin_requires_token(client):
    resp = client.post("/api/admin/query_photos", json={})
    assert resp.status_code == 401


def test_photo_flow(client, auth_headers, sample_jpg):
    # 建联系人（dial 必须先有联系人）
    resp = client.post("/api/admin/save_contact", headers=auth_headers,
                       json={"name": "大孙子", "isFamily": True})
    assert resp.status_code == 200
    contact_id = resp.json()["data"]["contactId"]

    # 非 multipart 直接传 JSON → 400 参数错误
    resp = client.post("/api/admin/upload_photo", headers=auth_headers, json={})
    assert resp.status_code == 400

    # avatar 上传：photoId 为 null
    resp = client.post("/api/admin/upload_photo", headers=auth_headers,
                       files={"file": ("a.jpg", sample_jpg, "image/jpeg")})
    assert resp.status_code == 200
    avatar_file = resp.json()["data"]["fileName"]
    assert resp.json()["data"]["photoId"] is None

    # dial 不带联系人：允许先传后关联，只进素材库不上墙
    resp = client.post("/api/admin/upload_photo", headers=auth_headers,
                       files={"file": ("p.jpg", sample_jpg, "image/jpeg")},
                       data={"kind": "dial"})
    assert resp.status_code == 200
    unlinked_id = resp.json()["data"]["photoId"]

    # dial 正常上传
    resp = client.post("/api/admin/upload_photo", headers=auth_headers,
                       files={"file": ("p.jpg", sample_jpg, "image/jpeg")},
                       data={"kind": "dial", "contactId": str(contact_id)})
    assert resp.status_code == 200
    dial_id = resp.json()["data"]["photoId"]

    # album 上传
    resp = client.post("/api/admin/upload_photo", headers=auth_headers,
                       files={"file": ("p2.jpg", sample_jpg, "image/jpeg")},
                       data={"kind": "album"})
    album_id = resp.json()["data"]["photoId"]

    # 编辑联系人挂头像
    resp = client.post("/api/admin/save_contact", headers=auth_headers,
                       json={"contactId": contact_id, "name": "大孙子",
                             "avatarFile": avatar_file, "isFamily": True})
    assert resp.status_code == 200

    # query_photos：dial/album 均在素材库（未上墙 sort=-1，不上墙）
    resp = client.post("/api/admin/query_photos", headers=auth_headers, json={})
    photos = {p["photoId"]: p for p in resp.json()["data"]["photos"]}
    assert photos[dial_id]["kind"] == "dial" and photos[dial_id]["contactName"] == "大孙子"
    assert photos[dial_id]["sort"] == -1 and photos[dial_id]["page"] == 0
    assert photos[album_id]["kind"] == "album"

    # save_layout：dial 上第 2 页（page=1）大图，album 未列出移回素材库
    resp = client.post("/api/admin/save_layout", headers=auth_headers,
                       json={"items": [{"photoId": dial_id, "area": "grid", "page": 1, "sort": 0, "big": True}]})
    assert resp.status_code == 200
    version = resp.json()["data"]["configVersion"]
    assert version > 0

    resp = client.post("/api/admin/query_photos", headers=auth_headers, json={})
    photos = {p["photoId"]: p for p in resp.json()["data"]["photos"]}
    assert photos[dial_id]["big"] is True and photos[dial_id]["page"] == 1
    assert photos[album_id]["sort"] == -1  # 未上墙仍在素材库

    # 平板拉配置：grid 中带页码
    resp = client.post("/api/device/register", json={"name": "测试平板"})
    device_id = resp.json()["data"]["deviceId"]
    resp = client.post("/api/device/pull_config", json={"deviceId": device_id, "version": 0})
    grid = resp.json()["data"]["photoLayout"]["grid"]
    assert grid and grid[0]["photoId"] == dial_id and grid[0]["page"] == 1

    # album 不存在 grid 中的照片放 grid（无联系人）→ 400
    resp = client.post("/api/admin/save_layout", headers=auth_headers,
                       json={"items": [{"photoId": album_id, "area": "grid", "sort": 0, "big": False}]})
    assert resp.status_code == 400

    # 未关联家人的电话照片放入网格 → 400
    resp = client.post("/api/admin/save_layout", headers=auth_headers,
                       json={"items": [{"photoId": unlinked_id, "area": "grid", "sort": 0, "big": False}]})
    assert resp.status_code == 400

    # 同一家人两张电话照片同时上墙 → 400（一人一照约束）
    resp = client.post("/api/admin/save_layout", headers=auth_headers,
                       json={"items": [
                           {"photoId": dial_id, "area": "grid", "page": 1, "sort": 0, "big": True},
                           {"photoId": unlinked_id, "area": "grid", "page": 1, "sort": 1, "big": False,
                            "contactId": contact_id},
                       ]})
    assert resp.status_code == 400

    # 保存排列支持改关联：换人后可上墙（unlinked 改关联到新家人）
    resp = client.post("/api/admin/save_contact", headers=auth_headers, json={"name": "大女儿", "isFamily": True})
    daughter_id = resp.json()["data"]["contactId"]
    resp = client.post("/api/admin/save_layout", headers=auth_headers,
                       json={"items": [
                           {"photoId": dial_id, "area": "grid", "page": 1, "sort": 0, "big": True},
                           {"photoId": unlinked_id, "area": "grid", "page": 1, "sort": 1, "big": False,
                            "contactId": daughter_id},
                       ]})
    assert resp.status_code == 200
    resp = client.post("/api/admin/query_photos", headers=auth_headers, json={})
    photos = {p["photoId"]: p for p in resp.json()["data"]["photos"]}
    assert photos[unlinked_id]["contactId"] == daughter_id

    # 同家人重复上传电话照片 → 400（一人一照，引导换图）
    resp = client.post("/api/admin/upload_photo", headers=auth_headers,
                       files={"file": ("dup.jpg", sample_jpg, "image/jpeg")},
                       data={"kind": "dial", "contactId": str(contact_id)})
    assert resp.status_code == 400

    # 换图：文件名与 etag 更新，位置/关联保留
    old_file, old_etag = photos[dial_id]["fileName"], None
    resp = client.post("/api/admin/replace_photo", headers=auth_headers,
                       files={"file": ("new.jpg", sample_jpg, "image/jpeg")},
                       data={"photoId": str(dial_id)})
    assert resp.status_code == 200
    new_file = resp.json()["data"]["fileName"]
    assert new_file != old_file
    resp = client.post("/api/admin/query_photos", headers=auth_headers, json={})
    photos = {p["photoId"]: p for p in resp.json()["data"]["photos"]}
    assert photos[dial_id]["fileName"] == new_file
    assert photos[dial_id]["page"] == 1 and photos[dial_id]["contactId"] == contact_id

    # 删除照片
    resp = client.post("/api/admin/delete_photo", headers=auth_headers, json={"photoId": album_id})
    assert resp.status_code == 200
    resp = client.post("/api/admin/query_photos", headers=auth_headers, json={})
    assert album_id not in {p["photoId"] for p in resp.json()["data"]["photos"]}


def test_contact_flow(client, auth_headers, sample_jpg):
    # 重名 → 400
    client.post("/api/admin/save_contact", headers=auth_headers, json={"name": "大儿子", "isFamily": True})
    resp = client.post("/api/admin/save_contact", headers=auth_headers, json={"name": "大儿子", "isFamily": False})
    assert resp.status_code == 400

    resp = client.post("/api/admin/query_contacts", headers=auth_headers, json={})
    contacts = resp.json()["data"]["contacts"]
    assert len(contacts) == 1 and contacts[0]["isFamily"] is True
    contact_id = contacts[0]["contactId"]

    # 停用后仍出现在列表（enabled=false）
    resp = client.post("/api/admin/delete_contact", headers=auth_headers, json={"contactId": contact_id})
    assert resp.status_code == 200
    resp = client.post("/api/admin/query_contacts", headers=auth_headers, json={})
    assert resp.json()["data"]["contacts"][0]["enabled"] is False

    # 电话照片不能关联非家人 → 400
    resp = client.post("/api/admin/save_contact", headers=auth_headers, json={"name": "隔壁邻居", "isFamily": False})
    stranger_id = resp.json()["data"]["contactId"]
    resp = client.post("/api/admin/upload_photo", headers=auth_headers,
                       files={"file": ("p.jpg", sample_jpg, "image/jpeg")},
                       data={"kind": "dial", "contactId": str(stranger_id)})
    assert resp.status_code == 400


def test_settings_flow(client, auth_headers):
    resp = client.post("/api/admin/query_settings", headers=auth_headers, json={})
    assert resp.json()["data"] == {
        "autoAnswer": True, "autoSpeakerphone": True, "dndEnabled": False,
        "dndStart": "21:00", "dndEnd": "07:00", "uiTheme": "dark",
        "workflowEngineEnabled": False,
    }

    # 开免打扰不传时间 → 400
    resp = client.post("/api/admin/save_settings", headers=auth_headers, json={"dndEnabled": True})
    assert resp.status_code == 400

    # 正常保存免打扰（可跨天）
    resp = client.post("/api/admin/save_settings", headers=auth_headers,
                       json={"dndEnabled": True, "dndStart": "21:00", "dndEnd": "07:00"})
    assert resp.status_code == 200

    # 非法时间 → 400
    resp = client.post("/api/admin/save_settings", headers=auth_headers, json={"dndStart": "25:00"})
    assert resp.status_code == 400

    # 非法主题 → 400
    resp = client.post("/api/admin/save_settings", headers=auth_headers, json={"uiTheme": "blue"})
    assert resp.status_code == 400


def test_change_passcode(client, auth_headers):
    # 旧口令错 → 401
    resp = client.post("/api/admin/change_passcode", headers=auth_headers,
                       json={"oldPasscode": "bad", "newPasscode": "654321"})
    assert resp.status_code == 401

    # 新口令太短 → 400
    resp = client.post("/api/admin/change_passcode", headers=auth_headers,
                       json={"oldPasscode": "123456", "newPasscode": "123"})
    assert resp.status_code == 400

    # 成功后新口令可登录
    resp = client.post("/api/admin/change_passcode", headers=auth_headers,
                       json={"oldPasscode": "123456", "newPasscode": "654321"})
    assert resp.status_code == 200
    resp = client.post("/api/admin/login", json={"passcode": "654321"})
    assert resp.status_code == 200


def test_device_and_command_flow(client, auth_headers):
    # 设备未注册 → 404
    resp = client.post("/api/admin/query_device", headers=auth_headers, json={})
    assert resp.status_code == 404

    resp = client.post("/api/admin/send_command", headers=auth_headers, json={"action": "restart_app"})
    assert resp.status_code == 404

    # 非法指令 → 400
    client.post("/api/device/register", json={"name": "老家平板"})
    resp = client.post("/api/admin/send_command", headers=auth_headers, json={"action": "hack"})
    assert resp.status_code == 400

    # 正常下发（离线也接受 pending）
    resp = client.post("/api/admin/send_command", headers=auth_headers, json={"action": "restart_app"})
    assert resp.status_code == 200
    command_id = resp.json()["data"]["commandId"]

    resp = client.post("/api/admin/query_device", headers=auth_headers, json={})
    data = resp.json()["data"]
    assert data["online"] is False  # 从未心跳
    assert data["lastSeenAt"] is None
    assert data["syncedVersion"] == 0
