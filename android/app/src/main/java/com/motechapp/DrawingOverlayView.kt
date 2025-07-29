package com.motechapp

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.util.AttributeSet
import android.view.View
import androidx.camera.view.PreviewView
import kotlin.math.*
import kotlin.math.min
import android.util.Log
import com.motechapp.FaceConnectionsData


class DrawingOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val posePointPaint = Paint().apply {
        color = Color.rgb(255, 255, 0)
        style = Paint.Style.FILL
        strokeWidth = 20f
        isAntiAlias = true
    }
    private val poseLinePaint = Paint().apply {
        color = Color.rgb(255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = 5f
        isAntiAlias = true
    }

    private val facePointPaint = Paint().apply {
        color = Color.rgb(0, 255, 255)
        style = Paint.Style.FILL
        strokeWidth = 10f
        isAntiAlias = true
    }
    private val faceLinePaint = Paint().apply {
        color = Color.rgb(80, 255, 121) // Face line color (light green)
        style = Paint.Style.STROKE
        strokeWidth = 1f // Face line thickness
        isAntiAlias = true
    }

    private val faceMeshLinePaint = Paint().apply {
        color = Color.rgb(80, 255, 121) // Face line color (light green)
        style = Paint.Style.STROKE
        strokeWidth = 1f // Face line thickness
        isAntiAlias = true
    }

    private val leftHandPointPaint = Paint().apply {
        color = Color.rgb(255, 138, 0) // Left hand points color (burgundy)
        style = Paint.Style.FILL
        strokeWidth = 8f // Left hand point thickness
        isAntiAlias = true
    }
    private val leftHandLinePaint = Paint().apply {
        color = Color.rgb(255, 255, 255) // Left hand line color (purple)
        style = Paint.Style.STROKE
        strokeWidth = 5f // Left hand line thickness
        isAntiAlias = true
    }

    private val rightHandPointPaint = Paint().apply {
        color = Color.rgb(80, 22, 10) // Right hand points color (dark brown)
        style = Paint.Style.FILL
        strokeWidth = 8f // Right hand point thickness
        isAntiAlias = true
    }
    private val rightHandLinePaint = Paint().apply {
        color = Color.rgb(80, 44, 121) // Right hand line color (dark blue)
        style = Paint.Style.STROKE
        strokeWidth = 2f // Right hand line thickness
        isAntiAlias = true
    }

    private var landmarks: List<PointF> = emptyList()

    private var imageWidth: Int = 0
    private var imageHeight: Int = 0
    private var previewWidth: Int = 0
    private var previewHeight: Int = 0

    private var previewScaleType: PreviewView.ScaleType = PreviewView.ScaleType.FILL_CENTER
    private var rotateLandmarks90DegreesClockwise: Boolean = true
//    private val smoothingFactor = 0.5f
    private val SMOOTHING_WINDOW_SIZE = 10
    private val facePointsHistory = mutableMapOf<Int, MutableList<PointF>>()

    private var poseLandmarks: List<PointF> = emptyList()
    private var faceLandmarks: List<PointF> = emptyList()
    private var leftHandLandmarks: List<PointF> = emptyList()
    private var rightHandLandmarks: List<PointF> = emptyList()

    fun setAllLandmarks(
        newPoseLandmarks: List<PointF>,
        newFaceLandmarks: List<PointF>,
        newLeftHandLandmarks: List<PointF>,
        newRightHandLandmarks: List<PointF>,
        inputWidth: Int,
        inputHeight: Int
    ) {
        imageWidth = inputWidth
        imageHeight = inputHeight

        poseLandmarks = newPoseLandmarks
        faceLandmarks = applySmoothing(newFaceLandmarks)
        leftHandLandmarks = newLeftHandLandmarks
        rightHandLandmarks = newRightHandLandmarks

        landmarks = poseLandmarks + faceLandmarks + leftHandLandmarks + rightHandLandmarks

        postInvalidate()
    }

    private fun applySmoothing(newPoints: List<PointF>): List<PointF> {
        if (newPoints.isEmpty()) {
            facePointsHistory.clear() // אם אין נקודות חדשות, נקה היסטוריה
            return emptyList()
        }

        val smoothedPoints = mutableListOf<PointF>()

        newPoints.forEachIndexed { index, newPoint ->
            // קבל את רשימת ההיסטוריה עבור הנקודה הנוכחית, או צור חדשה אם לא קיימת
            val history = facePointsHistory.getOrPut(index) { mutableListOf() }

            // הוסף את הנקודה החדשה להיסטוריה
            history.add(newPoint)

            // אם ההיסטוריה גדולה מגודל החלון, הסר את הנקודה הישנה ביותר
            if (history.size > SMOOTHING_WINDOW_SIZE) {
                history.removeAt(0)
            }

            // חשב את הממוצע של הנקודות בהיסטוריה
            var sumX = 0f
            var sumY = 0f
            for (point in history) {
                sumX += point.x
                sumY += point.y
            }

            val smoothedX = sumX / history.size
            val smoothedY = sumY / history.size

            smoothedPoints.add(PointF(smoothedX, smoothedY))
        }

        // אם מספר הנקודות השתנה (לדוגמה, אם האלגוריתם זיהה פחות נקודות), נקה את ההיסטוריה עבור האינדקסים שכבר לא קיימים
        // זהו טיפול במקרה קצה, אם האלגוריתם מחזיר מספר שונה של נקודות
        if (facePointsHistory.size > newPoints.size) {
            val currentIndices = newPoints.indices.toSet()
            val keysToRemove = facePointsHistory.keys.filter { it !in currentIndices }
            keysToRemove.forEach { facePointsHistory.remove(it) }
        }

        return smoothedPoints
    }

    fun calculatePixelDistance(
        newPoint: PointF,
        oldPoint: PointF,
        screenWidth: Int,
        screenHeight: Int
    ): Float {
        // המרת נקודות מנורמלות לפיקסלים
        val newPointX_pixel = newPoint.x * screenWidth
        val newPointY_pixel = newPoint.y * screenHeight
        val oldPointX_pixel = oldPoint.x * screenWidth
        val oldPointY_pixel = oldPoint.y * screenHeight

        // חישוב הפרשים בפיקסלים
        val deltaX_pixel = (newPointX_pixel - oldPointX_pixel).toDouble()
        val deltaY_pixel = (newPointY_pixel - oldPointY_pixel).toDouble()

        // חישוב המרחק האוקלידי בפיקסלים
        val distance = sqrt(deltaX_pixel.pow(2) + deltaY_pixel.pow(2)).toFloat()
        return distance
    }

    fun setPreviewSize(width: Int, height: Int) {
        previewWidth = width
        previewHeight = height
        postInvalidate()
    }

    fun setPreviewScaleType(scaleType: PreviewView.ScaleType) {
        previewScaleType = scaleType
        postInvalidate()
    }

    fun setRotateLandmarks(rotate: Boolean) {
        rotateLandmarks90DegreesClockwise = rotate
        postInvalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        if ((poseLandmarks.isEmpty() && faceLandmarks.isEmpty() && leftHandLandmarks.isEmpty() && rightHandLandmarks.isEmpty()) || imageWidth == 0 || imageHeight == 0 || previewWidth == 0 || previewHeight == 0) {
            return
        }

        val currentImageWidth = if (rotateLandmarks90DegreesClockwise) imageHeight else imageWidth
        val currentImageHeight = if (rotateLandmarks90DegreesClockwise) imageWidth else imageHeight

        val scale: Float
        var xOffset = 0f
        var yOffset = 0f

        val previewAspectRatio = previewWidth.toFloat() / previewHeight
        val imageAspectRatio = currentImageWidth.toFloat() / currentImageHeight

        when (previewScaleType) {
            PreviewView.ScaleType.FILL_CENTER, PreviewView.ScaleType.FILL_START, PreviewView.ScaleType.FILL_END -> {
                scale = maxOf(previewWidth.toFloat() / currentImageWidth, previewHeight.toFloat() / currentImageHeight)
                xOffset = (previewWidth - currentImageWidth * scale) / 2f
                yOffset = (previewHeight - currentImageHeight * scale) / 2f
            }
            PreviewView.ScaleType.FIT_CENTER, PreviewView.ScaleType.FIT_START, PreviewView.ScaleType.FIT_END -> {
                scale = minOf(previewWidth.toFloat() / currentImageWidth, previewHeight.toFloat() / currentImageHeight)
                xOffset = (previewWidth - currentImageWidth * scale) / 2f
                yOffset = (previewHeight - currentImageHeight * scale) / 2f
            }
            else -> {
                scale = minOf(previewWidth.toFloat() / currentImageWidth, previewHeight.toFloat() / currentImageHeight)
                xOffset = (previewWidth - currentImageWidth * scale) / 2f
                yOffset = (previewHeight - currentImageHeight * scale) / 2f
            }
        }

        val mapPoint: (PointF) -> PointF = { point ->
            var transformedX = point.x
            var transformedY = point.y

            if (rotateLandmarks90DegreesClockwise) {
                val originalX = transformedX
                val originalY = transformedY
                transformedX = 1f - originalY
                transformedY = originalX
            }
            PointF(
                transformedX * currentImageWidth * scale + xOffset,
                transformedY * currentImageHeight * scale + yOffset
            )
        }

        drawPoints(canvas, poseLandmarks, mapPoint, posePointPaint)
        drawConnections(canvas, poseLandmarks, FaceConnectionsData.POSE_CONNECTIONS, mapPoint, poseLinePaint)

        drawPoints(canvas, faceLandmarks, mapPoint, facePointPaint)
        // **תיקון כאן: שימוש בקבוע FACE_CONNECTIONS מתוך FaceConnectionsData**
        //drawConnections(canvas, faceLandmarks, FaceConnectionsData.FACE_CONNECTIONS, mapPoint, faceLinePaint)
       // drawConnections(canvas, faceLandmarks, FaceConnectionsData.FACEMESH_FACE_OVAL, mapPoint, faceMeshLinePaint)

        drawPoints(canvas, leftHandLandmarks, mapPoint, leftHandPointPaint)
        drawConnections(canvas, leftHandLandmarks, FaceConnectionsData.HAND_CONNECTIONS, mapPoint, leftHandLinePaint)

        drawPoints(canvas, rightHandLandmarks, mapPoint, rightHandPointPaint)
        drawConnections(canvas, rightHandLandmarks, FaceConnectionsData.HAND_CONNECTIONS, mapPoint, rightHandLinePaint)
    }

    private fun drawPoints(
        canvas: Canvas,
        points: List<PointF>,
        mapPoint: (PointF) -> PointF,
        paint: Paint
    ) {
        points.forEach { point ->
            val mappedPoint = mapPoint(point)
            canvas.drawCircle(mappedPoint.x, mappedPoint.y, paint.strokeWidth / 2, paint)
        }
    }

    private fun drawConnections(
        canvas: Canvas,
        points: List<PointF>,
        connections: List<Pair<Int, Int>>, // הפרמטר connections הוא כבר List<Pair<Int, Int>>
        mapPoint: (PointF) -> PointF,
        paint: Paint
    ) {
        if (points.isEmpty()) return

        connections.forEach { (startIdx, endIdx) ->
            if (startIdx >= 0 && startIdx < points.size && endIdx >= 0 && endIdx < points.size) {
                val startPoint = mapPoint(points[startIdx])
                val endPoint = mapPoint(points[endIdx])
                canvas.drawLine(startPoint.x, startPoint.y, endPoint.x, endPoint.y, paint)
            }
        }
    }
}
