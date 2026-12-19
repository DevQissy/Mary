package com.devqissy.mariaagent.model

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
}
