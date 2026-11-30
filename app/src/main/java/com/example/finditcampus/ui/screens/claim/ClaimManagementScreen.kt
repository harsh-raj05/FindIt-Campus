package com.example.finditcampus.ui.screens.claim

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.finditcampus.data.model.Claim
import com.example.finditcampus.data.model.ClaimStatus
import com.example.finditcampus.data.model.Item
import com.example.finditcampus.ui.theme.FoundGreen
import com.example.finditcampus.ui.theme.FoundGreenContainer
import com.example.finditcampus.ui.theme.LostRed
import com.example.finditcampus.ui.theme.LostRedContainer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class PendingDecisionType {
    APPROVE,
    REJECT
}

private data class PendingClaimDecision(
    val claim: Claim,
    val type: PendingDecisionType
)

@Composable
fun ClaimManagementScreen(
    filterItemId: String? = null,
    onItemClick: (String) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ClaimViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.managementState.collectAsStateWithLifecycle()
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var pendingDecision by remember { mutableStateOf<PendingClaimDecision?>(null) }

    LaunchedEffect(filterItemId) {
        viewModel.loadClaims(filterItemId)
    }

    LaunchedEffect(uiState.actionSuccessMessage) {
        uiState.actionSuccessMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearActionMessages()
        }
    }

    val displayedIncoming = remember(uiState.incomingClaims, uiState.filterItemId) {
        val filterId = uiState.filterItemId
        if (filterId.isNullOrBlank()) {
            uiState.incomingClaims
        } else {
            uiState.incomingClaims.filter { it.itemId == filterId }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Claims & Verification",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            IconButton(
                onClick = { viewModel.refreshClaims() },
                enabled = !uiState.isSyncing
            ) {
                if (uiState.isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh Claims"
                    )
                }
            }
        }

        PrimaryTabRow(selectedTabIndex = selectedTabIndex) {
            Tab(
                selected = selectedTabIndex == 0,
                onClick = { selectedTabIndex = 0 },
                text = {
                    Text(
                        text = "Incoming (${displayedIncoming.size})",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            )
            Tab(
                selected = selectedTabIndex == 1,
                onClick = { selectedTabIndex = 1 },
                text = {
                    Text(
                        text = "My Claims (${uiState.mySubmittedClaims.size})",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            )
        }

        uiState.cloudSyncError?.let { syncErr ->
            Spacer(modifier = Modifier.height(10.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                )
            ) {
                Text(
                    text = "⚠️ $syncErr",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        uiState.errorMessage?.let { err ->
            Spacer(modifier = Modifier.height(10.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                )
            ) {
                Text(
                    text = "⚠️ $err",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        if (selectedTabIndex == 0 && !uiState.filterItemId.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Showing claims for selected item",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                TextButton(onClick = { viewModel.clearItemFilter() }) {
                    Text("Show All Claims")
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (uiState.isLoading) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (selectedTabIndex == 0) {
            if (displayedIncoming.isEmpty()) {
                EmptyClaimsView(
                    message = "No incoming claim requests yet.",
                    subtitle = "When someone claims one of your found items, their verification answers will appear here.",
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(displayedIncoming, key = { it.id }) { claim ->
                        IncomingClaimCard(
                            claim = claim,
                            canManage = uiState.currentUserId != null &&
                                uiState.currentUserId == claim.ownerId &&
                                uiState.currentUserId != claim.claimantId,
                            isProcessing = uiState.isProcessingAction,
                            onItemClick = { onItemClick(claim.itemId) },
                            onApproveClick = {
                                pendingDecision = PendingClaimDecision(claim, PendingDecisionType.APPROVE)
                            },
                            onRejectClick = {
                                pendingDecision = PendingClaimDecision(claim, PendingDecisionType.REJECT)
                            }
                        )
                    }
                }
            }
        } else {
            if (uiState.mySubmittedClaims.isEmpty()) {
                EmptyClaimsView(
                    message = "You haven't submitted any claims yet.",
                    subtitle = "Open any active Found item and tap \"Claim This Item\" to submit a verification request.",
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(uiState.mySubmittedClaims, key = { it.id }) { claim ->
                        MySubmittedClaimCard(
                            claim = claim,
                            item = uiState.itemsById[claim.itemId],
                            onItemClick = { onItemClick(claim.itemId) }
                        )
                    }
                }
            }
        }

        OutlinedButton(
            onClick = onBackClick,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp)
        ) {
            Text("Back")
        }
    }

    pendingDecision?.let { decision ->
        val isApprove = decision.type == PendingDecisionType.APPROVE
        AlertDialog(
            onDismissRequest = { pendingDecision = null },
            title = {
                Text(
                    text = if (isApprove) "Approve Claim Request?" else "Reject Claim Request?",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = if (isApprove) {
                        "Approving this claim for \"${decision.claim.itemTitle}\" will mark the item as Recovered, reject any other pending claims for this item, and let you coordinate physical handover with ${decision.claim.claimantEmail}."
                    } else {
                        "Reject this claim request from ${decision.claim.claimantEmail}? This action cannot be undone."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val claimId = decision.claim.id
                        pendingDecision = null
                        if (isApprove) {
                            viewModel.approveClaim(claimId)
                        } else {
                            viewModel.rejectClaim(claimId)
                        }
                    },
                    colors = if (isApprove) {
                        ButtonDefaults.buttonColors()
                    } else {
                        ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    }
                ) {
                    Text(if (isApprove) "Confirm Approve" else "Confirm Reject")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDecision = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun IncomingClaimCard(
    claim: Claim,
    canManage: Boolean,
    isProcessing: Boolean,
    onItemClick: () -> Unit,
    onApproveClick: () -> Unit,
    onRejectClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = claim.itemTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onItemClick() }
                )
                ClaimStatusBadge(status = claim.status)
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Claimant: ${claim.claimantEmail}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "Submitted: ${formatTimestamp(claim.submittedAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(10.dp))

            AnswerRow(label = "Colour", value = claim.colorAnswer)
            AnswerRow(label = "Brand / Model", value = claim.brandModelAnswer)
            AnswerRow(label = "Unique Feature", value = claim.uniqueFeatureAnswer)
            AnswerRow(label = "Additional Proof", value = claim.additionalInfoAnswer)

            if (claim.status == ClaimStatus.APPROVED) {
                Spacer(modifier = Modifier.height(10.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = FoundGreenContainer)
                ) {
                    Text(
                        text = "✓ Claim approved. Coordinate physical handover with ${claim.claimantEmail}.",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = FoundGreen,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            } else if (claim.status == ClaimStatus.PENDING && canManage) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onRejectClick,
                        enabled = !isProcessing,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Reject")
                    }
                    Button(
                        onClick = onApproveClick,
                        enabled = !isProcessing,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Approve")
                    }
                }
            }
        }
    }
}

@Composable
private fun MySubmittedClaimCard(
    claim: Claim,
    item: Item?,
    onItemClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = claim.itemTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onItemClick() }
                )
                ClaimStatusBadge(status = claim.status)
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Submitted: ${formatTimestamp(claim.submittedAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(10.dp))

            AnswerRow(label = "Colour", value = claim.colorAnswer)
            AnswerRow(label = "Brand / Model", value = claim.brandModelAnswer)
            AnswerRow(label = "Unique Feature", value = claim.uniqueFeatureAnswer)
            AnswerRow(label = "Additional Proof", value = claim.additionalInfoAnswer)

            Spacer(modifier = Modifier.height(10.dp))

            when (claim.status) {
                ClaimStatus.PENDING -> {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = Color(0xFFFFF3E0)
                        )
                    ) {
                        Text(
                            text = "⏳ Pending verification by the item finder.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFE65100),
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                ClaimStatus.APPROVED -> {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = FoundGreenContainer)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "✓ Claim Approved!",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = FoundGreen
                            )
                            val contact = item?.contactInfo?.ifBlank { null }
                            if (contact != null) {
                                Text(
                                    text = "Contact finder to arrange physical handover: $contact",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FoundGreen
                                )
                            } else {
                                Text(
                                    text = "Open item details to coordinate physical handover with the finder.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FoundGreen
                                )
                            }
                        }
                    }
                }
                ClaimStatus.REJECTED -> {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = LostRedContainer)
                    ) {
                        Text(
                            text = "This claim request was rejected by the item finder.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LostRed,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ClaimStatusBadge(status: ClaimStatus) {
    val (bg, fg) = when (status) {
        ClaimStatus.PENDING -> Color(0xFFFFF3E0) to Color(0xFFE65100)
        ClaimStatus.APPROVED -> FoundGreenContainer to FoundGreen
        ClaimStatus.REJECTED -> LostRedContainer to LostRed
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = status.displayName.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun AnswerRow(label: String, value: String) {
    Column(modifier = Modifier.padding(vertical = 2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun EmptyClaimsView(
    message: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp)
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatTimestamp(timestamp: Long): String {
    if (timestamp <= 0L) return "Unknown"
    val sdf = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
    return sdf.format(Date(timestamp))
}
