// In: android/app/src/main/java/com/motechapp/OverlayView.kt
package com.motechapp

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.util.Log
import android.view.View
import com.google.mediapipe.tasks.vision.holisticlandmarker.HolisticLandmarkerResult
import kotlin.math.max

class OverlayView(context: Context?, attrs: AttributeSet?) : View(context, attrs) {
    private val TAG = "OverlayView"
    private var results: HolisticLandmarkerResult? = null
    private var scaleFactor: Float = 1f
    private var imageWidth: Int = 1
    private var imageHeight: Int = 1

    private val pointPaint = Paint().apply {
        color = Color.YELLOW
        strokeWidth = 8f
        style = Paint.Style.FILL
    }

    private val posePaint = Paint().apply {
        color = Color.YELLOW
        strokeWidth = 6f
        style = Paint.Style.FILL
    }

    private val facePaint = Paint().apply {
        color = Color.GREEN
        strokeWidth = 2f
        style = Paint.Style.FILL
    }

    private val leftHandPaint = Paint().apply {
        color = Color.BLUE
        strokeWidth = 4f
        style = Paint.Style.FILL
    }

    private val rightHandPaint = Paint().apply {
        color = Color.RED
        strokeWidth = 4f
        style = Paint.Style.FILL
    }

    fun setResults(
        holisticLandmarkerResult: HolisticLandmarkerResult,
        imageHeight: Int,
        imageWidth: Int,
    ) {
        results = holisticLandmarkerResult
        this.imageHeight = imageHeight
        this.imageWidth = imageWidth
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        results?.let { holisticResult ->
            if (width == 0 || height == 0) return

            scaleFactor = max(width * 1f / imageWidth, height * 1f / imageHeight)

            try {
                // Draw pose landmarks
                val poseLandmarks = holisticResult.poseLandmarks()
                Log.d(TAG, "Pose landmarks count: ${poseLandmarks.size}")
                if (poseLandmarks.isNotEmpty()) {
                    drawBasicLandmarks(canvas, poseLandmarks, posePaint, "pose")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error drawing pose landmarks: ${e.message}")
            }

            try {
                // Draw face landmarks
                val faceLandmarks = holisticResult.faceLandmarks()
                Log.d(TAG, "Face landmarks count: ${faceLandmarks.size}")
                if (faceLandmarks.isNotEmpty()) {
                    drawBasicLandmarks(canvas, faceLandmarks, facePaint, "face")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error drawing face landmarks: ${e.message}")
            }

            try {
                // Draw left hand landmarks
                val leftHandLandmarks = holisticResult.leftHandLandmarks()
                Log.d(TAG, "Left hand landmarks count: ${leftHandLandmarks.size}")
                if (leftHandLandmarks.isNotEmpty()) {
                    drawBasicLandmarks(canvas, leftHandLandmarks, leftHandPaint, "left_hand")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error drawing left hand landmarks: ${e.message}")
            }

            try {
                // Draw right hand landmarks
                val rightHandLandmarks = holisticResult.rightHandLandmarks()
                Log.d(TAG, "Right hand landmarks count: ${rightHandLandmarks.size}")
                if (rightHandLandmarks.isNotEmpty()) {
                    drawBasicLandmarks(canvas, rightHandLandmarks, rightHandPaint, "right_hand")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error drawing right hand landmarks: ${e.message}")
            }
        }
    }

    private fun drawBasicLandmarks(canvas: Canvas, landmarksList: List<*>, paint: Paint, type: String) {
        try {
            Log.d(TAG, "Drawing $type landmarks, list size: ${landmarksList.size}")

            if (landmarksList.isNotEmpty()) {
                val landmarks = landmarksList[0]
                Log.d(TAG, "First landmarks object type: ${landmarks?.javaClass?.simpleName}")

                // Try to reflect and get the landmarks
                val landmarksClass = landmarks?.javaClass

                // Try different common method names that MediaPipe might use
                val possibleMethods = listOf("size", "getSize", "length", "count")
                var landmarkCount = 0

                for (methodName in possibleMethods) {
                    try {
                        val method = landmarksClass?.getMethod(methodName)
                        val result = method?.invoke(landmarks)
                        if (result is Int) {
                            landmarkCount = result
                            Log.d(TAG, "Found size method: $methodName, count: $landmarkCount")
                            break
                        }
                    } catch (e: Exception) {
                        // Continue trying other methods
                    }
                }

                // If we found landmarks, try to draw them
                if (landmarkCount > 0) {
                    for (i in 0 until minOf(landmarkCount, 50)) { // Limit to 50 to avoid too many points
                        try {
                            // Try to get individual landmark
                            val getLandmarkMethod = landmarksClass?.getMethod("get", Int::class.java)
                            val landmark = getLandmarkMethod?.invoke(landmarks, i)

                            if (landmark != null) {
                                // Try to get x and y coordinates
                                val landmarkClass = landmark.javaClass
                                val xMethod = landmarkClass.getMethod("x")
                                val yMethod = landmarkClass.getMethod("y")

                                val x = xMethod.invoke(landmark) as Float
                                val y = yMethod.invoke(landmark) as Float

                                val canvasX = x * imageWidth * scaleFactor
                                val canvasY = y * imageHeight * scaleFactor

                                canvas.drawCircle(canvasX, canvasY, 3f, paint)
                            }
                        } catch (e: Exception) {
                            // Skip this landmark
                            Log.d(TAG, "Error drawing landmark $i: ${e.message}")
                        }
                    }
                } else {
                    Log.d(TAG, "No landmarks found for $type")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in drawBasicLandmarks for $type: ${e.message}")
        }
    }
}
