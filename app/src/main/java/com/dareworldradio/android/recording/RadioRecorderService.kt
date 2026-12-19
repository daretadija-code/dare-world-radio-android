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
import android.os.PowerManager
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.dareworldradio.android.BuildConfig
import com.dareworldradio.android.MainActivity
import com.dareworldradio.android.R
import com.dareworldradio.android.data.playlist.PlaylistStreamResolver
import com.dareworldradio.android.domain.model.RecordingFormat
import com.dareworldradio.android.domain.model.RecordingMode
import com.dareworldradio.android.domain.model.RecordingQuality
import com.dareworldradio.android.domain.model.RecordingStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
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
import java.util.Locale

data class RecordingUiState(
    val isRecording: Boolean = false,
    val isPaused: Boolean = false,
    val status: RecordingStatus = RecordingStatus.IDLE,
    val stationUuid: String = "",
    val stationName: String = "",
    val mode: RecordingMode = RecordingMode.SINGLE_FILE,
    val format: RecordingFormat = RecordingFormat.AUTO,
    val quality: RecordingQuality = RecordingQuality.ORIGINAL,
    val currentFileName: String = "",
    val currentTrackTitle: String = "",
    val qualityLabel: String = "",
    val elapsedSeconds: Long = 0L,
    val bytesWritten: Long = 0L,
    val tracksSavedCount: Int = 0,
    val lastSavedFileName: String = "",
    val lastError: String? = null,
    val savedCountVersion: Long = 0L,
) {
    val isSessionActive: Boolean
        get() = isRecording || isPaused
}

/**
 * Foreground service that records live internet radio streams reliably in the background,
 * even when the screen is locked or the app is not open.
 *
 * Supports:
 * - Single-file mode (entire show/program in one file, optional custom filename)
 * - Auto-split-by-song mode (parses inline Shoutcast/Icecast `icy-metaint` metadata cleanly,
 *   strips metadata blocks from recorded audio, and splits into Artist_Song files)
 * - Unlimited duration (no preset time limit — records as long as storage is available)
 * - Manual Pause, Resume (clean audio frame sync into the same file), and Stop
 * - Optional automatic stop duration for scheduled recordings
 * - Custom SAF folder (Document tree URI) or Music/DareWorldRadio (MediaStore / App Music)
 * - Duplicate-safe filenames, low-storage protection, and WakeLock for screen-off reliability
 */
class RadioRecorderService : Service() {

