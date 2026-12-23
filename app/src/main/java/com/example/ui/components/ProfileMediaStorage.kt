package com.example.ui.components

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Copies a user-selected Photo Picker URI into app-private storage so no broad
 * storage permissions are needed and the image remains readable across restarts.
 */
object ProfileMediaStorage {
    private const val MEDIA_DIR = "profile_media"
    private const val MAX_BYTES = 8L * 1024L * 1024L // 8 MB safety ceiling

    suspend fun savePickedImage(
        context: Context,
        uri: Uri,
        playerId: String,
        kind: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, MEDIA_DIR).apply { mkdirs() }
            val safeId = playerId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val fileName = "${kind}_${safeId}_${System.currentTimeMillis()}.img"
            val target = File(dir, fileName)

            val input = context.contentResolver.openInputStream(uri)
                ?: error("Unable to open selected image")
            input.use { stream ->
                FileOutputStream(target).use { out ->
                    val buffer = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_BYTES) {
                            target.delete()
                            error("Image is too large (max 8 MB)")
                        }
                        out.write(buffer, 0, read)
                    }
                    out.flush()
                }
            }

            // Clean up previous saved media of the same kind for this player
            dir.listFiles()?.forEach { existing ->
                if (existing.name.startsWith("${kind}_${safeId}_") && existing.absolutePath != target.absolutePath) {
                    existing.delete()
                }
            }

            target.absolutePath
        }
    }
}
