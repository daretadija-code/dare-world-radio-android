// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.dareworldradio.android.BuildConfig
import com.dareworldradio.android.R
import com.dareworldradio.android.data.remote.ArchivedStationEntry
import com.dareworldradio.android.data.remote.GitHubStationSubmission
import com.dareworldradio.android.data.remote.GitHubSubmissionClient
import com.dareworldradio.android.data.remote.ProblemReportAuditEntry
import com.dareworldradio.android.data.remote.ProblemReportStatus
import com.dareworldradio.android.data.remote.StationProblemReportClient
import com.dareworldradio.android.data.remote.StationProblemReportDraft
import com.dareworldradio.android.data.remote.StationProblemReportItem
import com.dareworldradio.android.data.remote.StationProblemType
import com.dareworldradio.android.data.remote.StationSubmissionDraft
import com.dareworldradio.android.domain.model.RadioStation
import com.dareworldradio.android.ui.accessibility.accessibleFocusRing
import com.dareworldradio.android.ui.accessibility.accessibleHeading
import kotlinx.coroutines.launch

private const val ADMIN_PREFS = "dwr_admin_session_private"
private const val KEY_ADMIN_TOKEN = "verified_owner_token"

@Composable
fun problemTypeLabel(type: StationProblemType): String = when (type) {
    StationProblemType.DUPLICATE -> stringResource(R.string.rep_type_duplicate)
    StationProblemType.BROKEN -> stringResource(R.string.rep_type_broken)
    StationProblemType.OFFLINE -> stringResource(R.string.rep_type_offline)
    StationProblemType.WRONG_NAME -> stringResource(R.string.rep_type_wrong_name)
    StationProblemType.WRONG_CITY -> stringResource(R.string.rep_type_wrong_city)
    StationProblemType.WRONG_COUNTRY -> stringResource(R.string.rep_type_wrong_country)
    StationProblemType.WRONG_URL -> stringResource(R.string.rep_type_wrong_url)
    StationProblemType.OTHER -> stringResource(R.string.rep_type_other)
}

