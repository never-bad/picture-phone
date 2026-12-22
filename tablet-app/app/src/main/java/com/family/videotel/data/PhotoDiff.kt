package com.family.videotel.data

/**
 * 照片增量 diff（详设 §7.3：全量清单、增量下载）。
 * 纯逻辑，JUnit 覆盖。
 */
object PhotoDiff {

    /** 需要下载的照片：本地 etag 缺失或不一致的 */
    fun needDownload(photos: List<PhotoDto>, cachedEtags: Map<String, String>): List<PhotoDto> =
        photos.filter { cachedEtags[it.fileName] != it.etag }

    /** 本地目录中被移出配置的孤儿文件：保留一个版本后清理（列表中不再出现的文件名） */
    fun orphans(photos: List<PhotoDto>, localFileNames: List<String>): List<String> {
        val valid = photos.map { it.fileName }.toSet()
        return localFileNames.filter { it !in valid }
    }
}
