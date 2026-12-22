---
name: "frontend-feature"
description: "通用前端功能开发 Skill。用于新增或修改页面、组件和交互，按项目规范同步 API 调用、国际化和文档。"
---

# Frontend Feature Skill

## 触发

- 用户说"写前端页面 / 新增页面 / 加 UI 交互 / 修改组件"。
- 已有详细设计、API 文档或 UI 原型，需要落地实现。
- 产品 Demo 已确认，需要进入正式前端实现。

## 权威依据（按需读取，不要复述）

通用依据（AGENTS.md、技术架构设计.md、领域术语.md）详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §1。本 Skill 追加：

- React 规范：[rule/react_rule.md](../../../rule/react_rule.md)
- Vue 规范：[rule/vue_rule.md](../../../rule/vue_rule.md)
- 详细设计：`doc/详细设计文档/`（若已存在）
- 接口契约：`doc/apiDoc/<module>-api.md`
- UI 风格：[doc/UItype/](../../../doc/UItype/)（若需要参考视觉风格）

## 执行流程

0. **前置确认**：Demo 与验收清单均已被用户确认；未确认时只做方案说明，不改代码。
1. **确认技术栈**：先确认当前项目使用 React、Vue 或其他前端技术栈，并读取对应规则文档。
2. **确认实现范围**：对齐详细设计、API 文档和 UI 原型。
3. **组织代码结构**：按对应规则文档创建或修改页面、组件、API、状态、路由和样式文件。
4. **API 调用**：按项目规则维护接口函数、请求参数、响应结构和错误处理。
5. **用户可见文本**：按项目规则处理国际化或统一文案管理。
6. **页面/组件实现**：遵循对应技术栈规范实现交互、状态和样式。
7. **状态处理**：补齐 loading、empty、error 和权限受限等通用状态。
8. **联调验证**：按项目命令执行 lint、类型检查、构建或本地运行验证。
9. **同步文档**：交互、流程或接口变化时同步对应文档。

## 推荐结构

前端目录、组件组织、路由、状态管理、样式和 API 调用方式均以对应技术栈的 rule/ 规范为准，本流程不重复。

## DoD

通用检查项详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §3。本 Skill 专项检查：

- [ ] 涉及页面/交互变更时，Demo 与验收清单已确认。
- [ ] 前端 lint、类型检查或构建按项目要求通过。
- [ ] 用户可见文本符合项目文案或国际化要求。
- [ ] loading / empty / error 等通用状态完整。
- [ ] 无调试残留和明显重复逻辑。

## 后续衔接

前端开发完成后进入 `code-review` → `test-runner`。接口未就绪时先完成 `api-design` 或 `backend-feature`。
