---
name: "database-design"
description: "通用数据库设计 Skill。用于设计或变更表结构，产出或同步 doc/sql/<module>.sql 与数据库迁移。"
---

# Database Design Skill

## 触发

- 用户说"建表 / 改表结构 / 加字段 / 写 DDL / 设计 ER 模型"。
- 后端开发前发现需要新增表或调整字段。
- 详细设计已确认，需要落地数据库设计。

## 权威依据（按需读取，不要复述）

通用依据（AGENTS.md、技术架构设计.md、领域术语.md）详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §1。本 Skill 追加：

- 数据库规范细则：[rule/db_rule.md](../../../rule/db_rule.md)
- 现有数据库设计：`doc/sql/<module>.sql`（模块由架构设计阶段划分）
- 迁移目录：后端工程中的迁移版本目录

## 执行流程

1. **确认模块**：若模块尚未划分，先与用户确认模块名称、边界和文档路径。
2. **盘点数据对象**：识别新增表、变更表、字段、索引、约束和关系。
3. **更新 DDL 文档**：更新或创建 `doc/sql/<module>.sql`，维护表清单、字段说明、索引和约束。
4. **同步 ORM 模型**：确保后端模型与 DDL 一一对应。
5. **生成迁移脚本**：按项目使用的迁移工具生成、审查并验证升级/回滚。
6. **三向校验**：DDL ⇄ ORM ⇄ 迁移保持一致。

## 默认策略

通用策略详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §2。本 Skill 专项策略：

- 数据库类型和兼容策略以 `doc/技术架构设计.md` 与 `rule/db_rule.md` 为准。
- MySQL 为默认规范参考；SQLite 按兼容规则降级处理。

## DoD

通用检查项详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §3。本 Skill 专项检查：

- [ ] `doc/sql/<module>.sql` 已更新。
- [ ] ORM 模型与 DDL 一致。
- [ ] 迁移脚本可升级且可回滚。
- [ ] 主键、索引、唯一约束和审计字段符合项目规范。

## 后续衔接

表结构确认后进入 `api-design` 设计接口契约，或 `backend-feature` 实现后端模型和迁移。
