package com.crazyapps.mikhuy.ui.passport

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.crazyapps.mikhuy.model.ContinentId
import com.crazyapps.mikhuy.model.CountryCode
import com.crazyapps.mikhuy.model.CountryProgressEntry
import com.crazyapps.mikhuy.model.Passport
import com.crazyapps.mikhuy.model.PassportContinent
import com.crazyapps.mikhuy.ui.common.Flag
import com.crazyapps.mikhuy.ui.common.LoadingIndicator
import com.crazyapps.mikhuy.ui.common.MikhuyIcons
import com.crazyapps.mikhuy.ui.common.ProgressDots
import com.crazyapps.mikhuy.ui.common.ScreenHeader
import com.crazyapps.mikhuy.ui.settings.LoadFailed
import com.crazyapps.mikhuy.ui.shell.ProgressBar
import com.crazyapps.mikhuy.ui.theme.MikhuyColors
import com.crazyapps.mikhuy.ui.theme.MikhuyTheme

/** rgba(255, 79, 121, 0.14): selected continent. */
private val magentaSoft = Color(0x24FF4F79)

/**
 * PassportContinent.dc.html (v3): a 196 dp continent rail on the left and the selected continent's
 * countries in two columns. [continent] is the one remembered on the device; if the payload does not
 * have it, the first continent is shown.
 */
@Composable
fun PassportScreen(
    state: LoadState<Passport>,
    continent: ContinentId,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onChooseContinent: (ContinentId) -> Unit,
    onOpenCountry: (CountryCode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val text = MikhuyTheme.text
    val passport = (state as? LoadState.Ready)?.value
    Column(modifier.fillMaxSize().background(MikhuyColors.background)) {
        ScreenHeader(onBack = onBack, backLabel = "Back to settings") {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text("Passport", style = text.screenTitle, color = MikhuyColors.textPrimary)
                passport?.summary?.let {
                    Text(
                        "${it.conquered} of ${it.total} countries conquered · ${it.dishesCooked} dishes cooked",
                        style = text.label,
                        color = MikhuyColors.textMuted,
                    )
                }
            }
        }
        when (state) {
            LoadState.Loading -> LoadingIndicator(Modifier.weight(1f).fillMaxWidth())
            LoadState.Failed -> LoadFailed(onRetry, Modifier.weight(1f))
            is LoadState.Ready -> {
                val selected = state.value.continent(continent) ?: state.value.continents.firstOrNull()
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    ContinentRail(state.value.continents, selected?.id, onChooseContinent)
                    if (selected != null) ContinentCountries(selected, onOpenCountry, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}

@Composable
private fun ContinentRail(continents: List<PassportContinent>, selected: ContinentId?, onChoose: (ContinentId) -> Unit) {
    Column(
        Modifier
            .width(196.dp)
            .fillMaxHeight()
            .background(MikhuyColors.surface)
            .drawBehind {
                val x = size.width - 0.5.dp.toPx()
                drawLine(MikhuyColors.border, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
            }
            .verticalScroll(rememberScrollState())
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        for (c in continents) {
            val isSelected = c.id == selected
            val shape = RoundedCornerShape(12.dp)
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp)
                    .clip(shape)
                    .background(if (isSelected) magentaSoft else Color.Transparent)
                    .border(2.dp, if (isSelected) MikhuyColors.magenta else Color.Transparent, shape)
                    .clickable(role = Role.Tab, onClick = { onChoose(c.id) }, indication = ripple(), interactionSource = null)
                    .semantics(mergeDescendants = true) { this.selected = isSelected }
                    .padding(start = 12.dp, top = 4.dp, end = 10.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(c.name, style = MikhuyTheme.text.button, color = MikhuyColors.textPrimary, modifier = Modifier.weight(1f))
                    Text(
                        "${c.conquered}/${c.total}",
                        style = MikhuyTheme.text.statValue.copy(fontSize = MikhuyTheme.text.label.fontSize),
                        color = if (isSelected) MikhuyColors.magenta else MikhuyColors.textMuted,
                    )
                }
                ProgressBar(
                    if (c.total == 0) 0f else c.conquered.toFloat() / c.total,
                    Modifier.fillMaxWidth().height(4.dp),
                    cornerRadius = 2.dp,
                )
            }
        }
    }
}

@Composable
private fun ContinentCountries(continent: PassportContinent, onOpenCountry: (CountryCode) -> Unit, modifier: Modifier) {
    val text = MikhuyTheme.text
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(continent.name, style = text.continentTitle, color = MikhuyColors.textPrimary)
            Text(
                "${continent.conquered} of ${continent.total} conquered · ${continent.dishesCooked} dishes cooked",
                style = text.statusLine,
                color = MikhuyColors.textMuted,
                modifier = Modifier.padding(bottom = 2.dp),
            )
        }
        if (continent.countries.isEmpty()) {
            // Not designed: a continent without countries yet.
            Text("No countries here yet. Coming soon.", style = text.label, color = MikhuyColors.textMuted)
        }
        // Two columns.
        for (pair in continent.countries.chunked(2)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (country in pair) CountryCard(country, onOpenCountry, Modifier.weight(1f))
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun CountryCard(country: CountryProgressEntry, onOpen: (CountryCode) -> Unit, modifier: Modifier) {
    val text = MikhuyTheme.text
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier
            .heightIn(min = 54.dp)
            .clip(shape)
            .background(MikhuyColors.surfaceRaised)
            .border(1.dp, MikhuyColors.border, shape)
            .clickable(role = Role.Button, onClick = { onOpen(country.code) }, indication = ripple(), interactionSource = null)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Flag(country.code, country.name, Modifier.size(33.dp, 22.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(country.name, style = text.dishName, color = MikhuyColors.textPrimary, maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProgressDots(country.dishesCooked, total = country.dishesTotal, dotSize = 8.dp, gap = 3.dp)
                Text(
                    if (country.dishesCooked == 0) "Not started" else "${country.dishesCooked} of ${country.dishesTotal} cooked",
                    style = text.cookStatus,
                    color = if (country.dishesCooked == 0) MikhuyColors.textMuted else MikhuyColors.teal,
                )
            }
        }
        Icon(MikhuyIcons.ChevronRight, null, tint = MikhuyColors.outline, modifier = Modifier.size(16.dp))
    }
}
