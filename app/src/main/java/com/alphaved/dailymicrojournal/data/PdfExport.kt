package com.alphaved.dailymicrojournal.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.alphaved.dailymicrojournal.R
import com.alphaved.dailymicrojournal.ui.Mood
import com.alphaved.dailymicrojournal.ui.formatDay
import com.alphaved.dailymicrojournal.ui.formatShortDay
import com.alphaved.dailymicrojournal.ui.isVideo
import java.io.File
import java.io.OutputStream
import kotlin.math.roundToInt

// An A4 page, measured in points.
private const val PageWidth = 595
private const val PageHeight = 842
private const val Margin = 48f
private const val TextWidth = PageWidth - 2 * Margin
private const val Bottom = PageHeight - Margin

private const val PhotoGap = 8f
private const val PhotoHeight = 200f

/** Enough to print a half-width photo sharply without making a huge file. */
private const val PhotoPixels = 700

// The same on every phone and theme: dark ink on white, which also prints well.
private const val Ink = 0xFF30352F.toInt()
private const val Muted = 0xFF7A7C73.toInt()
private const val Sage = 0xFF536344.toInt()
private const val Rule = 0xFFE7E0D6.toInt()

/** Writes [memories], in the order given, as a PDF with their photos. */
fun writePdf(context: Context, out: OutputStream, memories: List<SavedEntry>, media: (String) -> File) {
    fun font(id: Int) = ResourcesCompat.getFont(context, id)
    val regular = font(R.font.dm_sans_regular)
    val semibold = font(R.font.dm_sans_semibold)
    val heading = paint(font(R.font.dm_sans_bold), 24f, Sage)
    val meta = paint(regular, 9.5f, Muted)
    val title = paint(semibold, 14f, Ink)
    val body = paint(regular, 11f, Ink)
    val tags = paint(semibold, 9.5f, Sage)

    val document = PdfDocument()
    try {
        val pages = Pages(document, meta)
        pages.text("Moment", heading)
        val count = if (memories.size == 1) "1 memory" else "${memories.size} memories"
        val first = memories.minOfOrNull { it.day }
        val last = memories.maxOfOrNull { it.day }
        val range = when {
            first == null || last == null -> ""
            first == last -> "  ·  ${formatShortDay(first)}"
            else -> "  ·  ${formatShortDay(first)} – ${formatShortDay(last)}"
        }
        pages.text("My journal  ·  $count$range", meta)
        pages.rule()

        memories.forEach { memory ->
            val draft = memory.draft
            // A date is not left alone at the foot of a page.
            pages.keep(80f)
            val facts = listOfNotNull(
                formatDay(memory.day),
                Mood.of(draft.mood)?.let { "Mood: ${it.label}" },
                "Favorite".takeIf { draft.isFavorite },
            )
            pages.text(facts.joinToString("  ·  "), meta)
            if (draft.title.isNotBlank()) pages.text(draft.title, title)
            if (draft.content.isNotBlank()) pages.text(draft.content.trimEnd(), body)
            if (draft.tags.isNotEmpty()) pages.text(draft.tags.joinToString("  ") { "#$it" }, tags)
            val (videos, photos) = draft.photos.partition(::isVideo)
            photos.chunked(2).forEach { row -> pages.photos(row.mapNotNull { load(media(it)) }) }
            if (videos.isNotEmpty()) {
                val what = if (videos.size == 1) "1 video" else "${videos.size} videos"
                pages.text("$what (a PDF cannot play video)", meta)
            }
            pages.rule()
        }
        pages.finish()
        document.writeTo(out)
    } finally {
        document.close()
    }
}

private fun paint(face: Typeface?, size: Float, ink: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
    typeface = face
    textSize = size
    color = ink
}

/** The photo, no larger than the PDF needs. Null if it cannot be read. */
private fun load(file: File): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= PhotoPixels) sample *= 2
    val decoded = BitmapFactory.decodeFile(
        file.path,
        BitmapFactory.Options().apply {
            inSampleSize = sample
            // Half the memory of the usual kind; a long journal holds many photos at once.
            inPreferredConfig = Bitmap.Config.RGB_565
        },
    ) ?: return null
    val scale = PhotoPixels.toFloat() / maxOf(decoded.width, decoded.height)
    if (scale >= 1) return decoded
    return Bitmap.createScaledBitmap(
        decoded,
        (decoded.width * scale).roundToInt().coerceAtLeast(1),
        (decoded.height * scale).roundToInt().coerceAtLeast(1),
        true,
    )
}

/** Puts blocks one under another, going on to a new page when one is full. */
private class Pages(private val document: PdfDocument, private val footer: TextPaint) {
    private var number = 1
    private var page = start()
    private var y = Margin

    private fun start() = document.startPage(PdfDocument.PageInfo.Builder(PageWidth, PageHeight, number).create())

    fun finish() {
        val label = number.toString()
        page.canvas.drawText(label, (PageWidth - footer.measureText(label)) / 2, PageHeight - Margin / 2, footer)
        document.finishPage(page)
    }

    private fun turn() {
        finish()
        number++
        page = start()
        y = Margin
    }

    /** Starts a new page unless [height] still fits on this one. */
    fun keep(height: Float) {
        if (y + height > Bottom && y > Margin) turn()
    }

    /** Wrapped text, carried over to the next page line by line. */
    fun text(text: String, paint: TextPaint) {
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, TextWidth.toInt())
            .setLineSpacing(0f, 1.2f)
            .build()
        var line = 0
        while (line < layout.lineCount) {
            val top = layout.getLineTop(line)
            var end = line
            while (end < layout.lineCount && y + layout.getLineBottom(end) - top <= Bottom) end++
            if (end == line) {
                turn()
                continue
            }
            val height = layout.getLineBottom(end - 1) - top
            val canvas = page.canvas
            canvas.save()
            canvas.translate(Margin, y - top)
            canvas.clipRect(0, top, TextWidth.toInt(), top + height)
            layout.draw(canvas)
            canvas.restore()
            y += height
            line = end
        }
        y += 5f
    }

    /** Up to two photos side by side. */
    fun photos(row: List<Bitmap>) {
        if (row.isEmpty()) return
        val cell = (TextWidth - PhotoGap) / 2
        val sizes = row.map {
            val scale = minOf(cell / it.width, PhotoHeight / it.height)
            it.width * scale to it.height * scale
        }
        val height = sizes.maxOf { it.second }
        keep(height)
        val smooth = Paint(Paint.FILTER_BITMAP_FLAG)
        row.forEachIndexed { index, bitmap ->
            val left = Margin + index * (cell + PhotoGap)
            val (width, tall) = sizes[index]
            page.canvas.drawBitmap(bitmap, null, RectF(left, y, left + width, y + tall), smooth)
        }
        y += height + PhotoGap
    }

    /** A line between two memories. */
    fun rule() {
        y += 6f
        if (y < Bottom) page.canvas.drawLine(Margin, y, PageWidth - Margin, y, Paint().apply { color = Rule })
        y += 14f
    }
}
