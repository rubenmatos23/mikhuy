package com.crazyapps.mikhuy.ui.score

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.crazyapps.mikhuy.game.ProgressRules
import com.crazyapps.mikhuy.model.AttemptResult
import com.crazyapps.mikhuy.model.PendingReview
import com.crazyapps.mikhuy.ui.ReviewRequestState
import com.crazyapps.mikhuy.ui.common.MikhuyIcons
import com.crazyapps.mikhuy.ui.common.LoadingIndicator
import com.crazyapps.mikhuy.ui.common.PrimaryButton
import com.crazyapps.mikhuy.ui.common.formatDayMonth
import com.crazyapps.mikhuy.ui.theme.MikhuyColors
import com.crazyapps.mikhuy.ui.theme.MikhuyTheme

/** rgba(10, 6, 24, 0.72) */
internal val DialogScrim = Color(0xB80A0618)

/** rgba(46, 196, 182, 0.1) and 0.4 */
private val TipFill = Color(0x1A2EC4B6)
private val TipBorder = Color(0x662EC4B6)

/**
 * ScoreLow.dc.html / ScoreLowPending.dc.html (v3): modal over the dimmed screen when a photo scored
 * below 50. "Request manual review" is disabled while another review is pending (one per player).
 */
@Composable
fun ScoreLowDialog(
    result: AttemptResult,
    dishName: String,
    countryName: String,
    review: ReviewRequestState,
    onRequestReview: () -> Unit,
    onOk: () -> Unit,
) {
    val text = MikhuyTheme.text
    Box(
        Modifier
            .fillMaxSize()
            .background(DialogScrim)
            // Taps on the scrim do nothing; OK or Back closes.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {}),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 580.dp)
                .padding(vertical = 12.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(MikhuyColors.surfaceRaised)
                .border(1.dp, MikhuyColors.borderStrong, RoundedCornerShape(22.dp))
                .verticalScroll(rememberScrollState())
                .padding(start = 22.dp, top = 20.dp, end = 22.dp, bottom = 18.dp)
                .semantics { paneTitle = "So close! This one doesn't count yet" },
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                PhotoWithScore(result.score)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("So close! This one doesn't count yet", style = text.dialogTitle, color = MikhuyColors.textPrimary)
                    Text(
                        buildAnnotatedString {
                            append("Your ${dishName.replaceFirstChar { it.lowercase() }} scored ")
                            withStyle(SpanStyle(color = MikhuyColors.magenta, fontWeight = FontWeight.ExtraBold)) { append("${result.score}") }
                            append(". A dish needs ")
                            withStyle(SpanStyle(color = MikhuyColors.saffron, fontWeight = FontWeight.ExtraBold)) { append("${ProgressRules.PASSING_SCORE}") }
                            append(" to count for $countryName. Good news: it still counts for your weekly streak, and you can cook it again anytime.")
                        },
                        style = text.dialogBody,
                        color = MikhuyColors.textBody,
                    )
                }
            }
            TipBox(result.tip)
            Footer(result, review, onRequestReview, onOk)
        }
    }
}

@Composable
private fun PhotoWithScore(score: Int) {
    Box(Modifier.size(width = 132.dp, height = 106.dp)) {
        // The player's photo: still a placeholder; it is dropped once it is scored.
        Column(
            Modifier
                .size(width = 120.dp, height = 96.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MikhuyColors.placeholderFill)
                .border(1.dp, MikhuyColors.placeholderBorder, RoundedCornerShape(14.dp))
                .semantics { contentDescription = "Your photo" },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        ) {
            Icon(MikhuyIcons.Photo, null, tint = MikhuyColors.textMuted, modifier = Modifier.size(24.dp))
            Text("Your photo", style = MikhuyTheme.text.chip, color = MikhuyColors.textMuted)
        }
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .size(48.dp)
                .clip(CircleShape)
                .background(MikhuyColors.background)
                .border(3.dp, MikhuyColors.magenta, CircleShape)
                .semantics { contentDescription = "Score $score" },
            contentAlignment = Alignment.Center,
        ) {
            Text("$score", style = MikhuyTheme.text.profileName, color = MikhuyColors.magenta)
        }
    }
}

