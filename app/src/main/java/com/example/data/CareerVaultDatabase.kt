package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "vault_documents")
data class VaultDocumentEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val title: String,
    val category: String,
    val fileName: String,
    val mimeType: String,
    val fileSizeBytes: Long,
    val localFilePath: String?,
    val sourceUri: String?,
    val issuer: String?,
    val notes: String?,
    val tagsCsv: String,
    val pinned: Boolean,
    val credentialStatus: String,
    val issuedDate: String?,
    val expiryDate: String?,
    val syncState: String,
    val lastError: String?,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val hasRemoteRecord: Boolean,
)

fun VaultDocumentEntity.toDomain(): VaultDocument {
    val parsedTags = if (tagsCsv.isBlank()) {
        emptyList()
    } else {
        tagsCsv.split("\u001F").map { it.trim() }.filter { it.isNotEmpty() }.take(10)
    }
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
        tags = parsedTags,
        pinned = pinned,
        credentialStatus = CredentialStatus.fromRaw(credentialStatus),
        issuedDate = issuedDate,
        expiryDate = expiryDate,
        syncState = SyncState.fromRaw(syncState),
        lastError = lastError,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
        hasRemoteRecord = hasRemoteRecord,
    )
}

fun VaultDocument.toEntity(): VaultDocumentEntity = VaultDocumentEntity(
    id = id,
    userId = userId,
    title = title,
    category = category.name,
    fileName = fileName,
    mimeType = mimeType,
    fileSizeBytes = fileSizeBytes,
    localFilePath = localFilePath,
    sourceUri = sourceUri,
    issuer = issuer,
    notes = notes,
    tagsCsv = tags.map { it.trim() }.filter { it.isNotEmpty() }.take(10).joinToString("\u001F"),
    pinned = pinned,
    credentialStatus = credentialStatus.name,
    issuedDate = issuedDate,
    expiryDate = expiryDate,
    syncState = syncState.name,
    lastError = lastError,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
    hasRemoteRecord = hasRemoteRecord,
)

@Dao
interface VaultDocumentDao {
    @Query("SELECT * FROM vault_documents WHERE userId = :userId AND syncState != 'PENDING_DELETE' ORDER BY pinned DESC, updatedAtMillis DESC")
    fun observeDocuments(userId: String): Flow<List<VaultDocumentEntity>>

    @Query("SELECT * FROM vault_documents WHERE userId = :userId")
    suspend fun getAllForUser(userId: String): List<VaultDocumentEntity>

    @Query("SELECT * FROM vault_documents WHERE userId = :userId AND id = :docId LIMIT 1")
    suspend fun getById(userId: String, docId: String): VaultDocumentEntity?

    @Query("SELECT * FROM vault_documents WHERE userId = :userId AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR')")
    suspend fun getPendingSync(userId: String): List<VaultDocumentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: VaultDocumentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<VaultDocumentEntity>)

    @Query("DELETE FROM vault_documents WHERE userId = :userId AND id = :docId")
    suspend fun deleteById(userId: String, docId: String)

    @Query("DELETE FROM vault_documents WHERE userId = :userId")
    suspend fun clearForUser(userId: String)
}

@Database(
    entities = [VaultDocumentEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class CareerVaultDatabase : RoomDatabase() {
    abstract fun vaultDocumentDao(): VaultDocumentDao

    companion object {
        @Volatile
        private var INSTANCE: CareerVaultDatabase? = null

        fun getInstance(context: Context): CareerVaultDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CareerVaultDatabase::class.java,
                    "career_vault.db",
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
