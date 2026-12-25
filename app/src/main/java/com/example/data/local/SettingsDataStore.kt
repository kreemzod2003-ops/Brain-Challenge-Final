package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.brainDataStore: DataStore<Preferences> by preferencesDataStore(name = "brain_settings")

data class UserSettings(
    val activePlayerId: String = "",
    val soundEnabled: Boolean = true,
    val soundVolume: Float = 0.85f,
    val musicEnabled: Boolean = true,
    val musicVolume: Float = 0.45f,
    val hapticsEnabled: Boolean = true,
    val timerSeconds: Int = 25,
    val language: AppLanguage = AppLanguage.ARABIC,
    val lastDailyChallengeDate: String = "",
    val dailyChallengeProgressByPlayer: Map<String, String> = emptyMap(),
    val coinWalletsByPlayer: Map<String, String> = emptyMap(),
    val userSignedOut: Boolean = false,
    val pendingEmailLinkAddress: String = ""
)

interface UserSettingsStore {
    val settingsFlow: Flow<UserSettings>
    suspend fun setActivePlayerId(playerId: String)
    suspend fun setSoundEnabled(enabled: Boolean)
    suspend fun setSoundVolume(volume: Float)
    suspend fun setMusicEnabled(enabled: Boolean)
    suspend fun setMusicVolume(volume: Float)
    suspend fun setHapticsEnabled(enabled: Boolean)
    suspend fun setTimerSeconds(seconds: Int)
    suspend fun setLanguage(language: AppLanguage)
    suspend fun setLastDailyChallengeDate(dateIso: String)
    suspend fun setDailyChallengeProgress(playerId: String, encodedProgress: String)
    suspend fun setCoinWallet(playerId: String, encodedWallet: String)
    suspend fun setUserSignedOut(signedOut: Boolean)
    suspend fun setPendingEmailLinkAddress(email: String) {}
}

class SettingsDataStore(private val context: Context) : UserSettingsStore {

    private object Keys {
        val ACTIVE_PLAYER_ID = stringPreferencesKey("active_player_id")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val SOUND_VOLUME = floatPreferencesKey("sound_volume")
        val MUSIC_ENABLED = booleanPreferencesKey("music_enabled")
        val MUSIC_VOLUME = floatPreferencesKey("music_volume")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val TIMER_SECONDS = intPreferencesKey("timer_seconds")
        val LANGUAGE_CODE = stringPreferencesKey("app_language")
        val DAILY_CHALLENGE_DATE = stringPreferencesKey("daily_challenge_date")
        val USER_SIGNED_OUT = booleanPreferencesKey("user_signed_out")
        val PENDING_EMAIL_LINK_ADDRESS = stringPreferencesKey("pending_email_link_address")
        const val DAILY_PROGRESS_PREFIX = "daily_progress_"
        const val COIN_WALLET_PREFIX = "coin_wallet_"

        fun dailyProgressKey(playerId: String): Preferences.Key<String> {
            val safeId = playerId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            return stringPreferencesKey("$DAILY_PROGRESS_PREFIX$safeId")
        }

        fun coinWalletKey(playerId: String): Preferences.Key<String> {
            val safeId = playerId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            return stringPreferencesKey("$COIN_WALLET_PREFIX$safeId")
        }
    }

