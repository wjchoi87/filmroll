package dev.wonjin.filmroll.gl

import android.opengl.GLES20
import dev.wonjin.filmroll.filter.FilmParams
import dev.wonjin.filmroll.filter.FilmShader
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * 필름 필터 OpenGL ES 2.0 렌더러.
 *
 * 두 사용처가 공유한다:
 *  - 실시간 뷰파인더([dev.wonjin.filmroll.camera.CameraGlSurfaceView]): GL_TEXTURE_EXTERNAL_OES
 *  - 정적 사진 편집([dev.wonjin.filmroll.editor.OfflineFilmRenderer]): GL_TEXTURE_2D + 오프스크린 FBO
 *
 * 스레드 규약: 모든 GL 호출은 이 렌더러가 부착된 GL 컨텍스트 스레드에서 일어난다.
 * 파라미터 갱신은 volatile FilmState로 전달한다.
 */
class FilmGlRenderer(private val external: Boolean) {

    /** 카메라/편집 화면이 교체할 수 있는 필터 상태 */
    data class FilmState(
        val params: FilmParams,
        val intensity: Float,
        /** 실시간 그레인 애니메이션 시드. 정적 편집은 0 고정 */
        @Volatile var seed: Float,
        /** 그레인 입자 크기 보정 (뷰파인더가 화면보다 낮을 수 있어) */
        val texelScaleX: Float = 1f,
        val texelScaleY: Float = 1f,
    )

    @Volatile
    var state: FilmState = FilmState(FilmParams(), 1f, 0f)

    /** 뷰파인더 회전 보정 (0/90/180/270). 정적 경로는 0 */
    @Volatile
    var rotationDeg: Int = 0

    /** 버퍼 크기 — viewport letterbox 계산용. 0이면 전체 채움 (정적 경로) */
    @Volatile
    var bufferW: Int = 0
    @Volatile
    var bufferH: Int = 0

    /*
     * 표시 콘텐츠 종횡비(가로/세로, 세로 화면 기준). 0이면 버퍼 기반 자동 계산.
     * 변경 전 정책: letterbox가 회전 전 버퍼 종횡비(960/720=1.33)로 계산 —
     *   ST 행렬이 전치해서 실제 콘텐츠는 세로(0.75)인데 가로 띠(720x540)가 그려져
     *   "위아래 잘리고 일부만 보인다"는 증상이 났다.
     * 변경 후 정책: 카메라 경로가 선택한 화면 비율(3:4·9:16·1:1·Full)을 그대로 넘기고,
     *   레터박스는 그 비율로 viewport 안에 맞춘다. uCrop은 카메라 경로가 함께 계산.
     * 변경 이유: 요구사항 2026-12-08 — "일반 카메라처럼 비율 선택, 뷰파인더 꽉 차게".
     * 영향 범위: 실시간 뷰파인더만. 정적 편집은 0(자동) 유지.
     */
    @Volatile
    var contentAspect: Float = 0f

