// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import com.dareworldradio.android.R
import com.dareworldradio.android.data.playlist.DiscoveredWebStream
import com.dareworldradio.android.data.playlist.WebsiteStreamExtractor
import com.dareworldradio.android.domain.model.FavoriteCategory
import com.dareworldradio.android.domain.model.RadioStation
import com.dareworldradio.android.ui.accessibility.accessibleFocusRing
import com.dareworldradio.android.ui.accessibility.accessibleHeading
import com.dareworldradio.android.ui.accessibility.politeLiveRegion
import kotlinx.coroutines.launch

@Composable
fun AddCustomStationDialog(
    onSave: (name: String, url: String, country: String, city: String, genre: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("https://") }
    var country by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf("") }
    var isDiscovering by remember { mutableStateOf(false) }
    var discoveryStatus by remember { mutableStateOf("") }
    var discoveredStreams by remember { mutableStateOf<List<DiscoveredWebStream>>(emptyList()) }

    val canSave = name.isNotBlank() &&
        (url.trim().startsWith("http://", ignoreCase = true) ||
            url.trim().startsWith("https://", ignoreCase = true))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.dialog_add_custom_title),
                modifier = Modifier.accessibleHeading(),
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.field_station_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.field_stream_or_website_url)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(
                    onClick = {
                        if (isDiscovering) return@OutlinedButton
                        isDiscovering = true
                        discoveryStatus = context.getString(R.string.web_discovery_searching)
                        discoveredStreams = emptyList()
                        scope.launch {
                            val result = WebsiteStreamExtractor.discoverStreams(url)
                            isDiscovering = false
                            if (result.isSuccess) {
                                discoveredStreams = result.streams
                                val first = result.streams.first()
                                url = first.url
                                if (name.isBlank() && result.suggestedStationName.isNotBlank()) {
                                    name = result.suggestedStationName
                                }
                                discoveryStatus = if (result.streams.size == 1) {
                                    context.getString(R.string.web_discovery_found_single, first.formatLabel)
                                } else {
                                    context.getString(R.string.web_discovery_found_multiple, result.streams.size)
                                }
                            } else {
                                discoveryStatus = context.getString(R.string.web_discovery_not_found)
                            }
                        }
                    },
                    enabled = !isDiscovering && url.trim().length > 8,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    if (isDiscovering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Text(stringResource(R.string.btn_discover_from_website))
                    }
                }
                if (discoveryStatus.isNotBlank()) {
                    Text(
                        text = discoveryStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (discoveredStreams.isNotEmpty()) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        modifier = Modifier.politeLiveRegion(),
                    )
                }
                if (discoveredStreams.size > 1) {
                    Text(
                        text = stringResource(R.string.web_discovery_select_stream),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    discoveredStreams.forEach { candidate ->
                        val selected = url.equals(candidate.url, ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .accessibleFocusRing()
                                .selectable(
                                    selected = selected,
                                    role = Role.RadioButton,
                                    onClick = { url = candidate.url },
                                )
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = selected, onClick = null)
                            Column(modifier = Modifier.padding(start = 8.dp)) {
                                Text(
                                    text = candidate.formatLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                                Text(
                                    text = candidate.url,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = country,
                    onValueChange = { country = it },
                    label = { Text(stringResource(R.string.field_country_optional)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = city,
                    onValueChange = { city = it },
                    label = { Text(stringResource(R.string.field_city_optional)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = genre,
                    onValueChange = { genre = it },
                    label = { Text(stringResource(R.string.field_genre_optional)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name, url, country, city, genre) },
                enabled = canSave,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .accessibleFocusRing(),
            ) {
                Text(stringResource(R.string.dialog_save))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .accessibleFocusRing(),
            ) {
                Text(stringResource(R.string.dialog_cancel))
            }
        },
    )
}

@Composable
fun NewFavoriteCategoryDialog(
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var categoryName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.favorites_new_category),
                modifier = Modifier.accessibleHeading(),
            )
        },
        text = {
            OutlinedTextField(
                value = categoryName,
                onValueChange = { categoryName = it },
                label = { Text(stringResource(R.string.favorites_category_name_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(categoryName) },
                enabled = categoryName.isNotBlank(),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .accessibleFocusRing(),
            ) {
                Text(stringResource(R.string.dialog_save))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .accessibleFocusRing(),
            ) {
                Text(stringResource(R.string.dialog_cancel))
            }
        },
    )
}

@Composable
fun MoveFavoriteCategoryDialog(
    station: RadioStation,
    categories: List<FavoriteCategory>,
    currentCategoryId: String?,
    onSelectCategory: (FavoriteCategory) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "${stringResource(R.string.favorites_move_category)}: ${station.name}",
                modifier = Modifier.accessibleHeading(),
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                categories.forEach { category ->
                    val isSelected = category.id == currentCategoryId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .accessibleFocusRing()
                            .selectable(
                                selected = isSelected,
                                onClick = { onSelectCategory(category) },
                                role = Role.RadioButton,
                            )
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = isSelected, onClick = null)
                        Text(
                            text = category.name,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(start = 10.dp),
                        )
                    }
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
                Text(stringResource(R.string.dialog_cancel))
            }
        },
    )
}
