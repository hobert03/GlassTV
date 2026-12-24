@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package blbl.cat3399.aerial.render

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.hardware.display.DisplayManager
import android.opengl.GLES20
import android.os.Build
import android.view.Display
import androidx.media3.common.Effect
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import androidx.media3.common.GlObjectsProvider
import androidx.media3.common.GlTextureInfo
import androidx.media3.exoplayer.ExoPlayer
import blbl.cat3399.aerial.ui.AerialPrefs
import blbl.cat3399.aerial.ui.HdrPeakNitsMode
import java.util.ArrayDeque
import java.util.concurrent.Executor

private const val VERTEX = """
attribute vec4 aFramePosition;
varying vec2 vTexSamplingCoord;
void main() {
  gl_Position = aFramePosition;
  vTexSamplingCoord = aFramePosition.xy * 0.5 + 0.5;
}
"""

/** Reads the display's EDID peak luminance; falls back to 600 nits when missing / invalid. */
object HdrPeakNits {
    private const val FALLBACK = 600

    @Suppress("DEPRECATION")
    fun edidPeakNits(context: Context): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return FALLBACK
        return runCatching {
            val dm = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
            val nits = dm.getDisplay(Display.DEFAULT_DISPLAY)?.hdrCapabilities?.desiredMaxLuminance ?: 0f
            if (nits in 100f..4000f) nits.toInt() else FALLBACK
        }.getOrDefault(FALLBACK)
    }

    fun effectivePeakNits(context: Context): Int = when (AerialPrefs.getHdrPeakNitsMode(context)) {
        HdrPeakNitsMode.MANUAL -> AerialPrefs.getHdrManualPeakNits(context)
        HdrPeakNitsMode.AUTO_EDID -> edidPeakNits(context)
    }
}

/** Single-pass SDR -> HDR (PQ / BT.2020) inverse tone mapping. */
class SdrToHdrEffect(private val peakNits: Int) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        SdrToHdrProgram(peakNits.coerceIn(100, 4000).toFloat())
}

private class SdrToHdrProgram(private val peak: Float) : BaseGlShaderProgram(false, 1) {
    private val program = GlProgram(VERTEX, FRAGMENT).apply {
        setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), 4)
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size = Size(inputWidth, inputHeight)

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            program.setFloatUniform("uPeak", peak)
            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    override fun release() {
        super.release()
        runCatching { program.delete() }
    }

    private companion object {
        // Diffuse white stays at 203 nits; only highlights expand toward peak. Skin hues and shadows are protected.
        const val FRAGMENT = """
precision highp float;
uniform sampler2D uTexSampler;
uniform float uPeak;
varying vec2 vTexSamplingCoord;
vec3 toLinear(vec3 c) { return pow(max(c, vec3(0.0)), vec3(2.2)); }
float pqEncode(float nits) {
  float y = clamp(nits / 10000.0, 0.0, 1.0);
  float m1 = 0.1593017578125; float m2 = 78.84375;
  float c1 = 0.8359375; float c2 = 18.8515625; float c3 = 18.6875;
  float ym = pow(y, m1);
  return pow((c1 + c2 * ym) / (1.0 + c3 * ym), m2);
}
void main() {
  vec3 src = texture2D(uTexSampler, vTexSamplingCoord).rgb;
  vec3 lin = toLinear(src);
  float y = dot(lin, vec3(0.2126, 0.7152, 0.0722));
  // Skin mask from YCbCr chroma box (BT.709).
  float yy = dot(src, vec3(0.2126, 0.7152, 0.0722));
  float cb = (src.b - yy) / 1.8556;
  float cr = (src.r - yy) / 1.5748;
  float skin = step(-0.17, cb) * step(cb, -0.02) * step(0.03, cr) * step(cr, 0.20) * step(0.15, yy);
  float headroom = max(uPeak / 203.0 - 1.0, 0.0);
  float hi = smoothstep(0.55, 1.0, y);
  float boost = 1.0 + headroom * hi * hi;   // dark / mid tones untouched: no grey wash-out
  boost = mix(boost, 1.0 + (boost - 1.0) * 0.25, skin);
  vec3 nitsRgb = lin * 203.0 * boost;
  // Soft shoulder so highlights approach, but never hard-clip at, the panel peak.
  vec3 k = nitsRgb / uPeak;
  nitsRgb = uPeak * (k / (1.0 + max(k - 0.85, 0.0) * 4.0));
  // BT.709 -> BT.2020 primaries.
  vec3 rgb2020 = vec3(
    dot(nitsRgb, vec3(0.6274, 0.3293, 0.0433)),
    dot(nitsRgb, vec3(0.0691, 0.9195, 0.0114)),
    dot(nitsRgb, vec3(0.0164, 0.0880, 0.8956)));
  gl_FragColor = vec4(pqEncode(rgb2020.r), pqEncode(rgb2020.g), pqEncode(rgb2020.b), 1.0);
}
"""
    }
}

