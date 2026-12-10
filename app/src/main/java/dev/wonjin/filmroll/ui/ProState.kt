package dev.wonjin.filmroll.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import dev.wonjin.filmroll.FilmRollApp

/** DataStore의 Pro 해금 상태를 Compose 상태처럼 읽는 공용 헬퍼 */
@Composable
fun rememberProUnlocked(app: FilmRollApp): androidx.compose.runtime.State<Boolean> {
    val flow = remember(app) { app.container.settings.proUnlocked }
    return flow.collectAsState(initial = false)
}