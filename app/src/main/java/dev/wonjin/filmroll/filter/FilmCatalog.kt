package dev.wonjin.filmroll.filter

import androidx.annotation.StringRes
import dev.wonjin.filmroll.R
import kotlin.math.max
import kotlin.math.min

/**
 * 필름 한 종의 색상·질감 파라미터.
 *
 * 값은 쉐이더([FilmShader]) 유니폼으로 그대로 전달된다.
 * - exposure: 2^배 노출 보정 (-1..1 정도)
 * - contrast: 0.5 기준 대비 배수
 * - saturation: 0 = 흑백, 1 = 원본, >1 = 채도 부스트
 * - gain: 채널별 틴트 승수 (필름 고유의 색 편향)
 * - lift: 리프티드 블랙 — 검은색이 앉을 채널별 하한 (로필 무드)
 * - fade: 리프티드 블랙 강도 (0=순검 유지, 1=완전 리프트)
 * - highlightLift: 하이라이트 오버익스포즈 강도
 * - halation:cinestill 류의 붉은 할레이션 글로우
 * - vignette: 가장자리 어둡게 (0..1)
 * - grain/grainSize: 그레인 강도와 입자 크기 (ISO가 낮을수록 고르고 조밀하게)
 * - leak/leakColor/leakPos: 라이트 릭 강도·색·위치 (0=끔)
 */
data class FilmParams(
    val exposure: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val gainR: Float = 1f,
    val gainG: Float = 1f,
    val gainB: Float = 1f,
    val liftR: Float = 0.02f,
    val liftG: Float = 0.02f,
    val liftB: Float = 0.03f,
    val fade: Float = 0.08f,
    val highlightLift: Float = 0.06f,
    val halation: Float = 0f,
    val vignette: Float = 0.25f,
    val grain: Float = 0.08f,
    val grainSize: Float = 1f,
    val leak: Float = 0f,
    val leakR: Float = 1f,
    val leakG: Float = 0.5f,
    val leakB: Float = 0.2f,
    val leakX: Float = 0.9f,
    val leakY: Float = 0.15f,
) {
    /** 유니폼/clamp 없는 이상값이 렌더를 깨지 않도록 범위로 모아준다. */
    fun sanitized(): FilmParams = copy(
        exposure = exposure.coerceIn(-2f, 2f),
        contrast = contrast.coerceIn(0.2f, 3f),
        saturation = saturation.coerceIn(0f, 3f),
        gainR = gainR.coerceIn(0f, 3f),
        gainG = gainG.coerceIn(0f, 3f),
        gainB = gainB.coerceIn(0f, 3f),
        liftR = liftR.coerceIn(0f, 0.5f),
        liftG = liftG.coerceIn(0f, 0.5f),
        liftB = liftB.coerceIn(0f, 0.5f),
        fade = fade.coerceIn(0f, 1f),
        highlightLift = highlightLift.coerceIn(0f, 1f),
        halation = halation.coerceIn(0f, 1f),
        vignette = vignette.coerceIn(0f, 1f),
        grain = grain.coerceIn(0f, 0.5f),
        grainSize = grainSize.coerceIn(0.25f, 4f),
        leak = leak.coerceIn(0f, 1f),
        leakX = leakX.coerceIn(-1f, 2f),
        leakY = leakY.coerceIn(-1f, 2f),
    )
}

/** 앱에 수록된 필름 한 종. 프리셋 메타 + 필터 파라미터. */
data class FilmStock(
    val id: String,
    /** UI에 표시할 이름 (예: "Portra 400") */
    val name: String,
    /** 제조사/브랜드 뉘앙스 (예: "Kodak") */
    val brand: String,
    val iso: Int,
    /** Pro(유료) 전용 여부 — 무료는 4종 */
    val pro: Boolean,
    /** 한 줄 설명 리소스 (필터 선택 화면) */
    @param:StringRes val taglineRes: Int,
    /** 칩/스워치 색상 (ARGB) — 해당 필름 대표 톤 */
    val swatch: Long,
    val params: FilmParams,
)

