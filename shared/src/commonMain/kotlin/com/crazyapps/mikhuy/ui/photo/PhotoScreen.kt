package com.crazyapps.mikhuy.ui.photo

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.crazyapps.mikhuy.data.DataError
import com.crazyapps.mikhuy.model.RetakeReason
import com.crazyapps.mikhuy.ui.common.LoadingIndicator
import com.crazyapps.mikhuy.ui.common.MikhuyIconButton
import com.crazyapps.mikhuy.ui.common.MikhuyIcons
import com.crazyapps.mikhuy.ui.common.PrimaryButton
import com.crazyapps.mikhuy.ui.common.SecondaryButton
import com.crazyapps.mikhuy.ui.theme.MikhuyColors
import com.crazyapps.mikhuy.ui.theme.MikhuyTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap

/**
 * From "Take photo" to the score: camera, preview, judging, and what went wrong. Not designed yet
 * (docs/design/README.md, "Open decisions"): plain, in the styles of cooking mode. Full screen over
 * the finish page, so closing it returns there with the cooking progress intact.
 */
@Composable
fun PhotoScreen(
    step: PhotoStep,
    dishName: String,
    onPhoto: (DishPhoto) -> Unit,
    onUsePhoto: () -> Unit,
    onRetake: () -> Unit,
    onClose: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(MikhuyColors.background)
            // Taps must not reach the finish page below.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
            .displayCutoutPadding(),
    ) {
        when (step) {
            PhotoStep.Camera -> CameraStep(rememberDishCamera(onPhoto), dishName, onClose)
            is PhotoStep.Preview -> PhotoPanel(step.photo, dishName, "Happy with your photo?", "Show the whole dish, in good light.", onClose) {
                PrimaryButton("Use photo", onUsePhoto)
                SecondaryButton("Retake", onRetake)
            }
            is PhotoStep.Judging -> PhotoPanel(step.photo, dishName, "Judging your dish", "This can take up to a minute.", onClose = null) {
                PrimaryButton("Use photo", onClick = {}, enabled = false)
                LoadingIndicator()
            }
            is PhotoStep.NotSent -> {
                val message = notSentMessage(step.error)
                PhotoPanel(step.photo, dishName, message.title, message.body, onClose) {
                    PrimaryButton("Try again", onUsePhoto)
                    SecondaryButton("Retake", onRetake)
                }
            }
            is PhotoStep.Retake -> {
                val message = retakeMessage(step.reason, dishName)
                MessageCard(message) {
                    SecondaryButton("Not now", onClose)
                    PrimaryButton("Back to camera", onRetake, leadingIcon = MikhuyIcons.Camera)
                }
            }
            PhotoStep.ScoringLimit -> MessageCard(ScoringLimitMessage) { PrimaryButton("OK", onClose) }
            PhotoStep.RetakeLimit -> MessageCard(RetakeLimitMessage) { PrimaryButton("OK", onClose) }
        }
    }
}

