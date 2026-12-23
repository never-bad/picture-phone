package com.family.videotel.wechat

/**
 * 微信节点描述表（规则 §6：唯一可修补点，微信升级只改此文件）。
 *
 * 维护约定：
 * - 优先用 viewId 匹配（精准），id 列表按版本从新到旧排列；
 * - id 失效时回退 text/contentDescription 匹配（文案匹配，跨版本稳）；
 * - 所有匹配都限定在微信包名 com.tencent.mm 内。
 *
 * 2026-12-23 真机校准（Redmi Pad SE / 微信 8.0.80 平板版 8.0.80.3220）：
 * - 前提：小米/HyperOS 需在 enabled_accessibility_services 中追加
 *   com.miui.accessibility/.enhance.tb.MiuiEnhanceTBService，否则微信对所有
 *   第三方无障碍服务返回空节点树（只加不删，保留本 App 的 AutomatorService）。
 * - 平板分栏：左会话/通讯录栏 + 右聊天栏为两个窗口，AutomatorService 已改为
 *   遍历 windows 收集所有微信窗口根，跨窗口查找节点。
 */
object WeChatNodes {

    const val PACKAGE = "com.tencent.mm"
    /** 微信主 Activity（显式 component 启动；MIUI/HyperOS 上 getLaunchIntentForPackage 的隐式 intent 会被静默拒） */
    const val LAUNCHER_ACTIVITY = "com.tencent.mm.ui.LauncherUI"

    /** 小米/HyperOS 隐藏的 TalkBack 增强服务：开启后微信才向无障碍开放节点树 */
    const val MIUI_ENHANCE_TB_SERVICE =
        "com.miui.accessibility/com.miui.accessibility.enhance.tb.MiuiEnhanceTBService"

    // ---------- 拨打流程 ----------

    /** 主界面搜索入口（左上角放大镜，左半栏）。真机 id=jha，desc='搜索' */
    val searchEntryViewIds = listOf(
        "com.tencent.mm:id/jha",
        "com.tencent.mm:id/search_menu_item",
    )
    const val SEARCH_ENTRY_TEXT = "搜索"

    /** 搜索页输入框（FTSMainUI，EditText，text='搜索本地或网络结果'） */
    const val SEARCH_INPUT_VIEW_ID = "com.tencent.mm:id/d98"
    val SEARCH_INPUT_HINTS = listOf("搜索本地或网络结果", "搜索", "微信搜索")

    /** 搜索结果里各条目的名称文本（联系人/群聊/小程序/聊天记录共用）；须精确匹配联系人名 */
    const val SEARCH_RESULT_NAME_ID = "com.tencent.mm:id/odf"

    /** 聊天页右下角「+」功能按钮（真机 id=bjz，desc='更多功能按钮，已折叠'） */
    val plusButtonViewIds = listOf(
        "com.tencent.mm:id/bjz",
        "com.tencent.mm:id/btz",
        "com.tencent.mm:id/add_btn",
    )
    val PLUS_CONTENT_DESCS = listOf("更多功能按钮，已折叠", "更多功能按钮，已展开", "添加功能")
    const val PLUS_CONTENT_DESC = "更多功能按钮，已折叠"

    /** 「+」弹出面板里的「视频通话」项（面板项共用 id=a12，靠文案精准匹配） */
    val videoCallViewIds = listOf(
        "com.tencent.mm:id/den",
    )
    const val VIDEO_CALL_TEXT = "视频通话"

    // ---------- 接听监测 ----------

    /** 来电界面接听按钮 */
    val answerButtonViewIds = listOf(
        "com.tencent.mm:id/l8x",
    )
    const val ANSWER_CONTENT_DESC = "接听"

    /** 来电界面挂断按钮（仅用于识别"这是来电界面"，不自动点击） */
    val hangupButtonViewIds = listOf(
        "com.tencent.mm:id/l8z",
    )
    const val HANGUP_CONTENT_DESC = "挂断"

    // ---------- 通话画面识别 ----------

    /** 通话中画面特征节点（挂断按钮 contentDescription） */
    const val IN_CALL_HANGUP_DESC = "挂断"
    val inCallHangupViewIds = listOf(
        "com.tencent.mm:id/cfl",
    )
}
