package dev.wonjin.filmroll.data.ads

import android.app.Activity
import android.content.Context
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback

/**
 * 전면 광고 관리.
 *
 * 정책:
 * - 촬영/편집 결과를 갤러리에 내보낼 때마다 카운업, [INTERSTITIAL_EVERY]번째에 1회 노출.
 *   (매번 띄우면 이탈 직전 광고가 되어 평점이 깎인다 — 경쟁 앱 대부분이 쓰는 간격)
 * - Pro 구매자는 노출 안 함 (호출부가 proUnlocked로 걸러 준다).
 * - 광고가 없으면 조용히 패스 — 사용자 흐름 절대 막지 않는다.
 */
class AdsController(private val context: Context) {

    private var interstitial: InterstitialAd? = null
    private var loading = false
    private var exportsSinceAd = 0

    val request: AdRequest = AdRequest.Builder().build()

    fun preloadInterstitial() {
        if (interstitial != null || loading) return
        loading = true
        InterstitialAd.load(context, AdIds.interstitial, request,
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    loading = false
                    interstitial = ad
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    loading = false
                }
            })
    }

    /**
     * 내보내기 1회 기록. 임계 도달 시 전면 광고를 띄우고 true,
     * 띄울 광고가 없거나 임계 전이면 false를 돌려준다 (호출부는 결과와 무관하게 진행).
     */
    fun onExported(activity: Activity, showIfReady: Boolean): Boolean {
        exportsSinceAd++
        if (!showIfReady || exportsSinceAd < INTERSTITIAL_EVERY) return false
        val ad = interstitial ?: run {
            preloadInterstitial()
            return false
        }
        exportsSinceAd = 0
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                interstitial = null
                preloadInterstitial()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                interstitial = null
                preloadInterstitial()
            }
        }
        ad.show(activity)
        return true
    }

    private companion object {
        /** 몇 번 내보낼 때마다 전면 광고를 1회 띄울지 */
        const val INTERSTITIAL_EVERY = 3
    }
}