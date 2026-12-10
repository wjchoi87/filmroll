package dev.wonjin.filmroll.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** 필름 롤 — 촬영 세션 단위 그룹 (예: "Roll 001") */
@Entity(tableName = "rolls")
data class RollEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val createdAt: Long,
)

/**
 * 롤에 담긴 사진 한 장.
 * filePath는 앱 전용 저장소(filesDir/rolls/)의 processed JPEG 경로.
 * 원본은 보존하지 않는다(필름 시뮬레이션 앱 특성상 결과물이 본체).
 */
@Entity(
    tableName = "photos",
    foreignKeys = [
        ForeignKey(
            entity = RollEntity::class,
            parentColumns = ["id"],
            childColumns = ["rollId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("rollId")],
)
data class PhotoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val rollId: Long,
    val filmId: String,
    val intensity: Float,
    val filePath: String,
    val width: Int,
    val height: Int,
    val createdAt: Long,
)

/** 롤 목록 + 사진 수 (롤 화면용 표시 모델) */
data class RollWithCount(
    val id: Long,
    val title: String,
    val createdAt: Long,
    val photoCount: Int,
)