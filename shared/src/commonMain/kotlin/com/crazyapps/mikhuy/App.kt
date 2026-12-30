package com.crazyapps.mikhuy

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import kotlinx.coroutines.launch
import com.crazyapps.mikhuy.config.AppPlatform
import com.crazyapps.mikhuy.data.auth.rememberGoogleSignIn
import com.crazyapps.mikhuy.di.AppContainer
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.crazyapps.mikhuy.ui.AppUiState
import com.crazyapps.mikhuy.ui.AppViewModel
import com.crazyapps.mikhuy.ui.Screen
import com.crazyapps.mikhuy.ui.SessionState
import com.crazyapps.mikhuy.map.WorldMap
import com.crazyapps.mikhuy.ui.common.SystemBackHandler
import com.crazyapps.mikhuy.ui.cooking.CookingLoading
import com.crazyapps.mikhuy.ui.common.LoadingIndicator
import com.crazyapps.mikhuy.ui.cooking.CookingScreen
import com.crazyapps.mikhuy.ui.theme.MikhuyColors
import com.crazyapps.mikhuy.ui.dish.DishDetailScreen
import com.crazyapps.mikhuy.ui.login.LoginScreen
import com.crazyapps.mikhuy.ui.map.MapCameraState
import com.crazyapps.mikhuy.ui.map.WorldMapScreen
import com.crazyapps.mikhuy.ui.map.rememberMapCameraState
import com.crazyapps.mikhuy.ui.shell.AppShell
import com.crazyapps.mikhuy.ui.passport.LoadState
import com.crazyapps.mikhuy.ui.passport.PassportCountryScreen
import com.crazyapps.mikhuy.ui.passport.PassportScreen
import com.crazyapps.mikhuy.ui.passport.PassportViewModel
import com.crazyapps.mikhuy.ui.passport.fallbackName
import com.crazyapps.mikhuy.ui.photo.PhotoScreen
import com.crazyapps.mikhuy.ui.score.ScoreLowDialog
import com.crazyapps.mikhuy.ui.score.ScoreMessage
import com.crazyapps.mikhuy.ui.score.ScorePickerDialog
import com.crazyapps.mikhuy.ui.settings.DeveloperOptions
import com.crazyapps.mikhuy.ui.settings.LoadFailed
import com.crazyapps.mikhuy.ui.settings.SettingsScreen
import com.crazyapps.mikhuy.ui.settings.SettingsViewModel
import com.crazyapps.mikhuy.ui.splash.SplashScreen
import com.crazyapps.mikhuy.ui.theme.MikhuyTheme

@Composable
fun App(platform: AppPlatform) {
    MikhuyTheme {
        // Debug builds: a new token in Settings starts again with a new container and view models.
        var session by rememberSaveable { mutableIntStateOf(0) }
        val scope = rememberCoroutineScope()
        key(session) {
            // Kept like the view models, so all of them share one container when the activity is recreated.
            val container = viewModel(key = "container-$session") { ContainerHolder(AppContainer(platform)) }.container
            AppSession(container, session, onChangeToken = { token ->
                scope.launch {
                    container.changeDebugToken(token)
                    session++
                }
            })
        }
    }
}

private class ContainerHolder(val container: AppContainer) : ViewModel()

/** The app on one [container]; [session] keeps its view models apart from those of earlier tokens. */
@Composable
private fun AppSession(container: AppContainer, session: Int, onChangeToken: (String?) -> Unit) {
    Box {
        val viewModel = viewModel(key = "app-$session") {
            AppViewModel(
                localContent = container.localContent,
                homeRepository = container.home,
                countryDishesRepository = container.countryDishes,
                dishRepository = container.dishes,
                stepsRepository = container.dishSteps,
                deviceStore = container.deviceStore,
                reviews = container.review,
                attempts = container.attempts,
                simulatedAttempts = container.simulatedAttempts,
                unauthorized = container.unauthorized,
                auth = container.auth,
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
                MainContent(state, viewModel, camera, container, session, onChangeToken)
            }
        }
    }
}

@Composable
private fun MainContent(
    state: AppUiState,
    viewModel: AppViewModel,
    camera: MapCameraState,
    container: AppContainer,
    session: Int,
    onChangeToken: (String?) -> Unit,
) {
    val world = state.world ?: return
    // Other view models after each sign-in: they must not show the player before.
    val player = "$session-${state.signIns}"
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
            Screen.Login -> LoginContent(state, viewModel, container)
            Screen.Settings -> SettingsContent(container, viewModel, player, onChangeToken)
            is Screen.Passport -> PassportContent(screen, passportViewModel(container, player), viewModel)
            is Screen.PassportCountry -> PassportCountryContent(screen, passportViewModel(container, player), viewModel)
            else -> MapContent(state, viewModel, camera, world)
        }
    }
}

@Composable
private fun LoginContent(state: AppUiState, viewModel: AppViewModel, container: AppContainer) {
    val google = rememberGoogleSignIn(container.config.googleWebClientId, container.apiLogger)
    LoginScreen(
        expired = state.session == SessionState.Expired,
        lastProvider = container.auth?.lastProvider,
        status = state.signIn,
        onGoogle = { viewModel.signInWithGoogle(google) },
    )
}

