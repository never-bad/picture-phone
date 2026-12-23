package com.family.videotel.wechat

import android.view.accessibility.AccessibilityNodeInfo

/**
 * 节点匹配执行器：在微信界面里按 WeChatNodes 描述找节点并执行点击/注入。
 * 所有匹配限定微信包名（规则 §6）；查找用广度优先，避免深层递归。
 */
object NodeMatcher {

    /** 无障碍服务注入的坐标手势点击器（performAction 失效时兜底，模拟真实触摸） */
    var gestureTapper: ((Int, Int) -> Boolean)? = null

    /** 在多个窗口根中依次查找 viewId 命中的节点（平板分栏时跨窗口） */
    fun byViewId(roots: List<AccessibilityNodeInfo>, viewIds: List<String>): AccessibilityNodeInfo? {
        for (root in roots) {
            val found = byViewId(root, viewIds)
            if (found != null) return found
        }
        return null
    }

    /** 在多个窗口根中依次查找文案命中的节点 */
    fun byText(roots: List<AccessibilityNodeInfo>, texts: List<String>): AccessibilityNodeInfo? {
        for (root in roots) {
            val found = byText(root, texts)
            if (found != null) return found
        }
        return null
    }

    /** 在多个窗口根中依次查找文本包含 keyword 的节点 */
    fun byTextContains(roots: List<AccessibilityNodeInfo>, keyword: String): AccessibilityNodeInfo? {
        for (root in roots) {
            val found = byTextContains(root, keyword)
            if (found != null) return found
        }
        return null
    }

    /** 在树中查找第一个 viewId 命中的节点（含自身） */
    fun byViewId(root: AccessibilityNodeInfo?, viewIds: List<String>): AccessibilityNodeInfo? {
        if (root == null) return null
        for (id in viewIds) {
            val found = root.findAccessibilityNodeInfosByViewId(id)
            if (!found.isNullOrEmpty()) return found[0]
        }
        return null
    }

    /** 在树中查找第一个 text/contentDescription 完全等于给定值的可点击或任意节点 */
    fun byText(root: AccessibilityNodeInfo?, texts: List<String>): AccessibilityNodeInfo? {
        if (root == null) return null
        for (t in texts) {
            val found = (root.findAccessibilityNodeInfosByText(t) ?: emptyList())
                .firstOrNull { it.text?.toString() == t || it.contentDescription?.toString() == t }
            if (found != null) return found
        }
        return null
    }

    /** 在树中查找文本包含 keyword 的节点（搜索结果定位联系人） */
    fun byTextContains(root: AccessibilityNodeInfo?, keyword: String): AccessibilityNodeInfo? {
        if (root == null || keyword.isBlank()) return null
        return (root.findAccessibilityNodeInfosByText(keyword) ?: emptyList())
            .firstOrNull { it.isClickable || it.parent?.isClickable == true }
    }

    /**
     * 在搜索结果页精确匹配联系人名（viewId=odf 且 text 全等），避免误点搜索框/群聊/小程序/聊天记录。
     * 微信搜索"测试"会同时出现联系人"测试"、群聊"死幻 测试(6)"、小程序"MBTI人格测试"等，
     * 必须用全等匹配锁定"联系人"分组下的目标，再交由 click() 向上找可点击祖先。
     */
    fun byExactResultText(roots: List<AccessibilityNodeInfo>, name: String): AccessibilityNodeInfo? {
        if (name.isBlank()) return null
        for (root in roots) {
            val found = (root.findAccessibilityNodeInfosByText(name) ?: emptyList())
                .firstOrNull { it.text?.toString() == name && it.viewIdResourceName == WeChatNodes.SEARCH_RESULT_NAME_ID }
            if (found != null) return found
        }
        return null
    }

    /** 点击节点：优先节点自身可点击，否则向上找最近可点击祖先；都不行则坐标手势兜底 */
    fun click(node: AccessibilityNodeInfo): Boolean {
        var cur: AccessibilityNodeInfo? = node
        var depth = 0
        while (cur != null && depth < 16) {
            if (cur.isClickable && cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            cur = cur.parent
            depth++
        }
        return clickByGesture(node)
    }

    /** 强制坐标手势点击节点中心（模拟真实触摸；微信部分格子 performAction 假成功时用） */
    fun clickByGesture(node: AccessibilityNodeInfo): Boolean {
        val b = android.graphics.Rect()
        node.getBoundsInScreen(b)
        return if (!b.isEmpty) gestureTapper?.invoke(b.centerX(), b.centerY()) ?: false else false
    }

    /**
     * 最近聊天列表/主界面：text 全等且存在可点击祖先的条目（快速通道直达聊天页）。
     * 与 byExactResultText 不同，这里不限定搜索页 viewId；排除按钮类控件（接听/挂断等），
     * 避免误点固定文案按钮。
     */
    fun byExactListItem(roots: List<AccessibilityNodeInfo>, name: String): AccessibilityNodeInfo? {
        if (name.isBlank()) return null
        for (root in roots) {
            val found = root.findAccessibilityNodeInfosByText(name) ?: continue
            for (n in found) {
                if (n.text?.toString() != name) continue
                if (n.className?.toString()?.endsWith("Button") == true) continue
                var cur: AccessibilityNodeInfo? = n
                var depth = 0
                while (cur != null && depth < 8) {
                    if (cur.isClickable) return n
                    cur = cur.parent
                    depth++
                }
            }
        }
        return null
    }

    /** 在多个窗口根中找 text 精确等于给定值、且位置最靠上的节点（二级菜单项在面板项上方） */
    fun byExactTextTopMost(roots: List<AccessibilityNodeInfo>, text: String): AccessibilityNodeInfo? {
        val b = android.graphics.Rect()
        var best: AccessibilityNodeInfo? = null
        var bestY = Int.MAX_VALUE
        for (root in roots) {
            val found = root.findAccessibilityNodeInfosByText(text) ?: continue
            for (n in found) {
                if (n.text?.toString() != text) continue
                n.getBoundsInScreen(b)
                if (b.top < bestY) {
                    bestY = b.top
                    best = n
                }
            }
        }
        return best
    }

    /** 向输入框注入文本 */
    fun setText(node: AccessibilityNodeInfo, text: String): Boolean =
        node.performAction(
            AccessibilityNodeInfo.ACTION_SET_TEXT,
            android.os.Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            }
        )
}
