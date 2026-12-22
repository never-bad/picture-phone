---
name: "api-design"
description: "通用接口契约设计 Skill。用于设计或变更 API，产出或同步 doc/apiDoc/<module>-api.md。"
---

# API Design Skill

## 触发

- 用户说"设计接口 / 改接口 / 补 API 文档"。
- 后端开发前发现 API 文档缺失或过时。
- 详细设计已确认，需要落地接口契约。

## 权威依据（按需读取，不要复述）

通用依据（AGENTS.md、技术架构设计.md、领域术语.md）详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §1。本 Skill 追加：

- 接口规范细则：[rule/api_rule.md](../../../rule/api_rule.md)
- 数据库设计：`doc/sql/<module>.sql`（接口字段需与表结构对齐）
- 现有 API 文档：`doc/apiDoc/<module>-api.md`（模块由架构设计阶段划分）

## 执行流程

1. **确认模块**：若模块尚未划分，先与用户确认模块名称、边界和文档路径。
2. **盘点接口**：列出新增/变更接口清单，包含接口 ID、URL、鉴权和一句话用途。
3. **逐接口四件套**：URL / 鉴权 / 请求体（JSON 示例 + 字段表） / 响应（JSON 示例 + 字段表）。
4. **字段表格式**：`参数名 | 类型 | 必填 | 说明`，嵌套对象或数组单列子表。
5. **落地文档**：更新或创建 `doc/apiDoc/<module>-api.md`，包含模块概述、通用说明、接口详情和错误说明。
6. **与实现校验**：已实现的对齐，未实现的在末尾加 `## TODO: 待实现接口`。

## 默认策略

通用策略详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §2。本 Skill 专项策略：

- 接口 ID 遵循 `rule/api_rule.md`，通常为 `<module>_0001` 后续递增。

## DoD

通用检查项详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §3。本 Skill 专项检查：

- [ ] `doc/apiDoc/<module>-api.md` 已落地或更新。
- [ ] 每个接口四件套齐全。
- [ ] 接口 ID 符合规则且不复用。
- [ ] 与后端实现一致或 TODO 已标注。

## 后续衔接

接口契约确认后进入 `backend-feature` 实现后端接口，或 `frontend-feature` 实现前端调用。涉及表结构变更时先进入 `database-design`。
