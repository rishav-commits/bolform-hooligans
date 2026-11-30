package com.bolform.app.accessibility

import android.view.accessibility.AccessibilityNodeInfo
import com.bolform.app.data.entity.FieldDefinition
import com.bolform.app.data.entity.WidgetType

data class DetectedField(
    val fieldDef: FieldDefinition,
    val labelNode: AccessibilityNodeInfo,
    val interactiveNode: AccessibilityNodeInfo,
    val currentValue: String?
)

/**
 * ScreenReader: Inspects window node hierarchy, normalizes labels, identifies field containers,
 * detects widget types, and extracts on-screen validation errors.
 */
class ScreenReader {

    fun normalizeLabel(text: String): String {
        return text.trim()
            .lowercase()
            .replace(Regex("[*:,?]"), "")
            .replace(Regex("\\s+"), " ")
    }

    fun scanVisibleFields(
        root: AccessibilityNodeInfo?,
        fieldDefs: List<FieldDefinition>
    ): List<DetectedField> {
        if (root == null) return emptyList()

        val allKnownNormalizedLabels = fieldDefs.map { normalizeLabel(it.labelText) }.toSet()
        val detected = mutableListOf<DetectedField>()
        val usedInteractiveNodes = mutableSetOf<AccessibilityNodeInfo>()

        for (fieldDef in fieldDefs) {
            val normalizedTarget = normalizeLabel(fieldDef.labelText)
            val labelNode = findLabelNode(root, normalizedTarget, allKnownNormalizedLabels) ?: continue

            // Traverse up ONLY to the immediate question container (must not be a multi-field form wrapper)
            val container = findQuestionContainer(labelNode) ?: continue
            val interactiveWidget = findInteractiveWidget(container, fieldDef.widgetType) ?: continue

            // Never map two different fields to the exact same interactive widget
            if (!usedInteractiveNodes.add(interactiveWidget)) continue

            val currentValue = interactiveWidget.text?.toString()

            detected.add(
                DetectedField(
                    fieldDef = fieldDef,
                    labelNode = labelNode,
                    interactiveNode = interactiveWidget,
                    currentValue = currentValue
                )
            )
        }

        return detected
    }

    private fun isLabelCandidateNode(node: AccessibilityNodeInfo): Boolean {
        if (node.isEditable) return false
        val cls = node.className?.toString() ?: ""
        if (cls.contains("EditText") || cls.contains("Spinner") || cls.contains("Button")) return false
        return true
    }

    private fun findLabelNode(
        root: AccessibilityNodeInfo,
        targetNormalized: String,
        allKnownNormalizedLabels: Set<String>
    ): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var partialMatch: AccessibilityNodeInfo? = null

        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val text = node.text?.toString()
            if (text != null && text.isNotBlank() && isLabelCandidateNode(node)) {
                val normalized = normalizeLabel(text)
                if (normalized == targetNormalized) {
                    return node
                }
                // Only consider partial match if this node's text isn't an exact match for a DIFFERENT known field
                val isOtherExactField = normalized != targetNormalized && normalized in allKnownNormalizedLabels
                if (!isOtherExactField && partialMatch == null && normalized.length >= 2) {
                    val wordMatch = normalized.split(" ").containsAll(targetNormalized.split(" ")) ||
                        targetNormalized.split(" ").containsAll(normalized.split(" "))
                    if (wordMatch) {
                        partialMatch = node
                    }
                }
            }

            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return partialMatch
    }

    private fun countInteractiveWidgets(container: AccessibilityNodeInfo): Int {
        var count = 0
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(container)
        while (queue.isNotEmpty()) {
            val n = queue.removeFirst()
            val cls = n.className?.toString() ?: ""
            if (n.isEditable || cls.contains("EditText") || cls.contains("Spinner")) {
                count++
                if (count > 1) return count
            }
            for (i in 0 until n.childCount) {
                n.getChild(i)?.let { queue.add(it) }
            }
        }
        return count
    }

    private fun findQuestionContainer(labelNode: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = labelNode.parent
        var depth = 0
        while (current != null && depth < 3) {
            // A valid question container holds the label + at most 1 interactive widget (never the whole form!)
            if (current.childCount in 2..4 && countInteractiveWidgets(current) == 1) {
                return current
            }
            current = current.parent
            depth++
        }
        val immediate = labelNode.parent
        return if (immediate != null && countInteractiveWidgets(immediate) == 1) immediate else null
    }

    private fun findInteractiveWidget(container: AccessibilityNodeInfo, widgetType: WidgetType): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(container)

        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()

            when (widgetType) {
                WidgetType.TEXT, WidgetType.NUMBER -> {
                    if (node.isEditable || node.className?.contains("EditText") == true) {
                        return node
                    }
                }
                WidgetType.DROPDOWN, WidgetType.CHOICE -> {
                    if (node.isClickable || node.className?.contains("Spinner") == true ||
                        node.className?.contains("RadioButton") == true || node.className?.contains("CheckBox") == true) {
                        return node
                    }
                }
                WidgetType.DATE -> {
                    if (node.isEditable || node.isClickable || node.className?.contains("DatePicker") == true ||
                        node.className?.contains("EditText") == true || node.className?.contains("Button") == true) {
                        return node
                    }
                }
            }

            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return NodeActionHelper.findInteractiveChild(container)
    }

    fun captureOnScreenError(root: AccessibilityNodeInfo?): String? {
        if (root == null) return null
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)

        val errorKeywords = listOf("required", "invalid", "error", "mandatory", "must be", "galti", "galat")

        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val text = node.text?.toString()?.trim()
            if (!text.isNullOrBlank()) {
                val lower = text.lowercase()
                if (errorKeywords.any { lower.contains(it) }) {
                    return text
                }
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    fun computeScreenSignature(root: AccessibilityNodeInfo?): String {
        if (root == null) return "EMPTY"
        val sb = StringBuilder()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)

        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            node.text?.let { sb.append(it.trim()).append("|") }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return sb.toString().hashCode().toString()
    }
}
