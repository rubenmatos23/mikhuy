package com.crazyapps.mikhuy

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.crazyapps.mikhuy.ui.passport.LoadState
import com.crazyapps.mikhuy.ui.passport.PassportCountryScreen
import com.crazyapps.mikhuy.ui.passport.PassportScreen
import com.crazyapps.mikhuy.ui.passport.PassportViewModel
import com.crazyapps.mikhuy.ui.passport.fallbackName
import com.crazyapps.mikhuy.ui.score.ScoreLowDialog
import com.crazyapps.mikhuy.ui.settings.SettingsScreen
import com.crazyapps.mikhuy.ui.settings.SettingsViewModel
import com.crazyapps.mikhuy.ui.splash.SplashScreen
import com.crazyapps.mikhuy.ui.theme.MikhuyTheme

@Composable
fun App(platform: AppPlatform) {
    MikhuyTheme {
        val container = remember(platform) { AppContainer(platform) }
        val viewModel = viewModel {
            AppViewModel(
                repository = container.game,
                homeRepository = container.home,
                deviceStore = container.deviceStore,
                attempts = container.attempts,
                reviews = container.review,
                sampleScoring = container.config.debugTools && container.localSimulation != null,
            )
        }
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
                MainContent(state, viewModel, camera, container)
            }
        }
    }
}

@Composable
private fun MainContent(state: AppUiState, viewModel: AppViewModel, camera: MapCameraState, container: AppContainer) {
    val world = state.world ?: return
    // v3: the stats top bar and the bottom bar appear only on the map; every other screen is full screen.
    AnimatedContent(
        targetState = state.screen,
        contentKey = { it::class },
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "screen",
    ) { screen ->
        when (screen) {
            is Screen.Cooking -> CookingContent(state, viewModel)
            is Screen.DishDetail -> DishDetailContent(screen, state, viewModel)
            Screen.Settings -> SettingsContent(container, viewModel)
            is Screen.Passport -> PassportContent(screen, container, viewModel)
            is Screen.PassportCountry -> PassportCountryContent(screen, container, viewModel)
            else -> MapContent(state, viewModel, camera, world)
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
        Background()
        return
    }
    Box(Modifier.fillMaxSize()) {
        CookingScreen(
            dish = dish,
            country = country,
            progress = state.progress,
            cooked = state.cookedCount(country),
            steps = steps,
            page = cooking.page,
            servings = state.servings,
            pulseLetsCook = !state.leftPrep,
            onExit = viewModel::exitCooking,
            onNext = viewModel::cookNext,
            onPrevious = viewModel::cookPrevious,
            onTakePhoto = viewModel::onTakePhoto,
        )
        val result = state.scoreResult
        if (state.showsLowScore && result != null) {
            ScoreLowDialog(
                result = result,
                dishName = dish.name,
                countryName = country.name,
                review = state.reviewRequest,
                onRequestReview = viewModel::requestReview,
                onOk = viewModel::closeScore,
            )
        }
    }
}

@Composable
private fun DishDetailContent(screen: Screen.DishDetail, state: AppUiState, viewModel: AppViewModel) {
    val dish = state.dish(screen.dishId)
    val country = dish?.let { state.country(it.countryCode) }
    if (dish == null || country == null) {
        Background()
        return
    }
    DishDetailScreen(
        dish = dish,
        country = country,
        progress = state.progress,
        cooked = state.cookedCount(country),
        servings = state.servings,
        onServingsChange = viewModel::setServings,
        onBack = viewModel::back,
        backLabel = if (state.dishReturn != null) "Back to passport" else "Back to map",
        onUploadImage = viewModel::onUploadImage,
        onStartCooking = viewModel::startCooking,
        modifier = Modifier.background(MikhuyColors.background),
    )
}

@Composable
private fun SettingsContent(container: AppContainer, appViewModel: AppViewModel) {
    val settings = viewModel { SettingsViewModel(container.settings, container.deviceStore) }
    // Reload on every visit, so the stats are current.
    LaunchedEffect(Unit) { settings.load() }
    val state by settings.state.collectAsStateWithLifecycle()
    SettingsScreen(
        state = state,
        appVersion = container.config.appVersion,
        onBack = appViewModel::back,
        onRetry = settings::load,
        onOpenPassport = appViewModel::openPassport,
        onCookingRemindersChange = settings::setCookingReminders,
    )
}

@Composable
private fun passportViewModel(container: AppContainer): PassportViewModel =
    viewModel { PassportViewModel(container.passport, container.passportCountry) }

@Composable
private fun PassportContent(screen: Screen.Passport, container: AppContainer, appViewModel: AppViewModel) {
    val passport = passportViewModel(container)
    LaunchedEffect(Unit) { passport.loadPassport() }
    val state by passport.passport.collectAsStateWithLifecycle()
    PassportScreen(
        state = state,
        continent = screen.continent,
        onBack = appViewModel::back,
        onRetry = passport::loadPassport,
        onChooseContinent = appViewModel::chooseContinent,
        onOpenCountry = appViewModel::openPassportCountry,
    )
}

@Composable
private fun PassportCountryContent(screen: Screen.PassportCountry, container: AppContainer, appViewModel: AppViewModel) {
    val passport = passportViewModel(container)
    LaunchedEffect(screen.code) { passport.loadCountry(screen.code) }
    val countries by passport.countries.collectAsStateWithLifecycle()
    val summary by passport.passport.collectAsStateWithLifecycle()
    val continentName = (summary as? LoadState.Ready)?.value?.continent(screen.continent)?.name
        ?: screen.continent.fallbackName()
    PassportCountryScreen(
        code = screen.code,
        continentName = continentName,
        state = countries[screen.code] ?: LoadState.Loading,
        onBack = appViewModel::back,
        onRetry = { passport.loadCountry(screen.code) },
        onCookDish = appViewModel::openDishFromPassport,
    )
}

@Composable
private fun MapContent(state: AppUiState, viewModel: AppViewModel, camera: MapCameraState, world: WorldMap) {
    AppShell(stats = state.topBarStats, onSettingsClick = viewModel::onSettingsClick) {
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

@Composable
private fun Background() {
    Box(Modifier.fillMaxSize().background(MikhuyColors.background))
}
