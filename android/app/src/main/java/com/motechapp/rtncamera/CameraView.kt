package com.motechapp.rtncamera

import android.util.Log
import android.widget.FrameLayout
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.findViewTreeLifecycleOwner
import com.facebook.react.uimanager.ThemedReactContext
import com.motechapp.R // Make sure this import is correct

class CameraView(context: ThemedReactContext) : FrameLayout(context) {

    private var previewView: PreviewView? = null
    private var cameraProvider: ProcessCameraProvider? = null

    init {
        // Inflate the layout from XML
        inflate(context, R.layout.camera_view_layout, this)
        previewView = findViewById(R.id.preview_view)

        setBackgroundColor(android.graphics.Color.MAGENTA)
        // Use a listener to know exactly when the view is ready
        addOnAttachStateChangeListener(object : OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: android.view.View) {
                Log.d("CameraView", "View attached to window. Starting camera.")
                startCamera()
            }
            override fun onViewDetachedFromWindow(v: android.view.View) {
                // Cleanup is handled by onDropViewInstance
            }
        })
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)

        cameraProviderFuture.addListener({
            cameraProvider = cameraProviderFuture.get()
            val lifecycleOwner = findViewTreeLifecycleOwner()

            // Let's add a crucial log to see if we found the lifecycle owner
            if (lifecycleOwner == null) {
                Log.e("CameraView", "FATAL: Could not find a LifecycleOwner. Camera will not start.")
                return@addListener
            } else {
                Log.d("CameraView", "SUCCESS: Found LifecycleOwner. Binding camera.")
            }

            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView?.surfaceProvider)
            }
            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

            try {
                cameraProvider?.unbindAll()
                cameraProvider?.bindToLifecycle(lifecycleOwner, cameraSelector, preview)
            } catch (exc: Exception) {
                Log.e("CameraView", "Use case binding failed", exc)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun cleanup() {
        cameraProvider?.unbindAll()
    }
}
