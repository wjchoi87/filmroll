package dev.wonjin.filmroll.camera

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.util.AttributeSet
import android.view.Surface
import dev.wonjin.filmroll.gl.FilmGlRenderer
import java.util.concurrent.atomic.AtomicBoolean
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * 필름 필터가 실시간 적용되는 GL 뷰파인더.
 *
 * CameraX Preview는 [createPreviewSurface]가 만들어 주는 Surface에 렌더되고,
 * 이 뷰의 GL 스레드가 SurfaceTexture에서 프레임을 가져와 [FilmGlRenderer]로
 * 필름 파이프라인(그레인·비네팅·라이트릭·컬러시프트)을 돌려 그린다.
 *
 * 사용:
 *  1. XML/Compose에 배치
 *  2. [onPreviewSurfaceReady] 콜백으로 Surface를 받아 ProcessCameraProvider에 바인딩
 *  3. 프레임 도착 시 [onFrameAvailable] → renderer.requestRender()
 */
class CameraGlSurfaceView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : GLSurfaceView(context, attrs), SurfaceTexture.OnFrameAvailableListener {

    val filmRenderer = FilmGlRenderer(external = true)

    private var surfaceTexture: SurfaceTexture? = null
    private val frameAvailable = AtomicBoolean(false)
    private var previewSurface: Surface? = null

    /** GL 컨텍스트 준비 완료 — 여기서 CameraX에 Preview Surface를 넘긴다 */
    var onPreviewSurfaceReady: ((Surface) -> Unit)? = null

    /** 뷰파인더 버퍼 크기 변경 알림 (회전·해상도 보정 계산용) */
    var onBufferLayoutChanged: ((width: Int, height: Int) -> Unit)? = null

