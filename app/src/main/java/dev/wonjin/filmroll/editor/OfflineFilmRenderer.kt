package dev.wonjin.filmroll.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import androidx.exifinterface.media.ExifInterface
import dev.wonjin.filmroll.filter.FilmParams
import dev.wonjin.filmroll.gl.FilmGlRenderer
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

/**
 * 정적 사진에 필름 필터를 적용하는 오프스크린 파이프라인.
 *
 * 뷰파인더와 같은 [FilmGlRenderer]/GLSL을 쓴다 — 미리보기와 결과물의
 * 색이 1:1 일치하는 것이 필름 앱의 신뢰 핵심.
 *
 * 흐름: Bitmap → GL_TEXTURE_2D → FBO 오프스크린 렌더 → readPixels → JPEG.
 * EXIF 방향은 uRotation으로 보정하고, 90/27도 회전 시 출력 치수를 바꾼다.
 */
class OfflineFilmRenderer {

    private val renderer = FilmGlRenderer(external = false)
    private var fboId = 0
    private var fboTexId = 0
    private var fboTexW = 0
    private var fboTexH = 0

    fun init() {
        renderer.init(GLES20.GL_TEXTURE_2D)

        val fbos = IntArray(1)
        GLES20.glGenFramebuffers(1, fbos, 0)
        fboId = fbos[0]

        val texs = IntArray(1)
        GLES20.glGenTextures(1, texs, 0)
        fboTexId = texs[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, fboTexId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        // 어태치만 하고 크기를 잡지 않으면 INCOMPLETE_ATTACHMENT — 초기 크기는 1px,
        // 실제 크기는 render()에서 출력 치수에 맞춰 재할당한다
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, 1, 1, 0,
            GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null,
        )
        fboTexW = 1
        fboTexH = 1

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboId)
        GLES20.glFramebufferTexture2D(
            GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0,
            GLES20.GL_TEXTURE_2D, fboTexId, 0,
        )
        val status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        check(status == GLES20.GL_FRAMEBUFFER_COMPLETE) { "FBO 불완전: $status" }
    }

    fun release() {
        renderer.release()
        if (fboId != 0) {
            GLES20.glDeleteFramebuffers(1, intArrayOf(fboId), 0)
            fboId = 0
        }
        if (fboTexId != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(fboTexId), 0)
            fboTexId = 0
        }
    }

    /**
     * @param bitmap 편집할 원본 (EXIF 미적용 원본 픽셀)
     * @param params 필름 파라미터
     * @param intensity 0..1
     * @param exifOrientation 원본 EXIF 방향
     * @return 필터 적용 + 방향 보정된 Bitmap
     */
    fun render(
        bitmap: Bitmap,
        params: FilmParams,
        intensity: Float,
        exifOrientation: Int,
    ): Bitmap {
        val rotation = orientationToRotation(exifOrientation)
        val swap = rotation == 90 || rotation == 270
        val outW = if (swap) bitmap.height else bitmap.width
        val outH = if (swap) bitmap.width else bitmap.height

        val texId = renderer.inputTextureId()
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)

        renderer.rotationDeg = rotation
        renderer.cropX = 1f
        renderer.cropY = 1f
        renderer.texMatrix = null
        // 그레인 시드 고정 — 같은 사진에 같은 필터를 다시 입혀도 결과가 같다
        renderer.state = FilmGlRenderer.FilmState(params, intensity, seed = 0f)

        // 출력 치수가 바뀌면 FBO 텍스처 스토리지 재할당 (크기 없는 어태치는 렌더 불가)
        if (fboTexW != outW || fboTexH != outH) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, fboTexId)
            GLES20.glTexImage2D(
                GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, outW, outH, 0,
                GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null,
            )
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
            fboTexW = outW
            fboTexH = outH
        }

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboId)
        GLES20.glViewport(0, 0, outW, outH)
        renderer.viewportW = outW
        renderer.viewportH = outH
        renderer.drawFrame()

        val buf = ByteBuffer.allocate(outW * outH * 4)
        GLES20.glReadPixels(0, 0, outW, outH, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)

        /*
         * readPixels 결과를 그대로 사용 — flipRows 제거 (버그 보고 2026-12-08 "사진 선택시 위아래 반전").
         * 변경 전 정책: readPixels 후 flipRows로 뒤집어 복사.
         *   그런데 쿼드 UV가 (-1,-1)↔(0,0) 직결이라 FBO가 이미 세로 뒤집혀 그려진다.
         *   뒤집힌 FBO를 한 번 더 뒤집으니 원복이 아니라 180도 반전 출력이 됐다.
         * 변경 후 정책: 뒤집힌 FBO를 readPixels(아래행 우선)로 읽으면 행 순서가
         *   저절로 바로선다 — 추가 뒤집기 불필요.
         * 변경 이유: 카메라 경로는 ST 행렬의 플립이 보정하지만 정적 경로(texMatrix=null)엔 없다.
         * 영향 범위: 편집 미리보기·필름 적용 저장 전체. 뷰파인더(카메라 경로)는 불변.
         *
         * 픽셀 복사 (2026-12-08 "사진 편집 검은색" 후속):
         * 변경 전 정책: RGBA 바이트를 asIntBuffer(빅엔디언)로 int화해 setPixels(ARGB 기대)에
         *   넣었다 — 알파 자리에 R이 들어가 어두운 영역이 투명→검게 보이고 색이 밀렸다.
         * 변경 후 정책: copyPixelsFromBuffer로 RGBA 바이트를 그대로 복사
         *   (ARGB_8888 비트맵의 메모리 순서가 RGBA라 변환 불필요).
         */
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        buf.rewind()
        out.copyPixelsFromBuffer(buf)
        return out
    }

    companion object {
        /** EXIF 방향 → 회전 유니폼 값 */
        fun orientationToRotation(exif: Int): Int = when (exif) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }

        /*
         * 저장 크롭 — 뷰파인더와 같은 비율로 사진 중앙 크롭.
         * 변경 전 정책: 저장은 센서 전체 영상(3:4) 그대로 — 뷰파인더에서 9:16/1:1로
         *   보고 찍으면 저장본과 다르다 (WYSIWYG 위반).
         * 변경 후 정책: 회전 후 프레임 기준으로 목표 비율 A와 중앙 크롭.
         *   A < 콘텐츠 C → 회전 폭 크롭(swap이면 원본 세로 차원), A > C → 회전 높이 크롭.
         * 변경 이유: 요구사항 2026-12-08 — "일반 카메라처럼 비율 선택" (본 것 그대로 저장).
         * 영향 범위: 카메라 촬영 저장만. 갤러리 편집(재크롭 없음)은 불변.
         */
        fun cropBitmapToAspect(bitmap: Bitmap, exif: Int, aspect: Float): Bitmap {
            if (aspect <= 0f) return bitmap
            val swap = orientationToRotation(exif) == 90 || orientationToRotation(exif) == 270
            val w = bitmap.width
            val h = bitmap.height
            // 회전 후 프레임 치수
            val rw = if (swap) h else w
            val rh = if (swap) w else h
            val c = rw.toFloat() / rh
            if (kotlin.math.abs(aspect - c) < 0.01f) return bitmap
            val cropW: Int
            val cropH: Int
            if (aspect < c) {
                // 회전 폭 크롭 — swap이면 원본 세로 차원
                cropW = if (swap) w else (h * aspect).toInt().coerceAtMost(w)
                cropH = if (swap) (w * aspect).toInt().coerceAtMost(h) else h
            } else {
                // 회전 높이 크롭 — swap이면 원본 가로 차원
                cropW = if (swap) (h / aspect).toInt().coerceAtMost(w) else w
                cropH = if (swap) h else (w / aspect).toInt().coerceAtMost(h)
            }
            if (cropW >= w && cropH >= h) return bitmap
            val x = (w - cropW) / 2
            val y = (h - cropH) / 2
            return Bitmap.createBitmap(bitmap, x, y, cropW, cropH)
        }
    }
}

