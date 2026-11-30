package com.pocketreo.app.core

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.pocketreo.app.R

enum class Sound(val res: Int) {
    PetMessage(R.raw.pet_message), PetSent(R.raw.pet_sent), PetPair(R.raw.pet_pair), PetWin(R.raw.pet_win),
    PetLose(R.raw.pet_lose), PetTap(R.raw.pet_tap), PetWake(R.raw.pet_wake), PetPat(R.raw.pet_pat), PetLow(R.raw.pet_low),
    Tap(R.raw.ui_tap), Toggle(R.raw.ui_toggle), Whoosh(R.raw.ui_whoosh), Pop(R.raw.ui_pop), Heart(R.raw.ui_heart),
    Success(R.raw.ui_success), Error(R.raw.ui_error), Sparkle(R.raw.ui_sparkle), Fanfare(R.raw.ui_fanfare), Connect(R.raw.ui_connect),
    SheetOpen(R.raw.ui_sheet_open), SheetClose(R.raw.ui_sheet_close), ToggleOn(R.raw.ui_toggle_on), ToggleOff(R.raw.ui_toggle_off),
    Swipe(R.raw.ui_swipe), Receive(R.raw.ui_receive), Refresh(R.raw.ui_refresh), Tick(R.raw.ui_tick), Magic(R.raw.ui_magic),
    Love(R.raw.ui_love), NfcReady(R.raw.nfc_ready), NfcSuccess(R.raw.nfc_success), PetGiggle(R.raw.pet_giggle),
    PetPat2(R.raw.pet_pat2), PetPat3(R.raw.pet_pat3),
}

enum class Haptic { Tick, Click, Heavy, Success, Error, Heartbeat }

/** Sound effects (SoundPool, low latency) and haptics. Both respect the user's in-app switches. */
class Sfx(ctx: Context) {
    private val pool = SoundPool.Builder().setMaxStreams(6).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    ).build()
    private val ids = Sound.entries.associateWith { pool.load(ctx, it.res, 1) }
    private val vib: Vibrator? = if (Build.VERSION.SDK_INT >= 31) (ctx.getSystemService(VibratorManager::class.java))?.defaultVibrator
        else @Suppress("DEPRECATION") ctx.getSystemService(Vibrator::class.java)
    var soundOn = true
    /** Soft taps on every button are off by default (many people find them annoying). */
    var tapsOn = false
    var hapticsOn = true

    fun play(s: Sound, volume: Float = 0.8f, rate: Float = 1f) {
        if (!soundOn) return
        if (!tapsOn && (s == Sound.Tap || s == Sound.Tick || s == Sound.Swipe)) return
        ids[s]?.let { pool.play(it, volume, volume, 1, 0, rate) }
    }

    fun buzz(h: Haptic) {
        val v = vib ?: return
        if (!hapticsOn || !v.hasVibrator()) return
        val e = when (h) {
            Haptic.Tick -> if (Build.VERSION.SDK_INT >= 29) VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK) else VibrationEffect.createOneShot(8, 60)
            Haptic.Click -> if (Build.VERSION.SDK_INT >= 29) VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK) else VibrationEffect.createOneShot(15, 120)
            Haptic.Heavy -> if (Build.VERSION.SDK_INT >= 29) VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK) else VibrationEffect.createOneShot(30, 200)
            Haptic.Success -> VibrationEffect.createWaveform(longArrayOf(0, 18, 70, 28), intArrayOf(0, 140, 0, 220), -1)
            Haptic.Error -> VibrationEffect.createWaveform(longArrayOf(0, 40, 60, 40), intArrayOf(0, 200, 0, 200), -1)
            Haptic.Heartbeat -> VibrationEffect.createWaveform(longArrayOf(0, 22, 110, 34), intArrayOf(0, 170, 0, 255), -1)
        }
        runCatching { v.vibrate(e) }
    }

    fun both(s: Sound, h: Haptic) { play(s); buzz(h) }
    /** A pat on the pet: one of three chirps, and sometimes a giggle. */
    fun pat() { play(listOf(Sound.PetPat, Sound.PetPat2, Sound.PetPat3, Sound.PetPat, Sound.PetGiggle).random()); buzz(Haptic.Heartbeat) }
    fun release() = pool.release()
}
