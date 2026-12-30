package com.alphaved.dailymicrojournal.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.os.Build
import android.text.format.DateUtils
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.alphaved.dailymicrojournal.JournalApp
import com.alphaved.dailymicrojournal.MediaImporter
import com.alphaved.dailymicrojournal.R
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Imported images are always stored as .jpg, so anything else is a video. */
internal fun isVideo(name: String) = !name.endsWith(".jpg")

private fun decodeImage(file: File, target: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    var sample = 1
    while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= target) sample *= 2
    return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
}

private fun videoFrame(file: File): Bitmap? {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(file.path)
        retriever.frameAtTime?.let {
            val scale = 400f / maxOf(400, minOf(it.width, it.height))
            Bitmap.createScaledBitmap(it, (it.width * scale).toInt(), (it.height * scale).toInt(), true)
        }
    } catch (e: RuntimeException) {
        null
    } finally {
        retriever.release()
    }
}

@Composable
private fun rememberBitmap(name: String, target: Int): ImageBitmap? {
    val repository = (LocalContext.current.applicationContext as JournalApp).repository
    val image by produceState<ImageBitmap?>(null, name, target) {
        value = withContext(Dispatchers.IO) {
            val file = repository.photoFile(name)
            val bitmap = if (isVideo(name)) videoFrame(file) else decodeImage(file, target)
            bitmap?.asImageBitmap()
        }
    }
    return image
}

/** A square preview of a stored photo or video. */
@Composable
fun MediaThumbnail(name: String, size: Dp, onClick: (() -> Unit)? = null) {
    MediaTile(
        name,
        Modifier.size(size).clip(RoundedCornerShape(12.dp))
            .then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick)),
    )
}

