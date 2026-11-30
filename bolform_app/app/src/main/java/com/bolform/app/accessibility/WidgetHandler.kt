package com.bolform.app.accessibility

import android.view.accessibility.AccessibilityNodeInfo
import com.bolform.app.data.entity.FieldDefinition
import com.bolform.app.data.entity.WidgetType
import kotlinx.coroutines.delay

/**
 * Handles individual widget interactions (TEXT, NUMBER, DROPDOWN, CHOICE, DATE)
 * and verification of set values.
 */
class WidgetHandler {

    suspend fun fillAndVerify(
        detected: DetectedField,
        valueToSet: String,
        rootNode: () -> AccessibilityNodeInfo?,
        allWindowRoots: () -> List<AccessibilityNodeInfo> = { listOfNotNull(rootNode()) }
    ): Boolean {
        val field = detected.fieldDef
        return when (field.widgetType) {
            WidgetType.TEXT, WidgetType.NUMBER -> {
                handleTextOrNumber(detected.interactiveNode, valueToSet)
            }
            WidgetType.DROPDOWN, WidgetType.CHOICE -> {
                handleDropdownOrChoice(detected.interactiveNode, valueToSet, rootNode, allWindowRoots)
            }
            WidgetType.DATE -> {
                handleDate(detected.interactiveNode, valueToSet, rootNode)
            }
        }
    }

    private suspend fun handleTextOrNumber(node: AccessibilityNodeInfo, value: String): Boolean {
        node.refresh()
        val trimmedTarget = value.trim()
        // If already filled with exact target (and not hint text), skip redundant re-entry
        val existing = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O && node.isShowingHintText) {
            ""
        } else {
            node.text?.toString()?.trim() ?: ""
        }
        if (existing == trimmedTarget && trimmedTarget.isNotEmpty()) {
            return true
        }

        val success = NodeActionHelper.setText(node, trimmedTarget)
        delay(150) // Brief settle time
        node.refresh()
        // Re-read node text to verify
        val currentText = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O && node.isShowingHintText) {
            ""
        } else {
            node.text?.toString()?.trim()
        }
        return success && (currentText == trimmedTarget || currentText?.contains(trimmedTarget) == true)
    }

    private fun getNodeOrChildText(node: AccessibilityNodeInfo): String? {
        node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        for (i in 0 until node.childCount) {
            val childText = node.getChild(i)?.text?.toString()?.trim()
            if (!childText.isNullOrEmpty()) return childText
        }
        return null
    }

    private suspend fun handleDropdownOrChoice(
        node: AccessibilityNodeInfo,
        value: String,
        rootNode: () -> AccessibilityNodeInfo?,
        allWindowRoots: () -> List<AccessibilityNodeInfo>
    ): Boolean {
        node.refresh()
        val target = value.trim()
        // If spinner/choice already displays the target option, skip opening popup
        val currentSelection = getNodeOrChildText(node)
        if (currentSelection != null && currentSelection.equals(target, ignoreCase = true)) {
            return true
        }

        // Click dropdown / choice trigger
        NodeActionHelper.clickNode(node)

        // Poll briefly for popup/dialog window to appear and select option
        for (attempt in 0 until 8) {
            delay(180)
            val roots = allWindowRoots().ifEmpty { listOfNotNull(rootNode()) }
            for (winRoot in roots) {
                val optionNode = findDropdownOptionNode(winRoot, target)
                if (optionNode != null) {
                    // Click the option node directly first (important for Spinner CheckedTextView items inside ListView)
                    val clicked = optionNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                        || NodeActionHelper.clickNode(optionNode)
                    delay(200)
                    if (clicked) return true
                }
            }
        }

        // Fallback: try bounded scroll in popup windows
        val roots = allWindowRoots().ifEmpty { listOfNotNull(rootNode()) }
        for (winRoot in roots) {
            winRoot.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
            delay(200)
            winRoot.refresh()
            val scrolledOption = findDropdownOptionNode(winRoot, target)
            if (scrolledOption != null) {
                val clicked = scrolledOption.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    || NodeActionHelper.clickNode(scrolledOption)
                delay(200)
                if (clicked) return true
            }
        }
        return false
    }

    private fun findDropdownOptionNode(root: AccessibilityNodeInfo, target: String): AccessibilityNodeInfo? {
        val cleanTarget = target.trim().lowercase()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var partial: AccessibilityNodeInfo? = null

        while (queue.isNotEmpty()) {
            val n = queue.removeFirst()
            val cls = n.className?.toString() ?: ""
            // Skip Spinner itself or EditText; look for list item / CheckedTextView / TextView / RadioButton
            if (!cls.contains("Spinner") && !n.isEditable) {
                val t = n.text?.toString()?.trim()?.lowercase()
                if (t == cleanTarget) return n
                if (partial == null && t != null && t.contains(cleanTarget) && !t.startsWith("select ")) {
                    partial = n
                }
            }
            for (i in 0 until n.childCount) {
                n.getChild(i)?.let { queue.add(it) }
            }
        }
        return partial
    }

    private suspend fun handleDate(
        node: AccessibilityNodeInfo,
        dateIso: String, // YYYY-MM-DD
        rootNode: () -> AccessibilityNodeInfo?
    ): Boolean {
        // If editable directly (e.g. text date input)
        if (node.isEditable) {
            return handleTextOrNumber(node, dateIso)
        }

        // Click date widget
        NodeActionHelper.clickNode(node)
        delay(300)

        val currentRoot = rootNode() ?: return false
        // Check for MaterialDatePicker edit mode toggle button
        val editModeButton = NodeActionHelper.findNodeByText(currentRoot, "Switch to text input")
            ?: NodeActionHelper.findNodeByText(currentRoot, "Edit")
        if (editModeButton != null) {
            NodeActionHelper.clickNode(editModeButton)
            delay(200)
            val updatedRoot = rootNode() ?: return false
            val dateInputNode = NodeActionHelper.findInteractiveChild(updatedRoot)
            if (dateInputNode != null && dateInputNode.isEditable) {
                NodeActionHelper.setText(dateInputNode, dateIso)
                delay(100)
                val okButton = NodeActionHelper.findNodeByText(updatedRoot, "OK")
                    ?: NodeActionHelper.findNodeByText(updatedRoot, "Set")
                if (okButton != null) {
                    NodeActionHelper.clickNode(okButton)
                    delay(150)
                    return true
                }
            }
        }

        // Fallback: confirm current date dialog
        val okButton = NodeActionHelper.findNodeByText(currentRoot, "OK")
            ?: NodeActionHelper.findNodeByText(currentRoot, "Set")
        if (okButton != null) {
            NodeActionHelper.clickNode(okButton)
            delay(150)
            return true
        }

        return false
    }
}
