package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.ui.theme.SaWLimColors
import com.example.ui.theme.SaWLimTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun SplashWavesBackground(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val waveBrush = Brush.linearGradient(
            colors = listOf(
                SaWLimColors.GradientStart.copy(alpha = 0.25f),
                SaWLimColors.GradientEnd.copy(alpha = 0.45f)
            ),
            start = Offset(0f, h * 0.65f),
            end = Offset(w, h)
        )
        val waveBrushSoft = Brush.linearGradient(
            colors = listOf(
                SaWLimColors.GradientStart.copy(alpha = 0.14f),
                SaWLimColors.GradientEnd.copy(alpha = 0.24f)
            ),
            start = Offset(0f, h * 0.60f),
            end = Offset(w * 0.9f, h)
        )

        val p1 = Path().apply {
            moveTo(0f, h * 0.95f)
            cubicTo(w * 0.25f, h * 0.72f, w * 0.62f, h * 0.64f, w, h * 0.66f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(p1, brush = waveBrushSoft)

        val p2 = Path().apply {
            moveTo(0f, h)
            cubicTo(w * 0.28f, h * 0.78f, w * 0.68f, h * 0.73f, w, h * 0.79f)
            lineTo(w, h)
            close()
        }
        drawPath(p2, brush = waveBrush)
    }
}

@Composable
fun SplashHeroIllustration(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.size(190.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h / 2f

            // Soft pink glow radius
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(SaWLimColors.AuroraCoral.copy(alpha = 0.42f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = w * 0.56f
                ),
                center = Offset(cx, cy),
                radius = w * 0.56f
            )

            // Back translucent lavender card 1 (offset +10dp)
            rotate(-10f, pivot = Offset(cx, cy)) {
                drawRoundRect(
                    color = Color(0xFFEBEBF5).copy(alpha = 0.72f),
                    topLeft = Offset(cx - w * 0.28f, cy - h * 0.34f),
                    size = Size(w * 0.58f, h * 0.60f),
                    cornerRadius = CornerRadius(24.dp.toPx())
                )
            }
            // Back translucent card 2
            rotate(12f, pivot = Offset(cx, cy)) {
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.78f),
                    topLeft = Offset(cx - w * 0.30f, cy - h * 0.24f),
                    size = Size(w * 0.62f, h * 0.58f),
                    cornerRadius = CornerRadius(24.dp.toPx())
                )
            }

            // Red rounded square (150dp proportional) with white Acrobat-style looping curve
            val boxW = w * 0.56f
            val boxH = h * 0.56f
            val left = cx - boxW / 2f
            val top = cy - boxH / 2f
            val r = 24.dp.toPx()
            val fold = boxW * 0.26f

            val cardPath = Path().apply {
                moveTo(left + r, top)
                lineTo(left + boxW - fold, top)
                lineTo(left + boxW, top + fold)
                lineTo(left + boxW, top + boxH - r)
                quadraticTo(left + boxW, top + boxH, left + boxW - r, top + boxH)
                lineTo(left + r, top + boxH)
                quadraticTo(left, top + boxH, left, top + boxH - r)
                lineTo(left, top + r)
                quadraticTo(left, top, left + r, top)
                close()
            }
            drawPath(
                path = cardPath,
                brush = Brush.linearGradient(
                    colors = listOf(SaWLimColors.GradientStart, SaWLimColors.GradientEnd),
                    start = Offset(left, top),
                    end = Offset(left + boxW, top + boxH)
                )
            )
            // Folded corner highlight
            val foldPath = Path().apply {
                moveTo(left + boxW - fold, top)
                lineTo(left + boxW - fold, top + fold - 6.dp.toPx())
                quadraticTo(
                    left + boxW - fold,
                    top + fold,
                    left + boxW - fold + 6.dp.toPx(),
                    top + fold
                )
                lineTo(left + boxW, top + fold)
                close()
            }
            drawPath(foldPath, color = Color.White.copy(alpha = 0.35f))

            // White Acrobat-style looping curve
            val loopPath = Path().apply {
                moveTo(cx - boxW * 0.24f, cy + boxH * 0.20f)
                cubicTo(
                    cx - boxW * 0.14f, cy + boxH * 0.24f,
                    cx + boxW * 0.04f, cy - boxH * 0.28f,
                    cx - boxW * 0.02f, cy - boxH * 0.28f
                )
                cubicTo(
                    cx - boxW * 0.08f, cy - boxH * 0.28f,
                    cx + boxW * 0.05f, cy + boxH * 0.16f,
                    cx + boxW * 0.26f, cy + boxH * 0.14f
                )
                cubicTo(
                    cx + boxW * 0.30f, cy + boxH * 0.06f,
                    cx - boxW * 0.18f, cy + boxH * 0.06f,
                    cx - boxW * 0.24f, cy + boxH * 0.20f
                )
            }
            drawPath(
                path = loopPath,
                color = Color.White,
                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

private fun DrawScope.drawGlossyOrbitRing(center: Offset, rx: Float, ry: Float, angleDeg: Float) {
    rotate(angleDeg, pivot = center) {
        drawOval(
            brush = Brush.linearGradient(
                colors = listOf(
                    SaWLimColors.AuroraCoral.copy(alpha = 0.90f),
                    Color.White.copy(alpha = 0.92f),
                    SaWLimColors.AuroraPink.copy(alpha = 0.85f)
                ),
                start = Offset(center.x - rx, center.y),
                end = Offset(center.x + rx, center.y)
            ),
            topLeft = Offset(center.x - rx, center.y - ry),
            size = Size(rx * 2f, ry * 2f),
            style = Stroke(width = 3.5.dp.toPx())
        )
    }
}

private fun DrawScope.drawPinkHalo(center: Offset, radius: Float) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                SaWLimColors.AuroraPink.copy(alpha = 0.65f),
                SaWLimColors.AuroraPink.copy(alpha = 0.22f),
                Color.Transparent
            ),
            center = center,
            radius = radius
        ),
        center = center,
        radius = radius
    )
}

