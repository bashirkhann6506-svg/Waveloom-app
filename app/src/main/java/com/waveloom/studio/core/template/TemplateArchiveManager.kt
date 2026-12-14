package com.waveloom.studio.core.template

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.FileProvider
import com.waveloom.studio.core.model.LayerNode
import com.waveloom.studio.core.model.ProjectState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class SavedTemplateInfo(
    val file: File,
    val displayName: String,
    val lastModifiedMs: Long,
    val sizeBytes: Long
)

/**
 * Serializes and bundles a WaveLoom template as a single portable .wloom (ZIP) file containing:
 *  - template.json (ProjectState)
 *  - images/<layerId>.png (custom images used by ImageLayers)
 */
class TemplateArchiveManager(private val context: Context) {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val templatesDir: File
        get() = File(context.filesDir, "templates").apply { mkdirs() }

    private val extractedAssetsRoot: File
        get() = File(context.filesDir, "template_assets").apply { mkdirs() }

    private val shareCacheDir: File
        get() = File(context.cacheDir, "shared_templates").apply { mkdirs() }

    suspend fun listSavedTemplates(): List<SavedTemplateInfo> = withContext(Dispatchers.IO) {
        templatesDir.listFiles { f -> f.isFile && (f.extension.equals("wloom", true) || f.extension.equals("zip", true)) }
            ?.sortedByDescending { it.lastModified() }
            ?.map { f ->
                SavedTemplateInfo(
                    file = f,
                    displayName = f.nameWithoutExtension,
                    lastModifiedMs = f.lastModified(),
                    sizeBytes = f.length()
                )
            } ?: emptyList()
    }

    suspend fun saveToLibrary(project: ProjectState, name: String): File = withContext(Dispatchers.IO) {
        val safeSlug = name.trim()
            .ifBlank { "WaveLoom_Template" }
            .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
        val targetFile = File(templatesDir, "$safeSlug.wloom")
        val namedProject = project.copy(templateName = name.trim().ifBlank { project.templateName })
        FileOutputStream(targetFile).use { out ->
            writeArchive(namedProject, out)
        }
        targetFile
    }

    suspend fun exportToUri(project: ProjectState, destUri: Uri, name: String) = withContext(Dispatchers.IO) {
        val namedProject = project.copy(templateName = name.trim().ifBlank { project.templateName })
        context.contentResolver.openOutputStream(destUri)?.use { out ->
            writeArchive(namedProject, out)
        } ?: throw IllegalStateException("Unable to open destination file for writing.")
    }

    suspend fun loadFromFile(file: File): ProjectState = withContext(Dispatchers.IO) {
        FileInputStream(file).use { input ->
            readArchive(input)
        }
    }

