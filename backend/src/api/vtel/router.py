"""路由层：17 个接口 + 媒体下载，业务逻辑全部委托 service。"""
from typing import Optional

from fastapi import APIRouter, Depends, File, Form, Request, Response, UploadFile
from fastapi.responses import FileResponse
from sqlalchemy.orm import Session

from src.api.vtel import service
from src.utils.exceptions import AppException
from src.api.vtel.schemas import (
    CallEventItem,
    ChangePasscodeRequest,
    DeleteContactRequest,
    DeletePhotoRequest,
    ExecutedCommandItem,
    LoginRequest,
    PullConfigRequest,
    RegisterRequest,
    ReportRequest,
    SaveContactRequest,
    SaveLayoutRequest,
    SaveSettingsRequest,
    SaveWorkflowRequest,
    SendCommandRequest,
    UploadWorkflowRequest,
)
from src.core.database import get_db
from src.core.security import require_token
from src.utils.response import success

router = APIRouter()

# ---------- admin 组（口令登录 + token 鉴权） ----------


@router.post("/api/admin/login")
def admin_login(body: LoginRequest, db: Session = Depends(get_db)):
    """admin_0001 管理页登录。"""
    token = service.login(db, body.passcode)
    return success({"token": token})


@router.post("/api/admin/query_photos")
def admin_query_photos(db: Session = Depends(get_db), _: str = Depends(require_token)):
    """admin_0002 照片列表。"""
    return success({"photos": service.query_photos(db)})


@router.post("/api/admin/upload_photo")
async def admin_upload_photo(
    file: UploadFile = File(...),
    kind: Optional[str] = Form(default=None),
    contactId: Optional[int] = Form(default=None),
    db: Session = Depends(get_db),
    _: str = Depends(require_token),
):
    """admin_0003 上传图片（multipart 例外登记）。"""
    return success(service.upload_photo(db, file, kind, contactId))


@router.post("/api/admin/replace_photo")
async def admin_replace_photo(
    file: UploadFile = File(...),
    photoId: int = Form(...),
    db: Session = Depends(get_db),
    _: str = Depends(require_token),
):
    """admin_0014 更换照片图片（multipart 例外登记）：位置/大小/关联保留，只换图。"""
    return success(service.replace_photo(db, photoId, file))


@router.post("/api/admin/delete_photo")
def admin_delete_photo(body: DeletePhotoRequest, db: Session = Depends(get_db), _: str = Depends(require_token)):
    """admin_0004 删除照片。"""
    service.delete_photo(db, body.photo_id)
    return success(None)


@router.post("/api/admin/save_layout")
def admin_save_layout(body: SaveLayoutRequest, db: Session = Depends(get_db), _: str = Depends(require_token)):
    """admin_0005 保存排列。"""
    items = [item.model_dump(by_alias=True) for item in body.items]
    return success(service.save_layout(db, items))


@router.post("/api/admin/query_contacts")
def admin_query_contacts(db: Session = Depends(get_db), _: str = Depends(require_token)):
    """admin_0006 联系人列表。"""
    return success({"contacts": service.query_contacts(db)})


@router.post("/api/admin/save_contact")
def admin_save_contact(body: SaveContactRequest, db: Session = Depends(get_db), _: str = Depends(require_token)):
    """admin_0007 保存联系人。"""
    return success(service.save_contact(db, body.contact_id, body.name, body.avatar_file, body.is_family))


@router.post("/api/admin/delete_contact")
def admin_delete_contact(body: DeleteContactRequest, db: Session = Depends(get_db), _: str = Depends(require_token)):
    """admin_0008 停用联系人。"""
    service.delete_contact(db, body.contact_id)
    return success(None)


@router.post("/api/admin/query_device")
def admin_query_device(db: Session = Depends(get_db), _: str = Depends(require_token)):
    """admin_0009 设备状态。"""
    return success(service.query_device(db))


@router.post("/api/admin/send_command")
def admin_send_command(body: SendCommandRequest, db: Session = Depends(get_db), _: str = Depends(require_token)):
    """admin_0010 下发远程指令。"""
    return success(service.send_command(db, body.action))


@router.post("/api/admin/query_settings")
def admin_query_settings(db: Session = Depends(get_db), _: str = Depends(require_token)):
    """admin_0011 查询设置。"""
    return success(service.query_settings(db))


@router.post("/api/admin/save_settings")
def admin_save_settings(body: SaveSettingsRequest, db: Session = Depends(get_db), _: str = Depends(require_token)):
    """admin_0012 保存设置。"""
    return success(service.save_settings(db, body.model_dump(by_alias=True)))


@router.post("/api/admin/change_passcode")
def admin_change_passcode(body: ChangePasscodeRequest, db: Session = Depends(get_db), _: str = Depends(require_token)):
    """admin_0013 修改口令。"""
    service.change_passcode(db, body.old_passcode, body.new_passcode)
    return success(None)


# ---------- device 组（device_id 区分，无口令） ----------


@router.post("/api/device/register")
def device_register(body: RegisterRequest, db: Session = Depends(get_db)):
    """device_0001 设备注册（幂等）。"""
    return success(service.register_device(db, body.name))


@router.post("/api/device/pull_config")
def device_pull_config(body: PullConfigRequest, db: Session = Depends(get_db)):
    """device_0002 拉取配置（按版本增量）。"""
    return success(service.pull_config(db, body.device_id, body.version))


@router.post("/api/device/report")
def device_report(body: ReportRequest, db: Session = Depends(get_db)):
    """device_0003 心跳与回报。"""
    if body.synced_version is None and not body.executed_commands and not body.call_events:
        raise AppException("至少传一项回报内容", code=400)
    service.report(
        db,
        body.device_id,
        body.synced_version,
        [cmd.model_dump(by_alias=True) for cmd in body.executed_commands or []],
        [event.model_dump(by_alias=True) for event in body.call_events or []],
    )
    return success(None)


@router.post("/api/device/upload_workflow")
def device_upload_workflow(body: UploadWorkflowRequest, db: Session = Depends(get_db)):
    """device_0004 工作流录制上传（v2 剧本，兼容旧版扁平步骤升格）。"""
    return success(service.upload_workflow(db, body.device_id, body.recorded_at, body.steps, body.version))


@router.post("/api/admin/query_workflow")
def admin_query_workflow(db: Session = Depends(get_db), _: str = Depends(require_token)):
    """admin_0014 查看当前拨打工作流步骤。"""
    return success(service.query_workflow(db))


@router.post("/api/admin/save_workflow")
def admin_save_workflow(body: SaveWorkflowRequest, db: Session = Depends(get_db), _: str = Depends(require_token)):
    """admin_0015 手工编辑拨打工作流步骤。"""
    return success(service.save_workflow(db, body.steps, body.version))


# ---------- media（GET 例外登记） ----------


@router.get("/media/{file_name}")
def media_get(file_name: str, request: Request):
    """media_0001 图片下载：白名单防穿越 + ETag 缓存。"""
    path, etag = service.resolve_media(file_name)
    if request.headers.get("if-none-match") == etag:
        return Response(status_code=304, headers={"ETag": etag, "Cache-Control": "max-age=86400"})
    return FileResponse(
        path,
        headers={"ETag": etag, "Cache-Control": "max-age=86400"},
        media_type="image/webp" if file_name.endswith(".webp") else "image/jpeg" if file_name.endswith(".jpg") else "image/png",
    )
