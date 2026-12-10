package dev.wonjin.filmroll.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 필름 카탈로그·파라미터 안전성 단위 테스트.
 * (GL 렌더링 자체는 에뮬레이터/QA 영역 — 여기서는 데이터 불변식만 검증)
 */
class FilmCatalogTest {

    @Test
    fun `필름 10종 id는 전부 고유하다`() {
        val ids = FilmCatalog.ALL.map { it.id }
        assertEquals(ids.size, ids.distinct().size)
    }

    @Test
    fun `무료 필름은 4종 pro 필름은 6종`() {
        assertEquals(4, FilmCatalog.FREE.size)
        assertEquals(6, FilmCatalog.PRO_ONLY.size)
        assertEquals(10, FilmCatalog.ALL.size)
    }

    @Test
    fun `무료 필름 id에 cinestill이 없다`() {
        assertFalse(FilmCatalog.FREE.any { it.id == "cinestill800t" })
    }

    @Test
    fun `unknown id는 기본 필름으로 폴백`() {
        assertEquals(FilmCatalog.ALL.first().id, FilmCatalog.byId("no-such-film").id)
    }

    @Test
    fun `pro 잠금은 pro 해금으로만 풀린다`() {
        val pro = FilmCatalog.PRO_ONLY.first()
        assertFalse(FilmCatalog.isUnlocked(pro, pro = false))
        assertTrue(FilmCatalog.isUnlocked(pro, pro = true))
        assertTrue(FilmCatalog.isUnlocked(FilmCatalog.FREE.first(), pro = false))
    }

    @Test
    fun `sanitized는 이상값을 범위로 모은다`() {
        val crazy = FilmParams(
            exposure = 99f,
            contrast = -5f,
            saturation = 50f,
            grain = 3f,
            vignette = -1f,
            fade = 2f,
        )
        val s = crazy.sanitized()
        assertEquals(2f, s.exposure)
        assertEquals(0.2f, s.contrast)
        assertEquals(3f, s.saturation)
        assertEquals(0.5f, s.grain)
        assertEquals(0f, s.vignette)
        assertEquals(1f, s.fade)
    }

    @Test
    fun `clampIntensity는 0부터 1 사이로 모은다`() {
        assertEquals(0f, FilmCatalog.clampIntensity(-3f))
        assertEquals(0.4f, FilmCatalog.clampIntensity(0.4f))
        assertEquals(1f, FilmCatalog.clampIntensity(7f))
    }

    @Test
    fun `모든 필름의 파라미터는 sanitized 후에도 유효 범위다`() {
        for (film in FilmCatalog.ALL) {
            val p = film.params.sanitized()
            assertTrue("${film.id} exposure", p.exposure in -2f..2f)
            assertTrue("${film.id} contrast", p.contrast in 0.2f..3f)
            assertTrue("${film.id} saturation", p.saturation in 0f..3f)
            assertTrue("${film.id} grain", p.grain in 0f..0.5f)
            assertTrue("${film.id} vignette", p.vignette in 0f..1f)
        }
    }
}