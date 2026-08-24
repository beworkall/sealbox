package com.beworkall.medialocker.vm

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.beworkall.medialocker.data.ItemKind
import com.beworkall.medialocker.data.VaultEntry
import com.beworkall.medialocker.files.VaultRepository
import com.beworkall.medialocker.security.Session
import com.beworkall.medialocker.security.VaultState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

data class ImportProgress(val done: Int, val total: Int, val failed: Int) {
    val running: Boolean get() = done + failed < total
}

data class VaultUiState(
    val entries: List<VaultEntry> = emptyList(),
    val ghost: Boolean = false,
    val query: String = "",
    val filter: ItemKind? = null,
    val importing: ImportProgress? = null,
    val notice: String? = null,
    /** Originals Android would not let us delete quietly; needs the system dialog. */
    val awaitingSystemDelete: List<Uri> = emptyList()
) {
    val visible: List<VaultEntry>
        get() = entries
            .filter { filter == null || it.meta.kind == filter }
            .filter { query.isBlank() || it.meta.name.contains(query, ignoreCase = true) }
}

class VaultViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = VaultRepository(app)
    private val _state = MutableStateFlow(VaultUiState())
    val state = _state.asStateFlow()

    val repository: VaultRepository get() = repo

    init {
        // In ghost mode the list is not filtered — it is never read. The rows stay on
        // disk untouched, so nothing is lost, but this view model has no key to open
        // them with and does not ask for one.
        combine(repo.observeEntries(), Session.state) { entries, session ->
            val ghost = session == VaultState.GHOST
            _state.value.copy(
                entries = if (ghost) emptyList() else entries,
                ghost = ghost
            )
        }.onEach { _state.value = it }.launchIn(viewModelScope)
    }

    fun setQuery(value: String) {
        _state.value = _state.value.copy(query = value)
    }

    fun setFilter(kind: ItemKind?) {
        _state.value = _state.value.copy(filter = kind)
    }

    fun dismissNotice() {
        _state.value = _state.value.copy(notice = null)
    }

    fun importAll(uris: List<Uri>, removeOriginals: Boolean) {
        if (uris.isEmpty()) return
        _state.value = _state.value.copy(importing = ImportProgress(0, uris.size, 0))

        viewModelScope.launch {
            var done = 0
            var failed = 0
            val stubborn = mutableListOf<Uri>()

            uris.forEach { uri ->
                val result = repo.import(uri)
                if (result.isSuccess) {
                    done++
                    // Try the quiet route first. Gallery photos will refuse it, and
                    // those get collected for the system delete dialog instead of
                    // being silently left behind like they were in 1.0.1.
                    if (removeOriginals && !repo.deleteSource(uri)) stubborn += uri
                } else {
                    failed++
                }
                _state.value = _state.value.copy(
                    importing = ImportProgress(done, uris.size, failed)
                )
            }

            val needsDialog = if (stubborn.isEmpty()) emptyList()
            else repo.mediaUrisFor(stubborn)

            val unremovable = stubborn.size - needsDialog.size

            _state.value = _state.value.copy(
                importing = null,
                awaitingSystemDelete = needsDialog,
                notice = when {
                    failed > 0 && done == 0 -> "Could not read any of those files."
                    failed > 0 -> "Locked $done, skipped $failed."
                    unremovable > 0 && needsDialog.isEmpty() ->
                        "Locked $done. Android would not let me delete $unremovable " +
                            "original ${plural(unremovable)} — remove ${if (unremovable == 1) "it" else "them"} yourself."
                    needsDialog.isNotEmpty() -> null   // the dialog speaks for itself
                    else -> "Locked $done ${plural(done)}."
                }
            )
        }
    }

    fun systemDeleteFinished(approved: Boolean) {
        val count = _state.value.awaitingSystemDelete.size
        _state.value = _state.value.copy(
            awaitingSystemDelete = emptyList(),
            notice = if (approved) "Originals deleted."
            else "Kept the ${plural(count)} in your gallery."
        )
    }

    fun delete(ids: Set<String>) {
        viewModelScope.launch {
            ids.forEach { repo.delete(it) }
            _state.value = _state.value.copy(
                notice = "Shredded ${ids.size} ${plural(ids.size)}."
            )
        }
    }

    fun exportTo(id: String, destination: Uri) {
        viewModelScope.launch {
            val result = repo.exportTo(id, destination)
            _state.value = _state.value.copy(
                notice = if (result.isSuccess) "Exported. That copy is no longer protected."
                else "Export failed."
            )
        }
    }

    fun lockNow() = Session.lock()

    private fun plural(n: Int) = if (n == 1) "file" else "files"
}