@Composable
private fun CookingContent(state: AppUiState, viewModel: AppViewModel) {
    // During the fade-out after exiting, the state no longer holds the steps: draw only the background.
    val cooking = state.screen as? Screen.Cooking
    val detail = cooking?.let { state.dishDetail(it.dishId) }
    val code = state.selectedCountry
    if (cooking == null || detail == null || code == null) {
        Background()
        return
    }
    val dish = detail.dish
    val countryName = state.countryName(code)
    val steps = state.readySteps
    if (steps == null) {
        CookingLoading(
            dishName = dish.name,
            countryCode = code,
            countryName = countryName,
            timeMinutes = dish.timeMinutes,
            failed = state.cookingSteps == LoadState.Failed,
            onExit = viewModel::exitCooking,
            onRetry = viewModel::loadSteps,
        )
        return
    }
    Box(Modifier.fillMaxSize()) {
        CookingScreen(
            dish = dish,
            countryCode = code,
            countryName = countryName,
            cookedScore = detail.cookedScore,
            cooked = state.cookedCount(code),
            total = state.dishesTotal(code),
            steps = steps,
            page = cooking.page,
            servings = state.servings,
            pulseLetsCook = !state.leftPrep,
            onExit = viewModel::exitCooking,
            onNext = viewModel::cookNext,
            onPrevious = viewModel::cookPrevious,
            onTakePhoto = viewModel::onTakePhoto,
            onChooseScore = if (viewModel.canChooseScore) viewModel::openScorePicker else null,
            canTakePhoto = !state.scoring,
        )
        state.photo?.let { step ->
            PhotoScreen(
                step = step,
                dishName = dish.name,
                onPhoto = viewModel::onPhotoTaken,
                onUsePhoto = viewModel::sendPhoto,
                onRetake = viewModel::retakePhoto,
                onClose = viewModel::closePhoto,
            )
        }
        state.scorePicker?.let { picker ->
            ScorePickerDialog(
                picker = picker,
                sending = state.scoring,
                onScoreChange = viewModel::chooseScore,
                onSend = viewModel::sendScore,
                onCancel = viewModel::closeScorePicker,
            )
        }
        val result = state.scoreResult
        if (state.showsLowScore && result != null) {
            ScoreLowDialog(
                result = result,
                dishName = dish.name,
                countryName = countryName,
                review = state.reviewRequest,
                onRequestReview = viewModel::requestReview,
                onOk = viewModel::closeScore,
            )
        }
    }
}

@Composable
private fun DishDetailContent(screen: Screen.DishDetail, state: AppUiState, viewModel: AppViewModel) {
    val code = state.selectedCountry
    if (code == null) {
        Background()
        return
    }
    Box(Modifier.fillMaxSize()) {
        DishDetailScreen(
            detail = if (state.dishDetail(screen.dishId) != null) state.dishDetail else state.dishDetail.takeIf { it == LoadState.Failed } ?: LoadState.Loading,
            countryCode = code,
            countryName = state.countryName(code),
            servings = state.servings,
            onServingsChange = viewModel::setServings,
            onBack = viewModel::back,
            backLabel = if (state.dishReturn != null) "Back to passport" else "Back to map",
            onRetry = viewModel::loadDish,
            onUploadImage = viewModel::onUploadImage,
            onStartCooking = viewModel::startCooking,
            modifier = Modifier.background(MikhuyColors.background),
        )
        // Below the 60 dp header.
        state.scoreMessage?.let {
            ScoreMessage(it.score, it.isNewBest, Modifier.align(Alignment.TopCenter).padding(top = 68.dp))
        }
    }
}

@Composable
private fun SettingsContent(
    container: AppContainer,
    appViewModel: AppViewModel,
    player: String,
    onChangeToken: (String?) -> Unit,
) {
    val settings = viewModel(key = "settings-$player") { SettingsViewModel(container.settings, container.deviceStore) }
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
        onSignOut = if (container.auth != null) appViewModel::signOut else null,
        developer = if (container.config.debugTools) {
            DeveloperOptions(
                tokenDescription = container.tokenDescription,
                canClear = container.hasPastedToken,
                onSaveToken = onChangeToken,
                onClearToken = { onChangeToken(null) },
            )
        } else {
            null
        },
    )
}

@Composable
private fun passportViewModel(container: AppContainer, player: String): PassportViewModel =
    viewModel(key = "passport-$player") { PassportViewModel(container.passport, container.passportCountry) }

@Composable
private fun PassportContent(screen: Screen.Passport, passport: PassportViewModel, appViewModel: AppViewModel) {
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
private fun PassportCountryContent(screen: Screen.PassportCountry, passport: PassportViewModel, appViewModel: AppViewModel) {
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
        // No home data: the same retry screen as settings, never country states from another source.
        if (state.home == null && state.homeLoading) LoadingIndicator(Modifier.fillMaxSize())
        else if (state.home == null) LoadFailed(viewModel::refreshHome, Modifier.fillMaxSize())
        else Box(Modifier.fillMaxSize()) {
            // The open panel reloads whenever the map shows again (back from dish detail), so it is current.
            LaunchedEffect(Unit) { viewModel.loadCountryDishes() }
            WorldMapScreen(
                state = state,
                world = world,
                camera = camera,
                onSelectCountry = viewModel::selectCountry,
                onCloseCountry = viewModel::clearSelection,
                onDishClick = viewModel::openDish,
                onRetryDishes = viewModel::loadCountryDishes,
            )
        }
    }
}

@Composable
private fun Background() {
    Box(Modifier.fillMaxSize().background(MikhuyColors.background))
}
