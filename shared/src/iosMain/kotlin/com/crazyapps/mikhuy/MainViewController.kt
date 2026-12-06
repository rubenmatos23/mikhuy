package com.crazyapps.mikhuy

import androidx.compose.ui.window.ComposeUIViewController
import com.crazyapps.mikhuy.config.iosPlatform

fun MainViewController() = ComposeUIViewController { App(iosPlatform()) }
