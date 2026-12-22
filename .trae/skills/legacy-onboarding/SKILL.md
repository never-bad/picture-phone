---
name: "legacy-onboarding"
description: "存量项目接入 Skill。用于给已有代码、缺少文档的老项目快速注入脚手架：只读盘点模块与文档来源，划定新旧规范边界，提炼 as-is 现状约定，按 DB/API/架构/术语/Wiki/PRD 的 ROI 顺序逆向填充真实现状，再用零上下文子代理复核，最后建立漂移基线。全程不改老代码、不提交 git。当用户说'老项目接入/存量项目接入/给已有代码补脚手架/逆向补文档/盘点现状'时调用。"
---

# Legacy Onboarding Skill（存量项目接入）

职责边界：把脚手架**旁挂**到已有仓库上，让 AI 能读懂现状并安全改动。**只读老代码、只新增文档与指针文件、不提交 git**；不重构、不整改、不迁移目录。

## 触发

- 用户说"老项目接入脚手架 / 存量项目接入 / 给已有代码补文档 / 逆向补 PRD 或 Wiki / 盘点现状"。
- `project-init` 检测到目标目录已有可运行代码，转入本 Skill。
- 已有仓库缺少 `AGENTS.md`、`rule/`、架构/DB/API/Wiki 文档，但需要 AI 参与日常开发。

## 权威依据（按需读取，不要复述）

通用依据（AGENTS.md、技术架构设计.md、领域术语.md）详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §1。本 Skill 追加：

- 存量接入规范（**唯一规范正文**）：[rule/legacy_adoption_rule.md](../../../rule/legacy_adoption_rule.md)
- 测试资产规范：[rule/test_rule.md](../../../rule/test_rule.md)（存量只登记缺口，不补写测试）
- 盘点方法：[reference/inventory.md](./reference/inventory.md)
- 取证与可信度标记：[reference/evidence-rules.md](./reference/evidence-rules.md)
- 零上下文复核：[reference/goldfish-verify.md](./reference/goldfish-verify.md)
- 业务方案规范：[rule/business_wiki_rule.md](../../../rule/business_wiki_rule.md)
- 接口/数据库规范：[rule/api_rule.md](../../../rule/api_rule.md)、[rule/db_rule.md](../../../rule/db_rule.md)
- 人读产物格式：[rule/minimal_html_rule.md](../../../rule/minimal_html_rule.md)、模板 `doc/模板/极简HTML模板.html`

## 执行流程

### Step 0：安全闸与试点范围

先确认再执行（用 AskUserQuestion）：

- 仓库根路径（多仓时逐仓确认）。
- 试点模块（默认 1–3 个高频模块）。
- 是否允许在根目录新增文件、是否允许在原 README 末尾追加「文档导航」段。
- 是否有禁止读取的目录（密钥、第三方源码、生成物）。

若盘点发现目录 >15 或模块 >5，**必须暂停**，让用户圈定本轮范围后再继续。

### Step 1：只读盘点

按 [reference/inventory.md](./reference/inventory.md) 执行逐层 BFS（禁止 `find -R` / 递归全量扫描）：

1. 识别技术栈、模块边界、构建与部署单元。
2. 定位文档来源：DDL / migration / ORM 实体、controller / router / 网关路由、前端路由与菜单、配置与环境变量。
3. 可选：用 `git log --since` 统计近 90 天改动次数，作为模块繁忙度参考。

产出 `doc/存量项目/盘点.html`（极简 HTML，5 段骨架 + 摘要卡），至少包含：

| 段 | 内容 |
|---|---|
| 摘要卡 | 模块数 / 建议试点 / 本轮最大风险 / 待确认数 / 当前进度 |
| 模块清单 | 真实路径、职责、技术栈、繁忙度、已有文档、是否本轮范围 |
| 文档来源 | 数据库、接口、路由菜单、配置的具体位置 |
| 风险与盲区 | 无法读取的目录、疑似已废弃模块、强耦合点 |
| 待确认 | 每条一句话，尽量可二选一 |

### Step 2：划定新旧边界（用户拍板）

写入三处，不靠口头约定：

1. 根 `AGENTS.md` 新增「存量项目」节：只读目录清单、新代码落位、规范生效线。
2. `doc/存量项目/例外登记.md`：路径 / 已知偏差 / 原因 / 退出条件。
3. `doc/技术架构设计.md` 增加「模块映射表」：真实路径 ↔ 文档 ↔ 备注。

每个存量模块只加一个 ≤10 行的 `AGENTS.md` 指针（或 README「文档导航」段），指向根级 harness 与对应 Wiki / API / SQL。

### Step 3：提炼 as-is 现状约定

读每层 3–5 个代表性文件，覆盖入口、业务、配置，提炼真实做法而非评价好坏：

| 维度 | 要回答的问题 |
|---|---|
| 分层 | 目录怎么分层、请求从入口到出口经过哪些层 |
| 命名 | 文件、类、接口、表、字段的实际命名习惯 |
| 异常 | 错误怎么抛、怎么包装、前端怎么拿到 |
| 返回结构 | 统一响应体长什么样，分页字段叫什么 |
| 日志 / 事务 | 日志格式、事务边界在哪一层 |

