package com.ps3remote.app.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.ps3remote.app.protocol.RemoteKey

/** Símbolos dibujados a mano: los equivalentes Unicode salen como emoji en algunos móviles. */
enum class Glyph {
    TRIANGLE, CIRCLE, CROSS, SQUARE,
    UP, DOWN, LEFT, RIGHT,
    PLAY, PAUSE, STOP, PREV, NEXT, SCAN_REV, SCAN_FWD, SLOW_REV, SLOW_FWD, EJECT,
}

/** Aspecto de un botón: texto serigrafiado o símbolo, y el nombre que lee TalkBack. */
class KeyFace(val spoken: String, val label: String? = null, val glyph: Glyph? = null, val tint: Color? = null)

private val TriangleGreen = Color(0xFF4CC2A0)
private val CircleRed = Color(0xFFEE6A6E)
private val CrossBlue = Color(0xFF86B8EE)
private val SquarePink = Color(0xFFDE9CCB)

/** Los textos son los del mando original, que van en inglés en todas las regiones. */
val RemoteKey.face: KeyFace
    get() = when (this) {
        RemoteKey.NUM_1 -> KeyFace("1", "1")
        RemoteKey.NUM_2 -> KeyFace("2", "2")
        RemoteKey.NUM_3 -> KeyFace("3", "3")
        RemoteKey.NUM_4 -> KeyFace("4", "4")
        RemoteKey.NUM_5 -> KeyFace("5", "5")
        RemoteKey.NUM_6 -> KeyFace("6", "6")
        RemoteKey.NUM_7 -> KeyFace("7", "7")
        RemoteKey.NUM_8 -> KeyFace("8", "8")
        RemoteKey.NUM_9 -> KeyFace("9", "9")
        RemoteKey.NUM_0 -> KeyFace("0", "0")
        RemoteKey.ENTER -> KeyFace("Aceptar", "ENTER")
        RemoteKey.RETURN -> KeyFace("Volver", "RETURN")
        RemoteKey.CLEAR -> KeyFace("Borrar", "CLEAR")
        RemoteKey.EJECT -> KeyFace("Expulsar disco", glyph = Glyph.EJECT)
        RemoteKey.TOP_MENU -> KeyFace("Menú principal del disco", "TOP MENU")
        RemoteKey.TIME -> KeyFace("Tiempo", "TIME")
        RemoteKey.PREV -> KeyFace("Capítulo anterior", glyph = Glyph.PREV)
        RemoteKey.NEXT -> KeyFace("Capítulo siguiente", glyph = Glyph.NEXT)
        RemoteKey.PLAY -> KeyFace("Reproducir", glyph = Glyph.PLAY)
        RemoteKey.SCAN_REV -> KeyFace("Retroceso rápido", glyph = Glyph.SCAN_REV)
        RemoteKey.SCAN_FWD -> KeyFace("Avance rápido", glyph = Glyph.SCAN_FWD)
        RemoteKey.STOP -> KeyFace("Detener", glyph = Glyph.STOP)
        RemoteKey.PAUSE -> KeyFace("Pausa", glyph = Glyph.PAUSE)
        RemoteKey.POPUP_MENU -> KeyFace("Menú emergente", "POP UP\nMENU")
        RemoteKey.PS -> KeyFace("Botón PS", "PS")
        RemoteKey.SELECT -> KeyFace("Select", "SELECT")
        RemoteKey.L3 -> KeyFace("L3", "L3")
        RemoteKey.R3 -> KeyFace("R3", "R3")
        RemoteKey.START -> KeyFace("Start", "START")
        RemoteKey.UP -> KeyFace("Arriba", glyph = Glyph.UP)
        RemoteKey.RIGHT -> KeyFace("Derecha", glyph = Glyph.RIGHT)
        RemoteKey.DOWN -> KeyFace("Abajo", glyph = Glyph.DOWN)
        RemoteKey.LEFT -> KeyFace("Izquierda", glyph = Glyph.LEFT)
        RemoteKey.L2 -> KeyFace("L2", "L2")
        RemoteKey.R2 -> KeyFace("R2", "R2")
        RemoteKey.L1 -> KeyFace("L1", "L1")
        RemoteKey.R1 -> KeyFace("R1", "R1")
        RemoteKey.TRIANGLE -> KeyFace("Triángulo, opciones", glyph = Glyph.TRIANGLE, tint = TriangleGreen)
        RemoteKey.CIRCLE -> KeyFace("Círculo, atrás", glyph = Glyph.CIRCLE, tint = CircleRed)
        RemoteKey.CROSS -> KeyFace("Equis", glyph = Glyph.CROSS, tint = CrossBlue)
        RemoteKey.SQUARE -> KeyFace("Cuadrado, vista", glyph = Glyph.SQUARE, tint = SquarePink)
        RemoteKey.SLOW_REV -> KeyFace("Lento o fotograma atrás", glyph = Glyph.SLOW_REV)
        RemoteKey.SLOW_FWD -> KeyFace("Lento o fotograma adelante", glyph = Glyph.SLOW_FWD)
        RemoteKey.SUBTITLE -> KeyFace("Subtítulos", "SUBTITLE")
        RemoteKey.AUDIO -> KeyFace("Audio", "AUDIO")
        RemoteKey.ANGLE -> KeyFace("Ángulo", "ANGLE")
        RemoteKey.DISPLAY -> KeyFace("Información en pantalla", "DISPLAY")
        RemoteKey.BLUE -> KeyFace("Azul", "BLUE")
        RemoteKey.RED -> KeyFace("Rojo", "RED")
        RemoteKey.GREEN -> KeyFace("Verde", "GREEN")
        RemoteKey.YELLOW -> KeyFace("Amarillo", "YELLOW")
    }

