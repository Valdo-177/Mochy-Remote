package com.valdo.mochyremote.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

// steered with arrow keys (a tv remote, a keyboard) the button that has the focus gets a thick white ring and grows a little,
// so it's plain from the sofa which one OK will press; under a finger nothing ever has the focus, so nothing changes.
// it goes before the clip and the clickable it marks, so the ring sits outside the button and watches the clickable's focus
fun Modifier.focusRing(shape: Shape = RoundedCornerShape(14.dp), grow: Float = 1.06f): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) grow else 1f, spring(dampingRatio = 0.7f, stiffness = 700f), label = "focus")
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        // drawn a few pixels outside the button, so the ring stands apart even round a white button
        .drawWithContent {
            drawContent()
            if (focused) {
                val gap = 4.dp.toPx()
                val outline = shape.createOutline(Size(size.width + gap * 2, size.height + gap * 2), layoutDirection, this)
                translate(-gap, -gap) { drawOutline(outline, Color.White, style = Stroke(3.dp.toPx())) }
            }
        }
        .onFocusChanged { focused = it.isFocused }
}

// a slider steered with arrow keys: left and right step it by a sensible amount, up and down leave it for the button above
// or below, instead of the slider's own handling that nudges it a hair and takes all four arrows for itself
fun Modifier.arrowSteps(onLeft: () -> Unit, onRight: () -> Unit): Modifier = composed {
    val focus = LocalFocusManager.current
    onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent when (event.key) {
            Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown -> true
            else -> false
        }
        when (event.key) {
            Key.DirectionLeft -> onLeft()
            Key.DirectionRight -> onRight()
            Key.DirectionUp -> focus.moveFocus(FocusDirection.Up)
            Key.DirectionDown -> focus.moveFocus(FocusDirection.Down)
            else -> return@onPreviewKeyEvent false
        }
        true
    }
}
