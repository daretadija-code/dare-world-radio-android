package com.dareworldradio.android.ui.accessibility

import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Marks a Compose element as a TalkBack structural heading for heading-by-heading navigation. */
fun Modifier.accessibleHeading(): Modifier = semantics { heading() }

/** Announces state updates politely to TalkBack without stealing keyboard or screen-reader focus. */
fun Modifier.politeLiveRegion(): Modifier = semantics { liveRegion = LiveRegionMode.Polite }

/** Announces urgent playback errors immediately to TalkBack without stealing focus. */
fun Modifier.assertiveLiveRegion(): Modifier = semantics { liveRegion = LiveRegionMode.Assertive }

/**
 * Draws a clear high-visibility focus ring when navigated via hardware keyboard,
 * D-pad, Switch Access, or TalkBack linear focus.
 */
fun Modifier.accessibleFocusRing(
    shape: Shape = RoundedCornerShape(12.dp),
    strokeWidth: Dp = 3.dp,
    focusColor: Color? = null,
): Modifier = composed {
    var isFocused by remember { mutableStateOf(false) }
    val resolvedColor = focusColor ?: MaterialTheme.colorScheme.tertiary
    this
        .onFocusChanged { state -> isFocused = state.isFocused || state.hasFocus }
        .then(
            if (isFocused) {
                Modifier.border(width = strokeWidth, color = resolvedColor, shape = shape)
            } else {
                Modifier
            }
        )
}

/**
 * Activates the focused control on Enter, NumPad Enter, Spacebar, or D-pad Center key release,
 * avoiding key-repeat double-triggering.
 */
fun Modifier.accessibleKeyboardActivation(onActivate: () -> Unit): Modifier = onKeyEvent { event ->
    if (event.type == KeyEventType.KeyUp) {
        when (event.key) {
            Key.Enter,
            Key.NumPadEnter,
            Key.Spacebar,
            Key.DirectionCenter -> {
                onActivate()
                true
            }
            else -> false
        }
    } else {
        false
    }
}
