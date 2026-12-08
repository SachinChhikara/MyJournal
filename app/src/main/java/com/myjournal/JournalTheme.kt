@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.myjournal

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val Paper = Color(0xFFF7F1E6)

// Render darker pencil marks as charcoal and let the journal paper show through the light areas.
private val charcoalArtworkFilter = ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
    0f, 0f, 0f, 0f, 48f,
    0f, 0f, 0f, 0f, 43f,
    0f, 0f, 0f, 0f, 39f,
    -0.45f, -1.1f, -0.15f, 0f, 374f,
)))

@Composable
internal fun CharcoalArtwork(@DrawableRes artwork: Int, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(artwork),
        contentDescription = null,
        modifier = modifier,
        colorFilter = charcoalArtworkFilter,
    )
}

internal fun Modifier.fadeScrollEdges(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val top = (12.dp.toPx() / size.height).coerceIn(0f, .5f)
        val bottom = (1f - 18.dp.toPx() / size.height).coerceIn(.5f, 1f)
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.Transparent,
                top to Color.White,
                bottom to Color.White,
                1f to Color.Transparent
            ),
            blendMode = BlendMode.DstIn
        )
    }
internal val PaperCard = Color(0xFFFFFBF4)
internal val WarmPaper = Color(0xFFFFF0D9)
internal val Ink = Color(0xFF34271F)
internal val MutedInk = Color(0xFF766458)
internal val Sage = Color(0xFF718064)
internal val PaleSage = Color(0xFFE9ECDD)
internal val Terracotta = Color(0xFFB66C4D)
internal val Blush = Color(0xFFF3E3D9)
internal val SoftLine = Color(0xFFE7DBCA)

private val journalColors = lightColorScheme(
    primary = Sage, onPrimary = PaperCard, primaryContainer = PaleSage,
    secondary = Terracotta, secondaryContainer = Blush, onSecondaryContainer = Ink,
    background = Paper, onBackground = Ink,
    surface = PaperCard, onSurface = Ink, surfaceVariant = Color(0xFFF0E7D9),
    onSurfaceVariant = MutedInk, outline = SoftLine, error = Color(0xFF9D453A)
)

internal val JournalHandwriting = FontFamily(Font(R.font.caveat))
internal val JournalReading = FontFamily(Font(R.font.nunito))

@Composable
internal fun JournalTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = journalColors,
        typography = Typography(
            displayLarge = MaterialTheme.typography.displayLarge.copy(fontFamily = JournalHandwriting),
            displayMedium = MaterialTheme.typography.displayMedium.copy(fontFamily = JournalHandwriting),
            displaySmall = MaterialTheme.typography.displaySmall.copy(fontFamily = JournalHandwriting),
            headlineLarge = MaterialTheme.typography.headlineLarge.copy(fontFamily = JournalHandwriting, fontSize = 40.sp, lineHeight = 46.sp),
            headlineMedium = MaterialTheme.typography.headlineMedium.copy(fontFamily = JournalHandwriting, fontSize = 35.sp, lineHeight = 41.sp),
            headlineSmall = MaterialTheme.typography.headlineSmall.copy(fontFamily = JournalHandwriting, fontSize = 31.sp, lineHeight = 37.sp),
            titleLarge = MaterialTheme.typography.titleLarge.copy(fontFamily = JournalHandwriting, fontSize = 29.sp, lineHeight = 35.sp),
            titleMedium = MaterialTheme.typography.titleMedium.copy(fontFamily = JournalHandwriting, fontSize = 25.sp, lineHeight = 31.sp),
            titleSmall = MaterialTheme.typography.titleSmall.copy(fontFamily = JournalHandwriting, fontSize = 22.sp, lineHeight = 28.sp),
            bodyLarge = MaterialTheme.typography.bodyLarge.copy(fontFamily = JournalReading, fontSize = 18.sp, lineHeight = 27.sp),
            bodyMedium = MaterialTheme.typography.bodyMedium.copy(fontFamily = JournalReading, fontSize = 16.sp, lineHeight = 24.sp),
            bodySmall = MaterialTheme.typography.bodySmall.copy(fontFamily = JournalReading, fontSize = 14.sp, lineHeight = 21.sp),
            labelLarge = MaterialTheme.typography.labelLarge.copy(fontFamily = JournalReading, fontSize = 17.sp, lineHeight = 23.sp),
            labelMedium = MaterialTheme.typography.labelMedium.copy(fontFamily = JournalReading, fontSize = 15.sp, lineHeight = 21.sp),
            labelSmall = MaterialTheme.typography.labelSmall.copy(fontFamily = JournalReading, fontSize = 13.sp, lineHeight = 19.sp)
        ),
        shapes = Shapes(
            small = RoundedCornerShape(18.dp),
            medium = RoundedCornerShape(26.dp),
            large = RoundedCornerShape(32.dp)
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
internal fun PaintedSprig(modifier: Modifier = Modifier) {
    Image(painter = painterResource(R.drawable.botanical_reference), contentDescription = null,
        modifier = modifier, contentScale = ContentScale.Fit)
}

@Composable
internal fun PaperTexture(modifier: Modifier = Modifier, tint: Color = WarmPaper, alpha: Float = .88f) {
    Image(painter = painterResource(R.drawable.paper_texture), contentDescription = null,
        modifier = modifier, alpha = alpha, colorFilter = ColorFilter.tint(tint, BlendMode.Multiply),
        contentScale = ContentScale.Crop)
}

@Composable
internal fun PaperCardSurface(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier, color = PaperCard, shape = RoundedCornerShape(28.dp), shadowElevation = 4.dp,
        border = BorderStroke(1.dp, SoftLine.copy(alpha = .7f))) {
        Box {
            PaperTexture(Modifier.matchParentSize(), tint = PaperCard, alpha = .92f)
            Column(Modifier.padding(18.dp), content = content)
        }
    }
}

