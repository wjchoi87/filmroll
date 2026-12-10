package dev.wonjin.filmroll.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// 필름 감성 팔레트 — 다크가 기본 (뷰파인더가 화면을 거의 다 차지)
val FilmBackground = Color(0xFF121110)
val FilmSurface = Color(0xFF1D1A17)
val FilmCream = Color(0xFFF2E9DC)
val FilmAmber = Color(0xFFE8A33D)
val FilmAmberDim = Color(0xFFB57E2B)
val FilmMuted = Color(0xFF8C8578)
val FilmError = Color(0xFFC4553B)

private val DarkScheme = darkColorScheme(
    primary = FilmAmber,
    onPrimary = Color(0xFF241A08),
    primaryContainer = FilmAmberDim,
    onPrimaryContainer = FilmCream,
    secondary = FilmCream,
    onSecondary = Color(0xFF241A08),
    background = FilmBackground,
    onBackground = FilmCream,
    surface = FilmSurface,
    onSurface = FilmCream,
    surfaceVariant = Color(0xFF2A2521),
    onSurfaceVariant = FilmMuted,
    error = FilmError,
    outline = Color(0xFF4A443C),
)

/**
 * FilmRoll 테마. 필름 카메라 앱 특성상 뷰파인더 주변이 항상 어두워야 해서
 * 시스템 테마와 무관하게 다크 스킴을 기본으로 쓴다.
 */
@Composable
fun FilmRollTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkScheme,
        content = content,
    )
}