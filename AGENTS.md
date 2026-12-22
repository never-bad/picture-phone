# Harness 项目脚手架 · AGENTS.md

> AI 编码代理工作入口（本项目宪法）。面向人类的阅读入口见 [README.md](./README.md)（非开发/业务视角）与 [guide.md](./guide.md)（用户使用方式与过程优化）。

## 1. 项目定位

给老年人用的一键视频电话：Android 平板全屏展示家人照片，爷爷奶奶点击照片即拉起微信视频通话；子女在外地可通过云端管理端远程更新照片与联系人；部署形态为平板本地 App + 轻量云端管理服务。

核心约束：老人不识字、不会用智能手机 → 界面零文字、点照片即拨打（无障碍自动点击）、来电自动接听。规模为家人原型验证（偏轻量）。

技术栈：平板 App 用 Kotlin 原生（AccessibilityService 自动化，规则 `rule/android_rule.md`）；服务端用 Python FastAPI + SQLite（规则 `rule/python_rule.md`）；管理端为 FastAPI 托管的静态 HTML 页。目录：`tablet-app/`（平板 App）+ `backend/`（服务端与管理页），无独立 frontend 工程。详见 [doc/技术架构设计.md](./doc/技术架构设计.md)。

## 2. 文档分工（给谁看 / 何时更新）

| 文档 | 受众 | 内容职责 | AI 更新时机 |
|------|------|----------|-------------|
| [README.md](./README.md) | 非开发者、业务方 | 项目概况、如何启动、如何访问 | 初始化、重大发布后 |
| [guide.md](./guide.md) | 用户读者、开发人员 | 使用方式、引导流程、过程优化 | 工作流或 Skill 编排变化后 |
| AGENTS.md（本文件） | AI 代理 | 项目宪法：定位、路径、工作流、规则加载 | 架构/模块/术语变化，同步工作流 |
| [rule/](./rule/) | AI 代理 | 各领域开发规范 | 规范新增、规则复盘落地 |
| [doc/](./doc/) | 人 + AI | 技术架构、领域术语、API、SQL 等设计文档 | 对应设计变更后 |

> AI 执行任何任务时：先读本文件确立上下文，再按需加载规则与设计文档，完成后按 [docs_sync_rule.md](./rule/docs_sync_rule.md) 检查"哪类文档、写给谁看的、是否需要同步"。

## 3. 文档路径约定

| 文档 | 中型项目 | 大型项目 |
|------|----------|----------|
| API | `doc/apiDoc/<module>-api.md` | `domains/<domain>/doc/apiDoc/<module>-api.md` |
| SQL | `doc/sql/<module>.sql` | `domains/<domain>/doc/sql/<module>.sql` |
| 技术架构 | `doc/技术架构设计.md` | 同上 |
| 领域术语 | `doc/领域术语.md` | 同上 |
| 模块方案目录 | `doc/wiki/_index.md` | `doc/wiki/<domain>/_index.md` |
| 业务方案卡 | `doc/wiki/<能力名>.md` | `doc/wiki/<domain>/<能力名>.md` |
| 方案详细文档 | `doc/wiki/<能力名>/<主题>.md` | `doc/wiki/<domain>/<能力名>/<主题>.md` |
| 脑洞风暴 | `doc/脑洞风暴文档/<YYYYMMDDHHmmss>-<主题>-brainstorm.html` | 同左 |
| PRD（产品需求说明书） | `doc/prd/<能力名>/index.html` | 同左 |
| 执行计划 | `doc/执行计划/PLAN-*.html` | 同左 |
| 对抗评审结论 | `doc/对抗评审文档/*.html`（辩论目录含 `final.html`） | 同左 |
| 验收清单/报告 | `doc/验收测试/<需求短名>/*.html` | 同左 |
| 存量项目盘点 | `doc/存量项目/盘点.html` | 同左 |
| 存量例外登记 | `doc/存量项目/例外登记.md` | 同左 |
| 漂移报告 | `doc/存量项目/漂移报告-<YYYYMMDD>.html` | 同左 |
| 现状约定（as-is） | `doc/现存约定.md` | 同左 |
| 测试用例索引 | `test/catalog/` | 同左 |
| 测试数据/令牌 | `test/fixtures/`、`test/support/env.example` | 同左 |
| 测试报告 | `doc/测试报告/<YYYYMMDD>-<需求短名>/测试报告.html` | 同左 |

## 4. 工作流

新项目：`project-init` → `product-design` → `prd-writer` → `test-design` → `demo-page` → `architecture-design` → `requirement-analysis` → `api-design`/`database-design` → `page-acceptance-test`（模式 A 验收清单）→ `frontend-feature`/`backend-feature` → `code-review` → `test-runner`（T0）→ `page-acceptance-test`（模式 B 页面验收）→ `e2e-test` → `test-runner`（T2 回归）→ `change-sync` → `deploy`