@Composable
private fun TipBox(tip: String) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(TipFill)
            .border(1.dp, TipBorder, shape)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(MikhuyIcons.Lightbulb, null, tint = MikhuyColors.teal, modifier = Modifier.padding(top = 1.dp).size(18.dp))
        Text(
            buildAnnotatedString {
                withStyle(MikhuyTheme.text.cardStatus.toSpanStyle().copy(color = MikhuyColors.teal)) { append("Tip for next time ") }
                append(tip)
            },
            style = MikhuyTheme.text.tip,
            color = MikhuyColors.textPrimary,
        )
    }
}

@Composable
private fun Footer(result: AttemptResult, review: ReviewRequestState, onRequestReview: () -> Unit, onOk: () -> Unit) {
    val text = MikhuyTheme.text
    val pending = result.manualReview.pending
    val canRequest = result.manualReview.canRequest && review == ReviewRequestState.Idle
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            when {
                review == ReviewRequestState.Sending -> {
                    LoadingIndicator(size = 16.dp)
                    Text("Sending your request…", style = text.dialogNote, color = MikhuyColors.textMuted)
                }
                review == ReviewRequestState.Requested -> {
                    // Not designed: a simple confirmation.
                    Icon(MikhuyIcons.Check, null, tint = MikhuyColors.teal, modifier = Modifier.padding(top = 1.dp).size(16.dp))
                    Text("Review requested. A person from our team will check your photo.", style = text.dialogNote, color = MikhuyColors.textMuted)
                }
                review == ReviewRequestState.AlreadyPending ->
                    Text("You already have a review in progress. You can ask for another once you get its result.", style = text.dialogNote, color = MikhuyColors.textMuted)
                review == ReviewRequestState.Failed ->
                    Text("Could not send the request. Check your connection and try again later.", style = text.dialogNote, color = MikhuyColors.textMuted)
                !result.manualReview.canRequest && pending != null -> PendingLine(pending)
                else -> Text("Think the score is wrong? A person from our team can check your photo.", style = text.dialogNote, color = MikhuyColors.textMuted)
            }
        }
        ReviewButton(
            enabled = canRequest,
            icon = if (canRequest) MikhuyIcons.Person else MikhuyIcons.Lock,
            onClick = onRequestReview,
        )
        PrimaryButton(
            "OK",
            onOk,
            height = 44.dp,
            contentPadding = PaddingValues(horizontal = 28.dp),
            modifier = Modifier.offset(y = 2.dp),
        )
    }
}

@Composable
private fun PendingLine(pending: PendingReview) {
    val text = MikhuyTheme.text
    Icon(MikhuyIcons.Clock, null, tint = MikhuyColors.saffron, modifier = Modifier.padding(top = 1.dp).size(16.dp))
    Text(
        buildAnnotatedString {
            append("Your review of ")
            withStyle(SpanStyle(color = MikhuyColors.textPrimary, fontWeight = FontWeight.ExtraBold)) { append(pending.dishName) }
            pending.requestedAt?.let { append(" (sent ${formatDayMonth(it)})") }
            append(" is still in progress. You can ask for another once you get its result.")
        },
        style = text.dialogNote,
        color = MikhuyColors.textMuted,
    )
}

/** Outlined teal; disabled: grey outline, muted text, lock icon. */
@Composable
private fun ReviewButton(enabled: Boolean, icon: ImageVector, onClick: () -> Unit) {
    val color = if (enabled) MikhuyColors.teal else MikhuyColors.outline
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier
            .height(44.dp)
            .clip(shape)
            .border(2.dp, if (enabled) MikhuyColors.teal else MikhuyColors.borderStrong, shape)
            .then(
                if (enabled) Modifier.clickable(role = Role.Button, onClick = onClick, indication = ripple(), interactionSource = null)
                else Modifier.semantics { disabled() }
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(17.dp))
        Text("Request manual review", style = MikhuyTheme.text.button, color = color, maxLines = 1)
    }
}
