"""业务逻辑层：admin 14 接口 + device 3 接口 + 媒体文件（路由层只做参数接转）。"""
import hashlib
import io
import json
import re
import secrets
import uuid
from datetime import timedelta
from pathlib import Path
from typing import List, Optional

from fastapi import UploadFile
from sqlalchemy import func, select
from sqlalchemy.orm import Session

from src.api.vtel.models import AdminToken, AppSetting, Contact, Device, Photo, RemoteCommand
from src.core.config import settings
from src.core.database import bump_config_version, get_config_version, get_setting
from src.core.security import hash_passcode, login_limiter, verify_passcode
from src.utils.exceptions import AppException
from src.utils.time_util import parse_utc, utc_after_str, utc_now, utc_now_str

# 媒体文件名白名单（防目录穿越），与 apiDoc media_0001 约定一致
MEDIA_NAME_RE = re.compile(r"^[A-Za-z0-9_]+\.(jpg|png|webp)$")
ALLOWED_EXT = {"jpg", "png", "webp"}
MAX_UPLOAD_BYTES = 10 * 1024 * 1024  # 10MB
MAX_IMAGE_EDGE = 1600  # 上传图片长边上限（超过则等比压缩，平板加载提速省内存）
VALID_ACTIONS = {"restart_app", "exit_lock", "enter_lock", "reset_photo_layout",
                 "start_workflow_recording", "stop_workflow_recording"}
WORKFLOW_KEY = "dial_workflow"  # 拨打工作流（录制步骤 JSON）的 AppSetting 键
HHMM_RE = re.compile(r"^([01]\d|2[0-3]):[0-5]\d$")
SORT_OFF_WALL = -1  # 约定：sort=-1 表示在素材库但未上墙

ADMIN_TOKEN_TTL_DAYS = 7


# ---------- 内部小工具 ----------

def _bool_to_int(value: bool) -> int:
    """布尔转库内 0/1。"""
    return 1 if value else 0


def _check_hhmm(text: str) -> None:
    """校验 HH:mm 时间格式，不合法抛 400。"""
    if not HHMM_RE.match(text or ""):
        raise AppException("时间格式应为 HH:mm", code=400)


def _media_path(file_name: str) -> Path:
    """按白名单校验文件名并返回 media 路径；非法或不存在抛 404。"""
    if not MEDIA_NAME_RE.match(file_name):
        raise AppException("文件名不合法", code=404)
    path = settings.media_dir / file_name
    if not path.is_file():
        raise AppException("文件不存在", code=404)
    return path


def _file_etag(path: Path) -> str:
    """文件内容指纹（sha256 前 16 位）。"""
    return hashlib.sha256(path.read_bytes()).hexdigest()[:16]


def _compress_image(content: bytes, ext: str) -> bytes:
    """上传图片压缩：长边超过 MAX_IMAGE_EDGE 等比缩小 + 重编码（JPEG q85 / WEBP q85 / PNG optimize）。

    结果不小于原图时回退原图；任何异常（缺 Pillow、非法图片）都回退原图，绝不阻断上传。
    """
    try:
        from PIL import Image

        img = Image.open(io.BytesIO(content))
        img.load()
        w, h = img.size
        edge = max(w, h)
        scale = MAX_IMAGE_EDGE / edge if edge > MAX_IMAGE_EDGE else 1.0
        if scale < 1.0:
            img = img.resize((round(w * scale), round(h * scale)), Image.LANCZOS)
        buf = io.BytesIO()
        if ext in ("jpg", "jpeg"):
            img.convert("RGB").save(buf, "JPEG", quality=85, optimize=True)
        elif ext == "webp":
            img.save(buf, "WEBP", quality=85)
        else:  # png
            img.save(buf, "PNG", optimize=True)
            if scale >= 1.0 and buf.tell() >= len(content):
                return content  # 小 PNG 不折腾
        out = buf.getvalue()
        return out if len(out) < len(content) else content
    except Exception:
        return content


def _save_upload(content: bytes, ext: str, prefix: str) -> tuple[str, str]:
    """落盘上传文件（大图自动压缩），返回 (file_name, etag)。etag 按最终落盘内容计算。"""
    file_name = f"{prefix}_{uuid.uuid4().hex[:12]}.{ext}"
    data = _compress_image(content, ext)
    etag = hashlib.sha256(data).hexdigest()[:16]
    (settings.media_dir / file_name).write_bytes(data)
    return file_name, etag


