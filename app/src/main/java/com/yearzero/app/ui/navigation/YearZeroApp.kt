package com.yearzero.app.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import com.yearzero.app.core.ui.cabin.CabinBackdrop
import com.yearzero.app.core.ui.cabin.CabinViewport
import com.yearzero.app.core.ui.cabin.LocalCabinHeader
import com.yearzero.app.core.ui.cabin.LocalCabinViewport
import com.yearzero.app.core.ui.cabin.LocalShipTilt
import com.yearzero.app.core.ui.cabin.rememberShipTilt
import com.yearzero.app.core.ui.components.HarborScene
import kotlinx.coroutines.delay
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
import com.yearzero.app.core.ui.motion.LocalVoyageCue
import com.yearzero.app.core.ui.motion.VoyageCue
import com.yearzero.app.feature.deck.DeckScreen
import com.yearzero.app.core.ui.motion.LocalSceneSettings
import com.yearzero.app.core.ui.scene.SceneStyle
import com.yearzero.app.feature.deck.captain.DeckBackdrop
import com.yearzero.app.feature.deck.captain.DeckStage
import com.yearzero.app.feature.deck.captain.DeckObject
import com.yearzero.app.feature.deck.captain.Heading
import com.yearzero.app.feature.deck.captain.reducedMotion
import com.yearzero.app.feature.deck.captain.rememberDeckStage
import com.yearzero.app.feature.nila.cabin.CabinObject
import com.yearzero.app.feature.nila.cabin.CabinOrders
import com.yearzero.app.feature.nila.cabin.CabinScreen
import com.yearzero.app.feature.nila.cabin.CabinStage
import com.yearzero.app.feature.nila.cabin.CaptainsCabinBackdrop
import com.yearzero.app.feature.nila.cabin.rememberCabinStage
import com.yearzero.app.ui.discipline.AppLimitsScreen
import com.yearzero.app.ui.discipline.DisciplineScreen
import com.yearzero.app.ui.health.HealthScreen
import com.yearzero.app.ui.health.WorkoutScreen
import com.yearzero.app.ui.nila.AiSettingsScreen
import com.yearzero.app.ui.nila.ChatScreen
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

/** The five tabs (Architecture.md section 6), and what each shows outside the cabin windows. */
enum class Destination(val route: String, val label: String, val icon: ImageVector, val scene: HarborScene) {
    Deck("deck", "Deck", PirateIcons.ExplorerShip, HarborScene.SHIP),
    Nila("nila", "Nila", PirateIcons.NilaMoon, HarborScene.BEACON),
    Voyage("voyage", "Voyage", PirateIcons.TreasureMap, HarborScene.MAP),
    Discipline("discipline", "Discipline", PirateIcons.LogPose, HarborScene.LIGHTHOUSE),
    Vault("vault", "Vault", PirateIcons.TreasureChest, HarborScene.TREASURE)
}

