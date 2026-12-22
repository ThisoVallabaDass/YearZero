package com.yearzero.app.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class TabIndexTest {
    private val tabs = listOf("deck", "nila", "voyage", "discipline", "vault")

    @Test
    fun aScreenHighlightsTheTabItWasOpenedFrom() {
        // The Deck's permission card opens Ship readiness on the Deck's stack.
        assertEquals(0, tabIndexFor(listOf(null, "deck", "readiness"), tabs))
        // The same screen opened from Discipline stays under Discipline.
        assertEquals(3, tabIndexFor(listOf(null, "deck", "discipline", "readiness"), tabs))
        // A note opened from Voyage search keeps Voyage highlighted.
        assertEquals(2, tabIndexFor(listOf(null, "deck", "voyage", "voyage_search", "nila_note/{id}"), tabs))
    }

    @Test
    fun tabHomesAndAnEmptyStack() {
        assertEquals(4, tabIndexFor(listOf(null, "deck", "vault", "vault_add"), tabs))
        assertEquals(1, tabIndexFor(listOf(null, "deck", "nila"), tabs))
        assertEquals(0, tabIndexFor(emptyList(), tabs))
    }
}
