package dev.wonjin.filmroll.editor

import android.Manifest
import android.app.Activity
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.wonjin.filmroll.FilmRollApp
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
                            contentDescription = "필름 미리보기",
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
                            Icon(Icons.Filled.ArrowBack, "뒤로", tint = FilmCream)
                        }
                        Text(
                            selectedFilm.name,
                            color = FilmCream,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            "길게 누르면 원본",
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
                        Text("미세", color = FilmMuted, fontSize = 11.sp)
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
                        Text("강하게", color = FilmMuted, fontSize = 11.sp)
                    }

                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(
                            onClick = viewModel::saveToRoll,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Roll에 저장", color = FilmAmber, fontWeight = FontWeight.Bold)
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
                            Text("갤러리로", color = FilmCream)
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

/** 최근 사진 그리드 피커 */
/*
 * 변경 전 정책: 피커 진입 시 사진 목록을 1회 동기 로딩했다.
 *   Android 13+에서 이미지 읽기 권한이 없으면 쿼리가 비어 항상 "사진이 없다"가 떴다.
 * 변경 후 정책: 진입 시 이미지 읽기 권한을 확인하고, 없으면 "허락하기" 버튼으로 요청한다.
 *   권한이 허용되면 목록을 로드하고, 거부 상태면 안내 문구를 보여준다.
 * 변경 이유: 매니페스트에 READ_MEDIA_IMAGES가 없어 갤러리 편집 기능이 동작하지 않았다.
 * 영향 범위: Android 13(API 33) 이상은 READ_MEDIA_IMAGES, 미만은 READ_EXTERNAL_STORAGE를 사용.
 */
@Composable
private fun GalleryPicker(
    onPick: (Uri) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val imagePermission = if (android.os.Build.VERSION.SDK_INT >= 33) {
        Manifest.permission.READ_MEDIA_IMAGES
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    var hasPermission by remember {
        mutableStateOf(
            androidx.core.content.ContextCompat.checkSelfPermission(context, imagePermission) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        )
    }
    var photos by remember { mutableStateOf<List<Uri>?>(null) }
    val permissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (granted) photos = loadRecentPhotos(context)
    }
    LaunchedEffect(hasPermission) {
        if (hasPermission) photos = loadRecentPhotos(context)
    }

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onBack) {
                Icon(Icons.Filled.ArrowBack, "뒤로", tint = FilmCream)
            }
            Text("사진 고르기", color = FilmCream, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
        when {
            photos == null && !hasPermission -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("사진을 보려면 저장소 권한이 필요하다", color = FilmMuted)
                        Text(
                            "허락하기",
                            color = FilmAmber,
                            modifier = Modifier
                                .clickable { permissionLauncher.launch(imagePermission) }
                                .padding(horizontal = 24.dp, vertical = 12.dp),
                        )
                    }
                }
            }
            photos == null -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = FilmAmber)
                }
            }
            photos!!.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("사진이 없다", color = FilmMuted)
                }
            }
            else -> {
                // edge-to-edge: 마지막 줄이 내비게이션 바 밑으로 들어가지 않게 하단 inset 추가 (2026-12-09)
                val density = androidx.compose.ui.platform.LocalDensity.current
                val navBottom = androidx.compose.foundation.layout.WindowInsets.navigationBars
                    .getBottom(density)
                    .div(density.density)
                    .dp
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(start = 2.dp, top = 2.dp, end = 2.dp, bottom = 2.dp + navBottom),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(photos!!, key = { it.toString() }) { uri ->
                        PickerThumb(
                            uri = uri,
                            onClick = { onPick(uri) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerThumb(uri: Uri, onClick: () -> Unit) {
    val context = LocalContext.current
    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, uri) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val opts = android.graphics.BitmapFactory.Options().apply {
                    inSampleSize = 8
                }
                /*
                 * 썸네일에도 EXIF 회전 반영 (버그 보고 2026-12-08 "사진 선택시 제대로 표시 안 됨").
                 * 변경 전 정책: 픽셀 그대로 디코드 — 세로로 찍은 사진이 피커에서 옆으로 누워 보였다.
                 * 변경 후 정책: EXIF TAG_ORIENTATION을 읽어 편집 화면과 같은 회전을 적용.
                 * 영향 범위: 사진 고르기 그리드 썸네일 표시만.
                 */
                val raw = context.contentResolver.openInputStream(uri)?.use {
                    android.graphics.BitmapFactory.decodeStream(it, null, opts)
                } ?: return@runCatching null
                val exif = context.contentResolver.openInputStream(uri)?.use {
                    androidx.exifinterface.media.ExifInterface(it).getAttributeInt(
                        androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION,
                        androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL,
                    )
                } ?: androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL
                ImageLoad.applyExifRotation(raw, exif)
            }.getOrNull()
        }
    }
    Box(
        Modifier
            .aspectRatio(1f)
            .clickable { onClick() }
            .background(Color(0xFF1D1A17)),
        contentAlignment = Alignment.Center,
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** MediaStore 최근 사진 URI (최대 120장, 최신순) */
private fun loadRecentPhotos(context: Context): List<Uri> {
    val projection = arrayOf(MediaStore.Images.Media._ID)
    val uris = mutableListOf<Uri>()
    runCatching {
        context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection,
            null,
            null,
            // sortOrder에는 LIMIT을 쓸 수 없다(IllegalArgumentException) — 루프에서 개수 제한
            "${MediaStore.Images.Media.DATE_ADDED} DESC",
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            while (cursor.moveToNext() && uris.size < 120) {
                val id = cursor.getLong(idCol)
                uris.add(
                    android.content.ContentUris.withAppendedId(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id
                    )
                )
            }
        }
    }.onFailure {
        android.util.Log.e("GalleryPicker", "사진 쿼리 실패", it)
    }
    return uris
}