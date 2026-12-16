package com.ps3remote.app.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ps3remote.app.protocol.RemoteKey
import com.ps3remote.app.protocol.RemoteKey.*

/** Lo que el mando necesita saber de los botones; así la disposición no depende del Bluetooth. */
interface KeyActions {
    fun press(key: RemoteKey)
    fun release(key: RemoteKey)
    fun tap(key: RemoteKey)
}

private val Gap = 6.dp
private val KeyShape = RoundedCornerShape(10.dp)
private val PillShape = RoundedCornerShape(50)

private val KeyTop = Color(0xFF2C3038)
private val KeyBottom = Color(0xFF1B1E24)
private val KeyPressed = Color(0xFF4A78B5)
private val KeyEdge = Color(0xFF3B404A)
private val Ink = Color(0xFFE8EAF0)

/** Los 51 botones a la vista, sin desplazamiento: un mando se usa sin mirar. */
@Composable
fun RemotePad(actions: KeyActions, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Gap)) {
        KeyRow(actions, EJECT, AUDIO, ANGLE, SUBTITLE, DISPLAY)

        KeyRow(actions, NUM_1, NUM_2, NUM_3, text = 18.sp)
        KeyRow(actions, NUM_4, NUM_5, NUM_6, text = 18.sp)
        KeyRow(actions, NUM_7, NUM_8, NUM_9, text = 18.sp)
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(Gap)) {
            Key(CLEAR, actions, Modifier.weight(1f))
            Key(NUM_0, actions, Modifier.weight(1f), text = 18.sp)
            Key(TIME, actions, Modifier.weight(1f))
        }

        Row(Modifier.weight(0.75f), horizontalArrangement = Arrangement.spacedBy(Gap)) {
            ColorKey(RED, Color(0xFFC23B3F), actions, Modifier.weight(1f))
            ColorKey(GREEN, Color(0xFF2E8B57), actions, Modifier.weight(1f))
            ColorKey(YELLOW, Color(0xFFE0B93A), actions, Modifier.weight(1f), ink = Color(0xFF1B1E24))
            ColorKey(BLUE, Color(0xFF2F62B5), actions, Modifier.weight(1f))
        }

        KeyRow(actions, TOP_MENU, POPUP_MENU, RETURN)

        Row(Modifier.weight(3.6f), horizontalArrangement = Arrangement.spacedBy(Gap * 2)) {
            Cross(actions, UP, LEFT, RIGHT, DOWN, Modifier.weight(1.25f), center = ENTER)
            Cross(actions, TRIANGLE, SQUARE, CIRCLE, CROSS, Modifier.weight(1f), shape = PillShape)
        }

        KeyRow(actions, L1, L2, L3, R1, R2, R3)
        KeyRow(actions, SELECT, PS, START, shape = PillShape)

        KeyRow(actions, PREV, PLAY, NEXT, weight = 1.15f)
        KeyRow(actions, SCAN_REV, PAUSE, SCAN_FWD, weight = 1.15f)
        KeyRow(actions, SLOW_REV, STOP, SLOW_FWD, weight = 1.15f)
    }
}

@Composable
private fun ColumnScope.KeyRow(
    actions: KeyActions,
    vararg keys: RemoteKey,
    weight: Float = 1f,
    text: TextUnit = 11.sp,
    shape: Shape = KeyShape,
) {
    Row(Modifier.weight(weight), horizontalArrangement = Arrangement.spacedBy(Gap)) {
        keys.forEach { Key(it, actions, Modifier.weight(1f), text = text, shape = shape) }
    }
}

/** Cuatro botones en cruz, con uno opcional en el centro. */
@Composable
private fun Cross(
    actions: KeyActions,
    top: RemoteKey,
    left: RemoteKey,
    right: RemoteKey,
    bottom: RemoteKey,
    modifier: Modifier = Modifier,
    center: RemoteKey? = null,
    shape: Shape = KeyShape,
) {
    Column(modifier.fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(Gap)) {
        listOf(listOf(null, top, null), listOf(left, center, right), listOf(null, bottom, null)).forEach { row ->
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(Gap)) {
                row.forEach { key ->
                    if (key == null) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        Key(key, actions, Modifier.weight(1f), shape = shape)
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorKey(key: RemoteKey, color: Color, actions: KeyActions, modifier: Modifier, ink: Color = Color.White) =
    Key(key, actions, modifier, shape = PillShape, fill = Brush.verticalGradient(listOf(color, color)), ink = ink)

@Composable
private fun Key(
    key: RemoteKey,
    actions: KeyActions,
    modifier: Modifier = Modifier,
    text: TextUnit = 11.sp,
    shape: Shape = KeyShape,
    fill: Brush = Brush.verticalGradient(listOf(KeyTop, KeyBottom)),
    ink: Color = Ink,
) {
    val face = key.face
    val view = LocalView.current
    val current by rememberUpdatedState(actions)
    var pressed by remember { mutableStateOf(false) }

    Box(
        modifier
            .fillMaxHeight()
            .background(if (pressed) Brush.verticalGradient(listOf(KeyPressed, KeyPressed)) else fill, shape)
            .border(1.dp, KeyEdge, shape)
            .pointerInput(key) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    pressed = true
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    current.press(key)
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        // También si el gesto se interrumpe: un botón nunca debe quedarse pulsado.
                        pressed = false
                        current.release(key)
                    }
                }
            }
            .clearAndSetSemantics {
                role = Role.Button
                contentDescription = face.spoken
                onClick { current.tap(key); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (face.glyph != null) {
            val color = if (pressed) Color.White else face.tint ?: ink
            Canvas(Modifier.size(20.dp)) { drawGlyph(face.glyph, color) }
        } else {
            Text(
                face.label.orEmpty(),
                color = if (pressed) Color.White else ink,
                fontSize = text,
                lineHeight = text * 1.1f,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
            )
        }
    }
}
