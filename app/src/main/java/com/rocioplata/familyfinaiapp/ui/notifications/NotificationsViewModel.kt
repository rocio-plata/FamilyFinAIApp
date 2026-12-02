package com.rocioplata.familyfinaiapp.ui.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rocioplata.familyfinaiapp.data.network.ConnectivityObserver
import com.rocioplata.familyfinaiapp.domain.notifications.NotificationsFailure
import com.rocioplata.familyfinaiapp.domain.notifications.NotificationsPage
import com.rocioplata.familyfinaiapp.domain.notifications.NotificationsRepository
import com.rocioplata.familyfinaiapp.domain.notifications.NotificationsResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Estado de «Notificaciones» (RF-01, RF-02, RF-07). Se crea con una clave por apertura de la ruta. No hay copia local:
 * la lista sale siempre del backend (RF-08). Una recarga sustituye la lista por la primera página; «cargar más» añade la
 * siguiente al final sin repetir ids.
 */
class NotificationsViewModel(
    private val repository: NotificationsRepository,
    connectivity: ConnectivityObserver,
) : ViewModel() {
    private val state = MutableStateFlow(NotificationsUiState())
    val uiState: StateFlow<NotificationsUiState> = state.asStateFlow()

    private var refreshJob: Job? = null
    private var moreJob: Job? = null

    init {
        refresh()
        viewModelScope.launch {
            var first = true
            connectivity.isOnline.collect { isOnline ->
                // La primera emisión es el estado de partida: solo se recarga al recuperar la conexión (RF-07).
                if (isOnline && !first) refresh()
                first = false
            }
        }
    }

    /** Al volver a primer plano (RF-07). Ignorado si ya hay una recarga en curso. */
    fun onStart() = refresh()

    fun retry() = refresh()

    fun consumeEvent() {
        state.update { it.copy(event = null) }
    }

    /** Al llegar al final de la lista. Ignorado si no hay más, si ya se está cargando o si la última página extra falló. */
    fun loadMore() {
        val content = state.value.section as? NotificationsSection.Content ?: return
        if (content.nextOffset == null || content.loadMoreFailure != null) return
        startLoadMore()
    }

    /** «Reintentar» del pie tras un fallo al pedir más. */
    fun retryLoadMore() {
        val content = state.value.section as? NotificationsSection.Content ?: return
        if (content.nextOffset == null) return
        startLoadMore()
    }

    private fun startLoadMore() {
        if (refreshJob?.isActive == true || moreJob?.isActive == true) return
        val offset = (state.value.section as? NotificationsSection.Content)?.nextOffset ?: return
        updateContent { it.copy(isLoadingMore = true, loadMoreFailure = null) }
        moreJob = viewModelScope.launch {
            when (val result = fetchUntilSomethingShown(offset)) {
                is NotificationsResult.Success -> updateContent { current ->
                    val known = current.rows.mapTo(HashSet()) { it.id }
                    current.copy(
                        rows = current.rows + result.value.items.map { it.toRow() }.filter { it.id !in known },
                        nextOffset = result.value.nextOffset,
                        isLoadingMore = false,
                    )
                }
                is NotificationsResult.Failure -> updateContent { it.copy(isLoadingMore = false, loadMoreFailure = result.failure) }
            }
        }
    }

    private fun refresh() {
        if (refreshJob?.isActive == true) return
        // Una recarga manda sobre una página extra en curso: esa se descarta y la lista se rehace desde la primera.
        moreJob?.cancel()
        updateContent { it.copy(isLoadingMore = false) }
        refreshJob = viewModelScope.launch { refreshNow() }
    }

    private suspend fun refreshNow() {
        val hasList = state.value.section.let { it is NotificationsSection.Content || it is NotificationsSection.Empty }
        state.update { it.copy(isRefreshing = hasList) }
        val result = try {
            fetchUntilSomethingShown(0)
        } finally {
            state.update { it.copy(isRefreshing = false) }
        }
        when (result) {
            is NotificationsResult.Success -> state.update {
                it.copy(section = sectionFor(result.value))
            }
            // Con una lista a la vista se conserva y se informa; sin ella, error con «Reintentar».
            is NotificationsResult.Failure -> state.update {
                if (hasList) {
                    if (it.event == null) it.copy(event = NotificationsEvent.Failed(result.failure)) else it
                } else {
                    it.copy(section = NotificationsSection.Error(result.failure))
                }
            }
        }
    }

    /**
     * Pide la página en [offset]. Si solo trajo tipos que la app no muestra pero el backend tiene más, sigue con la
     * siguiente: una pantalla vacía con más notificaciones detrás sería engañosa.
     */
    private suspend fun fetchUntilSomethingShown(offset: Int): NotificationsResult<NotificationsPage> {
        var next = offset
        while (true) {
            when (val result = repository.list(next)) {
                is NotificationsResult.Failure -> return result
                is NotificationsResult.Success -> {
                    val following = result.value.nextOffset
                    if (result.value.items.isNotEmpty() || following == null) return result
                    next = following
                }
            }
        }
    }

    private fun sectionFor(page: NotificationsPage): NotificationsSection =
        if (page.items.isEmpty()) {
            NotificationsSection.Empty
        } else {
            NotificationsSection.Content(rows = page.items.map { it.toRow() }.distinctBy { it.id }, nextOffset = page.nextOffset)
        }

    private fun updateContent(change: (NotificationsSection.Content) -> NotificationsSection.Content) {
        state.update { s ->
            val content = s.section as? NotificationsSection.Content ?: return@update s
            s.copy(section = change(content))
        }
    }
}
