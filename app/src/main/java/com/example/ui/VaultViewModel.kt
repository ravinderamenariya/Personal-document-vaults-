package com.example.ui

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.LocalVaultAssistant
import com.example.data.ChatMessage
import com.example.data.CredentialStatus
import com.example.data.DocumentCategory
import com.example.data.FolderScanWorker
import com.example.data.PersonalGalleryItem
import com.example.data.SuggestedDocument
import com.example.data.SyncState
import com.example.data.UserProfile
import com.example.data.VaultDocument
import com.example.data.VaultDraft
import com.example.data.VaultNotificationHelper
import com.example.data.VaultRepository
import com.example.security.PinSecurityManager
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

enum class GlobalSyncStatus {
    IDLE,
    SYNCING,
    SYNCED,
    PENDING,
    ERROR,
}

data class VaultUiSummary(
    val totalCount: Int = 0,
    val syncedCount: Int = 0,
    val pendingCount: Int = 0,
    val errorCount: Int = 0,
    val pinnedCount: Int = 0,
    val expiringCount: Int = 0,
    val totalBytes: Long = 0L,
)

class VaultViewModel(
    private val repository: VaultRepository,
    private val assistant: LocalVaultAssistant,
    val pinSecurity: PinSecurityManager,
    val currentUserId: String,
    val userDisplayName: String,
    val userEmail: String?,
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow<DocumentCategory?>(null)
    val selectedCategory: StateFlow<DocumentCategory?> = _selectedCategory.asStateFlow()

    private val _globalSyncStatus = MutableStateFlow(GlobalSyncStatus.IDLE)
    val globalSyncStatus: StateFlow<GlobalSyncStatus> = _globalSyncStatus.asStateFlow()

    private val _lastSyncError = MutableStateFlow<String?>(null)
    val lastSyncError: StateFlow<String?> = _lastSyncError.asStateFlow()

    private val _lastSyncedMillis = MutableStateFlow<Long?>(null)
    val lastSyncedMillis: StateFlow<Long?> = _lastSyncedMillis.asStateFlow()

    private val _userProfile = MutableStateFlow<UserProfile?>(null)
    val userProfile: StateFlow<UserProfile?> = _userProfile.asStateFlow()

    private val _activeDraft = MutableStateFlow<VaultDraft?>(null)
    val activeDraft: StateFlow<VaultDraft?> = _activeDraft.asStateFlow()

    private val _editingDocument = MutableStateFlow<VaultDocument?>(null)
    val editingDocument: StateFlow<VaultDocument?> = _editingDocument.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _isScanningFolder = MutableStateFlow(false)
    val isScanningFolder: StateFlow<Boolean> = _isScanningFolder.asStateFlow()

    private val _watchFolderUri = MutableStateFlow(pinSecurity.getWatchFolderUri())
    val watchFolderUri: StateFlow<String?> = _watchFolderUri.asStateFlow()

    private val _autoScanEnabled = MutableStateFlow(pinSecurity.isAutoScanEnabled())
    val autoScanEnabled: StateFlow<Boolean> = _autoScanEnabled.asStateFlow()

    private val _isPinEnabled = MutableStateFlow(pinSecurity.isPinEnabled())
    val isPinEnabled: StateFlow<Boolean> = _isPinEnabled.asStateFlow()

    private val _chatMessages = MutableStateFlow(
        listOf(
            ChatMessage(
                id = "welcome",
                isUser = false,
                text = "Namaste! Main aapka 100% On-Device Vault AI Assistant hoon. Aapka koi bhi data cloud AI par nahi jaata. Mujhse Aadhaar, PAN, Marksheet, Certificates, ya expiring docs ke baare mein poochho!",
            )
        )
    )
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 10)
    val events: SharedFlow<String> = _events.asSharedFlow()

    val allDocuments: StateFlow<List<VaultDocument>> =
        repository.observeLocalDocuments(currentUserId)
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Error observing local Room vault", error)
                _events.tryEmit("Unable to read local vault cache.")
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList(),
            )

    val galleryItems: StateFlow<List<PersonalGalleryItem>> =
        repository.observeGalleryItems(currentUserId)
            .catch { error ->
                if (error is CancellationException) throw error
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList(),
            )

    val pendingSuggestions: StateFlow<List<SuggestedDocument>> =
        repository.observePendingSuggestions(currentUserId)
            .catch { error ->
                if (error is CancellationException) throw error
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList(),
            )

    val filteredDocuments: StateFlow<List<VaultDocument>> =
        combine(allDocuments, _searchQuery, _selectedCategory) { docs, query, category ->
            val trimmed = query.trim().lowercase()
            docs.filter { doc ->
                val matchesCat = category == null || doc.category == category
                val matchesQuery = trimmed.isEmpty() ||
                    doc.title.lowercase().contains(trimmed) ||
                    doc.fileName.lowercase().contains(trimmed) ||
                    (doc.issuer?.lowercase()?.contains(trimmed) == true) ||
                    (doc.maskedNumber?.lowercase()?.contains(trimmed) == true) ||
                    (doc.ocrText?.lowercase()?.contains(trimmed) == true) ||
                    doc.tags.any { it.lowercase().contains(trimmed) }
                matchesCat && matchesQuery
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList(),
        )

    val summary: StateFlow<VaultUiSummary> =
        allDocuments.combine(_globalSyncStatus) { docs, _ ->
            VaultUiSummary(
                totalCount = docs.size,
                syncedCount = docs.count { it.syncState == SyncState.SYNCED },
                pendingCount = docs.count { it.syncState == SyncState.PENDING_UPLOAD || it.syncState == SyncState.PENDING_DELETE },
                errorCount = docs.count { it.syncState == SyncState.ERROR },
                pinnedCount = docs.count { it.pinned },
                expiringCount = docs.count { it.credentialStatus == CredentialStatus.EXPIRING_SOON || it.credentialStatus == CredentialStatus.EXPIRED },
                totalBytes = docs.sumOf { it.fileSizeBytes },
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = VaultUiSummary(),
        )

    init {
        startProfileBootstrapAndSync()
        startRemoteDocumentListener()
        startRemoteProfileListener()
    }

    private fun startProfileBootstrapAndSync() {
        viewModelScope.launch {
            repository.ensureUserProfileExists(currentUserId, userDisplayName, userEmail)
            syncNow(silent = true)
        }
    }

    private fun startRemoteDocumentListener() {
        viewModelScope.launch {
            repository.observeRemoteDocuments(currentUserId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w(TAG, "Remote documents sync paused", rootError)
                    _lastSyncError.value = rootError.message ?: "Cloud sync unavailable."
                    _globalSyncStatus.value = GlobalSyncStatus.ERROR
                }
                .collect { remoteDocs ->
                    repository.mergeRemoteSnapshotIntoRoom(currentUserId, remoteDocs)
                    _lastSyncedMillis.value = System.currentTimeMillis()
                    _lastSyncError.value = null
                    _globalSyncStatus.value = GlobalSyncStatus.SYNCED
                }
        }
    }

    private fun startRemoteProfileListener() {
        viewModelScope.launch {
            repository.observeUserProfile(currentUserId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                }
                .collect { profile -> _userProfile.value = profile }
        }
    }

    fun updateSearchQuery(value: String) {
        _searchQuery.value = value
    }

    fun selectCategory(category: DocumentCategory?) {
        _selectedCategory.value = category
    }

    fun onMultipleDocumentsPicked(uris: List<Uri>) {
        if (uris.isEmpty()) return
        if (uris.size == 1) {
            onSingleDocumentPickedWithAi(uris.first())
            return
        }
        viewModelScope.launch {
            _isSaving.value = true
            var added = 0
            for (uri in uris) {
                val res = repository.importAndAnalyzeFile(uri)
                res.onSuccess { (info, ai) ->
                    val draft = VaultDraft(
                        id = info.docId,
                        title = ai.suggestedTitle,
                        category = ai.category,
                        fileName = info.fileName,
                        mimeType = info.mimeType,
                        fileSizeBytes = info.fileSizeBytes,
                        localFilePath = info.localFilePath,
                        sourceUri = info.sourceUri,
                        issuer = ai.issuer.orEmpty(),
                        tagsInput = ai.tags.joinToString(", "),
                        issuedDate = ai.issuedDate.orEmpty(),
                        ocrText = ai.extractedText,
                        maskedNumber = ai.maskedNumber,
                        aiConfidence = ai.confidence,
                    )
                    repository.createDocument(currentUserId, draft)
                    added++
                }
            }
            _isSaving.value = false
            _events.tryEmit("Auto-classified & added $added document(s) locally!")
        }
    }

    private fun onSingleDocumentPickedWithAi(uri: Uri) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.importAndAnalyzeFile(uri)
            _isSaving.value = false
            result.onSuccess { (info, ai) ->
                _editingDocument.value = null
                _activeDraft.value = VaultDraft(
                    id = info.docId,
                    title = ai.suggestedTitle,
                    category = ai.category,
                    fileName = info.fileName,
                    mimeType = info.mimeType,
                    fileSizeBytes = info.fileSizeBytes,
                    localFilePath = info.localFilePath,
                    sourceUri = info.sourceUri,
                    issuer = ai.issuer.orEmpty(),
                    tagsInput = ai.tags.joinToString(", "),
                    issuedDate = ai.issuedDate.orEmpty(),
                    ocrText = ai.extractedText,
                    maskedNumber = ai.maskedNumber,
                    aiConfidence = ai.confidence,
                )
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Unable to import selected file.")
            }
        }
    }

    fun startEditDocument(doc: VaultDocument) {
        _editingDocument.value = doc
        _activeDraft.value = VaultDraft(
            id = doc.id,
            title = doc.title,
            category = doc.category,
            fileName = doc.fileName,
            mimeType = doc.mimeType,
            fileSizeBytes = doc.fileSizeBytes,
            localFilePath = doc.localFilePath,
            sourceUri = doc.sourceUri,
            issuer = doc.issuer.orEmpty(),
            notes = doc.notes.orEmpty(),
            tagsInput = doc.tags.joinToString(", "),
            pinned = doc.pinned,
            credentialStatus = doc.credentialStatus,
            issuedDate = doc.issuedDate.orEmpty(),
            expiryDate = doc.expiryDate.orEmpty(),
            ocrText = doc.ocrText,
            maskedNumber = doc.maskedNumber,
        )
    }

    fun dismissDraftSheet() {
        val currentDraft = _activeDraft.value
        val editing = _editingDocument.value
        if (editing == null && currentDraft?.localFilePath != null) {
            repository.fileStore.deleteLocalCopy(currentDraft.localFilePath)
        }
        _activeDraft.value = null
        _editingDocument.value = null
    }

    fun saveDraft(draft: VaultDraft) {
        viewModelScope.launch {
            _isSaving.value = true
            val existing = _editingDocument.value
            val result = if (existing == null) {
                repository.createDocument(currentUserId, draft).map { }
            } else {
                repository.updateDocument(currentUserId, existing, draft)
            }
            _isSaving.value = false
            _activeDraft.value = null
            _editingDocument.value = null

            if (result.isSuccess) {
                _lastSyncedMillis.value = System.currentTimeMillis()
                _globalSyncStatus.value = GlobalSyncStatus.SYNCED
                _events.tryEmit(if (existing == null) "Saved & auto-sorted in Career Vault" else "Changes saved")
            } else {
                _globalSyncStatus.value = GlobalSyncStatus.ERROR
                _events.tryEmit("Saved locally — cloud sync will retry.")
            }
        }
    }

    fun togglePin(doc: VaultDocument) {
        viewModelScope.launch {
            val result = repository.togglePin(currentUserId, doc)
            if (result.isFailure) _events.tryEmit("Updated locally — sync pending.")
        }
    }

    fun updateStatus(doc: VaultDocument, status: CredentialStatus) {
        viewModelScope.launch {
            val result = repository.updateCredentialStatus(currentUserId, doc, status)
            _events.tryEmit(
                if (result.isSuccess) "Status set to ${status.displayLabel}"
                else "Status saved locally — sync pending."
            )
        }
    }

    fun deleteDocument(doc: VaultDocument, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            val result = repository.deleteDocument(currentUserId, doc)
            _events.tryEmit(
                if (result.isSuccess) "Document removed from vault"
                else "Queued for deletion when back online."
            )
            onDeleted()
        }
    }

    fun addGalleryPhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            var count = 0
            for (uri in uris) {
                repository.importGalleryPhoto(currentUserId, uri).onSuccess { count++ }
            }
            _events.tryEmit("Saved $count photo(s) to Private Gallery")
        }
    }

    fun deleteGalleryItem(item: PersonalGalleryItem) {
        viewModelScope.launch {
            repository.deleteGalleryItem(currentUserId, item)
            _events.tryEmit("Removed from Private Gallery")
        }
    }

    fun promoteGalleryItemToVault(item: PersonalGalleryItem) {
        viewModelScope.launch {
            val res = repository.promoteGalleryItemToVault(currentUserId, item)
            res.onSuccess { doc ->
                _events.tryEmit("Copied to Vault as ${doc.category.displayLabel}")
            }.onFailure {
                _events.tryEmit("Could not copy item to Vault.")
            }
        }
    }

    fun shareGalleryItem(item: PersonalGalleryItem) {
        repository.fileStore.shareGalleryItem(item).onFailure {
            _events.tryEmit(it.localizedMessage ?: "Unable to share image.")
        }
    }

    fun sendChatMessage(question: String) {
        val userMsg = ChatMessage(
            id = "user_${UUID.randomUUID()}",
            isUser = true,
            text = question,
        )
        val reply = assistant.answerQuery(question, allDocuments.value)
        _chatMessages.value = _chatMessages.value + userMsg + reply
    }

    fun setWatchFolderAndScan(context: Context, treeUri: Uri) {
        val uriStr = treeUri.toString()
        pinSecurity.setWatchFolderUri(uriStr)
        pinSecurity.setAutoScanEnabled(true)
        _watchFolderUri.value = uriStr
        _autoScanEnabled.value = true
        FolderScanWorker.schedulePeriodic(context)
        scanWatchFolderNow(context)
    }

    fun toggleAutoScan(context: Context, enabled: Boolean) {
        pinSecurity.setAutoScanEnabled(enabled)
        _autoScanEnabled.value = enabled
        if (enabled && !_watchFolderUri.value.isNullOrBlank()) {
            FolderScanWorker.schedulePeriodic(context)
            _events.tryEmit("Background auto-detection enabled")
        } else {
            FolderScanWorker.cancelPeriodic(context)
            _events.tryEmit("Background auto-detection paused")
        }
    }

    fun scanWatchFolderNow(context: Context) {
        val uriStr = _watchFolderUri.value
        if (uriStr.isNullOrBlank()) {
            _events.tryEmit("Connect a Watch Folder first in Profile.")
            return
        }
        viewModelScope.launch {
            _isScanningFolder.value = true
            try {
                val found = FolderScanWorker.scanAuthorizedFolder(
                    context = context,
                    userId = currentUserId,
                    treeUri = Uri.parse(uriStr),
                    repo = repository,
                )
                pinSecurity.setLastFolderScanMillis(System.currentTimeMillis())
                if (found.isEmpty()) {
                    _events.tryEmit("No new career or ID documents detected.")
                } else {
                    found.forEach { VaultNotificationHelper.showSuggestionNotification(context, it) }
                    _events.tryEmit("Found ${found.size} document(s) — tap Approve to add!")
                }
            } catch (e: Exception) {
                _events.tryEmit("Folder scan error: ${e.localizedMessage}")
            } finally {
                _isScanningFolder.value = false
            }
        }
    }

    fun approveSuggestion(suggestion: SuggestedDocument) {
        viewModelScope.launch {
            val res = repository.approveSuggestionById(currentUserId, suggestion.id)
            res.onSuccess { doc ->
                _events.tryEmit("Added \"${doc.title}\" as ${doc.category.displayLabel}")
            }.onFailure {
                _events.tryEmit(it.localizedMessage ?: "Failed to add suggested document.")
            }
        }
    }

    fun ignoreSuggestion(suggestion: SuggestedDocument) {
        viewModelScope.launch {
            repository.ignoreSuggestion(currentUserId, suggestion.id)
            _events.tryEmit("Suggestion ignored")
        }
    }

    fun enablePin(pin: String) {
        pinSecurity.setPin(pin)
        _isPinEnabled.value = true
        _events.tryEmit("App PIN Lock enabled")
    }

    fun disablePin() {
        pinSecurity.clearPin()
        _isPinEnabled.value = false
        _events.tryEmit("App PIN Lock disabled")
    }

    fun syncNow(silent: Boolean = false) {
        viewModelScope.launch {
            _globalSyncStatus.value = GlobalSyncStatus.SYNCING
            val result = repository.syncPendingDocuments(currentUserId)
            result.onSuccess { count ->
                _lastSyncedMillis.value = System.currentTimeMillis()
                _lastSyncError.value = null
                _globalSyncStatus.value = GlobalSyncStatus.SYNCED
                if (!silent) {
                    _events.tryEmit(if (count > 0) "Synced $count pending item(s)" else "Vault is up to date")
                }
            }.onFailure { err ->
                _lastSyncError.value = err.localizedMessage ?: "Unable to sync right now."
                _globalSyncStatus.value = GlobalSyncStatus.ERROR
                if (!silent) _events.tryEmit("Sync failed — changes remain safe offline.")
            }
        }
    }

    fun saveProfile(displayName: String, targetRole: String, headline: String) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.saveUserProfile(
                userId = currentUserId,
                displayName = displayName,
                email = userEmail,
                targetRole = targetRole,
                headline = headline,
                profileExists = _userProfile.value != null,
            )
            _isSaving.value = false
            result.onSuccess { _events.tryEmit("Profile updated") }
                .onFailure { _events.tryEmit(it.localizedMessage ?: "Could not save profile.") }
        }
    }

    fun openDocument(doc: VaultDocument) {
        repository.fileStore.openDocument(doc).onFailure { err ->
            _events.tryEmit(err.localizedMessage ?: "Unable to open file.")
        }
    }

    fun shareDocument(doc: VaultDocument) {
        repository.fileStore.shareDocument(doc).onFailure { err ->
            _events.tryEmit(err.localizedMessage ?: "Unable to share file.")
        }
    }

    private companion object {
        const val TAG = "VaultViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
