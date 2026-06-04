package com.venkatbhoogarbh.CipherTrack

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DonutChart(
    data: List<CategorySpending>,
    modifier: Modifier = Modifier,
    isDarkMode: Boolean = false
) {
    // Pre-calculate total amount
    val totalAmount = remember(data) { data.sumOf { it.amount } }
    
    // Pre-calculate angles to avoid math in draw block
    val chartArcs = remember(data, totalAmount) {
        var currentStartAngle = -90f
        data.map { category ->
            val sweepAngle = if (totalAmount > 0) (category.amount / totalAmount * 360).toFloat() else 0f
            val arc = ChartArc(category.color, currentStartAngle, sweepAngle)
            currentStartAngle += sweepAngle
            arc
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Chart Area
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .padding(bottom = 16.dp)
        ) {
            val canvasWidth = size.width
            val canvasHeight = size.height
            
            val centerX = canvasWidth / 2
            val centerY = canvasHeight / 2
            val outerRadius = minOf(canvasWidth, canvasHeight) / 2 - 20f
            val innerRadius = outerRadius * 0.6f
            val strokeWidth = outerRadius - innerRadius
            
            val arcSize = Size(outerRadius * 2, outerRadius * 2)
            val topLeft = Offset(centerX - outerRadius, centerY - outerRadius)

            chartArcs.forEach { arc ->
                if (arc.sweepAngle > 0) {
                    drawArc(
                        color = arc.color,
                        startAngle = arc.startAngle,
                        sweepAngle = arc.sweepAngle,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth)
                    )
                }
            }
        }

        // Legend Area
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.Center,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            maxItemsInEachRow = Int.MAX_VALUE
        ) {
            data.forEach { category ->
                val percentage = if (totalAmount > 0) (category.amount / totalAmount * 100).toInt() else 0
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(category.color, shape = CircleShape)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${category.category} ($percentage%)",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isDarkMode) Color.White else Color.Black
                    )
                }
            }
        }
    }
}

private data class ChartArc(val color: Color, val startAngle: Float, val sweepAngle: Float)
