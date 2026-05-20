package com.venkatbhoogarbh.CipherTrack

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp

@Composable
fun DoubleBarChart(
    data: List<WeeklyFinancialData>,
    modifier: Modifier = Modifier,
    isDarkMode: Boolean = false
) {
    // Pre-calculate values outside draw block for performance
    val maxValue = remember(data) { data.maxOfOrNull { maxOf(it.income, it.expense) } ?: 0.0 }
    val maxScaledValue = remember(maxValue) { if (maxValue > 0) maxValue * 1.2 else 1000.0 }
    
    // Cache Paint objects using remember to avoid allocations on every draw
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
            textSize = 32f
            textAlign = android.graphics.Paint.Align.CENTER
        }
    }
    
    val datePaint = remember {
        android.graphics.Paint().apply {
            color = android.graphics.Color.GRAY
            textSize = 24f
            textAlign = android.graphics.Paint.Align.CENTER
        }
    }

    val incomeColor = Color(0xFF00C853)
    val expenseColor = Color(0xFFFF5252)
    
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(200.dp)
    ) {
        val canvasWidth = size.width
        val canvasHeight = size.height
        
        val padding = 40f
        val chartWidth = canvasWidth - (padding * 2)
        val chartHeight = canvasHeight - (padding * 2)
        
        drawIntoCanvas { canvas ->
            val nativeCanvas = canvas.nativeCanvas
            
            // Draw Y-axis
            nativeCanvas.drawLine(padding, padding, padding, canvasHeight - padding, axisPaint)

            // Draw X-axis
            nativeCanvas.drawLine(padding, canvasHeight - padding, canvasWidth - padding, canvasHeight - padding, axisPaint)
            
            // Draw bars
            val groupWidth = if (data.isNotEmpty()) chartWidth / data.size else chartWidth
            val barWidth = groupWidth * 0.3f
            val barGap = groupWidth * 0.1f
            
            data.forEachIndexed { index, weekData ->
                val groupCenterX = padding + groupWidth * (index + 0.5f)
                
                // Income bar
                val incomeHeight = ((weekData.income / maxScaledValue) * chartHeight).toFloat()
                val incomeBarLeft = groupCenterX - barWidth - (barGap / 2)
                val incomeBarTop = canvasHeight - padding - incomeHeight
                
                drawRect(
                    color = incomeColor,
                    topLeft = Offset(incomeBarLeft, incomeBarTop),
                    size = Size(width = barWidth, height = incomeHeight)
                )
                
                // Expense bar
                val expenseHeight = ((weekData.expense / maxScaledValue) * chartHeight).toFloat()
                val expenseBarLeft = groupCenterX + (barGap / 2)
                val expenseBarTop = canvasHeight - padding - expenseHeight
                
                drawRect(
                    color = expenseColor,
                    topLeft = Offset(expenseBarLeft, expenseBarTop),
                    size = Size(width = barWidth, height = expenseHeight)
                )
                
                // Draw week label
                nativeCanvas.drawText(
                    weekData.weekLabel,
                    groupCenterX,
                    canvasHeight - padding + 35f,
                    textPaint
                )
                
                // Draw date below day name
                if (weekData.date.isNotEmpty()) {
                    nativeCanvas.drawText(
                        weekData.date,
                        groupCenterX,
                        canvasHeight - padding + 65f,
                        datePaint
                    )
                }
            }
        }
    }
}