def _get_only_device(db: Session) -> Optional[Device]:
    """单设备原型：取最新注册的设备。"""
    return db.scalar(select(Device).order_by(Device.create_time.desc(), Device.id).limit(1))


def _touch_device(db: Session, device: Device) -> None:
    """更新设备心跳时间。"""
    device.last_seen_at = utc_now_str()


# ---------- admin_0001 登录 ----------

def login(db: Session, passcode: str) -> str:
    """口令登录，颁发 token；连续错误触发限速（429）。"""
    login_limiter.check_locked()
    stored = get_setting(db, "access_passcode")
    if not verify_passcode(passcode, stored):
        login_limiter.record_fail()
        raise AppException("口令错误", code=401)
    login_limiter.reset()
    token = secrets.token_hex(32)
    db.add(AdminToken(token=token, create_time=utc_now_str(),
                      expires_at=utc_after_str(days=ADMIN_TOKEN_TTL_DAYS)))
    db.commit()
    return token


# ---------- admin_0002 照片列表 ----------

def query_photos(db: Session) -> List[dict]:
    """素材库全部 enabled=1 照片（含布局标记），供虚拟平板渲染。"""
    rows = db.execute(
        select(Photo, Contact.name)
        .outerjoin(Contact, Photo.contact_id == Contact.id)
        .where(Photo.enabled == 1)
        .order_by(Photo.kind, Photo.sort, Photo.id)
    ).all()
    return [
        {
            "photoId": photo.id,
            "fileName": photo.file_name,
            "kind": photo.kind,
            "contactId": photo.contact_id,
            "contactName": contact_name,
            "page": photo.page,
            "sort": photo.sort,
            "big": photo.big == 1,
        }
        for photo, contact_name in rows
    ]


# ---------- admin_0003 上传图片 ----------

def upload_photo(db: Session, file: UploadFile, kind: Optional[str], contact_id: Optional[int]) -> dict:
    """上传图片：dial/album 先落素材库（不上墙），avatar 只存文件。

    上传本身不触发 config_version 自增。
    """
    ext = (file.filename or "").rsplit(".", 1)[-1].lower()
    if ext not in ALLOWED_EXT:
        raise AppException("仅支持 jpg/png/webp 图片", code=400)
    content = file.file.read()
    if len(content) > MAX_UPLOAD_BYTES:
        raise AppException("图片不能超过 10MB", code=400)
    if len(content) == 0:
        raise AppException("文件内容为空", code=400)

    if kind is None or kind == "avatar":
        # 头像：只存文件，供 save_contact 引用
        file_name, _ = _save_upload(content, ext, "a")
        return {"photoId": None, "fileName": file_name}

    if kind not in {"dial", "album"}:
        raise AppException("kind 取值应为 dial / album / avatar", code=400)

    if kind == "dial":
        if contact_id is not None:
            contact = db.get(Contact, contact_id)
            if contact is None or contact.enabled != 1:
                raise AppException("联系人不存在或已停用", code=400)
            if contact.is_family != 1:
                raise AppException("电话照片只能关联家人白名单里的联系人", code=400)
            # 一人一照：该家人已有电话照片时不再接受新上传，走「换图」更换
            dup = db.scalar(select(Photo.id).where(
                Photo.contact_id == contact_id, Photo.kind == "dial", Photo.enabled == 1))
            if dup is not None:
                raise AppException("该家人已有电话照片，请在素材库用「换图」更换图片", code=400)

    # dial/album 入库后一律先落在素材库（sort=-1，不上墙），由「保存排列」决定上墙页码
    file_name, etag = _save_upload(content, ext, "p")
    photo = Photo(
        file_name=file_name,
        kind=kind,
        contact_id=contact_id if kind == "dial" else None,
        sort=SORT_OFF_WALL,
        big=0,
        enabled=1,
        etag=etag,
        create_time=utc_now_str(),
    )
    db.add(photo)
    db.commit()
    return {"photoId": photo.id, "fileName": file_name}


# ---------- admin_0014 更换照片 ----------

