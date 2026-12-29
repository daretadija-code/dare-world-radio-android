// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.dareworldradio.android.R
import com.dareworldradio.android.domain.model.RadioStation
import com.dareworldradio.android.ui.accessibility.accessibleFocusRing
import com.dareworldradio.android.ui.share.StationShareHelper
import com.dareworldradio.android.ui.theme.LocalIsHighContrast

private val StationIconShape = RoundedCornerShape(8.dp)

/**
 * Provides the admin-only shared-catalog archive-delete handler when (and ONLY when)
 * the repository owner is authenticated. Null for all regular users.
 */
val LocalAdminDeleteStationHandler = compositionLocalOf<((RadioStation) -> Unit)?> { null }

/**
 * Pre-resolved localized string templates computed ONCE per screen instead of
 * performing 8 `stringResource(...)` lookups inside every visible [StationCard].
 */
@Immutable
data class StationCardLabels(
    val playTemplate: String,
    val stopTemplate: String,
    val addFavTemplate: String,
    val removeFavTemplate: String,
    val copyUrlTemplate: String,
    val shareStationTemplate: String,
    val moveCategoryLabel: String,
    val deleteCustomTemplate: String,
    val playingStateTemplate: String,
    val connectingStateTemplate: String,
    val favoriteState: String,
    val checkStationTemplate: String,
    val uncheckStationTemplate: String,
    val checkedState: String,
    val uncheckedState: String,
)

@Composable
fun rememberStationCardLabels(): StationCardLabels {
    val playT = stringResource(R.string.action_play_station, "%s")
    val stopT = stringResource(R.string.action_stop_station, "%s")
    val addFavT = stringResource(R.string.action_add_favorite, "%s")
    val removeFavT = stringResource(R.string.action_remove_favorite, "%s")
    val copyUrlT = stringResource(R.string.action_copy_url_station, "%s")
    val shareT = stringResource(R.string.action_share_station_desc, "%s")
    val moveCat = stringResource(R.string.favorites_move_category)
    val delCustomT = stringResource(R.string.action_delete_custom_station, "%s")
    val playingT = stringResource(R.string.state_playing, "%s")
    val connectingT = stringResource(R.string.state_connecting, "%s")
    val favState = stringResource(R.string.state_favorite)
    val checkT = stringResource(R.string.bulk_check_station_desc, "%s")
    val uncheckT = stringResource(R.string.bulk_uncheck_station_desc, "%s")
    val checkedSt = stringResource(R.string.bulk_state_checked)
    val uncheckedSt = stringResource(R.string.bulk_state_unchecked)
    return remember(
        playT, stopT, addFavT, removeFavT, copyUrlT, shareT, moveCat, delCustomT, playingT, connectingT, favState,
        checkT, uncheckT, checkedSt, uncheckedSt,
    ) {
        StationCardLabels(
            playTemplate = playT,
            stopTemplate = stopT,
            addFavTemplate = addFavT,
            removeFavTemplate = removeFavT,
            copyUrlTemplate = copyUrlT,
            shareStationTemplate = shareT,
            moveCategoryLabel = moveCat,
            deleteCustomTemplate = delCustomT,
            playingStateTemplate = playingT,
            connectingStateTemplate = connectingT,
            favoriteState = favState,
            checkStationTemplate = checkT,
            uncheckStationTemplate = uncheckT,
            checkedState = checkedSt,
            uncheckedState = uncheckedSt,
        )
    }
}

