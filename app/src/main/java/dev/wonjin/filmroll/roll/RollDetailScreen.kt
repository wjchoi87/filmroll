package dev.wonjin.filmroll.roll

import android.app.Activity
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.wonjin.filmroll.FilmRollApp
import dev.wonjin.filmroll.R
import dev.wonjin.filmroll.data.db.PhotoEntity
import dev.wonjin.filmroll.filter.FilmCatalog
import dev.wonjin.filmroll.ui.components.AdBanner
import dev.wonjin.filmroll.ui.rememberProUnlocked
import dev.wonjin.filmroll.ui.theme.FilmAmber
import dev.wonjin.filmroll.ui.theme.FilmCream
import dev.wonjin.filmroll.ui.theme.FilmMuted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 롤 상세 — 가로 필름 스트립(36컷). 컷을 탭하면 풀스크린 보기(저장/공유/삭제).
 */
@Composable
fun RollDetailScreen(
    rollId: Long,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as FilmRollApp
    val photos by remember(app, rollId) {
        app.container.repository.observePhotos(rollId)
    }.collectAsState(initial = emptyList())

    /** 뷰어로 연 사진 id (null = 스트립 화면) */
    var selectedId by remember { mutableStateOf<Long?>(null) }

    /*
     * 제목 = DB의 롤 이름 (요구사항 2026-12-09 "롱터치로 롤 이름 변경").
     * 변경 전 정책: "Roll %03d".format(rollId)로 화면에서 직접 만듦 — 이름을 바꿔도 반영 안 됨.
     * 변경 후 정책: rolls.title을 구독해 표시하고, 제목을 길게 누르면 이름 변경 창.
     * 영향 범위: 롤 상세 헤더만.
     */
    val rollTitle by remember(app, rollId) {
        app.container.repository.observeRollTitle(rollId)
    }.collectAsState(initial = null)
    var renaming by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current

    val chrono = remember(photos) { photos.reversed() } // 촬영 순 (첫 장 = 1번)
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    var initialScrolled by remember { mutableStateOf(false) }
    LaunchedEffect(chrono.size) {
        if (!initialScrolled && chrono.isNotEmpty()) {
            listState.scrollToItem(chrono.lastIndex)
            initialScrolled = true
        }
    }

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onBack) {
                Icon(Icons.Filled.ArrowBack, stringResource(R.string.cd_back), tint = FilmCream)
            }
            Text(
                rollTitle ?: "Roll %03d".format(rollId),
                color = FilmCream,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .combinedClickable(
                        onClick = {},
                        onLongClick = {
                            haptic.performHapticFeedback(
                                androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress
                            )
                            renaming = true
                        },
                    )
                    .padding(vertical = 6.dp),
            )
            Spacer(Modifier.weight(1f))
            // 컷수 (요구사항 2026-12-09) — 찍은 수 / 36컷 · 남은 컷
            val rollSize = dev.wonjin.filmroll.data.repo.PhotoRepository.ROLL_SIZE
            val left = (rollSize - photos.size).coerceAtLeast(0)
            Text(
                if (left > 0) stringResource(R.string.roll_detail_shots_left, photos.size, rollSize, left)
                else stringResource(R.string.roll_detail_shots_full, photos.size, rollSize),
                color = FilmAmber.copy(alpha = 0.85f),
                fontSize = 12.sp,
                modifier = Modifier.padding(end = 12.dp),
            )
        }

        /*
         * 롤 상세 = 가로 필름 스트립 (요구사항 2026-12-09 "롤 클릭하면 수직 중앙에 필름,
         *   좌우 스크롤로 사진 보기").
         * 변경 전 정책: 2열 세로 그리드(최신순).
         * 변경 후 정책: 화면 세로 중앙에 필름 한 줄(LazyRow), 칸 사이 간격 0으로 이어 붙인다.
         *   1번 컷이 왼쪽(촬영 순), 넘기면 한 컷씩 가운데에 멈춘다(스냅).
         *   36컷 중 남은 컷은 빈 프레임으로 이어 그려 남은 필름이 보이게 한다.
         *   처음 열면 가장 최근 컷이 가운데. 프레임 크기는 화면 폭 72%와 높이 중 작은 쪽에 맞춘다.
         * 영향 범위: 롤 상세 표시·스크롤만. 사진 탭 → 뷰어 경로 불변.
         */
        val totalFrames = maxOf(chrono.size, dev.wonjin.filmroll.data.repo.PhotoRepository.ROLL_SIZE)
        androidx.compose.foundation.layout.BoxWithConstraints(
            Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            // 위아래 구멍·인쇄 줄(약 42dp)을 뺀 높이에 3:4 창이 들어가도록
            val byHeight = (maxHeight - 72.dp) * 0.75f
            val frameW = minOf(maxWidth * 0.72f, byHeight)
            val side = (maxWidth - frameW) / 2
            androidx.compose.foundation.lazy.LazyRow(
                state = listState,
                flingBehavior = androidx.compose.foundation.gestures.snapping
                    .rememberSnapFlingBehavior(lazyListState = listState),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = side),
                horizontalArrangement = Arrangement.spacedBy(0.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(totalFrames) { i ->
                    val photo = chrono.getOrNull(i)
                    FilmFrameThumb(
                        path = photo?.filePath,
                        frameNo = i + 1,
                        filmLabel = photo?.let { p ->
                            FilmCatalog.byId(p.filmId).let { "${it.brand} ${it.name}" }
                        } ?: "",
                        onClick = photo?.let { p -> { selectedId = p.id } },
                        modifier = Modifier.width(frameW),
                    )
                }
            }
            if (photos.isEmpty()) {
                Text(
                    stringResource(R.string.roll_detail_empty),
                    color = FilmMuted,
                    fontSize = 13.sp,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp),
                )
            }
        }

        AdBanner(Modifier.fillMaxWidth())
    }

    // 뷰어: 촬영 순 목록에서 고른 컷부터 시작 — 좌우로 넘겨 이웃 컷을 본다
    selectedId?.let { id ->
        val start = chrono.indexOfFirst { it.id == id }
        if (start < 0) {
            selectedId = null
        } else {
            PhotoViewer(
                app = app,
                photos = chrono,
                startIndex = start,
                onPageChanged = { selectedId = it },
                onDismiss = {
                    // 닫을 때 보던 컷이 스트립 가운데 오도록
                    val idx = chrono.indexOfFirst { p -> p.id == selectedId }
                    if (idx >= 0) scope.launch { listState.scrollToItem(idx) }
                    selectedId = null
                },
            )
        }
    }

    if (renaming) {
        RenameRollDialog(
            current = rollTitle ?: "Roll %03d".format(rollId),
            onConfirm = {
                scope.launch { app.container.repository.renameRoll(rollId, it) }
                renaming = false
            },
            onDismiss = { renaming = false },
        )
    }
}

