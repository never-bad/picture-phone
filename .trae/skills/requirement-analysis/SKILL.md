---
name: "requirement-analysis"
description: "通用需求分析与详细设计 Skill。用于需求澄清、业务价值确认、影响分析和详细设计文档产出。"
---

# Requirement Analysis Skill

## 触发

- 用户说"分析需求 / 写详细设计 / 按 PRD 出详设 / 梳理产品设计"。
- 已有 `product-design` 输出的 Brainstorm 或 `prd-writer` 产出的 PRD，需要按模块或功能拆成详细设计。
- 增量需求不改变架构、模块边界或技术栈时，可跳过 `architecture-design` 直接进入本 Skill。
- 启动后端、前端、API 或数据库设计前发现缺少设计文档。

## 权威依据（按需读取，不要复述）

通用依据（AGENTS.md、技术架构设计.md、领域术语.md）详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §1。本 Skill 追加：

- 详细设计目录：`doc/详细设计文档/`
- 产品与 Brainstorm：`doc/脑洞风暴文档/`
- PRD（用户侧需求来源，只引用不改写）：`doc/prd/<能力名>/`；规范见 [rule/prd_rule.md](../../../rule/prd_rule.md)
- 业务方案规范：[rule/business_wiki_rule.md](../../../rule/business_wiki_rule.md)（术语就近冗余、卡与详设边界）
- 业务方案卡：`doc/wiki/<域>/<能力名>.md`（由 `business-wiki` 按需建立/维护）

## 执行流程

### Step 1：读取领域术语与架构设计

自动读取 `doc/领域术语.md` 和 `doc/技术架构设计.md`：
- 建立术语上下文，减少澄清的重复性问答
- 确认项目规模（中型/大型）和模块边界

### Step 2：歧义消除

扫描需求中每个名词、动词、状态词，对照领域术语表；未登记或模糊的术语用 AskUserQuestion 询问，禁止猜测。

### Step 3：业务价值确认

用 AskUserQuestion 确认 WHO / WHAT / WHY / WHEN / MEASURE。

### Step 4：模块影响分析

如果架构设计尚未划分模块，先提示需要确认模块边界；若已划分，表格列出：现有模块 / 表 / API / 页面 / 外部服务 / 数据迁移 / 权限 / 国际化 / 性能 / 安全 / 回滚。

### Step 5：同步领域术语表（分层三处）

按 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §6 的**分层三处 + 命名同源**约定同步：

- **权威口径**：`doc/领域术语.md`（新造术语必须回流此处）；
- **详设第 3 章**：本次需求用到的子集，做**就近冗余**（中英对照、英文原名必填）；
- **方案卡 §8**：由 `business-wiki` 维护，本步骤不重复列举。

### Step 6：输出详细设计

写入 `doc/详细设计文档/<YYYYMMDDHHmmss>-<MODULE>-<功能名>.md`。

章节顺序：
1. 概述（目标 + 业务价值 + 约束）
2. 影响分析
3. 领域术语（就近冗余：中英对照，英文原名必填，新造术语回流 `doc/领域术语.md`）
4. 系统架构或模块关系（使用 Mermaid 绘图）
5. 数据库概要（涉及/新增表、字段概要、关键约束；不写完整 DDL）
6. API 概要（涉及/新增接口、用途、关键入参出参、注意点；不写完整接口文档）
7. 业务规则与异常路径
8. 国际化清单
9. 测试策略
10. 风险与未决问题

### Step 7：同步项目文档

若需求改变模块当前能力、业务规则、状态流转或跨模块流程，更新 `doc/` 下对应模块文档或流程文档。

## DoD

通用检查项详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §3。本 Skill 专项检查：

- [ ] 已读取 `doc/领域术语.md` 和 `doc/技术架构设计.md` 建立上下文。
- [ ] 需求歧义、业务价值和影响分析已嵌入设计文档。
- [ ] 领域术语表已同步或明确待建立。
- [ ] 已引用 PRD（`doc/prd/`）作为需求来源；**未在本 Skill 内产出或改写 PRD**（PRD 归 `prd-writer`）。
- [ ] 详设第 3 章已按就近冗余格式（中英对照、英文必填）；新造术语已回流 `doc/领域术语.md`。
- [ ] 已提示 `business-wiki` 承接业务方案卡（卡为 as-built 活文档）。
- [ ] 详细设计文档已输出到 `doc/详细设计文档/`。
- [ ] 详细设计章节齐全。
- [ ] 用户已确认下一阶段 Skill。

## 后续衔接

主动询问是否进入 `database-design` / `api-design` / `backend-feature` / `frontend-feature`。
