package com.example.finditcampus.ui.screens.admin

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.finditcampus.data.model.AdminOverview
import com.example.finditcampus.data.model.AdminUser
import com.example.finditcampus.data.model.Claim
import com.example.finditcampus.data.model.ClaimStatus
import com.example.finditcampus.data.model.Item
import com.example.finditcampus.data.model.ItemStatus
import com.example.finditcampus.ui.components.EmptyStateView
import com.example.finditcampus.ui.components.FeedbackBanner
import com.example.finditcampus.ui.components.ItemStatusBadge
import com.example.finditcampus.ui.components.ItemTypeBadge
import com.example.finditcampus.ui.components.NetworkImage
import com.example.finditcampus.ui.components.StatusPill
import com.example.finditcampus.ui.components.UnifiedClaimStatusBadge
import com.example.finditcampus.ui.theme.FoundGreen
import com.example.finditcampus.ui.theme.FoundGreenContainer
import com.example.finditcampus.ui.theme.LostRed
import com.example.finditcampus.ui.theme.LostRedContainer
import com.example.finditcampus.ui.theme.RecoveredTeal
import com.example.finditcampus.ui.theme.RecoveredTealContainer
import com.example.finditcampus.ui.theme.WarningAmber
import com.example.finditcampus.ui.theme.WarningAmberContainer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private sealed interface AdminPendingAction {
    data class DeleteItem(val item: Item) : AdminPendingAction
    data class RejectClaim(val claim: Claim) : AdminPendingAction
    data class DeleteClaim(val claim: Claim) : AdminPendingAction
    data class ToggleUserDisabled(val user: AdminUser, val disable: Boolean) : AdminPendingAction
}

private data class AdminDialogCopy(
    val title: String,
    val body: String,
    val confirmLabel: String,
    val isDestructive: Boolean
)

