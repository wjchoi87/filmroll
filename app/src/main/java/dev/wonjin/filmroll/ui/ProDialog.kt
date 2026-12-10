package dev.wonjin.filmroll.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.wonjin.filmroll.FilmRollApp
import dev.wonjin.filmroll.ui.theme.FilmAmber
import dev.wonjin.filmroll.ui.theme.FilmCream
import dev.wonjin.filmroll.ui.theme.FilmMuted
import dev.wonjin.filmroll.ui.theme.FilmSurface

/**
 * FilmRoll Pro 판매 다이얼로그.
 *
 * 가격/상품 ID는 Play 콘솔의 filmroll_pro와 1:1. 실제 결제는 ProManager가 처리하고
 * 상태는 DataStore(proUnlocked)가 기억한다.
 */
@Composable
fun ProDialog(
    app: FilmRollApp,
    onDismiss: () -> Unit,
    onPurchase: () -> Boolean,
) {
    val proUnlocked by rememberProUnlocked(app)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FilmSurface,
        shape = RoundedCornerShape(16.dp),
        title = {
            Text(
                if (proUnlocked) "FilmRoll Pro 사용 중" else "FilmRoll Pro",
                color = FilmAmber,
                fontWeight = FontWeight.Black,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "필름 10종 전부 해금 + 전면 광고 제거",
                    color = FilmCream,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
                ProBullet("CineStill 800T · Ektar 100 · Velvia 50")
                ProBullet("Agfa Vista 200 · Ultramax 400 · SX-70")
                ProBullet("전면 광고 영구 제거 (1회 결제, 구독 아님)")
                if (proUnlocked) {
                    Text(
                        "모든 필름이 열려 있다. 감사합니다.",
                        color = FilmMuted,
                        fontSize = 12.sp,
                    )
                }
            }
        },
        confirmButton = {
            if (!proUnlocked) {
                TextButton(onClick = { onPurchase() }) {
                    Text("구매하기", color = FilmAmber, fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("닫기", color = FilmMuted)
            }
        },
    )
}

@Composable
private fun ProBullet(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("·", color = FilmAmber, fontSize = 15.sp)
        Text(text, color = FilmCream.copy(alpha = 0.85f), fontSize = 13.sp)
    }
}