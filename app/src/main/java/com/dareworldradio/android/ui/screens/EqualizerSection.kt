// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.dareworldradio.android.R
import com.dareworldradio.android.domain.model.AppSettings
import com.dareworldradio.android.domain.model.AudioOutputMode
import com.dareworldradio.android.domain.model.CustomEqualizerProfile
import com.dareworldradio.android.domain.model.EqualizerPreset
import com.dareworldradio.android.player.AudioEffectsController
import com.dareworldradio.android.ui.accessibility.accessibleFocusRing
import com.dareworldradio.android.ui.accessibility.accessibleHeading
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Full 10-band Equalizer & Audio Effects section for Android 3.1.0.
 * Designed for effortless TalkBack navigation: every slider includes explicit
 * frequency + live dB value semantics PLUS 48dp -1 dB / +1 dB stepper buttons.
 */
@Composable
fun EqualizerSection(
    settings: AppSettings,
    onToggleEqualizer: (Boolean) -> Unit,
    onSelectEqualizerPreset: (EqualizerPreset) -> Unit,
    onChangeEqualizerBand: (Int, Float) -> Unit,
    onChangePreamp: (Float) -> Unit,
    onChangeBass: (Float) -> Unit,
    onChangeMid: (Float) -> Unit,
    onChangeTreble: (Float) -> Unit,
    onToggleBassBoost: (Boolean) -> Unit,
    onChangeBassBoostStrength: (Int) -> Unit,
    onToggleVirtualSurround: (Boolean) -> Unit,
    onChangeVirtualSurroundStrength: (Int) -> Unit,
    onToggleLoudness: (Boolean) -> Unit,
    onChangeLoudnessStrength: (Int) -> Unit,
    onChangeBalance: (Int) -> Unit,
    onSelectOutputMode: (AudioOutputMode) -> Unit,
    onSaveCustomProfile: (String) -> Unit,
    onLoadCustomProfile: (CustomEqualizerProfile) -> Unit,
    onDeleteCustomProfile: (String) -> Unit,
    onResetDefaults: () -> Unit,
) {
    val capabilities by AudioEffectsController.capabilities.collectAsState()
    val stateOn = stringResource(R.string.state_on)
    val stateOff = stringResource(R.string.state_off)
    val selectedState = stringResource(R.string.state_selected)
    val notSelectedState = stringResource(R.string.state_not_selected)

    var newProfileName by rememberSaveable { mutableStateOf("") }

    val activeBands = if (settings.equalizerPreset == EqualizerPreset.CUSTOM) {
        CustomEqualizerProfile.ensureTenBands(settings.equalizerCustomBandsDb)
    } else {
        settings.equalizerPreset.bandsDb
    }

    // 1. Master Enable Toggle + Non-color-only Status Badge + Reset Defaults
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .testTag("eq_master_enable_switch")
                    .accessibleFocusRing()
                    .toggleable(
                        value = settings.equalizerEnabled,
                        role = Role.Switch,
                        onValueChange = onToggleEqualizer,
                    )
                    .semantics(mergeDescendants = true) {
                        stateDescription = if (settings.equalizerEnabled) stateOn else stateOff
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.eq_enable),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = if (settings.equalizerEnabled) {
                            stringResource(R.string.eq_status_active_badge)
                        } else {
                            stringResource(R.string.eq_status_inactive_badge)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = settings.equalizerEnabled, onCheckedChange = null)
            }

            if (!capabilities.supportsTenBandEq) {
                Text(
                    text = stringResource(R.string.eq_capability_fallback_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            val resetA11y = stringResource(R.string.eq_reset_defaults_a11y)
            OutlinedButton(
                onClick = onResetDefaults,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("eq_reset_defaults_btn")
                    .accessibleFocusRing()
                    .semantics { contentDescription = resetA11y },
            ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                Text(stringResource(R.string.eq_reset_defaults))
            }
        }
    }

    // 2. Built-in 18 Presets
    Text(
        text = stringResource(R.string.eq_presets_section_title),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.accessibleHeading(),
    )
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(EqualizerPreset.BUILT_IN, key = { it.name }) { preset ->
            val label = localizedPresetLabel(preset)
            val isSelected = settings.equalizerPreset == preset && settings.activeCustomEqProfileName.isBlank()
            FilterChip(
                selected = isSelected,
                onClick = { onSelectEqualizerPreset(preset) },
                label = { Text(label) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("eq_preset_${preset.name.lowercase()}")
                    .accessibleFocusRing()
                    .semantics {
                        stateDescription = if (isSelected) selectedState else notSelectedState
                    },
            )
        }
    }

    // 3. My Saved Custom Equalizer Profiles (Multiple Named Profiles)
    HorizontalDivider()
    Text(
        text = stringResource(R.string.eq_custom_profiles_title),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.accessibleHeading(),
    )
    if (settings.customEqProfiles.isEmpty()) {
        Text(
            text = stringResource(R.string.eq_custom_profiles_empty),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            settings.customEqProfiles.forEach { profile ->
                val isProfileActive = settings.activeCustomEqProfileName.equals(profile.name, ignoreCase = true)
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = profile.name, style = MaterialTheme.typography.titleSmall)
                            if (isProfileActive) {
                                Text(
                                    text = stringResource(R.string.eq_status_active_badge),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = { onLoadCustomProfile(profile) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .accessibleFocusRing(),
                        ) {
                            Text(stringResource(R.string.eq_btn_load_profile))
                        }
                        IconButton(
                            onClick = { onDeleteCustomProfile(profile.name) },
                            modifier = Modifier
                                .size(48.dp)
                                .accessibleFocusRing(),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = stringResource(R.string.eq_btn_delete_profile_desc, profile.name),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }

    OutlinedTextField(
        value = newProfileName,
        onValueChange = { newProfileName = it.take(40) },
        label = { Text(stringResource(R.string.eq_new_profile_name_label)) },
        placeholder = { Text(stringResource(R.string.eq_new_profile_name_hint)) },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("eq_custom_profile_name_input"),
    )
    Button(
        onClick = {
            val clean = newProfileName.trim()
            if (clean.isNotEmpty()) {
                onSaveCustomProfile(clean)
                newProfileName = ""
            }
        },
        enabled = newProfileName.trim().isNotEmpty(),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("eq_save_profile_btn")
            .accessibleFocusRing(),
    ) {
        Text(stringResource(R.string.eq_btn_save_profile))
    }

    // 4. Preamp & Quick Tone (Bass / Mid / Treble)
    HorizontalDivider()
    Text(
        text = stringResource(R.string.eq_tone_section_title),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.accessibleHeading(),
    )
    AccessibleDbSliderRow(
        label = stringResource(R.string.eq_preamp_label),
        valueDb = settings.equalizerPreampDb,
        onValueChange = onChangePreamp,
    )
    AccessibleDbSliderRow(
        label = stringResource(R.string.eq_bass_label),
        valueDb = settings.equalizerBassDb,
        onValueChange = onChangeBass,
    )
    AccessibleDbSliderRow(
        label = stringResource(R.string.eq_mid_label),
        valueDb = settings.equalizerMidDb,
        onValueChange = onChangeMid,
    )
    AccessibleDbSliderRow(
        label = stringResource(R.string.eq_treble_label),
        valueDb = settings.equalizerTrebleDb,
        onValueChange = onChangeTreble,
    )

    // 5. 10-Band Frequency Sliders (31 Hz .. 16 kHz)
    HorizontalDivider()
    Text(
        text = stringResource(R.string.eq_bands_section_title),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.accessibleHeading(),
    )
    EqualizerPreset.BAND_LABELS.forEachIndexed { idx, freqLabel ->
        val bandVal = activeBands.getOrElse(idx) { 0f }
        AccessibleDbSliderRow(
            label = freqLabel,
            valueDb = bandVal,
            onValueChange = { newDb -> onChangeEqualizerBand(idx, newDb) },
            sliderTag = "eq_band_slider_$idx",
        )
    }

    // 6. Advanced Audio Effects & Output (Bass Boost, Virtual Surround, Loudness, Balance, Mono/Stereo)
    HorizontalDivider()
    Text(
        text = stringResource(R.string.eq_effects_section_title),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.accessibleHeading(),
    )

    // Bass Boost
    EffectSwitchWithStrength(
        title = stringResource(R.string.eq_bass_boost),
        checked = settings.bassBoostEnabled,
        strengthPercent = settings.bassBoostStrength,
        stateOn = stateOn,
        stateOff = stateOff,
        unsupportedNote = if (!capabilities.supportsBassBoost && settings.bassBoostEnabled) {
            stringResource(R.string.eq_effect_dsp_fallback_note)
        } else null,
        onToggle = onToggleBassBoost,
        onStrengthChange = onChangeBassBoostStrength,
    )

    // Virtual Surround
    EffectSwitchWithStrength(
        title = stringResource(R.string.eq_virtual_surround),
        checked = settings.virtualSurroundEnabled,
        strengthPercent = settings.virtualSurroundStrength,
        stateOn = stateOn,
        stateOff = stateOff,
        unsupportedNote = if (!capabilities.supportsVirtualSurround && settings.virtualSurroundEnabled) {
            stringResource(R.string.eq_virtual_surround_unsupported)
        } else null,
        onToggle = onToggleVirtualSurround,
        onStrengthChange = onChangeVirtualSurroundStrength,
    )

    // Loudness
    EffectSwitchWithStrength(
        title = stringResource(R.string.eq_loudness),
        checked = settings.loudnessEnabled,
        strengthPercent = settings.loudnessStrength,
        stateOn = stateOn,
        stateOff = stateOff,
        unsupportedNote = null,
        onToggle = onToggleLoudness,
        onStrengthChange = onChangeLoudnessStrength,
    )

    // Balance (Left / Right)
    val balanceText = when {
        settings.audioBalance == 0 -> stringResource(R.string.eq_balance_center)
        settings.audioBalance < 0 -> stringResource(R.string.eq_balance_left, abs(settings.audioBalance))
        else -> stringResource(R.string.eq_balance_right, settings.audioBalance)
    }
    val balanceLabel = "${stringResource(R.string.eq_balance_label)} $balanceText"
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = balanceLabel, style = MaterialTheme.typography.bodyLarge)
            if (settings.audioBalance != 0) {
                OutlinedButton(
                    onClick = { onChangeBalance(0) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .accessibleFocusRing(),
                ) {
                    Text(stringResource(R.string.eq_btn_center_balance))
                }
            }
        }
        Slider(
            value = settings.audioBalance.toFloat(),
            onValueChange = { onChangeBalance((it / 5f).roundToInt() * 5) },
            valueRange = -100f..100f,
            steps = 39,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = balanceLabel },
        )
    }

    // Output Mode (Stereo / Mono)
    Text(
        text = stringResource(R.string.eq_output_mode_label),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.accessibleHeading(),
    )
    Column(modifier = Modifier.selectableGroup()) {
        listOf(
            AudioOutputMode.STEREO to stringResource(R.string.eq_output_stereo),
            AudioOutputMode.MONO to stringResource(R.string.eq_output_mono),
        ).forEach { (mode, label) ->
            val selected = settings.audioOutputMode == mode
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .accessibleFocusRing()
                    .selectable(selected = selected, onClick = { onSelectOutputMode(mode) }, role = Role.RadioButton)
                    .semantics(mergeDescendants = true) {
                        stateDescription = if (selected) selectedState else notSelectedState
                    }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = selected, onClick = null)
                Text(text = label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
            }
        }
    }

    Spacer(modifier = Modifier.height(8.dp))
}