def replace_photo(db: Session, photo_id: int, file: UploadFile) -> dict:
    """更换照片图片：只换文件内容，布局位置/大小/关联全保留（一人一照的「修改图片」通道）。"""
    photo = db.get(Photo, photo_id)
    if photo is None or photo.enabled != 1:
        raise AppException("照片不存在", code=404)
    ext = (file.filename or "").rsplit(".", 1)[-1].lower()
    if ext not in ALLOWED_EXT:
        raise AppException("仅支持 jpg/png/webp 图片", code=400)
    content = file.file.read()
    if len(content) > MAX_UPLOAD_BYTES:
        raise AppException("图片不能超过 10MB", code=400)
    if len(content) == 0:
        raise AppException("文件内容为空", code=400)

    file_name, etag = _save_upload(content, ext, "p")

    # 旧文件已无引用，直接清理
    old_path = settings.media_dir / photo.file_name
    if MEDIA_NAME_RE.match(photo.file_name) and old_path.is_file():
        old_path.unlink()

    photo.file_name = file_name
    photo.etag = etag
    photo.modify_time = utc_now_str()
    # 版本自增让平板按新 etag 增量下载新图
    bump_config_version(db)
    db.commit()
    return {"photoId": photo.id, "fileName": file_name}


# ---------- admin_0004 删除照片 ----------

def delete_photo(db: Session, photo_id: int) -> None:
    """删除照片：enabled=0（文件延迟清理，后台任务 24h 后删）。"""
    photo = db.get(Photo, photo_id)
    if photo is None or photo.enabled != 1:
        raise AppException("照片不存在", code=404)
    photo.enabled = 0
    photo.sort = SORT_OFF_WALL
    photo.modify_time = utc_now_str()
    bump_config_version(db)
    db.commit()


# ---------- admin_0005 保存排列 ----------

def save_layout(db: Session, items: List[dict]) -> dict:
    """保存虚拟平板编排：items 即全部上墙照片，未列出的移到素材库（sort=-1）。

    grid→dial 需照片已关联联系人；album→album 清空关联；同一家人只能有一张电话照片上墙。
    """
    for item in items:
        if item["area"] not in {"grid", "album"}:
            raise AppException("area 取值应为 grid / album", code=400)
    listed_ids = {item["photoId"] for item in items}
    photos = db.scalars(select(Photo).where(Photo.enabled == 1)).all()

    # 先算每张照片的最终关联（items.contactId 可改关联），用于同家人唯一性校验
    final_contact = {}
    for item in items:
        photo = db.get(Photo, item["photoId"])
        if photo is None or photo.enabled != 1:
            raise AppException(f"照片 {item['photoId']} 不存在", code=404)
        if item["area"] == "grid":
            cid = item["contactId"] if item.get("contactId") is not None else photo.contact_id
            if cid is not None:
                contact = db.get(Contact, cid)
                if contact is None or contact.enabled != 1:
                    raise AppException("联系人不存在或已停用", code=400)
                if contact.is_family != 1:
                    raise AppException("电话照片只能关联家人白名单里的联系人", code=400)
            final_contact[item["photoId"]] = cid

    # 同一家人只能有一张电话照片上墙（防止墙上出现多个同一个人的拨打入口）
    owner = {}
    for photo_id, cid in final_contact.items():
        if cid is not None:
            if cid in owner:
                name = db.get(Contact, cid).name
                raise AppException(f"「{name}」只能有一张电话照片上墙，请用素材库的「换图」更换照片", code=400)
            owner[cid] = photo_id

    for item in items:
        photo = db.get(Photo, item["photoId"])
        if photo is None or photo.enabled != 1:
            raise AppException(f"照片 {item['photoId']} 不存在", code=404)
        if item["area"] == "grid":
            # 改关联：items 可携带 contactId；未关联家人不能上拨打网格
            if item.get("contactId") is not None:
                contact = db.get(Contact, item["contactId"])
                if contact is None or contact.enabled != 1:
                    raise AppException("联系人不存在或已停用", code=400)
                if contact.is_family != 1:
                    raise AppException("电话照片只能关联家人白名单里的联系人", code=400)
                photo.contact_id = item["contactId"]
            if photo.contact_id is None:
                raise AppException(f"照片 {photo.id} 未关联家人，不能放入拨打网格", code=400)
            photo.kind = "dial"
            photo.big = _bool_to_int(item["big"])
        else:
            photo.kind = "album"
            photo.big = 0
            photo.contact_id = None
        photo.page = item.get("page", 0)  # 照片墙页码（0 起）
        photo.sort = item["sort"]
        photo.modify_time = utc_now_str()

    # 未列入 items 的照片移出平板（仍在素材库）
    for photo in photos:
        if photo.id not in listed_ids:
            photo.sort = SORT_OFF_WALL
            photo.modify_time = utc_now_str()

    version = bump_config_version(db)
    db.commit()
    return {"configVersion": version}


