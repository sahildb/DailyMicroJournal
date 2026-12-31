package com.alphaved.dailymicrojournal.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.alphaved.dailymicrojournal.JournalApp
import com.alphaved.dailymicrojournal.R
import com.alphaved.dailymicrojournal.data.Draft
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** A saved entry, laid out for reading. */
@Composable
fun EntryDetail(
    draft: Draft,
    day: Long,
    onBack: () -> Unit,
    onFavorite: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onViewMedia: (String) -> Unit,
    onOlder: (() -> Unit)?,
    onNewer: (() -> Unit)?,
) {
    val context = LocalContext.current
    val date = LocalDate.ofEpochDay(day)
    val longDate = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))
    val weekday = date.format(DateTimeFormatter.ofPattern("EEEE", Locale.getDefault()))
    val colors = MaterialTheme.colorScheme
    val accent = accent()

    Column(Modifier.fillMaxSize()) {
        // A Box, so the title sits in the middle of the screen although the two sides differ in width.
        // The space above and below matches the header of the New Memory form.
        Box(Modifier.fillMaxWidth().padding(start = ScreenPadding, top = 20.dp, end = ScreenPadding, bottom = 8.dp)) {
            Box(Modifier.align(Alignment.CenterStart)) {
                CircleButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", Modifier.size(20.dp)) }
            }
            Text(
                "Memory",
                Modifier.align(Alignment.Center),
                style = heading(MaterialTheme.typography.titleLarge).copy(fontSize = 20.sp, lineHeight = 24.sp),
            )
            Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircleButton(onFavorite) {
                    Icon(
                        heartPainter(draft.isFavorite),
                        contentDescription = if (draft.isFavorite) "Remove favorite" else "Mark as favorite",
                        modifier = Modifier.size(20.dp),
                        tint = if (draft.isFavorite) accent().strong else colors.onSurfaceVariant,
                    )
                }
                MoreMenu(onShare = { share(context, draft, longDate) }, onDelete = onDelete)
            }
        }
        // The sides are padded item by item, so that the media can show its neighbour at the screen's edge.
        val side = Modifier.padding(horizontal = ScreenPadding)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(side, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(weekday, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    Text(longDate, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
                Mood.of(draft.mood)?.let { MoodChip(it, face = true) }
            }
            if (draft.title.isNotBlank()) Text(draft.title, side, style = heading(MaterialTheme.typography.headlineMedium))
            if (draft.photos.isNotEmpty()) MediaPager(draft.photos, onViewMedia)
            if (draft.content.isNotBlank()) {
                Surface(
                    side.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = colors.surfaceContainerLow,
                ) {
                    Text(
                        draft.content,
                        Modifier.padding(20.dp),
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, lineHeight = 19.sp),
                    )
                }
            }
            if (draft.title.isBlank() && draft.content.isBlank() && draft.photos.isEmpty()) {
                Text("Nothing written yet. Tap Edit memory to add more.", side, color = colors.onSurfaceVariant)
            }
            if (draft.tags.isNotEmpty()) {
                FlowRow(
                    side.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    draft.tags.forEach { tag ->
                        Surface(color = colors.surfaceVariant, shape = CircleShape) {
                            Text(
                                "#$tag",
                                Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 17.sp),
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = colors.outlineVariant)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // The list is newest first, so the right arrow goes further back.
            ArrowButton(forward = false, "Previous memory", onNewer)
            ArrowButton(forward = true, "Next memory", onOlder)
            Button(
                onClick = onEdit,
                modifier = Modifier.weight(1f).padding(start = 4.dp).height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent.strong, contentColor = accent.onStrong),
            ) {
                Icon(painterResource(R.drawable.ic_pencil), contentDescription = null, Modifier.size(18.dp))
                Text("Edit Memory", Modifier.padding(start = 8.dp))
            }
        }
    }
}

