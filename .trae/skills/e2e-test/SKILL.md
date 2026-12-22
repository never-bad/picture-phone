---
name: "e2e-test"
description: "通用端到端联调测试 Skill。用于验证跨服务、跨模块或关键业务流程的完整链路：从 test/catalog 选取 layer=E2E 的用例，准备依赖服务与夹具数据，执行脚本或按断言由 AI 验证，核对状态流转与数据落库，回填结果并清理环境。当用户说'跑 E2E/端到端测试/联调测试/验证完整流程'时调用。"
---

# E2E Test Skill（端到端链路测试）

职责边界：只做**跨服务/跨模块链路**验证。单元与接口批次归 `test-runner`，页面可观测验收归 `page-acceptance-test`。

## 触发

- 用户说"跑 E2E / 端到端测试 / 联调测试 / 验证完整流程"。
- 功能涉及多个服务、多个模块或外部依赖，需要验证完整链路。
- 前后端、API、数据库能力完成后，需要做关键业务流程验证。
- `test-runner` 在 T2 批次把 `layer=E2E` 的用例转交本 Skill。

## 权威依据（按需读取，不要复述）

通用依据（AGENTS.md、技术架构设计.md、领域术语.md）详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §1。本 Skill 追加：

- **测试资产规范**：[rule/test_rule.md](../../../rule/test_rule.md)
- 用例索引：`test/catalog/smoke.yaml`、`regression.yaml`、`feature/`、`requirement/`（筛 `layer: E2E`）
- 夹具与令牌：`test/fixtures/manifest.yaml`、`test/support/env.example`
- 后端测试规范：[rule/python_rule.md](../../../rule/python_rule.md) §12 或 [rule/java-service-rule.md](../../../rule/java-service-rule.md) §10
- 前端测试规范：[rule/vue_rule.md](../../../rule/vue_rule.md) 或 [rule/react_rule.md](../../../rule/react_rule.md)
- 当前项目的服务编排、脚本与配置

## 执行流程

1. **选用例**：从 catalog 筛 `layer=E2E`、`status=active` 的 `TC-E2E-*`；确认本批要验证的用户路径与服务调用链。
2. **确认环境依赖**：数据库、缓存、消息队列、外部服务、模拟服务和配置；`TEST_ENV` 不得为生产。
3. **准备测试数据**：按用例 `data` 执行 `fixtures/manifest.yaml` 的 setup；数据前缀 `T-`，只写测试库。
4. **启动依赖服务**：按项目脚本或容器编排启动测试环境。
5. **执行用例**：
   - `mode=script` → 运行 `test/e2e/` 下对应脚本；
   - `mode=ai` → 按 `asserts` 由 AI 逐步调用接口/页面验证并留证；
   - `mode=manual` → 标记待人工。
6. **核对结果**：关键请求、状态流转、回调、日志与数据落库是否符合 `asserts`；不以"接口 200"代替业务结果。
7. **清理环境**：停止测试服务，清理临时数据、容器卷与令牌缓存。
8. **回填与取证**：把结果写 `test/reports/<run-id>/e2e.json`，更新 catalog 的 `last_run`/`status`；失败记录复现步骤、日志位置与归因。需要正式报告时交 `test-runner` 汇总到 `doc/测试报告/`。

## 默认策略

通用策略详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §2。本 Skill 专项策略：

- **按 catalog 执行**：不临时发明用例；缺用例先转 `test-design` 补。
- E2E 只覆盖核心用户场景与跨服务调用链，不替代单元/接口测试。
- 失败必须记录复现步骤、日志位置与归因（产品缺陷 / 用例判据 / 环境阻塞）。
- 测试完成后必须清理临时环境与数据；凭据不写入用例、日志或报告。
- 测试脚本、命令与编排以项目实际配置为准，不强行引入新框架。

## DoD

通用检查项详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §3。本 Skill 专项：

- [ ] 已从 catalog 选取 `TC-E2E-*` 并确认链路范围。
- [ ] 环境与依赖可启动，未使用生产环境。
- [ ] 夹具已按 manifest 准备，数据前缀 `T-`。
- [ ] 关键 E2E 用例通过；状态、数据与日志已核对。
- [ ] 失败项有 `TC-*`、复现步骤与日志位置。
- [ ] 临时环境、测试数据与令牌缓存已清理。
- [ ] catalog 的 `last_run`/`status` 已回填。

## 后续衔接

E2E 通过后由 `test-runner` 汇总报告，再进入 `change-sync` → `docs-sync` → `deploy`。失败时回到 `backend-feature` / `frontend-feature` 修复；判据问题转 `test-design`。