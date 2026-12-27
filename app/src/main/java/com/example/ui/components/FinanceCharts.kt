package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.FormatUtils
import com.example.ui.theme.LocalFintechColors
import com.example.ui.theme.MoneySmallStyle

data class DonutSlice(
    val label: String,
    val amount: Double,
    val color: Color,
)

@Composable
fun CategoryDonutChart(
    slices: List<DonutSlice>,
    totalAmount: Double,
    currencyCode: String,
    modifier: Modifier = Modifier,
) {
    val animProgress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "donutAnim",
    )
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    var selectedLabel by remember(slices) { mutableStateOf<String?>(null) }
    val activeSlice = slices.firstOrNull { it.label == selectedLabel }

    if (slices.isEmpty() || totalAmount <= 0.0) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(140.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Add expenses to see category breakdown",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Box(
            modifier = Modifier.size(148.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val baseStroke = 18.dp.toPx()
                val diameter = size.minDimension - baseStroke - 4.dp.toPx()
                val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                val arcSize = Size(diameter, diameter)

                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = baseStroke),
                )

                var startAngle = -90f
                slices.forEach { slice ->
                    val sweep = ((slice.amount / totalAmount).toFloat() * 360f) * animProgress
                    val isSelected = selectedLabel == slice.label
                    val alpha = if (selectedLabel == null || isSelected) 1f else 0.30f
                    val strokeW = if (isSelected) baseStroke + 5.dp.toPx() else baseStroke
                    if (sweep > 0.5f) {
                        drawArc(
                            color = slice.color.copy(alpha = alpha),
                            startAngle = startAngle,
                            sweepAngle = (sweep - 2.5f).coerceAtLeast(1f),
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeW, cap = StrokeCap.Butt),
                        )
                        startAngle += sweep
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = activeSlice?.label ?: "Total",
                    style = MaterialTheme.typography.labelSmall,
                    color = activeSlice?.color ?: MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Text(
                    text = FormatUtils.formatCompactMoney(activeSlice?.amount ?: totalAmount, currencyCode),
                    style = MoneySmallStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            slices.take(5).forEach { slice ->
                val pct = ((slice.amount / totalAmount) * 100).toInt()
                val isSelected = selectedLabel == slice.label
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) slice.color.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable { selectedLabel = if (isSelected) null else slice.label }
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(slice.color),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = slice.label,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "$pct%",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSelected) slice.color else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
        }
    }
}

data class BarComparisonPoint(
    val label: String,
    val primary: Double,
    val secondary: Double = 0.0,
)

