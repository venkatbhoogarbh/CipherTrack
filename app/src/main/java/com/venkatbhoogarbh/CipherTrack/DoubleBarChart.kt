package com.venkatbhoogarbh.CipherTrack

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

@Composable
fun DoubleBarChart(
    data: List<WeeklyFinancialData>,
    modifier: Modifier = Modifier,
    isDarkMode: Boolean = false
) {
    // Tooltip state
    var selectedBarInfo by remember { mutableStateOf<SelectedBarInfo?>(null) }

    // Reset tooltip when data changes (e.g., switching from Week to Month)
    LaunchedEffect(data) {
        selectedBarInfo = null
    }
    
    // 1. Calculate a "pretty" max value and step size for the Y-axis
    val rawMax = data.maxOfOrNull { maxOf(it.income, it.expense) } ?: 0.0
    
    val yAxisInfo = remember(rawMax) {
        if (rawMax <= 0) {
            YAxisInfo(max = 1000.0, step = 250.0)
        } else {
            // Find power of 10
            val exponent = Math.floor(Math.log10(rawMax)).toInt()
            val powerOf10 = Math.pow(10.0, exponent.toDouble())
            
            // Normalize value between 1 and 10
            val normalized = rawMax / powerOf10
            
            // Choose a "nice" step
            val stepScale = when {
                normalized <= 2.0 -> 0.5
                normalized <= 5.0 -> 1.0
                else -> 2.0
            }
            
            val step = stepScale * powerOf10
            // Round up to nearest step
            val max = Math.ceil(rawMax / step) * step
            
            // If the max is too close to rawMax, add one more step for padding
            val finalMax = if (max == rawMax) max + step else max
            YAxisInfo(max = finalMax, step = step)
        }
    }
    
    // Cache Paint objects
    val axisColor = if (isDarkMode) android.graphics.Color.WHITE else android.graphics.Color.GRAY
    val axisPaint = remember(isDarkMode) {
        android.graphics.Paint().apply {
            color = axisColor
            strokeWidth = 2f
            style = android.graphics.Paint.Style.STROKE
        }
    }
    
    val textPaint = remember(isDarkMode) {
        android.graphics.Paint().apply {
            color = if (isDarkMode) android.graphics.Color.WHITE else android.graphics.Color.BLACK
            textSize = 28f
            textAlign = android.graphics.Paint.Align.CENTER
        }
    }

    val yAxisLabelPaint = remember(isDarkMode) {
        android.graphics.Paint().apply {
            color = if (isDarkMode) android.graphics.Color.LTGRAY else android.graphics.Color.GRAY
            textSize = 22f
            textAlign = android.graphics.Paint.Align.RIGHT
        }
    }

    val tooltipPaint = remember(isDarkMode) {
        android.graphics.Paint().apply {
            color = if (isDarkMode) android.graphics.Color.WHITE else android.graphics.Color.BLACK
            textSize = 26f
            textAlign = android.graphics.Paint.Align.CENTER
            isFakeBoldText = true
        }
    }

    val tooltipBgPaint = remember(isDarkMode) {
        android.graphics.Paint().apply {
            color = if (isDarkMode) 0xFF444444.toInt() else 0xFFEEEEEE.toInt()
            style = android.graphics.Paint.Style.FILL
            setShadowLayer(4f, 0f, 2f, 0x44000000)
        }
    }

    val incomeColor = Color(0xFF00C853)
    val expenseColor = Color(0xFFFF5252)
    
    Box(modifier = modifier.fillMaxWidth().height(200.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .pointerInput(data, yAxisInfo) {
                    detectTapGestures { offset ->
                        // Hit testing
                        val leftPadding = 85f
                        val rightPadding = 40f
                        val topPadding = 40f
                        val bottomPadding = 60f
                        val chartWidth = size.width - leftPadding - rightPadding
                        val chartHeight = size.height - topPadding - bottomPadding
                        val groupWidth = if (data.isNotEmpty()) chartWidth / data.size else chartWidth
                        val barWidth = groupWidth * 0.35f
                        val barGap = groupWidth * 0.05f

                        var found = false
                        data.forEachIndexed { index, weekData ->
                            val groupCenterX = leftPadding + groupWidth * (index + 0.5f)
                            
                            // Income bar rect
                            val incomeHeight = ((weekData.income / yAxisInfo.max) * chartHeight).toFloat()
                            val incomeBarLeft = groupCenterX - barWidth - (barGap / 2)
                            val incomeBarTop = size.height - bottomPadding - incomeHeight
                            val incomeRect = Rect(incomeBarLeft, incomeBarTop, incomeBarLeft + barWidth, size.height - bottomPadding)

                            // Expense bar rect
                            val expenseHeight = ((weekData.expense / yAxisInfo.max) * chartHeight).toFloat()
                            val expenseBarLeft = groupCenterX + (barGap / 2)
                            val expenseBarTop = size.height - bottomPadding - expenseHeight
                            val expenseRect = Rect(expenseBarLeft, expenseBarTop, expenseBarLeft + barWidth, size.height - bottomPadding)

                            if (incomeRect.contains(offset) && weekData.income > 0) {
                                selectedBarInfo = SelectedBarInfo("₹${weekData.income}", Offset(incomeRect.center.x, incomeRect.top))
                                found = true
                            } else if (expenseRect.contains(offset) && weekData.expense > 0) {
                                selectedBarInfo = SelectedBarInfo("₹${weekData.expense}", Offset(expenseRect.center.x, expenseRect.top))
                                found = true
                            }
                        }
                        if (!found) selectedBarInfo = null
                    }
                }
        ) {
            val canvasWidth = size.width
            val canvasHeight = size.height
            
            // Increase left padding to fit Y-axis labels
            val leftPadding = 85f
            val rightPadding = 40f
            val topPadding = 40f
            val bottomPadding = 60f
            
            val chartWidth = canvasWidth - leftPadding - rightPadding
            val chartHeight = canvasHeight - topPadding - bottomPadding
            
            drawIntoCanvas { canvas ->
                val nativeCanvas = canvas.nativeCanvas
                
                // Draw Y-axis Scale Labels and Grid Lines
                val numSteps = (yAxisInfo.max / yAxisInfo.step).toInt()
                for (i in 0..numSteps) {
                    val value = i * yAxisInfo.step
                    val yPos = canvasHeight - bottomPadding - ((value / yAxisInfo.max) * chartHeight).toFloat()
                    
                    // Draw Label
                    val label = if (value >= 1000) "${(value / 1000).toInt()}k" else value.toInt().toString()
                    nativeCanvas.drawText(
                        label,
                        leftPadding - 10f,
                        yPos + 8f,
                        yAxisLabelPaint
                    )
                    
                    // Draw subtle horizontal grid line
                    if (i > 0) {
                        val gridPaint = android.graphics.Paint().apply {
                            color = if (isDarkMode) 0x22FFFFFF else 0x11000000
                            strokeWidth = 1f
                        }
                        nativeCanvas.drawLine(leftPadding, yPos, canvasWidth - rightPadding, yPos, gridPaint)
                    }
                }

                // Draw Y-axis line
                nativeCanvas.drawLine(leftPadding, topPadding, leftPadding, canvasHeight - bottomPadding, axisPaint)

                // Draw X-axis line
                nativeCanvas.drawLine(leftPadding, canvasHeight - bottomPadding, canvasWidth - rightPadding, canvasHeight - bottomPadding, axisPaint)
                
                // Draw bars
                val groupWidth = if (data.isNotEmpty()) chartWidth / data.size else chartWidth
                val barWidth = groupWidth * 0.35f
                val barGap = groupWidth * 0.05f
                
                data.forEachIndexed { index, weekData ->
                    val groupCenterX = leftPadding + groupWidth * (index + 0.5f)
                    
                    // Income bar
                    val incomeHeight = ((weekData.income / yAxisInfo.max) * chartHeight).toFloat()
                    val incomeBarLeft = groupCenterX - barWidth - (barGap / 2)
                    val incomeBarTop = canvasHeight - bottomPadding - incomeHeight
                    
                    if (incomeHeight > 0) {
                        drawRect(
                            color = incomeColor,
                            topLeft = Offset(incomeBarLeft, incomeBarTop),
                            size = Size(width = barWidth, height = incomeHeight)
                        )
                    }
                    
                    // Expense bar
                    val expenseHeight = ((weekData.expense / yAxisInfo.max) * chartHeight).toFloat()
                    val expenseBarLeft = groupCenterX + (barGap / 2)
                    val expenseBarTop = canvasHeight - bottomPadding - expenseHeight
                    
                    if (expenseHeight > 0) {
                        drawRect(
                            color = expenseColor,
                            topLeft = Offset(expenseBarLeft, expenseBarTop),
                            size = Size(width = barWidth, height = expenseHeight)
                        )
                    }
                    
                    // Draw week label
                    nativeCanvas.drawText(
                        weekData.weekLabel,
                        groupCenterX,
                        canvasHeight - bottomPadding + 35f,
                        textPaint
                    )
                }

                // Draw Tooltip if a bar is selected
                selectedBarInfo?.let { info ->
                    val textWidth = tooltipPaint.measureText(info.text)
                    val rect = android.graphics.RectF(
                        info.position.x - (textWidth / 2) - 15f,
                        info.position.y - 45f,
                        info.position.x + (textWidth / 2) + 15f,
                        info.position.y - 5f
                    )
                    nativeCanvas.drawRoundRect(rect, 10f, 10f, tooltipBgPaint)
                    nativeCanvas.drawText(info.text, info.position.x, info.position.y - 15f, tooltipPaint)
                }
            }
        }
    }
}

private data class YAxisInfo(val max: Double, val step: Double)
private data class SelectedBarInfo(val text: String, val position: Offset)
