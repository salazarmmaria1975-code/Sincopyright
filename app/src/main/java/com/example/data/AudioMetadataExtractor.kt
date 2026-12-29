package com.example.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.example.model.TrackItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

class AudioMetadataExtractor(private val context: Context) {

    private val supportedExtensions = setOf(
        "flac", "wav", "alac", "m4a", "mp3", "aac", "ogg", "oga", "opus",
        "aiff", "aif", "dsf", "dff", "wv", "ape", "wma", "ac3", "eac3",
        "mka", "webm", "amr", "mid", "midi", "3gp", "mp4"
    )

    suspend fun extractTrack(uri: Uri): TrackItem? = withContext(Dispatchers.IO) {
        val rawName = queryDisplayName(uri) ?: "Pista de audio"
        val cleanName = rawName.substringBeforeLast(".")
        val mimeType = context.contentResolver.getType(uri) ?: guessMimeFromName(rawName)
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)

            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() } ?: cleanName
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.takeIf { it.isNotBlank() }
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                    ?.takeIf { it.isNotBlank() }
                ?: "Artista desconocido"
            val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                ?.takeIf { it.isNotBlank() } ?: "Biblioteca local"
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val bitrateBps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                ?.toIntOrNull() ?: 0
            val bitrateKbps = if (bitrateBps > 0) bitrateBps / 1000 else 0
            val sampleRateHz = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)
                    ?.toIntOrNull() ?: 44_100
            } else {
                44_100
            }
            val bitsPerSample = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITS_PER_SAMPLE)
                    ?.toIntOrNull() ?: 0
            } else {
                0
            }

            val formatLabel = resolveFormatLabel(mimeType, rawName)
            val isLossless = formatLabel in setOf("FLAC", "WAV", "ALAC", "AIFF", "DSD", "DSF", "DFF", "WV", "APE")
            val isHiRes = isLossless && (sampleRateHz > 48_000 || bitsPerSample >= 24 || bitrateKbps >= 1500)
            val bitDepthLabel = when {
                bitsPerSample >= 24 -> "${bitsPerSample}-BIT"
                bitsPerSample == 16 -> "16-BIT"
                isLossless && bitrateKbps >= 1500 -> "24-BIT"
                isLossless -> "16-BIT"
                else -> ""
            }

            val id = sha256Short(uri.toString())
            val coverPath = retriever.embeddedPicture?.let { bytes ->
                saveArtworkToCache(id, bytes)
            }

            TrackItem(
                id = id,
                uriString = uri.toString(),
                title = title,
                artist = artist,
                album = album,
                durationMs = durationMs,
                mimeType = mimeType,
                formatLabel = formatLabel,
                bitrateKbps = bitrateKbps,
                sampleRateHz = sampleRateHz,
                bitDepthLabel = bitDepthLabel,
                isHiRes = isHiRes,
                isLossless = isLossless,
                coverPath = coverPath,
                addedAt = System.currentTimeMillis()
            )
        } catch (_: Exception) {
            // Still allow Media3 ExoPlayer to attempt playback even if MediaMetadataRetriever doesn't parse tags
            val ext = rawName.substringAfterLast('.', "").lowercase()
            if (ext in supportedExtensions || mimeType.startsWith("audio/")) {
                val formatLabel = resolveFormatLabel(mimeType, rawName)
                val isLossless = formatLabel in setOf("FLAC", "WAV", "ALAC", "AIFF", "DSD", "DSF", "DFF", "WV", "APE")
                TrackItem(
                    id = sha256Short(uri.toString()),
                    uriString = uri.toString(),
                    title = cleanName,
                    artist = "Artista desconocido",
                    album = "Biblioteca local",
                    durationMs = 0L,
                    mimeType = mimeType,
                    formatLabel = formatLabel,
                    bitrateKbps = 0,
                    sampleRateHz = 44_100,
                    bitDepthLabel = if (isLossless) "LOSSLESS" else "",
                    isHiRes = false,
                    isLossless = isLossless,
                    coverPath = null,
                    addedAt = System.currentTimeMillis()
                )
            } else {
                null
            }
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun scanFolderTree(treeUri: Uri): List<Uri> = withContext(Dispatchers.IO) {
        val results = mutableListOf<Uri>()
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return@withContext results
        collectAudioUris(treeUri, rootDocId, results, depth = 0)
        results
    }

    private fun collectAudioUris(
        treeUri: Uri,
        parentDocId: String,
        out: MutableList<Uri>,
        depth: Int
    ) {
        if (depth > 4 || out.size >= 500) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME
        )
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                while (cursor.moveToNext() && out.size < 500) {
                    val docId = if (idCol >= 0) cursor.getString(idCol) else continue
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) ?: "" else ""
                    val name = if (nameCol >= 0) cursor.getString(nameCol) ?: "" else ""
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        collectAudioUris(treeUri, docId, out, depth + 1)
                    } else if (mime.startsWith("audio/") || isAudioExtension(name)) {
                        out.add(DocumentsContract.buildDocumentUriUsingTree(treeUri, docId))
                    }
                }
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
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
        }.getOrNull()
    }

    private fun saveArtworkToCache(id: String, bytes: ByteArray): String? {
        return runCatching {
            val dir = File(context.cacheDir, "artwork").apply { mkdirs() }
            val outFile = File(dir, "$id.jpg")
            FileOutputStream(outFile).use { it.write(bytes) }
            outFile.absolutePath
        }.getOrNull()
    }

    private fun isAudioExtension(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in supportedExtensions
    }

    private fun guessMimeFromName(name: String?): String {
        val ext = name?.substringAfterLast('.', "")?.lowercase() ?: return "audio/*"
        return when (ext) {
            "flac" -> "audio/flac"
            "wav" -> "audio/wav"
            "mp3" -> "audio/mpeg"
            "m4a", "alac" -> "audio/mp4"
            "ogg", "oga" -> "audio/ogg"
            "opus" -> "audio/opus"
            "aac" -> "audio/aac"
            "aiff", "aif" -> "audio/aiff"
            "ac3" -> "audio/ac3"
            "eac3" -> "audio/eac3"
            "mka" -> "audio/x-matroska"
            "webm" -> "audio/webm"
            "amr" -> "audio/amr"
            "wma" -> "audio/x-ms-wma"
            "wv" -> "audio/x-wavpack"
            "ape" -> "audio/x-ape"
            "dsf", "dff" -> "audio/x-dsf"
            else -> "audio/*"
        }
    }

    private fun resolveFormatLabel(mime: String, rawName: String): String {
        val ext = rawName.substringAfterLast('.', "").uppercase()
        return when {
            mime.contains("flac", true) || ext == "FLAC" -> "FLAC"
            mime.contains("wav", true) || mime.contains("x-wav", true) || ext == "WAV" -> "WAV"
            ext == "ALAC" -> "ALAC"
            mime.contains("aiff", true) || ext == "AIFF" || ext == "AIF" -> "AIFF"
            ext == "DSF" || ext == "DFF" -> "DSD"
            ext == "WV" -> "WV"
            ext == "APE" -> "APE"
            mime.contains("opus", true) || ext == "OPUS" -> "OPUS"
            mime.contains("ogg", true) || ext == "OGG" || ext == "OGA" -> "OGG"
            mime.contains("eac3", true) || ext == "EAC3" -> "E-AC-3"
            mime.contains("ac3", true) || ext == "AC3" -> "AC-3"
            mime.contains("matroska", true) || ext == "MKA" -> "MKA"
            mime.contains("webm", true) || ext == "WEBM" -> "WEBM"
            mime.contains("wma", true) || ext == "WMA" -> "WMA"
            mime.contains("amr", true) || ext == "AMR" -> "AMR"
            mime.contains("mpeg", true) || ext == "MP3" -> "MP3"
            mime.contains("mp4", true) || mime.contains("m4a", true) || ext == "M4A" -> "M4A"
            mime.contains("aac", true) || ext == "AAC" -> "AAC"
            ext.length in 2..4 -> ext
            else -> "AUDIO"
        }
    }

    private fun sha256Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }
}
