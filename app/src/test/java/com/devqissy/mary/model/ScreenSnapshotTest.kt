package com.devqissy.mary.model

import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenSnapshotTest {

    @Test
    fun formatsCompactPromptSummary() {
        val snapshot = ScreenSnapshot(
            packageName = "com.android.settings",
            screenWidth = 1080,
            screenHeight = 2400,
            nodes = listOf(
                UiNode(
                    index = 1,
                    text = "Network & internet",
                    contentDesc = "",
                    resourceId = "com.android.settings:id/title",
                    className = "android.widget.TextView",
                    left = 60,
                    top = 400,
                    right = 700,
                    bottom = 480,
                    clickable = true,
                    editable = false,
                    scrollable = false,
                    focused = false
                )
            )
        )

        val summary = snapshot.toPromptSummary()
        assertTrue(summary.contains("com.android.settings"))
        assertTrue(summary.contains("1080x2400"))
        assertTrue(summary.contains("#1 \"Network & internet\" id=title (TextView) @(380,440)"))
        assertTrue(summary.contains("[click]"))
    }

    @Test
    fun marksHintEditableAsEmptyAndIncludesSelectedFlag() {
        val snapshot = ScreenSnapshot(
            packageName = "com.instagram.android",
            screenWidth = 1080,
            screenHeight = 2340,
            nodes = listOf(
                UiNode(
                    index = 1,
                    text = "Add a comment...",
                    contentDesc = "",
                    resourceId = "",
                    className = "android.widget.EditText",
                    left = 50,
                    top = 2000,
                    right = 800,
                    bottom = 2120,
                    clickable = true,
                    editable = true,
                    scrollable = false,
                    focused = true,
                    showingHint = true
                ),
                UiNode(
                    index = 2,
                    text = "",
                    contentDesc = "Liked",
                    resourceId = "",
                    className = "android.widget.ImageView",
                    left = 40,
                    top = 1200,
                    right = 120,
                    bottom = 1280,
                    clickable = true,
                    editable = false,
                    scrollable = false,
                    focused = false,
                    selected = true
                )
            )
        )

        val summary = snapshot.toPromptSummary()
        assertTrue(summary.contains("hint=\"Add a comment...\" (EMPTY)"))
        assertTrue(summary.contains("selected"))
    }
}
