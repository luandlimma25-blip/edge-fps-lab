package com.example.benchmark

import android.opengl.GLES20
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.os.SystemClock
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max

/**
 * Real OpenGL ES 3.0 live GPU renderer supporting:
 * 1) Procedural 3D raymarch fragment load benchmark
 * 2) Multi-layer alpha overdraw / fillrate stress benchmark
 * 3) Dual-texture ping-pong interpolation shader cost benchmark (Linear, Gradient SAD, Edge-Aware)
 */
class LabGlRenderer(
    private val benchmarkType: BenchmarkType,
    private val preset: BenchmarkLoadPreset,
    private val interpolationMode: InterpolationShaderMode = InterpolationShaderMode.LINEAR_BLEND,
    private val onMetricsUpdate: (BenchmarkLiveMetrics) -> Unit,
    private val onCompleted: (BenchmarkLiveMetrics) -> Unit
) : GLSurfaceView.Renderer {

    private var program = 0
    private var glRendererName = "Desconhecido"
    private var viewportWidth = 1
    private var viewportHeight = 1

    private var startTimeMs = 0L
    private var lastFrameNanos = 0L
    private var lastPublishMs = 0L
    private var finished = false

    private val frameTimesMs = ArrayList<Double>(2048)
    private val timeline = ArrayDeque<Float>(80)
    private var drops = 0

    // Uniform handles
    private var uResolution = -1
    private var uTime = -1
    private var uSteps = -1
    private var uMode = -1
    private var uLayerColor = -1
    private var uLayerIndex = -1

    private val quadVertices: FloatBuffer = ByteBuffer
        .allocateDirect(8 * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
            position(0)
        }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        glRendererName = GLES20.glGetString(GLES20.GL_RENDERER) ?: "Desconhecido"
        GLES20.glClearColor(0.035f, 0.047f, 0.063f, 1f)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)

        val fragmentSource = when (benchmarkType) {
            BenchmarkType.GLES_RAYMARCH -> FRAGMENT_RAYMARCH
            BenchmarkType.GLES_OVERDRAW -> FRAGMENT_OVERDRAW
            BenchmarkType.INTERPOLATION_BLEND -> FRAGMENT_INTERPOLATION_SIM
        }

        program = buildProgram(VERTEX_SHADER, fragmentSource)
        if (program == 0) {
            finished = true
            onCompleted(
                BenchmarkLiveMetrics(
                    running = false,
                    glRenderer = glRendererName,
                    error = "Falha ao compilar shader GLSL no driver $glRendererName."
                )
            )
            return
        }

        uResolution = GLES20.glGetUniformLocation(program, "uResolution")
        uTime = GLES20.glGetUniformLocation(program, "uTime")
        uSteps = GLES20.glGetUniformLocation(program, "uSteps")
        uMode = GLES20.glGetUniformLocation(program, "uMode")
        uLayerColor = GLES20.glGetUniformLocation(program, "uLayerColor")
        uLayerIndex = GLES20.glGetUniformLocation(program, "uLayerIndex")

        startTimeMs = SystemClock.elapsedRealtime()
        lastFrameNanos = 0L
        lastPublishMs = startTimeMs
        frameTimesMs.clear()
        timeline.clear()
        drops = 0
        finished = false
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportWidth = max(1, width)
        viewportHeight = max(1, height)
        GLES20.glViewport(0, 0, viewportWidth, viewportHeight)
    }

    override fun onDrawFrame(gl: GL10?) {
        if (finished || program == 0) return

        val nowNanos = System.nanoTime()
        val nowMs = SystemClock.elapsedRealtime()
        val elapsedSec = (nowMs - startTimeMs) / 1000.0

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glUseProgram(program)

        val aPos = GLES20.glGetAttribLocation(program, "aPosition")
        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 0, quadVertices)

        if (uResolution >= 0) GLES20.glUniform2f(uResolution, viewportWidth.toFloat(), viewportHeight.toFloat())
        if (uTime >= 0) GLES20.glUniform1f(uTime, elapsedSec.toFloat())

        when (benchmarkType) {
            BenchmarkType.GLES_RAYMARCH -> {
                GLES20.glDisable(GLES20.GL_BLEND)
                if (uSteps >= 0) GLES20.glUniform1i(uSteps, preset.shaderSteps)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            }
            BenchmarkType.GLES_OVERDRAW -> {
                GLES20.glEnable(GLES20.GL_BLEND)
                GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
                val layers = preset.overdrawLayers
                for (i in 0 until layers) {
                    val phase = (i.toFloat() / layers.toFloat())
                    if (uLayerIndex >= 0) GLES20.glUniform1f(uLayerIndex, phase)
                    if (uLayerColor >= 0) {
                        val r = 0.05f + 0.45f * phase
                        val g = 0.85f * (1f - phase * 0.55f)
                        val b = 0.95f
                        GLES20.glUniform4f(uLayerColor, r, g, b, 0.08f)
                    }
                    GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
                }
                GLES20.glDisable(GLES20.GL_BLEND)
            }
            BenchmarkType.INTERPOLATION_BLEND -> {
                GLES20.glDisable(GLES20.GL_BLEND)
                if (uMode >= 0) GLES20.glUniform1i(uMode, interpolationMode.code)
                if (uSteps >= 0) GLES20.glUniform1i(uSteps, preset.shaderSteps)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            }
        }

        GLES20.glDisableVertexAttribArray(aPos)

        // Force frame completion timing on Mali drivers only mildly with glFlush; measure pacing naturally
        GLES30.glFlush()

        if (lastFrameNanos > 0L) {
            val dtMs = (nowNanos - lastFrameNanos) / 1_000_000.0
            if (dtMs in 0.5..1000.0) {
                frameTimesMs.add(dtMs)
                val instFps = (1000.0 / dtMs).coerceAtMost(240.0)
                if (timeline.size >= 72) timeline.removeFirst()
                timeline.addLast(instFps.toFloat())
                if (dtMs > 18.0) drops++
            }
        }
        lastFrameNanos = nowNanos

        val progress = (elapsedSec / preset.durationSec.toDouble()).toFloat().coerceIn(0f, 1f)
        if (nowMs - lastPublishMs >= 160L || progress >= 1f) {
            lastPublishMs = nowMs
            val snapshot = buildMetrics(elapsedSec, progress, running = progress < 1f)
            if (progress >= 1f) {
                finished = true
                onCompleted(snapshot)
            } else {
                onMetricsUpdate(snapshot)
            }
        }
    }

    private fun buildMetrics(elapsedSec: Double, progress: Float, running: Boolean): BenchmarkLiveMetrics {
        if (frameTimesMs.isEmpty()) {
            return BenchmarkLiveMetrics(running = running, progress = progress, elapsedSec = elapsedSec, glRenderer = glRendererName)
        }
        val avgMs = frameTimesMs.average()
        val avgFps = if (avgMs > 0.0) 1000.0 / avgMs else 0.0
        val sorted = frameTimesMs.sorted()
        val maxMs = sorted.last()
        val p99Ms = sorted[max(0, ((sorted.size - 1) * 0.99).toInt())]
        val minFps = if (maxMs > 0.0) 1000.0 / maxMs else 0.0
        val onePctLow = if (p99Ms > 0.0) 1000.0 / p99Ms else 0.0
        val currentFps = timeline.lastOrNull()?.toDouble() ?: avgFps

        return BenchmarkLiveMetrics(
            running = running,
            progress = progress,
            elapsedSec = elapsedSec,
            currentFps = currentFps,
            avgFps = avgFps,
            minFps = minFps,
            onePercentLowFps = onePctLow,
            avgFrameTimeMs = avgMs,
            p99FrameTimeMs = p99Ms,
            frameDrops = drops,
            framesRendered = frameTimesMs.size,
            fpsTimeline = timeline.toList(),
            glRenderer = glRendererName
        )
    }

    private fun buildProgram(vertexSrc: String, fragmentSrc: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertexSrc)
        if (vs == 0) return 0
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSrc)
        if (fs == 0) {
            GLES20.glDeleteShader(vs)
            return 0
        }
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vs)
        GLES20.glAttachShader(prog, fs)
        GLES20.glLinkProgram(prog)
        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, linkStatus, 0)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        return if (linkStatus[0] == GLES20.GL_TRUE) prog else {
            GLES20.glDeleteProgram(prog)
            0
        }
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        return if (status[0] == GLES20.GL_TRUE) shader else {
            GLES20.glDeleteShader(shader)
            0
        }
    }

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec4 aPosition;
            varying vec2 vUv;
            void main() {
                vUv = aPosition.xy * 0.5 + 0.5;
                gl_Position = aPosition;
            }
        """

        // Real 3D SDF raymarching shader to genuinely stress GPU fragment pipelines
        private const val FRAGMENT_RAYMARCH = """
            precision highp float;
            varying vec2 vUv;
            uniform vec2 uResolution;
            uniform float uTime;
            uniform int uSteps;

            float sdGyroid(vec3 p) {
                return dot(sin(p), cos(p.yzx)) * 0.55;
            }

            float mapScene(vec3 p) {
                float s = length(p - vec3(0.0, 0.0, 3.2)) - 1.15;
                float g = abs(sdGyroid(p * 2.2 + vec3(uTime * 0.7, -uTime * 0.5, uTime * 0.3))) - 0.14;
                return max(s, g);
            }

            void main() {
                vec2 uv = (gl_FragCoord.xy - 0.5 * uResolution) / min(uResolution.x, uResolution.y);
                vec3 ro = vec3(sin(uTime * 0.4) * 0.55, cos(uTime * 0.3) * 0.35, 0.0);
                vec3 rd = normalize(vec3(uv, 1.35));

                float t = 0.0;
                float acc = 0.0;
                vec3 hitCol = vec3(0.03, 0.05, 0.08);
                for (int i = 0; i < 96; i++) {
                    if (i >= uSteps) break;
                    vec3 p = ro + rd * t;
                    float d = mapScene(p);
                    acc += exp(-abs(d) * 9.0) * 0.028;
                    if (d < 0.008) {
                        float light = clamp(dot(normalize(p - vec3(0.0, 0.0, 3.2)), normalize(vec3(0.7, 0.9, -0.5))), 0.1, 1.0);
                        hitCol = mix(vec3(0.0, 0.32, 0.52), vec3(0.0, 0.95, 0.85), light);
                        break;
                    }
                    t += max(d * 0.75, 0.03);
                    if (t > 7.5) break;
                }
                vec3 glow = vec3(0.0, 0.85, 1.0) * acc + vec3(0.45, 0.25, 0.95) * (acc * 0.45);
                vec3 color = hitCol + glow;
                gl_FragColor = vec4(color, 1.0);
            }
        """

        // Multi-layer alpha overdraw fragment shader
        private const val FRAGMENT_OVERDRAW = """
            precision mediump float;
            varying vec2 vUv;
            uniform float uTime;
            uniform vec4 uLayerColor;
            uniform float uLayerIndex;

            void main() {
                vec2 p = vUv * 2.0 - 1.0;
                float angle = uTime * (0.4 + uLayerIndex) + uLayerIndex * 6.2831;
                vec2 rot = vec2(p.x * cos(angle) - p.y * sin(angle), p.x * sin(angle) + p.y * cos(angle));
                float wave = sin(rot.x * 10.0 + uTime * 2.0) * cos(rot.y * 10.0 - uTime * 1.5);
                float mask = smoothstep(-0.35, 0.75, wave);
                float vignette = 1.0 - smoothstep(0.55, 1.4, length(p));
                gl_FragColor = vec4(uLayerColor.rgb * (0.65 + 0.6 * mask), uLayerColor.a * (0.4 + 0.6 * vignette));
            }
        """

        // Experimental GPU interpolation cost shader comparing Linear Blend vs Local SAD Gradient vs Edge-Aware Mix
        private const val FRAGMENT_INTERPOLATION_SIM = """
            precision highp float;
            varying vec2 vUv;
            uniform vec2 uResolution;
            uniform float uTime;
            uniform int uMode;
            uniform int uSteps;

            vec3 synthFrame(vec2 uv, float t) {
                vec2 p = uv * 2.0 - 1.0;
                vec2 c1 = vec2(sin(t * 2.1) * 0.55, cos(t * 1.5) * 0.35);
                vec2 c2 = vec2(cos(t * 1.4) * 0.52, sin(t * 2.3) * 0.40);
                float grid = step(0.92, fract(uv.x * 14.0 + t * 0.45)) + step(0.92, fract(uv.y * 14.0));
                float b1 = smoothstep(0.28, 0.08, length(p - c1));
                float b2 = smoothstep(0.22, 0.06, length(p - c2));
                vec3 bg = vec3(0.04, 0.06, 0.09) + vec3(0.0, 0.14, 0.19) * clamp(grid, 0.0, 1.0);
                return bg + vec3(0.0, 0.90, 1.0) * b1 + vec3(0.0, 0.90, 0.46) * b2;
            }

            float luma(vec3 c) { return dot(c, vec3(0.299, 0.587, 0.114)); }

            void main() {
                vec2 texel = 1.0 / max(uResolution, vec2(1.0));
                float tA = uTime;
                float tB = uTime + 0.033;
                vec3 colA = synthFrame(vUv, tA);
                vec3 colB = synthFrame(vUv, tB);
                vec3 outCol = mix(colA, colB, 0.5);

                if (uMode == 1) {
                    // Simulated local 3x3 block SAD search along cardinal directions
                    float bestDiff = 10.0;
                    vec2 bestOffset = vec2(0.0);
                    for (int dy = -2; dy <= 2; dy++) {
                        for (int dx = -2; dx <= 2; dx++) {
                            vec2 off = vec2(float(dx), float(dy)) * texel * 6.0;
                            float d = abs(luma(synthFrame(vUv + off, tA)) - luma(synthFrame(vUv - off, tB)));
                            if (d < bestDiff) {
                                bestDiff = d;
                                bestOffset = off;
                            }
                        }
                    }
                    outCol = mix(synthFrame(vUv + bestOffset * 0.5, tA), synthFrame(vUv - bestOffset * 0.5, tB), 0.5);
                } else if (uMode == 2) {
                    // Edge-aware + multi-tap sharpening kernel
                    vec3 acc = vec3(0.0);
                    float edge = abs(luma(synthFrame(vUv + vec2(texel.x * 2.0, 0.0), tA)) - luma(synthFrame(vUv - vec2(texel.x * 2.0, 0.0), tA)));
                    edge += abs(luma(synthFrame(vUv + vec2(0.0, texel.y * 2.0), tB)) - luma(synthFrame(vUv - vec2(0.0, texel.y * 2.0), tB)));
                    for (int i = -2; i <= 2; i++) {
                        float w = 1.0 / (1.0 + abs(float(i)));
                        vec2 shift = vec2(float(i)) * texel * 2.5;
                        acc += mix(synthFrame(vUv + shift, tA), synthFrame(vUv - shift, tB), 0.5) * w;
                    }
                    vec3 blurred = acc / 3.666;
                    vec3 sharp = mix(outCol, outCol + (outCol - blurred) * 1.4, clamp(edge * 3.0, 0.0, 1.0));
                    outCol = sharp;
                }

                // Subtle split comparison indicator line
                float line = smoothstep(0.004, 0.001, abs(vUv.x - 0.5));
                vec3 finalColor = mix(outCol, vec3(0.0, 0.90, 1.0), line * 0.7);
                gl_FragColor = vec4(clamp(finalColor, 0.0, 1.0), 1.0);
            }
        """
    }
}
