package com.yearzero.app.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavHostController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.yearzero.app.core.ui.icons.PirateIcons
import com.yearzero.app.core.ui.motion.GlideNavBar
import com.yearzero.app.core.ui.motion.GlideTab
import com.yearzero.app.feature.deck.DeckScreen
import com.yearzero.app.ui.discipline.AppLimitsScreen
import com.yearzero.app.ui.discipline.DisciplineScreen
import com.yearzero.app.ui.placeholder.ComingAboard
import com.yearzero.app.ui.readiness.ShipReadinessScreen

/** The five One Piece tabs (Architecture.md section 6). */
enum class Destination(val route: String, val label: String, val icon: ImageVector) {
    Deck("deck", "Deck", PirateIcons.StrawHat),
    Nila("nila", "Nila", PirateIcons.SnailPhone),
    Voyage("voyage", "Voyage", PirateIcons.TreasureMap),
    Discipline("discipline", "Discipline", PirateIcons.LogPose),
    Vault("vault", "Vault", PirateIcons.TreasureChest)
}

private const val ROUTE_READINESS = "readiness"
private const val ROUTE_APP_LIMITS = "app_limits"

/** Sub-screens highlight the tab they belong to. */
private fun tabFor(route: String?): Destination = when (route) {
    ROUTE_READINESS, ROUTE_APP_LIMITS -> Destination.Discipline
    else -> Destination.entries.firstOrNull { it.route == route } ?: Destination.Deck
}

private fun NavHostController.openTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
fun YearZeroApp(requestedTab: String? = null, onTabRequestHandled: () -> Unit = {}) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val selected = tabFor(backStack?.destination?.route).ordinal

    LaunchedEffect(requestedTab) {
        val tab = requestedTab ?: return@LaunchedEffect
        Destination.entries.firstOrNull { it.route == tab }?.let { navController.openTab(it.route) }
        onTabRequestHandled()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            GlideNavBar(
                tabs = Destination.entries.map { GlideTab(it.label, it.icon) },
                selectedIndex = selected,
                onSelect = { index -> navController.openTab(Destination.entries[index].route) }
            )
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Destination.Deck.route,
            modifier = Modifier.padding(padding)
        ) {
            composable(Destination.Deck.route) {
                DeckScreen(
                    onOpenReadiness = { navController.navigate(ROUTE_READINESS) },
                    onOpenDiscipline = { navController.openTab(Destination.Discipline.route) }
                )
            }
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
                DisciplineScreen(
                    onOpenReadiness = { navController.navigate(ROUTE_READINESS) },
                    onOpenAppLimits = { navController.navigate(ROUTE_APP_LIMITS) }
                )
            }
            composable(ROUTE_READINESS) { ShipReadinessScreen(onBack = { navController.popBackStack() }) }
            composable(ROUTE_APP_LIMITS) { AppLimitsScreen(onBack = { navController.popBackStack() }) }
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
