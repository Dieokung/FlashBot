package com.smartmacro.app

import com.smartmacro.app.data.ActionType
import com.smartmacro.app.data.MacroAction
import org.junit.Assert.assertEquals
import org.junit.Test

class MacroActionJsonTest {
    @Test fun roundTripKeepsAllFields() {
        val list = listOf(
            MacroAction(ActionType.TAP, 10f, 20f, delayMs = 5),
            MacroAction(ActionType.SWIPE, 1f, 2f, 3f, 4f, 300, 50),
            MacroAction(ActionType.FIND_TEXT, text = "OK", timeoutMs = 1000, tapOnFound = true, gotoFound = 3, gotoMissing = 0),
            MacroAction(ActionType.REPEAT, count = 4, gotoFound = 1),
            MacroAction(ActionType.KEY, keyCode = 29, text = "a", delayMs = 10)
        )
        assertEquals(list, MacroAction.listFromJson(MacroAction.listToJson(list)))
    }
    @Test fun oldJsonWithoutNewFieldsStillLoads() {
        val old = """[{"type":"TAP","x":1.0,"y":2.0}]"""
        assertEquals(ActionType.TAP, MacroAction.listFromJson(old)[0].type)
    }
}