# ---------- admin_0006 联系人列表 ----------

def query_contacts(db: Session) -> List[dict]:
    """联系人列表（含停用项，前端灰显）。"""
    rows = db.scalars(select(Contact).order_by(Contact.id)).all()
    return [
        {
            "contactId": c.id,
            "name": c.name,
            "avatarFile": c.avatar_file or None,
            "isFamily": c.is_family == 1,
            "enabled": c.enabled == 1,
        }
        for c in rows
    ]


# ---------- admin_0007 保存联系人 ----------

def save_contact(db: Session, contact_id: Optional[int], name: str,
                 avatar_file: Optional[str], is_family: bool) -> dict:
    """新增/编辑联系人；重名拒存。"""
    name = (name or "").strip()
    if not name:
        raise AppException("联系人名不能为空", code=400)
    if avatar_file and not MEDIA_NAME_RE.match(avatar_file):
        raise AppException("头像文件名不合法", code=400)

    dup = db.scalar(select(Contact).where(Contact.name == name, Contact.id != contact_id))
    if dup is not None:
        raise AppException("联系人重名", code=400)

    if contact_id is None:
        contact = Contact(name=name, create_time=utc_now_str())
        db.add(contact)
    else:
        contact = db.get(Contact, contact_id)
        if contact is None:
            raise AppException("联系人不存在", code=404)
        contact.name = name
    contact.avatar_file = avatar_file or ""
    contact.is_family = _bool_to_int(is_family)
    contact.modify_time = utc_now_str()

    version = bump_config_version(db)
    db.commit()
    return {"contactId": contact.id, "configVersion": version}


# ---------- admin_0008 停用联系人 ----------

def delete_contact(db: Session, contact_id: int) -> None:
    """停用联系人：enabled=0，其关联电话照片同批移出平板（仍在素材库）。"""
    contact = db.get(Contact, contact_id)
    if contact is None or contact.enabled != 1:
        raise AppException("联系人不存在", code=404)
    contact.enabled = 0
    contact.modify_time = utc_now_str()
    for photo in db.scalars(select(Photo).where(Photo.contact_id == contact_id, Photo.kind == "dial")):
        photo.sort = SORT_OFF_WALL
        photo.modify_time = utc_now_str()
    bump_config_version(db)
    db.commit()


# ---------- admin_0009 设备状态 ----------

def query_device(db: Session) -> dict:
    """设备状态：online 服务端按 last_seen_at + 90s 计算，不落库。"""
    device = _get_only_device(db)
    if device is None:
        raise AppException("设备尚未注册", code=404)

    last = parse_utc(device.last_seen_at or "")
    online = last is not None and (utc_now() - last).total_seconds() < settings.device_online_seconds

    # 通话事件日志：读最后 20 条，倒序（最新在前）
    events: List[dict] = []
    if settings.call_event_log.is_file():
        lines = settings.call_event_log.read_text(encoding="utf-8").splitlines()
        for line in reversed(lines[-20:]):
            try:
                events.append(json.loads(line))
            except json.JSONDecodeError:
                continue

    # 近 7 天通话统计：子女远程也能看老人拨打/接听情况
    weekly = {"dialFail": 0, "dialTimeout": 0, "answer": 0, "unknownCaller": 0}
    weekly_contacts: dict[str, int] = {}
    cutoff = utc_now() - timedelta(days=7)
    if settings.call_event_log.is_file():
        for line in settings.call_event_log.read_text(encoding="utf-8").splitlines():
            try:
                ev = json.loads(line)
            except json.JSONDecodeError:
                continue
            ts = parse_utc(ev.get("ts") or "")
            if ts is None or ts < cutoff:
                continue
            kind = ev.get("event") or ""
            key = {"dial_fail": "dialFail", "dial_timeout": "dialTimeout",
                   "answer": "answer", "unknown_caller": "unknownCaller"}.get(kind)
            if key:
                weekly[key] += 1
            # 主动拨打类事件按联系人聚合（answer 也算，说明这个联系人活跃）
            name = (ev.get("contactName") or "").strip()
            if name and kind != "unknown_caller":
                weekly_contacts[name] = weekly_contacts.get(name, 0) + 1
    top_contacts = [{"contactName": n, "count": c}
                    for n, c in sorted(weekly_contacts.items(), key=lambda kv: -kv[1])[:5]]

    return {
        "deviceId": device.id,
        "name": device.name,
        "online": online,
        "lastSeenAt": device.last_seen_at,
        "syncedVersion": device.synced_version,
        "latestVersion": get_config_version(db),
        "recentCallEvents": events,
        "weeklyStats": weekly,
        "weeklyTopContacts": top_contacts,
    }