@Composable
fun ReadPdfIllustration(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.size(300.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            drawPinkHalo(Offset(cx, cy), size.width * 0.45f)

            val pageW = 165.dp.toPx()
            val pageH = 212.dp.toPx()
            val pageLeft = cx - pageW / 2f
            val pageTop = cy - pageH / 2f

            rotate(-8f, pivot = Offset(cx, cy)) {
                // Soft shadow sheet
                drawRoundRect(
                    color = Color(0xFFE5E5F0),
                    topLeft = Offset(pageLeft + 8.dp.toPx(), pageTop + 10.dp.toPx()),
                    size = Size(pageW, pageH),
                    cornerRadius = CornerRadius(14.dp.toPx())
                )
                // Main white PDF page
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(pageLeft, pageTop),
                    size = Size(pageW, pageH),
                    cornerRadius = CornerRadius(14.dp.toPx())
                )
                // Red PDF badge
                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(SaWLimColors.GradientStart, SaWLimColors.GradientEnd)),
                    topLeft = Offset(pageLeft + 14.dp.toPx(), pageTop + 14.dp.toPx()),
                    size = Size(54.dp.toPx(), 24.dp.toPx()),
                    cornerRadius = CornerRadius(6.dp.toPx())
                )
                // 5 placeholder lines
                for (i in 0 until 5) {
                    val lineY = pageTop + 58.dp.toPx() + i * 16.dp.toPx()
                    val lineW = if (i < 3) pageW * 0.72f else pageW * 0.42f
                    drawRoundRect(
                        color = SaWLimColors.Divider,
                        topLeft = Offset(pageLeft + 16.dp.toPx(), lineY),
                        size = Size(lineW, 6.dp.toPx()),
                        cornerRadius = CornerRadius(3.dp.toPx())
                    )
                }
                // Lower-right image placeholder
                val imgLeft = pageLeft + pageW - 58.dp.toPx()
                val imgTop = pageTop + pageH - 58.dp.toPx()
                drawRoundRect(
                    color = Color(0xFFF0F0F7),
                    topLeft = Offset(imgLeft, imgTop),
                    size = Size(42.dp.toPx(), 42.dp.toPx()),
                    cornerRadius = CornerRadius(8.dp.toPx())
                )
                drawCircle(
                    color = SaWLimColors.Divider,
                    radius = 4.dp.toPx(),
                    center = Offset(imgLeft + 13.dp.toPx(), imgTop + 14.dp.toPx())
                )
                val mtn = Path().apply {
                    moveTo(imgLeft + 6.dp.toPx(), imgTop + 34.dp.toPx())
                    lineTo(imgLeft + 17.dp.toPx(), imgTop + 21.dp.toPx())
                    lineTo(imgLeft + 25.dp.toPx(), imgTop + 28.dp.toPx())
                    lineTo(imgLeft + 31.dp.toPx(), imgTop + 19.dp.toPx())
                    lineTo(imgLeft + 37.dp.toPx(), imgTop + 34.dp.toPx())
                    close()
                }
                drawPath(mtn, color = SaWLimColors.Divider)
            }

            drawGlossyOrbitRing(
                center = Offset(cx, cy + 10.dp.toPx()),
                rx = size.width * 0.44f,
                ry = size.height * 0.14f,
                angleDeg = -12f
            )
        }
    }
}

