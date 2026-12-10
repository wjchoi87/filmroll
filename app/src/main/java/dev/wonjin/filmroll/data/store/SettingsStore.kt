package dev.wonjin.filmroll.data.store

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.wonjin.filmroll.filter.FilmCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "filmroll_settings")

/**
 * 로컬 설정 저장소.
 * - proUnlocked: FilmRoll Pro 구매 여부 (Billing 연동)
 * - lastFilmId: 마지막으로 사용한 필름 (다음 촬영 기본값)
 * - intensity: 필름 강도 기본값
 */
class SettingsStore(private val context: Context) {

    val proUnlocked: Flow<Boolean> =
        context.dataStore.data.map { it[KEY_PRO] ?: false }

    val lastFilmId: Flow<String> =
        context.dataStore.data.map { it[KEY_FILM] ?: FilmCatalog.ALL.first().id }

    val intensity: Flow<Float> =
        context.dataStore.data.map { it[KEY_INTENSITY] ?: 1.0f }

    /** 셔터음 on/off. 기본값 on (옛날 카메라 셔터음) */
    val shutterSoundOn: Flow<Boolean> =
        context.dataStore.data.map { it[KEY_SHUTTER_SOUND] ?: true }

    /** 뷰파인더·촬영 비율 키 ("3:4"·"9:16"·"1:1"·"full"). 기본 3:4 */
    val aspectRatio: Flow<String> =
        context.dataStore.data.map { it[KEY_ASPECT] ?: "3:4" }

    suspend fun setAspectRatio(v: String) {
        context.dataStore.edit { it[KEY_ASPECT] = v }
    }

    suspend fun setShutterSoundOn(on: Boolean) {
        context.dataStore.edit { it[KEY_SHUTTER_SOUND] = on }
    }

    suspend fun setProUnlocked(unlocked: Boolean) {
        context.dataStore.edit { it[KEY_PRO] = unlocked }
    }

    suspend fun setLastFilm(filmId: String) {
        context.dataStore.edit { it[KEY_FILM] = filmId }
    }

    suspend fun setIntensity(v: Float) {
        context.dataStore.edit { it[KEY_INTENSITY] = FilmCatalog.clampIntensity(v) }
    }

    private companion object {
        val KEY_PRO = booleanPreferencesKey("pro_unlocked")
        val KEY_FILM = stringPreferencesKey("last_film")
        val KEY_INTENSITY = floatPreferencesKey("intensity")
        val KEY_SHUTTER_SOUND = booleanPreferencesKey("shutter_sound_on")
        val KEY_ASPECT = stringPreferencesKey("aspect_ratio")
    }
}