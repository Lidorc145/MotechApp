// CameraxModule.kt
package com.motechapp

import android.Manifest
import android.content.pm.PackageManager
import android.app.Activity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.facebook.react.bridge.*
import com.facebook.react.modules.core.PermissionAwareActivity
import com.facebook.react.modules.core.PermissionListener
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import android.util.Log
import androidx.camera.view.PreviewView
import android.widget.FrameLayout
import androidx.lifecycle.LifecycleOwner
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import android.view.ViewGroup
import android.widget.Button
import android.view.Gravity
import android.widget.TextView
import android.view.View
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import com.google.mediapipe.tasks.vision.core.ImageProcessingOptions
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.holisticlandmarker.HolisticLandmarker
import com.google.mediapipe.tasks.vision.holisticlandmarker.HolisticLandmarkerResult
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.PointF // Make sure this import is present
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraCharacteristics
import android.graphics.ImageFormat
import android.util.Range
import android.content.Context
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import android.util.Size
import androidx.camera.camera2.interop.Camera2Interop
import android.hardware.camera2.CaptureRequest

import com.motechapp.classification.Classification

class CameraxModule(reactContext: ReactApplicationContext) :ReactContextBaseJavaModule(reactContext), PermissionListener {
    private var classificationModule: Classification? = null
    private lateinit var recordButton: Button
    private var isRecording = false

    private val PERMISSION_REQUEST_CODE = 10
    private var permissionPromise: Promise? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var preview: Preview? = null
    private var imageAnalyzer: ImageAnalysis? = null
    private lateinit var cameraExecutor: ExecutorService
    private var previewView: PreviewView? = null
    private lateinit var captureButton: Button
    private var isStarted = false
    private var currentCameraSelector: CameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA
    private var holisticLandmarker: HolisticLandmarker? = null
    private var drawingOverlayView: DrawingOverlayView? = null // משתנה לרכיב הציור


    init {
        cameraExecutor = Executors.newSingleThreadExecutor()
        setupHolisticLandmarker()
        classificationModule = Classification(reactContext)
    }

    override fun getName(): String {
        return NAME
    }

   @ReactMethod
    fun getDummyText(dateString: String, promise: Promise) {
        Log.d("CameraModule", "Received dateString: $dateString")
        val response = "Received date: $dateString. Hello from Native Module!"
        promise.resolve(response)
    }

    @ReactMethod
    fun requestCameraPermission(promise: Promise) {
        val activity = currentActivity as? PermissionAwareActivity
            ?: return promise.reject("NO_ACTIVITY", "No activity found")

        permissionPromise = promise

        activity.requestPermissions(
            arrayOf(android.Manifest.permission.CAMERA),
            PERMISSION_REQUEST_CODE,
            this
        )
    }

    @ReactMethod
    fun checkCameraPermission(promise: Promise) {
        val permission = ContextCompat.checkSelfPermission(
            reactApplicationContext,
            android.Manifest.permission.CAMERA
        )
        promise.resolve(permission == PackageManager.PERMISSION_GRANTED)
    }

    @ReactMethod
    fun startCamera(promise: Promise) {
        if (isStarted) {
            promise.resolve(true)
            return
        }

        val activity = currentActivity ?: return promise.reject("NO_ACTIVITY", "No activity found")

        if (ContextCompat.checkSelfPermission(reactApplicationContext, android.Manifest.permission.CAMERA)
            != PackageManager.PERMISSION_GRANTED) {
            val permissionAwareActivity = activity as? PermissionAwareActivity
                ?: return promise.reject("NO_ACTIVITY", "No activity found")

            permissionAwareActivity.requestPermissions(
                arrayOf(android.Manifest.permission.CAMERA),
                PERMISSION_REQUEST_CODE,
                object : PermissionListener {
                    override fun onRequestPermissionsResult(
                        requestCode: Int,
                        permissions: Array<String>,
                        grantResults: IntArray
                    ): Boolean {
                        if (requestCode == PERMISSION_REQUEST_CODE) {
                            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                                activity.runOnUiThread {
                                    setupUI(activity, promise)
                                    isStarted = true
                                }
                                return true
                            } else {
                                promise.reject("PERMISSION_DENIED", "Camera permission not granted")
                                return true
                            }
                        }
                        return false
                    }
                }
            )
            return
        }

