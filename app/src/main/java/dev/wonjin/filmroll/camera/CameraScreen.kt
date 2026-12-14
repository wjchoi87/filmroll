package dev.wonjin.filmroll.camera

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.text.drawText
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.SwitchCamera
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import dev.wonjin.filmroll.FilmRollApp
import dev.wonjin.filmroll.R
import dev.wonjin.filmroll.filter.FilmCatalog
import dev.wonjin.filmroll.gl.FilmGlRenderer
import dev.wonjin.filmroll.ui.components.FilmChip
import dev.wonjin.filmroll.ui.theme.FilmAmber
import dev.wonjin.filmroll.ui.theme.FilmCream
import dev.wonjin.filmroll.ui.theme.FilmMuted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

/**
 * 실시간 필름 필터 카메라 화면.
 *
 * 구조:
 * - CameraGlSurfaceView(GL 뷰파인더)가 화면 전체를 차지
 * - CameraX Preview는 GL의 SurfaceTexture로, ImageCapture는 임시 파일로
 * - 셔터: 원본 JPEG → FilmProcessor(GL 오프스크린) → Roll 저장
 * - 필터/강도 변경은 GL 렌더러 state에 즉시 반영 (미리보기 = 결과물 동일 파이프라인)
 */
@Composable
fun CameraScreen(
    onOpenPro: () -> Unit,
    onOpenGalleryPicker: () -> Unit,
    onOpenRolls: () -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as FilmRollApp
    val viewModel: CameraViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val selectedFilm by viewModel.selectedFilm.collectAsState()
    val intensity by viewModel.intensity.collectAsState()
    val proUnlocked by viewModel.proUnlocked.collectAsState()
    val shutterSoundOn by viewModel.shutterSoundOn.collectAsState()
    val aspectRatio by viewModel.aspectRatio.collectAsState()
    val saving by viewModel.saving.collectAsState()
    val savedMessage by viewModel.lastSavedMessage.collectAsState()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPermission = granted }

    var lensFacing by remember { mutableStateOf(CameraSelector.LENS_FACING_BACK) }
    /*
     * 줌 (요구사항 2026-12-08 — 기본 카메라 기능).
     * 0.5x = 초광각 렌즈(별도 카메라) 재바인딩, 1x 이상 = 디지털 줌(setZoomRatio).
     * zoomTarget은 의도값 — 렌즈 전환 등 재바인딩 후에도 다시 적용된다.
     * zoomMin/zoomMax는 바인딩된 카메라의 실제 줌 범위 (기본 1로 두고 갱신).
     */
    var useWide by remember { mutableStateOf(false) }
    var zoomTarget by remember { mutableFloatStateOf(1f) }
    var zoomMin by remember { mutableFloatStateOf(1f) }
    var zoomMax by remember { mutableFloatStateOf(8f) }
    var cameraControl by remember { mutableStateOf<androidx.camera.core.CameraControl?>(null) }
    /*
     * 줌 다이얼 표시 상태 (요구사항 2026-12-09 "다이얼 실시간 배율 변경되는 일반적인 줌").
     * 줌 줄을 끌거나 핀치하는 동안 프리셋 칩 대신 눈금 다이얼 + 실시간 배율을 보이고,
     * 손을 뗀 뒤 1.2초 지나면 칩으로 돌아간다.
     */
    var zoomDialActive by remember { mutableStateOf(false) }
    var zoomDialHideJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    fun showZoomDial(autoHide: Boolean) {
        zoomDialHideJob?.cancel()
        zoomDialActive = true
        if (autoHide) {
            zoomDialHideJob = scope.launch {
                delay(1200)
                zoomDialActive = false
            }
        }
    }
    /** zoomState 리스너 홀더 — 재바인딩마다 교체 (2026-12-08 줌 범위 실시간 동기화) */
    var prevZoomObserver by remember {
        mutableStateOf<androidx.lifecycle.Observer<androidx.camera.core.ZoomState>?>(null)
    }
    // 초광각 카메라 id — 기기당 1회 탐색 (없으면 0.5x 칩 숨김)
    val wideCameraId = remember(context) { findUltraWideCameraId(context) }
    var flashOn by remember { mutableStateOf(false) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var glView by remember { mutableStateOf<CameraGlSurfaceView?>(null) }
    var shutterPulse by remember { mutableStateOf(false) }
    /** 촬영 순간 화면 플래시 불투명도 (0 = 안 보임) */
    val captureFlash = remember { androidx.compose.animation.core.Animatable(0f) }
    /*
     * 컨트롤 패널 접기/펼치기 — 요구사항 2026-12-08 "버튼 두고 가리고 보이고".
     * 접힌 상태에서는 셔터 행만 남고 뷰파인더 영역이 넓어진다. 기본값 펼침.
     */
    var panelExpanded by remember { mutableStateOf(true) }
    /** 센서 방향 (deg) — 카메라 바인딩 후 갱신 */
    var sensorOrientation by remember { mutableStateOf(90) }

    /** 현재 뷰파인더 — 회전 리스너가 최신 값으로 쓰기 위한 홀더 */
    val currentGl = remember { arrayOfNulls<CameraGlSurfaceView>(1) }

    // 저장 메시지 → 스낵바
    LaunchedEffect(savedMessage) {
        val msg = savedMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeSavedMessage()
    }

    // 필터/강도 변경 → GL 렌더러 state 반영 (뷰파인더 해상도 대비 그레인 크기 보정 포함)
    LaunchedEffect(selectedFilm, intensity) {
        val gl = glView
        val buf = gl?.bufferSize()
        // 그레인 입자 크기: 실제 버퍼 해상도 대비 비율로 보정 (버퍼가 크면 입자 촘촘)
        val scaleX = if (buf != null && buf[0] > 0) buf[0] / 1080f else 1f
        val scaleY = if (buf != null && buf[1] > 0) buf[1] / 1440f else 1f
        gl?.filmRenderer?.state = FilmGlRenderer.FilmState(
            params = selectedFilm.params,
            intensity = intensity,
            seed = 0f,
            texelScaleX = scaleX,
            texelScaleY = scaleY,
        )
        gl?.requestFrame()
    }

    /*
     * 그레인 애니메이션 — 프레임 단위 시드 갱신.
     * 변경 전 정책: 120ms 타이머(≈8fps)로 시드 갱신 → 그레인이 뚝뚝 끊겨 부자연스러웠다.
     * 변경 후 정책: 카메라 프레임마다(≈30fps) 시드 +1 — 그레인이 프레임과 같이 흐른다.
     * 변경 이유: 실기기 실측 — 필름 그레인이 프레임과 함께 살아 움직여야 한다.
     * 영향 범위: 실시간 뷰파인더 그레인. 정적 편집(시드 0 고정)은 불변.
     */
    LaunchedEffect(Unit) {
        var seed = 0f
        // GL 뷰가 붙을 때까지 대기
        while (glView == null) delay(100)
        while (true) {
            val v = glView ?: break
            /*
             * 그레인 시드 갱신 — state 객체 새로 만들지 않고 필드만 갱신.
             * 변경 전 정책: state.copy(seed=…)로 FilmState를 30fps마다 새로 할당 —
             *   Heap에 초당 30개 객체가 쌓이고, RENDERMODE_CONTINUOUSLY(60fps draw)와
             *   겹치며 저사양 기기(heap 256MB)에서 GC 폭주 → OOM 크래시 (2026-12-08).
             * 변경 후 정책: state.seed는 @Volatile var라 같은 객체를 재사용한다.
             *   allocation 0 — GL 스레드는 매 draw에서 seed를 읽으므로 애니메이션 동일.
             * 영향 범위: 뷰파인더 그레인 시드 전달 방식만. 렌더 결과 불변.
             */
            seed = (seed + 1f) % 1000f
            v.filmRenderer.state.seed = seed
            v.requestFrame()
            delay(33)
        }
    }

    /*
     * 뷰파인더 fit — 비율별 표시 복원 (요구사항 2026-12-08: "비율 변경 원래대로 해").
     * 정책: 선택 비율마다 뷰파인더가 그 비율로 반영된다.
     *   1. 콘텐츠 종횡비 C = 가로 버퍼면 bufH/bufW (ST 전치 후 세로 비율).
     *   2. 목표 비율 A: 3:4=C, 9:16=0.5625, 1:1=1, full=뷰포트 종횡비(cover).
     *   3. contentAspect = A → 레터박스가 A 비율로 viewport 안에 맞춤.
     *   4. uCrop = 소스(C)를 A로 중앙 크롭 — 저장 크롭(cropBitmapToAspect)과 동일 규칙(WYSIWYG).
     * 이력: "비율 달라도 동일 뷰" 시안을 되돌리기로 결정 — 원래 비율별 표시로 복원.
     * 영향 범위: 실시간 뷰파인더 표시. 저장 경로는 불변.
     */
    fun applyViewfit(gl: CameraGlSurfaceView) {
        val buf = gl.bufferSize()
        val bufW = buf?.get(0) ?: 0
        val bufH = buf?.get(1) ?: 0
        // ST 전치를 반영한 콘텐츠 종횡비 (가로 버퍼 → 세로 콘텐츠)
        val content = if (bufW > 0 && bufH > 0) {
            if (bufW > bufH) bufH.toFloat() / bufW else bufW.toFloat() / bufH
        } else 0.75f
        val target = aspectFitValue(aspectRatio, content, gl.width, gl.height)
        val (cx, cy) = cropForAspect(target, content)
        gl.filmRenderer.rotationDeg = 0
        gl.filmRenderer.contentAspect = target
        gl.filmRenderer.cropX = cx
        gl.filmRenderer.cropY = cy
        android.util.Log.i(
            "GlView",
            "applyViewfit buf=${bufW}x${bufH} view=${gl.width}x${gl.height} " +
                "aspect=$aspectRatio target=$target crop=($cx,$cy)",
        )
        gl.requestFrame()
    }

    // 비율 변경 시 뷰파인더 즉시 반영
    LaunchedEffect(aspectRatio) {
        glView?.let { applyViewfit(it) }
    }

    // 권한 획득/카메라 전환/초광각 전환 시 CameraX 바인딩
    LaunchedEffect(hasCameraPermission, lensFacing, useWide) {
        if (!hasCameraPermission) return@LaunchedEffect
        val provider = suspendProcessCameraProvider(context) ?: return@LaunchedEffect
        val gl = glView
        android.util.Log.i("GlView", "bind 시작, glView=${if (gl != null) "있음" else "NULL"} useWide=$useWide")
        if (gl == null) return@LaunchedEffect

        /*
         * 뷰파인더 파이프라인 — Preview 해상도 상한 1440p.
         * targetRotation은 SurfaceRequest.provide()의 SurfaceTransformation으로 지정한다 —
         * Preview.targetRotation setter는 서피스 회전 값 제약이 있어 sensor=90에서
         * IllegalArgumentException이 났기 때문 (2026-12-08 실기기 실측).
         *
         * 변경 전 정책: HIGHEST_AVAILABLE — 저사양 기기가 1920×1080급 Preview 버퍼를 잡아
         *   버퍼·GL 텍스처가 Heap을 잠식, 줌 조작만 해도 OOM (heap 256MB 기기).
         * 변경 후 정책: Size(1440,1080) + CLOSEST_HIGHER_THEN_LOWER — 1440p 이하에서
         *   가장 가까운 해상도로 폴백. 뷰파인더 표시엔 충분하고 버퍼 메모리가 크게 준다.
         * 변경 이유: 저사양 실기기 OOM 크래시 2건 (2026-12-08).
         * 영향 범위: 뷰파인더 해상도만. 촬영(ImageCapture) 품질 불변.
         */
        val previewCap = androidx.camera.core.resolutionselector.ResolutionSelector.Builder()
            .setResolutionStrategy(
                androidx.camera.core.resolutionselector.ResolutionStrategy(
                    android.util.Size(1440, 1080),
                    androidx.camera.core.resolutionselector.ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                )
            )
            .build()
        val preview = Preview.Builder()
            .setResolutionSelector(previewCap)
            .build()
        /*
         * ImageCapture 모드 — 질문 2026-12-08 "손떨림방지 하드웨어 아니냐?"의 답.
         * OIS(광학)는 카메라 HAL이 셀 때 자동이고 앱이 켜는 게 아니라, 촬영 모드별
         * EIS(전자) 선택이 앱 설정이다.
         * 변경 전: MINIMIZE_LATENCY — 순간 셔터에 최적, 촬영 시 sensor crop+EIS 보정 없음.
         * 변경 후: MAXIMIZE_QUALITY — 촬영 파이프라인 보정(노이즈 리덕션 등)을 허용해
         *   화질 우선. 사진용엔 지연이 무해하고 저조도 화질이 나아진다.
         *
         * 해상도 상한 (저사양 기기 OOM 2026-12-08):
         * MAXIMIZE_QUALITY는 카메라 최대 photosize(12M급)로 JPEG·YUV 버퍼를
         * 잡아 줌 시 세션 재설정 경로에서 Heap이 폭발했다. 4032×3024 상한으로
         * 상한을 고정한다 — 일반 촬영 화질엔 손실 없고, 큰 사진도 디코드 1600px로 축소된다.
         * 영향 범위: 사진 촬영 해상도 상한만. 뷰파인더·편집 로직 불변.
         */
        val captureCap = androidx.camera.core.resolutionselector.ResolutionSelector.Builder()
            .setResolutionStrategy(
                androidx.camera.core.resolutionselector.ResolutionStrategy(
                    android.util.Size(4032, 3024),
                    androidx.camera.core.resolutionselector.ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                )
            )
            .build()
        val capture = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setResolutionSelector(captureCap)
            .build()
        imageCapture = capture

        // 예외가 runCatching에 삼켜지지 않고 스택트레이스를 남긴다 (진단 중)
        try {
            provider.unbindAll()
            /*
             * 줌 — 초광각(0.5x)은 별도 물리 카메라라 camera2 id 필터로 재바인딩.
             * 변경 이유: 요구사항 2026-12-08 — "기본 카메라 기능, 0.5x~줌".
             * 1x 이상은 같은 카메라의 디지털 줌(setZoomRatio)이라 재바인딩 없음.
             */
            val selector = if (useWide && wideCameraId != null &&
                lensFacing == CameraSelector.LENS_FACING_BACK
            ) {
                CameraSelector.Builder()
                    .requireLensFacing(lensFacing)
                    .addCameraFilter(wideCameraFilter(wideCameraId))
                    .build()
            } else {
                CameraSelector.Builder().requireLensFacing(lensFacing).build()
            }
            val camera = provider.bindToLifecycle(
                lifecycleOwner,
                selector,
                preview,
                capture,
            )
            sensorOrientation = readSensorOrientation(camera)
            android.util.Log.i("GlView", "sensorOrientation=$sensorOrientation")

            /*
             * 줌 범위 읽기 + 의도 줌 재적용.
             * 재바인딩(렌즈 전환)으로 줌은 1로 리셋되므로 zoomTarget을 다시 걸어 준다.
             * 초광각은 1x가 0.5x 의미 — zoomTarget을 1로 리셋해 칩 상태와 맞춘다.
             */
            cameraControl = camera.cameraControl
            /*
             * 줌 범위 관찰 — bind 시점 1회 읽기로는 부족했음 (버그 보고 2026-12-08 "줌 다이얼 조절 안됨").
             * 변경 전 정책: zoomState.value를 한 번만 읽고 끝 — bind 직후 값이 기본(1,1)일 수 있다.
             * 변경 후 정책: observeForever 리스너로 실제 범위가 갱신되면 zoomMin/zoomMax를
             *   동기화만 하고, 의도 줌 재적용은 제거한다.
             * 변경 이유: 리스너 안에서 setZoomRatio을 매번 다시 부르면
             *   "set → 세션 갱신 → zoomState 갱신 → set" 루프가 생기며 저사양 기기에서
             *   CameraX 세션 재설정이 Heap을 폭발시켰다 (OOM 2026-12-08).
             *   실제 줌 적용은 pill/핀치 클릭 경로가 이미 한다.
             * 영향 범위: 줌 범위 갱신 경로만.
             */
            prevZoomObserver?.let {
                runCatching { camera.cameraInfo.zoomState.removeObserver(it) }
            }
            val zoomObserver = androidx.lifecycle.Observer<androidx.camera.core.ZoomState> { zs ->
                zs ?: return@Observer
                zoomMin = zs.minZoomRatio
                zoomMax = zs.maxZoomRatio
            }
            prevZoomObserver = zoomObserver
            camera.cameraInfo.zoomState.observeForever(zoomObserver)
            if (useWide) {
                zoomTarget = 1f
            } else {
                val applied = zoomTarget.coerceIn(zoomMin, zoomMax)
                runCatching { camera.cameraControl.setZoomRatio(applied) }
            }
            android.util.Log.i(
                "GlView",
                "zoom bind: useWide=$useWide target=$zoomTarget range=[$zoomMin,$zoomMax] wideId=$wideCameraId",
            )

            /*
             * 회전 처리 주체.
             * SurfaceRequest.provide() 시 SurfaceTransformation.targetRotation =
             *   센서방향 + 화면회전 — CameraX가 회전 끝낸 버퍼를 주므로 shader는 ST 행렬만.
             * 변경 이유: Preview.targetRotation setter는 sensor=90에서
             *   "Unsupported surface rotation: 90"으로 실패 — provide() 경로가 표준.
             */
            // SAM 변환이 모호해서 명시적 오버라이드로 전달
            preview.setSurfaceProvider(
                androidx.camera.core.Preview.SurfaceProvider { request: androidx.camera.core.SurfaceRequest ->
                    gl.provideOrHold(request)
                }
            )
            /*
             * 전면 카메라 뷰파인더 거울 처리 끔 (버그 보고 2026-12-09).
             * 변경 전 정책: 전면일 때만 뷰파인더를 좌우 거울상으로 그리고 저장은 원본 방향.
             *   ① 렌즈를 바꾸는 순간 거울 플래그가 먼저 바뀌어 셰이더가 다시 만들어지면서
             *   이전 카메라 프레임이 한 번 좌우 뒤집혀 보였고, ② 전면 뷰파인더가 저장본과
             *   좌우가 달랐다.
             * 변경 후 정책: 전·후면 모두 거울 처리 없이 그린다 — 뷰파인더 = 저장본.
             *   플래그가 바뀌지 않으므로 전환 중 셰이더 재생성·좌우 깜빡임도 없다.
             * 영향 범위: 전면 카메라 뷰파인더 표시만. 저장 경로 불변.
             */
            gl.filmRenderer.mirrored = false
            gl.requestFrame()
            android.util.Log.i("GlView", "bindToLifecycle 완료")

            val res = preview.resolutionInfo?.resolution
            android.util.Log.i("GlView", "resolution=${res?.width}x${res?.height}")
            if (res != null) {
                gl.setDefaultBufferSize(res.width, res.height)
                gl.filmRenderer.bufferW = res.width
                gl.filmRenderer.bufferH = res.height
            }
            // CameraX가 회전 끝낸 버퍼가 오므로 shader 회전 불필요 (TransformationInfo 경로)
            gl.filmRenderer.rotationDeg = 0
            gl.filmRenderer.cropX = 1f
            gl.filmRenderer.cropY = 1f
            gl.onViewSizeChanged = {}
            applyViewfit(gl)

            // 화면 회전 실시간 추종 — 회전 시 뷰파인더가 뒤틀리면 안 된다
            val rotationListener = object : android.hardware.display.DisplayManager.DisplayListener {
                override fun onDisplayAdded(displayId: Int) {}
                override fun onDisplayRemoved(displayId: Int) {}
                override fun onDisplayChanged(displayId: Int) {
                    currentGl[0]?.let { applyViewfit(it) }
                }
            }
            val dm = context.getSystemService(android.content.Context.DISPLAY_SERVICE)
                as android.hardware.display.DisplayManager?
            dm?.unregisterDisplayListener(rotationListener)
            dm?.registerDisplayListener(rotationListener, null)
        } catch (e: Exception) {
            android.util.Log.e("GlView", "bind 실패", e)
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (hasCameraPermission) {
            AndroidView(
                factory = { ctx ->
                    CameraGlSurfaceView(ctx).also {
                        glView = it
                        currentGl[0] = it
                        // 이미 재개된 화면이면 GL 스레드를 바로 켠다
                        if (lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                            it.onResume()
                        }
                    }
                },
                /*
                 * 핀치 줌 — 기기별 줌 범위는 zoomState에서 런타임에 읽어 범용으로 동작.
                 * 변경 이유: 요구사항 2026-12-08 — "기본 카메라 기능, 0.5x~줌" (기본 카메라 UX).
                 * 영향 범위: 뷰파인더 제스처만. 배율은 곱셈 누적 → 자연스러운 연속 줌.
                 */
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(cameraControl) {
                        detectTransformGestures { _, _, scale, _ ->
                            if (scale == 1f || cameraControl == null) return@detectTransformGestures
                            val next = (zoomTarget * scale).coerceIn(zoomMin, zoomMax)
                            if (next != zoomTarget) {
                                zoomTarget = next
                                cameraControl?.setZoomRatio(next)
                            }
                            // 핀치 중에도 줌 다이얼에 실시간 배율 표시
                            showZoomDial(autoHide = true)
                        }
                    },
            )
        } else {
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    stringResource(R.string.camera_permission_rationale),
                    color = FilmCream,
                    modifier = Modifier.padding(24.dp),
                )
                Text(
                    stringResource(R.string.camera_permission_allow),
                    color = FilmAmber,
                    modifier = Modifier
                        .clickable { permissionLauncher.launch(Manifest.permission.CAMERA) }
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                )
            }
        }

        /*
         * 크롭 프레임 가이드 — 제거 (요구사항 2026-12-08: "가이드라인은 제거해").
         * 비율 피드백은 뷰파인더 자체가 비율별 레터박스/크롭으로 반영한다 (applyViewfit 참고).
         */

        /*
         * 상단 줌 배지 — 제거 (2026-12-09).
         * 변경 전 정책: 배율 ≠ 1x일 때 화면 위쪽에 큰 배율 배지(최근엔 패널 접었을 때만).
         * 변경 후 정책: 오른쪽 세로 줌 다이얼이 항상 현재 배율을 보여 주므로 배지는 띄우지 않는다.
         * 영향 범위: 표시만 — 줌 상태·렌더 경로 불변.
         */

        /*
         * 촬영 효과 — 셔터를 누르면 뷰파인더가 순간 검게 닫혔다 열린다 (요구사항 2026-12-08
         *   "사진 찍으면 찍힌 애니메이션 효과"). 표준 카메라의 셔터 깜빡임과 같은 방식.
         * 변경 전 정책: 셔터 버튼만 1.12배 커졌다 돌아옴 — 찍혔는지 체감이 약했다.
         * 변경 후 정책: 60ms 동안 85%까지 어두워졌다가 260ms에 걸쳐 원래대로.
         *   컨트롤보다 아래(뷰파인더 위)에 깔아 버튼은 가리지 않는다. 터치는 통과.
         * 영향 범위: 촬영 순간 표시만. 촬영·저장 경로 불변.
         */
        if (captureFlash.value > 0f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = captureFlash.value }
                    .background(Color.Black),
            )
        }

        /*
         * 좌측 세로 강도 슬라이더 (요구사항 2026-12-08: "강도 슬라이더 얇게,
         *   화면 왼쪽에 세로로"). 위=강하게, 아래=미세. 패널과 무관하게 항상 표시.
         * 영향 범위: 필터 강도 조절 UI만 — setIntensity 경로 불변.
         */
        if (hasCameraPermission) {
            VerticalIntensitySlider(
                value = intensity,
                onValueChange = viewModel::setIntensity,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 4.dp)
                    .height(170.dp)
                    .width(36.dp),
            )
        }

        /*
         * 우측 세로 줌 다이얼 (요구사항 2026-12-09 "줌 다이얼 눈금으로 우측에 세로 형태로").
         * 변경 전 정책: 하단 줌 줄을 가로로 끌 때만 그 자리에 가로 눈금 다이얼이 잠깐 떴다.
         * 변경 후 정책: 좌측 강도 슬라이더와 짝을 이루도록 화면 오른쪽 가장자리에 세로 눈금자를
         *   항상 둔다. 위로 끌면 확대·아래로 끌면 축소, 눈금이 손가락을 따라 흐르고 가운데 주황
         *   표시선 옆에 현재 배율을 실시간 표시. 1·2·4·최대 눈금을 지나면 짧은 진동.
         *   조작·핀치 중에는 진하게, 평소에는 흐리게(뷰파인더 가림 최소화).
         *   초광각(0.5x) 상태에서 끌면 표준 렌즈 1x로 돌아와 이어서 조절.
         * 영향 범위: 줌 입력·표시 UI만. setZoomRatio 경로 불변.
         */
        if (hasCameraPermission) {
            val showWideDial = wideCameraId != null && lensFacing == CameraSelector.LENS_FACING_BACK
            val dialHaptic = LocalHapticFeedback.current
            VerticalZoomDial(
                zoom = if (useWide) 0.5f else zoomTarget,
                zoomMin = if (showWideDial) 0.5f else zoomMin,
                zoomMax = zoomMax,
                active = zoomDialActive,
                onDragStart = { showZoomDial(autoHide = false) },
                onDragEnd = { showZoomDial(autoHide = true) },
                onDrag = { factor ->
                    val ctrl = cameraControl
                    if (ctrl != null) {
                        if (useWide) {
                            useWide = false
                            zoomTarget = 1f
                        } else {
                            val prev = zoomTarget
                            val next = (zoomTarget * factor).coerceIn(zoomMin, zoomMax)
                            if (next != zoomTarget) {
                                zoomTarget = next
                                ctrl.setZoomRatio(next)
                                // 주요 배율 눈금을 지나면 짧은 진동
                                val marks = listOf(1f, 2f, 4f, zoomMax.toInt().toFloat())
                                if (marks.any { m -> (prev - m) * (next - m) < 0f || next == m }) {
                                    dialHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        }
                    }
                },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 4.dp)
                    .height(260.dp)
                    .width(64.dp),
            )
        }

        Column(Modifier.fillMaxSize()) {
            // 상단: 플래시·셔터음 / 로고 / PRO
            // 상단 여백 축소 (요구사항 2026-12-09): 줄 위 8dp → 0, 아래 4dp, 아이콘 버튼 48dp → 40dp
            Row(
                Modifier.fillMaxWidth().statusBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(modifier = Modifier.size(40.dp), onClick = {
                        flashOn = !flashOn
                        imageCapture?.flashMode =
                            if (flashOn) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
                    }) {
                        Icon(
                            imageVector = if (flashOn) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                            contentDescription = stringResource(R.string.cd_flash),
                            tint = FilmCream,
                        )
                    }
                    // 셔터음 토글 — ON: 옛날 카메라 셔터음, OFF: 무음 (요구사항 2026-12-08)
                    IconButton(
                        modifier = Modifier.size(40.dp),
                        onClick = { viewModel.setShutterSoundOn(!shutterSoundOn) },
                    ) {
                        Icon(
                            imageVector =
                                if (shutterSoundOn) Icons.Filled.VolumeUp else Icons.Filled.MusicOff,
                            contentDescription = stringResource(
                                if (shutterSoundOn) R.string.cd_shutter_sound_on else R.string.cd_shutter_sound_off
                            ),
                            tint = if (shutterSoundOn) FilmCream else FilmMuted,
                        )
                    }
                }
                Text(
                    "FILMROLL",
                    color = FilmAmber,
                    fontWeight = FontWeight.Black,
                    fontSize = 14.sp,
                    letterSpacing = 6.sp,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "ROLLS",
                        color = FilmCream,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .border(1.dp, FilmMuted, RoundedCornerShape(4.dp))
                            .clickable { onOpenRolls() }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                    Text(
                        "PRO",
                        color = FilmAmber,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .border(1.dp, FilmAmber, RoundedCornerShape(4.dp))
                            .clickable { onOpenPro() }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            /*
             * 하단 컨트롤 — 표준 카메라 구조 (2026-12-08).
             * 변경 전 정책: 접기 토글(화살표 행) → 필름 정보 → 비율 칩 → 다이얼 →
             *   강도 슬라이더 → 줌 슬라이더 → 셔터 — 요소가 여섯 줄이라 산만하고
             *   비율 칩이 줌 기능과 섞여 있었다.
             * 변경 후 정책 — 표준 3단 구조:
             *   1단 줌 pill: [전환] [ .5|1|2|4 pill 중앙 ] [강도] — 핀치와 동기화
             *   2단 필름 다이얼: 중앙 고정 휠 (요구사항 유지) — 접기 시 숨겨짐
             *   3단 셔터 행: [갤러리] [셔터 88dp] [전환]
             *   상단: 선택 필름 라벨 한 줄 + 접기 토글(얇은_chevron)
             *   비율: 필름 다이얼 위 작은 pill — 줌과 분리
             * 영향 범위: 컨트롤 UI만. 촬영·저장 경로 불변.
             */
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(top = 4.dp, bottom = 16.dp)
                    .navigationBarsPadding(),
            ) {
                // 상단: 접기 토글(가운데 얇은 chevron) + 선택 필름 라벨 한 줄
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        selectedFilm.name,
                        color = FilmAmber,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                    )
                    Spacer(Modifier.weight(1f))
                    var arrowRotation by remember { mutableStateOf(0f) }
                    IconButton(
                        onClick = {
                            panelExpanded = !panelExpanded
                            arrowRotation = if (panelExpanded) 180f else 0f
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = stringResource(
                                if (panelExpanded) R.string.cd_collapse_controls else R.string.cd_expand_controls
                            ),
                            tint = FilmMuted,
                            modifier = Modifier
                                .size(20.dp)
                                .rotate(arrowRotation),
                        )
                    }
                }

                /*
                 * 접기/펼치기 — 필름 다이얼 + 강도 슬라이더만 접는다 (요구사항:
                 * "영역 너무 많이 차지"). 줌 pill과 셔터 행은 항상 표시.
                 * expand/shrink + fade — 감성 앱 기준 부드러운 전환.
                 */
                AnimatedVisibility(
                    visible = panelExpanded,
                    enter = expandVertically(animationSpec = tween(280, easing = FastOutSlowInEasing)) +
                        fadeIn(tween(220)),
                    exit = shrinkVertically(animationSpec = tween(240, easing = FastOutSlowInEasing)) +
                        fadeOut(tween(180)),
                ) {
                    Column {
                        // 비율 pill 행 — 3:4 · 9:16 · 1:1 · FULL (알약 칩)
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        ) {
                            ASPECT_OPTIONS.forEach { (key, label) ->
                                val selected = aspectRatio == key
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            if (selected) FilmAmber.copy(alpha = 0.18f)
                                            else Color.Black.copy(alpha = 0.35f)
                                        )
                                        .border(
                                            1.dp,
                                            if (selected) FilmAmber else FilmMuted.copy(alpha = 0.4f),
                                            RoundedCornerShape(50),
                                        )
                                        .clickable { viewModel.setAspectRatio(key) }
                                        .padding(horizontal = 14.dp, vertical = 5.dp),
                                ) {
                                    Text(
                                        label,
                                        color = if (selected) FilmAmber else FilmMuted,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    )
                                }
                            }
                        }

                // 필름 다이얼 — 가운데 고정 선택 프레임 + 리스트 좌우 스크롤 (요구사항 2026-12-08)
                /*
                 * 변경 전 정책: LazyRow 가변 폭 — 선택 표시가 중앙 고정이 아니고
                 *   중앙 정렬 오프셋을 계산할 수 없어 어긋났음.
                 * 변경 후 정책:
                 *   1. 칩 폭 96dp 고정 + Row/horizontalScroll (항목 10개 — LazyRow 불필요)
                 *   2. 중앙 고정 선택 프레임(amber 괄호) — 리스트가 그 아래로 움직임
                 *   3. 선택 변경 시 animateScrollBy로 중앙까지 굴러감
                 *   4. 스와이프 정지 시 해석적 계산으로 중앙 칩 선택 + 햅틱(LongPress) + 정렬
                 * 변경 이유: 필름 다이얼(휠) UX — 요구사항 "가운데 고정, 리스트가 움직이는 방식".
                 * 영향 범위: 필름 선택 UI만. 카메라 파이프라인 불변.
                 */
                val haptic = LocalHapticFeedback.current
                val scrollState = rememberScrollState()
                val density = LocalDensity.current
                val itemW = with(density) { 96.dp.roundToPx() }
                val itemGap = with(density) { 8.dp.roundToPx() }
                val sidePad = with(density) { 160.dp.roundToPx() }
                val filmCount = FilmCatalog.ALL.size

                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val viewportPx = with(density) { maxWidth.toPx() }.toInt()
                    // 항목 i의 스크롤 위치: i가 viewport 한가운데 오도록
                    fun scrollValueFor(i: Int): Int =
                        sidePad + i * (itemW + itemGap) + itemW / 2 - viewportPx / 2
                    val maxScroll = (2 * sidePad + filmCount * itemW + (filmCount - 1) * itemGap - viewportPx)
                        .coerceAtLeast(0)

                    // 선택된 필름이 중앙까지 굴러감
                    LaunchedEffect(selectedFilm.id, viewportPx) {
                        val index = FilmCatalog.ALL.indexOfFirst { it.id == selectedFilm.id }
                        if (index >= 0 && viewportPx > 0) {
                            val target = scrollValueFor(index).coerceIn(0, maxScroll)
                            val delta = target - scrollState.value
                            if (kotlin.math.abs(delta) > 4) {
                                scrollState.animateScrollTo(
                                    target,
                                    animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing),
                                )
                            }
                        }
                    }

                    /*
                     * 스냅: 스크롤 정지 → "현재 중앙에 선 칩" 선택 + 정렬.
                     * 변경 전 정책: 선택된 필름 기준(selIndex)으로 의도를 판정 —
                     *   빠르게 플릭해 끝까지 가면 selIndex+1로 되돌아와
                     *   "이전 항목이 다시 선택됐다"는 버그가 있었다 (버그 보고 2026-12-08).
                     * 변경 후 정책:
                     *   1. 스크롤 정지 위치에서 뷰포트 중앙에 가장 가까운 칩 인덱스를 계산.
                     *   2. 그 칩을 선택하고 정확히 중앙으로 정렬 (플릭 거리 무관).
                     *   3. Pro 잠긴 칩이면 선택 대신 현재 선택 필름 위치로 복귀.
                     * 영향 범위: 필름 다이얼 스냅 동작만.
                     */
                    LaunchedEffect(scrollState.isScrollInProgress) {
                        if (scrollState.isScrollInProgress || viewportPx <= 0) return@LaunchedEffect
                        val per = itemW + itemGap
                        // 뷰포트 중앙의 콘텐츠 좌표 → 가장 가까운 칩 인덱스
                        val centerContent = scrollState.value + viewportPx / 2f
                        val idx = kotlin.math.round(
                            (centerContent - sidePad - itemW / 2f) / per
                        ).toInt().coerceIn(0, filmCount - 1)
                        val selIndex = FilmCatalog.ALL.indexOfFirst { it.id == selectedFilm.id }
                        // 이미 중앙 정렬 + 같은 칩이면 종료
                        val anchored = scrollValueFor(if (selIndex >= 0) selIndex else 0)
                        if (idx == (if (selIndex >= 0) selIndex else 0) &&
                            kotlin.math.abs(scrollState.value - anchored) <= 4
                        ) return@LaunchedEffect
                        val film = FilmCatalog.ALL.getOrNull(idx)
                        val unlocked = film != null && FilmCatalog.isUnlocked(film, proUnlocked)
                        // 잠긴 칩 위면 그 자리에서 선택하지 않고 현재 선택 필름 위치로 복귀
                        val target = scrollValueFor(if (unlocked) idx else (if (selIndex >= 0) selIndex else 0))
                            .coerceIn(0, maxScroll)
                        val delta = target - scrollState.value
                        if (kotlin.math.abs(delta) > 4) {
                            scrollState.animateScrollTo(
                                target,
                                animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                            )
                        }
                        if (unlocked && film!!.id != selectedFilm.id) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.selectFilm(film)
                        }
                    }

                    Row(
                        Modifier
                            .horizontalScroll(scrollState)
                            .padding(horizontal = 160.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilmCatalog.ALL.forEach { film ->
                            Box(
                                Modifier
                                    .width(96.dp)
                                    /*
                                     * 필름 다이얼 칸 높이 (요구사항 2026-12-09 "필터 선택 위아래 공간 줄여줘").
                                     * 변경 전 정책: 74dp — 칩(약 32dp) 위아래로 각 20dp 가까이 빈 공간.
                                     * 변경 후 정책: 44dp — 선택 칩 1.05배 확대까지 담는 최소 높이.
                                     * 영향 범위: 카메라 하단 패널 높이만. 다이얼 스냅·선택 동작 불변.
                                     */
                                    .height(44.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                FilmChip(
                                    film = film,
                                    selected = film.id == selectedFilm.id,
                                    locked = film.pro && !proUnlocked,
                                    onSelect = {
                                        if (FilmCatalog.isUnlocked(film, proUnlocked)) {
                                            viewModel.selectFilm(film)
                                        } else {
                                            onOpenPro()
                                        }
                                    },
                                )
                            }
                        }
                    }
                }

                /*
                 * 줌 pill 행 — 프리셋 pill (.5/1/2/4) + 강도 슬라이더.
                 * 변경 전 정책: log 매핑 슬라이더가 전폭을 차지 — 줌 pill이 표준 아님.
                 * 변경 후 정책:
                 *   1. 중앙 pill: .5 · 1 · 2 · 4 (선택 밴드 하이라이트) — 핀치 줌과 동기화
                 *   2. 우측 강도 슬라이더(미세~강하게) 축소 배치
                 *   3. 초광각 없는 기기에선 .5 pill 숨김 (범용)
                 * 변경 이유: 2026-12-08 — 표준 카메라 줌 컨트롤 구조 적용.
                 *   핀치 줌은 그대로 유지 — pill은 프리셋 점프용 보조.
                 * 영향 범위: 줌·강도 UI만. setZoomRatio 경로 불변.
                 */
                val showWide = wideCameraId != null && lensFacing == CameraSelector.LENS_FACING_BACK
                /*
                 * 줌 pill — 화면 가운데 정렬 + 기기 최대줌 칩 (요구사항 2026-12-08).
                 * 변경 전 정책: 강도 슬라이더가 좌측, pill+라벨이 우측 — 가운데 아님,
                 *   최대 칩이 4x로 고정되어 기기 최대줌(예: 최대 10x 기기)에 못 감.
                 * 변경 후 정책:
                 *   1. pill을 행 가운데 정렬 — [.5] 1 2 4 [최대] (최대 = zoomMax.toInt(),
                 *      4와 같으면 중복 생략). 탭 시 그 배율로 점프.
                 *   2. 강도 슬라이더는 화면 좌측 세로형으로 이동 (아래 별도 컴포저블).
                 *   3. 현재 배율은 상단 줌 배지가 표시 — 중복 라벨 제거.
                 * 영향 범위: 줌 UI만. setZoomRatio 경로 불변.
                 */
                /*
                 * 줌 다이얼 위치 변경 (요구사항 2026-12-09 "줌 다이얼 눈금을 우측에 세로 형태로").
                 * 변경 전 정책: 이 줄을 가로로 끌면 칩 자리가 가로 눈금 다이얼로 바뀌었다.
                 * 변경 후 정책: 연속 줌 다이얼은 화면 오른쪽 세로 눈금자(VerticalZoomDial)로 옮기고,
                 *   이 줄은 프리셋 칩(.5·1·2·4·최대) 탭 점프만 맡는다.
                 * 영향 범위: 하단 줌 줄 입력만. 칩 탭·setZoomRatio 경로 불변.
                 */
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    contentAlignment = Alignment.Center,
                ) {
                Row(
                    Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.4f))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val maxChip = zoomMax.toInt().coerceAtLeast(4)
                        val zoomChips = buildList {
                            if (showWide) add(0.5f)
                            add(1f); add(2f); add(4f)
                            if (maxChip != 4) add(maxChip.toFloat())
                        }
                        zoomChips.forEach { z ->
                            val isMax = z == maxChip.toFloat() && maxChip != 4
                            val selected = when {
                                z == 0.5f -> useWide
                                useWide -> false
                                z == 1f -> zoomTarget <= 1.05f
                                isMax -> zoomTarget >= maxChip * 0.6f
                                z == 2f -> zoomTarget > 1.05f && zoomTarget < 3f
                                z == 4f -> !isMax && zoomTarget >= 3f && zoomTarget < maxChip * 0.6f
                                else -> zoomTarget >= 3f
                            }
                            // 선택 칩은 현재 배율을 그대로 표시 (예: 2.3x) — 기본 카메라와 같은 방식
                            val label = when {
                                selected && z == 0.5f -> ".5x"
                                selected -> formatZoom(zoomTarget) + "x"
                                z == 0.5f -> ".5"
                                else -> "${z.toInt()}"
                            }
                            Text(
                                label,
                                color = if (selected) FilmAmber else FilmMuted,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) FilmAmber.copy(alpha = 0.18f)
                                        else Color.Transparent
                                    )
                                    .clickable {
                                        if (z == 0.5f && showWide) {
                                            useWide = true
                                        } else {
                                            useWide = false
                                            zoomTarget = z.coerceIn(zoomMin, zoomMax)
                                            cameraControl?.setZoomRatio(zoomTarget)
                                        }
                                    }
                                    .padding(horizontal = 11.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
                } // 줌 영역 Box 끝
                    }
                } // AnimatedVisibility 끝 — 줌 pill·셔터 행은 항상 표시

                // 셔터 행
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onOpenGalleryPicker) {
                        Icon(
                            Icons.Filled.PhotoLibrary,
                            contentDescription = stringResource(R.string.cd_import_gallery),
                            tint = FilmCream,
                        )
                    }

                    val pulseScale by animateFloatAsState(if (shutterPulse) 1.12f else 1f)
                    Box(
                        Modifier
                            .size(76.dp)
                            .scale(pulseScale)
                            .background(if (saving) FilmMuted else FilmCream, CircleShape)
                            .border(3.dp, FilmAmber, CircleShape)
                            .clickable(enabled = !saving && hasCameraPermission) {
                                shutterPulse = true
                                scope.launch {
                                    delay(140)
                                    shutterPulse = false
                                }
                                // 셔터 막이 닫혔다 열리는 느낌: 빠르게 어두워졌다 천천히 밝아짐
                                scope.launch {
                                    captureFlash.snapTo(0f)
                                    captureFlash.animateTo(
                                        0.85f, tween(durationMillis = 60, easing = FastOutSlowInEasing),
                                    )
                                    captureFlash.animateTo(
                                        0f, tween(durationMillis = 260, easing = FastOutSlowInEasing),
                                    )
                                }
                                /*
                                 * 셔터음 선택 (요구사항 2026-12-08).
                                 * ON: takePicture(시스템 셔터음) / OFF: 무음 촬영 + CLICK 사운드.
                                 * 무음 분기에서 CLICK은 볼륨 0이면 들리지 않아 완전 무음이 된다.
                                 * cropAspect: 뷰파인더(applyViewfit)와 같은 목표 비율로
                                 *   저장 크롭 (WYSIWYG — 요구사항 2026-12-08 비율 선택).
                                 */
                                val gl0 = glView
                                val buf0 = gl0?.bufferSize()
                                val bw0 = buf0?.get(0) ?: 0
                                val bh0 = buf0?.get(1) ?: 0
                                val content0 = if (bw0 > 0 && bh0 > 0) {
                                    if (bw0 > bh0) bh0.toFloat() / bw0 else bw0.toFloat() / bh0
                                } else 0.75f
                                val target0 = aspectFitValue(
                                    aspectRatio, content0, gl0?.width ?: 0, gl0?.height ?: 0
                                )
                                val cropA = if (kotlin.math.abs(target0 - content0) < 0.01f) {
                                    null // 기본 비율이면 크롭 생략
                                } else target0
                                if (shutterSoundOn) {
                                    captureToFile(context, imageCapture) { file ->
                                        scope.launch {
                                            processAndSave(app, viewModel, file, cropA)
                                        }
                                    }
                                } else {
                                    playShutterClick(context)
                                    captureSilent(context, imageCapture) { file ->
                                        scope.launch {
                                            processAndSave(app, viewModel, file, cropA)
                                        }
                                    }
                                }
                            },
                    )

                    IconButton(onClick = {
                        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                            useWide = false // 전면엔 초광각 없음 — 표준 렌즈로 복귀
                            CameraSelector.LENS_FACING_FRONT
                        } else {
                            CameraSelector.LENS_FACING_BACK
                        }
                    }) {
                        Icon(
                            Icons.Filled.SwitchCamera,
                            contentDescription = stringResource(R.string.cd_switch_camera),
                            tint = FilmCream,
                        )
                    }
                }
            }
        }

        SnackbarHost(
            snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 240.dp),
        )
    }

    /*
     * GLSurfaceView 렌더 스레드 수명 관리.
     * 변경 전 정책: AndroidView factory에서 onResume() 1회 호출, 화면 이탈 시 onPause().
     *   Activity가 백그라운드→포그라운드 될 때 GL 스레드가 재개되지 않아
     *   requestRender()가 들어와도 draw가 멈추고 뷰파인더가 검은 화면으로 남는다.
     * 변경 후 정책: Lifecycle.Event ON_RESUME/ON_PAUSE로 GLSurfaceView를 같은 주기로 맞춘다.
     * 변경 이유: 뷰파인더가 기기 전환·화면 회귀 후에도 계속 그려져야 한다 (실기기 실측).
     * 영향 범위: 카메라 화면 전체. 필터 파라미터·저장 경로는 불변.
     */
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> glView?.onResume()
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> glView?.onPause()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glView?.onPause()
        }
    }
}

