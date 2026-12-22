"""统一响应壳：{"code": 200, "message": "Success", "data": {}}。"""


def success(data=None, message: str = "Success") -> dict:
    """成功响应。"""
    return {"code": 200, "message": message, "data": data}


def error(code: int, message: str, data=None) -> dict:
    """错误响应（一般由异常处理器调用）。"""
    return {"code": code, "message": message, "data": data}