# ---------- admin_0010 下发远程指令 ----------

def send_command(db: Session, action: str) -> dict:
    """下发远程指令：平板离线也接受（pending 待领）。"""
    if action not in VALID_ACTIONS:
        raise AppException("action 取值应为 restart_app / exit_lock / enter_lock / reset_photo_layout", code=400)
    device = _get_only_device(db)
    if device is None:
        raise AppException("设备尚未注册", code=404)
    command = RemoteCommand(device_id=device.id, action=action, create_time=utc_now_str())
    db.add(command)
    # 版本自增让平板在下一轮 pull_config 领到指令
    bump_config_version(db)
    db.commit()
    return {"commandId": command.id}


# ---------- 可控工作流：录制上传 / 后台查看编辑 ----------

def _upsert_setting(db: Session, key: str, value: str) -> None:
    """AppSetting 键值 upsert（工作流等非配置版本内容用）。"""
    row = db.get(AppSetting, key)
    if row is None:
        db.add(AppSetting(key=key, value=value))
    else:
        row.value = value


def _upgrade_steps(steps: list) -> list:
    """旧版扁平步骤（一期录制器字段）升格为 v2 统一步骤模型；已是 v2（含 match）原样保留。

    v2：{"id","goal","match":{viewId,text,desc,cls,clickable},"refPoint","action","timeoutMs","onFail"}
    """
    out = []
    for i, s in enumerate(steps or []):
        if not isinstance(s, dict):
            continue
        if "match" in s and isinstance(s["match"], dict):
            out.append(s)
            continue
        match = {k: s[k] for k in ("viewId", "text", "desc", "cls", "clickable") if s.get(k) is not None}
        ref = {"cx": s["cx"], "cy": s["cy"]} if s.get("cx") is not None and s.get("cy") is not None else None
        v2 = {
            "id": f"s{i + 1}",
            "goal": f"步骤 {i + 1}",
            "match": match,
            "action": "click",
            "timeoutMs": 3500,
            "onFail": "next_level",
        }
        if ref:
            v2["refPoint"] = ref
        out.append(v2)
    return out


def upload_workflow(db: Session, device_id: str, recorded_at: int, steps: list, version: int = 2) -> dict:
    """device_0004 平板上传录制的拨打工作流（v2 剧本，旧版自动升格，覆盖旧版）。"""
    device = db.get(Device, device_id)
    if device is None:
        raise AppException("设备不存在", code=404)
    if not steps:
        raise AppException("steps 为空（可能录制期间节点树被微信屏蔽）", code=400)
    _upsert_setting(db, WORKFLOW_KEY, json.dumps(
        {"version": version, "steps": _upgrade_steps(steps),
         "recordedAt": recorded_at, "source": "recorded"},
        ensure_ascii=False,
    ))
    db.commit()
    return {"stepCount": len(steps)}


def query_workflow(db: Session) -> dict:
    """admin_0014 查看当前拨打工作流（未录制过返回 exists=False）。"""
    raw = get_setting(db, WORKFLOW_KEY)
    if not raw:
        return {"exists": False, "version": 2, "steps": []}
    data = json.loads(raw)
    return {"exists": True, "version": data.get("version", 2),
            "recordedAt": data.get("recordedAt"),
            "source": data.get("source"), "steps": data.get("steps", [])}


