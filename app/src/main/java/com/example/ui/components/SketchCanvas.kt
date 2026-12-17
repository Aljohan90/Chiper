package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixNormal
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Undo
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.NoteColorTag
import com.example.data.NotePageStyle
import org.json.JSONArray
import org.json.JSONObject

data class SketchPoint(val x: Float, val y: Float)

enum class PenTool(val label: String) {
    PEN("Fountain Pen"),
    HIGHLIGHTER("Highlighter"),
    MARKER("Brush")
}

data class SketchStroke(
    val points: List<SketchPoint>,
    val colorArgb: Long,
    val widthRatio: Float, // relative to canvas width
    val alpha: Float = 1f
)

object SketchSerializer {
    fun encode(strokes: List<SketchStroke>): String {
        if (strokes.isEmpty()) return ""
        val arr = JSONArray()
        strokes.forEach { stroke ->
            val ptsArr = JSONArray()
            stroke.points.forEach { p ->
                ptsArr.put(JSONArray().apply {
                    put(p.x.toDouble())
                    put(p.y.toDouble())
                })
            }
            arr.put(JSONObject().apply {
                put("c", stroke.colorArgb)
                put("w", stroke.widthRatio.toDouble())
                put("a", stroke.alpha.toDouble())
                put("p", ptsArr)
            })
        }
        return arr.toString()
    }

    fun decode(raw: String): List<SketchStroke> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                val ptsArr = obj.getJSONArray("p")
                val pts = (0 until ptsArr.length()).map { pIdx ->
                    val pair = ptsArr.getJSONArray(pIdx)
                    SketchPoint(pair.getDouble(0).toFloat(), pair.getDouble(1).toFloat())
                }
                SketchStroke(
                    points = pts,
                    colorArgb = obj.getLong("c"),
                    widthRatio = obj.optDouble("w", 0.008).toFloat(),
                    alpha = obj.optDouble("a", 1.0).toFloat()
                )
            }
        }.getOrDefault(emptyList())
    }
}

private val inkPalette = listOf(
    0xFFF8FAFC, // Chalk White
    0xFF0F172A, // Charcoal Black
    0xFF34D399, // Emerald
    0xFF38BDF8, // Cyan
    0xFFFBBF24, // Amber
    0xFFF43F5E, // Crimson
    0xFFA78BFA, // Violet
    0xFFFB923C  // Tangerine
)

