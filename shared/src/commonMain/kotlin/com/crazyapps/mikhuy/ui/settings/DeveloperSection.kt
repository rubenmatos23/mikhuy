package com.crazyapps.mikhuy.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.crazyapps.mikhuy.ui.theme.MikhuyColors
import com.crazyapps.mikhuy.ui.theme.MikhuyTheme

/** What Settings → Developer shows and does. Created in debug builds only. */
class DeveloperOptions(
    /** The token in use, masked. */
    val tokenDescription: String,
    val canClear: Boolean,
    val onSaveToken: (String) -> Unit,
    val onClearToken: () -> Unit,
)

/**
 * Debug builds only, not designed: paste an API token, kept on this device. Save and Clear start
 * the app again from the splash with the new token.
 */
@Composable
internal fun DeveloperSection(options: DeveloperOptions, modifier: Modifier = Modifier) {
    val text = MikhuyTheme.text
    val card = RoundedCornerShape(16.dp)
    var token by remember { mutableStateOf("") }
    val save = { if (token.isNotBlank()) options.onSaveToken(token) }
    Column(
        modifier
            .fillMaxWidth()
            .clip(card)
            .background(MikhuyColors.surfaceRaised)
            .border(1.dp, MikhuyColors.border, card)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Developer", style = text.settingsSection, color = MikhuyColors.magenta)
        Text("API token: ${options.tokenDescription}", style = text.label, color = MikhuyColors.textMuted)
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(
                value = token,
                onValueChange = { token = it },
                singleLine = true,
                textStyle = text.settingsValue.copy(color = MikhuyColors.textPrimary),
                cursorBrush = SolidColor(MikhuyColors.saffron),
                // Password type: keyboards do not learn or suggest the token.
                keyboardOptions = KeyboardOptions(
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { save() }),
                modifier = Modifier.weight(1f).semantics { contentDescription = "API token" },
                decorationBox = { input ->
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .border(1.dp, MikhuyColors.borderStrong, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (token.isEmpty()) {
                            Text("Paste an API token", style = text.settingsValue, color = MikhuyColors.textMuted)
                        }
                        input()
                    }
                },
            )
            DeveloperButton("Save", enabled = token.isNotBlank(), onClick = save)
            DeveloperButton("Clear", enabled = options.canClear, onClick = options.onClearToken)
        }
    }
}

@Composable
private fun DeveloperButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Text(
        label,
        style = MikhuyTheme.text.button,
        color = if (enabled) MikhuyColors.teal else MikhuyColors.outline,
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
    )
}