@Composable
fun FolderStarIllustration(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.size(300.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            drawPinkHalo(Offset(cx, cy), size.width * 0.45f)

            val fw = 170.dp.toPx()
            val fh = 128.dp.toPx()
            val fLeft = cx - fw / 2f
            val fTop = cy - fh / 2f + 16.dp.toPx()

            // Stacked translucent sheets behind folder
            for (i in 2 downTo 0) {
                val offset = (i + 1) * 9.dp.toPx()
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.55f + (2 - i) * 0.14f),
                    topLeft = Offset(fLeft + 14.dp.toPx() + offset * 0.35f, fTop - offset * 1.4f),
                    size = Size(fw - 28.dp.toPx(), fh * 0.72f),
                    cornerRadius = CornerRadius(12.dp.toPx())
                )
            }

            // Folder back tab
            drawRoundRect(
                color = SaWLimColors.GradientStart.copy(alpha = 0.75f),
                topLeft = Offset(fLeft, fTop - 16.dp.toPx()),
                size = Size(fw * 0.44f, 32.dp.toPx()),
                cornerRadius = CornerRadius(10.dp.toPx())
            )
            // Folder body
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(SaWLimColors.GradientStart, SaWLimColors.GradientEnd),
                    start = Offset(fLeft, fTop),
                    end = Offset(fLeft + fw, fTop + fh)
                ),
                topLeft = Offset(fLeft, fTop),
                size = Size(fw, fh),
                cornerRadius = CornerRadius(20.dp.toPx())
            )

            // White star in center
            val starCenter = Offset(cx, fTop + fh * 0.54f)
            val starPath = createStarPath(starCenter, outerR = 24.dp.toPx(), innerR = 11.dp.toPx())
            drawPath(starPath, color = Color.White)

            drawGlossyOrbitRing(
                center = Offset(cx, cy + 16.dp.toPx()),
                rx = size.width * 0.45f,
                ry = size.height * 0.14f,
                angleDeg = -8f
            )
        }
    }
}

