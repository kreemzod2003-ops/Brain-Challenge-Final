package com.example

import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.example.audio.GameHapticEvent
import com.example.audio.GameSoundEvent
import com.example.audio.GameSoundPlayer
import com.example.audio.HapticFeedbackPlayer
import com.example.data.GameRepository
import com.example.data.local.ActiveRoundEntity
import com.example.data.local.AnsweredQuestionEntity
import com.example.data.local.BrainDao
import com.example.data.local.PlayerProfileEntity
import com.example.data.local.RoundHistoryEntity
import com.example.data.local.ShownQuestionEntity
import com.example.data.local.UserSettings
import com.example.data.local.UserSettingsStore
import com.example.model.AppLanguage
import com.example.ui.GameViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AudioHapticsAndIconTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class RecordingSoundPlayer : GameSoundPlayer {
        val playedEvents = mutableListOf<GameSoundEvent>()
        override var isEnabled: Boolean = true
        override var volumeScale: Float = 0.85f
        override var isMusicEnabled: Boolean = true
        override var musicVolumeScale: Float = 0.45f
        var inForeground: Boolean = true

        override fun play(event: GameSoundEvent) {
            if (isEnabled) playedEvents.add(event)
        }

        override fun updateAudioConfig(
            soundEnabled: Boolean,
            soundVolume: Float,
            musicEnabled: Boolean,
            musicVolume: Float
        ) {
            isEnabled = soundEnabled
            volumeScale = soundVolume
            isMusicEnabled = musicEnabled
            musicVolumeScale = musicVolume
        }

        override fun setAppInForeground(inForeground: Boolean) {
            this.inForeground = inForeground
        }

        override fun release() = Unit
    }

    private class RecordingHapticPlayer : HapticFeedbackPlayer {
        val events = mutableListOf<GameHapticEvent>()
        override var isEnabled: Boolean = true

        override fun vibrate(event: GameHapticEvent) {
            if (isEnabled) events.add(event)
        }
    }

    private class InMemorySettingsStore : UserSettingsStore {
        private val flow = MutableStateFlow(UserSettings())
        override val settingsFlow: Flow<UserSettings> = flow
        override suspend fun setActivePlayerId(playerId: String) {
            flow.value = flow.value.copy(activePlayerId = playerId)
        }
        override suspend fun setSoundEnabled(enabled: Boolean) {
            flow.value = flow.value.copy(soundEnabled = enabled)
        }
        override suspend fun setSoundVolume(volume: Float) {
            flow.value = flow.value.copy(soundVolume = volume)
        }
        override suspend fun setMusicEnabled(enabled: Boolean) {
            flow.value = flow.value.copy(musicEnabled = enabled)
        }
        override suspend fun setMusicVolume(volume: Float) {
            flow.value = flow.value.copy(musicVolume = volume)
        }
        override suspend fun setHapticsEnabled(enabled: Boolean) {
            flow.value = flow.value.copy(hapticsEnabled = enabled)
        }
        override suspend fun setTimerSeconds(seconds: Int) {
            flow.value = flow.value.copy(timerSeconds = seconds)
        }
        override suspend fun setLanguage(language: AppLanguage) {
            flow.value = flow.value.copy(language = language)
        }
        override suspend fun setLastDailyChallengeDate(dateIso: String) {
            flow.value = flow.value.copy(lastDailyChallengeDate = dateIso)
        }
        override suspend fun setDailyChallengeProgress(playerId: String, encodedProgress: String) {
            val safeKey = playerId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            val updated = flow.value.dailyChallengeProgressByPlayer.toMutableMap()
            if (encodedProgress.isBlank()) updated.remove(safeKey) else updated[safeKey] = encodedProgress
            flow.value = flow.value.copy(dailyChallengeProgressByPlayer = updated)
        }
        override suspend fun setCoinWallet(playerId: String, encodedWallet: String) {
            val safeKey = playerId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            val updated = flow.value.coinWalletsByPlayer.toMutableMap()
            if (encodedWallet.isBlank()) updated.remove(safeKey) else updated[safeKey] = encodedWallet
            flow.value = flow.value.copy(coinWalletsByPlayer = updated)
        }
        override suspend fun setUserSignedOut(signedOut: Boolean) {
            flow.value = flow.value.copy(userSignedOut = signedOut)
        }
    }

    private class InMemoryDao : BrainDao {
        private val profiles = MutableStateFlow<Map<String, PlayerProfileEntity>>(emptyMap())
        private val shown = MutableStateFlow<List<ShownQuestionEntity>>(emptyList())
        private val answered = MutableStateFlow<List<AnsweredQuestionEntity>>(emptyList())
        private val activeRounds = MutableStateFlow<Map<String, ActiveRoundEntity>>(emptyMap())
        private val history = MutableStateFlow<List<RoundHistoryEntity>>(emptyList())
        private var nextId = 1L

        override fun observeProfile(playerId: String) = profiles.map { it[playerId] }
        override suspend fun getProfile(playerId: String) = profiles.value[playerId]
        override fun observeAllProfiles() = profiles.map { it.values.toList() }
        override suspend fun upsertProfile(profile: PlayerProfileEntity) {
            profiles.value = profiles.value + (profile.playerId to profile)
        }
        override suspend fun countOtherProfilesWithName(normalizedName: String, excludePlayerId: String): Int =
            profiles.value.values.count {
                it.playerId != excludePlayerId && it.displayName.trim().lowercase() == normalizedName.trim().lowercase()
            }
        override fun observeShownQuestionIds(playerId: String) =
            shown.map { list -> list.filter { it.playerId == playerId }.map { it.questionId } }
        override suspend fun getShownQuestionIds(playerId: String) =
            shown.value.filter { it.playerId == playerId }.map { it.questionId }
        override suspend fun insertShownQuestion(entry: ShownQuestionEntity) {
            if (shown.value.none { it.playerId == entry.playerId && it.questionId == entry.questionId }) {
                shown.value = shown.value + entry
            }
        }
        override suspend fun insertShownQuestions(entries: List<ShownQuestionEntity>) {
            entries.forEach { insertShownQuestion(it) }
        }
        override suspend fun clearShownQuestions(playerId: String) {
            shown.value = shown.value.filterNot { it.playerId == playerId }
        }
        override fun observeAnsweredQuestionIds(playerId: String) =
            answered.map { list -> list.filter { it.playerId == playerId }.map { it.questionId } }
        override suspend fun getAnsweredQuestionIds(playerId: String) =
            answered.value.filter { it.playerId == playerId }.map { it.questionId }
        override suspend fun insertAnsweredQuestion(entry: AnsweredQuestionEntity) {
            if (answered.value.none { it.playerId == entry.playerId && it.questionId == entry.questionId }) {
                answered.value = answered.value + entry
            }
        }
        override suspend fun insertAnsweredQuestions(entries: List<AnsweredQuestionEntity>) {
            entries.forEach { insertAnsweredQuestion(it) }
        }
        override suspend fun clearAnsweredQuestions(playerId: String) {
            answered.value = answered.value.filterNot { it.playerId == playerId }
        }
        override fun observeActiveRound(playerId: String) = activeRounds.map { it[playerId] }
        override suspend fun getActiveRound(playerId: String) = activeRounds.value[playerId]
        override suspend fun upsertActiveRound(round: ActiveRoundEntity) {
            activeRounds.value = activeRounds.value + (round.playerId to round)
        }
        override suspend fun clearActiveRound(playerId: String) {
            activeRounds.value = activeRounds.value - playerId
        }
        override fun observeRoundHistory(playerId: String) =
            history.map { list -> list.filter { it.playerId == playerId } }
        override suspend fun getRoundHistory(playerId: String) =
            history.value.filter { it.playerId == playerId }
        override suspend fun insertRoundHistory(history: RoundHistoryEntity) {
            this.history.value = this.history.value + history.copy(id = nextId++)
        }
        override suspend fun clearRoundHistory(playerId: String) {
            history.value = history.value.filterNot { it.playerId == playerId }
        }
    }

    @Test
    fun allRawAudioResourcesAndLauncherIconsExistInPackage() {
        val context: Context = ApplicationProvider.getApplicationContext<Application>()
        val res = context.resources
        val rawNames = listOf(
            "sfx_button_click",
            "sfx_menu_nav",
            "sfx_correct",
            "sfx_wrong",
            "sfx_tick",
            "sfx_new_round",
            "sfx_round_victory",
            "sfx_level_unlock",
            "sfx_achievement",
            "bgm_brain_ambient"
        )
        rawNames.forEach { name ->
            val id = res.getIdentifier(name, "raw", context.packageName)
            assertNotEquals("Missing raw audio resource: $name", 0, id)
            res.openRawResource(id).use { stream ->
                assertTrue("Raw audio $name should not be empty", stream.readBytes().size > 512)
            }
        }

        assertNotEquals(0, res.getIdentifier("ic_launcher", "mipmap", context.packageName))
        assertNotEquals(0, res.getIdentifier("ic_launcher_round", "mipmap", context.packageName))
        assertNotEquals(0, res.getIdentifier("ic_launcher_foreground", "drawable", context.packageName))
        assertNotEquals(0, res.getIdentifier("ic_launcher_background", "drawable", context.packageName))
        assertNotEquals(0, res.getIdentifier("ic_brain_challenge_official_1797529634207", "drawable", context.packageName))

        val vibrateGranted = context.packageManager.checkPermission(
            android.Manifest.permission.VIBRATE,
            context.packageName
        )
        assertEquals(PackageManager.PERMISSION_GRANTED, vibrateGranted)
    }

    @Test
    fun roundGameplayEmitsAllAudioAndHapticEventsAndPersistsSoundSettings() = runTest(testDispatcher) {
        val dao = InMemoryDao()
        val settingsStore = InMemorySettingsStore()
        val repo = GameRepository(dao, settingsStore)
        val soundPlayer = RecordingSoundPlayer()
        val hapticPlayer = RecordingHapticPlayer()
        val vm = GameViewModel(repo, soundPlayer, hapticPlayer, workDispatcher = testDispatcher)

        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.overviewState.collect {}
        }
        runCurrent()

        vm.signInAsGuest()
        runCurrent()

        vm.setSoundEnabled(true)
        vm.setSoundVolume(0.75f)
        vm.setMusicEnabled(true)
        vm.setMusicVolume(0.35f)
        vm.setHapticsEnabled(true)
        runCurrent()

        val savedSettings = settingsStore.settingsFlow.first()
        assertEquals(true, savedSettings.soundEnabled)
        assertEquals(0.75f, savedSettings.soundVolume, 0.001f)
        assertEquals(true, savedSettings.musicEnabled)
        assertEquals(0.35f, savedSettings.musicVolume, 0.001f)
        assertEquals(true, savedSettings.hapticsEnabled)

        var enteredQuiz = false
        vm.startNewRound { enteredQuiz = true }
        runCurrent()
        assertTrue(enteredQuiz)
        assertTrue(GameSoundEvent.BUTTON_CLICK in soundPlayer.playedEvents)
        assertTrue(GameSoundEvent.NEW_ROUND in soundPlayer.playedEvents)
        assertTrue(GameHapticEvent.BUTTON_CLICK in hapticPlayer.events)

        // Question 0 correct -> plays CORRECT_ANSWER + vibrates ANSWER_SELECT & CORRECT_ANSWER
        val q0 = vm.quizState.value.currentQuestion!!
        vm.selectAnswer(q0.correctIndex)
        runCurrent()
        assertTrue(GameSoundEvent.CORRECT_ANSWER in soundPlayer.playedEvents)
        assertTrue(GameHapticEvent.ANSWER_SELECT in hapticPlayer.events)
        assertTrue(GameHapticEvent.CORRECT_ANSWER in hapticPlayer.events)

        // Question 1 wrong -> plays WRONG_ANSWER + vibrates WRONG_ANSWER
        vm.advanceToNextQuestion {}
        runCurrent()
        val q1 = vm.quizState.value.currentQuestion!!
        val wrongIdx = (0..3).first { it != q1.correctIndex }
        vm.selectAnswer(wrongIdx)
        runCurrent()
        assertTrue(GameSoundEvent.WRONG_ANSWER in soundPlayer.playedEvents)
        assertTrue(GameHapticEvent.WRONG_ANSWER in hapticPlayer.events)

        // Complete remaining questions 2..9 to unlock First Spark achievement
        for (i in 2 until 10) {
            vm.advanceToNextQuestion {}
            runCurrent()
            val q = vm.quizState.value.currentQuestion!!
            vm.selectAnswer(q.correctIndex)
            runCurrent()
        }

        var finished = false
        vm.advanceToNextQuestion { finished = true }
        runCurrent()
        assertTrue(finished)
        assertTrue(GameSoundEvent.ROUND_VICTORY in soundPlayer.playedEvents)
        assertTrue(GameHapticEvent.ROUND_VICTORY in hapticPlayer.events)

        // Advance past the 920ms level-up + 820ms achievement celebration delays
        advanceTimeBy(2000L)
        runCurrent()
        assertTrue(GameSoundEvent.LEVEL_UNLOCK in soundPlayer.playedEvents)
        assertTrue(GameHapticEvent.LEVEL_UNLOCK in hapticPlayer.events)
        assertTrue(GameSoundEvent.ACHIEVEMENT in soundPlayer.playedEvents)
        assertTrue(GameHapticEvent.ACHIEVEMENT in hapticPlayer.events)

        collectJob.cancel()
    }
}
