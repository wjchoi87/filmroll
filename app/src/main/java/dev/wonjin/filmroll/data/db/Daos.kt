package dev.wonjin.filmroll.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RollDao {

    @Insert
    suspend fun insertRoll(roll: RollEntity): Long

    @Query("SELECT * FROM rolls ORDER BY createdAt DESC")
    fun observeRolls(): Flow<List<RollEntity>>

    @Query(
        """
        SELECT r.id AS id, r.title AS title, r.createdAt AS createdAt,
               COUNT(p.id) AS photoCount
        FROM rolls r LEFT JOIN photos p ON p.rollId = r.id
        GROUP BY r.id
        ORDER BY r.createdAt DESC
        """
    )
    fun observeRollsWithCount(): Flow<List<RollWithCount>>

    @Query("SELECT COUNT(*) FROM rolls")
    suspend fun rollCount(): Int

    /** 지금까지 만든 롤의 최대 id — 다음 롤 제목 번호용 (id는 재사용되지 않는다) */
    @Query("SELECT COALESCE(MAX(id), 0) FROM rolls")
    suspend fun maxRollId(): Long

    /** 롤 이름 변경 (롱터치 이름 변경 — 2026-12-09) */
    @Query("UPDATE rolls SET title = :title WHERE id = :rollId")
    suspend fun renameRoll(rollId: Long, title: String)

    /** 롤 상세 헤더용 제목 구독 — 이름을 바꾸면 바로 반영 */
    @Query("SELECT title FROM rolls WHERE id = :rollId")
    fun observeTitle(rollId: Long): Flow<String?>

    @Query("DELETE FROM rolls WHERE id = :rollId")
    suspend fun deleteRoll(rollId: Long)
}

@Dao
interface PhotoDao {

    @Insert
    suspend fun insertPhoto(photo: PhotoEntity): Long

    @Query("SELECT * FROM photos WHERE rollId = :rollId ORDER BY createdAt DESC")
    fun observePhotos(rollId: Long): Flow<List<PhotoEntity>>

    @Query("SELECT * FROM photos WHERE rollId = :rollId")
    suspend fun photosInRoll(rollId: Long): List<PhotoEntity>

    @Query("SELECT COUNT(*) FROM photos WHERE rollId = :rollId")
    suspend fun countInRoll(rollId: Long): Int

    @Query("SELECT * FROM photos WHERE id = :id")
    suspend fun photoById(id: Long): PhotoEntity?

    @Query("DELETE FROM photos WHERE id = :id")
    suspend fun deletePhoto(id: Long)
}