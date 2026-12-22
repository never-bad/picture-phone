# React 前端代码规范

## 1. 适用范围

适用于 React + TypeScript 前端项目。具体技术栈、组件库、状态管理、国际化是否启用，以项目根目录 `AGENTS.md` 为准。

## 2. 推荐结构

```text
web/
├── assets/          # 静态资源与全局样式
├── components/      # 通用组件
├── hooks/           # 自定义 Hooks
├── layouts/         # 布局组件
├── pages/           # 页面，按模块划分
├── router/          # 路由配置
├── services/        # API 服务
├── store/           # 状态管理
├── themes/          # 主题配置
├── types/           # 类型定义
├── utils/           # 工具函数
├── App.tsx
└── main.tsx
```

## 3. 组件与代码组织

- 使用函数组件和 Hooks。
- 组件名使用 PascalCase，普通文件使用 kebab-case。
- JSX 中避免复杂逻辑，列表渲染必须提供稳定 `key`。
- 代码顺序建议：导入、类型、常量、状态、副作用、事件、渲染。
- 自定义 Hook 使用 `use` 前缀。

## 4. TypeScript

- 对象类型优先使用 `interface`，联合/交叉类型使用 `type`。
- 禁止使用 `any`，确需使用时必须说明原因。
- 函数参数、返回值、API 入参和响应必须有明确类型。
- 类型导入使用 type-only import。

## 5. 样式

- 样式方案以项目约定为准，推荐 CSS Modules / SCSS / CSS Variables。
- 避免内联样式和全局污染。
- 组件样式应隔离，复杂结构可使用 BEM 命名。
- 主题相关颜色、间距、圆角、阴影优先使用 CSS 变量。

## 6. API 调用

- API 统一放在 `services/` 或项目约定目录。
- 按模块组织接口函数和类型。
- 统一配置请求/响应拦截器、认证 token、错误处理。
- 使用 async/await，避免在组件中散落请求细节。

## 7. API 响应类型

- API 响应类型集中定义在 `frontend/src/api/<mod>.ts`，不分散在页面或组件中。
- 页面使用的类型必须显式 import 或在当前文件定义，禁止引用未声明类型。
- 新增或修改 API 类型后，必须同步检查所有页面调用点。

## 8. 路由与状态

- 路由使用项目统一入口管理，页面建议懒加载。
- 路由名称、页面组件、模块目录保持一致。
- 状态管理方案以项目约定为准，按模块拆分 store。
- 页面必须处理 loading、empty、error、权限受限等通用状态。

## 9. 国际化（i18n，可选）

是否启用由 `AGENTS.md` 声明；未启用时本节仅作参考。

- 推荐使用 `react-i18next`。
- 目录建议：`src/i18n/index.ts`、`src/i18n/locales/<module>/{zh-CN,en-US}.json`。
- Key 使用层级结构 + 模块前缀，如 `common.save`、`user.profile.title`、`validation.email`。
- 禁止扁平化 key，如 `button_save`。
- 启用后，用户可见文本必须使用 `t()`，禁止硬编码。
- 翻译 key 变更时必须同步所有语言文件。
- 主入口需引入 `import './i18n'`。

## 10. 主题系统

- 视觉来源优先参考 `doc/UItype/` 和 `doc/UItype/THEME_GUIDE.md`。
- 主题配置建议放在 `themes/`，业务代码只消费语义化变量。
- UI 组件库主题适配集中管理，不散落在业务代码中。
- 暗黑模式需覆盖背景、文本、边框、交互态。
- 颜色对比度满足 WCAG 基本要求。

## 11. React 注意事项

- React 18 StrictMode 开发环境可能重复执行 `useEffect`。
- 初始化请求可使用 `useRef` 防重复；分页、筛选等动态请求应基于参数对比处理。
- `useMemo`、`useCallback`、`React.memo` 只在有明确收益时使用。
- 事件监听和副作用必须正确 cleanup。

## 12. 质量要求

- 使用 ESLint + Prettier，提交前通过 lint、类型检查和构建。
- 复杂逻辑添加必要注释，避免无意义注释。
- 禁止提交 `console.log`、临时代码、无用 mock。
- 字段名、接口结构与 API 文档和领域术语保持一致。
- 交互、流程、接口或字段变化时同步相关文档。
