"""应用入口：注册路由、异常处理、静态托管管理页、启动建库与后台清理任务。"""
import asyncio
import contextlib

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from fastapi.staticfiles import StaticFiles

from src.api.vtel import service
from src.api.vtel.router import router
from src.core.config import BACKEND_DIR, settings
from src.core.database import init_db
from src.utils.exceptions import AppException
from src.utils.response import error

CLEANUP_INTERVAL_SECONDS = 3600  # 每小时巡检一次延迟清理


@contextlib.asynccontextmanager
async def lifespan(_: FastAPI):
    """启动：建库种子 + 后台照片文件清理任务。"""
    init_db()
    task = asyncio.create_task(_cleanup_loop())
    yield
    task.cancel()


async def _cleanup_loop() -> None:
    """定时清理已删除照片的落盘文件（enabled=0 超过 24h）。"""
    while True:
        await asyncio.sleep(CLEANUP_INTERVAL_SECONDS)
        with contextlib.suppress(Exception):
            await asyncio.to_thread(service.cleanup_deleted_photos)


app = FastAPI(title="亲情视频电话服务端", lifespan=lifespan)


@app.exception_handler(AppException)
async def app_exception_handler(_: Request, exc: AppException):
    """业务异常 → 统一响应壳。"""
    return JSONResponse(status_code=exc.code, content=error(exc.code, exc.message))


@app.exception_handler(RequestValidationError)
async def validation_exception_handler(_: Request, exc: RequestValidationError):
    """参数校验失败 → 400 响应壳。"""
    return JSONResponse(status_code=400, content=error(400, "参数错误"))


@app.get("/")
def root():
    """根路径跳转管理页。"""
    from fastapi.responses import RedirectResponse

    return RedirectResponse(url="/admin/")


# 管理页静态托管（原生 HTML/JS，无构建链）；目录尚无页面时先建目录避免启动报错
(BACKEND_DIR / "static" / "admin").mkdir(parents=True, exist_ok=True)
app.mount("/admin", StaticFiles(directory=BACKEND_DIR / "static" / "admin", html=True), name="admin")
app.include_router(router)
