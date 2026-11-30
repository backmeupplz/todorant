package com.todorant.ui.screens

import com.todorant.data.Todo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AddTodoSaveTest {
    @Test fun moved() {
        val todo = Todo(id = "a", monthAndYear = "2026-11", date = "")
        assertFalse(isMoved(todo, "2026-11", null))
        assertTrue(isMoved(todo, "2026-11", "05"))
        assertTrue(isMoved(todo, "2026-12", null))
    }

    @Test fun acceptsOnSave() {
        val inbox = Todo(id = "a", delegatorId = "boss")
        assertTrue(acceptsOnSave(inbox, inbox, "me", "2026-11"))
        assertFalse(acceptsOnSave(inbox, inbox.copy(delegateAccepted = true), "me", "2026-11"))
        assertFalse(acceptsOnSave(inbox.copy(delegatorId = "me"), inbox, "me", "2026-11"))
        assertFalse(acceptsOnSave(inbox.copy(delegatorId = null), inbox, "me", "2026-11"))
        assertFalse(acceptsOnSave(inbox.copy(monthAndYear = "2026-11"), inbox, "me", "2026-11"))
        assertFalse(acceptsOnSave(inbox, inbox, "me", ""))
        assertTrue(acceptsOnSave(inbox.copy(date = "", monthAndYear = ""), inbox, "me", "2026-11"))
        assertFalse(acceptsOnSave(inbox, inbox, null, "2026-11"))
    }
}
