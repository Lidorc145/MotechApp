package com.motechapp

import com.facebook.react.uimanager.SimpleViewManager
import com.facebook.react.uimanager.ThemedReactContext

class HolisticCameraViewManager : SimpleViewManager<HolisticCameraView>() {
    companion object {
        const val REACT_CLASS = "HolisticCameraView"
    }

    override fun getName() = REACT_CLASS

    override fun createViewInstance(reactContext: ThemedReactContext): HolisticCameraView {
        return HolisticCameraView(reactContext)
    }
}
