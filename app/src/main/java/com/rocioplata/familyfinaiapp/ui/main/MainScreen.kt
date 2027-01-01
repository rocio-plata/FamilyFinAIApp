package com.rocioplata.familyfinaiapp.ui.main

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.rocioplata.familyfinaiapp.FamilyFinApp
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.ui.ai.AiTabScreen
import com.rocioplata.familyfinaiapp.ui.ai.AiTextScreen
import com.rocioplata.familyfinaiapp.ui.assistant.AssistantChatScreen
import com.rocioplata.familyfinaiapp.domain.header.Family
import com.rocioplata.familyfinaiapp.domain.header.FamilyRole
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.ui.budgets.BudgetsScreen
import com.rocioplata.familyfinaiapp.ui.categories.CategoriesScreen
import com.rocioplata.familyfinaiapp.ui.categories.CategoryEditScreen
import com.rocioplata.familyfinaiapp.ui.dashboard.DashboardScreen
import com.rocioplata.familyfinaiapp.ui.family.FamilyCreateScreen
import com.rocioplata.familyfinaiapp.ui.family.FamilyManagementScreen
import com.rocioplata.familyfinaiapp.ui.notifications.NotificationsScreen
import com.rocioplata.familyfinaiapp.ui.movements.MovementDetailScreen
import com.rocioplata.familyfinaiapp.ui.movements.MovementFormScreen
import com.rocioplata.familyfinaiapp.ui.movements.MovementPrefill
import com.rocioplata.familyfinaiapp.ui.proposals.BudgetProposalScreen
import com.rocioplata.familyfinaiapp.ui.proposals.RecategorizeScreen
import com.rocioplata.familyfinaiapp.ui.movements.MovementsScreen
import com.rocioplata.familyfinaiapp.ui.movements.TransferAccess
import com.rocioplata.familyfinaiapp.ui.transfers.TransferEditScreen
import com.rocioplata.familyfinaiapp.ui.paymentmethods.PaymentMethodsScreen
import com.rocioplata.familyfinaiapp.ui.profile.ProfileScreen
import com.rocioplata.familyfinaiapp.domain.auth.SessionState
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.rocioplata.familyfinaiapp.ui.reports.ReportsScreen
import com.rocioplata.familyfinaiapp.ui.theme.FamilyFinAIAppTheme

