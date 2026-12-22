---
name: "demo-page"
description: "页面 Demo 验证 Skill。基于脑洞风暴文档生成前端假数据 Demo，用于验证用户交互体验和界面设计，帮助用户在进入详细设计前感知 UX 问题。"
---

# Demo Page Skill

## 触发

- 用户说"页面 Demo / 原型页面 / 前端假数据验证 / 做个 Demo 看看"。
- 已有 `product-design` 输出的脑洞风暴文档，需要生成可交互页面验证 UX。
- 用户对脑洞风暴文档中的页面清单有疑问，需要实际界面感知交互流程。

## 权威依据（按需读取，不要复述）

通用依据（AGENTS.md、技术架构设计.md、领域术语.md）详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §1。本 Skill 追加：

- 默认 UI 风格：[doc/UItype/DESIGN_默认.md](../../../doc/UItype/DESIGN_默认.md)
- 可选 UI 风格目录：[doc/UItype/](../../../doc/UItype/)
- 主题指南：[doc/UItype/THEME_GUIDE.md](../../../doc/UItype/THEME_GUIDE.md)
- Vue 规范：[rule/vue_rule.md](../../../rule/vue_rule.md)
- React 规范：[rule/react_rule.md](../../../rule/react_rule.md)

## 执行流程

### Step 1：读取脑洞风暴文档

- 读取脑洞风暴文档，提取页面清单、核心角色、关键业务流程。
- 若无脑洞风暴文档，引导用户先调用 `product-design` 产出脑洞风暴文档后再进入本 Skill。

### Step 2：确认页面范围与交互重点

- 与用户确认哪些页面需要 Demo 验证（脑洞风暴文档中的页面清单可能包含暂不验证的页面）。
- 明确交互重点：表单流程、数据展示、步骤引导、权限控制等。
- 确认前端技术栈（默认 Vue，用户可指定 React）。

### Step 3：生成前端假数据 Demo

基于脑洞风暴文档的页面清单，逐页生成可运行的 Demo 页面：

- 生成前先查项目内既有 Demo 的目录、命名与形态；有既有约定则沿用，不另造一套；无约定时按项目 `AGENTS.md` 指定的 Demo 工位。
- 使用前端假数据，集中管理（`/mock/data.ts` 或类似位置）
- 至少覆盖默认 UI 风格和辅助 UI 风格，验证换肤兼容性
- 聚焦交互流程和页面流转，不过度关注细节样式
- 关键业务流程走通，非关键页面可占位（标注"待完善"）

### Step 3.1：Demo 必须一页一文件

- 目录：`doc/demo/<系统名>/v<版本>/`，入口 `index.html`，其余 `<页面>.html` 与页面清单一一对应。
- 公共样式与脚本放 `assets/style.css`、`assets/app.js`；单页 html 只放本页结构，**单页上限约 15KB**，超出拆页，不把多页塞进一个文件。
- 页面切换用真实链接（`href="data.html"`），**禁止**用一个 html 内的多个 `<section>` 冒充分页：单文件超过约 50KB 后修改易漏改、难核对，人和 AI 都会读不全。
- 侧栏、页头、导航每页复用同一份结构与同一套类名；页间不一致视为缺陷。
- 分享不合并单文件：把整个版本目录打包为 `<系统名>-demo-v<版本>.zip`，对方解压后双击 `index.html` 即可。

### Step 4：收集反馈

- 提示用户操作 Demo，感知交互体验
- 产出后必须停下，等待用户查看并给出反馈；未确认不得进入 `requirement-analysis` 或 `frontend-feature`
- 用户反馈按“目标 / 约束 / 建议”拆解；不把具体控件建议直接当需求。先判断要解决的问题，再给 1-2 个更优方案和取舍；用户确认后再改 Demo。
- 针对以下维度收集反馈：
  - 页面布局是否合理
  - 操作流程是否顺畅
  - 信息展示是否清晰
  - 是否有遗漏的页面或功能

### Step 5：迭代调整

根据用户反馈调整 Demo：

- 小调整：直接修改
- 新增页面：回到 Step 3 补充
- 业务流程变更：记录到脑洞风暴文档的待澄清问题清单，重新确认

## 默认策略

通用策略详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §2。本 Skill 专项策略：

- 未指定前端技术栈时默认 Vue，并参考 `rule/vue_rule.md`。
- 用户指定 React 时参考 `rule/react_rule.md`。
- 不修改脑洞风暴文档内容，仅记录 Demo 验证中发现的问题到待澄清清单。
- 不生成生产代码，Demo 仅用于验证，后续由 `frontend-feature` 重新开发。

## DoD

通用检查项详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §3。本 Skill 专项检查：

- [ ] 已读取脑洞风暴文档，确认页面清单和业务流程。
- [ ] 已生成前端假数据 Demo，覆盖核心页面和关键流程。
- [ ] Demo 按“一页一文件”组织：入口 `index.html`，公共资源在 `assets/`，单页 html ≤ 约 15KB。
- [ ] 已给出分享形态：整目录打包 `<系统名>-demo-v<版本>.zip`，未依赖单文件堆叠。
- [ ] 已支持默认 UI 风格和至少一种辅助 UI 风格。
- [ ] 已引导用户操作 Demo 并收集交互体验反馈。
- [ ] 已检查并沿用项目既有 Demo 形态；产出后已停下等待用户确认。
- [ ] 用户反馈已按“目标 / 约束 / 建议”拆解，未直接照搬控件建议。
- [ ] 已验证的结论已记录（或同步到脑洞风暴文档的待澄清清单）。

## 后续衔接

Demo 验证满意后：
- 新项目或重大版本 → 进入 `architecture-design`
- 普通增量需求 → 进入 `requirement-analysis`（产出详细设计；PRD 由 `prd-writer` 负责）