@Composable
internal fun CameraStep(camera: DishCamera, dishName: String, onClose: () -> Unit) {
    when (camera.status) {
        CameraStatus.PermissionDenied -> MessageCard(CameraDeniedMessage) {
            SecondaryButton("Not now", onClose)
            PrimaryButton("Open settings", camera::openSettings)
        }
        CameraStatus.Unavailable -> MessageCard(NoCameraMessage) { PrimaryButton("OK", onClose) }
        else -> Row(Modifier.fillMaxSize()) {
            Column(
                Modifier.width(150.dp).fillMaxHeight().padding(start = 4.dp, top = 4.dp, end = 12.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MikhuyIconButton(MikhuyIcons.Close, "Close camera", onClose, tint = MikhuyColors.textPrimary, iconSize = 20.dp)
                DishName(dishName, Modifier.padding(start = 12.dp))
                Text(
                    if (camera.status == CameraStatus.PhotoFailed) "That didn't work. Please try again." else "Show the whole dish.",
                    style = MikhuyTheme.text.body,
                    color = if (camera.status == CameraStatus.PhotoFailed) MikhuyColors.magenta else MikhuyColors.textMuted,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                camera.Viewfinder(Modifier.fillMaxSize())
                if (camera.status == CameraStatus.Starting) LoadingIndicator()
            }
            Box(Modifier.width(120.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                val ready = camera.status == CameraStatus.Ready || camera.status == CameraStatus.PhotoFailed
                ShutterButton(enabled = ready, onClick = camera::takePhoto)
            }
        }
    }
}

@Composable
private fun ShutterButton(enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(76.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(CircleShape)
            .border(4.dp, MikhuyColors.textPrimary, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Take the photo" }
            .padding(9.dp)
            .clip(CircleShape)
            .background(MikhuyColors.saffron),
    )
}

@Composable
private fun DishName(name: String, modifier: Modifier = Modifier) {
    Text(name, style = MikhuyTheme.text.cookTitle, color = MikhuyColors.textPrimary, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = modifier)
}

/** The photo, and beside it what the player can do with it. [onClose] null: it cannot be closed now. */
@Composable
private fun PhotoPanel(
    photo: DishPhoto,
    dishName: String,
    title: String,
    body: String,
    onClose: (() -> Unit)?,
    actions: @Composable () -> Unit,
) {
    val bitmap by produceState<ImageBitmap?>(null, photo) {
        // Null keeps the empty frame: a photo that cannot be shown can still be sent.
        value = withContext(Dispatchers.Default) { runCatching { photo.jpeg.decodeToImageBitmap() }.getOrNull() }
    }
    Row(Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
            bitmap?.let { Image(it, "Your photo", Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
        }
        Column(Modifier.width(270.dp).fillMaxHeight()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                DishName(dishName, Modifier.weight(1f).padding(top = 10.dp))
                onClose?.let { MikhuyIconButton(MikhuyIcons.Close, "Close photo", it, tint = MikhuyColors.textPrimary, iconSize = 20.dp) }
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            ) {
                MessageText(PhotoMessage(title, body))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { actions() }
        }
    }
}

@Composable
private fun MessageCard(message: PhotoMessage, actions: @Composable () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .widthIn(max = 480.dp)
                .padding(16.dp)
                .clip(shape)
                .background(MikhuyColors.surfaceRaised)
                .border(1.dp, MikhuyColors.borderStrong, shape)
                .verticalScroll(rememberScrollState())
                .padding(start = 22.dp, top = 20.dp, end = 22.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MessageText(message)
            Row(
                Modifier.align(Alignment.End).padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) { actions() }
        }
    }
}

@Composable
private fun MessageText(message: PhotoMessage) {
    Text(
        message.title,
        style = MikhuyTheme.text.dialogTitle,
        color = MikhuyColors.textPrimary,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    Text(message.body, style = MikhuyTheme.text.dialogBody, color = MikhuyColors.textBody)
}

internal data class PhotoMessage(val title: String, val body: String)

internal val CameraDeniedMessage = PhotoMessage(
    "Mikhuy needs your camera",
    "Your score comes from a photo of your dish, taken here in the app. Allow the camera in the settings, then come back.",
)
internal val NoCameraMessage = PhotoMessage("The camera is not available", "We could not open a camera on this device.")
internal val ScoringLimitMessage = PhotoMessage(
    "No scored photos left today",
    "You have used today's scored photos. Come back tomorrow to get a score for this dish.",
)
internal val RetakeLimitMessage = PhotoMessage(
    "No retakes left today",
    "You have used today's retakes. Come back tomorrow and try again.",
)

/** Friendly, and never a score. */
internal fun retakeMessage(reason: RetakeReason, dishName: String): PhotoMessage = when (reason) {
    RetakeReason.NotFood -> PhotoMessage("We can't find your dish", "There seems to be no food in this photo. Fill the picture with your plate and try again.")
    RetakeReason.WrongDish -> PhotoMessage("Is this the right dish?", "This looks like something else. Take a photo of your $dishName.")
    RetakeReason.NotARealDish -> PhotoMessage("We'd love to see the real one", "This looks like a picture of a dish. Take a photo of the one you cooked.")
    RetakeReason.DuplicatePhoto -> PhotoMessage("We already have this photo", "Each photo counts only once. Take a new one of your dish.")
    RetakeReason.Other -> PhotoMessage("We couldn't judge this photo", "Take another one in good light, with the whole dish in the picture.")
}

internal fun notSentMessage(error: DataError): PhotoMessage = when (error) {
    DataError.Offline -> PhotoMessage("No connection", "We kept your photo. Check your connection and try again.")
    DataError.Timeout -> PhotoMessage("This is taking too long", "We kept your photo. Try again in a moment.")
    else -> PhotoMessage("We can't judge your dish right now", "We kept your photo. Try again in a moment.")
}
