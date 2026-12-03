package com.dareworldradio.android.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.dareworldradio.android.R
import com.dareworldradio.android.domain.model.PlaybackStatus
import com.dareworldradio.android.domain.model.PlaybackUiState
import com.dareworldradio.android.domain.model.RadioStation
import com.dareworldradio.android.ui.accessibility.accessibleFocusRing
import com.dareworldradio.android.ui.theme.LocalIsHighContrast

/**
 * Accessible radio station row with station logo (Coil), single-utterance TalkBack semantics,
 * TalkBack Custom Actions (Play/Stop, Favorite, Move Category, Copy URL, Delete Custom),
 * and 48dp+ touch targets.
 */
@Composable
fun StationCard(
    station: RadioStation,
    playbackState: PlaybackUiState,
    isFavorite: Boolean,
    talkBackVerbose: Boolean,
    onPlayOrStop: () -> Unit,
    onToggleFavorite: () -> Unit,
    onCopyStreamUrl: () -> Unit,
    onMoveCategory: (() -> Unit)? = null,
    onDeleteCustom: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val isHighContrast = LocalIsHighContrast.current
    val isCurrent = playbackState.currentStation?.stationUuid == station.stationUuid
    val isPlaying = isCurrent && playbackState.status == PlaybackStatus.PLAYING
    val isConnecting = isCurrent && playbackState.status == PlaybackStatus.CONNECTING

    val playActionLabel = if (isPlaying || isConnecting) {
        stringResource(R.string.action_stop_station, station.name)
    } else {
        stringResource(R.string.action_play_station, station.name)
    }
    val favoriteActionLabel = if (isFavorite) {
        stringResource(R.string.action_remove_favorite, station.name)
    } else {
        stringResource(R.string.action_add_favorite, station.name)
    }
    val copyUrlActionLabel = stringResource(R.string.action_copy_url_station, station.name)
    val moveCategoryLabel = stringResource(R.string.favorites_move_category)
    val deleteCustomLabel = stringResource(R.string.action_delete_custom_station, station.name)

    val playingState = stringResource(R.string.state_playing, station.name)
    val connectingState = stringResource(R.string.state_connecting, station.name)
    val favoriteState = stringResource(R.string.state_favorite)

    val combinedState = buildList {
        when {
            isPlaying -> add(playingState)
            isConnecting -> add(connectingState)
        }
        if (isFavorite) add(favoriteState)
    }.joinToString(", ")

    val cardBorder = when {
        isCurrent && isHighContrast -> BorderStroke(3.dp, MaterialTheme.colorScheme.primary)
        isHighContrast -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
        isCurrent -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        else -> null
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        border = cardBorder,
        colors = CardDefaults.cardColors(
            containerColor = if (isCurrent) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isHighContrast) 1f else 0.45f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .accessibleFocusRing()
                    .clickable(
                        onClickLabel = playActionLabel,
                        role = Role.Button,
                        onClick = onPlayOrStop,
                    )
                    .clearAndSetSemantics {
                        role = Role.Button
                        contentDescription = station.accessibleDescription(talkBackVerbose)
                        if (combinedState.isNotBlank()) {
                            stateDescription = combinedState
                        }
                        onClick(label = playActionLabel) {
                            onPlayOrStop()
                            true
                        }
                        val actions = mutableListOf(
                            CustomAccessibilityAction(playActionLabel) {
                                onPlayOrStop()
                                true
                            },
                            CustomAccessibilityAction(favoriteActionLabel) {
                                onToggleFavorite()
                                true
                            },
                            CustomAccessibilityAction(copyUrlActionLabel) {
                                onCopyStreamUrl()
                                true
                            },
                        )
                        if (onMoveCategory != null) {
                            actions.add(
                                CustomAccessibilityAction(moveCategoryLabel) {
                                    onMoveCategory()
                                    true
                                }
                            )
                        }
                        if (onDeleteCustom != null) {
                            actions.add(
                                CustomAccessibilityAction(deleteCustomLabel) {
                                    onDeleteCustom()
                                    true
                                }
                            )
                        }
                        customActions = actions
                    }
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StationLogoOrIcon(
                    faviconUrl = station.favicon,
                    isPlaying = isPlaying,
                    isCurrent = isCurrent,
                    modifier = Modifier.padding(end = 12.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = station.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (station.subtitle.isNotBlank()) {
                        Text(
                            text = station.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (onDeleteCustom != null) {
                IconButton(
                    onClick = onDeleteCustom,
                    modifier = Modifier
                        .size(48.dp)
                        .accessibleFocusRing(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = deleteCustomLabel,
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }

            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier
                    .size(48.dp)
                    .accessibleFocusRing(),
            ) {
                Icon(
                    imageVector = if (isFavorite) {
                        Icons.Rounded.Favorite
                    } else {
                        Icons.Rounded.FavoriteBorder
                    },
                    contentDescription = favoriteActionLabel,
                    tint = if (isFavorite) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}

@Composable
fun StationLogoOrIcon(
    faviconUrl: String,
    isPlaying: Boolean,
    isCurrent: Boolean,
    modifier: Modifier = Modifier,
) {
    val tint = if (isCurrent) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(
        modifier = modifier
            .size(40.dp)
            .clip(RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (!isPlaying && faviconUrl.startsWith("http", ignoreCase = true)) {
            SubcomposeAsyncImage(
                model = faviconUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(40.dp),
                loading = {
                    Icon(
                        imageVector = Icons.Rounded.Radio,
                        contentDescription = null,
                        tint = tint,
                    )
                },
                error = {
                    Icon(
                        imageVector = Icons.Rounded.Radio,
                        contentDescription = null,
                        tint = tint,
                    )
                },
            )
        } else {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.Radio,
                contentDescription = null,
                tint = tint,
            )
        }
    }
}
