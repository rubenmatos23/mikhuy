package com.crazyapps.mikhuy.ui.cooking

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.crazyapps.mikhuy.model.CountryCode
import com.crazyapps.mikhuy.model.Dish
import com.crazyapps.mikhuy.model.DishSteps
import com.crazyapps.mikhuy.ui.common.Flag
import com.crazyapps.mikhuy.ui.common.LoadingIndicator
import com.crazyapps.mikhuy.ui.common.KeepScreenOn
import com.crazyapps.mikhuy.ui.common.MikhuyIconButton
import com.crazyapps.mikhuy.ui.common.MikhuyIcons
import com.crazyapps.mikhuy.ui.common.PreloadImage
import com.crazyapps.mikhuy.ui.settings.LoadFailed
import com.crazyapps.mikhuy.ui.theme.MikhuyColors
import com.crazyapps.mikhuy.ui.theme.MikhuyTheme

/**
 * Cooking mode (docs/design/README.md "Cooking mode"): full screen without the top and bottom bars,
 * a slim header, then the prep checklist, one page per step, and the finish page.
 * The screen stays awake while this is shown.
 */
@Composable
fun CookingScreen(
    dish: Dish,
    countryCode: CountryCode,
    countryName: String,
    /** Best score of [dish] when it counts; null when it does not count yet. */
    cookedScore: Int?,
    /** Dishes of the country that count, and how many it has. */
    cooked: Int,
    total: Int,
    steps: DishSteps,
    page: Int,
    servings: Int,
    pulseLetsCook: Boolean,
    onExit: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onTakePhoto: () -> Unit,
    /** Debug builds: opens the score picker. Null shows no button. */
    onChooseScore: (() -> Unit)? = null,
    /** False while an attempt is on its way, so it cannot be sent twice. */
    canTakePhoto: Boolean = true,
    modifier: Modifier = Modifier,
) {
    KeepScreenOn()
    // Prep ticks are optional and live only while cooking this dish.
    val ticked = remember(dish.id) { mutableStateMapOf<String, Boolean>() }
    val stepCount = steps.steps.size
    // The next step's photo downloads while this page shows (page p shows step p, steps[p] is the next).
    PreloadImage(steps.steps.getOrNull(page)?.image)

    Column(modifier.fillMaxSize().background(MikhuyColors.background)) {
        CookingHeader(dish.name, countryCode, countryName, page, stepCount, dish.timeMinutes, onExit)
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                val forward = targetState > initialState
                (slideInHorizontally { if (forward) it / 3 else -it / 3 } + fadeIn()) togetherWith
                    (slideOutHorizontally { if (forward) -it / 3 else it / 3 } + fadeOut())
            },
            label = "cooking page",
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { p ->
            when {
                CookingProgress.isPrep(p) -> CookPrepPage(
                    dish = dish,
                    steps = steps,
                    servings = servings,
                    isTicked = { ticked[it] == true },
                    onToggle = { ticked[it] = ticked[it] != true },
                    pulse = pulseLetsCook,
                    onLetsCook = onNext,
                )
                CookingProgress.isFinish(p, stepCount) -> CookFinishPage(
                    dish = dish,
                    countryName = countryName,
                    cookedScore = cookedScore,
                    cooked = cooked,
                    total = total,
                    steps = steps,
                    onBackToSteps = onPrevious,
                    onTakePhoto = onTakePhoto,
                    onChooseScore = onChooseScore,
                    canTakePhoto = canTakePhoto,
                )
                else -> CookStepPage(
                    dish = dish,
                    step = steps.steps[p - 1],
                    servings = servings,
                    onBack = onPrevious,
                    onNext = onNext,
                )
            }
        }
    }
}

/** Cooking mode while its steps load ([failed] false: only the header) or after they failed (Try again). */
@Composable
fun CookingLoading(
    dishName: String,
    countryCode: CountryCode,
    countryName: String,
    timeMinutes: Int,
    failed: Boolean,
    onExit: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize().background(MikhuyColors.background)) {
        CookingHeader(dishName, countryCode, countryName, page = 0, stepCount = 0, timeMinutes = timeMinutes, onExit = onExit)
        if (failed) LoadFailed(onRetry, Modifier.weight(1f)) else LoadingIndicator(Modifier.weight(1f).fillMaxWidth())
    }
}