增量开发：`product-design` → `prd-writer` → `test-design` → `demo-page` → `requirement-analysis` → `page-acceptance-test`（模式 A）→ `frontend-feature`/`backend-feature` → `page-acceptance-test`（模式 B）

缺陷修复：`bug-fix` → `code-review` → `test-runner` → `page-acceptance-test`（涉及页面时模式 B 回归）→ `change-sync` → `retrospective` → `deploy`

复杂需求：`plan-runner` 生成执行计划并驱动逐条执行（计划为极简 HTML），阶段二可选插入对抗式设计评审，阶段二末产出验收清单（`page-acceptance-test` 模式 A），阶段四页面验收后自动衔接 `retrospective` 复盘。

对抗评审（按需）：复杂需求用 `adversarial-debate` 多轮对抗收敛，简单需求用 `adversarial-design-review` 单轮评审或跳过。评审中无需业务裁决的问题由设计方直接修订、审核方复核，用户只裁决未决项；结论为极简 HTML，过程档案保留 md。

人读产物（按需）：执行计划、评审结论、验收清单/报告、测试报告统一按 [minimal_html_rule.md](./rule/minimal_html_rule.md) 生成极简 HTML；规则、Wiki、详设、API/SQL 等 AI 装载文档保持 Markdown。

存量项目接入（已有代码）：`legacy-onboarding` 只读盘点 → 定边界 → as-is 约定 → 按 ROI 逆向 DB/API/架构/术语/Wiki → 零上下文复核 → 生效与漂移基线；不改老代码、不提交 git，规范见 [legacy_adoption_rule.md](./rule/legacy_adoption_rule.md)。

业务方案（按需）：`business-wiki` 建业务方案卡/拆卡/合并卡/补术语；卡未建或需重组时先于 `change-sync`；`change-sync` 回写目标为业务方案卡（详设按迭代归档冻结；PRD 为活文档，不由 `change-sync` 回写）。

PRD（按需）：`prd-writer` 产出面向用户的说明书（`doc/prd/`，HTML 单源、活文档）。**PRD 与 Wiki 是两套独立体系**：PRD 写用户可见行为（不写实现），Wiki 写实现与代码导航（不复述需求背景），互不回写。

页面验收（按需）：浏览器可观测面需求由 `page-acceptance-test` 承接——验收先行（无清单不验收），模式 A 设计清单、模式 B 按清单自动执行；跨服务/跨模块链路走 `e2e-test`，纯接口逻辑走 `test-runner`。

测试资产（按需）：PRD 确认后由 `test-design` 建立 `test/catalog` 用例目录；开发中每功能项跑 T0，发布前 `test-runner` 跑 T2；用例按 `TC-<LAYER>-<SCOPE>-<NNN>` 编号并挂 PRD `data-req` 锚点；报告落 `doc/测试报告/`，规范见 [test_rule.md](./rule/test_rule.md)。

## 5. AI 代理工作路径

当 AI 代理在本项目内工作时：

1. **读取本文件（AGENTS.md）** → 了解项目定位、文档分工、规则路径、约束
2. **读取服务级/域级 doc/** → 了解 API 契约、数据库设计、领域术语
3. **读取全局 rule/** → 了解开发规范、文档同步规则
4. **执行任务** → 修改代码、更新文档
5. **文档同步检查** → 按 [docs_sync_rule.md](./rule/docs_sync_rule.md) 对受影响文档做同步
6. **复盘（可选）** → 需求开发完成后用 `retrospective` 沉淀规则改进

## 6. 规则加载

开发规范位于 `rule/` 目录，由各 Skill 按需加载。技术栈声明在 `doc/技术架构设计.md`，AI 代理根据声明自动加载对应规则文档。业务方案文档体系的规范正文为 [rule/business_wiki_rule.md](./rule/business_wiki_rule.md)，PRD 体系为 [rule/prd_rule.md](./rule/prd_rule.md)，人读产物格式为 [rule/minimal_html_rule.md](./rule/minimal_html_rule.md)，存量项目接入为 [rule/legacy_adoption_rule.md](./rule/legacy_adoption_rule.md)，测试资产为 [rule/test_rule.md](./rule/test_rule.md)。

## 7. 全局约定

- 先查规则，再改代码。
- 不确定时先澄清，不猜测业务含义。
- 接口、数据库、页面、术语或架构发生变化时，按文档分工表同步到对应文档。
- 存量项目默认只读老代码：新代码遵循 `rule/`（to-be），老代码按 `doc/现存约定.md`（as-is），偏差登记 `doc/存量项目/例外登记.md`；`code-review` 只查本次改动。
- 测试先有目标：P0 功能块必须有 `TC-*` 或有效豁免；判定标准变更、删用例、降 P0 必须用户确认。
- 文档中图形化内容统一使用 Mermaid；**极简 HTML 产物例外**：流程用步骤条、表格或内联 SVG 表达，不引 Mermaid/CDN，保证单文件自包含。