/**
 * 필름 카탈로그. 실제 필름의 색.rendering 특성을 참고해 조정했다.
 * 무료: Portra 400 / Superia 400 / Gold 200 / HP5 (흑백)
 * Pro: Cinestill 800T / Ektar 100 / Velvia 50 / Vista 200 / Ultramax 400 / SX-70
 */
object FilmCatalog {

    val ALL: List<FilmStock> = listOf(
        FilmStock(
            id = "portra400",
            name = "Portra 400",
            brand = "Kodak",
            iso = 400,
            pro = false,
            taglineRes = R.string.film_tagline_portra400,
            swatch = 0xFFE3C9A7,
            params = FilmParams(
                exposure = 0.10f,
                contrast = 0.94f,
                saturation = 0.92f,
                gainR = 1.05f, gainG = 1.00f, gainB = 0.93f,
                liftR = 0.035f, liftG = 0.030f, liftB = 0.035f,
                fade = 0.10f,
                highlightLift = 0.10f,
                vignette = 0.18f,
                grain = 0.055f, grainSize = 0.9f,
            ),
        ),
        FilmStock(
            id = "superia400",
            name = "Superia 400",
            brand = "Fujifilm",
            iso = 400,
            pro = false,
            taglineRes = R.string.film_tagline_superia400,
            swatch = 0xFF9FBF8F,
            params = FilmParams(
                exposure = 0.06f,
                contrast = 1.08f,
                saturation = 1.18f,
                gainR = 0.97f, gainG = 1.04f, gainB = 1.02f,
                liftR = 0.020f, liftG = 0.028f, liftB = 0.030f,
                fade = 0.06f,
                highlightLift = 0.05f,
                vignette = 0.22f,
                grain = 0.075f, grainSize = 1.0f,
                leak = 0.0f,
            ),
        ),
        FilmStock(
            id = "gold200",
            name = "Gold 200",
            brand = "Kodak",
            iso = 200,
            pro = false,
            taglineRes = R.string.film_tagline_gold200,
            swatch = 0xFFE8C878,
            params = FilmParams(
                exposure = 0.14f,
                contrast = 1.02f,
                saturation = 1.08f,
                gainR = 1.10f, gainG = 1.02f, gainB = 0.85f,
                liftR = 0.030f, liftG = 0.025f, liftB = 0.020f,
                fade = 0.08f,
                highlightLift = 0.12f,
                vignette = 0.20f,
                grain = 0.06f, grainSize = 0.85f,
            ),
        ),
        FilmStock(
            id = "hp5",
            name = "HP5 Plus",
            brand = "Ilford",
            iso = 400,
            pro = false,
            taglineRes = R.string.film_tagline_hp5,
            swatch = 0xFFB8B4AE,
            params = FilmParams(
                exposure = 0.05f,
                contrast = 1.12f,
                saturation = 0f,
                liftR = 0.030f, liftG = 0.030f, liftB = 0.032f,
                fade = 0.09f,
                highlightLift = 0.10f,
                vignette = 0.26f,
                grain = 0.12f, grainSize = 1.05f,
            ),
        ),
        FilmStock(
            id = "cinestill800t",
            name = "CineStill 800T",
            brand = "CineStill",
            iso = 800,
            pro = true,
            taglineRes = R.string.film_tagline_cinestill800t,
            swatch = 0xFF6E86B8,
            params = FilmParams(
                exposure = -0.05f,
                contrast = 1.05f,
                saturation = 1.02f,
                gainR = 1.02f, gainG = 1.00f, gainB = 1.12f,
                liftR = 0.025f, liftG = 0.028f, liftB = 0.045f,
                fade = 0.10f,
                highlightLift = 0.08f,
                halation = 0.55f,
                vignette = 0.30f,
                grain = 0.10f, grainSize = 1.15f,
            ),
        ),
        FilmStock(
            id = "ektar100",
            name = "Ektar 100",
            brand = "Kodak",
            iso = 100,
            pro = true,
            taglineRes = R.string.film_tagline_ektar100,
            swatch = 0xFFD96A4A,
            params = FilmParams(
                exposure = 0.02f,
                contrast = 1.15f,
                saturation = 1.32f,
                gainR = 1.08f, gainG = 1.00f, gainB = 0.96f,
                liftR = 0.015f, liftG = 0.015f, liftB = 0.020f,
                fade = 0.04f,
                highlightLift = 0.05f,
                vignette = 0.20f,
                grain = 0.035f, grainSize = 0.6f,
            ),
        ),
        FilmStock(
            id = "velvia50",
            name = "Velvia 50",
            brand = "Fujifilm",
            iso = 50,
            pro = true,
            taglineRes = R.string.film_tagline_velvia50,
            swatch = 0xFF4FA35C,
            params = FilmParams(
                exposure = -0.02f,
                contrast = 1.22f,
                saturation = 1.42f,
                gainR = 1.10f, gainG = 1.06f, gainB = 0.92f,
                liftR = 0.012f, liftG = 0.018f, liftB = 0.015f,
                fade = 0.03f,
                highlightLift = 0.04f,
                vignette = 0.18f,
                grain = 0.03f, grainSize = 0.5f,
            ),
        ),
        FilmStock(
            id = "vista200",
            name = "Vista 200",
            brand = "Agfa",
            iso = 200,
            pro = true,
            taglineRes = R.string.film_tagline_vista200,
            swatch = 0xFFC9AFC0,
            params = FilmParams(
                exposure = 0.12f,
                contrast = 0.88f,
                saturation = 0.85f,
                gainR = 1.04f, gainG = 0.99f, gainB = 1.05f,
                liftR = 0.055f, liftG = 0.045f, liftB = 0.055f,
                fade = 0.16f,
                highlightLift = 0.14f,
                vignette = 0.16f,
                grain = 0.05f, grainSize = 0.9f,
                leak = 0.10f, leakR = 1.0f, leakG = 0.55f, leakB = 0.35f,
                leakX = 0.05f, leakY = 0.2f,
            ),
        ),
        FilmStock(
            id = "ultramax400",
            name = "Ultramax 400",
            brand = "Kodak",
            iso = 400,
            pro = true,
            taglineRes = R.string.film_tagline_ultramax400,
            swatch = 0xFFE0A83E,
            params = FilmParams(
                exposure = 0.08f,
                contrast = 1.10f,
                saturation = 1.12f,
                gainR = 1.06f, gainG = 1.01f, gainB = 0.90f,
                liftR = 0.025f, liftG = 0.022f, liftB = 0.022f,
                fade = 0.07f,
                highlightLift = 0.09f,
                vignette = 0.22f,
                grain = 0.08f, grainSize = 1.0f,
            ),
        ),
        FilmStock(
            id = "sx70",
            name = "SX-70",
            brand = "Polaroid",
            iso = 640,
            pro = true,
            taglineRes = R.string.film_tagline_sx70,
            swatch = 0xFFD8CFC0,
            params = FilmParams(
                exposure = 0.10f,
                contrast = 0.85f,
                saturation = 0.80f,
                gainR = 1.03f, gainG = 1.00f, gainB = 1.02f,
                liftR = 0.085f, liftG = 0.080f, liftB = 0.090f,
                fade = 0.22f,
                highlightLift = 0.16f,
                vignette = 0.42f,
                grain = 0.06f, grainSize = 1.1f,
                leak = 0.16f, leakR = 1.0f, leakG = 0.6f, leakB = 0.3f,
                leakX = 0.95f, leakY = 0.85f,
            ),
        ),
    )

    fun byId(id: String): FilmStock = ALL.firstOrNull { it.id == id } ?: ALL.first()

    val FREE: List<FilmStock> get() = ALL.filter { !it.pro }
    val PRO_ONLY: List<FilmStock> get() = ALL.filter { it.pro }

    /** 무료/Pro 접근 판정. Pro 구매 시 전부 해금. */
    fun isUnlocked(film: FilmStock, pro: Boolean): Boolean = !film.pro || pro

    /** clamp 없이 들어온 intensity(0..1)를 안전 범위로. */
    fun clampIntensity(v: Float): Float = max(0f, min(1f, v))
}