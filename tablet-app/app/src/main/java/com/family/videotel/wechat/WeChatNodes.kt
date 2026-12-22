package com.family.videotel.wechat

/**
 * 微信节点描述表（规则 §6：唯一可修补点，微信升级只改此文件）。
 *
 * 维护约定：
 * - 优先用 viewId 匹配（精准），id 列表按版本从新到旧排列；
 * - id 失效时回退 text/contentDescription 匹配（文案匹配，跨版本稳）；
 * - 所有匹配都限定在微信包名 com.tencent.mm 内。
 */
object WeChatNodes {

    const val PACKAGE = "com.tencent.mm"

    // ---------- 拨打流程 ----------

    /** 主界面搜索入口（右上角放大镜）。id 随版本变化大，以文案兜底 */
    val searchEntryViewIds = listOf(
        "com.tencent.mm:id/search_menu_item",
    )
    const val SEARCH_ENTRY_TEXT = "搜索"

    /** 搜索页输入框（搜索页点搜索入口后获得焦点的 EditText） */
    const val SEARCH_INPUT_VIEW_ID = "com.tencent.mm:id/search_input"
    /** 搜索输入框兜底 hint 文案 */
    val SEARCH_INPUT_HINTS = listOf("搜索", "微信搜索")

    /** 搜索结果列表项（联系人）：点击第一条含备注名的可点击节点 */
    const val SEARCH_RESULT_LIST_ID = "com.tencent.mm:id/rlv"

    /** 聊天页右下角「+」功能按钮 */
    val plusButtonViewIds = listOf(
        "com.tencent.mm:id/btz",
        "com.tencent.mm:id/add_btn",
    )
    const val PLUS_CONTENT_DESC = "添加功能"

    /** 「+」弹出面板里的「视频通话」项 */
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