    suspend fun loadFromUri(uri: Uri): ProjectState = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.use { input ->
            readArchive(input)
        } ?: throw IllegalStateException("Unable to read selected template file.")
    }

    suspend fun deleteSavedTemplate(file: File): Boolean = withContext(Dispatchers.IO) {
        file.delete()
    }

    suspend fun createShareIntent(project: ProjectState, name: String): Intent = withContext(Dispatchers.IO) {
        val safeSlug = name.trim()
            .ifBlank { "WaveLoom_Template" }
            .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
        val shareFile = File(shareCacheDir, "$safeSlug.wloom")
        val namedProject = project.copy(templateName = name.trim().ifBlank { project.templateName })
        FileOutputStream(shareFile).use { out ->
            writeArchive(namedProject, out)
        }
        buildShareIntentForFile(shareFile, namedProject.templateName)
    }

    fun buildShareIntentForFile(file: File, title: String): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "WaveLoom Template: $title")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun writeArchive(project: ProjectState, outputStream: OutputStream) {
        val imagePayloads = mutableMapOf<String, ByteArray>()

        val portableLayers = project.layers.map { layer ->
            if (layer is LayerNode.ImageLayer && !layer.imagePath.isNullOrBlank()) {
                val pngBytes = encodeImageAsPng(layer.imagePath)
                if (pngBytes != null) {
                    val safeLayerId = layer.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
                    val archivePath = "images/$safeLayerId.png"
                    imagePayloads[archivePath] = pngBytes
                    layer.copy(imagePath = archivePath, useTrackArtwork = false)
                } else {
                    layer
                }
            } else {
                layer
            }
        }

        val portableState = project.copy(layers = portableLayers)
        val jsonBytes = json.encodeToString(ProjectState.serializer(), portableState)
            .toByteArray(Charsets.UTF_8)

        ZipOutputStream(outputStream).use { zip ->
            zip.putNextEntry(ZipEntry("template.json"))
            zip.write(jsonBytes)
            zip.closeEntry()

            for ((entryName, bytes) in imagePayloads) {
                zip.putNextEntry(ZipEntry(entryName))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
    }

    private fun readArchive(inputStream: InputStream): ProjectState {
        val extractDir = File(extractedAssetsRoot, UUID.randomUUID().toString()).apply { mkdirs() }
        var templateJsonText: String? = null
        val extractedPaths = mutableMapOf<String, String>()

        ZipInputStream(inputStream).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val normalizedName = entry.name.replace('\\', '/').trimStart('/')
                    if (normalizedName == "template.json") {
                        templateJsonText = zip.readBytes().toString(Charsets.UTF_8)
                    } else if (normalizedName.startsWith("images/")) {
                        val targetFile = File(extractDir, normalizedName)
                        val canonicalDir = extractDir.canonicalPath
                        val canonicalTarget = targetFile.canonicalPath
                        if (!canonicalTarget.startsWith(canonicalDir + File.separator)) {
                            throw SecurityException("Blocked unsafe ZIP path: ${entry.name}")
                        }
                        targetFile.parentFile?.mkdirs()
                        FileOutputStream(targetFile).use { out ->
                            zip.copyTo(out)
                        }
                        extractedPaths[normalizedName] = targetFile.absolutePath
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        val rawJson = templateJsonText
            ?: throw IllegalArgumentException("Invalid template archive: missing template.json")

        val parsed = json.decodeFromString(ProjectState.serializer(), rawJson)
        val hydratedLayers = parsed.layers.map { layer ->
            if (layer is LayerNode.ImageLayer && !layer.imagePath.isNullOrBlank()) {
                val localPath = extractedPaths[layer.imagePath]
                if (localPath != null) {
                    layer.copy(imagePath = localPath, useTrackArtwork = false)
                } else {
                    layer.copy(imagePath = null, useTrackArtwork = true)
                }
            } else {
                layer
            }
        }
        return parsed.copy(layers = hydratedLayers)
    }

    private fun encodeImageAsPng(pathOrUri: String): ByteArray? {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (pathOrUri.startsWith("content://") || pathOrUri.startsWith("file://")) {
                val uri = Uri.parse(pathOrUri)
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
                opts.inSampleSize = computeSampleSize(opts.outWidth, opts.outHeight, 1440)
                opts.inJustDecodeBounds = false
                val bmp = context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                } ?: return null
                compressBitmapPng(bmp)
            } else {
                BitmapFactory.decodeFile(pathOrUri, opts)
                opts.inSampleSize = computeSampleSize(opts.outWidth, opts.outHeight, 1440)
                opts.inJustDecodeBounds = false
                val bmp = BitmapFactory.decodeFile(pathOrUri, opts) ?: return null
                compressBitmapPng(bmp)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun compressBitmapPng(bmp: Bitmap): ByteArray {
        val baos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, baos)
        bmp.recycle()
        return baos.toByteArray()
    }

    private fun computeSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var sample = 1
        var w = width
        var h = height
        while (w > maxDim || h > maxDim) {
            sample *= 2
            w /= 2
            h /= 2
        }
        return sample
    }
}