/** 네거 필름 베이스 색 (주황빛 도는 어두운 갈색) */
private val FilmBase = Color(0xFF2B2019)

/*
 * 필름 프레임 썸네일 — 35mm 네거 한 컷 (요구사항 2026-12-08).
 * 변경 전 정책: 정사각 사진 위에 크림색 테두리 + 사진 한가운데 가로선.
 * 변경 후 정책: 필름 베이스 위에 [퍼포레이션 줄 / 3:4 사진 창 / 엣지 인쇄(▸번호·필름명) /
 *   퍼포레이션 줄] 순서로 그린다. 구멍은 화면 배경(검정)과 같은 색이라 뚫린 것처럼 보인다.
 * 변경 이유: 롤 화면이 실제 필름 스트립처럼 보여야 앱 콘셉트와 맞는다.
 * 영향 범위: 롤 상세 그리드 썸네일 표시만. decode(inSampleSize 4)·클릭 경로 불변.
 */
@Composable
private fun FilmFrameThumb(
    path: String?,
    frameNo: Int,
    filmLabel: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    // path == null 은 아직 안 찍은 빈 컷 (남은 필름 표시용) — 탭 불가
    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, path) {
        if (path == null) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                BitmapFactory.decodeFile(path, opts)
            }.getOrNull()
        }
    }
    Column(
        modifier
            .background(FilmBase)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
    ) {
        Perforations(Modifier.fillMaxWidth().height(14.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 5.dp)
                .aspectRatio(3f / 4f)
                .clip(RoundedCornerShape(3.dp))
                .background(Color(0xFF120E0B)),
        ) {
            val bmp = bitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = stringResource(R.string.cd_frame_number, frameNo),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (path == null) {
                EmptyFramePlaceholder()
            }
        }
        // 엣지 인쇄 — 실제 필름 가장자리의 프레임 번호·필름명 표기
        Row(
            Modifier.fillMaxWidth().height(14.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "▸$frameNo",
                color = FilmAmber.copy(alpha = 0.9f),
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Spacer(Modifier.weight(1f))
            Text(
                filmLabel.uppercase(),
                color = FilmAmber.copy(alpha = 0.6f),
                fontSize = 7.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Perforations(Modifier.fillMaxWidth().height(14.dp))
    }
}

/*
 * 빈 컷 기본 이미지 (요구사항 2026-12-09 "비어있는 컷 미리보기를 다른 기본 이미지로").
 * 변경 전 정책: 아직 안 찍은 컷은 거의 검은 사각형 — 사진이 안 불러와진 것처럼 보였다.
 * 변경 후 정책: 노출 전 네거 필름처럼 주황빛 베이스 그라데이션 위에 카메라 아이콘만
 *   흐리게 얹는다. 찍은 컷과 한눈에 구분된다.
 *   (요구사항 2026-12-09: 아이콘 아래 "빈 컷" 문구는 빼고 아이콘만 남김)
 * 영향 범위: 롤 상세 스트립의 빈 컷 표시만. 탭 불가 정책 불변.
 */
@Composable
private fun EmptyFramePlaceholder() {
    Box(
        Modifier
            .fillMaxSize()
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(Color(0xFF5E3520), Color(0xFF3B2215), Color(0xFF2A180F)),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            androidx.compose.material.icons.Icons.Filled.CameraAlt,
            contentDescription = stringResource(R.string.cd_empty_frame),
            tint = FilmAmber.copy(alpha = 0.35f),
            modifier = Modifier.size(36.dp),
        )
    }
}

/** 필름 구멍 한 줄 — 폭에 맞춰 개수를 계산해 가운데 정렬 */
@Composable
private fun Perforations(modifier: Modifier) {
    Canvas(modifier) {
        val holeW = 7.dp.toPx()
        val holeH = 5.dp.toPx()
        val gap = 6.dp.toPx()
        val count = ((size.width + gap) / (holeW + gap)).toInt().coerceAtLeast(1)
        val used = count * holeW + (count - 1) * gap
        var x = (size.width - used) / 2f
        val y = (size.height - holeH) / 2f
        repeat(count) {
            drawRoundRect(
                color = Color.Black,
                topLeft = Offset(x, y),
                size = Size(holeW, holeH),
                cornerRadius = CornerRadius(1.5.dp.toPx()),
            )
            x += holeW + gap
        }
    }
}

/*
 * 풀스크린 사진 뷰어 — 갤러리 저장(전면 광고 카운트) · 공유 · 삭제.
 *
 * 좌우 스와이프로 이웃 컷 보기 (요구사항 2026-12-09 "사진 선택한 상태에서도 스와이프로 다음 사진").
 * 변경 전 정책: 사진 한 장만 받아 표시 — 다른 컷을 보려면 닫고 스트립에서 다시 골라야 했다.
 * 변경 후 정책: 롤의 찍은 컷 전체(촬영 순)를 HorizontalPager로 띄우고 고른 컷부터 시작.
 *   상단 필름명·공유·삭제·갤러리 저장은 지금 보고 있는 컷 기준. 확대 중에는 넘김을 잠가
 *   확대 이동과 넘김이 섞이지 않게 한다. 삭제하면 이웃 컷으로 자연스럽게 이어진다.
 * 영향 범위: 롤 상세 뷰어 제스처·표시만. 저장·공유·삭제 경로 불변.
 */
@Composable
private fun PhotoViewer(
    app: FilmRollApp,
    photos: List<PhotoEntity>,
    startIndex: Int,
    onPageChanged: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val proUnlocked by rememberProUnlocked(app)
    val pagerState = androidx.compose.foundation.pager.rememberPagerState(
        initialPage = startIndex.coerceIn(0, (photos.size - 1).coerceAtLeast(0)),
        pageCount = { photos.size },
    )
    // 페이지별 확대 배율 — 지금 페이지가 확대돼 있으면 넘김 잠금
    val zoomByPage = remember { androidx.compose.runtime.mutableStateMapOf<Long, Float>() }
    val photo = photos.getOrNull(pagerState.currentPage) ?: photos.lastOrNull() ?: run {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    LaunchedEffect(photo.id) { onPageChanged(photo.id) }
    val film = FilmCatalog.byId(photo.filmId)

    /*
     * 시스템 뒤로가기 = 뷰어만 닫기 (버그 보고 2026-12-08).
     * 변경 전 정책: 뷰어는 롤 상세 위에 덮어 그리는데 뒤로가기 처리가 없어,
     *   시스템 뒤로가기가 롤 상세 화면 자체를 빠져나가 롤 목록으로 튀었다.
     * 변경 후 정책: 뷰어가 떠 있는 동안 뒤로가기는 뷰어만 닫고 직전 롤 그리드로 돌아간다.
     * 영향 범위: 롤 상세의 사진 뷰어 뒤로가기만. 화면 이동 구조 불변.
     */
    androidx.activity.compose.BackHandler(onBack = onDismiss)

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onDismiss) {
                Icon(Icons.Filled.ArrowBack, stringResource(R.string.cd_close), tint = FilmCream)
            }
            Text("${film.brand} ${film.name}", color = FilmAmber, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(Modifier.weight(1f))
            IconButton(
                onClick = {
                    val intent = app.container.repository.shareIntent(photo.filePath)
                    context.startActivity(intent)
                }
            ) {
                Icon(Icons.Filled.Share, stringResource(R.string.cd_share), tint = FilmCream)
            }
            IconButton(
                onClick = {
                    scope.launch {
                        // 이웃 컷이 남아 있으면 뷰어를 유지 (페이저가 다음 컷으로 이어짐)
                        val last = photos.size <= 1
                        app.container.repository.deletePhoto(photo.id)
                        if (last) onDismiss()
                    }
                }
            ) {
                Icon(Icons.Filled.Delete, stringResource(R.string.action_delete), tint = FilmMuted)
            }
        }

        /*
         * 핀치 줌 (요구사항 2026-12-08 "사진 선택하면 핀치줌 지원").
         * 변경 전 정책: 사진을 화면에 맞춰(Fit) 고정 표시 — 확대 불가.
         * 변경 후 정책: 두 손가락 핀치로 1~5배, 확대 중 한 손가락으로 이동, 두 번 탭하면
         *   그 지점을 2.5배로 확대 / 확대 상태면 원래대로. 손가락 중심을 기준점으로 확대하고,
         *   이동 범위는 사진이 화면 밖으로 빠지지 않게 확대분만큼으로 제한한다.
         *   확대 영역은 사진 칸 안으로 잘라(clipToBounds) 상단 바·하단 버튼을 덮지 않는다.
         * 영향 범위: 롤 사진 뷰어 표시·제스처만. 저장·공유·삭제 경로 불변.
         */
        androidx.compose.foundation.pager.HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            key = { photos.getOrNull(it)?.id ?: it.toLong() },
            beyondViewportPageCount = 1,
            userScrollEnabled = (zoomByPage[photo.id] ?: 1f) <= 1.01f,
        ) { page ->
            val p = photos.getOrNull(page) ?: return@HorizontalPager
            ZoomablePhoto(
                path = p.filePath,
                description = FilmCatalog.byId(p.filmId).name,
                onZoomChanged = { zoomByPage[p.id] = it },
            )
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                // edge-to-edge: 내비게이션 바 영역 확보
                .navigationBarsPadding(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextButton(
                onClick = {
                    val activity = context as? Activity ?: return@TextButton
                    scope.launch {
                        // 저장 파일이 이미 완성된 JPEG — 다시 인코딩하지 않고 그대로 내보낸다
                        val jpeg = withContext(Dispatchers.IO) {
                            runCatching { File(photo.filePath).readBytes() }.getOrDefault(ByteArray(0))
                        }
                        if (jpeg.isNotEmpty()) {
                            val exported = withContext(Dispatchers.IO) {
                                app.container.repository.exportToGallery(
                                    jpeg, "filmroll_${photo.id}.jpg"
                                )
                            }
                            if (exported != null) {
                                app.container.ads.onExported(activity, !proUnlocked)
                            }
                        }
                    }
                },
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.action_save_to_gallery), color = FilmAmber, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/*
 * 뷰어 한 페이지 — 핀치 줌·더블탭·확대 이동 (요구사항 2026-12-08·09).
 * 변경 전 정책: detectTransformGestures가 한 손가락 드래그까지 모두 소비 — 페이저와 같이 쓰면
 *   좌우 넘김이 먹히지 않는다.
 * 변경 후 정책: 두 손가락이거나 이미 확대된 상태일 때만 이동·확대를 처리하고 소비한다.
 *   확대 안 된 한 손가락 드래그는 그대로 흘려보내 부모 페이저가 다음/이전 컷으로 넘긴다.
 *   더블탭은 2.5배 확대 / 원래대로. 확대 배율은 onZoomChanged로 알려 페이저 넘김 잠금에 쓴다.
 * 영향 범위: 롤 상세 뷰어 제스처만.
 */
@Composable
private fun ZoomablePhoto(
    path: String,
    description: String,
    onZoomChanged: (Float) -> Unit,
) {
    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, path) {
        value = withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
        }
    }
    var zoom by remember(path) { mutableFloatStateOf(1f) }
    var pan by remember(path) { mutableStateOf(Offset.Zero) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    val latestOnZoom by androidx.compose.runtime.rememberUpdatedState(onZoomChanged)
    LaunchedEffect(zoom) { latestOnZoom(zoom) }
    fun clampPan(p: Offset, z: Float): Offset {
        val maxX = boxSize.width * (z - 1f) / 2f
        val maxY = boxSize.height * (z - 1f) / 2f
        return Offset(p.x.coerceIn(-maxX, maxX), p.y.coerceIn(-maxY, maxY))
    }
    Box(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { boxSize = it }
            .pointerInput(path) {
                detectTapGestures(
                    onDoubleTap = { tap ->
                        if (zoom > 1.01f) {
                            zoom = 1f
                            pan = Offset.Zero
                        } else {
                            val target = 2.5f
                            val center = Offset(size.width / 2f, size.height / 2f)
                            pan = clampPan((center - tap) * (target - 1f), target)
                            zoom = target
                        }
                    },
                )
            }
            .pointerInput(path) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.count { it.pressed }
                        if (fingers >= 2 || zoom > 1.01f) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = true)
                            val newZoom = (zoom * zoomChange).coerceIn(1f, 5f)
                            val center = Offset(size.width / 2f, size.height / 2f)
                            // 손가락 중심이 화면에서 제자리에 머물도록 이동량 보정
                            val anchor = if (centroid.isSpecified) centroid - center - pan else Offset.Zero
                            val next = pan + anchor * (1f - newZoom / zoom) + panChange
                            zoom = newZoom
                            pan = if (newZoom <= 1.001f) Offset.Zero else clampPan(next, newZoom)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = description,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoom
                        scaleY = zoom
                        translationX = pan.x
                        translationY = pan.y
                    },
            )
        }
    }
}