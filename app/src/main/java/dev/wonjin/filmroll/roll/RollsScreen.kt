package dev.wonjin.filmroll.roll

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.wonjin.filmroll.FilmRollApp
import dev.wonjin.filmroll.R
import dev.wonjin.filmroll.data.db.RollWithCount
import dev.wonjin.filmroll.ui.components.AdBanner
import dev.wonjin.filmroll.ui.theme.FilmAmber
import dev.wonjin.filmroll.ui.theme.FilmCream
import dev.wonjin.filmroll.ui.theme.FilmMuted
import dev.wonjin.filmroll.ui.theme.FilmSurface
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 필름 롤 목록 — 촬영 세션별 그룹.
 * 하단에 배너 광고 (수익 지면).
 */
@Composable
fun RollsScreen(
    onOpenRoll: (Long) -> Unit,
    onOpenCamera: () -> Unit,
) {
    val app = LocalContext.current.applicationContext as FilmRollApp
    val viewModel: RollsViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val rolls by viewModel.rollList.collectAsState()
    var pendingDelete by remember { mutableStateOf<RollWithCount?>(null) }
    var pendingRename by remember { mutableStateOf<RollWithCount?>(null) }

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "FILM ROLLS",
                color = FilmAmber,
                fontWeight = FontWeight.Black,
                fontSize = 16.sp,
                letterSpacing = 4.sp,
            )
            Spacer(Modifier.weight(1f))
            Text(
                stringResource(R.string.rolls_count, rolls.size),
                color = FilmMuted,
                fontSize = 12.sp,
            )
            Spacer(Modifier.width(12.dp))
            /*
             * 새 롤 버튼 (제품 결정 2026-12-09 "36컷 자동 넘김 + 새 롤 버튼").
             * 다음 촬영부터 새 롤에 담긴다. 최근 롤이 비어 있으면 빈 롤을 또 만들지 않고 안내만 한다.
             * 영향 범위: 롤 목록 헤더 + 다음 저장 롤 선택.
             */
            val toastCtx = LocalContext.current
            Text(
                stringResource(R.string.rolls_new_button),
                color = FilmAmber,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                modifier = Modifier
                    .background(FilmSurface, androidx.compose.foundation.shape.RoundedCornerShape(50))
                    .clickable {
                        viewModel.startNewRoll { created ->
                            android.widget.Toast.makeText(
                                toastCtx,
                                toastCtx.getString(
                                    if (created) R.string.toast_new_roll_created
                                    else R.string.toast_empty_roll_ready
                                ),
                                android.widget.Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }

        if (rolls.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Filled.CameraAlt, null, tint = FilmMuted)
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.rolls_empty_message), color = FilmMuted, fontSize = 14.sp)
                    Spacer(Modifier.height(16.dp))
                    Text(
                        stringResource(R.string.rolls_start_first),
                        color = FilmAmber,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { onOpenCamera() },
                    )
                }
            }
        } else {
            // edge-to-edge: 하단 내비게이션 바 inset은 바로 아래 AdBanner가 처리한다
            // (목록에도 더하면 배너 위에 빈 띠가 생긴다 — 2026-12-09)
            LazyColumn(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 16.dp, end = 16.dp, top = 8.dp,
                    bottom = 8.dp,
                ),
            ) {
                items(rolls, key = { it.id }) { roll ->
                    RollRow(
                        roll = roll,
                        onClick = { onOpenRoll(roll.id) },
                        onLongClick = { pendingRename = roll },
                        onDelete = { pendingDelete = roll },
                    )
                }
            }
        }

        AdBanner(Modifier.fillMaxWidth())
    }

    // 롤 이름 변경 (롱터치)
    pendingRename?.let { roll ->
        RenameRollDialog(
            current = roll.title,
            onConfirm = { viewModel.renameRoll(roll.id, it); pendingRename = null },
            onDismiss = { pendingRename = null },
        )
    }

    // 롤 삭제 확인
    pendingDelete?.let { roll ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = FilmSurface,
            title = { Text(stringResource(R.string.dialog_delete_roll_title), color = FilmCream) },
            text = {
                Text(
                    stringResource(R.string.dialog_delete_roll_message, roll.title, roll.photoCount),
                    color = FilmMuted,
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    viewModel.deleteRoll(roll.id)
                    pendingDelete = null
                }) { Text(stringResource(R.string.action_delete), color = Color(0xFFC4553B)) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.action_cancel), color = FilmMuted)
                }
            },
        )
    }
}

