package com.crazyapps.mikhuy.ui.common

import androidx.compose.runtime.Composable

/** Keeps the screen awake while this is in the composition (cooking mode); normal again once it leaves. */
@Composable
expect fun KeepScreenOn()
