# 变更说明：PRD 与业务方案 Wiki 体系分离

| 属性 | 值 |
|------|-----|
| 变更编号 | CHG-20261113-001 |
| 日期 | 2026-11-13 |
| 变更类型 | 新增 PRD 体系 + 文档体系拆分 + 门禁改造 + 文档同步 |
| 影响面 | 需求设计入口、文档目录、Skill 编排、篇幅门禁、文档同步规则 |
| 不涉及 | 业务代码、数据库、接口契约、测试框架依赖 |

## 1 变更摘要

PRD 原先寄生在 `doc/wiki/` 下，规范、生命周期、门禁都与业务方案 Wiki 混在一起，导致它既不是用户能读的文档，也不够准地描述实现。本次把两者彻底拆成**两套独立体系**：

| | PRD（产品需求说明书） | Wiki（业务方案） |
|---|---|---|
| 读者 | 业务方、用户、测试 | AI agent（主）+ 设计者 |
| 内容 | 用户看到什么、怎么操作、什么算完成 | 代码在哪、当前怎么实现、为什么这么设计 |
| 载体 | HTML 单源 | Markdown 单源 |
| 属性 | 活文档 | 活文档 |
| 目录 | `doc/prd/` | `doc/wiki/` |
| 规范 | `rule/prd_rule.md`（新增） | `rule/business_wiki_rule.md` |

同时把"篇幅门禁"从固定字数改为**装载预算 + 拆分触发**：超预算只能拆分或下沉，禁止压缩内容。

## 2 关键设计决策

| 决策 | 理由 | 否决项 |
|---|---|---|
| PRD 用 HTML 单源 | 用户直接打开即读，不需要 md→HTML 渲染；PRD 读取频次低，HTML 的 token 成本可接受 | ❌ md+HTML 双份（必然漂移） |
| Wiki 保持 md 单源 | AI 每次开工都要装载，md 省 token、可 diff/grep | ❌ 用 HTML 承载活文档 |
| PRD 为纯活文档 | 只保留一份当前口径；「当初承诺什么」由详设快照与 git 承接，不靠 PRD | ❌ 每需求一份冻结快照（读者要自己找最新版） |
| 门禁改为装载预算 | 行数只该约束"单次装载/单屏阅读的分片大小"，不该限制内容总量 | ❌ 固定字数门禁（长段落可规避、会逼人删内容） |
| 拆分靠触发条件 | 复杂度自适应由**分片数量**承载，而不是靠压缩 | ❌ 按页面数/字数硬切 |
| PRD 与 Wiki 禁写互斥 | 同一句话只允许出现在一处，从机制上防重复 | ❌ 两边都写实现与需求背景 |

## 3 详细变更清单

### 3.1 新增

| 文件 | 说明 |
|------|------|
| `rule/prd_rule.md` | PRD 唯一规范：定位边界、目录与载体、8 段骨架、术语口径、结构门禁 + 拆分触发、纯活文档生命周期、与 Wiki 的映射、DoD |
| `.trae/skills/prd-writer/SKILL.md` | PRD 产出 Skill：输入分级（事实/判断/假设/待定）、产品契约、P0 最小完整旅程、先拆再写、术语处理 |
| `doc/模板/PRD模板.html` | 极简样板：单文件自包含、可打印、8 段骨架 + `<abbr>` 术语示例 |
| `doc/prd/_index.html` | 产品总览与需求目录（只允许「一句话 + 链接」） |

### 3.2 改造

| 文件 | 改动 |
|------|------|
| `rule/business_wiki_rule.md` | §2 存量 PRD 指向新体系；§6 边界表拆出 PRD 行；§7 改为「本体系全活 / 详设按迭代归档」；§10 门禁改装载预算；§11 DoD 增加「超预算已拆分」「两体系互不重复」 |
| `guide.md` | §4 Skill 表新增 `prd-writer`；§4a 新增 PRD 规范；§7.2/§7.3 工作流插入 PRD 环节；§10.2 活文档新增 PRD；§10.3 存量 PRD 标注冻结；§10.4 核心原则重写；§11 篇幅约束去固定字数、加装载预算说明 |
| `AGENTS.md` | §3 路径表 PRD 指向 `doc/prd/`；§4 四条工作流插入 `prd-writer`；新增「PRD（按需）」体系说明；§6 规则加载补 `prd_rule.md` |
| `rule/skill_common_rule.md` | §4 路径速查：PRD 活文档 + 存量快照两行 |
| `rule/docs_sync_rule.md` | §1 文档职责表拆 PRD 行；§6 默认策略改为「PRD 与 Wiki 分治」 |
| `.trae/skills/requirement-analysis` | 删除「强制生成 PRD」步骤，只保留详细设计；DoD 改为「引用 PRD、不改写 PRD」 |
| `.trae/skills/product-design` | 衔接改为「脑洞风暴 → `prd-writer` → demo-page / requirement-analysis」 |
| `.trae/skills/plan-runner` | 绑定表新增 PRD 行；1.2 任务改为 `prd-writer`；依赖文档表与现状盘点加入 `doc/prd/`；强制确认项同步 |
| `.trae/skills/change-sync` | 明确不回写 PRD；用户可见行为变化时转 `prd-writer`；DoD 增项 |
| `.trae/skills/docs-sync` | 权威依据加 `prd_rule`；默认策略改分治；DoD 增「PRD 未写实现、Wiki 未复述需求」 |
| `.trae/skills/business-wiki` / `architecture-design` / `code-review` | 输入与边界描述改指向 `doc/prd/` |
| `rule/architecture_design_rule.md`、`README.md` | 输入路径与目录树同步 |

## 4 门禁规则（可机械校验）

**PRD**

```
[ ] 8 段齐全；每个功能块含 触发/操作/结果
[ ] 目录页只留「一句话 + 链接」
[ ] 命中拆分触发即拆页（两条主流程 / 功能块>7 / 目录出现步骤 / 规则重复 / 超 3 屏）
[ ] 无禁写项；技术词已 abbr 标注并登记术语小卡
[ ] HTML 自包含、无外链、可打印
```

**Wiki（装载预算）**

```
[ ] 卡主体 ≤90 行、9 节齐全、必含 Mermaid
[ ] 超预算时已拆卡或下沉 L2，未压缩内容
[ ] _index.md ≤100 行，超则分组拆导航
```

## 5 迁移

- 存量 `doc/wiki/*-prd.md`：**原地冻结**，不改名、不迁移、不回写，仅作追溯。
- 新需求 PRD 一律落 `doc/prd/<能力名>/`，`<能力名>` 与 Wiki 卡同名，便于双向反查。
- 已按旧规则产出的 PRD 如仍需维护，按 `prd-writer` 重建为 HTML，旧文件保持冻结。

## 6 风险

| 风险 | 应对 |
|------|------|
| 两套体系内容重复 | 禁写互斥清单 + `docs-sync` DoD 增加互不重复检查 |
| HTML 不便 diff | PRD 变更频次低；结构化 8 段让 diff 集中在段落级 |
| 拆分触发靠人判断 | 5 条触发条件均可客观判定（数主流程、数功能块、看目录、看重复、看屏数） |
| `.claude/skills` 镜像未同步 | 以 `.trae/skills/` 为 SSOT，镜像按需整体同步 |

## 7 回滚

1. 删除 `rule/prd_rule.md`、`.trae/skills/prd-writer/`、`doc/prd/`、`doc/模板/PRD模板.html`。
2. 回滚上表各文件的对应条目（PRD 路径恢复为 `doc/wiki/*-prd.md`）。
3. 已生成的 `doc/prd/` 内容可保留为历史资料。