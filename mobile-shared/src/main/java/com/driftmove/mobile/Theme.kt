package com.driftmove.mobile

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.size
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp

val DriftOrange = Color(0xFFF26B21)
val DriftTint = Color(0xFFFFF1E8)
val DriftAmber = Color(0xFFFFA000)
val DriftGreen = Color(0xFF1FA35C)
val DriftRed = Color(0xFFE5484D)
val DriftPurple = Color(0xFF7A3FD1)

@Composable
fun DriftTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) darkColorScheme(
        primary = Color(0xFFFF9B62), background = Color(0xFF14151A),
        surface = Color(0xFF20222A), secondary = DriftAmber
    ) else lightColorScheme(
        primary = DriftOrange, background = Color(0xFFF5F6F8),
        surface = Color.White, onSurface = Color(0xFF1F2430), secondary = DriftAmber
    )
    MaterialTheme(colorScheme = colors, content = content)
}

@Composable
fun VehicleArt(name: String, modifier: Modifier = Modifier.size(72.dp, 42.dp)) {
    Canvas(modifier) {
        scale(size.width / 100f, size.height / 60f, pivot = Offset.Zero) {
            val bike = name.contains("bike", true) || name.contains("motor", true)
            val three = name.contains("3") || name.contains("three", true)
            val long = name.contains("14") || name.contains("17") || name.contains("407")
            val rear = if (three) 38f else if (long) 64f else 53f
            if (bike) {
                drawRoundRect(DriftAmber, Offset(13f, 15f), Size(26f, 18f), CornerRadius(3f))
                drawLine(DriftOrange, Offset(30f, 38f), Offset(65f, 24f), 6f)
                drawLine(DriftOrange, Offset(65f, 24f), Offset(77f, 40f), 4f)
            } else {
                drawRoundRect(DriftAmber, Offset(5f, 9f), Size(rear, 31f), CornerRadius(4f))
                val cab = Path().apply {
                    moveTo(rear + 5f, 19f); lineTo(80f, 19f); lineTo(95f, 32f)
                    lineTo(95f, 42f); lineTo(rear + 5f, 42f); close()
                }
                drawPath(cab, DriftOrange)
                val glass = Path().apply {
                    moveTo(rear + 10f, 22f); lineTo(78f, 22f); lineTo(86f, 30f)
                    lineTo(rear + 10f, 30f); close()
                }
                drawPath(glass, Color(0xFF334454))
            }
            val wheelY = 44f
            listOf(22f, 78f).forEach { x ->
                drawCircle(Color(0xFF292B30), 8f, Offset(x, wheelY))
                drawCircle(Color(0xFFBFC5CD), 3.5f, Offset(x, wheelY))
            }
        }
    }
}