/**
 * High-performance accessible radio station row optimized for older Android devices:
 * - Accepts ONLY primitive playback booleans (never full `PlaybackUiState`), so sleep-timer ticks
 *   and now-playing metadata updates cause ZERO card recompositions.
 * - Uses Coil [AsyncImage] with fixed 96x96px downsampling (no slow SubcomposeAsyncImage).
 * - Uses pre-resolved [StationCardLabels] and cached `RadioStation.subtitle` / `accessibleDescription`.
 * - Preserves full single-utterance TalkBack semantics, Custom Actions, and 48dp+ touch targets.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StationCard(
    station: RadioStation,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isConnecting: Boolean,
    isFavorite: Boolean,
    talkBackVerbose: Boolean,
    labels: StationCardLabels,
    onPlayOrStop: (RadioStation) -> Unit,
    onToggleFavorite: (RadioStation) -> Unit,
    onCopyStreamUrl: (RadioStation) -> Unit,
    onShareStation: ((RadioStation) -> Unit)? = null,
    isChecked: Boolean = false,
    onToggleChecked: ((RadioStation) -> Unit)? = null,
    onMoveCategory: ((RadioStation) -> Unit)? = null,
    onDeleteCustom: ((RadioStation) -> Unit)? = null,
    onMoveToTop: (() -> Unit)? = null,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
    onMoveToBottom: (() -> Unit)? = null,
    useCompactContextMenu: Boolean = false,
    onReportProblem: ((RadioStation) -> Unit)? = null,
    onAdminDeleteFromSharedCatalog: ((RadioStation) -> Unit)? = LocalAdminDeleteStationHandler.current,
    modifier: Modifier = Modifier,
) {
    val isHighContrast = LocalIsHighContrast.current
    val shareContext = LocalContext.current
    var contextMenuExpanded by remember(station.stationUuid) { mutableStateOf(false) }
    var showReportDialog by remember(station.stationUuid) { mutableStateOf(false) }
    val triggerReportProblem: () -> Unit = {
        if (onReportProblem != null) {
            onReportProblem(station)
        } else {
            showReportDialog = true
        }
    }
    val reportProblemActionLabel = stringResource(R.string.rep_action_station_desc, station.name)
    val adminDeleteActionLabel = if (onAdminDeleteFromSharedCatalog != null) {
        stringResource(R.string.admin_menu_delete_shared_catalog)
    } else {
        ""
    }
    val triggerShare: () -> Unit = {
        if (onShareStation != null) {
            onShareStation(station)
        } else {
            StationShareHelper.shareStation(shareContext, station)
        }
    }

    val playActionLabel = remember(station.name, isPlaying, isConnecting, labels) {
        val template = if (isPlaying || isConnecting) labels.stopTemplate else labels.playTemplate
        template.replace("%s", station.name)
    }
    val favoriteActionLabel = remember(station.name, isFavorite, labels) {
        val template = if (isFavorite) labels.removeFavTemplate else labels.addFavTemplate
        template.replace("%s", station.name)
    }
    val checkActionLabel = remember(station.name, isChecked, labels) {
        val template = if (isChecked) labels.uncheckStationTemplate else labels.checkStationTemplate
        template.replace("%s", station.name)
    }
    val copyUrlActionLabel = remember(station.name, labels) {
        labels.copyUrlTemplate.replace("%s", station.name)
    }
    val shareActionLabel = remember(station.name, labels) {
        labels.shareStationTemplate.replace("%s", station.name)
    }
    val deleteCustomLabel = if (onDeleteCustom != null) {
        remember(station.name, labels) { labels.deleteCustomTemplate.replace("%s", station.name) }
    } else {
        ""
    }
    val moveToTopLabel = if (onMoveToTop != null) stringResource(R.string.favorites_move_to_top_desc, station.name) else ""
    val moveUpLabel = if (onMoveUp != null) stringResource(R.string.favorites_move_up_desc, station.name) else ""
    val moveDownLabel = if (onMoveDown != null) stringResource(R.string.favorites_move_down_desc, station.name) else ""
    val moveToBottomLabel = if (onMoveToBottom != null) stringResource(R.string.favorites_move_to_bottom_desc, station.name) else ""
    val optionsMenuDesc = stringResource(R.string.favorites_item_options_desc, station.name)

    val combinedState = remember(station.name, isPlaying, isConnecting, isFavorite, isChecked, labels) {
        val parts = ArrayList<String>(3)
        if (isChecked) parts.add(labels.checkedState)
        when {
            isPlaying -> parts.add(labels.playingStateTemplate.replace("%s", station.name))
            isConnecting -> parts.add(labels.connectingStateTemplate.replace("%s", station.name))
        }
        if (isFavorite) parts.add(labels.favoriteState)
        parts.joinToString(", ")
    }

    val cardBorder = when {
        (isCurrent || isChecked) && isHighContrast -> BorderStroke(3.dp, MaterialTheme.colorScheme.primary)
        isHighContrast -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
        isCurrent -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        isChecked -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.secondary)
        else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
    }

    val containerColor = when {
        isCurrent -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isHighContrast) 1f else 0.45f)
        isChecked -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = if (isHighContrast) 0.85f else 0.35f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        border = cardBorder,
        colors = CardDefaults.cardColors(containerColor = containerColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .padding(start = if (onToggleChecked != null) 4.dp else 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onToggleChecked != null) {
                Checkbox(
                    checked = isChecked,
                    onCheckedChange = { onToggleChecked(station) },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("station_checkbox_${station.stationUuid}")
                        .accessibleFocusRing()
                        .semantics {
                            contentDescription = checkActionLabel
                            stateDescription = if (isChecked) labels.checkedState else labels.uncheckedState
                        },
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .accessibleFocusRing()
                    .combinedClickable(
                        onClickLabel = playActionLabel,
                        onLongClickLabel = optionsMenuDesc,
                        role = Role.Button,
                        onClick = { onPlayOrStop(station) },
                        onLongClick = { contextMenuExpanded = true },
                    )
                    .clearAndSetSemantics {
                        role = Role.Button
                        contentDescription = station.accessibleDescription(talkBackVerbose)
                        if (combinedState.isNotEmpty()) {
                            stateDescription = combinedState
                        }
                        onClick(label = playActionLabel) {
                            onPlayOrStop(station)
                            true
                        }
                        val actions = ArrayList<CustomAccessibilityAction>(10)
                        actions.add(
                            CustomAccessibilityAction(playActionLabel) {
                                onPlayOrStop(station)
                                true
                            }
                        )
                        if (onToggleChecked != null) {
                            actions.add(
                                CustomAccessibilityAction(checkActionLabel) {
                                    onToggleChecked(station)
                                    true
                                }
                            )
                        }
                        if (onMoveToTop != null) {
                            actions.add(
                                CustomAccessibilityAction(moveToTopLabel) {
                                    onMoveToTop()
                                    true
                                }
                            )
                        }
                        if (onMoveUp != null) {
                            actions.add(
                                CustomAccessibilityAction(moveUpLabel) {
                                    onMoveUp()
                                    true
                                }
                            )
                        }
                        if (onMoveDown != null) {
                            actions.add(
                                CustomAccessibilityAction(moveDownLabel) {
                                    onMoveDown()
                                    true
                                }
                            )
                        }
                        if (onMoveToBottom != null) {
                            actions.add(
                                CustomAccessibilityAction(moveToBottomLabel) {
                                    onMoveToBottom()
                                    true
                                }
                            )
                        }
                        if (onMoveCategory != null) {
                            actions.add(
                                CustomAccessibilityAction(labels.moveCategoryLabel) {
                                    onMoveCategory(station)
                                    true
                                }
                            )
                        }
                        actions.add(
                            CustomAccessibilityAction(shareActionLabel) {
                                triggerShare()
                                true
                            }
                        )
                        actions.add(
                            CustomAccessibilityAction(reportProblemActionLabel) {
                                triggerReportProblem()
                                true
                            }
                        )
                        actions.add(
                            CustomAccessibilityAction(copyUrlActionLabel) {
                                onCopyStreamUrl(station)
                                true
                            }
                        )
                        actions.add(
                            CustomAccessibilityAction(favoriteActionLabel) {
                                onToggleFavorite(station)
                                true
                            }
                        )
                        if (onDeleteCustom != null) {
                            actions.add(
                                CustomAccessibilityAction(deleteCustomLabel) {
                                    onDeleteCustom(station)
                                    true
                                }
                            )
                        }
                        if (onAdminDeleteFromSharedCatalog != null) {
                            actions.add(
                                CustomAccessibilityAction(adminDeleteActionLabel) {
                                    onAdminDeleteFromSharedCatalog(station)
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
                    if (station.subtitle.isNotEmpty()) {
                        Text(
                            text = station.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (useCompactContextMenu) {
                Box {
                    IconButton(
                        onClick = { contextMenuExpanded = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("station_options_${station.stationUuid}")
                            .accessibleFocusRing(),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = optionsMenuDesc,
                        )
                    }
                    DropdownMenu(
                        expanded = contextMenuExpanded,
                        onDismissRequest = { contextMenuExpanded = false },
                    ) {
                        if (onMoveToTop != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.favorites_menu_move_to_top)) },
                                onClick = {
                                    contextMenuExpanded = false
                                    onMoveToTop()
                                },
                            )
                        }
                        if (onMoveUp != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.favorites_menu_move_up)) },
                                onClick = {
                                    contextMenuExpanded = false
                                    onMoveUp()
                                },
                            )
                        }
                        if (onMoveDown != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.favorites_menu_move_down)) },
                                onClick = {
                                    contextMenuExpanded = false
                                    onMoveDown()
                                },
                            )
                        }
                        if (onMoveToBottom != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.favorites_menu_move_to_bottom)) },
                                onClick = {
                                    contextMenuExpanded = false
                                    onMoveToBottom()
                                },
                            )
                        }
                        if (onMoveToTop != null || onMoveUp != null || onMoveDown != null || onMoveToBottom != null) {
                            HorizontalDivider()
                        }
                        if (onMoveCategory != null) {
                            DropdownMenuItem(
                                text = { Text(labels.moveCategoryLabel) },
                                onClick = {
                                    contextMenuExpanded = false
                                    onMoveCategory(station)
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_share_station_title)) },
                            onClick = {
                                contextMenuExpanded = false
                                triggerShare()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_copy_url)) },
                            modifier = Modifier.testTag("station_menu_copy_url_${station.stationUuid}"),
                            onClick = {
                                contextMenuExpanded = false
                                onCopyStreamUrl(station)
                            },
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.rep_btn_report_problem)) },
                            onClick = {
                                contextMenuExpanded = false
                                triggerReportProblem()
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (isFavorite) {
                                        stringResource(R.string.favorites_menu_remove)
                                    } else {
                                        favoriteActionLabel
                                    },
                                    color = if (isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                )
                            },
                            onClick = {
                                contextMenuExpanded = false
                                onToggleFavorite(station)
                            },
                        )
                        if (station.homepage.startsWith("http://", ignoreCase = true) ||
                            station.homepage.startsWith("https://", ignoreCase = true)
                        ) {
                            DropdownMenuItem(
                                text = { Text("Web: ${station.homepage.removePrefix("https://").removePrefix("http://").take(32)}") },
                                onClick = {
                                    contextMenuExpanded = false
                                    try {
                                        val intent = android.content.Intent(
                                            android.content.Intent.ACTION_VIEW,
                                            android.net.Uri.parse(station.homepage),
                                        )
                                        shareContext.startActivity(intent)
                                    } catch (_: Exception) { }
                                },
                            )
                        }
                        if (onAdminDeleteFromSharedCatalog != null) {
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = adminDeleteActionLabel,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                },
                                onClick = {
                                    contextMenuExpanded = false
                                    onAdminDeleteFromSharedCatalog(station)
                                },
                            )
                        }
                    }
                }
            } else {
                if (onMoveUp != null) {
                    IconButton(
                        onClick = onMoveUp,
                        modifier = Modifier
                            .size(48.dp)
                            .accessibleFocusRing(),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowUp,
                            contentDescription = moveUpLabel,
                        )
                    }
                }

                if (onMoveDown != null) {
                    IconButton(
                        onClick = onMoveDown,
                        modifier = Modifier
                            .size(48.dp)
                            .accessibleFocusRing(),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = moveDownLabel,
                        )
                    }
                }

                if (onDeleteCustom != null) {
                    IconButton(
                        onClick = { onDeleteCustom(station) },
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
                    onClick = triggerShare,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("station_share_${station.stationUuid}")
                        .accessibleFocusRing(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = shareActionLabel,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }

                IconButton(
                    onClick = { onToggleFavorite(station) },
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

                Box {
                    IconButton(
                        onClick = { contextMenuExpanded = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("station_more_options_${station.stationUuid}")
                            .accessibleFocusRing(),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = optionsMenuDesc,
                        )
                    }
                    DropdownMenu(
                        expanded = contextMenuExpanded,
                        onDismissRequest = { contextMenuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(playActionLabel) },
                            onClick = {
                                contextMenuExpanded = false
                                onPlayOrStop(station)
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (isFavorite) {
                                        stringResource(R.string.favorites_menu_remove)
                                    } else {
                                        favoriteActionLabel
                                    },
                                    color = if (isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                )
                            },
                            onClick = {
                                contextMenuExpanded = false
                                onToggleFavorite(station)
                            },
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_copy_url)) },
                            modifier = Modifier.testTag("station_menu_copy_url_${station.stationUuid}"),
                            onClick = {
                                contextMenuExpanded = false
                                onCopyStreamUrl(station)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_share_station_title)) },
                            onClick = {
                                contextMenuExpanded = false
                                triggerShare()
                            },
                        )
                        if (station.homepage.startsWith("http://", ignoreCase = true) ||
                            station.homepage.startsWith("https://", ignoreCase = true)
                        ) {
                            DropdownMenuItem(
                                text = { Text("Web: ${station.homepage.removePrefix("https://").removePrefix("http://").take(32)}") },
                                onClick = {
                                    contextMenuExpanded = false
                                    try {
                                        val intent = android.content.Intent(
                                            android.content.Intent.ACTION_VIEW,
                                            android.net.Uri.parse(station.homepage),
                                        )
                                        shareContext.startActivity(intent)
                                    } catch (_: Exception) { }
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.rep_btn_report_problem)) },
                            onClick = {
                                contextMenuExpanded = false
                                triggerReportProblem()
                            },
                        )
                        if (onDeleteCustom != null) {
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = deleteCustomLabel,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                },
                                onClick = {
                                    contextMenuExpanded = false
                                    onDeleteCustom(station)
                                },
                            )
                        }
                        if (onAdminDeleteFromSharedCatalog != null) {
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = adminDeleteActionLabel,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                },
                                onClick = {
                                    contextMenuExpanded = false
                                    onAdminDeleteFromSharedCatalog(station)
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showReportDialog) {
        ReportStationProblemDialog(
            station = station,
            onDismiss = { showReportDialog = false },
            onAnnounce = { msg ->
                android.widget.Toast.makeText(shareContext, msg, android.widget.Toast.LENGTH_SHORT).show()
            },
        )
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
            .clip(StationIconShape),
        contentAlignment = Alignment.Center,
    ) {
        if (!isPlaying && faviconUrl.startsWith("http", ignoreCase = true)) {
            val context = LocalContext.current
            val fallbackPainter: Painter = rememberVectorPainter(Icons.Rounded.Radio)
            val request = remember(faviconUrl, context) {
                ImageRequest.Builder(context)
                    .data(faviconUrl)
                    .size(96, 96)
                    .crossfade(false)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                placeholder = fallbackPainter,
                error = fallbackPainter,
                fallback = fallbackPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(40.dp),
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