/** 배율 표기 — 정수에 가까우면 "2", 아니면 소수 한 자리 "2.3" */
private fun formatZoom(z: Float): String {
    val r = kotlin.math.round(z * 10f) / 10f
    return if (kotlin.math.abs(r - kotlin.math.round(r)) < 0.05f) {
        kotlin.math.round(r).toInt().toString()
    } else {
        String.format(java.util.Locale.US, "%.1f", r)
    }
}

/*
 * 세로 줌 다이얼 (요구사항 2026-12-09 "줌 다이얼 눈금으로 우측에 세로 형태로").
 * 로그 스케일 눈금이 현재 배율을 세로 가운데 두고 위아래로 흐르고, 가운데 주황 표시선 왼쪽에
 *   현재 배율(예: 2.3x)을 실시간으로 띄운다.
 * 입력: 세로 드래그 — 위로 끌면 확대. 눈금 간격(높이 1/3 = e배)과 드래그 배율 스케일이 같아
 *   눈금이 손가락에 붙어 움직인다(위로 끌면 눈금도 위로 올라가며 큰 배율이 가운데로 온다).
 * 눈금 단위: 1~2x 0.1, 2~4x 0.2, 4~10x 0.5, 10x 이상 1. 주요 눈금(.5·1·2·4·10·최대)은 길게 + 숫자.
 * 조작 중(active)에는 진하게, 평소엔 흐리게. 위아래 끝으로 갈수록 흐리게.
 * 영향 범위: 줌 입력·표시만. 실제 배율 적용은 onDrag 호출측(setZoomRatio).
 */