@Composable
private fun AccessibleDbSliderRow(
    label: String,
    valueDb: Float,
    onValueChange: (Float) -> Unit,
    sliderTag: String? = null,
) {
    val rounded = valueDb.roundToInt().coerceIn(-12, 12)
    val sign = if (rounded > 0) "+" else ""
    val formatted = "$label: $sign$rounded dB"
    val decDesc = stringResource(R.string.eq_decrease_band_desc, label)
    val incDesc = stringResource(R.string.eq_increase_band_desc, label)

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(text = formatted, style = MaterialTheme.typography.bodyMedium)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(
                onClick = { onValueChange((rounded - 1).coerceIn(-12, 12).toFloat()) },
                modifier = Modifier
                    .size(48.dp)
                    .accessibleFocusRing(),
            ) {
                Icon(Icons.Rounded.Remove, contentDescription = decDesc)
            }
            Slider(
                value = rounded.toFloat(),
                onValueChange = { onValueChange(it.roundToInt().coerceIn(-12, 12).toFloat()) },
                valueRange = -12f..12f,
                steps = 23,
                modifier = Modifier
                    .weight(1f)
                    .let { if (sliderTag != null) it.testTag(sliderTag) else it }
                    .semantics { contentDescription = formatted },
            )
            IconButton(
                onClick = { onValueChange((rounded + 1).coerceIn(-12, 12).toFloat()) },
                modifier = Modifier
                    .size(48.dp)
                    .accessibleFocusRing(),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = incDesc)
            }
        }
    }
}

