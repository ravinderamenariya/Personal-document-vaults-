package com.example.data

import android.net.Uri
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class VaultRepository(
    private val db: FirebaseFirestore,
    private val dao: VaultDocumentDao,
    val fileStore: DocumentFileStore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing the vault.")
        check(uid == expectedUserId) { "Signed-in account changed; refusing cross-user operation." }
        return uid
    }

    private fun documentsCollection(userId: String) =
        db.collection("users").document(userId).collection("documents")

    private fun profileDocument(userId: String) =
        db.collection("users").document(userId)

    fun observeLocalDocuments(userId: String): Flow<List<VaultDocument>> =
        dao.observeDocuments(userId).map { list -> list.map { it.toDomain() } }

    fun observeRemoteDocuments(userId: String): Flow<List<VaultDocument>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/documents"
        emitAll(
            documentsCollection(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreVaultDocument::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).map { it.toDomain() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid"
        emitAll(
            profileDocument(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun mergeRemoteSnapshotIntoRoom(userId: String, remoteDocs: List<VaultDocument>) {
        val localRows = dao.getAllForUser(userId)
        val localById = localRows.associateBy { it.id }
        val remoteIds = remoteDocs.map { it.id }.toSet()

        val toUpsert = remoteDocs.mapNotNull { remote ->
            val existingLocal = localById[remote.id]
            // Preserve pending local mutations until sync completes.
            if (existingLocal != null && existingLocal.syncState != SyncState.SYNCED.name) {
                null
            } else {
                // Keep device-local file path if this device owns the cached copy.
                val preservedLocalPath = existingLocal?.localFilePath?.takeIf { it.isNotBlank() }
                    ?: remote.localFilePath
                remote.copy(
                    localFilePath = preservedLocalPath,
                    syncState = SyncState.SYNCED,
                    lastError = null,
                    hasRemoteRecord = true,
                ).toEntity()
            }
        }

        if (toUpsert.isNotEmpty()) {
            dao.upsertAll(toUpsert)
        }

        // Remove synced records that were deleted remotely on another device.
        for (local in localRows) {
            if (local.syncState == SyncState.SYNCED.name &&
                local.hasRemoteRecord &&
                local.id !in remoteIds
            ) {
                fileStore.deleteLocalCopy(local.localFilePath)
                dao.deleteById(userId, local.id)
            }
        }
    }

    suspend fun importFileForDraft(uri: Uri): Result<ImportedFileInfo> {
        val docId = generateSafeDocId()
        return fileStore.importFromSafUri(uri, docId)
    }

    suspend fun createDocument(userId: String, draft: VaultDraft): Result<VaultDocument> {
        val docId = draft.id?.takeIf { SAFE_ID_REGEX.matches(it) } ?: generateSafeDocId()
        val cleanTitle = draft.title.trim().take(120)
        if (cleanTitle.isEmpty()) {
            return Result.failure(IllegalArgumentException("Title is required."))
        }
        val now = System.currentTimeMillis()
        val parsedTags = parseTags(draft.tagsInput)
        val localDoc = VaultDocument(
            id = docId,
            userId = userId,
            title = cleanTitle,
            category = draft.category,
            fileName = draft.fileName.trim().ifBlank { "document" }.take(200),
            mimeType = draft.mimeType.trim().ifBlank { "application/octet-stream" }.take(120),
            fileSizeBytes = draft.fileSizeBytes.coerceIn(0L, MAX_FILE_SIZE_BYTES),
            localFilePath = draft.localFilePath?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
            sourceUri = draft.sourceUri?.trim()?.takeIf { it.isNotEmpty() }?.take(600),
            issuer = draft.issuer.trim().takeIf { it.isNotEmpty() }?.take(120),
            notes = draft.notes.trim().takeIf { it.isNotEmpty() }?.take(1000),
            tags = parsedTags,
            pinned = draft.pinned,
            credentialStatus = draft.credentialStatus,
            issuedDate = draft.issuedDate.trim().takeIf { it.isNotEmpty() }?.take(32),
            expiryDate = draft.expiryDate.trim().takeIf { it.isNotEmpty() }?.take(32),
            syncState = SyncState.PENDING_UPLOAD,
            lastError = null,
            createdAtMillis = now,
            updatedAtMillis = now,
            hasRemoteRecord = false,
        )

        // Save to Room immediately for instant offline-first responsiveness.
        dao.upsert(localDoc.toEntity())

        val syncResult = pushCreateToFirestore(localDoc)
        return if (syncResult.isSuccess) {
            Result.success(localDoc.copy(syncState = SyncState.SYNCED, hasRemoteRecord = true))
        } else {
            // Kept safely in Room as PENDING_UPLOAD so user never loses work.
            Result.success(localDoc.copy(syncState = SyncState.ERROR, lastError = syncResult.exceptionOrNull()?.message))
        }
    }

    suspend fun updateDocument(userId: String, existing: VaultDocument, draft: VaultDraft): Result<Unit> {
        val cleanTitle = draft.title.trim().take(120)
        if (cleanTitle.isEmpty()) {
            return Result.failure(IllegalArgumentException("Title is required."))
        }
        val now = System.currentTimeMillis()
        val updatedLocal = existing.copy(
            title = cleanTitle,
            category = draft.category,
            fileName = draft.fileName.trim().ifBlank { existing.fileName }.take(200),
            mimeType = draft.mimeType.trim().ifBlank { existing.mimeType }.take(120),
            fileSizeBytes = draft.fileSizeBytes.coerceIn(0L, MAX_FILE_SIZE_BYTES),
            localFilePath = draft.localFilePath?.trim()?.takeIf { it.isNotEmpty() }?.take(500) ?: existing.localFilePath,
            sourceUri = draft.sourceUri?.trim()?.takeIf { it.isNotEmpty() }?.take(600) ?: existing.sourceUri,
            issuer = draft.issuer.trim().takeIf { it.isNotEmpty() }?.take(120),
            notes = draft.notes.trim().takeIf { it.isNotEmpty() }?.take(1000),
            tags = parseTags(draft.tagsInput),
            pinned = draft.pinned,
            credentialStatus = draft.credentialStatus,
            issuedDate = draft.issuedDate.trim().takeIf { it.isNotEmpty() }?.take(32),
            expiryDate = draft.expiryDate.trim().takeIf { it.isNotEmpty() }?.take(32),
            syncState = SyncState.PENDING_UPLOAD,
            lastError = null,
            updatedAtMillis = now,
        )

        dao.upsert(updatedLocal.toEntity())
        return if (existing.hasRemoteRecord) {
            pushUpdateToFirestore(updatedLocal)
        } else {
            pushCreateToFirestore(updatedLocal)
        }
    }

    suspend fun togglePin(userId: String, doc: VaultDocument): Result<Unit> {
        val newPinned = !doc.pinned
        val now = System.currentTimeMillis()
        val updatedLocal = doc.copy(
            pinned = newPinned,
            syncState = SyncState.PENDING_UPLOAD,
            lastError = null,
            updatedAtMillis = now,
        )
        dao.upsert(updatedLocal.toEntity())

        if (!doc.hasRemoteRecord) {
            return pushCreateToFirestore(updatedLocal)
        }

        val path = "users/$userId/documents/${doc.id}"
        return try {
            val uid = requireUserId(userId)
            documentsCollection(uid).document(doc.id)
                .update(
                    mapOf(
                        "pinned" to newPinned,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            dao.upsert(updatedLocal.copy(syncState = SyncState.SYNCED, lastError = null).toEntity())
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            dao.upsert(updatedLocal.copy(syncState = SyncState.ERROR, lastError = e.localizedMessage).toEntity())
            Result.failure(e)
        }
    }

    suspend fun updateCredentialStatus(
        userId: String,
        doc: VaultDocument,
        status: CredentialStatus,
    ): Result<Unit> {
        val now = System.currentTimeMillis()
        val updatedLocal = doc.copy(
            credentialStatus = status,
            syncState = SyncState.PENDING_UPLOAD,
            lastError = null,
            updatedAtMillis = now,
        )
        dao.upsert(updatedLocal.toEntity())

        if (!doc.hasRemoteRecord) {
            return pushCreateToFirestore(updatedLocal)
        }

        val path = "users/$userId/documents/${doc.id}"
        return try {
            val uid = requireUserId(userId)
            documentsCollection(uid).document(doc.id)
                .update(
                    mapOf(
                        "credentialStatus" to status.name,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            dao.upsert(updatedLocal.copy(syncState = SyncState.SYNCED, lastError = null).toEntity())
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            dao.upsert(updatedLocal.copy(syncState = SyncState.ERROR, lastError = e.localizedMessage).toEntity())
            Result.failure(e)
        }
    }

    suspend fun deleteDocument(userId: String, doc: VaultDocument): Result<Unit> {
        val pendingDelete = doc.copy(syncState = SyncState.PENDING_DELETE, lastError = null)
        dao.upsert(pendingDelete.toEntity())

        if (!doc.hasRemoteRecord) {
            fileStore.deleteLocalCopy(doc.localFilePath)
            dao.deleteById(userId, doc.id)
            return Result.success(Unit)
        }

        val path = "users/$userId/documents/${doc.id}"
        return try {
            val uid = requireUserId(userId)
            documentsCollection(uid).document(doc.id).delete().await()
            fileStore.deleteLocalCopy(doc.localFilePath)
            dao.deleteById(uid, doc.id)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            dao.upsert(pendingDelete.copy(lastError = e.localizedMessage).toEntity())
            Result.failure(e)
        }
    }

    suspend fun syncPendingDocuments(userId: String): Result<Int> {
        var syncedCount = 0
        val pending = dao.getPendingSync(userId)
        var lastFailure: Exception? = null
        for (entity in pending) {
            val doc = entity.toDomain()
            val result = when (doc.syncState) {
                SyncState.PENDING_DELETE -> deleteDocument(userId, doc)
                SyncState.PENDING_UPLOAD, SyncState.ERROR -> {
                    if (doc.hasRemoteRecord) pushUpdateToFirestore(doc) else pushCreateToFirestore(doc)
                }
                SyncState.SYNCED -> Result.success(Unit)
            }
            if (result.isSuccess) {
                syncedCount++
            } else {
                lastFailure = (result.exceptionOrNull() as? Exception) ?: lastFailure
            }
        }
        return if (lastFailure != null && syncedCount == 0 && pending.isNotEmpty()) {
            Result.failure(lastFailure)
        } else {
            Result.success(syncedCount)
        }
    }

    suspend fun ensureUserProfileExists(
        userId: String,
        displayName: String,
        email: String?,
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val docRef = profileDocument(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = buildMap<String, Any> {
                    put("userId", uid)
                    put("displayName", displayName.trim().ifBlank { "Vault Owner" }.take(100))
                    email?.trim()?.takeIf { it.isNotEmpty() }?.let { put("email", it.take(160)) }
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveUserProfile(
        userId: String,
        displayName: String,
        email: String?,
        targetRole: String,
        headline: String,
        profileExists: Boolean,
    ): Result<Unit> {
        val cleanName = displayName.trim().take(100)
        if (cleanName.isEmpty()) {
            return Result.failure(IllegalArgumentException("Display name is required."))
        }
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val docRef = profileDocument(uid)
            if (profileExists) {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to cleanName,
                    "targetRole" to targetRole.trim().take(100),
                    "headline" to headline.trim().take(160),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                email?.trim()?.takeIf { it.isNotEmpty() }?.let { updates["email"] = it.take(160) }
                docRef.update(updates).await()
            } else {
                val payload = buildMap<String, Any> {
                    put("userId", uid)
                    put("displayName", cleanName)
                    email?.trim()?.takeIf { it.isNotEmpty() }?.let { put("email", it.take(160)) }
                    targetRole.trim().takeIf { it.isNotEmpty() }?.let { put("targetRole", it.take(100)) }
                    headline.trim().takeIf { it.isNotEmpty() }?.let { put("headline", it.take(160)) }
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private suspend fun pushCreateToFirestore(doc: VaultDocument): Result<Unit> {
        val path = "users/${doc.userId}/documents/${doc.id}"
        return try {
            val uid = requireUserId(doc.userId)
            val payload = doc.toFirestoreCreateMap(uid)
            documentsCollection(uid).document(doc.id).set(payload).await()
            dao.upsert(
                doc.copy(
                    syncState = SyncState.SYNCED,
                    lastError = null,
                    hasRemoteRecord = true,
                ).toEntity()
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            dao.upsert(
                doc.copy(
                    syncState = SyncState.ERROR,
                    lastError = e.localizedMessage ?: "Failed to sync document",
                ).toEntity()
            )
            Result.failure(e)
        }
    }

    private suspend fun pushUpdateToFirestore(doc: VaultDocument): Result<Unit> {
        val path = "users/${doc.userId}/documents/${doc.id}"
        return try {
            requireUserId(doc.userId)
            val updates = doc.toFirestoreUpdateMap()
            documentsCollection(doc.userId).document(doc.id).update(updates).await()
            dao.upsert(
                doc.copy(
                    syncState = SyncState.SYNCED,
                    lastError = null,
                    hasRemoteRecord = true,
                ).toEntity()
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Update failed, checking if remote document needs create", e)
            handleFirestoreError(e, OperationType.UPDATE, path)
            dao.upsert(
                doc.copy(
                    syncState = SyncState.ERROR,
                    lastError = e.localizedMessage ?: "Failed to update cloud record",
                ).toEntity()
            )
            Result.failure(e)
        }
    }

    private fun VaultDocument.toFirestoreCreateMap(uid: String): Map<String, Any> = buildMap {
        put("userId", uid)
        put("title", title.take(120))
        put("category", category.name)
        put("fileName", fileName.take(200))
        put("mimeType", mimeType.take(120))
        put("fileSizeBytes", fileSizeBytes.coerceIn(0L, MAX_FILE_SIZE_BYTES))
        localFilePath?.takeIf { it.isNotBlank() }?.let { put("localFilePath", it.take(500)) }
        sourceUri?.takeIf { it.isNotBlank() }?.let { put("sourceUri", it.take(600)) }
        issuer?.takeIf { it.isNotBlank() }?.let { put("issuer", it.take(120)) }
        notes?.takeIf { it.isNotBlank() }?.let { put("notes", it.take(1000)) }
        if (tags.isNotEmpty()) put("tags", tags.take(10))
        put("pinned", pinned)
        put("credentialStatus", credentialStatus.name)
        issuedDate?.takeIf { it.isNotBlank() }?.let { put("issuedDate", it.take(32)) }
        expiryDate?.takeIf { it.isNotBlank() }?.let { put("expiryDate", it.take(32)) }
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    private fun VaultDocument.toFirestoreUpdateMap(): Map<String, Any> = buildMap {
        put("title", title.take(120))
        put("category", category.name)
        put("fileName", fileName.take(200))
        put("mimeType", mimeType.take(120))
        put("fileSizeBytes", fileSizeBytes.coerceIn(0L, MAX_FILE_SIZE_BYTES))
        put("localFilePath", localFilePath?.take(500) ?: "")
        put("sourceUri", sourceUri?.take(600) ?: "")
        put("issuer", issuer?.take(120) ?: "")
        put("notes", notes?.take(1000) ?: "")
        put("tags", tags.take(10))
        put("pinned", pinned)
        put("credentialStatus", credentialStatus.name)
        put("issuedDate", issuedDate?.take(32) ?: "")
        put("expiryDate", expiryDate?.take(32) ?: "")
        put("updatedAt", FieldValue.serverTimestamp())
    }

    private fun parseTags(raw: String): List<String> =
        raw.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(10)

    private fun generateSafeDocId(): String =
        "doc_${UUID.randomUUID().toString().replace("-", "").take(24)}"

    private companion object {
        const val TAG = "VaultRepository"
        const val MAX_FILE_SIZE_BYTES = 524_288_000L
        val SAFE_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")
    }
}
