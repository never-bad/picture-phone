---
name: "change-sync"
description: "变更同步 Skill。用于开发完成后自动回写业务方案卡与模块方案目录，标记功能实现状态，确保活文档反映代码真实状态。"
---

# Change Sync Skill

## 触发

- 用户说"同步文档 / 回写文档 / 标记实现状态 / 更新业务方案"。
- 功能开发完成（frontend-feature / backend-feature）后，需要同步更新业务方案卡。
- 代码审查（code-review）通过后，需要将审查结果同步到文档。

## 权威依据（按需读取，不要复述）

通用依据（AGENTS.md、技术架构设计.md、领域术语.md）详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §1。本 Skill 追加：

- 业务方案规范：[rule/business_wiki_rule.md](../../../rule/business_wiki_rule.md)
- 业务方案卡与模块方案目录：`doc/wiki/<域>/_index.md` + `doc/wiki/<域>/<能力名>.md`
- API 文档：`doc/apiDoc/` 或 `domains/<domain>/doc/apiDoc/`
- 数据库文档：`doc/sql/` 或 `domains/<domain>/doc/sql/`

## 执行流程

### Step 1：读取开发变更记录

分析本次开发的变更内容：新增/修改的功能点、API 接口、数据库表，以及涉及的业务域。

### Step 2：定位对应业务方案卡

- 读 `doc/wiki/<域>/_index.md` 找到对应能力卡；**无卡则转 `business-wiki` 建卡**。
- PRD（`doc/prd/`）属**用户侧活文档**，本 Skill **不回写**：实现状态、接口、测试数据一律不写入 PRD；仅当**用户可见行为**变化时提示转 `prd-writer` 更新。
- 存量 `doc/wiki/*-prd.md` 为冻结的历史快照，不回写。

### Step 3：逐节映射回写卡（只动受影响节）

按 [rule/business_wiki_rule.md](../../../rule/business_wiki_rule.md) §3 的 9 节映射回写：

| 节 | 何时更新 |
|----|----------|
| §2 主流程 / §3 技术方案 / §4 状态机 | 设计或流转变化 |
| §5 边界与否决 / §6 降级与失败面 | 边界或失败策略变化 |
| §7 现状与欠账 | 实现进度、欠账变化 |
| §8 术语 | 术语新增/澄清 |
| §9 深入 | 新增/更新 L2 文档 |

同步更新卡头 `状态` 与 `_index.md` 登记，**保持主体 ≤90 行、无禁写项**。

### Step 4：更新 API 文档

若涉及 API 变更，同步更新对应 API 文档：添加/修改接口描述、更新接口状态、补充实际响应示例。

### Step 5：更新数据库文档

若涉及数据库变更，同步更新对应数据库文档：添加/修改表结构、更新字段说明；落库枚举取值集中到各域 `sql/index.md`「字段字典」。

### Step 6：同步领域术语

若发现新术语或术语变化，按 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §6 同步 `doc/领域术语.md`（新造术语必须回流公共表）。

### Step 7：测试与验收数据落过程文档（禁止写入卡）

- 测试结果回写 `test/catalog` 的 `last_run`/`status` 与 `test/catalog/_index.yaml`。
- 完整报告、通过数、缺陷轮次、验收日期落 `doc/测试报告/`、`doc/更新履历/`；**禁止写入业务方案卡与 PRD**。
- 若本次变更改了判定标准或删/降用例，转 `test-design` 并留痕。

### Step 8：输出变更报告

生成变更摘要：变更类型（功能/API/数据库/术语）、变更范围、更新的文档列表、后续建议。

## 默认策略

- **业务方案卡是活文档，必须随代码实现自动更新**；详设按迭代归档（本迭代活跃、迭代结束冻结），不作为回写目标。PRD 属用户侧活文档，只在用户可见行为变化时由 `prd-writer` 回写。
- 卡只引用不重复：需求背景引用 PRD（`doc/prd/`）、字段明细引用 apiDoc/sql。
- 逐节映射回写，只动受影响节；保持卡简洁（主体 ≤90 行、术语 ≤20 条）。
- 只更新相关文档，不修改未涉及的内容。

## DoD

通用检查项详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §3。本 Skill 专项检查：

- [ ] 已分析本次开发的变更内容。
- [ ] 已定位业务方案卡并逐节回写（无卡时已转 `business-wiki` 建卡）。
- [ ] 卡主体 ≤90 行、术语 ≤20 条且每条 ≤30 字、**无禁写项**。
- [ ] `_index.md` 状态与卡片已同步，链接无断链。
- [ ] 已同步更新 API 文档（如涉及）。
- [ ] 已同步更新数据库文档（如涉及）。
- [ ] 新造术语已回流 `doc/领域术语.md`（如涉及）。
- [ ] 验收数据已落 `doc/更新履历/`/`doc/测试报告/`，未写入卡。
- [ ] 测试结果已回写 `test/catalog` 的 `last_run`/`status` 与 `_index.yaml`（如涉及）。
- [ ] 未向 PRD 写入实现状态或技术细节；用户可见行为变化已提示转 `prd-writer`。
- [ ] 已输出变更报告。

## 后续衔接

变更同步完成后进入 `docs-sync` → `deploy`。