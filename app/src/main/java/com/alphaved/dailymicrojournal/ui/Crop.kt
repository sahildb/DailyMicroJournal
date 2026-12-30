package com.alphaved.dailymicrojournal.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.alphaved.dailymicrojournal.R
import kotlin.math.abs
import kotlin.math.roundToInt

/** The box, or the part of a photo, that keeps everything. */
private val WholePhoto = Rect(0f, 0f, 1f, 1f)

/** How many times its first size a photo can be zoomed to, and how much one tap of a button does. */
private const val MaxZoom = 5f
private const val ZoomStep = 1.5f

/**
 * The crop box, and how the photo under it is zoomed and moved. Both are measured in the space the
 * whole photo takes up at first, which counts as 1 wide and 1 high.
 */
data class CropView(val box: Rect = WholePhoto, val zoom: Float = 1f, val shift: Offset = Offset.Zero) {
    /** Where the photo now is. */
    val photo get() = Rect(shift.x, shift.y, shift.x + zoom, shift.y + zoom)

    /** What is inside the box, as fractions of the photo: the part a crop keeps. */
    val part get() = box.asPartOf(photo)

    /** Zoomed [by] times, with what is at [around] staying there. */
    fun zoomed(by: Float, around: Offset): CropView {
        val next = (zoom * by).coerceAtMost(MaxZoom).let { if (it < 1.01f) 1f else it }
        return copy(zoom = next, shift = around - (around - shift) * (next / zoom)).held()
    }

    fun moved(by: Offset) = copy(shift = shift + by).held()

    /** The photo never leaves any of the box empty, and unzoomed it is back where it began. */
    private fun held(): CropView {
        // Grows over the first quarter of zooming, so the photo does not jump on the way back.
        val free = ((zoom - 1) * 4).coerceIn(0f, 1f)
        return copy(
            shift = Offset(
                shift.x.coerceIn(1 - zoom + free * (box.right - 1), free * box.left),
                shift.y.coerceIn(1 - zoom + free * (box.bottom - 1), free * box.top),
            ),
        )
    }
}

private val ViewSaver = listSaver<CropView, Float>(
    save = { listOf(it.box.left, it.box.top, it.box.right, it.box.bottom, it.zoom, it.shift.x, it.shift.y) },
    restore = { CropView(Rect(it[0], it[1], it[2], it[3]), it[4], Offset(it[5], it[6])) },
)

/** Which sides of the crop box go with the finger. All four move the box as it is. */
data class Grip(val left: Boolean, val top: Boolean, val right: Boolean, val bottom: Boolean)

private val WholeBox = Grip(true, true, true, true)

/** What a finger at [point] takes hold of: a corner, a side, the whole box, or nothing. */
fun gripAt(box: Rect, point: Offset, reach: Float): Grip? {
    if (!box.inflate(reach).contains(point)) return null
    // In a small box a finger can be within reach of both sides. The nearer one wins.
    val left = abs(point.x - box.left) <= reach && abs(point.x - box.left) <= abs(point.x - box.right)
    val right = !left && abs(point.x - box.right) <= reach
    val top = abs(point.y - box.top) <= reach && abs(point.y - box.top) <= abs(point.y - box.bottom)
    val bottom = !top && abs(point.y - box.bottom) <= reach
    return if (left || top || right || bottom) Grip(left, top, right, bottom) else WholeBox
}

/** This box after the finger moved [by], kept inside [frame] and no smaller than [least] either way. */
fun Rect.dragged(grip: Grip, by: Offset, frame: Rect, least: Float): Rect {
    if (grip == WholeBox) {
        return translate(
            by.x.coerceAtMost(frame.right - right).coerceAtLeast(frame.left - left),
            by.y.coerceAtMost(frame.bottom - bottom).coerceAtLeast(frame.top - top),
        )
    }
    return Rect(
        if (grip.left) (left + by.x).coerceAtMost(right - least).coerceAtLeast(frame.left) else left,
        if (grip.top) (top + by.y).coerceAtMost(bottom - least).coerceAtLeast(frame.top) else top,
        if (grip.right) (right + by.x).coerceAtLeast(left + least).coerceAtMost(frame.right) else right,
        if (grip.bottom) (bottom + by.y).coerceAtLeast(top + least).coerceAtMost(frame.bottom) else bottom,
    )
}

/** Where [picture] is drawn: whole, centred, and [margin] or more from the edges of [area]. */
private fun frameOf(picture: ImageBitmap, area: Size, margin: Float): Rect {
    val scale = minOf((area.width - 2 * margin) / picture.width, (area.height - 2 * margin) / picture.height)
    val size = Size(picture.width * scale, picture.height * scale)
    return Rect(Offset((area.width - size.width) / 2, (area.height - size.height) / 2), size)
}

private fun Rect.within(frame: Rect) = Rect(
    frame.left + left * frame.width, frame.top + top * frame.height,
    frame.left + right * frame.width, frame.top + bottom * frame.height,
)

private fun Rect.asPartOf(frame: Rect) = Rect(
    (left - frame.left) / frame.width, (top - frame.top) / frame.height,
    (right - frame.left) / frame.width, (bottom - frame.top) / frame.height,
)

/**
 * Offers to cut a just added photo down. [onCrop] gets the part to keep, as fractions of the photo.
 * [onKeep] keeps this photo whole, and [onClose] also every one still waiting.
 */
