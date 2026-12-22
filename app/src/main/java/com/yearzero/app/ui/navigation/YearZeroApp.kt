package com.yearzero.app.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.yearzero.app.core.notifications.OpenTab
import com.yearzero.app.core.ui.icons.PirateIcons
import com.yearzero.app.core.ui.motion.GlideNavBar
import com.yearzero.app.core.ui.motion.GlideTab
import com.yearzero.app.core.ui.motion.LocalVoyageEffects
import com.yearzero.app.core.ui.motion.LocalVoyageCue
import com.yearzero.app.core.ui.motion.VoyageCue
import com.yearzero.app.feature.deck.DeckScreen
import com.yearzero.app.ui.discipline.AppLimitsScreen
import com.yearzero.app.ui.discipline.DisciplineScreen
import com.yearzero.app.ui.health.HealthScreen
import com.yearzero.app.ui.health.WorkoutScreen
import com.yearzero.app.ui.nila.AiSettingsScreen
import com.yearzero.app.ui.nila.ChatScreen
import com.yearzero.app.ui.nila.NilaScreen
import com.yearzero.app.ui.nila.NoteScreen
import com.yearzero.app.ui.nila.NotesScreen
import com.yearzero.app.ui.readiness.ShipReadinessScreen
import com.yearzero.app.ui.vault.AccountsScreen
import com.yearzero.app.ui.vault.AddTransactionScreen
import com.yearzero.app.ui.vault.BackupScreen
import com.yearzero.app.ui.vault.BillsScreen
import com.yearzero.app.ui.vault.BudgetsScreen
import com.yearzero.app.ui.vault.CaptureSettingsScreen
import com.yearzero.app.ui.vault.GoalsScreen
import com.yearzero.app.ui.vault.HistoryScreen
import com.yearzero.app.ui.vault.LockSettingsScreen
import com.yearzero.app.ui.vault.NetWorthScreen
import com.yearzero.app.ui.vault.ReviewScreen
import com.yearzero.app.ui.vault.VaultHomeScreen
import com.yearzero.app.ui.vault.VaultRoute
import com.yearzero.app.ui.voyage.CardsScreen
import com.yearzero.app.ui.voyage.KnowledgeSearchScreen
import com.yearzero.app.ui.voyage.RoadmapScreen
import com.yearzero.app.ui.voyage.TopicScreen
import com.yearzero.app.ui.voyage.VoyageScreen

/** The five One Piece tabs (Architecture.md section 6). */
enum class Destination(val route: String, val label: String, val icon: ImageVector) {
    Deck("deck", "Deck", PirateIcons.ExplorerShip),
    Nila("nila", "Nila", PirateIcons.SignalLantern),
    Voyage("voyage", "Voyage", PirateIcons.TreasureMap),
    Discipline("discipline", "Discipline", PirateIcons.LogPose),
    Vault("vault", "Vault", PirateIcons.TreasureChest)
}

private const val ROUTE_READINESS = "readiness"
private const val ROUTE_APP_LIMITS = "app_limits"
private const val ROUTE_HEALTH = OpenTab.HEALTH
private const val ROUTE_WORKOUT = "discipline_workout"
private const val ROUTE_NOTES = "nila_notes"
private const val ROUTE_AI = "nila_ai"
private const val ROUTE_CARDS = "voyage_cards"
private const val ROUTE_SEARCH = "voyage_search"
const val ROUTE_VAULT_ADD = "vault_add"
const val ROUTE_VAULT_ACCOUNTS = "vault_accounts"
const val ROUTE_VAULT_CAPTURE = "vault_capture"
const val ROUTE_VAULT_BUDGETS = "vault_budgets"
const val ROUTE_VAULT_GOALS = "vault_goals"
const val ROUTE_VAULT_WORTH = "vault_worth"
const val ROUTE_VAULT_BACKUP = "vault_backup"
const val ROUTE_VAULT_LOCK = "vault_lock"

private val ID_ARGUMENT = listOf(navArgument("id") { type = NavType.LongType })
private fun NavBackStackEntry.id(): Long = arguments?.getLong("id") ?: 0L

