---
name: "test-runner"
description: "测试执行与报告 Skill。按 T0/T1/T2 从 test/catalog 选用例，执行单元、接口、页面与链路测试（页面验收转 page-acceptance-test，链路由 e2e-test 承接），聚合通过率、P0 覆盖与 flaky，输出面向人的极简 HTML 报告并回写 catalog。用于开发中边写边验、迭代回归与发布前门禁。当用户说'跑测试/T0/T1/T2/冒烟/回归/测试报告'时调用。"
---

# Test Runner Skill（测试执行与报告）

职责边界：**按 catalog 选批、执行、判读、出报告、回写状态**。用例怎么设计归 `test-design`；页面验收的执行细节归 `page-acceptance-test`；跨服务链路归 `e2e-test`。

## 触发

- 用户说"跑测试 / T0 / T1 / T2 / 跑冒烟 / 跑回归 / 出测试报告"。
- 开发完成或 `code-review` 通过后，需要验证本次改动。
- 发布前需要跑回归与链路。
- `plan-runner` 阶段三（每功能项 T0）与阶段四（T2 回归）调用。

## 权威依据（按需读取，不要复述）

通用依据（AGENTS.md、技术架构设计.md、领域术语.md）详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §1。本 Skill 追加：

- **测试资产规范（唯一正文）**：[rule/test_rule.md](../../../rule/test_rule.md)
- 用例索引：`test/catalog/_index.yaml`、`smoke.yaml`、`regression.yaml`、`feature/`、`requirement/`
- 夹具与令牌：`test/fixtures/manifest.yaml`、`test/support/env.example`
- 页面验收：[page-acceptance-test/SKILL.md](../page-acceptance-test/SKILL.md)（含假绿判据清单）
- 链路测试：[e2e-test/SKILL.md](../e2e-test/SKILL.md)
- 技术栈测试规则：`rule/python_rule.md` §12、`rule/java-service-rule.md` §10、`rule/vue_rule.md`、`rule/react_rule.md`
- 详细设计的"测试策略"章节（历史输入，与新 catalog 冲突时以 catalog 为准，并在报告注明差异）

## 执行流程

### Step 1：选批

按层选范围：

| 层 | 选用例 | 典型触发 |
|---|---|---|
| T0 | 单测 + 变更相关 API + SMOKE 子集 | 每次改动/提交前 |
| T1 | SMOKE + 变更功能的 FEAT | 迭代内 |
| T2 | SMOKE + REG + E2E + 页面验收 | 发布前 |

选批规则：

1. 先确定**本次变更范围**（用户指定功能项，或 `git diff` 涉及的文件/模块）。
2. 用例筛选：`status=active`；`layer` 与 `scope` 命中；`prd_ref`/`service`/`tags` 与变更范围相关。
3. `flaky` 与 `deprecated` 默认不进入门禁；`blocked` 单独列出，不混入失败数。
4. `mode=manual` 的用例不自动执行，列入报告"待人工"。

### Step 2：预检（缺一项就整批阻塞）

- `TEST_ENV` 已设置且不是生产环境；检测到生产直接拒绝运行。
- 测试数据库/依赖服务可用。
- 测试账号口令经环境变量注入；令牌可换取。
- 浏览器上下文干净（清 localStorage 与 UI 残留）。
- 夹具声明的 `allowed_env` 与当前环境匹配。

### Step 3：准备数据

按 `fixtures/manifest.yaml` 执行 `setup`：幂等、前缀 `T-`、只写测试库。`global` 夹具全批共用，`case` 夹具按用例准备。

### Step 4：执行

顺序：**UNIT → API → UI → E2E**。同层内按 `priority` 从 P0 到 P2；同层失败不跳过其余用例。

| mode | 怎么执行 |
|---|---|
| `script` | 运行 `script` 指定脚本 |
| `ai` | 由 AI 按 `asserts` 用浏览器/接口工具执行，逐条留证 |
| `manual` | 标记"待人工"，不自动执行 |

- UI 批次可整体转 `page-acceptance-test` 模式 B 执行，结果按 `TC-UI-*` 回填。
- E2E 批次转 `e2e-test`，按 `TC-E2E-*` 回填。
- 原始输出（JUnit XML、Playwright JSON、命令日志）写 `test/reports/<run-id>/`，不入库。

### Step 5：判读与 flaky

1. 先按 [page-acceptance-test](../page-acceptance-test/SKILL.md) 的**假绿判据清单**排除假绿，再判失败。
2. 归因：产品缺陷 / 用例判据问题 / 环境数据阻塞。
3. 非确定性失败：连续两次 → 标 `flaky`，移出门禁，登记修复任务；修复后连续两次通过才恢复 `active`。
4. **禁止**为变绿而删用例、降 P0、放宽断言；判定标准要改，交 `test-design` 并请用户确认。

### Step 6：出报告

按 [rule/minimal_html_rule.md](../../../rule/minimal_html_rule.md) 与模板 `doc/模板/测试报告模板.html` 生成：

`doc/测试报告/<YYYYMMDD>-<需求短名>/测试报告.html`，证据放同目录 `证据/`。

必含：

| 段 | 内容 |
|---|---|
| 摘要卡 | 门禁结论（可进入 / 阻断）、通过/失败/阻塞数、下一步 |
| 分维度结果 | 按 layer 与 scope 的通过率 |
| P0 覆盖 | PRD P0 功能块 → 用例 → 结果；未覆盖项单列 |
| 失败明细 | `TC-*`、一句话现象、证据链接、归因 |
| flaky / 待人工 / 阻塞 | 单独列表，不计入通过率 |
| 执行信息 | 环境、批次、命令、耗时、原始输出路径 |

### Step 7：回写

- 更新 catalog 条目：`last_run`、`status`（flaky/blocked）。
- 更新 `test/catalog/_index.yaml`：数量、覆盖率、健康度、最近报告。
- 新增缺口写入 `test/legacy/gaps.yaml` 或 `_waivers.yaml`。
- 清理临时数据与环境；报告与证据保留。

## 默认策略

通用策略详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §2。本 Skill 专项：

- **门禁优先**：T0/T1/T2 任一 P0/P1 失败即阻断；P2 只记录。
- **证据优先**：没有 `TC-*` + 证据的"通过"不算通过。
- **不隐藏失败**：flaky、blocked、待人工都单列，不混入通过率。
- **不擅自改用例**：判据问题交 `test-design`；产品问题交 `bug-fix`。
- **无明文凭据**：catalog、报告、证据、日志中不得出现口令与令牌。
- **报告是快照**：不手工回写，重跑生成新目录/新时间戳。

## DoD

通用检查项详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §3。本 Skill 专项：

- [ ] 已确认批次（T0/T1/T2）与变更范围，选用例与范围匹配。
- [ ] 预检通过；未在生产环境执行。
- [ ] 按 UNIT → API → UI → E2E 执行；`manual` 已列入待人工。
- [ ] 失败项有 `TC-*`、现象、证据与归因；假绿已排除。
- [ ] flaky 已隔离并登记；未删用例、未降 P0、未放宽断言。
- [ ] 报告为极简 HTML，首屏给出可进入/阻断结论，含 P0 覆盖与失败明细。
- [ ] catalog 的 `last_run`/`status` 与 `_index.yaml` 已回写。
- [ ] 临时数据已清理；无明文凭据。

## 后续衔接

- 全部通过 → `change-sync` → `docs-sync` → `deploy`。
- 失败 → `bug-fix` 或对应开发 Skill；用例判据问题 → `test-design`。
- 页面失败 → `page-acceptance-test`；链路失败 → `e2e-test`。