package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.SystemClock
import com.example.R
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

enum class GameSoundEvent {
    BUTTON_CLICK,
    MENU_NAV,
    CORRECT_ANSWER,
    WRONG_ANSWER,
    TIMER_TICK,
    NEW_ROUND,
    ROUND_VICTORY,
    LEVEL_UNLOCK,
    ACHIEVEMENT
}

interface GameSoundPlayer {
    var isEnabled: Boolean
    var volumeScale: Float
    var isMusicEnabled: Boolean
    var musicVolumeScale: Float

    fun play(event: GameSoundEvent)
    fun playTap() = play(GameSoundEvent.BUTTON_CLICK)
    fun playMenuNav() = play(GameSoundEvent.MENU_NAV)
    fun playCorrect() = play(GameSoundEvent.CORRECT_ANSWER)
    fun playWrong() = play(GameSoundEvent.WRONG_ANSWER)
    fun playTick() = play(GameSoundEvent.TIMER_TICK)
    fun playNewRound() = play(GameSoundEvent.NEW_ROUND)
    fun playVictory() = play(GameSoundEvent.ROUND_VICTORY)
    fun playLevelUnlock() = play(GameSoundEvent.LEVEL_UNLOCK)
    fun playAchievement() = play(GameSoundEvent.ACHIEVEMENT)

    fun updateAudioConfig(
        soundEnabled: Boolean,
        soundVolume: Float,
        musicEnabled: Boolean,
        musicVolume: Float
    )

    fun setAppInForeground(inForeground: Boolean)
    fun release()
}

class SoundEffectsEngine(context: Context? = null) : GameSoundPlayer {

