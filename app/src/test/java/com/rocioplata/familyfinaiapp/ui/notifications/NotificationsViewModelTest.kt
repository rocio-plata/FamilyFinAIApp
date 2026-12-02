package com.rocioplata.familyfinaiapp.ui.notifications

import com.rocioplata.familyfinaiapp.data.family.FakeHeaderRepository
import com.rocioplata.familyfinaiapp.domain.family.FamilyAccessFailure
import com.rocioplata.familyfinaiapp.domain.notifications.InvitationState
import com.rocioplata.familyfinaiapp.domain.notifications.NotificationsFailure
import com.rocioplata.familyfinaiapp.ui.family.ControllableConnectivity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationsViewModelTest {
    private class Rig(
        val vm: NotificationsViewModel,
        val repo: FakeNotificationsRepository,
        val invitations: FakeInvitationsResponder,
        val header: FakeHeaderRepository,
        val connectivity: ControllableConnectivity,
    )

    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun rig(
        initial: List<com.rocioplata.familyfinaiapp.domain.notifications.AppNotification> = listOf(received("i-1"), responded("r-1")),
        pageSize: Int = 20,
        online: Boolean = true,
        unread: Int? = 3,
        configure: FakeNotificationsRepository.() -> Unit = {},
    ): Rig {
        val repo = FakeNotificationsRepository(initial, pageSize).apply(configure)
        val invitations = FakeInvitationsResponder(repo)
        val connectivity = ControllableConnectivity(online)
        val header = FakeHeaderRepository(unreadNotifications = unread)
        return Rig(NotificationsViewModel(repo, invitations, header, connectivity), repo, invitations, header, connectivity)
    }

    private fun Rig.content() = vm.uiState.value.section as NotificationsSection.Content

    private fun Rig.ids() = content().rows.map { it.id }

    // --- Carga ---

    @Test
    fun alCrearse_estaCargandoYLuegoMuestraLaLista() = runTest {
        val rig = rig()

        assertEquals(NotificationsSection.Loading, rig.vm.uiState.value.section)
        advanceUntilIdle()

        assertEquals(listOf("i-1", "r-1"), rig.ids())
        assertFalse(rig.vm.uiState.value.isRefreshing)
    }

    @Test
    fun laListaConservaElOrdenDelBackend() = runTest {
        val rig = rig(initial = listOf(received("c"), responded("a"), received("b")))
        advanceUntilIdle()

        assertEquals(listOf("c", "a", "b"), rig.ids())
    }

    @Test
    fun cadaFilaTraeTipoEstadoDeLecturaYDatos() = runTest {
        val rig = rig(initial = listOf(received("i-1", isRead = false), responded("r-1", accepted = false, isRead = true)))
        advanceUntilIdle()

        val invitation = rig.content().rows[0] as InvitationRow
        val response = rig.content().rows[1] as ResponseRow
        assertEquals("Familia i-1", invitation.familyName)
        assertEquals("Carolina", invitation.invitedByName)
        assertTrue(invitation.canRespond)
        assertFalse(invitation.isRead)
        assertFalse(response.accepted)
        assertTrue(response.isRead)
        assertEquals("Persona", response.responderName)
    }

    @Test
    fun soloLaInvitacionPendienteOfreceResponder() = runTest {
        val rig = rig(
            initial = listOf(
                received("a", state = InvitationState.PENDING), received("b", state = InvitationState.ACCEPTED),
                received("c", state = InvitationState.DECLINED), received("d", state = InvitationState.REVOKED),
                received("e", state = InvitationState.EXPIRED),
            ),
        )
        advanceUntilIdle()

        assertEquals(listOf(true, false, false, false, false), rig.content().rows.map { (it as InvitationRow).canRespond })
    }

    @Test
    fun sinNotificaciones_muestraElVacio() = runTest {
        val rig = rig(initial = emptyList())
        advanceUntilIdle()

        assertEquals(NotificationsSection.Empty, rig.vm.uiState.value.section)
    }

    @Test
    fun sinListaYConFallo_muestraErrorYReintentarCarga() = runTest {
        val rig = rig { listFailure = NotificationsFailure.Network }
        advanceUntilIdle()
        assertEquals(NotificationsSection.Error(NotificationsFailure.Network), rig.vm.uiState.value.section)

        rig.repo.listFailure = null
        rig.vm.retry()
        advanceUntilIdle()

        assertEquals(listOf("i-1", "r-1"), rig.ids())
    }

    @Test
    fun sinConexion_laPrimeraCargaMuestraErrorOffline() = runTest {
        val rig = rig { listFailure = NotificationsFailure.Offline }
        advanceUntilIdle()

        assertEquals(NotificationsSection.Error(NotificationsFailure.Offline), rig.vm.uiState.value.section)
    }

    // --- Recarga ---

    @Test
    fun alVolverAPrimerPlano_recargaYMuestraLoNuevo() = runTest {
        val rig = rig()
        advanceUntilIdle()
        rig.repo.server.add(0, responded("r-2"))

        rig.vm.onStart()
        advanceUntilIdle()

        assertEquals(listOf("r-2", "i-1", "r-1"), rig.ids())
    }

    @Test
    fun laRecargaConListaVisibleMarcaIsRefreshingYConservaLaLista() = runTest {
        val rig = rig()
        advanceUntilIdle()
        rig.repo.listGate = CompletableDeferred()

        rig.vm.onStart()
        advanceUntilIdle()

        assertTrue(rig.vm.uiState.value.isRefreshing)
        assertEquals(listOf("i-1", "r-1"), rig.ids())
        rig.repo.listGate!!.complete(Unit)
        advanceUntilIdle()
        assertFalse(rig.vm.uiState.value.isRefreshing)
    }

    @Test
    fun unaRecargaEnCursoIgnoraLasSiguientes() = runTest {
        val rig = rig()
        advanceUntilIdle()
        rig.repo.listGate = CompletableDeferred()
        val before = rig.repo.listOffsets.size

        rig.vm.onStart()
        rig.vm.onStart()
        rig.vm.retry()
        advanceUntilIdle()

        assertEquals(before + 1, rig.repo.listOffsets.size)
        rig.repo.listGate!!.complete(Unit)
        advanceUntilIdle()
    }

    @Test
    fun conListaVisibleUnFalloDeRecargaLaConservaYAvisaUnaVez() = runTest {
        val rig = rig()
        advanceUntilIdle()
        rig.repo.listFailure = NotificationsFailure.Network

        rig.vm.onStart()
        advanceUntilIdle()

        assertEquals(listOf("i-1", "r-1"), rig.ids())
        assertEquals(NotificationsEvent.Failed(NotificationsFailure.Network), rig.vm.uiState.value.event)
        rig.vm.consumeEvent()
        assertNull(rig.vm.uiState.value.event)
    }

    @Test
    fun conListaVisibleUnFalloDeRecargaNoPisaUnAvisoPendiente() = runTest {
        val rig = rig()
        advanceUntilIdle()
        rig.repo.listFailure = NotificationsFailure.Network
        rig.vm.onStart()
        advanceUntilIdle()
        rig.repo.listFailure = NotificationsFailure.Unknown

        rig.vm.onStart()
        advanceUntilIdle()

        assertEquals(NotificationsEvent.Failed(NotificationsFailure.Network), rig.vm.uiState.value.event)
    }

    @Test
    fun alRecuperarLaConexion_recargaPeroNoAlEmpezar() = runTest {
        val rig = rig(online = true)
        advanceUntilIdle()
        assertEquals(1, rig.repo.listOffsets.size)

        rig.connectivity.set(false)
        advanceUntilIdle()
        assertEquals(1, rig.repo.listOffsets.size)
        rig.connectivity.set(true)
        advanceUntilIdle()

        assertEquals(2, rig.repo.listOffsets.size)
    }

    @Test
    fun unaRecargaDescartaLaListaAnteriorYReiniciaLaPaginacion() = runTest {
        val rig = rig(initial = (1..5).map { received("n$it") }, pageSize = 2)
        advanceUntilIdle()
        rig.vm.loadMore()
        advanceUntilIdle()
        assertEquals(4, rig.ids().size)

        rig.vm.onStart()
        advanceUntilIdle()

        assertEquals(listOf("n1", "n2"), rig.ids())
        assertEquals(2, rig.content().nextOffset)
    }

    // --- Paginación ---

    @Test
    fun conMasNotificaciones_alLlegarAlFinalPideLaSiguienteYLaAnade() = runTest {
        val rig = rig(initial = (1..5).map { received("n$it") }, pageSize = 2)
        advanceUntilIdle()
        assertEquals(listOf("n1", "n2"), rig.ids())
        assertEquals(2, rig.content().nextOffset)

        rig.vm.loadMore()
        advanceUntilIdle()
        rig.vm.loadMore()
        advanceUntilIdle()

        assertEquals(listOf("n1", "n2", "n3", "n4", "n5"), rig.ids())
        assertNull(rig.content().nextOffset)
        assertEquals(listOf(0, 2, 4), rig.repo.listOffsets)
    }

    @Test
    fun sinMasPaginas_cargarMasNoLlamaAlBackend() = runTest {
        val rig = rig()
        advanceUntilIdle()

        rig.vm.loadMore()
        advanceUntilIdle()

        assertEquals(listOf(0), rig.repo.listOffsets)
    }

    @Test
    fun cargarMas_noRepiteIdsYaMostrados() = runTest {
        val rig = rig(initial = (1..4).map { received("n$it") }, pageSize = 2)
        advanceUntilIdle()
        // Llega algo nuevo entre páginas: la segunda se desplaza y repite n2.
        rig.repo.server.add(0, received("n0"))

        rig.vm.loadMore()
        advanceUntilIdle()

        assertEquals(listOf("n1", "n2", "n3"), rig.ids())
    }

    @Test
    fun cargarMas_conVariasLlamadasSeguidasPideUnaSolaPagina() = runTest {
        val rig = rig(initial = (1..6).map { received("n$it") }, pageSize = 2)
        advanceUntilIdle()
        rig.repo.listGate = CompletableDeferred()

        rig.vm.loadMore()
        rig.vm.loadMore()
        rig.vm.loadMore()
        advanceUntilIdle()

        assertTrue(rig.content().isLoadingMore)
        assertEquals(listOf(0, 2), rig.repo.listOffsets)
        rig.repo.listGate!!.complete(Unit)
        advanceUntilIdle()
        assertFalse(rig.content().isLoadingMore)
    }

    @Test
    fun cargarMas_conFallo_conservaLaListaYOfreceReintentar() = runTest {
        val rig = rig(initial = (1..4).map { received("n$it") }, pageSize = 2) { moreFailure = NotificationsFailure.Network }
        advanceUntilIdle()

        rig.vm.loadMore()
        advanceUntilIdle()

        assertEquals(listOf("n1", "n2"), rig.ids())
        assertEquals(NotificationsFailure.Network, rig.content().loadMoreFailure)
        assertFalse(rig.content().isLoadingMore)

        // No se vuelve a pedir sola mientras haya un fallo sin reintentar.
        rig.vm.loadMore()
        advanceUntilIdle()
        assertEquals(listOf(0, 2), rig.repo.listOffsets)

        rig.repo.moreFailure = null
        rig.vm.retryLoadMore()
        advanceUntilIdle()
        assertEquals(listOf("n1", "n2", "n3", "n4"), rig.ids())
        assertNull(rig.content().loadMoreFailure)
    }

    @Test
    fun unaRecargaDescartaUnaPaginaExtraEnCurso() = runTest {
        val rig = rig(initial = (1..6).map { received("n$it") }, pageSize = 2)
        advanceUntilIdle()
        rig.repo.listGate = CompletableDeferred()
        rig.vm.loadMore()
        advanceUntilIdle()
        assertTrue(rig.content().isLoadingMore)

        rig.vm.onStart()
        rig.repo.listGate!!.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf("n1", "n2"), rig.ids())
        assertFalse(rig.content().isLoadingMore)
    }

    @Test
    fun unaRecargaConFalloLiberaElIndicadorDeCargarMas() = runTest {
        val rig = rig(initial = (1..6).map { received("n$it") }, pageSize = 2)
        advanceUntilIdle()
        rig.repo.listGate = CompletableDeferred()
        rig.vm.loadMore()
        advanceUntilIdle()
        rig.repo.listFailure = NotificationsFailure.Network

        rig.vm.onStart()
        rig.repo.listGate!!.complete(Unit)
        advanceUntilIdle()

        assertFalse(rig.content().isLoadingMore)
        assertEquals(listOf("n1", "n2"), rig.ids())
    }

    @Test
    fun unaPaginaConSoloTiposOcultosSigueConLaSiguiente() = runTest {
        val rig = rig(initial = (1..5).map { received("n$it") }, pageSize = 2) { hidden += setOf("n1", "n2") }
        advanceUntilIdle()

        assertEquals(listOf("n3", "n4"), rig.ids())
        assertEquals(listOf(0, 2), rig.repo.listOffsets)
    }

    @Test
    fun siTodoLoQueHayEstaOculto_muestraElVacio() = runTest {
        val rig = rig(initial = (1..3).map { received("n$it") }, pageSize = 1) { hidden += setOf("n1", "n2", "n3") }
        advanceUntilIdle()

        assertEquals(NotificationsSection.Empty, rig.vm.uiState.value.section)
    }

    // --- Aceptar (RF-03) ---

    private fun Rig.invitation(id: String) = content().rows.first { it.id == id } as InvitationRow

    @Test
    fun aceptar_marcaLaInvitacionComoAceptadaYLeidaYOfreceCambiarDeFamilia() = runTest {
        val rig = rig()
        advanceUntilIdle()

        rig.vm.accept("i-1")
        advanceUntilIdle()

        assertEquals(listOf("i-1"), rig.invitations.accepted)
        assertEquals(InvitationState.ACCEPTED, rig.invitation("i-1").state)
        assertTrue(rig.invitation("i-1").isRead)
        assertFalse(rig.invitation("i-1").canRespond)
        assertEquals(NotificationsEvent.Accepted("f-i-1", "Familia i-1"), rig.vm.uiState.value.event)
        assertFalse(rig.vm.uiState.value.isBusy)
    }

    @Test
    fun aceptar_noRecargaLaListaNiPierdeLoCargado() = runTest {
        val rig = rig(initial = (1..4).map { received("n$it") }, pageSize = 2)
        advanceUntilIdle()
        rig.vm.loadMore()
        advanceUntilIdle()
        val calls = rig.repo.listOffsets.size

        rig.vm.accept("n3")
        advanceUntilIdle()

        assertEquals(listOf("n1", "n2", "n3", "n4"), rig.ids())
        assertEquals(calls, rig.repo.listOffsets.size)
    }

    @Test
    fun aceptar_unaNotificacionInformativaODeOtroEstadoNoLlamaAlBackend() = runTest {
        val rig = rig(initial = listOf(responded("r-1"), received("i-9", state = InvitationState.EXPIRED), received("i-1")))
        advanceUntilIdle()

        rig.vm.accept("r-1")
        rig.vm.accept("i-9")
        rig.vm.accept("no-existe")
        advanceUntilIdle()

        assertTrue(rig.invitations.accepted.isEmpty())
    }

    @Test
    fun aceptar_dobleToqueAceptaUnaSolaVez() = runTest {
        val rig = rig { }
        rig.invitations.gate = CompletableDeferred()
        advanceUntilIdle()

        rig.vm.accept("i-1")
        rig.vm.accept("i-1")
        assertEquals("i-1", rig.vm.uiState.value.busyId)
        advanceUntilIdle()
        rig.invitations.gate!!.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf("i-1"), rig.invitations.accepted)
    }

    @Test
    fun mientrasSeResponde_noSePuedeResponderOtraNiPedirUnRechazo() = runTest {
        val rig = rig(initial = listOf(received("i-1"), received("i-2")))
        rig.invitations.gate = CompletableDeferred()
        advanceUntilIdle()

        rig.vm.accept("i-1")
        rig.vm.accept("i-2")
        rig.vm.requestDecline("i-2")
        advanceUntilIdle()

        assertNull(rig.vm.uiState.value.pendingDecline)
        rig.invitations.gate!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf("i-1"), rig.invitations.accepted)
        assertTrue(rig.invitations.declined.isEmpty())
    }

    @Test
    fun mientrasSeResponde_unaRecargaSeIgnora() = runTest {
        val rig = rig()
        rig.invitations.gate = CompletableDeferred()
        advanceUntilIdle()
        val calls = rig.repo.listOffsets.size

        rig.vm.accept("i-1")
        rig.vm.onStart()
        advanceUntilIdle()

        assertEquals(calls, rig.repo.listOffsets.size)
        rig.invitations.gate!!.complete(Unit)
        advanceUntilIdle()
    }

    @Test
    fun sinConexion_aceptarInformaYDejaLaLista() = runTest {
        val rig = rig()
        advanceUntilIdle()
        rig.invitations.failure = FamilyAccessFailure.Offline

        rig.vm.accept("i-1")
        advanceUntilIdle()

        assertEquals(NotificationsEvent.RespondFailed(FamilyAccessFailure.Offline), rig.vm.uiState.value.event)
        assertTrue(rig.invitation("i-1").canRespond)
        assertEquals(1, rig.repo.listOffsets.size)
        assertFalse(rig.vm.uiState.value.isBusy)
    }

    @Test
    fun unFalloDeRedAlAceptar_informaSinRecargarYSePuedeRepetir() = runTest {
        val rig = rig()
        advanceUntilIdle()
        rig.invitations.failure = FamilyAccessFailure.Network
        rig.vm.accept("i-1")
        advanceUntilIdle()
        assertEquals(NotificationsEvent.RespondFailed(FamilyAccessFailure.Network), rig.vm.uiState.value.event)
        assertEquals(1, rig.repo.listOffsets.size)

        rig.invitations.failure = null
        rig.vm.accept("i-1")
        advanceUntilIdle()

        assertEquals(listOf("i-1", "i-1"), rig.invitations.accepted)
        assertEquals(InvitationState.ACCEPTED, rig.invitation("i-1").state)
    }

    @Test
    fun cadaMotivoPorElQueYaNoSePuedeResponder_informaRecargaYQuitaLasAcciones() = runTest {
        listOf(
            FamilyAccessFailure.InvitationNotFound,
            FamilyAccessFailure.InvitationExpired,
            FamilyAccessFailure.InvitationNotPending,
            FamilyAccessFailure.InvitationNotForUser,
        ).forEach { failure ->
            val rig = rig()
            rig.invitations.failure = failure
            rig.invitations.invalidatesOnFailure = InvitationState.REVOKED
            advanceUntilIdle()

            rig.vm.accept("i-1")
            advanceUntilIdle()

            assertEquals("$failure", NotificationsEvent.RespondFailed(failure), rig.vm.uiState.value.event)
            assertEquals("$failure", 2, rig.repo.listOffsets.size)
            assertEquals("$failure", InvitationState.REVOKED, rig.invitation("i-1").state)
            assertFalse("$failure", rig.invitation("i-1").canRespond)
            assertFalse("$failure", rig.vm.uiState.value.isBusy)
        }
    }

    @Test
    fun siLaRecargaTrasElFalloTambienFalla_seConservaElMotivo() = runTest {
        val rig = rig()
        advanceUntilIdle()
        rig.invitations.failure = FamilyAccessFailure.InvitationExpired
        rig.repo.listFailure = NotificationsFailure.Network

        rig.vm.accept("i-1")
        advanceUntilIdle()

        assertEquals(NotificationsEvent.RespondFailed(FamilyAccessFailure.InvitationExpired), rig.vm.uiState.value.event)
        assertEquals(2, rig.content().rows.size)
    }

    @Test
    fun unFalloDesconocidoAlAceptar_informaYNoRecarga() = runTest {
        val rig = rig()
        advanceUntilIdle()
        rig.invitations.failure = FamilyAccessFailure.Unknown

        rig.vm.accept("i-1")
        advanceUntilIdle()

        assertEquals(NotificationsEvent.RespondFailed(FamilyAccessFailure.Unknown), rig.vm.uiState.value.event)
        assertEquals(1, rig.repo.listOffsets.size)
    }

    // --- Rechazar (009 RF-20) ---

    @Test
    fun rechazar_pideConfirmacionAntesDeLlamarAlBackend() = runTest {
        val rig = rig()
        advanceUntilIdle()

        rig.vm.requestDecline("i-1")
        advanceUntilIdle()

        assertEquals("i-1", rig.vm.uiState.value.pendingDecline?.id)
        assertTrue(rig.invitations.declined.isEmpty())
    }

    @Test
    fun rechazar_cancelarNoCambiaNada() = runTest {
        val rig = rig()
        advanceUntilIdle()

        rig.vm.requestDecline("i-1")
        rig.vm.dismissDecline()
        advanceUntilIdle()

        assertNull(rig.vm.uiState.value.pendingDecline)
        assertTrue(rig.invitations.declined.isEmpty())
        assertTrue(rig.invitation("i-1").canRespond)
        assertNull(rig.vm.uiState.value.event)
    }

    @Test
    fun rechazar_confirmarMarcaLaInvitacionComoRechazadaYLeida() = runTest {
        val rig = rig()
        advanceUntilIdle()

        rig.vm.requestDecline("i-1")
        rig.vm.confirmDecline()
        advanceUntilIdle()

        assertEquals(listOf("i-1"), rig.invitations.declined)
        assertEquals(InvitationState.DECLINED, rig.invitation("i-1").state)
        assertTrue(rig.invitation("i-1").isRead)
        assertNull(rig.vm.uiState.value.pendingDecline)
        assertEquals(NotificationsEvent.Declined, rig.vm.uiState.value.event)
    }

    @Test
    fun rechazar_confirmarSinHaberPedidoNoHaceNada() = runTest {
        val rig = rig()
        advanceUntilIdle()

        rig.vm.confirmDecline()
        advanceUntilIdle()

        assertTrue(rig.invitations.declined.isEmpty())
    }

    @Test
    fun rechazar_dobleConfirmacionRechazaUnaSolaVez() = runTest {
        val rig = rig()
        rig.invitations.gate = CompletableDeferred()
        advanceUntilIdle()

        rig.vm.requestDecline("i-1")
        rig.vm.confirmDecline()
        rig.vm.confirmDecline()
        advanceUntilIdle()
        rig.invitations.gate!!.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf("i-1"), rig.invitations.declined)
    }

    @Test
    fun rechazar_noSePideOtroConUnoPendiente() = runTest {
        val rig = rig(initial = listOf(received("i-1"), received("i-2")))
        advanceUntilIdle()

        rig.vm.requestDecline("i-1")
        rig.vm.requestDecline("i-2")

        assertEquals("i-1", rig.vm.uiState.value.pendingDecline?.id)
    }

    @Test
    fun rechazar_unaNotificacionQueNoSePuedeResponderNoPideConfirmacion() = runTest {
        val rig = rig(initial = listOf(responded("r-1"), received("i-9", state = InvitationState.ACCEPTED)))
        advanceUntilIdle()

        rig.vm.requestDecline("r-1")
        rig.vm.requestDecline("i-9")

        assertNull(rig.vm.uiState.value.pendingDecline)
    }

    @Test
    fun rechazar_sinConexionInformaYConservaLaLista() = runTest {
        val rig = rig()
        advanceUntilIdle()
        rig.invitations.failure = FamilyAccessFailure.Offline

        rig.vm.requestDecline("i-1")
        rig.vm.confirmDecline()
        advanceUntilIdle()

        assertEquals(NotificationsEvent.RespondFailed(FamilyAccessFailure.Offline), rig.vm.uiState.value.event)
        assertTrue(rig.invitation("i-1").canRespond)
        assertNull(rig.vm.uiState.value.pendingDecline)
        assertFalse(rig.vm.uiState.value.isBusy)
    }

    @Test
    fun rechazar_unaInvitacionYaRespondidaEnOtroDispositivo_informaYRecarga() = runTest {
        val rig = rig()
        advanceUntilIdle()
        rig.invitations.failure = FamilyAccessFailure.InvitationNotPending
        rig.invitations.invalidatesOnFailure = InvitationState.ACCEPTED

        rig.vm.requestDecline("i-1")
        rig.vm.confirmDecline()
        advanceUntilIdle()

        assertEquals(NotificationsEvent.RespondFailed(FamilyAccessFailure.InvitationNotPending), rig.vm.uiState.value.event)
        assertEquals(InvitationState.ACCEPTED, rig.invitation("i-1").state)
        assertEquals(2, rig.repo.listOffsets.size)
    }

    // --- Marcar como leída (RF-05) ---

    private fun Rig.row(id: String) = content().rows.first { it.id == id }

    @Test
    fun tocarUnaRespuestaNoLeida_laMarcaLeidaAlInstanteYBajaElContador() = runTest {
        val rig = rig(initial = listOf(responded("r-1"), received("i-1")))
        advanceUntilIdle()
        rig.repo.markGate = CompletableDeferred()

        rig.vm.markRead("r-1")
        advanceUntilIdle()

        // El backend todavía no respondió.
        assertTrue(rig.row("r-1").isRead)
        assertEquals(2, rig.header.pending)
        assertNull(rig.vm.uiState.value.event)
        rig.repo.markGate!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf("r-1"), rig.repo.markedRead)
        assertTrue(rig.row("r-1").isRead)
    }

    @Test
    fun tocarDosVeces_marcaYBajaElContadorUnaSolaVez() = runTest {
        val rig = rig(initial = listOf(responded("r-1")))
        advanceUntilIdle()

        rig.vm.markRead("r-1")
        rig.vm.markRead("r-1")
        advanceUntilIdle()
        rig.vm.markRead("r-1")
        advanceUntilIdle()

        assertEquals(listOf("r-1"), rig.repo.markedRead)
        assertEquals(2, rig.header.pending)
    }

    @Test
    fun tocarUnaInvitacionORespuestaYaLeida_noHaceNada() = runTest {
        val rig = rig(initial = listOf(received("i-1"), responded("r-1", isRead = true)))
        advanceUntilIdle()

        rig.vm.markRead("i-1")
        rig.vm.markRead("r-1")
        rig.vm.markRead("no-existe")
        advanceUntilIdle()

        assertTrue(rig.repo.markedRead.isEmpty())
        assertEquals(3, rig.header.pending)
        assertFalse(rig.row("i-1").isRead)
    }

    @Test
    fun elContadorNoSeInventaNiBajaDeCero() = runTest {
        val unknown = rig(initial = listOf(responded("r-1")), unread = null)
        advanceUntilIdle()
        unknown.vm.markRead("r-1")
        advanceUntilIdle()
        assertNull(unknown.header.pending)

        val zero = rig(initial = listOf(responded("r-1")), unread = 0)
        advanceUntilIdle()
        zero.vm.markRead("r-1")
        advanceUntilIdle()
        assertEquals(0, zero.header.pending)
    }

    @Test
    fun siFallaElBackend_laLecturaVisibleSeConservaSinAvisar() = runTest {
        val rig = rig(initial = listOf(responded("r-1"))) { markFailure = NotificationsFailure.Network }
        advanceUntilIdle()

        rig.vm.markRead("r-1")
        advanceUntilIdle()

        assertTrue(rig.row("r-1").isRead)
        assertEquals(2, rig.header.pending)
        assertNull(rig.vm.uiState.value.event)
    }

    @Test
    fun laLecturaPendienteSeReintentaAlRecargarYLaListaNoLaDeshace() = runTest {
        val rig = rig(initial = listOf(responded("r-1"))) { markFailure = NotificationsFailure.Network }
        advanceUntilIdle()
        rig.vm.markRead("r-1")
        advanceUntilIdle()

        // Mientras siga fallando, una lista que aún la trae sin leer se muestra leída.
        rig.vm.onStart()
        advanceUntilIdle()
        assertTrue(rig.row("r-1").isRead)
        assertEquals(listOf("r-1", "r-1"), rig.repo.markedRead)

        rig.repo.markFailure = null
        rig.vm.onStart()
        advanceUntilIdle()
        assertEquals(listOf("r-1", "r-1", "r-1"), rig.repo.markedRead)
        assertTrue(rig.row("r-1").isRead)
        assertTrue(rig.repo.server.single().isRead)

        // Confirmada: ya no se reintenta.
        rig.vm.onStart()
        advanceUntilIdle()
        assertEquals(3, rig.repo.markedRead.size)
    }

    @Test
    fun siElReintentoSigueFallando_avisaUnaVez() = runTest {
        val rig = rig(initial = listOf(responded("r-1"))) { markFailure = NotificationsFailure.Network }
        advanceUntilIdle()
        rig.vm.markRead("r-1")
        advanceUntilIdle()

        rig.vm.onStart()
        advanceUntilIdle()

        assertEquals(NotificationsEvent.Failed(NotificationsFailure.Network), rig.vm.uiState.value.event)
        assertTrue(rig.row("r-1").isRead)
    }

    @Test
    fun sinConexionElReintentoNoAvisaYSeConserva() = runTest {
        val rig = rig(initial = listOf(responded("r-1"))) { markFailure = NotificationsFailure.Offline }
        advanceUntilIdle()
        rig.vm.markRead("r-1")
        advanceUntilIdle()

        rig.vm.onStart()
        advanceUntilIdle()

        assertNull(rig.vm.uiState.value.event)
        assertTrue(rig.row("r-1").isRead)
        rig.repo.markFailure = null
        rig.vm.onStart()
        advanceUntilIdle()
        assertTrue(rig.repo.server.single().isRead)
    }

    @Test
    fun siLaNotificacionYaNoExiste_seDescartaSinAvisarNiReintentar() = runTest {
        val rig = rig(initial = listOf(responded("r-1"))) { markFailure = NotificationsFailure.NotFound }
        advanceUntilIdle()

        rig.vm.markRead("r-1")
        advanceUntilIdle()
        rig.vm.onStart()
        advanceUntilIdle()

        assertEquals(listOf("r-1"), rig.repo.markedRead)
        assertNull(rig.vm.uiState.value.event)
    }

    // --- Marcar todas (RF-05) ---

    @Test
    fun marcarTodas_dejaLeidasLasRespuestasYNoTocaLasInvitacionesPendientes() = runTest {
        val rig = rig(initial = listOf(received("i-1"), responded("r-1"), responded("r-2", accepted = false)), unread = 3)
        advanceUntilIdle()

        rig.vm.markAllRead()
        advanceUntilIdle()

        assertEquals(1, rig.repo.markAllCalls)
        assertFalse(rig.row("i-1").isRead)
        assertTrue(rig.row("r-1").isRead)
        assertTrue(rig.row("r-2").isRead)
        // El número exacto lo da el backend con un refresco de la cabecera.
        assertEquals(1, rig.header.refreshes)
        assertFalse(rig.vm.uiState.value.isMarkingAll)
    }

    @Test
    fun marcarTodas_noRecargaLaListaNiPierdeLoCargado() = runTest {
        val rig = rig(initial = (1..4).map { responded("r$it") }, pageSize = 2)
        advanceUntilIdle()
        rig.vm.loadMore()
        advanceUntilIdle()
        val calls = rig.repo.listOffsets.size

        rig.vm.markAllRead()
        advanceUntilIdle()

        assertEquals(4, rig.ids().size)
        assertTrue(rig.content().rows.all { it.isRead })
        assertEquals(calls, rig.repo.listOffsets.size)
    }

    @Test
    fun marcarTodas_conFalloAvisaYNoCambiaNada() = runTest {
        val rig = rig(initial = listOf(responded("r-1"))) { markFailure = NotificationsFailure.Network }
        advanceUntilIdle()

        rig.vm.markAllRead()
        advanceUntilIdle()

        assertFalse(rig.row("r-1").isRead)
        assertEquals(NotificationsEvent.Failed(NotificationsFailure.Network), rig.vm.uiState.value.event)
        assertFalse(rig.vm.uiState.value.isMarkingAll)
        assertEquals(0, rig.header.refreshes)
    }

    @Test
    fun marcarTodas_sinConexionAvisaOffline() = runTest {
        val rig = rig(initial = listOf(responded("r-1"))) { markFailure = NotificationsFailure.Offline }
        advanceUntilIdle()

        rig.vm.markAllRead()
        advanceUntilIdle()

        assertEquals(NotificationsEvent.Failed(NotificationsFailure.Offline), rig.vm.uiState.value.event)
    }

    @Test
    fun marcarTodas_dobleToqueLlamaUnaSolaVezYBloqueaLasDemasOperaciones() = runTest {
        val rig = rig(initial = listOf(received("i-1"), responded("r-1")))
        advanceUntilIdle()
        rig.repo.markGate = CompletableDeferred()

        rig.vm.markAllRead()
        rig.vm.markAllRead()
        assertTrue(rig.vm.uiState.value.isMarkingAll)
        rig.vm.markRead("r-1")
        rig.vm.accept("i-1")
        rig.vm.requestDecline("i-1")
        advanceUntilIdle()

        assertEquals(1, rig.repo.markAllCalls)
        assertTrue(rig.repo.markedRead.isEmpty())
        assertTrue(rig.invitations.accepted.isEmpty())
        assertNull(rig.vm.uiState.value.pendingDecline)
        rig.repo.markGate!!.complete(Unit)
        advanceUntilIdle()
        assertFalse(rig.vm.uiState.value.isMarkingAll)
    }

    @Test
    fun marcarTodas_noArrancaMientrasSeResponde() = runTest {
        val rig = rig(initial = listOf(received("i-1"), responded("r-1")))
        rig.invitations.gate = CompletableDeferred()
        advanceUntilIdle()

        rig.vm.accept("i-1")
        rig.vm.markAllRead()
        advanceUntilIdle()

        assertEquals(0, rig.repo.markAllCalls)
        rig.invitations.gate!!.complete(Unit)
        advanceUntilIdle()
    }
}
