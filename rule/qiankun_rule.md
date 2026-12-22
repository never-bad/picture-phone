# Qiankun 微前端编码规范

## 1. 适用范围

适用于大型项目中基于 Qiankun 的微前端架构开发。主框架和子应用无论使用 Vue 还是 React，都必须遵循本规范。

具体技术栈（Vue / React）、组件库、构建工具等以各子应用所在域目录的 `AGENTS.md` 为准。

## 2. 架构角色

| 角色 | 说明 | 目录位置 | 技术栈 |
|------|------|----------|--------|
| 主框架（Shell） | 统一门户容器，提供登录/用户/菜单/权限，组合子应用 | domains/app-main/frontend/ | 由架构设计阶段确定（Vue/React） |
| 子应用（Sub-App） | 独立业务功能单元，被主框架按需加载 | domains/{domain}/frontend/ | 由架构设计阶段确定（Vue/React） |

- 一个项目有且只有一个主框架
- 子应用按需动态注册到主框架，不应全部硬编码在主框架代码中

## 3. 主框架规范

### 3.1 项目结构

```
domains/app-main/frontend/
├── public/
│   └── index.html               # 主框架 HTML 入口
├── src/
│   ├── main.{ts,js}             # 应用入口
│   ├── App.{vue,tsx}            # 根组件
│   ├── router/
│   │   ├── index.{ts,js}        # 主框架路由
│   │   └── micro-apps.ts        # 子应用路由注册表（动态加载）
│   ├── store/                   # 全局状态管理
│   │   ├── user.ts              # 用户/认证状态
│   │   ├── app.ts               # 子应用注册表状态
│   │   └── permission.ts        # 权限状态
│   ├── layouts/                 # 全局布局组件
│   │   ├── Sidebar.{vue,tsx}
│   │   ├── Navbar.{vue,tsx}
│   │   └── Content.{vue,tsx}    # 子应用挂载容器
│   ├── views/                   # 主框架内置页面（静态）
│   │   ├── login/               # 登录页
│   │   ├── user/                # 用户管理
│   │   ├── role/                # 角色管理
│   │   └── menu/                # 菜单管理
│   ├── micro/                   # Qiankun 微前端管理
│   │   ├── register.ts          # 子应用注册（registerMicroApps）
│   │   ├── global-state.ts      # 全局状态（initGlobalState）
│   │   ├── loader.{vue,tsx}     # 加载中/错误组件
│   │   └── utils.ts             # 工具函数
│   ├── services/                # API 服务
│   ├── components/              # 通用组件
│   └── utils/                   # 工具函数
├── package.json
└── vite.config.{ts,js}          # 或 vue.config.js / craco.config.js
```

### 3.2 主框架内置功能

主框架必须内置以下公共功能，不允许子应用重复实现：

| 功能模块 | 说明 |
|----------|------|
| 登录/登出 | 统一的登录页面和认证流程 |
| 用户管理 | 用户列表、新增、编辑、禁用、重置密码 |
| 角色管理 | 角色列表、权限分配 |
| 菜单管理 | 动态菜单树配置，含子应用入口菜单项 |
| 全局 Layout | 侧边栏、顶栏、多 Tab 页签、面包屑 |
| 子应用注册中心 | 维护子应用列表，支持运行时动态注册 |

### 3.3 子应用动态注册

- 子应用注册表建议存储在数据库或配置中心，主框架启动时拉取
- 注册表字段：`appName`、`entry`（入口 URL）、`activeRule`（路由规则）、`container`（挂载节点 ID）、`props`（自定义参数）
- 主框架根据用户角色和权限，动态计算当前用户可访问的子应用列表
- 未授权的子应用不应注册和加载

### 3.4 Qiankun 配置要点

```typescript
// micro/register.ts 示例
import { registerMicroApps, start } from 'qiankun';

// fetchAppList 从后端获取子应用注册表
registerMicroApps(appList, {
  beforeLoad: [async (app) => { /* 加载前逻辑 */ }],
  beforeMount: [async (app) => { /* 挂载前逻辑 */ }],
  afterUnmount: [async (app) => { /* 卸载后清理 */ }],
});

start({
  sandbox: { experimentalStyleIsolation: true },  // 样式隔离
  prefetch: 'all',                                  // 预加载策略
});
```

## 4. 子应用规范

### 4.1 项目结构调整

子应用在保持原有 `vue_rule.md` 或 `react_rule.md` 推荐结构的基础上，增加微前端适配层：

```
domains/{domain}/frontend/
├── src/
│   ├── main.{ts,js}                  # 独立运行入口
│   ├── micro-entry.{ts,js}           # Qiankun 生命周期入口（嵌入运行）
│   ├── public-path.ts                # 运行时 publicPath 动态设置
│   └── ...
├── package.json
└── vite.config.{ts,js}
```

### 4.2 Qiankun 生命周期

子应用必须暴露以下生命周期钩子：

```typescript
// micro-entry.ts
let router: Router;
let app: VueApp | ReactApp;

export async function bootstrap() {
  // 初始化一次，如获取全局配置
}

export async function mount(props: QiankunProps) {
  const { container, globalState, onGlobalStateChange } = props;

  // 使用 container 下的 DOM 节点挂载，避免 DOM 冲突
  // 使用 globalState 中的用户信息初始化应用状态
  app = createApp(App);
  app.use(router);
  app.mount(container ? container.querySelector('#app') : '#app');
}

export async function unmount() {
  // 销毁应用实例，清理副作用
  app?.unmount();
  app = null;
  router = null;
}
```

### 4.3 独立运行 vs 嵌入运行

- `main.ts`：独立运行入口（`createApp` → `mount('#app')`），用于开发调试
- `micro-entry.ts`：Qiankun 生命周期入口，生产环境下由主框架加载
- 通过环境变量 `__QIAN_KUN__` 或 `window.__POWERED_BY_QIANKUN__` 区分运行模式

