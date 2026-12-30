package com.crazyapps.mikhuy.data

import com.crazyapps.mikhuy.model.AttemptResult
import com.crazyapps.mikhuy.model.PhotoOutcome

/** The score of a photo that got one. */
fun Loaded<PhotoOutcome>.scored(): AttemptResult = (valueOrNull as PhotoOutcome.Scored).result
