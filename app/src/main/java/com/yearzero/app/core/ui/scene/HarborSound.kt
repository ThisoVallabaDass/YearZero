package com.yearzero.app.core.ui.scene

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Process
import android.util.Log
import kotlin.concurrent.thread

/**
 * Plays [HarborSynth] while the deck is in view. It asks for no audio focus and gives way on its own:
 * it is silent while the phone is muted or in a call and while another app plays music.
 */
class HarborSound(context: Context) {
    private val manager = context.applicationContext.getSystemService(AudioManager::class.java)
    private val synth = HarborSynth()
    @Volatile private var running = false
    @Volatile private var volume = 0f
    private var worker: Thread? = null

    /** 0..1; 0 fades out and then stops the thread. */
    @Synchronized fun setVolume(next: Float) {
        volume = next.coerceIn(0f, 1f)
        if (volume > 0f && !running) start()
    }

    fun play(sound: DeckSound) { if (running && volume > 0f) synth.play(sound) }

    private fun allowed(): Boolean {
        val m = manager ?: return false
        return m.ringerMode == AudioManager.RINGER_MODE_NORMAL && m.mode == AudioManager.MODE_NORMAL && !m.isMusicActive
    }

    private fun start() {
        running = true
        worker = thread(name = "harbor-sound", isDaemon = true) {
            try {
                Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
                stream()
            } catch (e: RuntimeException) {
                failed = true
                Log.w("HarborSound", "No environmental audio", e)
            } finally {
                synchronized(this@HarborSound) {
                    running = false
                    if (volume > 0f && !failed) start()
                }
            }
        }
    }
    @Volatile private var failed = false

    private fun stream() {
        val smallest = AudioTrack.getMinBufferSize(HarborSynth.RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        if (smallest <= 0) { failed = true; return }
        val track = AudioTrack.Builder()
            // The same kind of sound as the app's cues: it follows the phone's ring and system volume.
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(HarborSynth.RATE).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setBufferSizeInBytes(maxOf(smallest, BLOCK * 4 * 2)).setTransferMode(AudioTrack.MODE_STREAM).build()
        if (track.state != AudioTrack.STATE_INITIALIZED) { failed = true; track.release(); return }
        try {
            track.play()
            val block = ShortArray(BLOCK * 2)
            var check = 0
            var may = allowed()
            while (true) {
                if (check++ % 12 == 0) may = allowed()                 // about twice a second
                synth.volume = if (may) volume * LOUDEST else 0f
                if (volume <= 0f && synth.silent) break
                synth.render(block)
                if (track.write(block, 0, block.size) < 0) { failed = true; break }
            }
            track.stop()
        } finally { track.release() }
    }

    private companion object {
        const val BLOCK = 1024
        const val LOUDEST = .8f
    }
}