        activity.runOnUiThread {
            setupUI(activity, promise)
            isStarted = true
        }
    }

    private fun setupUI(activity: Activity, promise: Promise) {
        val frameLayout = FrameLayout(activity).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        previewView = PreviewView(activity).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            post {
                Log.d(NAME, "PreviewView size: ${width}x${height}")
                // **תיקון: קריאה ל-setPreviewSize ב-DrawingOverlayView**
                drawingOverlayView?.setPreviewSize(width, height)
                // **תיקון: העברת ה-ScaleType ל-DrawingOverlayView**
                previewView?.scaleType?.let { drawingOverlayView?.setPreviewScaleType(it) }
            }
        }

        drawingOverlayView = DrawingOverlayView(activity).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            // **תיקון: העברת הגדרת הסיבוב למצלמה קדמית (אם רלוונטי)**
            setRotateLandmarks(currentCameraSelector == CameraSelector.DEFAULT_FRONT_CAMERA)
        }

        captureButton = Button(activity).apply {
            text = "Change Camera!"
            setBackgroundColor(Color.parseColor("#59d5ff"))
            setTextColor(Color.WHITE)
            textSize = 18f
            layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                    bottomMargin = 50
            }
            setPadding(50, 0, 50, 0)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#59d5ff"))
                cornerRadius = 30f
            }

            setOnClickListener {
                toggleCameraFacing()
            }
        }

         recordButton = Button(activity).apply {
            text = "Record Position" // טקסט התחלתי
            setBackgroundColor(Color.parseColor("#ff4757")) // צבע אדום
            setTextColor(Color.WHITE)
            textSize = 18f
            layoutParams = FrameLayout.LayoutParams(
                800,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                bottomMargin = 200 // מיקום מעל הכפתור הקיים
            }
            setPadding(50, 0, 50, 0)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#ff4757"))
                cornerRadius = 30f
            }

            setOnClickListener {
                toggleRecording()
            }
        }

        frameLayout.addView(previewView)
        frameLayout.addView(drawingOverlayView)
        frameLayout.addView(captureButton)
        frameLayout.addView(recordButton)

        activity.setContentView(frameLayout)
        bindCameraUseCases(activity as LifecycleOwner, promise)
    }

    private fun toggleRecording() {
        isRecording = !isRecording // הפוך את המצב

        if (isRecording) {
            // התחל הקלטה
            classificationModule?.startRecording()
            recordButton.text = "Stop Recording"
            recordButton.background = GradientDrawable().apply {
                setColor(Color.parseColor("#2ed573")) // צבע ירוק
                cornerRadius = 30f
            }
        } else {
            val frameCount = classificationModule?.stopRecording()
            recordButton.text = "Record Position"
            recordButton.background = GradientDrawable().apply {
                setColor(Color.parseColor("#ff4757"))
                cornerRadius = 30f
            }
            Log.d(NAME, "Recording session finished. Total frames captured: $frameCount")
        }
    }

    private fun toggleCameraFacing() {
        currentCameraSelector = if (currentCameraSelector == CameraSelector.DEFAULT_BACK_CAMERA) {
            CameraSelector.DEFAULT_FRONT_CAMERA
        } else {
            CameraSelector.DEFAULT_BACK_CAMERA
        }

        cameraProvider?.let {
            it.unbindAll()
            try {
                camera = it.bindToLifecycle(
                    currentActivity as LifecycleOwner,
                    currentCameraSelector,
                    preview,
                    imageAnalyzer
                )
                // **תיקון: עדכון הגדרת הסיבוב ב-DrawingOverlayView לאחר החלפת מצלמה**
                drawingOverlayView?.setRotateLandmarks(currentCameraSelector == CameraSelector.DEFAULT_FRONT_CAMERA)
            } catch (exc: Exception) {
                Log.e(NAME, "Use case re-binding failed", exc)
            }
        }
    }

   private fun bindCameraUseCases(lifecycleOwner: LifecycleOwner, promise: Promise? = null) {
       val cameraProviderFuture = ProcessCameraProvider.getInstance(reactApplicationContext)

       cameraProviderFuture.addListener({
           try {
               cameraProvider = cameraProviderFuture.get()

               // הדפסת יכולות המצלמה
               logCurrentCameraCapabilities()

               if (preview == null) {
                   preview = Preview.Builder()
                       .build()
               }

               preview?.setSurfaceProvider(previewView?.surfaceProvider)

               if (imageAnalyzer == null) {
                   val imageAnalysisBuilder = ImageAnalysis.Builder()
                       .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                       .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)

                   // אילוץ 60 FPS באמצעות Camera2 Interop
                   val camera2Interop = Camera2Interop.Extender(imageAnalysisBuilder)
                   camera2Interop.setCaptureRequestOption(
                       android.hardware.camera2.CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,
                       android.util.Range(60, 60)
                   )

                   imageAnalyzer = imageAnalysisBuilder.build()

                   imageAnalyzer?.setAnalyzer(cameraExecutor) { imageProxy ->
                       processImageProxy(imageProxy)
                   }
               }

               cameraProvider?.unbindAll()

               camera = cameraProvider?.bindToLifecycle(
                   lifecycleOwner,
                   currentCameraSelector,
                   preview,
                   imageAnalyzer
               )

               promise?.resolve(true)

           } catch (e: Exception) {
               promise?.reject("CAMERA_ERROR", "Failed to start camera: ${e.message}")
               Log.e(NAME, "Use case binding failed", e)
           }
       }, ContextCompat.getMainExecutor(reactApplicationContext))
   }


    @ReactMethod
    fun stopCamera(promise: Promise) {
        if (!isStarted) {
            promise.resolve(true)
            return
        }

        try {
            val activity = currentActivity ?: return promise.reject("NO_ACTIVITY", "No activity found")

            activity.runOnUiThread {
                val rootView = activity.window.decorView.findViewById<ViewGroup>(android.R.id.content)
                rootView.removeAllViews()

                cameraProvider?.unbindAll()
                previewView = null
                drawingOverlayView = null
                camera = null
                preview = null
                imageAnalyzer = null
                isStarted = false
                currentCameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
            }

            promise.resolve(true)
        } catch (e: Exception) {
            promise.reject("CAMERA_ERROR", "Failed to stop camera: ${e.message}")
        }
    }

    @ReactMethod
    fun toggleCamera(promise: Promise) {
        try {
            if (isStarted) {
                stopCamera(promise)
            } else {
                startCamera(promise)
            }
        } catch (e: Exception) {
            promise.reject("CAMERA_ERROR", "Failed to toggle camera: ${e.message}")
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ): Boolean {
        if (requestCode == PERMISSION_REQUEST_CODE) {
            val granted = grantResults.isNotEmpty() &&
                         grantResults[0] == PackageManager.PERMISSION_GRANTED
            permissionPromise?.resolve(granted)
            permissionPromise = null
            return true
        }
        return false
    }

    override fun onCatalystInstanceDestroy() {
        super.onCatalystInstanceDestroy()
        cameraExecutor.shutdown()
        cameraProvider?.unbindAll()
        holisticLandmarker?.close()
    }

    private fun setupHolisticLandmarker() {
        val baseOptionsBuilder = BaseOptions.builder()
            .setDelegate(Delegate.GPU)
            .setModelAssetPath("holistic_landmarker.task")

        val optionsBuilder =
            HolisticLandmarker.HolisticLandmarkerOptions.builder()
                .setBaseOptions(baseOptionsBuilder.build())
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setResultListener(this::onResults)
                .setErrorListener(this::onError)

        try {
            holisticLandmarker = HolisticLandmarker.createFromOptions(reactApplicationContext, optionsBuilder.build())
            Log.d(NAME, "Holistic Landmarker model loaded successfully.")
        } catch (e: Exception) {
            Log.e(NAME, "Failed to load Holistic Landmarker model: ${e.message}")
        }
    }

    private var frameCount = 0
    private var lastFrameTime = System.currentTimeMillis()
    private var fps = 0.0

    private fun processImageProxy(imageProxy: ImageProxy) {
        // מדידת FPS
        frameCount++
        val currentTime = System.currentTimeMillis()

        if (currentTime - lastFrameTime >= 1000) { // כל שנייה
            fps = frameCount * 1000.0 / (currentTime - lastFrameTime)
            Log.d(NAME, "Current FPS: %.2f".format(fps))
            frameCount = 0
            lastFrameTime = currentTime
        }

        holisticLandmarker?.let { landmarker ->
            val bitmap = imageProxy.toBitmap()
            if (bitmap != null) {
                val rotatedBitmap = if (currentCameraSelector == CameraSelector.DEFAULT_FRONT_CAMERA) {
                    rotateBitmap(bitmap, 0f, true)
                } else {
                    bitmap
                }

                val mpImage = BitmapImageBuilder(rotatedBitmap).build()
                val timestamp = System.currentTimeMillis()
                val orientation = getOrientationFromImageProxy(imageProxy)

                val imageProcessingOptions = ImageProcessingOptions.builder()
                    .setRotationDegrees(orientation)
                    .build()

                landmarker.detectAsync(mpImage, imageProcessingOptions, timestamp)
            } else {
                Log.e(NAME, "Failed to convert ImageProxy to Bitmap")
            }
        }
        imageProxy.close()
    }

    private fun rotateBitmap(bitmap: Bitmap, rotationDegrees: Float, flipHorizontal: Boolean): Bitmap {
        val matrix = Matrix()
        matrix.postRotate(rotationDegrees)
        if (flipHorizontal) {
            matrix.postScale(-1f, 1f, bitmap.width / 2f, bitmap.height / 2f)
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun getOrientationFromImageProxy(imageProxy: ImageProxy): Int {
        val rotationDegrees = imageProxy.imageInfo.rotationDegrees
        return when (rotationDegrees) {
            0 -> 0
            90 -> 270
            180 -> 180
            270 -> 90
            else -> 0
        }
    }

    private fun onResults(result: HolisticLandmarkerResult, inputImage: MPImage) {
        if (isRecording) {
            classificationModule?.addFrameToRecording(result)
        }

        // Convert MediaPipe's NormalizedLandmark objects to Android's PointF for drawing
        val poseLandmarksPoints = result.poseLandmarks().map { PointF(it.x(), it.y()) }
        val faceLandmarksPoints = result.faceLandmarks().map { PointF(it.x(), it.y()) }
        val leftHandLandmarksPoints = result.leftHandLandmarks().map { PointF(it.x(), it.y()) }
        val rightHandLandmarksPoints = result.rightHandLandmarks().map { PointF(it.x(), it.y()) }

        drawingOverlayView?.setAllLandmarks(
            poseLandmarksPoints,
            faceLandmarksPoints,
            leftHandLandmarksPoints,
            rightHandLandmarksPoints,
            inputImage.width, // Pass the original image width
            inputImage.height // Pass the original image height
        )
    }

    private fun onError(error: RuntimeException) {
        Log.e(NAME, "Error processing image with Holistic Landmarker: ${error.message}")
    }

    companion object {
        const val NAME = "Camerax"
    }

    private fun logCurrentCameraCapabilities() {
        try {
            val cameraManager = reactApplicationContext.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = getCameraId(currentCameraSelector)
            val characteristics = cameraManager.getCameraCharacteristics(cameraId)

            val configs = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val fpsRanges = characteristics.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)

            Log.d(NAME, "=== Camera Capabilities ===")
            Log.d(NAME, "Camera ID: $cameraId")

            Log.d(NAME, "Available FPS ranges:")
            fpsRanges?.forEach { range ->
                Log.d(NAME, "FPS Range: ${range.lower} - ${range.upper}")
            }

            // בדיקת הרזולוציות הזמינות
            val outputSizes = configs?.getOutputSizes(ImageFormat.YUV_420_888)
            Log.d(NAME, "Available YUV_420_888 output sizes:")
            outputSizes?.forEach { size ->
                Log.d(NAME, "Size: ${size.width}x${size.height}")
            }

            // בדיקת רזולוציות Preview
            val previewSizes = configs?.getOutputSizes(android.graphics.SurfaceTexture::class.java)
            Log.d(NAME, "Available Preview sizes:")
            previewSizes?.forEach { size ->
                Log.d(NAME, "Preview Size: ${size.width}x${size.height}")
            }

        } catch (e: Exception) {
            Log.e(NAME, "Error getting camera capabilities: ${e.message}")
        }
    }

    private fun getCameraId(cameraSelector: CameraSelector): String {
        val cameraManager = reactApplicationContext.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val cameraIds = cameraManager.cameraIdList

        for (cameraId in cameraIds) {
            val characteristics = cameraManager.getCameraCharacteristics(cameraId)
            val facing = characteristics.get(CameraCharacteristics.LENS_FACING)

            when (cameraSelector) {
                CameraSelector.DEFAULT_FRONT_CAMERA -> {
                    if (facing == CameraCharacteristics.LENS_FACING_FRONT) return cameraId
                }
                CameraSelector.DEFAULT_BACK_CAMERA -> {
                    if (facing == CameraCharacteristics.LENS_FACING_BACK) return cameraId
                }
            }
        }
        return cameraIds[0] // fallback
    }
}

// Extension function to convert ImageProxy to Bitmap (stays outside the main class)
fun ImageProxy.toBitmap(): Bitmap? {
    val yBuffer = planes[0].buffer
    val uBuffer = planes[1].buffer
    val vBuffer = planes[2].buffer

    val ySize = yBuffer.remaining()
    val uSize = uBuffer.remaining()
    val vSize = vBuffer.remaining()

    val nv21 = ByteArray(ySize + uSize + vSize)

    yBuffer.get(nv21, 0, ySize)
    vBuffer.get(nv21, ySize, vSize)
    uBuffer.get(nv21, ySize + vSize, uSize)

    val yuvImage = android.graphics.YuvImage(
        nv21,
        android.graphics.ImageFormat.NV21,
        this.width,
        this.height,
        null
    )
    val out = java.io.ByteArrayOutputStream()
    yuvImage.compressToJpeg(android.graphics.Rect(0, 0, yuvImage.width, yuvImage.height), 75, out)
    val imageBytes = out.toByteArray()
    return android.graphics.BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
}
