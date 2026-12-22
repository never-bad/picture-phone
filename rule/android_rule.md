# Android 平板 App 代码规范（Kotlin）

> 适用于 `tablet-app/`（亲情视频电话平板 App）。技术架构见 [doc/技术架构设计.md](../doc/技术架构设计.md)，微信自动化详设见 [doc/详细设计文档/20261221162112-亲情视频电话-详细设计.md](../doc/详细设计文档/20261221162112-亲情视频电话-详细设计.md)。

## 1. 技术栈
- Kotlin 1.9+，minSdk 28（Android 9），targetSdk 34
- 不引入跨端框架；UI 用原生 View 体系（照片墙静态布局，无需 Compose）
- 网络：Retrofit + OkHttp（仅两个端点：拉配置、上报）
- JSON：kotlinx.serialization（配置 JSON 与 layout schema 解析）
- 图片：Coil（本地缓存加载，二级缓存交给 App 自建 photo_cache 目录）
- 构建与依赖：Gradle（Kotlin DSL），版本号集中到 `gradle/libs.versions.toml`

## 2. 项目结构
```
tablet-app/
├── app/src/main/
│   ├── java/com/family/videotel/
│   │   ├── MainActivity.kt           # 照片墙 Activity（兼 HOME launcher）
│   │   ├── ui/                       # 照片墙、相册翻看、断网图标
│   │   ├── wechat/                   # 微信自动化
│   │   │   ├── CallEngine.kt         # 拨打状态机
│   │   │   ├── AnswerMonitor.kt      # 来电监测与自动接听
│   │   │   ├── NodeMatcher.kt        # 节点匹配执行器
│   │   │   └── WeChatNodes.kt        # 节点描述表（唯一可修补点）
│   │   ├── sync/                     # 配置同步器、photo_cache 管理
│   │   ├── data/                     # 本地存储（device_id、白名单缓存、事件日志）
│   │   ├── keep/                     # 前台服务、开机自启、保活引导
│   │   └── util/
│   ├── assets/                       # 无
│   └── AndroidManifest.xml
├── build.gradle.kts
└── settings.gradle.kts
```

## 3. 代码风格
- **命名**：类名 PascalCase；函数/变量 camelCase，如 `startQuickCall()`；常量 UPPER_SNAKE_CASE；资源文件小写下划线，如 `activity_photo_wall.xml`、`ic_call_badge.xml`
- 4 空格缩进；单函数不超过 60 行，超过拆私有函数
- 注释与字符串用中文；类与公开函数必须有 KDoc
- 禁止在代码里硬编码微信包名/控件 ID——一律引用 `WeChatNodes`（见 §6）

## 4. Android 组件约定
- 照片墙 Activity：`launchMode="singleTask"`，窗口加 `FLAG_KEEP_SCREEN_ON`，兼作 HOME launcher（kiosk 锁定，见详设 §7.4）
- 返回键/任务键拦截集中在 MainActivity 的 `onBackPressedDispatcher` 回调 + launcher 兜底，不散落到子页面
- 前台服务 `KeepAliveService`：`START_STICKY`，仅持有常驻通知，不做业务
- 无障碍服务 `AutomatorService`：manifest 里 `accessibilityservice` 配置 `canRetrieveWindowContent=true`，`feedbackType=GENERIC`，监听包名过滤只留微信

## 5. UI 规范（老人端）
- 照片墙与相册带零文字：任何 `TextView`/toast 都不得出现在老人界面；提示一律用图形（角标、断网点、变灰）
- 照片渲染数据源只有 `photo_layout` JSON（见详设 §7.5），UI 层禁止自行从联系人推导布局
- 交互目标尺寸 ≥ 96dp（老人误触容差）；点照片后立即进入拨打状态并锁住其他点击

## 6. 微信自动化（核心约束）
- **节点描述表唯一**：微信包名、Activity 名、viewId、text 全部集中在 `WeChatNodes.kt` 一个对象里；微信升级只改此文件
- 状态机只有一处实例（CallEngine），拨打期间全局互斥；每步超时 5s，失败统一走"回照片墙 + 照片变灰 10s + 上报 call_event"
- 自动接听仅匹配白名单备注名（本地缓存白名单，来自配置同步）；非白名单来电不做任何无障碍动作
- 来电播报用系统 `TextToSpeech`（离线），仅对白名单来电播报「{备注名}来电话了」；TTS 初始化失败静默降级，不重试弹窗
- 免打扰时段判断只用平板本地时间与配置的 dnd 窗口比较（可跨天）；命中时铃声音量临时置 0 并跳过播报与自动接听，时段结束或配置变更后立即恢复音量；免打扰优先级高于播报与自动接听
- 免提用 `AudioManager.setSpeakerphoneOn(true)`，且仅在视频接通事件后调用
- 所有对微信的点击用 `AccessibilityNodeInfo.performAction` + `recycle` 语义（或 `dispatchGesture`），禁止 root/shell 方案

## 7. 网络与同步
- 轮询间隔 60s（`WorkManager` 周期任务 + 网络恢复时的立即触发双通道）
- 配置拉取按详设 §7.6：版本相同不落库；照片按 etag 增量下载到 `files/photos/`；同步与下载失败静默重试，不弹任何提示
- 指令领取后先完成配置生效，再执行 `restart_app/exit_lock/enter_lock`；执行结果与 call_event 经 `/device/{id}/report` 上报
- device_id 首次生成后存 SharedPreferences，永不重新生成

## 8. 数据存储
- 本地只存：device_id、最近一次配置 JSON 快照、photo_cache 文件、白名单、事件日志（滚动保留最近 200 条）
- 禁止本地数据库（Room）——配置真相在服务端，本地只做缓存
- 照片文件名以服务端 file_name 为准，本地不做重命名

## 9. 日志与异常
- 统一 `AppLog`（封装 Logcat + 内存环形缓冲）；call_event、sync 结果、无障碍异常必须记录
- 任何异常不允许导致 App 退出：主线程异常捕获后回照片墙空闲态
- 允许调试用 toast/日志开关，release 构建必须关闭（BuildConfig.DEBUG 判断）

## 10. 测试规范
- 纯逻辑层（layout 解析、增量 diff、白名单匹配、状态机转移）用 JUnit 单测，覆盖率 ≥ 80%
- 无障碍自动化行为不做单测，走真机手动脚本（见详设 §9，TC-MANUAL-*）
- 提交前必须：`./gradlew lint` 无 error + 单测全绿

## 11. 安全规范
- release 构建 minifyEnabled（R8），禁止导出非必要组件；`/device/*` 无口令是既定设计，device_id 不写入任何日志
- 网络明文 http 仅限 debug 构建允许（`networkSecurityConfig` 区分）；上云后切 https
- 不申请多余权限：无短信、无通讯录、无定位；存储只限 App 私有目录
