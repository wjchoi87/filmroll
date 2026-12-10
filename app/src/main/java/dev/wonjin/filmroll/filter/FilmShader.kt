package dev.wonjin.filmroll.filter

/**
 * 필름 필터 GLSL (OpenGL ES 2.0).
 *
 * 렌더 순서 (모두 [FilmParams] 값으로 구동):
 *  1. 노출 보정 (2^exposure)
 *  2. 대비 (0.5 기준)
 *  3. 채널 틴트 (필름 고유 gain)
 *  4. 채도
 *  5. 리프티드 블랙 (로필 무드 — 검정이 채널별 lift로 풀림)
 *  6. 하이라이트 오버익스포즈 + 할레이션 (CineStill 글로우)
 *  7. 비네팅
 *  8. 라이트 릭 (지수 감쇠 그라데이션 + 미세 노이즈 플리커)
 *  9. 그레인 (해시 노이즈, 미드톤에서 강하게 — 필름 입자 특성)
 * 10. 원본과 uIntensity로 블렌드
 *
 * uTexture는 GL_TEXTURE_EXTERNAL_OES(카메라 실시간) 또는 GL_TEXTURE_2D(정적 사진)로
 * 바인딩되며, 두 경로 모두 이 쉐이더 하나를 공유한다.
 */
object FilmShader {

    /**
     * 정점 쉐이더 — 전체 화면 쿼드 + UV 전달.
     * SurfaceTexture ST 행렬은 fragment에서 한 번만 적용한다(이중 적용 방지).
     * 정적 사진 경로는 fragment에서 단위행렬이므로 원본 UV 그대로.
     */
    // GLSL은 trimIndent()로 다듬으므로 const가 아닌 val (trimIndent는 컴파일 상수가 아님)
    val VERTEX: String = """
        attribute vec4 aPosition;
        attribute vec4 aTexCoord;
        varying vec2 vTexCoord;
        void main() {
            vTexCoord = aTexCoord.xy;
            gl_Position = aPosition;
        }
    """.trimIndent()

    /**
     * 공용 프래그먼트 쉐이더.
     * 카메라 실시간 경로에서는 GL_TEXTURE_EXTERNAL_OES에 바인딩하면
     * 드라이버가 YUV→RGB 변환까지 알아서 해준다 — 행렬 변환 불필요.
     */
    val FRAGMENT_CORE: String = """
        precision mediump float;
        varying vec2 vTexCoord;

        uniform sampler2D uTexture;
        uniform float uExposure;
        uniform float uContrast;
        uniform float uSaturation;
        uniform vec3 uGain;
        uniform vec3 uLift;
        uniform float uFade;
        uniform float uHighlightLift;
        uniform float uHalation;
        uniform float uVignette;
        uniform float uGrain;
        uniform float uGrainSize;
        uniform float uSeed;
        uniform float uLeak;
        uniform vec3 uLeakColor;
        uniform vec2 uLeakPos;
        uniform float uIntensity;
        uniform vec2 uTexelScale;   // 그레인 입자 크기 보정 (뷰파인더 해상도 대비)
        uniform int uRotation;      // 뷰파인더 회전 보정 (0/90/180/270)
        uniform vec2 uCrop;         // 가로세로비 크롭 창 크기 (1,1 = 전체 사용)
        uniform mat4 uTexMatrix;    // SurfaceTexture ST 행렬 (정적 경로는 단위행렬)

        // 해시 노이즈 — 결정론적. 시드만 바꿔가며 그레인을 매 프레임 재생성
        float hash(vec2 p) {
            return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123);
        }

        vec3 applyFilm(vec3 c) {
            // 1. 노출
            c *= pow(2.0, uExposure);

            // 2. 대비 (0.5 기준 S자 아닌 선형 — 로필은 저대비)
            c = (c - 0.5) * uContrast + 0.5;

            // 3. 채널 틴트
            c *= uGain;

            // 4. 채도
            float luma = dot(clamp(c, 0.0, 1.5), vec3(0.299, 0.587, 0.114));
            c = mix(vec3(luma), c, uSaturation);

            // 5. 리프티드 블랙 — 어두운 값을 lift 쪽으로 밀어 올림
            c = mix(c, uLift + c * (1.0 - uLift), uFade * (1.0 - smoothstep(0.0, 0.5, luma)));

            // 6. 하이라이트 오버익스포즈 + 할레이션
            float hi = smoothstep(0.65, 1.0, luma);
            c += uHighlightLift * hi * vec3(1.0, 0.97, 0.88);
            c += uHalation * hi * hi * vec3(0.85, 0.18, 0.06);

            c = clamp(c, 0.0, 1.0);

            // 7. 비네팅
            float d = distance(vTexCoord, vec2(0.5));
            float vig = 1.0 - uVignette * smoothstep(0.38, 0.82, d);
            c *= vig;

            // 8. 라이트 릭 — 코너에서 지수 감쇠, 미세 플리커
            float ld = distance(vTexCoord, uLeakPos);
            float leakMask = uLeak * exp(-ld * 2.6);
            float flicker = 0.85 + 0.15 * hash(vec2(uSeed * 0.37, 3.1));
            c += uLeakColor * leakMask * flicker;

            // 9. 그레인 — 미드톤에서 가장 강함 (필름 입자 특성)
            vec2 gcoord = vTexCoord * uTexelScale * 220.0 * uGrainSize + vec2(uSeed);
            float n = hash(gcoord) - 0.5;
            float midWeight = 1.0 - abs(2.0 * luma - 1.0);
            c += n * uGrain * (0.35 + 0.65 * midWeight);

            return clamp(c, 0.0, 1.0);
        }

        // 뷰파인더 회전·크롭 보정: 화면 UV → 버퍼 UV
        vec2 toBufferUv(vec2 uv) {
            vec2 c = uv - 0.5;
            vec2 r;
            if (uRotation == 90) {
                r = vec2(c.y, -c.x);
            } else if (uRotation == 180) {
                r = vec2(-c.x, -c.y);
            } else if (uRotation == 270) {
                r = vec2(-c.y, c.x);
            } else {
                r = c;
            }
            return r * uCrop + 0.5;
        }

        void main() {
            vec3 src = texture2D(uTexture, toBufferUv(vTexCoord)).rgb;
            vec3 graded = applyFilm(src);
            gl_FragColor = vec4(mix(src, graded, uIntensity), 1.0);
        }
    """.trimIndent()

