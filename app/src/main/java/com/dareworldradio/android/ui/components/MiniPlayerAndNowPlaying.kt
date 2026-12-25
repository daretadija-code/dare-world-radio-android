// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.ui.components

import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import coil.compose.SubcomposeAsyncImage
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
import androidx.compose.ui.platform.testTag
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

/**
 * Discrete, battery-friendly animated 5-bar audio equalizer indicator.
 * - Completely silent to TalkBack (`clearAndSetSemantics {}`) since playback status is already
 *   announced via accessible text and live regions.
 * - Automatically falls back to static low-CPU bars when `animationsEnabled == false` or when
 *   Android system reduced-motion (`ANIMATOR_DURATION_SCALE == 0f`) is enabled.
 */
@Composable
fun AudioEqualizerBars(
    isActive: Boolean,
    animationsEnabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val systemAnimScale = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
        }.getOrDefault(1f)
    }
    val shouldAnimate = isActive && animationsEnabled && systemAnimScale > 0f
    val barColor = if (isActive) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    }

    val heights: List<Float> = if (shouldAnimate) {
        val transition = rememberInfiniteTransition(label = "dwr_eq_bars")
        val durations = listOf(460, 390, 520, 420, 490)
        val lows = listOf(0.25f, 0.35f, 0.22f, 0.32f, 0.24f)
        val highs = listOf(0.88f, 1.00f, 0.92f, 0.85f, 0.78f)
        List(5) { idx ->
            transition.animateFloat(
                initialValue = lows[idx],
                targetValue = highs[idx],
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = durations[idx], easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "dwr_eq_bar_$idx",
            ).value
        }
    } else if (isActive) {
        listOf(0.45f, 0.82f, 1.0f, 0.70f, 0.50f)
    } else {
        listOf(0.22f, 0.22f, 0.22f, 0.22f, 0.22f)
    }

    Row(
        modifier = modifier
            .height(18.dp)
            .clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        heights.forEach { fraction ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height((18f * fraction).coerceAtLeast(3.5f).dp)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(barColor),
            )
        }
    }
}

@Composable
fun MiniPlayerBar(
    playbackState: PlaybackUiState,
    onOpenNowPlaying: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayStop: () -> Unit,
    onNext: () -> Unit,
    animationsEnabled: Boolean = true,
    announceSongChanges: Boolean = true,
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
                    .testTag("mini_player_open_now_playing")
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (playbackState.status == PlaybackStatus.PLAYING) {
                        AudioEqualizerBars(
                            isActive = true,
                            animationsEnabled = animationsEnabled,
                        )
                    }
                    Text(
                        text = stationName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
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
                    // 4.3.5: "Announce song changes" setting controls whether TalkBack automatically
                    // reads every new artist/song while playing. Errors are always announced assertively.
                    modifier = when {
                        playbackState.status == PlaybackStatus.ERROR -> Modifier.assertiveLiveRegion()
                        playbackState.status == PlaybackStatus.PLAYING && !announceSongChanges -> Modifier
                        else -> Modifier.politeLiveRegion()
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
                    .size(52.dp)
                    .accessibleFocusRing(),
            ) {
                Icon(
                    imageVector = if (playbackState.isActive) {
                        Icons.Rounded.Stop
                    } else {
                        Icons.Rounded.PlayArrow
                    },
                    contentDescription = playStopLabel,
                    modifier = Modifier.size(28.dp),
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
    animationsEnabled: Boolean = true,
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .size(72.dp)
                            .clearAndSetSemantics {},
                    ) {
                        val fallbackIcon: @Composable () -> Unit = {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0xFF0C2256)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_launcher_foreground),
                                    contentDescription = null,
                                    modifier = Modifier.size(88.dp),
                                )
                            }
                        }
                        if (station.favicon.isNotBlank() &&
                            (station.favicon.startsWith("http://", ignoreCase = true) ||
                                station.favicon.startsWith("https://", ignoreCase = true))
                        ) {
                            SubcomposeAsyncImage(
                                model = station.favicon,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(14.dp)),
                                loading = { fallbackIcon() },
                                error = { fallbackIcon() },
                            )
                        } else {
                            fallbackIcon()
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = station.name,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        if (station.subtitle.isNotBlank()) {
                            Text(
                                text = station.subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (playbackState.status == PlaybackStatus.PLAYING) {
                            AudioEqualizerBars(
                                isActive = true,
                                animationsEnabled = animationsEnabled,
                            )
                        }
                    }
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
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (playbackState.nowPlayingTitle.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.now_playing_song_label, playbackState.nowPlayingTitle),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                } else if (playbackState.nowPlayingDisplay.isNotBlank() && playbackState.nowPlayingArtist.isBlank()) {
                    Text(
                        text = stringResource(
                            R.string.now_playing_track_label,
                            playbackState.nowPlayingDisplay,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else if (playbackState.status == PlaybackStatus.PLAYING && playbackState.isMetadataUnavailable) {
                    Text(
                        text = stringResource(R.string.now_playing_metadata_unavailable),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                            .heightIn(min = 56.dp)
                            .accessibleFocusRing(),
                    ) {
                        Icon(
                            imageVector = if (playbackState.isActive) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(26.dp),
                        )
                        Text(
                            text = playStopText,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 8.dp),
                        )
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
        } else if (playbackState.isMetadataUnavailable) {
            "${stringResource(R.string.state_playing, stationName)} • ${stringResource(R.string.now_playing_metadata_unavailable)}"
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
