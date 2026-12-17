package com.brand.screenrec.recorder.engine

import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLUtils
import android.graphics.Color
import android.graphics.SurfaceTexture
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import com.brand.screenrec.settings.FacecamConfig
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * OpenGL ES 2.0 compositor bridging a VirtualDisplay [Surface] into a MediaCodec encoder input
 * [Surface], compositing the screen texture + optional Facecam camera texture according to
 * [FacecamConfig], and driving periodic redraws at [targetFps] so static screens continue
 * emitting encoded frames smoothly.
 */
class EglFacecamCompositor(
    private val encoderInputSurface: Surface,
    private val outputWidth: Int,
    private val outputHeight: Int,
    private val initialFacecamConfig: FacecamConfig,
    private val targetFps: Int = 30,
    private val facecamBitmapProvider: () -> Bitmap?
) {
    private var renderThread: HandlerThread? = null
    private var renderHandler: Handler? = null

    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE

    private var oesTextureId = 0
    private var overlayTextureId = 0
    private var oesProgram = 0
    private var rgbaProgram = 0

    private var surfaceTexture: SurfaceTexture? = null
    private var virtualDisplaySurface: Surface? = null

    private val texMatrix = FloatArray(16).apply {
        android.opengl.Matrix.setIdentityM(this, 0)
    }
    private val vertexBuffer: FloatBuffer = createFloatBuffer(QUAD_VERTICES)
    private val overlayVertexBuffer: FloatBuffer = createFloatBuffer(QUAD_VERTICES)
    private val texCoordBuffer: FloatBuffer = createFloatBuffer(TEX_COORDS)
    private val flippedTexCoordBuffer: FloatBuffer = createFloatBuffer(TEX_COORDS_FLIPPED_Y)

    private val released = AtomicBoolean(false)
    private val hasScreenFrame = AtomicBoolean(false)
    private var lastDrawRealtimeNs = 0L

    private val frameIntervalMs: Long = (1000L / targetFps.coerceIn(15, 120)).coerceAtLeast(8L)

    @Volatile
    private var paused = false

    @Volatile
    private var sourceWidth = outputWidth

    @Volatile
    private var sourceHeight = outputHeight

    @Volatile
    private var currentFacecamConfig: FacecamConfig = initialFacecamConfig

    private val frameRepeatRunnable = object : Runnable {
        override fun run() {
            if (released.get()) return
            val handler = renderHandler ?: return
            if (!paused) {
                val nowNs = SystemClock.elapsedRealtimeNanos()
                val minIntervalNs = frameIntervalMs * 1_000_000L * 9L / 10L
                if (nowNs - lastDrawRealtimeNs >= minIntervalNs) {
                    renderCurrentScene(presentationTimeNs = nowNs)
                }
            }
            handler.postDelayed(this, frameIntervalMs)
        }
    }

    fun startAndGetInputSurface(): Surface {
        val thread = HandlerThread("CapturaGlCompositor").apply { start() }
        renderThread = thread
        val handler = Handler(thread.looper)
        renderHandler = handler

        val latch = CountDownLatch(1)
        var initError: Throwable? = null

        handler.post {
            try {
                initEgl()
                initPrograms()
                oesTextureId = createExternalTexture()
                overlayTextureId = create2dTexture()

                val st = SurfaceTexture(oesTextureId).apply {
                    setDefaultBufferSize(outputWidth, outputHeight)
                }
                surfaceTexture = st
                virtualDisplaySurface = Surface(st)

                st.setOnFrameAvailableListener({ tex ->
                    if (!released.get()) {
                        onScreenFrameAvailable(tex)
                    }
                }, handler)

                handler.postDelayed(frameRepeatRunnable, frameIntervalMs)
            } catch (t: Throwable) {
                initError = t
            } finally {
                latch.countDown()
            }
        }

        latch.await(3, TimeUnit.SECONDS)
        initError?.let {
            release()
            throw it
        }
        return checkNotNull(virtualDisplaySurface) { "EGL compositor failed to create input surface" }
    }

    fun setPaused(isPaused: Boolean) {
        paused = isPaused
    }

    fun updateFacecamConfig(config: FacecamConfig) {
        currentFacecamConfig = config.clamped()
    }

    fun updateSourceSize(width: Int, height: Int) {
        sourceWidth = width.coerceAtLeast(2)
        sourceHeight = height.coerceAtLeast(2)
        renderHandler?.post {
            runCatching { surfaceTexture?.setDefaultBufferSize(sourceWidth, sourceHeight) }
        }
    }

    fun release() {
        if (!released.compareAndSet(false, true)) return
        val handler = renderHandler
        if (handler != null) {
            handler.removeCallbacks(frameRepeatRunnable)
            val latch = CountDownLatch(1)
            handler.post {
                cleanupGl()
                latch.countDown()
            }
            latch.await(1500, TimeUnit.MILLISECONDS)
        }
        renderThread?.quitSafely()
        renderThread = null
        renderHandler = null
    }

    private fun onScreenFrameAvailable(st: SurfaceTexture) {
        if (released.get()) return
        runCatching {
            st.updateTexImage()
            hasScreenFrame.set(true)
            st.getTransformMatrix(texMatrix)
            if (paused) return
            val ptsNs = st.timestamp.takeIf { it > 0L } ?: SystemClock.elapsedRealtimeNanos()
            renderCurrentScene(presentationTimeNs = ptsNs)
        }.onFailure { err ->
            Log.w(TAG, "GL screen frame update error", err)
        }
    }

    private fun renderCurrentScene(presentationTimeNs: Long) {
        if (released.get() || paused) return
        runCatching {
            GLES20.glViewport(0, 0, outputWidth, outputHeight)
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

            if (hasScreenFrame.get()) {
                drawAspectFittedOes()
            }

            val camBmp = facecamBitmapProvider()
            if (camBmp != null && !camBmp.isRecycled) {
                drawFacecamOverlay(camBmp, currentFacecamConfig)
            }

            EGLExt.eglPresentationTimeANDROID(eglDisplay, eglSurface, presentationTimeNs)
            EGL14.eglSwapBuffers(eglDisplay, eglSurface)
            lastDrawRealtimeNs = SystemClock.elapsedRealtimeNanos()
        }.onFailure { err ->
            Log.w(TAG, "GL scene render error", err)
        }
    }

    private fun drawAspectFittedOes() {
        val outAspect = outputWidth.toFloat() / outputHeight.coerceAtLeast(1)
        val srcAspect = sourceWidth.toFloat() / sourceHeight.coerceAtLeast(1)
        val scaleX: Float
        val scaleY: Float
        if (srcAspect > outAspect) {
            scaleX = 1f
            scaleY = outAspect / srcAspect
        } else {
            scaleX = srcAspect / outAspect
            scaleY = 1f
        }
        val quad = floatArrayOf(
            -scaleX, -scaleY,
            scaleX, -scaleY,
            -scaleX, scaleY,
            scaleX, scaleY
        )
        vertexBuffer.clear()
        vertexBuffer.put(quad)
        vertexBuffer.position(0)

        GLES20.glUseProgram(oesProgram)
        val posHandle = GLES20.glGetAttribLocation(oesProgram, "aPosition")
        val texHandle = GLES20.glGetAttribLocation(oesProgram, "aTexCoord")
        val matHandle = GLES20.glGetUniformLocation(oesProgram, "uTexMatrix")
        val samplerHandle = GLES20.glGetUniformLocation(oesProgram, "uTexture")

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTextureId)
        GLES20.glUniform1i(samplerHandle, 0)
        GLES20.glUniformMatrix4fv(matHandle, 1, false, texMatrix, 0)

        GLES20.glEnableVertexAttribArray(posHandle)
        GLES20.glVertexAttribPointer(posHandle, 2, GLES20.GL_FLOAT, false, 0, vertexBuffer)

        GLES20.glEnableVertexAttribArray(texHandle)
        GLES20.glVertexAttribPointer(texHandle, 2, GLES20.GL_FLOAT, false, 0, texCoordBuffer)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(posHandle)
        GLES20.glDisableVertexAttribArray(texHandle)
    }

    private fun drawFacecamOverlay(bitmap: Bitmap, fc: FacecamConfig) {
        val bounds = fc.computeBoundsPx(outputWidth.toFloat(), outputHeight.toFloat())
        val left = (bounds.leftPx / outputWidth.toFloat()) * 2f - 1f
        val right = (bounds.rightPx / outputWidth.toFloat()) * 2f - 1f
        val top = 1f - (bounds.topPx / outputHeight.toFloat()) * 2f
        val bottom = 1f - (bounds.bottomPx / outputHeight.toFloat()) * 2f

        val quad = floatArrayOf(
            left, bottom,
            right, bottom,
            left, top,
            right, top
        )
        overlayVertexBuffer.clear()
        overlayVertexBuffer.put(quad)
        overlayVertexBuffer.position(0)

        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        GLES20.glUseProgram(rgbaProgram)
        val posHandle = GLES20.glGetAttribLocation(rgbaProgram, "aPosition")
        val texHandle = GLES20.glGetAttribLocation(rgbaProgram, "aTexCoord")
        val samplerHandle = GLES20.glGetUniformLocation(rgbaProgram, "uTexture")
        val shapeHandle = GLES20.glGetUniformLocation(rgbaProgram, "uShape")
        val quadAspectHandle = GLES20.glGetUniformLocation(rgbaProgram, "uQuadAspect")
        val srcAspectHandle = GLES20.glGetUniformLocation(rgbaProgram, "uSrcAspect")
        val mirroredHandle = GLES20.glGetUniformLocation(rgbaProgram, "uMirrored")
        val opacityHandle = GLES20.glGetUniformLocation(rgbaProgram, "uOpacity")
        val borderWidthHandle = GLES20.glGetUniformLocation(rgbaProgram, "uBorderNorm")
        val borderColorHandle = GLES20.glGetUniformLocation(rgbaProgram, "uBorderColor")

        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, overlayTextureId)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES20.glUniform1i(samplerHandle, 1)

        val quadAspect = (bounds.widthPx / bounds.heightPx.coerceAtLeast(1f)).coerceAtLeast(0.5f)
        val srcAspect = (bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1)).coerceAtLeast(0.5f)
        val borderPx = (fc.borderWidthDp * (minOf(outputWidth, outputHeight) / 390f)).coerceAtLeast(0f)
        val borderNorm = ((borderPx * 2f) / bounds.heightPx.coerceAtLeast(1f)).coerceIn(0f, 0.2f)

        val argb = fc.borderColorHex.toInt()
        val br = Color.red(argb) / 255f
        val bg = Color.green(argb) / 255f
        val bb = Color.blue(argb) / 255f

        GLES20.glUniform1i(shapeHandle, fc.shape.shaderId)
        GLES20.glUniform1f(quadAspectHandle, quadAspect)
        GLES20.glUniform1f(srcAspectHandle, srcAspect)
        GLES20.glUniform1f(mirroredHandle, if (fc.mirrored) 1f else 0f)
        GLES20.glUniform1f(opacityHandle, fc.opacity.coerceIn(0.25f, 1f))
        GLES20.glUniform1f(borderWidthHandle, borderNorm)
        GLES20.glUniform3f(borderColorHandle, br, bg, bb)

        GLES20.glEnableVertexAttribArray(posHandle)
        GLES20.glVertexAttribPointer(posHandle, 2, GLES20.GL_FLOAT, false, 0, overlayVertexBuffer)

        flippedTexCoordBuffer.position(0)
        GLES20.glEnableVertexAttribArray(texHandle)
        GLES20.glVertexAttribPointer(texHandle, 2, GLES20.GL_FLOAT, false, 0, flippedTexCoordBuffer)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(posHandle)
        GLES20.glDisableVertexAttribArray(texHandle)
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    private fun initEgl() {
        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        require(eglDisplay != EGL14.EGL_NO_DISPLAY) { "Unable to get EGL14 display" }
        val version = IntArray(2)
        check(EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) { "Unable to initialize EGL14" }

        val attribList = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL_RECORDABLE_ANDROID, 1,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        check(EGL14.eglChooseConfig(eglDisplay, attribList, 0, configs, 0, configs.size, numConfigs, 0)) {
            "Unable to choose recordable EGLConfig"
        }
        val config = checkNotNull(configs[0])

        val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
        eglContext = EGL14.eglCreateContext(eglDisplay, config, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
        check(eglContext != EGL14.EGL_NO_CONTEXT) { "Unable to create EGLContext" }

        val surfaceAttribs = intArrayOf(EGL14.EGL_NONE)
        eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, config, encoderInputSurface, surfaceAttribs, 0)
        check(eglSurface != EGL14.EGL_NO_SURFACE) { "Unable to create EGL window surface" }

        check(EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
            "eglMakeCurrent failed"
        }
    }

    private fun initPrograms() {
        oesProgram = buildProgram(OES_VERTEX_SHADER, OES_FRAGMENT_SHADER)
        rgbaProgram = buildProgram(RGBA_VERTEX_SHADER, FACECAM_FRAGMENT_SHADER)
    }

    private fun cleanupGl() {
        runCatching { surfaceTexture?.setOnFrameAvailableListener(null) }
        runCatching { virtualDisplaySurface?.release() }
        virtualDisplaySurface = null
        runCatching { surfaceTexture?.release() }
        surfaceTexture = null

        val textures = intArrayOf(oesTextureId, overlayTextureId)
        runCatching { GLES20.glDeleteTextures(2, textures, 0) }
        if (oesProgram != 0) runCatching { GLES20.glDeleteProgram(oesProgram) }
        if (rgbaProgram != 0) runCatching { GLES20.glDeleteProgram(rgbaProgram) }

        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (eglSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(eglDisplay, eglSurface)
            if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(eglDisplay, eglContext)
            EGL14.eglReleaseThread()
            EGL14.eglTerminate(eglDisplay)
        }
        eglSurface = EGL14.EGL_NO_SURFACE
        eglContext = EGL14.EGL_NO_CONTEXT
        eglDisplay = EGL14.EGL_NO_DISPLAY
    }

    private fun createExternalTexture(): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, ids[0])
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        return ids[0]
    }

    private fun create2dTexture(): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        return ids[0]
    }

    private fun buildProgram(vertexSrc: String, fragmentSrc: String): Int {
        val vShader = compileShader(GLES20.GL_VERTEX_SHADER, vertexSrc)
        val fShader = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSrc)
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vShader)
        GLES20.glAttachShader(program, fShader)
        GLES20.glLinkProgram(program)
        GLES20.glDeleteShader(vShader)
        GLES20.glDeleteShader(fShader)
        return program
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        return shader
    }

    private fun createFloatBuffer(data: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(data)
                position(0)
            }

    private companion object {
        const val TAG = "EglFacecamCompositor"
        const val EGL_RECORDABLE_ANDROID = 0x3142

        val QUAD_VERTICES = floatArrayOf(
            -1f, -1f,
            1f, -1f,
            -1f, 1f,
            1f, 1f
        )

        val TEX_COORDS = floatArrayOf(
            0f, 0f,
            1f, 0f,
            0f, 1f,
            1f, 1f
        )

        val TEX_COORDS_FLIPPED_Y = floatArrayOf(
            0f, 1f,
            1f, 1f,
            0f, 0f,
            1f, 0f
        )

        const val OES_VERTEX_SHADER = """
            attribute vec4 aPosition;
            attribute vec2 aTexCoord;
            uniform mat4 uTexMatrix;
            varying vec2 vTexCoord;
            void main() {
                gl_Position = aPosition;
                vec4 coord = uTexMatrix * vec4(aTexCoord, 0.0, 1.0);
                vTexCoord = coord.xy;
            }
        """

        const val OES_FRAGMENT_SHADER = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            varying vec2 vTexCoord;
            uniform samplerExternalOES uTexture;
            void main() {
                gl_FragColor = texture2D(uTexture, vTexCoord);
            }
        """

        const val RGBA_VERTEX_SHADER = """
            attribute vec4 aPosition;
            attribute vec2 aTexCoord;
            varying vec2 vTexCoord;
            void main() {
                gl_Position = aPosition;
                vTexCoord = aTexCoord;
            }
        """

        const val FACECAM_FRAGMENT_SHADER = """
            precision mediump float;
            varying vec2 vTexCoord;
            uniform sampler2D uTexture;
            uniform int uShape;
            uniform float uQuadAspect;
            uniform float uSrcAspect;
            uniform float uMirrored;
            uniform float uOpacity;
            uniform float uBorderNorm;
            uniform vec3 uBorderColor;

            float sdRoundedBox(vec2 p, vec2 b, float r) {
                vec2 q = abs(p) - b + vec2(r);
                return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
            }

            float sdHexagon(vec2 p, float r) {
                vec3 k = vec3(-0.866025404, 0.5, 0.577350269);
                vec2 q = abs(p);
                q -= 2.0 * min(dot(k.xy, q), 0.0) * k.xy;
                q -= vec2(clamp(q.x, -k.z * r, k.z * r), r);
                return length(q) * sign(q.y);
            }

            void main() {
                vec2 uv = vTexCoord;
                if (uMirrored > 0.5) {
                    uv.x = 1.0 - uv.x;
                }
                vec2 centered = uv - vec2(0.5);
                if (uSrcAspect > uQuadAspect) {
                    centered.x *= (uQuadAspect / uSrcAspect);
                } else {
                    centered.y *= (uSrcAspect / uQuadAspect);
                }
                vec2 camUv = clamp(centered + vec2(0.5), 0.0, 1.0);
                vec4 texColor = texture2D(uTexture, camUv);

                vec2 p = (vTexCoord - vec2(0.5)) * 2.0;
                float d;
                if (uShape == 0) {
                    d = length(p) - 0.98;
                } else if (uShape == 1) {
                    d = sdRoundedBox(p, vec2(0.96, 0.96), 0.28);
                } else if (uShape == 2) {
                    vec2 qRect = vec2(p.x * uQuadAspect, p.y);
                    d = sdRoundedBox(qRect, vec2(uQuadAspect - 0.03, 0.97), 0.10);
                } else {
                    d = sdHexagon(p, 0.85);
                }

                float aa = 0.025;
                float shapeAlpha = 1.0 - smoothstep(-aa, aa, d);
                if (shapeAlpha <= 0.001) {
                    discard;
                }

                vec3 rgb = texColor.rgb;
                if (uBorderNorm > 0.001) {
                    float borderMask = clamp(smoothstep(-uBorderNorm - aa, -uBorderNorm + aa, d), 0.0, 1.0);
                    rgb = mix(rgb, uBorderColor, borderMask);
                }

                gl_FragColor = vec4(rgb, shapeAlpha * uOpacity);
            }
        """
    }
}