@Composable
private fun VerticalZoomDial(
    zoom: Float,
    zoomMin: Float,
    zoomMax: Float,
    active: Boolean,
    onDragStart: () -> Unit,
    onDragEnd: () -> Unit,
    onDrag: (factor: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val tickLabelStyle = androidx.compose.ui.text.TextStyle(color = FilmCream, fontSize = 9.sp)
    val latestStart by rememberUpdatedState(onDragStart)
    val latestEnd by rememberUpdatedState(onDragEnd)
    val latestDrag by rememberUpdatedState(onDrag)
    val dialAlpha by animateFloatAsState(if (active) 1f else 0.6f, tween(200), label = "zoomDialAlpha")
    Box(
        modifier
            .graphicsLayer { alpha = dialAlpha }
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = if (active) 0.45f else 0.2f))
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { latestStart() },
                    onDragEnd = { latestEnd() },
                    onDragCancel = { latestEnd() },
                ) { change, dragAmount ->
                    change.consume()
                    // 높이 1/3 끌면 e배 — 위(음수)로 끌면 확대
                    val k = size.height / 3f
                    latestDrag(kotlin.math.exp(-dragAmount / k))
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val k = size.height / 3f
            val cy = size.height / 2f
            val cur = kotlin.math.ln(zoom.coerceAtLeast(0.05f))
            val tickRight = size.width - 6.dp.toPx()
            val minorW = 6.dp.toPx()
            val majorW = 11.dp.toPx()
            val maxT = kotlin.math.round(zoomMax * 10f).toInt()
            val minT = kotlin.math.round(zoomMin * 10f).toInt().coerceAtLeast(1)
            val majors = setOf(5, 10, 20, 40, 100, (zoomMax.toInt()) * 10)
            for (t in minT..maxT) {
                val step = when {
                    t < 20 -> 1
                    t < 40 -> 2
                    t < 100 -> 5
                    else -> 10
                }
                val major = t in majors
                if (t % step != 0 && !major) continue
                // 큰 배율이 아래쪽 — 위로 끌면 눈금이 따라 올라가며 큰 배율이 가운데로 온다
                val y = cy + (kotlin.math.ln(t / 10f) - cur) * k
                if (y < 0f || y > size.height) continue
                val fade = (1f - kotlin.math.abs(y - cy) / cy).coerceIn(0f, 1f)
                val alpha = 0.15f + 0.75f * fade
                drawLine(
                    color = FilmCream.copy(alpha = alpha),
                    start = Offset(tickRight - if (major) majorW else minorW, y),
                    end = Offset(tickRight, y),
                    strokeWidth = (if (major) 1.5.dp else 1.dp).toPx(),
                )
                // 숫자는 가운데 현재 배율 표시와 겹치지 않는 곳에만
                if (major && kotlin.math.abs(y - cy) > 12.dp.toPx()) {
                    val text = if (t == 5) ".5" else formatZoom(t / 10f)
                    val layout = measurer.measure(text, tickLabelStyle)
                    drawText(
                        textLayoutResult = layout,
                        alpha = alpha,
                        topLeft = Offset(
                            tickRight - majorW - 3.dp.toPx() - layout.size.width,
                            y - layout.size.height / 2f,
                        ),
                    )
                }
            }
            // 가운데 표시선 — 현재 배율 위치
            drawLine(
                color = FilmAmber,
                start = Offset(tickRight - majorW - 2.dp.toPx(), cy),
                end = Offset(size.width - 2.dp.toPx(), cy),
                strokeWidth = 2.dp.toPx(),
            )
        }
        // 실시간 배율 — 표시선 왼쪽
        Text(
            formatZoom(zoom) + "x",
            color = FilmAmber,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.align(Alignment.CenterStart).padding(start = 4.dp),
        )
    }
}

