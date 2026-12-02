package com.rocioplata.familyfinaiapp.ui.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rocioplata.familyfinaiapp.data.network.ConnectivityObserver
import com.rocioplata.familyfinaiapp.domain.family.FamilyAccessFailure
import com.rocioplata.familyfinaiapp.domain.family.FamilyAccessResult
import com.rocioplata.familyfinaiapp.domain.family.InvitationsRepository
import com.rocioplata.familyfinaiapp.domain.notifications.InvitationState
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
 * siguiente al final sin repetir ids. Aceptar y rechazar invitaciones (RF-03) reutilizan [InvitationsRepository].
 */
class NotificationsViewModel(
    private val repository: NotificationsRepository,
    private val invitations: InvitationsRepository,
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

    /** «Aceptar». Una sola operación a la vez: `busyId` se fija antes de lanzar la corrutina (009 CA-30). */
    fun accept(invitationId: String) {
        val row = respondableRow(invitationId) ?: return
        if (!startOperation(invitationId)) return
        viewModelScope.launch {
            val result = try {
                invitations.accept(row.toInvitation())
            } finally {
                state.update { it.copy(busyId = null) }
            }
            when (result) {
                is FamilyAccessResult.Success -> {
                    markResponded(invitationId, InvitationState.ACCEPTED)
                    state.update { it.copy(event = NotificationsEvent.Accepted(row.familyId, row.familyName)) }
                }
                is FamilyAccessResult.Failure -> fail(result.failure)
            }
        }
    }

    /** «Rechazar»: pide confirmación y advierte de que haría falta otra invitación (009 RF-20). */
    fun requestDecline(invitationId: String) {
        val current = state.value
        if (current.isBusy || current.pendingDecline != null) return
        state.value = current.copy(pendingDecline = respondableRow(invitationId) ?: return)
    }

    fun dismissDecline() {
        state.update { it.copy(pendingDecline = null) }
    }

    fun confirmDecline() {
        val row = state.value.pendingDecline ?: return
        if (!startOperation(row.id)) return
        viewModelScope.launch {
            val result = try {
                invitations.decline(row.id)
            } finally {
                state.update { it.copy(busyId = null, pendingDecline = null) }
            }
            when (result) {
                is FamilyAccessResult.Success -> {
                    markResponded(row.id, InvitationState.DECLINED)
                    state.update { it.copy(event = NotificationsEvent.Declined) }
                }
                is FamilyAccessResult.Failure -> fail(result.failure)
            }
        }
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

    private fun respondableRow(id: String): InvitationRow? =
        (state.value.section as? NotificationsSection.Content)?.rows?.firstOrNull { it.id == id && it is InvitationRow && it.canRespond } as? InvitationRow

    private fun startOperation(id: String): Boolean {
        val current = state.value
        if (current.isBusy) return false
        state.value = current.copy(busyId = id, event = null)
        return true
    }

    /** La invitación pasa a respondida y a leída en la lista, sin recargarla (se conserva lo cargado y la posición). */
    private fun markResponded(id: String, newState: InvitationState) {
        updateContent { content ->
            content.copy(
                rows = content.rows.map { row ->
                    if (row is InvitationRow && row.id == id) row.copy(state = newState, isRead = true) else row
                },
            )
        }
    }

    /**
     * Informa del fallo. Si la invitación ya no se puede responder, la lista se vuelve a pedir (009 RF-21); un fallo de
     * red o sin conexión solo informa y deja todo como estaba.
     */
    private suspend fun fail(failure: FamilyAccessFailure) {
        state.update { it.copy(event = NotificationsEvent.RespondFailed(failure)) }
        if (failure in STALE_LIST_FAILURES) {
            moreJob?.cancel()
            updateContent { it.copy(isLoadingMore = false) }
            refreshNow()
        }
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
        // Con una invitación respondiéndose no se rehace la lista: la respuesta la actualiza por id (009 RF-21 la recarga si falla).
        if (refreshJob?.isActive == true || state.value.isBusy) return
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

    private companion object {
        /** La invitación ya no se puede responder: se pide la lista de nuevo (009 RF-21, CA-04). */
        val STALE_LIST_FAILURES = setOf(
            FamilyAccessFailure.InvitationNotFound,
            FamilyAccessFailure.InvitationExpired,
            FamilyAccessFailure.InvitationNotPending,
            FamilyAccessFailure.InvitationNotForUser,
        )
    }
}
