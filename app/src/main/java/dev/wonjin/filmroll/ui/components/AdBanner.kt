package dev.wonjin.filmroll.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import dev.wonjin.filmroll.data.ads.AdIds

/**
 * 애드몹 배너 (ANR 안전: AndroidView + AdView가 lifecycle resume/pause를 자체 처리).
 * 롤 목록 하단에 고정 노출 — 카메라 뷰파인더에는 올리지 않는다 (전용률 훼손).
 */
/*
 * edge-to-edge 대응 (버그 보고 2026-12-09 "광고에 내비게이션 바 겹쳐").
 * 변경 전 정책: 배너를 화면 맨 아래에 그대로 붙임 — enableEdgeToEdge 상태라
 *   제스처/버튼 내비게이션 바가 배너 위를 덮었다 (롤 목록·롤 상세).
 * 변경 후 정책: 배너 아래에 내비게이션 바 높이만큼 여백을 둔다. 배너를 쓰는 화면은
 *   따로 inset을 계산할 필요 없이 화면 맨 아래에 이 컴포넌트를 두면 된다.
 * 영향 범위: 배너가 들어가는 모든 화면의 하단 배치.
 *
 * 배너 폭 단위 수정 (버그 보고 2026-12-09 "롤 상세 광고에 왼쪽 패딩").
 * 변경 전 정책: 적응형 배너 크기 함수에 화면 폭을 px로 넘김 — 이 함수는 dp를 받는다.
 *   px(예: 1200)를 dp로 해석해 실제 화면과 맞지 않는 크기로 요청됐고, 받은 광고가
 *   칸 왼쪽에 붙어 그려져 왼쪽 여백처럼 보였다.
 * 변경 후 정책: px ÷ density = dp로 넘기고, 배너를 칸 가운데에 둔다.
 * 영향 범위: 배너를 쓰는 모든 화면(롤 목록·롤 상세)의 광고 크기·위치.
 */
@Composable
fun AdBanner(modifier: Modifier = Modifier) {
    Box(
        modifier.navigationBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        AndroidView(
            factory = { ctx ->
                AdView(ctx).apply {
                    val dm = ctx.resources.displayMetrics
                    setAdSize(
                        AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(
                            ctx,
                            (dm.widthPixels / dm.density).toInt(),
                        )
                    )
                    adUnitId = AdIds.banner
                    loadAd(com.google.android.gms.ads.AdRequest.Builder().build())
                }
            },
            modifier = Modifier.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally),
        )
    }
}
