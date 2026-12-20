package com.yearzero.app.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.yearzero.app.core.ui.icons.PirateIcons
import com.yearzero.app.core.ui.motion.GlideNavBar
import com.yearzero.app.core.ui.motion.GlideTab
import com.yearzero.app.feature.deck.DeckScreen
import com.yearzero.app.ui.placeholder.ComingAboard

/** The five One Piece tabs (Architecture.md section 6). */
enum class Destination(val route: String, val label: String, val icon: ImageVector) {
    Deck("deck", "Deck", PirateIcons.StrawHat),
    Nila("nila", "Nila", PirateIcons.SnailPhone),
    Voyage("voyage", "Voyage", PirateIcons.TreasureMap),
    Discipline("discipline", "Discipline", PirateIcons.LogPose),
    Vault("vault", "Vault", PirateIcons.TreasureChest)
}

@Composable
fun YearZeroApp() {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val selected = Destination.entries.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            GlideNavBar(
                tabs = Destination.entries.map { GlideTab(it.label, it.icon) },
                selectedIndex = selected,
                onSelect = { index ->
                    navController.navigate(Destination.entries[index].route) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            )
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Destination.Deck.route,
            modifier = Modifier.padding(padding)
        ) {
            composable(Destination.Deck.route) { DeckScreen() }
            composable(Destination.Nila.route) {
                ComingAboard(
                    title = "Nila",
                    tagline = "Den Den Mushi: your first mate who learns your patterns.",
                    icon = PirateIcons.SnailPhone,
                    eta = "Build days 5–6",
                    items = listOf(
                        "Daily verdict: what helped you grow vs. what wasted your time",
                        "Multi-thread AI chat (Ollama first, free tiers as fallback)",
                        "Captain's Log notes",
                        "AI provider keys, stored in the encrypted vault"
                    )
                )
            }
            composable(Destination.Voyage.route) {
                ComingAboard(
                    title = "Voyage",
                    tagline = "Treasure Map: dated learning roadmaps across the Grand Line.",
                    icon = PirateIcons.TreasureMap,
                    eta = "Build days 5–6 (library: days 9–10)",
                    items = listOf(
                        "Goal + start date → researched day-by-day roadmap",
                        "Daily topic ping, completed only after a recall check",
                        "Vivre Cards (flashcards) and Three Swords (quizzes)",
                        "Streaks, Berries XP and spaced review"
                    )
                )
            }
            composable(Destination.Discipline.route) {
                ComingAboard(
                    title = "Discipline & Health",
                    tagline = "Log Pose: hold your course from wake-up to wake-up.",
                    icon = PirateIcons.LogPose,
                    eta = "Build days 3–4 and 7",
                    items = listOf(
                        "Sleep & wake log with morning confirmation",
                        "Screen opens, app limits and focus locks",
                        "Impulse Guardian with YouTube redirect",
                        "2 L water enforcer",
                        "Gym splits and clean-eating log"
                    )
                )
            }
            composable(Destination.Vault.route) {
                ComingAboard(
                    title = "Vault",
                    tagline = "Treasure Chest: Money OS, rebuilt inside YearZero.",
                    icon = PirateIcons.TreasureChest,
                    eta = "Build day 8",
                    items = listOf(
                        "Accounts, history and capture review inbox",
                        "Budgets, goals, bills and net worth",
                        "Import of your existing Money OS .mosb backups",
                        "Fully offline: no network code allowed in this module"
                    )
                )
            }
        }
    }
}
