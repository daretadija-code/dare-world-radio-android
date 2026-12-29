// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.ui.accessibility

import android.view.KeyEvent

enum class HardwareShortcutAction {
    PLAY_STOP,
    TOGGLE_RECORDING,
    RECORD_SINGLE_SONG,
    QUICK_ADD_FAVORITE,
    TOGGLE_MUTE,
    VOLUME_DOWN,
    VOLUME_UP,
    ANNOUNCE_NOW_PLAYING,
    PLAY_RANDOM_STATION,
    COPY_STREAM_URL,
    FOCUS_SEARCH,
    NEXT_STATION,
    PREVIOUS_STATION,
}

/**
 * Maps physical / Bluetooth keyboard shortcuts on Android to the unified Dare World Radio 4.0
 * shortcut table (aligned with Windows & TapinRadio keyboard ergonomics).
 */
object KeyboardShortcutMapper {

    fun mapKeyEvent(
        keyCode: Int,
        isCtrlPressed: Boolean = false,
        isShiftPressed: Boolean = false,
    ): HardwareShortcutAction? = when {
        keyCode == KeyEvent.KEYCODE_F2 && isCtrlPressed -> HardwareShortcutAction.PLAY_RANDOM_STATION
        keyCode == KeyEvent.KEYCODE_F2 -> HardwareShortcutAction.PLAY_STOP
        keyCode == KeyEvent.KEYCODE_F3 -> HardwareShortcutAction.TOGGLE_RECORDING
        keyCode == KeyEvent.KEYCODE_F4 -> HardwareShortcutAction.RECORD_SINGLE_SONG
        keyCode == KeyEvent.KEYCODE_F5 -> HardwareShortcutAction.QUICK_ADD_FAVORITE
        keyCode == KeyEvent.KEYCODE_F7 -> HardwareShortcutAction.TOGGLE_MUTE
        keyCode == KeyEvent.KEYCODE_F8 -> HardwareShortcutAction.VOLUME_DOWN
        keyCode == KeyEvent.KEYCODE_F9 -> HardwareShortcutAction.VOLUME_UP
        keyCode == KeyEvent.KEYCODE_F11 -> HardwareShortcutAction.ANNOUNCE_NOW_PLAYING
        keyCode == KeyEvent.KEYCODE_C && isCtrlPressed && isShiftPressed -> HardwareShortcutAction.COPY_STREAM_URL
        keyCode == KeyEvent.KEYCODE_F && isCtrlPressed -> HardwareShortcutAction.FOCUS_SEARCH
        keyCode == KeyEvent.KEYCODE_L && isCtrlPressed -> HardwareShortcutAction.PLAY_RANDOM_STATION
        keyCode == KeyEvent.KEYCODE_M && isCtrlPressed -> HardwareShortcutAction.TOGGLE_MUTE
        keyCode == KeyEvent.KEYCODE_P && isCtrlPressed -> HardwareShortcutAction.PLAY_STOP
        keyCode == KeyEvent.KEYCODE_R && isCtrlPressed && isShiftPressed -> HardwareShortcutAction.TOGGLE_RECORDING
        keyCode == KeyEvent.KEYCODE_DPAD_RIGHT && isCtrlPressed -> HardwareShortcutAction.NEXT_STATION
        keyCode == KeyEvent.KEYCODE_DPAD_LEFT && isCtrlPressed -> HardwareShortcutAction.PREVIOUS_STATION
        else -> null
    }
}
