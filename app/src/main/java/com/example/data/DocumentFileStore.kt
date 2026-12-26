package com.example.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class ImportedFileInfo(
    val docId: String,
    val fileName: String,
    val mimeType: String,
    val fileSizeBytes: Long,
    val localFilePath: String,
    val sourceUri: String,
)

class DocumentFileStore(private val context: Context) {
    private val appContext = context.applicationContext

    private val vaultDir: File
        get() = File(appContext.filesDir, "vault_docs").apply {
            if (!exists()) mkdirs()
        }

    suspend fun importFromSafUri(
        uri: Uri,
        docId: String,
    ): Result<ImportedFileInfo> = withContext(Dispatchers.IO) {
        try {
            // Attempt persistable read permission for SAF URIs that support it.
            try {
                appContext.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            } catch (e: SecurityException) {
                Log.w(TAG, "Persistable URI permission not granted; relying on private copy.", e)
            }

            var displayName = "document"
            var sizeHint = 0L
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        displayName = cursor.getString(nameIdx).take(180)
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        sizeHint = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                    }
                }
            }

            val mimeType = (appContext.contentResolver.getType(uri) ?: "application/octet-stream").take(120)
            val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(120).ifBlank { "file" }
            val destination = File(vaultDir, "${docId}_$safeName")

            val copiedBytes = appContext.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destination).use { output ->
                    input.copyTo(output)
                }
            } ?: error("Unable to read selected file.")

            val finalSize = if (copiedBytes > 0L) copiedBytes else sizeHint
            if (finalSize > MAX_FILE_SIZE_BYTES) {
                destination.delete()
                error("File exceeds the 500 MB vault limit.")
            }

            Result.success(
                ImportedFileInfo(
                    docId = docId,
                    fileName = displayName.ifBlank { safeName }.take(200),
                    mimeType = mimeType,
                    fileSizeBytes = finalSize,
                    localFilePath = destination.absolutePath.take(500),
                    sourceUri = uri.toString().take(600),
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed importing SAF document", e)
            Result.failure(e)
        }
    }

    fun deleteLocalCopy(localFilePath: String?) {
        if (localFilePath.isNullOrBlank()) return
        try {
            val file = File(localFilePath)
            if (file.exists()) {
                file.delete()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to delete local cached copy: $localFilePath", e)
        }
    }

    fun resolveViewableUri(doc: VaultDocument): Uri? {
        val localPath = doc.localFilePath
        if (!localPath.isNullOrBlank()) {
            val file = File(localPath)
            if (file.exists()) {
                return try {
                    FileProvider.getUriForFile(
                        appContext,
                        "${appContext.packageName}.fileprovider",
                        file,
                    )
                } catch (e: IllegalArgumentException) {
                    Log.w(TAG, "FileProvider could not resolve local file", e)
                    null
                }
            }
        }
        return doc.sourceUri?.let { raw ->
            try {
                Uri.parse(raw)
            } catch (_: Exception) {
                null
            }
        }
    }

    fun openDocument(doc: VaultDocument): Result<Unit> {
        val uri = resolveViewableUri(doc)
            ?: return Result.failure(IllegalStateException("File copy not found on this device."))
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, doc.mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            appContext.startActivity(intent)
            Result.success(Unit)
        } catch (_: ActivityNotFoundException) {
            Result.failure(IllegalStateException("No app installed to open ${doc.mimeType} files."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun shareDocument(doc: VaultDocument): Result<Unit> {
        val uri = resolveViewableUri(doc)
            ?: return Result.failure(IllegalStateException("File copy not found on this device."))
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = doc.mimeType.ifBlank { "*/*" }
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, doc.title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, "Share ${doc.title}").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            appContext.startActivity(chooser)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private companion object {
        const val TAG = "DocumentFileStore"
        const val MAX_FILE_SIZE_BYTES = 524_288_000L
    }
}
