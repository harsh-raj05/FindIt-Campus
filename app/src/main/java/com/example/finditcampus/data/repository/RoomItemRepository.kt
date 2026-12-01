package com.example.finditcampus.data.repository

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
import com.example.finditcampus.data.local.dao.ClaimDao
import com.example.finditcampus.data.local.dao.ItemDao
import com.example.finditcampus.data.local.db.AppDatabase
import com.example.finditcampus.data.local.entity.ClaimEntity
import com.example.finditcampus.data.local.entity.ItemEntity
import com.example.finditcampus.data.local.entity.toDomainModel
import com.example.finditcampus.data.local.entity.toEntity
import com.example.finditcampus.data.model.Claim
import com.example.finditcampus.data.model.ClaimStatus
import com.example.finditcampus.data.model.Item
import com.example.finditcampus.data.model.ItemStatus
import com.example.finditcampus.data.model.ItemType
import com.example.finditcampus.data.model.SyncStatus
import com.example.finditcampus.data.remote.ClaimNotificationClient
import com.example.finditcampus.data.remote.ClaimNotificationType
import com.google.android.gms.tasks.Task
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class RoomItemRepository private constructor(
    private val database: AppDatabase,
    private val itemDao: ItemDao,
    private val claimDao: ClaimDao
) : ItemRepository {

    private val firestore: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
    private val firebaseAuth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _claimsSyncError = MutableStateFlow<String?>(null)
    private val listenerLock = Any()
    private var activeListenerUid: String? = null
    private val activeListeners = mutableListOf<ListenerRegistration>()

    init {
        try {
            firebaseAuth.addAuthStateListener { auth ->
                updateRealtimeListeners(auth.currentUser?.uid)
            }
            updateRealtimeListeners(firebaseAuth.currentUser?.uid)
        } catch (e: Exception) {
            Log.w("RoomItemRepository", "Could not attach FirebaseAuth listener", e)
        }
    }

    private fun updateRealtimeListeners(uid: String?) {
        synchronized(listenerLock) {
            if (uid == activeListenerUid) return
            activeListeners.forEach { it.remove() }
            activeListeners.clear()
            activeListenerUid = uid

            if (uid.isNullOrBlank()) {
                _claimsSyncError.value = null
                return
            }

            try {
                val itemsReg = firestore.collection("items")
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) {
                            Log.w("RoomItemRepository", "Realtime items listener error", error)
                            return@addSnapshotListener
                        }
                        snapshot?.let { snap ->
                            syncScope.launch {
                                snap.documents.forEach { doc -> upsertRemoteItemDocument(doc, uid) }
                                if (!snap.metadata.isFromCache) {
                                    reconcileDeletedRemoteItems(snap.documents)
                                }
                            }
                        }
                    }

                val ownerClaimsReg = firestore.collection("claims")
                    .whereEqualTo("ownerId", uid)
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) {
                            Log.w("RoomItemRepository", "Realtime owner claims listener error", error)
                            _claimsSyncError.value = "Could not sync incoming claims: ${error.localizedMessage}"
                            return@addSnapshotListener
                        }
                        _claimsSyncError.value = null
                        snapshot?.let { snap ->
                            syncScope.launch {
                                snap.documents.forEach { doc -> upsertRemoteClaimDocument(doc) }
                                if (!snap.metadata.isFromCache) {
                                    reconcileDeletedOwnerClaims(uid, snap.documents)
                                }
                            }
                        }
                    }

                val claimantClaimsReg = firestore.collection("claims")
                    .whereEqualTo("claimantId", uid)
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) {
                            Log.w("RoomItemRepository", "Realtime claimant claims listener error", error)
                            _claimsSyncError.value = "Could not sync your claims: ${error.localizedMessage}"
                            return@addSnapshotListener
                        }
                        snapshot?.let { snap ->
                            syncScope.launch {
                                snap.documents.forEach { doc -> upsertRemoteClaimDocument(doc) }
                                if (!snap.metadata.isFromCache) {
                                    reconcileDeletedClaimantClaims(uid, snap.documents)
                                }
                            }
                        }
                    }

                activeListeners.add(itemsReg)
                activeListeners.add(ownerClaimsReg)
                activeListeners.add(claimantClaimsReg)
            } catch (e: Exception) {
                Log.w("RoomItemRepository", "Failed to start realtime Firestore listeners", e)
            }
        }
    }

    override fun getItems(): Flow<List<Item>> {
        return itemDao.getAllItems().map { list ->
            list.map { it.toDomainModel() }
        }
    }

    override fun getItemById(id: String): Flow<Item?> {
        return itemDao.getItemById(id).map { it?.toDomainModel() }
    }

    override suspend fun addItem(item: Item) = withContext(Dispatchers.IO) {
        val currentUserId = try { firebaseAuth.currentUser?.uid } catch (_: Exception) { null }
        val itemId = if (item.id.isBlank()) UUID.randomUUID().toString() else item.id
        val timestamp = System.currentTimeMillis()

        val itemToSave = item.copy(
            id = itemId,
            ownerUid = currentUserId ?: item.ownerUid,
            isMyPost = true,
            syncStatus = SyncStatus.PENDING,
            updatedAt = timestamp
        )
        val entityToSave = itemToSave.toEntity()

        // 1. Save locally in Room immediately so offline mode always works
        itemDao.insertItem(entityToSave)

        // 2. Try syncing to Firestore with a short timeout so offline devices do not hang
        if (currentUserId != null) {
            try {
                val synced = withTimeoutOrNull(4000L) {
                    firestore.collection("items")
                        .document(itemId)
                        .set(entityToSave.toFirestoreMap(currentUserId, timestamp))
                        .awaitTask()
                    true
                } ?: false

                if (synced) {
                    itemDao.updateSyncStatus(itemId, SyncStatus.SYNCED.name, timestamp)
                }
            } catch (e: Exception) {
                Log.e("RoomItemRepository", "Failed to sync new item to Firestore offline/error", e)
            }
        }
    }

    override suspend fun updateItem(item: Item) = withContext(Dispatchers.IO) {
        val timestamp = System.currentTimeMillis()
        val updatedEntity = item.copy(syncStatus = SyncStatus.PENDING, updatedAt = timestamp).toEntity()
        itemDao.updateItem(updatedEntity)

        val currentUserId = try { firebaseAuth.currentUser?.uid } catch (_: Exception) { null }
        if (currentUserId != null && (item.ownerUid == currentUserId || item.isMyPost)) {
            try {
                val owner = item.ownerUid ?: currentUserId
                val synced = withTimeoutOrNull(4000L) {
                    firestore.collection("items")
                        .document(item.id)
                        .set(updatedEntity.toFirestoreMap(owner, timestamp))
                        .awaitTask()
                    true
                } ?: false

                if (synced) {
                    itemDao.updateSyncStatus(item.id, SyncStatus.SYNCED.name, timestamp)
                }
            } catch (e: Exception) {
                Log.e("RoomItemRepository", "Failed to update item in Firestore", e)
            }
        }
    }

    override suspend fun deleteItem(itemId: String) = withContext(Dispatchers.IO) {
        val localItem = itemDao.getItemEntityByIdSync(itemId)
        itemDao.deleteItemById(itemId)
        claimDao.deleteClaimsForItem(itemId)

        val currentUserId = try { firebaseAuth.currentUser?.uid } catch (_: Exception) { null }
        if (localItem != null && currentUserId != null && (localItem.ownerUid == currentUserId || localItem.isMyPost)) {
            try {
                withTimeoutOrNull(4000L) {
                    firestore.collection("items").document(itemId).delete().awaitTask()
                }
            } catch (e: Exception) {
                Log.e("RoomItemRepository", "Failed to delete item from Firestore", e)
            }
        }
    }

    internal suspend fun deleteLocalItemAndClaims(itemId: String) = withContext(Dispatchers.IO) {
        itemDao.deleteItemById(itemId)
        claimDao.deleteClaimsForItem(itemId)
    }

    internal suspend fun markLocalClaimRejected(claimId: String) = withContext(Dispatchers.IO) {
        claimDao.updateClaimStatus(
            claimId = claimId,
            status = ClaimStatus.REJECTED.name,
            updatedAt = System.currentTimeMillis(),
            syncStatus = SyncStatus.SYNCED.name
        )
    }

    internal suspend fun deleteLocalClaim(claimId: String) = withContext(Dispatchers.IO) {
        claimDao.deleteClaimById(claimId)
    }

    override suspend fun updateItemStatus(itemId: String, status: ItemStatus) = withContext(Dispatchers.IO) {
        val timestamp = System.currentTimeMillis()
        itemDao.updateItemStatusWithSync(itemId, status.name, timestamp, SyncStatus.PENDING.name)

        val currentUserId = try { firebaseAuth.currentUser?.uid } catch (_: Exception) { null }
        if (currentUserId != null) {
            try {
                val synced = withTimeoutOrNull(4000L) {
                    firestore.collection("items")
                        .document(itemId)
                        .update("status", status.name, "updatedAt", timestamp)
                        .awaitTask()
                    true
                } ?: false

                if (synced) {
                    itemDao.updateSyncStatus(itemId, SyncStatus.SYNCED.name, timestamp)
                }
            } catch (e: Exception) {
                Log.e("RoomItemRepository", "Failed to update item status in Firestore", e)
            }
        }
    }

    override fun searchItems(query: String, filterType: ItemType?): Flow<List<Item>> {
        return itemDao.searchItems(query).map { list ->
            list.map { it.toDomainModel() }
                .filter { item -> filterType == null || item.type == filterType }
        }
    }

    override suspend fun syncWithCloud() = withContext(Dispatchers.IO) {
        val currentUserId = try { firebaseAuth.currentUser?.uid } catch (_: Exception) { null } ?: return@withContext

        // Step 1: Upload pending local items to Firestore
        try {
            val pendingEntities = itemDao.getPendingItems()
            for (entity in pendingEntities) {
                val owner = entity.ownerUid ?: currentUserId
                val synced = withTimeoutOrNull(5000L) {
                    firestore.collection("items")
                        .document(entity.id)
                        .set(entity.toFirestoreMap(owner, entity.updatedAt))
                        .awaitTask()
                    true
                } ?: false

                if (synced) {
                    itemDao.updateSyncStatus(entity.id, SyncStatus.SYNCED.name, entity.updatedAt)
                }
            }
        } catch (e: Exception) {
            Log.e("RoomItemRepository", "Error uploading pending items to Firestore", e)
        }

        // Step 2: Fetch cloud items posted by all users from Firestore
        try {
            val snapshot = withTimeoutOrNull(8000L) {
                firestore.collection("items").get().awaitTask()
            }
            snapshot?.let { snap ->
                snap.documents.forEach { doc ->
                    upsertRemoteItemDocument(doc, currentUserId)
                }
                if (!snap.metadata.isFromCache) {
                    reconcileDeletedRemoteItems(snap.documents)
                }
            }
        } catch (e: Exception) {
            Log.e("RoomItemRepository", "Error fetching cloud items from Firestore", e)
        }

        // Step 3: Sync claims belonging to current user (as owner or claimant)
        syncClaimsWithCloud(currentUserId)
    }

    private suspend fun reconcileDeletedRemoteItems(docs: List<DocumentSnapshot>) {
        try {
            val cloudIds = docs.map { it.getString("id") ?: it.id }.toSet()
            val localSyncedIds = itemDao.getSyncedOwnedItemIds()
            localSyncedIds.filter { it !in cloudIds }.forEach { removedId ->
                itemDao.deleteItemById(removedId)
                claimDao.deleteClaimsForItem(removedId)
            }
        } catch (e: Exception) {
            Log.w("RoomItemRepository", "Failed reconciling removed cloud items", e)
        }
    }

    private suspend fun reconcileDeletedOwnerClaims(ownerId: String, docs: List<DocumentSnapshot>) {
        try {
            val cloudIds = docs.map { it.getString("id") ?: it.id }.toSet()
            claimDao.getSyncedClaimIdsForOwner(ownerId)
                .filter { it !in cloudIds }
                .forEach { claimDao.deleteClaimById(it) }
        } catch (e: Exception) {
            Log.w("RoomItemRepository", "Failed reconciling removed owner claims", e)
        }
    }

    private suspend fun reconcileDeletedClaimantClaims(claimantId: String, docs: List<DocumentSnapshot>) {
        try {
            val cloudIds = docs.map { it.getString("id") ?: it.id }.toSet()
            claimDao.getSyncedClaimIdsForClaimant(claimantId)
                .filter { it !in cloudIds }
                .forEach { claimDao.deleteClaimById(it) }
        } catch (e: Exception) {
            Log.w("RoomItemRepository", "Failed reconciling removed claimant claims", e)
        }
    }

    private suspend fun upsertRemoteItemDocument(doc: DocumentSnapshot, currentUserId: String) {
        try {
            val docId = doc.getString("id") ?: doc.id
            val cloudUpdatedAt = doc.getLong("updatedAt") ?: 0L
            val cloudOwnerUid = doc.getString("ownerUid")

            val existingLocal = itemDao.getItemEntityByIdSync(docId)

            // Conflict Resolution Strategy:
            // Do not overwrite newer local pending changes with older cloud data
            if (existingLocal != null && existingLocal.syncStatus == SyncStatus.PENDING.name && existingLocal.updatedAt > cloudUpdatedAt) {
                return
            }

            val cloudEntity = ItemEntity(
                id = docId,
                title = doc.getString("title") ?: "",
                description = doc.getString("description") ?: "",
                category = doc.getString("category") ?: "OTHER",
                type = doc.getString("type") ?: "LOST",
                locationName = doc.getString("locationName") ?: "",
                date = doc.getString("date") ?: "",
                status = doc.getString("status") ?: "ACTIVE",
                contactInfo = doc.getString("contactInfo") ?: "",
                isMyPost = (cloudOwnerUid != null && cloudOwnerUid == currentUserId),
                imageUrl = doc.getString("imageUrl"),
                latitude = doc.getDouble("latitude"),
                longitude = doc.getDouble("longitude"),
                ownerUid = cloudOwnerUid,
                syncStatus = SyncStatus.SYNCED.name,
                updatedAt = cloudUpdatedAt
            )

            itemDao.insertItem(cloudEntity)
        } catch (docErr: Exception) {
            Log.e("RoomItemRepository", "Error parsing Firestore item document", docErr)
        }
    }

    override fun getClaimsForItem(itemId: String): Flow<List<Claim>> {
        return claimDao.getClaimsForItem(itemId).map { list ->
            list.map { it.toDomainModel() }
        }
    }

    override fun getIncomingClaimsForOwner(ownerId: String): Flow<List<Claim>> {
        return claimDao.getClaimsForOwner(ownerId).map { list ->
            list.map { it.toDomainModel() }
        }
    }

    override fun getClaimsByClaimant(claimantId: String): Flow<List<Claim>> {
        return claimDao.getClaimsByClaimant(claimantId).map { list ->
            list.map { it.toDomainModel() }
        }
    }

    override fun getUserClaimForItem(itemId: String, claimantId: String): Flow<Claim?> {
        return claimDao.getClaimByItemAndClaimant(itemId, claimantId).map { it?.toDomainModel() }
    }

    override fun getClaimsSyncError(): Flow<String?> = _claimsSyncError.asStateFlow()

    override suspend fun submitClaim(
        itemId: String,
        colorAnswer: String,
        brandModelAnswer: String,
        uniqueFeatureAnswer: String,
        additionalInfoAnswer: String
    ): Result<Claim> = withContext(Dispatchers.IO) {
        val currentUser = try { firebaseAuth.currentUser } catch (_: Exception) { null }
            ?: return@withContext Result.failure(Exception("You must be signed in to submit a claim."))

        val trimmedColor = colorAnswer.trim()
        val trimmedBrand = brandModelAnswer.trim()
        val trimmedFeature = uniqueFeatureAnswer.trim()
        val trimmedAdditional = additionalInfoAnswer.trim()

        if (trimmedColor.isBlank() || trimmedBrand.isBlank() || trimmedFeature.isBlank() || trimmedAdditional.isBlank()) {
            return@withContext Result.failure(Exception("Please answer all verification questions."))
        }

        val item = itemDao.getItemEntityByIdSync(itemId)
            ?: return@withContext Result.failure(Exception("Item could not be found."))

        if (item.type != ItemType.FOUND.name) {
            return@withContext Result.failure(Exception("Only found items can be claimed."))
        }

        if (item.status != ItemStatus.ACTIVE.name) {
            return@withContext Result.failure(Exception("This item has already been returned or claimed."))
        }

        val isOwner = item.ownerUid == currentUser.uid || (item.ownerUid.isNullOrBlank() && item.isMyPost)
        if (isOwner) {
            return@withContext Result.failure(Exception("You cannot claim an item that you posted."))
        }

        val existingClaim = claimDao.getClaimByItemAndClaimantSync(itemId, currentUser.uid)
        if (existingClaim != null) {
            return@withContext Result.failure(Exception("You have already submitted a claim for this item."))
        }

        val approvedClaim = claimDao.getApprovedClaimForItemSync(itemId)
        if (approvedClaim != null) {
            return@withContext Result.failure(Exception("A claim has already been approved for this item."))
        }

        val now = System.currentTimeMillis()
        val claim = Claim(
            id = UUID.randomUUID().toString(),
            itemId = item.id,
            itemTitle = item.title,
            claimantId = currentUser.uid,
            claimantEmail = currentUser.email ?: "Campus Student",
            ownerId = item.ownerUid ?: "campus_admin",
            colorAnswer = trimmedColor,
            brandModelAnswer = trimmedBrand,
            uniqueFeatureAnswer = trimmedFeature,
            additionalInfoAnswer = trimmedAdditional,
            status = ClaimStatus.PENDING,
            submittedAt = now,
            syncStatus = SyncStatus.PENDING,
            updatedAt = now
        )
        val claimEntity = claim.toEntity()
        claimDao.insertClaim(claimEntity)

        try {
            val synced = withTimeoutOrNull(10_000L) {
                firestore.collection("claims")
                    .document(claimEntity.id)
                    .set(claimEntity.toFirestoreMap())
                    .awaitTask()
                true
            } ?: false

            if (synced) {
                _claimsSyncError.value = null
                claimDao.updateSyncStatus(claimEntity.id, SyncStatus.SYNCED.name, now)
                triggerClaimNotificationAsync(claimEntity.id, ClaimNotificationType.NEW_CLAIM)
            }
        } catch (e: Exception) {
            Log.e("RoomItemRepository", "Failed to sync new claim to Firestore", e)
            _claimsSyncError.value = "Failed to sync claim to cloud: ${e.localizedMessage}"
        }

        Result.success(claim)
    }

    override suspend fun approveClaim(claimId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val currentUserId = try { firebaseAuth.currentUser?.uid } catch (_: Exception) { null }
            ?: return@withContext Result.failure(Exception("You must be signed in to approve claims."))

        val claim = claimDao.getClaimByIdSync(claimId)
            ?: return@withContext Result.failure(Exception("Claim request not found."))

        if (claim.status != ClaimStatus.PENDING.name) {
            return@withContext Result.failure(Exception("Only pending claims can be approved."))
        }

        if (claim.claimantId == currentUserId) {
            return@withContext Result.failure(Exception("You cannot approve your own claim."))
        }

        val item = itemDao.getItemEntityByIdSync(claim.itemId)
            ?: return@withContext Result.failure(Exception("Associated item not found."))

        val isOwner = item.ownerUid == currentUserId || (item.ownerUid.isNullOrBlank() && item.isMyPost)
        if (!isOwner) {
            return@withContext Result.failure(Exception("Only the item owner can approve this claim."))
        }

        if (item.status != ItemStatus.ACTIVE.name) {
            return@withContext Result.failure(Exception("This item is already marked as recovered."))
        }

        val alreadyApproved = claimDao.getApprovedClaimForItemSync(claim.itemId)
        if (alreadyApproved != null) {
            return@withContext Result.failure(Exception("Another claim has already been approved for this item."))
        }

        val now = System.currentTimeMillis()
        val otherPendingClaims = claimDao.getPendingClaimsForItemSync(claim.itemId)
            .filter { it.id != claimId }

        database.withTransaction {
            claimDao.updateClaimStatus(claimId, ClaimStatus.APPROVED.name, now, SyncStatus.PENDING.name)
            claimDao.rejectOtherPendingClaims(claim.itemId, claimId, now, SyncStatus.PENDING.name)
            itemDao.updateItemStatusWithSync(claim.itemId, ItemStatus.RECOVERED.name, now, SyncStatus.PENDING.name)
        }

        // Best-effort Firestore sync for approved claim, rejected competing claims, and item status
        try {
            val synced = withTimeoutOrNull(10_000L) {
                firestore.collection("claims")
                    .document(claimId)
                    .update("status", ClaimStatus.APPROVED.name, "updatedAt", now)
                    .awaitTask()

                for (other in otherPendingClaims) {
                    firestore.collection("claims")
                        .document(other.id)
                        .update("status", ClaimStatus.REJECTED.name, "updatedAt", now)
                        .awaitTask()
                }

                firestore.collection("items")
                    .document(claim.itemId)
                    .update("status", ItemStatus.RECOVERED.name, "updatedAt", now)
                    .awaitTask()
                true
            } ?: false

            if (synced) {
                claimDao.updateSyncStatus(claimId, SyncStatus.SYNCED.name, now)
                otherPendingClaims.forEach { other ->
                    claimDao.updateSyncStatus(other.id, SyncStatus.SYNCED.name, now)
                }
                itemDao.updateSyncStatus(claim.itemId, SyncStatus.SYNCED.name, now)
                triggerClaimNotificationAsync(claimId, ClaimNotificationType.CLAIM_APPROVED)
            }
        } catch (e: Exception) {
            Log.e("RoomItemRepository", "Failed to sync claim approval to Firestore", e)
        }

        Result.success(Unit)
    }

    override suspend fun rejectClaim(claimId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val currentUserId = try { firebaseAuth.currentUser?.uid } catch (_: Exception) { null }
            ?: return@withContext Result.failure(Exception("You must be signed in to reject claims."))

        val claim = claimDao.getClaimByIdSync(claimId)
            ?: return@withContext Result.failure(Exception("Claim request not found."))

        if (claim.status != ClaimStatus.PENDING.name) {
            return@withContext Result.failure(Exception("Only pending claims can be rejected."))
        }

        if (claim.claimantId == currentUserId) {
            return@withContext Result.failure(Exception("You cannot reject your own claim."))
        }

        val item = itemDao.getItemEntityByIdSync(claim.itemId)
            ?: return@withContext Result.failure(Exception("Associated item not found."))

        val isOwner = item.ownerUid == currentUserId || (item.ownerUid.isNullOrBlank() && item.isMyPost)
        if (!isOwner) {
            return@withContext Result.failure(Exception("Only the item owner can reject this claim."))
        }

        val now = System.currentTimeMillis()
        claimDao.updateClaimStatus(claimId, ClaimStatus.REJECTED.name, now, SyncStatus.PENDING.name)

        try {
            val synced = withTimeoutOrNull(10_000L) {
                firestore.collection("claims")
                    .document(claimId)
                    .update("status", ClaimStatus.REJECTED.name, "updatedAt", now)
                    .awaitTask()
                true
            } ?: false

            if (synced) {
                claimDao.updateSyncStatus(claimId, SyncStatus.SYNCED.name, now)
                triggerClaimNotificationAsync(claimId, ClaimNotificationType.CLAIM_REJECTED)
            }
        } catch (e: Exception) {
            Log.e("RoomItemRepository", "Failed to sync claim rejection to Firestore", e)
        }

        Result.success(Unit)
    }

    private suspend fun syncClaimsWithCloud(currentUserId: String) {
        try {
            val pendingClaims = claimDao.getPendingSyncClaims()
            for (entity in pendingClaims) {
                val synced = withTimeoutOrNull(8000L) {
                    firestore.collection("claims")
                        .document(entity.id)
                        .set(entity.toFirestoreMap())
                        .awaitTask()
                    true
                } ?: false
                if (synced) {
                    claimDao.updateSyncStatus(entity.id, SyncStatus.SYNCED.name, entity.updatedAt)
                    if (entity.status == ClaimStatus.PENDING.name) {
                        triggerClaimNotificationAsync(entity.id, ClaimNotificationType.NEW_CLAIM)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("RoomItemRepository", "Error uploading pending claims to Firestore", e)
            _claimsSyncError.value = "Error syncing claims to cloud: ${e.localizedMessage}"
        }

        val scopedQueries = listOf("ownerId", "claimantId")
        for (field in scopedQueries) {
            try {
                val snapshot = withTimeoutOrNull(8000L) {
                    firestore.collection("claims")
                        .whereEqualTo(field, currentUserId)
                        .get()
                        .awaitTask()
                }
                if (snapshot != null) {
                    _claimsSyncError.value = null
                    snapshot.documents.forEach { doc ->
                        upsertRemoteClaimDocument(doc)
                    }
                    if (!snapshot.metadata.isFromCache) {
                        if (field == "ownerId") {
                            reconcileDeletedOwnerClaims(currentUserId, snapshot.documents)
                        } else {
                            reconcileDeletedClaimantClaims(currentUserId, snapshot.documents)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("RoomItemRepository", "Error fetching claims for $field from Firestore", e)
                _claimsSyncError.value = "Could not fetch claims from cloud: ${e.localizedMessage}"
            }
        }
    }

    private suspend fun upsertRemoteClaimDocument(doc: DocumentSnapshot) {
        try {
            val docId = doc.getString("id") ?: doc.id
            val cloudUpdatedAt = doc.getLong("updatedAt") ?: 0L
            val existingLocal = claimDao.getClaimByIdSync(docId)
            if (existingLocal != null && existingLocal.syncStatus == SyncStatus.PENDING.name && existingLocal.updatedAt > cloudUpdatedAt) {
                return
            }

            val cloudClaim = ClaimEntity(
                id = docId,
                itemId = doc.getString("itemId") ?: return,
                itemTitle = doc.getString("itemTitle") ?: "",
                claimantId = doc.getString("claimantId") ?: return,
                claimantEmail = doc.getString("claimantEmail") ?: "",
                ownerId = doc.getString("ownerId") ?: return,
                colorAnswer = doc.getString("colorAnswer") ?: "",
                brandModelAnswer = doc.getString("brandModelAnswer") ?: "",
                uniqueFeatureAnswer = doc.getString("uniqueFeatureAnswer") ?: "",
                additionalInfoAnswer = doc.getString("additionalInfoAnswer") ?: "",
                status = doc.getString("status") ?: ClaimStatus.PENDING.name,
                submittedAt = doc.getLong("submittedAt") ?: cloudUpdatedAt,
                syncStatus = SyncStatus.SYNCED.name,
                updatedAt = cloudUpdatedAt
            )
            claimDao.insertClaim(cloudClaim)
        } catch (docErr: Exception) {
            Log.e("RoomItemRepository", "Error parsing Firestore claim document", docErr)
        }
    }

    private fun triggerClaimNotificationAsync(claimId: String, type: ClaimNotificationType) {
        val currentUser = try { firebaseAuth.currentUser } catch (_: Exception) { null } ?: return
        syncScope.launch {
            try {
                val tokenResult = withTimeoutOrNull(4000L) {
                    currentUser.getIdToken(false).awaitTask()
                }
                val idToken = tokenResult?.token?.takeIf { it.isNotBlank() } ?: return@launch
                ClaimNotificationClient.notifyClaimEvent(claimId, type, idToken)
            } catch (e: Exception) {
                Log.w("RoomItemRepository", "Claim notification failed without affecting claim state", e)
            }
        }
    }

    private fun ClaimEntity.toFirestoreMap(): HashMap<String, Any?> {
        return hashMapOf(
            "id" to id,
            "itemId" to itemId,
            "itemTitle" to itemTitle,
            "claimantId" to claimantId,
            "claimantEmail" to claimantEmail,
            "ownerId" to ownerId,
            "colorAnswer" to colorAnswer,
            "brandModelAnswer" to brandModelAnswer,
            "uniqueFeatureAnswer" to uniqueFeatureAnswer,
            "additionalInfoAnswer" to additionalInfoAnswer,
            "status" to status,
            "submittedAt" to submittedAt,
            "updatedAt" to updatedAt
        )
    }

    private fun ItemEntity.toFirestoreMap(owner: String, timestamp: Long): HashMap<String, Any?> {
        return hashMapOf(
            "id" to id,
            "title" to title,
            "description" to description,
            "category" to category,
            "type" to type,
            "locationName" to locationName,
            "date" to date,
            "status" to status,
            "contactInfo" to contactInfo,
            "imageUrl" to imageUrl,
            "latitude" to latitude,
            "longitude" to longitude,
            "ownerUid" to owner,
            "updatedAt" to timestamp
        )
    }

    companion object {
        @Volatile
        private var INSTANCE: RoomItemRepository? = null

        fun getInstance(context: Context): RoomItemRepository {
            return INSTANCE ?: synchronized(this) {
                val db = AppDatabase.getDatabase(context.applicationContext)
                INSTANCE ?: RoomItemRepository(db, db.itemDao(), db.claimDao()).also { INSTANCE = it }
            }
        }
    }
}

private suspend fun <T> Task<T>.awaitTask(): T? = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener { task ->
        if (continuation.isActive) {
            if (task.isSuccessful) {
                continuation.resume(task.result)
            } else {
                continuation.resumeWithException(task.exception ?: Exception("Firestore task failed"))
            }
        }
    }
}
