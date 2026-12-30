package com.crazyapps.mikhuy.ui.photo

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.core.takePicture
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** CameraX. */
@Composable
actual fun rememberDishCamera(onPhoto: (DishPhoto) -> Unit): DishCamera {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val deliver by rememberUpdatedState(onPhoto)
    val camera = remember(context) { CameraXDishCamera(context, scope) { deliver(it) } }

    var asked by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        camera.permissionChanged(granted)
    }
    LaunchedEffect(camera) {
        if (!context.mayUseCamera() && !asked) {
            asked = true
            permission.launch(Manifest.permission.CAMERA)
        }
    }
    // Also after the player allowed it in the system settings.
    LifecycleResumeEffect(camera) {
        if (context.mayUseCamera()) camera.permissionChanged(true)
        onPauseOrDispose { }
    }
    LaunchedEffect(camera, camera.permitted, owner) {
        if (camera.permitted) camera.run(owner)
    }
    return camera
}

private fun Context.mayUseCamera() =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

private class CameraXDishCamera(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onPhoto: (DishPhoto) -> Unit,
) : DishCamera {

    override var status by mutableStateOf(CameraStatus.Starting)
        private set

    var permitted by mutableStateOf(false)
        private set

    private val view = PreviewView(context).apply {
        // The whole photo is visible, so nothing outside the viewfinder ends up in it.
        scaleType = PreviewView.ScaleType.FIT_CENTER
        // A TextureView: it follows Compose's fades and clipping.
        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
    }
    private var capture: ImageCapture? = null

    fun permissionChanged(granted: Boolean) {
        if (granted && !permitted) status = CameraStatus.Starting
        if (!granted) status = CameraStatus.PermissionDenied
        permitted = granted
    }

    /** Shows the back camera in the viewfinder until cancelled. */
    suspend fun run(owner: LifecycleOwner) {
        try {
            val provider = ProcessCameraProvider.awaitInstance(context)
            val fourByThree = AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
            val preview = Preview.Builder()
                .setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(fourByThree).build())
                .build()
            preview.surfaceProvider = view.surfaceProvider
            val capture = ImageCapture.Builder()
                .setResolutionSelector(
                    ResolutionSelector.Builder()
                        .setAspectRatioStrategy(fourByThree)
                        // Just above DishPhoto.MAX_EDGE: a 50 megapixel photo would only cost memory.
                        .setResolutionStrategy(
                            ResolutionStrategy(Size(1920, 1440), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER),
                        )
                        .build(),
                )
                .build()
            try {
                provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
                this.capture = capture
                status = CameraStatus.Ready
                awaitCancellation()
            } finally {
                this.capture = null
                provider.unbind(preview, capture)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "camera not opened", e)
            status = CameraStatus.Unavailable
        }
    }

    override fun takePhoto() {
        val capture = capture ?: return
        if (status != CameraStatus.Ready && status != CameraStatus.PhotoFailed) return
        status = CameraStatus.TakingPhoto
        // Turning the phone from one landscape side to the other does not recreate anything.
        view.display?.let { capture.targetRotation = it.rotation }
        scope.launch {
            try {
                val image = capture.takePicture()
                val photo = withContext(Dispatchers.Default) {
                    image.use { it.toBitmap().toDishPhoto(it.imageInfo.rotationDegrees) }
                }
                status = CameraStatus.Ready
                onPhoto(photo)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "photo not taken", e)
                status = CameraStatus.PhotoFailed
            }
        }
    }

    override fun openSettings() {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
        )
    }

    @Composable
    override fun Viewfinder(modifier: Modifier) = AndroidView(factory = { view }, modifier = modifier)
}

/** Turned upright by [rotationDegrees], resized and compressed. The new JPEG has no metadata, such as a location. */
internal fun Bitmap.toDishPhoto(rotationDegrees: Int): DishPhoto {
    val scale = DishPhoto.scaleFor(width, height)
    val matrix = Matrix().apply {
        postScale(scale, scale)
        postRotate(rotationDegrees.toFloat())
    }
    val upright = Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
    val jpeg = ByteArrayOutputStream().also { upright.compress(Bitmap.CompressFormat.JPEG, DishPhoto.JPEG_QUALITY, it) }
    return DishPhoto(jpeg.toByteArray())
}

private const val TAG = "MikhuyCamera"