private const val ROUTE_READINESS = "readiness"
private const val ROUTE_APP_LIMITS = "app_limits"
private const val ROUTE_HEALTH = OpenTab.HEALTH
private const val ROUTE_WORKOUT = "discipline_workout"
private const val ROUTE_NOTES = "nila_notes"
private const val ROUTE_AI = "nila_ai"
private const val ROUTE_CARDS = "voyage_cards"
private const val ROUTE_LIBRARY = "ships_library"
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
    val current by navController.currentBackStackEntryAsState()
    val route = current?.destination?.route
    // Each subpage remembers the tab that opened it, including after state restoration.
    val selected = remember(current) {
        val entry = current ?: return@remember 0
        val previous = navController.previousBackStackEntry
        val parent = previous?.savedStateHandle?.get<String>(OWNER_TAB) ?: previous?.destination?.route
        val owner = entry.savedStateHandle.get<String>(OWNER_TAB) ?: parent
        val index = tabIndexFor(listOf(owner, route), TabRoutes)
        entry.savedStateHandle[OWNER_TAB] = TabRoutes[index]
        index
    }
    val playCue = LocalVoyageCue.current
    val motion = !reducedMotion()
    val stage = rememberDeckStage()
    val options = LocalSceneSettings.current
    val onDeck = route == Destination.Deck.route
    val spatial = onDeck && options.style != SceneStyle.LIST
    // The Captain's Cabin is loaded when Nila's tab opens and let go of when another tab does.
    val cabin = rememberCabinStage()
    val inCabin = route == Destination.Nila.route && options.style != SceneStyle.LIST
    val aboard = options.style != SceneStyle.LIST && selected == Destination.Nila.ordinal
    // While the screen turns, navigation passes through the Deck for a moment; that is not leaving.
    LaunchedEffect(aboard) { if (!aboard) { delay(400); cabin.close() } }
    LaunchedEffect(options.style, onDeck) {
        if (options.style == SceneStyle.LIST) {
            if (stage.show != DeckStage.Show.CLOSED) stage.close()
            return@LaunchedEffect
        }
        if (onDeck && stage.leaving) stage.arrive()
        if (!onDeck && !stage.leaving) stage.depart(null)
    }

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

    // The cabin turns toward the selected tab and steps forward when a page opens from it.
    val look = animateFloatAsState(
        (selected - (Destination.entries.size - 1) / 2f) / 2f,
        if (motion) spring(dampingRatio = .85f, stiffness = Spring.StiffnessVeryLow) else snap(), label = "cabinLook")
    val onTabHome = route in TabRoutes
    val focus = animateFloatAsState(if (onTabHome) 0f else 1f, if (motion) tween(420) else snap(), label = "cabinFocus")
    // On Nila's tab the moon floats in the cabin, so the hanging one steps aside.
    val lantern = animateFloatAsState(if (selected == Destination.Nila.ordinal) 0f else 1f, if (motion) tween(500) else snap(), label = "cabinLantern")
    val viewport = remember { CabinViewport() }
    val tilt = rememberShipTilt(motion && (!spatial || options.style == SceneStyle.SCENE))

    Box(Modifier.fillMaxSize()) {
        // Keep a loaded surface across tab switches, but never create one for a deep link or list mode.
        if (options.style != SceneStyle.LIST && (spatial || stage.show != DeckStage.Show.CLOSED)) {
            DeckBackdrop(stage, options, spatial, tilt, Modifier.fillMaxSize())
        }
        if (inCabin || (aboard && cabin.show != CabinStage.Show.CLOSED)) {
            CaptainsCabinBackdrop(cabin, options, inCabin, tilt, Modifier.fillMaxSize())
        }
        // These places are dark in every theme, and go on behind the status bar.
        val night = route == "nila_talk" || route == "nila_chat/{id}"
        val dim = night || route == ROUTE_LIBRARY || route == "navigation_room"
        if (dim || inCabin) com.yearzero.app.feature.nila.cabin.LightStatusIcons()
        if (dim) Box(Modifier.fillMaxSize().background(if (night) Color(0xFF0B192D) else Color(0xFF1B100B)))
        else if (!spatial && !inCabin) CabinBackdrop(
            Destination.entries[selected].scene, Modifier.fillMaxSize(),
            look = { look.value }, focus = { focus.value }, lantern = { lantern.value }, tilt = tilt
        )
        CompositionLocalProvider(LocalCabinHeader provides true, LocalCabinViewport provides viewport, LocalShipTilt provides tilt) {
            Scaffold(
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onBackground,
                bottomBar = {
                    GlideNavBar(
                        tabs = Destination.entries.map { GlideTab(it.label, it.icon) },
                        selectedIndex = selected,
                        onSelect = { index ->
                            playCue(VoyageCue.TAP)
                            val route = Destination.entries[index].route
                            // Tapping the tab you are on goes back to its home screen.
                            if (index == selected && spatial) {
                                stage.touch(true)
                                stage.touch(false)
                                if (!stage.quiet || stage.astray) stage.home()
                                else stage.visit(DeckObject.JOURNAL)
                            } else if (index == selected && inCabin) {
                                cabin.touch(true)
                                cabin.touch(false)
                                if (!cabin.quiet || cabin.astray) cabin.home() else navController.navigate("nila_talk")
                            } else if (index == selected) navController.popBackStack(route, inclusive = false)
                            else navController.openTab(route)
                        }
                    )
                }
            ) { padding ->
                // Consuming the bars' padding stops a page's imePadding from counting the helm console twice.
                CabinNavHost(navController, stage, cabin, motion, Modifier.padding(padding).consumeWindowInsets(padding).onGloballyPositioned {
                    val bounds = it.boundsInRoot()
                    viewport.top = bounds.top
                    viewport.bottom = bounds.bottom
                })
            }
        }
    }
}

private const val OWNER_TAB = "yearzero_owner_tab"
private val TabRoutes = Destination.entries.map { it.route }

/** +1 or -1 when moving between two tab homes (by their order), null for any other move. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.tabStep(): Int? {
    val from = TabRoutes.indexOf(initialState.destination.route)
    val to = TabRoutes.indexOf(targetState.destination.route)
    return if (from >= 0 && to >= 0) (if (to >= from) 1 else -1) else null
}

private val Turn = tween<IntOffset>(380, easing = FastOutSlowInEasing)
private val TurnScale = tween<Float>(380, easing = FastOutSlowInEasing)

/** Between tabs the page slides like turning to another part of the cabin. */
private fun turnIn(step: Int): EnterTransition =
    slideInHorizontally(Turn) { it * step / 3 } + scaleIn(TurnScale, initialScale = .94f) + fadeIn(tween(260))

private fun turnOut(step: Int): ExitTransition =
    slideOutHorizontally(Turn) { -it * step / 3 } + scaleOut(TurnScale, targetScale = .94f) + fadeOut(tween(200))