写入 `doc/现存约定.md`，表格三列：`维度 / 现状做法 / 示例路径`。明显风险写进盘点页「风险与盲区」，**不要写成规范**。

### Step 4：按 ROI 逆向填充

严格按 [rule/legacy_adoption_rule.md](../../../rule/legacy_adoption_rule.md) §5 的顺序，先机械可验、后归纳、最后面向用户：

1. **数据库** → `doc/sql/<module>.sql` + `index.md`（从 DDL / migration / ORM 实体抽取；标 `已核实`）。
2. **接口** → `doc/apiDoc/<module>-api.md`（从 controller / router / 网关路由抽取；只登记现状，缺契约标「待补」）。
3. **架构** → `doc/技术架构设计.md`（模块职责、依赖、部署、模块映射表）。
4. **术语** → `doc/领域术语.md`（枚举、状态、字段字典；只收跨模块复用的口径）。
5. **Wiki** → `doc/wiki/` L0/L1（只做试点内的高频业务闭环，按 `business-wiki` 规范起草）。
6. **PRD** → `doc/prd/`（仅用户明确要求时，只做主旅程）。

模块多时可派子代理并行抽取，每个子代理只负责一个模块，返回结构化摘要；主代理合并去重，**不合并即不采信**。

所有断言按 [reference/evidence-rules.md](./reference/evidence-rules.md) 打 `已核实 / 推断 / 待确认` 标记。

### Step 5：测试基线（只登记）

1. 盘点已有测试：框架（JUnit / pytest / Vitest / Playwright 等）、目录、可运行性（能跑/缺依赖/未知）。
2. 把 P0 功能块与核心模块的测试缺口写入 `test/legacy/gaps.yaml`：缺什么、影响、负责人、计划动作。
3. 老测试可登记 `legacy: true` 纳入统一检索，但**不改写、不补写、不强行改造成 `TC-*`**。
4. 新需求按 [rule/test_rule.md](../../../rule/test_rule.md) 建用例，缺口随需求逐步偿还。

### Step 6：零上下文复核

按 [reference/goldfish-verify.md](./reference/goldfish-verify.md) 派**不带对话上下文**的复核子代理，只给它「文档 + 引用到的代码片段」。

复核只报三类：缺失、不一致、不可核对。处置：

- **A 直接修订**：能靠证据确认的，直接改文档并做二次排查（重读改动段落及上下游）。
- **B 交用户裁决**：涉及业务口径、范围、验收标准的，写进盘点页「待确认」。
- **C 记录遗留**：低优先级、不影响使用的，登记到 `例外登记.md`。

复核结论回填盘点页，作为接入是否可收尾的判据。

### Step 7：生效与漂移基线

1. 更新根 `AGENTS.md`：工作流、规则加载、「存量项目」约定。
2. 声明执法范围：`code-review` 只检查本次改动（diff），不追溯存量。
3. 记录漂移基线（文档版本 / 日期）到盘点页。
4. 建议在试点模块跑一个真实小需求，验证文档是否够用；不够用回到 Step 4 补。

## 默认策略

通用策略详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §2。本 Skill 专项：

- **只读、不提交、不重构**：老代码一行不改；需要改代码的地方只记录，交给后续需求。
- **先机械后归纳**：DB/API 先做，架构/术语其次，Wiki/PRD 最后。
- **宁可待确认，不做推断**：证据不足一律标记，不用"应该/可能"补全。
- **试点优先**：默认只做 1–3 个高频模块，全量需用户二次确认。
- **不产双份**：人读产物 HTML，AI 装载文档 Markdown；同一内容只写一处。
- **不搬目录**：老仓库结构保持原样，靠映射表连接文档。

## DoD

通用检查项详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §3。本 Skill 专项：

- [ ] 已确认仓库根、试点模块、可写范围；超阈值时已暂停并圈定范围。
- [ ] 盘点页为极简 HTML，含模块清单、文档来源、风险、待确认、复核结论。
- [ ] 未修改任何业务代码，未执行 git 提交。
- [ ] 每条事实有 `已核实 / 推断 / 待确认` 标记，证据可追溯。
- [ ] as-is（`doc/现存约定.md`）与 to-be（`rule/`）已分开。
- [ ] 边界与例外已登记，模块指针文件已就位，映射表已更新。
- [ ] 零上下文复核已完成；A 类已修订并二次排查；B 类已写成一句话问题。
- [ ] 测试基线已登记到 `test/legacy/gaps.yaml`，未改写或补写老测试。
- [ ] DB/API 文档规模符合既有门禁；Wiki 卡符合 `business_wiki_rule.md`。
- [ ] 漂移基线已记录。

## 后续衔接

- 边界与文档就绪后 → `architecture-design` 或直接 `requirement-analysis` 承接首个增量需求。
- 需要补业务方案 → `business-wiki`；需要回写实现状态 → `change-sync`。
- 迭代结束后查文档与代码一致性 → `docs-sync` 漂移模式；接入过程本身的问题 → `retrospective`。