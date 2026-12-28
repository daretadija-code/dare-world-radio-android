// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.ui.components

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.dareworldradio.android.R
import com.dareworldradio.android.data.sync.CloudSyncProvider
import com.dareworldradio.android.data.sync.CloudSyncSession
import com.dareworldradio.android.data.sync.FavoritesCloudSyncClient
import com.dareworldradio.android.ui.accessibility.accessibleFocusRing
import com.dareworldradio.android.ui.accessibility.accessibleHeading
import com.dareworldradio.android.ui.accessibility.politeLiveRegion

data class CloudSyncUiState(
    val session: CloudSyncSession? = null,
    val isBusy: Boolean = false,
    val statusMessage: String = "",
    val savedCustomServerUrl: String = "",
) {
    val isSignedIn: Boolean get() = session != null && session.token.isNotBlank()
}

@Composable
fun FavoritesCloudSyncDialog(
    syncState: CloudSyncUiState,
    autoSyncEnabled: Boolean,
    maskAccountInUi: Boolean,
    onToggleAutoSync: (Boolean) -> Unit,
    onSignInGitHubToken: (String) -> Unit,
    onSignInCustomServer: (serverUrl: String, email: String, password: String) -> Unit,
    onRegisterCustomServer: (serverUrl: String, email: String, password: String) -> Unit,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var provider by remember {
        mutableStateOf(syncState.session?.provider ?: CloudSyncProvider.GITHUB_GIST)
    }
    var tokenInput by remember { mutableStateOf("") }
    var serverUrl by remember {
        mutableStateOf(
            syncState.session?.takeIf { it.provider == CloudSyncProvider.CUSTOM_SERVER }?.serverUrl
                ?: syncState.savedCustomServerUrl
        )
    }
    var email by remember {
        mutableStateOf(
            syncState.session?.takeIf { it.provider == CloudSyncProvider.CUSTOM_SERVER }?.email.orEmpty()
        )
    }
    var password by remember { mutableStateOf("") }
    var localNote by remember { mutableStateOf("") }

    fun openBrowserUrl(url: String, openedMsg: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching {
            context.startActivity(intent)
            localNote = openedMsg
        }.onFailure { err ->
            localNote = err.localizedMessage ?: url
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.fav_sync_title),
                modifier = Modifier.accessibleHeading(),
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.fav_sync_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Text(
                    text = stringResource(R.string.fav_sync_provider_label),
                    style = MaterialTheme.typography.labelLarge,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = provider == CloudSyncProvider.GITHUB_GIST,
                        onClick = { provider = CloudSyncProvider.GITHUB_GIST },
                        label = { Text(stringResource(R.string.fav_sync_provider_github)) },
                        modifier = Modifier.heightIn(min = 48.dp).accessibleFocusRing(),
                    )
                    FilterChip(
                        selected = provider == CloudSyncProvider.CUSTOM_SERVER,
                        onClick = { provider = CloudSyncProvider.CUSTOM_SERVER },
                        label = { Text(stringResource(R.string.fav_sync_provider_custom)) },
                        modifier = Modifier.heightIn(min = 48.dp).accessibleFocusRing(),
                    )
                }

                if (provider == CloudSyncProvider.GITHUB_GIST) {
                    Text(
                        text = stringResource(R.string.fav_sync_github_guide),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = tokenInput,
                        onValueChange = { tokenInput = it },
                        label = { Text(stringResource(R.string.fav_sync_token_label)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                            if (clip.isNotBlank()) {
                                tokenInput = clip
                                localNote = context.getString(R.string.fav_sync_token_pasted)
                            } else {
                                localNote = context.getString(R.string.fav_sync_clipboard_empty)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).accessibleFocusRing(),
                    ) {
                        Text(stringResource(R.string.fav_sync_btn_paste_token))
                    }
                } else {
                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it },
                        label = { Text(stringResource(R.string.fav_sync_server_url_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text(stringResource(R.string.fav_sync_email_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(stringResource(R.string.fav_sync_password_label)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing()
                        .toggleable(
                            value = autoSyncEnabled,
                            role = Role.Switch,
                            onValueChange = onToggleAutoSync,
                        )
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.fav_sync_auto_sync_label),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                    )
                    Switch(checked = autoSyncEnabled, onCheckedChange = null)
                }

                Button(
                    onClick = {
                        if (provider == CloudSyncProvider.GITHUB_GIST) {
                            if (tokenInput.trim().isEmpty()) {
                                openBrowserUrl(
                                    FavoritesCloudSyncClient.buildSignInPageUrl(CloudSyncProvider.GITHUB_GIST),
                                    context.getString(R.string.fav_sync_signin_page_opened),
                                )
                            } else {
                                localNote = ""
                                onSignInGitHubToken(tokenInput.trim())
                                tokenInput = ""
                            }
                        } else {
                            if (email.isBlank() || password.isBlank()) {
                                openBrowserUrl(
                                    FavoritesCloudSyncClient.buildSignInPageUrl(CloudSyncProvider.CUSTOM_SERVER, serverUrl),
                                    context.getString(R.string.fav_sync_signin_page_opened),
                                )
                            } else {
                                localNote = ""
                                onSignInCustomServer(serverUrl.trim(), email.trim(), password)
                                password = ""
                            }
                        }
                    },
                    enabled = !syncState.isBusy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).accessibleFocusRing(),
                ) {
                    if (syncState.isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text(stringResource(R.string.fav_sync_btn_sign_in))
                    }
                }

                OutlinedButton(
                    onClick = {
                        openBrowserUrl(
                            FavoritesCloudSyncClient.buildSignInPageUrl(provider, serverUrl),
                            context.getString(R.string.fav_sync_signin_page_opened),
                        )
                    },
                    enabled = !syncState.isBusy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.fav_sync_btn_open_signin_browser))
                }

                OutlinedButton(
                    onClick = {
                        if (provider == CloudSyncProvider.GITHUB_GIST || email.isBlank() || password.isBlank()) {
                            openBrowserUrl(
                                FavoritesCloudSyncClient.buildCreateAccountPageUrl(provider, serverUrl),
                                context.getString(R.string.fav_sync_register_page_opened),
                            )
                        } else {
                            localNote = ""
                            onRegisterCustomServer(serverUrl.trim(), email.trim(), password)
                            password = ""
                        }
                    },
                    enabled = !syncState.isBusy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.fav_sync_btn_create_account))
                }

                Button(
                    onClick = {
                        localNote = ""
                        onSyncNow()
                    },
                    enabled = syncState.isSignedIn && !syncState.isBusy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.fav_sync_btn_sync_now))
                }

                if (syncState.isSignedIn) {
                    OutlinedButton(
                        onClick = {
                            localNote = ""
                            onSignOut()
                        },
                        enabled = !syncState.isBusy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).accessibleFocusRing(),
                    ) {
                        Text(stringResource(R.string.fav_sync_btn_sign_out))
                    }
                }

                val session = syncState.session
                val statusToShow = when {
                    localNote.isNotBlank() -> localNote
                    syncState.statusMessage.isNotBlank() -> syncState.statusMessage
                    session != null -> {
                        val acct = if (maskAccountInUi) maskAccountLabel(session.displayAccount) else session.displayAccount
                        val last = session.lastSyncedUtc.ifBlank { stringResource(R.string.fav_sync_never) }
                        stringResource(R.string.fav_sync_status_signed_in, acct, last)
                    }
                    else -> stringResource(R.string.fav_sync_status_signed_out)
                }

                Text(
                    text = statusToShow,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.politeLiveRegion(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp).accessibleFocusRing(),
            ) {
                Text(stringResource(R.string.action_close))
            }
        },
    )
}

private fun maskAccountLabel(value: String): String {
    if (value.length <= 3) return "***"
    val at = value.indexOf('@')
    if (at > 1) return "${value.first()}***${value.substring(at)}"
    return "${value.take(2)}***"
}
