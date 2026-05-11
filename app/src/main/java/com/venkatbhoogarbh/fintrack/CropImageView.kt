package com.venkatbhoogarbh.CipherTrack

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.util.AttributeSet
import android.view.MotionEvent
import androidx.appcompat.widget.AppCompatImageView

class CropImageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : AppCompatImageView(context, attrs) {

    private var cropRect: Rect? = null
    private var isDragging = false
    private var dragHandle: Int = 0 // 0=none, 1=top-left, 2=top-right, 3=bottom-left, 4=bottom-right, 5=move
    private var lastX = 0f
    private var lastY = 0f
    private val handleSize = 30f
    private val paint = Paint().apply {
        color = 0xFFFF0000.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    private val dimPaint = Paint().apply {
        color = 0x80000000.toInt()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        // Dim the area outside the crop rectangle
        cropRect?.let { rect ->
            if (rect.width() > 0 && rect.height() > 0) {
                // Draw dimmed overlay outside crop area
                canvas.drawRect(0f, 0f, width.toFloat(), rect.top.toFloat(), dimPaint)
                canvas.drawRect(0f, rect.bottom.toFloat(), width.toFloat(), height.toFloat(), dimPaint)
                canvas.drawRect(0f, rect.top.toFloat(), rect.left.toFloat(), rect.bottom.toFloat(), dimPaint)
                canvas.drawRect(rect.right.toFloat(), rect.top.toFloat(), width.toFloat(), rect.bottom.toFloat(), dimPaint)
                
                // Draw crop rectangle border
                canvas.drawRect(rect, paint)
                
                // Draw corner handles
                val handleSize = this.handleSize
                canvas.drawRect(rect.left - handleSize/2, rect.top - handleSize/2, 
                                 rect.left + handleSize/2, rect.top + handleSize/2, paint)
                canvas.drawRect(rect.right - handleSize/2, rect.top - handleSize/2, 
                                 rect.right + handleSize/2, rect.top + handleSize/2, paint)
                canvas.drawRect(rect.left - handleSize/2, rect.bottom - handleSize/2, 
                                 rect.left + handleSize/2, rect.bottom + handleSize/2, paint)
                canvas.drawRect(rect.right - handleSize/2, rect.bottom - handleSize/2, 
                                 rect.right + handleSize/2, rect.bottom + handleSize/2, paint)
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                lastX = event.x
                lastY = event.y
                isDragging = true
                dragHandle = getDragHandle(event.x, event.y)
                
                if (dragHandle == 0) {
                    // Initialize crop rectangle if not set
                    if (cropRect == null || cropRect!!.isEmpty) {
                        cropRect = Rect(
                            (event.x - 100).toInt(),
                            (event.y - 100).toInt(),
                            (event.x + 100).toInt(),
                            (event.y + 100).toInt()
                        )
                        ensureCropRectInBounds()
                    } else {
                        dragHandle = 5 // Move mode
                    }
                }
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (isDragging && cropRect != null) {
                    val dx = event.x - lastX
                    val dy = event.y - lastY
                    
                    when (dragHandle) {
                        1 -> { // Top-left
                            cropRect!!.left += dx.toInt()
                            cropRect!!.top += dy.toInt()
                        }
                        2 -> { // Top-right
                            cropRect!!.right += dx.toInt()
                            cropRect!!.top += dy.toInt()
                        }
                        3 -> { // Bottom-left
                            cropRect!!.left += dx.toInt()
                            cropRect!!.bottom += dy.toInt()
                        }
                        4 -> { // Bottom-right
                            cropRect!!.right += dx.toInt()
                            cropRect!!.bottom += dy.toInt()
                        }
                        5 -> { // Move
                            cropRect!!.offset(dx.toInt(), dy.toInt())
                        }
                    }
                    
                    ensureCropRectInBounds()
                    lastX = event.x
                    lastY = event.y
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                isDragging = false
                dragHandle = 0
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun getDragHandle(x: Float, y: Float): Int {
        cropRect ?: return 0
        val hs = handleSize
        
        // Check corner handles
        if (isNearPoint(x, y, cropRect!!.left.toFloat(), cropRect!!.top.toFloat(), hs)) return 1
        if (isNearPoint(x, y, cropRect!!.right.toFloat(), cropRect!!.top.toFloat(), hs)) return 2
        if (isNearPoint(x, y, cropRect!!.left.toFloat(), cropRect!!.bottom.toFloat(), hs)) return 3
        if (isNearPoint(x, y, cropRect!!.right.toFloat(), cropRect!!.bottom.toFloat(), hs)) return 4
        
        // Check if inside crop rectangle
        if (x > cropRect!!.left && x < cropRect!!.right && 
            y > cropRect!!.top && y < cropRect!!.bottom) return 5
        
        return 0
    }

    private fun isNearPoint(x: Float, y: Float, px: Float, py: Float, threshold: Float): Boolean {
        return kotlin.math.abs(x - px) < threshold && kotlin.math.abs(y - py) < threshold
    }

    private fun ensureCropRectInBounds() {
        cropRect ?: return
        
        cropRect!!.left = cropRect!!.left.coerceIn(0, width)
        cropRect!!.top = cropRect!!.top.coerceIn(0, height)
        cropRect!!.right = cropRect!!.right.coerceIn(0, width)
        cropRect!!.bottom = cropRect!!.bottom.coerceIn(0, height)
        
        // Ensure minimum size
        if (cropRect!!.width() < 50) cropRect!!.right = cropRect!!.left + 50
        if (cropRect!!.height() < 50) cropRect!!.bottom = cropRect!!.top + 50
    }

    fun getCropRect(): Rect? = cropRect

    fun getCropRectInBitmap(): Rect? {
        val rect = cropRect ?: return null
        val drawable = drawable ?: return null
        
        val matrix = Matrix()
        imageMatrix.invert(matrix)
        
        val pts = floatArrayOf(
            rect.left.toFloat(), rect.top.toFloat(),
            rect.right.toFloat(), rect.bottom.toFloat()
        )
        matrix.mapPoints(pts)
        
        // Ensure values are in order and within bitmap bounds
        val left = minOf(pts[0], pts[2]).toInt().coerceIn(0, drawable.intrinsicWidth)
        val top = minOf(pts[1], pts[3]).toInt().coerceIn(0, drawable.intrinsicHeight)
        val right = maxOf(pts[0], pts[2]).toInt().coerceIn(0, drawable.intrinsicWidth)
        val bottom = maxOf(pts[1], pts[3]).toInt().coerceIn(0, drawable.intrinsicHeight)
        
        return Rect(left, top, right, bottom)
    }

    override fun setImageBitmap(bm: android.graphics.Bitmap?) {
        super.setImageBitmap(bm)
        // Initialize crop rect to 80% of view size after layout
        post {
            if (width > 0 && height > 0) {
                cropRect = Rect(
                    (width * 0.1).toInt(), 
                    (height * 0.1).toInt(), 
                    (width * 0.9).toInt(), 
                    (height * 0.9).toInt()
                )
                invalidate()
            }
        }
    }
}
