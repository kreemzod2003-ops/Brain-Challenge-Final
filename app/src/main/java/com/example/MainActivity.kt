package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.audio.HapticFeedbackEngine
import com.example.audio.SoundEffectsEngine
import com.example.data.GameRepository
import com.example.data.RoundPlayMode
import com.example.data.local.BrainDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.remote.EmailLinkAuthHelper
import com.example.data.remote.EmailLinkVerifyResult
import com.example.data.remote.FirestoreSyncRepository
import com.example.data.remote.attemptAutoSignIn
import com.example.data.remote.signOutFromGoogle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import com.example.ui.GameViewModel
import com.example.ui.components.BrainBottomBar
import com.example.ui.components.FirstTimeProfileSetupDialog
import com.example.ui.components.LocalGameHaptics
import com.example.ui.components.LocalGameSound
import com.example.ui.components.ObsidianBackdrop
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DailyChallengeScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LeaderboardScreen
import com.example.ui.screens.MissionsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.QuizScreen
import com.example.ui.screens.ResultsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ShopScreen
import com.example.ui.screens.StatisticsScreen
import com.example.ui.localization.LocalAppStrings
import com.example.ui.theme.BrainChallengeTheme
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.EmberOrange
import com.example.ui.theme.MistSilver
import com.example.ui.theme.MoltenGold
import com.example.ui.theme.StarlightWhite
import com.example.model.AchievementEvaluator
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

object BrainRoutes {
    const val AUTH = "auth"
    const val HOME = "home"
    const val DAILY_CHALLENGE = "daily_challenge"
    const val SHOP = "shop"
    const val MISSIONS = "missions"
    const val LEADERBOARD = "leaderboard"
    const val QUIZ = "quiz"
    const val RESULTS = "results"
    const val STATISTICS = "statistics"
    const val PROFILE = "profile"
    const val SETTINGS = "settings"
}

