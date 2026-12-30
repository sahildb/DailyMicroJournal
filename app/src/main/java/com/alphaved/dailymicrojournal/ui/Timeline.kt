package com.alphaved.dailymicrojournal.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alphaved.dailymicrojournal.R
import com.alphaved.dailymicrojournal.data.EntryWithDetails
import com.alphaved.dailymicrojournal.data.toDraft
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Every memory, newest first under its date, with search and filters. */
@Composable
fun TimelineScreen(
    entries: List<EntryWithDetails>?,
    onOpen: (EntryWithDetails) -> Unit,
    onFavorite: (EntryWithDetails) -> Unit,
    onNew: () -> Unit,
    onFavorites: () -> Unit,
    onBack: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var tag by rememberSaveable { mutableStateOf<String?>(null) }
    // 0 shows every mood.
    var mood by rememberSaveable { mutableIntStateOf(0) }
    val focus = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    val tags = entries.orEmpty().flatMap { item -> item.tags.map { it.name } }.distinct().sorted()
    // A selected tag may disappear after its last entry is edited.
    val activeTag = tag?.takeIf { it in tags }
    val words = query.trim()
    val shown = entries.orEmpty().filter { item ->
        (mood == 0 || item.entry.mood == mood) &&
            (activeTag == null || item.tags.any { it.name == activeTag }) &&
            (words.isEmpty() || item.entry.title.contains(words, true) || item.entry.content.contains(words, true) ||
                item.tags.any { it.name.contains(words.removePrefix("#"), true) } ||
                Mood.of(item.entry.mood)?.label.equals(words, true))
    }
    val showAll = {
        query = ""
        tag = null
        mood = 0
        focus.clearFocus()
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ListHeader("Timeline", onBack) {
                CircleButton(onFavorites) {
                    Icon(heartPainter(false), contentDescription = "Favorites", Modifier.size(24.dp))
                }
            }
            Row(
                Modifier.padding(horizontal = ScreenPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    query,
                    { query = it },
                    Modifier.weight(1f),
                    textStyle = MaterialTheme.typography.bodyMedium,
                    placeholder = { Text("Search memories…", style = MaterialTheme.typography.bodyMedium, maxLines = 1) },
                    singleLine = true,
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = colors.surfaceContainerLow,
                        focusedContainerColor = colors.surfaceContainerLow,
                        unfocusedBorderColor = colors.outlineVariant,
                        focusedBorderColor = accent().line,
                    ),
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = if (query.isEmpty()) null else {
                        { IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, contentDescription = "Clear search") } }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                )
                if (tags.isNotEmpty()) TagMenu(tags, activeTag) { tag = it }
            }
            FilterRow {
                Pill("All", mood == 0, accent().strong, accent().onStrong) { mood = 0 }
                Mood.entries.forEach {
                    Pill(it.label, mood == it.value, accent().strong, accent().onStrong) {
                        mood = if (mood == it.value) 0 else it.value
                    }
                }
            }
            when {
                entries == null -> {}
                entries.isEmpty() ->
                    EmptyState(rememberVectorPainter(Icons.Filled.DateRange), "No memories yet", "Your memories will appear here.")
                // The extra bottom space lets the last card scroll clear of the + button.
                shown.isNotEmpty() -> MemoryList(shown, bottom = 96.dp, onOpen, onFavorite)
                words.isNotEmpty() -> EmptyState(
                    rememberVectorPainter(Icons.Filled.Search),
                    "No results for “$words”",
                    if (mood != 0 || activeTag != null) "Try another word, or remove the filters." else "Try another word.",
                    showAll,
                )
                else -> EmptyState(rememberVectorPainter(Icons.Filled.Search), "Nothing matches", "Turn off a filter to see more.", showAll)
            }
        }
        FloatingActionButton(
            onClick = onNew,
            elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
            modifier = Modifier.align(Alignment.BottomEnd).padding(horizontal = ScreenPadding, vertical = 16.dp),
            shape = CircleShape,
            containerColor = accent().strong,
            contentColor = accent().onStrong,
        ) { Icon(painterResource(R.drawable.ic_plus), contentDescription = "New Entry", Modifier.size(24.dp)) }
    }
}

/** The memories marked with a heart. */
@Composable
fun FavoritesScreen(
    entries: List<EntryWithDetails>?,
    onOpen: (EntryWithDetails) -> Unit,
    onFavorite: (EntryWithDetails) -> Unit,
    onBack: () -> Unit,
) {
    val favorites = entries.orEmpty().filter { it.entry.isFavorite }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // As wide as the back button, so the title sits in the middle of the screen.
        ListHeader("Favorites", onBack) { Spacer(Modifier.size(40.dp)) }
        when {
            entries == null -> {}
            favorites.isEmpty() ->
                EmptyState(
                    heartPainter(false),
                    "No favorites yet",
                    "Tap the heart on a memory to keep it here.",
                    centered = true,
                )
            else -> MemoryList(favorites, bottom = 16.dp, onOpen, onFavorite, showTags = false)
        }
    }
}

