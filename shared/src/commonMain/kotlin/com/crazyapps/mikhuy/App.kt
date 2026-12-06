package com.crazyapps.mikhuy

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.crazyapps.mikhuy.config.AppPlatform
import com.crazyapps.mikhuy.di.AppContainer
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.crazyapps.mikhuy.ui.AppUiState
import com.crazyapps.mikhuy.ui.AppViewModel
import com.crazyapps.mikhuy.ui.Screen
import com.crazyapps.mikhuy.map.WorldMap
import com.crazyapps.mikhuy.ui.common.SystemBackHandler
import com.crazyapps.mikhuy.ui.cooking.CookingScreen
import com.crazyapps.mikhuy.ui.theme.MikhuyColors
import com.crazyapps.mikhuy.ui.dish.DishDetailScreen
import com.crazyapps.mikhuy.ui.map.MapCameraState
import com.crazyapps.mikhuy.ui.map.WorldMapScreen
import com.crazyapps.mikhuy.ui.map.rememberMapCameraState
import com.crazyapps.mikhuy.ui.shell.AppShell
import com.crazyapps.mikhuy.ui.splash.SplashScreen
import com.crazyapps.mikhuy.ui.theme.MikhuyTheme

@Composable
fun App(platform: AppPlatform) {
    MikhuyTheme {
        val container = remember(platform) { AppContainer(platform) }
        val viewModel = viewModel { AppViewModel(container.game) }
        val state by viewModel.state.collectAsStateWithLifecycle()
        // Hoisted so zoom and pan survive opening the dish detail.
        val camera = rememberMapCameraState()

        SystemBackHandler(enabled = viewModel.canGoBack(state), onBack = viewModel::back)

        AnimatedContent(
            targetState = state.screen == Screen.Splash,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "splash",
        ) { splash ->
            if (splash) {
                SplashScreen(onFinished = viewModel::onSplashAnimationDone)
            } else {
                MainContent(state, viewModel, camera)
            }
        }
    }
}

@Composable
private fun MainContent(state: AppUiState, viewModel: AppViewModel, camera: MapCameraState) {
    val world = state.world ?: return
    // Cooking mode is full screen: the shell's top and bottom bars are hidden.
    AnimatedContent(
        targetState = state.screen is Screen.Cooking,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "cooking",
    ) { cooking ->
        if (cooking) {
            CookingContent(state, viewModel)
        } else {
            ShellContent(state, viewModel, camera, world)
        }
    }
}

@Composable
private fun CookingContent(state: AppUiState, viewModel: AppViewModel) {
    // During the fade-out after exiting, the state no longer holds the steps: draw only the background.
    val cooking = state.screen as? Screen.Cooking
    val dish = cooking?.let { state.dish(it.dishId) }
    val country = dish?.let { state.country(it.countryCode) }
    val steps = state.cookingSteps
    if (cooking == null || dish == null || country == null || steps == null) {
        Box(Modifier.fillMaxSize().background(MikhuyColors.background))
        return
    }
    CookingScreen(
        dish = dish,
        country = country,
        progress = state.progress,
        steps = steps,
        page = cooking.page,
        servings = state.servings,
        pulseLetsCook = !state.leftPrep,
        onExit = viewModel::exitCooking,
        onNext = viewModel::cookNext,
        onPrevious = viewModel::cookPrevious,
        onTakePhoto = viewModel::onTakePhoto,
    )
}

@Composable
private fun ShellContent(state: AppUiState, viewModel: AppViewModel, camera: MapCameraState, world: WorldMap) {
    AppShell(stats = state.topBarStats, onSettingsClick = viewModel::onSettingsClick) {
        // Map and dish detail swap inside the shell; the top and bottom bars stay.
        AnimatedContent(
            targetState = state.screen,
            contentKey = { it is Screen.DishDetail },
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "main",
            modifier = Modifier.fillMaxSize(),
        ) { screen ->
            val dish = (screen as? Screen.DishDetail)?.let { state.dish(it.dishId) }
            val dishCountry = dish?.let { state.country(it.countryCode) }
            if (dish != null && dishCountry != null) {
                DishDetailScreen(
                    dish = dish,
                    country = dishCountry,
                    progress = state.progress,
                    servings = state.servings,
                    onServingsChange = viewModel::setServings,
                    onBack = viewModel::back,
                    onUploadImage = viewModel::onUploadImage,
                    onStartCooking = viewModel::startCooking,
                )
            } else {
                Box(Modifier.fillMaxSize()) {
                    WorldMapScreen(
                        state = state,
                        world = world,
                        camera = camera,
                        onSelectCountry = viewModel::selectCountry,
                        onCloseCountry = viewModel::clearSelection,
                        onDishClick = { viewModel.openDish(it.id) },
                    )
                }
            }
        }
    }
}