@Composable
private fun CabinNavHost(navController: NavHostController, stage: DeckStage, cabin: CabinStage, motion: Boolean, modifier: Modifier) {
        val go = { heading: Heading ->
            when (heading) {
                Heading.MAP -> navController.navigate("navigation_room") { launchSingleTop = true }
                Heading.NILA -> navController.openTab(Destination.Nila.route)
                Heading.VOYAGE -> navController.openTab(Destination.Voyage.route)
                Heading.VAULT -> navController.openTab(Destination.Vault.route)
                Heading.DISCIPLINE -> navController.openTab(Destination.Discipline.route)
                Heading.HEALTH -> navController.navigate(ROUTE_HEALTH)
                Heading.NOTES -> navController.navigate(ROUTE_NOTES)
                Heading.CARDS -> navController.navigate(ROUTE_CARDS)
                Heading.LIBRARY -> navController.navigate(ROUTE_LIBRARY) { launchSingleTop = true }
                Heading.SEARCH -> navController.navigate(ROUTE_SEARCH)
                Heading.READINESS -> navController.navigate(ROUTE_READINESS)
                Heading.APP_LIMITS -> navController.navigate(ROUTE_APP_LIMITS)
            }
        }
        NavHost(
            navController = navController,
            startDestination = Destination.Deck.route,
            modifier = modifier,
            // Opening a page walks forward (the old page grows past us, the new one comes closer);
            // going back walks the other way.
            enterTransition = {
                val step = tabStep()
                when {
                    !motion -> EnterTransition.None
                    step != null -> turnIn(step)
                    else -> scaleIn(TurnScale, initialScale = .9f) + fadeIn(tween(280))
                }
            },
            exitTransition = {
                val step = tabStep()
                when {
                    !motion -> ExitTransition.None
                    step != null -> turnOut(step)
                    else -> scaleOut(TurnScale, targetScale = 1.08f) + fadeOut(tween(200))
                }
            },
            popEnterTransition = {
                val step = tabStep()
                when {
                    !motion -> EnterTransition.None
                    step != null -> turnIn(step)
                    else -> scaleIn(TurnScale, initialScale = 1.08f) + fadeIn(tween(280))
                }
            },
            popExitTransition = {
                val step = tabStep()
                when {
                    !motion -> ExitTransition.None
                    step != null -> turnOut(step)
                    else -> scaleOut(TurnScale, targetScale = .9f) + fadeOut(tween(200))
                }
            }
        ) {
            composable(Destination.Deck.route) {
                DeckScreen(
                    stage = stage,
                    onOpenTopic = { navController.navigate("voyage_topic/$it") },
                    onOpenRoadmap = { navController.navigate("voyage_roadmap/$it") },
                    onGo = go
                )
            }
            composable(Destination.Nila.route) {
                CabinScreen(cabin, remember(navController, stage) {
                    CabinOrders(
                        go = go,
                        talk = { navController.navigate("nila_talk") { launchSingleTop = true } },
                        openThread = { navController.navigate("nila_chat/$it") },
                        openNotes = { navController.navigate(ROUTE_NOTES) },
                        openNote = { navController.navigate("nila_note/$it") },
                        openAi = { navController.navigate(ROUTE_AI) },
                        openTopic = { navController.navigate("voyage_topic/$it") },
                        openRoadmap = { navController.navigate("voyage_roadmap/$it") }
                    )
                })
            }
            composable("navigation_room") {
                com.yearzero.app.feature.navigation.NavigationRoom(back = { navController.popBackStack() }, openTopic = { navController.navigate("voyage_topic/$it") })
            }
            composable("nila_talk") {
                com.yearzero.app.ui.nila.MoonRoom({ navController.popBackStack() }, { navController.navigate(ROUTE_AI) },
                    { navController.navigate("nila_chat/$it") })
            }
            composable("nila_chat/{id}", ID_ARGUMENT) { ChatScreen(it.id(), onAi = { navController.navigate(ROUTE_AI) }, onBack = { navController.popBackStack() }, onOpen = { route -> navController.navigate(route) }) }
            composable(ROUTE_NOTES) {
                NotesScreen(onBack = { navController.popBackStack() }, onOpenNote = { navController.navigate("nila_note/$it") })
            }
            composable("nila_template/{id}", ID_ARGUMENT) {
                val prompt = com.yearzero.app.ui.voyage.notePrompts.getOrNull(it.id().toInt())
                NoteScreen(0L, onBack = { navController.popBackStack() }, prompt = prompt?.body.orEmpty())
            }
            composable("nila_note/{id}", ID_ARGUMENT) { NoteScreen(it.id(), onBack = { navController.popBackStack() }) }
            composable(ROUTE_AI) { AiSettingsScreen(onBack = { navController.popBackStack() }) }
            composable(Destination.Voyage.route) {
                VoyageScreen(
                    onOpenRoadmap = { navController.navigate("voyage_roadmap/$it") },
                    onOpenTopic = { navController.navigate("voyage_topic/$it") },
                    onOpenCards = { navController.navigate(ROUTE_CARDS) }
                )
            }
            for (libraryRoute in listOf(ROUTE_SEARCH, ROUTE_LIBRARY)) composable(libraryRoute) {
                KnowledgeSearchScreen(direct = libraryRoute == ROUTE_SEARCH, template = { navController.navigate("nila_template/$it") }, onTopic = { navController.navigate("voyage_topic/$it") }, onBack = { navController.popBackStack() }, onOpenNote = { navController.navigate("nila_note/$it") })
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
