// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.recording

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class RecordingStorageSource {
    SAF_TREE,
    MEDIA_STORE,
    APP_LOCAL_FILE,
}

@Immutable
data class SavedRecordingItem(
    val id: String,
    val uriString: String,
    val displayName: String,
    val format: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val createdAtMillis: Long,
    val sourceType: RecordingStorageSource,
    val localFilePath: String? = null,
) {
    val sizeDisplay: String
        get() = IcyStreamTrackSplitter.formatBytes(sizeBytes)

    val createdDisplay: String
        get() = if (createdAtMillis > 0L) {
            SimpleDateFormat("dd.MM.yyyy. HH:mm", Locale.getDefault()).format(Date(createdAtMillis))
        } else ""
}

/**
 * Discovers, renames, and deletes saved radio recordings across:
 * 1. User-selected SAF Document Tree folder
 * 2. Android 10+ MediaStore (`Music/DareWorldRadio`)
 * 3. App-specific `Music/DareWorldRadio` directory (Android 8–9 / fallback)
 */
class SavedRecordingsRepository(private val context: Context) {

    suspend fun listRecordings(folderUriStr: String): List<SavedRecordingItem> = withContext(Dispatchers.IO) {
        val result = ArrayList<SavedRecordingItem>()
        val seenIds = HashSet<String>()
        val seenNameSize = HashSet<String>()

        fun addIfNew(item: SavedRecordingItem) {
            if (!isAudioFileName(item.displayName)) return
            val dedupKey = "${item.displayName.lowercase(Locale.ROOT)}|${item.sizeBytes}"
            if (seenIds.add(item.id) && seenNameSize.add(dedupKey)) {
                result.add(item)
            }
        }

        // 1. Custom SAF tree folder
        if (folderUriStr.isNotBlank()) {
            runCatching {
                val treeUri = Uri.parse(folderUriStr)
                val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
                val projection = arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_SIZE,
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                )
                context.contentResolver.query(childrenUri, projection, null, null, null)?.use { c ->
                    val idxId = c.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val idxName = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val idxSize = c.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                    val idxMod = c.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                    val idxMime = c.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    while (c.moveToNext()) {
                        val mime = if (idxMime >= 0) c.getString(idxMime).orEmpty() else ""
                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                        val docId = if (idxId >= 0) c.getString(idxId).orEmpty() else continue
                        val name = if (idxName >= 0) c.getString(idxName).orEmpty() else continue
                        val size = if (idxSize >= 0 && !c.isNull(idxSize)) c.getLong(idxSize) else 0L
                        val mod = if (idxMod >= 0 && !c.isNull(idxMod)) c.getLong(idxMod) else 0L
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        addIfNew(
                            SavedRecordingItem(
                                id = docUri.toString(),
                                uriString = docUri.toString(),
                                displayName = name,
                                format = extractFormatLabel(name),
                                sizeBytes = size,
                                durationMs = 0L,
                                createdAtMillis = mod,
                                sourceType = RecordingStorageSource.SAF_TREE,
                            )
                        )
                    }
                }
            }
        }

