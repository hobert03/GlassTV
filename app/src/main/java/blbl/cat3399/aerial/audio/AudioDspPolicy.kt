@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package blbl.cat3399.aerial.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer

/**
 * DSP mutual-exclusion rules for Dolby Atmos HDMI passthrough.
 * Passthrough (bitstream) output cannot be time-stretched or up-mixed, so whenever playback speed != 1.0x
 * or up-mix is enabled the sink must fall back to PCM to avoid pops / silence.
 */
object AudioDspPolicy {
    const val UPMIX_OFF = 0
    const val UPMIX_5_1 = 6
    const val UPMIX_7_1 = 8

    /** Set by the player when speed != 1.0x; read by the renderers factory when a sink is built. */
    @Volatile
    var forcePcm: Boolean = false

    fun upmixLabel(mode: Int): String = when (mode) {
        UPMIX_5_1 -> "5.1"
        UPMIX_7_1 -> "7.1"
        else -> "關閉"
    }

    fun statusText(passthroughPref: Boolean, upmixMode: Int, speed: Float): String = when {
        !passthroughPref && upmixMode == UPMIX_OFF -> "音訊：PCM 輸出"
        !passthroughPref -> "音訊：PCM 輸出 · 升混 ${upmixLabel(upmixMode)}"
        upmixMode != UPMIX_OFF -> "杜比直通已暫停：升混 ${upmixLabel(upmixMode)} 開啟中，已退回 PCM"
        speed != 1.0f -> "杜比直通已暫停：倍速 ${speed}x，已退回 PCM（回到 1.0x 自動恢復）"
        else -> "杜比 HDMI 直通待命（需 HDMI 設備支援 E-AC-3 JOC）"
    }
}

/**
 * Stereo -> 5.1 / 7.1 matrix up-mixer. Channel order follows Android: FL FR FC LFE BL BR (SL SR).
 * - Centre: 0.7071 * (L+R)/2, partially subtracted from the fronts.
 * - LFE: one-pole low-pass (~120 Hz) of the mono sum.
 * - Surrounds: (L-R)/2 delayed 10 ms, back-right phase-inverted; 7.1 side pair uses a 5 ms tap.
 * Zero-allocation hot loop: the delay ring is allocated in [onConfigure]; [queueInput] only reuses the
 * processor's output buffer (grown only when a larger input arrives).
 */
internal class UpmixAudioProcessor(private val targetChannels: Int) : BaseAudioProcessor() {
    private var ring = FloatArray(0)
    private var ringPos = 0
    private var delayBack = 0
    private var delaySide = 0
    private var lfeState = 0f
    private var lfeAlpha = 0.05f
    private var isFloat = false

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val enc = inputAudioFormat.encoding
        if (targetChannels <= 2 || inputAudioFormat.channelCount != 2 ||
            (enc != C.ENCODING_PCM_16BIT && enc != C.ENCODING_PCM_FLOAT)
        ) {
            return AudioFormat.NOT_SET
        }
        isFloat = enc == C.ENCODING_PCM_FLOAT
        val sr = inputAudioFormat.sampleRate
        delayBack = (sr * 10 / 1000).coerceAtLeast(1)
        delaySide = (sr * 5 / 1000).coerceAtLeast(1)
        ring = FloatArray(delayBack + 1)
        ringPos = 0
        lfeState = 0f
        lfeAlpha = (2f * Math.PI.toFloat() * 120f / sr).coerceIn(0.001f, 1f)
        return AudioFormat(sr, targetChannels, enc)
    }

    override fun onFlush() {
        java.util.Arrays.fill(ring, 0f)
        ringPos = 0
        lfeState = 0f
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val bps = if (isFloat) 4 else 2
        val frames = inputBuffer.remaining() / (2 * bps)
        if (frames == 0) return
        val out = replaceOutputBuffer(frames * targetChannels * bps)
        val n = ring.size
        val wide = targetChannels >= 8
        repeat(frames) {
            val l: Float
            val r: Float
            if (isFloat) {
                l = inputBuffer.getFloat(); r = inputBuffer.getFloat()
            } else {
                l = inputBuffer.getShort() / 32768f; r = inputBuffer.getShort() / 32768f
            }
            val mid = (l + r) * 0.5f
            val side = (l - r) * 0.5f
            val c = mid * 0.7071f
            lfeState += lfeAlpha * (mid - lfeState)
            ring[ringPos] = side
            val back = ring[(ringPos - delayBack + n) % n] * 0.7f
            val sideTap = ring[(ringPos - delaySide + n) % n] * 0.7f
            ringPos = (ringPos + 1) % n
            put(out, l - c * 0.5f)
            put(out, r - c * 0.5f)
            put(out, c)
            put(out, lfeState)
            put(out, back)
            put(out, -back)
            if (wide) {
                put(out, sideTap)
                put(out, -sideTap)
            }
        }
        out.flip()
    }

    private fun put(out: ByteBuffer, v: Float) {
        if (isFloat) {
            out.putFloat(v)
        } else {
            val s = (v * 32768f).toInt().coerceIn(-32768, 32767)
            out.putShort(s.toShort())
        }
    }
}
