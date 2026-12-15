package com.clarifi.mobile

import android.content.ContentResolver
import android.content.Context
import android.media.MediaMetadataRetriever
import com.google.android.gms.tasks.Tasks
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
    private const val MAX_SIDE = 2560
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private fun pending(id: Long) = AnalysisSession.current?.let { it.id == id && it.result == null } == true

    fun readSelection(context: Context, uri: Uri) {
        val id = AnalysisSession.begin()
        val resolver = context.contentResolver
        val timeout = Runnable {
            AnalysisSession.finish(id, EvidenceEngine.failure("Reading took too long. Try a shorter clip or a smaller image.", "Selected media"))
        }
        main.postDelayed(timeout, 60_000)
        worker.execute {
            val result = try {
                require(uri.scheme == ContentResolver.SCHEME_CONTENT)
                val mime = resolver.getType(uri).orEmpty().lowercase()
                val video = mime.startsWith("video/")
                val credential = CredentialReader.inspect(resolver, uri, mime)
                if (!pending(id)) return@execute
                if (video) inspectVideo(context, uri, credential, id)
                else {
                    val bitmap = decode(resolver, uri)
                    if (bitmap == null) unreadable(credential)
                    else inspectImage(context, bitmap, "Selected image", credential)
                }
            } catch (_: Exception) {
                EvidenceEngine.failure("Try an original photo or MP4 stored on this phone.", "Selected media")
            }
            main.post {
                main.removeCallbacks(timeout)
                AnalysisSession.finish(id, result)
            }
        }
    }

    fun checkScreen(context: Context, bitmap: Bitmap, done: (EvidenceEngine.Result) -> Unit) {
        worker.execute {
            val result = try { inspectImage(context, bitmap, "Screen check", ManifestReport.screen) }
                catch (_: Exception) { EvidenceEngine.failure("Try checking the original file instead.") }
            main.post { done(result) }
        }
    }

    private fun inspectImage(context: Context, bitmap: Bitmap, origin: String, credential: Finding): EvidenceEngine.Result {
        try {
            val samples = VisualReader(context).use { listOf(it.sample(bitmap, "Center crop")) }
            return readText(bitmap, origin).copy(media = MediaEvidence(credential, Sample.summary(samples, false), samples))
        } finally { bitmap.recycle() }
    }

    private fun unreadable(credential: Finding) =
        EvidenceEngine.failure("Try a different file or paste the caption.", "Selected media").copy(
            media = MediaEvidence(credential, Finding("Pixels unavailable", "Could not decode this file."), emptyList()))

    private fun inspectVideo(context: Context, uri: Uri, credential: Finding, id: Long): EvidenceEngine.Result {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?: return unreadable(credential)
            if (duration <= 0) return unreadable(credential)
            val samples = mutableListOf<Sample>()
            var caption: EvidenceEngine.Result? = null
            VisualReader(context).use { reader ->
                for (percent in listOf(15, 50, 85)) {
                    if (!pending(id)) break
                    val timeUs = duration * percent * 10L
                    val point = "${timeUs / 1_000_000}.${(timeUs / 100_000) % 10}s"
                    val frame = try {
                        if (Build.VERSION.SDK_INT >= 27) retriever.getScaledFrameAtTime(
                            timeUs, MediaMetadataRetriever.OPTION_CLOSEST, 1440, 1440)
                        else retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                    } catch (_: RuntimeException) { null }
                    if (frame == null) {
                        samples += Sample(point, Sample.Signal.FAILED)
                        continue
                    }
                    try {
                        samples += reader.sample(frame, point)
                        if (percent == 50) caption = readText(frame, "Video midpoint")
                    } finally { frame.recycle() }
                }
            }
            val text = caption ?: EvidenceEngine.failure("The middle frame could not be read.", "Video midpoint")
            return text.copy(media = MediaEvidence(credential, Sample.summary(samples, true), samples))
        } catch (_: Exception) { return unreadable(credential) }
          finally { retriever.release() }
    }

    private fun readText(bitmap: Bitmap, origin: String): EvidenceEngine.Result = try {
        val client = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val text = Tasks.await(client.process(InputImage.fromBitmap(bitmap, 0))).text
            EvidenceEngine.analyze(text, origin)
        } finally { client.close() }
    } catch (_: Exception) { EvidenceEngine.failure("Couldn’t read the words. Try pasting the caption.", origin) }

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
}
