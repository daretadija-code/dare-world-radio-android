// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.ui.share

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.dareworldradio.android.data.remote.GitHubSubmissionClient
import com.dareworldradio.android.data.remote.StationProblemReportClient
import com.dareworldradio.android.data.remote.StationSubmissionDraft

enum class ProposalEmailClientOption(val prefKey: String) {
    SYSTEM_CHOOSER("system_chooser"),
    MICROSOFT_OUTLOOK("microsoft_outlook"),
    MOZILLA_THUNDERBIRD("mozilla_thunderbird");

    companion object {
        fun fromPrefKey(raw: String?): ProposalEmailClientOption =
            entries.firstOrNull { it.prefKey.equals(raw?.trim(), ignoreCase = true) }
                ?: SYSTEM_CHOOSER
    }
}

data class ProposalEmailLaunchResult(
    val opened: Boolean,
    val clientNotInstalled: Boolean = false,
    val copiedToClipboard: Boolean = false,
    val resolvedPackage: String = "",
)

/**
 * Reliable email client selection & launcher for submitting new radio station proposals on Android.
 * Supports:
 * - System email chooser (ACTION_SENDTO mailto: wrapped in Intent.createChooser so the user can pick any mail app)
 * - Direct launch into Microsoft Outlook (com.microsoft.office.outlook)
 * - Direct launch into Mozilla Thunderbird (net.thunderbird.android / com.fsck.k9)
 * - Safe clipboard fallback when no email app is available on the device.
 */
object StationProposalEmailHelper {

    private const val PREFS_NAME = "dwr_station_submission_prefs"
    private const val KEY_PREFERRED_EMAIL_CLIENT = "preferred_proposal_email_client"

    const val OUTLOOK_PACKAGE = "com.microsoft.office.outlook"
    const val THUNDERBIRD_PACKAGE = "net.thunderbird.android"
    const val K9_THUNDERBIRD_LEGACY_PACKAGE = "com.fsck.k9"

    fun candidatePackages(option: ProposalEmailClientOption): List<String> = when (option) {
        ProposalEmailClientOption.MICROSOFT_OUTLOOK -> listOf(OUTLOOK_PACKAGE)
        ProposalEmailClientOption.MOZILLA_THUNDERBIRD -> listOf(THUNDERBIRD_PACKAGE, K9_THUNDERBIRD_LEGACY_PACKAGE)
        ProposalEmailClientOption.SYSTEM_CHOOSER -> emptyList()
    }

    fun buildProposalSubject(draft: StationSubmissionDraft): String =
        "[Dare World Radio] Predlog nove radio-stanice: ${draft.name.trim()}"

    fun buildProposalBody(draft: StationSubmissionDraft, platform: String = "Android"): String =
        listOf(
            "Predlog nove radio-stanice za zajednički katalog Dare World Radio:",
            "",
            "Naziv radio-stanice: ${draft.name.trim()}",
            "Država: ${draft.country.trim()}",
            "Grad: ${draft.city.trim()}",
            "Žanrovi: ${draft.genre.trim()}",
            "Link radio-strima: ${draft.streamUrl.trim()}",
            "Kvalitet strima: ${draft.streamQuality.trim().ifEmpty { "Nepoznato" }}",
            "Platforma: ${platform.trim().ifEmpty { "Android" }}",
        ).joinToString("\n")

    fun loadPreferredOption(context: Context): ProposalEmailClientOption {
        val raw = runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_PREFERRED_EMAIL_CLIENT, ProposalEmailClientOption.SYSTEM_CHOOSER.prefKey)
        }.getOrNull()
        return ProposalEmailClientOption.fromPrefKey(raw)
    }

    fun savePreferredOption(context: Context, option: ProposalEmailClientOption) {
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_PREFERRED_EMAIL_CLIENT, option.prefKey)
                .apply()
        }
    }

    fun launchProposalEmail(
        context: Context,
        option: ProposalEmailClientOption,
        draft: StationSubmissionDraft,
        chooserTitle: String,
    ): ProposalEmailLaunchResult {
        val subject = buildProposalSubject(draft)
        val body = buildProposalBody(draft, platform = "Android")
        val mailtoUrl = GitHubSubmissionClient.buildZeroGitHubMailtoUrl(draft, platform = "Android")

        fun buildSendToIntent(): Intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:")
            putExtra(Intent.EXTRA_EMAIL, arrayOf(StationProblemReportClient.ADMIN_EMAIL))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        // Direct package launch for Microsoft Outlook or Mozilla Thunderbird
        val targetPackages = candidatePackages(option)
        if (targetPackages.isNotEmpty()) {
            val pm = context.packageManager
            for (pkg in targetPackages) {
                val directIntent = buildSendToIntent().setPackage(pkg)
                val canHandle = runCatching { directIntent.resolveActivity(pm) != null }.getOrDefault(false)
                if (canHandle) {
                    val launched = runCatching {
                        context.startActivity(directIntent)
                        true
                    }.getOrDefault(false)
                    if (launched) {
                        return ProposalEmailLaunchResult(opened = true, resolvedPackage = pkg)
                    }
                }
            }
            return ProposalEmailLaunchResult(opened = false, clientNotInstalled = true)
        }

        // Default: open Android system email client chooser
        val sendToIntent = buildSendToIntent()
        val openedChooser = runCatching {
            val chooser = Intent.createChooser(sendToIntent, chooserTitle)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
        if (openedChooser) {
            return ProposalEmailLaunchResult(opened = true)
        }

        // Secondary fallback: ACTION_VIEW mailto URI chooser
        val openedViewFallback = runCatching {
            val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(mailtoUrl))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(Intent.createChooser(viewIntent, chooserTitle).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
        if (openedViewFallback) {
            return ProposalEmailLaunchResult(opened = true)
        }

        // Last-resort fallback: copy proposal details to clipboard so the user never loses data
        val copied = runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("Dare World Radio Station Proposal", body))
            cm != null
        }.getOrDefault(false)
        return ProposalEmailLaunchResult(opened = false, copiedToClipboard = copied)
    }
}
