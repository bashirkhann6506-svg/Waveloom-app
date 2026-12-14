package com.waveloom.studio.core.audio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.waveloom.studio.core.model.TrackMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object AudioMetadataReader {

    suspend fun read(context: Context, uri: Uri): TrackMetadata = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        var title: String? = null
        var artist: String? = null
        var durationMs = 0L
        var albumArt: Bitmap? = null

        try {
            retriever.setDataSource(context, uri)
            title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
            artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L

            val embedded = retriever.embeddedPicture
            if (embedded != null) {
                albumArt = BitmapFactory.decodeByteArray(embedded, 0, embedded.size)
            }
        } catch (_: Exception) {
            // Fall back to display name if metadata tags are unavailable
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }

        if (title == null) {
            title = queryDisplayName(context, uri)
                ?.substringBeforeLast('.')
                ?.ifBlank { "Untitled Track" }
                ?: "Untitled Track"
        }

        TrackMetadata(
            uri = uri,
            title = title,
            artist = artist ?: "Unknown Artist",
            durationMs = durationMs,
            albumArt = albumArt
        )
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }
}