@Composable
fun PairedBarChart(
    points: List<BarComparisonPoint>,
    primaryColor: Color,
    secondaryColor: Color,
    showSecondary: Boolean,
    currencyCode: String = "INR",
    modifier: Modifier = Modifier,
) {
    val fintech = LocalFintechColors.current
    val maxVal = points.maxOfOrNull { maxOf(it.primary, if (showSecondary) it.secondary else 0.0) }
        ?.coerceAtLeast(1.0) ?: 1.0
    val anim by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "barAnim",
    )
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    var selectedIdx by remember(points) { mutableStateOf<Int?>(null) }

    Column(modifier = modifier.fillMaxWidth()) {
        AnimatedVisibility(
            visible = selectedIdx != null && selectedIdx!! in points.indices,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            selectedIdx?.takeIf { it in points.indices }?.let { idx ->
                val pt = points[idx]
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, fintech.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = pt.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        if (showSecondary) {
                            Text(
                                text = "In ${FormatUtils.formatMoney(pt.primary, currencyCode)}  •  Out ${FormatUtils.formatMoney(pt.secondary, currencyCode)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Text(
                                text = FormatUtils.formatMoney(pt.primary, currencyCode),
                                style = MoneySmallStyle,
                                color = primaryColor,
                            )
                        }
                    }
                }
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(145.dp),
        ) {
            val h = size.height
            val w = size.width
            for (i in 0..2) {
                val y = h * (i / 3f)
                drawLine(
                    color = gridColor.copy(alpha = 0.45f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx(),
                )
            }

            if (points.isEmpty()) return@Canvas
            val slotW = w / points.size
            val barW = if (showSecondary) (slotW * 0.28f).coerceAtMost(20.dp.toPx())
            else (slotW * 0.48f).coerceAtMost(28.dp.toPx())

            points.forEachIndexed { idx, pt ->
                val centerX = slotW * idx + slotW / 2f
                val alpha = if (selectedIdx == null || selectedIdx == idx) 1f else 0.35f
                val h1 = ((pt.primary / maxVal).toFloat() * (h - 8.dp.toPx()) * anim).coerceAtLeast(3.dp.toPx())
                if (showSecondary) {
                    val h2 = ((pt.secondary / maxVal).toFloat() * (h - 8.dp.toPx()) * anim).coerceAtLeast(3.dp.toPx())
                    val gap = 3.dp.toPx()
                    drawRoundRect(
                        color = primaryColor.copy(alpha = alpha),
                        topLeft = Offset(centerX - barW - gap / 2f, h - h1),
                        size = Size(barW, h1),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                    )
                    drawRoundRect(
                        color = secondaryColor.copy(alpha = alpha),
                        topLeft = Offset(centerX + gap / 2f, h - h2),
                        size = Size(barW, h2),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                    )
                } else {
                    drawRoundRect(
                        color = primaryColor.copy(alpha = alpha),
                        topLeft = Offset(centerX - barW / 2f, h - h1),
                        size = Size(barW, h1),
                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            points.forEachIndexed { idx, pt ->
                val isSelected = selectedIdx == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) primaryColor.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable { selectedIdx = if (isSelected) null else idx }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = pt.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
fun TrendLineChart(
    values: List<Double>,
    labels: List<String>,
    lineColor: Color,
    currencyCode: String = "INR",
    modifier: Modifier = Modifier,
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val fintech = LocalFintechColors.current
    if (values.isEmpty()) return

    var selectedIdx by remember(values, labels) { mutableStateOf<Int?>(null) }

    val minVal = values.minOrNull()?.coerceAtMost(0.0) ?: 0.0
    val maxVal = values.maxOrNull()?.coerceAtLeast(minVal + 1.0) ?: 1.0
    val range = (maxVal - minVal).coerceAtLeast(1.0)

    Column(modifier = modifier.fillMaxWidth()) {
        AnimatedVisibility(
            visible = selectedIdx != null && selectedIdx!! in values.indices,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            selectedIdx?.takeIf { it in values.indices }?.let { idx ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, fintech.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = labels.getOrElse(idx) { "" },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = FormatUtils.formatMoney(values[idx], currencyCode),
                            style = MoneySmallStyle,
                            color = lineColor,
                        )
                    }
                }
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .padding(horizontal = 4.dp),
        ) {
            val h = size.height
            val w = size.width
            for (i in 0..2) {
                val y = h * (i / 2f)
                drawLine(
                    color = gridColor.copy(alpha = 0.4f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            if (values.size < 2) {
                val y = h / 2f
                drawCircle(color = lineColor, radius = 5.dp.toPx(), center = Offset(w / 2f, y))
                return@Canvas
            }
            val stepX = w / (values.size - 1)
            val pts = values.mapIndexed { i, v ->
                val norm = ((v - minVal) / range).toFloat()
                Offset(i * stepX, h - norm * (h - 16.dp.toPx()) - 8.dp.toPx())
            }
            val linePath = Path().apply {
                moveTo(pts.first().x, pts.first().y)
                for (i in 1 until pts.size) {
                    val prev = pts[i - 1]
                    val curr = pts[i]
                    val midX = (prev.x + curr.x) / 2f
                    cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                }
            }
            val fillPath = Path().apply {
                addPath(linePath)
                lineTo(pts.last().x, h)
                lineTo(pts.first().x, h)
                close()
            }
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(lineColor.copy(alpha = if (fintech.isDark) 0.30f else 0.22f), Color.Transparent)
                ),
            )
            drawPath(
                path = linePath,
                color = lineColor,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
            )
            pts.forEachIndexed { idx, p ->
                if (selectedIdx == idx) {
                    drawCircle(color = lineColor.copy(alpha = 0.28f), radius = 10.dp.toPx(), center = p)
                }
                drawCircle(color = lineColor, radius = if (selectedIdx == idx) 5.5.dp.toPx() else 4.dp.toPx(), center = p)
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            labels.forEachIndexed { idx, lbl ->
                val isSelected = selectedIdx == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) lineColor.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable { selectedIdx = if (isSelected) null else idx }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = lbl,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) lineColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
fun ChartLegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium,
        )
    }
}
