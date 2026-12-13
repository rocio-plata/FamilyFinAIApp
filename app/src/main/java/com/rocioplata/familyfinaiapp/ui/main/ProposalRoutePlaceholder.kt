package com.rocioplata.familyfinaiapp.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.ui.movements.formatMonth

/**
 * Pantalla de respaldo de las revisiones de propuestas (019): solo la barra con la flecha y el título. La usa la
 * sobrecarga sin estado de `MainScreen` cuando no recibe el contenido real y los tests de UI, como `AssistantPlaceholder`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProposalRoutePlaceholder(route: ProposalRoute, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val title = when (route) {
        is ProposalRoute.Budgets -> stringResource(R.string.ai_proposals_budgets_title, formatMonth(route.plan.month))
        is ProposalRoute.Recategorize -> stringResource(R.string.proposal_recategorize_title, route.proposal.title)
    }
    Scaffold(
        modifier = modifier.testTag("proposal_route_screen"),
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("proposal_back")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.proposal_back_description),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding))
    }
}
