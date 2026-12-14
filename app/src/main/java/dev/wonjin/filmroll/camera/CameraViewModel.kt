package dev.wonjin.filmroll.camera

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.wonjin.filmroll.AppContainer
import dev.wonjin.filmroll.FilmRollApp
import dev.wonjin.filmroll.R
import dev.wonjin.filmroll.filter.FilmCatalog
import dev.wonjin.filmroll.filter.FilmStock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 카메라 화면 상태.
 *
 * - 선택 필름/강도는 DataStore에 기억해 다음 실행에도 유지
 * - Pro 필름은 FilmCatalog.isUnlocked로 차단 (ViewModel이 최종 관문)
 * - 저장은 shutter가 준비한 JPEG 바이트를 받아 처리·DB 등록까지 담당
 */
class CameraViewModel(private val app: Application) : AndroidViewModel(app) {

    private val container = (app as FilmRollApp).container

    val proUnlocked: StateFlow<Boolean> = container.settings.proUnlocked
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** 셔터음 on/off (요구사항 2026-12-08 — 옛날 촬영음/무음 선택) */
    val shutterSoundOn: StateFlow<Boolean> = container.settings.shutterSoundOn
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setShutterSoundOn(on: Boolean) {
        viewModelScope.launch { container.settings.setShutterSoundOn(on) }
    }

    /*
     * 뷰파인더·촬영 비율 ("3:4"·"9:16"·"1:1"·"full").
     * 변경 이유: 요구사항 2026-12-08 — "일반적인 카메라처럼 비율 선택".
     * 뷰파인더 레터박스·uCrop과 저장 크롭이 같은 값을 쓴다 (WYSIWYG).
     */
    val aspectRatio: StateFlow<String> = container.settings.aspectRatio
        .stateIn(viewModelScope, SharingStarted.Eagerly, "3:4")

    fun setAspectRatio(key: String) {
        viewModelScope.launch { container.settings.setAspectRatio(key) }
    }

    private val _selectedFilm = MutableStateFlow(FilmCatalog.ALL.first())
    val selectedFilm: StateFlow<FilmStock> = _selectedFilm.asStateFlow()

    private val _intensity = MutableStateFlow(1f)
    val intensity: StateFlow<Float> = _intensity.asStateFlow()

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    private val _lastSavedMessage = MutableStateFlow<String?>(null)
    /** null이 아닌 동안 스낵바에 표시. 소비 후 [consumeSavedMessage] */
    val lastSavedMessage: StateFlow<String?> = _lastSavedMessage.asStateFlow()

    init {
        viewModelScope.launch {
            _selectedFilm.value = FilmCatalog.byId(container.settings.lastFilmId.first())
            _intensity.value = container.settings.intensity.first()
        }
    }

    fun selectFilm(film: FilmStock) {
        if (!FilmCatalog.isUnlocked(film, proUnlocked.value)) return
        _selectedFilm.value = film
        viewModelScope.launch { container.settings.setLastFilm(film.id) }
    }

    fun setIntensity(v: Float) {
        val clamped = FilmCatalog.clampIntensity(v)
        _intensity.value = clamped
        viewModelScope.launch { container.settings.setIntensity(clamped) }
    }

    /**
     * 촬영 결과 저장.
     * @param processedJpeg 필름 적용이 끝난 JPEG 바이트
     * @return 저장 성공 여부
     */
    suspend fun saveProcessed(
        processedJpeg: ByteArray,
        width: Int,
        height: Int,
    ): Boolean {
        if (_saving.value) return false
        _saving.value = true
        return runCatching {
            val path = container.repository.saveToAppStorage(processedJpeg)
            val rollId = container.repository.latestOrCreateRoll()
            container.repository.addPhoto(
                rollId = rollId,
                filmId = _selectedFilm.value.id,
                intensity = _intensity.value,
                filePath = path,
                width = width,
                height = height,
            )
            _lastSavedMessage.value = app.getString(R.string.msg_saved_to_roll, _selectedFilm.value.name)
            true
        }.getOrElse {
            // 실패 원인을 남긴다 — 조용히 삼키면 파일만 쌓이고 롤엔 안 들어가는 문제를 추적할 수 없다
            android.util.Log.e("CameraViewModel", "롤 저장 실패", it)
            _lastSavedMessage.value = app.getString(R.string.msg_save_failed)
            false
        }.also { _saving.value = false }
    }

    fun consumeSavedMessage() {
        _lastSavedMessage.value = null
    }
}