package com.family.videotel.wechat

import android.content.Context
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.view.accessibility.AccessibilityNodeInfo
import com.family.videotel.data.CallEvent
import com.family.videotel.data.LocalStore
import com.family.videotel.util.AppLog
import com.family.videotel.util.Dnd

/**
 * 来电监测与自动接听（详设 §7.2）：
 * - 白名单命中 → TTS 离线播报「{备注名}来电话了」两遍 → 自动点接听 → 视频接通开免提；
 * - 免打扰时段 → 完全静音（铃声音量置 0、不播报、不自动接），时段结束恢复音量；
 * - 陌生来电 → 不播报不自动接（微信原生大接听图标即是界面），仅记 unknown_caller 事件；
 * - TTS 不可用 → 静默降级为仅自动接听。
 */
class AnswerMonitor(
    private val appContext: Context,
    private val store: LocalStore,
    /** 自动接听的通话结束后回调（回照片墙），由宿主注入避免依赖 Activity */
    private val goHomeAfterCall: () -> Unit = {},
) {

    private val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private var mutedByDnd = false
    private var savedRingVol = -1
    private var savedMusicVol = -1
    private var speakerOnForThisCall = false
    private var answeredThisCall = false
    /** 本通是我们自动接听的（只有这种通话结束才自动回照片墙；老人手动接的不打扰） */
    private var weAnswered = false
    private var inCallSeen = false
    private var callGoneStreak = 0

    // ---------- TTS ----------

    fun ensureTts() {
        if (tts != null) return
        tts = TextToSpeech(appContext) { status ->
            ttsReady = status == TextToSpeech.SUCCESS &&
                tts?.setLanguage(java.util.Locale.CHINESE) !in setOf(
                    TextToSpeech.LANG_MISSING_DATA, TextToSpeech.LANG_NOT_SUPPORTED
                )
            AppLog.d("TTS 就绪=$ttsReady")
        }
    }

    fun shutdown() {
        tts?.shutdown()
        tts = null
        ttsReady = false
        restoreVolumes()
    }

    // ---------- 主入口：每个微信窗口/内容事件 ----------

    fun onWindowChanged(roots: List<AccessibilityNodeInfo>) {
        val settings = store.settings
        refreshDndMute(settings)
        val root = roots.firstOrNull()
        val inCall = roots.any { isInCallScreen(it) }

        val answerBtn = NodeMatcher.byViewId(roots, WeChatNodes.answerButtonViewIds)
            ?: NodeMatcher.byText(roots, listOf(WeChatNodes.ANSWER_CONTENT_DESC))
        if (answerBtn == null) {
            // 已接通的通话画面：按需开免提（只在接通后调用一次）
            if (speakerOnForThisCall && inCall) {
                if (settings.autoSpeakerphone) {
                    audio.isSpeakerphoneOn = true
                    AppLog.i("视频接通，已开免提")
                }
            }
            if (inCall) {
                inCallSeen = true
                callGoneStreak = 0
            } else if (inCallSeen) {
                // 通话画面连续两次窗口事件未见才认定挂断（防窗口切换抖动）
                callGoneStreak++
                if (callGoneStreak >= 2) {
                    inCallSeen = false
                    callGoneStreak = 0
                    answeredThisCall = false
                    speakerOnForThisCall = false
                    // 只对我们自动接听的通话回照片墙；老人手动接的通话结束不干预
                    if (weAnswered) {
                        weAnswered = false
                        AppLog.i("通话结束，自动回照片墙")
                        runCatching { goHomeAfterCall() }
                    }
                }
            }
            return
        }
        // 来电响铃中（有接听按钮）：通话尚未接通

        if (settings.dndEnabled && isDndNow(settings)) {
            // 免打扰：完全静音，不播报不自动接（优先级最高，规则 §6）
            return
        }

        val callerName = findCallerName(root, answerBtn)
        val isFamily = callerName != null && store.whitelistNames.contains(callerName)
        if (!isFamily) {
            // 陌生来电不干预（防骗：不引起注意），仅记事件
            if (!answeredThisCall) {
                store.enqueueCallEvent(CallEvent("unknown_caller", callerName ?: "", nowIso()))
                answeredThisCall = true // 同一通来电只记一次
            }
            return
        }

        // 白名单命中：先播报再接听
        announce(callerName!!)
        if (NodeMatcher.click(answerBtn)) {
            answeredThisCall = true
            weAnswered = true
            speakerOnForThisCall = true
            AppLog.i("自动接听：$callerName")
            store.enqueueCallEvent(CallEvent("answer", callerName, nowIso()))
        }
    }

    // ---------- 节点识别 ----------

    private fun findAnswerButton(root: AccessibilityNodeInfo?): AccessibilityNodeInfo? =
        NodeMatcher.byViewId(root, WeChatNodes.answerButtonViewIds)
            ?: NodeMatcher.byText(root, listOf(WeChatNodes.ANSWER_CONTENT_DESC))

    private fun isInCallScreen(root: AccessibilityNodeInfo?): Boolean =
        NodeMatcher.byViewId(root, WeChatNodes.inCallHangupViewIds) != null ||
            NodeMatcher.byText(root, listOf(WeChatNodes.IN_CALL_HANGUP_DESC)) != null

    /** 来电者备注名：来电界面上非按钮文案的文本节点（启发式，微信升级可能需调） */
    private fun findCallerName(root: AccessibilityNodeInfo?, answerBtn: AccessibilityNodeInfo?): String? {
        val collected = mutableListOf<String>()
        walk(root, collected, 0)
        val labels = setOf(
            WeChatNodes.ANSWER_CONTENT_DESC, WeChatNodes.HANGUP_CONTENT_DESC,
            WeChatNodes.VIDEO_CALL_TEXT, WeChatNodes.IN_CALL_HANGUP_DESC,
        )
        return collected.firstOrNull { it.isNotBlank() && it !in labels && it.length <= 20 }
    }

    private fun walk(node: AccessibilityNodeInfo?, out: MutableList<String>, depth: Int) {
        if (node == null || depth > 15) return
        node.text?.toString()?.takeIf { it.isNotBlank() }?.let { out.add(it) }
        for (i in 0 until node.childCount) {
            try {
                walk(node.getChild(i), out, depth + 1)
            } catch (_: Exception) {
                // 子节点可能已失效，跳过
            }
        }
    }

    // ---------- 播报 ----------

    private fun announce(name: String) {
        if (!ttsReady) {
            AppLog.d("TTS 不可用，静默降级为仅自动接听")
            return
        }
        val text = "${name}来电话了"
        val params = android.os.Bundle()
        tts?.speak(text, TextToSpeech.QUEUE_ADD, params, "announce_1")
        tts?.speak(text, TextToSpeech.QUEUE_ADD, params, "announce_2")
    }

    // ---------- 免打扰静音 ----------

    private fun isDndNow(settings: com.family.videotel.data.SettingsDto): Boolean =
        Dnd.inWindow(settings.dndStart, settings.dndEnd, currentMinutes())

    private fun currentMinutes(): Int {
        val cal = java.util.Calendar.getInstance()
        return cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
    }

    /** 进入免打扰 → 铃声音量临时置 0；离开 → 恢复（规则 §6） */
    private fun refreshDndMute(settings: com.family.videotel.data.SettingsDto) {
        val inDnd = settings.dndEnabled && isDndNow(settings)
        if (inDnd && !mutedByDnd) {
            savedRingVol = audio.getStreamVolume(AudioManager.STREAM_RING)
            savedMusicVol = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            runCatching { audio.setStreamVolume(AudioManager.STREAM_RING, 0, 0) }
            runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0) }
            mutedByDnd = true
            AppLog.i("免打扰开始，铃声音量置 0")
        } else if (!inDnd && mutedByDnd) {
            restoreVolumes()
        }
    }

    private fun restoreVolumes() {
        if (!mutedByDnd) return
        if (savedRingVol >= 0) runCatching { audio.setStreamVolume(AudioManager.STREAM_RING, savedRingVol, 0) }
        if (savedMusicVol >= 0) runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, savedMusicVol, 0) }
        mutedByDnd = false
        AppLog.i("免打扰结束，音量已恢复")
    }

    private fun nowIso(): String = java.time.OffsetDateTime.now().toString()
}