    // 3.8.5: notifications follow the app language (Automatic = phone language, English fallback)
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.dareworldradio.android.ui.localization.AppLocaleResolver.wrap(newBase))
    }


    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var recordingJob: Job? = null

    @Volatile
    private var pauseRequested: Boolean = false

    @Volatile
    private var stopRequested: Boolean = false

    @Volatile
    private var activeConnection: HttpURLConnection? = null

    @Volatile
    private var resumeDeferred: CompletableDeferred<Boolean>? = null

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                requestStopInternal()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                requestPauseInternal()
                return START_NOT_STICKY
            }
            ACTION_RESUME -> {
                requestResumeInternal()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val stationUuid = intent.getStringExtra(EXTRA_STATION_UUID).orEmpty()
                val stationName = intent.getStringExtra(EXTRA_STATION_NAME).orEmpty().ifBlank { "Radio" }
                val streamUrl = intent.getStringExtra(EXTRA_STREAM_URL).orEmpty()
                val mode = RecordingMode.fromName(intent.getStringExtra(EXTRA_MODE))
                val format = RecordingFormat.fromName(intent.getStringExtra(EXTRA_FORMAT))
                val quality = RecordingQuality.fromName(intent.getStringExtra(EXTRA_QUALITY))
                val folderUri = intent.getStringExtra(EXTRA_FOLDER_URI).orEmpty()
                val customName = intent.getStringExtra(EXTRA_CUSTOM_NAME).orEmpty()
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
                        isPaused = false,
                    )
                )
                startRecordingSession(
                    stationUuid = stationUuid,
                    stationName = stationName,
                    rawStreamUrl = streamUrl,
                    mode = mode,
                    format = format,
                    quality = quality,
                    folderUriStr = folderUri,
                    customName = customName,
                    durationMinutes = durationMinutes,
                )
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopRequested = true
        pauseRequested = false
        resumeDeferred?.complete(false)
        runCatching { activeConnection?.disconnect() }
        recordingJob?.cancel()
        releaseWakeLock()
        serviceScope.cancel()
        if (_state.value.isSessionActive) {
            _state.value = _state.value.copy(
                isRecording = false,
                isPaused = false,
                status = RecordingStatus.IDLE,
            )
        }
        super.onDestroy()
    }

    private fun requestPauseInternal() {
        if (!_state.value.isRecording || pauseRequested || stopRequested) return
        pauseRequested = true
        val cur = _state.value
        _state.value = cur.copy(
            isRecording = false,
            isPaused = true,
            status = RecordingStatus.PAUSED,
        )
        updateNotification(cur.stationName, cur.elapsedSeconds, cur.bytesWritten, isPaused = true)
        // Disconnect HTTP stream cleanly so paused state wastes zero mobile data and never times out
        serviceScope.launch {
            runCatching { activeConnection?.disconnect() }
        }
    }

    private fun requestResumeInternal() {
        if (!_state.value.isPaused || stopRequested) return
        pauseRequested = false
        val cur = _state.value
        _state.value = cur.copy(
            isRecording = true,
            isPaused = false,
            status = RecordingStatus.RECORDING,
        )
        updateNotification(cur.stationName, cur.elapsedSeconds, cur.bytesWritten, isPaused = false)
        resumeDeferred?.complete(true)
    }

    private fun requestStopInternal() {
        stopRequested = true
        pauseRequested = false
        resumeDeferred?.complete(false)
        val cur = _state.value
        if (cur.isSessionActive) {
            _state.value = cur.copy(status = RecordingStatus.STOPPING)
        }
        serviceScope.launch {
            runCatching { activeConnection?.disconnect() }
        }
        if (recordingJob == null || recordingJob?.isActive != true) {
            releaseWakeLock()
            runCatching {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            }
            stopSelf()
        }
    }

    private fun acquireWakeLock() {
        runCatching {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DareWorldRadio:RecordingWakeLock")
                wakeLock?.setReferenceCounted(false)
            }
            if (wakeLock?.isHeld != true) {
                wakeLock?.acquire(12L * 60L * 60L * 1000L) // safety cap per acquire, refreshed on resume
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
    }

    private fun hasSufficientStorage(): Boolean = runCatching {
        val dir = getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: filesDir
        val stat = StatFs(dir.absolutePath)
        stat.availableBytes >= MIN_FREE_STORAGE_BYTES
    }.getOrDefault(true)

    private fun startRecordingSession(
        stationUuid: String,
        stationName: String,
        rawStreamUrl: String,
        mode: RecordingMode,
        format: RecordingFormat,
        quality: RecordingQuality,
        folderUriStr: String,
        customName: String,
        durationMinutes: Int,
    ) {
        recordingJob?.cancel()
        pauseRequested = false
        stopRequested = false
        resumeDeferred = null

        recordingJob = serviceScope.launch {
            var activeTarget: RecordingOutputTarget? = null
            var lastSavedName = ""
            var tracksSaved = 0
            var totalSessionBytes = 0L
            var currentFileBytes = 0L
            var accumulatedActiveMs = 0L
            val maxActiveMs = if (durationMinutes > 0) durationMinutes * 60_000L else Long.MAX_VALUE

            var currentTrackTitle = ""
            var currentTrackKey = ""
            var lastSplitMs = System.currentTimeMillis()
            var ext = format.extension
            var mime = format.mimeType
            var qualityLabel = ""
            var isResumingAfterPause = false
            var lowStorageError: String? = null
            var consecutiveReconnectFailures = 0

            // Start in CONNECTING state; NEVER report RECORDING until real audio bytes (>= 512) are written!
            var confirmedAudioData = false
            _state.value = _state.value.copy(
                isRecording = true,
                isPaused = false,
                status = RecordingStatus.CONNECTING,
                stationUuid = stationUuid,
                stationName = stationName,
                mode = mode,
                format = format,
                quality = quality,
                currentFileName = "",
                currentTrackTitle = "",
                qualityLabel = "",
                elapsedSeconds = 0L,
                bytesWritten = 0L,
                tracksSavedCount = 0,
                lastError = null,
            )

            try {
                val resolvedUrl = PlaylistStreamResolver.resolveIfPlaylist(rawStreamUrl)

                sessionLoop@ while (isActive && !stopRequested && accumulatedActiveMs < maxActiveMs) {
                    if (pauseRequested) {
                        runCatching { activeTarget?.outputStream?.flush() }
                        releaseWakeLock()
                        val waiter = CompletableDeferred<Boolean>()
                        resumeDeferred = waiter
                        _state.value = _state.value.copy(
                            isRecording = false,
                            isPaused = true,
                            status = RecordingStatus.PAUSED,
                        )
                        updateNotification(stationName, accumulatedActiveMs / 1000L, totalSessionBytes, isPaused = true)
                        val shouldResume = runCatching { waiter.await() }.getOrDefault(false)
                        resumeDeferred = null
                        if (!shouldResume || stopRequested) break@sessionLoop
                        isResumingAfterPause = true
                    }

                    if (!hasSufficientStorage()) {
                        lowStorageError = getString(R.string.recording_low_storage_error)
                        break@sessionLoop
                    }

                    acquireWakeLock()
                    val conn = try {
                        openStreamFollowingRedirects(resolvedUrl)
                    } catch (connErr: Throwable) {
                        if (stopRequested || pauseRequested) break@sessionLoop
                        runCatching { activeTarget?.outputStream?.flush() }
                        consecutiveReconnectFailures++
                        if (consecutiveReconnectFailures <= MAX_NETWORK_RECONNECT_ATTEMPTS) {
                            Log.w(TAG, "Recording reconnect attempt $consecutiveReconnectFailures/$MAX_NETWORK_RECONNECT_ATTEMPTS for $stationName", connErr)
                            delay(RECONNECT_BACKOFF_MS.getOrElse(consecutiveReconnectFailures - 1) { 7_000L })
                            isResumingAfterPause = activeTarget != null
                            continue@sessionLoop
                        }
                        throw connErr
                    }
                    activeConnection = conn

                    try {
                        val code = conn.responseCode
                        if (code !in 200..299) {
                            throw IllegalStateException("HTTP $code")
                        }
                        consecutiveReconnectFailures = 0

                        val contentType = conn.contentType
                        val icyMetaInt = conn.getHeaderField("icy-metaint")?.trim()?.toIntOrNull() ?: 0
                        val icyBr = conn.getHeaderField("icy-br")?.trim().orEmpty()

                        if (activeTarget == null) {
                            ext = IcyStreamTrackSplitter.resolveExtension(format, contentType, resolvedUrl)
                            mime = IcyStreamTrackSplitter.mimeTypeForExtension(ext)
                            qualityLabel = buildQualityDisplay(ext, icyBr, quality)

                            val initialName = IcyStreamTrackSplitter.buildRecordingFileName(
                                stationName = stationName,
                                customName = if (mode == RecordingMode.SINGLE_FILE) customName else null,
                                trackTitle = null,
                                extension = ext,
                                nowMillis = System.currentTimeMillis(),
                            )
                            activeTarget = openOutputTarget(
                                desiredName = initialName,
                                mimeType = mime,
                                folderUriStr = folderUriStr,
                            )
                            _state.value = _state.value.copy(
                                isRecording = true,
                                isPaused = false,
                                status = RecordingStatus.RECORDING,
                                currentFileName = activeTarget.fileName,
                                qualityLabel = qualityLabel,
                            )
                        }

                        val input = BufferedInputStream(conn.inputStream, 16 * 1024)
                        val buffer = ByteArray(8192)
                        var bytesUntilMeta = icyMetaInt
                        var segmentStartMs = System.currentTimeMillis()
                        var lastUiUpdateMs = segmentStartMs
                        var lastStorageCheckMs = segmentStartMs
                        var lastFlushMs = segmentStartMs
                        var needsFrameSync = isResumingAfterPause
                        isResumingAfterPause = false

                        streamLoop@ while (isActive && !stopRequested && !pauseRequested) {
                            val nowCheckMs = System.currentTimeMillis()
                            val currentActiveMs = accumulatedActiveMs + (nowCheckMs - segmentStartMs)
                            if (currentActiveMs >= maxActiveMs) {
                                accumulatedActiveMs = currentActiveMs
                                break@sessionLoop
                            }

                            if (nowCheckMs - lastFlushMs >= PERIODIC_FLUSH_INTERVAL_MS) {
                                lastFlushMs = nowCheckMs
                                runCatching { activeTarget?.outputStream?.flush() }
                            }

                            if (nowCheckMs - lastStorageCheckMs >= STORAGE_CHECK_INTERVAL_MS) {
                                lastStorageCheckMs = nowCheckMs
                                if (!hasSufficientStorage()) {
                                    accumulatedActiveMs = currentActiveMs
                                    lowStorageError = getString(R.string.recording_low_storage_error)
                                    break@sessionLoop
                                }
                            }

                            val toRead = if (icyMetaInt > 0 && bytesUntilMeta < buffer.size) {
                                bytesUntilMeta.coerceAtLeast(1)
                            } else {
                                buffer.size
                            }
                            val read = try {
                                input.read(buffer, 0, toRead)
                            } catch (ioe: Throwable) {
                                accumulatedActiveMs += (System.currentTimeMillis() - segmentStartMs)
                                runCatching { activeTarget?.outputStream?.flush() }
                                if (pauseRequested || stopRequested) {
                                    break@streamLoop
                                }
                                consecutiveReconnectFailures++
                                if (consecutiveReconnectFailures <= MAX_NETWORK_RECONNECT_ATTEMPTS) {
                                    Log.w(TAG, "Mid-stream network drop; attempting clean reconnect $consecutiveReconnectFailures/$MAX_NETWORK_RECONNECT_ATTEMPTS", ioe)
                                    isResumingAfterPause = true
                                    delay(RECONNECT_BACKOFF_MS.getOrElse(consecutiveReconnectFailures - 1) { 7_000L })
                                    break@streamLoop
                                }
                                throw ioe
                            }
                            if (read <= 0) {
                                accumulatedActiveMs += (System.currentTimeMillis() - segmentStartMs)
                                runCatching { activeTarget?.outputStream?.flush() }
                                if (pauseRequested) break@streamLoop
                                if (!stopRequested && consecutiveReconnectFailures < MAX_NETWORK_RECONNECT_ATTEMPTS) {
                                    consecutiveReconnectFailures++
                                    isResumingAfterPause = true
                                    delay(RECONNECT_BACKOFF_MS.getOrElse(consecutiveReconnectFailures - 1) { 7_000L })
                                    break@streamLoop
                                }
                                break@sessionLoop
                            }
                            if (consecutiveReconnectFailures > 0) {
                                consecutiveReconnectFailures = 0
                            }

                            var writeOffset = 0
                            var writeLen = read
                            if (needsFrameSync) {
                                val syncIdx = IcyStreamTrackSplitter.findAudioFrameSyncOffset(buffer, read, ext)
                                writeOffset = syncIdx
                                writeLen = read - syncIdx
                                needsFrameSync = false
                            }
                            if (writeLen > 0) {
                                activeTarget?.outputStream?.write(buffer, writeOffset, writeLen)
                                currentFileBytes += writeLen
                                totalSessionBytes += writeLen
                                if (!confirmedAudioData && totalSessionBytes >= MIN_CONFIRMED_AUDIO_BYTES) {
                                    confirmedAudioData = true
                                    _state.value = _state.value.copy(
                                        status = RecordingStatus.RECORDING,
                                        bytesWritten = totalSessionBytes,
                                    )
                                }
                            }

                            if (icyMetaInt > 0) {
                                bytesUntilMeta -= read
                                if (bytesUntilMeta <= 0) {
                                    val lenByte = try {
                                        input.read()
                                    } catch (ioe: Throwable) {
                                        if (pauseRequested || stopRequested) {
                                            accumulatedActiveMs += (System.currentTimeMillis() - segmentStartMs)
                                            break@streamLoop
                                        }
                                        throw ioe
                                    }
                                    if (lenByte < 0) {
                                        accumulatedActiveMs += (System.currentTimeMillis() - segmentStartMs)
                                        break@sessionLoop
                                    }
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

                                        val isFirstRealTrack = currentTrackKey.isEmpty() && newKey.isNotEmpty()
                                        val isTrackChange = currentTrackKey.isNotEmpty() &&
                                            newKey.isNotEmpty() &&
                                            newKey != currentTrackKey &&
                                            (nowMs - lastSplitMs) >= 4_000L

                                        if (mode == RecordingMode.SPLIT_BY_TRACK && (isFirstRealTrack || isTrackChange)) {
                                            val finished = activeTarget
                                            if (finished != null) {
                                                // Discard tiny pre-metadata intro fragments (< 16 KB) on first split
                                                val effectiveBytes = if (isFirstRealTrack && currentFileBytes < FIRST_TRACK_MIN_KEEP_BYTES) {
                                                    0L
                                                } else {
                                                    currentFileBytes
                                                }
                                                val kept = finalizeTarget(finished, effectiveBytes)
                                                if (kept) {
                                                    lastSavedName = finished.fileName
                                                    tracksSaved++
                                                }
                                            }
                                            currentTrackTitle = cleanTitle
                                            currentTrackKey = newKey
                                            lastSplitMs = nowMs
                                            currentFileBytes = 0L

                                            val nextName = IcyStreamTrackSplitter.buildRecordingFileName(
                                                stationName = stationName,
                                                customName = null,
                                                trackTitle = cleanTitle,
                                                extension = ext,
                                                nowMillis = nowMs,
                                            )
                                            activeTarget = openOutputTarget(
                                                desiredName = nextName,
                                                mimeType = mime,
                                                folderUriStr = folderUriStr,
                                            )
                                            _state.value = _state.value.copy(
                                                currentFileName = activeTarget.fileName,
                                                currentTrackTitle = cleanTitle,
                                                tracksSavedCount = tracksSaved,
                                                lastSavedFileName = lastSavedName,
                                                savedCountVersion = _state.value.savedCountVersion + 1L,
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
                                val elapsedSec = (accumulatedActiveMs + (nowMs - segmentStartMs)) / 1000L
                                _state.value = _state.value.copy(
                                    elapsedSeconds = elapsedSec,
                                    bytesWritten = totalSessionBytes,
                                )
                                updateNotification(stationName, elapsedSec, totalSessionBytes, isPaused = false)
                            }
                        }

                        if (pauseRequested && !stopRequested) {
                            accumulatedActiveMs += (System.currentTimeMillis() - segmentStartMs)
                        }
                    } finally {
                        runCatching { conn.disconnect() }
                        if (activeConnection === conn) activeConnection = null
                    }
                }

                // Finalize last open file safely
                val finalTarget = activeTarget
                activeTarget = null
                if (finalTarget != null) {
                    val kept = finalizeTarget(finalTarget, currentFileBytes)
                    if (kept) {
                        lastSavedName = finalTarget.fileName
                        tracksSaved++
                    }
                }

                val totalElapsedSec = accumulatedActiveMs / 1000L
                _state.value = _state.value.copy(
                    isRecording = false,
                    isPaused = false,
                    status = if (lowStorageError != null) RecordingStatus.ERROR else RecordingStatus.IDLE,
                    elapsedSeconds = totalElapsedSec,
                    bytesWritten = totalSessionBytes,
                    tracksSavedCount = tracksSaved,
                    lastSavedFileName = lastSavedName,
                    lastError = lowStorageError,
                    savedCountVersion = _state.value.savedCountVersion + 1L,
                )
            } catch (err: Throwable) {
                Log.w(TAG, "Recording stopped/error for $stationName", err)
                val target = activeTarget
                activeTarget = null
                if (target != null) {
                    // Use ONLY currentFileBytes so an empty interrupted segment is cleanly discarded while valid audio is preserved
                    val kept = runCatching { finalizeTarget(target, currentFileBytes) }.getOrDefault(false)
                    if (kept) {
                        lastSavedName = target.fileName
                        tracksSaved++
                    }
                }
                val isNormalStop = stopRequested || err is kotlinx.coroutines.CancellationException
                _state.value = _state.value.copy(
                    isRecording = false,
                    isPaused = false,
                    status = if (isNormalStop) RecordingStatus.IDLE else RecordingStatus.ERROR,
                    tracksSavedCount = tracksSaved,
                    lastSavedFileName = lastSavedName,
                    lastError = if (isNormalStop) null else (err.localizedMessage ?: err.javaClass.simpleName),
                    savedCountVersion = _state.value.savedCountVersion + 1L,
                )
            } finally {
                runCatching { activeConnection?.disconnect() }
                activeConnection = null
                releaseWakeLock()
                runCatching {
                    ServiceCompat.stopForeground(this@RadioRecorderService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                }
                stopSelf()
            }
        }
    }

    private fun buildQualityDisplay(
        ext: String,
        icyBr: String,
        preferredQuality: RecordingQuality,
    ): String = buildString {
        append(ext.removePrefix(".").uppercase(Locale.US))
        when {
            icyBr.isNotBlank() -> append(" • ${icyBr} kbps")
            preferredQuality.bitrateKbps > 0 -> append(" • ${preferredQuality.bitrateKbps} kbps")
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
        desiredName: String,
        mimeType: String,
        folderUriStr: String,
    ): RecordingOutputTarget {
        // 1. User-chosen SAF folder tree URI (if persisted permission still valid)
        if (folderUriStr.isNotBlank()) {
            runCatching {
                val treeUri = Uri.parse(folderUriStr)
                val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
                val existingNames = querySafExistingNames(treeUri, parentDocId)
                val uniqueName = IcyStreamTrackSplitter.ensureUniqueFileName(desiredName, existingNames)
                val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
                val createdUri = DocumentsContract.createDocument(contentResolver, parentDocUri, mimeType, uniqueName)
                if (createdUri != null) {
                    val os = contentResolver.openOutputStream(createdUri, "w")
                    if (os != null) {
                        return RecordingOutputTarget(
                            fileName = uniqueName,
                            outputStream = os,
                            documentUri = createdUri,
                        )
                    }
                }
            }
        }

        // 2. Android 10+ (API 29+): MediaStore Music/DareWorldRadio (no legacy storage permission required)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val existingNames = queryMediaStoreExistingNames()
            val uniqueName = IcyStreamTrackSplitter.ensureUniqueFileName(desiredName, existingNames)
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, uniqueName)
                put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/DareWorldRadio")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                val os = contentResolver.openOutputStream(uri, "w")
                if (os != null) {
                    return RecordingOutputTarget(
                        fileName = uniqueName,
                        outputStream = os,
                        mediaStoreUri = uri,
                    )
                }
            }
        }

        // 3. Fallback (API 26–28 or MediaStore unavailable): app-specific Music/DareWorldRadio
        val dir = File(getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: filesDir, "DareWorldRadio")
        dir.mkdirs()
        val existingNames = dir.listFiles()?.mapTo(HashSet()) { it.name.lowercase(Locale.ROOT) }.orEmpty()
        val uniqueName = IcyStreamTrackSplitter.ensureUniqueFileName(desiredName, existingNames)
        val candidate = File(dir, uniqueName)
        return RecordingOutputTarget(
            fileName = candidate.name,
            outputStream = FileOutputStream(candidate),
            localFile = candidate,
        )
    }

    private fun querySafExistingNames(treeUri: Uri, parentDocId: String): Set<String> = runCatching {
        val names = HashSet<String>()
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        contentResolver.query(
            childrenUri,
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { c ->
            while (c.moveToNext()) {
                val n = c.getString(0)
                if (!n.isNullOrBlank()) names.add(n.lowercase(Locale.ROOT))
            }
        }
        names
    }.getOrDefault(emptySet())

    private fun queryMediaStoreExistingNames(): Set<String> = runCatching {
        val names = HashSet<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Media.DISPLAY_NAME),
                "${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ?",
                arrayOf("%DareWorldRadio%"),
                null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val n = c.getString(0)
                    if (!n.isNullOrBlank()) names.add(n.lowercase(Locale.ROOT))
                }
            }
        }
        names
    }.getOrDefault(emptySet())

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

    private fun updateNotification(
        stationName: String,
        elapsedSeconds: Long,
        bytesWritten: Long,
        isPaused: Boolean,
    ) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(stationName, elapsedSeconds, bytesWritten, isPaused))
    }

    private fun buildNotification(
        stationName: String,
        elapsedSeconds: Long,
        bytesWritten: Long,
        isPaused: Boolean,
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
        val pauseResumeIntent = Intent(this, RadioRecorderService::class.java).apply {
            action = if (isPaused) ACTION_RESUME else ACTION_PAUSE
        }
        val pauseResumePending = PendingIntent.getService(
            this,
            2103,
            pauseResumeIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val title = if (isPaused) {
            getString(R.string.recording_paused_title, stationName)
        } else {
            getString(R.string.recording_notification_title, stationName)
        }
        val pauseResumeLabel = if (isPaused) {
            getString(R.string.recording_resume)
        } else {
            getString(R.string.recording_pause)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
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
            .addAction(0, pauseResumeLabel, pauseResumePending)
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
        private const val MIN_FREE_STORAGE_BYTES = 10L * 1024L * 1024L // 10 MB safety floor
        private const val STORAGE_CHECK_INTERVAL_MS = 15_000L
        private const val PERIODIC_FLUSH_INTERVAL_MS = 5_000L
        private const val FIRST_TRACK_MIN_KEEP_BYTES = 16L * 1024L
        private const val MAX_NETWORK_RECONNECT_ATTEMPTS = 3
        private val RECONNECT_BACKOFF_MS = longArrayOf(2_000L, 4_000L, 7_000L)

        const val ACTION_START = "com.dareworldradio.android.recording.START"
        const val ACTION_PAUSE = "com.dareworldradio.android.recording.PAUSE"
        const val ACTION_RESUME = "com.dareworldradio.android.recording.RESUME"
        const val ACTION_STOP = "com.dareworldradio.android.recording.STOP"

        const val EXTRA_STATION_UUID = "extra_station_uuid"
        const val EXTRA_STATION_NAME = "extra_station_name"
        const val EXTRA_STREAM_URL = "extra_stream_url"
        const val EXTRA_MODE = "extra_mode"
        const val EXTRA_FORMAT = "extra_format"
        const val EXTRA_QUALITY = "extra_quality"
        const val EXTRA_FOLDER_URI = "extra_folder_uri"
        const val EXTRA_CUSTOM_NAME = "extra_custom_name"
        const val EXTRA_DURATION_MINUTES = "extra_duration_minutes"
        private const val MIN_CONFIRMED_AUDIO_BYTES = 512L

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
            format: RecordingFormat = RecordingFormat.AUTO,
            quality: RecordingQuality = RecordingQuality.ORIGINAL,
            customName: String = "",
        ) {
            val intent = Intent(context, RadioRecorderService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_STATION_UUID, stationUuid)
                putExtra(EXTRA_STATION_NAME, stationName)
                putExtra(EXTRA_STREAM_URL, streamUrl)
                putExtra(EXTRA_MODE, mode.name)
                putExtra(EXTRA_FORMAT, format.name)
                putExtra(EXTRA_QUALITY, quality.name)
                putExtra(EXTRA_FOLDER_URI, folderUri)
                putExtra(EXTRA_CUSTOM_NAME, customName)
                putExtra(EXTRA_DURATION_MINUTES, durationMinutes.coerceAtLeast(0))
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun pauseRecording(context: Context) {
            val intent = Intent(context, RadioRecorderService::class.java).apply {
                action = ACTION_PAUSE
            }
            runCatching { context.startService(intent) }
        }

        fun resumeRecording(context: Context) {
            val intent = Intent(context, RadioRecorderService::class.java).apply {
                action = ACTION_RESUME
            }
            runCatching { context.startService(intent) }
        }

        fun stopRecording(context: Context) {
            val intent = Intent(context, RadioRecorderService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}
