package com.venkatbhoogarbh.CipherTrack

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun DonutChart(
    data: List<CategorySpending>,
    modifier: Modifier = Modifier,
    isDarkMode: Boolean = false
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(200.dp)
    ) {
        val canvasWidth = size.width
        val canvasHeight = size.height
        
        val centerX = canvasWidth / 2
        val centerY = canvasHeight / 2 - 20f
        val outerRadius = minOf(canvasWidth, canvasHeight) / 2 - 40f
        val innerRadius = outerRadius * 0.6f
        
        // Calculate total amount
        val totalAmount = data.sumOf { it.amount }
        
        // Initialize Paint objects outside draw loop for performance
        val textColor = if (isDarkMode) android.graphics.Color.WHITE else android.graphics.Color.BLACK
        val textPaint = android.graphics.Paint().apply {
            color = textColor
            textSize = 28f
            textAlign = android.graphics.Paint.Align.CENTER
        }
        
        val legendTextPaint = android.graphics.Paint().apply {
            color = textColor
            textSize = 24f
            textAlign = android.graphics.Paint.Align.LEFT
        }
        
        // Draw donut segments
        var startAngle = -90f
        
        data.forEach { category ->
            if (category.amount > 0 && totalAmount > 0) {
                val sweepAngle = (category.amount / totalAmount * 360).toFloat()
                
                // Draw arc
                drawArc(
                    color = category.color,
                    startAngle = startAngle,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = Offset(centerX - outerRadius, centerY - outerRadius),
                    size = Size(outerRadius * 2, outerRadius * 2),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = outerRadius - innerRadius)
                )
                
                startAngle += sweepAngle
            }
        }
        
        // Draw legend
        var legendY = canvasHeight - 40f
        val legendX = 20f
        val legendItemWidth = (canvasWidth - 40f) / data.size
        
        data.forEachIndexed { index, category ->
            val legendItemX = legendX + (index * legendItemWidth)
            
            // Draw color circle
            val circlePaint = android.graphics.Paint().apply {
                color = category.color.hashCode()
                style = android.graphics.Paint.Style.FILL
            }
            
            drawContext.canvas.nativeCanvas.drawCircle(
                legendItemX + 10f,
                legendY,
                8f,
                circlePaint
            )
            
            // Draw category name
            drawContext.canvas.nativeCanvas.drawText(
                category.category,
                legendItemX + 25f,
                legendY + 8f,
                legendTextPaint
            )
        }
    }
}
