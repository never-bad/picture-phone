---
name: "test-design"
description: "测试设计与维护 Skill。用于在 PRD 确认后把用户可感知的验收事实转化为测试目标与用例目录（catalog），按层级/范围/优先级分类并挂接 PRD 锚点；PRD 变更时做影响分析并标记需复核用例；迭代结束时把有效的需求专项用例冻结并升格为回归/功能用例，同时登记 P0 测试缺口。只设计资产，不写业务代码。当用户说'设计测试用例/测试资产/补测试/测试计划/PRD 改了同步用例'时调用。"
---

# Test Design Skill（测试设计与维护）

职责边界：**设计并维护测试资产**（catalog、用例定义、数据需求、缺口登记），不写业务代码、不执行测试。执行分别交给 `test-runner`（单测/接口/批次）、`page-acceptance-test`（页面验收）、`e2e-test`（链路）。

## 触发

- PRD 确认后，需要生成测试目标与用例目录（`plan-runner` 任务 1.3）。
- PRD 功能块变更（顶部有 `test-sync` 标记），需要同步受影响用例。
- 迭代结束，需要冻结需求专项用例并把值得回归的升格。
- 用户说"设计测试用例 / 测试资产 / 补测试 / 测试计划 / 用例目录"。
- 存量项目接入后需要登记测试缺口。

## 权威依据（按需读取，不要复述）

通用依据（AGENTS.md、技术架构设计.md、领域术语.md）详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §1。本 Skill 追加：

- **测试资产规范（唯一正文）**：[rule/test_rule.md](../../../rule/test_rule.md)
- catalog 字段与示例：[reference/catalog-schema.md](./reference/catalog-schema.md)
- PRD 规范：[rule/prd_rule.md](../../../rule/prd_rule.md)
- 页面验收：[page-acceptance-test/SKILL.md](../page-acceptance-test/SKILL.md)
- 执行与报告：[test-runner/SKILL.md](../test-runner/SKILL.md)
- 现有资产：`test/catalog/`、`test/fixtures/`、`doc/prd/`、`doc/详细设计文档/`、`doc/apiDoc/`、`doc/sql/`

## 执行流程

### Step 1：读取输入，提取可测事实

读 PRD（含 `data-req` 功能块）、详细设计、API/DB 文档。只提取**可观察、可判定**的事实：

| 可测 | 不可测（转实现或跳过） |
|---|---|
| 用户点了什么、看到什么、数据变成什么 | 接口内部调用链、日志级别 |
| 规则："如果…就…" | "优化体验"、"提升性能" |
| 状态流转、权限边界、异常提示 | 类名、表名、缓存实现 |

### Step 2：生成验收目标与用例

1. 每条 P0 功能块至少一个 `AG-*` 验收目标（什么算完成）。
2. 每个 `AG-*` 拆成 1–N 条 `TC-*`，一条用例只测一个判定。
3. 选 layer / scope / priority：

| 场景 | layer | scope |
|---|---|---|
| 主流程，坏了不能发版 | UI / API / E2E | SMOKE |
| 核心能力，值得经常回归 | API / UI | REG |
| 某功能的边界与异常 | API / UI | FEAT |
| 本次需求验收 | UI / API | REQ |

4. `mode` 默认 `ai`（由 AI 按 `asserts` 执行）；稳定后再沉淀为 `script`；确需人工的标 `manual`。

### Step 3：补齐追溯与准备品

- 每条用例填 `prd_ref`（PRD 锚点）、`data`（夹具 ID）、`roles`、`asserts`。
- 新夹具在 `test/fixtures/manifest.yaml` 登记：作用域、setup/teardown、`id_prefix`、允许环境。
- 需要令牌时只登记环境变量名（`support/env.example`），不写明文。

### Step 4：落 catalog 并过门禁

- 活用例写 `catalog/smoke.yaml` / `regression.yaml` / `feature/<能力>.yaml`。
- 需求专项写 `catalog/requirement/<需求短名>.yaml`（索引），页面验收清单 HTML 由 `page-acceptance-test` 维护。
- 更新 `catalog/_index.yaml`：数量、P0 覆盖率、未覆盖项。
- **P0 门禁**：P0 功能块无用例 → 建用例，或在 `catalog/_waivers.yaml` 登记原因/负责人/到期日。两者都没有，不得进入开发。

### Step 5：PRD 变更同步

1. 读 PRD 顶部 `<!-- test-sync: REQ-... | 日期 -->`。
2. 找出 `prd_ref` 命中的用例，标 `needs-review`，输出受影响清单（用例 ID / 变化点 / 建议动作）。
3. 逐条处置：改 `asserts` / 新增 / 标 `deprecated`。
4. **改判定标准或降 P0 必须用户确认**；只改表述、选择器、数据可自行处理并留痕。
5. 清空 `test-sync` 标记，更新 `_index.yaml`。

### Step 6：迭代结束：冻结与升格

1. 把本次 `catalog/requirement/<需求短名>.yaml` 标 `frozen`，验收清单归档。
2. 逐条判断仍有效的 REQ 用例：
   - 值得经常回归 → 移入 `regression.yaml`；
   - 属于某功能 → 移入 `feature/<能力>.yaml`；
   - 一次性 → 保持 `frozen`。
3. **保留原 ID**，加 `origin: requirement/<需求短名>`；不复制脚本。
4. 更新 `_index.yaml` 的 `requirement` 与 `regression` 数量。

### Step 7：存量缺口（按需）

`legacy-onboarding` 转入时，读其盘点结果，把 P0 功能块的缺口写入 `test/legacy/gaps.yaml`：缺什么、影响、负责人、计划动作。**不补写老测试**。

## 默认策略

通用策略详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §2。本 Skill 专项：

- **只设计不执行、不写业务代码**；发现实现缺陷转 `bug-fix`。
- **先目标后用例**：每个 P0 功能块先有 `AG-*`，再拆 `TC-*`。
- **一条用例一个判定**，预期必须肉眼可判，禁止"验证功能正常"。
- **活用例原地更新，快照用例不回改**；废弃只标 `deprecated`，不删。
- **不产双份**：catalog 是索引，页面验收清单 HTML 是人审载体，两者以 ID 对应。
- **不强行引入框架**：`mode: ai` 先跑通闭环，稳定后再沉淀脚本。
- **P0 缺口不隐藏**：要么用例，要么豁免，要么进 gaps，不接受"暂时没测"。

## DoD

通用检查项详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §3。本 Skill 专项：

- [ ] 每条 P0 功能块至少一条 `AG-*` 与 `TC-*`，或有效豁免。
- [ ] 用例 ID 唯一，格式 `TC-<LAYER>-<SCOPE>-<NNN>`；分类三维齐全。
- [ ] 每条用例有 `prd_ref`、`asserts`、`data`、`roles`、`mode`。
- [ ] `catalog/_index.yaml` 已更新数量、P0 覆盖率、未覆盖项。
- [ ] 新夹具已在 `fixtures/manifest.yaml` 登记；无明文凭据。
- [ ] PRD 变更已处理并清空 `test-sync` 标记（如适用）。
- [ ] 迭代结束：REQ 已冻结，值得回归的已升格且保留原 ID（如适用）。
- [ ] 未编写或修改业务代码。

## 后续衔接

- 用例就绪 → `page-acceptance-test`（模式 A 清单）/ `test-runner`（T0/T1）/ `e2e-test`。
- 测试失败 → `bug-fix` 或对应开发 Skill；判定标准要改 → 回本 Skill 并请用户确认。
- 文档同步 → `docs-sync`；迭代收尾 → `change-sync`。