/** 세로 강도 슬라이더 — Compose 기본 Slider는 가로 전용이라 수동 구현 */
@Composable
private fun VerticalIntensitySlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    /*
     * 드래그 = 손가락 위치를 그대로 값으로 (위 끝 1, 아래 끝 0).
     * 변경 전 정책: pointerInput(Unit) 안에서 value를 상대 이동량으로 더했는데,
     *   람다가 첫 컴포지션의 value를 고정 캡처해 드래그해도 매번 초기값 기준으로
     *   계산 → 슬라이더가 안 움직였다 (버그 보고 2026-12-08).
     * 변경 후 정책: 터치 시작·이동 위치의 y를 절대값으로 환산 — 캡처 문제 없음.
     * 영향 범위: 카메라 좌측 강도 슬라이더 조작만.
     */
    var trackH by remember { mutableStateOf(0f) }
    val latestOnChange by rememberUpdatedState(onValueChange)
    Box(
        modifier = modifier.pointerInput(Unit) {
            trackH = size.height.toFloat()
            fun yToValue(y: Float): Float =
                if (size.height > 0) (1f - y / size.height).coerceIn(0f, 1f) else 0f
            detectVerticalDragGestures(
                onDragStart = { off -> latestOnChange(yToValue(off.y)) },
            ) { change, _ ->
                change.consume()
                latestOnChange(yToValue(change.position.y))
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        // 얇은 트랙 (2dp)
        Canvas(Modifier.fillMaxHeight().width(2.dp)) {
            drawRoundRect(
                color = FilmMuted.copy(alpha = 0.4f),
                cornerRadius = CornerRadius(1.dp.toPx()),
            )
        }
        // 채워진 부분 (값만큼 아래에서부터)
        Canvas(Modifier.fillMaxHeight().width(2.dp)) {
            val h = size.height
            drawRoundRect(
                color = FilmAmber,
                topLeft = Offset(0f, h * (1f - value)),
                size = Size(size.width, h * value),
                cornerRadius = CornerRadius(1.dp.toPx()),
            )
        }
        // thumb (작은 원)
        // 위치: value 1 = 트랙 위 끝, 0 = 아래 끝 (채움 막대와 같은 방향)
        Box(
            Modifier
                .align(Alignment.Center)
                .graphicsLayer {
                    translationY = (0.5f - value) * trackH.coerceAtLeast(0f)
                }
                .size(14.dp)
                .clip(CircleShape)
                .background(FilmAmber)
        )
    }
}

/** ProcessCameraProvider를 블록 없이 조회 */
private suspend fun suspendProcessCameraProvider(context: android.content.Context): ProcessCameraProvider? =
    suspendCancellableCoroutine { cont ->
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            cont.resume(runCatching { future.get() }.getOrNull())
        }, ContextCompat.getMainExecutor(context))
    }

