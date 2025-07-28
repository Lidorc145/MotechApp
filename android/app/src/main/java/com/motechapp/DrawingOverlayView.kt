package com.motechapp

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.util.AttributeSet
import android.view.View
import androidx.camera.view.PreviewView
import kotlin.math.max
import kotlin.math.min
// וודא ש-FaceConnectionsData מיובא אם הוא קובץ נפרד
import com.motechapp.FaceConnectionsData // <-- וודא שהייבוא הזה קיים


class DrawingOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val posePointPaint = Paint().apply {
        color = Color.rgb(245, 117, 66) // Pose points color (orange-pink)
        style = Paint.Style.FILL
        strokeWidth = 8f // Pose point thickness (diameter)
        isAntiAlias = true
    }
    private val poseLinePaint = Paint().apply {
        color = Color.rgb(245, 66, 230) // Pose line color (purple-pink)
        style = Paint.Style.STROKE
        strokeWidth = 2f // Pose line thickness
        isAntiAlias = true
    }

    private val facePointPaint = Paint().apply {
        color = Color.rgb(80, 110, 10) // Face points color (dark green)
        style = Paint.Style.FILL
        strokeWidth = 2f // Face point thickness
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
    private val smoothingFactor = 0.8f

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

        poseLandmarks = applySmoothing(newPoseLandmarks, poseLandmarks)
        faceLandmarks = applySmoothing(newFaceLandmarks, faceLandmarks)
        leftHandLandmarks = applySmoothing(newLeftHandLandmarks, leftHandLandmarks)
        rightHandLandmarks = applySmoothing(newRightHandLandmarks, rightHandLandmarks)

        landmarks = poseLandmarks + faceLandmarks + leftHandLandmarks + rightHandLandmarks

        postInvalidate()
    }

    private fun applySmoothing(newPoints: List<PointF>, oldSmoothedPoints: List<PointF>): List<PointF> {
        if (oldSmoothedPoints.isEmpty() || oldSmoothedPoints.size != newPoints.size) {
            return newPoints.map { PointF(it.x, it.y) }
        }

        return newPoints.mapIndexed { index, newPoint ->
            val oldPoint = oldSmoothedPoints[index]
            PointF(
                oldPoint.x * smoothingFactor + newPoint.x * (1 - smoothingFactor),
                oldPoint.y * smoothingFactor + newPoint.y * (1 - smoothingFactor)
            )
        }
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
        drawConnections(canvas, poseLandmarks, POSE_CONNECTIONS, mapPoint, poseLinePaint)

        drawPoints(canvas, faceLandmarks, mapPoint, facePointPaint)
        // **תיקון כאן: שימוש בקבוע FACE_CONNECTIONS מתוך FaceConnectionsData**
        drawConnections(canvas, faceLandmarks, FaceConnectionsData.FACE_CONNECTIONS, mapPoint, faceLinePaint)


        drawPoints(canvas, faceLandmarks, mapPoint, facePointPaint)
        drawConnections(canvas, faceLandmarks, FaceConnectionsData.FACEMESH_TESSELATION, mapPoint, faceMeshLinePaint)

        drawPoints(canvas, leftHandLandmarks, mapPoint, leftHandPointPaint)
        drawConnections(canvas, leftHandLandmarks, HAND_CONNECTIONS, mapPoint, leftHandLinePaint)

        drawPoints(canvas, rightHandLandmarks, mapPoint, rightHandPointPaint)
        drawConnections(canvas, rightHandLandmarks, HAND_CONNECTIONS, mapPoint, rightHandLinePaint)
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

    companion object {
        val POSE_CONNECTIONS = listOf(
            0 to 1, 1 to 2, 2 to 3, 3 to 7,
            0 to 4, 4 to 5, 5 to 6, 6 to 8,
            9 to 10,
            11 to 12, 11 to 13, 13 to 15,
            15 to 17, 17 to 19, 19 to 15, 15 to 21,
            12 to 14, 14 to 16,
            16 to 18, 18 to 20, 20 to 16, 16 to 22,
            11 to 23, 12 to 24, 23 to 24,
            23 to 25, 25 to 27, 27 to 29, 29 to 31, 31 to 27,
            24 to 26, 26 to 28, 28 to 30, 30 to 32, 32 to 28
        )

        // FACE_CONNECTIONS will now be sourced from FaceConnectionsData.FACE_CONNECTIONS
        // No longer defined here, as it comes from FaceConnectionsData.
        // val FACE_CONNECTIONS = listOf(...) <-- REMOVE THIS ENTIRE LIST FROM HERE

        val HAND_CONNECTIONS = listOf(
            0 to 1, 1 to 2, 2 to 3, 3 to 4,
            0 to 5, 5 to 6, 6 to 7, 7 to 8,
            5 to 9, 9 to 10, 10 to 11, 11 to 12,
            9 to 13, 13 to 14, 14 to 15, 15 to 16,
            13 to 17, 17 to 18, 18 to 19, 19 to 20,
            0 to 17
        )
    }
}
