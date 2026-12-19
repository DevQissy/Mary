package com.devqissy.mariaagent.service

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.devqissy.mariaagent.model.UiNode

object ScreenReader {

    private const val MAX_NODES = 90

    fun collectNodes(
        root: AccessibilityNodeInfo?,
        screenWidth: Int,
        screenHeight: Int
    ): List<UiNode> {
        if (root == null) return emptyList()

        val result = mutableListOf<UiNode>()
        val seen = HashSet<String>()

        fun traverse(node: AccessibilityNodeInfo, depth: Int) {
            if (result.size >= MAX_NODES || depth > 28) return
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
                val text = node.text?.toString()?.trim().orEmpty()
                val desc = node.contentDescription?.toString()?.trim().orEmpty()
                val resId = node.viewIdResourceName?.trim().orEmpty()
                val cls = node.className?.toString()?.trim().orEmpty()
                val clickable = node.isClickable
                val editable = node.isEditable
                val scrollable = node.isScrollable
                val focused = node.isFocused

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
                    val dedupKey = "${cx / 12}:${cy / 12}:$text:$desc:$editable:$clickable"

                    if (seen.add(dedupKey)) {
                        result += UiNode(
                            index = result.size + 1,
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
                            focused = focused
                        )
                    }
                }
            }

            val childCount = node.childCount
            for (i in 0 until childCount) {
                if (result.size >= MAX_NODES) break
                val child = node.getChild(i) ?: continue
                traverse(child, depth + 1)
            }
        }

        traverse(root, 0)
        return result
    }
}
