# 亲情视频电话

给老年人用的一键视频电话：平板放在老家，全屏显示家人照片，爷爷奶奶**点一张照片就打微信视频**，来电**自动接听**——全程零文字、几乎零操作；子女在外地用手机浏览器就能远程更新照片和联系人。

## 项目概况

- **给谁的**：老家长辈（不识字、不会用智能手机）+ 外地子女
- **平板端**（小米平板，Kotlin 原生 App）：照片墙常亮展示，点照片自动跳微信并拨视频，来电自动接听
- **管理端**（手机浏览器网页）：上传照片、管理联系人、远程下发配置
- **服务端**（Python FastAPI + SQLite）：先在本地电脑调试，后续上云支持远程管理

## 如何启动

服务端已可用，平板 App 尚未开发：

```bash
cd backend
pip install -r requirements.txt
python -m uvicorn src.main:app --host 0.0.0.0 --port 8000
```

浏览器打开 <http://localhost:8000/admin/> 即是子女管理页（默认口令 123456，可在设置页用隐藏模块修改）。平板端配置 API 见 [doc/apiDoc/vtel-api.md](./doc/apiDoc/vtel-api.md)。项目推进方式见 [AGENTS.md](./AGENTS.md)。

## 如何访问

- [guide.md](./guide.md) — 使用方式与引导流程（用户/开发人员）
- [AGENTS.md](./AGENTS.md) — AI 代理工作入口（项目宪法）
- [doc/技术架构设计.md](./doc/技术架构设计.md) — 技术选型与模块划分
- [doc/领域术语.md](./doc/领域术语.md) — 核心术语
- [rule/](./rule/) — 开发规范

## 目录说明

```text
project/
├── tablet-app/       # Android 平板 App（Kotlin，照片墙/一键拨打/自动接听）
├── backend/          # FastAPI 服务端（配置 API、图片存储、static/ 管理页）
├── doc/              # 项目文档（架构、术语、API、SQL、PRD、wiki、测试报告等）
├── test/             # 测试资产（catalog、fixtures）
├── rule/             # 开发规范
├── AGENTS.md         # AI 工作入口
├── guide.md          # 项目引导指南
└── README.md         # 项目概况（本文件）
```

## 关键技术事实

- 微信没有「直接拨给某联系人视频」的公开 API，拨打靠「跳转聊天页 + 无障碍服务自动点击」，需拿到联系人 wxid
- 自动接听依赖 Android 无障碍服务（AccessibilityService），微信升级可能导致失效，需降级方案
- 平板与本地电脑需同局域网才能调试；「外地远程改配置」需云服务器或内网穿透（架构已预留）
