package com.example.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.ForestBackdropBright
import com.example.ui.theme.ForestBackdropRich
import com.example.ui.theme.ForestHeroMid
import com.example.ui.theme.ForestHeroTop
import com.example.ui.theme.GoldLight
import com.example.ui.theme.GoogleBlue
import com.example.ui.theme.GoogleGreen
import com.example.ui.theme.GoogleRed
import com.example.ui.theme.GoogleYellow
import com.example.ui.theme.RibbonGoldBright
import com.example.ui.theme.RibbonGoldDeep
import com.example.ui.theme.RibbonGoldRich

@Composable
internal fun AuthScenicBackdrop(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Lower vibrant green backdrop
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(ForestBackdropBright, ForestBackdropRich, ForestHeroTop),
                startY = h * 0.28f,
                endY = h,
            ),
        )

        // Subtle luminous sun glow behind lower horizon
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(RibbonGoldBright.copy(alpha = 0.22f), Color.Transparent),
                center = Offset(w * 0.5f, h * 0.78f),
                radius = w * 0.75f,
            ),
            center = Offset(w * 0.5f, h * 0.78f),
            radius = w * 0.75f,
        )

        // Top deep emerald hero canvas with sweeping curved bottom edge
        val heroBottomY = (h * 0.36f).coerceAtLeast(250.dp.toPx())
        val heroPath = Path().apply {
            moveTo(0f, 0f)
            lineTo(w, 0f)
            lineTo(w, heroBottomY - 26.dp.toPx())
            cubicTo(
                w * 0.68f, heroBottomY + 18.dp.toPx(),
                w * 0.34f, heroBottomY - 38.dp.toPx(),
                0f, heroBottomY - 8.dp.toPx(),
            )
            close()
        }
        drawPath(
            path = heroPath,
            brush = Brush.verticalGradient(
                colors = listOf(ForestHeroTop, ForestHeroMid),
                startY = 0f,
                endY = heroBottomY,
            ),
        )

        // Decorative subtle translucent emerald swooshes in top hero
        val topArc = Path().apply {
            moveTo(0f, 0f)
            lineTo(w * 0.42f, 0f)
            cubicTo(w * 0.25f, 70.dp.toPx(), w * 0.14f, 110.dp.toPx(), 0f, 130.dp.toPx())
            close()
        }
        drawPath(topArc, color = ForestBackdropBright.copy(alpha = 0.25f))

        // Metallic golden wave ribbon separating top hero and lower body
        val goldRibbon = Path().apply {
            moveTo(0f, heroBottomY - 12.dp.toPx())
            cubicTo(
                w * 0.34f, heroBottomY - 42.dp.toPx(),
                w * 0.68f, heroBottomY + 14.dp.toPx(),
                w, heroBottomY - 30.dp.toPx(),
            )
            lineTo(w, heroBottomY - 16.dp.toPx())
            cubicTo(
                w * 0.68f, heroBottomY + 28.dp.toPx(),
                w * 0.34f, heroBottomY - 26.dp.toPx(),
                0f, heroBottomY + 4.dp.toPx(),
            )
            close()
        }
        drawPath(
            path = goldRibbon,
            brush = Brush.horizontalGradient(
                colors = listOf(RibbonGoldDeep, RibbonGoldBright, RibbonGoldRich, RibbonGoldBright),
            ),
        )

        // Decorative skyline & unity friends silhouette above bottom footer
        val horizonY = h - 68.dp.toPx()
        drawSkylineAndFriends(w = w, baselineY = horizonY)

        // Bottom deep forest wave footer with gold highlight edge
        val footerPath = Path().apply {
            moveTo(0f, h - 72.dp.toPx())
            cubicTo(
                w * 0.32f, h - 94.dp.toPx(),
                w * 0.68f, h - 54.dp.toPx(),
                w, h - 78.dp.toPx(),
            )
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(
            path = footerPath,
            brush = Brush.verticalGradient(
                colors = listOf(ForestHeroMid, ForestHeroTop),
                startY = h - 90.dp.toPx(),
                endY = h,
            ),
        )

        val footerGoldTrim = Path().apply {
            moveTo(0f, h - 72.dp.toPx())
            cubicTo(
                w * 0.32f, h - 94.dp.toPx(),
                w * 0.68f, h - 54.dp.toPx(),
                w, h - 78.dp.toPx(),
            )
        }
        drawPath(
            path = footerGoldTrim,
            brush = Brush.horizontalGradient(
                colors = listOf(RibbonGoldRich, RibbonGoldBright, RibbonGoldDeep),
            ),
            style = Stroke(width = 3.dp.toPx()),
        )
    }
}

