package com.juananzzz.resonus.wear.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.wear.compose.material3.Text
import com.juananzzz.resonus.wear.R

/** Phosphor, from the subset Resonus ships: Regular for actions, Fill for play and "on". */
private val PhosphorRegular = FontFamily(Font(R.font.phosphor_regular))
private val PhosphorFill = FontFamily(Font(R.font.phosphor_fill))

enum class Glyph(val codepoint: Int, val fill: Boolean) {
    Play(0xE3D0, true),
    Pause(0xE39E, true),
    SkipBack(0xE5A4, true),
    SkipForward(0xE5A6, true),
    Heart(0xE2A8, false),
    HeartFill(0xE2A8, true),
    Shuffle(0xE422, false),
    Repeat(0xE3F6, false),
    RepeatOnce(0xE3F8, false),
    Queue(0xE6AC, false),
    Speaker(0xE450, false),
    Phone(0xE1E0, false),
    Cloud(0xE1AA, false),
    CloudDown(0xE1AC, false),
    Vinyl(0xECAC, true),
    More(0xE1FE, false),
    Search(0xE30C, false),
    Books(0xE758, false),
    Person(0xE4C2, false),
    Sparkle(0xE6A2, false),
    Moon(0xE330, false),
    Clock(0xE19A, false),
    MusicNote(0xE33C, false),
    XCircle(0xE4F8, false),
}

/** One Phosphor glyph, drawn at [size] in [color]. Decorative unless [label] is set. */
@Composable
fun PhosphorIcon(
    glyph: Glyph,
    size: Dp,
    color: Color,
    modifier: Modifier = Modifier,
    label: String? = null,
) {
    val fontSize = with(LocalDensity.current) { size.toSp() }
    Box(
        modifier = modifier
            .size(size)
            .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = String(Character.toChars(glyph.codepoint)),
            color = color,
            style = TextStyle(
                fontFamily = if (glyph.fill) PhosphorFill else PhosphorRegular,
                fontSize = fontSize,
                lineHeight = fontSize,
            ),
        )
    }
}