def save_workflow(db: Session, steps: list, version: int = 2) -> dict:
    """admin_0015 手工编辑工作流步骤（页面变化后家属直接改特征字段，不用重新录制）。"""
    if not isinstance(steps, list):
        raise AppException("steps 应为步骤数组", code=400)
    existing = get_setting(db, WORKFLOW_KEY)
    recorded_at = json.loads(existing).get("recordedAt") if existing else None
    _upsert_setting(db, WORKFLOW_KEY, json.dumps(
        {"version": version, "steps": _upgrade_steps(steps),
         "recordedAt": recorded_at, "source": "manual"},
        ensure_ascii=False,
    ))
    db.commit()
    return {"stepCount": len(steps)}


# ---------- admin_0011 / 0012 设置 ----------

def _settings_payload(db: Session) -> dict:
    """组装设置响应（admin_0011）与下发 settings（device_0002）共用。"""
    return {
        "autoAnswer": get_setting(db, "auto_answer") == "1",
        "autoSpeakerphone": get_setting(db, "auto_speakerphone") == "1",
        "dndEnabled": get_setting(db, "dnd_enabled") == "1",
        "dndStart": get_setting(db, "dnd_start"),
        "dndEnd": get_setting(db, "dnd_end"),
        "uiTheme": get_setting(db, "ui_theme"),
        # 工作流引擎灰度开关（默认关：false 时平板拨打 100% 走硬编码流程，可随时回退）
        "workflowEngineEnabled": get_setting(db, "workflow_engine_enabled") == "1",
    }


def query_settings(db: Session) -> dict:
    """查询设置（不返回口令；口令模块显隐由管理页前端本地实现）。"""
    return _settings_payload(db)


def save_settings(db: Session, body: dict) -> dict:
    """保存设置：只更新传入项；dndEnabled=true 时须同时传起止时间。"""
    mapping = {
        "autoAnswer": "auto_answer",
        "autoSpeakerphone": "auto_speakerphone",
        "uiTheme": "ui_theme",
        "dndEnabled": "dnd_enabled",
        "dndStart": "dnd_start",
        "dndEnd": "dnd_end",
        "workflowEngineEnabled": "workflow_engine_enabled",
    }
    updates = {k: v for k, v in body.items() if v is not None and k in mapping}

    if "uiTheme" in updates and updates["uiTheme"] not in {"dark", "light"}:
        raise AppException("uiTheme 取值应为 dark / light", code=400)
    if "dndStart" in updates:
        _check_hhmm(updates["dndStart"])
    if "dndEnd" in updates:
        _check_hhmm(updates["dndEnd"])
    if updates.get("dndEnabled") is True and ("dndStart" not in updates or "dndEnd" not in updates):
        raise AppException("开启免打扰时须同时传起止时间", code=400)

    now = utc_now_str()
    for api_key, db_key in mapping.items():
        if api_key not in updates:
            continue
        value = updates[api_key]
        if isinstance(value, bool):
            value = "1" if value else "0"
        row = db.get(AppSetting, db_key)
        if row is None:
            db.add(AppSetting(key=db_key, value=value, modify_time=now))
        else:
            row.value = value
            row.modify_time = now

    version = bump_config_version(db)
    db.commit()
    return {"configVersion": version}


# ---------- admin_0013 修改口令 ----------

def change_passcode(db: Session, old_passcode: str, new_passcode: str) -> None:
    """修改口令：旧口令错抛 401；新口令 ≥6 位；不触发 config_version 自增。"""
    stored = get_setting(db, "access_passcode")
    if not verify_passcode(old_passcode, stored):
        raise AppException("旧口令错误", code=401)
    if len(new_passcode) < 6:
        raise AppException("新口令至少 6 位", code=400)
    row = db.get(AppSetting, "access_passcode")
    row.value = hash_passcode(new_passcode)
    row.modify_time = utc_now_str()
    db.commit()


# ---------- device_0001 设备注册 ----------

def register_device(db: Session, name: str) -> dict:
    """设备注册（幂等）：同名片直接返回已有记录。"""
    name = (name or "").strip()
    if not name:
        raise AppException("设备名不能为空", code=400)
    device = db.scalar(select(Device).where(Device.name == name))
    if device is not None:
        return {"deviceId": device.id}
    device = Device(id=secrets.token_hex(32), name=name, create_time=utc_now_str())
    db.add(device)
    db.commit()
    return {"deviceId": device.id}


# ---------- device_0002 拉取配置 ----------