```typescript
// main.ts
let app: VueApp;

if (!window.__POWERED_BY_QIANKUN__) {
  // 独立运行
  render({ container: null });
}

export async function mount(props) {
  render(props);
}
```

### 4.4 路由配置

- 子应用路由必须带业务前缀，避免与主框架或其他子应用冲突
- 使用 `activeRule` 作为基础路径

```typescript
// 子应用路由示例（Vue Router）
const router = createRouter({
  history: createWebHistory(window.__POWERED_BY_QIANKUN__ ? '/dev/' : '/'),
  routes: [
    { path: '/device/list', component: DeviceList },
    { path: '/device/detail/:id', component: DeviceDetail },
  ],
});
```

### 4.5 公共依赖

- 子应用应将公共依赖（Vue/React、UI 组件库）标记为 `externals`，避免重复加载
- 在主框架的 HTML 中通过 CDN 统一加载公共依赖
- 依赖版本必须在所有子应用中保持一致

## 5. 应用间通信

### 5.1 通信方式

使用 Qiankun 官方提供的 `initGlobalState` + `onGlobalStateChange` 机制，禁止使用 localStorage、URL 参数等非官方方式传递状态。

### 5.2 全局状态定义

```typescript
// micro/global-state.ts（主框架）
import { initGlobalState } from 'qiankun';

const initialState = {
  user: null,           // 当前用户信息
  token: '',            // 认证 Token
  permissions: [],      // 权限列表
  theme: 'light',       // 主题
  locale: 'zh-CN',      // 语言
};

const actions = initGlobalState(initialState);

export default actions;
```

### 5.3 状态变更规则

- 主框架是唯一可修改全局状态的角色
- 子应用只能读取和监听状态变化
- 子应用如需触发状态变更，通过主框架提供的 action 方法或调用后端 API 后由主框架同步

```typescript
// 子应用监听状态变化
export async function mount(props) {
  props.onGlobalStateChange((state, prev) => {
    console.log('global state changed:', state);
    // 更新本地状态
  }, true);  // true 表示立即执行一次
}
```

## 6. 样式隔离

### 6.1 策略选择

| 方案 | 适用场景 | 说明 |
|------|----------|------|
| `experimentalStyleIsolation` | 默认推荐 | Qiankun 内置的 Shadow DOM 样式隔离，简单有效 |
| CSS Modules / Scoped | 所有子应用 | 子应用自身通过构建工具确保样式作用域 |
| CSS 前缀约定 | 无 Shadow DOM 支持时 | 所有 CSS 类名加子应用短码前缀，如 `.dev-device-list` |

### 6.2 全局样式覆盖

- 主框架的全局样式（如重置样式、字体、CSS 变量）在子应用中也应生效
- 子应用应使用主框架下发的 CSS 变量，不要自行定义主题色等全局样式
- 主框架的 UI 组件库样式通过 CDN 共享，子应用不重复加载

## 7. 构建与部署

### 7.1 构建配置

- 子应用必须采用 `umd` 格式打包，Qiankun 通过 `window` 上的全局变量获取生命周期
- 子应用的 `publicPath` 必须动态设置为部署地址，支持运行时配置

```typescript
// public-path.ts（子应用）
if (window.__POWERED_BY_QIANKUN__) {
  // eslint-disable-next-line no-undef
  __webpack_public_path__ = window.__INJECTED_PUBLIC_PATH_BY_QIANKUN__;
}
```

```javascript
// vite.config.ts（子应用）
export default defineConfig({
  build: {
    target: 'es2015',
    lib: {
      name: 'deviceApp',
      formats: ['umd'],
    },
    rollupOptions: {
      external: ['vue', 'vue-router'],
    },
  },
});
```

### 7.2 部署目录

```text
# 主框架部署
/var/www/app-main/
├── index.html
├── assets/
└── ...

# 子应用独立部署（以 mid-device 为例）
/var/www/sub-apps/device/
├── index.html
├── assets/
└── ...
```

### 7.3 Nginx / 网关路由配置

```
# 网关路由配置（参考 java-gateway-rule.md）
# /main/*           → 主框架静态资源
# /dev/*            → 子应用 mid-device 静态资源
# /mine/*           → 子应用 mid-mine 静态资源
# /traffic/*        → 子应用 mid-traffic 静态资源
# /api/device/*     → mid-device 后端 API
# /api/mine/*       → mid-mine 后端 API
```

## 8. 开发规范

### 8.1 跨应用跳转

- 跨子应用页面跳转使用主框架的路由实例，通过全局状态下发路由方法
- 子应用不应直接操作 `window.location` 或 `history.pushState` 跳转到其他子应用

### 8.2 错误边界

- 主框架应为每个子应用挂载点提供错误边界组件
- 子应用加载失败时应显示友好提示，不影响主框架和其他子应用正常运行
- 子应用运行时崩溃不应影响主框架页面

### 8.3 性能优化

- 主框架通过 `start({ prefetch: 'all' })` 在主应用加载后预加载所有子应用
- 可根据用户场景配置 `prefetch` 策略：
  - `'all'`：主应用 load 完成后预加载所有子应用
  - `'singleton'`：仅预加载第一个匹配的子应用
  - 自定义：通过 `prefetch` 的字符串数组指定

### 8.4 质量要求

- 子应用必须通过独立运行时的 lint、类型检查和构建
- 子应用必须在主框架中加载并验证功能正常
- 子应用生命周期中注册的定时器、事件监听必须在 `unmount` 时清理
- 禁止在子应用中使用 `document.title` 等全局操作（应通过主框架统一管理）
- 接口变更、状态变更时同步相关文档