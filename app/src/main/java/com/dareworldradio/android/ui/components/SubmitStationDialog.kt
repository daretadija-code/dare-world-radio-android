// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.ui.components

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.dareworldradio.android.R
import com.dareworldradio.android.data.remote.GitHubSubmissionClient
import com.dareworldradio.android.data.remote.StationSubmissionDraft
import com.dareworldradio.android.data.remote.StreamProbeAnalysis
import com.dareworldradio.android.data.remote.StreamProbeKind
import com.dareworldradio.android.domain.model.RadioStation
import com.dareworldradio.android.ui.accessibility.accessibleFocusRing
import com.dareworldradio.android.ui.accessibility.accessibleHeading
import com.dareworldradio.android.ui.accessibility.assertiveLiveRegion
import com.dareworldradio.android.ui.accessibility.politeLiveRegion
import com.dareworldradio.android.ui.share.ProposalEmailClientOption
import com.dareworldradio.android.ui.share.StationProposalEmailHelper
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SubmitStationDialog(
    onSubmittedAnnouncement: (String) -> Unit,
    onDismiss: () -> Unit,
    onCheckStreamAndDuplicate: ((String, String, (StreamProbeAnalysis, RadioStation?) -> Unit) -> Unit)? = null,
    onPreviewStream: ((String, String) -> Unit)? = null,
    onStopPreview: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var name by remember { mutableStateOf("") }
    var country by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf("") }
    var streamUrl by remember { mutableStateOf("") }
    var quality by remember { mutableStateOf("") }
    var selectedEmailClient by remember {
        mutableStateOf(StationProposalEmailHelper.loadPreferredOption(context))
    }

    var isBusy by remember { mutableStateOf(false) }
    var isPreviewPlaying by remember { mutableStateOf(false) }
    var checkSummary by remember { mutableStateOf<String?>(null) }
    var duplicateStation by remember { mutableStateOf<RadioStation?>(null) }
    var lastProbe by remember { mutableStateOf<StreamProbeAnalysis?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var stepSent by remember { mutableStateOf(false) }
    var sentMessage by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        onDispose {
            if (isPreviewPlaying) {
                onStopPreview?.invoke()
            }
        }
    }

    val errName = stringResource(R.string.submit_err_name)
    val errCountry = stringResource(R.string.submit_err_country)
    val errStream = stringResource(R.string.submit_err_stream_url)
    val msgChecking = stringResource(R.string.submit_msg_checking_stream)
    val msgNoDuplicate = stringResource(R.string.submit_msg_no_duplicate)
    val msgSending = stringResource(R.string.submit_msg_sending)
    val msgEmailSuccess = stringResource(R.string.submit_msg_email_success)
    val msgEmailSuccessClientTemplate = stringResource(R.string.submit_msg_email_success_client)
    val msgEmailCopiedFallback = stringResource(R.string.submit_msg_email_copied_fallback)
    val msgEmailClientNotInstalledTemplate = stringResource(R.string.submit_msg_email_client_not_installed)
    val emailChooserTitle = stringResource(R.string.submit_email_chooser_title)
    val emailClientDefaultLabel = stringResource(R.string.submit_email_client_default)
    val emailClientOutlookLabel = stringResource(R.string.submit_email_client_outlook)
    val emailClientThunderbirdLabel = stringResource(R.string.submit_email_client_thunderbird)
    val msgDirectSuccessTemplate = stringResource(R.string.submit_msg_direct_success)

    fun emailClientDisplayName(option: ProposalEmailClientOption): String = when (option) {
        ProposalEmailClientOption.MICROSOFT_OUTLOOK -> emailClientOutlookLabel
        ProposalEmailClientOption.MOZILLA_THUNDERBIRD -> emailClientThunderbirdLabel
        ProposalEmailClientOption.SYSTEM_CHOOSER -> emailClientDefaultLabel
    }
    val msgPreviewPlaying = stringResource(R.string.submit_msg_preview_playing)
    val msgPreviewStopped = stringResource(R.string.submit_msg_preview_stopped)
    val msgQualityDetectedTemplate = stringResource(R.string.submit_msg_quality_detected)
    val msgDuplicateWarningTemplate = stringResource(R.string.submit_warn_duplicate_found)

    fun buildDraft() = StationSubmissionDraft(
        name = name.trim(),
        country = country.trim(),
        city = city.trim(),
        genre = genre.trim(),
        streamUrl = streamUrl.trim(),
        streamQuality = quality.trim(),
    )

    fun runStreamCheck() {
        val url = streamUrl.trim()
        if (!GitHubSubmissionClient.isValidHttpUrl(url)) {
            statusMessage = errStream
            isError = true
            onSubmittedAnnouncement(errStream)
            return
        }
        isBusy = true
        isError = false
        statusMessage = msgChecking
        if (onCheckStreamAndDuplicate != null) {
            onCheckStreamAndDuplicate(name.trim(), url) { probe, existing ->
                isBusy = false
                lastProbe = probe
                duplicateStation = existing
                val lines = mutableListOf(localizedProbeText(context, probe))
                if (probe.isReachable && probe.detectedQualityDisplay.isNotBlank() && quality.isBlank()) {
                    quality = probe.detectedQualityDisplay
                    lines.add(msgQualityDetectedTemplate.replace("%1\$s", probe.detectedQualityDisplay))
                }
                if (existing != null) {
                    val dupMsg = msgDuplicateWarningTemplate
                        .replace("%1\$s", existing.name)
                        .replace("%2\$s", listOf(existing.city, existing.country).filter { it.isNotBlank() }.joinToString(", "))
                    lines.add(dupMsg)
                    statusMessage = dupMsg
                    isError = true
                    onSubmittedAnnouncement(dupMsg)
                } else {
                    lines.add(msgNoDuplicate)
                    statusMessage = localizedProbeText(context, probe)
                    isError = !probe.isReachable
                    onSubmittedAnnouncement(localizedProbeText(context, probe))
                }
                checkSummary = lines.joinToString("\n")
            }
        } else {
            scope.launch {
                val probe = GitHubSubmissionClient.probeStreamDetailed(url)
                isBusy = false
                lastProbe = probe
                if (probe.isReachable && probe.detectedQualityDisplay.isNotBlank() && quality.isBlank()) {
                    quality = probe.detectedQualityDisplay
                }
                checkSummary = localizedProbeText(context, probe)
                statusMessage = localizedProbeText(context, probe)
                isError = !probe.isReachable
                onSubmittedAnnouncement(localizedProbeText(context, probe))
            }
        }
    }

    AlertDialog(
        onDismissRequest = {
            if (isPreviewPlaying) {
                isPreviewPlaying = false
                onStopPreview?.invoke()
            }
            onDismiss()
        },
        modifier = Modifier.testTag("submit_station_dialog"),
        title = {
            Text(
                text = if (stepSent) {
                    stringResource(R.string.submit_station_sent_title)
                } else {
                    stringResource(R.string.submit_station_title)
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
                if (stepSent) {
                    Text(
                        text = sentMessage,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.assertiveLiveRegion(),
                    )
                } else {
                    Text(
                        text = stringResource(R.string.submit_station_intro),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it; statusMessage = null },
                        label = { Text(stringResource(R.string.submit_field_name)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("submit_station_name_input"),
                    )
                    OutlinedTextField(
                        value = country,
                        onValueChange = { country = it; statusMessage = null },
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
                        value = genre,
                        onValueChange = { genre = it },
                        label = { Text(stringResource(R.string.submit_field_genre)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = streamUrl,
                        onValueChange = {
                            streamUrl = it
                            statusMessage = null
                            lastProbe = null
                            duplicateStation = null
                        },
                        label = { Text(stringResource(R.string.submit_field_stream_url)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("submit_station_url_input"),
                    )
                    OutlinedTextField(
                        value = quality,
                        onValueChange = { quality = it },
                        label = { Text(stringResource(R.string.submit_field_quality)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Text(
                        text = stringResource(R.string.submit_field_email_client),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectableGroup()
                            .testTag("submit_email_client_group"),
                    ) {
                        val emailOptions = listOf(
                            ProposalEmailClientOption.SYSTEM_CHOOSER to emailClientDefaultLabel,
                            ProposalEmailClientOption.MICROSOFT_OUTLOOK to emailClientOutlookLabel,
                            ProposalEmailClientOption.MOZILLA_THUNDERBIRD to emailClientThunderbirdLabel,
                        )
                        emailOptions.forEach { (option, label) ->
                            val isSelected = selectedEmailClient == option
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .selectable(
                                        selected = isSelected,
                                        enabled = !isBusy,
                                        role = Role.RadioButton,
                                        onClick = {
                                            selectedEmailClient = option
                                            StationProposalEmailHelper.savePreferredOption(context, option)
                                            statusMessage = null
                                        },
                                    )
                                    .accessibleFocusRing()
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = null,
                                    enabled = !isBusy,
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(start = 8.dp),
                                )
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedButton(
                            enabled = !isBusy,
                            onClick = { runStreamCheck() },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .accessibleFocusRing(),
                        ) {
                            Text(stringResource(R.string.submit_btn_check_stream))
                        }

                        if (onPreviewStream != null) {
                            OutlinedButton(
                                enabled = !isBusy,
                                onClick = {
                                    if (isPreviewPlaying) {
                                        isPreviewPlaying = false
                                        onStopPreview?.invoke()
                                        statusMessage = msgPreviewStopped
                                        isError = false
                                        onSubmittedAnnouncement(msgPreviewStopped)
                                    } else {
                                        val url = streamUrl.trim()
                                        if (!GitHubSubmissionClient.isValidHttpUrl(url)) {
                                            statusMessage = errStream
                                            isError = true
                                            onSubmittedAnnouncement(errStream)
                                        } else {
                                            isPreviewPlaying = true
                                            onPreviewStream(url, name.trim().ifBlank { "Preview" })
                                            statusMessage = msgPreviewPlaying
                                            isError = false
                                            onSubmittedAnnouncement(msgPreviewPlaying)
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .accessibleFocusRing(),
                            ) {
                                Text(
                                    if (isPreviewPlaying) {
                                        stringResource(R.string.submit_btn_stop_preview)
                                    } else {
                                        stringResource(R.string.submit_btn_preview_audio)
                                    }
                                )
                            }
                        }
                    }

                    checkSummary?.let { summary ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = summary,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier
                                    .padding(10.dp)
                                    .politeLiveRegion(),
                            )
                        }
                    }

                    statusMessage?.let { msg ->
                        Text(
                            text = msg,
                            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.assertiveLiveRegion(),
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (stepSent) {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.dialog_confirm))
                }
            } else {
                Button(
                    enabled = !isBusy,
                    onClick = {
                        val draft = buildDraft()
                        val validation = GitHubSubmissionClient.validateDraft(draft)
                        if (!validation.isValid) {
                            val err = when (validation.errorKey) {
                                "name" -> errName
                                "country" -> errCountry
                                else -> errStream
                            }
                            statusMessage = err
                            isError = true
                            onSubmittedAnnouncement(err)
                            return@Button
                        }

                        isBusy = true
                        isError = false
                        statusMessage = msgSending
                        scope.launch {
                            val adminToken = context
                                .getSharedPreferences("dwr_admin_session_private", Context.MODE_PRIVATE)
                                .getString("verified_owner_token", "")
                                .orEmpty()
                            val res = GitHubSubmissionClient.submitProposalDirect(
                                draft = draft,
                                adminToken = adminToken,
                                platform = "Android",
                            )
                            isBusy = false
                            if (!res.success) {
                                statusMessage = res.errorDetail.ifBlank { errStream }
                                isError = true
                                onSubmittedAnnouncement(statusMessage.orEmpty())
                                return@launch
                            }

                            var usedEmailOption = selectedEmailClient
                            var copiedFallback = false
                            if (res.openedEmailClient && res.mailtoOrTrackingUrl.isNotBlank()) {
                                val launch = StationProposalEmailHelper.launchProposalEmail(
                                    context = context,
                                    option = usedEmailOption,
                                    draft = draft,
                                    chooserTitle = emailChooserTitle,
                                )
                                if (!launch.opened && launch.clientNotInstalled &&
                                    usedEmailOption != ProposalEmailClientOption.SYSTEM_CHOOSER
                                ) {
                                    // Inform user clearly and fall back to Android system email chooser
                                    val missingNotice = msgEmailClientNotInstalledTemplate
                                        .replace("%1\$s", emailClientDisplayName(usedEmailOption))
                                    onSubmittedAnnouncement(missingNotice)
                                    usedEmailOption = ProposalEmailClientOption.SYSTEM_CHOOSER
                                    val fallbackLaunch = StationProposalEmailHelper.launchProposalEmail(
                                        context = context,
                                        option = usedEmailOption,
                                        draft = draft,
                                        chooserTitle = emailChooserTitle,
                                    )
                                    if (!fallbackLaunch.opened) {
                                        copiedFallback = true
                                    }
                                } else if (!launch.opened) {
                                    copiedFallback = true
                                }
                            }
                            if (isPreviewPlaying) {
                                isPreviewPlaying = false
                                onStopPreview?.invoke()
                            }
                            sentMessage = when {
                                res.sentDirectly -> msgDirectSuccessTemplate.replace("%1\$s", res.trackingId)
                                copiedFallback -> msgEmailCopiedFallback
                                else -> msgEmailSuccessClientTemplate
                                    .replace("%1\$s", emailClientDisplayName(usedEmailOption))
                                    .ifBlank { msgEmailSuccess }
                            }
                            stepSent = true
                            onSubmittedAnnouncement(sentMessage)
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("submit_station_confirm_btn")
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.submit_station_send_btn))
                }
            }
        },
        dismissButton = {
            if (!stepSent) {
                TextButton(
                    onClick = {
                        if (isPreviewPlaying) {
                            isPreviewPlaying = false
                            onStopPreview?.invoke()
                        }
                        onDismiss()
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("submit_station_dismiss_btn")
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.dialog_cancel))
                }
            }
        },
    )
}

/** 3.8.5: stream check result in the current app language (never hardcoded Serbian). */
internal fun localizedProbeText(context: android.content.Context, probe: StreamProbeAnalysis): String = when (probe.kind) {
    StreamProbeKind.INVALID_URL -> context.getString(R.string.probe_invalid_url)
    StreamProbeKind.HTTP_ERROR -> context.getString(R.string.probe_http_error, probe.httpCode)
    StreamProbeKind.PLAYABLE -> context.getString(R.string.probe_playable, probe.detectedQualityDisplay)
    StreamProbeKind.NOT_AUDIO -> context.getString(R.string.probe_not_audio, probe.httpCode, probe.contentType.ifBlank { "?" })
    StreamProbeKind.UNREACHABLE -> context.getString(R.string.probe_unreachable, probe.errorText.ifBlank { "?" })
}
