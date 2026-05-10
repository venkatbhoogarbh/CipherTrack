package com.venkatbhoogarbh.CipherTrack

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp

@Composable
fun DoubleBarChart(
    data: List<WeeklyFinancialData>,
    modifier: Modifier = Modifier,
    isDarkMode: Boolean = false
) {
    // Pre-calculate values outside draw block for performance
    val maxValue = data.maxOfOrNull { maxOf(it.income, it.expense) } ?: 0.0
    val maxScaledValue = if (maxValue > 0) maxValue * 1.2 else 1000.0
    
    // Cache Paint objects
    val axisColor = if (isDarkMode) android.graphics.Color.WHITE else android.graphics.Color.GRAY
    val axisPaint = remember(isDarkMode) {
        android.graphics.Paint().apply {
            color = axisColor
            strokeWidth = 2f
            style = android.graphics.Paint.Style.STROKE
        }
    }
    
    val incomeBarPaint = remember {
        android.graphics.Paint().apply {
            color = android.graphics.Color.parseColor("#00C853")
            style = android.graphics.Paint.Style.FILL
        }
    }
    
    val expenseBarPaint = remember {
        android.graphics.Paint().apply {
            color = android.graphics.Color.parseColor("#FF5252")
            style = android.graphics.Paint.Style.FILL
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
        
        // Draw Y-axis
        drawContext.canvas.nativeCanvas.drawLine(
            padding,
            padding,
            padding,
            canvasHeight - padding,
            axisPaint
        )

        // Draw X-axis
        drawContext.canvas.nativeCanvas.drawLine(
            padding,
            canvasHeight - padding,
            canvasWidth - padding,
            canvasHeight - padding,
            axisPaint
        )
        
        // Draw bars
        val barWidth = (chartWidth / data.size) * 0.3f
        val barGap = (chartWidth / data.size) * 0.1f
        val groupGap = (chartWidth / data.size) * 0.2f
        
        data.forEachIndexed { index, weekData ->
            val groupCenterX = padding + (chartWidth / data.size) * (index + 0.5f)
            
            // Income bar
            val incomeHeight = ((weekData.income / maxScaledValue) * chartHeight).toFloat()
            val incomeBarLeft = groupCenterX - barWidth - (barGap / 2)
            val incomeBarRight = groupCenterX - (barGap / 2)
            val incomeBarTop = canvasHeight - padding - incomeHeight
            val incomeBarBottom = canvasHeight - padding
            
            drawRect(
                color = Color(android.graphics.Color.parseColor("#00C853")),
                topLeft = Offset(incomeBarLeft, incomeBarTop),
                size = androidx.compose.ui.geometry.Size(
                    width = barWidth,
                    height = incomeHeight
                )
            )
            
            // Expense bar
            val expenseHeight = ((weekData.expense / maxScaledValue) * chartHeight).toFloat()
            val expenseBarLeft = groupCenterX + (barGap / 2)
            val expenseBarRight = groupCenterX + barWidth + (barGap / 2)
            val expenseBarTop = canvasHeight - padding - expenseHeight
            val expenseBarBottom = canvasHeight - padding
            
            drawRect(
                color = Color(android.graphics.Color.parseColor("#FF5252")),
                topLeft = Offset(expenseBarLeft, expenseBarTop),
                size = androidx.compose.ui.geometry.Size(
                    width = barWidth,
                    height = expenseHeight
                )
            )
            
            // Draw week label
            drawContext.canvas.nativeCanvas.drawText(
                weekData.weekLabel,
                groupCenterX,
                canvasHeight - padding + 25f,
                textPaint
            )
            
            // Draw date below day name
            if (weekData.date.isNotEmpty()) {
                drawContext.canvas.nativeCanvas.drawText(
                    weekData.date,
                    groupCenterX,
                    canvasHeight - padding + 50f,
                    datePaint
                )
            }
        }
    }
}
