package com.alphaved.dailymicrojournal.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.navArgument
import com.alphaved.dailymicrojournal.JournalFiles
import com.alphaved.dailymicrojournal.MediaImporter
import com.alphaved.dailymicrojournal.R
import com.alphaved.dailymicrojournal.data.EntryWithDetails
import com.alphaved.dailymicrojournal.data.Settings
import com.alphaved.dailymicrojournal.data.isMoment
import com.alphaved.dailymicrojournal.data.toDraft
import java.time.LocalDate

private const val EDITOR = "editor/{day}?id={id}&edit={edit}&prompt={prompt}"

/** How long one screen takes to fade into the next. The bottom bar fades along with them. */
private const val FadeMillis = 700

/** The room the floating tab bar takes at the foot of a tab. What scrolls there passes behind the bar. */
val LocalTabBarSpace = compositionLocalOf { 0.dp }

private class Tab(val route: String, val label: String, val icon: Int, val selectedIcon: Int)

private val Tabs = listOf(
    Tab("home", "Home", R.drawable.ic_tab_home, R.drawable.ic_tab_home_selected),
    Tab("calendar", "Calendar", R.drawable.ic_tab_calendar, R.drawable.ic_tab_calendar_selected),
    Tab("insights", "Insights", R.drawable.ic_tab_insights, R.drawable.ic_tab_insights_selected),
    Tab("settings", "Settings", R.drawable.ic_tab_settings, R.drawable.ic_tab_settings_selected),
)

