package com.family.videotel.wechat

import android.view.accessibility.AccessibilityNodeInfo

/**
 * 节点匹配执行器：在微信界面里按 WeChatNodes 描述找节点并执行点击/注入。
 * 所有匹配限定微信包名（规则 §6）；查找用广度优先，避免深层递归。
 */
object NodeMatcher {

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

    /** 点击节点：优先节点自身可点击，否则向上找最近可点击祖先（微信大量文本节点不可点） */
    fun click(node: AccessibilityNodeInfo): Boolean {
        var cur: AccessibilityNodeInfo? = node
        var depth = 0
        while (cur != null && depth < 6) {
            if (cur.isClickable) return cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            cur = cur.parent
            depth++
        }
        return false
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
