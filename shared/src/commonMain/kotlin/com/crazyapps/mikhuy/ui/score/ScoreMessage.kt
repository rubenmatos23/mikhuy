package com.crazyapps.mikhuy.ui.score

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.crazyapps.mikhuy.resources.Res
import com.crazyapps.mikhuy.resources.score_message
import com.crazyapps.mikhuy.ui.common.MikhuyIcons
import com.crazyapps.mikhuy.ui.theme.MikhuyColors
import com.crazyapps.mikhuy.ui.theme.MikhuyTheme
import org.jetbrains.compose.resources.stringResource

/**
 * "You scored 82!" over the dish detail after an attempt that counts. Not designed: in the style of the
 * notice on the login screen. A stamp animation will replace it; [isNewBest] is for that animation and
 * changes nothing here yet.
 */
@Composable
fun ScoreMessage(score: Int, @Suppress("UNUSED_PARAMETER") isNewBest: Boolean, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier
            .clip(shape)
            // Opaque under the tint: the message lies over the dish's text.
            .background(MikhuyColors.surfaceRaised)
            .background(MikhuyColors.teal.copy(alpha = 0.12f))
            .border(1.dp, MikhuyColors.teal.copy(alpha = 0.45f), shape)
            .padding(horizontal = 12.dp, vertical = 9.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Icon(MikhuyIcons.StatusCheck, null, tint = MikhuyColors.teal, modifier = Modifier.size(18.dp))
        Text(stringResource(Res.string.score_message, score), style = MikhuyTheme.text.loginNotice, color = MikhuyColors.textPrimary)
    }
}

@Preview
@Composable
private fun ScoreMessagePreview() = MikhuyTheme { ScoreMessage(score = 82, isNewBest = true) }
