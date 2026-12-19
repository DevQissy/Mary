package com.devqissy.mary.model

data class UiNode(
    val index: Int,
    val text: String,
    val contentDesc: String,
    val resourceId: String,
    val className: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val clickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean,
    val focused: Boolean,
    val selected: Boolean = false,
    val checked: Boolean = false,
    val showingHint: Boolean = false
) {
    val centerX: Int get() = (left + right) / 2
    val centerY: Int get() = (top + bottom) / 2

    fun toPromptLine(): String {
        val parts = mutableListOf<String>()
        if (editable && showingHint) {
            if (text.isNotBlank()) parts += "hint=\"${text.take(50)}\""
            parts += "(EMPTY)"
        } else if (text.isNotBlank()) {
            parts += "\"${text.take(60)}\""
        } else if (editable) {
            parts += "(EMPTY)"
        }

        if (contentDesc.isNotBlank() && contentDesc != text) {
            parts += "desc=\"${contentDesc.take(40)}\""
        }
        if (resourceId.isNotBlank()) {
            parts += "id=${resourceId.substringAfterLast('/')}"
        }
        val shortClass = className.substringAfterLast('.')
        val flags = buildList {
            if (clickable) add("click")
            if (editable) add("edit")
            if (scrollable) add("scroll")
            if (focused) add("focused")
            if (selected) add("selected")
            if (checked) add("checked")
        }.joinToString(",")
        val descPart = if (parts.isNotEmpty()) parts.joinToString(" ") else shortClass
        val flagPart = if (flags.isNotEmpty()) " [$flags]" else ""
        return "#$index $descPart ($shortClass) @($centerX,$centerY) box=[$left,$top,$right,$bottom]$flagPart"
    }
}

data class ScreenSnapshot(
    val packageName: String,
    val screenWidth: Int,
    val screenHeight: Int,
    val nodes: List<UiNode>,
    val screenshotBase64: String? = null
) {
    fun hasPendingSubmissionIndicator(): Boolean {
        return nodes.any { node ->
            val combined = "${node.text} ${node.contentDesc}".lowercase()
            combined.contains("posting") ||
                combined.contains("sending") ||
                combined.contains("در حال ارسال") ||
                combined.contains("در حال ثبت")
        }
    }

    fun fingerprint(): String {
        val sample = nodes.take(40).joinToString("|") {
            "${it.text.take(20)}:${it.contentDesc.take(20)}:${it.selected}:${it.checked}:${it.showingHint}"
        }
        return "$packageName#${nodes.size}#$sample"
    }

    fun toPromptSummary(): String = buildString {
        appendLine("Active app package: ${packageName.ifBlank { "unknown" }}")
        appendLine("Screen size: ${screenWidth}x${screenHeight}")
        if (nodes.isEmpty()) {
            appendLine("Visible UI elements: (none detected)")
        } else {
            appendLine("Visible UI elements (${nodes.size}):")
            nodes.forEach { appendLine(it.toPromptLine()) }
        }
    }
}