    /** GL 뷰 크기 변경 알림 (크롭 계산용) */
    var onViewSizeChanged: (() -> Unit)? = null

    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(8, 8, 8, 8, 0, 0)
        setRenderer(object : Renderer {
            override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
                glThreadRunning = true
                android.util.Log.i("GlView", "onSurfaceCreated")
                filmRenderer.init(GLES11Ext.GL_TEXTURE_EXTERNAL_OES)
                // OES 텍스처를 직접 만든 뒤 그 ID로 SurfaceTexture를 만든다 —
                // 렌더러가 같은 ID를 샘플링해야 카메라 프레임이 보인다
                val texIds = IntArray(1)
                GLES20.glGenTextures(1, texIds, 0)
                android.util.Log.i("GlView", "texId=${texIds[0]}")
                // OES 텍스처는 스펙상 CLAMP_TO_EDGE + LINEAR만 허용 — 기본값(mipmap/repeat)이면 샘플링 실패
                GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texIds[0])
                GLES20.glTexParameteri(
                    GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                    GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR,
                )
                GLES20.glTexParameteri(
                    GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                    GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR,
                )
                GLES20.glTexParameteri(
                    GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                    GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE,
                )
                GLES20.glTexParameteri(
                    GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                    GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE,
                )
                GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, 0)
                val st = SurfaceTexture(texIds[0])
                st.setOnFrameAvailableListener(this@CameraGlSurfaceView)
                filmRenderer.useExternalTexture(texIds[0])
                surfaceTexture = st
                val surface = Surface(st)
                previewSurface = surface
                onPreviewSurfaceReady?.invoke(surface)
                // GL 준비 전에 보관했던 CameraX 요청을 여기서 마저 전달한다
                pendingRequest?.let { req ->
                    pendingRequest = null
                    android.util.Log.i("GlView", "보관했던 SurfaceRequest 전달")
                    req.provideSurface(
                        surface,
                        androidx.core.content.ContextCompat.getMainExecutor(context),
                    ) { _ -> }
                }
                android.util.Log.i("GlView", "onSurfaceCreated 완료")
            }

            override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
                filmRenderer.viewportW = width
                filmRenderer.viewportH = height
                onViewSizeChanged?.invoke()
            }

            override fun onDrawFrame(gl: GL10?) {
                drawFrameCount++
                if (frameAvailable.getAndSet(false)) {
                    updateCount++
                    val st = surfaceTexture ?: return
                    st.updateTexImage()
                    // ST 변환 행렬(Y/X 플립)을 그대로 전달 — 공유 버퍼 재사용 (매 프레임 copyOf 제거)
                    st.getTransformMatrix(FLOAT_MATRIX_16)
                    filmRenderer.texMatrix = FLOAT_MATRIX_16
                }
                if (drawFrameCount <= 5 || drawFrameCount % 60 == 0) {
                    android.util.Log.i(
                        "GlView",
                        "onDrawFrame #$drawFrameCount update=$updateCount " +
                            "sensor=$sensorOrientationDebug dispRot=$displayRotDebug",
                    )
                }
                filmRenderer.drawFrame()
            }
        })
        renderMode = RENDERMODE_CONTINUOUSLY
        preserveEGLContextOnPause = true
    }

    /** GL 스레드가 SurfaceTexture를 만들기 전에 도착한 CameraX 요청 보관용 */
    private var pendingRequest: androidx.camera.core.SurfaceRequest? = null

    /**
     * CameraX SurfaceRequest 전달. GL이 아직 준비되지 않았으면 보관했다가
     * onSurfaceCreated 완료 시점에 전달한다 — null을 그냥 버리면 CameraX 요청이
     * 영구 미처리되어 뷰파인더가 검은 화면으로 죽는다.
     *
     * 회전: request.transformationInfo의 targetRotation(센서+화면 회전)을
     *   provideSurface(SurfaceTransformation)으로 넘긴다 — CameraX가 회전을
     *   끝낸 세로 버퍼를 주므로 shader 수작업 회전이 필요 없다.
     *   (예전에는 미지정으로 넘겨 가로 버퍼가 오자 shader 회전과 합쳐져 축이 어긋났다)
     */
    fun provideOrHold(request: androidx.camera.core.SurfaceRequest) {
        val st = surfaceTexture
        if (st == null) {
            android.util.Log.i("GlView", "SurfaceRequest 보관 (GL 준비 전)")
            pendingRequest = request
            return
        }
        deliverRequest(request, st)
    }

    private fun deliverRequest(
        request: androidx.camera.core.SurfaceRequest,
        st: SurfaceTexture,
    ) {
        val surface = Surface(st)
        previewSurface = surface
        request.provideSurface(
            surface,
            androidx.core.content.ContextCompat.getMainExecutor(context),
        ) { _ -> }
    }

    /** CameraX가 그리는 Surface. SurfaceTexture 수명이 끝난 뒤에는 새 것을 만들어야 한다 */
    fun createPreviewSurface(): Surface? {
        val st = surfaceTexture
        android.util.Log.i("GlView", "createPreviewSurface → ${if (st != null) "surfaceTexture 있음" else "NULL"}")
        return st?.let { Surface(it) }
    }

    /** SurfaceTexture 버퍼 크기 지정 (CameraX ResolutionStrategy와 일치시킬 것) */
    fun setDefaultBufferSize(width: Int, height: Int) {
        bufferSize[0] = width
        bufferSize[1] = height
        surfaceTexture?.setDefaultBufferSize(width, height)
        onBufferLayoutChanged?.invoke(width, height)
    }

    /** 현재 버퍼 크기 [width, height]. 지정 전이면 null */
    fun bufferSize(): IntArray? = bufferSize

    private val bufferSize = intArrayOf(0, 0)

    /** 그레인 애니메이션 등 연속 렌더가 필요할 때 호출 */
    fun requestFrame() {
        requestRender()
    }

    override fun onFrameAvailable(surfaceTexture: SurfaceTexture) {
        frameCount++
        if (frameCount <= 3 || frameCount % 300 == 0) {
            android.util.Log.i(
                "GlView",
                "onFrameAvailable #$frameCount renderMode=$renderMode paused=${!glThreadRunning}",
            )
        }
        frameAvailable.set(true)
        requestRender()
    }

    /** 디버그: GL 스레드 생존 여부 */
    @Volatile
    private var glThreadRunning = false

    private var drawFrameCount = 0
    private var updateCount = 0

    /** 진단용 — CameraScreen이 갱신 */
    @Volatile var sensorOrientationDebug = -1
    @Volatile var displayRotDebug = -1

    private var frameCount = 0

    /**
     * Activity onDestroy에서 호출. GLSurfaceView pause만으로는 SurfaceTexture가
     * 회수되지 않아 카메라 세션이 남는다. 재attach 시점에는 절대 호출하지 말 것
     * (preserveEGLContextOnPause로 컨텍스트가 살아있어 onSurfaceCreated가 다시 오지 않는다).
     */
    fun releaseGl() {
        previewSurface?.release()
        previewSurface = null
        surfaceTexture?.release()
        surfaceTexture = null
    }

    private companion object {
        private val FLOAT_MATRIX_16 = FloatArray(16)
    }
}