/*
 * 셔터음 ON 경로: ImageCapture.takePicture → 시스템 셔터음과 함께 저장.
 */
private fun captureToFile(
    context: android.content.Context,
    capture: ImageCapture?,
    onSaved: (File) -> Unit,
) {
    val ic = capture ?: run {
        android.util.Log.w("CameraScreen", "촬영: imageCapture null")
        return
    }
    val file = File(context.cacheDir, "shot_${System.currentTimeMillis()}.jpg")
    val output = ImageCapture.OutputFileOptions.Builder(file).build()
    ic.takePicture(
        output,
        ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                android.util.Log.i("CameraScreen", "촬영: onImageSaved ${file.name}")
                onSaved(file)
            }

            override fun onError(exc: ImageCaptureException) {
                // 셔터 실패는 조용히 넘긴다 — 다음 시도로 충분
                android.util.Log.w("CameraScreen", "촬영 실패", exc)
            }
        },
    )
}

/*
 * 무음 촬영 경로 (요구사항 2026-12-08 — 옛날 촬영음/무음 선택).
 * 한시적 구현: 무음 모드에서도 takePicture 경로를 쓴다.
 * CameraX 1.4.2에 captureAudioMode API가 없어 HAL 셔터음을 끌 수 없고,
 * 완전 무음은 ImageProxy(ImageReader) 별도 바인딩이 필요 — 후속 작업.
 * 현재 무음 모드의 차이: 셔터 클릭 사운드 재생 + 시스템 볼륨에 의존.
 */
