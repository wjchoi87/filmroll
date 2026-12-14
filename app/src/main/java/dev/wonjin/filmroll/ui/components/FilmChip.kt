package dev.wonjin.filmroll.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.wonjin.filmroll.R
import dev.wonjin.filmroll.filter.FilmStock
import dev.wonjin.filmroll.ui.theme.FilmAmber
import dev.wonjin.filmroll.ui.theme.FilmCream
import dev.wonjin.filmroll.ui.theme.FilmMuted

/**
 * 필름 선택 칩 — 카메라/편집 화면 공용.
 * 스워치 점 + 필름명, Pro 잠김 자물쇠 표시.
 * 선택되면 1.05배 커지고 테두리가amber로 강조된다 (다이얼 회전 느낌).
 */
@Composable
fun FilmChip(
    film: FilmStock,
    selected: Boolean,
    locked: Boolean,
    onSelect: () -> Unit,
) {
    val scale by animateFloatAsState(if (selected) 1.05f else 1f, label = "chipScale")
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .scale(scale)
            .clickable { onSelect() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                Modifier
                    .size(10.dp)
                    .background(Color(film.swatch), CircleShape)
                    .border(0.5.dp, FilmMuted, CircleShape),
            )
            /*
             * 이름은 항상 한 줄 (요구사항 2026-12-08 "이름이 길어도 밑으로 내려가지 않게").
             * 변경 전 정책: 줄 수 제한 없음 — 긴 이름(CineStill 800T 등)이 두 줄로 꺾여
             *   그 칩만 높아지고 다이얼 줄 높이가 흔들렸다.
             * 변경 후 정책: 한 줄 고정, 칩 폭을 넘으면 끝을 "…"로 줄인다.
             *   폭 상한은 카메라 다이얼 칸(96dp)에서 패딩·스워치·자물쇠를 뺀 값.
             * 영향 범위: 카메라 다이얼·편집 화면 필름 칩 이름 표시만.
             */
            Text(
                film.name,
                color = if (selected) FilmAmber else FilmCream,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                fontSize = 12.sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = if (locked) 44.dp else 60.dp),
            )
            if (locked) {
                Icon(
                    Icons.Filled.Lock,
                    contentDescription = stringResource(R.string.cd_pro_only),
                    tint = FilmMuted,
                    modifier = Modifier.size(11.dp),
                )
            }
        }
        /*
         * 칩 표시 — 필름 이름만 (요구사항 2026-12-08 "필터 이름만 표시, ISO 같은 거 빼").
         * 변경 전 정책: 이름 아래에 "ISO 400" 보조 줄 표시.
         * 변경 후 정책: 스워치 점 + 이름(+잠금 아이콘)만 표시.
         * 변경 이유: 다이얼이 복잡해 보이고 ISO는 선택에 필요 없는 정보.
         * 영향 범위: 카메라 다이얼·편집 화면 필름 칩 표시만.
         */
    }
}