fun DrawScope.drawGlyph(glyph: Glyph, color: Color) {
    val w = size.width
    val h = size.height
    val outline = Stroke(width = w * 0.12f, cap = StrokeCap.Round, join = StrokeJoin.Round)

    fun polygon(vararg points: Float) = Path().apply {
        moveTo(points[0] * w, points[1] * h)
        for (i in 2 until points.size step 2) lineTo(points[i] * w, points[i + 1] * h)
        close()
    }

    fun bar(left: Float, top: Float, width: Float, height: Float) =
        drawRect(color, Offset(left * w, top * h), Size(width * w, height * h))

    fun right(from: Float, to: Float) = drawPath(polygon(from, 0.2f, to, 0.5f, from, 0.8f), color)
    fun left(from: Float, to: Float) = drawPath(polygon(from, 0.2f, to, 0.5f, from, 0.8f), color)

    when (glyph) {
        Glyph.TRIANGLE -> drawPath(polygon(0.5f, 0.12f, 0.92f, 0.84f, 0.08f, 0.84f), color, style = outline)
        Glyph.CIRCLE -> drawCircle(color, radius = w * 0.4f, style = outline)
        Glyph.CROSS -> {
            drawLine(color, Offset(w * 0.15f, h * 0.15f), Offset(w * 0.85f, h * 0.85f), outline.width, StrokeCap.Round)
            drawLine(color, Offset(w * 0.85f, h * 0.15f), Offset(w * 0.15f, h * 0.85f), outline.width, StrokeCap.Round)
        }
        Glyph.SQUARE -> drawRect(color, Offset(w * 0.13f, h * 0.13f), Size(w * 0.74f, h * 0.74f), style = outline)
        Glyph.UP -> drawPath(polygon(0.5f, 0.25f, 0.85f, 0.72f, 0.15f, 0.72f), color)
        Glyph.DOWN -> drawPath(polygon(0.5f, 0.75f, 0.85f, 0.28f, 0.15f, 0.28f), color)
        Glyph.LEFT -> drawPath(polygon(0.25f, 0.5f, 0.72f, 0.15f, 0.72f, 0.85f), color)
        Glyph.RIGHT -> drawPath(polygon(0.75f, 0.5f, 0.28f, 0.15f, 0.28f, 0.85f), color)
        Glyph.PLAY -> right(0.25f, 0.82f)
        Glyph.PAUSE -> {
            bar(0.24f, 0.2f, 0.18f, 0.6f)
            bar(0.58f, 0.2f, 0.18f, 0.6f)
        }
        Glyph.STOP -> bar(0.22f, 0.22f, 0.56f, 0.56f)
        Glyph.PREV -> {
            bar(0.02f, 0.2f, 0.1f, 0.6f)
            left(0.55f, 0.13f)
            left(0.97f, 0.55f)
        }
        Glyph.NEXT -> {
            right(0.03f, 0.45f)
            right(0.45f, 0.87f)
            bar(0.88f, 0.2f, 0.1f, 0.6f)
        }
        Glyph.SCAN_REV -> {
            left(0.5f, 0.04f)
            left(0.96f, 0.5f)
        }
        Glyph.SCAN_FWD -> {
            right(0.04f, 0.5f)
            right(0.5f, 0.96f)
        }
        Glyph.SLOW_REV -> {
            left(0.6f, 0.08f)
            bar(0.74f, 0.2f, 0.12f, 0.6f)
        }
        Glyph.SLOW_FWD -> {
            bar(0.14f, 0.2f, 0.12f, 0.6f)
            right(0.4f, 0.92f)
        }
        Glyph.EJECT -> {
            drawPath(polygon(0.5f, 0.15f, 0.88f, 0.58f, 0.12f, 0.58f), color)
            bar(0.12f, 0.7f, 0.76f, 0.14f)
        }
    }
}
