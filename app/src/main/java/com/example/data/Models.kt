package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class DocumentCategory(val displayLabel: String) {
    AADHAAR("Aadhaar Card"),
    PAN_CARD("PAN Card"),
    MARKSHEET("Marksheet"),
    PASSPORT("Passport"),
    ID_PROOF("ID Proof"),
    RESUME("Resume"),
    CERTIFICATE("Certificate"),
    COVER_LETTER("Cover Letter"),
    OFFER_LETTER("Offer Letter"),
    TRANSCRIPT("Transcript"),
    PORTFOLIO("Portfolio"),
    OTHER("Other");

    companion object {
        fun fromRaw(raw: String?): DocumentCategory =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class CredentialStatus(val displayLabel: String) {
    ACTIVE("Active"),
    EXPIRING_SOON("Expiring Soon"),
    EXPIRED("Expired"),
    ARCHIVED("Archived");

    companion object {
        fun fromRaw(raw: String?): CredentialStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class SyncState {
    SYNCED,
    PENDING_UPLOAD,
    PENDING_DELETE,
    ERROR;

    companion object {
        fun fromRaw(raw: String?): SyncState =
            entries.firstOrNull { it.name == raw } ?: PENDING_UPLOAD
    }
}

enum class SuggestionState {
    PENDING,
    APPROVED,
    IGNORED;

    companion object {
        fun fromRaw(raw: String?): SuggestionState =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class VaultDocument(
    val id: String,
    val userId: String,
    val title: String,
    val category: DocumentCategory,
    val fileName: String,
    val mimeType: String,
    val fileSizeBytes: Long,
    val localFilePath: String? = null,
    val sourceUri: String? = null,
    val issuer: String? = null,
    val notes: String? = null,
    val tags: List<String> = emptyList(),
    val pinned: Boolean = false,
    val credentialStatus: CredentialStatus = CredentialStatus.ACTIVE,
    val issuedDate: String? = null,
    val expiryDate: String? = null,
    val syncState: SyncState = SyncState.PENDING_UPLOAD,
    val lastError: String? = null,
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L,
    val hasRemoteRecord: Boolean = false,
    // Strictly on-device local fields (NEVER uploaded to Firestore)
    val ocrText: String? = null,
    val maskedNumber: String? = null,
)

data class PersonalGalleryItem(
    val id: String,
    val userId: String,
    val title: String,
    val localFilePath: String,
    val mimeType: String,
    val fileSizeBytes: Long,
    val category: DocumentCategory = DocumentCategory.OTHER,
    val ocrText: String? = null,
    val createdAtMillis: Long = 0L,
)

data class SuggestedDocument(
    val id: String,
    val userId: String,
    val sourceUri: String,
    val fileName: String,
    val mimeType: String,
    val fileSizeBytes: Long,
    val detectedCategory: DocumentCategory,
    val suggestedTitle: String,
    val confidence: Float,
    val detectedIssuer: String? = null,
    val state: SuggestionState = SuggestionState.PENDING,
    val foundAtMillis: Long = 0L,
)

data class AiAnalysisResult(
    val category: DocumentCategory,
    val confidence: Float,
    val suggestedTitle: String,
    val issuer: String? = null,
    val maskedNumber: String? = null,
    val extractedText: String = "",
    val tags: List<String> = emptyList(),
    val issuedDate: String? = null,
    val expiryDate: String? = null,
)

data class ChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val matchedDocumentIds: List<String> = emptyList(),
    val timestampMillis: Long = System.currentTimeMillis(),
)

@Keep
@IgnoreExtraProperties
data class FirestoreVaultDocument(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val category: String = DocumentCategory.OTHER.name,
    val fileName: String = "",
    val mimeType: String = "application/octet-stream",
    val fileSizeBytes: Long = 0L,
    val localFilePath: String? = null,
    val sourceUri: String? = null,
    val issuer: String? = null,
    val notes: String? = null,
    val tags: List<String> = emptyList(),
    val pinned: Boolean = false,
    val credentialStatus: String = CredentialStatus.ACTIVE.name,
    val issuedDate: String? = null,
    val expiryDate: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val targetRole: String? = null,
    val headline: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

data class VaultDraft(
    val id: String? = null,
    val title: String = "",
    val category: DocumentCategory = DocumentCategory.RESUME,
    val fileName: String = "",
    val mimeType: String = "application/pdf",
    val fileSizeBytes: Long = 0L,
    val localFilePath: String? = null,
    val sourceUri: String? = null,
    val issuer: String = "",
    val notes: String = "",
    val tagsInput: String = "",
    val pinned: Boolean = false,
    val credentialStatus: CredentialStatus = CredentialStatus.ACTIVE,
    val issuedDate: String = "",
    val expiryDate: String = "",
    // On-device only
    val ocrText: String? = null,
    val maskedNumber: String? = null,
    val aiConfidence: Float = 0f,
)

fun FirestoreVaultDocument.toDomain(): VaultDocument {
    val createdMs = createdAt?.toDate()?.time ?: 0L
    val updatedMs = updatedAt?.toDate()?.time ?: createdMs
    return VaultDocument(
        id = id,
        userId = userId,
        title = title,
        category = DocumentCategory.fromRaw(category),
        fileName = fileName,
        mimeType = mimeType,
        fileSizeBytes = fileSizeBytes,
        localFilePath = localFilePath,
        sourceUri = sourceUri,
        issuer = issuer,
        notes = notes,
        tags = tags.take(10),
        pinned = pinned,
        credentialStatus = CredentialStatus.fromRaw(credentialStatus),
        issuedDate = issuedDate,
        expiryDate = expiryDate,
        syncState = SyncState.SYNCED,
        lastError = null,
        createdAtMillis = createdMs,
        updatedAtMillis = updatedMs,
        hasRemoteRecord = true,
    )
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return when {
        mb >= 1.0 -> String.format("%.1f MB", mb)
        kb >= 1.0 -> String.format("%.0f KB", kb)
        else -> "$bytes B"
    }
}
