# backend · 服务端

Python FastAPI + SQLite 轻量管理服务，先在本地电脑调试，后续可部署到云服务器。

## 职责

- **配置 API**：联系人、照片、设备注册与配置版本下发（契约见 `../doc/apiDoc/vtel-api.md`）
- **图片存储**：管理端上传的照片落盘 `data/media/` + SQLite 元数据（`data/vtel.db`）
- **管理页托管**：`static/admin/` 下的子女管理网页（原生 HTML/JS，无构建链），入口 `/admin/`

## 运行

```bash
cd backend
pip install -r requirements.txt
# 可选：首次建库的初始口令，见 .env.example（默认 123456）
D:\path\to\python -m uvicorn src.main:app --host 0.0.0.0 --port 8000
```

- 管理页：<http://localhost:8000/admin/>（口令登录）
- 首次启动自动建库（`data/vtel.db`）与媒体目录；照片/联系人等配置从空库开始
- 测试：`python -m pytest tests -q`

## 开发前必读

- [../AGENTS.md](../AGENTS.md)
- [../doc/技术架构设计.md](../doc/技术架构设计.md)
- [../rule/python_rule.md](../rule/python_rule.md)
- [../rule/api_rule.md](../rule/api_rule.md)、[../rule/db_rule.md](../rule/db_rule.md)
- 模块结构与例外：[src/api/vtel/RULES.md](src/api/vtel/RULES.md)
