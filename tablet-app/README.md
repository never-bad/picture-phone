# tablet-app · 平板端 App

Android 平板 App（Kotlin 原生），装在老家的小米平板上。开发规范见 [../rule/android_rule.md](../rule/android_rule.md)。

## 职责

- **照片墙 UI**：全屏常亮展示家人照片/头像，零文字；多页网格 + 相册带 + 右上角断网红点
- **一键拨打**：点照片 → 跳转该联系人微信聊天页 → AccessibilityService 自动点「+」「视频通话」，直达通话画面
- **自动接听**：白名单来电 TTS 播报备注名两遍后自动点「接听」；免打扰时段完全静音；陌生来电不干预
- **配置同步**：60s 轮询拉取最新照片、联系人、布局、开关与远程指令（按版本号增量）
- **照片缓存**：`files/photos/` 本地副本按 etag 增量下载，断网照片墙/相册照常可用
- **保活锁定**：前台服务 + 开机自启 + HOME launcher 兼作专用机锁定，远程指令 restart_app/exit_lock/enter_lock

## 构建

```bash
# 依赖：JDK 17 + Android SDK（platform 34）
./gradlew assembleDebug     # 调试包（允许明文 http）
./gradlew test              # 纯逻辑单测（diff/免打扰/状态机/配置解析）
./gradlew lint              # 提交前必须无 error
```

服务端地址在首次启动的部署引导页填写（老人不触达），或 adb 启动 `keep.SetupActivity` 修改。

## 依赖

- 平板需登录家人微信，微信保持后台运行
- 微信升级导致节点失效时，只修补 [app/src/main/java/com/family/videotel/wechat/WeChatNodes.kt](app/src/main/java/com/family/videotel/wechat/WeChatNodes.kt)（唯一可修补点）
- 服务端 API 契约见 [../doc/apiDoc/vtel-api.md](../doc/apiDoc/vtel-api.md) device_0001..0003 与 media_0001

## 验证

自动化行为（拨打/接听）不做单测，走真机手动脚本：验收清单 `doc/验收测试/` 中 TC-UI-REQ-001..013 真机用例。
