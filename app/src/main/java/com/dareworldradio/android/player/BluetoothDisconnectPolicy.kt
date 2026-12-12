// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.player

/**
 * Pure-Kotlin decision state machine for automatic radio stop when Bluetooth headphones disconnect.
 *
 * Designed to avoid false stops across real-world Android audio transitions:
 * - Ignores brief transient Bluetooth dropouts (< [gracePeriodMs]) and smoothly resumes if paused during the drop.
 * - Ignores switching between two Bluetooth audio devices (another BT output remains connected).
 * - Ignores switching to wired/USB headphones while disconnecting Bluetooth.
 * - Ignores manual user switches to the phone speaker while Bluetooth remains connected.
 * - Stops playback and background service reliably when Bluetooth headphones power off, run out of battery,
 *   disconnect out of range, or when the Bluetooth adapter itself is turned off.
 */
enum class BluetoothDisconnectAction {
    NONE,
    SCHEDULE_GRACE_CHECK,
    CANCEL_AND_RESUME_IF_PAUSED_BY_DROP,
    STOP_PLAYBACK_AND_SERVICE,
}

class BluetoothDisconnectPolicy(
    val gracePeriodMs: Long = DEFAULT_GRACE_PERIOD_MS,
    val recentPlaybackWindowMs: Long = DEFAULT_RECENT_PLAYBACK_WINDOW_MS,
) {
    private var enabled: Boolean = false
    private var wasActiveOnBluetooth: Boolean = false
    private var lastActiveOnBluetoothMs: Long = 0L
    private var pendingDisconnect: Boolean = false
    private var pausedDuringTransientDrop: Boolean = false

    fun setEnabled(enabled: Boolean) {
        this.enabled = enabled
        if (!enabled) {
            pendingDisconnect = false
            pausedDuringTransientDrop = false
        }
    }

    fun isEnabled(): Boolean = enabled

    fun hasPendingDisconnect(): Boolean = pendingDisconnect

    fun onPlaybackStateChanged(
        isActive: Boolean,
        routedToBluetooth: Boolean,
        nowMs: Long,
    ) {
        if (isActive) {
            if (routedToBluetooth) {
                wasActiveOnBluetooth = true
                lastActiveOnBluetoothMs = nowMs
                pendingDisconnect = false
                pausedDuringTransientDrop = false
            } else {
                // User is actively playing on phone speaker or wired audio (e.g. manual output switch)
                wasActiveOnBluetooth = false
                lastActiveOnBluetoothMs = 0L
                pendingDisconnect = false
                pausedDuringTransientDrop = false
            }
        } else if (pendingDisconnect) {
            // ExoPlayer paused (typically from ACTION_AUDIO_BECOMING_NOISY) during grace period
            pausedDuringTransientDrop = true
        }
    }

    fun onBecomingNoisy(nowMs: Long) {
        if (enabled && isRecentlyActiveOnBluetooth(nowMs)) {
            pausedDuringTransientDrop = true
        }
    }

    fun onExplicitUserStop() {
        wasActiveOnBluetooth = false
        lastActiveOnBluetoothMs = 0L
        pendingDisconnect = false
        pausedDuringTransientDrop = false
    }

    fun onBluetoothAudioRemoved(
        hasRemainingBluetoothOutput: Boolean,
        hasWiredOutput: Boolean,
        isPlaybackActive: Boolean,
        nowMs: Long,
    ): BluetoothDisconnectAction {
        if (!enabled) return BluetoothDisconnectAction.NONE
        if (hasRemainingBluetoothOutput) return BluetoothDisconnectAction.NONE
        if (hasWiredOutput) {
            wasActiveOnBluetooth = false
            lastActiveOnBluetoothMs = 0L
            pendingDisconnect = false
            pausedDuringTransientDrop = false
            return BluetoothDisconnectAction.NONE
        }
        if (!isEligibleForDisconnectStop(isPlaybackActive, nowMs)) {
            return BluetoothDisconnectAction.NONE
        }
        pendingDisconnect = true
        if (!isPlaybackActive) {
            pausedDuringTransientDrop = true
        }
        return BluetoothDisconnectAction.SCHEDULE_GRACE_CHECK
    }

    fun onBluetoothAdapterTurnedOff(
        hasWiredOutput: Boolean,
        isPlaybackActive: Boolean,
        nowMs: Long,
    ): BluetoothDisconnectAction {
        if (!enabled) return BluetoothDisconnectAction.NONE
        if (hasWiredOutput) {
            wasActiveOnBluetooth = false
            lastActiveOnBluetoothMs = 0L
            pendingDisconnect = false
            pausedDuringTransientDrop = false
            return BluetoothDisconnectAction.NONE
        }
        if (!isEligibleForDisconnectStop(isPlaybackActive, nowMs)) {
            return BluetoothDisconnectAction.NONE
        }
        resetAfterStop()
        return BluetoothDisconnectAction.STOP_PLAYBACK_AND_SERVICE
    }

    fun onBluetoothAudioAdded(nowMs: Long): BluetoothDisconnectAction {
        if (!pendingDisconnect) return BluetoothDisconnectAction.NONE
        val shouldResume = pausedDuringTransientDrop
        pendingDisconnect = false
        pausedDuringTransientDrop = false
        wasActiveOnBluetooth = true
        lastActiveOnBluetoothMs = nowMs
        return if (shouldResume) {
            BluetoothDisconnectAction.CANCEL_AND_RESUME_IF_PAUSED_BY_DROP
        } else {
            BluetoothDisconnectAction.NONE
        }
    }

    fun onGracePeriodElapsed(
        hasConnectedBluetoothOutput: Boolean,
        hasWiredOutput: Boolean,
        nowMs: Long,
    ): BluetoothDisconnectAction {
        if (!enabled || !pendingDisconnect) {
            pendingDisconnect = false
            pausedDuringTransientDrop = false
            return BluetoothDisconnectAction.NONE
        }

        if (hasConnectedBluetoothOutput) {
            val shouldResume = pausedDuringTransientDrop
            pendingDisconnect = false
            pausedDuringTransientDrop = false
            wasActiveOnBluetooth = true
            lastActiveOnBluetoothMs = nowMs
            return if (shouldResume) {
                BluetoothDisconnectAction.CANCEL_AND_RESUME_IF_PAUSED_BY_DROP
            } else {
                BluetoothDisconnectAction.NONE
            }
        }

        if (hasWiredOutput) {
            pendingDisconnect = false
            pausedDuringTransientDrop = false
            wasActiveOnBluetooth = false
            lastActiveOnBluetoothMs = 0L
            return BluetoothDisconnectAction.NONE
        }

        resetAfterStop()
        return BluetoothDisconnectAction.STOP_PLAYBACK_AND_SERVICE
    }

    private fun isEligibleForDisconnectStop(isPlaybackActive: Boolean, nowMs: Long): Boolean {
        if (wasActiveOnBluetooth && isPlaybackActive) return true
        return isRecentlyActiveOnBluetooth(nowMs)
    }

    private fun isRecentlyActiveOnBluetooth(nowMs: Long): Boolean {
        if (lastActiveOnBluetoothMs <= 0L) return false
        return (nowMs - lastActiveOnBluetoothMs) in 0L..recentPlaybackWindowMs
    }

    private fun resetAfterStop() {
        wasActiveOnBluetooth = false
        lastActiveOnBluetoothMs = 0L
        pendingDisconnect = false
        pausedDuringTransientDrop = false
    }

    companion object {
        const val DEFAULT_GRACE_PERIOD_MS = 2_500L
        const val DEFAULT_RECENT_PLAYBACK_WINDOW_MS = 3_500L

        // AudioDeviceInfo.TYPE_* constants (explicit integers for safe API 26-35 classification)
        const val TYPE_WIRED_HEADSET = 3
        const val TYPE_WIRED_HEADPHONES = 4
        const val TYPE_BLUETOOTH_SCO = 7
        const val TYPE_BLUETOOTH_A2DP = 8
        const val TYPE_USB_DEVICE = 11
        const val TYPE_USB_HEADSET = 22
        const val TYPE_HEARING_AID = 23
        const val TYPE_BLE_HEADSET = 26
        const val TYPE_BLE_SPEAKER = 27
        const val TYPE_BLE_BROADCAST = 30

        fun isBluetoothAudioOutputType(deviceType: Int): Boolean = when (deviceType) {
            TYPE_BLUETOOTH_A2DP,
            TYPE_BLUETOOTH_SCO,
            TYPE_HEARING_AID,
            TYPE_BLE_HEADSET,
            TYPE_BLE_SPEAKER,
            TYPE_BLE_BROADCAST -> true
            else -> false
        }

        fun isWiredAudioOutputType(deviceType: Int): Boolean = when (deviceType) {
            TYPE_WIRED_HEADSET,
            TYPE_WIRED_HEADPHONES,
            TYPE_USB_HEADSET,
            TYPE_USB_DEVICE -> true
            else -> false
        }
    }
}
