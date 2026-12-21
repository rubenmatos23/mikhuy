package com.crazyapps.mikhuy.ui.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import com.crazyapps.mikhuy.data.images.RecipeImages

/**
 * A recipe photo from its URL over [placeholder]. While it loads, when [url] is null and when it
 * fails, the placeholder shows: a photo never blocks the screen.
 */
@Composable
fun RecipeImage(url: String?, description: String?, shape: Shape, modifier: Modifier = Modifier, placeholder: @Composable () -> Unit) {
    val bitmap: ImageBitmap? by produceState(RecipeImages.cached(url), url) {
        if (value == null && url != null) value = RecipeImages.load(url)
    }
    Box(modifier.clip(shape)) {
        placeholder()
        bitmap?.let { Image(it, description, Modifier.matchParentSize(), contentScale = ContentScale.Crop) }
    }
}

/** Downloads [url] into the image cache, so it shows at once later (the next cooking step). */
@Composable
fun PreloadImage(url: String?) {
    LaunchedEffect(url) { url?.let { RecipeImages.preload(it) } }
}
