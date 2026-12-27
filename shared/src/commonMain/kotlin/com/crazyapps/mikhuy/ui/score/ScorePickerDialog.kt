package com.crazyapps.mikhuy.ui.score

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.crazyapps.mikhuy.data.DataError
import com.crazyapps.mikhuy.game.ProgressRules
import com.crazyapps.mikhuy.ui.ScorePicker
import com.crazyapps.mikhuy.ui.common.LoadingIndicator
import com.crazyapps.mikhuy.ui.common.PrimaryButton
import com.crazyapps.mikhuy.ui.common.SecondaryButton
import com.crazyapps.mikhuy.ui.theme.MikhuyColors
import com.crazyapps.mikhuy.ui.theme.MikhuyTheme
import kotlinx.coroutines.launch

/**
 * Debug builds only, not designed: chooses the score of an attempt while the camera and the AI
 * scoring do not exist. In the style of [ScoreLowDialog]; low enough for a small phone in landscape.
 */
@Composable
fun ScorePickerDialog(
    picker: ScorePicker,
    sending: Boolean,
    onScoreChange: (Int) -> Unit,
    onSend: () -> Unit,
    onCancel: () -> Unit,
) {
    val text = MikhuyTheme.text
    val shape = RoundedCornerShape(22.dp)
    Box(
        Modifier
            .fillMaxSize()
            .background(DialogScrim)
            // Taps on the scrim do nothing; Cancel or Back closes.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {}),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 520.dp)
                .padding(vertical = 12.dp)
                .clip(shape)
                .background(MikhuyColors.surfaceRaised)
                .border(1.dp, MikhuyColors.borderStrong, shape)
                .padding(start = 22.dp, top = 16.dp, end = 22.dp, bottom = 14.dp)
                .semantics { paneTitle = "Choose a score" },
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Choose a score", style = text.dialogTitle, color = MikhuyColors.textPrimary)
                    Text(
                        "Test builds only: sends this score instead of a photo. A dish counts from ${ProgressRules.PASSING_SCORE}.",
                        style = text.dialogBody,
                        color = MikhuyColors.textBody,
                    )
                    picker.error?.let { Text(errorText(it), style = text.dialogNote, color = MikhuyColors.magenta) }
                }
                ScoreWheel(picker.score, enabled = !sending, onScoreChange = onScoreChange)
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SecondaryButton("Cancel", onCancel, enabled = !sending)
                Spacer(Modifier.weight(1f))
                if (sending) LoadingIndicator(size = 22.dp)
                PrimaryButton(
                    text = if (picker.error != null && !sending) "Try again" else "Send score",
                    onClick = onSend,
                    enabled = !sending,
                    contentPadding = PaddingValues(horizontal = 26.dp),
                )
            }
        }
    }
}

private fun errorText(error: DataError): String = when (error) {
    // Its ALLOW_SIMULATED_SCORE setting is off.
    DataError.Http(400) -> "The server refused the score. Are simulated scores allowed there?"
    is DataError.Http -> "The server could not save the score (error ${error.status})."
    DataError.Unauthorized -> "The server refused your sign-in or API token."
    else -> "Could not send the score. Check your connection and try again."
}

private val ItemHeight = 46.dp

/** Three rows; the middle one is the chosen score. */
@Composable
private fun ScoreWheel(score: Int, enabled: Boolean, onScoreChange: (Int) -> Unit) {
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState(initialFirstVisibleItemIndex = score)
    val halfItem = with(LocalDensity.current) { ItemHeight.toPx() / 2 }
    // The padding of one row above and below puts the first visible item in the middle.
    val centered by remember(list, halfItem) {
        derivedStateOf {
            (list.firstVisibleItemIndex + if (list.firstVisibleItemScrollOffset > halfItem) 1 else 0).coerceIn(ScorePicker.SCORES)
        }
    }
    LaunchedEffect(centered) { onScoreChange(centered) }
    // Sent while the wheel still turned: stop it on the score that was sent.
    LaunchedEffect(enabled) { if (!enabled) list.scrollToItem(score) }

    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier
            .width(120.dp)
            .height(ItemHeight * 3)
            .clip(shape)
            .background(MikhuyColors.background)
            .border(1.dp, MikhuyColors.border, shape)
            .semantics { contentDescription = "Score wheel, 0 to 100" },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxWidth().height(ItemHeight).background(MikhuyColors.saffronSoft))
        LazyColumn(
            state = list,
            flingBehavior = rememberSnapFlingBehavior(list),
            userScrollEnabled = enabled,
            contentPadding = PaddingValues(vertical = ItemHeight),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(ScorePicker.SCORES.last + 1) { value ->
                val chosen = value == centered
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(ItemHeight)
                        .clickable(enabled = enabled) { scope.launch { list.animateScrollToItem(value) } }
                        .semantics { selected = chosen },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "$value",
                        style = if (chosen) MikhuyTheme.text.finishTitle else MikhuyTheme.text.statTile,
                        color = if (chosen) MikhuyColors.saffron else MikhuyColors.outline,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