@Composable
fun MainScreen(modifier: Modifier = Modifier, viewModelKey: String? = null) {
    val container = (LocalContext.current.applicationContext as FamilyFinApp).container
    val viewModel: MainViewModel = viewModel(
        key = viewModelKey,
        factory = viewModelFactory {
            initializer {
                MainViewModel(container.headerRepository, container.connectivityObserver, container.familyManagementRepository)
            }
        },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val session by container.sessionManager.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onStart() }

    MainScreen(
        uiState = uiState,
        onFamilyClick = viewModel::openSelector,
        onRetry = viewModel::retry,
        onSelectFamily = viewModel::selectFamily,
        onDismissSelector = viewModel::dismissSelector,
        onMoveFamily = viewModel::moveFamily,
        onManageFamily = viewModel::openFamilyManagement,
        onCreateFamily = viewModel::openFamilyCreate,
        onNotificationsClick = viewModel::openNotifications,
        onProfileClick = viewModel::openProfile,
        onNoticeConsumed = viewModel::consumeNotice,
        onSelectTab = viewModel::selectTab,
        onManagePaymentMethods = viewModel::openPaymentMethods,
        onAddMovement = { viewModel.openMovementCreate() },
        onAddWithAi = { viewModel.openAiText() },
        homeDashboardContent = { contentModifier ->
            val family = (uiState.families as? FamiliesState.Content)?.activeFamily
            if (family != null) {
                // La instancia de la familia activa va en la clave: cada cambio de familia, también volver a una anterior,
                // empieza con un dashboard nuevo (mes en curso y gastos); sin cambio, el mes y el tipo se conservan.
                DashboardScreen(
                    familyId = family.id,
                    currency = family.currency,
                    // La moneda va en la clave: al cambiarla en «Mi familia» el dashboard se rehace con la nueva (RF-13).
                    viewModelKey = "${viewModelKey ?: "main"}-dashboard-${family.id}-${uiState.activeFamilyInstance}-${family.currency}",
                    onCategoryClick = { categoryId, type -> viewModel.openMovementCreate(categoryId, type) },
                    onManageCategories = viewModel::openCategories,
                    onManagePaymentMethods = viewModel::openPaymentMethods,
                    onInsufficientRole = viewModel::onInsufficientRole,
                    // El espacio para el botón «+» lo deja Inicio al final.
                    bottomSpace = 16.dp,
                    modifier = contentModifier,
                )
            }
        },
        movementsContent = { contentModifier ->
            val family = (uiState.families as? FamiliesState.Content)?.activeFamily
            if (family == null) {
                TabPlaceholder(MainDestination.Movements, modifier = contentModifier)
            } else {
                MovementsScreen(
                    familyId = family.id,
                    currency = family.currency,
                    currentUserId = (session as? SessionState.SignedIn)?.userId,
                    viewModelKey = "${viewModelKey ?: "main"}-movements-${family.id}-${family.currency}",
                    onMovementClick = viewModel::openMovementDetail,
                    onInsufficientRole = viewModel::onInsufficientRole,
                    modifier = contentModifier,
                )
            }
        },
        budgetsContent = { contentModifier ->
            val family = (uiState.families as? FamiliesState.Content)?.activeFamily
            if (family == null) {
                TabPlaceholder(MainDestination.Budgets, modifier = contentModifier)
            } else {
                BudgetsScreen(
                    familyId = family.id,
                    currency = family.currency,
                    // Como en el dashboard: cambiar de familia (también volver a una) o de moneda empieza de nuevo.
                    viewModelKey = "${viewModelKey ?: "main"}-budgets-${family.id}-${uiState.activeFamilyInstance}-${family.currency}",
                    onInsufficientRole = viewModel::onInsufficientRole,
                    onCurrencyMismatch = viewModel::onInsufficientRole,
                    modifier = contentModifier,
                )
            }
        },
        reportsContent = { contentModifier ->
            val family = (uiState.families as? FamiliesState.Content)?.activeFamily
            if (family == null) {
                TabPlaceholder(MainDestination.Reports, modifier = contentModifier)
            } else {
                ReportsScreen(
                    familyId = family.id,
                    currency = family.currency,
                    currentUserId = (session as? SessionState.SignedIn)?.userId,
                    // Cambiar de familia (también volver a una) o de moneda empieza con la selección por defecto.
                    viewModelKey = "${viewModelKey ?: "main"}-reports-${family.id}-${uiState.activeFamilyInstance}-${family.currency}",
                    onMovementClick = viewModel::openMovementDetail,
                    onInsufficientRole = viewModel::onInsufficientRole,
                    modifier = contentModifier,
                )
            }
        },
        assistantContent = { contentModifier ->
            val family = (uiState.families as? FamiliesState.Content)?.activeFamily
            if (family == null) {
                TabPlaceholder(MainDestination.Assistant, modifier = contentModifier)
            } else {
                AiTabScreen(
                    familyId = family.id,
                    familyNames = (uiState.families as? FamiliesState.Content)?.families.orEmpty().associate { it.id to it.name },
                    currency = family.currency,
                    // Como las demás pestañas: cambiar de familia (también volver a una) empieza de nuevo.
                    viewModelKey = "${viewModelKey ?: "main"}-ai-tab-${family.id}-${uiState.activeFamilyInstance}",
                    // Con la moneda, como Presupuestos: cambiarla vuelve a calcular lo destacado.
                    highlightsViewModelKey = "${viewModelKey ?: "main"}-highlights-${family.id}-${uiState.activeFamilyInstance}-${family.currency}",
                    proposalsViewModelKey = "${viewModelKey ?: "main"}-proposals-${family.id}-${uiState.activeFamilyInstance}-${family.currency}",
                    onOpenSuggestion = viewModel::openAiText,
                    onOpenMovement = viewModel::openMovementDetail,
                    onOpenAssistant = viewModel::openAssistant,
                    onRegisterRecurring = viewModel::openRecurringCreate,
                    onRegisterTransfer = viewModel::openFrequentTransfer,
                    onReviewBudgets = viewModel::openBudgetProposal,
                    onReviewRecategorize = viewModel::openRecategorize,
                    onInsufficientRole = viewModel::onInsufficientRole,
                    modifier = contentModifier,
                )
            }
        },
        onManagementBack = viewModel::managementBack,
        managementContent = { route ->
            val family = (uiState.families as? FamiliesState.Content)?.activeFamily
            val key = "${viewModelKey ?: "main"}-categories-${family?.id}"
            val canManage = family?.role == FamilyRole.OWNER
            // La otra familia de una transferencia, a mano o desde una sugerencia de IA (021).
            fun transferAccess(active: Family) = TransferAccess(
                family = active,
                otherFamilies = (uiState.families as? FamiliesState.Content)?.families.orEmpty().filter { it.id != active.id },
                onSaved = viewModel::onTransferSaved,
                onAlreadyRegistered = viewModel::onTransferAlreadyRegistered,
            )
            when {
                // «Perfil» no depende de una familia (RF-01 de la 011).
                route == ProfileRoute -> ProfileScreen(
                    viewModelKey = "${viewModelKey ?: "main"}-profile-${uiState.managementRouteInstance}",
                    onClose = viewModel::managementBack,
                    modifier = modifier,
                )
                // Crear familia y notificaciones no dependen de una familia: se abren también sin ninguna (RF-24).
                route == FamilyRoute.Create -> FamilyCreateScreen(
                    viewModelKey = "${viewModelKey ?: "main"}-family-create-${uiState.managementRouteInstance}",
                    onCreated = viewModel::onFamilyCreated,
                    onClose = viewModel::managementBack,
                    modifier = modifier,
                )
                route == NotificationsRoute -> NotificationsScreen(
                    viewModelKey = "${viewModelKey ?: "main"}-notifications-${uiState.managementRouteInstance}",
                    onBack = viewModel::managementBack,
                    onSwitchFamily = viewModel::switchToFamily,
                    modifier = modifier,
                )
                family == null -> ManagementPlaceholder(route, onBack = viewModel::managementBack, modifier = modifier)
                route == AssistantRoute -> AssistantChatScreen(
                    familyId = family.id,
                    // Cada apertura empieza con el chat vacío (RF-10 de la 018).
                    viewModelKey = "${viewModelKey ?: "main"}-assistant-${family.id}-${uiState.managementRouteInstance}",
                    onBack = viewModel::managementBack,
                    onInsufficientRole = viewModel::onInsufficientRole,
                    modifier = modifier,
                )
                // Sin moneda no hay propuestas de presupuestos (RF-09); si la moneda se quitó, solo se puede volver.
                route is ProposalRoute.Budgets && family.currency == null ->
                    ManagementPlaceholder(route, onBack = viewModel::managementBack, modifier = modifier)
                route is ProposalRoute.Budgets && family.currency != null -> BudgetProposalScreen(
                    familyId = family.id,
                    plan = route.plan,
                    currency = family.currency,
                    viewModelKey = "${viewModelKey ?: "main"}-proposal-budgets-${family.id}-${uiState.managementRouteInstance}",
                    onDone = viewModel::onBudgetProposalDone,
                    onClose = viewModel::managementBack,
                    onInsufficientRole = viewModel::onInsufficientRole,
                    onCurrencyMismatch = viewModel::onInsufficientRole,
                    modifier = modifier,
                )
                route is ProposalRoute.Recategorize -> RecategorizeScreen(
                    familyId = family.id,
                    proposal = route.proposal,
                    viewModelKey = "${viewModelKey ?: "main"}-proposal-recategorize-${family.id}-${uiState.managementRouteInstance}",
                    onDone = viewModel::onRecategorizeDone,
                    onClose = viewModel::managementBack,
                    onInsufficientRole = viewModel::onInsufficientRole,
                    modifier = modifier,
                )
                route == FamilyRoute.Manage -> FamilyManagementScreen(
                    familyId = family.id,
                    viewModelKey = "${viewModelKey ?: "main"}-family-${family.id}",
                    onBack = viewModel::managementBack,
                    onInsufficientRole = viewModel::onInsufficientRole,
                    onDeletionStarted = { name -> viewModel.onFamilyDeletionStarted(family.id, name) },
                    onDeletionRejected = viewModel::onFamilyDeletionRejected,
                    modifier = modifier,
                )
                route is MovementRoute.Create -> MovementFormScreen(
                    familyId = family.id,
                    familyName = family.name,
                    currency = family.currency,
                    initialType = route.type ?: MovementType.EXPENSE,
                    initialCategoryId = route.categoryId,
                    // El ViewModel lo lee una sola vez, así que la fecha es la del momento de abrir.
                    prefill = route.recurring?.let { MovementPrefill.fromRecurring(it, container.movementDates.today()) },
                    frequentTransfer = route.frequentTransfer,
                    viewModelKey = "${viewModelKey ?: "main"}-movement-form-${family.id}-${uiState.managementRouteInstance}",
                    onClose = viewModel::managementBack,
                    onInsufficientRole = viewModel::onInsufficientRole,
                    onCurrencyMismatch = viewModel::onInsufficientRole,
                    modifier = modifier,
                    transferAccess = transferAccess(family),
                )
                route is MovementRoute.Detail -> MovementDetailScreen(
                    familyId = family.id,
                    familyName = family.name,
                    movementId = route.movementId,
                    currentUserId = (session as? SessionState.SignedIn)?.userId,
                    viewModelKey = "${viewModelKey ?: "main"}-movement-detail-${family.id}-${uiState.managementRouteInstance}",
                    onClose = viewModel::managementBack,
                    onEdit = { transferId ->
                        if (transferId == null) {
                            viewModel.openMovementEdit(route.movementId)
                        } else {
                            viewModel.openTransferEdit(route.movementId, transferId)
                        }
                    },
                    onInsufficientRole = viewModel::onInsufficientRole,
                    modifier = modifier,
                )
                route is MovementRoute.Edit -> MovementFormScreen(
                    familyId = family.id,
                    familyName = family.name,
                    currency = family.currency,
                    viewModelKey = "${viewModelKey ?: "main"}-movement-form-${family.id}-${uiState.managementRouteInstance}",
                    onClose = viewModel::managementBack,
                    onInsufficientRole = viewModel::onInsufficientRole,
                    onCurrencyMismatch = viewModel::onInsufficientRole,
                    movementId = route.movementId,
                    onMovedToAnotherMonth = viewModel::closeManagement,
                    modifier = modifier,
                )
                route is MovementRoute.EditTransfer -> TransferEditScreen(
                    family = family,
                    movementId = route.movementId,
                    transferId = route.transferId,
                    viewModelKey = "${viewModelKey ?: "main"}-transfer-edit-${family.id}-${uiState.managementRouteInstance}",
                    onClose = viewModel::managementBack,
                    onMovedToAnotherMonth = viewModel::closeManagement,
                    onFamiliesOutdated = viewModel::onInsufficientRole,
                    modifier = modifier,
                )
                route is MovementRoute.AiText -> AiTextScreen(
                    familyId = family.id,
                    familyName = family.name,
                    currency = family.currency,
                    viewModelKey = "${viewModelKey ?: "main"}-ai-text-${family.id}-${uiState.managementRouteInstance}",
                    onExit = viewModel::onAiTextExit,
                    onInsufficientRole = viewModel::onInsufficientRole,
                    onCurrencyMismatch = viewModel::onInsufficientRole,
                    initialSuggestionId = route.suggestionId,
                    modifier = modifier,
                    transferAccess = transferAccess(family),
                )
                route is MovementRoute -> MovementRoutePlaceholder(route, onBack = viewModel::managementBack, modifier = modifier)
                route == PaymentMethodsRoute -> PaymentMethodsScreen(
                    familyId = family.id,
                    viewModelKey = "${viewModelKey ?: "main"}-payment-methods-${family.id}",
                    onBack = viewModel::managementBack,
                    onInsufficientRole = viewModel::onInsufficientRole,
                    modifier = modifier,
                )
                route == CategoriesRoute.List -> CategoriesScreen(
                    familyId = family.id,
                    canManage = canManage,
                    viewModelKey = key,
                    onBack = viewModel::managementBack,
                    onCategoryClick = viewModel::openCategoryEdit,
                    onCreateClick = viewModel::openCategoryCreate,
                    onInsufficientRole = viewModel::onInsufficientRole,
                    modifier = modifier,
                )
                else -> CategoryEditScreen(
                    familyId = family.id,
                    categoryId = (route as? CategoriesRoute.Edit)?.categoryId,
                    initialType = (route as? CategoriesRoute.Create)?.type ?: CategoryType.EXPENSE,
                    canManage = canManage,
                    viewModelKey = key,
                    onBack = viewModel::managementBack,
                    onCreated = viewModel::openCategoryEdit,
                    onInsufficientRole = viewModel::onInsufficientRole,
                    modifier = modifier,
                )
            }
        },
        modifier = modifier,
    )
}

