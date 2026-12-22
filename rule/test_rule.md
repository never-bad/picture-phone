# 测试资产规范（test assets）

> 本文件是「测试用例、测试数据、令牌、报告」的**唯一规范正文**。落地动作由 `test-design`（设计与维护）、`test-runner`（执行与报告）、`page-acceptance-test`（页面验收）、`e2e-test`（链路）承接。
> 目标：测试资产像代码一样有目录、有 ID、有生命周期、有门禁；先有可执行的验收目标，再写实现。

## 1 定位与原则

| 维度 | 内容 |
|---|---|
| 管什么 | 用例定义、用例数据、令牌准备、执行结果、缺口登记 |
| 不管什么 | 业务实现、需求背景（归 PRD）、实现细节（归 Wiki/详设） |
| 读者 | AI（catalog / 脚本）+ 人（报告 / 验收清单） |

五条原则：

1. **一个目录管资产，一个目录管报告**：`test/` 放用例与准备品，`doc/测试报告/` 放人读报告与证据。
2. **catalog 是唯一索引**：用例挂哪条 PRD、算什么范围、跑没跑过，只写在 catalog。
3. **物理位置服从技术栈**：单测跟随源码；页面/接口/E2E 放 `test/`；catalog 只登记路径，不搬代码。
4. **两条生命周期**：活用例随能力演进；需求专项用例随需求冻结、可升格。
5. **凭据不落盘**：令牌只经环境变量或密钥注入，用例、报告、证据禁止出现明文。

## 2 目录

```text
test/
├── README.md                     # 怎么加用例、怎么跑、怎么清理
├── catalog/                      # 用例索引（统一入口）
│   ├── _index.yaml               # 总览：数量/覆盖/健康度/最近更新
│   ├── smoke.yaml                # 主流程冒烟（P0）
│   ├── regression.yaml           # 核心回归（P1）
│   ├── feature/<能力名>.yaml      # 功能专项
│   ├── requirement/<需求短名>.yaml # 需求专项（快照索引）
│   └── _waivers.yaml             # P0 无用例的豁免登记
├── page/                         # 页面脚本
├── api/                          # 接口脚本
├── e2e/                          # 跨服务/跨模块链路脚本
├── fixtures/                     # 测试数据与准备品
│   ├── seed/                     # 幂等种子数据，统一前缀 T-
│   ├── files/                    # 上传样本
│   ├── accounts/                 # 角色定义（不含口令）
│   └── manifest.yaml             # 夹具清单
├── support/                      # 环境、令牌、清理
│   ├── env.example
│   ├── tokens/                   # 换取令牌的脚本，不存明文
│   └── teardown/
├── legacy/gaps.yaml              # 存量缺口登记
└── reports/                      # 原始运行产物（gitignore）
```

- **中型项目**：上述结构直接放根目录。
- **大型项目**：catalog 仍在根 `test/catalog/`（统一检索），条目带 `service` 字段；域内脚本放 `domains/<domain>/test/`，单测跟随各服务源码。
- **报告**：`doc/测试报告/<YYYYMMDD>-<需求短名>/测试报告.html` + `证据/`，原始输出放 `test/reports/<run-id>/`（不入库）。

## 3 分类与 ID

三个正交维度：

| 维度 | 取值 | 含义 |
|---|---|---|
| layer | `UNIT` / `API` / `UI` / `E2E` / `DATA` | 测什么 |
| scope | `SMOKE` / `REG` / `FEAT` / `REQ` | 为谁而测、多久跑一次 |
| status | `active` / `flaky` / `blocked` / `deprecated` / `frozen` | 能不能进门禁 |

| scope | 含义 | 何时跑 | 生命周期 |
|---|---|---|---|
| SMOKE | 主流程，坏了不能发版 | 每次提交（T0） | 活 |
| REG | 核心回归，值得经常回归 | 迭代/发布（T1/T2） | 活 |
| FEAT | 功能专项，改到该功能时跑 | 变更相关 | 活 |
| REQ | 本次需求验收 | 需求开发期 | 快照，结束冻结 |

- **ID 格式**：`TC-<LAYER>-<SCOPE>-<三位序号>`，如 `TC-UI-SMOKE-001`、`TC-API-REG-014`、`TC-E2E-REQ-003`。
- 验收目标保留 `AG-*`（只描述"什么算完成"），用例 ID 用 `TC-*`。
- 历史 `AT-*` 作为旧别名保留，新用例一律 `TC-*`，不追溯改名。
- 优先级仍是 `P0/P1/P2`，用于同一 scope 内排序；scope 决定跑批范围。

## 4 catalog 条目

必填字段：

| 字段 | 说明 |
|---|---|
| `id` | `TC-*`，全局唯一 |
| `title` | 一句话说明测什么，用户语言 |
| `layer` / `scope` / `priority` | 三维分类 |
| `prd_ref` | `doc/prd/<能力>/<页>.html#REQ-...`；无 PRD 时填 `-` |
| `mode` | `script` / `ai` / `manual` |
| `script` | 脚本路径；`ai`/`manual` 填 `-` |
| `data` | 引用的夹具 ID 列表 |
| `roles` | 需要的角色 |
| `asserts` | 肉眼可判的预期结果 |
| `status` | 生命周期状态 |
| `owner` | 前端/后端/测试 |

可选：`service`、`last_run`、`origin`、`waiver`、`notes`、`tags`。

示例：

