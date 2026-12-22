package com.markjbc.batterysaver

import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) darkColorScheme(
        primary = Color(0xFFAFBBFF), onPrimary = Color(0xFF17235F), primaryContainer = Color(0xFF2B3875), onPrimaryContainer = Color(0xFFDEE2FF),
        secondaryContainer = Color(0xFF2B3875), background = Color(0xFF12162A), surface = Color(0xFF12162A),
        surfaceContainer = Color(0xFF191E36), surfaceContainerLow = Color(0xFF1D2340)
    ) else lightColorScheme(
        primary = Color(0xFF4455B8), primaryContainer = Color(0xFFDDE2FF), onPrimaryContainer = Color(0xFF14215C),
        secondaryContainer = Color(0xFFDDE2FF), background = Color(0xFFF5F6FC), surface = Color(0xFFF5F6FC),
        surfaceContainer = Color(0xFFECEEF9), surfaceContainerLow = Color.White
    )
    MaterialTheme(colors, content = content)
}

@Composable
fun Item(title: String, desc: String, onClick: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}) {
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), shape = RoundedCornerShape(18.dp)) {
        Row((if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(desc, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            trailing()
        }
    }
}

@Composable
fun Header(text: String) = Text(text, Modifier.padding(start = 24.dp, top = 20.dp, bottom = 8.dp), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)

// The signature element: a ten-cell battery that fills with the real charge level.
@Composable
fun Gauge(level: Int, detail: String, temps: List<Float>) {
    val fill = if (level <= 20) Color(0xFFE0533D) else if (level <= 45) Color(0xFFE59A1F) else Color(0xFF1F9D7A)
    val empty = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = .12f)
    val line = MaterialTheme.colorScheme.primary
    Card(Modifier.fillMaxWidth().padding(16.dp), shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(24.dp)) {
            Text("$level%", fontSize = 84.sp, fontFamily = FontFamily(Typeface.create("sans-serif-condensed", Typeface.BOLD)))
            Canvas(Modifier.fillMaxWidth().height(48.dp)) {
                val gap = 4.dp.toPx()
                val w = (size.width - gap * 9) / 10
                repeat(10) { drawRoundRect(if (it < (level + 5) / 10) fill else empty, Offset(it * (w + gap), 0f), Size(w, size.height), CornerRadius(6.dp.toPx())) }
            }
            Text(detail, Modifier.padding(top = 16.dp))
            if (temps.size > 1) {
                Text("Temperature while open", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.labelMedium)
                Canvas(Modifier.fillMaxWidth().height(40.dp)) {
                    val low = temps.min() - 1
                    val span = temps.max() + 1 - low
                    fun point(i: Int) = Offset(size.width * i / (temps.size - 1), size.height * (1 - (temps[i] - low) / span))
                    for (i in 1 until temps.size) drawLine(line, point(i - 1), point(i), 3.dp.toPx())
                }
            }
        }
    }
}