@Composable
fun FolderLockIllustration(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.size(280.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            drawPinkHalo(Offset(cx, cy), size.width * 0.46f)

            val fw = 166.dp.toPx()
            val fh = 126.dp.toPx()
            val fLeft = cx - fw / 2f
            val fTop = cy - fh / 2f + 12.dp.toPx()

            // Stacked translucent sheets
            for (i in 2 downTo 1) {
                val off = i * 10.dp.toPx()
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.75f),
                    topLeft = Offset(fLeft + 10.dp.toPx(), fTop - off),
                    size = Size(fw - 20.dp.toPx(), fh * 0.7f),
                    cornerRadius = CornerRadius(14.dp.toPx())
                )
            }

            // Folder back tab
            drawRoundRect(
                color = SaWLimColors.GradientStart,
                topLeft = Offset(fLeft, fTop - 16.dp.toPx()),
                size = Size(fw * 0.42f, 32.dp.toPx()),
                cornerRadius = CornerRadius(10.dp.toPx())
            )
            // Red-orange folder
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(SaWLimColors.GradientStart, SaWLimColors.GradientEnd),
                    start = Offset(fLeft, fTop),
                    end = Offset(fLeft + fw, fTop + fh)
                ),
                topLeft = Offset(fLeft, fTop),
                size = Size(fw, fh),
                cornerRadius = CornerRadius(20.dp.toPx())
            )

            // White padlock 56dp with keyhole in PdfRed
            val lockCenterX = cx
            val lockTop = fTop + fh * 0.30f
            val shackleR = 12.dp.toPx()
            drawArc(
                color = Color.White,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(lockCenterX - shackleR, lockTop - shackleR),
                size = Size(shackleR * 2f, shackleR * 2.2f),
                style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round)
            )
            val bodyW = 38.dp.toPx()
            val bodyH = 34.dp.toPx()
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(lockCenterX - bodyW / 2f, lockTop + 4.dp.toPx()),
                size = Size(bodyW, bodyH),
                cornerRadius = CornerRadius(8.dp.toPx())
            )
            drawCircle(
                color = SaWLimColors.PdfRed,
                radius = 4.dp.toPx(),
                center = Offset(lockCenterX, lockTop + 18.dp.toPx())
            )
            drawLine(
                color = SaWLimColors.PdfRed,
                start = Offset(lockCenterX, lockTop + 18.dp.toPx()),
                end = Offset(lockCenterX, lockTop + 28.dp.toPx()),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round
            )

            drawGlossyOrbitRing(
                center = Offset(cx, cy + 16.dp.toPx()),
                rx = size.width * 0.45f,
                ry = size.height * 0.14f,
                angleDeg = -10f
            )
        }
    }
}