private fun DrawScope.drawSkylineAndFriends(w: Float, baselineY: Float) {
    // Distant soft green skyline bars
    val skylineColor = ForestBackdropRich.copy(alpha = 0.28f)
    val barWidths = listOf(14f, 18f, 12f, 22f, 15f, 20f, 13f, 18f, 14f, 20f, 16f)
    val barHeights = listOf(38f, 54f, 32f, 64f, 44f, 58f, 36f, 50f, 42f, 60f, 34f)
    var x = w * 0.14f
    barWidths.forEachIndexed { i, bw ->
        val bh = barHeights[i].dp.toPx() * 0.55f
        val bwPx = bw.dp.toPx() * 0.65f
        drawRect(
            color = skylineColor,
            topLeft = Offset(x, baselineY - bh - 12.dp.toPx()),
            size = Size(bwPx, bh + 12.dp.toPx()),
        )
        x += bwPx + 5.dp.toPx()
        if (x > w * 0.86f) return@forEachIndexed
    }

    // 5 friends standing together in unity silhouette
    val silhouetteColor = ForestHeroMid.copy(alpha = 0.72f)
    val centerX = w * 0.5f
    val spacing = 22.dp.toPx()
    val offsets = listOf(-2f, -1f, 0f, 1f, 2f)
    offsets.forEachIndexed { idx, factor ->
        val cx = centerX + factor * spacing
        val heightFactor = if (idx == 2) 1.06f else if (idx == 1 || idx == 3) 1.0f else 0.94f
        val headY = baselineY - 38.dp.toPx() * heightFactor
        drawCircle(
            color = silhouetteColor,
            radius = 5.5.dp.toPx(),
            center = Offset(cx, headY),
        )
        drawRoundRect(
            color = silhouetteColor,
            topLeft = Offset(cx - 7.5.dp.toPx(), headY + 6.dp.toPx()),
            size = Size(15.dp.toPx(), 26.dp.toPx() * heightFactor),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(5.dp.toPx(), 5.dp.toPx()),
        )
        // Outer friends raising celebration hands
        if (idx == 0) {
            drawLine(
                color = silhouetteColor,
                start = Offset(cx - 5.dp.toPx(), headY + 10.dp.toPx()),
                end = Offset(cx - 14.dp.toPx(), headY - 8.dp.toPx()),
                strokeWidth = 3.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
        } else if (idx == 4) {
            drawLine(
                color = silhouetteColor,
                start = Offset(cx + 5.dp.toPx(), headY + 10.dp.toPx()),
                end = Offset(cx + 14.dp.toPx(), headY - 8.dp.toPx()),
                strokeWidth = 3.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
    // Linking arms bar across the friends
    drawLine(
        color = silhouetteColor,
        start = Offset(centerX - 2.2f * spacing, baselineY - 26.dp.toPx()),
        end = Offset(centerX + 2.2f * spacing, baselineY - 26.dp.toPx()),
        strokeWidth = 4.dp.toPx(),
        cap = StrokeCap.Round,
    )
}

@Composable
internal fun HeroLogoWithLaurel(
    logoSize: Dp = 114.dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.size(width = logoSize + 76.dp, height = logoSize + 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f + 2.dp.toPx()
            val radius = logoSize.toPx() / 2f + 14.dp.toPx()

            // Soft golden halo behind emblem
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(RibbonGoldBright.copy(alpha = 0.42f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = radius + 16.dp.toPx(),
                ),
                center = Offset(cx, cy),
                radius = radius + 16.dp.toPx(),
            )

            // Draw golden laurel leaves curving on both left & right sides
            val leafCount = 9
            for (side in listOf(-1f, 1f)) {
                for (i in 0 until leafCount) {
                    val t = i / (leafCount - 1f)
                    val angleDeg = (128f - t * 92f)
                    val rad = Math.toRadians(angleDeg.toDouble())
                    val lx = cx + side * (radius + 4.dp.toPx()) * kotlin.math.sin(rad).toFloat()
                    val ly = cy + (radius + 4.dp.toPx()) * kotlin.math.cos(rad).toFloat()
                    rotate(degrees = side * (angleDeg - 35f), pivot = Offset(lx, ly)) {
                        drawOval(
                            brush = Brush.linearGradient(listOf(RibbonGoldBright, RibbonGoldRich)),
                            topLeft = Offset(lx - 4.dp.toPx(), ly - 8.dp.toPx()),
                            size = Size(8.dp.toPx(), 15.dp.toPx()),
                        )
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.size(logoSize),
            shape = CircleShape,
            color = Color.White,
            border = BorderStroke(3.dp, GoldLight),
            shadowElevation = 14.dp,
        ) {
            Image(
                painter = painterResource(id = R.drawable.somiti_logo),
                contentDescription = "ভবিষ্যৎ সঞ্চয় বন্ধু মহল সমিতি লোগো",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
internal fun GoogleLogoGlyph(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.size(34.dp),
        shape = CircleShape,
        color = Color.White,
        shadowElevation = 2.dp,
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(7.dp)) {
            val stroke = size.width * 0.22f
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(inset, inset)

            // Red top arc
            drawArc(
                color = GoogleRed,
                startAngle = -145f,
                sweepAngle = 105f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Butt),
            )
            // Yellow left arc
            drawArc(
                color = GoogleYellow,
                startAngle = 145f,
                sweepAngle = 70f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Butt),
            )
            // Green bottom arc
            drawArc(
                color = GoogleGreen,
                startAngle = 38f,
                sweepAngle = 107f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Butt),
            )
            // Blue right arc
            drawArc(
                color = GoogleBlue,
                startAngle = -5f,
                sweepAngle = 52f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Butt),
            )
            // Blue horizontal G crossbar
            drawLine(
                color = GoogleBlue,
                start = Offset(size.width * 0.50f, size.height * 0.50f),
                end = Offset(size.width * 0.96f, size.height * 0.50f),
                strokeWidth = stroke,
                cap = StrokeCap.Butt,
            )
        }
    }
}

@Composable
internal fun HeroGoldSubtitle(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            thickness = 1.dp,
            color = RibbonGoldBright.copy(alpha = 0.65f),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = RibbonGoldBright,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.width(10.dp))
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            thickness = 1.dp,
            color = RibbonGoldBright.copy(alpha = 0.65f),
        )
    }
}

@Composable
internal fun UnityBottomFooter(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            HorizontalDivider(
                modifier = Modifier.width(34.dp),
                thickness = 1.dp,
                color = Color.White.copy(alpha = 0.55f),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "সুন্দর আগামী গড়ার প্রত্যয়ে...",
                style = MaterialTheme.typography.titleSmall,
                fontStyle = FontStyle.Italic,
                color = Color.White.copy(alpha = 0.95f),
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.width(10.dp))
            HorizontalDivider(
                modifier = Modifier.width(34.dp),
                thickness = 1.dp,
                color = Color.White.copy(alpha = 0.55f),
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "ফুলপুর, ময়মনসিংহ • নিরাপত্তা ও বিশ্বস্ততা",
            style = MaterialTheme.typography.labelSmall,
            color = GoldLight.copy(alpha = 0.8f),
        )
    }
}