/**
 * 오프스크린 GL 처리를 전용 스레드 1개에서 직렬화한다.
 *
 * ViewModel(메인 스레드)에서 suspend로 호출하고, 내부적으로 EGL pbuffer
 * 컨텍스트를 만들어 [OfflineFilmRenderer]를 구동한다. 카메라 촬영 저장과
 * 갤러리 편집이 같은 경로를 공유한다.
 */
class FilmProcessor {

    private val lock = Any()
    private var display: EGLDisplay? = null
    private var context: EGLContext? = null
    private var surface: EGLSurface? = null
    private var renderer: OfflineFilmRenderer? = null

    /**
     * 원본 bitmap에 필름을 입혀 새 Bitmap으로 돌려준다.
     * 실패 시 원본을 그대로 반환한다 (필터 실패가 사진 보존을 막아선 안 됨).
     */
    fun process(
        bitmap: Bitmap,
        params: FilmParams,
        intensity: Float,
        exifOrientation: Int,
    ): Bitmap = synchronized(lock) {
        runCatching {
            ensureContext()
            /*
             * 매 호출마다 EGL 컨텍스트를 현재 스레드에 건다.
             * 변경 전 정책: 최초 1회(ensureContext)만 eglMakeCurrent — process()는
             *   Dispatchers.Default의 아무 스레드에서나 불려, 두 번째부터는 컨텍스트 없는
             *   스레드에서 GL 호출이 무시되고 readPixels가 0(검은 화면)을 돌려줬다
             *   (버그 보고 2026-12-08 "사진 편집 검은색").
             * 변경 후 정책: 렌더 직전에 eglMakeCurrent, 끝나면 해제해 다른 스레드가 쓸 수 있게 한다.
             * 영향 범위: 편집 미리보기·촬영 저장의 필터 렌더 전체.
             */
            val d = display ?: error("EGL display 없음")
            check(EGL14.eglMakeCurrent(d, surface, surface, context)) { "EGL current 실패" }
            val r = renderer ?: error("GL 초기화 실패")
            try {
                r.render(bitmap, params, intensity, exifOrientation)
            } finally {
                EGL14.eglMakeCurrent(d, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            }
        }.getOrElse {
            // 폴백(원본 반환)이 조용히 일어나면 필터가 안 붙은 사진이 저장된다 — 반드시 남긴다
            android.util.Log.e("FilmProcessor", "필터 처리 실패 — 원본 반환", it)
            bitmap
        }
    }

    private fun ensureContext() {
        if (renderer != null) return
        val d = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        // 마지막 두 인자는 배열 오프셋 — major·minor 둘 다 0 (1이면 배열 범위 예외로 초기화 실패)
        check(EGL14.eglInitialize(d, intArrayOf(0), 0, intArrayOf(0), 0)) { "EGL 초기화 실패" }
        display = d

        val configAttribs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val num = IntArray(1)
        EGL14.eglChooseConfig(d, configAttribs, 0, configs, 0, 1, num, 0)
        val config = configs[0] ?: error("EGL config를 찾지 못함")

        val ctx = EGL14.eglCreateContext(
            d, config, EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE),
            0,
        )
        check(ctx != null && ctx != EGL14.EGL_NO_CONTEXT) { "EGL 컨텍스트 생성 실패" }
        context = ctx

        val pbufferAttribs = intArrayOf(
            EGL14.EGL_WIDTH, 16,
            EGL14.EGL_HEIGHT, 16,
            EGL14.EGL_NONE,
        )
        val srf = EGL14.eglCreatePbufferSurface(d, config, pbufferAttribs, 0)
        check(srf != null && srf != EGL14.EGL_NO_SURFACE) { "EGL pbuffer 생성 실패" }
        surface = srf

        check(EGL14.eglMakeCurrent(d, srf, srf, ctx)) { "EGL current 실패" }

        val r = OfflineFilmRenderer()
        r.init()
        renderer = r
    }

