package com.todorant.ui

import androidx.compose.ui.unit.dp
import com.todorant.ui.screens.AddMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WindowLayoutTest {
    @Test
    fun layoutFollowsTheWindow() {
        // Phone portrait, Pixel Fold's cover screen: bottom bar, full-screen editor
        assertEquals(WindowLayout(false, 0.dp), windowLayout(411.dp, 914.dp, onboarding = false))
        // Landscape phone: rail, but too short for the column
        assertEquals(WindowLayout(true, 0.dp), windowLayout(914.dp, 411.dp, onboarding = false))
        // Unfolded Pixel Fold: the column starts at the hinge
        assertEquals(WindowLayout(true, 420.dp), windowLayout(840.dp, 701.dp, onboarding = false))
        // 7" tablet or an upright foldable: the list would be narrower than a phone's, so the editor stays full screen
        assertEquals(WindowLayout(true, 0.dp), windowLayout(600.dp, 960.dp, onboarding = false))
        assertEquals(WindowLayout(true, 0.dp), windowLayout(701.dp, 840.dp, onboarding = false))
        // Portrait 10" tablet: just enough
        assertEquals(WindowLayout(true, 400.dp), windowLayout(800.dp, 1280.dp, onboarding = false))
        assertEquals(WindowLayout(false, 0.dp), windowLayout(599.dp, 900.dp, onboarding = false))
        // Tablet: the column stops at 440 dp
        assertEquals(WindowLayout(true, 440.dp), windowLayout(1280.dp, 800.dp, onboarding = false))
        // The tutorial keeps the full-screen editor
        assertEquals(WindowLayout(true, 0.dp), windowLayout(1280.dp, 800.dp, onboarding = true))
    }

    @Test
    fun routesOpenEditors() {
        assertEquals(Editor(AddMode.add), editorFor("add?date=&text="))
        assertEquals(Editor(AddMode.add, date = "2026-11-30", text = "Buy milk & eggs #home"), editorFor("add?date=2026-11-30&text=Buy%20milk%20%26%20eggs%20%23home"))
        assertEquals(Editor(AddMode.add), editorFor("add"))
        assertEquals(Editor(AddMode.edit, "abc"), editorFor("edit/abc"))
        assertEquals(Editor(AddMode.breakdown, "abc"), editorFor("breakdown/abc"))
        assertNull(editorFor("planning"))
        assertNull(editorFor("addEpic/abc"))
        // Equal editors are the same screen; reopening one still starts a fresh form
        assertNotEquals(Editor(AddMode.add).serial, Editor(AddMode.add).serial)
    }
}
