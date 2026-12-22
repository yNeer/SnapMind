package com.snapmind.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Custom SnapMind Vector Logo Mark (Crop Brackets + Nano-Amber & Electric-Blue AI Prism).
 */
@Composable
fun SnapMindLogoMark(
    size: Dp = 56.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val pad = w * 0.14f
        val arm = w * 0.20f
        val stroke = w * 0.075f

        drawRoundRect(
            brush = Brush.linearGradient(
                listOf(Color(0xFF0F172A), Color(0xFF1E293B))
            ),
            cornerRadius = CornerRadius(w * 0.28f, w * 0.28f)
        )

        val bracketColor = Color.White
        // Top-left
        drawLine(bracketColor, Offset(pad, pad + arm), Offset(pad, pad), stroke, StrokeCap.Round)
        drawLine(bracketColor, Offset(pad, pad), Offset(pad + arm, pad), stroke, StrokeCap.Round)
        // Top-right
        drawLine(bracketColor, Offset(w - pad - arm, pad), Offset(w - pad, pad), stroke, StrokeCap.Round)
        drawLine(bracketColor, Offset(w - pad, pad), Offset(w - pad, pad + arm), stroke, StrokeCap.Round)
        // Bottom-left
        drawLine(bracketColor, Offset(pad, h - pad - arm), Offset(pad, h - pad), stroke, StrokeCap.Round)
        drawLine(bracketColor, Offset(pad, h - pad), Offset(pad + arm, h - pad), stroke, StrokeCap.Round)
        // Bottom-right
        drawLine(bracketColor, Offset(w - pad - arm, h - pad), Offset(w - pad, h - pad), stroke, StrokeCap.Round)
        drawLine(bracketColor, Offset(w - pad, h - pad), Offset(w - pad, h - pad - arm), stroke, StrokeCap.Round)

        // Outer electric-blue prism
        val cx = w / 2f
        val cy = h / 2f
        val rOuter = w * 0.24f
        val outerPrism = Path().apply {
            moveTo(cx, cy - rOuter)
            lineTo(cx + rOuter * 0.36f, cy - rOuter * 0.36f)
            lineTo(cx + rOuter, cy)
            lineTo(cx + rOuter * 0.36f, cy + rOuter * 0.36f)
            lineTo(cx, cy + rOuter)
            lineTo(cx - rOuter * 0.36f, cy + rOuter * 0.36f)
            lineTo(cx - rOuter, cy)
            lineTo(cx - rOuter * 0.36f, cy - rOuter * 0.36f)
            close()
        }
        drawPath(outerPrism, color = Color(0xFF0A84FF))

        // Inner nano-amber core
        val rInner = w * 0.13f
        val innerPrism = Path().apply {
            moveTo(cx, cy - rInner)
            lineTo(cx + rInner * 0.38f, cy - rInner * 0.38f)
            lineTo(cx + rInner, cy)
            lineTo(cx + rInner * 0.38f, cy + rInner * 0.38f)
            lineTo(cx, cy + rInner)
            lineTo(cx - rInner * 0.38f, cy + rInner * 0.38f)
            lineTo(cx - rInner, cy)
            lineTo(cx - rInner * 0.38f, cy - rInner * 0.38f)
            close()
        }
        drawPath(innerPrism, color = Color(0xFFFFD60A))
    }
}

/**
 * Vector Illustration for Onboarding Hero: Layered Glass Cards + Nano-Amber Spark + WebP Pill.
 */
@Composable
fun OnboardingHeroVector(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Ambient glow
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0x55FFD60A), Color.Transparent),
                center = Offset(w * 0.78f, h * 0.28f),
                radius = w * 0.45f
            ),
            radius = w * 0.45f,
            center = Offset(w * 0.78f, h * 0.28f)
        )

        // Back card (tilted effect via offset)
        drawRoundRect(
            color = Color.White.copy(alpha = 0.14f),
            topLeft = Offset(w * 0.56f, h * 0.16f),
            size = Size(w * 0.34f, h * 0.68f),
            cornerRadius = CornerRadius(28f, 28f)
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.28f),
            topLeft = Offset(w * 0.56f, h * 0.16f),
            size = Size(w * 0.34f, h * 0.68f),
            cornerRadius = CornerRadius(28f, 28f),
            style = Stroke(width = 2f)
        )

        // Front phone screenshot card
        drawRoundRect(
            color = Color.White.copy(alpha = 0.22f),
            topLeft = Offset(w * 0.46f, h * 0.10f),
            size = Size(w * 0.38f, h * 0.78f),
            cornerRadius = CornerRadius(32f, 32f)
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.65f),
            topLeft = Offset(w * 0.46f, h * 0.10f),
            size = Size(w * 0.38f, h * 0.78f),
            cornerRadius = CornerRadius(32f, 32f),
            style = Stroke(width = 2.5f)
        )

        // Mini OCR lines inside phone card
        drawRoundRect(
            color = Color(0xFFFFD60A),
            topLeft = Offset(w * 0.52f, h * 0.24f),
            size = Size(w * 0.22f, h * 0.06f),
            cornerRadius = CornerRadius(12f, 12f)
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.55f),
            topLeft = Offset(w * 0.52f, h * 0.36f),
            size = Size(w * 0.26f, h * 0.045f),
            cornerRadius = CornerRadius(10f, 10f)
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.40f),
            topLeft = Offset(w * 0.52f, h * 0.45f),
            size = Size(w * 0.19f, h * 0.045f),
            cornerRadius = CornerRadius(10f, 10f)
        )

        // Doodle highlight stroke
        val doodle = Path().apply {
            moveTo(w * 0.51f, h * 0.66f)
            quadraticTo(w * 0.63f, h * 0.58f, w * 0.76f, h * 0.69f)
        }
        drawPath(
            path = doodle,
            color = Color(0xFF34C759),
            style = Stroke(width = 8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}
