// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.recording

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.dareworldradio.android.BuildConfig
import com.dareworldradio.android.MainActivity
import com.dareworldradio.android.R
import com.dareworldradio.android.data.playlist.PlaylistStreamResolver
import com.dareworldradio.android.domain.model.RecordingMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL

data class RecordingUiState(
    val isRecording: Boolean = false,
    val stationUuid: String = "",
    val stationName: String = "",
    val mode: RecordingMode = RecordingMode.SINGLE_FILE,
    val currentFileName: String = "",
    val currentTrackTitle: String = "",
    val qualityLabel: String = "",
    val elapsedSeconds: Long = 0L,
    val bytesWritten: Long = 0L,
    val tracksSavedCount: Int = 0,
    val lastSavedFileName: String = "",
    val lastError: String? = null,
)

/**
 * Foreground service that records live internet radio streams reliably in the background.
 * Supports:
 * - Single-file mode (entire program in one file)
 * - Auto-split-by-song mode (parses inline Shoutcast/Icecast `icy-metaint` metadata cleanly,
 *   strips metadata blocks from recorded audio, and splits into named song files)
 * - Custom SAF folder (Document tree URI) or Music/DareWorldRadio (MediaStore / App Music)
 * - Optional automatic stop duration for scheduled timer recordings
 */
