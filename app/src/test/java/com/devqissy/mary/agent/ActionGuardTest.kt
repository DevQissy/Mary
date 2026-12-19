package com.devqissy.mary.agent

import com.devqissy.mary.model.AgentAction
import com.devqissy.mary.model.ScreenSnapshot
import com.devqissy.mary.model.UiNode
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionGuardTest {

    private fun commentSheetSnapshot(inputText: String, showingHint: Boolean, postedComment: String? = null): ScreenSnapshot {
        val nodes = mutableListOf(
            UiNode(
                index = 1,
                text = inputText,
                contentDesc = "",
                resourceId = "com.instagram.android:id/layout_comment_thread_edittext",
                className = "android.widget.EditText",
                left = 80,
                top = 2050,
                right = 860,
                bottom = 2180,
                clickable = true,
                editable = true,
                scrollable = false,
                focused = true,
                showingHint = showingHint
            ),
            UiNode(
                index = 2,
                text = "Post",
                contentDesc = "Post",
                resourceId = "com.instagram.android:id/layout_comment_thread_post_button",
                className = "android.widget.TextView",
                left = 880,
                top = 2050,
                right = 1040,
                bottom = 2180,
                clickable = true,
                editable = false,
                scrollable = false,
                focused = false
            )
        )
        if (!postedComment.isNullOrBlank()) {
            nodes += UiNode(
                index = 3,
                text = postedComment,
                contentDesc = "",
                resourceId = "",
                className = "android.widget.TextView",
                left = 80,
                top = 1500,
                right = 900,
                bottom = 1600,
                clickable = false,
                editable = false,
                scrollable = false,
                focused = false
            )
        }
        return ScreenSnapshot(
            packageName = "com.instagram.android",
            screenWidth = 1080,
            screenHeight = 2340,
            nodes = nodes
        )
    }

    @Test
    fun blocksDuplicateCommentTypeAndSecondPostTap() {
        val guard = ActionGuard()
        val emptyBefore = commentSheetSnapshot("Add a comment...", showingHint = true)
        val typedState = commentSheetSnapshot("عالی بود", showingHint = false)
        val emptyAfterPost = commentSheetSnapshot("Add a comment...", showingHint = true)

        val typeAction = AgentAction.Type(text = "عالی بود", x = 470, y = 2115, submit = false)
        assertNull(guard.checkBeforeExecution(typeAction, emptyBefore))
        guard.recordExecuted(typeAction, emptyBefore, typedState, succeeded = true)

        val postTap = AgentAction.Tap(x = 960, y = 2115, label = "Post")
        assertTrue(guard.isSubmissionAction(postTap, typedState))
        assertNull(guard.checkBeforeExecution(postTap, typedState))
        val outcome = guard.recordExecuted(postTap, typedState, emptyAfterPost, succeeded = true)
        assertTrue(outcome.contains("CONFIRMED SENT"))

        val duplicateType = guard.checkBeforeExecution(typeAction, emptyAfterPost)
        assertNotNull(duplicateType)
        assertTrue(duplicateType!!.contains("BLOCKED DUPLICATE"))

        val duplicatePostTap = guard.checkBeforeExecution(postTap, emptyAfterPost)
        assertNotNull(duplicatePostTap)
        assertTrue(duplicatePostTap!!.contains("BLOCKED DUPLICATE"))
    }

    @Test
    fun confirmsSentWhenPostedCommentAppearsOnScreen() {
        val guard = ActionGuard()
        val typedState = commentSheetSnapshot("Nice post!", showingHint = false)
        val postedVisible = commentSheetSnapshot("Add a comment...", showingHint = true, postedComment = "Nice post!")

        val typeAction = AgentAction.Type(text = "Nice post!", submit = true)
        val outcome = guard.recordExecuted(typeAction, typedState, postedVisible, succeeded = true)
        assertTrue(outcome.contains("CONFIRMED SENT"))
    }
}
