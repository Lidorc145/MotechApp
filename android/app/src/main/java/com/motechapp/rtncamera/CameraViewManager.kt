package com.motechapp.rtncamera

import com.facebook.react.module.annotations.ReactModule
import com.facebook.react.uimanager.SimpleViewManager
import com.facebook.react.uimanager.ThemedReactContext
// import com.facebook.react.uimanager.annotations.ReactProp // You can remove this too

@ReactModule(name = CameraViewManager.NAME)
class CameraViewManager : SimpleViewManager<CameraView>() {

    companion object {
        const val NAME = "RTNCamera"
    }

    override fun getName() = NAME

    override fun createViewInstance(context: ThemedReactContext): CameraView {
        return CameraView(context)
    }

    override fun onDropViewInstance(view: CameraView) {
        super.onDropViewInstance(view)
        view.cleanup()
    }

    // The setZoom function is now removed
}
