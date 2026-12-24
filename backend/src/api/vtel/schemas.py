"""请求体模型：内部 snake_case，别名对齐 API 契约的 camelCase。"""
from typing import List, Optional

from pydantic import BaseModel, ConfigDict, Field


class CamelModel(BaseModel):
    """允许按别名（camelCase）或字段名（snake_case）传参。"""

    model_config = ConfigDict(populate_by_name=True)


class LoginRequest(CamelModel):
    """admin_0001 登录请求。"""

    passcode: str


class SaveLayoutItem(CamelModel):
    """admin_0005 单个上墙照片项；contactId 仅 grid 区域生效（改关联），page 为页码（0 起）。"""

    photo_id: int = Field(alias="photoId")
    area: str  # grid / album
    page: int = 0  # 照片墙页码（0 起）
    sort: int
    big: bool
    contact_id: Optional[int] = Field(default=None, alias="contactId")


class SaveLayoutRequest(CamelModel):
    """admin_0005 保存排列请求：items 即本次上墙的全部照片。"""

    items: List[SaveLayoutItem]


class SaveContactRequest(CamelModel):
    """admin_0007 保存联系人请求。"""

    contact_id: Optional[int] = Field(default=None, alias="contactId")  # 缺省=新增
    name: str
    avatar_file: Optional[str] = Field(default=None, alias="avatarFile")
    is_family: bool = Field(alias="isFamily")


class DeletePhotoRequest(CamelModel):
    """admin_0004 删除照片请求。"""

    photo_id: int = Field(alias="photoId")


class DeleteContactRequest(CamelModel):
    """admin_0008 停用联系人请求。"""

    contact_id: int = Field(alias="contactId")


class SendCommandRequest(CamelModel):
    """admin_0010 下发远程指令请求。"""

    action: str  # restart_app / exit_lock / enter_lock


class SaveSettingsRequest(CamelModel):
    """admin_0012 保存设置请求：三个开关/主题均可选，只传变更项。"""

    auto_answer: Optional[bool] = Field(default=None, alias="autoAnswer")
    auto_speakerphone: Optional[bool] = Field(default=None, alias="autoSpeakerphone")
    dnd_enabled: Optional[bool] = Field(default=None, alias="dndEnabled")
    dnd_start: Optional[str] = Field(default=None, alias="dndStart")
    dnd_end: Optional[str] = Field(default=None, alias="dndEnd")
    ui_theme: Optional[str] = Field(default=None, alias="uiTheme")
    workflow_engine_enabled: Optional[bool] = Field(default=None, alias="workflowEngineEnabled")


class ChangePasscodeRequest(CamelModel):
    """admin_0013 修改口令请求。"""

    old_passcode: str = Field(alias="oldPasscode")
    new_passcode: str = Field(alias="newPasscode")


class RegisterRequest(CamelModel):
    """device_0001 设备注册请求。"""

    name: str


class PullConfigRequest(CamelModel):
    """device_0002 拉取配置请求。"""

    device_id: str = Field(alias="deviceId")
    version: int


class ExecutedCommandItem(CamelModel):
    """device_0003 指令执行回报项。"""

    command_id: int = Field(alias="commandId")
    status: str  # executed / failed
    result: str = ""


class CallEventItem(CamelModel):
    """device_0003 通话事件项。"""

    event: str  # dial_fail / dial_timeout / answer / unknown_caller
    contact_name: Optional[str] = Field(default=None, alias="contactName")
    ts: str


class ReportRequest(CamelModel):
    """device_0003 心跳与回报请求：三组字段均可选，至少传一项。"""

    device_id: str = Field(alias="deviceId")
    synced_version: Optional[int] = Field(default=None, alias="syncedVersion")
    executed_commands: Optional[List[ExecutedCommandItem]] = Field(default=None, alias="executedCommands")
    call_events: Optional[List[CallEventItem]] = Field(default=None, alias="callEvents")


class UploadWorkflowRequest(CamelModel):
    """device_0004 工作流录制上传请求：steps 为 v2 剧本步骤数组（兼容旧版扁平步骤）。"""

    device_id: str = Field(alias="deviceId")
    recorded_at: int = Field(alias="recordedAt")
    steps: List[dict]
    version: int = 2


class SaveWorkflowRequest(CamelModel):
    """admin_0015 手工编辑工作流请求：整组步骤替换保存。"""

    steps: List[dict]
    version: int = 2