/** A photo or video frame cropped to fill [modifier]. */
@Composable
private fun MediaTile(name: String, modifier: Modifier, target: Int = 400) {
    val image = rememberBitmap(name, target)
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        val label = if (isVideo(name)) "Video" else "Photo"
        image?.let { Image(it, contentDescription = label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        if (isVideo(name)) {
            Icon(
                Icons.Filled.PlayArrow,
                contentDescription = "Video",
                Modifier.fillMaxSize(0.45f).background(Color.Black.copy(alpha = 0.5f), CircleShape),
                tint = Color.White,
            )
        }
    }
}

/**
 * Several photos and videos in one block, like an album in a chat: up to three are shown,
 * and a last tile counts the rest.
 */
@Composable
fun MediaCollage(names: List<String>, modifier: Modifier) {
    if (names.isEmpty()) return
    val gap = Arrangement.spacedBy(2.dp)
    val target = if (names.size == 1) 1024 else 400
    @Composable
    fun RowScope.tile(index: Int) = MediaTile(names[index], Modifier.weight(1f).fillMaxHeight(), target)

    Column(modifier, verticalArrangement = gap) {
        Row(Modifier.weight(1f), horizontalArrangement = gap) {
            tile(0)
            if (names.size > 1) tile(1)
        }
        if (names.size > 2) {
            Row(Modifier.weight(1f), horizontalArrangement = gap) {
                tile(2)
                if (names.size > 3) {
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        MediaTile(names[3], Modifier.fillMaxSize(), target)
                        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)))
                        Text("+${names.size - 3}", color = Color.White, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
}

/**
 * A large picture of a stored photo or video, null until it has loaded. A photo's shorter side is
 * kept at [target] pixels or more where it has them.
 */
@Composable
fun rememberPicture(name: String, target: Int = 1024): ImageBitmap? = rememberBitmap(name, target)

/**
 * The width-to-height of a box that holds all of [picture] with nothing around it. A very tall or
 * wide one is held to a limit, so it neither fills the screen nor shrinks to a strip.
 */
fun pictureRatio(picture: ImageBitmap?): Float =
    picture?.let { (it.width.toFloat() / it.height).coerceIn(0.7f, 2f) } ?: (4f / 3f)

/** A photo or video frame shown whole, never cropped, in the space [modifier] gives it. */
@Composable
fun MediaBanner(name: String, picture: ImageBitmap?, modifier: Modifier) {
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        picture?.let {
            // A faded copy fills what the whole picture leaves over. Plain bars look like the page,
            // and a neighbour of another shape would seem to be missing from the side.
            Image(it, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = 0.4f)
            Image(it, contentDescription = if (isVideo(name)) "Video" else "Photo", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
        if (isVideo(name)) {
            Icon(
                Icons.Filled.PlayArrow,
                contentDescription = "Play",
                Modifier.size(56.dp).background(Color.Black.copy(alpha = 0.5f), CircleShape),
                tint = Color.White,
            )
        }
    }
}

/**
 * A pager over [count] photos and videos, opened on the one at [start]. Several go round in a
 * ring: there is always one before and one after.
 */
@Composable
fun rememberRingPagerState(count: Int, start: Int = 0): PagerState {
    // So many times round that neither end is reached, beginning in the middle.
    val rounds = if (count > 1) 1000 else 1
    return rememberPagerState(initialPage = count * (rounds / 2) + start) { count * rounds }
}

/**
 * Behind the viewer's controls: dark enough for them to show over a white picture, and grey so
 * that a control lying half on a picture and half on the black keeps its shape.
 */
private val ControlBackdrop = Color(0xBF303030)

/** The entry's photos and videos full screen, gone through by swiping or the arrows, opened on [start]. */
@Composable
fun MediaViewer(names: List<String>, start: String, onDismiss: () -> Unit) {
    val pager = rememberRingPagerState(names.size, names.indexOf(start).coerceAtLeast(0))
    val scope = rememberCoroutineScope()
    // From where the pager is heading, so that two quick taps move on by two.
    fun step(by: Int) {
        scope.launch { pager.animateScrollToPage(pager.targetPage + by) }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            // The neighbours are loaded ahead, so that a swipe does not bring in an empty page.
            HorizontalPager(pager, Modifier.fillMaxSize(), pageSpacing = 16.dp, beyondViewportPageCount = 1) { page ->
                val name = names[page % names.size]
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    // Only the video the swiping has come to rest on plays. The others are stills.
                    if (isVideo(name) && page == pager.settledPage) VideoPlayer(name) else Still(name)
                }
            }
            if (names.size > 1) {
                // As tall as the close button and level with it.
                Box(
                    Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 8.dp).height(48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "${pager.currentPage % names.size + 1}/${names.size}",
                        Modifier.background(ControlBackdrop, CircleShape).padding(horizontal = 12.dp, vertical = 4.dp),
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                ViewerArrow(forward = false, Modifier.align(Alignment.CenterStart)) { step(-1) }
                ViewerArrow(forward = true, Modifier.align(Alignment.CenterEnd)) { step(1) }
            }
            IconButton(
                onClick = onDismiss,
                Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp).background(ControlBackdrop, CircleShape),
            ) {
                Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
            }
        }
    }
}

@Composable
private fun ViewerArrow(forward: Boolean, modifier: Modifier, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier.padding(8.dp).background(ControlBackdrop, CircleShape)) {
        ChevronIcon(forward, description = if (forward) "Next" else "Previous", tint = Color.White)
    }
}

/** A photo, or the first frame of a video, fitted to the screen. */
@Composable
private fun Still(name: String) {
    rememberBitmap(name, 1024)?.let {
        Image(it, contentDescription = if (isVideo(name)) "Video" else "Photo", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    }
    if (isVideo(name)) {
        Icon(
            Icons.Filled.PlayArrow,
            contentDescription = null,
            Modifier.size(56.dp).background(Color.Black.copy(alpha = 0.5f), CircleShape),
            tint = Color.White,
        )
    }
}

/** A video starting by itself, with a button to stop and start it, how far it has got and how long it is. */
@Composable
private fun BoxScope.VideoPlayer(name: String) {
    val repository = (LocalContext.current.applicationContext as JournalApp).repository
    var video by remember { mutableStateOf<VideoView?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var ratio by remember { mutableStateOf<Float?>(null) }
    var duration by remember { mutableIntStateOf(0) }
    var position by remember { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(false) }
    var seeking by remember { mutableStateOf(false) }
    AndroidView(
        factory = { context ->
            VideoView(context).apply {
                video = this
                setVideoPath(repository.photoFile(name).path)
                setOnPreparedListener {
                    player = it
                    if (it.videoWidth > 0 && it.videoHeight > 0) ratio = it.videoWidth.toFloat() / it.videoHeight
                    duration = it.duration
                    start()
                }
            }
        },
        onRelease = { it.stopPlayback() },
        // A video view left to itself is no bigger than the video's own pixels. Given the video's
        // shape, it takes all the screen that shape allows.
        // Without clipping, the video surface also erases the black background around it.
        modifier = (ratio?.let { Modifier.aspectRatio(it) } ?: Modifier.fillMaxSize()).clipToBounds(),
    )

    val view = video
    if (view == null || duration <= 0) return
    // The video view does not say when it moves on, so it has to be asked.
    LaunchedEffect(view) {
        while (true) {
            if (!seeking) position = view.currentPosition
            playing = view.isPlaying
            delay(200)
        }
    }
    Row(
        Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp).fillMaxWidth()
            .background(ControlBackdrop, CircleShape).padding(start = 4.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconButton(onClick = {
            if (playing) view.pause() else view.start()
            playing = !playing
        }) {
            if (playing) {
                Icon(painterResource(R.drawable.ic_pause), contentDescription = "Pause", tint = Color.White)
            } else {
                Icon(Icons.Filled.PlayArrow, contentDescription = "Play", tint = Color.White)
            }
        }
        PlaybackTime(position)
        Slider(
            value = position.toFloat(),
            onValueChange = {
                seeking = true
                position = it.toInt()
                // The video view's own seekTo goes back to the last key frame, which in a short
                // video is often the very start.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    // A player let go while the app was away throws, until the next one is ready.
                    runCatching { player?.seekTo(it.toLong(), MediaPlayer.SEEK_CLOSEST) }
                } else {
                    view.seekTo(position)
                }
            },
            modifier = Modifier.weight(1f),
            valueRange = 0f..duration.toFloat(),
            onValueChangeFinished = { seeking = false },
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White,
                inactiveTrackColor = Color.White.copy(alpha = 0.3f),
            ),
        )
        PlaybackTime(duration)
    }
}

@Composable
private fun PlaybackTime(millis: Int) {
    Text(DateUtils.formatElapsedTime(millis / 1000L), color = Color.White, style = MaterialTheme.typography.labelMedium)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaSheet(
    session: String,
    media: MediaImporter,
    lock: LockViewModel,
    onCamera: (video: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    // These leave for another app, which must not lock this one on return.
    fun elsewhere(open: (String) -> Unit): () -> Unit = {
        lock.expectExternalScreen()
        open(session)
    }
    val options = listOf(
        Triple(R.drawable.ic_gallery, "Select From Gallery", elsewhere(media::fromGallery)),
        Triple(R.drawable.ic_photo_grid, "Select From Photo Picker", elsewhere(media::fromPhotoPicker)),
        Triple(R.drawable.ic_file, "Select From File", elsewhere(media::fromFiles)),
        // The camera needs a permission first.
        Triple(R.drawable.ic_camera, "Take a Photo") { onCamera(false) },
        Triple(R.drawable.ic_video, "Record a Video") { onCamera(true) },
    )
    val colors = MaterialTheme.colorScheme
    val accent = accent()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.background,
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()
                .padding(start = ScreenPadding, end = ScreenPadding, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Add to this memory", style = heading(MaterialTheme.typography.titleMedium))
            Text(
                "A photo or video of the moment",
                Modifier.padding(bottom = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            options.forEach { (icon, label, open) ->
                Surface(
                    onClick = {
                        onDismiss()
                        open()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surfaceContainerLow,
                ) {
                    Row(
                        Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(Modifier.size(36.dp).background(accent.soft, CircleShape), contentAlignment = Alignment.Center) {
                            Icon(painterResource(icon), contentDescription = null, Modifier.size(20.dp), tint = accent.strong)
                        }
                        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        ChevronIcon(forward = true, description = null, tint = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