class RadioRecorderService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var recordingJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopRecordingInternal()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val stationUuid = intent.getStringExtra(EXTRA_STATION_UUID).orEmpty()
                val stationName = intent.getStringExtra(EXTRA_STATION_NAME).orEmpty().ifBlank { "Radio" }
                val streamUrl = intent.getStringExtra(EXTRA_STREAM_URL).orEmpty()
                val mode = RecordingMode.fromName(intent.getStringExtra(EXTRA_MODE))
                val folderUri = intent.getStringExtra(EXTRA_FOLDER_URI).orEmpty()
                val durationMinutes = intent.getIntExtra(EXTRA_DURATION_MINUTES, 0).coerceAtLeast(0)

                if (streamUrl.isBlank()) {
                    stopSelf()
                    return START_NOT_STICKY
                }

                startForegroundSafe(
                    buildNotification(
                        stationName = stationName,
                        elapsedSeconds = 0L,
                        bytesWritten = 0L,
                    )
                )
                startRecordingSession(
                    stationUuid = stationUuid,
                    stationName = stationName,
                    rawStreamUrl = streamUrl,
                    mode = mode,
                    folderUriStr = folderUri,
                    durationMinutes = durationMinutes,
                )
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        recordingJob?.cancel()
        serviceScope.cancel()
        if (_state.value.isRecording) {
            _state.value = _state.value.copy(isRecording = false)
        }
        super.onDestroy()
    }

    private fun stopRecordingInternal() {
        recordingJob?.cancel()
        recordingJob = null
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        stopSelf()
    }

    private fun startRecordingSession(
        stationUuid: String,
        stationName: String,
        rawStreamUrl: String,
        mode: RecordingMode,
        folderUriStr: String,
        durationMinutes: Int,
    ) {
        recordingJob?.cancel()
        recordingJob = serviceScope.launch {
            var activeTarget: RecordingOutputTarget? = null
            var connection: HttpURLConnection? = null
            val startedMs = System.currentTimeMillis()
            val stopAtMs = if (durationMinutes > 0) startedMs + durationMinutes * 60_000L else Long.MAX_VALUE

            var lastSavedName = ""
            var tracksSaved = 0

            _state.value = RecordingUiState(
                isRecording = true,
                stationUuid = stationUuid,
                stationName = stationName,
                mode = mode,
                elapsedSeconds = 0L,
                bytesWritten = 0L,
            )

            try {
                val resolvedUrl = PlaylistStreamResolver.resolveIfPlaylist(rawStreamUrl)
                connection = openStreamFollowingRedirects(resolvedUrl)
                val code = connection.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException("HTTP $code")
                }

                val contentType = connection.contentType
                val icyMetaInt = connection.getHeaderField("icy-metaint")?.trim()?.toIntOrNull() ?: 0
                val icyBr = connection.getHeaderField("icy-br")?.trim().orEmpty()
                val ext = IcyStreamTrackSplitter.extensionForContentType(contentType, resolvedUrl)
                val mime = IcyStreamTrackSplitter.mimeTypeForExtension(ext)
                val quality = buildString {
                    append(ext.removePrefix(".").uppercase())
                    if (icyBr.isNotBlank()) append(" ${icyBr}kbps")
                }

                var currentTrackTitle = ""
                var currentTrackKey = ""
                var lastSplitMs = startedMs

                val initialName = IcyStreamTrackSplitter.buildFileName(
                    stationName = stationName,
                    trackTitle = null,
                    extension = ext,
                    nowMillis = startedMs,
                )
                activeTarget = openOutputTarget(
                    displayName = initialName,
                    mimeType = mime,
                    folderUriStr = folderUriStr,
                )

                _state.value = _state.value.copy(
                    currentFileName = activeTarget.fileName,
                    qualityLabel = quality,
                )

                val input = BufferedInputStream(connection.inputStream, 16 * 1024)
                val buffer = ByteArray(8192)
                var bytesUntilMeta = icyMetaInt
                var currentFileBytes = 0L
                var totalSessionBytes = 0L
                var lastUiUpdateMs = startedMs

                while (isActive && System.currentTimeMillis() < stopAtMs) {
                    val toRead = if (icyMetaInt > 0 && bytesUntilMeta < buffer.size) {
                        bytesUntilMeta.coerceAtLeast(1)
                    } else {
                        buffer.size
                    }
                    val read = input.read(buffer, 0, toRead)
                    if (read <= 0) break

                    activeTarget?.outputStream?.write(buffer, 0, read)
                    currentFileBytes += read
                    totalSessionBytes += read

                    if (icyMetaInt > 0) {
                        bytesUntilMeta -= read
                        if (bytesUntilMeta <= 0) {
                            val lenByte = input.read()
                            if (lenByte < 0) break
                            val metaLen = lenByte * 16
                            if (metaLen > 0) {
                                val metaBuf = ByteArray(metaLen)
                                var offset = 0
                                while (offset < metaLen) {
                                    val r = input.read(metaBuf, offset, metaLen - offset)
                                    if (r <= 0) break
                                    offset += r
                                }
                                val rawMeta = String(metaBuf, 0, offset, Charsets.UTF_8)
                                val parsedTitle = IcyStreamTrackSplitter.parseStreamTitle(rawMeta)
                                val cleanTitle = IcyStreamTrackSplitter.normalizeTrackTitle(parsedTitle, stationName)
                                val newKey = IcyStreamTrackSplitter.trackDedupKey(cleanTitle)
                                val nowMs = System.currentTimeMillis()

                                if (mode == RecordingMode.SPLIT_BY_TRACK &&
                                    newKey.isNotEmpty() &&
                                    newKey != currentTrackKey &&
                                    (nowMs - lastSplitMs) >= 4_000L
                                ) {
                                    // Finalize current file cleanly
                                    val finished = activeTarget
                                    if (finished != null) {
                                        val kept = finalizeTarget(finished, currentFileBytes)
                                        if (kept) {
                                            lastSavedName = finished.fileName
                                            tracksSaved++
                                        }
                                    }
                                    currentTrackTitle = cleanTitle
                                    currentTrackKey = newKey
                                    lastSplitMs = nowMs
                                    currentFileBytes = 0L

                                    val nextName = IcyStreamTrackSplitter.buildFileName(
                                        stationName = stationName,
                                        trackTitle = cleanTitle,
                                        extension = ext,
                                        nowMillis = nowMs,
                                    )
                                    activeTarget = openOutputTarget(
                                        displayName = nextName,
                                        mimeType = mime,
                                        folderUriStr = folderUriStr,
                                    )
                                    _state.value = _state.value.copy(
                                        currentFileName = activeTarget.fileName,
                                        currentTrackTitle = cleanTitle,
                                        tracksSavedCount = tracksSaved,
                                        lastSavedFileName = lastSavedName,
                                    )
                                } else if (cleanTitle.isNotEmpty() && cleanTitle != currentTrackTitle) {
                                    currentTrackTitle = cleanTitle
                                    _state.value = _state.value.copy(currentTrackTitle = cleanTitle)
                                }
                            }
                            bytesUntilMeta = icyMetaInt
                        }
                    }

                    val nowMs = System.currentTimeMillis()
                    if (nowMs - lastUiUpdateMs >= 1000L) {
                        lastUiUpdateMs = nowMs
                        val elapsedSec = (nowMs - startedMs) / 1000L
                        _state.value = _state.value.copy(
                            elapsedSeconds = elapsedSec,
                            bytesWritten = totalSessionBytes,
                        )
                        updateNotification(stationName, elapsedSec, totalSessionBytes)
                    }
                }

                // Finalize last open file
                val finalTarget = activeTarget
                activeTarget = null
                if (finalTarget != null) {
                    val kept = finalizeTarget(finalTarget, currentFileBytes)
                    if (kept) {
                        lastSavedName = finalTarget.fileName
                        tracksSaved++
                    }
                }

                val totalElapsed = (System.currentTimeMillis() - startedMs) / 1000L
                _state.value = _state.value.copy(
                    isRecording = false,
                    elapsedSeconds = totalElapsed,
                    bytesWritten = totalSessionBytes,
                    tracksSavedCount = tracksSaved,
                    lastSavedFileName = lastSavedName,
                    lastError = null,
                )
            } catch (err: Throwable) {
                Log.w(TAG, "Recording stopped/error for $stationName", err)
                val target = activeTarget
                activeTarget = null
                if (target != null) {
                    val kept = runCatching { finalizeTarget(target, _state.value.bytesWritten) }.getOrDefault(false)
                    if (kept && lastSavedName.isBlank()) lastSavedName = target.fileName
                }
                val isCancelled = err is kotlinx.coroutines.CancellationException
                _state.value = _state.value.copy(
                    isRecording = false,
                    lastSavedFileName = lastSavedName,
                    lastError = if (isCancelled) null else (err.localizedMessage ?: err.javaClass.simpleName),
                )
            } finally {
                runCatching { connection?.disconnect() }
                runCatching {
                    ServiceCompat.stopForeground(this@RadioRecorderService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                }
                stopSelf()
            }
        }
    }

    private fun openStreamFollowingRedirects(startUrl: String): HttpURLConnection {
        var currentUrl = startUrl
        repeat(6) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 12_000
                readTimeout = 20_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "DareWorldRadio-Android/${BuildConfig.VERSION_NAME}")
                setRequestProperty("Icy-MetaData", "1")
                setRequestProperty("Accept", "*/*")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) throw IllegalStateException("Redirect without Location")
                currentUrl = URL(URL(currentUrl), loc).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects")
    }

    private data class RecordingOutputTarget(
        val fileName: String,
        val outputStream: OutputStream,
        val mediaStoreUri: Uri? = null,
        val documentUri: Uri? = null,
        val localFile: File? = null,
    )

    private fun openOutputTarget(
        displayName: String,
        mimeType: String,
        folderUriStr: String,
    ): RecordingOutputTarget {
        // 1. User-chosen SAF folder tree URI (if persisted permission still valid)
        if (folderUriStr.isNotBlank()) {
            runCatching {
                val treeUri = Uri.parse(folderUriStr)
                val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
                val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
                val createdUri = DocumentsContract.createDocument(contentResolver, parentDocUri, mimeType, displayName)
                if (createdUri != null) {
                    val os = contentResolver.openOutputStream(createdUri, "w")
                    if (os != null) {
                        return RecordingOutputTarget(
                            fileName = displayName,
                            outputStream = os,
                            documentUri = createdUri,
                        )
                    }
                }
            }
        }

        // 2. Android 10+ (API 29+): MediaStore Music/DareWorldRadio (no storage permission required)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/DareWorldRadio")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                val os = contentResolver.openOutputStream(uri, "w")
                if (os != null) {
                    return RecordingOutputTarget(
                        fileName = displayName,
                        outputStream = os,
                        mediaStoreUri = uri,
                    )
                }
            }
        }

        // 3. Fallback (API 26–28 or MediaStore unavailable): app-specific Music/DareWorldRadio
        val dir = File(getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: filesDir, "DareWorldRadio")
        dir.mkdirs()
        var candidate = File(dir, displayName)
        var suffix = 2
        val base = displayName.substringBeforeLast('.')
        val ext = displayName.substringAfterLast('.', "mp3")
        while (candidate.exists()) {
            candidate = File(dir, "${base}_$suffix.$ext")
            suffix++
        }
        return RecordingOutputTarget(
            fileName = candidate.name,
            outputStream = FileOutputStream(candidate),
            localFile = candidate,
        )
    }

    private fun finalizeTarget(target: RecordingOutputTarget, bytesWritten: Long): Boolean {
        runCatching {
            target.outputStream.flush()
            target.outputStream.close()
        }
        val isEmpty = bytesWritten < 128L
        if (target.mediaStoreUri != null) {
            if (isEmpty) {
                runCatching { contentResolver.delete(target.mediaStoreUri, null, null) }
                return false
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val done = ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }
                runCatching { contentResolver.update(target.mediaStoreUri, done, null, null) }
            }
            return true
        }
        if (target.documentUri != null) {
            if (isEmpty) {
                runCatching { DocumentsContract.deleteDocument(contentResolver, target.documentUri) }
                return false
            }
            return true
        }
        if (target.localFile != null) {
            if (isEmpty) {
                runCatching { target.localFile.delete() }
                return false
            }
            return true
        }
        return !isEmpty
    }

    private fun startForegroundSafe(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(stationName: String, elapsedSeconds: Long, bytesWritten: Long) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(stationName, elapsedSeconds, bytesWritten))
    }

    private fun buildNotification(
        stationName: String,
        elapsedSeconds: Long,
        bytesWritten: Long,
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            2101,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopIntent = Intent(this, RadioRecorderService::class.java).apply { action = ACTION_STOP }
        val stopPending = PendingIntent.getService(
            this,
            2102,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.recording_notification_title, stationName))
            .setContentText(
                getString(
                    R.string.recording_notification_body,
                    IcyStreamTrackSplitter.formatDuration(elapsedSeconds),
                    IcyStreamTrackSplitter.formatBytes(bytesWritten),
                )
            )
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPending)
            .addAction(0, getString(R.string.recording_stop), stopPending)
            .build()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.recording_notification_channel),
                NotificationManager.IMPORTANCE_LOW,
            )
            nm.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val TAG = "RadioRecorderService"
        private const val CHANNEL_ID = "dwr_recording_channel"
        private const val NOTIFICATION_ID = 4201

        const val ACTION_START = "com.dareworldradio.android.recording.START"
        const val ACTION_STOP = "com.dareworldradio.android.recording.STOP"
        const val EXTRA_STATION_UUID = "extra_station_uuid"
        const val EXTRA_STATION_NAME = "extra_station_name"
        const val EXTRA_STREAM_URL = "extra_stream_url"
        const val EXTRA_MODE = "extra_mode"
        const val EXTRA_FOLDER_URI = "extra_folder_uri"
        const val EXTRA_DURATION_MINUTES = "extra_duration_minutes"

        private val _state = MutableStateFlow(RecordingUiState())
        val state: StateFlow<RecordingUiState> = _state.asStateFlow()

        fun startRecording(
            context: Context,
            stationUuid: String,
            stationName: String,
            streamUrl: String,
            mode: RecordingMode,
            folderUri: String,
            durationMinutes: Int = 0,
        ) {
            val intent = Intent(context, RadioRecorderService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_STATION_UUID, stationUuid)
                putExtra(EXTRA_STATION_NAME, stationName)
                putExtra(EXTRA_STREAM_URL, streamUrl)
                putExtra(EXTRA_MODE, mode.name)
                putExtra(EXTRA_FOLDER_URI, folderUri)
                putExtra(EXTRA_DURATION_MINUTES, durationMinutes)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopRecording(context: Context) {
            val intent = Intent(context, RadioRecorderService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}
