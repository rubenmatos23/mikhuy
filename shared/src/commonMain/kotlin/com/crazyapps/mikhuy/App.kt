package com.crazyapps.mikhuy

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.crazyapps.mikhuy.ui.AppUiState
import com.crazyapps.mikhuy.ui.AppViewModel
import com.crazyapps.mikhuy.ui.Screen
import com.crazyapps.mikhuy.ui.common.SystemBackHandler
import com.crazyapps.mikhuy.ui.shell.AppShell
import com.crazyapps.mikhuy.ui.splash.SplashScreen
import com.crazyapps.mikhuy.ui.theme.MikhuyTheme

@Composable
fun App() {
    MikhuyTheme {
        val viewModel = viewModel { AppViewModel() }
        val state by viewModel.state.collectAsStateWithLifecycle()

        SystemBackHandler(enabled = viewModel.canGoBack(state), onBack = viewModel::back)

        AnimatedContent(
            targetState = state.screen == Screen.Splash,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "splash",
        ) { splash ->
            if (splash) {
                SplashScreen(onFinished = viewModel::onSplashAnimationDone)
            } else {
                MainContent(state, viewModel)
            }
        }
    }
}

@Composable
private fun MainContent(state: AppUiState, viewModel: AppViewModel) {
    AppShell(stats = state.topBarStats, onSettingsClick = viewModel::onSettingsClick) {
        Box(Modifier.fillMaxSize()) {
            // World map and dish detail follow in the next milestones.
        }
    }
}
