package dev.wonjin.filmroll

import android.content.Context
import dev.wonjin.filmroll.data.ads.AdsController
import dev.wonjin.filmroll.data.repo.PhotoRepository
import dev.wonjin.filmroll.data.store.SettingsStore
import dev.wonjin.filmroll.editor.FilmProcessor

/**
 * 앱 전역 의존성 컨테이너.
 *
 * 단일 Activity 앱이라 DI 프레임워크 없이 Applicationscoped 수동 구성으로 충분하다.
 * proManager는 Activity 연결 시점에 만들어진다 (Billing은 Activity lifecycle과 묶임).
 */
class AppContainer(private val context: Context) {
    val settings = SettingsStore(context)
    val repository = PhotoRepository(context)
    val filmProcessor = FilmProcessor()
    val ads = AdsController(context)
}