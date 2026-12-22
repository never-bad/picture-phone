---
name: "architecture-design"
description: "架构设计 Skill。用于从 PRD/需求进入技术架构设计，划分模块、技术栈、系统边界和后续开发路径。"
---

# Architecture Design Skill

## 触发

- 用户说“架构设计 / 技术架构 / 模块划分 / 技术选型 / 系统设计”。
- 新项目、重大版本或跨模块变化已有 Brainstorm / PRD，需要进入技术方案设计。
- 后续要开展 API、数据库、前端或后端开发，但模块边界和技术栈尚未明确。
- 普通增量需求若不改变架构、模块边界或技术栈，可跳过本 Skill，直接进入 `requirement-analysis`。

## 权威依据（按需读取，不要复述）

通用依据（AGENTS.md、技术架构设计.md、领域术语.md）详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §1。本 Skill 追加：

- 架构设计规则：[rule/architecture_design_rule.md](../../../rule/architecture_design_rule.md)
- 微服务规则：[rule/microservice_rule.md](../../../rule/microservice_rule.md)
- 产品设计规则：[rule/product_design_rule.md](../../../rule/product_design_rule.md)
- API 规则：[rule/api_rule.md](../../../rule/api_rule.md)
- 数据库规则：[rule/db_rule.md](../../../rule/db_rule.md)
- 前端规则：[rule/vue_rule.md](../../../rule/vue_rule.md)、[rule/react_rule.md](../../../rule/react_rule.md)
- 后端规则：[rule/python_rule.md](../../../rule/python_rule.md)、[rule/java-service-rule.md](../../../rule/java-service-rule.md)
- 网关规则：[rule/java-gateway-rule.md](../../../rule/java-gateway-rule.md)

## 执行流程

### Step 1：读取输入

优先读取 `doc/prd/` 下的 PRD、`doc/脑洞风暴文档/` 下的 Brainstorm，以及已有业务方案卡、详细设计和领域术语。

### Step 2：架构澄清

按架构设计规则确认：

- 项目类型：后台管理、门户、移动端、数据平台、工具系统、SaaS、多端应用等。
- 用户规模和访问方式：单机、内网、互联网、多租户、私有化部署等。
- 项目规模：中型项目（单前后端）或大型项目（多微服务）。
- 前端技术栈：Vue、React 或其他；未指定时可按项目默认规则处理。
- 后端技术栈：Python、Java、Node.js、Go 或其他。
- 数据库：MySQL、SQLite、PostgreSQL 或其他。
- 认证与权限：是否需要登录、RBAC、数据权限、多租户。
- 国际化：是否启用前端/后端 i18n。
- 主题系统：是否启用皮肤、暗黑模式、行业风格。
- 外部依赖：第三方系统、文件存储、消息队列、定时任务、AI 服务等。
- 部署形态：本地、容器、云服务、私有化、离线环境。

### Step 3：模块划分

#### 3.1 中型项目

输出模块清单、模块编码、职责范围、核心实体、主要页面和依赖关系。

模块清单建议格式：

| 模块名称 | 模块编码 | 职责范围 | 核心实体 | 主要页面 | 依赖模块 |
| :--- | :--- | :--- | :--- | :--- | :--- |
| 示例模块 | demo | 示例能力管理 | 示例实体 | 示例列表、示例详情 | - |

#### 3.2 大型项目（微服务分层设计）

微服务分层、命名、端口、目录等规范详见 [rule/microservice_rule.md](../../../rule/microservice_rule.md)，本流程不重复。

使用 AskUserQuestion 收集微服务信息：

| 服务名称 | 层级 (gate/biz/mid/base) | 短码 | 数据库名 | 端口 | 目录路径 | 功能概述 |
|----------|--------------------------|------|----------|------|----------|----------|
| mid-device | mid | dev | mid_device | 8181 | domains/mid-device/ | 设备注册、监控、告警 |

### Step 4：边界设计

明确前端、后端、数据库、API、外部系统和文档边界。

接口路由规范详见 [rule/microservice_rule.md](../../../rule/microservice_rule.md) 第 4、5 节。

### Step 5：技术栈声明

在 `doc/技术架构设计.md` 的"技术选型"章节中明确声明技术栈。技术栈与 Rule 文档的对应关系详见 [rule/microservice_rule.md](../../../rule/microservice_rule.md) 第 10 节。数据库选型由用户明确，不与项目规模绑定。

### Step 6：目录结构生成

中型项目目录结构详见 [guide.md](../../../guide.md) 第 5 节；大型项目目录结构详见 [rule/microservice_rule.md](../../../rule/microservice_rule.md) 第 8 节。

### Step 7：输出文档

生成或更新 `doc/技术架构设计.md`，项目通常只维护这一份技术架构设计文档。

大型项目必须包含服务清单，格式详见 [rule/microservice_rule.md](../../../rule/microservice_rule.md) 第 9 节。

**同步更新领域术语**：按 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §6 同步 `doc/领域术语.md`。

## 默认策略

通用策略详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §2。本 Skill 专项策略：

- 不直接生成完整 API、DDL 或页面实现。
- 模块编码由架构设计阶段统一确认。
- 架构确认后，建议同步或生成项目级 `AGENTS.md`。

## DoD

通用检查项详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §3。本 Skill 专项检查：

- [ ] 已读取并遵循 `rule/architecture_design_rule.md`。
- [ ] 已确认技术栈、数据库、认证、国际化、主题和部署形态。
- [ ] 已完成模块划分和模块编码。
- [ ] 大型项目已完成微服务分层设计（层级、命名、端口、数据库）。
- [ ] 大型项目已生成服务清单到 `doc/技术架构设计.md`。
- [ ] 已明确前端、后端、数据库和 API 边界。
- [ ] 已输出架构设计文档到 `doc/技术架构设计.md`。
- [ ] 已在技术架构设计文档中声明技术栈。
- [ ] 已提示是否需要同步 `AGENTS.md`。
- [ ] 已给出后续开发 Skill 衔接建议。

## 后续衔接

建议进入：

- `database-design`：设计表结构和迁移。
- `api-design`：设计接口契约。
- `frontend-feature`：实现前端页面和交互。
- `backend-feature`：实现后端模块和接口。
- `e2e-test`：进行端到端联调验证。
