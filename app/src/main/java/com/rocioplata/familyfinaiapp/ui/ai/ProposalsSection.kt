package com.rocioplata.familyfinaiapp.ui.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.domain.proposals.Proposal
import com.rocioplata.familyfinaiapp.ui.movements.formatMonth
import com.rocioplata.familyfinaiapp.ui.movements.formatted

/** Acciones de las tarjetas de «Propuestas» (019). */
data class ProposalsActions(
    val onRegisterRecurring: (Proposal.MissingRecurring) -> Unit = {},
    val onRegisterTransfer: (Proposal.MissingTransfer) -> Unit = {},
    val onReviewBudgets: (Proposal.BudgetPlan) -> Unit = {},
    val onReviewRecategorize: (Proposal.Recategorize) -> Unit = {},
    val onDismiss: (key: String) -> Unit = {},
)

/**
 * «Propuestas» dentro de la lista de la pestaña «IA» (RF-01 a RF-04 de la 019): una tarjeta por propuesta, con la frase
 * que explica qué se detectó, su acción principal y «Descartar».
 */
internal fun LazyListScope.proposalsSection(state: ProposalsUiState, actions: ProposalsActions) {
    item(key = "proposals_title") {
        Text(
            text = stringResource(R.string.ai_proposals_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics { heading() },
        )
    }
    when (state) {
        ProposalsUiState.Loading -> item(key = "proposals_loading") {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).testTag("ai_proposals_loading"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Text(stringResource(R.string.ai_proposals_loading), style = MaterialTheme.typography.bodyMedium)
            }
        }
        ProposalsUiState.Unavailable -> item(key = "proposals_unavailable") {
            Message(R.string.ai_proposals_unavailable, "ai_proposals_unavailable")
        }
        is ProposalsUiState.Empty -> {
            if (state.isStale) item(key = "proposals_stale") { Message(R.string.header_stale_data_banner, "ai_proposals_stale") }
            item(key = "proposals_empty") { Message(R.string.ai_proposals_empty, "ai_proposals_empty") }
        }
        is ProposalsUiState.Content -> {
            if (state.isStale) item(key = "proposals_stale") { Message(R.string.header_stale_data_banner, "ai_proposals_stale") }
            items(state.items, key = { "proposal_${it.key}" }) { proposal -> ProposalCard(proposal, actions) }
        }
    }
}

@Composable
private fun ProposalCard(proposal: Proposal, actions: ProposalsActions) {
    val (title, detail) = texts(proposal)
    val primary = when (proposal) {
        is Proposal.MissingRecurring -> stringResource(R.string.ai_proposals_register) to { actions.onRegisterRecurring(proposal) }
        is Proposal.MissingTransfer -> stringResource(R.string.ai_proposals_register) to { actions.onRegisterTransfer(proposal) }
        is Proposal.BudgetPlan -> stringResource(R.string.ai_proposals_review_budgets) to { actions.onReviewBudgets(proposal) }
        is Proposal.Recategorize -> stringResource(R.string.ai_proposals_move) to { actions.onReviewRecategorize(proposal) }
    }
    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("ai_proposal_${proposal.key}"),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // La frase se lee como una unidad; los botones, a continuación, con su propio texto.
            Column(modifier = Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextButton(
                    onClick = { actions.onDismiss(proposal.key) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("ai_proposal_dismiss"),
                ) { Text(stringResource(R.string.ai_proposals_dismiss)) }
                FilledTonalButton(
                    onClick = primary.second,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("ai_proposal_action"),
                ) { Text(primary.first) }
            }
        }
    }
}

@Composable
private fun texts(proposal: Proposal): Pair<String, String> = when (proposal) {
    is Proposal.MissingRecurring -> stringResource(R.string.ai_proposals_recurring_title, proposal.title) to
        stringResource(
            R.string.ai_proposals_recurring_detail,
            proposal.usualDay,
            proposal.lastAmount.formatted(),
            proposal.category.name,
        )
    is Proposal.MissingTransfer -> stringResource(R.string.ai_proposals_transfer_title, proposal.title) to
        stringResource(
            R.string.ai_proposals_transfer_detail,
            proposal.usualDay,
            proposal.lastAmount.formatted(),
            proposal.counterpartFamilyName,
        )
    is Proposal.BudgetPlan -> stringResource(R.string.ai_proposals_budgets_title, formatMonth(proposal.month)) to
        pluralStringResource(R.plurals.ai_proposals_budgets_detail, proposal.items.size, proposal.items.size)
    is Proposal.Recategorize -> stringResource(R.string.ai_proposals_recategorize_title, proposal.title) to
        pluralStringResource(
            R.plurals.ai_proposals_recategorize_detail,
            proposal.movements.size,
            proposal.movements.size,
            proposal.target.name,
            proposal.habitualCount,
        )
}

@Composable
private fun Message(res: Int, tag: String) = Text(
    text = stringResource(res),
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).testTag(tag),
)
