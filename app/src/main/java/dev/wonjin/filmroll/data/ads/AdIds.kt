package dev.wonjin.filmroll.data.ads

import dev.wonjin.filmroll.BuildConfig

/**
 * 광고 단위 ID.
 *
 * 설계 원칙 (공통):
 * - 디버그 빌드는 무조건 구글 공식 테스트 ID를 쓴다. 개발 중 자기 광고를 클릭해
 *   애드몹 계정이 정지되는 사고를 원천 차단한다.
 * - 실제 ID가 아직 비어 있으면 릴리즈 빌드에서도 테스트 ID로 폴백한다.
 *
 * 주의: 실제 ID가 빈 상태로 스토어에 올리면 그 자리는 수익 0이다.
 * 배포 전 반드시 REAL_* 값을 채울 것.
 */
object AdIds {

    // 애드몹 콘솔에서 발급받아 채운다. 비어 있으면 테스트 ID로 폴백.
    private const val REAL_BANNER = "ca-app-pub-9020549507076205/1888299600"
    private const val REAL_INTERSTITIAL = "ca-app-pub-9020549507076205/9764413485"

    // 구글 공식 테스트 ID (고정값, 변경 금지)
    private const val TEST_BANNER = "ca-app-pub-3940256099942544/6300978111"
    private const val TEST_INTERSTITIAL = "ca-app-pub-3940256099942544/1033173712"

    val banner: String get() = pick(REAL_BANNER, TEST_BANNER)
    val interstitial: String get() = pick(REAL_INTERSTITIAL, TEST_INTERSTITIAL)

    /** 실제 ID가 하나라도 비어 있는지. 배포 전 점검용. */
    val hasRealIds: Boolean
        get() = REAL_BANNER.isNotBlank() && REAL_INTERSTITIAL.isNotBlank()

    private fun pick(real: String, test: String): String =
        if (BuildConfig.DEBUG || real.isBlank()) test else real
}