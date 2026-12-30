package com.crazyapps.mikhuy.ui.photo

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

enum class CameraStatus {
    /** Asking for the permission, or opening the camera. */
    Starting,
    PermissionDenied,
    Ready,
    TakingPhoto,

    /** The last photo could not be taken; the camera still works. */
    PhotoFailed,

    /** No camera, or it cannot be opened. */
    Unavailable,
}

/** The in-app camera. There is no gallery: photos only come from here (docs/mvp-spec.md, section 4). */
interface DishCamera {
    val status: CameraStatus

    /** Ignored unless the camera is ready. */
    fun takePhoto()

    /** The page of this app in the system settings, where the permission can be allowed. */
    fun openSettings()

    @Composable
    fun Viewfinder(modifier: Modifier)
}

/**
 * The camera of the platform, running while this is in the composition. It asks for the permission
 * itself. [onPhoto] gets each photo ready to upload.
 */
@Composable
expect fun rememberDishCamera(onPhoto: (DishPhoto) -> Unit): DishCamera