private fun captureSilent(
    context: android.content.Context,
    capture: ImageCapture?,
    onSaved: (File) -> Unit,
) {
    captureToFile(context, capture, onSaved)
}

/** 셔터 클릭 사운드 — 무음 모드에서 셔터감 표현. 볼륨 0이면 완전히 무음 */
private fun playShutterClick(context: android.content.Context) {
    runCatching {
        // ToneGenerator: 짧은 확인 톤 — 시스템 사운드 볼륨을 따라간다
        val tg = android.media.ToneGenerator(
            android.media.AudioManager.STREAM_SYSTEM,
            60,
        )
        tg.startTone(android.media.ToneGenerator.TONE_PROP_ACK, 40)
        // 톤이 난 뒤 인스턴스 회수
        android.os.Handler(android.os.Looper.getMainLooper())
            .postDelayed({ tg.release() }, 120)
    }
}

/** 촬영 파일 → 필름 적용 → Roll 저장 (백그라운드). 실패는 ViewModel이 메시지 처리 */
private suspend fun processAndSave(
    app: FilmRollApp,
    viewModel: CameraViewModel,
    file: File,
    cropAspect: Float? = null,
) {
    runCatching {
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
        withContext(Dispatchers.Default) {
            val (bitmap, exif) = dev.wonjin.filmroll.editor.ImageLoad.decodeScaled(app, uri)
            // 뷰파인더와 같은 비율로 중앙 크롭 (WYSIWYG) — 크롭본이 별개 객체면 같이 회수
            val cropped = if (cropAspect != null && cropAspect > 0f) {
                dev.wonjin.filmroll.editor.OfflineFilmRenderer.cropBitmapToAspect(bitmap, exif, cropAspect)
            } else bitmap
            val film = viewModel.selectedFilm.value
            val processed = app.container.filmProcessor.process(
                bitmap = cropped,
                params = film.params,
                intensity = viewModel.intensity.value,
                exifOrientation = exif,
            )
            val jpeg = dev.wonjin.filmroll.editor.ImageLoad.jpegBytes(processed)
            viewModel.saveProcessed(jpeg, processed.width, processed.height)
            if (cropped !== bitmap) cropped.recycle()
            bitmap.recycle()
            processed.recycle()
        }
    }.onFailure {
        // 실패 원인 로깅 — runCatching이 삼켰던 저장 실패를 추적용 (2026-12-08 실기기 검증 중)
        android.util.Log.e("CameraScreen", "processAndSave 실패", it)
    }
    file.delete()
}

