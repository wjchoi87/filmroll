package dev.wonjin.filmroll.roll

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.wonjin.filmroll.FilmRollApp
import dev.wonjin.filmroll.data.db.RollWithCount
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 롤 목록 화면 상태 */
class RollsViewModel(app: Application) : AndroidViewModel(app) {

    private val container = (app as FilmRollApp).container

    val rollList: StateFlow<List<RollWithCount>> =
        container.repository.rollsWithCount
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun deleteRoll(rollId: Long) {
        viewModelScope.launch { container.repository.deleteRoll(rollId) }
    }

    fun renameRoll(rollId: Long, title: String) {
        viewModelScope.launch { container.repository.renameRoll(rollId, title) }
    }

    /** 새 롤 시작. onDone(새로 만들었는지) — 최근 롤이 비어 있으면 false */
    fun startNewRoll(onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val (_, created) = container.repository.startNewRoll()
            onDone(created)
        }
    }
}