/** Restricted 2x motion-weighted frame interpolation (only <= 30 fps sources, scene-cut safe). */
class FrameInterpolationEffect(private val sceneCutThreshold: Float = 0.22f) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        FrameInterpolationProgram(sceneCutThreshold)
}

private class FrameInterpolationProgram(private val cutThreshold: Float) : GlShaderProgram {
    private var inputListener: GlShaderProgram.InputListener = object : GlShaderProgram.InputListener {}
    private var outputListener: GlShaderProgram.OutputListener = object : GlShaderProgram.OutputListener {}
    private var errorExecutor: Executor = Executor { it.run() }
    private var errorListener = GlShaderProgram.ErrorListener { }

    private var program: GlProgram? = null
    private var width = 0
    private var height = 0
    private var prev: GlTextureInfo? = null
    private var cur: GlTextureInfo? = null
    private val pool = ArrayList<GlTextureInfo>()
    private val free = ArrayDeque<GlTextureInfo>()
    private var havePrev = false
    private var prevPts = 0L
    private var pendingReady = false

    override fun setInputListener(inputListener: GlShaderProgram.InputListener) {
        this.inputListener = inputListener
        inputListener.onReadyToAcceptInputFrame()
    }

    override fun setOutputListener(outputListener: GlShaderProgram.OutputListener) {
        this.outputListener = outputListener
    }

    override fun setErrorListener(executor: Executor, errorListener: GlShaderProgram.ErrorListener) {
        this.errorExecutor = executor
        this.errorListener = errorListener
    }

    private fun alloc(provider: GlObjectsProvider): GlTextureInfo =
        provider.createBuffersForTexture(GlUtil.createTexture(width, height, false), width, height)