@Composable
private fun EffectSwitchWithStrength(
    title: String,
    checked: Boolean,
    strengthPercent: Int,
    stateOn: String,
    stateOff: String,
    unsupportedNote: String?,
    onToggle: (Boolean) -> Unit,
    onStrengthChange: (Int) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .accessibleFocusRing()
                .toggleable(value = checked, role = Role.Switch, onValueChange = onToggle)
                .semantics(mergeDescendants = true) {
                    stateDescription = if (checked) stateOn else stateOff
                }
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Switch(checked = checked, onCheckedChange = null)
        }
        if (checked) {
            val strengthText = String.format(Locale.getDefault(), "%s: %d%%", title, strengthPercent)
            Text(
                text = strengthText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(
                value = strengthPercent.toFloat(),
                onValueChange = { onStrengthChange((it / 5f).roundToInt() * 5) },
                valueRange = 0f..100f,
                steps = 19,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = strengthText },
            )
            if (!unsupportedNote.isNullOrBlank()) {
                Text(
                    text = unsupportedNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
fun localizedPresetLabel(preset: EqualizerPreset): String = when (preset) {
    EqualizerPreset.NORMAL -> stringResource(R.string.eq_preset_normal)
    EqualizerPreset.POP -> stringResource(R.string.eq_preset_pop)
    EqualizerPreset.ROCK -> stringResource(R.string.eq_preset_rock)
    EqualizerPreset.JAZZ -> stringResource(R.string.eq_preset_jazz)
    EqualizerPreset.CLASSICAL -> stringResource(R.string.eq_preset_classical)
    EqualizerPreset.DANCE -> stringResource(R.string.eq_preset_dance)
    EqualizerPreset.ELECTRONIC -> stringResource(R.string.eq_preset_electronic)
    EqualizerPreset.HIP_HOP -> stringResource(R.string.eq_preset_hiphop)
    EqualizerPreset.BASS_BOOST -> stringResource(R.string.eq_preset_bass)
    EqualizerPreset.DEEP_BASS -> stringResource(R.string.eq_preset_deep_bass)
    EqualizerPreset.VOCAL -> stringResource(R.string.eq_preset_vocal)
    EqualizerPreset.TREBLE_BOOST -> stringResource(R.string.eq_preset_treble)
    EqualizerPreset.ACOUSTIC -> stringResource(R.string.eq_preset_acoustic)
    EqualizerPreset.PODCAST -> stringResource(R.string.eq_preset_podcast)
    EqualizerPreset.SPEECH -> stringResource(R.string.eq_preset_speech)
    EqualizerPreset.RADIO -> stringResource(R.string.eq_preset_radio)
    EqualizerPreset.SOFT -> stringResource(R.string.eq_preset_soft)
    EqualizerPreset.LOUDNESS -> stringResource(R.string.eq_preset_loudness)
    EqualizerPreset.CUSTOM -> stringResource(R.string.eq_preset_custom)
}
