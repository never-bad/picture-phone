"""自定义业务异常：由 main.py 的异常处理器统一转成响应壳。"""


class AppException(Exception):
    """业务异常，code 同时作为 HTTP 状态码与响应壳 code。"""

    def __init__(self, message: str, code: int = 400):
        self.message = message
        self.code = code
        super().__init__(self.message)