@Composable
fun NoteSketchCanvas(
    strokes: List<SketchStroke>,
    redoStrokes: List<SketchStroke>,
    pageStyle: NotePageStyle,
    colorTag: NoteColorTag,
    readOnly: Boolean,
    onAddStroke: (SketchStroke) -> Unit,
    onEraseNearPoint: (Float, Float) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTool by remember { mutableStateOf(PenTool.PEN) }
    var eraserMode by remember { mutableStateOf(false) }
    var selectedColor by remember(colorTag) {
        mutableStateOf(if (colorTag.isLightPaper) 0xFF0F172A else 0xFFF8FAFC)
    }
    var brushSizePx by remember { mutableFloatStateOf(7f) }
    val activePoints = remember { mutableStateListOf<SketchPoint>() }
    var canvasWidthPx by remember { mutableFloatStateOf(1000f) }

    val canvasBg = Color(colorTag.hex)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!readOnly) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = !eraserMode && selectedTool == PenTool.PEN,
                            onClick = { eraserMode = false; selectedTool = PenTool.PEN; brushSizePx = 7f },
                            leadingIcon = { Icon(Icons.Default.Create, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Pen") }
                        )
                        FilterChip(
                            selected = !eraserMode && selectedTool == PenTool.MARKER,
                            onClick = { eraserMode = false; selectedTool = PenTool.MARKER; brushSizePx = 14f },
                            leadingIcon = { Icon(Icons.Default.Brush, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Brush") }
                        )
                        FilterChip(
                            selected = !eraserMode && selectedTool == PenTool.HIGHLIGHTER,
                            onClick = { eraserMode = false; selectedTool = PenTool.HIGHLIGHTER; brushSizePx = 26f },
                            leadingIcon = { Icon(Icons.Default.Highlight, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Highlight") }
                        )
                        FilterChip(
                            selected = eraserMode,
                            onClick = { eraserMode = !eraserMode },
                            leadingIcon = { Icon(Icons.Default.AutoFixNormal, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Eraser") }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState())
                        ) {
                            inkPalette.forEach { argb ->
                                val isSel = selectedColor == argb && !eraserMode
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb))
                                        .border(
                                            width = if (isSel) 2.5.dp else 1.dp,
                                            color = if (isSel) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.5f),
                                            shape = CircleShape
                                        )
                                        .clickable {
                                            selectedColor = argb
                                            eraserMode = false
                                        }
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = onUndo, enabled = strokes.isNotEmpty()) {
                                Icon(Icons.Default.Undo, contentDescription = "Undo stroke")
                            }
                            IconButton(onClick = onRedo, enabled = redoStrokes.isNotEmpty()) {
                                Icon(Icons.Default.Redo, contentDescription = "Redo stroke")
                            }
                            IconButton(onClick = onClearAll, enabled = strokes.isNotEmpty()) {
                                Icon(Icons.Default.DeleteSweep, contentDescription = "Clear canvas", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Tip Size", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(8.dp))
                        Slider(
                            value = brushSizePx,
                            onValueChange = { brushSizePx = it },
                            valueRange = 3f..32f,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = canvasBg,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp)
                .clip(RoundedCornerShape(16.dp))
                .testTag("notepad_sketch_canvas")
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                val gestureModifier = if (!readOnly) {
                    Modifier.pointerInput(eraserMode, selectedTool, selectedColor, brushSizePx) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val h = size.height.toFloat().coerceAtLeast(1f)
                                canvasWidthPx = w
                                val nx = (offset.x / w).coerceIn(0f, 1f)
                                val ny = (offset.y / h).coerceIn(0f, 1f)
                                if (eraserMode) {
                                    onEraseNearPoint(nx, ny)
                                } else {
                                    activePoints.clear()
                                    activePoints.add(SketchPoint(nx, ny))
                                }
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val h = size.height.toFloat().coerceAtLeast(1f)
                                val nx = (change.position.x / w).coerceIn(0f, 1f)
                                val ny = (change.position.y / h).coerceIn(0f, 1f)
                                if (eraserMode) {
                                    onEraseNearPoint(nx, ny)
                                } else {
                                    activePoints.add(SketchPoint(nx, ny))
                                }
                            },
                            onDragEnd = {
                                if (!eraserMode && activePoints.isNotEmpty()) {
                                    val alpha = if (selectedTool == PenTool.HIGHLIGHTER) 0.42f else 1f
                                    onAddStroke(
                                        SketchStroke(
                                            points = activePoints.toList(),
                                            colorArgb = selectedColor,
                                            widthRatio = (brushSizePx / canvasWidthPx).coerceIn(0.002f, 0.06f),
                                            alpha = alpha
                                        )
                                    )
                                }
                                activePoints.clear()
                            },
                            onDragCancel = {
                                activePoints.clear()
                            }
                        )
                    }
                } else Modifier

                Canvas(modifier = Modifier.fillMaxSize().then(gestureModifier)) {
                    drawPageBackground(pageStyle, colorTag.isLightPaper)
                    strokes.forEach { stroke ->
                        drawSketchStroke(stroke)
                    }
                    if (activePoints.isNotEmpty()) {
                        val previewStroke = SketchStroke(
                            points = activePoints.toList(),
                            colorArgb = selectedColor,
                            widthRatio = (brushSizePx / size.width.coerceAtLeast(1f)).coerceIn(0.002f, 0.06f),
                            alpha = if (selectedTool == PenTool.HIGHLIGHTER) 0.42f else 1f
                        )
                        drawSketchStroke(previewStroke)
                    }
                }

                if (strokes.isEmpty() && activePoints.isEmpty()) {
                    Text(
                        text = if (readOnly) "Empty canvas" else "Draw notes, diagrams, or signatures with finger or stylus...",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (colorTag.isLightPaper) Color(0xFF64748B) else Color(0xFF94A3B8),
                        modifier = Modifier.align(Alignment.Center).padding(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun SketchThumbnailPreview(
    strokes: List<SketchStroke>,
    colorTag: NoteColorTag,
    pageStyle: NotePageStyle,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(colorTag.hex),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        modifier = modifier.fillMaxWidth().height(92.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawPageBackground(pageStyle, colorTag.isLightPaper)
            strokes.forEach { drawSketchStroke(it) }
        }
    }
}

private fun DrawScope.drawPageBackground(style: NotePageStyle, isLightPaper: Boolean) {
    val guideColor = if (isLightPaper) Color(0xFF94A3B8).copy(alpha = 0.35f) else Color.White.copy(alpha = 0.09f)
    when (style) {
        NotePageStyle.PLAIN -> Unit
        NotePageStyle.RULED -> {
            val step = size.height / 10f
            var y = step
            while (y < size.height) {
                drawLine(guideColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.2f)
                y += step
            }
        }
        NotePageStyle.GRID -> {
            val step = 28.dp.toPx().coerceAtLeast(24f)
            var x = step
            while (x < size.width) {
                drawLine(guideColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                x += step
            }
            var y = step
            while (y < size.height) {
                drawLine(guideColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                y += step
            }
        }
        NotePageStyle.DOTS -> {
            val step = 22.dp.toPx().coerceAtLeast(18f)
            var y = step
            while (y < size.height) {
                var x = step
                while (x < size.width) {
                    drawCircle(guideColor, radius = 1.5f, center = Offset(x, y))
                    x += step
                }
                y += step
            }
        }
    }
}

private fun DrawScope.drawSketchStroke(stroke: SketchStroke) {
    if (stroke.points.isEmpty()) return
    val strokeColor = Color(stroke.colorArgb).copy(alpha = stroke.alpha)
    val pxWidth = (stroke.widthRatio * size.width).coerceIn(2f, 48f)
    if (stroke.points.size == 1) {
        val p = stroke.points.first()
        drawCircle(strokeColor, radius = pxWidth / 2f, center = Offset(p.x * size.width, p.y * size.height))
        return
    }
    val path = Path().apply {
        val first = stroke.points.first()
        moveTo(first.x * size.width, first.y * size.height)
        for (i in 1 until stroke.points.size) {
            val prev = stroke.points[i - 1]
            val curr = stroke.points[i]
            val midX = ((prev.x + curr.x) / 2f) * size.width
            val midY = ((prev.y + curr.y) / 2f) * size.height
            quadraticTo(prev.x * size.width, prev.y * size.height, midX, midY)
        }
        val last = stroke.points.last()
        lineTo(last.x * size.width, last.y * size.height)
    }
    drawPath(
        path = path,
        color = strokeColor,
        style = Stroke(width = pxWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}