@Composable
internal fun JournalNavIcon(route: String, selected: Boolean, modifier: Modifier = Modifier) {
    val color = if (selected) Sage else MutedInk
    Canvas(modifier.size(25.dp)) {
        fun point(x: Float, y: Float) = Offset(size.width * x, size.height * y)
        val line = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (route) {
            "gratitude" -> {
                val heart = Path().apply {
                    moveTo(size.width * .5f, size.height * .86f)
                    cubicTo(size.width * .35f, size.height * .73f, size.width * .13f, size.height * .55f, size.width * .13f, size.height * .35f)
                    cubicTo(size.width * .13f, size.height * .12f, size.width * .39f, size.height * .08f, size.width * .5f, size.height * .29f)
                    cubicTo(size.width * .61f, size.height * .08f, size.width * .87f, size.height * .12f, size.width * .87f, size.height * .35f)
                    cubicTo(size.width * .87f, size.height * .55f, size.width * .65f, size.height * .73f, size.width * .5f, size.height * .86f)
                    close()
                }
                drawPath(heart, color, style = line)
            }
            "home" -> {
                val roof = Path().apply {
                    moveTo(size.width * .12f, size.height * .46f)
                    quadraticTo(size.width * .31f, size.height * .28f, size.width * .5f, size.height * .13f)
                    quadraticTo(size.width * .69f, size.height * .29f, size.width * .89f, size.height * .46f)
                }
                drawPath(roof, color, style = line)
                val walls = Path().apply {
                    moveTo(size.width * .22f, size.height * .42f)
                    lineTo(size.width * .22f, size.height * .87f)
                    quadraticTo(size.width * .5f, size.height * .9f, size.width * .78f, size.height * .87f)
                    lineTo(size.width * .78f, size.height * .42f)
                }
                drawPath(walls, color, style = line)
                drawLine(color, point(.43f, .88f), point(.43f, .63f), line.width, cap = StrokeCap.Round)
                drawLine(color, point(.43f, .63f), point(.58f, .63f), line.width, cap = StrokeCap.Round)
                drawLine(color, point(.58f, .63f), point(.58f, .88f), line.width, cap = StrokeCap.Round)
            }
            "calendar" -> {
                drawRoundRect(color, topLeft = point(.13f, .22f), size = androidx.compose.ui.geometry.Size(size.width * .74f, size.height * .66f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()), style = line)
                drawLine(color, point(.13f, .42f), point(.87f, .42f), line.width, cap = StrokeCap.Round)
                drawLine(color, point(.32f, .12f), point(.32f, .3f), line.width, cap = StrokeCap.Round)
                drawLine(color, point(.68f, .12f), point(.68f, .3f), line.width, cap = StrokeCap.Round)
                listOf(.3f to .58f, .52f to .58f, .72f to .58f, .3f to .75f, .52f to .75f).forEach { (x, y) ->
                    drawCircle(color, radius = 1.1.dp.toPx(), center = point(x, y))
                }
            }
            "entries" -> {
                val page = Path().apply {
                    moveTo(size.width * .2f, size.height * .12f)
                    lineTo(size.width * .66f, size.height * .12f)
                    lineTo(size.width * .82f, size.height * .28f)
                    lineTo(size.width * .82f, size.height * .88f)
                    lineTo(size.width * .2f, size.height * .88f)
                    close()
                }
                drawPath(page, color, style = line)
                drawLine(color, point(.32f, .46f), point(.7f, .46f), line.width, cap = StrokeCap.Round)
                drawLine(color, point(.32f, .59f), point(.7f, .59f), line.width, cap = StrokeCap.Round)
                drawLine(color, point(.32f, .72f), point(.61f, .72f), line.width, cap = StrokeCap.Round)
            }
            else -> {
                drawRoundRect(color, topLeft = point(.19f, .13f), size = androidx.compose.ui.geometry.Size(size.width * .65f, size.height * .75f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()), style = line)
                drawLine(color, point(.31f, .13f), point(.31f, .88f), line.width, cap = StrokeCap.Round)
                drawLine(color, point(.4f, .42f), point(.72f, .42f), line.width, cap = StrokeCap.Round)
                drawLine(color, point(.4f, .53f), point(.64f, .53f), line.width, cap = StrokeCap.Round)
            }
        }
    }
}