@Composable
fun PageCheckIllustration(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.size(300.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            drawPinkHalo(Offset(cx, cy), size.width * 0.46f)

            val pageW = 176.dp.toPx()
            val pageH = 224.dp.toPx()
            val pageLeft = cx - pageW / 2f
            val pageTop = cy - pageH / 2f

            rotate(-6f, pivot = Offset(cx, cy)) {
                drawRoundRect(
                    color = Color(0xFFE5E5F2),
                    topLeft = Offset(pageLeft + 8.dp.toPx(), pageTop + 10.dp.toPx()),
                    size = Size(pageW, pageH),
                    cornerRadius = CornerRadius(14.dp.toPx())
                )
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(pageLeft, pageTop),
                    size = Size(pageW, pageH),
                    cornerRadius = CornerRadius(14.dp.toPx())
                )
                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(SaWLimColors.GradientStart, SaWLimColors.GradientEnd)),
                    topLeft = Offset(pageLeft + 16.dp.toPx(), pageTop + 16.dp.toPx()),
                    size = Size(56.dp.toPx(), 24.dp.toPx()),
                    cornerRadius = CornerRadius(6.dp.toPx())
                )
                for (i in 0 until 5) {
                    val lineY = pageTop + 60.dp.toPx() + i * 18.dp.toPx()
                    val lineW = if (i < 4) pageW * 0.74f else pageW * 0.46f
                    drawRoundRect(
                        color = SaWLimColors.Divider,
                        topLeft = Offset(pageLeft + 16.dp.toPx(), lineY),
                        size = Size(lineW, 6.dp.toPx()),
                        cornerRadius = CornerRadius(3.dp.toPx())
                    )
                }
            }

            drawGlossyOrbitRing(
                center = Offset(cx, cy + 8.dp.toPx()),
                rx = size.width * 0.44f,
                ry = size.height * 0.14f,
                angleDeg = -10f
            )

            // Glossy coral check badge 64dp overlapping bottom-right of page
            val badgeCenter = Offset(cx + pageW * 0.34f, cy + pageH * 0.25f)
            val badgeR = 32.dp.toPx()
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(SaWLimColors.GradientStart, SaWLimColors.SuccessCoral),
                    start = Offset(badgeCenter.x - badgeR, badgeCenter.y - badgeR),
                    end = Offset(badgeCenter.x + badgeR, badgeCenter.y + badgeR)
                ),
                radius = badgeR,
                center = badgeCenter
            )
            val checkPath = Path().apply {
                moveTo(badgeCenter.x - 12.dp.toPx(), badgeCenter.y + 1.dp.toPx())
                lineTo(badgeCenter.x - 3.dp.toPx(), badgeCenter.y + 10.dp.toPx())
                lineTo(badgeCenter.x + 13.dp.toPx(), badgeCenter.y - 8.dp.toPx())
            }
            drawPath(
                path = checkPath,
                color = Color.White,
                style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

@Composable
fun TextDocsIllustration(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.size(240.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            drawPinkHalo(Offset(cx, cy), size.width * 0.48f)

            // Left tilted doc with blue "W" tile
            rotate(-10f, pivot = Offset(cx - 38.dp.toPx(), cy)) {
                drawRoundRect(
                    color = Color(0xFFE3ECFF),
                    topLeft = Offset(cx - 88.dp.toPx(), cy - 68.dp.toPx()),
                    size = Size(88.dp.toPx(), 116.dp.toPx()),
                    cornerRadius = CornerRadius(12.dp.toPx())
                )
                drawRoundRect(
                    color = SaWLimColors.DocxBlue,
                    topLeft = Offset(cx - 72.dp.toPx(), cy - 22.dp.toPx()),
                    size = Size(44.dp.toPx(), 44.dp.toPx()),
                    cornerRadius = CornerRadius(10.dp.toPx())
                )
            }

            // Center white doc
            rotate(4f, pivot = Offset(cx + 12.dp.toPx(), cy)) {
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(cx - 24.dp.toPx(), cy - 58.dp.toPx()),
                    size = Size(92.dp.toPx(), 120.dp.toPx()),
                    cornerRadius = CornerRadius(12.dp.toPx())
                )
                for (i in 0 until 4) {
                    drawRoundRect(
                        color = SaWLimColors.Divider,
                        topLeft = Offset(cx - 10.dp.toPx(), cy - 34.dp.toPx() + i * 16.dp.toPx()),
                        size = Size(58.dp.toPx(), 6.dp.toPx()),
                        cornerRadius = CornerRadius(3.dp.toPx())
                    )
                }
            }

            // Blue "T" text tile foreground right
            rotate(8f, pivot = Offset(cx + 52.dp.toPx(), cy + 12.dp.toPx())) {
                drawRoundRect(
                    color = SaWLimColors.ImageBlue,
                    topLeft = Offset(cx + 28.dp.toPx(), cy - 10.dp.toPx()),
                    size = Size(46.dp.toPx(), 46.dp.toPx()),
                    cornerRadius = CornerRadius(10.dp.toPx())
                )
                // T glyph
                drawLine(
                    color = Color.White,
                    start = Offset(cx + 39.dp.toPx(), cy + 4.dp.toPx()),
                    end = Offset(cx + 63.dp.toPx(), cy + 4.dp.toPx()),
                    strokeWidth = 4.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color.White,
                    start = Offset(cx + 51.dp.toPx(), cy + 4.dp.toPx()),
                    end = Offset(cx + 51.dp.toPx(), cy + 25.dp.toPx()),
                    strokeWidth = 4.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            drawGlossyOrbitRing(
                center = Offset(cx, cy + 12.dp.toPx()),
                rx = size.width * 0.45f,
                ry = size.height * 0.16f,
                angleDeg = -10f
            )
        }
    }
}

@Composable
fun EmptyFilesIllustration(modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(180.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            drawPinkHalo(Offset(cx, cy), size.width * 0.48f)
            val fw = 110.dp.toPx()
            val fh = 82.dp.toPx()
            val fLeft = cx - fw / 2f
            val fTop = cy - fh / 2f + 10.dp.toPx()
            drawRoundRect(
                color = SaWLimColors.GradientStart.copy(alpha = 0.8f),
                topLeft = Offset(fLeft, fTop - 12.dp.toPx()),
                size = Size(fw * 0.42f, 24.dp.toPx()),
                cornerRadius = CornerRadius(8.dp.toPx())
            )
            drawRoundRect(
                brush = Brush.linearGradient(listOf(SaWLimColors.GradientStart, SaWLimColors.GradientEnd)),
                topLeft = Offset(fLeft, fTop),
                size = Size(fw, fh),
                cornerRadius = CornerRadius(16.dp.toPx())
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.9f),
                radius = 16.dp.toPx(),
                center = Offset(cx, fTop + fh * 0.52f)
            )
            drawLine(
                color = SaWLimColors.GradientEnd,
                start = Offset(cx - 7.dp.toPx(), fTop + fh * 0.52f),
                end = Offset(cx + 7.dp.toPx(), fTop + fh * 0.52f),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = SaWLimColors.GradientEnd,
                start = Offset(cx, fTop + fh * 0.52f - 7.dp.toPx()),
                end = Offset(cx, fTop + fh * 0.52f + 7.dp.toPx()),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun EmptySearchIllustration(modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(180.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            drawPinkHalo(Offset(cx, cy), size.width * 0.46f)
            val r = 34.dp.toPx()
            drawCircle(
                color = Color.White,
                radius = r,
                center = Offset(cx - 8.dp.toPx(), cy - 8.dp.toPx())
            )
            drawCircle(
                brush = Brush.linearGradient(listOf(SaWLimColors.GradientStart, SaWLimColors.GradientEnd)),
                radius = r,
                center = Offset(cx - 8.dp.toPx(), cy - 8.dp.toPx()),
                style = Stroke(width = 7.dp.toPx())
            )
            drawLine(
                brush = Brush.linearGradient(listOf(SaWLimColors.GradientStart, SaWLimColors.GradientEnd)),
                start = Offset(cx + 16.dp.toPx(), cy + 16.dp.toPx()),
                end = Offset(cx + 42.dp.toPx(), cy + 42.dp.toPx()),
                strokeWidth = 9.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun EmptyBookmarksIllustration(modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(180.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            drawPinkHalo(Offset(cx, cy), size.width * 0.46f)
            val bw = 64.dp.toPx()
            val bh = 96.dp.toPx()
            val left = cx - bw / 2f
            val top = cy - bh / 2f
            val path = Path().apply {
                moveTo(left + 12.dp.toPx(), top)
                lineTo(left + bw - 12.dp.toPx(), top)
                quadraticTo(left + bw, top, left + bw, top + 12.dp.toPx())
                lineTo(left + bw, top + bh)
                lineTo(cx, top + bh - 22.dp.toPx())
                lineTo(left, top + bh)
                lineTo(left, top + 12.dp.toPx())
                quadraticTo(left, top, left + 12.dp.toPx(), top)
                close()
            }
            drawPath(
                path = path,
                brush = Brush.linearGradient(listOf(SaWLimColors.GradientStart, SaWLimColors.PdfRed))
            )
        }
    }
}

@Composable
fun CorruptedFileIllustration(modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(180.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            drawPinkHalo(Offset(cx, cy), size.width * 0.46f)
            val r = 48.dp.toPx()
            val tri = Path().apply {
                moveTo(cx, cy - r)
                lineTo(cx + r * 0.92f, cy + r * 0.72f)
                lineTo(cx - r * 0.92f, cy + r * 0.72f)
                close()
            }
            drawPath(
                path = tri,
                brush = Brush.linearGradient(listOf(SaWLimColors.GradientStart, SaWLimColors.PdfRed))
            )
            drawLine(
                color = Color.White,
                start = Offset(cx, cy - 16.dp.toPx()),
                end = Offset(cx, cy + 8.dp.toPx()),
                strokeWidth = 6.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawCircle(
                color = Color.White,
                radius = 3.5.dp.toPx(),
                center = Offset(cx, cy + 20.dp.toPx())
            )
        }
    }
}

private fun createStarPath(center: Offset, outerR: Float, innerR: Float): Path {
    val path = Path()
    val angleStep = PI / 5.0
    var angle = -PI / 2.0
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) outerR else innerR
        val x = center.x + (cos(angle) * r).toFloat()
        val y = center.y + (sin(angle) * r).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        angle += angleStep
    }
    path.close()
    return path
}

@Preview(showBackground = true)
@Composable
private fun IllustrationsPreview() {
    SaWLimTheme {
        Box(
            modifier = Modifier
                .background(SaWLimColors.Background)
                .size(320.dp),
            contentAlignment = Alignment.Center
        ) {
            PageCheckIllustration()
        }
    }
}
