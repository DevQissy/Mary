package com.devqissy.mary.service

import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo
import com.devqissy.mary.model.UiNode

object ScreenReader {

    private const val MAX_NODES = 120

    fun collectNodes(
        root: AccessibilityNodeInfo?,
        screenWidth: Int,
        screenHeight: Int
    ): List<UiNode> {
        if (root == null) return emptyList()

        val raw = mutableListOf<UiNode>()
        val seen = HashSet<String>()

        fun traverse(node: AccessibilityNodeInfo, depth: Int) {
            if (raw.size >= MAX_NODES * 2 || depth > 30) return
            if (!node.isVisibleToUser) return

            val rect = Rect()
            node.getBoundsInScreen(rect)

            val visibleInScreen = rect.width() > 2 &&
                rect.height() > 2 &&
                rect.right > 0 &&
                rect.bottom > 0 &&
                rect.left < screenWidth &&
                rect.top < screenHeight

            if (visibleInScreen) {
                val showingHint = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                    node.isShowingHintText
                val text = node.text?.toString()?.trim().orEmpty().ifBlank {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        node.hintText?.toString()?.trim().orEmpty()
                    } else {
                        ""
                    }
                }
                val isHintText = showingHint || (node.isEditable && node.text.isNullOrEmpty() && text.isNotBlank())
                val desc = node.contentDescription?.toString()?.trim().orEmpty()
                val resId = node.viewIdResourceName?.trim().orEmpty()
                val cls = node.className?.toString()?.trim().orEmpty()
                val clickable = node.isClickable
                val editable = node.isEditable
                val scrollable = node.isScrollable
                val focused = node.isFocused
                val selected = node.isSelected
                val checked = node.isChecked

                val meaningful = text.isNotBlank() ||
                    desc.isNotBlank() ||
                    clickable ||
                    editable ||
                    scrollable

                if (meaningful) {
                    val left = rect.left.coerceIn(0, screenWidth)
                    val top = rect.top.coerceIn(0, screenHeight)
                    val right = rect.right.coerceIn(0, screenWidth)
                    val bottom = rect.bottom.coerceIn(0, screenHeight)
                    val cx = (left + right) / 2
                    val cy = (top + bottom) / 2
                    val dedupKey = "${cx / 12}:${cy / 12}:$text:$desc:$editable:$clickable:$selected:$checked"

                    if (seen.add(dedupKey)) {
                        raw += UiNode(
                            index = raw.size + 1,
                            text = text,
                            contentDesc = desc,
                            resourceId = resId,
                            className = cls,
                            left = left,
                            top = top,
                            right = right,
                            bottom = bottom,
                            clickable = clickable,
                            editable = editable,
                            scrollable = scrollable,
                            focused = focused,
                            selected = selected,
                            checked = checked,
                            showingHint = isHintText
                        )
                    }
                }
            }

            val childCount = node.childCount
            for (i in 0 until childCount) {
                if (raw.size >= MAX_NODES * 2) break
                val child = node.getChild(i) ?: continue
                traverse(child, depth + 1)
            }
        }

        traverse(root, 0)

        if (raw.size <= MAX_NODES) return raw

        // Keep all editable/focused/bottom-bar interactive controls even on long feeds/comment sheets.
        val priority = raw.filter { it.editable || it.focused || it.selected || it.checked }
        val others = raw.filterNot { it in priority }.take((MAX_NODES - priority.size).coerceAtLeast(0))
        return (others + priority)
            .sortedWith(compareBy({ it.top }, { it.left }))
            .mapIndexed { idx, node -> node.copy(index = idx + 1) }
    }
}
