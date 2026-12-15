package com.clarifi.mobile

import android.content.ContentResolver
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import org.contentauth.c2pa.*

object CredentialReader {
    fun inspect(resolver: ContentResolver, uri: Uri, mime: String): Finding {
        if (Build.VERSION.SDK_INT < 28) return Finding("Android 9 required", "Other checks are still available.")
        return try {
            OfflineC2pa.read(resolver, uri, mime)
        } catch (_: LinkageError) {
            Finding("Reader unavailable", "The credential library could not load on this phone.")
        } catch (e: Exception) {
            val reason = e.message.orEmpty().lowercase()
            when {
                "remotemanifest" in reason || "remote manifest" in reason ->
                    Finding("Remote record", "ClariFi only verifies embedded records. No external request was made.")
                "jumbfnotfound" in reason || "no jumbf" in reason || "manifestnotfound" in reason ||
                    "no manifest" in reason || "jumbf not found" in reason -> ManifestReport.absent
                else -> ManifestReport.unavailable
            }
        }
    }
}

@androidx.annotation.RequiresApi(28)
private object OfflineC2pa {
    private const val SETTINGS = """{"verify":{"verify_after_reading":true,"verify_trust":true,"remote_manifest_fetch":false,"ocsp_fetch":false}}"""

    fun read(resolver: ContentResolver, uri: Uri, mime: String): Finding {
        if (mime !in Reader.supportedMimeTypes()) return Finding("Unsupported format", "Try the original JPEG, PNG or MP4.")
        val fd = resolver.openFileDescriptor(uri, "r") ?: return ManifestReport.unavailable
        ParcelFileDescriptor.AutoCloseInputStream(fd).use { input ->
            val channel = input.channel
            val length = channel.size()
            if (length > 256L * 1024 * 1024) return Finding("Record check skipped", "Offline signature checks are limited to 256 MB.")
            require(length > 0)
            channel.position(0)
            CallbackStream.forReading(
                reader = { bytes, n -> input.read(bytes, 0, n).coerceAtLeast(0) },
                seeker = { offset, origin ->
                    val start = when (origin) {
                        SeekMode.START -> 0L
                        SeekMode.CURRENT -> channel.position()
                        SeekMode.END -> length
                    }
                    val target = Math.addExact(start, offset)
                    require(target in 0L..length)
                    channel.position(target).position()
                }
            ).use { stream ->
                C2PASettings.create().use { settings ->
                    settings.updateFromString(SETTINGS, "json")
                    C2PAContext.fromSettings(settings).use { context ->
                        Reader.fromContext(context).use { reader ->
                            reader.withStream(mime, stream)
                            if (!reader.isEmbedded()) return ManifestReport.absent
                            return ManifestReport.parse(reader.json())
                        }
                    }
                }
            }
        }
    }
}
