package com.myjournal

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

internal val Paper = Color(0xFFF7F1E6)
internal val PaperCard = Color(0xFFFFFBF4)
internal val Ink = Color(0xFF34271F)
internal val MutedInk = Color(0xFF766458)
internal val Sage = Color(0xFF667355)
internal val PaleSage = Color(0xFFE4E9DA)
internal val Terracotta = Color(0xFFB66C4D)
internal val SoftLine = Color(0xFFE7DBCA)

private val journalColors = lightColorScheme(
    primary = Sage, onPrimary = PaperCard, primaryContainer = PaleSage,
    secondary = Terracotta, background = Paper, onBackground = Ink,
    surface = PaperCard, onSurface = Ink, surfaceVariant = Color(0xFFF0E7D9),
    onSurfaceVariant = MutedInk, outline = SoftLine, error = Color(0xFF9D453A)
)

@Composable
internal fun JournalTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = journalColors,
        typography = Typography(
            headlineLarge = MaterialTheme.typography.headlineLarge.copy(fontFamily = FontFamily.Serif, color = Ink),
            headlineMedium = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Serif, color = Ink),
            headlineSmall = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Serif, color = Ink),
            titleLarge = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Serif, color = Ink),
            titleMedium = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Serif, color = Ink)
        ),
        shapes = Shapes(
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(20.dp),
            large = RoundedCornerShape(28.dp)
        ),
        content = content
    )
}

@Composable
internal fun BotanicalSprig(modifier: Modifier = Modifier, color: Color = Sage) {
    Canvas(modifier) {
        val stem = Path().apply {
            moveTo(size.width * .18f, size.height * .92f)
            cubicTo(size.width * .45f, size.height * .65f, size.width * .38f, size.height * .25f, size.width * .72f, size.height * .06f)
        }
        drawPath(stem, color, style = Stroke(width = 2.dp.toPx()))
        listOf(
            .37f to .68f, .49f to .53f, .43f to .38f, .61f to .25f, .66f to .12f
        ).forEachIndexed { index, (x, y) ->
            val right = index % 2 == 0
            val leaf = Path().apply {
                moveTo(size.width * x, size.height * y)
                quadraticTo(size.width * (x + if (right) .22f else -.22f), size.height * (y - .18f), size.width * (x + if (right) .26f else -.26f), size.height * (y - .09f))
                quadraticTo(size.width * (x + if (right) .14f else -.14f), size.height * (y + .01f), size.width * x, size.height * y)
            }
            drawPath(leaf, color.copy(alpha = .78f))
        }
        drawCircle(Terracotta.copy(alpha = .35f), radius = 6.dp.toPx(), center = Offset(size.width * .75f, size.height * .08f))
    }
}

@Composable
internal fun PaperCardSurface(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier, color = PaperCard, shape = RoundedCornerShape(24.dp), shadowElevation = 2.dp) {
        Column(Modifier.padding(16.dp), content = content)
    }
}
