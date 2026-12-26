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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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
    val ocrText: String? = null,
    val maskedNumber: String? = null,
)

@Entity(tableName = "personal_gallery")
data class PersonalGalleryEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val title: String,
    val localFilePath: String,
    val mimeType: String,
    val fileSizeBytes: Long,
    val category: String,
    val ocrText: String?,
    val createdAtMillis: Long,
)

@Entity(tableName = "suggested_documents")
data class SuggestedDocumentEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val sourceUri: String,
    val fileName: String,
    val mimeType: String,
    val fileSizeBytes: Long,
    val detectedCategory: String,
    val suggestedTitle: String,
    val confidence: Float,
    val detectedIssuer: String?,
    val state: String,
    val foundAtMillis: Long,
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
        ocrText = ocrText,
        maskedNumber = maskedNumber,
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
    ocrText = ocrText,
    maskedNumber = maskedNumber,
)

fun PersonalGalleryEntity.toDomain(): PersonalGalleryItem = PersonalGalleryItem(
    id = id,
    userId = userId,
    title = title,
    localFilePath = localFilePath,
    mimeType = mimeType,
    fileSizeBytes = fileSizeBytes,
    category = DocumentCategory.fromRaw(category),
    ocrText = ocrText,
    createdAtMillis = createdAtMillis,
)

fun PersonalGalleryItem.toEntity(): PersonalGalleryEntity = PersonalGalleryEntity(
    id = id,
    userId = userId,
    title = title,
    localFilePath = localFilePath,
    mimeType = mimeType,
    fileSizeBytes = fileSizeBytes,
    category = category.name,
    ocrText = ocrText,
    createdAtMillis = createdAtMillis,
)

fun SuggestedDocumentEntity.toDomain(): SuggestedDocument = SuggestedDocument(
    id = id,
    userId = userId,
    sourceUri = sourceUri,
    fileName = fileName,
    mimeType = mimeType,
    fileSizeBytes = fileSizeBytes,
    detectedCategory = DocumentCategory.fromRaw(detectedCategory),
    suggestedTitle = suggestedTitle,
    confidence = confidence,
    detectedIssuer = detectedIssuer,
    state = SuggestionState.fromRaw(state),
    foundAtMillis = foundAtMillis,
)

fun SuggestedDocument.toEntity(): SuggestedDocumentEntity = SuggestedDocumentEntity(
    id = id,
    userId = userId,
    sourceUri = sourceUri,
    fileName = fileName,
    mimeType = mimeType,
    fileSizeBytes = fileSizeBytes,
    detectedCategory = detectedCategory.name,
    suggestedTitle = suggestedTitle,
    confidence = confidence,
    detectedIssuer = detectedIssuer,
    state = state.name,
    foundAtMillis = foundAtMillis,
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

@Dao
interface PersonalGalleryDao {
    @Query("SELECT * FROM personal_gallery WHERE userId = :userId ORDER BY createdAtMillis DESC")
    fun observeGallery(userId: String): Flow<List<PersonalGalleryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PersonalGalleryEntity)

    @Query("DELETE FROM personal_gallery WHERE userId = :userId AND id = :itemId")
    suspend fun deleteById(userId: String, itemId: String)
}

@Dao
interface SuggestedDocumentDao {
    @Query("SELECT * FROM suggested_documents WHERE userId = :userId AND state = 'PENDING' ORDER BY foundAtMillis DESC")
    fun observePending(userId: String): Flow<List<SuggestedDocumentEntity>>

    @Query("SELECT * FROM suggested_documents WHERE userId = :userId AND id = :suggestionId LIMIT 1")
    suspend fun getById(userId: String, suggestionId: String): SuggestedDocumentEntity?

    @Query("SELECT sourceUri FROM suggested_documents WHERE userId = :userId")
    suspend fun getKnownUris(userId: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SuggestedDocumentEntity)

    @Query("UPDATE suggested_documents SET state = :state WHERE userId = :userId AND id = :suggestionId")
    suspend fun updateState(userId: String, suggestionId: String, state: String)
}

@Database(
    entities = [
        VaultDocumentEntity::class,
        PersonalGalleryEntity::class,
        SuggestedDocumentEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class CareerVaultDatabase : RoomDatabase() {
    abstract fun vaultDocumentDao(): VaultDocumentDao
    abstract fun personalGalleryDao(): PersonalGalleryDao
    abstract fun suggestedDocumentDao(): SuggestedDocumentDao

    companion object {
        @Volatile
        private var INSTANCE: CareerVaultDatabase? = null

        // Non-destructive migration so users NEVER lose previously uploaded documents.
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE vault_documents ADD COLUMN ocrText TEXT")
                db.execSQL("ALTER TABLE vault_documents ADD COLUMN maskedNumber TEXT")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS personal_gallery (
                        id TEXT NOT NULL PRIMARY KEY,
                        userId TEXT NOT NULL,
                        title TEXT NOT NULL,
                        localFilePath TEXT NOT NULL,
                        mimeType TEXT NOT NULL,
                        fileSizeBytes INTEGER NOT NULL,
                        category TEXT NOT NULL,
                        ocrText TEXT,
                        createdAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS suggested_documents (
                        id TEXT NOT NULL PRIMARY KEY,
                        userId TEXT NOT NULL,
                        sourceUri TEXT NOT NULL,
                        fileName TEXT NOT NULL,
                        mimeType TEXT NOT NULL,
                        fileSizeBytes INTEGER NOT NULL,
                        detectedCategory TEXT NOT NULL,
                        suggestedTitle TEXT NOT NULL,
                        confidence REAL NOT NULL,
                        detectedIssuer TEXT,
                        state TEXT NOT NULL,
                        foundAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): CareerVaultDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CareerVaultDatabase::class.java,
                    "career_vault.db",
                ).addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