    /** 카메라 경로용: SurfaceTexture 변환 행렬을 샘플 UV에 적용 */
    private val MAIN_WITH_MATRIX = """
        void main() {
            vec2 uv = (uTexMatrix * vec4(toBufferUv(vTexCoord), 0.0, 1.0)).xy;
            vec3 src = texture2D(uTexture, uv).rgb;
            vec3 graded = applyFilm(src);
            gl_FragColor = vec4(mix(src, graded, uIntensity), 1.0);
        }
    """.trimIndent()

    /** 전치 카메라용: ST 행렬 전에 x 미러 — 거울상 뷰 */
    private val MAIN_WITH_MATRIX_MIRRORED = """
        void main() {
            vec2 t = toBufferUv(vTexCoord);
            vec2 uv = (uTexMatrix * vec4(1.0 - t.x, t.y, 0.0, 1.0)).xy;
            vec3 src = texture2D(uTexture, uv).rgb;
            vec3 graded = applyFilm(src);
            gl_FragColor = vec4(mix(src, graded, uIntensity), 1.0);
        }
    """.trimIndent()

    private fun mainBody(mirrorX: Boolean): String =
        if (mirrorX) MAIN_WITH_MATRIX_MIRRORED else MAIN_WITH_MATRIX

    /** FRAGMENT_CORE에서 기본 main 블록을 제거한 공통 부분 (uniform·함수 정의) */
    private fun coreWithoutMain(): String =
        FRAGMENT_CORE.substringBefore("void main() {")

    /*
     * 카메라 실시간 경로용 OES 쉐이더.
     * 변경 전 정책: 카메라 경로도 sampler2D + 단위행렬 main — GL_TEXTURE_EXTERNAL_OES를
     *   sampler2D로 샘플링하는 것은 미정의 동작(삼성 등 실기기 검은 화면),
     *   SurfaceTexture ST 행렬 미적용으로 Y/X 방향 뒤틀림 위험.
     * 변경 후 정책: #extension GL_OES_EGL_image_external + samplerExternalOES,
     *   샘플 UV에 uTexMatrix 적용. 전치 카메라는 fragmentCameraMirrored()로 x 미러.
     * 변경 이유: 뷰파인더 기본 관행(OES sampler, ST 행렬, 셀피 미러) 미충족 수정.
     * 영향 범위: 실시간 뷰파인더만 해당. 정적 편집(sampler2D + GL_TEXTURE_2D)은 불변.
     */
    fun fragmentCamera(): String =
        "#extension GL_OES_EGL_image_external : require\n" +
            coreWithoutMain()
                .replace("uniform sampler2D uTexture;", "uniform samplerExternalOES uTexture;") +
            mainBody(mirrorX = false)

    /** 전치(셀피) 카메라 뷰파인더: ST 행렬과 함께 x 미러 — 거울상 뷰, 저장은 원본 유지 */
    fun fragmentCameraMirrored(): String =
        "#extension GL_OES_EGL_image_external : require\n" +
            coreWithoutMain()
                .replace("uniform sampler2D uTexture;", "uniform samplerExternalOES uTexture;") +
            mainBody(mirrorX = true)

    /** 호환 별칭 — 카메라 경로 기본(후면) */
    fun fragmentExternal(): String = fragmentCamera()
}