    private val appContext: Context? = context?.applicationContext
    private val audioManager: AudioManager? =
        appContext?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val audioExecutor: ExecutorService? = if (appContext != null) {
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "brain-audio-worker").apply { isDaemon = true }
        }
    } else {
        null
    }
    private val isReleased = AtomicBoolean(false)

    @Volatile
    private var soundPool: SoundPool? = null
    private val soundIds = ConcurrentHashMap<GameSoundEvent, Int>()
    private val loadedSoundIds = ConcurrentHashMap.newKeySet<Int>()
    private val activeStreams = ConcurrentHashMap<GameSoundEvent, Int>()
    private val lastPlayedAtMs = ConcurrentHashMap<GameSoundEvent, Long>()

    private var mediaPlayer: MediaPlayer? = null

    @Volatile
    private var inForeground: Boolean = true

    @Volatile
    override var isEnabled: Boolean = true

    @Volatile
    override var volumeScale: Float = 0.85f

    @Volatile
    override var isMusicEnabled: Boolean = true

    @Volatile
    override var musicVolumeScale: Float = 0.45f

    init {
        if (appContext != null) {
            dispatchAudioWork {
                if (!isReleased.get()) {
                    initSoundPool(appContext)
                }
            }
        }
    }

    private fun dispatchAudioWork(block: () -> Unit) {
        val executor = audioExecutor ?: return
        if (isReleased.get() || executor.isShutdown) return
        runCatching {
            executor.execute {
                if (!isReleased.get()) {
                    block()
                }
            }
        }
    }

    private fun initSoundPool(ctx: Context) {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val pool = SoundPool.Builder()
            .setMaxStreams(6)
            .setAudioAttributes(attrs)
            .build()

        pool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                loadedSoundIds.add(sampleId)
            }
        }

        val resourceMap = mapOf(
            GameSoundEvent.BUTTON_CLICK to R.raw.sfx_button_click,
            GameSoundEvent.MENU_NAV to R.raw.sfx_menu_nav,
            GameSoundEvent.CORRECT_ANSWER to R.raw.sfx_correct,
            GameSoundEvent.WRONG_ANSWER to R.raw.sfx_wrong,
            GameSoundEvent.TIMER_TICK to R.raw.sfx_tick,
            GameSoundEvent.NEW_ROUND to R.raw.sfx_new_round,
            GameSoundEvent.ROUND_VICTORY to R.raw.sfx_round_victory,
            GameSoundEvent.LEVEL_UNLOCK to R.raw.sfx_level_unlock,
            GameSoundEvent.ACHIEVEMENT to R.raw.sfx_achievement
        )

        resourceMap.forEach { (event, resId) ->
            if (isReleased.get()) {
                runCatching { pool.release() }
                return
            }
            runCatching {
                val id = pool.load(ctx, resId, 1)
                if (id != 0) soundIds[event] = id
            }
        }

        if (isReleased.get()) {
            runCatching { pool.release() }
        } else {
            soundPool = pool
        }
    }

    private fun canPlayDeviceAudio(): Boolean {
        val am = audioManager ?: return true
        val ringerNormal = am.ringerMode == AudioManager.RINGER_MODE_NORMAL
        val mediaVolumePositive = am.getStreamVolume(AudioManager.STREAM_MUSIC) > 0
        return ringerNormal && mediaVolumePositive
    }

    override fun play(event: GameSoundEvent) {
        if (!isEnabled || isReleased.get()) return
        val pool = soundPool ?: return
        val sampleId = soundIds[event] ?: return
        if (!loadedSoundIds.contains(sampleId)) return
        if (!canPlayDeviceAudio()) return

        val now = runCatching { SystemClock.elapsedRealtime() }.getOrElse { System.currentTimeMillis() }
        val minCooldownMs = when (event) {
            GameSoundEvent.BUTTON_CLICK -> 55L
            GameSoundEvent.MENU_NAV -> 80L
            GameSoundEvent.TIMER_TICK -> 250L
            GameSoundEvent.CORRECT_ANSWER, GameSoundEvent.WRONG_ANSWER -> 150L
            GameSoundEvent.NEW_ROUND, GameSoundEvent.ROUND_VICTORY,
            GameSoundEvent.LEVEL_UNLOCK, GameSoundEvent.ACHIEVEMENT -> 300L
        }
        val prev = lastPlayedAtMs[event] ?: 0L
        if (now - prev < minCooldownMs) return
        lastPlayedAtMs[event] = now

        val scaledVol = (volumeScale.coerceIn(0f, 1f) * eventGain(event)).coerceIn(0f, 1f)
        if (scaledVol <= 0.01f) return

        // Stop previous rapid same-channel sound to avoid muddiness/overlapping
        if (event == GameSoundEvent.BUTTON_CLICK || event == GameSoundEvent.MENU_NAV || event == GameSoundEvent.TIMER_TICK) {
            activeStreams[event]?.let { prevStream ->
                runCatching { pool.stop(prevStream) }
            }
        }

        val priority = when (event) {
            GameSoundEvent.ROUND_VICTORY, GameSoundEvent.ACHIEVEMENT, GameSoundEvent.LEVEL_UNLOCK -> 3
            GameSoundEvent.NEW_ROUND, GameSoundEvent.CORRECT_ANSWER, GameSoundEvent.WRONG_ANSWER -> 2
            GameSoundEvent.BUTTON_CLICK, GameSoundEvent.MENU_NAV, GameSoundEvent.TIMER_TICK -> 1
        }

        runCatching {
            val streamId = pool.play(sampleId, scaledVol, scaledVol, priority, 0, 1.0f)
            if (streamId != 0) {
                activeStreams[event] = streamId
            }
        }
    }

    private fun eventGain(event: GameSoundEvent): Float = when (event) {
        GameSoundEvent.BUTTON_CLICK -> 0.72f
        GameSoundEvent.MENU_NAV -> 0.65f
        GameSoundEvent.TIMER_TICK -> 0.55f
        GameSoundEvent.CORRECT_ANSWER -> 0.88f
        GameSoundEvent.WRONG_ANSWER -> 0.85f
        GameSoundEvent.NEW_ROUND -> 0.90f
        GameSoundEvent.ROUND_VICTORY -> 0.98f
        GameSoundEvent.LEVEL_UNLOCK -> 0.95f
        GameSoundEvent.ACHIEVEMENT -> 0.96f
    }

    override fun updateAudioConfig(
        soundEnabled: Boolean,
        soundVolume: Float,
        musicEnabled: Boolean,
        musicVolume: Float
    ) {
        isEnabled = soundEnabled
        volumeScale = soundVolume.coerceIn(0f, 1f)
        isMusicEnabled = musicEnabled
        musicVolumeScale = musicVolume.coerceIn(0f, 1f)
        dispatchAudioWork { syncMusicPlayback() }
    }

    override fun setAppInForeground(inForeground: Boolean) {
        this.inForeground = inForeground
        dispatchAudioWork { syncMusicPlayback() }
    }

    @Synchronized
    private fun syncMusicPlayback() {
        if (isReleased.get()) return
        val ctx = appContext ?: return
        val shouldPlay = isMusicEnabled &&
            inForeground &&
            musicVolumeScale > 0.01f &&
            canPlayDeviceAudio()

        if (!shouldPlay) {
            runCatching {
                if (mediaPlayer?.isPlaying == true) {
                    mediaPlayer?.pause()
                }
            }
            return
        }

        val effectiveVolume = (musicVolumeScale.coerceIn(0f, 1f) * 0.42f).coerceIn(0f, 1f)
        val player = mediaPlayer ?: runCatching {
            MediaPlayer.create(ctx, R.raw.bgm_brain_ambient)?.apply {
                isLooping = true
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
            }
        }.getOrNull()?.also {
            if (isReleased.get()) {
                runCatching { it.release() }
                return
            }
            mediaPlayer = it
        } ?: return

        runCatching {
            player.setVolume(effectiveVolume, effectiveVolume)
            if (!player.isPlaying) {
                player.start()
            }
        }
    }

    override fun release() {
        if (!isReleased.compareAndSet(false, true)) return
        val executor = audioExecutor
        if (executor != null && !executor.isShutdown) {
            runCatching {
                executor.execute { releaseResourcesInternal() }
            }.onFailure {
                releaseResourcesInternal()
            }
            executor.shutdown()
        } else {
            releaseResourcesInternal()
        }
    }

    @Synchronized
    private fun releaseResourcesInternal() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null

        runCatching {
            soundPool?.release()
        }
        soundPool = null
        soundIds.clear()
        loadedSoundIds.clear()
        activeStreams.clear()
    }
}
