---
name: "docs-sync"
description: "文档同步 Skill。用于开发、架构、API、DB 或页面变更后检查并同步相关文档，防止代码与文档脱节。"
---

# Docs Sync Skill

## 触发

- 用户说“检查文档同步 / 同步文档 / 文档一致性 / DoD 检查”。
- 完成功能开发、架构调整、接口变更、数据库变更、页面变更或规则变更后。
- 准备提交前，需要确认文档是否遗漏更新。
- 用户说“查漂移 / 文档和代码对不上 / 检查文档是否过期”（走下面的漂移复核模式）。

## 权威依据（按需读取，不要复述）

通用依据（AGENTS.md、技术架构设计.md、领域术语.md）详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §1。本 Skill 追加：

- 文档同步规则：[rule/docs_sync_rule.md](../../../rule/docs_sync_rule.md)
- PRD 规范：[rule/prd_rule.md](../../../rule/prd_rule.md)
- 业务方案规范：[rule/business_wiki_rule.md](../../../rule/business_wiki_rule.md)
- API 规则：[rule/api_rule.md](../../../rule/api_rule.md)
- 数据库规则：[rule/db_rule.md](../../../rule/db_rule.md)
- 产品设计规则：[rule/product_design_rule.md](../../../rule/product_design_rule.md)
- 架构设计规则：[rule/architecture_design_rule.md](../../../rule/architecture_design_rule.md)
- 模块级规则：被修改模块目录下可能存在的 `RULES.md`，若存在必须读取并检查是否需要同步

## 执行流程

1. **确认变更范围**：识别产品、架构、API、DB、前端、后端、规则或部署变化。
2. **检查模块级规则**：若变更涉及的模块目录下存在 `RULES.md`，先读取并判断模块级规则是否需要同步。
3. **匹配文档清单**：按 `rule/docs_sync_rule.md` 判断需要检查哪些文档。
4. **检查测试资产**：变更涉及 PRD 功能块、接口、页面或行为时，核对 `test/catalog/` 是否有对应 `TC-*`、是否需标 `needs_review`；PRD 有 `test-sync` 标记或 P0 块无用例时转 `test-design`。规范见 [rule/test_rule.md](../../../rule/test_rule.md)。
5. **输出同步状态**：列出 `无需更新 / 需更新 / 需创建 / 需确认 / 已更新`。
6. **执行同步**：文档不存在但应存在时，默认创建最小可用文档；仅当用户明确说"不要生成/更新文档"时跳过。用户只要求检查时，不主动大范围改文档。
7. **复查一致性**：确认代码、规则、设计和文档没有明显冲突。

## 漂移复核模式（存量项目）

当用户要求检查"文档与现有代码是否一致"时（不是本次变更引起的），走本模式，规范见 [rule/legacy_adoption_rule.md](../../../rule/legacy_adoption_rule.md) §8：

1. **列文档**：默认复核 `doc/sql/`、`doc/apiDoc/`、`doc/wiki/`、`doc/现存约定.md`；用户可指定范围。
2. **逐份定位**：读文档 → 找到它引用的代码/DDL/路由 → 读当前实现。
3. **只报偏差**：`缺失`（代码有、文档无）、`不一致`（文档与代码冲突）、`不可核对`（断言无证据）；一致的部分不描述。
4. **出报告**：`doc/存量项目/漂移报告-<YYYYMMDD>.html`（极简 HTML），每条偏差给"改文档 / 改代码"二选一建议。
5. **不擅自动代码**：改文档需用户确认；需要改代码的转 `bug-fix` 或对应开发 Skill。

> 与常规模式的区别：常规模式看"本次改了什么、要同步什么"；漂移模式看"历史文档与当前代码差在哪"。两者都不改业务代码。

## 默认策略

通用策略详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §2。本 Skill 专项策略：

- 架构设计固定同步到 `doc/技术架构设计.md`。
- API 变更同步 `doc/apiDoc/<module>-api.md`。
- DB 变更同步 `doc/sql/<module>.sql`。
- 产品 Brainstorm 归 `doc/脑洞风暴文档/`。**PRD 与 Wiki 分治**：用户可见行为变化回写 `doc/prd/`（转 `prd-writer`），实现变化同步业务方案卡 `doc/wiki/`；两者不互相回写、不重复描述同一内容。
- 详设按迭代归档：本迭代内活跃可回写，迭代结束冻结。
- 人读产物（执行计划、评审结论、验收清单/报告）按 [rule/minimal_html_rule.md](../../../rule/minimal_html_rule.md) 核对：单文件自包含、摘要卡给结论、无抽象词堆砌；规则/Wiki/详设保持 Markdown。
- 存量项目按 [rule/legacy_adoption_rule.md](../../../rule/legacy_adoption_rule.md) 处理：老代码只读，偏差登记例外；漂移复核只报偏差，不批量整改。
- 测试资产按 [rule/test_rule.md](../../../rule/test_rule.md) 核对：PRD 改动 → 用例是否 `needs_review`；P0 块是否仍有用例或有效豁免。
- 新技术引入时，建议补充 `rule/<technology>_rule.md`。

## DoD

- [ ] 已读取并遵循 `rule/docs_sync_rule.md`。
- [ ] 已列出受影响文档和同步状态。
- [ ] 已说明需要更新或无需更新的原因。
- [ ] 用户要求同步时，已更新对应文档。
- [ ] 业务方案层已核对：有卡且未滞后于代码（滞后转 `business-wiki`）。
- [ ] PRD 与 Wiki 已分治核对：PRD 未写实现细节、Wiki 未复述需求背景，无重复描述。
- [ ] 人读产物已按极简 HTML 规范落地（计划/评审/验收/测试报告），未出现 md 与 html 双份。
- [ ] 测试资产已核对：PRD 改动对应用例无遗漏，P0 块有用例或有效豁免。
- [ ] 若走漂移模式：报告只列偏差、每条给"改文档/改代码"建议，未擅自动业务代码。
- [ ] 已确认无明显文档遗漏。

## 后续衔接

文档同步完成后进入 `deploy`。如发现代码问题，回到 `backend-feature` 或 `frontend-feature` 修复。
