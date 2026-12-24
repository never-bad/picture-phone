package com.family.videotel.wechat

/**
 * 一键拨打有限状态机（详设 §7.1）：状态转移纯逻辑，JUnit 覆盖。
 * 节点匹配与点击执行在 NodeMatcher/AutomatorService，本类只回答"下一步做什么"。
 */
class CallStateMachine {

    enum class State {
        IDLE,          // 空闲
        OPENING,       // 已点照片，正在拉起微信
        SEARCHING,     // 已点搜索框，正在注入备注名
        PICKING,       // 已注入，正在点第一条搜索结果
        PRESSING_PLUS, // 已进聊天页，正在点「+」
        CHOOSING_VIDEO,// 弹出面板已开，正在点「视频通话」
        RINGING,       // 已点出视频通话，等待对方接通/挂断
    }

    enum class Event {
        START,          // 点电话照片
        WECHAT_OPENED,  // 微信主界面出现
        SEARCH_BOX_FOUND,   // 搜索框就绪
        TEXT_SET,       // 备注名已注入
        RESULT_FOUND,   // 搜索结果出现
        ENTERED_CHAT,   // 进入聊天页
        PLUS_FOUND,     // 「+」按钮出现
        PANEL_OPENED,   // 「+」面板展开
        VIDEO_BUTTON_FOUND, // 「视频通话」项出现
        CALL_GONE,      // 通话界面消失（挂断/超时/失败）
        STEP_TIMEOUT,   // 任一步 5s 超时（详设 §7.1）
        OVERALL_TIMEOUT,// 整体超时兜底
        CANCELLED,      // 引擎被重置（新拨打/进程恢复）
    }

    /** 每个状态对应的等待事件；不在表内的事件在当前状态被忽略 */
    val expected: Map<State, Set<Event>> = mapOf(
        State.IDLE to setOf(Event.START),
        // ENTERED_CHAT 在 OPENING 也合法：快速通道（最近列表直达）跳过搜索环节
        State.OPENING to setOf(Event.WECHAT_OPENED, Event.ENTERED_CHAT, Event.STEP_TIMEOUT, Event.OVERALL_TIMEOUT, Event.CANCELLED),
        State.SEARCHING to setOf(Event.SEARCH_BOX_FOUND, Event.TEXT_SET, Event.RESULT_FOUND, Event.STEP_TIMEOUT, Event.OVERALL_TIMEOUT, Event.CANCELLED),
        State.PICKING to setOf(Event.ENTERED_CHAT, Event.STEP_TIMEOUT, Event.OVERALL_TIMEOUT, Event.CANCELLED),
        State.PRESSING_PLUS to setOf(Event.PLUS_FOUND, Event.PANEL_OPENED, Event.STEP_TIMEOUT, Event.OVERALL_TIMEOUT, Event.CANCELLED),
        State.CHOOSING_VIDEO to setOf(Event.VIDEO_BUTTON_FOUND, Event.STEP_TIMEOUT, Event.OVERALL_TIMEOUT, Event.CANCELLED),
        State.RINGING to setOf(Event.CALL_GONE, Event.STEP_TIMEOUT, Event.OVERALL_TIMEOUT, Event.CANCELLED),
    )

    var state: State = State.IDLE
        private set

    /** 是否处于拨打过程（非 IDLE 且未进入 RINGING 结束判定） */
    val isActive: Boolean get() = state != State.IDLE

    fun start(): State {
        state = State.OPENING
        return state
    }

    /**
     * 处理事件并转移状态。
     * @return 转移后状态；事件与当前状态不匹配时返回 null（调用方忽略该事件）
     */
    fun handle(event: Event): State? {
        val allowed = expected[state] ?: emptySet()
        if (event !in allowed) return null
        state = when (event) {
            Event.START -> State.OPENING
            Event.WECHAT_OPENED -> State.SEARCHING
            Event.SEARCH_BOX_FOUND, Event.TEXT_SET -> State.SEARCHING
            Event.RESULT_FOUND -> State.PICKING
            // 点击搜索结果直接落到聊天页
            Event.ENTERED_CHAT -> State.PRESSING_PLUS
            Event.PLUS_FOUND -> State.PRESSING_PLUS
            Event.PANEL_OPENED -> State.CHOOSING_VIDEO
            Event.VIDEO_BUTTON_FOUND -> State.RINGING
            Event.CALL_GONE, Event.STEP_TIMEOUT, Event.OVERALL_TIMEOUT, Event.CANCELLED -> State.IDLE
        }
        return state
    }

    /** 失败终态：任一步超时直接回照片墙变灰（详设 §7.1 失败路径） */
    fun isFailure(event: Event): Boolean =
        event == Event.STEP_TIMEOUT || event == Event.OVERALL_TIMEOUT

    /** 工作流引擎模式：剧本步骤跑完直接进入 RINGING 监测（绕过状态转移表，引擎已保证顺序合法） */
    fun jumpToRing() {
        state = State.RINGING
    }

    fun reset() {
        state = State.IDLE
    }
}
