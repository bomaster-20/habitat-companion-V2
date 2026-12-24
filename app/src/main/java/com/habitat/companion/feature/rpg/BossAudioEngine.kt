package com.habitat.companion.feature.rpg

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import com.habitat.companion.ui.state.BossAudioProfile
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure-Kotlin procedural ambient & SFX audio engine for the Boss Pit.
 * - Zero audio assets, zero exclusive audio focus requests, zero network calls.
 * - Strict pit-only lifecycle: call start() when entering Boss Pit, stopAndRelease() on leave / ON_PAUSE / ON_STOP.
 * - Respects device Silent/Vibrate mode via AudioManager.ringerMode.
 * - Gain strictly capped at <= 0.32f; full try/catch silent fallback on any hardware failure.
 */
class BossAudioEngine(context: Context) {

    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val sampleRate = 22050
    private val chunkSamples = 1024

    @Volatile
    private var running = false
    @Volatile
    private var activeProfile: BossAudioProfile = BossAudioProfile.COSMIC_MONOLITH
    @Volatile
    private var targetGain: Float = 0.22f
    @Volatile
    private var currentGain: Float = 0f
    @Volatile
    private var enraged: Boolean = false
    @Volatile
    private var fadingOut: Boolean = false

    @Volatile
    private var creakEnv: Float = 0f
    @Volatile
    private var sealEnv: Float = 0f
    @Volatile
    private var riteEnv: Float = 0f
    @Volatile
    private var parryEnv: Float = 0f

    private var workerThread: Thread? = null

    fun setProfile(profile: BossAudioProfile) {
        activeProfile = profile
    }

    fun setGain(gain: Float) {
        targetGain = gain.coerceIn(0f, 0.32f)
    }

    fun setEnraged(isEnraged: Boolean) {
        enraged = isEnraged
    }

    fun triggerCreak() {
        creakEnv = 1f
    }

    fun triggerSealBreak() {
        sealEnv = 1f
    }

    fun triggerRiteArm() {
        riteEnv = 1f
    }

    fun triggerParryDeflect() {
        parryEnv = 1f
    }

    private fun isRingerSilentOrVibrate(): Boolean {
        return try {
            val mode = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
            mode != AudioManager.RINGER_MODE_NORMAL
        } catch (_: Throwable) {
            false
        }
    }

    fun start(profile: BossAudioProfile, gain: Float, isEnraged: Boolean) {
        activeProfile = profile
        targetGain = gain.coerceIn(0f, 0.32f)
        enraged = isEnraged
        fadingOut = false
        if (running || isRingerSilentOrVibrate() || targetGain <= 0.005f) return
        running = true
        workerThread = Thread({ renderLoop() }, "BossAudioEngine").apply {
            isDaemon = true
            start()
        }
    }

    fun stopAndRelease() {
        fadingOut = true
        running = false
        workerThread = null
    }

    private fun renderLoop() {
        var track: AudioTrack? = null
        try {
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(chunkSamples * 4)

            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(minBuf)
                .build()

            track.play()

            val buffer = ShortArray(chunkSamples)
            val rng = Random(42L)
            var phase1 = 0.0
            var phase2 = 0.0
            var phaseSfx = 0.0
            var lfoPhase = 0.0
            var lowpass = 0f
            val fadeInStep = 1f / (sampleRate * 0.8f) // 800ms fade in
            val fadeOutStep = 1f / (sampleRate * 0.4f) // 400ms fade out

            while (running || currentGain > 0.001f) {
                if (isRingerSilentOrVibrate()) break
                val profile = activeProfile
                val baseFreq = profile.baseFreqHz.toDouble() * (if (enraged) 1.18 else 1.0)
                val secondRatio = when (profile) {
                    BossAudioProfile.ABYSSAL_LEVIATHAN -> 1.50
                    BossAudioProfile.COLOSSUS_IRON -> 1.25
                    BossAudioProfile.BEAST_CHITIN -> 1.82
                    BossAudioProfile.COSMIC_MONOLITH -> 1.33
                    BossAudioProfile.HORROR_WRAITH -> 1.414
                }

                for (i in 0 until chunkSamples) {
                    val goal = if (running && !fadingOut) targetGain else 0f
                    if (currentGain < goal) {
                        currentGain = (currentGain + fadeInStep).coerceAtMost(goal)
                    } else if (currentGain > goal) {
                        currentGain = (currentGain - fadeOutStep).coerceAtLeast(goal)
                    }

                    val lfo = 0.5 + 0.5 * sin(lfoPhase)
                    lfoPhase += (2.0 * PI * (if (enraged) 0.36 else 0.16)) / sampleRate

                    val drone1 = sin(phase1) * 0.42
                    val drone2 = sin(phase2) * (0.20 + lfo * 0.14)
                    val white = (rng.nextFloat() * 2f - 1f) * 0.12f
                    lowpass += 0.06f * (white - lowpass)
                    val texture = when (profile) {
                        BossAudioProfile.ABYSSAL_LEVIATHAN -> lowpass * 1.4f
                        BossAudioProfile.COLOSSUS_IRON -> lowpass * 0.9f
                        BossAudioProfile.BEAST_CHITIN -> white * 0.45f
                        BossAudioProfile.COSMIC_MONOLITH -> lowpass * 0.6f
                        BossAudioProfile.HORROR_WRAITH -> (white * 0.3f + lowpass * 0.8f)
                    }

                    var sfx = 0.0
                    if (creakEnv > 0.002f) {
                        val creakFreq = 160.0 + (1f - creakEnv) * 140.0 + sin(lfoPhase * 28.0) * 35.0
                        sfx += sin(phaseSfx * (creakFreq / 220.0)) * creakEnv * 0.48
                        creakEnv *= 0.9993f
                    }
                    if (sealEnv > 0.002f) {
                        sfx += sin(phaseSfx * 0.42) * exp(-(1f - sealEnv) * 4.0) * sealEnv * 0.65
                        sealEnv *= 0.9994f
                    }
                    if (riteEnv > 0.002f) {
                        sfx += (sin(phaseSfx * 1.5) * 0.5 + sin(phaseSfx * 2.0) * 0.3) * riteEnv * 0.45
                        riteEnv *= 0.9992f
                    }
                    if (parryEnv > 0.002f) {
                        sfx += sin(phaseSfx * 3.1) * parryEnv * 0.42
                        parryEnv *= 0.9988f
                    }

                    val mixed = (drone1 + drone2 + texture + sfx) * currentGain.toDouble()
                    buffer[i] = (mixed.coerceIn(-0.98, 0.98) * Short.MAX_VALUE).toInt().toShort()

                    phase1 += (2.0 * PI * baseFreq) / sampleRate
                    phase2 += (2.0 * PI * baseFreq * secondRatio) / sampleRate
                    phaseSfx += (2.0 * PI * 220.0) / sampleRate
                    if (phase1 > 2.0 * PI) phase1 -= 2.0 * PI
                    if (phase2 > 2.0 * PI) phase2 -= 2.0 * PI
                    if (phaseSfx > 2.0 * PI * 100.0) phaseSfx -= 2.0 * PI * 100.0
                }
                track.write(buffer, 0, chunkSamples)
            }
        } catch (_: Throwable) {
            // Silent graceful fallback if device lacks AudioTrack output
        } finally {
            try {
                track?.stop()
                track?.release()
            } catch (_: Throwable) {
                // Ignore release errors
            }
        }
    }
}