/*
 * 롤 이름 변경 창 — 롤 목록 행·롤 상세 제목 롱터치 공용 (요구사항 2026-12-09).
 * 빈 이름이면 저장 버튼 비활성, 최대 ROLL_TITLE_MAX자.
 */
@Composable
internal fun RenameRollDialog(
    current: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val max = dev.wonjin.filmroll.data.repo.PhotoRepository.ROLL_TITLE_MAX
    var text by remember { mutableStateOf(current) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FilmSurface,
        title = { Text(stringResource(R.string.dialog_rename_roll_title), color = FilmCream) },
        text = {
            androidx.compose.material3.OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(max) },
                singleLine = true,
                supportingText = { Text("${text.length} / $max", color = FilmMuted) },
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedTextColor = FilmCream,
                    unfocusedTextColor = FilmCream,
                    focusedBorderColor = FilmAmber,
                    cursorColor = FilmAmber,
                ),
            )
        },
        confirmButton = {
            androidx.compose.material3.TextButton(
                onClick = { onConfirm(text) },
                enabled = text.isNotBlank(),
            ) { Text(stringResource(R.string.action_save), color = if (text.isNotBlank()) FilmAmber else FilmMuted) }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = FilmMuted)
            }
        },
    )
}

@Composable
private fun RollRow(
    roll: RollWithCount,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    Row(
        Modifier
            .fillMaxWidth()
            .background(FilmSurface, androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
            // 탭 = 열기, 롱터치 = 이름 변경 (요구사항 2026-12-09)
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                    onLongClick()
                },
            )
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 필름 프레임 미니 썸네일 (역할: 시각적 앵커)
        Box(
            Modifier
                .width(44.dp)
                .height(30.dp)
                .background(Color(0xFF2A2521), androidx.compose.foundation.shape.RoundedCornerShape(4.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "${roll.photoCount}",
                color = FilmAmber,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
            )
        }
        Spacer(Modifier.width(14.dp))
        /*
         * 컷수 표시 (요구사항 2026-12-09 "전체 롤 컷수와 남은 컷수").
         * 변경 전 정책: 사진 수만 표시.
         * 변경 후 정책: "찍은 수 / 36컷" + "남은 N컷"(다 찼으면 "다 찍은 롤").
         * 영향 범위: 롤 목록 표시만.
         */
        val size = dev.wonjin.filmroll.data.repo.PhotoRepository.ROLL_SIZE
        val left = (size - roll.photoCount).coerceAtLeast(0)
        val datePattern = stringResource(R.string.roll_date_pattern)
        val statusText = if (left > 0) stringResource(R.string.roll_shots_left, left)
        else stringResource(R.string.roll_shots_full)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(roll.title, color = FilmCream, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.roll_shots_progress, roll.photoCount, size),
                    color = FilmMuted,
                    fontSize = 12.sp,
                )
            }
            Text(
                "$statusText · ${dateFormat(roll.createdAt, datePattern)}",
                color = if (left > 0) FilmAmber.copy(alpha = 0.8f) else FilmMuted,
                fontSize = 11.sp,
            )
        }
        IconButton(onDelete) {
            Icon(Icons.Filled.Delete, stringResource(R.string.action_delete), tint = FilmMuted)
        }
    }
}

private fun dateFormat(ts: Long, pattern: String): String =
    SimpleDateFormat(pattern, Locale.getDefault()).format(Date(ts))