package dev.wonjin.filmroll.data.repo

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.FileProvider
import dev.wonjin.filmroll.data.db.AppDatabase
import dev.wonjin.filmroll.data.db.PhotoEntity
import dev.wonjin.filmroll.data.db.RollEntity
import dev.wonjin.filmroll.data.db.RollWithCount
import kotlinx.coroutines.flow.firstOrNull
import java.io.File
import java.io.OutputStream

/**
 * 필름 사진 저장소.
 *
 * - 앱 저장소: filesDir/rolls/{uuid}.jpg — 롤 그리드가 이 파일을 직접 띄운다
 * - 갤러리 내보내기: MediaStore.Images (relaxed — 실패해도 앱 롤 저장에는 영향 없음)
 * - 공유: FileProvider로 content URI 발급
 */
class PhotoRepository(private val context: Context) {

    private val db = AppDatabase.get(context)

    /** 롤 목록 + 사진 수 (화면 구독용) */
    val rollsWithCount: kotlinx.coroutines.flow.Flow<List<RollWithCount>> =
        db.rollDao().observeRollsWithCount()

    /** 특정 롤의 사진 목록 (화면 구독용) */
    fun observePhotos(rollId: Long): kotlinx.coroutines.flow.Flow<List<dev.wonjin.filmroll.data.db.PhotoEntity>> =
        db.photoDao().observePhotos(rollId)

    private val rollsDir: File
        get() = File(context.filesDir, "rolls").apply { mkdirs() }

    /** 처리된 JPEG 바이트를 앱 저장소에 쓰고 경로를 돌려준다 */
    fun saveToAppStorage(jpeg: ByteArray, ext: String = "jpg"): String {
        val file = File(rollsDir, "${System.currentTimeMillis()}_${randomTag()}.$ext")
        file.outputStream().use { it.write(jpeg) }
        return file.absolutePath
    }

    /** 갤러리(MediaStore)로 내보내기. 실패 시 null */
    fun exportToGallery(jpeg: ByteArray, displayName: String): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/FilmRoll")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return null
        try {
            val os: OutputStream = resolver.openOutputStream(uri) ?: return null
            os.use { it.write(jpeg) }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return uri
        } catch (_: Exception) {
            resolver.delete(uri, null, null)
            return null
        }
    }

    /** 앱 저장소 파일을 공유 인텐트로 보낼 URI */
    fun shareUri(filePath: String): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(filePath))

    fun shareIntent(filePath: String): Intent =
        Intent.createChooser(
            Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, shareUri(filePath))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            },
            null,
        )

    /*
     * 새 롤 생성 — 제목 번호를 "지금까지 만든 롤의 최대 id + 1"로 매긴다.
     * 변경 전 정책: 남은 롤 개수 + 1 — 롤을 지운 뒤 새로 만들면 기존 롤과 번호가 겹쳤다.
     * 변경 후 정책: id 기준 번호 — 롤 상세 화면 제목("Roll %03d".format(rollId))과도 일치.
     * 변경 이유: 새 롤 버튼이 생겨 롤을 자주 만들고 지우게 되므로 번호 충돌을 막는다.
     * 영향 범위: 새로 만드는 롤의 제목만. 기존 롤 제목은 그대로.
     */
    suspend fun createRoll(): Long {
        val next = db.rollDao().maxRollId() + 1
        val title = "Roll %03d".format(next)
        return db.rollDao().insertRoll(RollEntity(title = title, createdAt = System.currentTimeMillis()))
    }

    /*
     * 저장할 롤 — 36컷 자동 넘김 (제품 결정 2026-12-09).
     * 변경 전 정책: 가장 최근 롤에 장수 제한 없이 계속 저장 — 모든 사진이 Roll 001에 쌓였다.
     * 변경 후 정책: 최근 롤이 ROLL_SIZE(36)장 이상 찼으면 새 롤을 만들어 거기 저장한다.
     * 영향 범위: 촬영 저장·편집 저장(Roll에 저장)이 들어갈 롤 선택. 기존 사진은 이동하지 않는다.
     */
    suspend fun latestOrCreateRoll(): Long {
        val latest = db.rollDao().observeRolls().firstOrNull()?.firstOrNull()
            ?: return createRoll()
        val used = db.photoDao().countInRoll(latest.id)
        return if (used >= ROLL_SIZE) createRoll() else latest.id
    }

    /**
     * "새 롤" 버튼 — 다음 촬영부터 새 롤에 담는다.
     * 최근 롤이 아직 비어 있으면 빈 롤을 또 만들지 않고 그 롤을 그대로 쓴다.
     * @return (롤 id, 새로 만들었는지)
     */
    suspend fun startNewRoll(): Pair<Long, Boolean> {
        val latest = db.rollDao().observeRolls().firstOrNull()?.firstOrNull()
        if (latest != null && db.photoDao().countInRoll(latest.id) == 0) return latest.id to false
        return createRoll() to true
    }

    suspend fun addPhoto(
        rollId: Long,
        filmId: String,
        intensity: Float,
        filePath: String,
        width: Int,
        height: Int,
    ): Long = db.photoDao().insertPhoto(
        PhotoEntity(
            rollId = rollId,
            filmId = filmId,
            intensity = intensity,
            filePath = filePath,
            width = width,
            height = height,
            createdAt = System.currentTimeMillis(),
        )
    )

    suspend fun deletePhoto(photoId: Long) {
        val photo = db.photoDao().photoById(photoId) ?: return
        runCatching { File(photo.filePath).delete() }
        db.photoDao().deletePhoto(photoId)
    }

    /** 롤 제목 구독 (롤 상세 헤더) */
    fun observeRollTitle(rollId: Long): kotlinx.coroutines.flow.Flow<String?> =
        db.rollDao().observeTitle(rollId)

    /** 롤 이름 변경. 앞뒤 공백 제거, 빈 이름은 무시, 최대 길이에서 자른다 */
    suspend fun renameRoll(rollId: Long, title: String) {
        val t = title.trim().take(ROLL_TITLE_MAX)
        if (t.isEmpty()) return
        db.rollDao().renameRoll(rollId, t)
    }

    suspend fun deleteRoll(rollId: Long) {
        // FK CASCADE가 행은 지우지만 파일은 별 관리 — 사진 파일을 먼저 지운다
        db.photoDao().photosInRoll(rollId).forEach {
            runCatching { File(it.filePath).delete() }
        }
        db.rollDao().deleteRoll(rollId)
    }

    private fun randomTag(): String =
        kotlin.random.Random.nextInt(0, 0xFFFF).toString(16).padStart(4, '0')

    companion object {
        /** 롤 한 통의 컷수 (35mm 36컷 필름) */
        const val ROLL_SIZE = 36

        /** 롤 이름 최대 글자 수 */
        const val ROLL_TITLE_MAX = 20
    }
}