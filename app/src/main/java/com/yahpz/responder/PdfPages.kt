package com.yahpz.responder

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The pages of an open document. */
interface PageSource {
    /** Width divided by height, one for each page. */
    val shapes: List<Float>

    /** Null once the document was closed, or when the page can't be drawn. */
    suspend fun draw(page: Int, widthPx: Int): ImageBitmap?

    fun close()
}

/** About a page on a sharp phone at 1.5 zoom. More would risk running out of memory. */
private const val MAX_PAGE_PIXELS = 6_000_000f

/** Android's renderer allows one open page at a time, so everything goes through one lock. */
private class PdfFilePages(private val renderer: PdfRenderer, override val shapes: List<Float>) : PageSource {
    private val lock = Mutex()
    private var closed = false

    override suspend fun draw(page: Int, widthPx: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        lock.withLock {
            if (closed) return@withLock null
            val shape = shapes[page]
            val width = widthPx.toFloat().coerceIn(1f, sqrt(MAX_PAGE_PIXELS * shape))
            runCatching {
                val bitmap = Bitmap.createBitmap(width.roundToInt(), (width / shape).roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(AndroidColor.WHITE)
                renderer.openPage(page).use { it.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) }
                bitmap.asImageBitmap()
            }.getOrNull()
        }
    }

    override fun close() {
        CoroutineScope(Dispatchers.IO).launch {
            lock.withLock {
                if (!closed) renderer.close()
                closed = true
            }
        }
    }
}

/** What came of opening a document's file. */
sealed interface OpenedPdf {
    class Ready(val pages: PageSource) : OpenedPdf

    /** The file is here, but this phone can't draw it: damaged, or locked with a password. */
    class Unreadable(val file: File) : OpenedPdf
    data object Failed : OpenedPdf
}

internal suspend fun openPdf(file: File?): OpenedPdf = withContext(Dispatchers.IO) {
    if (file == null) return@withContext OpenedPdf.Failed
    try {
        val input = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        val renderer = runCatching { PdfRenderer(input) }.onFailure { runCatching { input.close() } }.getOrThrow()
        val shapes = (0 until renderer.pageCount).map { page -> renderer.openPage(page).use { it.width.toFloat() / it.height } }
        if (shapes.isEmpty()) OpenedPdf.Unreadable(file) else OpenedPdf.Ready(PdfFilePages(renderer, shapes))
    } catch (_: IOException) {
        OpenedPdf.Unreadable(file)
    } catch (_: SecurityException) {
        // Locked with a password.
        OpenedPdf.Unreadable(file)
    } catch (_: IllegalStateException) {
        OpenedPdf.Unreadable(file)
    }
}

/** Whether another app took the file. */
internal fun openPdfElsewhere(context: Context, file: File): Boolean {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return try {
        context.startActivity(view)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

@Composable
internal fun PdfPage(pages: PageSource, page: Int, widthPx: Int, description: String, modifier: Modifier = Modifier, crop: Boolean = false) {
    var image by remember(pages, page) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(pages, page, widthPx) {
        // While two fingers still move, the old drawing is stretched; a sharp one comes when they rest.
        if (image != null) delay(ZOOM_REST_MS)
        pages.draw(page, widthPx)?.let { image = it }
    }
    // Paper stays white at night too.
    Box(modifier.background(Color.White)) {
        image?.let {
            Image(
                it,
                contentDescription = description,
                contentScale = if (crop) ContentScale.FillWidth else ContentScale.FillBounds,
                alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Sees two fingers before the scrolling list does, which would take them for a scroll. */
private suspend fun PointerInputScope.detectPinch(onZoom: (Float) -> Unit) = awaitEachGesture {
    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
    do {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        if (event.changes.count { it.pressed } > 1) {
            val change = event.calculateZoom()
            if (change != 1f) onZoom(change)
            event.changes.forEach { it.consume() }
        }
    } while (event.changes.any { it.pressed })
}

private const val ZOOM_REST_MS = 150L
private const val MAX_ZOOM = 4f
private const val DOUBLE_TAP_ZOOM = 2f

/** Every page under the one before. Two fingers or a double tap zoom; one finger moves around. */
@Composable
internal fun PdfReader(pages: PageSource, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxSize().background(FieldTheme.sunken), contentAlignment = Alignment.TopCenter) {
        val scope = rememberCoroutineScope()
        val list = rememberLazyListState()
        val sideways = rememberScrollState()
        var zoom by remember { mutableFloatStateOf(1f) }
        val viewWidth = constraints.maxWidth
        val viewHeight = constraints.maxHeight

        fun zoomTo(next: Float) {
            val target = next.coerceIn(1f, MAX_ZOOM)
            val change = target / zoom
            if (change == 1f) return
            zoom = target
            val page = list.firstVisibleItemIndex
            // What is in the middle of the screen stays there.
            val down = (list.firstVisibleItemScrollOffset + viewHeight / 2f) * change - viewHeight / 2f
            val across = (sideways.value + viewWidth / 2f) * change - viewWidth / 2f
            list.requestScrollToItem(page, down.roundToInt().coerceAtLeast(0))
            scope.launch {
                // The wider page is only there after the next layout.
                withFrameNanos {}
                sideways.scrollTo(across.roundToInt().coerceAtLeast(0))
            }
        }

        val pageWidth = with(LocalDensity.current) { (viewWidth * zoom).toDp() }
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(viewWidth, viewHeight) { detectPinch { change -> zoomTo(zoom * change) } }
                .pointerInput(viewWidth, viewHeight) { detectTapGestures(onDoubleTap = { zoomTo(if (zoom > 1f) 1f else DOUBLE_TAP_ZOOM) }) }
                .horizontalScroll(sideways, enabled = zoom > 1f),
        ) {
            LazyColumn(
                state = list,
                modifier = Modifier.width(pageWidth),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(pages.shapes.size) { page ->
                    PdfPage(
                        pages = pages,
                        page = page,
                        widthPx = (viewWidth * zoom).roundToInt(),
                        description = "עמוד ${page + 1} מתוך ${pages.shapes.size}",
                        modifier = Modifier.fillMaxWidth().aspectRatio(pages.shapes[page]),
                    )
                }
            }
        }
    }
}
