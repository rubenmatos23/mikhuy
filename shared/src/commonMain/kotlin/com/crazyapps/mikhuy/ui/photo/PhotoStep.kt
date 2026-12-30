package com.crazyapps.mikhuy.ui.photo

import com.crazyapps.mikhuy.data.DataError
import com.crazyapps.mikhuy.model.RetakeReason
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * A photo ready to upload: upright, at most [MAX_EDGE] px on its long edge, JPEG. It lives in memory
 * only and is never written to the device, so it is gone as soon as no [PhotoStep] holds it.
 * Not a data class: its bytes must not end up in a log through toString.
 */
class DishPhoto(val jpeg: ByteArray) {
    companion object {
        const val MAX_EDGE = 1600
        const val JPEG_QUALITY = 85

        /** What to multiply the size of a [width] x [height] photo with; never enlarges. */
        fun scaleFor(width: Int, height: Int): Float = minOf(1f, MAX_EDGE.toFloat() / max(width, height))

        /** The size to upload a [width] x [height] photo at. */
        fun uploadSize(width: Int, height: Int): Pair<Int, Int> {
            val scale = scaleFor(width, height)
            return max(1, (width * scale).roundToInt()) to max(1, (height * scale).roundToInt())
        }
    }
}

/** Where the player is between "Take photo" and the score. Shown over the cooking finish page. */
sealed interface PhotoStep {
    data object Camera : PhotoStep

    /** "Use photo" or "Retake". */
    data class Preview(val photo: DishPhoto) : PhotoStep

    /** `POST /attempts` is on its way. */
    data class Judging(val photo: DishPhoto) : PhotoStep

    /** The photo was not scored and is dropped; back to the camera. */
    data class Retake(val reason: RetakeReason) : PhotoStep

    /** No answer or a server error; [photo] is kept for Try again. */
    data class NotSent(val photo: DishPhoto, val error: DataError) : PhotoStep

    data object ScoringLimit : PhotoStep
    data object RetakeLimit : PhotoStep
}