@Composable
fun CropDialog(
    name: String,
    number: Int,
    total: Int,
    busy: Boolean,
    onCrop: (Rect) -> Unit,
    onKeep: () -> Unit,
    onClose: () -> Unit,
) {
    // All its pixels, to still be sharp zoomed in.
    val picture = rememberPicture(name, 2048)
    var view by rememberSaveable(name, stateSaver = ViewSaver) { mutableStateOf(CropView()) }
    val accent = accent()
    Dialog(onDismissRequest = { if (!busy) onClose() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().navigationBarsPadding()) {
            Box(Modifier.fillMaxWidth().padding(8.dp)) {
                IconButton(onClick = onClose, Modifier.align(Alignment.CenterStart), enabled = !busy) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
                }
                Text(
                    if (total > 1) "Crop photo $number/$total" else "Crop photo",
                    Modifier.align(Alignment.Center),
                    color = Color.White,
                    style = heading(MaterialTheme.typography.titleMedium),
                )
            }
            // The margin keeps the corners within a finger's reach, and clear of the back gesture.
            val margin = 32.dp
            Canvas(
                Modifier.weight(1f).fillMaxWidth().clipToBounds().pointerInput(picture) {
                    val image = picture ?: return@pointerInput
                    // Not the ready-made drag and pinch detectors: they wait before they start,
                    // which leaves the box a little behind the finger.
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val frame = frameOf(image, size.toSize(), margin.toPx())
                        fun Offset.inFrame() = Offset(x / frame.width, y / frame.height)
                        val grip = gripAt(view.box.within(frame), down.position, 28.dp.toPx())
                        var pinched = false
                        do {
                            val event = awaitPointerEvent()
                            if (event.changes.count { it.pressed } > 1) {
                                pinched = true
                                val middle = event.calculateCentroid(useCurrent = false)
                                if (middle.isSpecified) {
                                    view = view.zoomed(event.calculateZoom(), (middle - frame.topLeft).inFrame())
                                        .moved(event.calculatePan().inFrame())
                                }
                            } else if (!pinched) {
                                // A finger left over from a pinch does nothing, or things would jump to it.
                                val by = event.changes.first().positionChange()
                                if (grip != null && grip != WholeBox || view.zoom == 1f && grip != null) {
                                    val bounds = view.photo.within(frame).intersect(frame)
                                    val least = minOf(48.dp.toPx(), bounds.width, bounds.height)
                                    val box = view.box.within(frame).dragged(grip, by, bounds, least)
                                    view = view.copy(box = box.asPartOf(frame))
                                } else if (view.zoom > 1f) {
                                    view = view.moved(by.inFrame())
                                }
                            }
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                    }
                },
            ) {
                val image = picture ?: return@Canvas
                val frame = frameOf(image, size, margin.toPx())
                val box = view.box.within(frame)
                val photo = view.photo.within(frame)
                drawImage(
                    image,
                    dstOffset = IntOffset(photo.left.roundToInt(), photo.top.roundToInt()),
                    dstSize = IntSize(photo.width.roundToInt(), photo.height.roundToInt()),
                )
                // What will be cut away is dimmed.
                clipRect(box.left, box.top, box.right, box.bottom, ClipOp.Difference) {
                    drawRect(Color.Black.copy(alpha = 0.65f))
                }
                for (third in 1..2) {
                    val x = box.left + box.width * third / 3
                    val y = box.top + box.height * third / 3
                    drawLine(Color.White.copy(alpha = 0.4f), Offset(x, box.top), Offset(x, box.bottom), 1.dp.toPx())
                    drawLine(Color.White.copy(alpha = 0.4f), Offset(box.left, y), Offset(box.right, y), 1.dp.toPx())
                }
                drawRect(Color.White, box.topLeft, box.size, style = Stroke(1.dp.toPx()))
                val arm = minOf(24.dp.toPx(), box.width / 2, box.height / 2)
                fun corner(at: Offset, x: Int, y: Int) {
                    drawLine(Color.White, at, at + Offset(arm * x, 0f), 4.dp.toPx(), StrokeCap.Round)
                    drawLine(Color.White, at, at + Offset(0f, arm * y), 4.dp.toPx(), StrokeCap.Round)
                }
                corner(box.topLeft, 1, 1)
                corner(box.topRight, -1, 1)
                corner(box.bottomLeft, 1, -1)
                corner(box.bottomRight, -1, -1)
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ZoomButton(R.drawable.ic_zoom_out, "Zoom out", !busy && view.zoom > 1f) {
                    view = view.zoomed(1 / ZoomStep, view.box.center)
                }
                Text(
                    "${(view.zoom * 10).roundToInt() / 10f}×",
                    Modifier.width(64.dp),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelLarge,
                )
                ZoomButton(R.drawable.ic_zoom_in, "Zoom in", !busy && view.zoom < MaxZoom) {
                    view = view.zoomed(ZoomStep, view.box.center)
                }
            }
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = onKeep,
                    modifier = Modifier.weight(1f).height(48.dp),
                    enabled = !busy,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                ) { Text("Use full photo") }
                Button(
                    onClick = { if (view.part == WholePhoto) onKeep() else onCrop(view.part) },
                    modifier = Modifier.weight(1f).height(48.dp),
                    enabled = !busy && picture != null,
                    colors = ButtonDefaults.buttonColors(containerColor = accent.strong, contentColor = accent.onStrong),
                ) { Text(if (busy) "Cropping…" else "Crop") }
            }
        }
    }
}

@Composable
private fun ZoomButton(icon: Int, label: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        colors = IconButtonDefaults.iconButtonColors(
            contentColor = Color.White,
            disabledContentColor = Color.White.copy(alpha = 0.3f),
        ),
    ) {
        Icon(painterResource(icon), contentDescription = label)
    }
}
