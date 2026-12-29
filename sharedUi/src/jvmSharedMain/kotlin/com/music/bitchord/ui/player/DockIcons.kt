package com.music.bitchord.ui.player

import com.music.bitchord.ui.icons.BitChordIcons

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser

// Original view boxes and outlines from navigation/TabIcon, MiniPlayer and player/Icons.
private fun outline(data: String) = PathParser().parsePathString(data).toPath()
private val home = outline("M4 16q0-1.9 1.6-3.2L17.3 3a4.2 4.2 0 0 1 5.4 0l11.7 9.8Q36 14.1 36 16v14.4q0 3.6-3.6 3.6H24V23.7q0-1.6-1.6-1.6h-4.8q-1.6 0-1.6 1.6V34H7.6Q4 34 4 30.4Z")
private val ambient = outline(BitChordIcons.AMBIENT_PATH)
private val radio = outline("M14.5 13a7.4 7.4 0 0 0 0 10m11-10a7.4 7.4 0 0 1 0 10 M10.3 9.1a13.1 13.1 0 0 0 0 17.8M29.7 9.1a13.1 13.1 0 0 1 0 17.8 M6.2 5.3a18.8 18.8 0 0 0 0 25.4M33.8 5.3a18.8 18.8 0 0 1 0 25.4")
private val library = outline("M13 2q0-2 2.5-2h9Q27 0 27 2ZM10 6q0-2.4 3-2.4h14q3 0 3 2.4Z M11 9h18q4.5 0 4.5 4.5v18Q33.5 36 29 36H11q-4.5 0-4.5-4.5v-18Q6.5 9 11 9Z M25.8 14.2l-8.5 1.9q-1.1.25-1.1 1.5v8l-1.9.5c-3.8.8-3.4 5.1-.3 5.1 2.2 0 3.7-1.4 3.7-3.5v-6.9l7.3-1.6v4.4l-1.8.4c-3.8.8-3.3 5-.4 5 2.2 0 3.8-1.4 3.8-3.6V15q0-1-.8-.8Z").apply { fillType = PathFillType.EvenOdd }
private val handle = outline("m25.4 23.4 7.9 7.9")
private val play = outline("M1 3.5Q1-.6 4.6 1.4l14 8q3.3 1.9 0 3.8l-14 8Q1 23 1 19Z")
private val notes = outline("M14.4.8 5.8 2.7q-1.5.3-1.5 1.8v9.7l-1.8.4C-1.2 15.4-.5 20 2.6 19.4q3.3-.5 3.3-3.9V7.2l8-1.8v6.8l-1.9.4c-3.8.8-3.2 5.5.1 4.8q3.4-.5 3.4-3.9V2Q15.5.6 14.4.8Z")
private val star = outline("M12 2l2.8 6.8 7.2.5-5.6 4.8 1.9 7.1-6.3-4-6.3 4 1.9-7.1L2 9.3l7.2-.5Z")
private val cast = outline("M2 6V3h20v18h-7M2 10a11 11 0 0 1 11 11M2 15a6 6 0 0 1 6 6M2 20l1 1")
private val queue = outline("M7.5 5H21M7.5 12H21M7.5 19H21")
private val lyrics = outline("M5 3H19Q22 3 22 6V15Q22 18 19 18H12L7 22V18H5Q2 18 2 15V6Q2 3 5 3Z")
private val quotes = outline("M7 13q3-1 2-3a2 2 0 1 1 2-2q1 4-4 6Zm6 0q3-1 2-3a2 2 0 1 1 2-2q1 4-4 6Z")
private val previous = outline("M2 19q-3 2 0 4l18 10q3 2 3-2v-9l19 11q3 2 3-2V11q0-4-3-2L23 20v-9q0-4-3-2Z")
private val bigPlay = outline("M5 5Q5-1 11 2L42 18Q48 21 42 24L11 40Q5 43 5 37Z")

private fun stroke(width: Float) = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)

private fun DrawScope.drawRadio(ink: Color) {
    drawCircle(ink, 3f, Offset(20f,18f))
    drawPath(radio, ink, style = stroke(2.35f))
}

@Composable
internal fun TabGlyph(index: Int, ink: Color, modifier: Modifier) = Canvas(modifier) {
    scale(size.width / 40, size.height / 36, Offset.Zero) {
        when (index) {
            0 -> drawPath(home, ink)
            1 -> for (x in listOf(6f, 21.2f)) for (y in listOf(4f, 19.2f)) {
                drawRoundRect(ink, Offset(x,y), Size(12.8f,12.8f), CornerRadius(3.1f))
            }
            2 -> drawPath(ambient, ink)
            3 -> drawPath(library, ink)
            4 -> {
                drawCircle(ink, 10.8f, Offset(17.2f,15.2f), style = stroke(3.1f))
                drawPath(handle, ink, style = stroke(3.9f))
            }
        }
    }
}

internal enum class Glyph(val w: Int = 26, val h: Int = 26) {
    Notes(16,20), Play(21,22), Pause(21,22), Radio(40,36),
    Previous(46,42), BigPlay(46,42), BigPause(46,42), Next(46,42),
    Star, Dots, Lyrics, Cast, Queue
}

@Composable
internal fun PlayerGlyph(icon: Glyph, modifier: Modifier, ink: Color = Color.White, filled: Boolean = false) =
    Canvas(modifier) {
        val factor = minOf(size.width / icon.w, size.height / icon.h)
        translate((size.width - icon.w * factor) / 2, (size.height - icon.h * factor) / 2) {
            scale(factor, factor, Offset.Zero) {
                when (icon) {
                    Glyph.Notes -> drawPath(notes, ink)
                    Glyph.Play -> drawPath(play, ink)
                    Glyph.Radio -> drawRadio(ink)
                    Glyph.Pause -> for (x in listOf(2f,13f)) {
                        drawRoundRect(ink, Offset(x,1f), Size(6f,20f), CornerRadius(1.6f))
                    }
                    Glyph.Previous -> drawPath(previous, ink)
                    Glyph.Next -> scale(-1f,1f,Offset(23f,21f)) { drawPath(previous, ink) }
                    Glyph.BigPlay -> drawPath(bigPlay, ink)
                    Glyph.BigPause -> for (x in listOf(7f,26f)) {
                        drawRoundRect(ink, Offset(x,1f), Size(13.5f,40f), CornerRadius(4f))
                    }
                    else -> translate(1f,1f) {
                        when (icon) {
                            Glyph.Dots -> for (y in listOf(5f,12f,19f)) drawCircle(ink, 2f, Offset(12f,y))
                            Glyph.Queue -> {
                                drawPath(queue, ink, style = stroke(2.75f))
                                for (y in listOf(5f,12f,19f)) drawCircle(ink, 1.65f, Offset(2.2f,y))
                            }
                            Glyph.Lyrics -> {
                                drawPath(lyrics, ink, style = stroke(2.25f))
                                drawPath(quotes, ink)
                            }
                            Glyph.Cast -> drawPath(cast, ink, style = stroke(2.25f))
                            else -> {
                                if (filled) drawPath(star, ink)
                                drawPath(star, ink, style = stroke(2.25f))
                            }
                        }
                    }
                }
            }
        }
    }