    private fun ensure(provider: GlObjectsProvider, w: Int, h: Int) {
        if (program == null) {
            program = GlProgram(VERTEX, FRAGMENT).apply {
                setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), 4)
            }
        }
        if (w == width && h == height && prev != null) return
        releaseTextures()
        width = w
        height = h
        prev = alloc(provider)
        cur = alloc(provider)
        repeat(4) { alloc(provider).also { pool.add(it); free.add(it) } }
        havePrev = false
    }

    private fun draw(mode: Float, prevTex: Int, curTex: Int, target: GlTextureInfo) {
        val p = program ?: return
        GlUtil.focusFramebufferUsingCurrentContext(target.fboId, width, height)
        GlUtil.clearFocusedBuffers()
        p.use()
        p.setSamplerTexIdUniform("uPrev", prevTex, 0)
        p.setSamplerTexIdUniform("uCur", curTex, 1)
        p.setFloatUniform("uMode", mode)
        p.setFloatUniform("uCut", cutThreshold)
        p.bindAttributesAndUniforms()
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    override fun queueInputFrame(glObjectsProvider: GlObjectsProvider, inputTexture: GlTextureInfo, presentationTimeUs: Long) {
        try {
            ensure(glObjectsProvider, inputTexture.width, inputTexture.height)
            val old = prev
            prev = cur
            cur = old
            val c = cur!!
            draw(0f, inputTexture.texId, inputTexture.texId, c) // own copy of the input frame
            inputListener.onInputFrameProcessed(inputTexture)
            val dt = presentationTimeUs - prevPts
            if (havePrev && dt in 1..60_000L) {
                val mid = free.poll()
                if (mid != null) {
                    draw(1f, prev!!.texId, c.texId, mid)
                    outputListener.onOutputFrameAvailable(mid, prevPts + dt / 2)
                }
            }
            val out = free.poll()
            if (out != null) {
                draw(0f, c.texId, c.texId, out)
                outputListener.onOutputFrameAvailable(out, presentationTimeUs)
            }
            havePrev = true
            prevPts = presentationTimeUs
            if (free.size >= 2) inputListener.onReadyToAcceptInputFrame() else pendingReady = true
        } catch (e: Exception) {
            errorExecutor.execute { errorListener.onError(VideoFrameProcessingException.from(e)) }
        }
    }

    override fun releaseOutputFrame(outputTexture: GlTextureInfo) {
        free.add(outputTexture)
        if (pendingReady && free.size >= 2) {
            pendingReady = false
            inputListener.onReadyToAcceptInputFrame()
        }
    }

    override fun signalEndOfCurrentInputStream() = outputListener.onCurrentOutputStreamEnded()

    override fun flush() {
        havePrev = false
        pendingReady = false
        inputListener.onFlush()
        inputListener.onReadyToAcceptInputFrame()
    }

    private fun releaseTextures() {
        runCatching { prev?.release() }
        runCatching { cur?.release() }
        pool.forEach { runCatching { it.release() } }
        pool.clear()
        free.clear()
        prev = null
        cur = null
    }

    override fun release() {
        releaseTextures()
        runCatching { program?.delete() }
        program = null
    }

    private companion object {
        // mode 0: copy uCur. mode 1: mid-frame; scene cut (grid luma diff) -> previous original frame,
        // otherwise motion-weighted blend (large local motion snaps to the current frame: no ghosting).
        const val FRAGMENT = """
precision highp float;
uniform sampler2D uPrev;
uniform sampler2D uCur;
uniform float uMode;
uniform float uCut;
varying vec2 vTexSamplingCoord;
float luma(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }
void main() {
  vec4 cur = texture2D(uCur, vTexSamplingCoord);
  if (uMode < 0.5) { gl_FragColor = vec4(cur.rgb, 1.0); return; }
  vec4 prev = texture2D(uPrev, vTexSamplingCoord);
  float acc = 0.0;
  for (int i = 0; i < 4; i++) {
    for (int j = 0; j < 4; j++) {
      vec2 p = vec2(0.125 + 0.25 * float(i), 0.125 + 0.25 * float(j));
      acc += abs(luma(texture2D(uPrev, p).rgb) - luma(texture2D(uCur, p).rgb));
    }
  }
  if (acc / 16.0 > uCut) { gl_FragColor = vec4(prev.rgb, 1.0); return; }
  float d = length(cur.rgb - prev.rgb);
  float w = mix(0.5, 1.0, smoothstep(0.10, 0.40, d));
  gl_FragColor = vec4(mix(prev.rgb, cur.rgb, w), 1.0);
}
"""
    }
}

/** Builds the video effect chain from prefs; an empty chain keeps the zero-overhead default path. */
object VideoEffectPlanner {
    private var lastPlayer: ExoPlayer? = null
    private var lastKey = ""

    fun apply(activity: Activity, player: ExoPlayer, frameRate: Float) {
        val sdrToHdr = AerialPrefs.isSdrToHdrEnabled(activity)
        val interp = AerialPrefs.isFrameInterpolationEnabled(activity) &&
            AerialPrefs.isGlassAllowed(activity) && // SoC whitelist or force-unlock
            frameRate > 0f && frameRate <= 30.5f
        val peak = if (sdrToHdr) HdrPeakNits.effectivePeakNits(activity) else 0
        val key = "$sdrToHdr|$interp|$peak"
        if (player === lastPlayer && key == lastKey) return
        lastPlayer = player
        lastKey = key
        val effects = ArrayList<Effect>(2)
        if (interp) effects.add(FrameInterpolationEffect())
        if (sdrToHdr) effects.add(SdrToHdrEffect(peak))
        runCatching { player.setVideoEffects(effects) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            activity.window.colorMode = if (sdrToHdr) ActivityInfo.COLOR_MODE_HDR else ActivityInfo.COLOR_MODE_DEFAULT
        }
    }
}
