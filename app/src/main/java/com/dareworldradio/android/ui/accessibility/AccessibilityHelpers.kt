// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.ui.accessibility

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val DefaultFocusRingColor = Color(0xFF00BFA5)
private val DefaultFocusRingShape = RoundedCornerShape(12.dp)

/** Marks a Compose element as a TalkBack structural heading for heading-by-heading navigation. */
fun Modifier.accessibleHeading(): Modifier = semantics { heading() }

/** Announces state updates politely to TalkBack without stealing keyboard or screen-reader focus. */
fun Modifier.politeLiveRegion(): Modifier = semantics { liveRegion = LiveRegionMode.Polite }

/** Announces urgent playback errors immediately to TalkBack without stealing focus. */
fun Modifier.assertiveLiveRegion(): Modifier = semantics { liveRegion = LiveRegionMode.Assertive }

/**
 * Zero-allocation, zero-subcomposition focus ring implemented with [Modifier.Node]
 * so scrolling through 500+ station cards never allocates `composed {}` slots.
 */
fun Modifier.accessibleFocusRing(
    @Suppress("UNUSED_PARAMETER") shape: Shape = DefaultFocusRingShape,
    strokeWidth: Dp = 3.dp,
    focusColor: Color? = null,
): Modifier = this then AccessibleFocusRingElement(
    strokeWidth = strokeWidth,
    color = focusColor ?: DefaultFocusRingColor,
)

private data class AccessibleFocusRingElement(
    val strokeWidth: Dp,
    val color: Color,
) : ModifierNodeElement<AccessibleFocusRingNode>() {

    override fun create(): AccessibleFocusRingNode = AccessibleFocusRingNode(strokeWidth, color)

    override fun update(node: AccessibleFocusRingNode) {
        node.strokeWidth = strokeWidth
        node.color = color
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "accessibleFocusRing"
        properties["strokeWidth"] = strokeWidth
        properties["color"] = color
    }
}

private class AccessibleFocusRingNode(
    var strokeWidth: Dp,
    var color: Color,
) : Modifier.Node(), FocusEventModifierNode, DrawModifierNode {

    private var isFocused: Boolean = false

    override fun onFocusEvent(focusState: FocusState) {
        val next = focusState.isFocused || focusState.hasFocus
        if (next != isFocused) {
            isFocused = next
            invalidateDraw()
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (isFocused) {
            val strokePx = strokeWidth.toPx()
            val half = strokePx / 2f
            val corner = 12.dp.toPx()
            drawRoundRect(
                color = color,
                topLeft = Offset(half, half),
                size = Size(size.width - strokePx, size.height - strokePx),
                cornerRadius = CornerRadius(corner, corner),
                style = Stroke(width = strokePx),
            )
        }
    }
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
