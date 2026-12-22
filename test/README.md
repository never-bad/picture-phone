# 测试资产目录

本目录按 [rule/test_rule.md](../rule/test_rule.md) 管理测试用例、数据与令牌。**catalog 是唯一索引**：新增/修改用例先改 catalog，再补脚本或清单。

## 目录速览

| 路径 | 放什么 |
|---|---|
| `catalog/` | 用例索引：`smoke.yaml`、`regression.yaml`、`feature/<能力>.yaml`、`requirement/<需求>.yaml` |
| `page/` | 页面测试脚本 |
| `api/` | 接口测试脚本 |
| `e2e/` | 跨服务/跨模块链路脚本 |
| `fixtures/` | 种子数据、上传样本、角色定义、夹具清单 |
| `support/` | 环境变量模板、令牌换取脚本、清理脚本 |
| `legacy/` | 存量项目的测试缺口登记 |
| `reports/` | 原始运行产物（已 gitignore） |

## 怎么加一条用例

1. 在对应 catalog 文件里加条目，ID 用 `TC-<LAYER>-<SCOPE>-<序号>`。
2. 填 `prd_ref`（PRD 功能块锚点）、`data`（夹具 ID）、`asserts`（肉眼可判的预期）。
3. `mode: script` 时补脚本；`mode: ai` 时由 AI 按 `asserts` 执行；`mode: manual` 标人工。
4. 在 `fixtures/manifest.yaml` 登记用到的夹具，声明 setup/teardown 与允许环境。
5. 跑一遍对应层级，更新 `last_run` 与 `status`。

## 怎么跑

| 层 | 跑什么 |
|---|---|
| T0 | 单测 + 变更相关 API + SMOKE 子集 |
| T1 | SMOKE + 变更功能的 FEAT |
| T2 | SMOKE + REG + E2E + 页面验收 |

执行由 `test-runner` 调度；页面验收由 `page-acceptance-test` 执行；链路由 `e2e-test` 执行。报告统一落 `doc/测试报告/`。

## 硬规则

- P0 功能块没有用例，必须写 `catalog/_waivers.yaml` 豁免，否则不得进入开发。
- 令牌只经环境变量注入，不写入 catalog、脚本、报告或证据。
- 测试数据统一前缀 `T-`，只写测试库；检测到生产环境直接拒绝运行。
- 不为让测试变绿而删用例、降 P0 或改判定标准。