/** 화면 회전 각도 (deg) */
@Suppress("DEPRECATION")
private fun displayRotationDegrees(view: android.view.View): Int {
    val rotation = if (android.os.Build.VERSION.SDK_INT >= 30) {
        view.display.rotation
    } else {
        (view.context.getSystemService(android.view.WindowManager::class.java))
            .defaultDisplay.rotation
    }
    return rotation * 90
}

/**
 * 뷰파인더 크롭 창 계산.
 *
 * 회전 후 이미지가 화면보다 좁거나 넓어질 때 중앙 크롭(cover)이 되도록
 * 버퍼 UV 창 크기를 돌려준다. 값은 항상 1 이하.
 */
internal fun computeCrop(
    bufferW: Int,
    bufferH: Int,
    viewW: Int,
    viewH: Int,
    rotation: Int,
): Pair<Float, Float> {
    if (viewW <= 0 || viewH <= 0 || bufferW <= 0 || bufferH <= 0) return 1f to 1f
    val av = viewW.toFloat() / viewH
    val bw = bufferW.toFloat()
    val bh = bufferH.toFloat()
    return if (rotation == 90 || rotation == 270) {
        // 화면 가로 ↔ 버퍼 세로
        val a = bh / bw
        if (a > av) 1f to (av / a) else (a / av) to 1f
    } else {
        val a = bw / bh
        if (a > av) (av / a) to 1f else 1f to (a / av)
    }
}

