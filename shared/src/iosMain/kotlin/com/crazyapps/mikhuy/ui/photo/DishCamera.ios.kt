package com.crazyapps.mikhuy.ui.photo

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * TODO(iOS): AVFoundation camera (AVCaptureSession in a UIKitView) and NSCameraUsageDescription in
 * Info.plist. Photos must be upright, at most DishPhoto.MAX_EDGE px on the long edge, and JPEG at
 * DishPhoto.JPEG_QUALITY. Until then the camera screen says that there is no camera.
 */
@Composable
actual fun rememberDishCamera(onPhoto: (DishPhoto) -> Unit): DishCamera = NoCamera

private object NoCamera : DishCamera {
    override val status = CameraStatus.Unavailable
    override fun takePhoto() = Unit
    override fun openSettings() = Unit

    @Composable
    override fun Viewfinder(modifier: Modifier) = Unit
}
