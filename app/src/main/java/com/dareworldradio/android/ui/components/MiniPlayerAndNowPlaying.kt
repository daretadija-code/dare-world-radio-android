// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.ui.components

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dareworldradio.android.R
import com.dareworldradio.android.domain.model.PlaybackStatus
import com.dareworldradio.android.domain.model.PlaybackUiState
import com.dareworldradio.android.recording.IcyStreamTrackSplitter
import com.dareworldradio.android.recording.RecordingUiState
import com.dareworldradio.android.ui.accessibility.accessibleFocusRing
import com.dareworldradio.android.ui.accessibility.accessibleHeading
import com.dareworldradio.android.ui.accessibility.assertiveLiveRegion
import com.dareworldradio.android.ui.accessibility.politeLiveRegion
import com.dareworldradio.android.ui.theme.LocalIsHighContrast
import java.util.Locale

@Composable
private fun rememberIsTouchExplorationEnabled(): Boolean {
    val context = LocalContext.current
    val am = remember(context) {
        context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
    }
    var enabled by remember(am) { mutableStateOf(am?.isTouchExplorationEnabled == true) }
    DisposableEffect(am) {
        if (am == null) return@DisposableEffect onDispose { }
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { isNowEnabled ->
            enabled = isNowEnabled
        }
        am.addTouchExplorationStateChangeListener(listener)
        onDispose {
            am.removeTouchExplorationStateChangeListener(listener)
        }
    }
    return enabled
}

/**
 * Horizontal swipe modifier for switching stations when TalkBack / Touch Exploration is OFF:
 * - Swipe Right (dx > +threshold) -> Next station
 * - Swipe Left  (dx < -threshold) -> Previous station
 * Automatically disabled when TalkBack is active so single-finger screen-reader navigation is never disrupted.
 */
@Composable
private fun Modifier.stationSwipeNavigation(
    enabled: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
): Modifier {
    if (!enabled) return this
    val thresholdPx = with(LocalDensity.current) { 64.dp.toPx() }
    return this.pointerInput(enabled, onPrevious, onNext) {
        var totalDragX = 0f
        var triggered = false
        detectHorizontalDragGestures(
            onDragStart = {
                totalDragX = 0f
                triggered = false
            },
            onDragCancel = {
                totalDragX = 0f
                triggered = false
            },
            onDragEnd = {
                totalDragX = 0f
                triggered = false
            },
            onHorizontalDrag = { _, dragAmount ->
                if (triggered) return@detectHorizontalDragGestures
                totalDragX += dragAmount
                if (totalDragX >= thresholdPx) {
                    triggered = true
                    onNext()
                } else if (totalDragX <= -thresholdPx) {
                    triggered = true
                    onPrevious()
                }
            },
        )
    }
}

