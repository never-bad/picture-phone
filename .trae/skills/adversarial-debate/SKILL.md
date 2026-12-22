---
name: adversarial-debate
description: 双角色对抗收敛辩论 Skill。以文件为黑板，编排设计方与审核方两个独立上下文子代理逐轮对抗论述脑洞风暴、PRD 或详细设计，靠议题台账判定收敛，最多 N 轮；无需用户裁决的修订由设计方直接落文档、审核方下一轮实证复核，全程只在结束时请人工终审一次未决项。用户说自动对抗辩论/多智能体辩论/辩到一致/无人值守挑刺/两个智能体互审时调用。只需一次性单轮红队评审用 adversarial-design-review，不要用本 Skill。
---

# Adversarial Debate Skill（双角色对抗收敛辩论）

让**两个独立上下文的智能体**（设计方 / 审核方）围绕同一份标的文档自动逐轮对抗，直到观点收敛或触顶，人工只在最后终审一次。职责边界：本 Skill 只做**需求与设计层的对抗收敛**，不改业务代码、不做代码规范审查（交 `code-review`）。

**核心机制**：会话本身当**裁判（referee）**，辩论目录当**共享黑板**。子代理无状态、彼此不共享记忆，一切状态由 `index.md` 的议题台账与回合令牌承载——因此协议与执行器解耦，日后换成外部脚本驱动也不改协议。

## 触发

- 用户说"自动对抗辩论 / 多智能体辩论 / 让两个智能体互相审 / 辩到一致为止 / 无人值守挑刺 / 对抗到收敛"。
- `plan-runner` 在阶段二关键产物（1.1 脑洞风暴、1.2 PRD、2.2 详细设计）完成后，按用户选择插入对抗评审任务（复杂需求推荐，简单需求不推荐）。
- 已有文档但希望**不由人工反复转告双方**、一次跑完拿到收敛结论。

## 前置确认（一次性问清，之后不再打扰）

用 AskUserQuestion 一次确认，答案写进 `index.md`，辩论过程中不得再向用户提问：

- **标的文档**：路径（脑洞风暴 / PRD / 详细设计 / 架构设计，可多份）。
- **角色归属**：默认「标的文档的产出方」= 设计方（可修订标的文档），另一方 = 审核方（只读）。
- **max_rounds**：默认 4（一轮 = 审核方论述 + 设计方回应）。
- **是否核查实现代码/demo**：给路径，审核方据此做「主张 vs 实证」对照。
- **executor**：默认 `single-session-referee`（本会话裁判循环）。`script-runner`（外部脚本交替调不同 CLI/模型以获得真模型异构）为**预留值，未实现**，被选用时告知用户并退回默认。

## 权威依据（按需读取，不复述）

通用依据见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §1。本 Skill 追加：

- 黑板协议与状态机：[reference/debate-protocol.md](./reference/debate-protocol.md)（目录结构、`index.md` 模板、回合与锁、每轮硬校验清单）
- 角色简报：[reference/role-briefs.md](./reference/role-briefs.md)（设计方 / 审核方可直接派发的 prompt 模板与只读白名单）
- 收敛与反退化：[reference/convergence.md](./reference/convergence.md)（收敛判据、触顶/僵局定义、final 模板、退化征兆处置）
- 审核方方法论权威（**不在本 Skill 重复**）：[../adversarial-design-review/reference/adversarial-lenses.md](../adversarial-design-review/reference/adversarial-lenses.md)
- 人读产物格式：[rule/minimal_html_rule.md](../../../rule/minimal_html_rule.md)（`final.html` 用极简 HTML）

## 执行流程

### Step 0：建黑板

按 [reference/debate-protocol.md](./reference/debate-protocol.md) 在 `doc/对抗评审文档/DEBATE-<YYYYMMDD>-<主题>/` 建目录，写 `index.md`：标的清单、角色、`round=0`、`turn=reviewer`、`状态=进行中`。

### Step 1：裁判循环（唯一需要反复做的动作）

`while 状态==进行中 and round<=max_rounds`：

1. 读 `index.md` 取 `turn`，按 [reference/role-briefs.md](./reference/role-briefs.md) 取对应角色简报，**用子代理（Task / Agent，general-purpose）**派发该轮；子代理只读白名单内文件，只写自己那一份轮次论述。
2. 子代理返回后，裁判按 [reference/debate-protocol.md](./reference/debate-protocol.md) §5 **每轮硬校验清单**逐条校验；不合格**最多重派一次**，仍不合格按 §5 处置（记违规，不无限重试）。
3. 校验通过 → 裁判把子代理的「台账变更建议」落盘到 `index.md`（**只有裁判写 index.md**，保证单写者），推进 `turn`/`round`，写轮次日志。
4. 按 [reference/convergence.md](./reference/convergence.md) 判定：收敛一致 / 继续 / 触顶未决 / 僵局终止。

