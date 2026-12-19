package com.devqissy.mariaagent.model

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
    val focused: Boolean
) {
    val centerX: Int get() = (left + right) / 2
    val centerY: Int get() = (top + bottom) / 2

    fun toPromptLine(): String {
        val parts = mutableListOf<String>()
        if (text.isNotBlank()) parts += "\"${text.take(60)}\""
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