def pull_config(db: Session, device_id: str, version: int) -> dict:
    """按版本增量拉取配置；版本相同只回 latestVersion。"""
    device = db.get(Device, device_id)
    if device is None:
        raise AppException("设备不存在", code=404)
    _touch_device(db, device)
    db.commit()

    latest = get_config_version(db)
    if version >= latest:
        return {"latestVersion": latest}

    contacts = [
        {"contactId": c.id, "name": c.name, "avatarFile": c.avatar_file or None, "isFamily": c.is_family == 1}
        for c in db.scalars(select(Contact).where(Contact.enabled == 1).order_by(Contact.id))
    ]
    wall = db.scalars(
        select(Photo)
        .where(Photo.enabled == 1, Photo.sort >= 0)
        .order_by(Photo.page, Photo.kind, Photo.sort)
    ).all()
    photos = [
        {"photoId": p.id, "fileName": p.file_name, "etag": p.etag, "kind": p.kind}
        for p in wall
    ]
    grid = [
        {"photoId": p.id, "file": p.file_name, "contactId": p.contact_id,
         "big": p.big == 1, "page": p.page, "sort": p.sort}
        for p in wall if p.kind == "dial"
    ]
    album = [
        {"photoId": p.id, "file": p.file_name, "page": p.page, "sort": p.sort}
        for p in wall if p.kind == "album"
    ]
    whitelist = [
        c.name for c in db.scalars(select(Contact).where(Contact.enabled == 1, Contact.is_family == 1))
    ]
    commands = [
        {"commandId": cmd.id, "action": cmd.action}
        for cmd in db.scalars(
            select(RemoteCommand).where(RemoteCommand.device_id == device_id, RemoteCommand.status == "pending")
        )
    ]
    return {
        "latestVersion": latest,
        "contacts": contacts,
        "photos": photos,
        "photoLayout": {"grid": grid, "album": album},
        "whitelistNames": whitelist,
        "settings": _settings_payload(db),
        # 拨打剧本随配置下发（AppSetting dial_workflow；未录制过为 None）
        "script": json.loads(get_setting(db, WORKFLOW_KEY)) if get_setting(db, WORKFLOW_KEY) else None,
        "pendingCommands": commands,
    }


# ---------- device_0003 心跳与回报 ----------

def report(db: Session, device_id: str, synced_version: Optional[int],
           executed_commands: Optional[List[dict]], call_events: Optional[List[dict]]) -> None:
    """心跳与回报：更新 last_seen_at；回写同步版本、指令结果；通话事件落 JSONL 日志。"""
    device = db.get(Device, device_id)
    if device is None:
        raise AppException("设备不存在", code=404)
    _touch_device(db, device)

    if synced_version is not None:
        device.synced_version = synced_version

    for cmd in executed_commands or []:
        command = db.get(RemoteCommand, cmd["commandId"])
        if command is None or command.device_id != device_id:
            continue  # 非本设备指令忽略，不阻断其余回报
        command.status = cmd["status"]
        command.result = cmd.get("result") or ""
        command.executed_at = utc_now_str()

    if call_events:
        settings.call_event_log.parent.mkdir(parents=True, exist_ok=True)
        with settings.call_event_log.open("a", encoding="utf-8") as f:
            for event in call_events:
                f.write(json.dumps({**event, "deviceId": device_id}, ensure_ascii=False) + "\n")

    db.commit()


# ---------- media_0001 图片下载 ----------

def resolve_media(file_name: str) -> tuple[Path, str]:
    """校验并返回媒体文件路径与 etag；非法或不存在抛 404。"""
    path = _media_path(file_name)
    return path, _file_etag(path)


# ---------- 后台任务：照片文件延迟清理 ----------

def cleanup_deleted_photos() -> None:
    """删除 enabled=0 且 modify_time 超过 24h 的照片文件（由 main.py 定时调度）。"""
    from datetime import timedelta

    from src.core.database import SessionLocal

    cutoff = (utc_now() - timedelta(hours=24)).strftime("%Y-%m-%dT%H:%M:%SZ")
    with SessionLocal() as db:
        photos = db.scalars(select(Photo).where(Photo.enabled == 0, Photo.modify_time < cutoff)).all()
        for photo in photos:
            path = settings.media_dir / photo.file_name
            if MEDIA_NAME_RE.match(photo.file_name) and path.is_file():
                path.unlink()  # 文件已无元数据引用，直接清理
            db.delete(photo)
        db.commit()