    fun release() = synchronized(lock) {
        val d = display ?: return@synchronized
        renderer?.release()
        renderer = null
        val srf = surface
        if (srf != null) EGL14.eglDestroySurface(d, srf)
        val ctx = context
        if (ctx != null) EGL14.eglDestroyContext(d, ctx)
        EGL14.eglTerminate(d)
        surface = null
        context = null
        display = null
    }
}

/** 사진 파일/URI → Bitmap(sampled decode) + EXIF 방향 */
object ImageLoad {

    /*
     * 디코드 상한 — 기기별 heap(256MB 전후)에서도 FBO·비트맵 할당이 폭발하지 않게.
     * 변경 전 정책: maxDim=2048이고 "maxDim*2를 넘는 치수"부터만 샘플 디코드 —
     *   4K(3840×2160) 사진은 샘플 1로 디코드돼 비트맵 33MB + GL 입력/FBO/pixels
     *   합쳐 수백 MB가 순간 할당됐다 (저사양 기기 OOM 크래시 2026-12-08).
     * 변경 후 정책: 기준을 maxDim 자체로 낮추고(기본 1600), 마지막에 createScaled로
     *   상한 이하 축소본을 만든다. 필터 품질엔 영향 미미(필름 그레인이 오히려 자연스러움).
     * 영향 범위: 촬영 저장·편집 디코드 경로 전체. EXIF·crop 로직 불변.
     */
    private const val DECODE_LIMIT = 1600