class MainActivity : ComponentActivity() {
    private val incomingEmailLink = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        incomingEmailLink.value = EmailLinkAuthHelper.extractSignInEmailLink(intent)
        enableEdgeToEdge()
        setContent {
            BrainChallengeApp(
                incomingEmailLinkFlow = incomingEmailLink,
                onConsumeIncomingEmailLink = { incomingEmailLink.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        EmailLinkAuthHelper.extractSignInEmailLink(intent)?.let { link ->
            incomingEmailLink.value = link
        }
    }
}

@Composable
fun BrainChallengeApp(
    incomingEmailLinkFlow: StateFlow<String?> = MutableStateFlow(null),
    onConsumeIncomingEmailLink: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val gameViewModel: GameViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = BrainDatabase.getInstance(app)
                val settings = SettingsDataStore(app)
                val firestore = FirebaseFirestore.getInstance(
                    app.getString(R.string.firestore_database_id)
                )
                val cloudSync = FirestoreSyncRepository(firestore, Firebase.auth)
                val repository = GameRepository(
                    dao = db.brainDao(),
                    settingsStore = settings,
                    cloudSync = cloudSync,
                    coinDao = db.coinDao(),
                    shopDao = db.shopDao(),
                    missionDao = db.missionDao(),
                    playerStatsDao = db.playerStatsDao()
                )
                val soundEngine = SoundEffectsEngine(app)
                val hapticEngine = HapticFeedbackEngine(app)
                GameViewModel(repository, soundEngine, hapticEngine)
            }
        }
    )

    val overview by gameViewModel.overviewState.collectAsStateWithLifecycle()
    val quizState by gameViewModel.quizState.collectAsStateWithLifecycle()
    val leaderboardState by gameViewModel.leaderboardState.collectAsStateWithLifecycle()
    val selectedPeriod by gameViewModel.selectedLeaderboardPeriod.collectAsStateWithLifecycle()
    val pendingGuestTransfer by gameViewModel.pendingGuestTransfer.collectAsStateWithLifecycle()
    val guestTransferResult by gameViewModel.guestTransferResult.collectAsStateWithLifecycle()
    val streakClaimCelebration by gameViewModel.streakClaimCelebration.collectAsStateWithLifecycle()
    val achievementClaimCelebration by gameViewModel.achievementClaimCelebration.collectAsStateWithLifecycle()
    val missionClaimCelebration by gameViewModel.missionClaimCelebration.collectAsStateWithLifecycle()
    val shopFeedback by gameViewModel.shopFeedback.collectAsStateWithLifecycle()
    val isNameChanging by gameViewModel.isNameChanging.collectAsStateWithLifecycle()
    val nameChangeResult by gameViewModel.nameChangeResult.collectAsStateWithLifecycle()
    val isProfileSetupSubmitting by gameViewModel.isProfileSetupSubmitting.collectAsStateWithLifecycle()
    val profileSetupError by gameViewModel.profileSetupError.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var navigateToLeaderboardAfterAuth by remember { mutableStateOf(false) }
    val pendingDeepLink by incomingEmailLinkFlow.collectAsStateWithLifecycle()
    var leaderboardPrefillEmailLink by remember { mutableStateOf<String?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    val currentActiveProfile by rememberUpdatedState(overview.activeProfile)
    DisposableEffect(lifecycleOwner, gameViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    gameViewModel.setAppInForeground(true)
                    val active = currentActiveProfile
                    val fbUser = Firebase.auth.currentUser
                    if (active != null && active.isGoogleAccount && fbUser?.uid == active.playerId && fbUser.isEmailVerified) {
                        gameViewModel.syncGoogleUserIfActive(active.playerId, force = false)
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    gameViewModel.setAppInForeground(false)
                    gameViewModel.pauseQuizTimer()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(overview.isLoading, overview.activeProfile?.playerId, overview.settings.userSignedOut) {
        if (overview.isLoading) return@LaunchedEffect
        val active = overview.activeProfile
        val firebaseUser = Firebase.auth.currentUser
        if (active == null) {
            if (firebaseUser != null && firebaseUser.isEmailVerified) {
                gameViewModel.signInWithGoogleUser(
                    uid = firebaseUser.uid,
                    displayName = firebaseUser.displayName,
                    email = firebaseUser.email,
                    photoUrl = firebaseUser.photoUrl?.toString()
                )
            } else if (!overview.settings.userSignedOut) {
                attemptAutoSignIn(
                    context = context,
                    credentialManager = credentialManager,
                    onAuthSuccess = { user ->
                        gameViewModel.signInWithGoogleUser(
                            uid = user.uid,
                            displayName = user.displayName,
                            email = user.email,
                            photoUrl = user.photoUrl?.toString()
                        )
                    },
                    onUnauthenticated = {
                        // Allow users to play immediately without creating an account
                        gameViewModel.signInAsGuest()
                    },
                    scope = scope
                )
            }
        } else if (active.isGoogleAccount && firebaseUser?.uid == active.playerId && firebaseUser.isEmailVerified) {
            gameViewModel.syncGoogleUserIfActive(active.playerId, force = true)
        }
    }

    LaunchedEffect(pendingDeepLink, overview.isLoading, overview.settings.pendingEmailLinkAddress) {
        val link = pendingDeepLink ?: return@LaunchedEffect
        if (overview.isLoading) return@LaunchedEffect
        val savedEmail = overview.settings.pendingEmailLinkAddress.trim()
        if (savedEmail.isNotBlank()) {
            when (val verify = EmailLinkAuthHelper.verifyEmailLink(savedEmail, link)) {
                is EmailLinkVerifyResult.Success -> {
                    onConsumeIncomingEmailLink()
                    leaderboardPrefillEmailLink = null
                    navigateToLeaderboardAfterAuth = true
                    val user = verify.user
                    gameViewModel.signInWithVerifiedEmailUser(
                        uid = user.uid,
                        displayName = user.displayName,
                        email = user.email
                    )
                }
                is EmailLinkVerifyResult.Error -> {
                    leaderboardPrefillEmailLink = link
                    onConsumeIncomingEmailLink()
                    navigateToLeaderboardAfterAuth = true
                }
            }
        } else {
            leaderboardPrefillEmailLink = link
            onConsumeIncomingEmailLink()
            navigateToLeaderboardAfterAuth = true
        }
    }

    CompositionLocalProvider(
        LocalGameSound provides gameViewModel.soundEngine,
        LocalGameHaptics provides gameViewModel.hapticEngine
    ) {
    BrainChallengeTheme(language = overview.settings.language) {
        if (overview.isLoading) {
            ObsidianBackdrop {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    CircularProgressIndicator(color = EmberOrange)
                }
            }
            return@BrainChallengeTheme
        }

        if (overview.activeProfile == null) {
            AuthScreen(
                existingProfiles = overview.allProfiles,
                hapticsEnabled = overview.settings.hapticsEnabled,
                onGoogleSignInSuccess = { user ->
                    navigateToLeaderboardAfterAuth = true
                    gameViewModel.signInWithGoogleUser(
                        uid = user.uid,
                        displayName = user.displayName,
                        email = user.email,
                        photoUrl = user.photoUrl?.toString()
                    )
                },
                onGuestLogin = { gameViewModel.signInAsGuest() },
                onEmailLogin = { name, email -> gameViewModel.signInWithLocalEmail(name, email) },
                onSelectProfile = { playerId -> gameViewModel.switchProfile(playerId) },
                onToggleLanguage = { gameViewModel.toggleLanguage() }
            )
            return@BrainChallengeTheme
        }

        val navController = rememberNavController()
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = backStackEntry?.destination?.route
        val showBottomBar = currentRoute in setOf(
            BrainRoutes.HOME,
            BrainRoutes.LEADERBOARD,
            BrainRoutes.STATISTICS,
            BrainRoutes.PROFILE,
            BrainRoutes.SETTINGS
        )

        fun navigateTopLevel(route: String) {
            gameViewModel.playMenuNavigation()
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        val strings = LocalAppStrings.current
        LaunchedEffect(guestTransferResult) {
            if (guestTransferResult != null) {
                snackbarHostState.showSnackbar(strings.transferSuccessBanner)
                gameViewModel.clearGuestTransferResult()
            }
        }
        LaunchedEffect(navigateToLeaderboardAfterAuth) {
            if (navigateToLeaderboardAfterAuth) {
                navigateToLeaderboardAfterAuth = false
                navController.navigate(BrainRoutes.LEADERBOARD) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }

        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (showBottomBar) {
                    BrainBottomBar(
                        currentRoute = currentRoute,
                        hapticsEnabled = overview.settings.hapticsEnabled,
                        onNavigate = { route -> navigateTopLevel(route) }
                    )
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = BrainRoutes.HOME
            ) {
                composable(BrainRoutes.HOME) {
                    HomeScreen(
                        overview = overview,
                        bottomPadding = innerPadding,
                        onPlayClick = {
                            gameViewModel.startNewRound {
                                navController.navigate(BrainRoutes.QUIZ)
                            }
                        },
                        onContinueClick = {
                            gameViewModel.continueChallenge {
                                navController.navigate(BrainRoutes.QUIZ)
                            }
                        },
                        onCategoryClick = { category ->
                            gameViewModel.startCategoryRound(category) {
                                navController.navigate(BrainRoutes.QUIZ)
                            }
                        },
                        onDailyChallengeClick = {
                            gameViewModel.playMenuNavigation()
                            navController.navigate(BrainRoutes.DAILY_CHALLENGE)
                        },
                        onShopClick = {
                            gameViewModel.playMenuNavigation()
                            navController.navigate(BrainRoutes.SHOP)
                        },
                        onMissionsClick = {
                            gameViewModel.playMenuNavigation()
                            navController.navigate(BrainRoutes.MISSIONS)
                        },
                        onSettingsClick = {
                            navigateTopLevel(BrainRoutes.SETTINGS)
                        },
                        onToggleLanguage = { gameViewModel.toggleLanguage() }
                    )
                }

                composable(BrainRoutes.MISSIONS) {
                    MissionsScreen(
                        overview = overview,
                        celebration = missionClaimCelebration,
                        onClaimMission = { periodId, missionId ->
                            gameViewModel.claimMissionReward(periodId, missionId)
                        },
                        onConsumeCelebration = { gameViewModel.clearMissionClaimCelebration() },
                        onBack = {
                            gameViewModel.playMenuNavigation()
                            navController.popBackStack()
                        },
                        onToggleLanguage = { gameViewModel.toggleLanguage() }
                    )
                }

                composable(BrainRoutes.SHOP) {
                    ShopScreen(
                        overview = overview,
                        feedbackEvent = shopFeedback,
                        onBuyItem = { itemId -> gameViewModel.purchaseShopItem(itemId) },
                        onToggleEquipItem = { item -> gameViewModel.toggleEquipCosmetic(item) },
                        onConsumeFeedback = { gameViewModel.clearShopFeedback() },
                        onBack = {
                            gameViewModel.playMenuNavigation()
                            navController.popBackStack()
                        },
                        onToggleLanguage = { gameViewModel.toggleLanguage() }
                    )
                }

                composable(BrainRoutes.DAILY_CHALLENGE) {
                    DailyChallengeScreen(
                        overview = overview,
                        onStartChallenge = {
                            gameViewModel.startDailyChallenge {
                                navController.navigate(BrainRoutes.QUIZ) {
                                    popUpTo(BrainRoutes.HOME)
                                }
                            }
                        },
                        onBack = {
                            navController.popBackStack(BrainRoutes.HOME, inclusive = false)
                        },
                        onToggleLanguage = { gameViewModel.toggleLanguage() }
                    )
                }

                composable(BrainRoutes.LEADERBOARD) {
                    val activeProfile = overview.activeProfile
                    val xp = activeProfile?.xp ?: 0
                    val level = maxOf(
                        activeProfile?.level ?: 1,
                        AchievementEvaluator.playerLevelForXp(xp)
                    )
                    LeaderboardScreen(
                        leaderboardState = leaderboardState,
                        selectedPeriod = selectedPeriod,
                        currentProfileName = activeProfile?.displayName ?: "",
                        currentProfilePhotoUrl = activeProfile?.photoUrl,
                        currentProfileLevel = level,
                        currentProfileXp = xp,
                        currentProfileCountryCode = activeProfile?.countryCode,
                        bottomPadding = innerPadding,
                        onSelectPeriod = { gameViewModel.selectLeaderboardPeriod(it) },
                        onRetry = { gameViewModel.retryLeaderboard() },
                        onGoogleSignInSuccess = { user ->
                            gameViewModel.signInWithGoogleUser(
                                uid = user.uid,
                                displayName = user.displayName,
                                email = user.email,
                                photoUrl = user.photoUrl?.toString()
                            )
                        },
                        onEmailLinkVerified = { user ->
                            gameViewModel.signInWithVerifiedEmailUser(
                                uid = user.uid,
                                displayName = user.displayName,
                                email = user.email
                            )
                        },
                        pendingEmailLinkAddress = overview.settings.pendingEmailLinkAddress,
                        incomingEmailSignInLink = leaderboardPrefillEmailLink,
                        onSavePendingEmailLink = { email ->
                            gameViewModel.savePendingEmailLinkAddress(email)
                        },
                        onConsumeIncomingEmailLink = {
                            leaderboardPrefillEmailLink = null
                            onConsumeIncomingEmailLink()
                        },
                        onBack = { navigateTopLevel(BrainRoutes.HOME) },
                        onOpenSettings = { navigateTopLevel(BrainRoutes.SETTINGS) }
                    )
                }

                composable(BrainRoutes.QUIZ) {
                    QuizScreen(
                        quizState = quizState,
                        soundEnabled = overview.settings.soundEnabled,
                        hapticsEnabled = overview.settings.hapticsEnabled,
                        shopInventory = overview.shopInventory,
                        onSelectChoice = { idx -> gameViewModel.selectAnswer(idx) },
                        onUseHint = { gameViewModel.useHint() },
                        onUseRemoveTwo = { gameViewModel.useRemoveTwoAnswers() },
                        onUseExtraTime = { gameViewModel.useExtraTimePowerUp() },
                        onToggleSound = {
                            gameViewModel.setSoundEnabled(!overview.settings.soundEnabled)
                        },
                        onNextQuestion = {
                            gameViewModel.advanceToNextQuestion {
                                navController.navigate(BrainRoutes.RESULTS) {
                                    popUpTo(BrainRoutes.HOME)
                                }
                            }
                        },
                        onExitToHome = {
                            gameViewModel.pauseQuizTimer()
                            gameViewModel.playMenuNavigation()
                            navController.popBackStack(BrainRoutes.HOME, inclusive = false)
                        },
                        onOpenSettings = {
                            gameViewModel.pauseQuizTimer()
                            navigateTopLevel(BrainRoutes.SETTINGS)
                        }
                    )
                }

                composable(BrainRoutes.RESULTS) {
                    ResultsScreen(
                        summary = quizState.completedSummary,
                        nextStandardRound = overview.activeProfile?.currentRoundNumber ?: 1,
                        hapticsEnabled = overview.settings.hapticsEnabled,
                        onPlayNextRound = {
                            val mode = quizState.completedSummary?.playMode
                            if (mode is RoundPlayMode.CategoryFocus) {
                                gameViewModel.startNewRound {
                                    navController.navigate(BrainRoutes.QUIZ) {
                                        popUpTo(BrainRoutes.HOME)
                                    }
                                }
                            } else {
                                gameViewModel.startNewRound {
                                    navController.navigate(BrainRoutes.QUIZ) {
                                        popUpTo(BrainRoutes.HOME)
                                    }
                                }
                            }
                        },
                        onBackHome = {
                            gameViewModel.playMenuNavigation()
                            navController.popBackStack(BrainRoutes.HOME, inclusive = false)
                        },
                        onToggleLanguage = { gameViewModel.toggleLanguage() }
                    )
                }

                composable(BrainRoutes.STATISTICS) {
                    StatisticsScreen(
                        overview = overview,
                        bottomPadding = innerPadding,
                        onBack = { navigateTopLevel(BrainRoutes.HOME) },
                        onToggleLanguage = { gameViewModel.toggleLanguage() }
                    )
                }

                composable(BrainRoutes.PROFILE) {
                    ProfileScreen(
                        overview = overview,
                        bottomPadding = innerPadding,
                        onBack = { navigateTopLevel(BrainRoutes.HOME) },
                        onOpenSettings = { navigateTopLevel(BrainRoutes.SETTINGS) },
                        onOpenShopClick = {
                            gameViewModel.playMenuNavigation()
                            navController.navigate(BrainRoutes.SHOP)
                        },
                        onUpdateDisplayName = { newName -> gameViewModel.updateDisplayName(newName) },
                        onClaimDailyLoginStreak = { gameViewModel.claimDailyLoginStreak() },
                        streakClaimCelebration = streakClaimCelebration,
                        onConsumeStreakClaimCelebration = { gameViewModel.clearStreakClaimCelebration() },
                        isNameChanging = isNameChanging,
                        nameChangeResult = nameChangeResult,
                        onChangeNamePaid = { newName -> gameViewModel.changeDisplayNamePaid(newName) },
                        onClearNameFeedback = { gameViewModel.clearNameChangeResult() },
                        onEquipCosmetic = { slot, id -> gameViewModel.equipCosmeticSlot(slot, id) },
                        onSelectCover = { coverId, customUri -> gameViewModel.updateProfileCover(coverId, customUri) },
                        onSelectCustomAvatar = { customUri -> gameViewModel.updateCustomAvatar(customUri) },
                        onChangeCountry = { code -> gameViewModel.updatePlayerCountry(code) },
                        achievementClaimCelebration = achievementClaimCelebration,
                        onClaimAchievementReward = { achId -> gameViewModel.claimAchievementReward(achId) },
                        onConsumeAchievementClaimCelebration = { gameViewModel.clearAchievementClaimCelebration() }
                    )
                }

                composable(BrainRoutes.SETTINGS) {
                    SettingsScreen(
                        overview = overview,
                        bottomPadding = innerPadding,
                        onSelectLanguage = { gameViewModel.setLanguage(it) },
                        onToggleSound = { gameViewModel.setSoundEnabled(it) },
                        onChangeSoundVolume = { gameViewModel.setSoundVolume(it) },
                        onToggleMusic = { gameViewModel.setMusicEnabled(it) },
                        onChangeMusicVolume = { gameViewModel.setMusicVolume(it) },
                        onToggleHaptics = { gameViewModel.setHapticsEnabled(it) },
                        onSelectTimerSeconds = { gameViewModel.setTimerSeconds(it) },
                        onSwitchProfile = {
                            gameViewModel.playMenuNavigation()
                            navController.navigate(BrainRoutes.AUTH)
                        },
                        onGoogleSignInSuccess = { user ->
                            gameViewModel.signInWithGoogleUser(
                                uid = user.uid,
                                displayName = user.displayName,
                                email = user.email,
                                photoUrl = user.photoUrl?.toString()
                            ) {
                                navigateTopLevel(BrainRoutes.LEADERBOARD)
                            }
                        },
                        onSignOut = {
                            signOutFromGoogle(credentialManager, scope) {
                                gameViewModel.signOut()
                            }
                        },
                        onResetProgress = {
                            gameViewModel.resetProgress()
                        },
                        onBack = { navigateTopLevel(BrainRoutes.HOME) }
                    )
                }

                composable(BrainRoutes.AUTH) {
                    AuthScreen(
                        existingProfiles = overview.allProfiles,
                        hapticsEnabled = overview.settings.hapticsEnabled,
                        onGoogleSignInSuccess = { user ->
                            gameViewModel.signInWithGoogleUser(
                                uid = user.uid,
                                displayName = user.displayName,
                                email = user.email,
                                photoUrl = user.photoUrl?.toString()
                            ) {
                                navigateTopLevel(BrainRoutes.LEADERBOARD)
                            }
                        },
                        onGuestLogin = {
                            gameViewModel.signInAsGuest {
                                navController.popBackStack(BrainRoutes.HOME, inclusive = false)
                            }
                        },
                        onEmailLogin = { name, email ->
                            gameViewModel.signInWithLocalEmail(name, email) {
                                navController.popBackStack(BrainRoutes.HOME, inclusive = false)
                            }
                        },
                        onSelectProfile = { playerId ->
                            gameViewModel.switchProfile(playerId) {
                                navController.popBackStack(BrainRoutes.HOME, inclusive = false)
                            }
                        },
                        onToggleLanguage = { gameViewModel.toggleLanguage() }
                    )
                }
            }
        }

        val transferRequest = pendingGuestTransfer
        if (transferRequest != null) {
            AlertDialog(
                onDismissRequest = { gameViewModel.dismissGuestTransfer() },
                containerColor = ElevatedSlate,
                titleContentColor = StarlightWhite,
                textContentColor = MistSilver,
                title = { Text(strings.transferDialogTitle) },
                text = {
                    Text(
                        strings.transferDialogBody(
                            transferRequest.summary.completedRounds,
                            transferRequest.summary.totalScore,
                            transferRequest.summary.xp,
                            transferRequest.summary.level
                        )
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = { gameViewModel.confirmGuestTransfer() }
                    ) {
                        Text(strings.transferConfirmButton, color = MoltenGold)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { gameViewModel.dismissGuestTransfer() }
                    ) {
                        Text(strings.transferSkipButton, color = StarlightWhite)
                    }
                }
            )
        }
        val activeForSetup = overview.activeProfile
        if (
            transferRequest == null &&
            activeForSetup != null &&
            !activeForSetup.profileSetupCompleted &&
            activeForSetup.countryCode.isNullOrBlank() &&
            activeForSetup.completedRounds == 0
        ) {
            val initialSuggestedName = if (activeForSetup.isGuest) "" else activeForSetup.displayName
            FirstTimeProfileSetupDialog(
                initialName = initialSuggestedName,
                initialCountryCode = activeForSetup.countryCode,
                isSubmitting = isProfileSetupSubmitting,
                errorResult = profileSetupError,
                customError = null,
                onSave = { name, countryCode ->
                    gameViewModel.completeInitialProfileSetup(name, countryCode)
                }
            )
        }
    }
    }
}