/** Back, the title in the middle, and one [action] as wide as the back button. */
@Composable
internal fun ListHeader(title: String, onBack: () -> Unit, action: @Composable () -> Unit) {
    Row(
        Modifier.padding(start = ScreenPadding, top = 20.dp, end = ScreenPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CircleButton(onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", Modifier.size(20.dp))
        }
        Text(
            title,
            Modifier.weight(1f),
            style = heading(MaterialTheme.typography.titleLarge).copy(fontSize = 20.sp, lineHeight = 24.sp),
            textAlign = TextAlign.Center,
        )
        action()
    }
}

/** Memories under their days, each with its heart. */
@Composable
private fun MemoryList(
    memories: List<EntryWithDetails>,
    bottom: Dp,
    onOpen: (EntryWithDetails) -> Unit,
    onFavorite: (EntryWithDetails) -> Unit,
    showTags: Boolean = true,
) {
    val today = LocalDate.now().toEpochDay()
    LazyColumn(
        contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, bottom = bottom),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        memories.groupBy { it.entry.entryDate }.forEach { (day, ofDay) ->
            item(key = "day $day") {
                Text(
                    when (day) {
                        today -> "Today"
                        today - 1 -> "Yesterday"
                        else -> LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))
                    },
                    Modifier.padding(top = 8.dp),
                    style = heading(MaterialTheme.typography.titleMedium).copy(fontSize = 16.sp, lineHeight = 20.sp),
                )
            }
            items(ofDay, key = { it.entry.id }) { TimelineCard(it, showTags, onFavorite = { onFavorite(it) }) { onOpen(it) } }
        }
    }
}

/**
 * The first picture, beside how it felt, its heart and the words; the tags go across underneath, so the
 * picture ends where they start. The day is in the heading above, not on the card. Without a mood there
 * is no first row, and the heart sits beside the title.
 */
@Composable
private fun TimelineCard(item: EntryWithDetails, showTags: Boolean, onFavorite: () -> Unit, onClick: () -> Unit) {
    val entry = item.entry
    val colors = MaterialTheme.colorScheme
    val mood = Mood.of(entry.mood)
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = colors.surfaceContainerLow,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        // Sized like the card on Home.
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CardImage(item.toDraft().photos, width = 80.dp, corner = 16.dp, outlined = true)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (mood != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MoodChip(mood, face = true)
                            Spacer(Modifier.weight(1f))
                            CardHeart(entry.isFavorite, onFavorite)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) {
                            if (entry.title.isNotBlank()) {
                                Text(
                                    entry.title,
                                    style = heading(MaterialTheme.typography.titleMedium),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        // As tall as a line of the title, so that it adds no height of its own.
                        if (mood == null) {
                            Box(Modifier.height(22.dp), contentAlignment = Alignment.Center) {
                                CardHeart(entry.isFavorite, onFavorite)
                            }
                        }
                    }
                    if (entry.content.isNotBlank()) {
                        Text(
                            entry.content,
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                            color = colors.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (showTags && item.tags.isNotEmpty()) {
                Text(
                    item.tags.joinToString(" ") { "#${it.name}" },
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 17.sp),
                    color = colors.primary,
                )
            }
        }
    }
}

/** The tag filter beside the search box. It shows the chosen tag and opens the list of them. */
@Composable
private fun TagMenu(tags: List<String>, selected: String?, onSelect: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Box {
        Surface(
            onClick = { open = true },
            // As tall as the search box.
            modifier = Modifier.height(56.dp),
            shape = CircleShape,
            color = colors.surfaceContainerLow,
            border = BorderStroke(1.dp, colors.outlineVariant),
        ) {
            Row(
                // As wide as the name, up to the limit on it, so the arrow stays beside the words.
                Modifier.padding(start = 16.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    selected ?: "All tags",
                    Modifier.padding(end = 4.dp).widthIn(max = 88.dp),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, Modifier.size(18.dp))
            }
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            // A long list scrolls. The half row at the bottom shows that there is more.
            modifier = Modifier.heightIn(max = 280.dp),
            offset = DpOffset(x = 0.dp, y = 8.dp),
            shape = RoundedCornerShape(20.dp),
            containerColor = colors.surfaceContainerLow,
            shadowElevation = 0.dp,
            border = BorderStroke(1.dp, colors.outlineVariant),
        ) {
            (listOf(null) + tags).forEach { name ->
                DropdownMenuItem(
                    text = { Text(name ?: "All tags") },
                    onClick = {
                        open = false
                        onSelect(name)
                    },
                    modifier = Modifier.padding(horizontal = 8.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (name == selected) accent().soft else Color.Transparent),
                )
            }
        }
    }
}

/** A line of filters that scrolls sideways. */
@Composable
private fun FilterRow(content: @Composable () -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = ScreenPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

@Composable
internal fun Pill(label: String, selected: Boolean, fill: Color, onFill: Color, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = if (selected) fill else colors.surfaceContainerLow,
        contentColor = if (selected) onFill else colors.onSurface,
        border = BorderStroke(1.dp, if (selected) fill else colors.outlineVariant),
    ) {
        Text(
            label,
            Modifier.clip(CircleShape)
                .selectable(selected = selected, role = Role.Tab, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

/** Near the top unless [centered], so that the search keyboard does not cover it. */
@Composable
private fun EmptyState(
    icon: Painter,
    title: String,
    message: String,
    onShowAll: (() -> Unit)? = null,
    centered: Boolean = false,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 32.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, if (centered) Alignment.CenterVertically else Alignment.Top),
    ) {
        Box(
            Modifier.size(96.dp).clip(CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Surface(Modifier.fillMaxSize(), color = accent().soft) {}
            Icon(icon, contentDescription = null, Modifier.size(44.dp), tint = accent().strong)
        }
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (onShowAll != null) FilledTonalButton(onClick = onShowAll) { Text("Show all memories") }
    }
}