@Composable
fun AdminDashboardScreen(
    onItemClick: (String) -> Unit,
    onUnauthorizedAccess: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AdminDashboardViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var pendingAction by remember { mutableStateOf<AdminPendingAction?>(null) }

    LaunchedEffect(uiState.isAuthorizedAdmin) {
        if (!uiState.isAuthorizedAdmin) {
            onUnauthorizedAccess()
        }
    }

    LaunchedEffect(uiState.actionMessage) {
        uiState.actionMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearActionMessage()
        }
    }

    if (!uiState.isAuthorizedAdmin) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            FeedbackBanner(
                message = "Access denied. Administrator privileges required.",
                isError = true
            )
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Campus Moderation Console",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Monitor items, claims, and student accounts",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(
                onClick = { viewModel.refreshAll() },
                enabled = !uiState.isLoading && !uiState.isActionInProgress
            ) {
                if (uiState.isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh Admin Dashboard",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        uiState.errorMessage?.let { err ->
            Spacer(modifier = Modifier.height(8.dp))
            FeedbackBanner(
                message = err,
                isError = true,
                actionLabel = "Retry",
                onActionClick = { viewModel.refreshAll() }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        PrimaryTabRow(
            selectedTabIndex = uiState.selectedSection.ordinal,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            AdminSection.entries.forEach { section ->
                Tab(
                    selected = uiState.selectedSection == section,
                    onClick = { viewModel.selectSection(section) },
                    text = {
                        Text(
                            text = section.title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (uiState.selectedSection) {
                AdminSection.OVERVIEW -> OverviewSection(
                    overview = uiState.overview,
                    isLoading = uiState.isLoading,
                    onNavigateSection = viewModel::selectSection,
                    onRefresh = viewModel::refreshAll
                )
                AdminSection.ITEMS -> ManageItemsSection(
                    items = uiState.filteredItems,
                    searchQuery = uiState.itemSearchQuery,
                    selectedFilter = uiState.itemFilter,
                    isLoading = uiState.isLoading,
                    isActionInProgress = uiState.isActionInProgress,
                    onSearchQueryChange = viewModel::onItemSearchQueryChange,
                    onFilterChange = viewModel::onItemFilterChange,
                    onViewDetails = onItemClick,
                    onRequestDelete = { item -> pendingAction = AdminPendingAction.DeleteItem(item) }
                )
                AdminSection.CLAIMS -> ManageClaimsSection(
                    claims = uiState.filteredClaims,
                    selectedFilter = uiState.claimFilter,
                    isLoading = uiState.isLoading,
                    isActionInProgress = uiState.isActionInProgress,
                    onFilterChange = viewModel::onClaimFilterChange,
                    onViewItem = onItemClick,
                    onRequestReject = { claim -> pendingAction = AdminPendingAction.RejectClaim(claim) },
                    onRequestDelete = { claim -> pendingAction = AdminPendingAction.DeleteClaim(claim) }
                )
                AdminSection.USERS -> ManageUsersSection(
                    users = uiState.filteredUsers,
                    currentAdminUid = uiState.currentAdminUid,
                    searchQuery = uiState.userSearchQuery,
                    isLoading = uiState.isLoading,
                    isActionInProgress = uiState.isActionInProgress,
                    onSearchQueryChange = viewModel::onUserSearchQueryChange,
                    onRequestToggleStatus = { user, disable ->
                        pendingAction = AdminPendingAction.ToggleUserDisabled(user, disable)
                    }
                )
            }
        }
    }

    pendingAction?.let { action ->
        AdminConfirmationDialog(
            action = action,
            onConfirm = {
                when (action) {
                    is AdminPendingAction.DeleteItem -> viewModel.deleteItem(action.item.id)
                    is AdminPendingAction.RejectClaim -> viewModel.rejectClaim(action.claim.id)
                    is AdminPendingAction.DeleteClaim -> viewModel.deleteClaim(action.claim.id)
                    is AdminPendingAction.ToggleUserDisabled ->
                        viewModel.setUserDisabled(action.user.uid, action.disable)
                }
                pendingAction = null
            },
            onDismiss = { pendingAction = null }
        )
    }
}

@Composable
private fun OverviewSection(
    overview: AdminOverview,
    isLoading: Boolean,
    onNavigateSection: (AdminSection) -> Unit,
    onRefresh: () -> Unit
) {
    if (isLoading && overview.totalUsers == 0 && overview.totalLostItems == 0 && overview.totalFoundItems == 0) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatCard(
                label = "Registered Users",
                value = overview.totalUsers.toString(),
                icon = Icons.Default.Person,
                containerColor = FoundGreenContainer,
                contentColor = FoundGreen,
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = "Pending Claims",
                value = overview.pendingClaims.toString(),
                icon = Icons.Default.Info,
                containerColor = WarningAmberContainer,
                contentColor = WarningAmber,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatCard(
                label = "Lost Items",
                value = overview.totalLostItems.toString(),
                icon = Icons.Default.Warning,
                containerColor = LostRedContainer,
                contentColor = LostRed,
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = "Found Items",
                value = overview.totalFoundItems.toString(),
                icon = Icons.Default.CheckCircle,
                containerColor = FoundGreenContainer,
                contentColor = FoundGreen,
                modifier = Modifier.weight(1f)
            )
        }

        StatCard(
            label = "Recovered Items",
            value = overview.recoveredItems.toString(),
            icon = Icons.Default.CheckCircle,
            containerColor = RecoveredTealContainer,
            contentColor = RecoveredTeal,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(2.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Quick Moderation Actions",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                FilledTonalButton(
                    onClick = { onNavigateSection(AdminSection.ITEMS) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Review & Manage Posts")
                }
                FilledTonalButton(
                    onClick = { onNavigateSection(AdminSection.CLAIMS) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Review Claim Requests (${overview.pendingClaims} Pending)")
                }
                FilledTonalButton(
                    onClick = { onNavigateSection(AdminSection.USERS) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Manage Registered Users (${overview.totalUsers})")
                }
                OutlinedButton(
                    onClick = onRefresh,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Refresh Statistics")
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun StatCard(
    label: String,
    value: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, contentColor.copy(alpha = 0.2f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = contentColor
                )
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(containerColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ManageItemsSection(
    items: List<Item>,
    searchQuery: String,
    selectedFilter: AdminItemFilter,
    isLoading: Boolean,
    isActionInProgress: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onFilterChange: (AdminItemFilter) -> Unit,
    onViewDetails: (String) -> Unit,
    onRequestDelete: (Item) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear search")
                    }
                }
            },
            label = { Text("Search title, location, contact...") },
            shape = RoundedCornerShape(14.dp),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(8.dp))

        val chipColors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.primary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            AdminItemFilter.entries.forEach { filter ->
                FilterChip(
                    selected = selectedFilter == filter,
                    onClick = { onFilterChange(filter) },
                    label = { Text(filter.label) },
                    colors = chipColors
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (isLoading && items.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (items.isEmpty()) {
            EmptyStateView(
                icon = Icons.Default.Search,
                title = "No matching items",
                subtitle = "Try clearing your search or selecting another item filter.",
                modifier = Modifier.fillMaxSize()
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(items, key = { it.id }) { item ->
                    AdminItemCard(
                        item = item,
                        isActionInProgress = isActionInProgress,
                        onViewDetails = { onViewDetails(item.id) },
                        onDeleteClick = { onRequestDelete(item) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminItemCard(
    item: Item,
    isActionInProgress: Boolean,
    onViewDetails: () -> Unit,
    onDeleteClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ItemTypeBadge(type = item.type)
                    if (item.status == ItemStatus.RECOVERED) {
                        ItemStatusBadge(status = item.status)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "${item.category.displayName} • ${item.locationName} • ${item.datePosted}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!item.imageUrl.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                NetworkImage(
                    url = item.imageUrl,
                    contentDescription = item.title,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            }

            if (item.contactInfo.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Contact: ${item.contactInfo}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onViewDetails,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("View Details")
                }
                OutlinedButton(
                    onClick = onDeleteClick,
                    enabled = !isActionInProgress,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Delete Post")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ManageClaimsSection(
    claims: List<Claim>,
    selectedFilter: AdminClaimFilter,
    isLoading: Boolean,
    isActionInProgress: Boolean,
    onFilterChange: (AdminClaimFilter) -> Unit,
    onViewItem: (String) -> Unit,
    onRequestReject: (Claim) -> Unit,
    onRequestDelete: (Claim) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        val chipColors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.primary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            AdminClaimFilter.entries.forEach { filter ->
                FilterChip(
                    selected = selectedFilter == filter,
                    onClick = { onFilterChange(filter) },
                    label = { Text(filter.label) },
                    colors = chipColors
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (isLoading && claims.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (claims.isEmpty()) {
            EmptyStateView(
                icon = Icons.Default.Info,
                title = "No claims found",
                subtitle = "There are no claim requests matching the selected status filter.",
                modifier = Modifier.fillMaxSize()
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(claims, key = { it.id }) { claim ->
                    AdminClaimCard(
                        claim = claim,
                        isActionInProgress = isActionInProgress,
                        onViewItem = { onViewItem(claim.itemId) },
                        onRejectClick = { onRequestReject(claim) },
                        onDeleteClick = { onRequestDelete(claim) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminClaimCard(
    claim: Claim,
    isActionInProgress: Boolean,
    onViewItem: () -> Unit,
    onRejectClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = claim.itemTitle.ifBlank { "Item #${claim.itemId}" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                UnifiedClaimStatusBadge(status = claim.status)
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Claimant: ${claim.claimantEmail}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "Submitted: ${dateFormat.format(Date(claim.submittedAt))}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Verification Answers",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                Text("Colour: ${claim.colorAnswer}", style = MaterialTheme.typography.bodySmall)
                Text("Brand/Model: ${claim.brandModelAnswer}", style = MaterialTheme.typography.bodySmall)
                Text("Unique Feature: ${claim.uniqueFeatureAnswer}", style = MaterialTheme.typography.bodySmall)
                Text("Additional Info: ${claim.additionalInfoAnswer}", style = MaterialTheme.typography.bodySmall)
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onViewItem,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("View Item")
                }

                if (claim.status == ClaimStatus.PENDING) {
                    OutlinedButton(
                        onClick = onRejectClick,
                        enabled = !isActionInProgress,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = LostRed),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Reject")
                    }
                }

                OutlinedButton(
                    onClick = onDeleteClick,
                    enabled = !isActionInProgress,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Remove")
                }
            }
        }
    }
}

@Composable
private fun ManageUsersSection(
    users: List<AdminUser>,
    currentAdminUid: String?,
    searchQuery: String,
    isLoading: Boolean,
    isActionInProgress: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onRequestToggleStatus: (AdminUser, Boolean) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear search")
                    }
                }
            },
            label = { Text("Search user email or UID...") },
            shape = RoundedCornerShape(14.dp),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(10.dp))

        if (isLoading && users.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (users.isEmpty()) {
            EmptyStateView(
                icon = Icons.Default.Person,
                title = "No users found",
                subtitle = "No registered accounts match your search query.",
                modifier = Modifier.fillMaxSize()
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(users, key = { it.uid }) { user ->
                    val canModify = AdminDashboardViewModel.canModifyUserAccountStatus(currentAdminUid, user)
                    AdminUserCard(
                        user = user,
                        isSelf = user.uid == currentAdminUid,
                        canModifyStatus = canModify && !isActionInProgress,
                        onToggleClick = { onRequestToggleStatus(user, !user.isDisabled) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminUserCard(
    user: AdminUser,
    isSelf: Boolean,
    canModifyStatus: Boolean,
    onToggleClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = user.email.ifBlank { user.uid },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill(
                        text = if (user.isAdmin) "ADMIN" else "STUDENT",
                        backgroundColor = if (user.isAdmin) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (user.isAdmin) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StatusPill(
                        text = if (user.isDisabled) "DISABLED" else "ACTIVE",
                        backgroundColor = if (user.isDisabled) LostRedContainer else FoundGreenContainer,
                        contentColor = if (user.isDisabled) LostRed else FoundGreen
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "UID: ${user.uid}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(10.dp))

            if (isSelf || user.isAdmin) {
                Text(
                    text = if (isSelf) "Current admin session (cannot disable yourself)" else "Administrator account (protected)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                OutlinedButton(
                    onClick = onToggleClick,
                    enabled = canModifyStatus,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = if (user.isDisabled) FoundGreen else MaterialTheme.colorScheme.error
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (user.isDisabled) "Re-enable Account" else "Disable Account")
                }
            }
        }
    }
}

@Composable
private fun AdminConfirmationDialog(
    action: AdminPendingAction,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val dialogCopy = when (action) {
        is AdminPendingAction.DeleteItem -> AdminDialogCopy(
            title = "Delete Post?",
            body = "Remove \"${action.item.title}\" and any associated claim requests? This cannot be undone.",
            confirmLabel = "Delete Post",
            isDestructive = true
        )
        is AdminPendingAction.RejectClaim -> AdminDialogCopy(
            title = "Reject Suspicious Claim?",
            body = "Mark the pending claim from ${action.claim.claimantEmail} for \"${action.claim.itemTitle}\" as Rejected?",
            confirmLabel = "Reject Claim",
            isDestructive = true
        )
        is AdminPendingAction.DeleteClaim -> AdminDialogCopy(
            title = "Remove Claim?",
            body = "Permanently delete this claim record from ${action.claim.claimantEmail}?",
            confirmLabel = "Remove Claim",
            isDestructive = true
        )
        is AdminPendingAction.ToggleUserDisabled -> {
            val actionVerb = if (action.disable) "Disable" else "Re-enable"
            val note = if (action.disable) {
                "This will immediately revoke active sessions and block ${action.user.email} from signing in."
            } else {
                "Allow ${action.user.email} to sign in and use FindIt Campus again?"
            }
            AdminDialogCopy(
                title = "$actionVerb User Account?",
                body = note,
                confirmLabel = actionVerb,
                isDestructive = action.disable
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogCopy.title, fontWeight = FontWeight.Bold) },
        text = { Text(dialogCopy.body) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = if (dialogCopy.isDestructive) {
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.buttonColors()
                }
            ) {
                Text(dialogCopy.confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
