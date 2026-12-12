// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.dareworldradio.android.R
import com.dareworldradio.android.data.remote.GitHubSubmissionClient
import com.dareworldradio.android.data.remote.StationSubmissionDraft
import com.dareworldradio.android.ui.accessibility.accessibleFocusRing
import com.dareworldradio.android.ui.accessibility.accessibleHeading
import com.dareworldradio.android.ui.accessibility.assertiveLiveRegion

@Composable
fun SubmitStationDialog(
    onSubmittedAnnouncement: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var country by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var streamUrl by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf("") }
    var website by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var stepPreview by remember { mutableStateOf(false) }
    var stepSent by remember { mutableStateOf(false) }

    val draft = StationSubmissionDraft(
        name = name,
        country = country,
        city = city,
        streamUrl = streamUrl,
        genre = genre,
        website = website,
        notes = notes,
    )

    val errName = stringResource(R.string.submit_err_name)
    val errCountry = stringResource(R.string.submit_err_country)
    val errStream = stringResource(R.string.submit_err_stream_url)
    val errWebsite = stringResource(R.string.submit_err_website)
    val successText = stringResource(R.string.submit_station_success_message)

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("submit_station_dialog"),
        title = {
            Text(
                text = when {
                    stepSent -> stringResource(R.string.submit_station_sent_title)
                    stepPreview -> stringResource(R.string.submit_station_preview_title)
                    else -> stringResource(R.string.submit_station_title)
                },
                modifier = Modifier.accessibleHeading(),
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when {
                    stepSent -> {
                        Text(
                            text = successText,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.assertiveLiveRegion(),
                        )
                        Text(
                            text = stringResource(R.string.submit_station_github_finish_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    stepPreview -> {
                        Text(
                            text = stringResource(R.string.submit_station_preview_hint),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = "${stringResource(R.string.submit_field_name)}: ${draft.name.trim()}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = "${stringResource(R.string.submit_field_country)}: ${draft.country.trim()}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (draft.city.isNotBlank()) {
                            Text(
                                text = "${stringResource(R.string.submit_field_city)}: ${draft.city.trim()}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        Text(
                            text = "${stringResource(R.string.submit_field_stream_url)}: ${draft.streamUrl.trim()}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (draft.genre.isNotBlank()) {
                            Text(
                                text = "${stringResource(R.string.submit_field_genre)}: ${draft.genre.trim()}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        if (draft.website.isNotBlank()) {
                            Text(
                                text = "${stringResource(R.string.submit_field_website)}: ${draft.website.trim()}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        if (draft.notes.isNotBlank()) {
                            Text(
                                text = "${stringResource(R.string.submit_field_notes)}: ${draft.notes.trim()}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }

                    else -> {
                        Text(
                            text = stringResource(R.string.submit_station_intro),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it; errorMessage = null },
                            label = { Text(stringResource(R.string.submit_field_name)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("submit_station_name_input"),
                        )
                        OutlinedTextField(
                            value = country,
                            onValueChange = { country = it; errorMessage = null },
                            label = { Text(stringResource(R.string.submit_field_country)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("submit_station_country_input"),
                        )
                        OutlinedTextField(
                            value = city,
                            onValueChange = { city = it },
                            label = { Text(stringResource(R.string.submit_field_city)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = streamUrl,
                            onValueChange = { streamUrl = it; errorMessage = null },
                            label = { Text(stringResource(R.string.submit_field_stream_url)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("submit_station_url_input"),
                        )
                        OutlinedTextField(
                            value = genre,
                            onValueChange = { genre = it },
                            label = { Text(stringResource(R.string.submit_field_genre)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = website,
                            onValueChange = { website = it; errorMessage = null },
                            label = { Text(stringResource(R.string.submit_field_website)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text(stringResource(R.string.submit_field_notes)) },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        errorMessage?.let { err ->
                            Text(
                                text = err,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.assertiveLiveRegion(),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            when {
                stepSent -> {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .accessibleFocusRing(),
                    ) {
                        Text(stringResource(R.string.dialog_confirm))
                    }
                }

                stepPreview -> {
                    Button(
                        onClick = {
                            val url = GitHubSubmissionClient.buildPreFilledIssueFormUrl(draft, platform = "Android")
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(intent)
                            }
                            stepSent = true
                            onSubmittedAnnouncement(successText)
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("submit_station_confirm_btn")
                            .accessibleFocusRing(),
                    ) {
                        Text(stringResource(R.string.submit_station_send_btn))
                    }
                }

                else -> {
                    Button(
                        onClick = {
                            val validation = GitHubSubmissionClient.validateDraft(draft)
                            if (validation.isValid) {
                                errorMessage = null
                                stepPreview = true
                            } else {
                                errorMessage = when (validation.errorKey) {
                                    "name" -> errName
                                    "country" -> errCountry
                                    "stream_url" -> errStream
                                    "website" -> errWebsite
                                    else -> errStream
                                }
                            }
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("submit_station_next_btn")
                            .accessibleFocusRing(),
                    ) {
                        Text(stringResource(R.string.submit_station_preview_btn))
                    }
                }
            }
        },
        dismissButton = {
            if (!stepSent) {
                TextButton(
                    onClick = {
                        if (stepPreview) {
                            stepPreview = false
                        } else {
                            onDismiss()
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("submit_station_dismiss_btn")
                        .accessibleFocusRing(),
                ) {
                    Text(
                        if (stepPreview) {
                            stringResource(R.string.submit_station_back_edit_btn)
                        } else {
                            stringResource(R.string.dialog_cancel)
                        }
                    )
                }
            }
        },
    )
}
