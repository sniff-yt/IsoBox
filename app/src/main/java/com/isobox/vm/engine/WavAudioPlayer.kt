package com.isobox.vm.engine

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.RandomAccessFile

/**
 * Streams live 44.1 kHz 16-bit stereo PCM from QEMU's built-in `-audiodev wav`
 * output file straight into Android's [AudioTrack] speaker output.
 *
 * Works inside PRoot Alpine without needing a PulseAudio or ALSA daemon.
 */
class WavAudioPlayer(
    private val onLog: (String) -> Unit = {},
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var track: AudioTrack? = null

    fun start(wavPath: String) {
        stop()
        job = scope.launch {
            val wavFile = File(wavPath)
            var audioTrack: AudioTrack? = null
            var raf: RandomAccessFile? = null
            try {
                // Wait for QEMU to create the WAV file when the guest initializes sound
                while (isActive && (!wavFile.exists() || wavFile.length() <= WAV_HEADER_BYTES)) {
                    delay(200)
                }
                if (!isActive) return@launch

                val minBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_STEREO,
                    AudioFormat.ENCODING_PCM_16BIT,
                ).coerceAtLeast(8192)

                audioTrack = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build(),
                    )
                    .setBufferSizeInBytes(minBuf * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                track = audioTrack
                audioTrack.play()
                onLog("Audio output attached (44.1 kHz stereo PCM)")

                raf = RandomAccessFile(wavFile, "r")
                var offset = WAV_HEADER_BYTES.toLong()
                // Jump near tail if guest already wrote old buffered audio
                val fileLen = raf.length()
                if (fileLen - offset > 65536L) {
                    offset = fileLen - 16384L
                }
                val chunk = ByteArray(4096)
                while (isActive) {
                    val len = raf.length()
                    if (len > offset) {
                        raf.seek(offset)
                        val toRead = minOf(chunk.size.toLong(), len - offset).toInt()
                        val read = raf.read(chunk, 0, toRead)
                        if (read > 0) {
                            audioTrack.write(chunk, 0, read)
                            offset += read
                        }
                    } else {
                        delay(15)
                    }
                }
            } catch (e: Exception) {
                onLog("Audio output stopped: ${e.message ?: e::class.java.simpleName}")
            } finally {
                runCatching { raf?.close() }
                runCatching {
                    audioTrack?.stop()
                    audioTrack?.release()
                }
                track = null
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        runCatching {
            track?.stop()
            track?.release()
        }
        track = null
    }

    companion object {
        const val SAMPLE_RATE = 44100
        const val WAV_HEADER_BYTES = 44
    }
}
