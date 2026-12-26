package com.yearzero.app.feature.deck.captain

import androidx.compose.ui.graphics.vector.ImageVector
import com.yearzero.app.core.ui.icons.PirateIcons

/** Everywhere the deck can take you. Each is a page the app already has; the ship adds none of its own. */
enum class Heading(val title: String, val about: String, val icon: ImageVector) {
    NILA("Nila", "Talk with your guide", PirateIcons.NilaMoon),
    MAP("Map", "Your course, day by day", PirateIcons.TreasureMap),
    NOTES("Notes", "Your notebook", PirateIcons.Notebook),
    VOYAGE("Voyage", "Roadmaps and lessons", PirateIcons.TreasureMap),
    CARDS("Study cards", "Cards due for review", PirateIcons.Cards),
    DISCIPLINE("Discipline", "Focus, water and screen time", PirateIcons.LogPose),
    HEALTH("Gym & food", "Workouts and meals", PirateIcons.Anvil),
    VAULT("Vault", "Money, bills and goals", PirateIcons.TreasureChest),
    READINESS("Ship readiness", "Permissions and systems", PirateIcons.ExplorerShip),
    LIBRARY("Library", "Your notes, lessons and research", PirateIcons.Notebook),
    SEARCH("Search", "Everything you have learned and noted", PirateIcons.Spyglass),
    APP_LIMITS("App limits", "How long each app may stay open", PirateIcons.LogPose);

    companion object {
        /** Round the captain's wheel, clockwise from the top: only pages without a tab of their own. */
        val WHEEL = listOf(NOTES, CARDS, HEALTH, READINESS)
    }
}
