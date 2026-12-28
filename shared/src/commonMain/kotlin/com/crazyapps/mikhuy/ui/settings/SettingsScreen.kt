package com.crazyapps.mikhuy.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.crazyapps.mikhuy.model.ProfileVisibility
import com.crazyapps.mikhuy.model.SettingsData
import com.crazyapps.mikhuy.model.SignInProvider
import com.crazyapps.mikhuy.model.Units
import com.crazyapps.mikhuy.ui.common.MikhuyIcons
import com.crazyapps.mikhuy.ui.common.LoadingIndicator
import com.crazyapps.mikhuy.ui.common.ScreenHeader
import com.crazyapps.mikhuy.ui.common.formatMonthYear
import com.crazyapps.mikhuy.ui.common.formatThousands
import com.crazyapps.mikhuy.ui.common.initials
import com.crazyapps.mikhuy.ui.common.languageName
import com.crazyapps.mikhuy.ui.shell.ProgressBar
import com.crazyapps.mikhuy.ui.theme.MikhuyColors
import com.crazyapps.mikhuy.ui.theme.MikhuyTheme

/**
 * Settings.dc.html (v3): full screen, 60 dp header. Profile card with the weekly streak, stat tiles and
 * the Passport card on the left; Preferences, Account and About on the right (scrolls).
 * Rows that need a screen that is not designed yet are stubs: tapping them does nothing.
 */
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    appVersion: String,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onOpenPassport: () -> Unit,
    onCookingRemindersChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    /** Null when there is no session to end (local data, debug API token): the row does nothing. */
    onSignOut: (() -> Unit)? = null,
    /** Debug builds only; null hides the section. */
    developer: DeveloperOptions? = null,
) {
    val text = MikhuyTheme.text
    Column(modifier.fillMaxSize().background(MikhuyColors.background).imePadding()) {
        ScreenHeader(onBack = onBack, backLabel = "Back to map") {
            Text("Settings", style = text.screenTitle, color = MikhuyColors.textPrimary)
        }
        when (state) {
            SettingsUiState.Loading -> LoadingIndicator(Modifier.weight(1f).fillMaxWidth())
            // The token field stays reachable: a wrong token is a reason to be here.
            SettingsUiState.Failed -> if (developer == null) LoadFailed(onRetry, Modifier.weight(1f)) else {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
                    LoadFailed(onRetry, Modifier.padding(vertical = 32.dp))
                    DeveloperSection(developer)
                }
            }
            is SettingsUiState.Ready -> Row(
                Modifier.weight(1f).fillMaxWidth().padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(Modifier.width(380.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ProfileCard(state.data)
                    StatTiles(state.data)
                    PassportCard(state.data, onOpenPassport, Modifier.weight(1f))
                }
                Sections(state.data, appVersion, onCookingRemindersChange, onSignOut, developer, Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

/** Not designed: shown only when nothing could be loaded and nothing is cached. */
@Composable
internal fun LoadFailed(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Text("Could not load this page.", style = MikhuyTheme.text.body, color = MikhuyColors.textMuted)
        Text(
            "Try again",
            style = MikhuyTheme.text.button,
            color = MikhuyColors.teal,
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .clickable(role = Role.Button, onClick = onRetry)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}

private val cardShape = RoundedCornerShape(16.dp)

@Composable
private fun ProfileCard(data: SettingsData) {
    val text = MikhuyTheme.text
    val profile = data.profile
    Row(
        Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(MikhuyColors.surfaceRaised)
            .border(1.dp, MikhuyColors.border, cardShape)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Avatar: initials on magenta until photos from the sign-in provider are loaded (avatarUrl).
        Box(
            Modifier.size(52.dp).clip(CircleShape).background(MikhuyColors.magenta)
                .semantics { contentDescription = "Profile picture placeholder" },
            contentAlignment = Alignment.Center,
        ) {
            Text(initials(profile.displayName), style = text.avatarInitials, color = MikhuyColors.onPrimary)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(profile.displayName, style = text.profileName, color = MikhuyColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            profile.email?.let {
                Text(it, style = text.label, color = MikhuyColors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            // Wraps when needed (design note).
            FlowRow(
                Modifier.padding(top = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                profile.signInProvider?.let { provider ->
                    val name = when (provider) {
                        SignInProvider.Google -> "Google"
                        SignInProvider.Apple -> "Apple"
                    }
                    Text(
                        "Signed in with $name",
                        style = text.chip,
                        color = MikhuyColors.teal,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(MikhuyColors.tealSoft)
                            .padding(horizontal = 8.dp, vertical = 1.dp),
                    )
                }
                profile.memberSince?.let {
                    Text(
                        "Member since ${formatMonthYear(it)}",
                        style = text.labelSmall,
                        color = MikhuyColors.textMuted,
                        modifier = Modifier.padding(vertical = 1.dp),
                    )
                }
            }
        }
        StreakPill(data.stats.streakWeeks)
    }
}

/** The flame has two colours, so a tint would flatten it: without a streak it is drawn in greys instead. */
private val noStreakFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
private const val NO_STREAK_ALPHA = 0.5f

/** Weekly cooking streak at the right end of the profile card: always shown, uncolored at 0. */
@Composable
internal fun StreakPill(weeks: Int) {
    val active = weeks >= 1
    Row(
        Modifier
            .clip(RoundedCornerShape(17.dp))
            .background(if (active) MikhuyColors.saffronSoft else MikhuyColors.mutedSoft)
            .padding(start = 9.dp, top = 3.dp, end = 14.dp, bottom = 3.dp)
            .clearAndSetSemantics { contentDescription = if (active) "$weeks week streak" else "No active streak" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Image(
            MikhuyIcons.Flame,
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            alpha = if (active) 1f else NO_STREAK_ALPHA,
            colorFilter = if (active) null else noStreakFilter,
        )
        Text("$weeks", style = MikhuyTheme.text.streak, color = if (active) MikhuyColors.saffron else MikhuyColors.textMuted)
    }
}

@Preview
@Composable
private fun StreakPillNoStreakPreview() = StreakPillPreview(weeks = 0)

@Preview
@Composable
private fun StreakPillThreeWeeksPreview() = StreakPillPreview(weeks = 3)

@Composable
private fun StreakPillPreview(weeks: Int) = MikhuyTheme {
    Box(Modifier.background(MikhuyColors.surfaceRaised).padding(16.dp)) { StreakPill(weeks) }
}

@Composable
private fun StatTiles(data: SettingsData) {
    val stats = data.stats
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatTile("Lv ${stats.level}", "Chef level", MikhuyColors.magenta, Modifier.weight(1f))
        StatTile(formatThousands(stats.xp), "XP", MikhuyColors.saffron, Modifier.weight(1f))
        StatTile("${stats.dishesCooked}", "Dishes cooked", MikhuyColors.teal, Modifier.weight(1f))
        StatTile(stats.averageScore?.toString() ?: "–", "Avg score", MikhuyColors.textPrimary, Modifier.weight(1f))
    }
}

@Composable
private fun StatTile(value: String, label: String, color: Color, modifier: Modifier) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier
            .clip(shape)
            .background(MikhuyColors.surfaceRaised)
            .border(1.dp, MikhuyColors.border, shape)
            .padding(horizontal = 4.dp, vertical = 7.dp)
            .semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, style = MikhuyTheme.text.statTile, color = color, maxLines = 1)
        Text(label, style = MikhuyTheme.text.statLabel, color = MikhuyColors.textMuted, maxLines = 1)
    }
}

@Composable
private fun PassportCard(data: SettingsData, onOpenPassport: () -> Unit, modifier: Modifier) {
    val text = MikhuyTheme.text
    val passport = data.passport
    Column(
        modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(MikhuyColors.surfaceRaised)
            .border(2.dp, MikhuyColors.saffron, cardShape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Passport", style = text.profileName, color = MikhuyColors.saffron)
            Text(
                "${passport.conquered} / ${passport.total} countries conquered",
                style = text.statValue,
                color = MikhuyColors.textPrimary,
                modifier = Modifier.padding(bottom = 2.dp),
            )
        }
        val fraction = if (passport.total == 0) 0f else passport.conquered.toFloat() / passport.total
        ProgressBar(fraction, Modifier.fillMaxWidth().height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "${data.stats.countriesStarted} countries started · ${passport.dishesCooked} dishes cooked",
                style = text.label,
                color = MikhuyColors.textMuted,
                modifier = Modifier.weight(1f),
            )
            Row(
                Modifier
                    .height(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MikhuyColors.saffron)
                    .clickable(role = Role.Button, onClick = onOpenPassport, indication = ripple(), interactionSource = null)
                    .padding(start = 16.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("Open passport", style = text.button.copy(fontWeight = FontWeight.Bold), color = MikhuyColors.onPrimary)
                Icon(MikhuyIcons.ChevronRight, null, tint = MikhuyColors.onPrimary, modifier = Modifier.size(18.dp))
            }
        }
    }
}

private sealed interface RowEnd {
    data object Chevron : RowEnd
    data object None : RowEnd
    data class Toggle(val on: Boolean, val onChange: (Boolean) -> Unit) : RowEnd
}

private data class SettingsRow(
    val label: String,
    val value: String = "",
    val end: RowEnd = RowEnd.Chevron,
    val warn: Boolean = false,
    /** Null: stub, the screen behind it is not designed yet. */
    val onClick: (() -> Unit)? = null,
)

@Composable
private fun Sections(
    data: SettingsData,
    appVersion: String,
    onCookingRemindersChange: (Boolean) -> Unit,
    onSignOut: (() -> Unit)?,
    developer: DeveloperOptions?,
    modifier: Modifier,
) {
    val prefs = data.preferences
    val reminders = prefs.cookingReminders
    val sections = listOf(
        "Preferences" to listOf(
            // Language picker, units, servings and diet screens are not designed yet: stubs.
            SettingsRow("Language", languageName(prefs.language)),
            SettingsRow("Units", when (prefs.units) { Units.Metric -> "Metric"; Units.Imperial -> "Imperial"; null -> "" }),
            SettingsRow("Default servings", "${prefs.defaultServings}"),
            SettingsRow("Diet", if (prefs.diet.isEmpty()) "None set" else prefs.diet.joinToString(", ")),
            SettingsRow("Cooking reminders", end = RowEnd.Toggle(reminders, onCookingRemindersChange), onClick = { onCookingRemindersChange(!reminders) }),
        ),
        "Account" to listOf(
            SettingsRow(
                "Profile visibility",
                when (data.account.profileVisibility) { ProfileVisibility.Private -> "Private"; ProfileVisibility.Public -> "Public"; null -> "" },
            ),
            // Export and delete flows are not designed yet: stubs.
            SettingsRow("Export my data"),
            SettingsRow("Sign out", onClick = onSignOut),
            SettingsRow("Delete account", warn = true),
        ),
        "About" to listOf(
            SettingsRow("App version", appVersion, end = RowEnd.None),
            // The privacy policy and terms URLs and the feedback channel do not exist yet: stubs.
            SettingsRow("Privacy policy"),
            SettingsRow("Terms of use"),
            SettingsRow("Send feedback"),
        ),
    )
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(end = 2.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        for ((title, rows) in sections) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(MikhuyColors.surfaceRaised)
                    .border(1.dp, MikhuyColors.border, cardShape)
                    .padding(start = 4.dp, top = 6.dp, end = 4.dp, bottom = 4.dp),
            ) {
                Text(
                    title,
                    style = MikhuyTheme.text.settingsSection,
                    color = MikhuyColors.magenta,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                )
                rows.forEach { SettingsRowView(it) }
            }
        }
        developer?.let { DeveloperSection(it) }
    }
}

@Composable
private fun SettingsRowView(row: SettingsRow) {
    val text = MikhuyTheme.text
    val toggle = row.end as? RowEnd.Toggle
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(10.dp))
            .then(
                if (row.end == RowEnd.None) Modifier
                else Modifier.clickable(
                    role = if (toggle != null) Role.Switch else Role.Button,
                    onClick = row.onClick ?: {},
                )
            )
            .semantics(mergeDescendants = true) {
                if (toggle != null) stateDescription = if (toggle.on) "On" else "Off"
            }
            .padding(start = 10.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            row.label,
            style = text.settingsRow,
            color = if (row.warn) MikhuyColors.magenta else MikhuyColors.textPrimary,
            modifier = Modifier.weight(1f),
        )
        if (row.value.isNotEmpty()) Text(row.value, style = text.settingsValue, color = MikhuyColors.textMuted)
        when (val end = row.end) {
            RowEnd.Chevron -> Icon(MikhuyIcons.ChevronRight, null, tint = MikhuyColors.outline, modifier = Modifier.size(16.dp))
            is RowEnd.Toggle -> Switch(end.on)
            RowEnd.None -> Unit
        }
    }
}

/** 40 × 24 switch; the "off" look is not designed (track in the border colour, knob on the left). */
@Composable
private fun Switch(on: Boolean) {
    Box(
        Modifier
            .size(width = 40.dp, height = 24.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (on) MikhuyColors.teal else MikhuyColors.borderStrong)
            .padding(horizontal = 3.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.size(18.dp).clip(CircleShape).background(if (on) MikhuyColors.onPrimary else MikhuyColors.textMuted))
    }
}