/** 비율 선택지 — (저장 키, 표시 라벨). 순서대로 노출 */
private val ASPECT_OPTIONS = listOf(
    "3:4" to "3:4",
    "9:16" to "9:16",
    "1:1" to "1:1",
    "full" to "Full",
)

/**
 * 선택 비율 키 → 목표 콘텐츠 종횡비(가로/세로, 세로 화면 기준).
 * "3:4"는 센서 전 FOV(콘텐츠 기본 비율), "full"은 화면 종횡비(cover — 화면 꽉 채움).
 * 요구사항 2026-12-08: "full도 디바이스 화면에 맞게 뷰파인더 맞추면 된다" — 복원.
 */
internal fun aspectFitValue(key: String, content: Float, vpW: Int, vpH: Int): Float = when (key) {
    "9:16" -> 9f / 16f
    "1:1" -> 1f
    "full" -> if (vpW > 0 && vpH > 0) vpW.toFloat() / vpH else content
    else -> content
}

/*
 * 소스 종횡비 C를 목표 A로 중앙 크롭하는 uCrop 창 (항상 1 이하).
 * rot=0 + ST 전치 매핑이라 화면 x축 ← 버퍼 v(콘텐츠 가로), y축 ← 버퍼 u(콘텐츠 세로):
 *   A < C(더 좁음) → 가로 크롭 = uCrop.x,  A > C(더 넓음) → 세로 크롭 = uCrop.y.
 * 뷰파인더(applyViewfit)와 저장 크롭이 같은 규칙을 쓴다.
 */
internal fun cropForAspect(target: Float, content: Float): Pair<Float, Float> {
    if (target <= 0f || content <= 0f) return 1f to 1f
    return if (target < content) (target / content) to 1f else 1f to (content / target)
}

/*
 * 초광각 선택 필터 — CameraX 1.4에 Camera2CameraFilter가 없어 CameraFilter 직접 구현.
 * cameraId가 초광각 id와 일치하는 카메라만 통과시킨다.
 */
@OptIn(ExperimentalCamera2Interop::class)
@android.annotation.SuppressLint("UnsafeOptInUsageError")
private fun wideCameraFilter(wideCameraId: String): androidx.camera.core.CameraFilter =
    androidx.camera.core.CameraFilter { cameraInfos ->
        cameraInfos.filter { info ->
            runCatching {
                androidx.camera.camera2.interop.Camera2CameraInfo.from(info).cameraId
            }.getOrNull() == wideCameraId
        }
    }

/*
 * 초광각 카메라 id 탐색 — 기기 하드코딩 없이 camera2 특성으로 판정.
 * 변경 전 정책: (없음) — 0.5x 줌 자체가 없었음.
 * 변경 후 정책: 뒤쪽 카메라 중 "보고된 초점거리가 전부 4mm 이하"인 카메라가 초광각.
 *   - 멀티카메라 로직 엔트리는 망원 초점거리도 함께 나열되어 max > 4mm → 제외된다.
 *   - 초광각이 없는 기기(태블릿·저가폰)는 null → UI에서 0.5x 칩 자동 숨김.
 * 변경 이유: 요구사항 2026-12-08 — "줌은 특정 기기만 노리지 말고 범용적으로".
 * 영향 범위: 카메라 화면의 0.5x 옵션 표시 여부만. 실패 시 null(기능 숨김)으로 안전.
 */
private fun findUltraWideCameraId(context: android.content.Context): String? = runCatching {
    val cm = context.getSystemService(android.content.Context.CAMERA_SERVICE)
        as android.hardware.camera2.CameraManager
    cm.cameraIdList.firstOrNull { id ->
        val c = cm.getCameraCharacteristics(id)
        val back = c.get(android.hardware.camera2.CameraCharacteristics.LENS_FACING) ==
            android.hardware.camera2.CameraCharacteristics.LENS_FACING_BACK
        val focalLengths = c.get(
            android.hardware.camera2.CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS,
        )
        back && focalLengths != null && focalLengths.all { it <= 4f }
    }
}.getOrNull()

/** 센서 방향 읽기 — camera2 interop는 실험 API라 이 함수에서만 opt-in한다 */
@OptIn(ExperimentalCamera2Interop::class)
@android.annotation.SuppressLint("UnsafeOptInUsageError")
private fun readSensorOrientation(camera: androidx.camera.core.Camera): Int = runCatching {
    val c2 = androidx.camera.camera2.interop.Camera2CameraInfo.from(camera.cameraInfo)
    val key: android.hardware.camera2.CameraCharacteristics.Key<Int> =
        android.hardware.camera2.CameraCharacteristics.SENSOR_ORIENTATION
    c2.getCameraCharacteristic(key) ?: 90
}.getOrDefault(90)
