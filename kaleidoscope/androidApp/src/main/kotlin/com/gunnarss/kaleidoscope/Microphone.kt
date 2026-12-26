package com.gunnarss.kaleidoscope

import android.Manifest
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import androidx.annotation.RequiresPermission
import kotlin.concurrent.thread

/** Listens while started. Samples are analyzed as they come in and never stored. */
class Microphone {
    @Volatile
    private var session: Session? = null

    val sound: Sound get() = session?.analyzer?.sound ?: Sound.SILENCE

    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    fun start() {
        if (session == null) session = open()?.let(::Session)
    }

    fun stop() {
        session?.stop()
        session = null
    }

    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    private fun open(): AudioRecord? {
        val minimum = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL, ENCODING)
        val bufferSize = maxOf(minimum, AudioAnalyzer.HOP * 4 * Float.SIZE_BYTES)
        // The other sources may filter out exactly what is needed here: wind noise and music.
        val sources = listOf(MediaRecorder.AudioSource.UNPROCESSED, MediaRecorder.AudioSource.VOICE_RECOGNITION)
        for (source in sources) {
            val record = try {
                AudioRecord(source, SAMPLE_RATE, CHANNEL, ENCODING, bufferSize)
            } catch (e: IllegalArgumentException) {
                Log.w(TAG, "Audio source $source is not supported", e)
                continue
            }
            if (record.state == AudioRecord.STATE_INITIALIZED) return record
            record.release()
        }
        Log.w(TAG, "No usable microphone")
        return null
    }

    private class Session(private val record: AudioRecord) {
        val analyzer = AudioAnalyzer(SAMPLE_RATE)

        @Volatile
        private var running = true

        init {
            thread(name = "microphone") {
                try {
                    record.startRecording()
                    val samples = FloatArray(AudioAnalyzer.HOP)
                    while (running && record.read(samples, 0, samples.size, AudioRecord.READ_BLOCKING) == samples.size) {
                        analyzer.process(samples)
                    }
                } catch (e: IllegalStateException) {
                    Log.w(TAG, "Could not record", e)
                } finally {
                    record.release()
                }
            }
        }

        fun stop() {
            running = false
        }
    }

    private companion object {
        const val TAG = "Microphone"
        const val SAMPLE_RATE = 44_100
        const val CHANNEL = AudioFormat.CHANNEL_IN_MONO
        const val ENCODING = AudioFormat.ENCODING_PCM_FLOAT
    }
}
