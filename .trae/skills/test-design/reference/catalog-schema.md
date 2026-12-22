# catalog 字段与流程参考

> 配套 [test-design/SKILL.md](../SKILL.md) 与 [rule/test_rule.md](../../../../rule/test_rule.md)。本文件只讲"怎么写、怎么查、怎么升格"。

## 1 文件布局

| 文件 | 放什么 |
|---|---|
| `test/catalog/_index.yaml` | 总览：数量、P0 覆盖率、健康度、最近报告 |
| `test/catalog/smoke.yaml` | SMOKE 用例（P0 主流程） |
| `test/catalog/regression.yaml` | REG 用例（含从 REQ 升格的） |
| `test/catalog/feature/<能力名>.yaml` | FEAT 用例（按业务能力） |
| `test/catalog/requirement/<需求短名>.yaml` | REQ 用例索引（快照，结束冻结） |
| `test/catalog/_waivers.yaml` | P0 无用例的豁免 |
| `test/legacy/gaps.yaml` | 存量缺口 |

## 2 字段

| 字段 | 必填 | 取值 / 说明 |
|---|---|---|
| `id` | 是 | `TC-<LAYER>-<SCOPE>-<NNN>`，全局唯一 |
| `title` | 是 | 一句话，用户语言 |
| `layer` | 是 | `UNIT` / `API` / `UI` / `E2E` / `DATA` |
| `scope` | 是 | `SMOKE` / `REG` / `FEAT` / `REQ` |
| `priority` | 是 | `P0` / `P1` / `P2` |
| `prd_ref` | 是 | `doc/prd/<能力>/<页>.html#REQ-...`；无 PRD 填 `-` |
| `mode` | 是 | `script` / `ai` / `manual` |
| `script` | 是 | 脚本路径；`ai`/`manual` 填 `-` |
| `data` | 是 | 夹具 ID 列表，无则 `[]` |
| `roles` | 是 | 需要的角色，无则 `[]` |
| `asserts` | 是 | 肉眼可判的预期，一条一句话 |
| `status` | 是 | `active` / `flaky` / `blocked` / `deprecated` / `frozen` |
| `owner` | 是 | `frontend` / `backend` / `test` / 具体人 |
| `service` | 否 | 大型项目填服务名 |
| `last_run` | 否 | `YYYY-MM-DD`，执行后回写 |
| `origin` | 否 | 升格来源，如 `requirement/设备批量导入` |
| `needs_review` | 否 | PRD 变更后标 `true`，处置后删除 |
| `notes` | 否 | 已知坑、依赖、跳过原因 |

## 3 ID 规则

```
TC-<LAYER>-<SCOPE>-<三位序号>
```

- 例：`TC-UI-SMOKE-001`、`TC-API-REG-014`、`TC-E2E-REQ-003`、`TC-UNIT-FEAT-007`。
- 序号在同一 `LAYER+SCOPE` 内自增，**不复用**已废弃 ID。
- 页面验收目标用 `AG-*`；旧 `AT-*` 保留为历史别名，不追溯改名。

## 4 示例

```yaml
# 接口
- id: TC-API-REG-002
  title: 取消订单后状态变为已取消
  layer: API
  scope: REG
  priority: P0
  prd_ref: doc/prd/订单/index.html#REQ-订单-03
  mode: script
  script: test/api/order-cancel.spec.ts
  data: [orders_seed]
  roles: [operator]
  asserts: 返回 200；再次查询状态为「已取消」
  status: active
  owner: backend

# 页面（AI 执行，暂不落脚本）
- id: TC-UI-REQ-005
  title: 批量导入 10 条设备后列表出现 10 条
  layer: UI
  scope: REQ
  priority: P0
  prd_ref: doc/prd/设备接入/index.html#REQ-设备接入-05
  mode: ai
  script: "-"
  data: [devices_import_file]
  roles: [admin]
  asserts: 列表新增 10 行，首行为「T-DEV-001」
  status: active
  owner: frontend

# 链路
- id: TC-E2E-SMOKE-001
  title: 下单到发货全链路
  layer: E2E
  scope: SMOKE
  priority: P0
  prd_ref: doc/prd/订单/index.html#REQ-订单-01
  mode: script
  script: test/e2e/order-to-ship.spec.ts
  data: [orders_seed, inventory_seed]
  roles: [admin, operator]
  asserts: 订单状态依次为「已支付 → 已发货」，库存减少 1
  status: active
  owner: test
```

## 5 PRD 锚点与变更标记

PRD 功能块：

```html
<section id="REQ-设备接入-01" data-req="REQ-设备接入-01">
  ...
</section>
```

PRD 顶部（由 `prd-writer` 维护，用户不可见）：

```html
<!-- test-sync: REQ-设备接入-01,REQ-设备接入-03 | 2026-11-20 -->
```

`test-design` 处理完后删除该注释或改为空：`<!-- test-sync: - | 日期 -->`。

## 6 变更同步流程

```
读 test-sync 标记
  → 按 REQ 找 prd_ref 命中的用例
  → 标 needs_review: true
  → 输出受影响清单（ID / 变化点 / 建议）
  → 逐条处置（改 asserts / 新增 / deprecated）
  → 清标记、更新 _index.yaml
```

判定：改表述/数据/选择器可直接做；改 `asserts`、降 `P0`、删用例必须用户确认。

## 7 升格流程

```
迭代结束
  → requirement/<需求>.yaml 整体标 frozen
  → 逐条判断：
       值得经常回归 → regression.yaml
       属于某功能   → feature/<能力>.yaml
       一次性       → 保持 frozen
  → 保留原 id，加 origin: requirement/<需求>
  → 更新 _index.yaml
```

升格不复制脚本、不新建 ID；脚本仍由 `script` 字段指向原路径（需要时再迁移）。

## 8 豁免与缺口

```yaml
# _waivers.yaml
- prd_ref: doc/prd/<能力>/index.html#REQ-<能力>-<nn>
  reason: 原型阶段，暂不验证
  owner: 产品
  expires: "2026-12-31"
```

```yaml
# legacy/gaps.yaml
- prd_or_module: 设备接入
  missing: P0 主流程无自动化用例
  impact: 回归靠手工
  owner: backend
  action: 随下一个需求补 TC-API-REG-* 用例
```

到期未续的豁免不再有效，P0 块视为缺口。

## 9 校验清单

```
[ ] YAML 可解析；ID 唯一且格式正确
[ ] 每条用例 prd_ref 指向存在的锚点（或为 "-"）
[ ] P0 功能块：有用例，或有未过期的豁免
[ ] data 引用的夹具都在 fixtures/manifest.yaml 中
[ ] script 路径存在（mode=script）
[ ] status 合法；flaky 已登记修复任务
[ ] _index.yaml 的数量与实际条目一致
```