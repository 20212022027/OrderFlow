package com.example.orderflow.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun OrderFlowMark(modifier: Modifier = Modifier.size(32.dp)) {
    val primary = MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        fun face(color: Color, vararg points: Pair<Float, Float>) {
            val path = Path().apply {
                moveTo(points[0].first * size.width, points[0].second * size.height)
                points.drop(1).forEach { (x,y) -> lineTo(x * size.width, y * size.height) }
                close()
            }
            drawPath(path, color)
        }
        face(primary.copy(alpha = .75f), .5f to .04f, .96f to .28f, .5f to .53f, .04f to .28f)
        face(primary, .04f to .32f, .48f to .57f, .48f to .96f, .04f to .71f)
        face(primary.copy(alpha = .55f), .52f to .57f, .96f to .32f, .96f to .71f, .52f to .96f)
    }
}

@Composable
fun BrandTitle() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OrderFlowMark()
        Text("OrderFlow", style = MaterialTheme.typography.headlineSmall, maxLines = 1)
    }
}

@Composable
fun IconTile(icon: ImageVector, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.primary) {
    Surface(modifier = modifier.size(42.dp), shape = MaterialTheme.shapes.medium,
        color = tint.copy(alpha = .12f), contentColor = tint) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null, modifier = Modifier.size(23.dp)) }
    }
}

@Composable
fun MoneyHero(title: String, amount: String, caption: String? = null, icon: ImageVector? = null) {
    Box(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge)
        .background(Brush.linearGradient(listOf(Color(0xFF143C79), Color(0xFF2363BD), Color(0xFF163765))))
        .padding(18.dp)) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                icon?.let { IconTile(it, tint = Color.White) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(title, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFD9E8FF))
                    Text(amount, style = MaterialTheme.typography.headlineLarge)
                    caption?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Color(0xFFD9E8FF)) }
                }
            }
        }
    }
}

@Composable
fun ValueLine(label: String, value: String, color: Color = MaterialTheme.colorScheme.onSurface) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = color, textAlign = TextAlign.End)
    }
}
