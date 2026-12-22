# 主题系统使用指南

本文档用于说明 `doc/UItype/` 下皮肤文档如何被前端项目使用。内容保持框架中性，适用于 React、Vue 或其他前端技术栈。

## 1. 定位

`doc/UItype/` 是视觉主题与皮肤方案目录，用于沉淀项目可选的视觉风格，包括：

- 色彩体系
- 字体与字号
- 间距与圆角
- 阴影与层级
- 布局与响应式
- 常见组件视觉规范
- 主题变量建议

皮肤文档只描述“视觉设计规则”，不绑定具体前端框架、UI 组件库或状态管理库。

## 2. 使用原则

1. 前端实现时，先选择或确认当前项目使用的皮肤文档。
2. React 项目按 `rule/react_rule.md` 落地皮肤。
3. Vue 项目按 `rule/vue_rule.md` 落地皮肤。
4. 其他技术栈应先补充对应规则文档，再按规则实现。
5. 优先使用 CSS 变量或设计 Token 承载主题，不在业务代码中硬编码颜色、间距、圆角和阴影。
6. UI 组件库相关配置只作为适配层处理，不应写入业务逻辑。

## 3. 推荐主题分层

```text
主题文档层：doc/UItype/*.md
  ↓ 描述视觉规范、设计 Token、组件视觉规则
主题配置层：frontend/src/themes/ 或项目约定目录
  ↓ 将文档中的色彩、字体、间距等转为代码配置
变量注入层：CSS Variables / Design Tokens / UI 组件库主题配置
  ↓ 向全局样式或组件库注入主题变量
业务组件层：pages / components
  ↓ 只消费语义化变量，不直接写死视觉值
```

## 4. 主题配置建议

每个主题建议包含以下字段，具体类型定义由前端技术栈规则决定：

```ts
export const theme = {
  key: 'default',
  name: '默认主题',
  description: '主题说明',
  colors: {
    primary: '#1677ff',
    primaryHover: '#4096ff',
    success: '#52c41a',
    warning: '#faad14',
    error: '#ff4d4f',
    info: '#1677ff',
    textPrimary: '#1f1f1f',
    textSecondary: '#666666',
    textTertiary: '#999999',
    textInverse: '#ffffff',
    bgPrimary: '#ffffff',
    bgSecondary: '#f5f7fa',
    bgTertiary: '#f0f2f5',
    border: '#d9d9d9',
    borderHover: '#bfbfbf'
  },
  typography: {
    fontFamily: 'system-ui, -apple-system, BlinkMacSystemFont, sans-serif',
    fontSizeBase: 14,
    lineHeight: 1.6,
    fontWeightNormal: 400,
    fontWeightStrong: 600
  },
  spacing: {
    xs: 4,
    sm: 8,
    md: 16,
    lg: 24,
    xl: 32,
    xxl: 48
  },
  radius: {
    xs: 2,
    sm: 4,
    md: 8,
    lg: 12,
    xl: 16,
    round: '50%'
  },
  shadow: {
    sm: '0 1px 3px rgba(0,0,0,0.12)',
    md: '0 4px 8px rgba(0,0,0,0.12)',
    lg: '0 8px 16px rgba(0,0,0,0.16)'
  },
  custom: {}
}
```

## 5. 推荐 CSS 变量

```css
:root {
  --color-primary: #1677ff;
  --color-primary-hover: #4096ff;
  --color-success: #52c41a;
  --color-warning: #faad14;
  --color-error: #ff4d4f;
  --color-info: #1677ff;

  --color-text-primary: #1f1f1f;
  --color-text-secondary: #666666;
  --color-text-tertiary: #999999;
  --color-text-inverse: #ffffff;

  --color-bg-primary: #ffffff;
  --color-bg-secondary: #f5f7fa;
  --color-bg-tertiary: #f0f2f5;
  --color-border: #d9d9d9;
  --color-border-hover: #bfbfbf;

  --typography-font-family: system-ui, -apple-system, BlinkMacSystemFont, sans-serif;
  --typography-font-size-base: 14px;
  --typography-line-height: 1.6;

  --spacing-xs: 4px;
  --spacing-sm: 8px;
  --spacing-md: 16px;
  --spacing-lg: 24px;
  --spacing-xl: 32px;
  --spacing-xxl: 48px;

  --radius-xs: 2px;
  --radius-sm: 4px;
  --radius-md: 8px;
  --radius-lg: 12px;
  --radius-xl: 16px;
  --radius-round: 50%;

  --shadow-sm: 0 1px 3px rgba(0,0,0,0.12);
  --shadow-md: 0 4px 8px rgba(0,0,0,0.12);
  --shadow-lg: 0 8px 16px rgba(0,0,0,0.16);
}
```

## 6. 在业务代码中使用主题

推荐使用语义化变量：

```scss
.card {
  color: var(--color-text-primary);
  background: var(--color-bg-primary);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-sm);
}
```

避免硬编码视觉值：

```scss
.card {
  color: #333333;
  background: #ffffff;
  border-radius: 8px;
}
```

## 7. UI 组件库适配

不同项目可能使用不同 UI 组件库。适配原则：

- Ant Design / Ant Design Vue：将主题 Token 映射到组件库 token 或 ConfigProvider。
- Element Plus：将主题 Token 映射到 CSS 变量或 SCSS 变量。
- Naive UI、Arco、Vuetify、MUI 等：按对应组件库主题机制映射。
- 不使用组件库时：直接通过全局 CSS 变量和基础组件实现。

皮肤文档不得强制指定组件库；组件库选择由项目技术栈和前端规则决定。

## 8. 主题切换建议

如项目需要动态切换主题，应遵循：

1. 主题状态由当前项目的状态管理方案维护。
2. 主题配置可持久化到本地存储，也可由用户配置或服务端返回。
3. 切换主题时统一更新根节点 CSS 变量或组件库主题配置。
4. 业务组件只消费语义化变量，不直接依赖某个主题名。

## 9. 新增皮肤文档规范

新增 `doc/UItype/DESIGN_<场景>_<风格>.md` 时，建议包含：

1. 视觉定位
2. 色彩体系
3. 字体体系
4. 间距与栅格
5. 圆角与阴影
6. 常见组件视觉规则
7. 响应式规则
8. CSS 变量或设计 Token 建议
9. 使用建议与禁用项

## 10. DoD

- [ ] 皮肤文档不绑定具体 React/Vue 实现。
- [ ] 主题变量命名语义化。
- [ ] 前端实现遵循对应技术栈 `rule/` 文档。
- [ ] 业务组件无硬编码颜色、间距、圆角、阴影。
- [ ] UI 组件库主题适配集中管理，不散落在业务代码中。
