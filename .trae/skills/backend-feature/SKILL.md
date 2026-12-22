---
name: "backend-feature"
description: "通用后端功能开发 Skill。用于新增或修改后端模块、接口和数据模型，按项目规范同步实现、迁移、测试和文档。"
---

# Backend Feature Skill

## 触发

- 用户说"写后端接口 / 新增后端模块 / 改数据模型"。
- 已有详细设计或 API 文档，需要落地实现。
- API、数据库设计已确认，需要实现后端模块。

## 权威依据（按需读取，不要复述）

通用依据（AGENTS.md、技术架构设计.md、领域术语.md）详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §1。本 Skill 追加：

- Python 规范：[rule/python_rule.md](../../../rule/python_rule.md)
- Java 微服务规范：[rule/java-service-rule.md](../../../rule/java-service-rule.md)
- API 文档：`doc/apiDoc/<module>-api.md`
- 数据库设计：`doc/sql/<module>.sql`

## 前置检查（缺则中断）

- [ ] 已确认模块名称、模块边界和目录命名。
- [ ] `doc/详细设计文档/` 下已有对应详细设计。
- [ ] `doc/apiDoc/<module>-api.md` 已存在；否则先进入 `api-design`。
- [ ] `doc/sql/<module>.sql` 已存在；否则先进入 `database-design`。
- [ ] 若模块目录下存在 `RULES.md`，已先读取。

## 推荐结构

按技术栈区分：

- **Python 项目**：`backend/src/api/<module>/` 下含 `models.py`、`schemas.py`、`service.py`、`router.py`：

```text
backend/src/api/<module>/
├── __init__.py
├── models.py      # ORM 模型
├── schemas.py     # 请求与响应模型
├── service.py     # 业务逻辑
└── router.py      # 路由入口
```

- **Java 项目**：按 [rule/java-service-rule.md](../../../rule/java-service-rule.md) 的项目结构规范。

## 模块级地图（`backend/src/api/<module>/RULES.md`）

模块级地图记录该模块的代码结构导航和例外规则，不重复全局规范和术语表。

- **修改前**：若目标模块目录下存在 `RULES.md`，必须先读取，了解该模块的特殊约定和依赖关系后再改代码。
- **修改后**：按需核对子域、关键文件、文档入口、依赖关系和例外规则，必要时更新 `RULES.md`。
- **创建时机**：不存在但满足以下任一条件，可生成草稿供用户确认：
  - 模块包含 2 个以上子目录或子域。
  - 存在分表、动态模型、后台任务、流式接口或外部服务调用。
  - 路由不是标准单模块结构，或存在历史例外接口。
  - 依赖 2 个以上其他业务模块。

## 执行流程

1. **确认实现范围**：对齐详细设计、API 文档和数据库设计。
2. **模型实现**：ORM 模型与 `doc/sql/<module>.sql` 保持一致。
3. **迁移处理**：如涉及 DDL 变更，按 `database-design` Skill 处理。
4. **Schema 实现**：定义请求、响应和内部数据结构。
5. **业务逻辑**：实现 service，避免把复杂逻辑堆在路由层。
6. **路由实现**：按 API 文档实现路由、鉴权、入参和响应。
7. **注册路由**：在项目统一入口中注册模块路由。
8. **测试验证**：覆盖正常路径、参数错误、鉴权失败和业务异常。
9. **同步文档**：接口、数据库或业务规则变化时同步对应文档。
10. **核对模块级地图**：按上方规则更新或生成 `RULES.md`。

## DoD

通用检查项详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §3。本 Skill 专项检查：

- [ ] 后端测试通过。
- [ ] 数据库迁移可执行且可回滚。
- [ ] `doc/apiDoc/<module>-api.md` 已同步。
- [ ] 无调试残留和明显重复逻辑。

## 后续衔接

后端开发完成后进入 `code-review` → `test-runner`。涉及前端联调时配合 `frontend-feature`。
