# Python后端代码规范

## 1. 技术栈
- Python 3.10+
- FastAPI 0.100+
- SQLAlchemy 2.0+
- MySQL 8.0+
- JWT (JSON Web Token)
- Poetry

## 2. 项目结构
```
backend/
├── src/                      # 源代码
│   ├── main.py               # 应用入口
│   ├── api/                  # API路由模块
│   ├── modules/              # 业务模块
│   │   ├── core/             # 示例业务模块
│   │   ├── system/           # 示例系统模块
│   │   └── ...               # 其他模块
│   ├── core/                 # 核心配置
│   │   ├── config.py         # 配置管理
│   │   ├── security.py       # 安全认证
│   │   └── database.py       # 数据库连接
│   ├── utils/                # 工具函数
│   │   ├── exceptions.py     # 自定义异常
│   │   ├── response.py       # 统一响应格式
│   │   └── logger.py         # 日志工具
│   └── middleware/           # 中间件
│       ├── auth.py           # 认证中间件
│       └── exception_handler.py  # 异常处理中间件
├── tests/                    # 测试代码
├── alembic/                  # 数据库迁移
├── pyproject.toml            # Poetry配置
└── .env                      # 环境变量
```

## 3. 代码风格
- **命名规范**：
  - 变量名：小写字母和下划线，如 `user_id`
  - 函数名：小写字母和下划线，如 `get_user_info()`
  - 类名：驼峰命名法，如 `UserService`
  - 常量名：大写字母和下划线，如 `MAX_PAGE_SIZE`
  - 模块名：小写字母和下划线，如 `user_service.py`
  - 数据库表名：小写字母、下划线和模块前缀，如 `t_mod_entity`
  - 数据库字段名：小写字母和下划线，如 `user_name`

- **代码格式**：
  - 使用4个空格缩进
  - 每行不超过100个字符
  - 函数和类之间空2行
  - 函数内部逻辑块之间空1行
  - 导入语句分组：标准库、第三方库、本地模块

- **注释**：
  - 使用中文注释
  - 类、函数必须有文档字符串，使用Google风格
  - 复杂逻辑添加行注释

## 4. FastAPI路由设计
- 使用模块化路由，每个业务模块独立管理
- 路由路径使用小写字母和下划线
- 统一使用POST方法
- 认证信息通过header中的token字段传递

## 5. SQLAlchemy模型设计
- 使用SQLAlchemy 2.0+的声明式模型
- 表名使用"t_模块简称_"前缀
- 字段命名使用小写字母和下划线
- 主键使用自增整数
- 合理设置索引

## 6. 认证与授权
- 使用FastAPI的依赖注入实现认证
- token通过header中的token字段传递
- 实现token刷新机制
- 基于RBAC模型实现权限验证

## 7. 错误处理
- 使用自定义异常
- 统一异常处理中间件
- 错误响应格式统一

**示例**：
```python
# src/utils/exceptions.py - 自定义异常
class AppException(Exception):
    def __init__(self, message: str, code: int = 400):
        self.message = message
        self.code = code
        super().__init__(self.message)

class ResourceNotFoundException(AppException):
    def __init__(self, message: str = "资源不存在"):
        super().__init__(message, code=404)

class UnauthorizedException(AppException):
    def __init__(self, message: str = "未授权"):
        super().__init__(message, code=401)

# src/utils/response.py - 统一响应格式
def success_response(data=None, message: str = "Success") -> dict:
    return {"code": 200, "message": message, "data": data}

def error_response(code: int, message: str, data=None) -> dict:
    return {"code": code, "message": message, "data": data}

# src/middleware/exception_handler.py - 异常处理中间件
@router.exception_handler(AppException)
async def app_exception_handler(request, exc):
    return JSONResponse(status_code=exc.code, content=error_response(exc.code, exc.message))
```

## 8. 日志记录
- 使用Python标准库logging
- 配置日志级别和格式
- 区分开发和生产环境

## 9. 配置管理
- 使用pydantic-settings管理配置
- 环境变量优先
- 区分开发、测试、生产环境

## 10. 依赖管理
- 使用Poetry管理依赖
- 固定依赖版本
- 区分开发依赖和生产依赖

## 11. 国际化（i18n，可选）

是否启用后端国际化由项目根目录 `AGENTS.md` 声明；未声明启用时，本节仅作为推荐规范参考，而不实现。

### 11.1 概述

根据请求头 `Accept-Language` 返回多语言消息。

### 11.2 目录结构

```
src/core/i18n/
├── __init__.py
├── i18n.py
└── messages/
    ├── zh_CN.json
    └── en-US.json
```

### 11.3 消息文件规范

- 格式：JSON，按语言分文件
- 消息码：`{模块}.{类型}.{具体错误}`，支持 `{param}` 参数注入

### 11.4 使用方式

```python
from src.core.i18n import t

# 基础使用
message = t("error.not_found")

# 带参数
message = t("validation.required", field="用户名")

# 异常中使用
raise AppException("user.already_exists", status_code=409, username="admin")
```

### 11.5 中间件配置

```python
from src.middleware.locale import locale_middleware

app.middleware("http")(locale_middleware)
```

### 11.6 新增语言/消息

- 新增语言：在 `messages/` 下添加对应 JSON 文件
- 新增消息：在所有语言文件中添加相同消息码和参数名

### 11.7 注意事项

- 启用 i18n 后，禁止硬编码用户可见字符串，所有用户可见消息使用 i18n
- 消息码命名应具有描述性，参数名在各语言文件中保持一致
- 避免在消息中使用 HTML 格式

## 12. 测试规范
- 使用pytest进行测试
- 单元测试覆盖率不低于80%
- 测试文件与源代码目录结构一致
- 测试数据使用测试数据库

## 13. 部署规范
- 使用Docker容器化部署
- 多环境配置分离
- 日志集中管理
- 定期备份数据

## 14. 代码审查规范
- 每次提交代码必须通过代码审查
- 代码审查重点检查：代码风格、业务逻辑、安全隐患、测试用例、注释

## 15. 性能优化
- 使用异步处理IO密集型操作
- 合理使用缓存
- 数据库查询优化
- 避免不必要的计算
- 定期进行性能测试

## 16. 安全规范
- 避免SQL注入
- 避免XSS攻击
- 密码安全存储
- 敏感数据加密传输
- 定期安全扫描