// La pestaña seleccionada está en `uiState` (la guarda el ViewModel): se conserva al recrear la pantalla y
// al pasar a segundo plano, y se reinicia a Inicio al terminar el proceso (RF-08 de la 001).
@Composable
fun MainScreen(
    uiState: MainUiState,
    onFamilyClick: () -> Unit,
    onRetry: () -> Unit,
    onSelectFamily: (String) -> Unit,
    onDismissSelector: () -> Unit,
    modifier: Modifier = Modifier,
    onSelectTab: (MainDestination) -> Unit = {},
    onMoveFamily: (familyId: String, targetIndex: Int) -> Unit = { _, _ -> },
    onManageFamily: () -> Unit = {},
    onCreateFamily: () -> Unit = {},
    onNotificationsClick: () -> Unit = {},
    onProfileClick: () -> Unit = {},
    onNoticeConsumed: () -> Unit = {},
    onManagePaymentMethods: () -> Unit = {},
    onAddMovement: () -> Unit = {},
    /** El «+» de la pestaña «IA» abre «Escribir con IA» (RF-01 de la 015). */
    onAddWithAi: () -> Unit = {},
    onManagementBack: () -> Unit = {},
    managementContent: (@Composable (ManagementRoute) -> Unit)? = null,
    movementsContent: (@Composable (Modifier) -> Unit)? = null,
    homeDashboardContent: (@Composable (Modifier) -> Unit)? = null,
    budgetsContent: (@Composable (Modifier) -> Unit)? = null,
    reportsContent: (@Composable (Modifier) -> Unit)? = null,
    assistantContent: (@Composable (Modifier) -> Unit)? = null,
) {
    val selected = uiState.selectedTab
    BackHandler(enabled = selected != MainDestination.Home && uiState.managementRoute == null) {
        onSelectTab(MainDestination.Home)
    }
    // Una gestión ocupa toda la pantalla: sin cabecera de familia ni barra de pestañas.
    val route = uiState.managementRoute
    if (route != null) {
        BackHandler(onBack = onManagementBack)
        if (managementContent != null) {
            managementContent(route)
        } else {
            ManagementPlaceholder(route, onBack = onManagementBack, modifier = modifier)
        }
        return
    }
    MainScreenContent(
        selected = selected,
        onSelect = { destination ->
            if (destination != selected) onSelectTab(destination)
        },
        uiState = uiState,
        onFamilyClick = onFamilyClick,
        onRetry = onRetry,
        onSelectFamily = onSelectFamily,
        onDismissSelector = onDismissSelector,
        onMoveFamily = onMoveFamily,
        onManageFamily = onManageFamily,
        onCreateFamily = onCreateFamily,
        onNotificationsClick = onNotificationsClick,
        onProfileClick = onProfileClick,
        onNoticeConsumed = onNoticeConsumed,
        onManagePaymentMethods = onManagePaymentMethods,
        onAddMovement = onAddMovement,
        onAddWithAi = onAddWithAi,
        movementsContent = movementsContent,
        homeDashboardContent = homeDashboardContent,
        budgetsContent = budgetsContent,
        reportsContent = reportsContent,
        assistantContent = assistantContent,
        modifier = modifier,
    )
}

