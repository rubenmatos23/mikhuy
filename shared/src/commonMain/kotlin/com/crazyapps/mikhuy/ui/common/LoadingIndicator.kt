package com.crazyapps.mikhuy.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.crazyapps.mikhuy.ui.theme.MikhuyColors

/** Not designed: a small teal circle in the middle of [modifier] while a payload loads. */
@Composable
fun LoadingIndicator(modifier: Modifier = Modifier, size: Dp = 28.dp) {
    Box(modifier.semantics { contentDescription = "Loading" }, contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(size), color = MikhuyColors.teal, strokeWidth = if (size < 24.dp) 2.dp else 3.dp)
    }
}
