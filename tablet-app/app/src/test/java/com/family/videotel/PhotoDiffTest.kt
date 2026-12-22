package com.family.videotel

import com.family.videotel.data.PhotoDiff
import com.family.videotel.data.PhotoDto
import org.junit.Assert.assertEquals
import org.junit.Test

/** 照片增量 diff（详设 §7.3：全量清单、增量下载） */
class PhotoDiffTest {

    private fun photo(name: String, etag: String) = PhotoDto(1, name, etag, "dial")

    @Test
    fun `缺失的照片需要下载`() {
        val need = PhotoDiff.needDownload(
            listOf(photo("p_1.webp", "a")),
            emptyMap()
        )
        assertEquals(listOf("p_1.webp"), need.map { it.fileName })
    }

    @Test
    fun `etag 变化的照片需要下载`() {
        val need = PhotoDiff.needDownload(
            listOf(photo("p_1.webp", "b"), photo("p_2.webp", "a")),
            mapOf("p_1.webp" to "a", "p_2.webp" to "a")
        )
        assertEquals(listOf("p_1.webp"), need.map { it.fileName })
    }

    @Test
    fun `etag 一致的照片不需要下载`() {
        val need = PhotoDiff.needDownload(
            listOf(photo("p_1.webp", "a")),
            mapOf("p_1.webp" to "a")
        )
        assertEquals(emptyList<String>(), need.map { it.fileName })
    }

    @Test
    fun `配置中已移除的照片列为孤儿`() {
        val orphans = PhotoDiff.orphans(
            listOf(photo("p_1.webp", "a")),
            listOf("p_1.webp", "p_9.webp", "p_8.tmp")
        )
        assertEquals(listOf("p_9.webp", "p_8.tmp"), orphans)
    }
}
