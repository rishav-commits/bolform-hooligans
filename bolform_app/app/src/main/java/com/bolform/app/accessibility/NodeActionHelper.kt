package com.bolform.app.accessibility

import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Helper utilities for traversing and manipulating AccessibilityNodeInfo hierarchies safely.
 */
object NodeActionHelper {

    fun findNodeByText(root: AccessibilityNodeInfo?, targetText: String): AccessibilityNodeInfo? {
        if (root == null || targetText.isBlank()) return null

        val cleanTarget = targetText.trim().lowercase()

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)

        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()

            val nodeText = node.text?.toString()?.trim()?.lowercase()
            val nodeDesc = node.contentDescription?.toString()?.trim()?.lowercase()

            if ((nodeText != null && nodeText.contains(cleanTarget)) ||
                (nodeDesc != null && nodeDesc.contains(cleanTarget))) {
                return node
            }

            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    /**
     * Finds a clickable button/control whose text matches [targetText] exactly (case-insensitive),
     * avoiding false-positive substring matches on headings like "Saved Records".
     */
    fun findClickableByExactText(root: AccessibilityNodeInfo?, targetText: String): AccessibilityNodeInfo? {
        if (root == null || targetText.isBlank()) return null
        val cleanTarget = targetText.trim().lowercase()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)

        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val nodeText = node.text?.toString()?.trim()?.lowercase()
            val nodeDesc = node.contentDescription?.toString()?.trim()?.lowercase()
            val isClickableOrBtn = node.isClickable || node.className?.contains("Button") == true

            if (isClickableOrBtn && (nodeText == cleanTarget || nodeDesc == cleanTarget)) {
                return node
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    fun findInteractiveChild(container: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (container == null) return null

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(container)

        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (node.isEditable || node.isClickable || node.className?.contains("EditText") == true ||
                node.className?.contains("Spinner") == true || node.className?.contains("Button") == true) {
                return node
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    fun setText(node: AccessibilityNodeInfo, text: String): Boolean {
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val arguments = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)
    }

    fun clickNode(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        while (current != null) {
            if (current.isClickable) {
                return current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            current = current.parent
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }
}