/** A round outlined arrow, switched off when there is nowhere to go. */
@Composable
private fun ArrowButton(forward: Boolean, description: String, onClick: (() -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    OutlinedIconButton(
        onClick = { onClick?.invoke() },
        enabled = onClick != null,
        border = BorderStroke(1.dp, colors.outlineVariant),
        colors = IconButtonDefaults.outlinedIconButtonColors(
            containerColor = colors.surfaceContainerLow,
            contentColor = colors.onSurface,
            disabledContainerColor = colors.surfaceContainerLow,
        ),
    ) { ChevronIcon(forward, description) }
}

/** The three dots, opening what else can be done with the entry. */
@Composable
private fun MoreMenu(onShare: () -> Unit, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme

    @Composable
    fun Item(label: String, icon: ImageVector, onClick: () -> Unit) {
        DropdownMenuItem(
            text = { Text(label) },
            leadingIcon = { Icon(icon, contentDescription = null, Modifier.size(18.dp), tint = accent().strong) },
            onClick = {
                open = false
                onClick()
            },
        )
    }

    Box {
        CircleButton({ open = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = "More options", Modifier.size(20.dp))
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            offset = DpOffset(x = 0.dp, y = 8.dp),
            shape = RoundedCornerShape(20.dp),
            containerColor = colors.surfaceContainerLow,
            shadowElevation = 0.dp,
            border = BorderStroke(1.dp, colors.outlineVariant),
        ) {
            Item("Share memory", Icons.Outlined.Share, onShare)
            HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = colors.outlineVariant)
            Item("Delete memory", Icons.Outlined.Delete, onDelete)
        }
    }
}

@Composable
internal fun CircleButton(
    onClick: () -> Unit,
    fill: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    icon: @Composable () -> Unit,
) {
    // Sized on the Surface, so no hidden margin pushes it in from the cards' edge. It stays easy to tap.
    Surface(onClick = onClick, modifier = Modifier.size(40.dp), shape = CircleShape, color = fill) {
        Box(contentAlignment = Alignment.Center) { icon() }
    }
}

/**
 * The entry's photos and videos, swiped through. Several go round in a ring, so that the one before
 * and the one after always peek in at the sides. All share the shape of the first, so the text
 * below stays put while swiping.
 */
@Composable
private fun MediaPager(names: List<String>, onOpen: (String) -> Unit) {
    val several = names.size > 1
    val pager = rememberRingPagerState(names.size)
    val first = rememberPicture(names.first())
    HorizontalPager(
        pager,
        // Wider sides show more of the neighbours. A picture on its own lines up with the text.
        contentPadding = PaddingValues(horizontal = if (several) 32.dp else ScreenPadding),
        pageSpacing = 8.dp,
    ) { page ->
        val index = page % names.size
        MediaBanner(
            names[index],
            if (index == 0) first else rememberPicture(names[index]),
            Modifier.fillMaxWidth().aspectRatio(pictureRatio(first)).clip(RoundedCornerShape(20.dp))
                .clickable { onOpen(names[index]) },
        )
    }
}

/** Sends the entry's text and media to whichever app the user chooses. */
private fun share(context: Context, draft: Draft, date: String) {
    val repository = (context.applicationContext as JournalApp).repository
    val uris = ArrayList<Uri>(
        draft.photos.map { FileProvider.getUriForFile(context, "${context.packageName}.files", repository.photoFile(it)) },
    )
    val send = Intent(if (uris.size > 1) Intent.ACTION_SEND_MULTIPLE else Intent.ACTION_SEND)
        .putExtra(Intent.EXTRA_TEXT, listOf(date, draft.title, draft.content).filter { it.isNotBlank() }.joinToString("\n\n"))
        .setType(
            when {
                uris.isEmpty() -> "text/plain"
                draft.photos.all { it.endsWith(".jpg") } -> "image/jpeg"
                draft.photos.none { it.endsWith(".jpg") } -> "video/*"
                else -> "*/*"
            },
        )
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    if (uris.size == 1) send.putExtra(Intent.EXTRA_STREAM, uris[0])
    if (uris.size > 1) send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
    context.startActivity(Intent.createChooser(send, null))
}