@Composable
internal fun JournalPlusIcon(modifier: Modifier = Modifier, color: Color = Sage) {
    Canvas(modifier.size(20.dp)) {
        drawLine(color, Offset(size.width * .13f, size.height * .51f), Offset(size.width * .87f, size.height * .49f),
            strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
        drawLine(color, Offset(size.width * .49f, size.height * .13f), Offset(size.width * .52f, size.height * .87f),
            strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
    }
}

@Composable
internal fun JournalArrowIcon(modifier: Modifier = Modifier, color: Color = PaperCard) {
    Canvas(modifier.size(23.dp)) {
        val width = 1.8.dp.toPx()
        drawLine(color, Offset(size.width * .08f, size.height * .51f), Offset(size.width * .89f, size.height * .49f), width, cap = StrokeCap.Round)
        drawLine(color, Offset(size.width * .64f, size.height * .24f), Offset(size.width * .89f, size.height * .49f), width, cap = StrokeCap.Round)
        drawLine(color, Offset(size.width * .89f, size.height * .49f), Offset(size.width * .63f, size.height * .76f), width, cap = StrokeCap.Round)
    }
}

@Composable
internal fun JournalPrimaryButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    Surface(onClick = onClick, modifier = modifier, enabled = enabled, shape = CircleShape,
        color = if (enabled) Sage else PaleSage,
        contentColor = if (enabled) PaperCard else MutedInk,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, if (enabled) Sage.copy(alpha = .55f) else SoftLine)) {
        Box(contentAlignment = androidx.compose.ui.Alignment.Center) {
            PaperTexture(Modifier.matchParentSize(), tint = if (enabled) Sage else PaleSage, alpha = .95f)
            Row(Modifier.padding(horizontal = 24.dp, vertical = 12.dp).heightIn(min = 32.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, content = content)
        }
    }
}

@Composable
internal fun JournalSoftButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    Surface(onClick = onClick, modifier = modifier, enabled = enabled, shape = CircleShape,
        color = PaleSage, contentColor = Ink, shadowElevation = 1.dp,
        border = BorderStroke(1.dp, Sage.copy(alpha = .15f))) {
        Box(contentAlignment = androidx.compose.ui.Alignment.Center) {
            PaperTexture(Modifier.matchParentSize(), tint = PaleSage, alpha = .93f)
            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp).heightIn(min = 32.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, content = content)
        }
    }
}

@Composable
internal fun JournalNotice(message: String, modifier: Modifier = Modifier) {
    Surface(modifier.semantics { liveRegion = LiveRegionMode.Polite },
        color = Blush, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, SoftLine)) {
        Text(message, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            color = Ink, style = MaterialTheme.typography.bodyMedium)
    }
}