/**
 * Which tab to highlight: the last tab home in the back stack, so a screen highlights the tab it
 * was opened from (the Deck's permission card opens Ship readiness under the Deck). The start
 * destination is the first tab, so it is the answer when no other tab home is in the stack.
 */
internal fun tabIndexFor(stackRoutes: List<String?>, tabRoutes: List<String>): Int =
    stackRoutes.asReversed().firstNotNullOfOrNull { route -> tabRoutes.indexOf(route).takeIf { it >= 0 } } ?: 0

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
    val backStack by navController.currentBackStack.collectAsState()
    val selected = tabIndexFor(backStack.map { it.destination.route }, Destination.entries.map { it.route })
    val playCue = LocalVoyageCue.current
    val motion = LocalVoyageEffects.current.motion

    LaunchedEffect(requestedTab) {
        val tab = requestedTab ?: return@LaunchedEffect
        if (tab == OpenTab.HEALTH) {
            navController.openTab(Destination.Discipline.route)
            navController.navigate(ROUTE_HEALTH) { launchSingleTop = true }
        } else if (OpenTab.isVaultScreen(tab)) {
            navController.openTab(Destination.Vault.route)
            navController.navigate(tab)
        } else {
            Destination.entries.firstOrNull { it.route == tab }?.let { navController.openTab(it.route) }
        }
        onTabRequestHandled()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            GlideNavBar(
                tabs = Destination.entries.map { GlideTab(it.label, it.icon) },
                selectedIndex = selected,
                onSelect = { index ->
                    playCue(VoyageCue.TAP)
                    val route = Destination.entries[index].route
                    // Tapping the tab you are on goes back to its home screen.
                    if (index == selected) navController.popBackStack(route, inclusive = false)
                    else navController.openTab(route)
                }
            )
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Destination.Deck.route,
            modifier = Modifier.padding(padding),
            enterTransition = { if (motion) fadeIn(tween(220)) else EnterTransition.None },
            exitTransition = { if (motion) fadeOut(tween(120)) else ExitTransition.None },
            popEnterTransition = { if (motion) fadeIn(tween(180)) else EnterTransition.None },
            popExitTransition = { if (motion) fadeOut(tween(120)) else ExitTransition.None }
        ) {
            composable(Destination.Deck.route) {
                DeckScreen(
                    onOpenReadiness = { navController.navigate(ROUTE_READINESS) },
                    onOpenDiscipline = { navController.openTab(Destination.Discipline.route) },
                    onOpenTopic = { navController.navigate("voyage_topic/$it") },
                    onOpenNila = { navController.openTab(Destination.Nila.route) }
                )
            }
            composable(Destination.Nila.route) {
                NilaScreen(
                    onOpenThread = { navController.navigate("nila_chat/$it") },
                    onOpenNotes = { navController.navigate(ROUTE_NOTES) },
                    onOpenAi = { navController.navigate(ROUTE_AI) }
                )
            }
            composable("nila_chat/{id}", ID_ARGUMENT) { ChatScreen(it.id(), onBack = { navController.popBackStack() }) }
            composable(ROUTE_NOTES) {
                NotesScreen(onBack = { navController.popBackStack() }, onOpenNote = { navController.navigate("nila_note/$it") })
            }
            composable("nila_note/{id}", ID_ARGUMENT) { NoteScreen(it.id(), onBack = { navController.popBackStack() }) }
            composable(ROUTE_AI) { AiSettingsScreen(onBack = { navController.popBackStack() }) }
            composable(Destination.Voyage.route) {
                VoyageScreen(
                    onOpenRoadmap = { navController.navigate("voyage_roadmap/$it") },
                    onOpenTopic = { navController.navigate("voyage_topic/$it") },
                    onOpenCards = { navController.navigate(ROUTE_CARDS) },
                    onOpenSearch = { navController.navigate(ROUTE_SEARCH) }
                )
            }
            composable(ROUTE_SEARCH) {
                KnowledgeSearchScreen(onBack = { navController.popBackStack() }, onOpenNote = { navController.navigate("nila_note/$it") })
            }
            composable("voyage_roadmap/{id}", ID_ARGUMENT) {
                RoadmapScreen(it.id(), onBack = { navController.popBackStack() }, onOpenTopic = { id -> navController.navigate("voyage_topic/$id") })
            }
            composable("voyage_topic/{id}", ID_ARGUMENT) { TopicScreen(it.id(), onBack = { navController.popBackStack() }) }
            composable(ROUTE_CARDS) { CardsScreen(onBack = { navController.popBackStack() }) }
            composable(Destination.Discipline.route) {
                DisciplineScreen(
                    onOpenReadiness = { navController.navigate(ROUTE_READINESS) },
                    onOpenAppLimits = { navController.navigate(ROUTE_APP_LIMITS) },
                    onOpenHealth = { navController.navigate(ROUTE_HEALTH) }
                )
            }
            composable(ROUTE_HEALTH) {
                HealthScreen(
                    onBack = { navController.popBackStack() },
                    onOpenWorkout = { navController.navigate(ROUTE_WORKOUT) { launchSingleTop = true } }
                )
            }
            composable(ROUTE_WORKOUT) { WorkoutScreen(onBack = { navController.popBackStack() }) }
            composable(ROUTE_READINESS) { ShipReadinessScreen(onBack = { navController.popBackStack() }) }
            composable(ROUTE_APP_LIMITS) { AppLimitsScreen(onBack = { navController.popBackStack() }) }
            composable(Destination.Vault.route) {
                VaultRoute { state, vm ->
                    VaultHomeScreen(state, vm, onOpen = { navController.navigate(it) })
                }
            }
            composable(ROUTE_VAULT_ADD) {
                VaultRoute { state, vm -> AddTransactionScreen(state, vm, onBack = { navController.popBackStack() }, onSaved = { navController.popBackStack() }) }
            }
            composable(OpenTab.VAULT_HISTORY) {
                VaultRoute { state, vm ->
                    HistoryScreen(state, vm, onAdd = { navController.navigate(ROUTE_VAULT_ADD) }, onBack = { navController.popBackStack() })
                }
            }
            composable("${OpenTab.VAULT_REVIEW}?payment={payment}", listOf(navArgument("payment") { nullable = true })) { entry ->
                VaultRoute { state, vm ->
                    ReviewScreen(state, vm, onBack = { navController.popBackStack() }, onSettings = { navController.navigate(ROUTE_VAULT_CAPTURE) },
                        reviewPaymentId = entry.arguments?.getString("payment"), onReviewPaymentShown = { entry.arguments?.remove("payment") })
                }
            }
            composable(ROUTE_VAULT_CAPTURE) {
                VaultRoute { state, vm -> CaptureSettingsScreen(state, vm, onBack = { navController.popBackStack() }) }
            }
            composable(ROUTE_VAULT_ACCOUNTS) { VaultRoute { state, vm -> AccountsScreen(state, vm, onBack = { navController.popBackStack() }) } }
            composable(ROUTE_VAULT_BUDGETS) { VaultRoute { state, vm -> BudgetsScreen(state, vm, onBack = { navController.popBackStack() }) } }
            composable(ROUTE_VAULT_GOALS) { VaultRoute { state, vm -> GoalsScreen(state, vm, onBack = { navController.popBackStack() }) } }
            composable(OpenTab.VAULT_BILLS) { VaultRoute { state, vm -> BillsScreen(state, vm, onBack = { navController.popBackStack() }) } }
            composable(ROUTE_VAULT_WORTH) { VaultRoute { state, vm -> NetWorthScreen(state, vm, onBack = { navController.popBackStack() }) } }
            composable(ROUTE_VAULT_BACKUP) { VaultRoute { state, vm -> BackupScreen(state, vm, onBack = { navController.popBackStack() }) } }
            composable(ROUTE_VAULT_LOCK) { VaultRoute { _, vm -> LockSettingsScreen(vm, onBack = { navController.popBackStack() }) } }
        }
    }
}