        // 2. Android 10+ MediaStore Music/DareWorldRadio
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val projection = arrayOf(
                    MediaStore.Audio.Media._ID,
                    MediaStore.Audio.Media.DISPLAY_NAME,
                    MediaStore.Audio.Media.SIZE,
                    MediaStore.Audio.Media.DURATION,
                    MediaStore.Audio.Media.DATE_MODIFIED,
                )
                val selection = "${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ? AND ${MediaStore.Audio.Media.IS_PENDING} = 0"
                val args = arrayOf("%DareWorldRadio%")
                val sort = "${MediaStore.Audio.Media.DATE_MODIFIED} DESC"
                context.contentResolver.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    selection,
                    args,
                    sort,
                )?.use { c ->
                    val idxId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                    val idxName = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                    val idxSize = c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                    val idxDur = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                    val idxMod = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)
                    while (c.moveToNext()) {
                        val rowId = c.getLong(idxId)
                        val name = c.getString(idxName).orEmpty()
                        val size = c.getLong(idxSize)
                        val dur = c.getLong(idxDur).coerceAtLeast(0L)
                        val modMs = c.getLong(idxMod) * 1000L
                        val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, rowId)
                        addIfNew(
                            SavedRecordingItem(
                                id = uri.toString(),
                                uriString = uri.toString(),
                                displayName = name,
                                format = extractFormatLabel(name),
                                sizeBytes = size,
                                durationMs = dur,
                                createdAtMillis = modMs,
                                sourceType = RecordingStorageSource.MEDIA_STORE,
                            )
                        )
                    }
                }
            }
        }

        // 3. App-specific Music/DareWorldRadio fallback directory
        runCatching {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir, "DareWorldRadio")
            if (dir.exists() && dir.isDirectory) {
                dir.listFiles()?.forEach { file ->
                    if (file.isFile && file.length() >= 128L) {
                        val fileUri = Uri.fromFile(file)
                        addIfNew(
                            SavedRecordingItem(
                                id = file.absolutePath,
                                uriString = fileUri.toString(),
                                displayName = file.name,
                                format = extractFormatLabel(file.name),
                                sizeBytes = file.length(),
                                durationMs = 0L,
                                createdAtMillis = file.lastModified(),
                                sourceType = RecordingStorageSource.APP_LOCAL_FILE,
                                localFilePath = file.absolutePath,
                            )
                        )
                    }
                }
            }
        }

        result.sortByDescending { it.createdAtMillis }
        result
    }

    suspend fun renameRecording(
        item: SavedRecordingItem,
        newNameInput: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val dot = item.displayName.lastIndexOf('.')
            val originalExt = if (dot > 0) item.displayName.substring(dot) else ".mp3"
            val stripped = newNameInput.trim()
                .replace(Regex("""\.(mp3|aac|m4a|ogg|flac|wav)$""", RegexOption.IGNORE_CASE), "")
            val cleanBase = IcyStreamTrackSplitter.sanitizeBaseName(stripped.replace(' ', '_'))
            if (cleanBase.isBlank()) {
                throw IllegalArgumentException("INVALID_NAME")
            }
            val finalFileName = "$cleanBase$originalExt"
            if (finalFileName.equals(item.displayName, ignoreCase = true)) {
                return@runCatching item.displayName
            }

            when (item.sourceType) {
                RecordingStorageSource.SAF_TREE -> {
                    val uri = Uri.parse(item.uriString)
                    val renamedUri = DocumentsContract.renameDocument(context.contentResolver, uri, finalFileName)
                        ?: throw IllegalStateException("SAF_RENAME_FAILED")
                    // Confirm URI created
                    if (renamedUri.toString().isBlank()) throw IllegalStateException("SAF_RENAME_FAILED")
                    finalFileName
                }
                RecordingStorageSource.MEDIA_STORE -> {
                    val uri = Uri.parse(item.uriString)
                    val values = ContentValues().apply {
                        put(MediaStore.Audio.Media.DISPLAY_NAME, finalFileName)
                    }
                    val updated = context.contentResolver.update(uri, values, null, null)
                    if (updated <= 0) throw IllegalStateException("MEDIASTORE_RENAME_FAILED")
                    finalFileName
                }
                RecordingStorageSource.APP_LOCAL_FILE -> {
                    val path = item.localFilePath ?: throw IllegalStateException("MISSING_FILE")
                    val src = File(path)
                    if (!src.exists()) throw IllegalStateException("MISSING_FILE")
                    val dst = File(src.parentFile, finalFileName)
                    if (dst.exists()) throw IllegalStateException("ALREADY_EXISTS")
                    if (!src.renameTo(dst)) throw IllegalStateException("FILE_RENAME_FAILED")
                    finalFileName
                }
            }
        }
    }

    suspend fun deleteRecording(item: SavedRecordingItem): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            when (item.sourceType) {
                RecordingStorageSource.SAF_TREE -> {
                    val deleted = DocumentsContract.deleteDocument(context.contentResolver, Uri.parse(item.uriString))
                    if (!deleted) throw IllegalStateException("SAF_DELETE_FAILED")
                }
                RecordingStorageSource.MEDIA_STORE -> {
                    val deleted = context.contentResolver.delete(Uri.parse(item.uriString), null, null)
                    if (deleted <= 0) throw IllegalStateException("MEDIASTORE_DELETE_FAILED")
                }
                RecordingStorageSource.APP_LOCAL_FILE -> {
                    val path = item.localFilePath ?: throw IllegalStateException("MISSING_FILE")
                    val file = File(path)
                    if (file.exists() && !file.delete()) {
                        throw IllegalStateException("FILE_DELETE_FAILED")
                    }
                }
            }
        }
    }

    companion object {
        private val SUPPORTED_EXTENSIONS = setOf("mp3", "aac", "m4a", "ogg", "flac", "wav")

        fun isAudioFileName(name: String): Boolean {
            val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
            return ext in SUPPORTED_EXTENSIONS
        }

        fun extractFormatLabel(name: String): String {
            val ext = name.substringAfterLast('.', "mp3").uppercase(Locale.ROOT)
            return ext.ifBlank { "MP3" }
        }
    }
}
