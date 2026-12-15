package com.clarifi.mobile

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import java.nio.FloatBuffer
import java.nio.channels.FileChannel

/** One session per check, reused for all sampled frames. Run on the inspection worker. */
class VisualReader(private val context: Context) : java.io.Closeable {
    private var session: OrtSession? = null
    private var options: OrtSession.SessionOptions? = null

    private fun open(env: OrtEnvironment): OrtSession {
        val config = OrtSession.SessionOptions()
        options = config
        config.setIntraOpNumThreads(2)
        config.setInterOpNumThreads(1)
        return context.assets.openFd("detectra.onnx").use { asset ->
            java.io.FileInputStream(asset.fileDescriptor).use { stream ->
                val data = stream.channel.map(FileChannel.MapMode.READ_ONLY, asset.startOffset, asset.length)
                env.createSession(data, config).also { session = it }
            }
        }
    }

    fun sample(bitmap: Bitmap, position: String): Sample {
        if (minOf(bitmap.width, bitmap.height) < 224) return Sample(position, Sample.Signal.SMALL)
        val signal = try {
            val env = OrtEnvironment.getEnvironment()
            val model = session ?: open(env)
            OnnxTensor.createTensor(env, input(bitmap), longArrayOf(1, 3, 384, 384)).use { tensor ->
                model.run(mapOf("pixel_values" to tensor)).use { output ->
                    Sample.classify((output[0] as OnnxTensor).floatBuffer.get(0))
                }
            }
        } catch (_: Exception) { Sample.Signal.FAILED }
          catch (_: LinkageError) { Sample.Signal.FAILED }
        return Sample(position, signal)
    }

    private fun input(source: Bitmap): FloatBuffer {
        // Short edge 440, bilinear center crop 384, ImageNet RGB in NCHW order.
        val size = 384
        val scale = 440f / minOf(source.width, source.height)
        val w = source.width * scale
        val h = source.height * scale
        val target = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val rgb = IntArray(size * size)
        try {
            val bounds = RectF((size-w)/2, (size-h)/2, (size+w)/2, (size+h)/2)
            Canvas(target).drawBitmap(source, null, bounds, Paint(Paint.FILTER_BITMAP_FLAG))
            target.getPixels(rgb, 0, size, 0, 0, size, size)
        } finally { target.recycle() }
        val data = FloatArray(rgb.size * 3)
        rgb.forEachIndexed { i, color ->
            data[i] = (((color ushr 16) and 255) / 255f - .485f) / .229f
            data[i + rgb.size] = (((color ushr 8) and 255) / 255f - .456f) / .224f
            data[i + 2 * rgb.size] = ((color and 255) / 255f - .406f) / .225f
        }
        return FloatBuffer.wrap(data)
    }

    override fun close() {
        try { session?.close() } finally { options?.close() }
    }
}