**自动修订与二次复核**（本 Skill 的核心效率来源）：

- 设计方在其回合内**直接修订标的文档**（仅限与 `ACCEPTED` 议题对应的段落），无需用户仲裁。
- 审核方下一轮必须**实读改动段落**做实证核对，填写「已核对通过 / 未解决（理由 + 证据）」。
- 只有 **B 类**（业务口径、权限模型、范围增减、验收标准等无法靠推理判定）才进入最终未决清单，交用户一次性裁决。

### Step 2：生成 final.html

无论收敛还是触顶，都按 [rule/minimal_html_rule.md](../../../rule/minimal_html_rule.md) 写 `final.html`：已达成的标的文档修订清单、未决议题（含双方最终立场与证据）、遗留风险、建议下一步。模板见 [reference/convergence.md](./reference/convergence.md) §5。

### Step 3：人工终审（唯一介入点）

停下，向用户汇报：状态、轮数、议题关闭率、未决清单。**用户裁决后**：

- 通过 → `状态=已完结`，交回上游流程（`plan-runner` 下一任务或 `api-design` / `database-design`）。
- 要求再辩 → 用户给一句裁决意见写入台账作为新证据，`round` 续跑。
- 用户直接裁决未决项 → 设计方按其结论补一次标的文档修订，记入 `final.html`。

### 例外停手（不等轮次跑完即向用户求助）

- 议题涉及**业务口径裁决**（术语定义、权限模型、租户策略），非推理可判定。
- 标的文档缺失、不可读，或两份标的互相矛盾且无法判断哪份为准。
- 需要真·模型异构或跨产品执行（本 Skill 只做单会话裁判，见前置确认 `executor`）。

## 默认策略

通用策略见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §2。本 Skill 专项：

- **单写者原则**：轮次论述由该轮角色写，`index.md` 只由裁判写。任何角色不得越权改写对方论述或标的文档（设计方除外，且只改标的文档）。
- **能一致就当场改**：审核方指出、设计方认同的问题，直接改标的文档并进入下一轮复核，不攒到终审。
- **熵必须下降**：每轮 OPEN 议题数不得净增；新增议题必须附带上一轮不存在的新证据。规则见 [reference/convergence.md](./reference/convergence.md) §3。
- **证据强制**：每条主张/盲区/反驳必须带文档章节号或 `文件:行`；无证据的主张不得进台账（遵循 skill_common_rule §2 结论取证）。
- **上下文节流**：第 3 轮起子代理只读 `index.md` + 标的文档 + **上一轮**论述，不灌全量历史。
- **不改方法论**：审核方的透镜、分级、配额引用 adversarial-design-review 的 reference，本 Skill 不复制一份。
- **同模型局限显式声明**：单人会话下双方为同模型不同上下文，属**行为异构非模型异构**；`final.html` 必须写一行"本轮未获得模型多样性，同源盲区可能共同漏检"。
- **产物分工**：`index.md`、`R*.md` 是过程档案，保持 Markdown；`final.html` 是给人看的结论，用极简 HTML。

## DoD

通用检查项见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §3。本 Skill 专项：

- [ ] 前置确认一次性完成，`index.md` 字段齐全（标的/角色/max_rounds/turn/executor）。
- [ ] 每轮论述文件存在、篇幅合规、通过 §5 硬校验清单，且轮次日志已记录校验结论。
- [ ] 台账每条议题都有严重度、证据、验收条件与状态；无「纯修辞认同」条目。
- [ ] 设计方所有 `ACCEPTED` 议题都给出标的文档修订位置，并经审核方下一轮实证核对。
- [ ] 结束时状态为「收敛一致 / 触顶未决 / 僵局终止」三者之一，且已生成 `final.html`。
- [ ] 全程除终审外未向用户提问；无需裁决的修订均已在辩论内完成，未决清单仅在终审时一次呈报。
- [ ] `final.html` 已声明模型同源性局限与遗留 DEFERRED 风险，且按极简 HTML 规范生成。
- [ ] 目录与命名符合 guide.md §10.3（`DEBATE-<YYYYMMDD>-<主题>/` 时间戳到日已在该表登记为例外）。

## 后续衔接

- 收敛一致 → 回 `plan-runner` 下一任务；无计划上下文时进 `api-design` / `database-design` / `requirement-analysis`。
- 触顶未决 / 僵局终止 → 人工裁决未决项后重开一轮，或降级为 `adversarial-design-review` 单轮评审留档。
- 需要真·模型异构 → 补 `script-runner` 执行器（协议不变，仅换裁判）。