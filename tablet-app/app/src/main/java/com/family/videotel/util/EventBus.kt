package com.family.videotel.util

import java.util.concurrent.CopyOnWriteArrayList

/**
 * 进程内事件桥：照片墙 UI、拨打引擎、同步器之间解耦。
 * 单进程单界面，直接回调足够，不引入 LiveData/Flow 依赖。
 */
object EventBus {

    interface Listener {
        fun onConfigChanged()
        fun onDialRequested(contactId: Int, contactName: String, photoId: Int)
        fun onDialFailed(photoId: Int)
        fun onNetworkChanged(online: Boolean)
    }

    private val listeners = CopyOnWriteArrayList<Listener>()

    fun register(l: Listener) {
        if (!listeners.contains(l)) listeners.add(l)
    }

    fun unregister(l: Listener) {
        listeners.remove(l)
    }

    fun emitConfigChanged() = listeners.forEach { runCatching { it.onConfigChanged() } }

    fun emitDialRequested(contactId: Int, contactName: String, photoId: Int) =
        listeners.forEach { runCatching { it.onDialRequested(contactId, contactName, photoId) } }

    fun emitDialFailed(photoId: Int) =
        listeners.forEach { runCatching { it.onDialFailed(photoId) } }

    fun emitNetworkChanged(online: Boolean) =
        listeners.forEach { runCatching { it.onNetworkChanged(online) } }
}