@Composable
fun AppNavigation(
    navigation: NavHostController,
    settings: Settings,
    lock: LockViewModel,
    media: MediaImporter,
    files: JournalFiles,
) {
    val journal: JournalViewModel = viewModel()
    val entries by journal.entries.collectAsStateWithLifecycle()
    val route = navigation.currentBackStackEntryAsState().value?.destination?.route
    val onTab = Tabs.any { it.route == route }
    // The tab stays marked while the bar fades out.
    var lastTab by remember { mutableStateOf(Tabs.first().route) }
    val markedTab = if (onTab) route else lastTab
    SideEffect { if (onTab) lastTab = route!! }

    // What the lists show. Home, the calendar and Insights also need the days with only a feeling.
    val moments = entries?.filter { it.isMoment }

    fun go(tab: String) {
        navigation.navigate(tab) {
            popUpTo("home") { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    // An existing entry opens for reading; a new one (id 0) opens ready to type.
    val open = { item: EntryWithDetails ->
        navigation.navigate("editor/${item.entry.entryDate}?id=${item.entry.id}") { launchSingleTop = true }
    }
    fun write(day: Long, id: Long, prompt: String = "") {
        navigation.navigate("editor/$day?id=$id&edit=true&prompt=$prompt") { launchSingleTop = true }
    }
    // A mood picked on the home screen becomes part of the new entry instead of a second one.
    fun moodOnly(day: Long) =
        entries.orEmpty().firstOrNull { it.entry.entryDate == day && it.toDraft().isMoodOnly }?.entry?.id ?: 0L
    val create = { day: Long -> write(day, moodOnly(day)) }

    Scaffold(
        bottomBar = {
            // Not before the first screen is known, so that the bar does not fade in as the app opens.
            if (route != null) {
                AnimatedVisibility(onTab, enter = fadeIn(tween(FadeMillis)), exit = fadeOut(tween(FadeMillis))) {
                    TabBar(markedTab, ::go)
                }
            }
        },
    ) { padding ->
        // Each screen keeps its own room at the edges, so that nothing moves while the bar fades.
        NavHost(
            navigation,
            startDestination = "home",
            enterTransition = { fadeIn(tween(FadeMillis)) },
            exitTransition = { fadeOut(tween(FadeMillis)) },
        ) {
            page("home", padding) {
                HomeScreen(
                    entries, journal::setMood, create, open,
                    onFavorite = { journal.toggleFavorite(it.entry.id) },
                    showPrompts = settings.prompts,
                    onInsights = { go("insights") },
                    onPrompt = { day, prompt -> write(day, moodOnly(day), prompt = prompt) },
                    onTimeline = { navigation.navigate("timeline") { launchSingleTop = true } },
                )
            }
            page("calendar", padding) {
                CalendarScreen(
                    entries,
                    onTimeline = { navigation.navigate("timeline") { launchSingleTop = true } },
                    onNew = create,
                    onOpen = open,
                )
            }
            page("timeline", padding) {
                TimelineScreen(
                    moments,
                    open,
                    onFavorite = { journal.toggleFavorite(it.entry.id) },
                    onNew = { create(LocalDate.now().toEpochDay()) },
                    onFavorites = { navigation.navigate("favorites") { launchSingleTop = true } },
                    onBack = { navigation.popBackStack() },
                )
            }
            page("favorites", padding) {
                FavoritesScreen(
                    moments,
                    open,
                    onFavorite = { journal.toggleFavorite(it.entry.id) },
                    onBack = { navigation.popBackStack() },
                )
            }
            page("insights", padding) { InsightsScreen(entries.orEmpty()) }
            page("settings", padding) {
                SettingsScreen(settings, lock, files, entries.orEmpty()) {
                    navigation.navigate("theme") { launchSingleTop = true }
                }
            }
            page("theme", padding) { ThemeScreen(settings.color, onBack = { navigation.popBackStack() }) }
            page(
                EDITOR,
                padding,
                listOf(
                    navArgument("day") { type = NavType.LongType },
                    navArgument("id") { type = NavType.LongType; defaultValue = 0L },
                    navArgument("edit") { type = NavType.BoolType; defaultValue = false },
                    navArgument("prompt") { defaultValue = "" },
                ),
            ) {
                EditorScreen(entries, media, { navigation.popBackStack() }) { item ->
                    // Swaps the open entry (the arrows, or leaving the form), so Back still returns to the list.
                    navigation.navigate("editor/${item.entry.entryDate}?id=${item.entry.id}") {
                        popUpTo(EDITOR) { inclusive = true }
                    }
                }
            }
        }
    }
}

/** The tabs on a pill that floats clear of the screen's edges, the chosen one on a pill of its own. */
@Composable
private fun TabBar(marked: String?, onSelect: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val accent = accent()
    Surface(
        Modifier.windowInsetsPadding(NavigationBarDefaults.windowInsets)
            .padding(horizontal = ScreenPadding, vertical = 8.dp)
            .fillMaxWidth(),
        shape = CircleShape,
        color = colors.surfaceContainerLow,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        // The same gap all round, so the two curves stay parallel.
        Row(Modifier.padding(8.dp).selectableGroup()) {
            Tabs.forEach { tab ->
                val selected = marked == tab.route
                val tint = if (selected) accent.strong else colors.onSurfaceVariant
                Column(
                    Modifier.weight(1f)
                        .clip(CircleShape)
                        .background(if (selected) accent.soft else Color.Transparent)
                        .selectable(selected, role = Role.Tab) { onSelect(tab.route) }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Icon(
                        painterResource(if (selected) tab.selectedIcon else tab.icon),
                        contentDescription = null,
                        Modifier.size(24.dp),
                        tint = tint,
                    )
                    Text(tab.label, color = tint, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
        }
    }
}

/** A destination, kept inside the system bars. A tab runs on to the foot of the screen, behind the tab bar. */
private fun NavGraphBuilder.page(
    route: String,
    scaffold: PaddingValues,
    arguments: List<NamedNavArgument> = emptyList(),
    content: @Composable () -> Unit,
) = composable(route, arguments) {
    val direction = LocalLayoutDirection.current
    val tab = Tabs.any { it.route == route }
    val bottom = if (tab) 0.dp else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val room = PaddingValues(
        start = scaffold.calculateStartPadding(direction),
        top = scaffold.calculateTopPadding(),
        end = scaffold.calculateEndPadding(direction),
        bottom = bottom,
    )
    CompositionLocalProvider(LocalTabBarSpace provides if (tab) scaffold.calculateBottomPadding() else 0.dp) {
        Box(Modifier.fillMaxSize().padding(room).consumeWindowInsets(room)) { content() }
    }
}