/** Pantalla provisional de la gestión abierta cuando no hay contenido real (sin familia o en tests). */
@Composable
private fun ManagementPlaceholder(route: ManagementRoute, onBack: () -> Unit, modifier: Modifier = Modifier) {
    when (route) {
        PaymentMethodsRoute -> PaymentMethodsPlaceholder(onBack = onBack, modifier = modifier)
        is CategoriesRoute -> CategoriesPlaceholder(onBack = onBack, modifier = modifier)
        is MovementRoute -> MovementRoutePlaceholder(route, onBack = onBack, modifier = modifier)
        is FamilyRoute, NotificationsRoute -> FamilyRoutePlaceholder(route, onBack = onBack, modifier = modifier)
        ProfileRoute -> ProfilePlaceholder(onBack = onBack, modifier = modifier)
        AssistantRoute -> AssistantPlaceholder(onBack = onBack, modifier = modifier)
        is ProposalRoute -> ProposalRoutePlaceholder(route, onBack = onBack, modifier = modifier)
    }
}

@Composable
fun MainScreenContent(
    selected: MainDestination,
    onSelect: (MainDestination) -> Unit,
    modifier: Modifier = Modifier,
    uiState: MainUiState = MainUiState(),
    onFamilyClick: () -> Unit = {},
    onRetry: () -> Unit = {},
    onSelectFamily: (String) -> Unit = {},
    onDismissSelector: () -> Unit = {},
    onMoveFamily: (familyId: String, targetIndex: Int) -> Unit = { _, _ -> },
    onManageFamily: () -> Unit = {},
    onCreateFamily: () -> Unit = {},
    onNotificationsClick: () -> Unit = {},
    onProfileClick: () -> Unit = {},
    onNoticeConsumed: () -> Unit = {},
    onManagePaymentMethods: () -> Unit = {},
    onAddMovement: () -> Unit = {},
    onAddWithAi: () -> Unit = {},
    movementsContent: (@Composable (Modifier) -> Unit)? = null,
    homeDashboardContent: (@Composable (Modifier) -> Unit)? = null,
    budgetsContent: (@Composable (Modifier) -> Unit)? = null,
    reportsContent: (@Composable (Modifier) -> Unit)? = null,
    assistantContent: (@Composable (Modifier) -> Unit)? = null,
) {
    val content = uiState.families as? FamiliesState.Content
    val hasNoFamilies = uiState.families == FamiliesState.NoData
    // Avisos de la pantalla principal (RF-22 de la 009): se muestran una vez y se confirman.
    val snackbar = remember { SnackbarHostState() }
    val notice = uiState.notice
    val noticeText = when (notice) {
        is MainNotice.NoLongerMember ->
            if (notice.familyName.isBlank()) {
                stringResource(R.string.main_notice_no_longer_member_unnamed)
            } else {
                stringResource(R.string.main_notice_no_longer_member, notice.familyName)
            }
        is MainNotice.FamilyDeleted -> stringResource(R.string.main_notice_family_deleted, notice.familyName)
        MainNotice.AiMovementSaved -> stringResource(R.string.main_notice_ai_movement_saved)
        MainNotice.AiSuggestionDiscarded -> stringResource(R.string.ai_notice_discarded)
        MainNotice.AiSuggestionGone -> stringResource(R.string.ai_notice_gone)
        is MainNotice.ProposalBudgetsCreated -> proposalBudgetsText(notice)
        is MainNotice.ProposalMovementsMoved ->
            pluralStringResource(R.plurals.main_notice_proposal_movements_moved, notice.moved, notice.moved)
        is MainNotice.TransferSaved ->
            stringResource(R.string.main_notice_transfer_saved, notice.familyName, notice.counterpartName)
        MainNotice.TransferAlreadyRegistered -> stringResource(R.string.main_notice_transfer_already_registered)
        null -> null
    }
    // Se confirma al recibirlo y se muestra aparte: confirmarlo limpia el estado y recompone, lo que cancelaría un efecto
    // que estuviera mostrando el aviso.
    var pendingMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(notice) {
        if (noticeText != null) {
            pendingMessage = noticeText
            onNoticeConsumed()
        }
    }
    LaunchedEffect(pendingMessage) {
        val message = pendingMessage ?: return@LaunchedEffect
        snackbar.showSnackbar(message)
        pendingMessage = null
    }
    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column {
                MainHeader(
                    state = uiState,
                    onFamilyClick = onFamilyClick,
                    onRetry = onRetry,
                    onNotificationsClick = onNotificationsClick,
                    onProfileClick = onProfileClick,
                    modifier = Modifier.windowInsetsPadding(
                        WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                        ),
                    ),
                )
                if (content?.isStale == true) StaleDataBanner()
            }
        },
        bottomBar = { MainBottomBar(selected = selected, onSelect = onSelect) },
        floatingActionButton = {
            // Sin familia no hay nada que registrar (RF-24).
            // El de Inicio y Movimientos es el alta manual; el de «IA», escribir con IA (RF-01 de la 015).
            if (!hasNoFamilies && (selected == MainDestination.Home || selected == MainDestination.Movements)) {
                HomeFab(onClick = onAddMovement)
            } else if (!hasNoFamilies && selected == MainDestination.Assistant) {
                HomeFab(onClick = onAddWithAi, description = R.string.fab_ai_description)
            }
        },
    ) { innerPadding ->
        val contentModifier = Modifier.padding(innerPadding)
        // key(familyId) recrea el cuerpo al cambiar de familia para que recargue sus datos.
        key(content?.activeFamily?.id) {
            val familyName = content?.activeFamily?.name
            if (hasNoFamilies) {
                NoFamiliesContent(onCreate = onCreateFamily, onNotifications = onNotificationsClick, modifier = contentModifier)
            } else if (selected == MainDestination.Home) {
                HomeContent(
                    modifier = contentModifier,
                    onManagePaymentMethods = onManagePaymentMethods.takeIf { content != null },
                    dashboardContent = homeDashboardContent.takeIf { content != null },
                )
            } else if (selected == MainDestination.Movements && movementsContent != null) {
                movementsContent(contentModifier)
            } else if (selected == MainDestination.Budgets && budgetsContent != null) {
                budgetsContent(contentModifier)
            } else if (selected == MainDestination.Reports && reportsContent != null) {
                reportsContent(contentModifier)
            } else if (selected == MainDestination.Assistant && assistantContent != null) {
                assistantContent(contentModifier)
            } else {
                TabPlaceholder(destination = selected, modifier = contentModifier, familyName = familyName)
            }
        }
    }
    if (content != null && uiState.selectorOpen) {
        FamilySelectorSheet(
            families = content.families,
            activeFamilyId = content.activeFamily.id,
            error = uiState.selectorError,
            isReordering = uiState.isReordering,
            onSelect = onSelectFamily,
            onMove = onMoveFamily,
            onManage = onManageFamily,
            onCreate = onCreateFamily,
            onDismiss = onDismissSelector,
        )
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun MainScreenPreview() {
    FamilyFinAIAppTheme { MainScreenContent(selected = MainDestination.Home, onSelect = {}) }
}

@Composable
private fun proposalBudgetsText(notice: MainNotice.ProposalBudgetsCreated): String {
    val created = if (notice.created == 0) {
        stringResource(R.string.main_notice_proposal_budgets_none_created)
    } else {
        pluralStringResource(R.plurals.main_notice_proposal_budgets_created, notice.created, notice.created)
    }
    if (notice.skipped == 0) return created
    return created + " " + pluralStringResource(R.plurals.main_notice_proposal_budgets_skipped, notice.skipped, notice.skipped)
}
