package com.snapmind.app.ui.editor

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class EditorMode { CROP, DOODLE }
enum class DoodleTool { PEN, HIGHLIGHTER, ARROW, RECTANGLE, ERASER }
enum class AspectPreset(val label: String, val ratio: Float?) {
    FREE("Free", null),
    SQUARE("1:1", 1f),
    WIDE("16:9", 16f / 9f),
    PORTRAIT("9:16", 9f / 16f)
}

/**
 * Vector stroke stored in normalized 0f..1f image coordinates so it scales cleanly
 * between the preview Canvas and the full-resolution flattened Bitmap.
 */
data class DrawStroke(
    val tool: DoodleTool,
    val color: Color,
    val strokeWidthNorm: Float,
    val points: List<Offset>
)

@Composable
fun CropDoodleEditorScreen(
    sourceBitmap: Bitmap,
    onSaveAndIndex: (Bitmap) -> Unit,
    onShare: (Bitmap) -> Unit,
    onDiscard: () -> Unit
) {
    var mode by remember { mutableStateOf(EditorMode.DOODLE) }
    var tool by remember { mutableStateOf(DoodleTool.PEN) }
    var selectedColor by remember { mutableStateOf(Color(0xFFFF3B30)) }
    var brushSizePx by remember { mutableFloatStateOf(10f) }
    var aspectPreset by remember { mutableStateOf(AspectPreset.FREE) }

    // Pinch-to-zoom state in Crop mode
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    // Normalized crop rect (0f..1f)
    var cropLeft by remember { mutableFloatStateOf(0.05f) }
    var cropTop by remember { mutableFloatStateOf(0.05f) }
    var cropRight by remember { mutableFloatStateOf(0.95f) }
    var cropBottom by remember { mutableFloatStateOf(0.95f) }

    // Undo / Redo vector strokes
    val strokes = remember { mutableStateListOf<DrawStroke>() }
    val redoStack = remember { mutableStateListOf<DrawStroke>() }
    var activePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }

    val imageBitmap = remember(sourceBitmap) { sourceBitmap.asImageBitmap() }
    val palette = listOf(
        Color(0xFFFF3B30),
        Color(0xFF0A84FF),
        Color(0xFF34C759),
        Color(0xFFFFCC00),
        Color(0xFFFFFFFF),
        Color(0xFF1C1C1E)
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE60B0B0F))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Action Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onDiscard) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Discard", tint = Color(0xFFFF453A))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(
                    onClick = {
                        if (strokes.isNotEmpty()) {
                            redoStack.add(strokes.removeAt(strokes.lastIndex))
                        }
                    },
                    enabled = strokes.isNotEmpty()
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = "Undo",
                        tint = if (strokes.isNotEmpty()) Color.White else Color.Gray
                    )
                }
                IconButton(
                    onClick = {
                        if (redoStack.isNotEmpty()) {
                            strokes.add(redoStack.removeAt(redoStack.lastIndex))
                        }
                    },
                    enabled = redoStack.isNotEmpty()
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Redo,
                        contentDescription = "Redo",
                        tint = if (redoStack.isNotEmpty()) Color.White else Color.Gray
                    )
                }
                IconButton(
                    onClick = {
                        val flattened = flattenAnnotatedAndCroppedBitmap(
                            sourceBitmap,
                            strokes.toList(),
                            Rect(cropLeft, cropTop, cropRight, cropBottom)
                        )
                        onShare(flattened)
                    }
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = "Share", tint = Color.White)
                }
            }

            Button(
                onClick = {
                    val flattened = flattenAnnotatedAndCroppedBitmap(
                        sourceBitmap,
                        strokes.toList(),
                        Rect(cropLeft, cropTop, cropRight, cropBottom)
                    )
                    onSaveAndIndex(flattened)
                },
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0A84FF))
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Save & Index")
            }
        }

        // Interactive Canvas Area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(20.dp))
                    .graphicsLayer {
                        scaleX = zoomScale
                        scaleY = zoomScale
                        translationX = panOffset.x
                        translationY = panOffset.y
                    }
                    .onSizeChanged { canvasSize = it }
                    .pointerInput(mode) {
                        if (mode == EditorMode.CROP) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                zoomScale = (zoomScale * zoom).coerceIn(1f, 4f)
                                if (zoomScale > 1f) {
                                    panOffset += pan
                                } else {
                                    panOffset = Offset.Zero
                                }
                            }
                        }
                    }
                    .pointerInput(mode, tool, selectedColor, brushSizePx) {
                        if (mode == EditorMode.DOODLE) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    val norm = Offset(
                                        (start.x / canvasSize.width.coerceAtLeast(1)).coerceIn(0f, 1f),
                                        (start.y / canvasSize.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    )
                                    activePoints = listOf(norm)
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val norm = Offset(
                                        (change.position.x / canvasSize.width.coerceAtLeast(1)).coerceIn(0f, 1f),
                                        (change.position.y / canvasSize.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    )
                                    activePoints = if (tool == DoodleTool.ARROW || tool == DoodleTool.RECTANGLE) {
                                        listOf(activePoints.first(), norm)
                                    } else {
                                        activePoints + norm
                                    }
                                },
                                onDragEnd = {
                                    if (activePoints.isNotEmpty()) {
                                        strokes.add(
                                            DrawStroke(
                                                tool = tool,
                                                color = selectedColor,
                                                strokeWidthNorm = brushSizePx / canvasSize.width.coerceAtLeast(1),
                                                points = activePoints
                                            )
                                        )
                                        redoStack.clear()
                                        activePoints = emptyList()
                                    }
                                }
                            )
                        } else {
                            // Dragging corners in Crop mode
                            var draggingCorner = -1
                            detectDragGestures(
                                onDragStart = { pos ->
                                    val nx = pos.x / canvasSize.width.coerceAtLeast(1)
                                    val ny = pos.y / canvasSize.height.coerceAtLeast(1)
                                    val corners = listOf(
                                        Offset(cropLeft, cropTop),
                                        Offset(cropRight, cropTop),
                                        Offset(cropLeft, cropBottom),
                                        Offset(cropRight, cropBottom)
                                    )
                                    draggingCorner = corners.indexOfFirst {
                                        hypot(it.x - nx, it.y - ny) < 0.12f
                                    }
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val dx = dragAmount.x / canvasSize.width.coerceAtLeast(1)
                                    val dy = dragAmount.y / canvasSize.height.coerceAtLeast(1)
                                    when (draggingCorner) {
                                        0 -> {
                                            cropLeft = (cropLeft + dx).coerceIn(0f, cropRight - 0.15f)
                                            cropTop = (cropTop + dy).coerceIn(0f, cropBottom - 0.15f)
                                        }
                                        1 -> {
                                            cropRight = (cropRight + dx).coerceIn(cropLeft + 0.15f, 1f)
                                            cropTop = (cropTop + dy).coerceIn(0f, cropBottom - 0.15f)
                                        }
                                        2 -> {
                                            cropLeft = (cropLeft + dx).coerceIn(0f, cropRight - 0.15f)
                                            cropBottom = (cropBottom + dy).coerceIn(cropTop + 0.15f, 1f)
                                        }
                                        3 -> {
                                            cropRight = (cropRight + dx).coerceIn(cropLeft + 0.15f, 1f)
                                            cropBottom = (cropBottom + dy).coerceIn(cropTop + 0.15f, 1f)
                                        }
                                    }
                                }
                            )
                        }
                    }
            ) {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = "Captured Screenshot",
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize()
                )

                // Vector Doodle Overlay
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val allStrokes = if (activePoints.isNotEmpty()) {
                        strokes + DrawStroke(
                            tool = tool,
                            color = selectedColor,
                            strokeWidthNorm = brushSizePx / size.width.coerceAtLeast(1f),
                            points = activePoints
                        )
                    } else {
                        strokes
                    }

                    allStrokes.forEach { stroke ->
                        val pxWidth = (stroke.strokeWidthNorm * size.width).coerceAtLeast(3f)
                        val drawColor = when (stroke.tool) {
                            DoodleTool.HIGHLIGHTER -> stroke.color.copy(alpha = 0.38f)
                            DoodleTool.ERASER -> Color.Black.copy(alpha = 0.55f)
                            else -> stroke.color
                        }
                        val widthMult = if (stroke.tool == DoodleTool.HIGHLIGHTER) 2.4f else 1f

                        when (stroke.tool) {
                            DoodleTool.PEN, DoodleTool.HIGHLIGHTER, DoodleTool.ERASER -> {
                                if (stroke.points.size >= 2) {
                                    val path = Path().apply {
                                        moveTo(stroke.points[0].x * size.width, stroke.points[0].y * size.height)
                                        for (i in 1 until stroke.points.size) {
                                            lineTo(stroke.points[i].x * size.width, stroke.points[i].y * size.height)
                                        }
                                    }
                                    drawPath(
                                        path = path,
                                        color = drawColor,
                                        style = Stroke(
                                            width = pxWidth * widthMult,
                                            cap = StrokeCap.Round,
                                            join = StrokeJoin.Round
                                        )
                                    )
                                }
                            }
                            DoodleTool.RECTANGLE -> {
                                if (stroke.points.size == 2) {
                                    val p1 = Offset(stroke.points[0].x * size.width, stroke.points[0].y * size.height)
                                    val p2 = Offset(stroke.points[1].x * size.width, stroke.points[1].y * size.height)
                                    drawRect(
                                        color = drawColor,
                                        topLeft = Offset(min(p1.x, p2.x), min(p1.y, p2.y)),
                                        size = Size(kotlin.math.abs(p2.x - p1.x), kotlin.math.abs(p2.y - p1.y)),
                                        style = Stroke(width = pxWidth)
                                    )
                                }
                            }
                            DoodleTool.ARROW -> {
                                if (stroke.points.size == 2) {
                                    val p1 = Offset(stroke.points[0].x * size.width, stroke.points[0].y * size.height)
                                    val p2 = Offset(stroke.points[1].x * size.width, stroke.points[1].y * size.height)
                                    drawLine(drawColor, p1, p2, strokeWidth = pxWidth, cap = StrokeCap.Round)
                                    val angle = atan2((p2.y - p1.y).toDouble(), (p2.x - p1.x).toDouble())
                                    val headLen = pxWidth * 3.5f
                                    val a1 = Offset(
                                        (p2.x - headLen * cos(angle - 0.5)).toFloat(),
                                        (p2.y - headLen * sin(angle - 0.5)).toFloat()
                                    )
                                    val a2 = Offset(
                                        (p2.x - headLen * cos(angle + 0.5)).toFloat(),
                                        (p2.y - headLen * sin(angle + 0.5)).toFloat()
                                    )
                                    drawLine(drawColor, p2, a1, strokeWidth = pxWidth, cap = StrokeCap.Round)
                                    drawLine(drawColor, p2, a2, strokeWidth = pxWidth, cap = StrokeCap.Round)
                                }
                            }
                        }
                    }

                    // Crop Overlay Box & Corner Handles
                    if (mode == EditorMode.CROP) {
                        val l = cropLeft * size.width
                        val t = cropTop * size.height
                        val r = cropRight * size.width
                        val b = cropBottom * size.height
                        drawRect(
                            color = Color.White,
                            topLeft = Offset(l, t),
                            size = Size(r - l, b - t),
                            style = Stroke(width = 4f)
                        )
                        listOf(Offset(l, t), Offset(r, t), Offset(l, b), Offset(r, b)).forEach { c ->
                            drawCircle(Color(0xFF0A84FF), radius = 14f, center = c)
                            drawCircle(Color.White, radius = 8f, center = c)
                        }
                    }
                }
            }
        }

        // Bottom Toolbar (Mode Toggle + Tool Controls)
        Surface(
            color = Color(0xFF1C1C1E),
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                if (mode == EditorMode.DOODLE) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        val tools = listOf(
                            DoodleTool.PEN to Icons.Rounded.Edit,
                            DoodleTool.HIGHLIGHTER to Icons.Rounded.Brush,
                            DoodleTool.ARROW to Icons.AutoMirrored.Rounded.ArrowForward,
                            DoodleTool.RECTANGLE to Icons.Rounded.CropSquare,
                            DoodleTool.ERASER to Icons.Rounded.AutoFixHigh
                        )
                        tools.forEach { (itemTool, icon) ->
                            val selected = tool == itemTool
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) Color(0xFF0A84FF) else Color(0xFF2C2C2E))
                                    .clickable { tool = itemTool },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(icon, contentDescription = itemTool.name, tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        palette.forEach { c ->
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .border(
                                        width = if (selectedColor == c) 2.5.dp else 0.5.dp,
                                        color = if (selectedColor == c) Color.White else Color.Gray,
                                        shape = CircleShape
                                    )
                                    .clickable { selectedColor = c }
                            )
                        }
                        Slider(
                            value = brushSizePx,
                            onValueChange = { brushSizePx = it },
                            valueRange = 4f..32f,
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AspectPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = aspectPreset == preset,
                                onClick = {
                                    aspectPreset = preset
                                    preset.ratio?.let { ratio ->
                                        val w = cropRight - cropLeft
                                        val h = (w / ratio).coerceAtMost(1f - cropTop)
                                        cropBottom = (cropTop + h).coerceIn(cropTop + 0.15f, 1f)
                                    }
                                },
                                label = { Text(preset.label) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = mode == EditorMode.DOODLE,
                        onClick = { mode = EditorMode.DOODLE },
                        leadingIcon = { Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Doodle") }
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    FilterChip(
                        selected = mode == EditorMode.CROP,
                        onClick = { mode = EditorMode.CROP },
                        leadingIcon = { Icon(Icons.Rounded.Crop, null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Crop") }
                    )
                }
            }
        }
    }
}

