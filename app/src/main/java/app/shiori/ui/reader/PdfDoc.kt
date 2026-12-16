package app.shiori.ui.reader

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** Opens a PDF with Android's built-in renderer. Only one page can be rendered at a time, so calls are queued. */
class PdfDoc(file: File) {
    private val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = try {
        PdfRenderer(pfd)
    } catch (e: Exception) {
        pfd.close(); throw e
    }
    private val lock = Mutex()
    private var closed = false

    val pageCount: Int = renderer.pageCount

    suspend fun render(index: Int, targetWidth: Int): Bitmap? = lock.withLock {
        withContext(Dispatchers.IO) {
            if (closed || index !in 0 until pageCount) return@withContext null
            val page = renderer.openPage(index)
            try {
                val w = targetWidth.coerceIn(200, 2000)
                val h = (w.toFloat() * page.height / page.width.coerceAtLeast(1)).toInt().coerceIn(200, 4000)
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bmp
            } finally {
                page.close()
            }
        }
    }

    fun close() {
        CoroutineScope(Dispatchers.IO).launch {
            lock.withLock {
                if (!closed) {
                    closed = true
                    runCatching { renderer.close() }
                    runCatching { pfd.close() }
                }
            }
        }
    }
}
