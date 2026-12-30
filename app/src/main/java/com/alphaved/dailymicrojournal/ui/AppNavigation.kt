package com.alphaved.dailymicrojournal.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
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
                    Column {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                            val accent = accent()
                            Tabs.forEach { tab ->
                                val selected = markedTab == tab.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { go(tab.route) },
                                    icon = {
                                        Icon(
                                            painterResource(if (selected) tab.selectedIcon else tab.icon),
                                            contentDescription = null,
                                            Modifier.size(24.dp),
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = accent.strong,
                                        selectedTextColor = accent.strong,
                                        indicatorColor = accent.soft,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                )
                            }
                        }
                    }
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
                    // The arrows swap the open entry, so Back still returns to the list.
                    navigation.navigate("editor/${item.entry.entryDate}?id=${item.entry.id}") {
                        popUpTo(EDITOR) { inclusive = true }
                    }
                }
            }
        }
    }
}

/** A destination, kept inside the system bars and, for a tab, above the bottom bar as well. */
private fun NavGraphBuilder.page(
    route: String,
    scaffold: PaddingValues,
    arguments: List<NamedNavArgument> = emptyList(),
    content: @Composable () -> Unit,
) = composable(route, arguments) {
    val direction = LocalLayoutDirection.current
    val bottom = if (Tabs.any { it.route == route }) {
        scaffold.calculateBottomPadding()
    } else {
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    }
    val room = PaddingValues(
        start = scaffold.calculateStartPadding(direction),
        top = scaffold.calculateTopPadding(),
        end = scaffold.calculateEndPadding(direction),
        bottom = bottom,
    )
    Box(Modifier.fillMaxSize().padding(room).consumeWindowInsets(room)) { content() }
}