    /** 전치(셀피) 카메라 여부 — 뷰파인더만 거울상. 프로그램 재컴파일이 필요 */
    @Volatile
    var mirrored: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                rebuildPending = true
            }
        }

    /** 크롭 창 (정사각 화면에 가로 버퍼를 채울 때 etc). 기본 (1,1) */
    @Volatile
    var cropX: Float = 1f

    @Volatile
    var cropY: Float = 1f

    /** SurfaceTexture 변환 행렬 (16 float, 컬럼-major 아님 — GL 그대로). null = 단위행렬 */
    @Volatile
    var texMatrix: FloatArray? = null

    private var program = 0
    private var aPosition = 0
    private var aTexCoord = 0
    private var uTexMatrixLoc = 0
    private var textureId = 0
    private var textureTarget = GLES20.GL_TEXTURE_2D
    private var rebuildPending = false

    /** 타깃·미러 상태에 맞는 프래그먼트 프로그램 생성 (GL 스레드에서 호출) */
    private fun createFragmentProgram(): Int {
        val fragment = when {
            !external -> FilmShader.FRAGMENT_CORE
            mirrored -> FilmShader.fragmentCameraMirrored()
            else -> FilmShader.fragmentCamera()
        }
        return GlUtils.createProgram(FilmShader.VERTEX, fragment)
    }

    // 유니폼 핸들
    private val u = HashMap<String, Int>()
    private fun uni(name: String): Int = u.getOrPut(name) { GLES20.glGetUniformLocation(program, name) }

    private val vertexBuf: FloatBuffer = QUAD_VERTICES
    private val texBuf: FloatBuffer = QUAD_TEX_COORDS

    fun init(textureTarget: Int) {
        program = createFragmentProgram()
        aPosition = GLES20.glGetAttribLocation(program, "aPosition")
        aTexCoord = GLES20.glGetAttribLocation(program, "aTexCoord")
        uTexMatrixLoc = GLES20.glGetUniformLocation(program, "uTexMatrix")
        this.textureTarget = textureTarget

        if (!external) {
            // 정적 사진 경로: 입력 텍스처를 직접 만들어 쓴다 (업로드는 inputTextureId()로)
            val texIds = IntArray(1)
            GLES20.glGenTextures(1, texIds, 0)
            textureId = texIds[0]
            GLES20.glBindTexture(textureTarget, textureId)
            GLES20.glTexParameteri(textureTarget, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(textureTarget, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(textureTarget, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(textureTarget, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glBindTexture(textureTarget, 0)
        }
        // 외부(OES) 경로는 textureId를 SurfaceTexture가 만든 ID로 교체해야 한다:
        // useExternalTexture(id) 호출 필수.

        GlUtils.check("link film program", program)
    }

    /**
     * 카메라 경로: SurfaceTexture가 만든 OES 텍스처 ID를 주입한다.
     * SurfaceTexture(id) 생성자로 넘긴 같은 ID로 샘플링해야 프레임이 보인다.
     */
    fun useExternalTexture(id: Int) {
        textureId = id
    }

    /** 정적 사진 경로: 이 ID에 Bitmap을 업로드한 뒤 그린다 */
    fun inputTextureId(): Int = textureId

    /** 진단용: 실제 샘플링할 텍스처 ID */
    fun textureIdForDebug(): Int = textureId

    fun release() {
        if (program != 0) GLES20.glDeleteProgram(program)
        if (textureId != 0) GLES20.glDeleteTextures(1, intArrayOf(textureId), 0)
        program = 0
        textureId = 0
        u.clear()
    }

    /** 전체 화면 쿼드 1회 그리기. 입력은 init/useExternalTexture/inputTextureId로 지정된 텍스처 */
    fun drawFrame() {
        if (program == 0) return
        /*
         * 프레임마다 배경 클리어 — 스냅샷 잔상 방지.
         * 변경 전 정책: glClear 호출 없음 → 새 프레임이 오기 전 이전 화면이 그대로 남아
         *   비율 변경·전환 시 스냅샷처럼 보이는 증상.
         * 변경 후 정책: drawFrame 시작 시 항상 BLACK 클리어 후 그리기.
         * 변경 이유: 요구사항 2026-12-08 — "비율 바꿀 때 이전 화면이 스냅샷처럼 남음".
         * 영향 범위: 뷰파인더·정적 편집 전체. 렌더 결과 자체는 불변.
         */
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        // 카메라 전환으로 미러 상태가 바뀌면 프로그래밍 재컴파일
        if (rebuildPending && external) {
            rebuildPending = false
            GLES20.glDeleteProgram(program)
            program = createFragmentProgram()
            // 재컴파일하면 attribute/uniform 위치가 바뀔 수 있어 다시 조회한다
            aPosition = GLES20.glGetAttribLocation(program, "aPosition")
            aTexCoord = GLES20.glGetAttribLocation(program, "aTexCoord")
            uTexMatrixLoc = GLES20.glGetUniformLocation(program, "uTexMatrix")
            u.clear()
            android.util.Log.i("GlRenderer", "프로그램 재컴파일 aPos=$aPosition aTexCoord=$aTexCoord")
        }
        GLES20.glUseProgram(program)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(textureTarget, textureId)

        GLES20.glVertexAttribPointer(aPosition, 2, GLES20.GL_FLOAT, false, 0, vertexBuf)
        GLES20.glEnableVertexAttribArray(aPosition)
        GLES20.glVertexAttribPointer(aTexCoord, 2, GLES20.GL_FLOAT, false, 0, texBuf)
        GLES20.glEnableVertexAttribArray(aTexCoord)

        // ST 변환 행렬: 카메라 경로는 Y/X 플립 보정, 정적 경로는 단위행렬
        val m = texMatrix
        if (m != null && m.size >= 16) {
            GLES20.glUniformMatrix4fv(uTexMatrixLoc, 1, false, m, 0)
        } else {
            GLES20.glUniformMatrix4fv(uTexMatrixLoc, 1, false, IDENTITY_MATRIX, 0)
        }

        uploadUniforms()
        GLES20.glUniform1i(uni("uTexture"), 0)

        /*
         * 뷰포트 — 버퍼 종횡비에 맞춰 letterbox.
         * 변경 전: glViewport(0, 0, viewportW, viewportH) — 버퍼가 세로인데
         *   view가 가로로 찌그러졌다 (960x720 버퍼 → 720x1560 view stretch).
         * 변경 후: 버퍼 aspect를 유지하며 view 안에 최대 정사각형으로 맞춤.
         *   aspect = bufferW / bufferH (예: 960/720 = 1.333)
         *   view aspect = viewportW / viewportH (예: 720/1560 = 0.462)
         *   view가 더 가로로 넓으면 → height에 맞춤, width 줄임
         *   view가 더 세로로 길면 → width에 맞춤, height 줄임
         * 영향 범위: 뷰파인더 렌더링만. 정적 편집은 viewportW/H가 버퍼와 같아 letterbox 없음.
         */
        val bufW = bufferW.toFloat()
        val bufH = bufferH.toFloat()
        val vpW = viewportW.toFloat()
        val vpH = viewportH.toFloat()
        var drawW = vpW
        var drawH = vpH
        // 선택 비율이 있으면 그 비율로, 없으면 버퍼 종횡비로 letterbox
        val aspect = if (contentAspect > 0f) contentAspect
        else if (bufW > 0f && bufH > 0f) bufW / bufH else 0f
        if (aspect > 0f) {
            val vpAspect = vpW / vpH
            if (vpAspect > aspect) {
                // view가 콘텐츠보다 가로로 넓음 → height에 맞춤
                drawH = vpH
                drawW = vpH * aspect
            } else {
                // view가 콘텐츠보다 세로로 길음 → width에 맞춤
                drawW = vpW
                drawH = vpW / aspect
            }
        }
        val offsetX = ((vpW - drawW) / 2f).toInt()
        val offsetY = ((vpH - drawH) / 2f).toInt()
        GLES20.glViewport(offsetX, offsetY, drawW.toInt(), drawH.toInt())
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        drawCount++
        if (drawCount <= 3 || drawCount % 300 == 0) {
            android.util.Log.i(
                "GlRenderer",
                "draw #$drawCount prog=$program tex=$textureId/$textureTarget " +
                    "viewport=${viewportW}x${viewportH} matrix=${texMatrix != null} " +
                    "rot=$rotationDeg crop=($cropX,$cropY) " +
                    "intensity=${state.intensity} seed=${state.seed} grain=${s0()}",
            )
        }
        // ST 행렬 진단 — 회전 이중 적용 판별용 (camera 첫 update 1회)
        if (texMatrix != null && !stMatrixLogged) {
            stMatrixLogged = true
            val m = texMatrix!!
            android.util.Log.i(
                "GlRenderer",
                "ST matrix m00=${m[0]} m01=${m[1]} m10=${m[4]} m11=${m[5]} m20=${m[12]} m21=${m[13]} " +
                    "buf=${bufferW}x${bufferH}",
            )
        }
        val glErr = GLES20.glGetError()
        if (glErr != GLES20.GL_NO_ERROR && drawCount <= 3) {
            android.util.Log.e("GlRenderer", "GL 에러 0x${Integer.toHexString(glErr)}")
        }

        GLES20.glDisableVertexAttribArray(aPosition)
        GLES20.glDisableVertexAttribArray(aTexCoord)
    }

    var viewportW = 1
    var viewportH = 1
    private var drawCount = 0
    private var stMatrixLogged = false

    /** 진단용: 현재 그레인 값 */
    private fun s0(): Float = state.params.sanitized().grain

    private fun uploadUniforms() {
        val s = state
        val p = s.params.sanitized()
        val intensity = s.intensity.coerceIn(0f, 1f)

        GLES20.glUniform1f(uni("uExposure"), p.exposure)
        GLES20.glUniform1f(uni("uContrast"), p.contrast)
        GLES20.glUniform1f(uni("uSaturation"), p.saturation)
        GLES20.glUniform3f(uni("uGain"), p.gainR, p.gainG, p.gainB)
        GLES20.glUniform3f(uni("uLift"), p.liftR, p.liftG, p.liftB)
        GLES20.glUniform1f(uni("uFade"), p.fade)
        GLES20.glUniform1f(uni("uHighlightLift"), p.highlightLift)
        GLES20.glUniform1f(uni("uHalation"), p.halation)
        GLES20.glUniform1f(uni("uVignette"), p.vignette)
        GLES20.glUniform1f(uni("uGrain"), p.grain)
        GLES20.glUniform1f(uni("uGrainSize"), p.grainSize)
        GLES20.glUniform1f(uni("uSeed"), s.seed)
        GLES20.glUniform1f(uni("uLeak"), p.leak)
        GLES20.glUniform3f(uni("uLeakColor"), p.leakR, p.leakG, p.leakB)
        GLES20.glUniform2f(uni("uLeakPos"), p.leakX, p.leakY)
        GLES20.glUniform1f(uni("uIntensity"), intensity)
        GLES20.glUniform2f(uni("uTexelScale"), s.texelScaleX, s.texelScaleY)
        GLES20.glUniform1i(uni("uRotation"), rotationDeg)
        GLES20.glUniform2f(uni("uCrop"), cropX, cropY)
    }

    companion object {
        private val IDENTITY_MATRIX = floatArrayOf(
            1f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f,
            0f, 0f, 1f, 0f,
            0f, 0f, 0f, 1f,
        )

        /** 전체 화면 쿼드 (NDC) */
        private val QUAD = floatArrayOf(
            -1f, -1f,
            1f, -1f,
            -1f, 1f,
            1f, 1f,
        )

        /** QUAD와 꼭짓점 순서가 일치하는 UV. 카메라 세로 모드는 UV Y를 뒤집어 보정 */
        private val QUAD_UV = floatArrayOf(
            0f, 0f,
            1f, 0f,
            0f, 1f,
            1f, 1f,
        )

        val QUAD_VERTICES: FloatBuffer =
            ByteBuffer.allocateDirect(QUAD.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .apply { put(QUAD); position(0) }

        val QUAD_TEX_COORDS: FloatBuffer =
            ByteBuffer.allocateDirect(QUAD_UV.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .apply { put(QUAD_UV); position(0) }
    }
}

/** GLSL 컴파일·링크 공통 유틸 */
object GlUtils {
    fun compile(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            throw IllegalStateException("shader compile failed: $log")
        }
        return shader
    }

    fun createProgram(vertex: String, fragment: String): Int {
        val v = compile(GLES20.GL_VERTEX_SHADER, vertex)
        val f = compile(GLES20.GL_FRAGMENT_SHADER, fragment)
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, v)
        GLES20.glAttachShader(program, f)
        GLES20.glLinkProgram(program)
        GLES20.glDeleteShader(v)
        GLES20.glDeleteShader(f)
        check("link", program)
        return program
    }

    fun check(what: String, id: Int) {
        val status = IntArray(1)
        GLES20.glGetProgramiv(id, GLES20.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES20.glGetProgramInfoLog(id)
            GLES20.glDeleteProgram(id)
            throw IllegalStateException("$what failed: $log")
        }
    }
}