@Composable
fun MiniPlayerBar(
    playbackState: PlaybackUiState,
    onOpenNowPlaying: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayStop: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isHighContrast = LocalIsHighContrast.current
    val isTalkBackActive = rememberIsTouchExplorationEnabled()
    val playerRegionLabel = stringResource(R.string.player_region_label)
    val station = playbackState.currentStation
    val stationName = station?.name ?: stringResource(R.string.player_no_station)
    val statusText = resolvePlaybackStatusText(playbackState, stationName)

    val playStopLabel = if (playbackState.isActive) {
        stringResource(R.string.action_stop)
    } else {
        stringResource(R.string.action_play)
    }
    val openDetailsLabel = stringResource(R.string.now_playing_open_desc, stationName)
    val prevLabel = stringResource(R.string.action_previous_station)
    val nextLabel = stringResource(R.string.action_next_station)

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        border = if (isHighContrast) BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline) else null,
        modifier = modifier
            .fillMaxWidth()
            .stationSwipeNavigation(
                enabled = station != null && !isTalkBackActive,
                onPrevious = onPrevious,
                onNext = onNext,
            )
            .semantics {
                paneTitle = playerRegionLabel
                if (station != null) {
                    customActions = listOf(
                        CustomAccessibilityAction(nextLabel) {
                            onNext()
                            true
                        },
                        CustomAccessibilityAction(prevLabel) {
                            onPrevious()
                            true
                        },
                        CustomAccessibilityAction(playStopLabel) {
                            onTogglePlayStop()
                            true
                        },
                    )
                }
            },
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(
                        if (playbackState.isActive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                        }
                    )
            )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .accessibleFocusRing()
                    .clickable(
                        enabled = station != null,
                        onClickLabel = openDetailsLabel,
                        role = Role.Button,
                        onClick = onOpenNowPlaying,
                    )
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = stationName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (playbackState.status == PlaybackStatus.ERROR) {
                        MaterialTheme.colorScheme.error
                    } else if (playbackState.nowPlayingDisplay.isNotBlank() && playbackState.status == PlaybackStatus.PLAYING) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (playbackState.status == PlaybackStatus.ERROR) {
                        Modifier.assertiveLiveRegion()
                    } else {
                        Modifier.politeLiveRegion()
                    },
                )
            }

            IconButton(
                onClick = onPrevious,
                enabled = station != null,
                modifier = Modifier
                    .size(48.dp)
                    .accessibleFocusRing(),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = prevLabel,
                )
            }

            FilledIconButton(
                onClick = onTogglePlayStop,
                enabled = station != null,
                modifier = Modifier
                    .size(48.dp)
                    .accessibleFocusRing(),
            ) {
                Icon(
                    imageVector = if (playbackState.isActive) {
                        Icons.Rounded.Stop
                    } else {
                        Icons.Rounded.PlayArrow
                    },
                    contentDescription = playStopLabel,
                )
            }

            IconButton(
                onClick = onNext,
                enabled = station != null,
                modifier = Modifier
                    .size(48.dp)
                    .accessibleFocusRing(),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = nextLabel,
                )
            }
        }
        }
    }
}

