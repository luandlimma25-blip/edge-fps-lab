package com.example.diagnostics

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLES30
import android.os.Build

/**
 * Creates a temporary headless 1x1 EGL Pbuffer surface to query real OpenGL ES
 * renderer, vendor, version, limits, and extensions directly from the GPU driver.
 */
object GlInfoProbe {
    fun probe(): GlCapabilities {
        var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
        var context: EGLContext = EGL14.EGL_NO_CONTEXT
        var surface: EGLSurface = EGL14.EGL_NO_SURFACE
        return try {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (display == EGL14.EGL_NO_DISPLAY) {
                return GlCapabilities(probeError = "EGL_NO_DISPLAY retornado pelo driver.")
            }

            val version = IntArray(2)
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
                return GlCapabilities(probeError = "Falha em eglInitialize (erro 0x${Integer.toHexString(EGL14.eglGetError())}).")
            }
            val eglVer = "${version[0]}.${version[1]}"

            val es3Flag = 0x0040 // EGL_OPENGL_ES3_BIT_KHR
            val configAttribsEs3 = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, es3Flag,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_NONE
            )

            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            var choseEs3 = EGL14.eglChooseConfig(display, configAttribsEs3, 0, configs, 0, 1, numConfigs, 0) && numConfigs[0] > 0

            if (!choseEs3) {
                val configAttribsEs2 = intArrayOf(
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                    EGL14.EGL_RED_SIZE, 8,
                    EGL14.EGL_GREEN_SIZE, 8,
                    EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_NONE
                )
                EGL14.eglChooseConfig(display, configAttribsEs2, 0, configs, 0, 1, numConfigs, 0)
            }

            val config = configs[0] ?: return GlCapabilities(
                eglVersion = eglVer,
                probeError = "Nenhuma EGLConfig compatível encontrada."
            )

            val ctxAttribs = intArrayOf(
                EGL14.EGL_CONTEXT_CLIENT_VERSION, if (choseEs3) 3 else 2,
                EGL14.EGL_NONE
            )
            context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
            if (context == EGL14.EGL_NO_CONTEXT) {
                val fallbackAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
                context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, fallbackAttribs, 0)
                choseEs3 = false
            }

            if (context == EGL14.EGL_NO_CONTEXT) {
                return GlCapabilities(
                    eglVersion = eglVer,
                    probeError = "Falha ao criar EGLContext (0x${Integer.toHexString(EGL14.eglGetError())})."
                )
            }

            val pbufferAttribs = intArrayOf(
                EGL14.EGL_WIDTH, 1,
                EGL14.EGL_HEIGHT, 1,
                EGL14.EGL_NONE
            )
            surface = EGL14.eglCreatePbufferSurface(display, config, pbufferAttribs, 0)
            if (surface == EGL14.EGL_NO_SURFACE) {
                return GlCapabilities(
                    eglVersion = eglVer,
                    probeError = "Falha ao criar EGL Pbuffer surface."
                )
            }

            if (!EGL14.eglMakeCurrent(display, surface, surface, context)) {
                return GlCapabilities(
                    eglVersion = eglVer,
                    probeError = "Falha em eglMakeCurrent."
                )
            }

            val vendor = GLES20.glGetString(GLES20.GL_VENDOR) ?: "Indisponível"
            val renderer = GLES20.glGetString(GLES20.GL_RENDERER) ?: "Indisponível"
            val glVersionStr = GLES20.glGetString(GLES20.GL_VERSION) ?: "Indisponível"
            val glslStr = GLES20.glGetString(GLES20.GL_SHADING_LANGUAGE_VERSION) ?: "Indisponível"
            val extensionsRaw = GLES20.glGetString(GLES20.GL_EXTENSIONS).orEmpty()
            val extensions = extensionsRaw.split(" ").filter { it.isNotBlank() }

            val maxTex = IntArray(1)
            val maxRb = IntArray(1)
            val maxTexUnits = IntArray(1)
            val maxVp = IntArray(2)
            GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, maxTex, 0)
            GLES20.glGetIntegerv(GLES20.GL_MAX_RENDERBUFFER_SIZE, maxRb, 0)
            GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_IMAGE_UNITS, maxTexUnits, 0)
            GLES20.glGetIntegerv(GLES20.GL_MAX_VIEWPORT_DIMS, maxVp, 0)

            val majorFromStr = Regex("OpenGL ES(?:\\s*-CM)?\\s+(\\d+)\\.(\\d+)").find(glVersionStr)
            val major = majorFromStr?.groupValues?.getOrNull(1)?.toIntOrNull() ?: if (choseEs3) 3 else 2
            val minor = majorFromStr?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0

            val supports30 = major >= 3
            val supports31 = major > 3 || (major == 3 && minor >= 1)
            val supports32 = major > 3 || (major == 3 && minor >= 2)
            val supportsAstc = extensions.any { it.contains("texture_compression_astc") }
            val supportsHalfFloat = extensions.any { it.contains("color_buffer_half_float") || it.contains("color_buffer_float") }
            val supportsDebug = extensions.any { it.contains("KHR_debug") } || Build.VERSION.SDK_INT >= 24

            // Touch GLES30 constant safely only if ES3 context
            if (supports30) {
                runCatching {
                    val tmp = IntArray(1)
                    GLES30.glGetIntegerv(GLES30.GL_MAX_DRAW_BUFFERS, tmp, 0)
                }
            }

            GlCapabilities(
                eglVersion = eglVer,
                glVendor = vendor,
                glRenderer = renderer,
                glVersion = glVersionStr,
                glslVersion = glslStr,
                maxTextureSize = maxTex[0],
                maxViewportDims = "${maxVp[0]} x ${maxVp[1]}",
                maxRenderbufferSize = maxRb[0],
                maxTextureImageUnits = maxTexUnits[0],
                supportsEs30 = supports30,
                supportsEs31 = supports31,
                supportsEs32 = supports32,
                supportsAstc = supportsAstc,
                supportsHalfFloatColorBuffer = supportsHalfFloat,
                supportsDebugOutput = supportsDebug,
                extensionCount = extensions.size,
                probeError = null
            )
        } catch (t: Throwable) {
            GlCapabilities(probeError = t.message ?: t.javaClass.simpleName)
        } finally {
            runCatching {
                if (display != EGL14.EGL_NO_DISPLAY) {
                    EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                    if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
                    if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
                    EGL14.eglTerminate(display)
                }
            }
        }
    }
}
