package com.family.videotel

import com.family.videotel.data.DeviceConfig
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 配置 JSON 解析（与服务端 device_0002 契约对齐，见 doc/apiDoc/vtel-api.md） */
class ConfigParseTest {

    private val json = Json { ignoreUnknownKeys = true }

    private val sample = """
        { "code": 200, "message": "Success", "data": {
          "latestVersion": 42,
          "contacts": [ { "contactId": 3, "name": "大孙子", "avatarFile": "a_3.webp", "isFamily": true } ],
          "photos": [ { "photoId": 12, "fileName": "p_12.webp", "etag": "ab12", "kind": "dial" } ],
          "photoLayout": { "grid": [ { "photoId": 12, "file": "p_12.webp", "contactId": 3, "big": false, "page": 0, "sort": 0 } ],
                           "album": [ { "photoId": 21, "file": "p_21.webp", "page": 0, "sort": 0 } ] },
          "whitelistNames": ["大孙子", "大儿子"],
          "settings": { "autoAnswer": true, "autoSpeakerphone": true, "dndEnabled": false, "dndStart": "21:00", "dndEnd": "07:00", "uiTheme": "dark" },
          "pendingCommands": [ { "commandId": 7, "action": "restart_app" } ] } }
    """.trimIndent()

    @Test
    fun `解析完整配置`() {
        val resp = json.decodeFromString(
            com.family.videotel.data.ApiResponse.serializer(DeviceConfig.serializer()),
            sample
        )
        assertEquals(200, resp.code)
        val config = resp.data!!
        assertEquals(42, config.latestVersion)
        assertEquals("大孙子", config.contacts[0].name)
        assertTrue(config.contacts[0].isFamily)
        assertEquals("p_12.webp", config.photoLayout?.grid?.get(0)?.file)
        assertEquals(3, config.photoLayout?.grid?.get(0)?.contactId)
        assertEquals(2, config.whitelistNames.size)
        assertTrue(config.whitelistNames.contains("大儿子"))
        assertFalse(config.settings?.dndEnabled ?: true)
        assertEquals("21:00", config.settings?.dndStart)
        assertEquals("restart_app", config.pendingCommands[0].action)
    }

    @Test
    fun `版本相同响应仅含 latestVersion`() {
        val resp = json.decodeFromString(
            com.family.videotel.data.ApiResponse.serializer(DeviceConfig.serializer()),
            """{ "code": 200, "message": "Success", "data": { "latestVersion": 42 } }"""
        )
        val config = resp.data!!
        assertEquals(42, config.latestVersion)
        assertTrue(config.contacts.isEmpty())
        assertTrue(config.pendingCommands.isEmpty())
    }
}