/**
 * Flattens all vector strokes onto a full-resolution mutable copy of [source]
 * and crops to the normalized [cropNorm] rectangle without losing resolution.
 */
fun flattenAnnotatedAndCroppedBitmap(
    source: Bitmap,
    strokes: List<DrawStroke>,
    cropNorm: Rect
): Bitmap {
    val mutable = source.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = AndroidCanvas(mutable)
    val w = mutable.width.toFloat()
    val h = mutable.height.toFloat()

    strokes.forEach { stroke ->
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = (stroke.strokeWidthNorm * w).coerceAtLeast(4f)
            when (stroke.tool) {
                DoodleTool.HIGHLIGHTER -> {
                    color = stroke.color.copy(alpha = 0.38f).toArgb()
                    strokeWidth *= 2.4f
                }
                DoodleTool.ERASER -> {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                }
                else -> color = stroke.color.toArgb()
            }
        }

        when (stroke.tool) {
            DoodleTool.PEN, DoodleTool.HIGHLIGHTER, DoodleTool.ERASER -> {
                if (stroke.points.size >= 2) {
                    val path = AndroidPath().apply {
                        moveTo(stroke.points[0].x * w, stroke.points[0].y * h)
                        for (i in 1 until stroke.points.size) {
                            lineTo(stroke.points[i].x * w, stroke.points[i].y * h)
                        }
                    }
                    canvas.drawPath(path, paint)
                }
            }
            DoodleTool.RECTANGLE -> {
                if (stroke.points.size == 2) {
                    val l = min(stroke.points[0].x, stroke.points[1].x) * w
                    val t = min(stroke.points[0].y, stroke.points[1].y) * h
                    val r = max(stroke.points[0].x, stroke.points[1].x) * w
                    val b = max(stroke.points[0].y, stroke.points[1].y) * h
                    canvas.drawRect(l, t, r, b, paint)
                }
            }
            DoodleTool.ARROW -> {
                if (stroke.points.size == 2) {
                    val x1 = stroke.points[0].x * w
                    val y1 = stroke.points[0].y * h
                    val x2 = stroke.points[1].x * w
                    val y2 = stroke.points[1].y * h
                    canvas.drawLine(x1, y1, x2, y2, paint)
                    val angle = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
                    val head = paint.strokeWidth * 3.5f
                    canvas.drawLine(x2, y2, (x2 - head * cos(angle - 0.5)).toFloat(), (y2 - head * sin(angle - 0.5)).toFloat(), paint)
                    canvas.drawLine(x2, y2, (x2 - head * cos(angle + 0.5)).toFloat(), (y2 - head * sin(angle + 0.5)).toFloat(), paint)
                }
            }
        }
    }

    val cropX = (cropNorm.left * mutable.width).toInt().coerceIn(0, mutable.width - 1)
    val cropY = (cropNorm.top * mutable.height).toInt().coerceIn(0, mutable.height - 1)
    val cropW = ((cropNorm.right - cropNorm.left) * mutable.width).toInt().coerceIn(1, mutable.width - cropX)
    val cropH = ((cropNorm.bottom - cropNorm.top) * mutable.height).toInt().coerceIn(1, mutable.height - cropY)

    val cropped = Bitmap.createBitmap(mutable, cropX, cropY, cropW, cropH)
    if (cropped !== mutable) mutable.recycle()
    return cropped
}
