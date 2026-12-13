package com.clarifi.mobile

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.Executors

/** Bitmap ownership passes to the reader until ML Kit finishes, including on failure. */
object OnDeviceReader {
    private const val PICKED = "Selected screenshot"
    private const val MAX_SIDE = 2560
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    fun readSelection(resolver: ContentResolver, uri: Uri) {
        val id = AnalysisSession.begin()
        val timeout = Runnable {
            AnalysisSession.finish(id, EvidenceEngine.failure("Reading took too long. Try a smaller crop.", PICKED))
        }
        main.postDelayed(timeout, 20_000)
        worker.execute {
            val bitmap = try {
                require(uri.scheme == ContentResolver.SCHEME_CONTENT)
                decode(resolver, uri)
            } catch (_: Exception) { null }
            main.post {
                when {
                    AnalysisSession.current?.id != id || AnalysisSession.current?.result != null -> {
                        main.removeCallbacks(timeout)
                        bitmap?.recycle()
                    }
                    bitmap == null -> {
                        main.removeCallbacks(timeout)
                        AnalysisSession.finish(id, EvidenceEngine.failure(
                            "Try a different screenshot, or paste its caption.", PICKED))
                    }
                    else -> recognize(bitmap, PICKED) {
                        main.removeCallbacks(timeout)
                        AnalysisSession.finish(id, it)
                    }
                }
            }
        }
    }

    private fun decode(resolver: ContentResolver, uri: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val side = maxOf(info.size.width, info.size.height)
                if (side > MAX_SIDE) decoder.setTargetSampleSize(1 + (side - 1) / MAX_SIDE)
            }
        }
        // Older phones use two passes so a long scrolling screenshot isn't decoded full-size.
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        require(opts.outWidth > 0 && opts.outHeight > 0)
        opts.inJustDecodeBounds = false
        while (maxOf(opts.outWidth, opts.outHeight) / opts.inSampleSize > MAX_SIDE) {
            opts.inSampleSize *= 2
        }
        return resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }

    fun recognize(bitmap: Bitmap, origin: String, done: (EvidenceEngine.Result) -> Unit) {
        val failure = EvidenceEngine.failure("Couldn't read the text. Try again or paste the caption.", origin)
        val client = try { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
            catch (_: Exception) { bitmap.recycle(); done(failure); return }
        val task = try { client.process(InputImage.fromBitmap(bitmap, 0)) }
            catch (_: Exception) { bitmap.recycle(); client.close(); done(failure); return }
        task.addOnCompleteListener { result ->
            bitmap.recycle()
            client.close()
            done(if (result.isSuccessful) EvidenceEngine.analyze(result.result.text, origin) else failure)
        }
    }
}
