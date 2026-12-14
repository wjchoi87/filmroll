package dev.wonjin.filmroll.editor

import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.wonjin.filmroll.FilmRollApp
import dev.wonjin.filmroll.R
import dev.wonjin.filmroll.filter.FilmCatalog
import dev.wonjin.filmroll.filter.FilmStock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 갤러리 사진 편집 상태.
 *
 * - 사진 선택 → sampled decode → 필름 적용은 디바운스(200ms) 후 백그라운드 GL 처리
 * - 미리보기와 저장이 같은 [FilmProcessor] 경로를 타므로 WYSIWYG 보장
 * - 저장은 항상 앱 Roll로. 갤러리 내보내기는 별도 액션 (전면 광고는 이쪽만 카운)
 */
class EditorViewModel(private val app: FilmRollApp) : ViewModel() {

    private val container = app.container

    private val _sourceUri = MutableStateFlow<Uri?>(null)
    val sourceUri: StateFlow<Uri?> = _sourceUri.asStateFlow()

    private val _original = MutableStateFlow<BitmapHolder?>(null)
    val original: StateFlow<BitmapHolder?> = _original.asStateFlow()

    private val _processed = MutableStateFlow<BitmapHolder?>(null)
    val processed: StateFlow<BitmapHolder?> = _processed.asStateFlow()

    private val _selectedFilm = MutableStateFlow(FilmCatalog.FREE.first())
    val selectedFilm: StateFlow<FilmStock> = _selectedFilm.asStateFlow()

    private val _intensity = MutableStateFlow(1f)
    val intensity: StateFlow<Float> = _intensity.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private var reprocessJob: Job? = null
    private var exifOrientation = ExifInterface.ORIENTATION_NORMAL

    /** GL Bitmap은 수동 관리 — ViewModel 종료 시 회수 */
    data class BitmapHolder(val bitmap: android.graphics.Bitmap)

    fun load(uri: Uri) {
        _sourceUri.value = uri
        viewModelScope.launch {
            _busy.value = true
            runCatching {
                val (bmp, exif) = withContext(Dispatchers.IO) {
                    ImageLoad.decodeScaled(app, uri)
                }
                /*
                 * 원본 비트맵에 EXIF 회전을 미리 반영 (버그 보고 2026-12-08 "사진 선택시 반전").
                 * 변경 전 정책: 원본 홀더에 EXIF 미적용 픽셀 저장 — "원본 보기"가
                 *   세로 찍은 사진에서 옆으로/거꾸로 표시됐다.
                 * 변경 후 정책: 회전이 픽셀에 구워진 정방향 비트맵을 저장하고
                 *   exifOrientation은 NORMAL로 둔다 (재처리 시 이중 회전 방지).
                 * 변경 이유: 필터 처리 경로(render)는 이미 회전을 반영하지만
                 *   원본 비교 표시는 안 하고 있었다.
                 * 영향 범위: 편집 화면 원본/필름 미리보기 표시 방향만.
                 */
                val oriented = ImageLoad.applyExifRotation(bmp, exif)
                exifOrientation = ExifInterface.ORIENTATION_NORMAL
                _original.value = BitmapHolder(oriented)
                reprocess()
            }.onFailure {
                _message.value = app.getString(R.string.msg_photo_open_failed)
            }
            _busy.value = false
        }
    }

    fun selectFilm(film: FilmStock, proUnlocked: Boolean) {
        if (!FilmCatalog.isUnlocked(film, proUnlocked)) return
        _selectedFilm.value = film
        reprocess()
    }

    fun setIntensity(v: Float) {
        _intensity.value = FilmCatalog.clampIntensity(v)
        reprocess()
    }

    /** 필름/강도 변경 → 200ms 디바운스 후 재처리 */
    private fun reprocess() {
        reprocessJob?.cancel()
        reprocessJob = viewModelScope.launch {
            delay(200)
            val orig = _original.value?.bitmap ?: return@launch
            _busy.value = true
            runCatching {
                val result = withContext(Dispatchers.Default) {
                    container.filmProcessor.process(
                        bitmap = orig,
                        params = _selectedFilm.value.params,
                        intensity = _intensity.value,
                        exifOrientation = exifOrientation,
                    )
                }
                // 이전 결과물의 recycle은 하지 않는다 — 그리던 프레임과 경합하면 크래시
                _processed.value = BitmapHolder(result)
            }
            _busy.value = false
        }
    }

    /** 앱 Roll에 저장. 성공 시 메시지 발령 */
    fun saveToRoll() {
        val processed = _processed.value?.bitmap ?: return
        viewModelScope.launch {
            _busy.value = true
            runCatching {
                val jpeg = withContext(Dispatchers.Default) { ImageLoad.jpegBytes(processed) }
                val path = container.repository.saveToAppStorage(jpeg)
                val rollId = container.repository.latestOrCreateRoll()
                container.repository.addPhoto(
                    rollId = rollId,
                    filmId = _selectedFilm.value.id,
                    intensity = _intensity.value,
                    filePath = path,
                    width = processed.width,
                    height = processed.height,
                )
                _message.value = app.getString(R.string.msg_saved_to_roll, _selectedFilm.value.name)
            }.onFailure {
                _message.value = app.getString(R.string.msg_save_failed)
            }
            _busy.value = false
        }
    }

    /**
     * 갤러리로 내보내기.
     * @return 내보낸 JPEG 바이트 (전면 광고 카운트용) — 실패 시 null
     */
    suspend fun exportToGallery(): ByteArray? {
        val processed = _processed.value?.bitmap ?: return null
        return withContext(Dispatchers.Default) { ImageLoad.jpegBytes(processed) }
    }

    fun consumeMessage() {
        _message.value = null
    }

    override fun onCleared() {
        // 비트맵 recycle 생략 — VM 종료 시점에 UI가 마지막 프레임을 그리고 있을 수 있다
        super.onCleared()
    }
}