// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.player

import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes as PlatformAudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaRouter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat

/**
 * Monitors Bluetooth audio output connections across Android 8 (API 26) – Android 15 (API 35)
 * without requiring BLUETOOTH_CONNECT runtime permissions.
 *
 * Uses [AudioDeviceCallback], [AudioManager.ACTION_AUDIO_BECOMING_NOISY], and
 * [BluetoothAdapter.ACTION_STATE_CHANGED] coordinated through [BluetoothDisconnectPolicy].
 */
class BluetoothAudioMonitor(
    private val context: Context,
    private val isPlaybackActive: () -> Boolean,
    private val onResumeAfterTransientDrop: () -> Unit,
    private val onStopPlaybackAndService: () -> Unit,
) {
    private val audioManager: AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val mediaRouter: MediaRouter? =
        runCatching { context.getSystemService(Context.MEDIA_ROUTER_SERVICE) as? MediaRouter }.getOrNull()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val policy = BluetoothDisconnectPolicy()

    private var registered = false
    private var graceRunnable: Runnable? = null

    private val mediaRouteCallback = object : MediaRouter.SimpleCallback() {
        override fun onRouteSelected(router: MediaRouter, type: Int, info: MediaRouter.RouteInfo) {
            if (isPlaybackActive()) {
                notifyPlaybackStateChanged(isActive = true)
            }
        }
    }

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            if (addedDevices.any { BluetoothDisconnectPolicy.isBluetoothAudioOutputType(it.type) }) {
                val action = policy.onBluetoothAudioAdded(nowMs())
                handleAction(action)
            }
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            if (removedDevices.any { BluetoothDisconnectPolicy.isBluetoothAudioOutputType(it.type) }) {
                val action = policy.onBluetoothAudioRemoved(
                    hasRemainingBluetoothOutput = hasConnectedBluetoothAudioOutput(),
                    hasWiredOutput = hasConnectedWiredAudioOutput(),
                    isPlaybackActive = isPlaybackActive(),
                    nowMs = nowMs(),
                )
                handleAction(action)
            }
        }
    }

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                AudioManager.ACTION_AUDIO_BECOMING_NOISY -> {
                    policy.onBecomingNoisy(nowMs())
                }

                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val state = intent.getIntExtra(
                        BluetoothAdapter.EXTRA_STATE,
                        BluetoothAdapter.ERROR,
                    )
                    if (state == BluetoothAdapter.STATE_TURNING_OFF ||
                        state == BluetoothAdapter.STATE_OFF
                    ) {
                        val action = policy.onBluetoothAdapterTurnedOff(
                            hasWiredOutput = hasConnectedWiredAudioOutput(),
                            isPlaybackActive = isPlaybackActive(),
                            nowMs = nowMs(),
                        )
                        handleAction(action)
                    }
                }
            }
        }
    }

    fun start() {
        if (registered) return
        registered = true
        runCatching {
            audioManager?.registerAudioDeviceCallback(audioDeviceCallback, mainHandler)
        }
        runCatching {
            mediaRouter?.addCallback(MediaRouter.ROUTE_TYPE_LIVE_AUDIO, mediaRouteCallback)
        }
        runCatching {
            val filter = IntentFilter().apply {
                addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
                addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            }
            ContextCompat.registerReceiver(
                context,
                systemReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED,
            )
        }
    }

    fun stop() {
        cancelGraceCheck()
        if (!registered) return
        registered = false
        runCatching {
            audioManager?.unregisterAudioDeviceCallback(audioDeviceCallback)
        }
        runCatching {
            mediaRouter?.removeCallback(mediaRouteCallback)
        }
        runCatching {
            context.unregisterReceiver(systemReceiver)
        }
    }

    fun setEnabled(enabled: Boolean) {
        policy.setEnabled(enabled)
        if (!enabled) {
            cancelGraceCheck()
        } else if (isPlaybackActive()) {
            notifyPlaybackStateChanged(isActive = true)
        }
    }

    fun notifyPlaybackStateChanged(isActive: Boolean) {
        policy.onPlaybackStateChanged(
            isActive = isActive,
            routedToBluetooth = if (isActive) isMediaRoutedToBluetooth() else false,
            nowMs = nowMs(),
        )
    }

    fun notifyExplicitUserStop() {
        cancelGraceCheck()
        policy.onExplicitUserStop()
    }

    private fun handleAction(action: BluetoothDisconnectAction) {
        when (action) {
            BluetoothDisconnectAction.NONE -> Unit

            BluetoothDisconnectAction.SCHEDULE_GRACE_CHECK -> {
                cancelGraceCheck()
                val runnable = Runnable {
                    graceRunnable = null
                    val finalAction = policy.onGracePeriodElapsed(
                        hasConnectedBluetoothOutput = hasConnectedBluetoothAudioOutput(),
                        hasWiredOutput = hasConnectedWiredAudioOutput(),
                        nowMs = nowMs(),
                    )
                    handleAction(finalAction)
                }
                graceRunnable = runnable
                mainHandler.postDelayed(runnable, policy.gracePeriodMs)
            }

            BluetoothDisconnectAction.CANCEL_AND_RESUME_IF_PAUSED_BY_DROP -> {
                cancelGraceCheck()
                onResumeAfterTransientDrop()
            }

            BluetoothDisconnectAction.STOP_PLAYBACK_AND_SERVICE -> {
                cancelGraceCheck()
                onStopPlaybackAndService()
            }
        }
    }

    private fun cancelGraceCheck() {
        graceRunnable?.let { mainHandler.removeCallbacks(it) }
        graceRunnable = null
    }

    private fun hasConnectedBluetoothAudioOutput(): Boolean {
        val manager = audioManager ?: return false
        return runCatching {
            manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                .any { BluetoothDisconnectPolicy.isBluetoothAudioOutputType(it.type) }
        }.getOrDefault(false)
    }

    private fun hasConnectedWiredAudioOutput(): Boolean {
        val manager = audioManager ?: return false
        return runCatching {
            manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                .any { BluetoothDisconnectPolicy.isWiredAudioOutputType(it.type) }
        }.getOrDefault(false)
    }

    /**
     * Checks whether media playback is currently routed to a Bluetooth audio output.
     * - On Android 13+ (API 33+), uses [AudioManager.getAudioDevicesForAttributes] so manually switching
     *   media output to the phone speaker while Bluetooth remains connected is accurately detected.
     * - On Android 8–12 (API 26–32), consults [MediaRouter.getSelectedRoute] (DEVICE_TYPE_BLUETOOTH)
     *   and connected output devices when no wired headset is active.
     */
    private fun isMediaRoutedToBluetooth(): Boolean {
        val manager = audioManager ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val routed = runCatching {
                val attrs = PlatformAudioAttributes.Builder()
                    .setUsage(PlatformAudioAttributes.USAGE_MEDIA)
                    .setContentType(PlatformAudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
                manager.getAudioDevicesForAttributes(attrs)
            }.getOrNull()
            if (!routed.isNullOrEmpty()) {
                return routed.any { BluetoothDisconnectPolicy.isBluetoothAudioOutputType(it.type) }
            }
        }
        val selectedRoute = runCatching {
            mediaRouter?.getSelectedRoute(MediaRouter.ROUTE_TYPE_LIVE_AUDIO)
        }.getOrNull()
        if (selectedRoute != null) {
            if (selectedRoute.deviceType == MediaRouter.RouteInfo.DEVICE_TYPE_BLUETOOTH) {
                return true
            }
            if (selectedRoute.deviceType == MediaRouter.RouteInfo.DEVICE_TYPE_SPEAKER) {
                return false
            }
        }
        if (hasConnectedWiredAudioOutput()) return false
        return hasConnectedBluetoothAudioOutput()
    }

    private fun nowMs(): Long = SystemClock.elapsedRealtime()
}
