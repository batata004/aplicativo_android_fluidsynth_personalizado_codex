package com.fluidsynth_personalizado

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Process
import java.nio.ByteBuffer
import java.nio.ByteOrder

object Motor {
    @Volatile private var rodando = false
    @Volatile private var multiplicadorBuffer = 2
    @Volatile private var audioTrack: AudioTrack? = null
    @Volatile private var framesBuffer = 256
    private var thread: Thread? = null

    fun definirMultiplicadorBuffer(valor: Int) {
        multiplicadorBuffer = valor.coerceIn(1, 4)
        audioTrack?.setBufferSizeInFrames(framesBuffer * multiplicadorBuffer)
    }

    fun iniciar(ctx: Context) {
        if (rodando) return
        rodando = true
        val am = ctx.getSystemService(AudioManager::class.java)
        val taxa = Estado.taxa
        val frames = maxOf(128, am.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)?.toIntOrNull() ?: 256)
        framesBuffer = frames
        val bytes = frames * 2 * 4
        val minimo = AudioTrack.getMinBufferSize(taxa, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setSampleRate(taxa)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build()
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .setBufferSizeInBytes(maxOf(minimo, bytes * 4))
            .build()
        audioTrack = track
        track.setBufferSizeInFrames(frames * multiplicadorBuffer)

        thread = Thread {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            val buf = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder())
            track.play()
            while (rodando) {
                Native.renderizar(buf, frames)
                buf.position(0)
                track.write(buf, bytes, AudioTrack.WRITE_BLOCKING)
            }
            track.stop()
            track.release()
            audioTrack = null
        }.also { it.start() }
    }

    fun parar() {
        rodando = false
        thread?.join(500)
        thread = null
        // silencia notas penduradas (CC 120 = All Sound Off em cada canal)
        for (c in 0 until 16) Native.midi(byteArrayOf((0xB0 or c).toByte(), 120, 0), 0, 3)
    }
}