    /**
     * @param maxDim 이 값을 넘는 치수부터 샘플 디코드 (메모리 보호)
     * @return bitmap · EXIF orientation (정규화됨)
     */
    fun decodeScaled(context: Context, uri: Uri, maxDim: Int = DECODE_LIMIT): Pair<Bitmap, Int> {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        // 다음 샘플 단계도 상한 이상일 때만 줄인다 — 816처럼 과하게 깎이지 않게 하고,
        // 남는 초과분은 아래 정밀 축소가 maxDim에 맞춘다 (2026-12-08 저장 해상도 저하 수정)
        while (bounds.outWidth / (sample * 2) >= maxDim || bounds.outHeight / (sample * 2) >= maxDim) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: throw IllegalArgumentException("사진을 열 수 없다: $uri")

        // 샘플 디코드는 2배 단위라 상한을 넘길 수 있다 — 정확히 maxDim 이하로 축소
        val scaled = if (bitmap.width > maxDim || bitmap.height > maxDim) {
            val scale = maxDim.toFloat() / maxOf(bitmap.width, bitmap.height)
            val m = android.graphics.Matrix().apply { postScale(scale, scale) }
            val small = android.graphics.Bitmap.createBitmap(
                bitmap, 0, 0, bitmap.width, bitmap.height, m, true
            )
            bitmap.recycle()
            small
        } else bitmap

        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                // 1.3.7에 getOrientation()이 없다 — TAG_ORIENTATION 속성 직접 읽기
                ExifInterface(input)
                    .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        return scaled to normalizeOrientation(orientation ?: ExifInterface.ORIENTATION_NORMAL)
    }

    private fun normalizeOrientation(o: Int): Int = when (o) {
        ExifInterface.ORIENTATION_NORMAL,
        ExifInterface.ORIENTATION_UNDEFINED,
        -> ExifInterface.ORIENTATION_NORMAL
        else -> o
    }

    fun jpegBytes(bitmap: Bitmap, quality: Int = 92): ByteArray =
        ByteArrayOutputStream().apply {
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, this)
        }.toByteArray()

    /*
     * EXIF 방향을 픽셀에 반영 — 정방향 비트맵 반환.
     * 변경 이유: 편집 화면 "원본 보기"가 EXIF 미적용 원본 픽셀을 그대로 띄워
     *   세로 찍은 사진이 옆으로/거꾸로 보인다 (버그 보고 2026-12-08).
     *   rot이 0이면 원본 반환(복사 없음), 회전 필요 시 새 비트맵.
     * 영향 범위: EditorViewModel.load의 original 홀더에만 사용.
     */
    fun applyExifRotation(bitmap: Bitmap, exifOrientation: Int): Bitmap {
        val rotation = OfflineFilmRenderer.orientationToRotation(exifOrientation)
        if (rotation == 0) return bitmap
        val m = android.graphics.Matrix().apply { postRotate(rotation.toFloat()) }
        return android.graphics.Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, m, true)
    }
}