@Composable
fun ReportStationProblemDialog(
    station: RadioStation,
    onDismiss: () -> Unit,
    onAnnounce: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedType by remember(station.stationUuid) { mutableStateOf(StationProblemType.BROKEN) }
    var proposedName by remember(station.stationUuid) { mutableStateOf("") }
    var proposedCity by remember(station.stationUuid) { mutableStateOf("") }
    var proposedCountry by remember(station.stationUuid) { mutableStateOf("") }
    var proposedUrl by remember(station.stationUuid) { mutableStateOf("") }
    var description by remember(station.stationUuid) { mutableStateOf("") }
    var statusMessage by remember(station.stationUuid) { mutableStateOf("") }
    var isSubmitting by remember(station.stationUuid) { mutableStateOf(false) }

    val errStationReq = stringResource(R.string.rep_err_station_required)
    val errInvalidUrl = stringResource(R.string.rep_err_invalid_url)
    val errProposedOrDesc = stringResource(R.string.rep_err_proposed_or_desc)
    val errDescReq = stringResource(R.string.rep_err_desc_required)
    val errNoInternet = stringResource(R.string.rep_err_no_internet_or_server)
    val errFailed = stringResource(R.string.rep_err_submit_failed)
    val msgSubmitting = stringResource(R.string.rep_msg_submitting)
    val msgDirect = stringResource(R.string.rep_msg_submitted_direct)
    val msgFormOpened = stringResource(R.string.rep_msg_form_opened)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.rep_dialog_title),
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
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(text = station.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = listOf(station.city, station.country).filter { it.isNotBlank() }.joinToString(", "),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.rep_label_problem_type),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.accessibleHeading(),
                )

                StationProblemType.entries.forEach { type ->
                    val label = problemTypeLabel(type)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .accessibleFocusRing()
                            .selectable(
                                selected = selectedType == type,
                                role = Role.RadioButton,
                                onClick = { selectedType = type },
                            )
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selectedType == type, onClick = null)
                        Text(text = label, modifier = Modifier.padding(start = 8.dp))
                    }
                }

                HorizontalDivider()
                Text(
                    text = stringResource(R.string.rep_heading_proposed),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.accessibleHeading(),
                )

                OutlinedTextField(
                    value = proposedName,
                    onValueChange = { proposedName = it },
                    label = { Text(stringResource(R.string.rep_label_proposed_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = proposedCity,
                    onValueChange = { proposedCity = it },
                    label = { Text(stringResource(R.string.rep_label_proposed_city)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = proposedCountry,
                    onValueChange = { proposedCountry = it },
                    label = { Text(stringResource(R.string.rep_label_proposed_country)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = proposedUrl,
                    onValueChange = { proposedUrl = it },
                    label = { Text(stringResource(R.string.rep_label_proposed_url)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(R.string.rep_label_description)) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = stringResource(R.string.rep_moderation_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (statusMessage.isNotBlank()) {
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting,
                onClick = {
                    val draft = StationProblemReportDraft(
                        stationUuid = station.stationUuid,
                        stationName = station.name,
                        currentCountry = station.country,
                        currentCity = station.city,
                        currentStreamUrl = station.effectiveStreamUrl,
                        problemType = selectedType,
                        proposedName = proposedName,
                        proposedCity = proposedCity,
                        proposedCountry = proposedCountry,
                        proposedStreamUrl = proposedUrl,
                        description = description,
                        platform = "Android (${BuildConfig.VERSION_NAME})",
                    )
                    isSubmitting = true
                    statusMessage = msgSubmitting
                    scope.launch {
                        val savedToken = context.getSharedPreferences(ADMIN_PREFS, Context.MODE_PRIVATE)
                            .getString(KEY_ADMIN_TOKEN, "").orEmpty()
                        val res = StationProblemReportClient.submitReport(
                            draft = draft,
                            authenticatedAdminToken = savedToken,
                        )
                        isSubmitting = false
                        if (!res.success) {
                            val err = when (res.messageKey) {
                                "station_required" -> errStationReq
                                "invalid_stream_url", "not_audio_stream" -> errInvalidUrl
                                "proposed_or_desc_required" -> errProposedOrDesc
                                "desc_required" -> errDescReq
                                "no_internet_or_server" -> errNoInternet
                                else -> errFailed
                            }
                            statusMessage = err
                            onAnnounce(err)
                        } else if (res.openedBrowserForm && res.url.isNotBlank()) {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(res.url)))
                            }.onSuccess {
                                statusMessage = msgFormOpened
                                onAnnounce(msgFormOpened)
                            }.onFailure {
                                statusMessage = errFailed
                                onAnnounce(errFailed)
                            }
                        } else {
                            val ok = if (res.reportId.isNotBlank()) "$msgDirect (${res.reportId})" else msgDirect
                            statusMessage = ok
                            onAnnounce(ok)
                        }
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.rep_btn_submit))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.update_action_close))
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminReportsDialog(
    onDismiss: () -> Unit,
    onAnnounce: (String) -> Unit,
    onAdminAuthChanged: () -> Unit = {},
    onLocalCatalogChanged: (RadioStation?, String?) -> Unit = { _, _ -> },
    onPreviewStream: ((String, String) -> Unit)? = null,
    onStopPreview: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember(context) { context.getSharedPreferences(ADMIN_PREFS, Context.MODE_PRIVATE) }

    var tokenInput by remember { mutableStateOf("") }
    var verifiedToken by remember { mutableStateOf("") }
    var verifiedLogin by remember { mutableStateOf("") }

    var activeTab by remember { mutableStateOf(0) } // 0 = submissions, 1 = reports, 2 = archived, 3 = audit
    var submissions by remember { mutableStateOf<List<GitHubStationSubmission>>(emptyList()) }
    var selectedSubmission by remember { mutableStateOf<GitHubStationSubmission?>(null) }
    var subEditName by remember { mutableStateOf("") }
    var subEditCountry by remember { mutableStateOf("") }
    var subEditCity by remember { mutableStateOf("") }
    var subEditGenre by remember { mutableStateOf("") }
    var subEditQuality by remember { mutableStateOf("") }
    var subEditUrl by remember { mutableStateOf("") }
    var subAdminNote by remember { mutableStateOf("") }

    var reports by remember { mutableStateOf<List<StationProblemReportItem>>(emptyList()) }
    var archivedStations by remember { mutableStateOf<List<ArchivedStationEntry>>(emptyList()) }
    var auditEntries by remember { mutableStateOf<List<ProblemReportAuditEntry>>(emptyList()) }
    var selectedReport by remember { mutableStateOf<StationProblemReportItem?>(null) }
    var editName by remember { mutableStateOf("") }
    var editCity by remember { mutableStateOf("") }
    var editCountry by remember { mutableStateOf("") }
    var editUrl by remember { mutableStateOf("") }
    var adminNote by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf("") }

    val msgReadOnly = stringResource(R.string.admin_status_read_only)
    val msgAuthFail = stringResource(R.string.admin_err_auth_failed)
    val msgLoading = stringResource(R.string.admin_msg_loading)

    suspend fun reloadAll() {
        statusText = msgLoading
        GitHubSubmissionClient.fetchSubmissions()
            .onSuccess { submissions = it }
        StationProblemReportClient.fetchReports(verifiedToken)
            .onSuccess { reports = it }
            .onFailure { statusText = it.message.orEmpty() }
        StationProblemReportClient.fetchArchivedStations(verifiedToken)
            .onSuccess { archivedStations = it }
        StationProblemReportClient.fetchAuditHistory()
            .onSuccess { auditEntries = it }
        statusText = "${submissions.size} / ${reports.size} / ${archivedStations.size}"
    }

    LaunchedEffect(Unit) {
        val saved = prefs.getString(KEY_ADMIN_TOKEN, "").orEmpty()
        if (saved.isNotBlank()) {
            val auth = StationProblemReportClient.authenticateAdmin(saved)
            if (auth.isAuthenticated) {
                verifiedToken = saved
                verifiedLogin = auth.adminLogin
            } else {
                prefs.edit().remove(KEY_ADMIN_TOKEN).apply()
            }
            onAdminAuthChanged()
        }
        reloadAll()
    }

    AlertDialog(
        onDismissRequest = {
            onStopPreview?.invoke()
            onDismiss()
        },
        title = {
            Text(
                text = stringResource(R.string.admin_reports_title),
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
                val isAdmin = verifiedLogin.isNotBlank() && verifiedToken.isNotBlank()
                Text(
                    text = if (isAdmin) stringResource(R.string.admin_status_authenticated, verifiedLogin) else msgReadOnly,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isAdmin) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (!isAdmin) {
                    OutlinedTextField(
                        value = tokenInput,
                        onValueChange = { tokenInput = it },
                        label = { Text(stringResource(R.string.admin_token_hint)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            val entered = tokenInput.trim()
                            scope.launch {
                                val res = StationProblemReportClient.authenticateAdmin(entered)
                                tokenInput = ""
                                if (res.isAuthenticated) {
                                    verifiedToken = entered
                                    verifiedLogin = res.adminLogin
                                    prefs.edit().putString(KEY_ADMIN_TOKEN, entered).apply()
                                    statusText = res.adminLogin
                                    onAnnounce(res.adminLogin)
                                    onAdminAuthChanged()
                                    reloadAll()
                                } else {
                                    statusText = res.errorDetail.ifBlank { msgAuthFail }
                                    onAnnounce(statusText)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.admin_btn_sign_in))
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            verifiedToken = ""
                            verifiedLogin = ""
                            prefs.edit().remove(KEY_ADMIN_TOKEN).apply()
                            statusText = msgReadOnly
                            onAnnounce(msgReadOnly)
                            onAdminAuthChanged()
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.admin_btn_sign_out))
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = activeTab == 0,
                        onClick = { activeTab = 0 },
                        label = { Text(stringResource(R.string.admin_tab_submissions)) },
                    )
                    FilterChip(
                        selected = activeTab == 1,
                        onClick = { activeTab = 1 },
                        label = { Text(stringResource(R.string.admin_tab_reports)) },
                    )
                    FilterChip(
                        selected = activeTab == 2,
                        onClick = { activeTab = 2 },
                        label = { Text(stringResource(R.string.admin_tab_archived)) },
                    )
                    FilterChip(
                        selected = activeTab == 3,
                        onClick = { activeTab = 3 },
                        label = { Text(stringResource(R.string.admin_tab_audit_history)) },
                    )
                }

                when (activeTab) {
                    0 -> {
                        submissions.forEach { s ->
                            Card(
                                onClick = {
                                    selectedSubmission = s
                                    subEditName = s.stationName
                                    subEditCountry = s.country
                                    subEditCity = s.city
                                    subEditGenre = s.genre
                                    subEditQuality = s.streamQuality
                                    subEditUrl = s.streamUrl
                                    subAdminNote = ""
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("#${s.issueNumber} • ${s.stationName} (${s.status.name})", style = MaterialTheme.typography.titleSmall)
                                    Text(listOf(s.city, s.country, s.genre).filter { it.isNotBlank() }.joinToString(" • "), style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }

                        val selSub = selectedSubmission
                        if (selSub != null) {
                            HorizontalDivider()
                            Text("#${selSub.issueNumber}: ${selSub.stationName}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.accessibleHeading())
                            if (onPreviewStream != null && subEditUrl.isNotBlank()) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { onPreviewStream(subEditUrl, subEditName) }) {
                                        Text(stringResource(R.string.submit_btn_preview_audio))
                                    }
                                    OutlinedButton(onClick = { onStopPreview?.invoke() }) {
                                        Text(stringResource(R.string.submit_btn_stop_preview))
                                    }
                                }
                            }
                            if (isAdmin) {
                                OutlinedTextField(value = subEditName, onValueChange = { subEditName = it }, label = { Text(stringResource(R.string.submit_field_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = subEditCountry, onValueChange = { subEditCountry = it }, label = { Text(stringResource(R.string.submit_field_country)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = subEditCity, onValueChange = { subEditCity = it }, label = { Text(stringResource(R.string.submit_field_city)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = subEditGenre, onValueChange = { subEditGenre = it }, label = { Text(stringResource(R.string.submit_field_genre)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = subEditQuality, onValueChange = { subEditQuality = it }, label = { Text(stringResource(R.string.submit_field_quality)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = subEditUrl, onValueChange = { subEditUrl = it }, label = { Text(stringResource(R.string.submit_field_stream_url)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = subAdminNote, onValueChange = { subAdminNote = it }, label = { Text(stringResource(R.string.admin_label_note)) }, singleLine = true, modifier = Modifier.fillMaxWidth())

                                fun runSubDecision(act: String) {
                                    val draft = StationSubmissionDraft(
                                        name = subEditName,
                                        country = subEditCountry,
                                        city = subEditCity,
                                        genre = subEditGenre,
                                        streamQuality = subEditQuality,
                                        streamUrl = subEditUrl,
                                    )
                                    scope.launch {
                                        val res = StationProblemReportClient.processStationSubmissionDecision(
                                            submission = selSub,
                                            action = act,
                                            verifiedAdminToken = verifiedToken,
                                            verifiedAdminLogin = verifiedLogin,
                                            editedDraft = if (act == "edit" || act == "approve") draft else null,
                                            adminNote = subAdminNote,
                                        )
                                        statusText = res.localizedMessage(context)
                                        onAnnounce(res.localizedMessage(context))
                                        if (res.success) {
                                            if (act == "approve") {
                                                val (codec, br) = GitHubSubmissionClient.parseQualityString(draft.streamQuality)
                                                onLocalCatalogChanged(
                                                    RadioStation(
                                                        stationUuid = "dwr-gh-${selSub.issueNumber}",
                                                        name = draft.name.trim(),
                                                        streamUrl = draft.streamUrl.trim(),
                                                        resolvedUrl = draft.streamUrl.trim(),
                                                        country = draft.country.trim(),
                                                        city = draft.city.trim(),
                                                        tags = draft.genre.trim(),
                                                        codec = codec,
                                                        bitrate = br,
                                                        votes = 150,
                                                        isHls = draft.streamUrl.contains(".m3u8", ignoreCase = true),
                                                        source = "github-issue-${selSub.issueNumber}",
                                                    ),
                                                    null,
                                                )
                                            }
                                            reloadAll()
                                        }
                                    }
                                }

                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(onClick = { runSubDecision("edit") }) { Text(stringResource(R.string.admin_btn_save_edit)) }
                                    Button(onClick = { runSubDecision("approve") }) { Text(stringResource(R.string.admin_btn_approve_station)) }
                                    OutlinedButton(onClick = { runSubDecision("reject") }) { Text(stringResource(R.string.admin_btn_reject)) }
                                    OutlinedButton(onClick = { runSubDecision("delete") }) { Text(stringResource(R.string.admin_btn_delete_duplicate)) }
                                }
                            }
                        }
                    }

                    1 -> {
                        reports.forEach { r ->
                            Card(
                                onClick = {
                                    selectedReport = r
                                    editName = r.proposedName.ifBlank { r.stationName }
                                    editCity = r.proposedCity.ifBlank { r.currentCity }
                                    editCountry = r.proposedCountry.ifBlank { r.currentCountry }
                                    editUrl = r.proposedStreamUrl.ifBlank { r.currentStreamUrl }
                                    adminNote = ""
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("${r.reportId} • ${r.stationName} (${r.status.name})", style = MaterialTheme.typography.titleSmall)
                                    Text("${problemTypeLabel(r.problemType)} • ${r.createdAtUtc}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }

                        val sel = selectedReport
                        if (sel != null) {
                            HorizontalDivider()
                            Text("${sel.reportId}: ${sel.stationName}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.accessibleHeading())
                            if (sel.description.isNotBlank()) {
                                Text(sel.description, style = MaterialTheme.typography.bodySmall)
                            }
                            if (isAdmin) {
                                OutlinedTextField(value = editName, onValueChange = { editName = it }, label = { Text(stringResource(R.string.rep_label_proposed_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = editCity, onValueChange = { editCity = it }, label = { Text(stringResource(R.string.rep_label_proposed_city)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = editCountry, onValueChange = { editCountry = it }, label = { Text(stringResource(R.string.rep_label_proposed_country)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = editUrl, onValueChange = { editUrl = it }, label = { Text(stringResource(R.string.rep_label_proposed_url)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = adminNote, onValueChange = { adminNote = it }, label = { Text(stringResource(R.string.admin_label_note)) }, singleLine = true, modifier = Modifier.fillMaxWidth())

                                fun runDecision(act: String) {
                                    val edited = if (act == "edit" || act == "approved") {
                                        StationProblemReportDraft(
                                            stationUuid = sel.stationUuid,
                                            stationName = sel.stationName,
                                            currentCountry = sel.currentCountry,
                                            currentCity = sel.currentCity,
                                            currentStreamUrl = sel.currentStreamUrl,
                                            problemType = sel.problemType,
                                            proposedName = editName,
                                            proposedCity = editCity,
                                            proposedCountry = editCountry,
                                            proposedStreamUrl = editUrl,
                                            description = sel.description,
                                            platform = sel.platform,
                                        )
                                    } else null
                                    scope.launch {
                                        val res = StationProblemReportClient.processAdminDecision(
                                            report = sel,
                                            action = act,
                                            verifiedAdminToken = verifiedToken,
                                            verifiedAdminLogin = verifiedLogin,
                                            editedProposal = edited,
                                            adminNote = adminNote,
                                        )
                                        statusText = res.localizedMessage(context)
                                        onAnnounce(res.localizedMessage(context))
                                        if (res.success) reloadAll()
                                    }
                                }

                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(onClick = { runDecision("edit") }) { Text(stringResource(R.string.admin_btn_save_edit)) }
                                    Button(onClick = { runDecision("approved") }) { Text(stringResource(R.string.admin_btn_approve)) }
                                    OutlinedButton(onClick = { runDecision("rejected") }) { Text(stringResource(R.string.admin_btn_reject)) }
                                    OutlinedButton(onClick = { runDecision("resolved") }) { Text(stringResource(R.string.admin_btn_resolve)) }
                                }
                            }
                        }
                    }

                    2 -> {
                        archivedStations.forEach { arch ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("${arch.name} (${listOf(arch.city, arch.country).filter { it.isNotBlank() }.joinToString(", ")})", style = MaterialTheme.typography.titleSmall)
                                    Text("${arch.deletedBy} • ${arch.deletedAtUtc}", style = MaterialTheme.typography.labelSmall)
                                    if (arch.reason.isNotBlank()) {
                                        Text(arch.reason, style = MaterialTheme.typography.bodySmall)
                                    }
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (onPreviewStream != null && arch.urlResolved.isNotBlank()) {
                                            OutlinedButton(onClick = { onPreviewStream(arch.urlResolved, arch.name) }) {
                                                Text(stringResource(R.string.submit_btn_preview_audio))
                                            }
                                        }
                                        if (isAdmin) {
                                            Button(
                                                onClick = {
                                                    scope.launch {
                                                        val res = StationProblemReportClient.restoreArchivedStationToSharedCatalog(
                                                            archived = arch,
                                                            verifiedAdminToken = verifiedToken,
                                                            verifiedAdminLogin = verifiedLogin,
                                                        )
                                                        statusText = res.localizedMessage(context)
                                                        onAnnounce(res.localizedMessage(context))
                                                        if (res.success) {
                                                            onLocalCatalogChanged(arch.toRadioStation(), null)
                                                            reloadAll()
                                                        }
                                                    }
                                                },
                                                modifier = Modifier.heightIn(min = 48.dp),
                                            ) {
                                                Text(stringResource(R.string.admin_btn_restore_station))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        auditEntries.forEach { a ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("${a.reportId} • ${a.action.uppercase()} • ${a.stationName}", style = MaterialTheme.typography.titleSmall)
                                    Text("${a.processedBy} • ${a.processedAtUtc}", style = MaterialTheme.typography.labelSmall)
                                    Text(a.summary, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }

                if (statusText.isNotBlank()) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onStopPreview?.invoke()
                    onDismiss()
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.update_action_close))
            }
        },
    )
}
