package com.example.audio

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

enum class GameHapticEvent {
    BUTTON_CLICK,
    MENU_NAV,
    ANSWER_SELECT,
    CORRECT_ANSWER,
    WRONG_ANSWER,
    ROUND_VICTORY,
    LEVEL_UNLOCK,
    ACHIEVEMENT
}

interface HapticFeedbackPlayer {
    var isEnabled: Boolean
    fun vibrate(event: GameHapticEvent)
    fun vibrateButtonClick() = vibrate(GameHapticEvent.BUTTON_CLICK)
    fun vibrateMenuNav() = vibrate(GameHapticEvent.MENU_NAV)
    fun vibrateAnswerSelect() = vibrate(GameHapticEvent.ANSWER_SELECT)
    fun vibrateCorrect() = vibrate(GameHapticEvent.CORRECT_ANSWER)
    fun vibrateWrong() = vibrate(GameHapticEvent.WRONG_ANSWER)
    fun vibrateRoundVictory() = vibrate(GameHapticEvent.ROUND_VICTORY)
    fun vibrateLevelUnlock() = vibrate(GameHapticEvent.LEVEL_UNLOCK)
    fun vibrateAchievement() = vibrate(GameHapticEvent.ACHIEVEMENT)
}

class HapticFeedbackEngine(context: Context? = null) : HapticFeedbackPlayer {

    private val appContext: Context? = context?.applicationContext
    private val audioManager: AudioManager? =
        appContext?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val vibrator: Vibrator? = runCatching {
        if (appContext == null) {
            null
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()

    @Volatile
    override var isEnabled: Boolean = true

    @Volatile
    private var lastTriggerMs: Long = 0L

    private fun canVibrateDevice(): Boolean {
        val vib = vibrator ?: return false
        if (!vib.hasVibrator()) return false
        val ringer = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
        // Respect full Silent mode; allow in Normal and Vibrate modes
        return ringer != AudioManager.RINGER_MODE_SILENT
    }

    override fun vibrate(event: GameHapticEvent) {
        if (!isEnabled || !canVibrateDevice()) return
        val vib = vibrator ?: return

        val now = runCatching { SystemClock.elapsedRealtime() }.getOrElse { System.currentTimeMillis() }
        if (event == GameHapticEvent.BUTTON_CLICK || event == GameHapticEvent.MENU_NAV) {
            if (now - lastTriggerMs < 40L) return
        }
        lastTriggerMs = now

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = buildEffectOreoPlus(event)
                if (event != GameHapticEvent.BUTTON_CLICK && event != GameHapticEvent.MENU_NAV) {
                    vib.cancel()
                }
                vib.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(legacyDurationMs(event))
            }
        }
    }

    private fun buildEffectOreoPlus(event: GameHapticEvent): VibrationEffect {
        return when (event) {
            GameHapticEvent.BUTTON_CLICK -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
                } else {
                    VibrationEffect.createOneShot(18L, 85)
                }
            }
            GameHapticEvent.MENU_NAV -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
                } else {
                    VibrationEffect.createOneShot(14L, 65)
                }
            }
            GameHapticEvent.ANSWER_SELECT -> VibrationEffect.createOneShot(26L, 120)
            GameHapticEvent.CORRECT_ANSWER -> VibrationEffect.createWaveform(
                longArrayOf(0L, 28L, 45L, 44L),
                intArrayOf(0, 145, 0, 225),
                -1
            )
            GameHapticEvent.WRONG_ANSWER -> VibrationEffect.createWaveform(
                longArrayOf(0L, 75L, 55L, 115L),
                intArrayOf(0, 190, 0, 235),
                -1
            )
            GameHapticEvent.ROUND_VICTORY -> VibrationEffect.createWaveform(
                longArrayOf(0L, 38L, 50L, 42L, 50L, 85L, 65L, 135L),
                intArrayOf(0, 140, 0, 170, 0, 220, 0, 255),
                -1
            )
            GameHapticEvent.LEVEL_UNLOCK -> VibrationEffect.createWaveform(
                longArrayOf(0L, 32L, 45L, 55L, 50L, 115L),
                intArrayOf(0, 135, 0, 190, 0, 245),
                -1
            )
            GameHapticEvent.ACHIEVEMENT -> VibrationEffect.createWaveform(
                longArrayOf(0L, 28L, 40L, 32L, 40L, 44L, 55L, 125L),
                intArrayOf(0, 130, 0, 165, 0, 200, 0, 255),
                -1
            )
        }
    }

    private fun legacyDurationMs(event: GameHapticEvent): Long = when (event) {
        GameHapticEvent.BUTTON_CLICK -> 16L
        GameHapticEvent.MENU_NAV -> 12L
        GameHapticEvent.ANSWER_SELECT -> 25L
        GameHapticEvent.CORRECT_ANSWER -> 55L
        GameHapticEvent.WRONG_ANSWER -> 120L
        GameHapticEvent.ROUND_VICTORY -> 160L
        GameHapticEvent.LEVEL_UNLOCK -> 130L
        GameHapticEvent.ACHIEVEMENT -> 140L
    }
}