    override val settingsFlow: Flow<UserSettings> = context.brainDataStore.data.map { prefs ->
        val progressMap = buildMap<String, String> {
            prefs.asMap().forEach { (key, value) ->
                if (key.name.startsWith(Keys.DAILY_PROGRESS_PREFIX) && value is String && value.isNotBlank()) {
                    put(key.name.removePrefix(Keys.DAILY_PROGRESS_PREFIX), value)
                }
            }
        }
        val coinWalletsMap = buildMap<String, String> {
            prefs.asMap().forEach { (key, value) ->
                if (key.name.startsWith(Keys.COIN_WALLET_PREFIX) && value is String && value.isNotBlank()) {
                    put(key.name.removePrefix(Keys.COIN_WALLET_PREFIX), value)
                }
            }
        }
        UserSettings(
            activePlayerId = prefs[Keys.ACTIVE_PLAYER_ID] ?: "",
            soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true,
            soundVolume = (prefs[Keys.SOUND_VOLUME] ?: 0.85f).coerceIn(0f, 1f),
            musicEnabled = prefs[Keys.MUSIC_ENABLED] ?: true,
            musicVolume = (prefs[Keys.MUSIC_VOLUME] ?: 0.45f).coerceIn(0f, 1f),
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            timerSeconds = (prefs[Keys.TIMER_SECONDS] ?: 25).coerceIn(15, 45),
            language = AppLanguage.fromCode(prefs[Keys.LANGUAGE_CODE]),
            lastDailyChallengeDate = prefs[Keys.DAILY_CHALLENGE_DATE] ?: "",
            dailyChallengeProgressByPlayer = progressMap,
            coinWalletsByPlayer = coinWalletsMap,
            userSignedOut = prefs[Keys.USER_SIGNED_OUT] ?: false,
            pendingEmailLinkAddress = prefs[Keys.PENDING_EMAIL_LINK_ADDRESS] ?: ""
        )
    }

    override suspend fun setActivePlayerId(playerId: String) {
        context.brainDataStore.edit { it[Keys.ACTIVE_PLAYER_ID] = playerId }
    }

    override suspend fun setSoundEnabled(enabled: Boolean) {
        context.brainDataStore.edit { it[Keys.SOUND_ENABLED] = enabled }
    }

    override suspend fun setSoundVolume(volume: Float) {
        context.brainDataStore.edit { it[Keys.SOUND_VOLUME] = volume.coerceIn(0f, 1f) }
    }

    override suspend fun setMusicEnabled(enabled: Boolean) {
        context.brainDataStore.edit { it[Keys.MUSIC_ENABLED] = enabled }
    }

    override suspend fun setMusicVolume(volume: Float) {
        context.brainDataStore.edit { it[Keys.MUSIC_VOLUME] = volume.coerceIn(0f, 1f) }
    }

    override suspend fun setHapticsEnabled(enabled: Boolean) {
        context.brainDataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    override suspend fun setTimerSeconds(seconds: Int) {
        context.brainDataStore.edit { it[Keys.TIMER_SECONDS] = seconds.coerceIn(15, 45) }
    }

    override suspend fun setLanguage(language: AppLanguage) {
        context.brainDataStore.edit { it[Keys.LANGUAGE_CODE] = language.code }
    }

    override suspend fun setLastDailyChallengeDate(dateIso: String) {
        context.brainDataStore.edit { it[Keys.DAILY_CHALLENGE_DATE] = dateIso }
    }

    override suspend fun setDailyChallengeProgress(playerId: String, encodedProgress: String) {
        val key = Keys.dailyProgressKey(playerId)
        context.brainDataStore.edit { prefs ->
            if (encodedProgress.isBlank()) {
                prefs.remove(key)
            } else {
                prefs[key] = encodedProgress
            }
        }
    }

    override suspend fun setCoinWallet(playerId: String, encodedWallet: String) {
        val key = Keys.coinWalletKey(playerId)
        context.brainDataStore.edit { prefs ->
            if (encodedWallet.isBlank()) {
                prefs.remove(key)
            } else {
                prefs[key] = encodedWallet
            }
        }
    }

    override suspend fun setUserSignedOut(signedOut: Boolean) {
        context.brainDataStore.edit { it[Keys.USER_SIGNED_OUT] = signedOut }
    }

    override suspend fun setPendingEmailLinkAddress(email: String) {
        context.brainDataStore.edit { prefs ->
            val clean = email.trim().lowercase(java.util.Locale.US)
            if (clean.isBlank()) {
                prefs.remove(Keys.PENDING_EMAIL_LINK_ADDRESS)
            } else {
                prefs[Keys.PENDING_EMAIL_LINK_ADDRESS] = clean
            }
        }
    }
}
