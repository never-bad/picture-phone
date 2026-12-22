package com.family.videotel

import com.family.videotel.util.Dnd
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 免打扰时段判断（可跨天，规则 §6） */
class DndTest {

    @Test
    fun `常规不跨天时段`() {
        assertTrue(Dnd.inWindow("12:00", "14:00", 12 * 60 + 30))
        assertFalse(Dnd.inWindow("12:00", "14:00", 15 * 60))
        assertFalse(Dnd.inWindow("12:00", "14:00", 11 * 60 + 59))
        assertTrue(Dnd.inWindow("12:00", "14:00", 12 * 60)) // 起点含
    }

    @Test
    fun `跨天时段 21-07`() {
        assertTrue(Dnd.inWindow("21:00", "07:00", 23 * 60))
        assertTrue(Dnd.inWindow("21:00", "07:00", 3 * 60))
        assertTrue(Dnd.inWindow("21:00", "07:00", 0))
        assertFalse(Dnd.inWindow("21:00", "07:00", 12 * 60))
        assertFalse(Dnd.inWindow("21:00", "07:00", 7 * 60)) // 终点不含
    }

    @Test
    fun `起止相同视为全天`() {
        assertTrue(Dnd.inWindow("08:00", "08:00", 15 * 60))
    }

    @Test
    fun `解析失败视为不在窗口`() {
        assertFalse(Dnd.inWindow("bad", "07:00", 12 * 60))
        assertFalse(Dnd.inWindow("25:00", "07:00", 12 * 60))
    }

    @Test
    fun `分钟解析`() {
        assertEquals(21 * 60, Dnd.parseMinutes("21:00"))
        assertEquals(7 * 60 + 5, Dnd.parseMinutes("7:05"))
        assertEquals(null, Dnd.parseMinutes("xx:00"))
    }
}
