package dev.wonjin.filmroll

import android.app.Application
import com.google.android.gms.ads.MobileAds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class FilmRollApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // AdMob SDK 초기화 (테스트/실 ID는 AdIds가 빌드 타입별로 분기)
        MobileAds.initialize(this) {}

        // debug 빌드: QA 편의를 위해 Pro를 해금 상태로 시작한다
        if (BuildConfig.DEBUG) {
            val scope = CoroutineScope(Dispatchers.Main.immediate)
            scope.launch {
                container.settings.setProUnlocked(true)
            }
        }
    }
}