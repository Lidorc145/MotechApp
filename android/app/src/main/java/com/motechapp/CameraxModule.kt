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

// IMPORTANT: No explicit import for NormalizedLandmarkProto or specific LandmarkList needed.
// The MediaPipe Tasks Android API's HolisticLandmarkerResult directly returns List<NormalizedLandmark>.

class CameraxModule(reactContext: ReactApplicationContext) :ReactContextBaseJavaModule(reactContext), PermissionListener {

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
    private var currentCameraSelector: CameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
    private var holisticLandmarker: HolisticLandmarker? = null

    init {
        cameraExecutor = Executors.newSingleThreadExecutor()
        setupHolisticLandmarker()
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
        }

        captureButton = Button(activity).apply {
            text = "Change Camera!"
            setBackgroundColor(Color.parseColor("#59d5ff"))
            setTextColor(Color.WHITE)
            textSize = 18f
            layoutParams = FrameLayout.LayoutParams(
                800,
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

        frameLayout.addView(previewView)
        frameLayout.addView(captureButton)
        activity.setContentView(frameLayout)
        bindCameraUseCases(activity as LifecycleOwner, promise)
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

                if (preview == null) {
                    preview = Preview.Builder().build()
                }

                preview?.setSurfaceProvider(previewView?.surfaceProvider)

                if (imageAnalyzer == null) {
                    imageAnalyzer = ImageAnalysis.Builder()
                        .setBackpressureStrategy(1) // Using numeric value 1
                        .build()
                        .also { analysis ->
                            analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                                processImageProxy(imageProxy)
                            }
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

    private fun processImageProxy(imageProxy: ImageProxy) {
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

                // Based on documentation, this should be the correct order when ImageProcessingOptions is used.
                // If this still fails, please share your exact MediaPipe Tasks dependency lines from build.gradle.
                landmarker.detectAsync(mpImage, imageProcessingOptions, timestamp) // Corrected order based on docs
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
        // Fix: Direct access to List<NormalizedLandmark> from HolisticLandmarkerResult.
        // The methods like poseLandmarks() directly return List<NormalizedLandmark>,
        // so isNotEmpty() and size() are directly applicable.

        // Check for Pose Landmarks
        val poseLandmarksList = result.poseLandmarks()
        if (poseLandmarksList.isNotEmpty()) {
            Log.d(NAME, "Pose Landmarker Results: ${poseLandmarksList.size} landmarks detected.")
        }

        // Check for Face Landmarks
        val faceLandmarksList = result.faceLandmarks()
        if (faceLandmarksList.isNotEmpty()) {
            Log.d(NAME, "Face Landmarker Results: ${faceLandmarksList.size} landmarks detected.")
        }

        // Check for Left Hand Landmarks
        val leftHandLandmarksList = result.leftHandLandmarks()
        if (leftHandLandmarksList.isNotEmpty()) {
            Log.d(NAME, "Left Hand Landmarker Results: ${leftHandLandmarksList.size} landmarks detected.")
        }

        // Check for Right Hand Landmarks
        val rightHandLandmarksList = result.rightHandLandmarks()
        if (rightHandLandmarksList.isNotEmpty()) {
            Log.d(NAME, "Right Hand Landmarker Results: ${rightHandLandmarksList.size} landmarks detected.")
        }
    }

    private fun onError(error: RuntimeException) {
        Log.e(NAME, "Error processing image with Holistic Landmarker: ${error.message}")
    }

    companion object {
        const val NAME = "Camerax"
    }
}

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
