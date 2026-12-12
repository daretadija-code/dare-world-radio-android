// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.player

import com.dareworldradio.android.domain.model.AppExitBehavior
import com.dareworldradio.android.domain.model.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BluetoothDisconnectPolicyTest {

    @Test
    fun appSettingsDefaultsAndExitBehaviorIndependenceArePreserved() {
        val defaults = AppSettings()
        assertEquals(AppExitBehavior.CONTINUE_IN_BACKGROUND, defaults.exitBehavior)
        assertFalse(defaults.stopOnBluetoothDisconnect)

        // User can keep background playback while enabling Bluetooth auto-stop
        val bgWithBtStop = defaults.copy(
            exitBehavior = AppExitBehavior.CONTINUE_IN_BACKGROUND,
            stopOnBluetoothDisconnect = true,
        )
        assertEquals(AppExitBehavior.CONTINUE_IN_BACKGROUND, bgWithBtStop.exitBehavior)
        assertTrue(bgWithBtStop.stopOnBluetoothDisconnect)

        // Or enable full exit while leaving Bluetooth auto-stop disabled
        val fullExitNoBtStop = defaults.copy(
            exitBehavior = AppExitBehavior.STOP_ON_EXIT,
            stopOnBluetoothDisconnect = false,
        )
        assertEquals(AppExitBehavior.STOP_ON_EXIT, fullExitNoBtStop.exitBehavior)
        assertFalse(fullExitNoBtStop.stopOnBluetoothDisconnect)

        assertEquals(AppExitBehavior.CONTINUE_IN_BACKGROUND, AppExitBehavior.fromName(null))
        assertEquals(AppExitBehavior.CONTINUE_IN_BACKGROUND, AppExitBehavior.fromName("unknown"))
        assertEquals(AppExitBehavior.STOP_ON_EXIT, AppExitBehavior.fromName("STOP_ON_EXIT"))
    }

    @Test
    fun disabledOptionNeverStopsOnBluetoothDisconnectOrAdapterOff() {
        val policy = BluetoothDisconnectPolicy()
        policy.setEnabled(false)
        policy.onPlaybackStateChanged(isActive = true, routedToBluetooth = true, nowMs = 1_000L)

        assertEquals(
            BluetoothDisconnectAction.NONE,
            policy.onBluetoothAudioRemoved(
                hasRemainingBluetoothOutput = false,
                hasWiredOutput = false,
                isPlaybackActive = true,
                nowMs = 1_500L,
            ),
        )
        assertEquals(
            BluetoothDisconnectAction.NONE,
            policy.onBluetoothAdapterTurnedOff(
                hasWiredOutput = false,
                isPlaybackActive = true,
                nowMs = 1_600L,
            ),
        )
    }

    @Test
    fun stopsPlaybackAndServiceAfterGracePeriodWhenHeadphonesDisconnectOrBatteryDies() {
        val policy = BluetoothDisconnectPolicy(gracePeriodMs = 2_500L)
        policy.setEnabled(true)
        policy.onPlaybackStateChanged(isActive = true, routedToBluetooth = true, nowMs = 10_000L)

        // ExoPlayer may pause immediately due to ACTION_AUDIO_BECOMING_NOISY right before callback fires
        policy.onBecomingNoisy(nowMs = 11_000L)
        policy.onPlaybackStateChanged(isActive = false, routedToBluetooth = false, nowMs = 11_020L)

        val removeAction = policy.onBluetoothAudioRemoved(
            hasRemainingBluetoothOutput = false,
            hasWiredOutput = false,
            isPlaybackActive = false,
            nowMs = 11_050L,
        )
        assertEquals(BluetoothDisconnectAction.SCHEDULE_GRACE_CHECK, removeAction)
        assertTrue(policy.hasPendingDisconnect())

        // After 2.5s with no Bluetooth headset reconnected, stop playback and background service
        val finalAction = policy.onGracePeriodElapsed(
            hasConnectedBluetoothOutput = false,
            hasWiredOutput = false,
            nowMs = 13_550L,
        )
        assertEquals(BluetoothDisconnectAction.STOP_PLAYBACK_AND_SERVICE, finalAction)
        assertFalse(policy.hasPendingDisconnect())
    }

    @Test
    fun transientBluetoothDropThatReconnectsWithinGracePeriodDoesNotStopAndResumes() {
        val policy = BluetoothDisconnectPolicy(gracePeriodMs = 2_500L)
        policy.setEnabled(true)
        policy.onPlaybackStateChanged(isActive = true, routedToBluetooth = true, nowMs = 20_000L)

        policy.onBecomingNoisy(nowMs = 21_000L)
        assertEquals(
            BluetoothDisconnectAction.SCHEDULE_GRACE_CHECK,
            policy.onBluetoothAudioRemoved(
                hasRemainingBluetoothOutput = false,
                hasWiredOutput = false,
                isPlaybackActive = false,
                nowMs = 21_050L,
            ),
        )

        // Headset reconnects 1.2s later -> cancel stop and resume playback
        val reconnectAction = policy.onBluetoothAudioAdded(nowMs = 22_250L)
        assertEquals(BluetoothDisconnectAction.CANCEL_AND_RESUME_IF_PAUSED_BY_DROP, reconnectAction)
        assertFalse(policy.hasPendingDisconnect())

        // Late timer firing is a safe no-op
        assertEquals(
            BluetoothDisconnectAction.NONE,
            policy.onGracePeriodElapsed(
                hasConnectedBluetoothOutput = true,
                hasWiredOutput = false,
                nowMs = 23_550L,
            ),
        )
    }

    @Test
    fun switchingBetweenBluetoothDevicesDoesNotTriggerStop() {
        val policy = BluetoothDisconnectPolicy()
        policy.setEnabled(true)
        policy.onPlaybackStateChanged(isActive = true, routedToBluetooth = true, nowMs = 30_000L)

        // Old BT device removed while second BT headset/speaker remains connected
        val action = policy.onBluetoothAudioRemoved(
            hasRemainingBluetoothOutput = true,
            hasWiredOutput = false,
            isPlaybackActive = true,
            nowMs = 31_000L,
        )
        assertEquals(BluetoothDisconnectAction.NONE, action)
        assertFalse(policy.hasPendingDisconnect())
    }

    @Test
    fun manualSwitchToPhoneSpeakerDoesNotStopEvenIfBluetoothTurnsOffLater() {
        val policy = BluetoothDisconnectPolicy()
        policy.setEnabled(true)
        policy.onPlaybackStateChanged(isActive = true, routedToBluetooth = true, nowMs = 40_000L)

        // User manually switches output to phone speaker via system Output Switcher
        policy.onPlaybackStateChanged(isActive = true, routedToBluetooth = false, nowMs = 42_000L)

        // Later user turns off unused Bluetooth headphones or Bluetooth itself -> must NOT stop radio!
        assertEquals(
            BluetoothDisconnectAction.NONE,
            policy.onBluetoothAudioRemoved(
                hasRemainingBluetoothOutput = false,
                hasWiredOutput = false,
                isPlaybackActive = true,
                nowMs = 45_000L,
            ),
        )
        assertEquals(
            BluetoothDisconnectAction.NONE,
            policy.onBluetoothAdapterTurnedOff(
                hasWiredOutput = false,
                isPlaybackActive = true,
                nowMs = 45_100L,
            ),
        )
    }

    @Test
    fun switchingToWiredHeadphonesDoesNotTriggerStop() {
        val policy = BluetoothDisconnectPolicy()
        policy.setEnabled(true)
        policy.onPlaybackStateChanged(isActive = true, routedToBluetooth = true, nowMs = 50_000L)

        assertEquals(
            BluetoothDisconnectAction.NONE,
            policy.onBluetoothAudioRemoved(
                hasRemainingBluetoothOutput = false,
                hasWiredOutput = true,
                isPlaybackActive = true,
                nowMs = 51_000L,
            ),
        )
    }

    @Test
    fun turningBluetoothOffInPhoneSettingsStopsImmediatelyWhenPlayingOnBluetooth() {
        val policy = BluetoothDisconnectPolicy()
        policy.setEnabled(true)
        policy.onPlaybackStateChanged(isActive = true, routedToBluetooth = true, nowMs = 60_000L)

        assertEquals(
            BluetoothDisconnectAction.STOP_PLAYBACK_AND_SERVICE,
            policy.onBluetoothAdapterTurnedOff(
                hasWiredOutput = false,
                isPlaybackActive = true,
                nowMs = 61_000L,
            ),
        )
    }

    @Test
    fun explicitUserStopPreventsSpuriousActionOnLaterBluetoothDisconnect() {
        val policy = BluetoothDisconnectPolicy()
        policy.setEnabled(true)
        policy.onPlaybackStateChanged(isActive = true, routedToBluetooth = true, nowMs = 70_000L)
        policy.onExplicitUserStop()

        assertEquals(
            BluetoothDisconnectAction.NONE,
            policy.onBluetoothAudioRemoved(
                hasRemainingBluetoothOutput = false,
                hasWiredOutput = false,
                isPlaybackActive = false,
                nowMs = 70_500L,
            ),
        )
    }

    @Test
    fun classifiesBluetoothAndWiredAudioDeviceTypesAcrossAndroidVersions() {
        assertTrue(BluetoothDisconnectPolicy.isBluetoothAudioOutputType(BluetoothDisconnectPolicy.TYPE_BLUETOOTH_A2DP))
        assertTrue(BluetoothDisconnectPolicy.isBluetoothAudioOutputType(BluetoothDisconnectPolicy.TYPE_BLUETOOTH_SCO))
        assertTrue(BluetoothDisconnectPolicy.isBluetoothAudioOutputType(BluetoothDisconnectPolicy.TYPE_HEARING_AID))
        assertTrue(BluetoothDisconnectPolicy.isBluetoothAudioOutputType(BluetoothDisconnectPolicy.TYPE_BLE_HEADSET))
        assertTrue(BluetoothDisconnectPolicy.isBluetoothAudioOutputType(BluetoothDisconnectPolicy.TYPE_BLE_SPEAKER))
        assertTrue(BluetoothDisconnectPolicy.isBluetoothAudioOutputType(BluetoothDisconnectPolicy.TYPE_BLE_BROADCAST))
        assertFalse(BluetoothDisconnectPolicy.isBluetoothAudioOutputType(BluetoothDisconnectPolicy.TYPE_WIRED_HEADSET))
        assertFalse(BluetoothDisconnectPolicy.isBluetoothAudioOutputType(2)) // TYPE_BUILTIN_SPEAKER

        assertTrue(BluetoothDisconnectPolicy.isWiredAudioOutputType(BluetoothDisconnectPolicy.TYPE_WIRED_HEADSET))
        assertTrue(BluetoothDisconnectPolicy.isWiredAudioOutputType(BluetoothDisconnectPolicy.TYPE_WIRED_HEADPHONES))
        assertTrue(BluetoothDisconnectPolicy.isWiredAudioOutputType(BluetoothDisconnectPolicy.TYPE_USB_HEADSET))
        assertFalse(BluetoothDisconnectPolicy.isWiredAudioOutputType(BluetoothDisconnectPolicy.TYPE_BLUETOOTH_A2DP))
    }
}
