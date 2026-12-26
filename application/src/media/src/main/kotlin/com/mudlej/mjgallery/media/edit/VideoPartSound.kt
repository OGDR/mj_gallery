package com.mudlej.mjgallery.media.edit

import androidx.annotation.OptIn
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import java.nio.ByteBuffer

@OptIn(UnstableApi::class)
internal class VideoPartSound(private val leadUs: Long, private val lengthUs: Long) : BaseAudioProcessor() {
    private var lead = 0L
    private var remaining = 0L
    private var tail = 0L

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (!Util.isEncodingLinearPcm(inputAudioFormat.encoding)) throw UnhandledAudioFormatException(inputAudioFormat)
        return inputAudioFormat
    }

    override fun onFlush() {
        if (inputAudioFormat == AudioFormat.NOT_SET) return
        remaining = Util.durationUsToSampleCount(lengthUs.coerceAtLeast(0), inputAudioFormat.sampleRate)
        lead = Util.durationUsToSampleCount(leadUs.coerceAtLeast(0), inputAudioFormat.sampleRate).coerceAtMost(remaining)
        tail = 0
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (lead > 0) {
            val silence = silence(lead)
            lead -= silence
            remaining -= silence
            return
        }
        val frame = inputAudioFormat.bytesPerFrame
        val kept = minOf((inputBuffer.remaining() / frame).toLong(), remaining)
        val end = inputBuffer.limit()
        if (kept > 0) {
            remaining -= kept
            val output = replaceOutputBuffer((kept * frame).toInt())
            inputBuffer.limit(inputBuffer.position() + (kept * frame).toInt())
            output.put(inputBuffer)
            inputBuffer.limit(end)
            output.flip()
        }
        inputBuffer.position(end)
    }

    private fun silence(frames: Long): Long {
        val count = minOf(frames, SILENCE_FRAMES)
        val bytes = (count * inputAudioFormat.bytesPerFrame).toInt()
        val output = replaceOutputBuffer(bytes)
        repeat(bytes) { output.put(0) }
        output.flip()
        return count
    }

    override fun onQueueEndOfStream() {
        tail = remaining
        remaining = 0
        lead = 0
    }

    override fun getOutput(): ByteBuffer {
        if (tail > 0 && !hasPendingOutput()) tail -= silence(tail)
        return super.getOutput()
    }

    override fun isEnded(): Boolean = tail == 0L && super.isEnded()

    override fun onReset() {
        lead = 0
        remaining = 0
        tail = 0
    }

    private companion object {
        const val SILENCE_FRAMES = 4_096L
    }
}