```yaml
- id: TC-UI-SMOKE-001
  title: 登录后能看到设备列表
  layer: UI
  scope: SMOKE
  priority: P0
  prd_ref: doc/prd/设备接入/index.html#REQ-设备接入-01
  mode: script
  script: test/page/device-list.spec.ts
  data: [devices_seed]
  roles: [admin]
  asserts: 列表出现「测试设备-01」
  status: active
  owner: frontend
```

## 5 活与快照

- **活用例**（SMOKE/REG/FEAT）：定义在 `catalog/*.yaml`，随 PRD 与能力变化**原地更新**。
- **快照用例**（REQ）：迭代内由 `page-acceptance-test` / `test-design` 维护，验收清单 HTML 是人审 SSOT，`catalog/requirement/<需求>.yaml` 是索引；迭代结束标 `frozen`。
- **升格**：迭代收尾时，把仍有效、值得回归的 REQ 用例移入 `regression.yaml` 或 `feature/<能力>.yaml`，**保留原 ID**，加 `origin: requirement/<需求短名>`；不复制脚本，只改 catalog 归属。
- **废弃**：功能下线时标 `deprecated` 并写原因，不物理删除；报告中不再执行。
- **禁止**：为让测试变绿而删用例、降 P0、改判定标准；这类变更必须用户确认。

## 6 PRD 联动

1. PRD 每个功能块必须有稳定锚点：`id="REQ-<能力>-<nn>"` 与 `data-req="REQ-<能力>-<nn>"`。
2. PRD 顶部维护隐藏变更标记，`prd-writer` 每次改动功能块时更新：
   `<!-- test-sync: REQ-设备接入-01,REQ-设备接入-03 | 2026-11-20 -->`
3. `test-design` 读标记 → 找 `prd_ref` 命中的用例 → 标 `needs-review` → 输出受影响清单；处置后清空标记。
4. **门禁**：P0 功能块没有对应用例，且 `catalog/_waivers.yaml` 无有效豁免 → PRD 不得进入开发。
5. 功能块删除 → 用例标 `deprecated`；新增 → 新建 REQ 用例；修改 → 更新 `asserts` 与 `prd_ref`，改判定标准需用户确认。

## 7 数据与令牌

- `fixtures/manifest.yaml` 每个夹具声明：`id`、`scope`（global/case）、`setup`、`teardown`、`id_prefix`、`depends_on`、`allowed_env`。
- 种子数据必须幂等，统一前缀 `T-`，只写测试库；检测到生产环境直接拒绝运行。
- 账号只存角色定义；口令走 `TEST_USER_<ROLE>_PASSWORD` 等环境变量。
- 令牌由 `support/tokens/` 脚本换取，缓存放 `test/.cache/`（gitignore），不得写入 catalog、脚本或报告。
- 每批执行后必须清理临时数据；`global` 夹具在本轮结束时清理。

## 8 执行分层与门禁

| 层 | 时机 | 跑什么 | 门禁 |
|---|---|---|---|
| T0 | 每次改动/提交前 | 单测 + 变更相关 API + SMOKE 子集 | 失败阻断 |
| T1 | 迭代内 | SMOKE + 变更功能的 FEAT | 失败阻断 |
| T2 | 发布前 | SMOKE + REG + E2E + 页面验收 | P0/P1 失败阻断，P2 记录 |

- **flaky**：连续两次非确定性失败 → 标 `flaky`，移出 T0/T2 门禁，登记修复任务；修复后连续两次通过才恢复 `active`。
- **豁免**：P0 无用例时写 `_waivers.yaml`（原因、负责人、到期日），到期自动失效。
- **执行顺序**：UNIT → API → UI → E2E；后一层失败时，同层其余用例继续，跨层不跳过。

## 9 报告与证据

- 报告固定落 `doc/测试报告/<YYYYMMDD>-<需求短名>/测试报告.html`，按 [minimal_html_rule.md](./minimal_html_rule.md) 生成，模板 `doc/模板/测试报告模板.html`。
- 必含：按 layer/scope 的通过/失败/跳过数、未覆盖的 P0 功能块、flaky 清单、门禁结论（可进入/阻断）。
- 每条失败带 `TC-*` + 证据链接；命令与日志原文放 `证据/`，报告只放链接与结论。
- 报告是**快照**，不手工回写；重跑生成新目录或新时间戳，旧报告保留。

## 10 存量项目

- 不补写、不改老测试；`legacy-onboarding` 只盘点测试框架、目录与可运行性，把 P0 功能块的缺口写入 `test/legacy/gaps.yaml`。
- 老测试如需纳入统一检索，登记 `legacy: true`，不强行改造成 `TC-*`。
- 新需求一律按本规范建用例；老缺口随需求逐步偿还。

## 11 DoD

```
[ ] 每条用例有唯一 TC-* 与 prd_ref；P0 功能块有用例或有效豁免
[ ] catalog 与脚本/清单 ID 一致，无孤儿用例
[ ] 活跃用例无明文凭据；夹具声明了 setup/teardown 与允许环境
[ ] 本次执行按 T0/T1/T2 选批，失败项有 TC-* 与证据
[ ] flaky 已隔离并登记；未用删除或降级掩盖失败
[ ] 报告落在 doc/测试报告/，首屏给出通过/失败/阻断结论
[ ] 迭代结束：REQ 用例已冻结，值得回归的已升格到 REG/FEAT
```

> 上述检查由 `test-design`、`test-runner`、`page-acceptance-test`、`e2e-test` 作为 DoD 执行；`docs-sync` 复核测试资产与代码/PRD 是否脱节。