package com.example.finditcampus.ui.screens.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.finditcampus.data.model.ClaimStatus
import com.example.finditcampus.data.model.ItemStatus
import com.example.finditcampus.data.model.ItemType
import com.example.finditcampus.ui.components.NetworkImage
import com.example.finditcampus.ui.screens.claim.ClaimStatusBadge
import com.example.finditcampus.ui.theme.FoundGreen
import com.example.finditcampus.ui.theme.FoundGreenContainer
import com.example.finditcampus.ui.theme.LostRed
import com.example.finditcampus.ui.theme.LostRedContainer

@Composable
fun ItemDetailScreen(
    itemId: String,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    onViewOnMapClick: ((String) -> Unit)? = null,
    onClaimClick: ((String) -> Unit)? = null,
    onManageClaimsClick: ((String) -> Unit)? = null,
    viewModel: ItemDetailViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(itemId) {
        viewModel.loadItem(itemId)
    }

    if (uiState.isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    } else {
        val item = uiState.item
        if (item == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(text = "Item not found")
            }
        } else {
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                val badgeBg = if (item.type == ItemType.LOST) LostRedContainer else FoundGreenContainer
                val badgeText = if (item.type == ItemType.LOST) LostRed else FoundGreen

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(badgeBg)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = item.type.displayName.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = badgeText,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (item.status == ItemStatus.RECOVERED) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "RECOVERED ✓",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = item.title,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Category: ${item.category.displayName}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.secondary
                )

                if (!item.imageUrl.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    NetworkImage(
                        url = item.imageUrl,
                        contentDescription = item.title,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Location",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "📍 ${item.locationName}",
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }

                    if (onViewOnMapClick != null) {
                        OutlinedButton(
                            onClick = { onViewOnMapClick(item.id) },
                            modifier = Modifier.padding(start = 8.dp)
                        ) {
                            Text("Map 🗺️")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Description",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = item.description,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Contact",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "✉️ ${item.contactInfo}",
                    style = MaterialTheme.typography.bodyLarge
                )

                Spacer(modifier = Modifier.height(24.dp))

                if (item.type == ItemType.FOUND) {
                    if (!item.isMyPost) {
                        val existingClaim = uiState.currentUserClaim
                        if (existingClaim != null) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Your Claim Request",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        ClaimStatusBadge(status = existingClaim.status)
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = when (existingClaim.status) {
                                            ClaimStatus.PENDING -> "Your verification answers have been submitted and are awaiting review by the finder."
                                            ClaimStatus.APPROVED -> "Your claim was approved! Coordinate physical handover using the contact above: ${item.contactInfo}"
                                            ClaimStatus.REJECTED -> "This claim request was not approved by the finder."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        } else if (item.status == ItemStatus.ACTIVE && !uiState.hasApprovedClaim && onClaimClick != null) {
                            Button(
                                onClick = { onClaimClick(item.id) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Claim This Item")
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        } else if (item.status == ItemStatus.RECOVERED) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                                )
                            ) {
                                Text(
                                    text = "This found item has already been claimed and returned.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    } else {
                        uiState.approvedClaimantEmail?.let { claimantEmail ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = FoundGreenContainer)
                            ) {
                                Text(
                                    text = "✓ Approved for $claimantEmail. Ready for physical handover.",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = FoundGreen,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        if (onManageClaimsClick != null) {
                            val claimLabel = if (uiState.pendingClaimsCount > 0) {
                                "Review Incoming Claims (${uiState.pendingClaimsCount} Pending)"
                            } else {
                                "Manage Claims (${uiState.totalClaimsCount})"
                            }
                            Button(
                                onClick = { onManageClaimsClick(item.id) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(claimLabel)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }

                if (item.status == ItemStatus.ACTIVE && item.isMyPost) {
                    FilledTonalButton(
                        onClick = { viewModel.markAsRecovered(item.id) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Mark as Recovered ✓")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                if (item.isMyPost) {
                    Button(
                        onClick = { viewModel.deleteItem(item.id, onBackClick) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Delete Post")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                OutlinedButton(
                    onClick = onBackClick,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Back to Items")
                }
            }
        }
    }
}