@Composable
private fun CookingHeader(
    dishName: String,
    countryCode: CountryCode,
    countryName: String,
    page: Int,
    stepCount: Int,
    timeMinutes: Int,
    onExit: () -> Unit,
) {
    val text = MikhuyTheme.text
    val isStep = !CookingProgress.isPrep(page) && !CookingProgress.isFinish(page, stepCount)
    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .background(MikhuyColors.surface)
            .drawBehind {
                val y = size.height - 0.5.dp.toPx()
                drawLine(MikhuyColors.border, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            }
            .padding(start = 4.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MikhuyIconButton(MikhuyIcons.Close, "Exit cooking", onExit, tint = MikhuyColors.textPrimary, iconSize = 20.dp)
        Column(Modifier.width(190.dp)) {
            Text(dishName, style = text.cookTitle, color = MikhuyColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                CookingProgress.status(page, stepCount),
                style = text.cookStatus,
                color = if (isStep) MikhuyColors.magenta else MikhuyColors.saffron,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SegmentedBar(page, stepCount, currentColor = if (isStep) MikhuyColors.magenta else MikhuyColors.saffron)
            DetailLine(CookingProgress.detail(page, stepCount, timeMinutes))
        }
        Flag(countryCode, countryName, Modifier.size(42.dp, 28.dp))
    }
}

@Composable
private fun SegmentedBar(page: Int, stepCount: Int, currentColor: androidx.compose.ui.graphics.Color) {
    val segments = CookingProgress.segments(page, stepCount)
    val done = segments.count { it == Segment.Done }
    Row(
        Modifier.fillMaxWidth().semantics { contentDescription = "Progress: $done of ${segments.size} parts done" },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (segment in segments) {
            val color = when (segment) {
                Segment.Done -> MikhuyColors.saffron
                Segment.Current -> currentColor
                Segment.Upcoming -> MikhuyColors.border
            }
            Box(Modifier.weight(1f).height(7.dp).clip(RoundedCornerShape(4.dp)).background(color))
        }
    }
}

/** "Prep ✓ · 2 steps done": the tick is an icon because the fonts have no ✓ glyph. */
@Composable
private fun DetailLine(detail: CookingProgress.Detail) {
    val style = MikhuyTheme.text.labelSmall
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (detail.prepTicked) {
            Text("Prep ", style = style, color = MikhuyColors.textMuted)
            Icon(MikhuyIcons.Check, null, tint = MikhuyColors.textMuted, modifier = Modifier.size(10.dp))
            if (detail.rest.isNotEmpty()) Text(" · ${detail.rest}", style = style, color = MikhuyColors.textMuted)
        } else {
            Text(detail.rest, style = style, color = MikhuyColors.textMuted)
        }
    }
}

// --- Pieces shared by the cooking pages ---------------------------------------------------------

/** Body row of a cooking page: 12 dp from the header, 16 dp side margins. */
@Composable
internal fun CookBody(modifier: Modifier = Modifier, gap: Int = 16, top: Int = 12, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth().padding(start = 16.dp, top = top.dp, end = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(gap.dp),
        content = content,
    )
}

/** 64 dp bottom bar of a cooking page. */
@Composable
internal fun CookFooter(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

/** Rounded raised card with a 1 dp border (Ingredients, Tools, For this step, Tips). */
@Composable
internal fun CookCard(
    modifier: Modifier = Modifier,
    horizontal: Int = 14,
    top: Int = 10,
    bottom: Int = 10,
    gap: Int = 6,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .clip(shape)
            .background(MikhuyColors.surfaceRaised)
            .border(1.dp, MikhuyColors.border, shape)
            .padding(start = horizontal.dp, top = top.dp, end = horizontal.dp, bottom = bottom.dp),
        verticalArrangement = Arrangement.spacedBy(gap.dp),
        content = content,
    )
}

@Composable
internal fun CardTitle(title: String, modifier: Modifier = Modifier) {
    Text(title, style = MikhuyTheme.text.cardTitle, color = MikhuyColors.magenta, modifier = modifier)
}

/** Horizontal swipe between pages: left = next, right = previous. */
internal fun Modifier.swipeBetweenPages(onNext: () -> Unit, onPrevious: () -> Unit): Modifier = this.then(
    Modifier.pointerInput(Unit) {
        val threshold = 64.dp.toPx()
        var total = 0f
        detectHorizontalDragGestures(
            onDragStart = { total = 0f },
            onDragEnd = {
                when {
                    total < -threshold -> onNext()
                    total > threshold -> onPrevious()
                }
            },
        ) { _, dragAmount -> total += dragAmount }
    },
)

/** [swipeBetweenPages] with callbacks that may change between compositions. */
@Composable
internal fun Modifier.swipeBetweenPagesUpdated(onNext: () -> Unit, onPrevious: () -> Unit): Modifier {
    val next by rememberUpdatedState(onNext)
    val previous by rememberUpdatedState(onPrevious)
    return swipeBetweenPages({ next() }, { previous() })
}
