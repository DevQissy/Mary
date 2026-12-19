package com.devqissy.mariaagent.llm

import com.devqissy.mariaagent.model.AgentAction
import com.devqissy.mariaagent.model.UiNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionParserTest {

    private val sampleNodes = listOf(
        UiNode(
            index = 1,
            text = "Search",
            contentDesc = "",
            resourceId = "com.app:id/search_box",
            className = "android.widget.EditText",
            left = 100,
            top = 200,
            right = 900,
            bottom = 320,
            clickable = true,
            editable = true,
            scrollable = false,
            focused = false
        ),
        UiNode(
            index = 2,
            text = "Wi-Fi",
            contentDesc = "",
            resourceId = "",
            className = "android.widget.TextView",
            left = 40,
            top = 500,
            right = 440,
            bottom = 600,
            clickable = true,
            editable = false,
            scrollable = false,
            focused = false
        )
    )

    @Test
    fun parsesPlainTapJsonAndClampsCoordinates() {
        val raw = """{"thought":"روی دکمه وای‌فای کلیک می‌کنم","action":"tap","x":240,"y":550,"label":"Wi-Fi"}"""
        val decision = ActionParser.parse(raw, sampleNodes, screenWidth = 1080, screenHeight = 2400)

        assertEquals("روی دکمه وای‌فای کلیک می‌کنم", decision.thought)
        val action = decision.action as AgentAction.Tap
        assertEquals(240, action.x)
        assertEquals(550, action.y)
        assertEquals("Wi-Fi", action.label)
    }

    @Test
    fun resolvesCoordinatesFromNodeIndexWhenOmitted() {
        val raw = """
            ```json
            {"thought":"تایپ در فیلد جستجو","action":"type","node":1,"text":"هوای تهران","submit":true}
            ```
        """.trimIndent()
        val decision = ActionParser.parse(raw, sampleNodes, screenWidth = 1080, screenHeight = 2400)

        val action = decision.action as AgentAction.Type
        assertEquals("هوای تهران", action.text)
        assertEquals(500, action.x)
        assertEquals(260, action.y)
        assertTrue(action.submit)
    }

    @Test
    fun extractsJsonWrappedInExtraText() {
        val raw = "Sure, here is the next step:\n{\"thought\":\"اسکرول به پایین\",\"action\":\"swipe\",\"x1\":540,\"y1\":1800,\"x2\":540,\"y2\":500}\nDone."
        val decision = ActionParser.parse(raw, screenWidth = 1080, screenHeight = 2400)

        val action = decision.action as AgentAction.Swipe
        assertEquals(540, action.x1)
        assertEquals(1800, action.y1)
        assertEquals(540, action.x2)
        assertEquals(500, action.y2)
    }

    @Test
    fun parsesOpenAppAndDoneActions() {
        val openDecision = ActionParser.parse("""{"thought":"باز کردن تنظیمات","action":"open_app","app":"Settings"}""")
        assertEquals(AgentAction.OpenApp("Settings"), openDecision.action)

        val doneDecision = ActionParser.parse("""{"thought":"کار تمام شد","action":"done","message":"وای‌فای بررسی شد"}""")
        assertEquals(AgentAction.Done("وای‌فای بررسی شد"), doneDecision.action)
    }

    @Test(expected = IllegalArgumentException::class)
    fun throwsOnUnknownAction() {
        ActionParser.parse("""{"thought":"test","action":"teleport"}""")
    }

    @Test(expected = IllegalArgumentException::class)
    fun throwsWhenNoJsonObjectPresent() {
        ActionParser.parse("just plain text without json")
    }
}