@Composable
fun NowPlayingDialog(
    playbackState: PlaybackUiState,
    recordingState: RecordingUiState,
    isFavorite: Boolean,
    onPrevious: () -> Unit,
    onTogglePlayStop: () -> Unit,
    onNext: () -> Unit,
    onToggleRecording: () -> Unit,
    onPauseRecording: () -> Unit = {},
    onResumeRecording: () -> Unit = {},
    onOpenRecordingHub: () -> Unit = {},
    onToggleFavorite: () -> Unit,
    onCopyStreamUrl: () -> Unit,
    onDismiss: () -> Unit,
) {
    val station = playbackState.currentStation ?: return
    val isTalkBackActive = rememberIsTouchExplorationEnabled()
    val statusText = resolvePlaybackStatusText(playbackState, station.name)
    val playStopText = if (playbackState.isActive) {
        stringResource(R.string.action_stop)
    } else {
        stringResource(R.string.action_play)
    }
    val favLabel = if (isFavorite) {
        stringResource(R.string.action_remove_favorite, station.name)
    } else {
        stringResource(R.string.action_add_favorite, station.name)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.now_playing_heading),
                modifier = Modifier.accessibleHeading(),
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .stationSwipeNavigation(
                        enabled = !isTalkBackActive,
                        onPrevious = onPrevious,
                        onNext = onNext,
                    )
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = station.name,
                    style = MaterialTheme.typography.titleLarge,
                )
                if (station.subtitle.isNotBlank()) {
                    Text(
                        text = station.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (station.language.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.now_playing_language_label, station.language),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (station.homepage.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.now_playing_homepage_label, station.homepage),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                HorizontalDivider()

                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = if (playbackState.status == PlaybackStatus.ERROR) {
                        Modifier.assertiveLiveRegion()
                    } else {
                        Modifier.politeLiveRegion()
                    },
                )

                val audioQualitySummary = playbackState.formatAudioQualitySummary()
                if (audioQualitySummary.isNotBlank()) {
                    val qualityLine = if (playbackState.activeStreamSlot > 0) {
                        "$audioQualitySummary • ${stringResource(R.string.now_playing_backup_stream_slot, playbackState.activeStreamSlot)}"
                    } else {
                        audioQualitySummary
                    }
                    Text(
                        text = stringResource(R.string.now_playing_audio_quality_label, qualityLine),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (playbackState.nowPlayingArtist.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.now_playing_artist_label, playbackState.nowPlayingArtist),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (playbackState.nowPlayingTitle.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.now_playing_song_label, playbackState.nowPlayingTitle),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else if (playbackState.nowPlayingDisplay.isNotBlank() && playbackState.nowPlayingArtist.isBlank()) {
                    Text(
                        text = stringResource(
                            R.string.now_playing_track_label,
                            playbackState.nowPlayingDisplay,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }

                if (!isTalkBackActive) {
                    Text(
                        text = stringResource(R.string.now_playing_swipe_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (playbackState.sleepTimerRemainingSec > 0) {
                    Text(
                        text = stringResource(
                            R.string.sleep_timer_remaining,
                            formatDurationSeconds(playbackState.sleepTimerRemainingSec),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = onPrevious,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .accessibleFocusRing(),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = stringResource(R.string.action_previous_station),
                        )
                    }
                    Button(
                        onClick = onTogglePlayStop,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .accessibleFocusRing(),
                    ) {
                        Icon(
                            imageVector = if (playbackState.isActive) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                        )
                        Text(text = playStopText, modifier = Modifier.padding(start = 6.dp))
                    }
                    OutlinedButton(
                        onClick = onNext,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .accessibleFocusRing(),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = stringResource(R.string.action_next_station),
                        )
                    }
                }

                if (!recordingState.isSessionActive) {
                    OutlinedButton(
                        onClick = onToggleRecording,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .accessibleFocusRing(),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FiberManualRecord,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = stringResource(R.string.recording_start),
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = if (recordingState.isRecording) onPauseRecording else onResumeRecording,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .accessibleFocusRing(),
                        ) {
                            Icon(
                                imageVector = if (recordingState.isRecording) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                            )
                            Text(
                                text = if (recordingState.isRecording) {
                                    stringResource(R.string.recording_pause)
                                } else {
                                    stringResource(R.string.recording_resume)
                                },
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                        OutlinedButton(
                            onClick = onToggleRecording,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .accessibleFocusRing(),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                            )
                            Text(
                                text = stringResource(R.string.recording_stop),
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                    }
                }

                if (recordingState.isSessionActive) {
                    val recStatus = if (recordingState.isPaused) {
                        stringResource(
                            R.string.recording_paused_label,
                            recordingState.stationName,
                            IcyStreamTrackSplitter.formatDuration(recordingState.elapsedSeconds),
                            IcyStreamTrackSplitter.formatBytes(recordingState.bytesWritten),
                        )
                    } else {
                        stringResource(
                            R.string.recording_active_label,
                            recordingState.stationName,
                            IcyStreamTrackSplitter.formatDuration(recordingState.elapsedSeconds),
                            IcyStreamTrackSplitter.formatBytes(recordingState.bytesWritten),
                        )
                    }
                    Text(
                        text = recStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (recordingState.isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                    if (recordingState.qualityLabel.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.recording_quality_label, recordingState.qualityLabel),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                OutlinedButton(
                    onClick = onOpenRecordingHub,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = null,
                    )
                    Text(
                        text = stringResource(R.string.rec_open_full_hub_btn),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }

                OutlinedButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = null,
                    )
                    Text(text = favLabel, modifier = Modifier.padding(start = 8.dp))
                }

                OutlinedButton(
                    onClick = onCopyStreamUrl,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = null,
                    )
                    Text(
                        text = stringResource(R.string.action_copy_url),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .accessibleFocusRing(),
            ) {
                Text(stringResource(R.string.now_playing_close))
            }
        },
    )
}

@Composable
private fun resolvePlaybackStatusText(
    playbackState: PlaybackUiState,
    stationName: String,
): String = when (playbackState.status) {
    PlaybackStatus.IDLE -> stringResource(R.string.state_idle)
    PlaybackStatus.CONNECTING -> stringResource(R.string.state_connecting, stationName)
    PlaybackStatus.PLAYING -> {
        if (playbackState.nowPlayingDisplay.isNotBlank()) {
            playbackState.nowPlayingDisplay
        } else {
            stringResource(R.string.state_playing, stationName)
        }
    }
    PlaybackStatus.ERROR -> stringResource(
        R.string.state_error,
        playbackState.errorMessage.orEmpty(),
    )
}

fun formatDurationSeconds(totalSeconds: Int): String {
    val safeSeconds = totalSeconds.coerceAtLeast(0)
    val minutes = safeSeconds / 60
    val seconds = safeSeconds % 60
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}
