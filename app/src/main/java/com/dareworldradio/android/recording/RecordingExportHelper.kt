// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.recording

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.io.InputStream
import java.util.Locale

sealed class RingtoneSetResult {
    data object Success : RingtoneSetResult()
    data object NeedsWriteSettingsPermission : RingtoneSetResult()
    data class UnsupportedOrFailed(val message: String) : RingtoneSetResult()
}

/**
 * Provides safe, accessible Save-As (SAF), Share (Android Sharesheet + Content URI),
 * and Set-as-Ringtone (MediaStore + RingtoneManager) operations for "My Recordings".
 */
object RecordingExportHelper {

    private fun resolveMimeType(item: SavedRecordingItem): String {
        val ext = "." + item.format.trim().trimStart('.').lowercase(Locale.ROOT)
        return IcyStreamTrackSplitter.mimeTypeForExtension(ext)
    }

    fun openRecordingInputStream(context: Context, item: SavedRecordingItem): InputStream? {
        if (!item.localFilePath.isNullOrBlank()) {
            val f = File(item.localFilePath)
            if (f.exists()) return f.inputStream()
        }
        val uri = Uri.parse(item.uriString)
        return when (uri.scheme) {
            "content" -> context.contentResolver.openInputStream(uri)
            "file" -> uri.path?.let { File(it).takeIf(File::exists)?.inputStream() }
            else -> File(item.uriString).takeIf(File::exists)?.inputStream()
        }
    }

    /**
     * Copies [item] to a user-selected Android Storage Access Framework (SAF) destination URI
     * without altering or deleting the original recording.
     */
    fun copyRecordingToSafUri(context: Context, item: SavedRecordingItem, destUri: Uri): Result<Long> =
        runCatching {
            val input = openRecordingInputStream(context, item)
                ?: error("Source recording cannot be opened.")
            val output = context.contentResolver.openOutputStream(destUri)
                ?: error("Destination location cannot be opened for writing.")
            input.use { src ->
                output.use { dst ->
                    src.copyTo(dst)
                }
            }
        }

    /**
     * Resolves a shareable Content URI for [item] (using FileProvider for app-private files)
     * and constructs an Android Sharesheet chooser intent with read permission granted.
     */
    fun createShareChooserIntent(context: Context, item: SavedRecordingItem, chooserTitle: String): Result<Intent> =
        runCatching {
            val shareUri = resolveShareableContentUri(context, item)
            val mime = resolveMimeType(item)
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, shareUri)
                putExtra(Intent.EXTRA_SUBJECT, item.displayName)
                clipData = ClipData.newUri(context.contentResolver, item.displayName, shareUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            Intent.createChooser(sendIntent, chooserTitle).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

    private fun resolveShareableContentUri(context: Context, item: SavedRecordingItem): Uri {
        val parsed = Uri.parse(item.uriString)
        if (parsed.scheme == "content") return parsed
        val file = when {
            !item.localFilePath.isNullOrBlank() -> File(item.localFilePath)
            parsed.scheme == "file" -> File(parsed.path ?: "")
            else -> File(item.uriString)
        }
        require(file.exists()) { "Recording file does not exist." }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun createWriteSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    /**
     * Sets [item] as the device default ringtone by copying it into MediaStore Ringtones
     * (never modifying the original recording). Checks Settings.System.canWrite first.
     */
    fun setAsRingtone(context: Context, item: SavedRecordingItem): RingtoneSetResult {
        if (!Settings.System.canWrite(context)) {
            return RingtoneSetResult.NeedsWriteSettingsPermission
        }
        return runCatching {
            val mime = resolveMimeType(item)
            val ext = when {
                mime.contains("aac", true) -> ".aac"
                mime.contains("ogg", true) -> ".ogg"
                mime.contains("wav", true) -> ".wav"
                else -> ".mp3"
            }
            val safeTitle = item.displayName.ifBlank { "DareWorldRadio_Ringtone" }
            val fileName = if (safeTitle.endsWith(ext, ignoreCase = true)) safeTitle else "$safeTitle$ext"

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.TITLE, safeTitle)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.Audio.Media.IS_RINGTONE, true)
                put(MediaStore.Audio.Media.IS_MUSIC, false)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_RINGTONES)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }

            val resolver = context.contentResolver
            val insertedUri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: return RingtoneSetResult.UnsupportedOrFailed("Device MediaStore rejected ringtone creation.")

            val input = openRecordingInputStream(context, item)
                ?: return RingtoneSetResult.UnsupportedOrFailed("Cannot read recording file.")

            input.use { src ->
                resolver.openOutputStream(insertedUri)?.use { dst ->
                    src.copyTo(dst)
                } ?: return RingtoneSetResult.UnsupportedOrFailed("Cannot write ringtone file.")
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                resolver.update(insertedUri, done, null, null)
            }

            RingtoneManager.setActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE, insertedUri)
            RingtoneSetResult.Success
        }.getOrElse { err ->
            RingtoneSetResult.UnsupportedOrFailed(err.localizedMessage ?: "Setting ringtone is not supported on this device.")
        }
    }
}
