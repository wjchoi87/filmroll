package dev.wonjin.filmroll.editor

import android.app.Activity
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.wonjin.filmroll.FilmRollApp
import dev.wonjin.filmroll.R
import dev.wonjin.filmroll.filter.FilmCatalog
import dev.wonjin.filmroll.ui.components.FilmChip
import dev.wonjin.filmroll.ui.theme.FilmAmber
import dev.wonjin.filmroll.ui.theme.FilmCream
import dev.wonjin.filmroll.ui.theme.FilmMuted
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 갤러리에서 사진 골라 필름 입히는 편집 화면.
 *
 * @param initialUri 공유 인텐트 등으로 들어온 사진 (null이면 피커부터)
 */
@Composable
fun EditScreen(
    initialUri: Uri?,
    onBack: () -> Unit,
    onOpenPro: () -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as FilmRollApp
    val viewModel: EditorViewModel =
        androidx.lifecycle.viewmodel.compose.viewModel { EditorViewModel(app) }

    val uri by viewModel.sourceUri.collectAsState()
    val original by viewModel.original.collectAsState()
    val processed by viewModel.processed.collectAsState()
    val selectedFilm by viewModel.selectedFilm.collectAsState()
    val intensity by viewModel.intensity.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val message by viewModel.message.collectAsState()

    val proUnlocked by dev.wonjin.filmroll.ui.rememberProUnlocked(app)
    val snackbarHostState = remember { SnackbarHostState() }
    var showOriginal by remember { mutableStateOf(false) }

    LaunchedEffect(initialUri) {
        if (initialUri != null) viewModel.load(initialUri)
    }

    LaunchedEffect(message) {
        val msg = message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeMessage()
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val currentUri = uri
        if (currentUri == null) {
            GalleryPicker(
                onPick = { viewModel.load(it) },
                onBack = onBack,
            )
        } else {
            val shown = (if (showOriginal) original else processed)?.bitmap
            Column(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        // edge-to-edge: 미리보기가 상태바·카메라 구멍 밑으로 올라가지 않게 (2026-12-09)
                        .statusBarsPadding()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = {
                                    showOriginal = true
                                    tryAwaitRelease()
                                    showOriginal = false
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (shown != null) {
                        Image(
                            bitmap = shown.asImageBitmap(),
                            contentDescription = stringResource(R.string.cd_film_preview),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    if (busy) {
                        CircularProgressIndicator(color = FilmAmber)
                    }
                }

                // 하단 편집 패널
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1D1A17))
                        .padding(bottom = 16.dp)
                        // edge-to-edge: 시스템 내비게이션 바 영역만큼 확보 —
                        // 하단 패널이 제스처 바에 겹쳐 묻히던 문제 수정.
                        .navigationBarsPadding(),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onBack) {
                            Icon(Icons.Filled.ArrowBack, stringResource(R.string.cd_back), tint = FilmCream)
                        }
                        Text(
                            selectedFilm.name,
                            color = FilmCream,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            stringResource(R.string.edit_hold_original),
                            color = FilmMuted,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(end = 12.dp),
                        )
                    }

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(FilmCatalog.ALL, key = { it.id }) { film ->
                            FilmChip(
                                film = film,
                                selected = film.id == selectedFilm.id,
                                locked = film.pro && !proUnlocked,
                                onSelect = {
                                    if (FilmCatalog.isUnlocked(film, proUnlocked)) {
                                        viewModel.selectFilm(film, proUnlocked)
                                    } else {
                                        onOpenPro()
                                    }
                                },
                            )
                        }
                    }

                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.edit_intensity_subtle), color = FilmMuted, fontSize = 11.sp)
                        Slider(
                            value = intensity,
                            onValueChange = viewModel::setIntensity,
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(
                                thumbColor = FilmAmber,
                                activeTrackColor = FilmAmber,
                                inactiveTrackColor = FilmMuted.copy(alpha = 0.4f),
                            ),
                        )
                        Text(stringResource(R.string.edit_intensity_strong), color = FilmMuted, fontSize = 11.sp)
                    }

                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(
                            onClick = viewModel::saveToRoll,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(stringResource(R.string.edit_save_to_roll), color = FilmAmber, fontWeight = FontWeight.Bold)
                        }
                        TextButton(
                            onClick = {
                                val activity = context as? Activity ?: return@TextButton
                                CoroutineScope(Dispatchers.Main.immediate).launch {
                                    val jpeg = viewModel.exportToGallery() ?: return@launch
                                    val exported = withContext(Dispatchers.IO) {
                                        app.container.repository.exportToGallery(
                                            jpeg,
                                            "filmroll_${System.currentTimeMillis()}.jpg",
                                        )
                                    }
                                    if (exported != null) {
                                        // 전면 광고는 내보내기 성공 후에만 카운트 (Pro 제외)
                                        app.container.ads.onExported(activity, !proUnlocked)
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(stringResource(R.string.edit_export_gallery), color = FilmCream)
                        }
                    }
                }
            }
        }

        SnackbarHost(
            snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 260.dp),
        )
    }
}

/**
 * 시스템 Photo Picker로 편집할 사진 1장 고르기.
 */
/*
 * 변경 전 정책: 앱이 직접 만든 최근 사진 그리드(MediaStore 최신 120장)를 띄웠다.
 *   그 목록을 읽으려고 READ_MEDIA_IMAGES(API 33+) / READ_EXTERNAL_STORAGE 권한을 요청했다.
 * 변경 후 정책: 진입하자마자 시스템 Photo Picker(이미지만)를 1회 연다. 권한 요청 없음.
 *   사진을 고르면 onPick(uri), 취소하면 onBack. 회전·재구성으로 다시 열리지 않게
 *   열었는지 여부를 rememberSaveable로 기억한다. 피커가 떠 있는 동안 뒤는 검은 화면 + 로딩.
 * 변경 이유: Google Play 사진·동영상 권한 정책 — 사진 편집·관리가 핵심 기능이 아닌 앱은
 *   광범위한 사진 권한 대신 Photo Picker를 써야 한다 (2026-12-13).
 * 영향 범위: 갤러리 편집 진입 흐름만. 고른 URI는 EditorViewModel.load가 즉시 디코드하므로
 *   피커의 일시적 읽기 권한으로 충분하다. 매니페스트에서 READ_MEDIA_IMAGES 삭제.
 *   Photo Picker가 없는 구형 기기는 androidx가 문서 선택기(ACTION_OPEN_DOCUMENT)로 대체한다.
 */
@Composable
private fun GalleryPicker(
    onPick: (Uri) -> Unit,
    onBack: () -> Unit,
) {
    var launched by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val pickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onPick(uri) else onBack()
    }
    LaunchedEffect(Unit) {
        if (!launched) {
            launched = true
            pickerLauncher.launch(
                androidx.activity.result.PickVisualMediaRequest(
                    androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
                )
            )
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = FilmAmber)
    }
}