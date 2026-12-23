package com.family.videotel

import com.family.videotel.wechat.CallStateMachine
import com.family.videotel.wechat.CallStateMachine.Event
import com.family.videotel.wechat.CallStateMachine.State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 拨打状态机转移（详设 §7.1） */
class CallStateMachineTest {

    @Test
    fun `完整成功路径`() {
        val fsm = CallStateMachine()
        assertEquals(State.OPENING, fsm.start())
        assertEquals(State.SEARCHING, fsm.handle(Event.WECHAT_OPENED))
        assertEquals(State.SEARCHING, fsm.handle(Event.TEXT_SET))
        assertEquals(State.PICKING, fsm.handle(Event.RESULT_FOUND))
        assertEquals(State.PRESSING_PLUS, fsm.handle(Event.ENTERED_CHAT))
        assertEquals(State.CHOOSING_VIDEO, fsm.handle(Event.PANEL_OPENED))
        assertEquals(State.RINGING, fsm.handle(Event.VIDEO_BUTTON_FOUND))
        assertTrue(fsm.isActive)
    }

    @Test
    fun `通话结束回 IDLE`() {
        val fsm = CallStateMachine()
        fsm.start()
        fsm.handle(Event.WECHAT_OPENED)
        fsm.handle(Event.TEXT_SET)
        fsm.handle(Event.RESULT_FOUND)
        fsm.handle(Event.ENTERED_CHAT)
        fsm.handle(Event.PANEL_OPENED)
        fsm.handle(Event.VIDEO_BUTTON_FOUND)
        assertEquals(State.IDLE, fsm.handle(Event.CALL_GONE))
        assertFalse(fsm.isActive)
    }

    @Test
    fun `任一步超时直接回 IDLE`() {
        val fsm = CallStateMachine()
        fsm.start()
        assertEquals(State.IDLE, fsm.handle(Event.STEP_TIMEOUT))
    }

    @Test
    fun `快速通道从 OPENING 直达聊天页`() {
        val fsm = CallStateMachine()
        fsm.start()
        // 最近列表命中联系人，跳过搜索环节
        assertEquals(State.PRESSING_PLUS, fsm.handle(Event.ENTERED_CHAT))
        assertEquals(State.CHOOSING_VIDEO, fsm.handle(Event.PANEL_OPENED))
        assertEquals(State.RINGING, fsm.handle(Event.VIDEO_BUTTON_FOUND))
        assertTrue(fsm.isActive)
    }

    @Test
    fun `不匹配的事件被忽略`() {
        val fsm = CallStateMachine()
        fsm.start()
        assertNull(fsm.handle(Event.VIDEO_BUTTON_FOUND))
        assertEquals(State.OPENING, fsm.state)
    }

    @Test
    fun `超时是失败终态`() {
        assertTrue(CallStateMachine().apply { start() }.isFailure(Event.STEP_TIMEOUT))
        assertTrue(CallStateMachine().apply { start() }.isFailure(Event.OVERALL_TIMEOUT))
        assertFalse(CallStateMachine().apply { start() }.isFailure(Event.WECHAT_OPENED))
    }

    @Test
    fun `每一步的期望事件表覆盖超时与取消`() {
        val fsm = CallStateMachine()
        for (state in listOf(
            State.OPENING, State.SEARCHING, State.PICKING,
            State.PRESSING_PLUS, State.CHOOSING_VIDEO, State.RINGING
        )) {
            fsm.reset()
            // 通过合法路径或直接断言期望表
            val expected = fsm.expected.getValue(state)
            assertTrue("状态 $state 应监听超时", Event.STEP_TIMEOUT in expected)
            assertTrue("状态 $state 应监听取消", Event.CANCELLED in expected)
        }
    }
}
